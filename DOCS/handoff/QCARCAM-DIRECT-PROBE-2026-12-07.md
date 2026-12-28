# qcarcam direct-client probe — 2026-12-07

Probe only. **No app code changed.** The probe lives in
[scripts/experimental/qcarcam-direct-probe/](../../scripts/experimental/qcarcam-direct-probe/)
(`qcarcam_probe.c`, `bench.sh`, README).

## Answer

**Yes, it works.** A ~16 KB NDK program, run as root, opens qcarcam input 4 through
`/vendor/lib64/libais_client.so` and receives every frame into buffers it allocated itself:

- It ran at a **steady 30.0 fps**: 600/600 frames in each 20 s run, mean gap 33.3 ms, worst gap 42–58 ms, no timeouts or errors.
- Just receiving and releasing frames costs **0.7% of one core**.
- It works with **ION** buffers and with **AHardwareBuffer** (gralloc, R8G8B8). AHardwareBuffer is the buffer type `GlFanout` could bind as an EGLImage with no copy.
- The host also delivers 30.0 fps to `qcarcam_test`, per its own FPS report. Today's chain topping out at 22–26 fps is caused by the dump/convert/pipe path, not by the source.

Frames were verified as real images. The first frame, from both buffer types, was converted to PNG
on the PC (BGR byte order, 1760x720, bird's-eye view on the left, rear camera with guide lines on the right).

## The API this build needs (recovered from the binaries)

`libais_client.so` (NEEDED: `libuhab`, `libmmosal_proprietary`) exports the standard Qualcomm
`qcarcam_*` API, also aliased as `ais_*`. The struct layouts match Qualcomm's public `qcarcam_types.h`:

| Call | What this build wants |
|---|---|
| `qcarcam_initialize(qcarcam_init_t*)` | 32-byte struct: `{u32 flags=0; u32 api_version=0x406; const char* debug_tag; u64 0; u64 0}` (copied from `qcarcam_test`) |
| `qcarcam_query_inputs(p, n, &ret)` | Each entry is 316 bytes. Input 4 reports 1 res = **1760x720 @ 30.0 fps** (offset 0xA4) and 1 color fmt = **0x07080300** (offset 0x120). It is the only input listed. |
| `qcarcam_open(4)` | Returns a handle in about 40–50 ms. Root only (known). |
| `qcarcam_s_buffers(h, qcarcam_buffers_t*)` | `{u32 color_fmt; ptr buffers; u32 n_buffers; u32 flags}`. Each buffer is 80 bytes: 3 planes × `{w,h,stride,size, void* p_buf}` + `n_planes`. **`p_buf` is a dmabuf fd cast to a pointer**: the client `mmap`s it and `habmm_export`s the pages to the host. Only plane 0 is used. The host honours our stride: gralloc's padded 1792 px (5376 B) rows worked. |
| `qcarcam_start(h)` | About 1–3 ms. The first frame arrives about 50 ms later. |
| `qcarcam_get_frame(h, &info, timeout_ns, 0)` | Polling works, so no event callback is needed. `info` u32 at offset 0 = buffer index. rc 6 = timeout. Other fields are seq/timestamps, not decoded. |
| `qcarcam_release_frame(h, idx)` | Hands the buffer back to the host. |
| `qcarcam_stop`, `qcarcam_close`, `qcarcam_uninitialize` | Clean teardown; a second run starts fine. |

The `s_param` calls `qcarcam_test` makes (1 = event callback, 2 = event mask 7, 9, 0x11, 0x16) are all
optional. The probe sets none of them.

## Numbers

Car at 192.168.33.28, 2026-12-07 19:04–19:20. Percentages are of one core. Probe runs are 3
interleaved rounds of 20 s each, and every round gave the same result to ±0.6 pt.

| Path | Delivered | CPU |
|---|---|---|
| **Probe, receive only** (ION, GPU-direct equivalent) | 30.00 fps | **0.66–0.73%** |
| Probe, AHardwareBuffer, receive only (5 s) | 29.99 fps | 1.75% (includes the CPU sample/dump of frame 1) |
| Probe + today's BGR→RGBA half-res convert every 2nd frame, **uncached** ION | 30 in / 15 converted | 21.9–22.5% |
| same, every frame, uncached | 30 / 30 | 43.9–44.4% |
| Probe + convert every 2nd frame, **cached** ION (`-k`) | 30 / 15 | **2.1%** |
| same, every frame, cached | 30 / 30 | **4.1%** |
| **Today's chain at cap 30, live** (Impulse's own stream, measured passively, 2 samples) | 22–26 fps (2026-11-27) | root service 14.0–14.4% + `qcarcam_test` 8.0–8.5% = **~22–23%**. Impulse's main process (pipe read + `glTexSubImage2D`) comes on top and is not attributable. |
| Today's chain at cap 15 (2026-11-27) | 13.9–15.1 fps | ~14% |

