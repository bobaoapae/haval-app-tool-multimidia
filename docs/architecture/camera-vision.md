# Camera vision: night enhancer + rear detector

> **2026-12-11:** detection is parked (owner: unreliable at speed). `CameraVisionSettings.DETECTION_ENABLED = false`
> ignores what the theme sends; the code and model are still there. Minimalist 1.0.12 dropped its "Detecção de objetos"
> row and always sends `detect = false`. The night enhancer gained a de-bloom step, see "De-bloom" below.

Two options on the camera stream drawn by `streams/GlFanout.kt`. They are set by the cluster theme through
`window.Android.setClusterCameraVision(enhance, detect)` (bridge 1.0.5); the app's own settings no longer show them
(removed 2026-12-10). Minimalist 1.0.11 has them under Câmera > Avançado: "Melhoria noturna" (default Sim) and
"Detecção de objetos" (default Não), and sends its saved values each time it loads. Until a theme sends them both are
off, and GlFanout then uses its original programs and does no readback. Measurements: `DOCS/handoff/CAMERA-DETECTION-PROBE-2026-12-08.md`, addendum 2026-12-09.

| Piece | File | What it does |
|---|---|---|
| Options | `streams/CameraVisionSettings.kt` | `cameraEnhance` / `cameraDetect` in `haval_prefs`, written by `set()` (bridge), read live. Warms the detector up when turned on (45 s after start if it is already on at boot) and releases it when turned off. |
| De-bloom | `streams/CameraVeil.kt` | Pure maths: the lamp-glow veil per readback cell (dark channel, local min, blur), scaled by darkness. |
| SCI | `streams/CameraSci.kt` | SCI's illumination network (CVPR 2022, MIT, "easy" weights, BN folded) as GLSL: conv1 pass + conv2/conv3 in the picture shader. |
| Curves | `streams/CameraToneCurves.kt` | Pure maths: 10 × 4 tile curves (64 bins) from a luma readback. |
| Detector maths | `streams/CameraDetections.kt` | YOLOv8(-seg) decode (score ≥ 0.30, every class), per-class NMS, IoU tracker (2 of 3 runs, 350 ms hold, box eased 0.6 per run), 160 × 160 mask: the instance logit interpolated between the 80 × 80 protos, 0.5 on the edge, 40 % of the last mask kept. |
| Detector | `streams/CameraDetector.kt` | TFLite 2.16.1 + GPU delegate on thread `impulse-cam-detect`, at most 10 Hz. Label chips drawn with Canvas. Durable `camera_detect` events: `ready`, `stats` every 60 s, `stalled`, `init_failed`, `run_failed`, `released`. |
| Drawing | `streams/GlFanout.kt` | `visionTick()` after each camera frame. It does three things: updates the curves (~3 Hz), reads the rear crop back into the detector's 320 input when it is idle, and uploads the newest mask and label textures. `drawCameraQuad()` switches to the effects program only when an option is on. `drawLabels()` maps boxes through the last `fillQuad` window. |

Rules kept:
- the GL thread never waits on the detector;
- a run longer than 2 s parks the detector for the process;
- the bird's-eye view never gets the mask (the shader masks only `x >= rear crop`);
- the detector reads the **raw** camera, not the enhanced one, shrunk with 4 bilinear taps per pixel (`camDet`): one tap
  aliased, which cost a dark SUV 0.44 → 0.32 (car frame, 2026-12-10);
- the shader tints and brightens inside the mask and draws a thin outline where the mask crosses 0.5; the track's fade
  rides in the mask's rgb (tint × fade).

The effects are drawn only on the cluster's own camera picture (the output Impulse does not own,
`ClusterCameraHost`). Hub subscribers - impulse-home's widgets and its recorder - get the plain camera, so recordings
keep the raw image (owner, 2026-12-10: enhancement/detection for recordings, if ever, as post-processing in the player).
Nothing is computed while only subscribers watch.

