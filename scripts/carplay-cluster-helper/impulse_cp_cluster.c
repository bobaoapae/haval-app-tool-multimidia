// Impulse CarPlay cluster helper: announce the cluster as CarPlay's alternate screen (stage 2) and
// forward the stream the phone sends for it to Impulse, which draws it on display 3 (stage 3).
//
// Loaded by the patched TsCarPlayService (ImpulseClusterHelper.load, right after CarPlayNative loads
// carplay_jni, which pulls in libCarPlayAPI -> libcarplaystack -> libAirPlay_ts as NEEDED libs), so
// the OEM stack is in memory and no CarPlay native API has run yet.
// Inert unless FLAG exists; FLAG is also the config (key=value lines). stage=1 only reports, stage=2
// observes the stream, stage=3 also forwards it.
// Design and evidence: docs/architecture/carplay-early-mount-cluster.md.
//
// Two hooks, both pointer swaps, no code patching:
//  1. libcarplaystack's GLOB_DAT slot of _AirPlayHandleServerCopyProperty (the receiver delegate). The
//     wrapper calls the OEM handler, then answers "enabledFeatures" with altScreen (the OEM stack never
//     enables it) and lists the alternate display in "displays" for that same session only. A phone that
//     gets the display without the feature drops the session and retries forever (car, 11-30 20:12), so a
//     refused variant is replaced by the next one and, after the last, nothing is advertised any more.
//  2. libcarplaystack's gVideoCallback table (writable .data). libcarplay_proxy_ts calls every screen
//     stream through it. Streams of type 111 (alternate) are handled here and never reach the OEM
//     decoder, whose finalize tears down global state; type 110 (main) is forwarded unchanged.
//     The OEM initialize is deferred from Create to Start (same thread, back to back), because the
//     stream type is only known at Start.
//
// A second alternate display (card=1) carries only the navigation app's turn card, for apps that send no route
// guidance (Waze). Same rules, its own uuid, stream and socket; a phone that refuses it keeps the map.
//
// It never aborts the host: any unexpected layout leaves CarPlay stock and is reported.

#define _GNU_SOURCE
#include <android/log.h>
#include <dlfcn.h>
#include <elf.h>
#include <fcntl.h>
#include <link.h>
#include <pthread.h>
#include <stdarg.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <errno.h>
#include <sys/mman.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/un.h>
#include <time.h>
#include <unistd.h>

#define TAG "ImpulseCpCluster"
#ifndef IMPULSE_DIR
#define IMPULSE_DIR "/data/local/tmp/impulse-carplay-cluster"
#endif
#define FLAG IMPULSE_DIR ".enable"
#define STATUS IMPULSE_DIR "/status.log"
#ifndef IMPULSE_SOCKET
#define IMPULSE_SOCKET "impulse_cp_cluster"  // abstract name, served by Impulse (CarPlayClusterVideoHost)
#endif
#ifndef IMPULSE_CARD_SOCKET
#define IMPULSE_CARD_SOCKET "impulse_cp_card"  // the turn card's stream, served by CarPlayTurnCardHost
#endif

#define STREAM_TYPE_ALT 111u
#define CF_UTF8 0x08000100u

typedef const void* CFRef;

// ---------------------------------------------------------------------------------------------
// Status reporting

static int status_fd = -1;

static long long now_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_BOOTTIME, &ts);
    return (long long)ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}

