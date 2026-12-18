// qcarcam direct-client probe (NOT wired into the app).
//
// Opens a qcarcam input through the vendor AIS client (/vendor/lib64/libais_client.so),
// hands it buffers this program allocated (dmabuf fds), and counts/times frames.
// Run as root on the head unit. See README.md next to this file for the findings.
//
// The API layout below was recovered from qcarcam_test / libais_client.so on the car
// (2026-12-07): it matches Qualcomm's public qcarcam_types.h (AIS API 0x406).

#define _GNU_SOURCE
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/resource.h>
#include <time.h>
#include <unistd.h>

// ---- qcarcam types (as recovered) -------------------------------------------------------
typedef void *qcarcam_hndl_t;

typedef struct {
    uint32_t flags;           // 0 in qcarcam_test
    uint32_t api_version;     // 0x406 in qcarcam_test
    const char *debug_tag;
    uint64_t rsv0, rsv1;
} qc_init_t;                  // 32 bytes, as on qcarcam_test's stack

typedef struct {
    uint32_t width, height, stride, size;
    void *p_buf;              // on this build: the dmabuf fd, cast to a pointer
} qc_plane_t;                 // 24 bytes

typedef struct {
    qc_plane_t planes[3];
    uint32_t n_planes;
    uint32_t pad;
} qc_buffer_t;                // 80 bytes (libais_client strides by 0x50)

typedef struct {
    uint32_t color_fmt;
    uint32_t pad;
    qc_buffer_t *buffers;
    uint32_t n_buffers;
    uint32_t flags;
} qc_buffers_t;

typedef int (*fn_init)(qc_init_t *);
typedef int (*fn_uninit)(void);
typedef int (*fn_query)(void *, uint32_t, uint32_t *);
typedef qcarcam_hndl_t (*fn_open)(int);
typedef int (*fn_close)(qcarcam_hndl_t);
typedef int (*fn_hndl)(qcarcam_hndl_t);
typedef int (*fn_sbuf)(qcarcam_hndl_t, qc_buffers_t *);
typedef int (*fn_getf)(qcarcam_hndl_t, void *, unsigned long long, uint32_t);
typedef int (*fn_relf)(qcarcam_hndl_t, uint32_t);
typedef int (*fn_param)(qcarcam_hndl_t, uint32_t, void *);

static struct {
    fn_init init; fn_uninit uninit; fn_query query; fn_open open; fn_close close;
    fn_hndl start, stop; fn_sbuf s_buffers; fn_getf get_frame; fn_relf release_frame;
    fn_param s_param, g_param;
} qc;

#define QINPUT_SIZE 316       // calloc(n, 0x13c) in qcarcam_test

// ---- buffer allocators --------------------------------------------------------------------
typedef int (*fn_ion_open)(void);
typedef int (*fn_ion_alloc_fd)(int, size_t, size_t, unsigned int, unsigned int, int *);

typedef struct { uint32_t width, height, layers, format; uint64_t usage; uint32_t stride, rfu0; uint64_t rfu1; } AHB_Desc;
typedef int (*fn_ahb_alloc)(const AHB_Desc *, void **);
typedef void (*fn_ahb_desc)(const void *, AHB_Desc *);
typedef const struct { int version, numFds, numInts; int data[0]; } *(*fn_ahb_handle)(const void *);

int gl_init(void **ahbs, int n, int W, int H, int external);
int gl_draw(int k, int finish);
long gl_compare(const uint8_t *cpu, uint32_t S, const char *dump);

static volatile int g_stop;
static void on_sig(int s) { (void)s; g_stop = 1; }

static double now_s(void) {
    struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec + t.tv_nsec / 1e9;
}
static double cpu_s(void) {
    struct rusage r; getrusage(RUSAGE_SELF, &r);
    return r.ru_utime.tv_sec + r.ru_utime.tv_usec / 1e6 + r.ru_stime.tv_sec + r.ru_stime.tv_usec / 1e6;
}
static void hexdump(const char *tag, const void *p, int n) {
    const uint8_t *b = p;
    printf("%s:", tag);
    for (int i = 0; i < n; i++) printf("%s%02x", (i % 16) ? " " : "\n  ", b[i]);
    printf("\n");
}