While detection is on for a shown rear picture and the model is still loading (2-9 s), GlFanout draws a small pulsing
"Detecção iniciando" chip centred at the bottom of the picture, above the theme's bottom bar (`drawLoadingChip`, `CameraDetector.ready` / `failed`).

Model: `assets/camera_detect/yolov8n_seg_320_f16.tflite`. It is stored uncompressed (`noCompress "tflite"`) and memory-mapped.
Its GPU program is cached under `codeCacheDir`, token `MODEL_TOKEN`: change the token when the model changes. Only the arm64
TFLite `.so`s are packaged.

Not to use on this GPU (probe 2026-12-08): YOLO11n (wrong output) and 416 input (hangs in `hab_msg_dequeue`).

Off-app check on the car: `scripts/experimental/camera-detection-probe/harness/`.

## De-bloom (2026-12-11)

This camera wraps every street lamp and headlight in a milky glow. The old tile equalisation (CLAHE) re-stretched that
glow in its own tile, so the lift made the haze brighter. Now, per frame (~3 Hz, same readback):

1. the readback carries luma (r) and the darkest channel (g);
2. `CameraVeil.build`: dark channel, local minimum (2 cells), Gaussian blur (3 cells), × 0.85 × darkness, capped 0.65:
   the veil map, smoothed in time like the curves and uploaded as a 160 × 64 texture;
3. the curves are built from the luma with the veil taken out (`CameraVeil.clear`), with tile equalisation off
   (`EQ_MIX = 0`) and a lower target (`TARGET_MEAN = 0.30`);
4. the shader: light unsharp (1 px, 0.35, threshold 0.02), `(y - v) / (1 - v)`, then the curve, all as one gain on the
   pixel so colour stays.

Daylight frames have darkness 0, so no veil: the day picture is as before. Tuned on the owner's recordings of
2026-12-09 19:43–20:08 (rear camera, USB stick, impulse-home recorder). Comparison:
`DOCS/handoff/camera-night-debloom-before-after.jpg`. Checked on the car with the harness on those frames (old vs new
shader, same frames). Offline prototype: numpy, kept in the session scratchpad only.

Not done: noise in a big lamp's glow grows with the gain (capped at 1 / (1 - 0.65) ≈ 2.9×).

## SCI on top of the de-bloom (2026-12-11, owner chose it)

SCI (Self-Calibrated Illumination, Ma et al. CVPR 2022, github.com/vis-opt-group/SCI, MIT; weights CVPR/weights/easy.pt)
is at inference three 3×3 convolutions on RGB. Alone it overshoots on this camera (it auto-exposes; SCI was trained on
near-black photos): 2-3× brighter, bigger glow, colour shift. On the de-bloomed pixel and used as a **luma gain only** it
gives deeper blacks and crisper local contrast (`DOCS/handoff/camera-night-sci-compare.jpg`).

- `CameraVeil.night(mean)`: 1 at mean luma ≤ 0.24, 0 at ≥ 0.32. Scales the veil and the SCI mix (`uNight`). It
  replaces `darkness()` for the veil, which only reached 1 at 0.08 (≈ 40 % on real night frames, mean ~0.22).
- `GlFanout.updateSci()`: every camera frame while enhancing at night, conv1 of the de-bloomed camera into a
  camera-sized RGBA8 texture (f1 × 2.5; 8-bit packing < 2/255 off). Drawn with `flipV = true` so its t equals the
  camera's v (unflipped: upside-down ghost, seen on the car).
- The picture shader (`fxBody`): conv2 (BN folded) at the 3×3 from f1's 5×5 (25 fetches), conv3, sigmoid,
  `illum + x`, `r = x / illum`; `c *= mix(1, luma(r) / y, night)`. With SCI active the tone curves are skipped; until the
  first SCI pass exists they are the fallback.
