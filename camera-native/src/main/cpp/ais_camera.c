// libimpulsecam: the AVM camera (qcarcam input 4) straight from the vendor AIS client, into
// AHardwareBuffers the GPU samples directly. Two halves, one library:
//
//  - root half (Impulse's Shizuku root user service, CameraFeedService): loads
//    /vendor/lib64/libais_client.so through the linker's "sphal" namespace (an app classloader
//    namespace may not dlopen /vendor/lib64 directly), hands the host 5 AHardwareBuffers and
//    forwards "frame in buffer k" over a socket; a buffer goes back to the host only when the app
//    acks it.
//  - app half (GlFanout's GL thread): wraps those buffers as EGLImages / external textures.
//
// Proven on the car 2026-12-07 (docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md): 30 fps at <1 %
// of a core, pixel-exact sampling. The API layout was recovered from this firmware's
// qcarcam_test / libais_client.so; open() checks the input's fingerprint and refuses anything
// else, so the caller falls back to the qcarcam_test path.

#include <android/dlext.h>
#include <android/hardware_buffer.h>
#include <android/hardware_buffer_jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <errno.h>
#include <jni.h>
#include <poll.h>
#include <pthread.h>
#include <stdarg.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <time.h>
#include <unistd.h>

#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES2/gl2.h>
#include <GLES2/gl2ext.h>

// WARN: this head unit drops Log.i/Log.d.
#define TAG "ImpulseAisCam"
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)

#define INPUT_ID 4
#define SRC_W 1760
#define SRC_H 720
#define SRC_FMT 0x07080300u  // as reported by qcarcam_query_inputs for input 4
#define NBUF 5
/** At most this many buffers sit with the app; a newer frame is dropped (released at once). */
#define MAX_OUT 2
#define MAGIC_BUFFER 0x48364342  // "H6CB": {magic, buffer index, seq}, big-endian ints
#define QINPUT_SIZE 316
#define RET_TIMEOUT 6

// ---- qcarcam types (as recovered) ---------------------------------------------------------
typedef struct {
    uint32_t flags, api_version;
    const char *debug_tag;
    uint64_t rsv0, rsv1;
} qc_init_t;
typedef struct {
    uint32_t width, height, stride, size;
    void *p_buf;  // the dmabuf fd, cast to a pointer
} qc_plane_t;
typedef struct {
    qc_plane_t planes[3];
    uint32_t n_planes, pad;
} qc_buffer_t;
typedef struct {
    uint32_t color_fmt, pad;
    qc_buffer_t *buffers;
    uint32_t n_buffers, flags;
} qc_buffers_t;

static struct {
    int (*init)(qc_init_t *);
    int (*query)(void *, uint32_t, uint32_t *);
    void *(*open)(int);
    int (*close)(void *);
    int (*start)(void *);
    int (*stop)(void *);
    int (*s_buffers)(void *, qc_buffers_t *);
    int (*get_frame)(void *, void *, unsigned long long, uint32_t);
    int (*release_frame)(void *, uint32_t);
} qc;

typedef struct {
    void *h;
    AHardwareBuffer *hb[NBUF];
    qc_buffer_t bufs[NBUF];
    uint32_t stride_bytes;
    volatile int stop;
    // stats (read after run() returns)
    long sent, dropped, reclaimed, errors;
} cam_t;

static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static int g_initialized;
static char g_err[256];

static void seterr(const char *fmt, ...) {
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(g_err, sizeof g_err, fmt, ap);
    va_end(ap);
    LOGW("%s", g_err);
}

static int64_t now_ms(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (int64_t)t.tv_sec * 1000 + t.tv_nsec / 1000000;
}

typedef struct android_namespace_t *(*fn_get_ns)(const char *);

