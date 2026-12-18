// JNI side of the namespace test: can code in an app classloader namespace reach
// /vendor/lib64/libais_client.so?
#include <android/dlext.h>
#include <android/hardware_buffer.h>
#include <stdint.h>
#include <time.h>
#include <dlfcn.h>
#include <jni.h>
#include <stdio.h>
#include <string.h>

typedef struct android_namespace_t *(*fn_get_ns)(const char *);
static char out[4096];
static int n;
#define P(...) n += snprintf(out + n, sizeof out - n, __VA_ARGS__)

JNIEXPORT jstring JNICALL Java_NsInner_probe(JNIEnv *env, jclass c, jboolean init) {
    n = 0;
    void *h = dlopen("/vendor/lib64/libais_client.so", RTLD_NOW);
    P("1 dlopen(abs path): %s\n", h ? "OK" : dlerror());
    if (!h) {
        h = dlopen("libais_client.so", RTLD_NOW);
        P("2 dlopen(name): %s\n", h ? "OK" : dlerror());
    }
    if (!h) {
        void *ldl = dlopen("libdl.so", RTLD_NOW);
        fn_get_ns g = ldl ? (fn_get_ns)dlsym(ldl, "android_get_exported_namespace") : NULL;
        P("3 android_get_exported_namespace: %p\n", g);
        struct android_namespace_t *ns = g ? g("sphal") : NULL;
        P("  sphal namespace: %p\n", ns);
        if (ns) {
            android_dlextinfo ext = { .flags = ANDROID_DLEXT_USE_NAMESPACE, .library_namespace = ns };
            h = android_dlopen_ext("libais_client.so", RTLD_NOW, &ext);
            P("  android_dlopen_ext(sphal): %s\n", h ? "OK" : dlerror());
        }
    }
    if (h && init) {
        typedef struct { unsigned flags, ver; const char *tag; unsigned long long r0, r1; } ip_t;
        int (*qi)(ip_t *) = dlsym(h, "qcarcam_initialize");
        int (*qq)(void *, unsigned, unsigned *) = dlsym(h, "qcarcam_query_inputs");
        int (*qu)(void) = dlsym(h, "qcarcam_uninitialize");
        ip_t ip = { 0, 0x406, "nstest", 0, 0 };
        int rc = qi(&ip);
        unsigned cnt = 0;
        static unsigned char buf[316 * 4];
        int rq = rc ? -1 : qq(buf, 4, &cnt);
        P("4 qcarcam_initialize rc=%d query rc=%d n=%u", rc, rq, cnt);
        if (!rq && cnt) P(" input0 desc=%u %ux%u fmt=0x%08x", *(unsigned *)buf, *(unsigned *)(buf + 0xa4), *(unsigned *)(buf + 0xa8), *(unsigned *)(buf + 0x120));
        P("\n");
        if (!rc && !rq && cnt) {
            // Stream 90 frames into AHardwareBuffers, as an in-app helper would.
            void *(*qo)(int) = dlsym(h, "qcarcam_open");
            int (*qsb)(void *, void *) = dlsym(h, "qcarcam_s_buffers");
            int (*qst)(void *) = dlsym(h, "qcarcam_start");
            int (*qsp)(void *) = dlsym(h, "qcarcam_stop");
            int (*qc)(void *) = dlsym(h, "qcarcam_close");
            int (*qg)(void *, void *, unsigned long long, unsigned) = dlsym(h, "qcarcam_get_frame");
            int (*qr)(void *, unsigned) = dlsym(h, "qcarcam_release_frame");
            void *lnw = dlopen("libnativewindow.so", RTLD_NOW);
            const int *(*gnh)(const AHardwareBuffer *) = lnw ? dlsym(lnw, "AHardwareBuffer_getNativeHandle") : NULL;
            P("5 AHardwareBuffer_getNativeHandle: %p\n", gnh);
            typedef struct { unsigned w, h, stride, size; void *p; } pl_t;
            typedef struct { pl_t pl[3]; unsigned np, pad; } bf_t;
            static bf_t bufs[5];
            AHardwareBuffer *hb[5];
            for (int k = 0; gnh && k < 5; k++) {
                AHardwareBuffer_Desc d = { 1760, 720, 1, AHARDWAREBUFFER_FORMAT_R8G8B8_UNORM,
                                           AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE, 0, 0, 0 };
                AHardwareBuffer_allocate(&d, &hb[k]);
                AHardwareBuffer_describe(hb[k], &d);
                const int *nh = gnh(hb[k]);
                unsigned S = d.stride * 3;
                bufs[k].np = 1;
                bufs[k].pl[0] = (pl_t){ 1760, 720, S, S * 720, (void *)(intptr_t)nh[3] };
            }
            struct { unsigned fmt, pad; bf_t *b; unsigned n, flags; } qb = { 0x07080300, 0, bufs, 5, 0 };
            void *ch = gnh ? qo(4) : NULL;
            int rs = ch ? qsb(ch, &qb) : -1;
            int rt = (ch && !rs) ? qst(ch) : -1;
            P("6 open=%p s_buffers=%d start=%d\n", ch, rs, rt);
            if (!rt) {
                unsigned char info[256];
                int got = 0, to = 0;
                struct timespec a, b;
                clock_gettime(CLOCK_MONOTONIC, &a);
                for (int i = 0; i < 120 && got < 90; i++) {
                    int g = qg(ch, info, 500000000ULL, 0);
                    if (g) { to++; continue; }
                    got++;
                    qr(ch, *(unsigned *)info);
                }
                clock_gettime(CLOCK_MONOTONIC, &b);
                double sec = (b.tv_sec - a.tv_sec) + (b.tv_nsec - a.tv_nsec) / 1e9;
                P("7 frames=%d timeouts=%d in %.2fs = %.1f fps\n", got, to, sec, got / sec);
                qsp(ch);
            }
            if (ch) qc(ch);
        }
        if (!rc) qu();
    }
    return (*env)->NewStringUTF(env, out);
}