- Day: night = 0, no veil, gain 1: unchanged picture.
- Checked: harness on the car on 3 night frames matches the numpy prototype; harness frame rate unchanged (74-79 vs
  75-81 frames in 3 s), CPU unchanged. GPU time not measured on its own. Installed 2026-12-11 17:31 (parked); live
  daytime picture fine. Not yet seen live at night.

## Denoise + sharpening, day and night; mild day contrast (2026-12-12, owner approved items 1, 2, 4)

Frame blending was rejected by the owner (the car is usually moving). All in the cluster picture's shader only;
recordings and subscribers stay plain.

- `GlFanout.CLEAN_FN` (13 taps): luma = 3×3 blur + detail × gain, where the gain is 0.8 (day) … 0.35 (night) for
  small differences (grain) and 3.0 for real edges (`smoothstep` around 0.006 day / 0.012 night). The result is held
  within the 4 neighbours' range ± 0.06 (day) / 0.05 (night), so no halos. Colour (`c - luma`) is averaged over the
  taps of similar brightness (σ 0.04 day / 0.08 night), 50 % by day, 100 % at night. Replaces the old night unsharp.
- `CameraVeil.build`: by day a lighter veil (`DAY_STRENGTH` 0.45, cap `DAY_MAX_VEIL` 0.25) takes haze out;
  `CameraVeil.dayGamma` (uniform `uGamma`, smoothed like the curves) puts the frame's mean brightness back. At night
  both go back to the values above (gamma 1). By day the tone-curve LUT is skipped (`uNight == 0`).
- Tuned in numpy on the 2026-12-09 night frames and 2026-12-10 daytime clips; checked on the car's GPU with the
  harness: `DOCS/handoff/camera-clean-sharpen-before-after.jpg` and `-zoom.jpg` (as is | previous | new).
- GPU time (new: measured with a timing harness, 1760×720, median of 40, glReadPixels as sync; GPU is behind the
  hypervisor, no kgsl counters): night previous ≈ 5 ms SCI pass 1 + 12 ms picture; new ≈ 7–10 + 15 ms. Budget 33 ms.
- Installed 2026-12-12 13:41 (parked). Live sunny scene: grain cleaner, edges about the same (already sharp). Not yet
  seen live on a dull day or at night.
- Lens: the daytime clips show a blurry smudge low right in every frame (under half the detail of the left side over
  120 frames, 2 roads): dirt or a water mark on the lens; cleaning it beats any filter there.

### Level "forte" as the default (2026-12-12, owner's choice)

Owner found the picture not crisp enough and picked "forte" from `forte` / `muito forte` (PC prototype, 2× zoom; muito
forte looked crunchy). Changes in `GlFanout`: edge gain `SHARPEN` 2.0 → 3.5, overshoot 0.06/0.05 → 0.10, plus
`LOCAL_CONTRAST` 0.4: the luma's difference to a ~2 px blur (the 3×3 blur and 8 bilinear taps at 1.8–2.5 px) is added
on top, for contrast in fine detail. No theme or bridge change (a "Nitidez" option would need one).
Limit: the source is ~1056×720 of a soft fisheye shown 1:1; no filter gives "4K" detail.

## The camera's own settings, and hiding the guide lines (checked on the car 2026-12-12)

- **No picture settings found.** The car's vehicle-property list (`lshal debug` of the VHAL, names from
  `AutoVehicleProperty`) has no sharpness, contrast, brightness, saturation or noise-reduction signal for the camera
  (only HUD brightness). The host's camera library (`libtshregservice.so`, `tshregserver`) has no such strings either.
  So the picture can only be improved after the fact, in our shader.
