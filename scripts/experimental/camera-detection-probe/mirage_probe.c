// mirage_probe: run Cactus Mirage (libcactus.a 4.0.0, android-arm64) on a raw camera frame.
// Input: raw BGR888 frame (1760x720 by default, as dumped by qcarcam_probe -d).
// Crops the rear-camera part (x0..x0+cw), converts to RGB and calls cactus_describe N times.
// usage: mirage_probe model.cact frame.raw [-n N] [-x x0] [-w cw] [-o options_json] [-W 1760 -H 720]
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <sys/resource.h>
#include "cactus.h"

static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec + t.tv_nsec / 1e9; }
static double cpu(void) { struct rusage r; getrusage(RUSAGE_SELF, &r);
    return r.ru_utime.tv_sec + r.ru_utime.tv_usec / 1e6 + r.ru_stime.tv_sec + r.ru_stime.tv_usec / 1e6; }

static unsigned char *slurp(const char *p, long *n) {
    FILE *f = fopen(p, "rb"); if (!f) { perror(p); exit(1); }
    fseek(f, 0, SEEK_END); *n = ftell(f); fseek(f, 0, SEEK_SET);
    unsigned char *b = malloc(*n); if (fread(b, 1, *n, f) != (size_t)*n) { perror("read"); exit(1); }
    fclose(f); return b;
}

int main(int argc, char **argv) {
    if (argc < 3) { fprintf(stderr, "usage: %s model.cact frame.raw [-n N] [-x x0] [-w cw] [-o opts]\n", argv[0]); return 2; }
    int W = 1760, H = 720, x0 = 706, cw = 1054, N = 3;
    const char *opts = "{\"sections\":[\"scene\",\"objects\"],\"fields\":[\"bbox\",\"score\"]}";
    for (int i = 3; i < argc - 1; i++) {
        if (!strcmp(argv[i], "-n")) N = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-x")) x0 = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-w")) cw = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-W")) W = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-H")) H = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-o")) opts = argv[++i];
    }
    long mn, fn;
    double t0 = now(), c0 = cpu();
    unsigned char *model = slurp(argv[1], &mn);
    int rc = cactus_load(model, (unsigned long long)mn);
    printf("load rc=%d models=%d %.3fs err=%s\n", rc, cactus_models(), now() - t0, rc < 0 ? cactus_last_error() : "-");
    if (rc < 0) return 1;
    unsigned char *bgr = slurp(argv[2], &fn);
    if (fn < (long)W * H * 3) { fprintf(stderr, "frame too small\n"); return 1; }
    unsigned char *rgb = malloc((size_t)cw * H * 3);
    for (int y = 0; y < H; y++) for (int x = 0; x < cw; x++) {
        const unsigned char *s = bgr + ((size_t)y * W + x0 + x) * 3; unsigned char *d = rgb + ((size_t)y * cw + x) * 3;
        d[0] = s[2]; d[1] = s[1]; d[2] = s[0];
    }
    static char out[1 << 20];
    for (int i = 0; i < N; i++) {
        double a = now(), ca = cpu();
        int n = cactus_describe(rgb, cw, H, opts, "en", NULL, out, sizeof out);
        double dt = now() - a, dc = cpu() - ca;
        printf("RUN %d rc=%d wall=%.3fs cpu=%.3fs cores=%.2f\n", i, n, dt, dc, dc / dt);
        if (n < 0) { printf("err=%s\n", cactus_last_error()); return 1; }
        if (i == 0 || i == N - 1) printf("OUT %s\n", out);
    }
    printf("TOTAL wall=%.2fs cpu=%.2fs\n", now() - t0, cpu() - c0);
    return 0;
}