static void *load_ais(void) {
    // Works in a process with the unrestricted linker (a plain executable); refused in an app
    // classloader namespace ("not accessible for the namespace").
    void *h = dlopen("/vendor/lib64/libais_client.so", RTLD_NOW);
    if (h) return h;
    const char *plain = dlerror();
    void *ldl = dlopen("libdl.so", RTLD_NOW);
    fn_get_ns get = ldl ? (fn_get_ns)dlsym(ldl, "android_get_exported_namespace") : NULL;
    struct android_namespace_t *ns = get ? get("sphal") : NULL;
    if (!ns) {
        seterr("no sphal namespace (plain dlopen: %s)", plain ? plain : "?");
        return NULL;
    }
    android_dlextinfo ext = {.flags = ANDROID_DLEXT_USE_NAMESPACE, .library_namespace = ns};
    h = android_dlopen_ext("libais_client.so", RTLD_NOW, &ext);
    if (!h) seterr("sphal dlopen: %s", dlerror());
    return h;
}

/** Load + resolve + qcarcam_initialize, once per process (the root service lives ~1 stream). */
static int ensure_initialized(void) {
    if (g_initialized) return 0;
    void *lib = load_ais();
    if (!lib) return -1;
#define R(f, n) qc.f = dlsym(lib, n); if (!qc.f) { seterr("missing %s", n); return -1; }
    R(init, "qcarcam_initialize") R(query, "qcarcam_query_inputs") R(open, "qcarcam_open")
    R(close, "qcarcam_close") R(start, "qcarcam_start") R(stop, "qcarcam_stop")
    R(s_buffers, "qcarcam_s_buffers") R(get_frame, "qcarcam_get_frame")
    R(release_frame, "qcarcam_release_frame")
#undef R
    qc_init_t ip = {0, 0x406, "impulse", 0, 0};
    int rc = qc.init(&ip);
    if (rc) {
        seterr("qcarcam_initialize rc=%d", rc);
        return -1;
    }
    g_initialized = 1;
    return 0;
}

/** Input 4 must look exactly like the one this code was written against. */
static int check_fingerprint(void) {
    uint32_t n = 0;
    int rc = qc.query(NULL, 0, &n);
    if (rc || !n || n > 16) {
        seterr("query_inputs count rc=%d n=%u", rc, n);
        return -1;
    }
    uint8_t *qi = calloc(n, QINPUT_SIZE);
    uint32_t got = 0;
    rc = qc.query(qi, n, &got);
    int ok = 0;
    for (uint32_t k = 0; !rc && k < got && k < n; k++) {
        uint8_t *e = qi + (size_t)k * QINPUT_SIZE;
        uint32_t desc = *(uint32_t *)e, w = *(uint32_t *)(e + 0xa4), h = *(uint32_t *)(e + 0xa8);
        uint32_t fmt = *(uint32_t *)(e + 0x120);
        if (desc == INPUT_ID) {
            ok = w == SRC_W && h == SRC_H && fmt == SRC_FMT;
            if (!ok) seterr("input %d is %ux%u fmt 0x%08x, expected %dx%d 0x%08x", INPUT_ID, w, h, fmt, SRC_W, SRC_H, SRC_FMT);
        }
    }
    if (rc) seterr("query_inputs rc=%d", rc);
    else if (!ok && !g_err[0]) seterr("input %d not listed (%u inputs)", INPUT_ID, got);
    free(qi);
    return ok ? 0 : -1;
}

typedef struct { int version, numFds, numInts, data[0]; } nh_t;

static void cam_free(cam_t *c) {
    if (!c) return;
    if (c->h) {
        qc.stop(c->h);
        qc.close(c->h);
    }
    for (int k = 0; k < NBUF; k++) if (c->hb[k]) AHardwareBuffer_release(c->hb[k]);
    free(c);
}