static void usage(void) {
    fprintf(stderr,
        "qcarcam_probe [-i input] [-n frames|-t seconds] [-b nbufs] [-a ion|ahb]\n"
        "              [-w W -h H -s stride -f colorfmt_hex]  (default: from query)\n"
        "              [-c every]  BGR24->RGBA half-res convert every Nth frame (today's CPU work)\n"
        "              [-k] cached ION (CPU reads; no cache sync done)\n"
        "              [-g ext|2d] sample each frame on the GPU via EGLImage (needs -a ahb)\n"
        "              [-q] query only  [-d file] dump first frame raw\n");
}

int main(int argc, char **argv) {
    int gl = -1; void *ahbs[16] = {0};
    int ionflags = 0, input = 4, nbufs = 5, frames = 300, every = 0, query_only = 0;
    double seconds = 0;
    const char *alloc = "ion", *dump = NULL;
    uint32_t W = 0, H = 0, S = 0, FMT = 0;
    int o;
    while ((o = getopt(argc, argv, "i:n:t:b:a:w:h:s:f:c:qd:kg:")) != -1) {
        switch (o) {
        case 'i': input = atoi(optarg); break;
        case 'n': frames = atoi(optarg); break;
        case 't': seconds = atof(optarg); frames = 0x7fffffff; break;
        case 'b': nbufs = atoi(optarg); break;
        case 'a': alloc = optarg; break;
        case 'w': W = strtoul(optarg, 0, 0); break;
        case 'h': H = strtoul(optarg, 0, 0); break;
        case 's': S = strtoul(optarg, 0, 0); break;
        case 'f': FMT = strtoul(optarg, 0, 16); break;
        case 'c': every = atoi(optarg); break;
        case 'q': query_only = 1; break;
        case 'd': dump = optarg; break;
        case 'k': ionflags = 1; break;
        case 'g': gl = !strcmp(optarg, "ext") ? 1 : 0; break;  // ext | 2d (needs -a ahb)  // ION_FLAG_CACHED
        default: usage(); return 2;
        }
    }
    setvbuf(stdout, NULL, _IOLBF, 0);
    signal(SIGINT, on_sig); signal(SIGTERM, on_sig); signal(SIGHUP, SIG_IGN);

    void *lib = dlopen("/vendor/lib64/libais_client.so", RTLD_NOW);
    if (!lib) { printf("dlopen libais_client: %s\n", dlerror()); return 1; }
#define L(f, n) qc.f = dlsym(lib, n); if (!qc.f) { printf("missing %s\n", n); return 1; }
    L(init, "qcarcam_initialize") L(uninit, "qcarcam_uninitialize") L(query, "qcarcam_query_inputs")
    L(open, "qcarcam_open") L(close, "qcarcam_close") L(start, "qcarcam_start") L(stop, "qcarcam_stop")
    L(s_buffers, "qcarcam_s_buffers") L(get_frame, "qcarcam_get_frame")
    L(release_frame, "qcarcam_release_frame") L(s_param, "qcarcam_s_param") L(g_param, "qcarcam_g_param")

    double t0 = now_s();
    qc_init_t ip = { 0, 0x406, "qcarcam_probe", 0, 0 };
    int rc = qc.init(&ip);
    printf("qcarcam_initialize rc=%d (%.0f ms)\n", rc, (now_s() - t0) * 1e3);
    if (rc) return 1;

    uint32_t n = 0;
    rc = qc.query(NULL, 0, &n);
    printf("query_inputs count rc=%d n=%u\n", rc, n);
    uint8_t *qi = calloc(n ? n : 1, QINPUT_SIZE);
    uint32_t got = 0;
    if (n) {
        rc = qc.query(qi, n, &got);
        printf("query_inputs rc=%d got=%u\n", rc, got);
        for (uint32_t k = 0; k < got; k++) {
            uint8_t *e = qi + k * QINPUT_SIZE;
            printf("input[%u] desc=%u name='%.64s'\n", k, *(uint32_t *)e, (char *)e + 4);
            hexdump("  raw", e, QINPUT_SIZE);
        }
    }
    if (query_only) { qc.uninit(); return 0; }

    // Defaults for input 4 as measured: 1760x720 BGR24. The color format must be given
    // with -f until the query layout is decoded (README).
    if (!W) W = 1760;
    if (!H) H = 720;
    if (!S) S = W * 3;
    uint32_t size = S * H;
    printf("buffers: %ux%u stride=%u size=%u fmt=0x%08x n=%d alloc=%s\n", W, H, S, size, FMT, nbufs, alloc);

    qc_buffer_t *bufs = calloc(nbufs, sizeof(qc_buffer_t));
    int *fds = calloc(nbufs, sizeof(int));
    void **maps = calloc(nbufs, sizeof(void *));
    if (!strcmp(alloc, "ion")) {
        void *li = dlopen("libion.so", RTLD_NOW);
        fn_ion_open io = li ? dlsym(li, "ion_open") : NULL;
        fn_ion_alloc_fd ia = li ? dlsym(li, "ion_alloc_fd") : NULL;
        if (!io || !ia) { printf("libion missing\n"); return 1; }
        int ionfd = io();
        for (int k = 0; k < nbufs; k++) {
            // heap 25 = ION_SYSTEM_HEAP_ID on msm; uncached unless -k.
            rc = ia(ionfd, (size + 4095) & ~4095u, 4096, 1u << 25, ionflags, &fds[k]);
            if (rc) { printf("ion_alloc_fd rc=%d errno=%d\n", rc, errno); return 1; }
        }
    } else if (!strcmp(alloc, "ahb")) {
        void *ln = dlopen("libnativewindow.so", RTLD_NOW);
        fn_ahb_alloc aa = ln ? dlsym(ln, "AHardwareBuffer_allocate") : NULL;
        fn_ahb_desc ad = ln ? dlsym(ln, "AHardwareBuffer_describe") : NULL;
        fn_ahb_handle ah = ln ? dlsym(ln, "AHardwareBuffer_getNativeHandle") : NULL;
        if (!aa || !ah) { printf("libnativewindow symbols missing (alloc=%p handle=%p)\n", aa, ah); return 1; }
        for (int k = 0; k < nbufs; k++) {
            // R8G8B8 (3): byte layout matches BGR24 with R/B swapped -> swizzle in the shader.
            // usage: GPU_SAMPLED_IMAGE (1<<8) | CPU_READ_RARELY (2) for the probe's checks.
            AHB_Desc d = { W, H, 1, 3, (1ull << 8) | 2, 0, 0, 0 };
            void *hb = NULL;
            rc = aa(&d, &hb);
            if (k < 16) ahbs[k] = hb;
            if (rc) { printf("AHardwareBuffer_allocate rc=%d\n", rc); return 1; }
            AHB_Desc g; ad(hb, &g);
            const int *h = (const int *)ah(hb);
            fds[k] = h[3];  // native_handle: version, numFds, numInts, data[0] = fd
            if (k == 0) printf("ahb: stride=%u px (%u bytes/row) numFds=%d numInts=%d fd=%d\n",
                               g.stride, g.stride * 3, h[1], h[2], fds[k]);
            if (g.stride * 3 != S) { S = g.stride * 3; size = S * H; printf("ahb: stride -> %u bytes, size %u\n", S, size); }
        }
    } else { usage(); return 2; }

    for (int k = 0; k < nbufs; k++) {
        bufs[k].n_planes = 1;
        bufs[k].planes[0] = (qc_plane_t){ W, H, S, size, (void *)(intptr_t)fds[k] };
        maps[k] = mmap(NULL, size, PROT_READ, MAP_SHARED, fds[k], 0);
        if (maps[k] == MAP_FAILED) maps[k] = NULL;
    }

    t0 = now_s();
    qcarcam_hndl_t h = qc.open(input);
    printf("qcarcam_open(%d) -> %p (%.0f ms)\n", input, h, (now_s() - t0) * 1e3);
    if (!h) { qc.uninit(); return 1; }

    qc_buffers_t qb = { FMT, 0, bufs, (uint32_t)nbufs, 0 };
    rc = qc.s_buffers(h, &qb);
    printf("qcarcam_s_buffers rc=%d\n", rc);
    if (rc) { qc.close(h); qc.uninit(); return 1; }

    t0 = now_s();
    rc = qc.start(h);
    printf("qcarcam_start rc=%d (%.0f ms)\n", rc, (now_s() - t0) * 1e3);
    if (rc) { qc.close(h); qc.uninit(); return 1; }

    uint8_t *rgba = every ? malloc((W / 2) * (H / 2) * 4) : NULL;
    uint8_t info[256];
    int count = 0, timeouts = 0, errs = 0, converted = 0;
    double first = 0, last = 0, maxgap = 0, sumgap = 0;
    double c0 = cpu_s(), w0 = now_s();
    double rep = w0;
    int rep_count = 0;
    double rep_cpu = c0;
    while (!g_stop && count < frames) {
        if (seconds && now_s() - w0 >= seconds) break;
        memset(info, 0, sizeof info);
        rc = qc.get_frame(h, info, 500000000ULL, 0);
        if (rc == 6) { timeouts++; continue; }
        if (rc) { errs++; printf("get_frame rc=%d\n", rc); if (errs > 20) break; usleep(10000); continue; }
        double t = now_s();
        uint32_t idx = *(uint32_t *)info;
        if (!count) {
            first = t;
            printf("first frame after %.0f ms, idx=%u\n", (t - w0) * 1e3, idx);
            hexdump("  frame_info", info, 96);
            if (idx < (uint32_t)nbufs && maps[idx]) {
                const uint8_t *p = maps[idx];
                unsigned long sum = 0; for (uint32_t k = 0; k < size; k += 997) sum += p[k];
                printf("  buf[%u] sample sum=%lu first px=%02x%02x%02x mid px=%02x%02x%02x\n", idx, sum,
                       p[0], p[1], p[2], p[size / 2], p[size / 2 + 1], p[size / 2 + 2]);
                if (dump) { FILE *f = fopen(dump, "wb"); if (f) { fwrite(p, 1, size, f); fclose(f); printf("  dumped %s\n", dump); } }
            }
            if (gl >= 0) {
                if (strcmp(alloc, "ahb")) { printf("gl needs -a ahb\n"); break; }
                double g0 = now_s();
                if (gl_init(ahbs, nbufs, W, H, gl)) { printf("gl: init FAILED\n"); gl = -1; }
                else {
                    int e = gl_draw(idx, 1);
                    printf("gl: first draw err=0x%x (%.1f ms incl. init)\n", e, (now_s() - g0) * 1e3);
                    if (idx < (uint32_t)nbufs && maps[idx]) gl_compare(maps[idx], S, dump ? "/data/local/tmp/qc_probe_gl.rgba" : NULL);
                }
                c0 = cpu_s(); w0 = now_s(); rep = w0; rep_cpu = c0;  // time the steady state only
            }
        } else {
            if (gl >= 0) {
                gl_draw(idx, 1);
                // Re-check a later frame: catches stale GPU/CPU caches across buffer reuse.
                if ((count == 150 || count == 450) && idx < (uint32_t)nbufs && maps[idx]) {
                    printf("gl: re-check at frame %d (buf %u): ", count, idx);
                    gl_compare(maps[idx], S, NULL);
                }
            }
            double g = t - last; sumgap += g; if (g > maxgap) maxgap = g;
        }
        last = t;
        if (every && (count % every) == 0 && idx < (uint32_t)nbufs && maps[idx]) {
            // Same work as CameraFeedService today: 2x2 point sample, BGR -> RGBA.
            const uint8_t *src = maps[idx];
            uint8_t *d = rgba;
            for (uint32_t y = 0; y < H; y += 2) {
                const uint8_t *row = src + (size_t)y * S;
                for (uint32_t x = 0; x < W; x += 2) {
                    const uint8_t *px = row + x * 3;
                    d[0] = px[2]; d[1] = px[1]; d[2] = px[0]; d[3] = 0xff; d += 4;
                }
            }
            converted++;
        }
        qc.release_frame(h, idx);
        count++; rep_count++;
        if (t - rep >= 5.0) {
            double c = cpu_s();
            printf("[%5.1fs] %.1f fps, cpu %.1f%% of a core\n", t - w0, rep_count / (t - rep), (c - rep_cpu) / (t - rep) * 100);
            rep = t; rep_count = 0; rep_cpu = c;
        }
    }
    double w1 = now_s(), c1 = cpu_s();
    qc.stop(h);
    qc.close(h);
    qc.uninit();
    double span = last - first;
    printf("RESULT frames=%d converted=%d timeouts=%d errors=%d wall=%.2fs fps=%.2f mean_gap=%.1fms max_gap=%.1fms cpu=%.2fs cpu_pct=%.2f\n",
           count, converted, timeouts, errs, w1 - w0, count > 1 ? (count - 1) / span : 0,
           count > 1 ? sumgap / (count - 1) * 1e3 : 0, maxgap * 1e3, c1 - c0, (c1 - c0) / (w1 - w0) * 100);
    return 0;
}
