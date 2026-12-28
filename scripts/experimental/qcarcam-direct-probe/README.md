# qcarcam direct-client probe

Scratch probe, **not wired into the app**. It checks whether a small native program, run as root
on the head unit, can open qcarcam input 4 through the vendor AIS client library
(`/vendor/lib64/libais_client.so`) without `qcarcam_test`, and what that costs in CPU.

Findings and numbers: [docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md](../../../docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md).

## Build (Windows, NDK 27)

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\ndk\27.1.12297006\toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android28-clang.cmd" -O2 -Wall -o qcarcam_probe qcarcam_probe.c gl_sample.c -ldl -lEGL -lGLESv2
```

It links nothing vendor-specific at build time: `libais_client.so`, `libion.so` and the
AHardwareBuffer native-handle call are all `dlopen`/`dlsym`'d on the car.

## Run (root, over telnet :23; adb shell is not root)

```
/data/local/tmp/qcarcam_probe -q                                   # query inputs only
/data/local/tmp/qcarcam_probe -f 07080300 -n 150                   # ION buffers, 150 frames
/data/local/tmp/qcarcam_probe -f 07080300 -a ahb -t 20             # AHardwareBuffer R8G8B8, 20 s
/data/local/tmp/qcarcam_probe -f 07080300 -t 20 -c 2               # + today's BGR->RGBA half-res convert, every 2nd frame
/data/local/tmp/qcarcam_probe -f 07080300 -n 1 -d /data/local/tmp/f.raw   # dump the first frame
/data/local/tmp/qcarcam_probe -f 07080300 -a ahb -g ext -t 20         # EGLImage sampling + pixel compare (ext | 2d)
```

`bench.sh` runs interleaved probe / `qcarcam_test -dumpFrame` runs and logs CPU ticks per
process to `/data/local/tmp/qcb/bench.log`. Start it detached (`setsid nohup sh bench.sh 3 20 &`)
so a Wi-Fi re-association does not kill it. It aborts if any other `qcarcam_test` is running.

Never run either while Impulse's own camera (`br.com.redesurftank.havalshisuku:camera` +
`qcarcam_test -config=/data/local/tmp/impulse-cam/...`) is streaming: whether input 4 accepts two
clients at once is not tested.

## nstest/: can the AIS client load inside an app process?

`NsTest.java` and `NsInner.java` (javac -source 8 + d8 → `classes.dex`) plus `nstest.c` (→ `libnstest.so`).
Run as root:
`app_process -Djava.class.path=/data/local/tmp/nstest/classes.dex /system/bin NsTest /data/local/tmp/nstest/classes.dex /data/local/tmp/nstest init`.
It builds an isolated classloader namespace like an APK's, then tries a plain dlopen (refused) and the
`sphal` namespace (works), and streams 90 frames into AHardwareBuffers.