static jlong do_open(void) {
    g_err[0] = 0;
    if (ensure_initialized() || check_fingerprint()) return 0;
    void *lnw = dlopen("libnativewindow.so", RTLD_NOW);
    const nh_t *(*get_handle)(const AHardwareBuffer *) = lnw ? dlsym(lnw, "AHardwareBuffer_getNativeHandle") : NULL;
    if (!get_handle) {
        seterr("AHardwareBuffer_getNativeHandle missing");
        return 0;
    }
    cam_t *c = calloc(1, sizeof *c);
    for (int k = 0; k < NBUF; k++) {
        // R8G8B8: the host writes BGR24, so the GPU sees R and B swapped (the shader swaps back).
        AHardwareBuffer_Desc d = {SRC_W, SRC_H, 1, AHARDWAREBUFFER_FORMAT_R8G8B8_UNORM,
                                  AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE, 0, 0, 0};
        int rc = AHardwareBuffer_allocate(&d, &c->hb[k]);
        if (rc || !c->hb[k]) {
            seterr("AHardwareBuffer_allocate rc=%d", rc);
            cam_free(c);
            return 0;
        }
        AHardwareBuffer_describe(c->hb[k], &d);
        const nh_t *nh = get_handle(c->hb[k]);
        if (!nh || nh->numFds < 1) {
            seterr("buffer %d has no fd", k);
            cam_free(c);
            return 0;
        }
        c->stride_bytes = d.stride * 3;
        c->bufs[k].n_planes = 1;
        // The host honours gralloc's padded stride (1792 px rows on this unit).
        c->bufs[k].planes[0] = (qc_plane_t){SRC_W, SRC_H, c->stride_bytes, c->stride_bytes * SRC_H,
                                            (void *)(intptr_t)nh->data[0]};
    }
    c->h = qc.open(INPUT_ID);
    if (!c->h) {
        seterr("qcarcam_open(%d) failed", INPUT_ID);
        cam_free(c);
        return 0;
    }
    qc_buffers_t qb = {SRC_FMT, 0, c->bufs, NBUF, 0};
    int rc = qc.s_buffers(c->h, &qb);
    if (!rc) rc = qc.start(c->h);
    if (rc) {
        seterr("qcarcam s_buffers/start rc=%d", rc);
        cam_free(c);
        return 0;
    }
    LOGW("input %d open: %dx%d stride %u B, %d buffers", INPUT_ID, SRC_W, SRC_H, c->stride_bytes, NBUF);
    return (jlong)(intptr_t)c;
}

static void put_be(uint8_t *p, uint32_t v) {
    p[0] = v >> 24; p[1] = v >> 16; p[2] = v >> 8; p[3] = v;
}

/**
 * Frame loop until stop, the peer hangs up, or the camera fails. Returns 0 = stopped,
 * 1 = peer gone, 2 = camera errors.
 */