Notes on the numbers:

- **Uncached vs cached memory is the big trap.** Reading ION memory that has no CPU cache costs 10× more. A CPU fallback path must use cached buffers *and* bracket reads with `DMA_BUF_IOCTL_SYNC` (start/end). The probe skips the sync, so a cached read can see stale lines. That's fine for timing, not for production.
- In the bench, `qcarcam_test -dumpFrame` run alone came out at 1.1–1.5%. **I don't trust that number.** The live `qcarcam_test` under Impulse costs about 8%. The likely cause is that the bench's shell cleaner fell behind, the 48 MB tmpfs filled and the dump writes failed cheaply. I could not re-check, because Impulse's camera started streaming (19:04 and again around 19:18; nobody was at the car to ask), so I compared against the live chain only.
- The host-side cost (the AVM render on the hypervisor host) is invisible from Android and the same for both paths. `vendor.qti.automotive.qcarcam@1.0-service` stayed at 0 ticks in every run: the client talks to the host over HAB directly.

## Follow-up tests (same day): GPU sampling, in-Impulse loading, kill/reopen

**EGLImage sampling of the RGB_888 buffer works**, on the Adreno 640 (GLES 3.2, driver V@0474.0).
`qcarcam_probe -a ahb -g ext|2d` (code in `gl_sample.c`) does the following:
1. Wraps the 5 AHardwareBuffers as EGLImages (`eglGetNativeClientBufferANDROID` → `eglCreateImageKHR(EGL_NATIVE_BUFFER_ANDROID)`).
2. Binds them with `glEGLImageTargetTexture2DOES`.
3. Draws every frame full-size into an RGBA8 FBO with an R/B swizzle in the shader, then `glFinish`.
4. Reads the FBO back and compares it with the CPU view of the same buffer.

| Target | fps | CPU (whole process, incl. 3 full readback compares) | Pixel compare (140,880 px each, frames 0, 150, 450) |
|---|---|---|---|
| `GL_TEXTURE_EXTERNAL_OES` (2 runs) | 29.90 | 2.1–2.5% | **max diff 0** every time |
| `GL_TEXTURE_2D` | 29.90 | 2.3% | **max diff 0** every time |

Neither GPU nor CPU caches go stale across buffer reuse; no cache maintenance was needed for sampling.
EGL init plus the first draw takes 110–190 ms. The ~140 ms worst frame gaps in these runs are the
deliberate readback compares, not the steady path.

**The helper can live inside Impulse; no separate executable is needed.** Test: `nstest/` (`NsTest.java`,
`NsInner.java`, `nstest.c`). `app_process` as root creates an **isolated classloader namespace** with
`ClassLoaderFactory.createClassLoader(..., isNamespaceShared=false)`, the same linker rules as the APK
classloader of a Shizuku user service. A JNI library loaded from it then tries three ways in:
1. `dlopen("/vendor/lib64/libais_client.so")` → **refused**: *not accessible for the namespace "classloader-namespace"*.
   `/vendor/lib64` is not permitted for app namespaces in `ld.config.28.txt`, and libais_client is not in
   `/vendor/etc/public.libraries.txt`. The standalone probe only works because `/data/local/tmp`
   matches no `dir.*` rule and gets the unrestricted linker.
2. `dlopen("libais_client.so")` → not found.
3. `android_get_exported_namespace("sphal")` (dlsym from `libdl.so`) + `android_dlopen_ext(ANDROID_DLEXT_USE_NAMESPACE)`
   → **OK**. This is the route libEGL uses for vendor GPU drivers (`namespace.sphal.visible = true`).
   From there `qcarcam_initialize`, `query_inputs`, `open(4)`, `s_buffers` (AHardwareBuffers from the NDK
   API), `start` and **90 frames in 3.03 s = 29.7 fps, 0 timeouts** all work.

Impulse's camera process (`br.com.redesurftank.havalshisuku:camera`) runs as root in
`u:r:busybox:s0`, the same context as these tests.

