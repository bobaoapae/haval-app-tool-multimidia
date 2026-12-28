# Camera detection + night enhancement probe — 2026-12-08

Probe only. **No app code changed, nothing installed.** Code: [scripts/experimental/camera-detection-probe/](../../scripts/experimental/camera-detection-probe/)
(`tfl_detect.c`, `mirage_probe.c`, `zdce_bench.c`, `lowlight.py`, `render.py`, README). Images: [camera-detection-probe/](camera-detection-probe/).

## Answer

**Yes for cars and people, in real time, on the GPU, but only with one specific setup: YOLOv8n at 320 input on the
TFLite GPU delegate.** It runs in **16–17 ms per frame**. Capped at 10 detections per second, it costs
**~18–20% of one CPU core** for the whole detector process. That figure includes a naive CPU resize step that in
Impulse would be done in the shader.

- **Mirage runs, but it is a scene describer, not a live detector.** It needs 1.1–1.9 s per frame on 2–2.6 cores.
  It works on Android 9 with the official binaries. Its boxes are good on daylight cars.
- **Night enhancement is cheap if it is a plain tone curve (LUT).** Building the curve costs 0.2 ms of CPU and the
  per-pixel step belongs in the camera shader. **Zero-DCE++** also works: its network costs 22 ms on one core at
  87x60. On these frames it does not look better than the LUT, and it washes out the host's guide lines more.
  Neither method invents content.
- **Animals:** untested. No animal appeared in any frame.
- **People at night:** untested. The real night scene had no person in it.

Things that do **not** work on this unit:

| What | Problem |
|---|---|
| NNAPI | There is no vendor driver. It falls back to the reference CPU path at 550–980 ms per frame. |
| YOLO11n on the GPU delegate (TFLite 2.16.1) | Runs fast but gives **wrong output**: scores 0.23 instead of 0.87, and boxes are off. On the CPU it matches the PC exactly. YOLOv8n is correct on the GPU, so the likely cause is YOLO11's attention block (C2PSA: BATCH_MATMUL + SOFTMAX). |
| Any model at **416 on the GPU** | **Hangs mid-stream**: 4 of 4 runs stopped after 3–16 frames. The thread waits in `hab_msg_dequeue`, the hypervisor GPU-memory path. This is the same family as Impulse's known WebView GPU freezes. 320 never hung (4 of 4 runs of 30 frames). The kernel and system logs showed no GPU fault. |

## Setup

- **Car:** SM8150 "msmnile" (4x Cortex-A76 + 4x A55, Adreno 640), Android 9. 192.168.33.211 in the morning, 192.168.33.160 at night.
  System load average was 4–7 during every run; the car's system is busy on its own.
- **Day frames (07:51):** 3 raw BGR 1760x720 frames from `qcarcam_probe -n 3 -d`, taken while Impulse's camera was idle.
  The rear-camera crop is x = 706..1760 (1054x720).
- **Night frames (22:20):** Impulse's own camera stream was open the whole evening (the Minimalist cluster camera),
  so I did **not** open the camera. Instead I took `screencap -d 4` (display 3 = cluster) while the cluster was showing the
  rear camera, and cropped the camera area to 1000x570. These are **real night pixels, but scaled by the cluster
  and carrying the theme's vignette**. They are not raw qcarcam frames. The car was parked in P in a dark street with no person around.
- **Runtimes:**
  - TFLite 2.16.1 from Maven Central: `libtensorflowlite_jni.so` and `libtensorflowlite_gpu_jni.so`. Both export the C API, so `tfl_detect.c` links them directly.
  - The official `benchmark_model` nightly.
  - Cactus 4.0.0 `libcactus.a` + `mirage.cact` from Hugging Face. SHA-256 matches the release manifest.
  - Zero-DCE++ official `Epoch99.pth` from the author's GitHub repo, run without PyTorch: `lowlight.py` reads it with a restricted unpickler, and the C/numpy versions agree to 3 digits.