static int do_run(cam_t *c, int fd, int ack_timeout_ms) {
    uint32_t out_seq[NBUF];
    int64_t out_at[NBUF];
    int out[NBUF] = {0}, outstanding = 0, reason = 0, consecutive_errors = 0;
    uint32_t seq = 1;
    uint8_t info[256], ackbuf[4];
    int acklen = 0;
    while (!c->stop) {
        int rc = qc.get_frame(c->h, info, 200000000ULL, 0);  // 200 ms, so stop is seen quickly
        // Acks first: the ack for the previous frame usually arrives while get_frame waits, and
        // reading it only after the drop decision would drop every other frame (15 of 30 fps).
        // Acks are 4-byte big-endian seqs. A stale ack (buffer already reclaimed and resent)
        // carries an old seq and is ignored.
        struct pollfd p = {fd, POLLIN, 0};
        while (poll(&p, 1, 0) > 0) {
            if (p.revents & (POLLHUP | POLLERR | POLLNVAL) && !(p.revents & POLLIN)) { reason = 1; break; }
            ssize_t n = recv(fd, ackbuf + acklen, sizeof ackbuf - acklen, MSG_DONTWAIT);
            if (n <= 0) {
                if (n < 0 && (errno == EAGAIN || errno == EINTR)) break;
                reason = 1;
                break;
            }
            acklen += n;
            if (acklen < 4) continue;
            acklen = 0;
            uint32_t s = (uint32_t)ackbuf[0] << 24 | (uint32_t)ackbuf[1] << 16 | (uint32_t)ackbuf[2] << 8 | ackbuf[3];
            for (int k = 0; k < NBUF; k++) {
                if (out[k] && out_seq[k] == s) {
                    qc.release_frame(c->h, k);
                    out[k] = 0;
                    outstanding--;
                }
            }
        }
        if (reason) {
            if (rc == 0) qc.release_frame(c->h, *(uint32_t *)info);
            break;
        }
        if (rc == 0) {
            consecutive_errors = 0;
            uint32_t idx = *(uint32_t *)info;
            if (idx >= NBUF) {
                qc.release_frame(c->h, idx);
            } else if (outstanding >= MAX_OUT || out[idx]) {
                qc.release_frame(c->h, idx);
                c->dropped++;
            } else {
                uint8_t rec[12];
                put_be(rec, MAGIC_BUFFER);
                put_be(rec + 4, idx);
                put_be(rec + 8, seq);
                ssize_t w = send(fd, rec, sizeof rec, MSG_NOSIGNAL);
                if (w != (ssize_t)sizeof rec) {
                    qc.release_frame(c->h, idx);
                    reason = 1;
                    break;
                }
                out[idx] = 1;
                out_seq[idx] = seq++;
                out_at[idx] = now_ms();
                outstanding++;
                c->sent++;
            }
        } else if (rc != RET_TIMEOUT) {
            c->errors++;
            if (++consecutive_errors > 50) {
                LOGW("get_frame failing (rc=%d), giving up", rc);
                reason = 2;
                break;
            }
            usleep(10000);
        }
        if (reason) break;
        // An app that stops acking (GL thread stalled, process frozen) must not starve the host.
        int64_t t = now_ms();
        for (int k = 0; k < NBUF; k++) {
            if (out[k] && t - out_at[k] > ack_timeout_ms) {
                qc.release_frame(c->h, k);
                out[k] = 0;
                outstanding--;
                c->reclaimed++;
            }
        }
    }
    for (int k = 0; k < NBUF; k++) if (out[k]) qc.release_frame(c->h, k);
    LOGW("frame loop ended reason=%d sent=%ld dropped=%ld reclaimed=%ld errors=%ld", reason, c->sent,
         c->dropped, c->reclaimed, c->errors);
    return reason;
}

// ---- JNI: root half -----------------------------------------------------------------------
#define J(name) Java_br_com_redesurftank_havalshisuku_cameranative_AisCamera_##name

JNIEXPORT jlong JNICALL J(nativeOpen)(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    pthread_mutex_lock(&g_lock);
    jlong r = do_open();
    pthread_mutex_unlock(&g_lock);
    return r;
}

JNIEXPORT jstring JNICALL J(nativeLastError)(JNIEnv *env, jclass cls) {
    (void)cls;
    return (*env)->NewStringUTF(env, g_err);
}

JNIEXPORT jobjectArray JNICALL J(nativeBuffers)(JNIEnv *env, jclass cls, jlong ctx) {
    (void)cls;
    cam_t *c = (cam_t *)(intptr_t)ctx;
    jclass hbc = (*env)->FindClass(env, "android/hardware/HardwareBuffer");
    jobjectArray arr = (*env)->NewObjectArray(env, NBUF, hbc, NULL);
    for (int k = 0; k < NBUF; k++) {
        jobject o = AHardwareBuffer_toHardwareBuffer(env, c->hb[k]);
        (*env)->SetObjectArrayElement(env, arr, k, o);
        (*env)->DeleteLocalRef(env, o);
    }
    return arr;
}

JNIEXPORT jint JNICALL J(nativeRun)(JNIEnv *env, jclass cls, jlong ctx, jint fd, jint ackTimeoutMs) {
    (void)env; (void)cls;
    return do_run((cam_t *)(intptr_t)ctx, fd, ackTimeoutMs);
}

