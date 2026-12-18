// tfl_detect: run a TFLite detector on a raw qcarcam frame, on the car, with the official
// TFLite 2.16.1 runtime (libtensorflowlite_jni.so / libtensorflowlite_gpu_jni.so from the Maven AARs,
// both export the TFLite C API). Prototypes are declared here so no TF headers are needed.
//
// usage: tfl_detect model.tflite frame.raw mode [-d cpu|gpu] [-t threads] [-n runs] [-x x0] [-w cw]
//                   [-W 1760] [-H 720] [-c conf] [-s stretch]
//   mode: ssd  = MediaPipe/TF detection post-processed outputs (boxes, classes, scores, count)
//         yolo = Ultralytics TFLite export, one output [1, 4+nc, N] (xywh normalised 0..1), NMS here
// Prints per-run timings (preprocess / invoke / postprocess) and DET lines in crop-pixel coordinates.
#include <dlfcn.h>
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <sys/resource.h>

typedef struct TfLiteModel TfLiteModel;
typedef struct TfLiteInterpreterOptions TfLiteInterpreterOptions;
typedef struct TfLiteInterpreter TfLiteInterpreter;
typedef struct TfLiteTensor TfLiteTensor;
typedef struct TfLiteDelegate TfLiteDelegate;
typedef struct { float scale; int32_t zero_point; } TfLiteQuantizationParams;
enum { kTfLiteFloat32 = 1, kTfLiteInt32 = 2, kTfLiteUInt8 = 3, kTfLiteInt8 = 9 };

TfLiteModel *TfLiteModelCreateFromFile(const char *);
TfLiteInterpreterOptions *TfLiteInterpreterOptionsCreate(void);
void TfLiteInterpreterOptionsSetNumThreads(TfLiteInterpreterOptions *, int32_t);
void TfLiteInterpreterOptionsAddDelegate(TfLiteInterpreterOptions *, TfLiteDelegate *);
TfLiteInterpreter *TfLiteInterpreterCreate(const TfLiteModel *, const TfLiteInterpreterOptions *);
int TfLiteInterpreterAllocateTensors(TfLiteInterpreter *);
int TfLiteInterpreterInvoke(TfLiteInterpreter *);
TfLiteTensor *TfLiteInterpreterGetInputTensor(const TfLiteInterpreter *, int32_t);
int32_t TfLiteInterpreterGetOutputTensorCount(const TfLiteInterpreter *);
int32_t TfLiteInterpreterGetInputTensorCount(const TfLiteInterpreter *);
const TfLiteTensor *TfLiteInterpreterGetOutputTensor(const TfLiteInterpreter *, int32_t);
int TfLiteTensorType(const TfLiteTensor *);
int32_t TfLiteTensorNumDims(const TfLiteTensor *);
int32_t TfLiteTensorDim(const TfLiteTensor *, int32_t);
void *TfLiteTensorData(const TfLiteTensor *);
size_t TfLiteTensorByteSize(const TfLiteTensor *);
TfLiteQuantizationParams TfLiteTensorQuantizationParams(const TfLiteTensor *);

// GPU delegate options: declared oversized; the real struct is smaller and is returned via x8.
typedef struct { int32_t is_precision_loss_allowed, inference_preference, p1, p2, p3; char rest[512]; } GpuOpts;
typedef GpuOpts (*GpuDefaultFn)(void);
typedef TfLiteDelegate *(*GpuCreateFn)(const GpuOpts *);

static double now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec + t.tv_nsec / 1e9; }
static double cpu(void) { struct rusage r; getrusage(RUSAGE_SELF, &r);
    return r.ru_utime.tv_sec + r.ru_utime.tv_usec / 1e6 + r.ru_stime.tv_sec + r.ru_stime.tv_usec / 1e6; }

typedef struct { float x1, y1, x2, y2, s; int c; } Det;
static float iou(const Det *a, const Det *b) {
    float ix = fmaxf(0, fminf(a->x2, b->x2) - fmaxf(a->x1, b->x1)), iy = fmaxf(0, fminf(a->y2, b->y2) - fmaxf(a->y1, b->y1));
    float in = ix * iy, u = (a->x2 - a->x1) * (a->y2 - a->y1) + (b->x2 - b->x1) * (b->y2 - b->y1) - in;
    return u > 0 ? in / u : 0;
}
static int cmpdet(const void *a, const void *b) { float d = ((const Det *)b)->s - ((const Det *)a)->s; return d > 0 ? 1 : d < 0 ? -1 : 0; }

