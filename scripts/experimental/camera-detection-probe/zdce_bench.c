// zdce_bench: CPU timing on the car for the two low-light options, one thread, plain C (-O3, autovectorised).
//  A) LUT curve: luma histogram on a 1/8 subsample + 256-entry LUT build + per-pixel apply (full rear crop)
//  B) Zero-DCE++: the 7-layer depthwise-separable CNN at 1/scale resolution (curve map), then the
//     8-iteration curve apply at full rear-crop resolution.
// In Impulse, both per-pixel applies would run in the camera fragment shader; only the LUT build /
// the CNN would run elsewhere (CPU or GPU) at a low rate.
// usage: zdce_bench weights.bin frame.raw [-s scale] [-n runs] [-x x0]
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec + t.tv_nsec / 1e9; }
enum { W = 1760, H = 720 };
static float *Wt[28];
static const int CH[8][2] = {{0, 0}, {3, 32}, {32, 32}, {32, 32}, {32, 32}, {64, 32}, {64, 32}, {64, 3}};

static void csdn(const float *in, int C, int O, int h, int w, const float *dw, const float *db, const float *pw, const float *pb,
                 float *tmp, float *out, int act) {
    for (int c = 0; c < C; c++) {
        const float *x = in + (size_t)c * h * w; float *t = tmp + (size_t)c * h * w; const float *k = dw + c * 9;
        for (int y = 0; y < h; y++) for (int xx = 0; xx < w; xx++) {
            float s = db[c];
            for (int dy = -1; dy <= 1; dy++) { int yy = y + dy; if (yy < 0 || yy >= h) continue;
                for (int dx = -1; dx <= 1; dx++) { int x2 = xx + dx; if (x2 < 0 || x2 >= w) continue;
                    s += x[yy * w + x2] * k[(dy + 1) * 3 + dx + 1]; } }
            t[y * w + xx] = s;
        }
    }
    int n = h * w;
    for (int o = 0; o < O; o++) {
        float *d = out + (size_t)o * n; const float *k = pw + o * C;
        for (int i = 0; i < n; i++) d[i] = pb[o];
        for (int c = 0; c < C; c++) { const float *t = tmp + (size_t)c * n; float kc = k[c]; for (int i = 0; i < n; i++) d[i] += kc * t[i]; }
        if (act == 1) for (int i = 0; i < n; i++) d[i] = d[i] > 0 ? d[i] : 0;
        else if (act == 2) for (int i = 0; i < n; i++) d[i] = tanhf(d[i]);
    }
}

int main(int argc, char **argv) {
    if (argc < 3) { fprintf(stderr, "usage: %s weights.bin frame.raw [-s scale] [-n runs] [-x x0]\n", argv[0]); return 2; }
    int scale = 12, runs = 10, x0 = 706;
    for (int i = 3; i < argc - 1; i++) {
        if (!strcmp(argv[i], "-s")) scale = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-n")) runs = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-x")) x0 = atoi(argv[++i]);
    }
    FILE *f = fopen(argv[1], "rb"); if (!f) { perror(argv[1]); return 1; }
    for (int l = 1; l <= 7; l++) {
        int C = CH[l][0], O = CH[l][1]; int sz[4] = {C * 9, C, O * C, O};
        for (int k = 0; k < 4; k++) { float *p = malloc(sz[k] * 4); if (fread(p, 4, sz[k], f) != (size_t)sz[k]) { fprintf(stderr, "short weights\n"); return 1; } Wt[(l - 1) * 4 + k] = p; }
    }
    fclose(f);
    f = fopen(argv[2], "rb"); unsigned char *bgr = malloc(W * H * 3);
    if (!f || fread(bgr, 1, W * H * 3, f) != W * H * 3) { fprintf(stderr, "frame\n"); return 1; }
    fclose(f);
    int cw = W - x0, n = cw * H;
    float *img = malloc((size_t)n * 3 * 4), *outp = malloc((size_t)n * 3 * 4);
    for (int y = 0; y < H; y++) for (int x = 0; x < cw; x++) for (int c = 0; c < 3; c++)
        img[(size_t)c * n + y * cw + x] = bgr[((size_t)y * W + x0 + x) * 3 + (2 - c)] / 255.f;
    int h = H / scale, w = cw / scale, m = h * w;
    float *xd = malloc((size_t)m * 3 * 4), *buf[7], *tmp = malloc((size_t)m * 64 * 4), *cat = malloc((size_t)m * 64 * 4);
    for (int i = 0; i < 7; i++) buf[i] = malloc((size_t)m * 32 * 4);
    double tl = 0, ta = 0, tc = 0, tz = 0, chk = 0; float meanr = 0;
    for (int r = 0; r < runs; r++) {
        // ---- A) LUT ----
        double a = now();
        int hist[256] = {0}, cnt = 0; double sum = 0;
        for (int y = 0; y < H; y += 8) for (int x = 0; x < cw; x += 8) {
            int i = y * cw + x; float Y = 0.299f * img[i] + 0.587f * img[n + i] + 0.114f * img[2 * n + i];
            hist[(int)(Y * 255)]++; sum += Y; cnt++; }
        float mean = sum / cnt; if (mean < 1e-3f) mean = 1e-3f;
        float g = logf(0.42f) / logf(mean); if (g < 0.3f) g = 0.3f; if (g > 1) g = 1;
        float lut[256]; double cdf = 0, lim = 4.0 * cnt / 256, tot = 0;
        for (int i = 0; i < 256; i++) tot += hist[i] < lim ? hist[i] : lim;
        for (int i = 0; i < 256; i++) { cdf += hist[i] < lim ? hist[i] : lim; float v = i / 255.f;
            float l = 0.65f * powf(v, g) + 0.35f * (float)(cdf / tot); if (l > v * 6) l = v * 6; if (i && l < lut[i - 1]) l = lut[i - 1]; lut[i] = l; }
        double b = now();
        for (int i = 0; i < n; i++) {
            float Y = 0.299f * img[i] + 0.587f * img[n + i] + 0.114f * img[2 * n + i];
            float gn = Y > 1e-4f ? lut[(int)(Y * 255)] / Y : 1; if (gn > 6) gn = 6;
            for (int c = 0; c < 3; c++) { float v = img[c * n + i] * gn; outp[c * n + i] = v > 1 ? 1 : v; }
        }
        for (int i = 0; i < n * 3; i += 97) chk += outp[i];  // keep the apply from being optimised away
        double c = now();
        // ---- B) Zero-DCE++ CNN at 1/scale ----
        for (int ch = 0; ch < 3; ch++) for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float s = 0; int yy = y * scale, xx = x * scale;  // box-average downscale
            for (int dy = 0; dy < scale; dy += 2) for (int dx = 0; dx < scale; dx += 2) s += img[(size_t)ch * n + (yy + dy) * cw + xx + dx];
            xd[(size_t)ch * m + y * w + x] = s / ((scale + 1) / 2 * ((scale + 1) / 2)); }
