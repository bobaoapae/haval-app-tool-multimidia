# Camera detection + low-light probe

Scratch probe, **not wired into the app**. It answers: can the head unit run a people/cars/animals detector on the rear
camera in real time, and enhance night frames? Findings: [DOCS/handoff/CAMERA-DETECTION-PROBE-2026-12-08.md](../../../DOCS/handoff/CAMERA-DETECTION-PROBE-2026-12-08.md).

| File | What it does |
|---|---|
| `tfl_detect.c` | Runs a TFLite detector on a raw BGR frame on the car: `-d cpu\|gpu`, `-r Hz` pacing, `yolo`, `ssd` or `time` modes, prints timings and `DET` lines (crop pixels). Links the TFLite 2.16.1 C API from the Maven AARs (`libtensorflowlite_jni.so`; the GPU delegate is `dlopen`'d from `libtensorflowlite_gpu_jni.so`). `GPU_FP32=1` forces fp32 on the GPU; `DUMP_OUT=file` writes the raw output 0. |
| `mirage_probe.c` | Cactus Mirage `cactus_describe` on a raw frame (links `libcactus.a` 4.0.0 android-arm64 + `cactus.h` from Hugging Face `Cactus-Compute/cactus`). |
| `zdce_bench.c` | One-core CPU timing: LUT curve build/apply and the Zero-DCE++ CNN + curve apply. Weights from `lowlight.py export`. |
| `lowlight.py` | Reads the official Zero-DCE++ `Epoch99.pth` without PyTorch (restricted unpickler), runs it in numpy, builds the LUT and writes side-by-side sheets (`--synthetic-night` darkens a day frame and labels it). |
| `render.py` | Draws Mirage or `tfl_detect` boxes on the rear crop; writes a synthetic-night raw frame. |

## Build (Windows, NDK 27)

```powershell
$cc = "$env:LOCALAPPDATA\Android\Sdk\ndk\27.1.12297006\toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android28-clang.cmd"
& $cc -O2 tfl_detect.c -L<aar>/jni/arm64-v8a -ltensorflowlite_jni -ldl -lm -o tfl_detect
& "$($cc -replace 'clang.cmd','clang++.cmd')" -O2 -x c mirage_probe.c -x none -I<cactus> <cactus>/libcactus.a -static-libstdc++ -lm -llog -o mirage_probe
& $cc -O3 -ffast-math zdce_bench.c -lm -o zdce_bench
```

## Models

YOLO: Ultralytics `.pt` → `YOLO(...).export(format='onnx', imgsz=320, opset=17, simplify=True)` →
`onnx2tf -i m.onnx -o out -b 1 -tb tf_converter`. The default `flatbuffer_direct` backend produced dynamic tensors the
GPU delegate rejects. Ultralytics' own TFLite export is Linux/macOS-only.

## Rules

Frames come from `scripts/experimental/qcarcam-direct-probe/qcarcam_probe -n 3 -d file` (root), only when Impulse's
`:camera` process has no `impulse-cam-ais` thread and nobody is using the camera/AVM. Otherwise use `screencap -d 4` of
the cluster (display 3) while it shows the camera. The detector binaries never open the camera.

## Harness: the app's own GlFanout on the car, no install, no camera

`harness/FxMain.java` + `harness/FxHarness.java` load the debug APK in an app_process classloader, as
`qcarcam-direct-probe/harness` does, and drive `GlFanout` with a stored BGR frame at 30 fps into an ImageReader. The
options are forced (`CameraVisionSettings.overrideForHarness`) and the model comes from a file
(`CameraDetector.modelFileForHarness`). The run prints the whole process's CPU and writes the last output frame as RGBA.

```
javac -source 8 -target 8 -cp "android.jar;app/build/tmp/kotlin-classes/debug;kotlin-stdlib.jar" harness/*.java   # then d8 → classes.dex
app_process -Djava.class.path=fx.dex /system/bin FxMain /data/local/tmp/fxh/impulse.apk fx.dex \
    <frame.raw 1760x720 BGR> <out.rgba> off|enhance|detect|both <model.tflite> <seconds> camera|full|birdseye [w h]
```
With `FX_SUB=1` a second output stands for a hub subscriber (widget, recorder) and its frame goes to `<out>.sub.rgba`: it
must stay plain. The output is 1054 × 720 by default (pass `1760 720` for `full`). The APK path must be absolute, or its native libraries are
not found. The first detector load writes the GPU program cache next to the model.