**Kill and reopen:** a probe SIGKILLed 3 s into a stream leaves nothing wedged. The next two opens
succeed at once (open in 38 ms, first frame in 51–58 ms, 30.00 fps).

## Recommendation: put it inside Impulse, invisible to the user

Ship a small JNI library (for example `libimpulsecam.so`) in the APK through the existing CMake build
(`app/build.gradle.kts` already has `externalNativeBuild`). There is no extra binary, nothing to install,
no `qcarcam_test`, no tmpfs and no dump files. The user sees the same camera, just smoother (30 fps) and cheaper.

1. **Root side: `CameraFeedService`** (the existing Shizuku root user service, `:camera` process).
   - It `System.loadLibrary`s the JNI library.
   - The JNI library loads `libais_client.so` via `sphal` and checks the `query_inputs` fingerprint (1760x720, fmt 0x07080300).
   - It allocates 5 AHardwareBuffers (R8G8B8, GPU_SAMPLED_IMAGE), opens input 4 and polls `get_frame` on one thread.
2. **Buffers to the app, once per session:** return them over the existing AIDL binder as
   `android.hardware.HardwareBuffer` (Parcelable since API 27). The JNI side uses
   `AHardwareBuffer_toHardwareBuffer`. This needs no Unix socket and no extra permission.
3. **Per frame:** only the index travels, through a oneway AIDL callback or the existing pipe carrying 4-byte
   indices instead of pixels. The app returns "done with *k*" the same way. The root side calls
   `qcarcam_release_frame(k)` only after that. With 5 buffers, a simple rule is enough: once frame *k* is drawn, return frame *k−1*.
   If no ack arrives within about 200 ms, reclaim the buffer anyway; if the app's binder dies, stop and close.