#define L(i) Wt[((i) - 1) * 4], Wt[((i) - 1) * 4 + 1], Wt[((i) - 1) * 4 + 2], Wt[((i) - 1) * 4 + 3]
        csdn(xd, 3, 32, h, w, L(1), tmp, buf[1], 1);
        csdn(buf[1], 32, 32, h, w, L(2), tmp, buf[2], 1);
        csdn(buf[2], 32, 32, h, w, L(3), tmp, buf[3], 1);
        csdn(buf[3], 32, 32, h, w, L(4), tmp, buf[4], 1);
        memcpy(cat, buf[3], (size_t)m * 32 * 4); memcpy(cat + (size_t)m * 32, buf[4], (size_t)m * 32 * 4);
        csdn(cat, 64, 32, h, w, L(5), tmp, buf[5], 1);
        memcpy(cat, buf[2], (size_t)m * 32 * 4); memcpy(cat + (size_t)m * 32, buf[5], (size_t)m * 32 * 4);
        csdn(cat, 64, 32, h, w, L(6), tmp, buf[6], 1);
        memcpy(cat, buf[1], (size_t)m * 32 * 4); memcpy(cat + (size_t)m * 32, buf[6], (size_t)m * 32 * 4);
        csdn(cat, 64, 3, h, w, L(7), tmp, buf[0], 2);
        double d = now();
        // ---- curve apply, full res, nearest-upsampled curve map (the shader would sample it bilinearly) ----
        meanr = 0;
        for (int c2 = 0; c2 < 3; c2++) for (int y = 0; y < H; y++) {
            int sy = y / scale; if (sy >= h) sy = h - 1;
            for (int x = 0; x < cw; x++) {
                int sx = x / scale; if (sx >= w) sx = w - 1;
                float rr = buf[0][(size_t)c2 * m + sy * w + sx], v = img[(size_t)c2 * n + y * cw + x];
                for (int k = 0; k < 8; k++) v = v + rr * (v * v - v);
                outp[(size_t)c2 * n + y * cw + x] = v; } }
        for (int i = 0; i < n * 3; i += 97) chk += outp[i];
        for (int i = 0; i < m * 3; i++) meanr += buf[0][i]; meanr /= m * 3;
        double e = now();
        if (r) { tl += b - a; ta += c - b; tc += d - c; tz += e - d; }
    }
    int k = runs - 1;
    printf("crop %dx%d, CNN at %dx%d (scale %d), 1 thread, %d runs\n", cw, H, w, h, scale, k);
    printf("LUT: build %.2f ms, CPU apply full-res %.1f ms\n", tl / k * 1e3, ta / k * 1e3);
    printf("ZeroDCE++: CNN %.1f ms, CPU apply full-res %.1f ms, mean curve param %.4f (chk %.0f)\n", tc / k * 1e3, tz / k * 1e3, meanr, chk);
    return 0;
}