JNIEXPORT void JNICALL J(nativeStop)(JNIEnv *env, jclass cls, jlong ctx) {
    (void)env; (void)cls;
    ((cam_t *)(intptr_t)ctx)->stop = 1;
}

JNIEXPORT jstring JNICALL J(nativeStats)(JNIEnv *env, jclass cls, jlong ctx) {
    (void)cls;
    cam_t *c = (cam_t *)(intptr_t)ctx;
    char s[160];
    snprintf(s, sizeof s, "sent=%ld dropped=%ld reclaimed=%ld errors=%ld", c->sent, c->dropped, c->reclaimed, c->errors);
    return (*env)->NewStringUTF(env, s);
}

/** Only after nativeRun returned. */
JNIEXPORT void JNICALL J(nativeClose)(JNIEnv *env, jclass cls, jlong ctx) {
    (void)env; (void)cls;
    pthread_mutex_lock(&g_lock);
    cam_free((cam_t *)(intptr_t)ctx);
    pthread_mutex_unlock(&g_lock);
}

// ---- JNI: app half (call on the GL thread, context current) -------------------------------

JNIEXPORT jlong JNICALL J(nativeGlImport)(JNIEnv *env, jclass cls, jobject hardwareBuffer, jint texture) {
    (void)cls;
    static PFNEGLGETNATIVECLIENTBUFFERANDROIDPROC getNcb;
    static PFNEGLCREATEIMAGEKHRPROC createImage;
    static PFNGLEGLIMAGETARGETTEXTURE2DOESPROC targetTexture;
    if (!getNcb) getNcb = (PFNEGLGETNATIVECLIENTBUFFERANDROIDPROC)eglGetProcAddress("eglGetNativeClientBufferANDROID");
    if (!createImage) createImage = (PFNEGLCREATEIMAGEKHRPROC)eglGetProcAddress("eglCreateImageKHR");
    if (!targetTexture) targetTexture = (PFNGLEGLIMAGETARGETTEXTURE2DOESPROC)eglGetProcAddress("glEGLImageTargetTexture2DOES");
    if (!getNcb || !createImage || !targetTexture) {
        LOGW("EGLImage entry points missing");
        return 0;
    }
    AHardwareBuffer *hb = AHardwareBuffer_fromHardwareBuffer(env, hardwareBuffer);
    if (!hb) return 0;
    EGLDisplay dpy = eglGetCurrentDisplay();
    EGLint attrs[] = {EGL_IMAGE_PRESERVED_KHR, EGL_TRUE, EGL_NONE};
    EGLImageKHR img = createImage(dpy, EGL_NO_CONTEXT, EGL_NATIVE_BUFFER_ANDROID, getNcb(hb), attrs);
    if (img == EGL_NO_IMAGE_KHR) {
        LOGW("eglCreateImageKHR failed 0x%x", eglGetError());
        return 0;
    }
    glBindTexture(GL_TEXTURE_EXTERNAL_OES, (GLuint)texture);
    targetTexture(GL_TEXTURE_EXTERNAL_OES, (GLeglImageOES)img);
    GLenum e = glGetError();
    if (e) {
        LOGW("glEGLImageTargetTexture2DOES error 0x%x", e);
        PFNEGLDESTROYIMAGEKHRPROC destroy = (PFNEGLDESTROYIMAGEKHRPROC)eglGetProcAddress("eglDestroyImageKHR");
        if (destroy) destroy(dpy, img);
        return 0;
    }
    return (jlong)(intptr_t)img;
}

JNIEXPORT void JNICALL J(nativeGlRelease)(JNIEnv *env, jclass cls, jlong image) {
    (void)env; (void)cls;
    PFNEGLDESTROYIMAGEKHRPROC destroy = (PFNEGLDESTROYIMAGEKHRPROC)eglGetProcAddress("eglDestroyImageKHR");
    if (destroy && image) destroy(eglGetCurrentDisplay(), (EGLImageKHR)(intptr_t)image);
}