4. **App side: `GlFanout`.** A few JNI calls on its GL thread:
   - `AHardwareBuffer_fromHardwareBuffer`, then `eglGetNativeClientBufferANDROID`, then `eglCreateImageKHR`, giving one external texture per buffer, created once.
   - `drainCamera` binds texture *k* instead of calling `glTexSubImage2D`.
   - The camera fragment shader samples `samplerExternalOES` and swaps R/B (in `cameraRegion`/`fillQuad`).
   - Everything downstream (outputs, the recorder's encoder Surface) is unchanged.
5. **Transparent fallback.** If loading, the fingerprint check, `open` or the first frame fails, use
   today's `qcarcam_test` chain, automatically and silently, and log the reason to the durable diagnostics.

Expected cost: under 1% of a core on the root side, a handful of GL calls in the app, zero CPU pixel work,
and the full 30 fps. Today's chain at cap 30 costs ~22% for 22–26 fps.

Still open (A confirmar):

- **Two clients on input 4 at once** is untested. Treat the helper as the only owner, and keep the stray-`qcarcam_test` reaper.
- **The `HardwareBuffer` binder hand-off root → app** is standard, but was not exercised in this probe (the buffers were sampled in the same process).
- **API stability** across firmware. The layouts come from this firmware (libais_client 2024-07-01); hence the fingerprint check and the fallback.
- `android_get_exported_namespace` is a platform symbol, not NDK API. It works on this Android 9 build. Resolve it with `dlsym` and fall back if it's missing.

## Implementation (same day): the direct path inside Impulse

Implemented as recommended above, with one change: per-frame records travel over a socketpair
returned by `openDirect()`, not over a oneway AIDL callback.

- **`camera-native/`** (new Gradle library module): `libimpulsecam.so` (`ais_camera.c`) and `AisCamera.java`.
  - Root half: loads `libais_client` (a plain `dlopen` is tried first; it fails in a classloader namespace,
    so `sphal` is used); checks the fingerprint; allocates 5 R8G8B8 AHardwareBuffers; opens input 4; runs the frame loop.
  - App half: imports a `HardwareBuffer` as an EGLImage on `GL_TEXTURE_EXTERNAL_OES`.
- **AIDL** `ICameraFeedService`: `openDirect()` (= 3) returns the socket; `directBuffers()` (= 4) returns a Bundle
  with `buffers` (HardwareBuffer[]), `width`, `height`, or `error`. Old methods are unchanged.
- **Wire format**: root → app 12-byte big-endian records `{0x48364342 "H6CB", index, seq}`. App → root 4-byte
  big-endian `seq` acks, sent once the next frame has been drawn (`glFinish`). The root keeps at most 2 frames
  outstanding, drops when the app lags, and reclaims a buffer after 1 s without an ack.
- **`CameraSource`** tries direct first. If it fails (service, load, fingerprint, GL import, or no frame), the
  reason is logged durably (`camera_stream` event, `mode=dump`). The old `open(every)` path is then used,
  and direct is skipped for 10 min. A first frame logs `mode=direct`.
- **`GlFanout`** samples the external texture with a `.bgr` shader; outputs and recorder are untouched.
- **Kill switch**: `touch /data/local/tmp/impulse-cam/no-direct` makes the root service refuse direct mode.

**Validated on the car without installing Impulse.** A harness
(`scripts/experimental/qcarcam-direct-probe/harness/`) runs as root from `app_process`. It uses an isolated
classloader namespace over the built debug APK, the same linker rules as the Shizuku service. It exercises
the real `CameraFeedService.openDirect()` and a Parcel round trip of the buffer Bundle. It also runs the real
`GlFanout` drawing into an 880x360 ImageReader.

- First run: 15.0 fps. The loop read acks only *after* the drop decision, so every other frame was dropped.
  Fixed by draining acks before deciding.
- After the fix: **303 records in 10 s (30.2/s), 2 dropped, 302 acked, 0 reclaimed**. The image is correct
  (colours, orientation, AVM overlay). The whole harness process used 7.1% of a core, including Java-side
  ImageReader pixel reads that the app does not do.

Not yet validated: the installed app on the car (the binder hand-off between two processes, the Shizuku
service lifecycle, reverse/AVM switching, and the recorder). That needs an install, which the CarPlay
session owns.

## Installed-app check — 2026-12-08

Impulse v10 at 6718a1ea was installed by the CarPlay session at 07:03. Results with the camera open:

- cluster-diagnostics shows `camera_stream mode=direct` at 07:05:20 and 07:06:07, with no `qcarcam_test` process.
- Root side: the `:camera` service, thread `impulse-cam-ais`, used **0.7% of a core** over 20 s. The old service + `qcarcam_test` chain used ~22%.
- App side, per thread over 20 s: `impulse-streams` 8.2% (GlFanout + its outputs), Adreno driver threads ~4%,
  `impulse-cam-rea` (socket reader) 0.5%. The app-side cost of the old path with the same outputs was never
  measured in this first check; the A/B below gives the like-for-like comparison.
- **A/B, same view and outputs, ~25 s each, per-thread `/proc` ticks (07:28 direct, 07:29 dump via the kill switch):**

  | Process / thread | direct | dump (old) |
  |---|---|---|
  | `:camera` service (`impulse-cam-ais` / `impulse-cam-pump`) | 0.9% | 13.9% |
  | `qcarcam_test` | none | 7.7% |
  | app `impulse-streams` (GlFanout) | 6.4% | 10.1% |
  | app `impulse-cam-rea` (reader) | 0.5% | 4.8% |
  | app total (incl. main thread, WebView) | 13.3% | 22.4% |
  | **all three processes** | **14.1%** | **44.0%** |

  The direct path saves ~30 points of a core in total (~21 root side, ~9 app side) while also delivering 30 fps.
- Resolution: input 4 is the only qcarcam input, and it offers a single mode, 1760x720 @ 30 (the host's composed
  bird's-eye + rear view). The direct path gets the same pixels as `qcarcam_test`; it cannot ask for more.

## Commands and state left on the car

- `/data/local/tmp/qcarcam_probe` (binary), `/data/local/tmp/qcb/` (bench script, logs) and `/data/local/tmp/nstest/` (namespace test) are left in place. Raw frame dumps were deleted. The probe's tmpfs mount was unmounted by `bench.sh`.
- Impulse was not reinstalled or touched; its camera service ran normally throughout.
- Harness files are in `/data/local/tmp/camh/` (harness.dex, the debug APK copy (not installed), out.rgba).

## Addendum 2026-12-19: a stream that goes quiet

`RET_TIMEOUT` from `get_frame` is not an error, so a camera that stops giving frames left the loop, the socket and
the app's reader all waiting, with the last picture up as "live". `CameraSource.stallCheck` now closes and reopens
the stream (direct or dump) after 3 s without a frame, or 8 s without a first one. With no first frame the retry
slows down from 6 to 30 s. Event: `camera_stream` with `state=stalled`. Never seen on the car; found in review.