- **The guide lines can be hidden.** `HUT6_GUID_OVL_DISPLAY_CMD` (557854772, Read_Write) with its readback
  `HAP_FD2_GUIDOVLSTS` (557863853), tested in P with the camera on the cluster (root `app_process` tool, the shell user
  lacks `CAR_VENDOR_EXTENSION`):

  | Write | Command reads | Status | Guide lines |
  |---|---|---|---|
  | (start) | 0 | 0 | shown |
  | 1 | 3 | 3 | **hidden** (within ~1.5 s) |
  | 2 or 0 | 2 / 0 | stays 3 | still hidden |
  | 3 | 0 | 0 | **shown again** |

  So 1 = hide, 3 = show; 0 and 2 change nothing. Left as found (shown). The lines are burned into the host's picture, so
  this also hides them on the head unit's own 360° screen. Not checked: whether the choice survives an ignition cycle,
  and whether the car shows them again by itself when reversing.

### Guide lines hidden while Impulse streams the camera (2026-12-12, owner request)

`streams/CameraGuideLines.kt`: hidden (write 1) while `ImpulseStreams` has any camera user (cluster, hub clients such
as the recorder) **and** the car's own camera screen is closed; shown (write 3) when `sys.avm.preview_status` becomes 1
(reverse gear or the 360° button) and when the last camera user leaves. Rule in `CameraGuideLines.wanted` (unit-tested).
Written as root through the local telnet: `CLASSPATH=<apk> app_process /system/bin …GuideLinesTool <1|3>`, which writes
`HUT6_GUID_OVL_DISPLAY_CMD` and waits for the readback (proguard keeps its `main`). 400 ms settle; each write is logged
to cluster-diagnostics as `camera_guide_lines`. Off with `haval_prefs.camera_hide_guide_lines = false` (no UI).

**Late lines in reverse (2026-12-18).** Car log 08:49: gear R at :04.3, the first show write ended at :07.2 with the readback
still "hidden" (the ECU let it go by), the next one, started by the car screen opening, took at :07.8: lines 3.5 s late; with
no second trigger the retry would have been 30 s. Another R at 08:14 took 0.36 s end to end, so a write is fast when the
ECU takes it. Now: the tool repeats the write every ~600 ms while the readback has not moved (up to 4 s for a show, 2 s for
a hide), and a failed write is retried after 1 s, three times, before the 30 s wait (`CameraGuideLines.retryDelayMs`). The
event gains `tries` and `sinceWantedMs` (change wanted -> confirmed). Whether the ECU takes a repeated write sooner than
the first is not proven: read `sinceWantedMs` on the next reverse manoeuvres.

Checked on the car 2026-12-12 19:05 (P): camera in use → hidden; 360° screen opened as root → shown after 0.8 s; screen
closed → hidden after 1.5 s. Not yet seen: a real reverse manoeuvre (lines should be back ~1 s after the screen opens),
and the release build (R8 keep rule untested).

**2026-12-14 (owner):** the lines now also stay in reverse (`car.basic.gear_status` = 4, even with the car's screen
closed) and while the cluster camera shows the 360° view (`birdseye`, or `full` = both side by side). So they are hidden
only for the "Principal" picture out of reverse. Hub clients do not report their view: for them only reverse and the car's
screen count. Seen on the car 2026-12-14 (P): lines back on the 360° view; Principal, Ambas and R not yet checked.

### Night shadows never darker than the camera (2026-12-12, owner: "too dark in low light")

On the owner's 2026-12-12 night recordings the de-bloom + SCI pulled dark areas well below the camera's own picture
(25th percentile luma 52 → 31 and 45 → 24 of 255). The SCI gain is now floored at 1 for dark pixels and fades back to
the full effect between luma 0.25 and 0.5: `gn = max(gn, mix(1, gn, smoothstep(0.25, 0.5, y)))`. Result on the car's
GPU (same frames): 25th percentile back to the camera's (52, 46, 51, 47), mean a little above it, glare reduction and
sharpening kept, GPU time unchanged. `DOCS/handoff/camera-night-shadow-floor.jpg` (as is | before | fixed). Installed
2026-12-12 19:50 in P.