// One line per fact: "<boot ms> <pid> <text>", to the status file and to logcat (warn: this unit drops
// info-level app logs).
static void report(const char* fmt, ...) {
    char text[512];
    va_list args;
    va_start(args, fmt);
    vsnprintf(text, sizeof text, fmt, args);
    va_end(args);
    __android_log_print(ANDROID_LOG_WARN, TAG, "%s", text);
    if (status_fd >= 0) {
        char line[600];
        int n = snprintf(line, sizeof line, "%lld %d %s\n", now_ms(), (int)getpid(), text);
        if (n > 0) {
            ssize_t ignored = write(status_fd, line, (size_t)(n < (int)sizeof line ? n : (int)sizeof line - 1));
            (void)ignored;
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Config (FLAG file)

static struct {
    long stage, advertise, profile, width_mm, height_mm, fps, show_ui_ms, capture_bytes;
    long safe_left, safe_top, safe_right, safe_bottom;  // insets of the cluster map's safe area, 1920x720 px
    long main_safe_bottom;                              // px of the main screen under Impulse's bottom bar
    int initial_url;
    char uuid[64];
    char url[128];
    long card, card_width, card_height, card_width_mm, card_height_mm;  // the turn card's display, 0 = none
    char card_uuid[64];
    char card_url[128];
} cfg = { .advertise = 1, .width_mm = 292, .height_mm = 110, .fps = 30, .uuid = "b0c5e7d2-6f1a-4c39-8e24-91d7a3f05c68",
    .card_width = 640, .card_height = 240, .card_width_mm = 98, .card_height_mm = 37,
    .card_uuid = "5d2f9a16-3b74-4e0c-a1d8-7c46e2b9035f", .card_url = "maps:/car/instrumentcluster/instructioncard" };

// What is offered to the phone, in the order tried. A refused variant is never tried again in this process.
// main_areas: the main display also declares a safe area above the bottom bar.
static const struct profile { uint32_t width, height; int view_areas, main_areas; } profiles[] = {
    { 1920, 720, 1, 1 }, { 1920, 720, 1, 0 }, { 1920, 720, 0, 0 }, { 1280, 720, 1, 0 },
};
#define PROFILE_COUNT ((int)(sizeof profiles / sizeof profiles[0]))

static void config_line(char* line) {
    char* eq = strchr(line, '=');
    if (!eq) return;
    *eq = 0;
    char* value = eq + 1;
    value[strcspn(value, "\r\n")] = 0;
    long number = strtol(value, NULL, 10);
    if (!strcmp(line, "stage")) cfg.stage = number;
    else if (!strcmp(line, "advertise")) cfg.advertise = number;
    else if (!strcmp(line, "profile")) cfg.profile = number;
    else if (!strcmp(line, "width_mm")) cfg.width_mm = number;
    else if (!strcmp(line, "height_mm")) cfg.height_mm = number;
    else if (!strcmp(line, "fps")) cfg.fps = number;
    else if (!strcmp(line, "show_ui_ms")) cfg.show_ui_ms = number;
    else if (!strcmp(line, "capture_bytes")) cfg.capture_bytes = number;
    else if (!strcmp(line, "safe_left")) cfg.safe_left = number;
    else if (!strcmp(line, "safe_top")) cfg.safe_top = number;
    else if (!strcmp(line, "safe_right")) cfg.safe_right = number;
    else if (!strcmp(line, "safe_bottom")) cfg.safe_bottom = number;
    else if (!strcmp(line, "main_safe_bottom")) cfg.main_safe_bottom = number;
    else if (!strcmp(line, "initial_url")) cfg.initial_url = number != 0;
    else if (!strcmp(line, "url")) snprintf(cfg.url, sizeof cfg.url, "%s", value);
    else if (!strcmp(line, "uuid")) snprintf(cfg.uuid, sizeof cfg.uuid, "%s", value);
    else if (!strcmp(line, "card")) cfg.card = number;
    else if (!strcmp(line, "card_width")) cfg.card_width = number;
    else if (!strcmp(line, "card_height")) cfg.card_height = number;
    else if (!strcmp(line, "card_width_mm")) cfg.card_width_mm = number;
    else if (!strcmp(line, "card_height_mm")) cfg.card_height_mm = number;
    else if (!strcmp(line, "card_url")) snprintf(cfg.card_url, sizeof cfg.card_url, "%s", value);
}

static int config_load(void) {
    FILE* f = fopen(FLAG, "re");
    if (!f) return 0;
    char line[256];
    while (fgets(line, sizeof line, f)) config_line(line);
    fclose(f);
    if (cfg.safe_left < 0 || cfg.safe_right < 0 || cfg.safe_left + cfg.safe_right > 1600 || cfg.safe_top < 0 ||
        cfg.safe_bottom < 0 || cfg.safe_top + cfg.safe_bottom > 500 || cfg.main_safe_bottom < 0 ||
        cfg.main_safe_bottom > 300) return 0;
    if (cfg.card && (cfg.card_width < 64 || cfg.card_width > 1920 || cfg.card_height < 64 || cfg.card_height > 1080 ||
        cfg.card_width_mm < 1 || cfg.card_width_mm > 2000 || cfg.card_height_mm < 1 || cfg.card_height_mm > 2000 ||
        !cfg.card_url[0])) cfg.card = 0;  // a bad card never costs the map
    return cfg.profile >= 0 && cfg.profile < PROFILE_COUNT && cfg.width_mm > 0 && cfg.width_mm < 2000 && cfg.height_mm > 0 && cfg.height_mm < 2000 &&
        cfg.fps >= 1 && cfg.fps <= 60 && cfg.uuid[0];
}

// ---------------------------------------------------------------------------------------------
// OEM API (resolved by name; every one is required)

// One entry of the display's viewAreas/safeAreas (20 bytes, read by AirPlayInfoArrayAddScreenDisplayWithViewAreas).
struct view_area { uint32_t height, width, x, y; uint8_t transition; };

static struct {
    CFRef (*string_create)(CFRef, const char*, uint32_t);
    uint8_t (*string_get)(CFRef, char*, long, uint32_t);
    unsigned long (*type_id)(CFRef);
    unsigned long (*array_type)(void);
    unsigned long (*string_type)(void);
    void* (*array_create)(CFRef, long, const void*);
    void (*array_append)(void*, CFRef);
    long (*array_count)(CFRef);
    CFRef (*array_get)(CFRef, long);
    CFRef (*retain)(CFRef);
    void (*release)(CFRef);
    CFRef (*dict_get)(CFRef, CFRef);
    int64_t (*dict_int)(CFRef, CFRef, int32_t*);
    void (*dict_set)(void*, CFRef, CFRef);
    unsigned long (*dict_type)(void);
    const void* array_callbacks;
    int32_t (*add_alt_areas)(void**, CFRef, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t initial_area,
        uint32_t adjacent_count, const uint32_t* adjacent, uint32_t area_count, const struct view_area* areas,
        const struct view_area* safe_areas, const uint8_t*, const uint8_t*, uint32_t, CFRef);
    int32_t (*add_alt)(void**, CFRef, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, const uint8_t*,
        const uint8_t*, uint32_t, CFRef);
    uint8_t (*has_alt)(CFRef);
    uint8_t (*has_areas)(CFRef);
    uint8_t (*has_siri)(CFRef);
    uint8_t (*has_context)(CFRef);
    long (*copy_alt_urls)(CFRef, CFRef*);
    int32_t (*show_ui)(CFRef, CFRef, CFRef, void*, void*);
    int32_t (*force_key_frame)(CFRef, CFRef, void*, void*);
    const uint8_t* supports_alt;   // gSupportsAltScreen
    void* const* session;          // gAirPlaySession
} oem;

static CFRef cf_uuid, cf_url, cf_card_uuid, cf_card_url, cf_alt_screen, cf_view_areas, cf_features, cf_alt_urls;
static CFRef cf_width, cf_height, cf_initial_area, cf_adjacent;

static int oem_resolve(void* stack, void* airplay, void* core) {
    struct { void** out; void* lib; const char* name; } need[] = {
        { (void**)&oem.string_create, core, "CFStringCreateWithCString" },
        { (void**)&oem.string_get, core, "CFStringGetCString" },
        { (void**)&oem.type_id, core, "CFGetTypeID" },
        { (void**)&oem.array_type, core, "CFArrayGetTypeID" },
        { (void**)&oem.string_type, core, "CFStringGetTypeID" },
        { (void**)&oem.array_create, core, "CFArrayCreateMutable" },
        { (void**)&oem.array_append, core, "CFArrayAppendValue" },
        { (void**)&oem.array_count, core, "CFArrayGetCount" },
        { (void**)&oem.array_get, core, "CFArrayGetValueAtIndex" },
        { (void**)&oem.retain, core, "CFRetain" },
        { (void**)&oem.release, core, "CFRelease" },
        { (void**)&oem.dict_get, core, "CFDictionaryGetValue" },
        { (void**)&oem.dict_int, core, "CFDictionaryGetInt64" },
        { (void**)&oem.dict_set, core, "CFDictionarySetValue" },
        { (void**)&oem.dict_type, core, "CFDictionaryGetTypeID" },
        { (void**)&oem.array_callbacks, core, "kCFLArrayCallBacksCFLTypes" },
        { (void**)&oem.add_alt, airplay, "AirPlayInfoArrayAddAltScreenDisplay" },
        { (void**)&oem.add_alt_areas, airplay, "AirPlayInfoArrayAddAltScreenDisplayWithViewAreas" },
        { (void**)&oem.has_areas, airplay, "AirPlayReceiverSessionHasFeatureViewAreas" },
        { (void**)&oem.has_siri, airplay, "AirPlayReceiverSessionHasFeatureEnhancedSiri" },
        { (void**)&oem.has_context, airplay, "AirPlayReceiverSessionHasFeatureUIContext" },
        { (void**)&oem.has_alt, airplay, "AirPlayReceiverSessionHasFeatureAltScreen" },
        { (void**)&oem.copy_alt_urls, airplay, "AirPlayReceiverSessionCopyAltScreenURLs" },
        { (void**)&oem.show_ui, airplay, "AirPlayReceiverSessionShowUI" },
        { (void**)&oem.force_key_frame, airplay, "AirPlayReceiverSessionForceKeyFrame" },
        { (void**)&oem.supports_alt, stack, "gSupportsAltScreen" },
        { (void**)&oem.session, stack, "gAirPlaySession" },
    };
    int ok = 1;
    for (size_t i = 0; i < sizeof need / sizeof need[0]; i++) {
        *need[i].out = need[i].lib ? dlsym(need[i].lib, need[i].name) : NULL;
        if (!*need[i].out) { report("api missing %s", need[i].name); ok = 0; }
    }
    return ok;
}

// ---------------------------------------------------------------------------------------------
// Hook 1: receiver properties

typedef CFRef (*copy_property_fn)(void*, CFRef, CFRef, int32_t*, void*);
static copy_property_fn oem_copy_property;

static pthread_mutex_t offer_lock = PTHREAD_MUTEX_INITIALIZER;
static struct {
    int profile;             // current variant; PROFILE_COUNT = every variant refused, advertise nothing
    int listed;              // the display was listed and no main screen has started since
    int card_refused;        // the turn card's display is left out for the rest of this process
    int card_listed;         // this session's list has the turn card's display
    int short_sessions;      // consecutive sessions whose main screen stopped quickly
    long long enabled_ms;    // when this session's enabledFeatures got altScreen (0 = not in this session)
    long long main_start_ms;
} offer;

static void offer_refused_locked(const char* why) {
    if (offer.card_listed) {  // the newest part goes first: the same variant is tried again without the card
        report("variant %d with the turn card refused (%s), next without the card", offer.profile, why);
        offer.card_refused = 1;
        offer.card_listed = offer.listed = offer.short_sessions = 0;
        return;
    }
    report("variant %d refused (%s)%s", offer.profile, why,
        offer.profile + 1 < PROFILE_COUNT ? ", next one" : ", nothing left: CarPlay is stock from now on");
    offer.profile++;
    offer.listed = 0;
    offer.short_sessions = 0;
}

static void cf_describe(CFRef value, char* out, size_t size) {
    out[0] = 0;
    if (!value) { snprintf(out, size, "none"); return; }
    if (oem.type_id(value) == oem.string_type()) { oem.string_get(value, out, (long)size, CF_UTF8); return; }
    if (oem.type_id(value) == oem.array_type()) {
        long count = oem.array_count(value);
        size_t used = 0;
        for (long i = 0; i < count && i < 24 && used + 2 < size; i++) {
            CFRef item = oem.array_get(value, i);
            char text[120] = "?";
            if (item && oem.type_id(item) == oem.string_type()) oem.string_get(item, text, sizeof text, CF_UTF8);
            int n = snprintf(out + used, size - used, "%s%s", i ? "," : "", text);
            if (n < 0) break;
            used += (size_t)n;
        }
        if (!count) snprintf(out, size, "[]");
        return;
    }
    if (oem.type_id(value) == oem.dict_type()) {
        snprintf(out, size, "dict viewAreas=%d altScreen=%d", !!oem.dict_get(value, cf_view_areas),
            !!oem.dict_get(value, cf_alt_screen));
        return;
    }
    snprintf(out, size, "type %lu", oem.type_id(value));
}

static CFRef on_enabled_features(CFRef value, int32_t* err) {
    char text[200];
    cf_describe(value, text, sizeof text);
    CFRef session = *oem.session;
    config_load();  // Impulse may have rewritten the insets since the last session
    pthread_mutex_lock(&offer_lock);
    if (offer.listed) offer_refused_locked("no main screen after the display was listed");
    int profile = offer.profile;
    int add = cfg.advertise && profile < PROFILE_COUNT;
    offer.enabled_ms = add ? now_ms() : 0;
    offer.card_listed = 0;
    pthread_mutex_unlock(&offer_lock);
    report("enabledFeatures: oem=[%s] phone areas=%d siri=%d alt=%d context=%d, variant %d%s", text,
        session ? oem.has_areas(session) : -1, session ? oem.has_siri(session) : -1,
        session ? oem.has_alt(session) : -1, session ? oem.has_context(session) : -1, profile,
        add ? "" : " (nothing added)");
    if (!add) return value;
    if (!value) {
        value = oem.array_create(NULL, 0, oem.array_callbacks);
        if (!value) return NULL;
        if (err) *err = 0;
    } else if (oem.type_id(value) != oem.array_type()) {
        return value;
    }
    oem.array_append((void*)value, cf_alt_screen);
    if (profiles[profile].view_areas && !strstr(text, "viewAreas")) oem.array_append((void*)value, cf_view_areas);
    cf_describe(value, text, sizeof text);
    report("enabledFeatures: answered [%s]", text);
    return value;
}

// Gives the OEM's main display one view area whose safe area ends above the bottom bar: the phone keeps its
// icons and cards there and still draws the map behind the bar. Video size and touch stay as they are.
static void main_safe_area(void* main) {
    int32_t err = 0;
    int64_t width = oem.dict_int(main, cf_width, &err), height = oem.dict_int(main, cf_height, &err);
    if (cfg.main_safe_bottom <= 0 || width < 320 || width > 4096 || height <= cfg.main_safe_bottom + 200 ||
        height > 4096 || oem.dict_get(main, cf_view_areas)) {
        report("main display %lldx%lld: safe area not set (bottom=%ld)", (long long)width, (long long)height,
            cfg.main_safe_bottom);
        return;
    }
    const struct view_area area = { (uint32_t)height, (uint32_t)width, 0, 0, 0 };
    struct view_area safe = area;
    safe.height -= (uint32_t)cfg.main_safe_bottom;
    const uint32_t adjacent = 0;
    void* built = NULL;  // the OEM builder makes the view-area entries; only those are copied over
    int32_t rc = oem.add_alt_areas(&built, cf_uuid, 30, area.width, area.height, 1, 1, 0, 0, &adjacent, 1, &area,
        &safe, NULL, NULL, 0, NULL);
    CFRef source = !rc && built && oem.array_count(built) == 1 ? oem.array_get(built, 0) : NULL;
    int copied = 0;
    const CFRef keys[] = { cf_view_areas, cf_initial_area, cf_adjacent };
    for (size_t i = 0; source && i < sizeof keys / sizeof keys[0]; i++) {
        CFRef item = oem.dict_get(source, keys[i]);
        if (item) { oem.dict_set(main, keys[i], item); copied++; }
    }
    if (built) oem.release(built);
    report("main display %lldx%lld: safe height %u, rc=%d copied=%d", (long long)width, (long long)height, safe.height,
        rc, copied);
}

static void on_displays(CFRef value) {
    if (!value || oem.type_id(value) != oem.array_type()) {
        report("displays: OEM returned %s, not touched", value ? "a non-array" : "nothing");
        return;
    }
    long long now = now_ms();
    pthread_mutex_lock(&offer_lock);
    int profile = offer.profile;
    int add = profile < PROFILE_COUNT && offer.enabled_ms && now - offer.enabled_ms < 10000;
    int card = add && cfg.card && !offer.card_refused && profiles[profile].view_areas;
    if (add) offer.listed = 1;
    offer.card_listed = card;
    pthread_mutex_unlock(&offer_lock);
    long before = oem.array_count(value);
    if (!add) { report("displays: count=%ld, not added (feature not enabled in this session)", before); return; }

    if (profiles[profile].main_areas && before == 1) {
        CFRef main = oem.array_get(value, 0);
        if (main && oem.type_id(main) == oem.dict_type()) main_safe_area((void*)main);
    }

    // The OEM handler builds this array on every call, so appending to it changes no shared state.
    const struct profile* p = &profiles[profile];
    void* array = (void*)value;
    CFRef url = cfg.initial_url ? cf_url : NULL;
    int32_t rc;
    if (p->view_areas) {
        const struct view_area area = { p->height, p->width, 0, 0, 0 };
        struct view_area safe = area;
        if (p->width == 1920 && p->height == 720) {
            safe.x = (uint32_t)cfg.safe_left;
            safe.y = (uint32_t)cfg.safe_top;
            safe.width -= (uint32_t)(cfg.safe_left + cfg.safe_right);
            safe.height -= (uint32_t)(cfg.safe_top + cfg.safe_bottom);
        }
        const uint32_t adjacent = 0;
        rc = oem.add_alt_areas(&array, cf_uuid, (uint32_t)cfg.fps, p->width, p->height, (uint32_t)cfg.width_mm,
            (uint32_t)cfg.height_mm, 0, 0, &adjacent, 1, &area, &safe, NULL, NULL, 0, url);
    } else {
        rc = oem.add_alt(&array, cf_uuid, (uint32_t)cfg.fps, p->width, p->height, (uint32_t)cfg.width_mm,
            (uint32_t)cfg.height_mm, NULL, NULL, 0, url);
    }
    report("displays: variant %d rc=%d count=%ld->%ld %ux%u areas=%d", profile, rc, before, oem.array_count(value),
        p->width, p->height, p->view_areas);
    if (rc || !card) return;
    const struct view_area area = { (uint32_t)cfg.card_height, (uint32_t)cfg.card_width, 0, 0, 0 };
    const uint32_t adjacent = 0;
    rc = oem.add_alt_areas(&array, cf_card_uuid, (uint32_t)cfg.fps, area.width, area.height, (uint32_t)cfg.card_width_mm,
        (uint32_t)cfg.card_height_mm, 0, 0, &adjacent, 1, &area, &area, NULL, NULL, 0, cf_card_url);
    report("displays: turn card rc=%d count=%ld %ux%u %ldx%ldmm", rc, oem.array_count(value), area.width, area.height,
        cfg.card_width_mm, cfg.card_height_mm);
}

static CFRef hooked_copy_property(void* server, CFRef property, CFRef qualifier, int32_t* err, void* ctx) {
    CFRef value = oem_copy_property(server, property, qualifier, err, ctx);
    char name[32];
    if (!property || !oem.string_get(property, name, sizeof name, CF_UTF8)) return value;
    if (!strcmp(name, "displays")) on_displays(value);
    else if (!strcmp(name, "enabledFeatures")) value = on_enabled_features(value, err);
    return value;
}

// Read-only: logs what the phone declares in its requests (SETUP features, /info URLs).
typedef CFRef (*plist_fn)(const void*, size_t, int32_t*, void*);
static plist_fn oem_plist;

static CFRef hooked_plist(const void* data, size_t size, int32_t* err, void* extra) {
    CFRef value = oem_plist(data, size, err, extra);
    if (value && oem.type_id(value) == oem.dict_type()) {
        const struct { CFRef key; const char* name; } wanted[] = { { cf_features, "features" }, { cf_alt_urls, "altScreenURLs" } };
        for (size_t i = 0; i < sizeof wanted / sizeof wanted[0]; i++) {
            CFRef item = oem.dict_get(value, wanted[i].key);
            char text[400];
            if (!item) continue;
            cf_describe(item, text, sizeof text);
            report("phone %s: [%s]", wanted[i].name, text);
        }
    }
    return value;
}

// ---------------------------------------------------------------------------------------------
// Hook 2: screen streams

struct video_callbacks {
    int32_t (*initialize)(void*);
    void (*finalize)(void*);
    void (*set_width_height)(const void*, uint32_t, uint32_t);
    int32_t (*start)(void*, uint32_t, CFRef);
    void (*stop)(void*);
    int32_t (*set_avcc)(const void*, const uint8_t*, size_t);
    int32_t (*process_data)(void*, const uint8_t*, size_t, uint64_t, CFRef, void (*)(void*), void*);
};
static struct video_callbacks oem_video;

enum { KIND_NONE, KIND_PENDING, KIND_MAIN, KIND_ALT, KIND_CARD };
struct stream { const void* ref; int kind; };
static struct stream streams[8];
static pthread_mutex_t streams_lock = PTHREAD_MUTEX_INITIALIZER;

static int stream_kind(const void* ref) {
    int kind = KIND_NONE;
    pthread_mutex_lock(&streams_lock);
    for (size_t i = 0; i < sizeof streams / sizeof streams[0]; i++)
        if (streams[i].ref == ref) kind = streams[i].kind;
    pthread_mutex_unlock(&streams_lock);
    return kind;
}

// Sets or adds the entry; KIND_NONE removes it. Returns 0 when the table is full.
static int stream_set(const void* ref, int kind) {
    int done = kind == KIND_NONE;
    struct stream* empty = NULL;
    pthread_mutex_lock(&streams_lock);
    for (size_t i = 0; i < sizeof streams / sizeof streams[0]; i++) {
        if (streams[i].ref == ref) {
            streams[i].kind = kind;
            if (kind == KIND_NONE) streams[i].ref = NULL;
            done = 1;
            empty = NULL;
            break;
        }
        if (!streams[i].ref && !empty) empty = &streams[i];
    }
    if (!done && empty) { empty->ref = ref; empty->kind = kind; done = 1; }
    pthread_mutex_unlock(&streams_lock);
    return done;
}

// ---- Forwarding to Impulse (stage 3). Frames: 12-byte big-endian header (magic, type, length), payload.
// The screen thread only ever does a short, bounded send; everything else runs on control_thread.
#define MSG_MAGIC 0x4943504Du  // "ICPM"
enum { MSG_CONFIG = 1, MSG_FRAME = 2, MSG_STOP = 3 };

// One alternate display: its stream (one at a time, data callbacks on its own screen thread) and its link.
struct channel {
    const char* name;
    const char* socket;
    const char* capture;
    CFRef* uuid;
    CFRef* url;
    // The stream.
    atomic_int active;
    uint64_t frames, bytes;
    long long started_ms, window_ms;
    uint64_t window_frames, window_bytes;
    int nal_length;
    int capture_fd;
    long captured;
    int avcc_logs, key_logs;
    // The link, under lock.
    pthread_mutex_t lock;
    int fd;
    int config_sent, wait_idr;
    uint32_t width, height;
    size_t avcc_size;
    uint8_t avcc[512];
    uint64_t sent, dropped;
};
static struct channel channels[2] = {
    { .name = "alt", .socket = IMPULSE_SOCKET, .capture = IMPULSE_DIR "/alt.h264", .uuid = &cf_uuid, .url = &cf_url,
      .capture_fd = -1, .lock = PTHREAD_MUTEX_INITIALIZER, .fd = -1 },
    { .name = "card", .socket = IMPULSE_CARD_SOCKET, .capture = IMPULSE_DIR "/card.h264", .uuid = &cf_card_uuid,
      .url = &cf_card_url, .capture_fd = -1, .lock = PTHREAD_MUTEX_INITIALIZER, .fd = -1 },
};

static struct channel* channel_of(int kind) {
    return kind == KIND_ALT ? &channels[0] : kind == KIND_CARD ? &channels[1] : NULL;
}
static int any_active(void) { return atomic_load(&channels[0].active) || atomic_load(&channels[1].active); }

static void put32(uint8_t* p, uint32_t v) { p[0] = (uint8_t)(v >> 24); p[1] = (uint8_t)(v >> 16); p[2] = (uint8_t)(v >> 8); p[3] = (uint8_t)v; }

// Sends a whole message or closes the connection (a partial message would break the framing). The socket has
// a send timeout, so a stuck reader costs the screen thread at most that long, once.
static int out_send_locked(struct channel* c, uint32_t type, const uint8_t* head, size_t head_size, const uint8_t* data, size_t size) {
    uint8_t header[12];
    put32(header, MSG_MAGIC);
    put32(header + 4, type);
    put32(header + 8, (uint32_t)(head_size + size));
    const struct { const uint8_t* p; size_t n; } parts[] = { { header, sizeof header }, { head, head_size }, { data, size } };
    for (size_t i = 0; i < 3; i++) {
        size_t done = 0;
        while (done < parts[i].n) {
            ssize_t n = send(c->fd, parts[i].p + done, parts[i].n - done, MSG_NOSIGNAL);
            if (n > 0) { done += (size_t)n; continue; }
            if (n < 0 && errno == EINTR) continue;
            report("%s link closed (send errno=%d sent=%llu)", c->name, errno, (unsigned long long)c->sent);
            shutdown(c->fd, SHUT_RDWR);  // control_thread closes it
            c->config_sent = 0;
            return 0;
        }
    }
    return 1;
}

static void out_config_locked(struct channel* c) {
    if (c->fd < 0 || !c->avcc_size || !c->width) return;
    uint8_t head[8];
    put32(head, c->width);
    put32(head + 4, c->height);
    c->config_sent = out_send_locked(c, MSG_CONFIG, head, sizeof head, c->avcc, c->avcc_size);
    c->wait_idr = 1;
}

static int has_idr(const uint8_t* data, size_t size, int nal_length) {
    size_t pos = 0;
    while (nal_length >= 1 && pos + (size_t)nal_length < size) {
        size_t length = 0;
        for (int i = 0; i < nal_length; i++) length = length << 8 | data[pos++];
        if (!length || length > size - pos) return 0;
        if ((data[pos] & 0x1f) == 5) return 1;
        pos += length;
    }
    return 0;
}

static void out_frame(struct channel* c, const uint8_t* data, size_t size, uint64_t ticks, int nal_length) {
    pthread_mutex_lock(&c->lock);
    if (c->fd >= 0 && c->config_sent) {
        if (c->wait_idr && has_idr(data, size, nal_length)) c->wait_idr = 0;
        if (c->wait_idr) {
            c->dropped++;
        } else {
            uint8_t head[8];
            put32(head, (uint32_t)(ticks >> 32));
            put32(head + 4, (uint32_t)ticks);
            if (out_send_locked(c, MSG_FRAME, head, sizeof head, data, size)) c->sent++;
        }
    }
    pthread_mutex_unlock(&c->lock);
}

static void out_stop(struct channel* c) {
    pthread_mutex_lock(&c->lock);
    if (c->fd >= 0 && c->config_sent) out_send_locked(c, MSG_STOP, NULL, 0, NULL, 0);
    c->config_sent = 0;
    c->avcc_size = 0;
    pthread_mutex_unlock(&c->lock);
}

static void request_key_frame(struct channel* c, const char* why) {
    CFRef session = *oem.session;
    if (!session) return;
    oem.retain(session);
    int32_t rc = oem.force_key_frame(session, *c->uuid, NULL, NULL);
    oem.release(session);
    if (c->key_logs++ < 20) report("%s key frame requested (%s) rc=%d", c->name, why, rc);
}

// The main screen's decoder is recreated every time the CarPlay activity comes back, and the phone does not
// know: it then shows grey and partial pictures until the next full frame (car, 12-01 19:49). Ask for one
// after every attach; the decoder is not ready at once, so more than once.
static CFRef main_uuid;  // retained; replaced at each main start
static pthread_mutex_t main_lock = PTHREAD_MUTEX_INITIALIZER;
static atomic_int main_attach;
static uintptr_t (*oem_screen_init)(void*);

static void* main_refresh_thread(void* arg) {
    int generation = (int)(intptr_t)arg;
    const int waits_ms[] = { 300, 700, 1500 };
    for (size_t i = 0; i < sizeof waits_ms / sizeof waits_ms[0]; i++) {
        usleep((useconds_t)waits_ms[i] * 1000);
        if (atomic_load(&main_attach) != generation) return NULL;
        CFRef session = *oem.session;
        pthread_mutex_lock(&main_lock);
        CFRef uuid = main_uuid ? oem.retain(main_uuid) : NULL;
        pthread_mutex_unlock(&main_lock);
        if (session && uuid) {
            oem.retain(session);
            int32_t rc = oem.force_key_frame(session, uuid, NULL, NULL);
            oem.release(session);
            static int logged;
            if (logged++ < 30) report("main key frame requested after attach rc=%d", rc);
        }
        if (uuid) oem.release(uuid);
    }
    return NULL;
}

static uintptr_t hooked_screen_init(void* window) {
    uintptr_t result = oem_screen_init(window);
    int generation = atomic_fetch_add(&main_attach, 1) + 1;
    if (window) {
        pthread_t thread;
        if (!pthread_create(&thread, NULL, main_refresh_thread, (void*)(intptr_t)generation)) pthread_detach(thread);
    }
    return result;
}

// Connects to Impulse while the phone streams, then reads its one-byte commands ('K' = key frame).
static void* control_thread(void* arg) {
    struct channel* c = arg;
    struct sockaddr_un address;
    memset(&address, 0, sizeof address);
    address.sun_family = AF_UNIX;
    strcpy(address.sun_path + 1, c->socket);
    socklen_t length = (socklen_t)(offsetof(struct sockaddr_un, sun_path) + 1 + strlen(c->socket));
    for (;;) {
        if (!atomic_load(&c->active)) { usleep(300000); continue; }
        int fd = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
        if (fd < 0 || connect(fd, (struct sockaddr*)&address, length)) {
            if (fd >= 0) close(fd);
            usleep(1000000);
            continue;
        }
        int buffer = 1 << 20;
        setsockopt(fd, SOL_SOCKET, SO_SNDBUF, &buffer, sizeof buffer);
        struct timeval timeout = { 0, 100000 };
        setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &timeout, sizeof timeout);
        pthread_mutex_lock(&c->lock);
        c->fd = fd;
        c->sent = c->dropped = 0;
        out_config_locked(c);
        pthread_mutex_unlock(&c->lock);
        report("%s link open", c->name);
        request_key_frame(c, "link");
        uint8_t command[16];
        ssize_t n;
        while ((n = read(fd, command, sizeof command)) > 0 || (n < 0 && errno == EINTR)) {
            for (ssize_t i = 0; i < n; i++) if (command[i] == 'K') { request_key_frame(c, "Impulse"); break; }
        }
        pthread_mutex_lock(&c->lock);
        report("%s link ended sent=%llu dropped=%llu", c->name, (unsigned long long)c->sent, (unsigned long long)c->dropped);
        c->fd = -1;
        c->config_sent = 0;
        pthread_mutex_unlock(&c->lock);
        close(fd);
        usleep(500000);
    }
    return NULL;
}

static void capture_write(struct channel* c, const uint8_t* data, size_t size) {
    if (c->capture_fd < 0) return;
    if (c->captured + (long)size > cfg.capture_bytes || write(c->capture_fd, data, size) != (ssize_t)size) {
        close(c->capture_fd);
        c->capture_fd = -1;
        report("%s capture closed after %ld bytes", c->name, c->captured);
        return;
    }
    c->captured += (long)size;
}

static void capture_nal(struct channel* c, const uint8_t* nal, size_t size) {
    static const uint8_t start_code[4] = { 0, 0, 0, 1 };
    capture_write(c, start_code, sizeof start_code);
    capture_write(c, nal, size);
}

static void report_hex(const char* what, const uint8_t* data, size_t size) {
    char hex[3 * 40 + 1];
    size_t n = size < 40 ? size : 40;
    for (size_t i = 0; i < n; i++) snprintf(hex + 3 * i, 4, "%02x ", data[i]);
    hex[n ? 3 * n - 1 : 0] = 0;
    report("%s size=%zu %s", what, size, hex);
}

// Writes the avcC's SPS and PPS to the capture and reads the NAL length size.
static void alt_avcc(struct channel* c, const uint8_t* data, size_t size) {
    if (c->avcc_logs++ < 10) report_hex(c->name[0] == 'c' ? "card avcc" : "alt avcc", data, size);
    if (size < 7) return;
    c->nal_length = (data[4] & 3) + 1;
    if (cfg.stage >= 3 && size <= sizeof c->avcc) {
        pthread_mutex_lock(&c->lock);
        // The phone repeats the same avcC with every key frame: forward only a change, or each key frame
        // Impulse asks for would restart its decoder, which asks for another (car, 11-30 20:48).
        int same = c->config_sent && c->avcc_size == size && !memcmp(c->avcc, data, size);
        memcpy(c->avcc, data, size);
        c->avcc_size = size;
        if (!same) out_config_locked(c);
        pthread_mutex_unlock(&c->lock);
    }
    size_t pos = 6;
    for (int set = 0; set < 2; set++) {
        int count = set == 0 ? data[5] & 0x1f : (pos < size ? data[pos++] : 0);
        for (int i = 0; i < count && pos + 2 <= size; i++) {
            size_t length = (size_t)data[pos] << 8 | data[pos + 1];
            pos += 2;
            if (pos + length > size) return;
            capture_nal(c, data + pos, length);
            pos += length;
        }
    }
}

static void alt_data(struct channel* c, const uint8_t* data, size_t size, uint64_t ticks) {
    if (cfg.stage >= 3) out_frame(c, data, size, ticks, c->nal_length);
    c->frames++;
    c->bytes += size;
    c->window_frames++;
    c->window_bytes += size;
    if (c->frames <= 3) {
        report("%s frame %llu ticks=%llu", c->name, (unsigned long long)c->frames, (unsigned long long)ticks);
        report_hex("data", data, size);
    }
    if (c->capture_fd >= 0 && c->nal_length >= 1 && c->nal_length <= 4) {
        size_t pos = 0;
        while (pos + (size_t)c->nal_length <= size) {
            size_t length = 0;
            for (int i = 0; i < c->nal_length; i++) length = length << 8 | data[pos++];
            if (length == 0 || length > size - pos) break;
            capture_nal(c, data + pos, length);
            pos += length;
        }
    }
    long long now = now_ms();
    if (now - c->window_ms >= 10000) {
        report("%s stats frames=%llu bytes=%llu fps=%.1f kbps=%llu", c->name, (unsigned long long)c->frames,
            (unsigned long long)c->bytes, c->window_frames * 1000.0 / (double)(now - c->window_ms),
            (unsigned long long)(c->window_bytes * 8 / (uint64_t)(now - c->window_ms)));
        c->window_ms = now;
        c->window_frames = c->window_bytes = 0;
    }
}

static void report_phone_urls(CFRef session) {
    CFRef urls = NULL;
    long count = oem.copy_alt_urls(session, &urls);
    report("phone alt_feature=%d alt_urls=%ld", oem.has_alt(session), count);
    if (!urls) return;
    for (long i = 0; i < count && i < 12; i++) {
        CFRef item = oem.array_get(urls, i);
        char text[160];
        if (item && oem.type_id(item) == oem.string_type() && oem.string_get(item, text, sizeof text, CF_UTF8))
            report("phone alt_url %s", text);
    }
    oem.release(urls);
}

// After the main screen starts: report what the phone supports and, when configured, ask it to show
// each alternate display's page if it has not started that stream by itself.
static atomic_int prompt_generation;

static void* prompt_thread(void* arg) {
    int generation = (int)(intptr_t)arg;
    for (int attempt = 1; attempt <= 3; attempt++) {
        usleep((useconds_t)cfg.show_ui_ms * 1000);
        CFRef session = *oem.session;
        if (atomic_load(&prompt_generation) != generation || !session) return NULL;
        oem.retain(session);
        if (attempt == 1) report_phone_urls(session);
        int missing = 0;
        for (size_t i = 0; i < sizeof channels / sizeof channels[0]; i++) {
            struct channel* c = &channels[i];
            if (atomic_load(&c->active) || !*c->url || !offer.enabled_ms || (i && !offer.card_listed)) continue;
            missing = 1;
            int32_t rc = oem.show_ui(session, *c->uuid, *c->url, NULL, NULL);
            report("%s showUI attempt=%d rc=%d", c->name, attempt, rc);
        }
        oem.release(session);
        if (!missing) return NULL;
    }
    return NULL;
}

static int32_t hooked_initialize(void* stream) {
    if (stream_set(stream, KIND_PENDING)) return 0;  // OEM initialize runs at Start, when the type is known
    report("stream table full, OEM initialize now");
    return oem_video.initialize(stream);
}

static int32_t hooked_start(void* stream, uint32_t type, CFRef uuid) {
    char text[64] = "?";
    if (uuid && oem.type_id(uuid) == oem.string_type()) oem.string_get(uuid, text, sizeof text, CF_UTF8);
    report("stream start ref=%p type=%u uuid=%s", stream, type, text);
    if (type == STREAM_TYPE_ALT) {
        int kind = !strcasecmp(text, cfg.card_uuid) ? KIND_CARD : KIND_ALT;
        struct channel* c = channel_of(kind);
        if (!stream_set(stream, kind)) return -6705;
        c->frames = c->bytes = c->window_frames = c->window_bytes = 0;
        c->started_ms = c->window_ms = now_ms();
        c->nal_length = 4;
        if (cfg.capture_bytes > 0 && c->capture_fd < 0) {
            c->capture_fd = open(c->capture, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0644);
            c->captured = 0;
        }
        atomic_store(&c->active, 1);
        return 0;
    }
    if (stream_kind(stream) == KIND_PENDING) {
        int32_t rc = oem_video.initialize(stream);
        if (rc) {
            // Never initialized in the OEM layer: keep it pending so stop and finalize stay away from it.
            report("OEM initialize rc=%d", rc);
            return rc;
        }
        stream_set(stream, KIND_MAIN);
    }
    int32_t rc = oem_video.start(stream, type, uuid);
    if (uuid) {
        pthread_mutex_lock(&main_lock);
        if (main_uuid) oem.release(main_uuid);
        main_uuid = oem.retain(uuid);
        pthread_mutex_unlock(&main_lock);
    }
    pthread_mutex_lock(&offer_lock);
    if (offer.listed) report("variant %d: main screen started, session accepted", offer.profile);
    offer.listed = 0;
    offer.main_start_ms = offer.enabled_ms ? now_ms() : 0;
    pthread_mutex_unlock(&offer_lock);
    if (cfg.show_ui_ms > 0 && offer.enabled_ms) {
        int generation = atomic_fetch_add(&prompt_generation, 1) + 1;
        pthread_t thread;
        if (!pthread_create(&thread, NULL, prompt_thread, (void*)(intptr_t)generation)) pthread_detach(thread);
    }
    return rc;
}

static void hooked_set_width_height(const void* stream, uint32_t width, uint32_t height) {
    int kind = stream_kind(stream);
    struct channel* c = channel_of(kind);
    if (c) {
        pthread_mutex_lock(&c->lock);
        c->width = width;
        c->height = height;
        pthread_mutex_unlock(&c->lock);
    }
    else if (kind != KIND_PENDING) oem_video.set_width_height(stream, width, height);
}

static void hooked_stop(void* stream) {
    int kind = stream_kind(stream);
    struct channel* c = channel_of(kind);
    if (c) {
        atomic_store(&c->active, 0);
        if (cfg.stage >= 3) out_stop(c);
        report("%s stop frames=%llu bytes=%llu after_ms=%lld", c->name, (unsigned long long)c->frames,
            (unsigned long long)c->bytes, now_ms() - c->started_ms);
    } else if (kind != KIND_PENDING) {
        pthread_mutex_lock(&offer_lock);
        long long lived = offer.main_start_ms ? now_ms() - offer.main_start_ms : -1;
        offer.main_start_ms = 0;
        // The phone may restart its main screen at once inside a healthy session (21 ms, car 11-30 21:03).
        if (any_active()) lived = -1;
        if (lived >= 0 && lived < 15000) {
            if (++offer.short_sessions >= 2) offer_refused_locked("two short sessions");
        } else if (lived >= 0) {
            offer.short_sessions = 0;
        }
        pthread_mutex_unlock(&offer_lock);
        report("main stop ref=%p after_ms=%lld", stream, lived);
        oem_video.stop(stream);
    }
}

static int32_t hooked_set_avcc(const void* stream, const uint8_t* data, size_t size) {
    int kind = stream_kind(stream);
    struct channel* c = channel_of(kind);
    if (c) { alt_avcc(c, data, size); return 0; }
    return kind == KIND_PENDING ? 0 : oem_video.set_avcc(stream, data, size);
}

static int32_t hooked_process_data(void* stream, const uint8_t* data, size_t size, uint64_t ticks, CFRef options,
        void (*completion)(void*), void* ctx) {
    int kind = stream_kind(stream);
    struct channel* c = channel_of(kind);
    if (c) {
        alt_data(c, data, size, ticks);
        if (completion) completion(ctx);  // libAirPlay_ts passes NULL today
        return 0;
    }
    return kind == KIND_PENDING ? 0 : oem_video.process_data(stream, data, size, ticks, options, completion, ctx);
}

static void hooked_finalize(void* stream) {
    int kind = stream_kind(stream);
    stream_set(stream, KIND_NONE);
    struct channel* c = channel_of(kind);
    if (c) {
        atomic_store(&c->active, 0);
        report("%s finalize ref=%p", c->name, stream);
    } else if (kind != KIND_PENDING) {
        oem_video.finalize(stream);
    }
}

// ---------------------------------------------------------------------------------------------
// Installation

static const char* base_name(const char* path) {
    const char* slash = path ? strrchr(path, '/') : NULL;
    return slash ? slash + 1 : (path ? path : "");
}

static int in_module(const void* address, const char* module) {
    Dl_info where;
    memset(&where, 0, sizeof where);
    return address && dladdr(address, &where) && !strcmp(base_name(where.dli_fname), module);
}

struct slot_search { const char* module; const char* symbol; unsigned type; void** slot; };

// Finds a symbol's GLOB_DAT (DT_RELA) or JUMP_SLOT (DT_JMPREL) slot in one module. Dynamic-section pointers
// may be link-time addresses; add the load bias when they are below it.
static int find_slot(struct dl_phdr_info* info, size_t size, void* data) {
    (void)size;
    struct slot_search* want = data;
    if (!info || !info->dlpi_name || strcmp(base_name(info->dlpi_name), want->module)) return 0;
    const ElfW(Dyn)* dyn = NULL;
    for (int i = 0; i < info->dlpi_phnum; i++)
        if (info->dlpi_phdr[i].p_type == PT_DYNAMIC) dyn = (const void*)(info->dlpi_addr + info->dlpi_phdr[i].p_vaddr);
    ElfW(Addr) rela = 0, symtab = 0, strtab = 0;
    size_t relasz = 0, strsz = 0;
    for (const ElfW(Dyn)* d = dyn; d && d->d_tag != DT_NULL; d++) {
        ElfW(Addr) p = d->d_un.d_ptr < info->dlpi_addr ? info->dlpi_addr + d->d_un.d_ptr : d->d_un.d_ptr;
        switch (d->d_tag) {
            case DT_RELA: if (want->type == R_AARCH64_GLOB_DAT) rela = p; break;
            case DT_RELASZ: if (want->type == R_AARCH64_GLOB_DAT) relasz = d->d_un.d_val; break;
            case DT_JMPREL: if (want->type == R_AARCH64_JUMP_SLOT) rela = p; break;
            case DT_PLTRELSZ: if (want->type == R_AARCH64_JUMP_SLOT) relasz = d->d_un.d_val; break;
            case DT_SYMTAB: symtab = p; break;
            case DT_STRTAB: strtab = p; break;
            case DT_STRSZ: strsz = d->d_un.d_val; break;
        }
    }
    if (!rela || !relasz || !symtab || !strtab) return 1;
    const ElfW(Rela)* r = (const ElfW(Rela)*)rela;
    const ElfW(Sym)* syms = (const ElfW(Sym)*)symtab;
    for (size_t i = 0; i < relasz / sizeof *r; i++) {
        if (ELF64_R_TYPE(r[i].r_info) != want->type) continue;
        const ElfW(Sym)* sym = &syms[ELF64_R_SYM(r[i].r_info)];
        if (sym->st_name < strsz && !strcmp((const char*)strtab + sym->st_name, want->symbol))
            want->slot = (void**)(info->dlpi_addr + r[i].r_offset);
    }
    return 1;
}

// The slot lies in GNU_RELRO (read-only after relocation): open its page, store, close it again.
static int relro_store(void** slot, void* value) {
    uintptr_t page_size = (uintptr_t)sysconf(_SC_PAGESIZE);
    void* page = (void*)((uintptr_t)slot & ~(page_size - 1));
    if (mprotect(page, page_size, PROT_READ | PROT_WRITE)) return 0;
    __atomic_store_n(slot, value, __ATOMIC_RELEASE);
    mprotect(page, page_size, PROT_READ);
    return 1;
}

static void install(void) {
    void* stack = dlopen("libcarplaystack.so", RTLD_NOW | RTLD_NOLOAD);
    void* airplay = dlopen("libAirPlay_ts.so", RTLD_NOW | RTLD_NOLOAD);
    void* core = dlopen("libCoreUtils_ts.so", RTLD_NOW | RTLD_NOLOAD);
    if (!stack || !airplay || !core) {
        report("OEM libs not loaded stack=%d airplay=%d core=%d", !!stack, !!airplay, !!core);
        return;
    }
    if (!oem_resolve(stack, airplay, core)) return;

    // Verify everything before changing anything.
    struct slot_search search = { "libcarplaystack.so", "_AirPlayHandleServerCopyProperty", R_AARCH64_GLOB_DAT, NULL };
    dl_iterate_phdr(find_slot, &search);
    void* handler = dlsym(stack, "_AirPlayHandleServerCopyProperty");
    if (!search.slot || !handler || *search.slot != handler) {
        report("property handler slot=%p value=%p expected=%p", (void*)search.slot,
            search.slot ? *search.slot : NULL, handler);
        return;
    }
    struct video_callbacks* table = dlsym(stack, "gVideoCallback");
    if (!table) { report("gVideoCallback missing"); return; }
    void** entries = (void**)table;
    for (size_t i = 0; i < sizeof *table / sizeof(void*); i++) {
        if (!in_module(entries[i], "libcarplaystack.so")) {
            report("gVideoCallback[%zu]=%p is not an OEM function", i, entries[i]);
            return;
        }
    }
    report("verified handler_slot=%p handler=%p video_table=%p", (void*)search.slot, handler, (void*)table);
    if (cfg.stage < 2) { report("done stage=%ld (nothing was changed)", cfg.stage); return; }

    cf_uuid = oem.string_create(NULL, cfg.uuid, CF_UTF8);
    cf_card_uuid = oem.string_create(NULL, cfg.card_uuid, CF_UTF8);
    cf_card_url = cfg.card_url[0] ? oem.string_create(NULL, cfg.card_url, CF_UTF8) : NULL;
    if (!cf_card_uuid || !cf_card_url) offer.card_refused = 1;
    cf_alt_screen = oem.string_create(NULL, "altScreen", CF_UTF8);
    cf_url = cfg.url[0] ? oem.string_create(NULL, cfg.url, CF_UTF8) : NULL;
    cf_view_areas = oem.string_create(NULL, "viewAreas", CF_UTF8);
    cf_features = oem.string_create(NULL, "features", CF_UTF8);
    cf_alt_urls = oem.string_create(NULL, "altScreenURLs", CF_UTF8);
    cf_width = oem.string_create(NULL, "widthPixels", CF_UTF8);
    cf_height = oem.string_create(NULL, "heightPixels", CF_UTF8);
    cf_initial_area = oem.string_create(NULL, "initialViewArea", CF_UTF8);
    cf_adjacent = oem.string_create(NULL, "adjacentViewAreas", CF_UTF8);
    offer.profile = (int)cfg.profile;
    if (!cf_width || !cf_height || !cf_initial_area || !cf_adjacent || !cf_uuid || !cf_alt_screen || !cf_view_areas || !cf_features || !cf_alt_urls || (cfg.url[0] && !cf_url)) { report("string creation failed"); return; }

    // Streams first: an advertised display must never reach the OEM decoder.
    oem_video = *table;
    const struct video_callbacks hooks = { hooked_initialize, hooked_finalize, hooked_set_width_height, hooked_start,
        hooked_stop, hooked_set_avcc, hooked_process_data };
    void* const* hook_entries = (void* const*)&hooks;
    for (size_t i = 0; i < sizeof hooks / sizeof(void*); i++)
        __atomic_store_n(&entries[i], hook_entries[i], __ATOMIC_RELEASE);
    oem_copy_property = (copy_property_fn)handler;
    if (!relro_store(search.slot, (void*)hooked_copy_property)) {
        void* const* stock = (void* const*)&oem_video;
        for (size_t i = 0; i < sizeof oem_video / sizeof(void*); i++)
            __atomic_store_n(&entries[i], stock[i], __ATOMIC_RELEASE);
        report("property slot not writable, streams restored: CarPlay is stock");
        return;
    }
    struct slot_search plist = { "libAirPlay_ts.so", "CFBinaryPlistV0CreateWithData", R_AARCH64_JUMP_SLOT, NULL };
    dl_iterate_phdr(find_slot, &plist);
    void* parser = dlsym(core, "CFBinaryPlistV0CreateWithData");
    int logs = 0;
    if (plist.slot && parser && *plist.slot == parser) {
        oem_plist = (plist_fn)parser;
        logs = relro_store(plist.slot, (void*)hooked_plist);
    }
    struct slot_search attach = { "libCarPlayAPI.so", "_Z17CarPlayScreenInitP13ANativeWindow", R_AARCH64_JUMP_SLOT, NULL };
    dl_iterate_phdr(find_slot, &attach);
    Dl_info owner;
    memset(&owner, 0, sizeof owner);
    int refresh = 0;
    if (attach.slot && *attach.slot && dladdr(*attach.slot, &owner) && owner.dli_sname && !strcmp(owner.dli_sname, attach.symbol)) {
        *(void**)&oem_screen_init = *attach.slot;
        refresh = relro_store(attach.slot, (void*)hooked_screen_init);
    }
    report("main refresh on attach=%d (%s)", refresh, owner.dli_fname ? base_name(owner.dli_fname) : "?");
    for (size_t i = 0; cfg.stage >= 3 && i < sizeof channels / sizeof channels[0]; i++) {
        pthread_t thread;
        if (!pthread_create(&thread, NULL, control_thread, &channels[i])) pthread_detach(thread);
    }
    report("installed stage=%ld advertise=%ld variant=%ld %ldx%ldmm fps=%ld uuid=%s url=%s initial_url=%d "
        "show_ui_ms=%ld capture=%ld request_log=%d card=%ld", cfg.stage, cfg.advertise, cfg.profile, cfg.width_mm,
        cfg.height_mm, cfg.fps, cfg.uuid, cfg.url, cfg.initial_url, cfg.show_ui_ms, cfg.capture_bytes, logs, cfg.card);
}

// Three hosts in a row that did not live 20 s with the helper: stay out until the next boot (the mount script
// removes the counter). The helper shares the CarPlay host's process, so a fault here would keep CarPlay down.
#define STARTS IMPULSE_DIR "/starts"
#define MAX_STARTS 3

static void starts_write(int value) {
    int fd = open(STARTS, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0666);
    if (fd < 0) return;
    char digit = (char)('0' + value);
    ssize_t ignored = write(fd, &digit, 1);
    (void)ignored;
    close(fd);
}

static void* healthy_thread(void* arg) {
    (void)arg;
    sleep(20);
    starts_write(0);
    return NULL;
}

static int starts_allowed(void) {
    char digit = '0';
    int fd = open(STARTS, O_RDONLY | O_CLOEXEC);
    if (fd >= 0) { if (read(fd, &digit, 1) != 1) digit = '0'; close(fd); }
    int count = digit >= '0' && digit <= '9' ? digit - '0' : 0;
    if (count >= MAX_STARTS) return 0;
    starts_write(count + 1);
    pthread_t thread;
    if (!pthread_create(&thread, NULL, healthy_thread, NULL)) pthread_detach(thread);
    return 1;
}

__attribute__((constructor)) static void impulse_cp_cluster_init(void) {
    if (access(FLAG, F_OK) != 0) return;  // inert: no flag, no report, no change
    mkdir(IMPULSE_DIR, 0777);
    status_fd = open(STATUS, O_WRONLY | O_CREAT | O_APPEND | O_CLOEXEC, 0666);
    int valid = config_load();
    report("loaded stage=%ld uid=%d config=%s", cfg.stage, (int)getuid(), valid ? "ok" : "invalid");
    if (!valid) return;
    if (!starts_allowed()) { report("off until the next boot: the last hosts died early"); return; }
    install();
}
