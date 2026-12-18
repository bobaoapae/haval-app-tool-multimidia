package br.com.redesurftank.havalshisuku.streams;

import android.hardware.HardwareBuffer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import br.com.redesurftank.havalshisuku.cameranative.AisCamera;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/**
 * Shizuku user service (root on the MMI) behind {@link StreamProtocol#STREAM_CAMERA}. Shizuku loads
 * this class by name; it is not a manifest service.
 *
 * <p>Measured on the car 2026-11-04..06 (and first shipped in Impulse Home's camera widget):
 * <ul>
 * <li>Camera2 does not work on this unit: the AIS HAL maps every camera id to an input this guest
 *     may not open. qcarcam input 4 is the only input Android may open, and it is the finished AVM
 *     screen, 1760x720 BGR24: bird's-eye on the left ~700 px, the selected camera view on the right.
 *     It keeps streaming after the OEM surround view is closed.</li>
 * <li>The only way out of {@code qcarcam_test} is {@code -dumpFrame}, which writes every Nth frame
 *     into {@link #DUMP_DIR}. That directory is a tmpfs while we stream, so the dumps never reach
 *     flash.</li>
 * <li>Cost on the car: this process ~10 % of one core, {@code qcarcam_test} ~4 %, at 15 fps.</li>
 * </ul>
 *
 * <p>Output: a pipe of half-resolution frames of the WHOLE screen. Each frame is a header
 * ({@link #MAGIC}, width, height as big-endian ints) and then width*height*4 RGBA bytes. Cropping
 * (bird's-eye / camera / both) is done on the GPU by {@link GlFanout}, so each client can show a
 * different part of the same frame without restarting anything.
 *
 * <p>Nothing goes through a shell: the only argument is an int this class clamps itself.
 *
 * <p>Direct mode ({@link #openDirect}, preferred since 2026-12-07): no qcarcam_test, no dumps.
 * libimpulsecam ({@link AisCamera}) opens input 4 itself through the vendor AIS client, into 5
 * GPU buffers the app samples directly; only buffer indices cross the socket. Measured with the
 * same code as a probe: 30 fps at under 1 % of a core, against ~22 % for the dump path at 30 fps
 * (docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md). The dump path stays as the fallback. A file
 * named {@code no-direct} in {@link #WORK_DIR} turns direct mode off.
 */
@android.annotation.TargetApi(26)
public class CameraFeedService extends ICameraFeedService.Stub {
    static final int MAGIC = 0x48364346; // "H6CF": half size, RGBA (builds before 2026-12-02)
    /** "H6CR": the full frame as it came, 1760x720 BGR. The GPU swaps the channels (GlFanout). */
    static final int MAGIC_RAW = 0x48364352;
    /** Output size: every 2nd source pixel. */
    static final int OUT_W = 880;
    static final int OUT_H = 360;
    /** Where the bird's-eye pane ends and the camera pane starts, in OUTPUT pixels. */
    static final int BIRDSEYE_W = 350;
    static final int CAMERA_X = 352;

    private static final String QCARCAM = "/vendor/bin/qcarcam_test";
    private static final String DUMP_DIR = "/data/vendor/camera";
    private static final String WORK_DIR = "/data/local/tmp/impulse-cam";
    private static final String LIBS = "/vendor/lib64:/system/lib64/vndk-28:/system/lib64/vndk-sp-28";
    private static final int SRC_W = 1760;
    private static final int SRC_H = 720;
    private static final int SRC_BYTES = SRC_W * SRC_H * 3;

    private Process process;
    private Thread reader;
    private volatile boolean running;
    private boolean mountedTmpfs;

    /** A buffer the app has not acked for this long goes back to the host anyway. */
    private static final int ACK_TIMEOUT_MS = 1000;
    /** The open direct session (an AisCamera context), 0 when none. Owned by whoever zeroes it. */
    private final java.util.concurrent.atomic.AtomicLong direct = new java.util.concurrent.atomic.AtomicLong();
    private Thread directThread;
    private Bundle directInfo;

    /** Is the camera there at all? Read by Impulse before it offers the stream. */
    static boolean supported() {
        return new File(QCARCAM).exists();
    }

    public CameraFeedService() {
        // A previous instance can have died with its qcarcam still running (reparented to init,
        // holding the camera and dumping frames). Ours are the ones with our config path.
        reapStrays();
    }

    @Override
    public void destroy() {
        close();
        System.exit(0);
    }