- **Models:** Ultralytics `yolo11n.pt` and `yolov8n.pt`, converted `.pt` → ONNX (Ultralytics, simplified, static) → `onnx2tf -tb tf_converter`.
  Ultralytics' own TFLite export only runs on Linux and macOS. onnx2tf's new default backend (`flatbuffer_direct`) wrote
  channel-first slices with -1 sizes, which the GPU delegate rejects as dynamic tensors, so I used its classic `tf_converter` backend.
  The TFLite outputs match the PyTorch weights on the PC (e.g. 0.88/0.84/0.44 vs 0.87/0.84/0.36).

## Numbers

### Detector latency on the car (rear crop, letterboxed)

Two tools measured these. `tfl_detect` gives per-frame invoke time and has its own pre/post code. `benchmark_model` gives CPU numbers with XNNPACK.
The C API in this AAR does **not** enable XNNPACK by default, so `tfl_detect`'s CPU numbers are about 2x slower and are not used here.

| Model | GPU (fp16, OpenCL) | CPU 4 threads (XNNPACK) | NNAPI |
|---|---|---|---|
| **YOLOv8n 320** | **16–17 ms** (bm 17.4 ms), correct | 79 ms (no XNNPACK: 172 ms) | 977 ms (3 delegate kernels) |
| YOLOv8n 416 | 24–25 ms, **hangs after 3–16 frames** | 139 ms | – |
| YOLO11n 320 | 17.5 ms, **wrong output** | 79 ms, correct | – |
| YOLO11n 416 | 20.6 ms, **wrong output** | 138 ms, correct | – |
| EfficientDet-Lite0 320 (MediaPipe, Apache-2.0) | 25 ms | 70–85 ms (int8: 56 ms) | 550 ms |

- **Paced CPU cost**, whole `tfl_detect` process, YOLOv8n 320 on the GPU, 80–120 runs:
  - 10 Hz: **17.5–19.6% of one core**. Of that, 12–14% is inside invoke: the GPU driver waits on the CPU. The rest is my CPU resize (~4 ms per frame) and decoding.
  - 15 Hz: 36.7% (24.4% in invoke).
  - Run back to back (~55 Hz), it saturates about 70–90% of one core.
- **CPU-only is not a live option:** YOLOv8n 320 at 2 Hz costs ~1 full core.
- **GPU start-up:** building the kernels takes 3.7–5 s at 320 and 6.6–9.5 s at 416. TFLite's GPU serialization cache would cut this after the first run; not tested.

### What the detectors found on real frames (class filter: person / vehicles / animals)

| Frame | YOLOv8n 320 GPU | YOLOv8n 416 | YOLO11n (CPU) | Mirage |
|---|---|---|---|---|
| day1 | 3 cars (0.89, 0.87, 0.51) | 3 cars (0.90, 0.87, 0.73) | 3–4 cars; 416 also finds the half-hidden van at the left edge (0.43) | 4 cars + tree / road / street light; the guide lines are called "road line" |
| day2 (person walking ~10 m away, behind the parked cars) | 4 cars, **no person** | 4 cars + **person 0.39** | 320: person 0.30; 416: none | 3 cars, **person 0.31** + a probable false second "person" (0.32) |
| day3 | 4 cars (two at 0.26–0.27) | 4 cars | 3–4 cars | – |
| synthetic night (day1 darkened, see below) | 4 cars, the distant one drops to 0.27 | 3 cars | 3 cars | 3 cars; the distant car is called a "bin" |
| real night 1–3 (empty street, one car half-hidden at the right edge) | nothing | nothing | nothing (one "toothbrush" 0.23 on the guide lines, LUT-enhanced, 416) | "digital graphic / logo": it describes the guide-line overlay |

Takeaways:

- **Cars at 5–15 m:** found every time with scores of 0.86–0.91.
- **Small or hidden targets** (the van at the edge, a person 10 m away behind cars) score 0.26–0.43. An alert would need a
  threshold near 0.3 plus confirmation across frames. 416 helps, but 416 hangs on the GPU.