static float outval(const TfLiteTensor *t, size_t i) {
    int ty = TfLiteTensorType(t);
    if (ty == kTfLiteFloat32) return ((const float *)TfLiteTensorData(t))[i];
    TfLiteQuantizationParams q = TfLiteTensorQuantizationParams(t);
    if (ty == kTfLiteUInt8) return (((const uint8_t *)TfLiteTensorData(t))[i] - q.zero_point) * q.scale;
    if (ty == kTfLiteInt8) return (((const int8_t *)TfLiteTensorData(t))[i] - q.zero_point) * q.scale;
    return 0;
}

int main(int argc, char **argv) {
    if (argc < 4) { fprintf(stderr, "usage: %s model.tflite frame.raw ssd|yolo [opts]\n", argv[0]); return 2; }
    setvbuf(stdout, NULL, _IONBF, 0);
    const char *dev = "cpu", *mode = argv[3];
    int threads = 4, runs = 20, x0 = 706, cw = 1054, W = 1760, H = 720, stretch = 0;
    float conf = 0.30f, rate = 0;  // rate: cap runs per second (0 = back-to-back)
    for (int i = 4; i < argc - 1; i++) {
        if (!strcmp(argv[i], "-d")) dev = argv[++i];
        else if (!strcmp(argv[i], "-t")) threads = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-n")) runs = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-x")) x0 = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-w")) cw = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-W")) W = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-H")) H = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-c")) conf = atof(argv[++i]);
        else if (!strcmp(argv[i], "-s")) stretch = atoi(argv[++i]);
        else if (!strcmp(argv[i], "-r")) rate = atof(argv[++i]);
    }
    FILE *f = fopen(argv[2], "rb"); if (!f) { perror(argv[2]); return 1; }
    uint8_t *bgr = malloc((size_t)W * H * 3);
    if (fread(bgr, 1, (size_t)W * H * 3, f) != (size_t)W * H * 3) { fprintf(stderr, "short frame\n"); return 1; }
    fclose(f);

    double t0 = now();
    TfLiteModel *m = TfLiteModelCreateFromFile(argv[1]);
    if (!m) { fprintf(stderr, "model load failed\n"); return 1; }
    TfLiteInterpreterOptions *o = TfLiteInterpreterOptionsCreate();
    TfLiteInterpreterOptionsSetNumThreads(o, threads);
    if (!strcmp(dev, "gpu")) {
        void *g = dlopen("libtensorflowlite_gpu_jni.so", RTLD_NOW);
        if (!g) { fprintf(stderr, "dlopen gpu: %s\n", dlerror()); return 1; }
        GpuDefaultFn def = (GpuDefaultFn)dlsym(g, "TfLiteGpuDelegateOptionsV2Default");
        GpuCreateFn cr = (GpuCreateFn)dlsym(g, "TfLiteGpuDelegateV2Create");
        GpuOpts go = def();
        go.is_precision_loss_allowed = getenv("GPU_FP32") ? 0 : 1;  // fp16 by default, like benchmark_model
        if (getenv("GPU_FP32")) { go.p1 = 1; go.p2 = 2; go.p3 = 3; }  // MAX_PRECISION first
        TfLiteDelegate *d = cr(&go);
        if (!d) { fprintf(stderr, "gpu delegate create failed\n"); return 1; }
        TfLiteInterpreterOptionsAddDelegate(o, d);
    }
    TfLiteInterpreter *it = TfLiteInterpreterCreate(m, o);
    if (!it || TfLiteInterpreterAllocateTensors(it)) { fprintf(stderr, "interpreter create/alloc failed\n"); return 1; }
    TfLiteTensor *in = TfLiteInterpreterGetInputTensor(it, 0);
    int ih = TfLiteTensorDim(in, 1), iw = TfLiteTensorDim(in, 2), ity = TfLiteTensorType(in);
    TfLiteQuantizationParams iq = TfLiteTensorQuantizationParams(in);
    printf("INIT dev=%s threads=%d %.3fs input=%dx%d type=%d q=(%g,%d) outputs=%d\n", dev, threads, now() - t0, iw, ih, ity,
           iq.scale, iq.zero_point, TfLiteInterpreterGetOutputTensorCount(it));
    for (int k = 0; k < TfLiteInterpreterGetOutputTensorCount(it); k++) {
        const TfLiteTensor *ot = TfLiteInterpreterGetOutputTensor(it, k);
        printf("  out%d type=%d dims=", k, TfLiteTensorType(ot));
        for (int d = 0; d < TfLiteTensorNumDims(ot); d++) printf("%d ", TfLiteTensorDim(ot, d));
        printf("\n");
    }
    // Letterbox (or stretch) the crop into the input. Scale = r, offsets px,py in input pixels.
    float rx = (float)iw / cw, ry = (float)ih / H;
    if (!stretch) { float r = fminf(rx, ry); rx = ry = r; }
    int nw = (int)(cw * rx + 0.5f), nh = (int)(H * ry + 0.5f), px = (iw - nw) / 2, py = (ih - nh) / 2;
    float *rgbf = malloc((size_t)iw * ih * 3 * sizeof(float));

    Det *dets = malloc(sizeof(Det) * 20000);
    double sp = 0, si = 0, so = 0, c0 = cpu(), w0 = now(), ci = 0;
    int nd = 0;
    for (int r = 0; r < runs; r++) {
        double a = now();
        // bilinear resize + BGR->RGB, values 0..255 in float
        for (int y = 0; y < ih; y++) for (int x = 0; x < iw; x++) {
            float *d = rgbf + ((size_t)y * iw + x) * 3;
            int lx = x - px, ly = y - py;
            if (lx < 0 || ly < 0 || lx >= nw || ly >= nh) { d[0] = d[1] = d[2] = 114; continue; }
            float sx = (lx + 0.5f) / rx - 0.5f, sy = (ly + 0.5f) / ry - 0.5f;
            if (sx < 0) sx = 0; if (sy < 0) sy = 0;
            int ix = (int)sx, iy2 = (int)sy; if (ix > cw - 2) ix = cw - 2; if (iy2 > H - 2) iy2 = H - 2;
            float fx = sx - ix, fy = sy - iy2;
            const uint8_t *p00 = bgr + ((size_t)iy2 * W + x0 + ix) * 3, *p10 = p00 + 3, *p01 = p00 + (size_t)W * 3, *p11 = p01 + 3;
            for (int ch = 0; ch < 3; ch++) {
                int sc = 2 - ch;
                d[ch] = (p00[sc] * (1 - fx) + p10[sc] * fx) * (1 - fy) + (p01[sc] * (1 - fx) + p11[sc] * fx) * fy;
            }
        }
        size_t n = (size_t)iw * ih * 3;
        void *id = TfLiteTensorData(in);
        if (ity == kTfLiteFloat32) {
            float *dst = id;
            if (!strcmp(mode, "yolo")) for (size_t i = 0; i < n; i++) dst[i] = rgbf[i] / 255.f;
            else for (size_t i = 0; i < n; i++) dst[i] = (rgbf[i] - 127.5f) / 127.5f;
        } else if (ity == kTfLiteUInt8) {
            uint8_t *dst = id; for (size_t i = 0; i < n; i++) dst[i] = (uint8_t)(rgbf[i] + 0.5f);
        } else if (ity == kTfLiteInt8) {
            int8_t *dst = id;
            for (size_t i = 0; i < n; i++) { float v = rgbf[i] / 255.f / iq.scale + iq.zero_point; dst[i] = (int8_t)fmaxf(-128, fminf(127, roundf(v))); }
        }
        double b = now(), cb = cpu();
        if (TfLiteInterpreterInvoke(it)) { fprintf(stderr, "invoke failed\n"); return 1; }
        double c = now();
        if (r > 0 || runs == 1) ci += cpu() - cb;
        nd = 0;
        if (!strcmp(mode, "time")) {
            // timing only (e.g. MediaPipe EfficientDet: raw anchor outputs, decoding not implemented)
        } else if (!strcmp(mode, "ssd")) {
            // find boxes [1,N,4], classes [1,N], scores [1,N], count [1]
            const TfLiteTensor *tb = 0, *tc = 0, *ts = 0, *tn = 0;
            for (int k = 0; k < TfLiteInterpreterGetOutputTensorCount(it); k++) {
                const TfLiteTensor *ot = TfLiteInterpreterGetOutputTensor(it, k);
                int nd2 = TfLiteTensorNumDims(ot);
                if (nd2 == 3) tb = ot; else if (nd2 == 1) tn = ot; else if (!tc) tc = ot; else ts = ot;
            }
            // classes vs scores: scores are in 0..1 and mostly non-integer
            int cnt = (int)outval(tn, 0);
            float sum = 0; for (int i = 0; i < cnt; i++) sum += outval(tc, i) - floorf(outval(tc, i));
            if (sum > 0.01f) { const TfLiteTensor *t = tc; tc = ts; ts = t; }
            for (int i = 0; i < cnt; i++) {
                float s = outval(ts, i); if (s < conf) continue;
                Det D = { outval(tb, i * 4 + 1) * iw, outval(tb, i * 4 + 0) * ih, outval(tb, i * 4 + 3) * iw, outval(tb, i * 4 + 2) * ih, s, (int)outval(tc, i) };
                dets[nd++] = D;
            }
        } else {
            const TfLiteTensor *t = TfLiteInterpreterGetOutputTensor(it, 0);
            int A = TfLiteTensorDim(t, 1), B = TfLiteTensorDim(t, 2);
            int transposed = A > B;  // [1,N,4+nc] instead of [1,4+nc,N]
            int C = transposed ? B : A, N = transposed ? A : B, nc = C - 4;
            int norm = 1;  // Ultralytics TFLite export: xywh normalised by the input size
            for (int i = 0; i < N && nd < 20000; i++) {
                int best = 0; float bs = 0;
                for (int k = 0; k < nc; k++) {
                    float v = transposed ? outval(t, (size_t)i * C + 4 + k) : outval(t, (size_t)(4 + k) * N + i);
                    if (v > bs) { bs = v; best = k; }
                }
                if (bs < conf) continue;
                float v[4]; for (int k = 0; k < 4; k++) v[k] = transposed ? outval(t, (size_t)i * C + k) : outval(t, (size_t)k * N + i);
                if (v[2] > 2.f) norm = 0;
                Det D = { v[0] - v[2] / 2, v[1] - v[3] / 2, v[0] + v[2] / 2, v[1] + v[3] / 2, bs, best };
                dets[nd++] = D;
            }
            for (int i = 0; i < nd; i++) if (norm) { dets[i].x1 *= iw; dets[i].x2 *= iw; dets[i].y1 *= ih; dets[i].y2 *= ih; }
            qsort(dets, nd, sizeof(Det), cmpdet);
            int k2 = 0;
            for (int i = 0; i < nd; i++) {
                int keep = 1;
                for (int j = 0; j < k2; j++) if (dets[j].c == dets[i].c && iou(&dets[j], &dets[i]) > 0.45f) { keep = 0; break; }
                if (keep) dets[k2++] = dets[i];
            }
            nd = k2;
        }
        if (r == 0 && getenv("DUMP_OUT")) {  // raw output 0, for CPU-vs-GPU comparison
            const TfLiteTensor *t0 = TfLiteInterpreterGetOutputTensor(it, 0);
            FILE *df = fopen(getenv("DUMP_OUT"), "wb"); if (df) { fwrite(TfLiteTensorData(t0), 1, TfLiteTensorByteSize(t0), df); fclose(df); }
        }
        double e = now();
        if (r > 0 || runs == 1) { sp += b - a; si += c - b; so += e - c; }
        if (rate > 0) { double left = (a + 1.0 / rate) - now(); if (left > 0) { struct timespec ts = { (time_t)left, (long)((left - (time_t)left) * 1e9) }; nanosleep(&ts, NULL); } }
        printf("RUN %d pre=%.1fms invoke=%.1fms post=%.1fms dets=%d\n", r, (b - a) * 1e3, (c - b) * 1e3, (e - c) * 1e3, nd);
    }
    double wall = now() - w0, cp = cpu() - c0;
    int k = runs > 1 ? runs - 1 : 1;
    if (rate > 0) printf("PACED %.1f Hz: whole loop %.1f%% of one core, invoke alone %.1f%% of one core\n", rate, cp / wall * 100, ci / wall * 100 * runs / k);
    printf("MEAN(excl. first) pre=%.1fms invoke=%.1fms post=%.1fms | loop wall=%.2fs cpu=%.2fs => %.0f%% of one core while running back-to-back\n",
           sp / k * 1e3, si / k * 1e3, so / k * 1e3, wall, cp, cp / wall * 100);
    for (int i = 0; i < nd; i++) {
        // back to crop pixels
        float a1 = (dets[i].x1 - px) / rx, b1 = (dets[i].y1 - py) / ry, a2 = (dets[i].x2 - px) / rx, b2 = (dets[i].y2 - py) / ry;
        printf("DET cls=%d score=%.3f box=%.0f,%.0f,%.0f,%.0f\n", dets[i].c, dets[i].s, a1, b1, a2, b2);
    }
    return 0;
}