    @Override
    public synchronized ParcelFileDescriptor open(int every) {
        close();
        reapStrays();
        int dumpEvery = Math.max(1, Math.min(30, every));
        try {
            new File(WORK_DIR).mkdirs();
            File config = new File(WORK_DIR, "input4.xml");
            try (java.io.FileWriter w = new java.io.FileWriter(config)) {
                w.write("<qcarcam_inputs><input_device><properties input_id=\"4\"/>"
                        + "<display_setting display_id=\"0\"/><output_setting nbufs=\"5\"/>"
                        + "</input_device></qcarcam_inputs>");
            }
            mountedTmpfs = mountDumpDir();
            clearDumps();

            ProcessBuilder pb = new ProcessBuilder(QCARCAM, "-config=" + config.getPath(),
                    "-noDisplay", "-nonInteractive", "-nomenu", "-dumpFrame=" + dumpEvery);
            pb.environment().put("LD_LIBRARY_PATH", LIBS);
            pb.redirectErrorStream(true);
            pb.redirectOutput(new File(WORK_DIR, "qcarcam.log"));
            process = pb.start();

            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]);
            running = true;
            reader = new Thread(() -> pump(out), "impulse-cam-pump");
            reader.start();
            return pipe[0];
        } catch (IOException e) {
            close();
            return null;
        }
    }

    @Override
    public synchronized ParcelFileDescriptor openDirect() {
        close();
        reapStrays();
        directInfo = new Bundle();
        if (new File(WORK_DIR, "no-direct").exists()) return directFailed("disabled by " + WORK_DIR + "/no-direct");
        if (!AisCamera.load()) return directFailed("load: " + AisCamera.loadError());
        long ctx;
        try {
            ctx = AisCamera.nativeOpen();
        } catch (Throwable t) {
            return directFailed("open: " + t);
        }
        if (ctx == 0) return directFailed(AisCamera.nativeLastError());
        ParcelFileDescriptor[] pair;
        try {
            pair = ParcelFileDescriptor.createSocketPair();
        } catch (IOException e) {
            AisCamera.nativeClose(ctx);
            return directFailed("socketpair: " + e);
        }
        HardwareBuffer[] buffers = AisCamera.nativeBuffers(ctx);
        directInfo.putParcelableArray("buffers", buffers);
        directInfo.putInt("width", AisCamera.WIDTH);
        directInfo.putInt("height", AisCamera.HEIGHT);
        direct.set(ctx);
        ParcelFileDescriptor mine = pair[0];
        directThread = new Thread(() -> {
            int reason = AisCamera.nativeRun(ctx, mine.getFd(), ACK_TIMEOUT_MS);
            android.util.Log.w("ImpulseCameraRoot", "direct stream ended reason=" + reason + " "
                    + AisCamera.nativeStats(ctx));
            try {
                mine.close(); // the app's reader sees EOF and reopens if still wanted
            } catch (IOException ignored) {}
            // Ended on its own (app gone, camera errors): close it here unless close() took it.
            if (direct.compareAndSet(ctx, 0)) AisCamera.nativeClose(ctx);
        }, "impulse-cam-ais");
        directThread.start();
        android.util.Log.w("ImpulseCameraRoot", "direct stream open");
        // Returned as an AIDL result, so the binder closes our copy of the app's end once it is
        // sent: the frame loop then sees the app hang up.
        return pair[1];
    }

    @Override
    public synchronized Bundle directBuffers() {
        return directInfo != null ? directInfo : new Bundle();
    }

    private ParcelFileDescriptor directFailed(String why) {
        android.util.Log.w("ImpulseCameraRoot", "direct mode unavailable: " + why);
        directInfo.putString("error", why == null || why.isEmpty() ? "unknown" : why);
        return null;
    }

    private void closeDirect() {
        long ctx = direct.getAndSet(0);
        if (ctx != 0) AisCamera.nativeStop(ctx);
        Thread t = directThread;
        directThread = null;
        if (t != null) {
            try {
                t.join(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        // We took it from the loop thread: close it once the loop has returned.
        if (ctx != 0 && (t == null || !t.isAlive())) AisCamera.nativeClose(ctx);
    }

    @Override
    public synchronized void close() {
        closeDirect();
        running = false;
        Process p = process;
        process = null;
        if (p != null) {
            // SIGKILL, not destroy(): qcarcam_test ignores SIGTERM (measured on the car 2026-11-24),
            // and one that outlives us keeps the camera and keeps writing dumps.
            p.destroyForcibly();
            try {
                p.waitFor(1000, java.util.concurrent.TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        Thread t = reader;
        reader = null;
        if (t != null) {
            try {
                t.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        clearDumps();
        if (mountedTmpfs) {
            run("/system/bin/umount", DUMP_DIR);
            mountedTmpfs = false;
        }
    }

    /**
     * Newest complete dump -> half size, RGBA -> pipe, until the reader hangs up or qcarcam exits.
     * Older complete dumps are dropped, not queued: a camera view wants the latest frame, and
     * anything left behind would fill the tmpfs.
     */
    private void pump(OutputStream rawOut) {
        File dir = new File(DUMP_DIR);
        byte[] src = new byte[SRC_BYTES];
        try (DataOutputStream out = new DataOutputStream(rawOut)) {
            while (running) {
                Process p = process;
                if (p == null || !p.isAlive()) break;
                File newest = null;
                int newestN = -1;
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        int n = frameNumber(f.getName());
                        if (n < 0 || f.length() != SRC_BYTES) continue;
                        if (n > newestN) {
                            if (newest != null) newest.delete();
                            newest = f;
                            newestN = n;
                        } else {
                            f.delete();
                        }
                    }
                }
                if (newest == null) {
                    Thread.sleep(8);
                    continue;
                }
                try (RandomAccessFile in = new RandomAccessFile(newest, "r")) {
                    in.readFully(src);
                }
                newest.delete();
                // As it came: no per-pixel work here. Halving and converting it in Java was most of
                // this process's CPU; the GPU now converts while it draws, at full resolution.
                out.writeInt(MAGIC_RAW);
                out.writeInt(SRC_W);
                out.writeInt(SRC_H);
                out.write(src);
                out.flush();
            }
        } catch (IOException e) {
            // The reader closed its end: stop below.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        running = false;
        Process p = process;
        if (p != null) p.destroyForcibly();
    }

    /** {@code frame_0_<n>.raw} -> n, anything else -> -1. */
    private static int frameNumber(String name) {
        if (!name.startsWith("frame_0_") || !name.endsWith(".raw")) return -1;
        try {
            return Integer.parseInt(name.substring(8, name.length() - 4));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * SIGKILL every qcarcam_test started with OUR config file except the one we hold. Matching on
     * the config path keeps this away from any qcarcam another tool runs.
     */
    private void reapStrays() {
        Process mine = process;
        File[] procs = new File("/proc").listFiles();
        if (procs == null) return;
        for (File dir : procs) {
            int pid;
            try {
                pid = Integer.parseInt(dir.getName());
            } catch (NumberFormatException e) {
                continue;
            }
            String cmd = readCmdline(new File(dir, "cmdline"));
            if (!cmd.startsWith(QCARCAM) || !cmd.contains("-config=" + WORK_DIR + "/")) continue;
            if (mine != null && mine.isAlive() && pidOf(mine) == pid) continue;
            try {
                android.system.Os.kill(pid, android.system.OsConstants.SIGKILL);
                android.util.Log.w("ImpulseCameraRoot", "reaped stray qcarcam_test pid " + pid);
            } catch (Exception ignored) {}
        }
    }

    private static String readCmdline(File f) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] buf = new byte[512];
            int n = in.read(buf);
            return n > 0 ? new String(buf, 0, n, "UTF-8").replace(' ', ' ') : "";
        } catch (IOException e) {
            return "";
        }
    }

    /** java.lang.Process has no public pid on this API level; the platform's impl keeps it in "pid". */
    private static int pidOf(Process p) {
        try {
            java.lang.reflect.Field f = p.getClass().getDeclaredField("pid");
            f.setAccessible(true);
            return f.getInt(p);
        } catch (Exception e) {
            return -1;
        }
    }

    /** tmpfs over the dump directory, unless something already is. True when we mounted it. */
    private static boolean mountDumpDir() {
        if (isMounted(DUMP_DIR)) return false;
        // 48 MB holds 12 dumps; the pump keeps it to one or two.
        return run("/system/bin/mount", "-t", "tmpfs", "-o", "size=48m,mode=0770,uid=1000,gid=1006",
                "tmpfs", DUMP_DIR) == 0;
    }

    private static boolean isMounted(String path) {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/mounts"))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] parts = line.split(" ");
                if (parts.length > 1 && parts[1].equals(path)) return true;
            }
        } catch (IOException ignored) {}
        return false;
    }

    private static void clearDumps() {
        File[] files = new File(DUMP_DIR).listFiles();
        if (files == null) return;
        for (File f : files) {
            if (frameNumber(f.getName()) >= 0) f.delete();
        }
    }

    private static int run(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            byte[] buf = new byte[512];
            try (java.io.InputStream in = p.getInputStream()) {
                while (in.read(buf) > 0) { /* drain */ }
            }
            return p.waitFor();
        } catch (IOException e) {
            return -1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return -1;
        }
    }
}