- **No false alarm for person/vehicle classes** on these 9 frames. The one bad box ("toothbrush") is a class the filter drops.
- **At night**, the car at the right edge is missed raw and enhanced alike. Enhancement did not help the detector on these frames.

![YOLOv8n 320 on the GPU, day1](camera-detection-probe/yolov8n320-gpu-day1.jpg)
![YOLOv8n 416, day2: the person behind the parked cars (red)](camera-detection-probe/yolov8n416-gpu-day2-person.jpg)
![Mirage boxes, day1](camera-detection-probe/mirage-day1.jpg)

### Mirage

- Loads in 0.07 s. RSS was not measured on the car.
- `describe` takes **1.1–1.9 s** of wall time at 2.0–2.6 cores (the engine picks up to 4 fast cores). Objects-only is no faster than scene + objects.
  The model works on a fixed 512 px canvas.
- Boxes come on a 0–1000 scale and the object names are open-vocabulary.
- **Usable as:** a scene describer every few seconds ("parking lot, daylight"), or a second opinion on a confirmed YOLO detection.
- **Not usable as:** live boxes. It is too slow, and on the night frames it described the overlay instead of the scene.
- An independent evaluation ([shivpratapsinghpanwar/mirage-humanoid-perception-eval](https://github.com/shivpratapsinghpanwar/mirage-humanoid-perception-eval))
  reports about 34% COCO recall vs 51% for a YOLO nano, and calls it unsuitable for safety-relevant perception. That matches what I saw.

### Low-light

The low-light methods were timed on one A76 core in plain C (`zdce_bench.c`) on the 1054x720 rear crop:

| Step | Time | Where it would run in Impulse |
|---|---|---|
| LUT: histogram on a 1/8 subsample + 256-entry curve | **0.2 ms** | CPU or GPU, 2–5 Hz |
| LUT: per-pixel apply | 7 ms on CPU | camera fragment shader (one texture fetch) |
| Zero-DCE++ network at 87x60 / 131x90 / 263x180 | **22 / 59 / 253 ms** | CPU at 1–2 Hz, or GPU |
| Zero-DCE++ per-pixel apply (8 curve iterations) | 12–13 ms on CPU | camera fragment shader |

How each method works:

- **LUT:** adaptive gamma (mean luma → 0.42), mixed with 35% clipped histogram equalisation. Gain is capped at 6x so that black noise is not blown up, and colour is kept by scaling RGB with the luma gain.
- **Zero-DCE++:** the official weights at scale 12, as in the author's test script.

![Low-light, SYNTHETIC night (a day frame darkened by software)](camera-detection-probe/lowlight-synthetic-night-day1.jpg)
![Low-light, REAL night 22:20 (cluster screenshot)](camera-detection-probe/lowlight-real-night-2220.jpg)

- **Synthetic night** (day1 in linear light x0.06 plus shot/read noise; labelled in the image): both methods bring the mean luma from 0.14 to 0.44–0.48. Both look natural. Zero-DCE++ lifts the shadows more and fades the overlay colours.
- **Real night** (mean luma 0.17): both reveal the wall on the left and a parked car on the right that is almost invisible raw. The LUT shows the car more clearly; Zero-DCE++ is hazier.
  Both brighten the theme's vignette (that's an artefact of using a screenshot) and amplify the sensor noise. The real camera's own processing already lifts the image.
- **Neither invents content.** Both are monotonic per-pixel curves; Zero-DCE++ only picks the curve strength per region.
- **The guide lines are part of the image the host sends.** Any enhancement changes their colour too, and the LUT preserves them better.

## Recommendation: how this would fit into GlFanout

The order of steps below matters.

1. **Detector input from the camera's GPU buffer, rear crop only.**
   - On GlFanout's GL thread, after `drainCamera` has bound the external texture, draw the rear-camera region
     (`cameraRegion(VARIANT_CAMERA)`, the same `.bgr` swizzle) into a small **320x320 RGBA FBO**, letterboxed. That costs one extra draw.
   - Hand that FBO to the detector thread at **≤10 Hz**, through a one-slot mailbox (latest frame wins, drop if busy).
   - First version: `glReadPixels` of 320x320x4 (400 KB, about 1 ms) into the TFLite input tensor. Later: GL↔CL buffer sharing to skip the copy.
     This is not measured on this GPU yet.
2. **Detector thread:** TFLite GPU delegate (OpenCL), **YOLOv8n at 320**, fp16.
   - Build it once, when the camera stream starts, on the worker thread; init takes 4–5 s. Use the delegate's serialization cache.
   - Add a **watchdog**: if one invoke takes more than ~500 ms (the `hab` stall), turn detection off for the session and log it to the durable diagnostics.
     Never block GlFanout on the detector.
   - Decoding and NMS on the CPU take 1.5–3 ms (8400/2100 candidates).
   - Keep only persons, vehicles and common animals.
3. **Tracking:** a simple IoU tracker. Show a box after 2 of the last 3 detections and hold it ~300 ms after the target disappears.
   Thresholds: about 0.30 for persons and animals, 0.40 for vehicles.
4. **Overlay in the camera shader:** pass up to about 8 boxes per frame as a `uniform vec4[8]` in camera-texture coordinates, plus a colour per class.
   The fragment shader draws a 2–3 px outline (optionally a light tint) where `vUv` falls on a box edge. This needs no extra pass, no CPU drawing,
   and the recorder's encoder Surface gets the same image. Boxes lag the image by about 1 detection period (≤100 ms + 17 ms);
   that's acceptable for parked/slow reversing, but should be stated in the UI.
5. **Night enhancement:** a 256x1 LUT texture sampled in the same shader, updated at 2–5 Hz from a luma histogram of the same
   320x320 downscale. That's 0.2 ms of CPU, so it is nearly free. Turn it on by the car's light sensor or headlight state, or by
   mean luma below about 0.25. Offer Zero-DCE++ only as a later experiment; on these frames it is not clearly better.
6. **The bird's-eye view is excluded.** It is host-composed, with stitched seams and a fake car, and the detector would misfire there.

Expected total cost: the ~18% of a core measured at 10 Hz, minus the CPU resize Impulse would not do, plus one small FBO draw and
readback per detection. GPU contention with the cluster WebView and the other GlFanout outputs is **not measured (A confirmar)**.

### Open points (A confirmar)

- **Licence:** the Ultralytics YOLO weights are **AGPL-3.0**. Check this against how Impulse is distributed before shipping them.
  EfficientDet-Lite0 (Apache-2.0) is the license-clean fallback: 25 ms on the GPU. Its anchor decoding was not implemented in this probe.
- **People and animals at night, animals at all:** not tested. This needs someone (or a dog) behind the car, with the camera free.
- **Night frames straight from qcarcam**, not the cluster screenshot: not taken. Impulse's stream was open all evening.
- **The 416 GPU hang:** does it also stall other GPU clients, such as the cluster? Unknown. Does a newer GPU delegate fix it, or the YOLO11 output?
  LiteRT 2.x moved the GPU into a new accelerator API, so it was not a drop-in test.
- **GPU load next to the WebView cluster and the CarPlay/AA projections:** not measured.

## Commands and state left behind

- **Car:** `/data/local/tmp/detp/` (shell-owned, about 140 MB) holds `tfl_detect`, `mirage_probe`, `zdce_bench`, `bm`
  (`benchmark_model`), the TFLite 2.16.1 `.so`s, `mirage.cact`, the `c_yolo*` and EfficientDet models, and the 3 day frames, the synthetic night frame and night1 as raw files.
  `/data/local/tmp/det/` (root raw dumps) was deleted. Impulse was not touched.
- **PC:** the PyTorch/TensorFlow venv and its caches (about 3 GB, all in the session scratchpad) were deleted after the export.
- **Example runs:**
  ```
  export LD_LIBRARY_PATH=/data/local/tmp/detp
  ./tfl_detect c_yolov8n_320_float32.tflite day1.raw yolo -d gpu -n 80 -r 10 -c 0.25      # paced 10 Hz, prints PACED/MEAN/DET
  ./tfl_detect c_yolov8n_320_float32.tflite night1.raw yolo -d gpu -W 1000 -H 570 -x 0 -w 1000
  ./bm --graph=c_yolov8n_320_float32.tflite --num_threads=4        # CPU with XNNPACK
  ./mirage_probe mirage.cact day1.raw -n 3
  ./zdce_bench zdce_weights.bin day1.raw -s 12 -n 8
  ```

---

## Addendum 2026-12-09: in the app, behind two options (both off by default)

Marcel asked for both features as user options, for brightness that also keeps contrast and holds bloom down, and for a
highlight of the object's outline (colour + brightening) with label and confidence instead of a box. Built and checked on the
car through an off-app harness (Impulse's own `GlFanout` from the new APK, stored frames, shell uid, **no install, no camera**).
**Not yet seen in the installed app with the live camera.** Design: [docs/architecture/camera-vision.md](../../docs/architecture/camera-vision.md).

**Options** (Configurações → Segurança): "Realçar câmera no escuro" (`cameraEnhance`) and "Destacar pessoas, animais e
veículos" (`cameraDetect`). With both off, GlFanout draws with the same programs as before and runs nothing new.

**Detector:** YOLOv8n-**seg** 320, fp16 (Ultralytics official `yolov8n-seg.pt` → ONNX → onnx2tf 1.28.8), 6.9 MB, in the APK.
The repo is AGPL-3.0-or-later, so the AGPL-3.0 weights fit (notice in `assets/licenses/camera-detect/NOTICE`). That settles the
licence point above.

| Car GPU (Adreno 640), 320 | Result |
|---|---|
| `tfl_detect`, seg model, back-to-back | invoke 23.4 ms (detection-only v8n: 16–17 ms) |
| GPU vs CPU output | same top-10 scores; boxes within 0.2 px, mask coefs within 0.011 |
| 10 Hz soak, 1800 runs (3 min) | no hang; 21.7 % of one core, 14.7 % in invoke |
| In GlFanout (harness), steady state | 8.7 runs/s; invoke 27 ms, whole run 32 ms |
| Whole process, both options on vs off, 75 s | 45 % vs 20 % of one core → **+25 %** (the 20 % is the harness's own frame upload) |
| Enhancer alone vs off | +2–4 % of one core |
| Model load | 14.6 s cold → **2.0–2.4 s** with the GPU program cache (`setSerializationParams`) |

![Full view: detections on the rear pane only](camera-detection-probe/app-detect-full-day2.jpg)

The person at the left edge (black clothes, ~10 m) is still missed at 320, as in the probe.

**Enhancer:** per-tile curves (10 × 4 tiles, CLAHE-like) from a 160 × 64 luma readback at ~3 Hz, smoothed over ~1 s. The
curves do four things:
- gamma toward a 0.42 mean, as far as the frame is dark (day frames come out identical, 133.2 → 133.0 mean);
- clipped local equalisation;
- a soft knee above 0.72 against bloom;
- a black point at the darkest 0.5 %, which avoids the grey haze of the first version.

Night results:
- **Synthetic night:** mean 37 → 90, p1–p99 9–65 → 24–224.
- **Real night (cluster screenshots):** mean 39 → 93, p1–p99 2–148 → 12–226.

![Night: off | on (synthetic night; two real night cluster frames)](camera-detection-probe/app-enhance-night-sheet.jpg)

**Still open (A confirmar):**
- the look on the live camera at night, inside the installed app (tuning constants are in `CameraToneCurves`);
- people and animals at night;
- GPU contention with the WebView cluster and the projections in real use;
- GPU memory held while the option is on.
