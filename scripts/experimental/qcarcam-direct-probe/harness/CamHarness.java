import android.graphics.PixelFormat;
import android.hardware.HardwareBuffer;
import android.media.Image;
import android.media.ImageReader;
import android.os.Bundle;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.Parcelable;
import android.system.Os;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;

import br.com.redesurftank.havalshisuku.cameranative.AisCamera;
import br.com.redesurftank.havalshisuku.streams.CameraFeedService;
import br.com.redesurftank.havalshisuku.streams.GlFanout;
import kotlin.Unit;

/**
 * On-car test of Impulse's direct camera path WITHOUT installing Impulse. Loaded by NsLoader into an
 * isolated classloader namespace together with the built debug APK (the same linker rules as the
 * Shizuku user service), it runs the real CameraFeedService.openDirect() (root half) and the real
 * GlFanout (app half) drawing into an ImageReader output, for N seconds.
 * The buffer Bundle goes through a Parcel round trip, like the binder.
 */
public class CamHarness {
    static volatile boolean done;
    static final Object ackLock = new Object();

    public static void run(String[] a) throws Exception {
        int seconds = a.length > 0 ? Integer.parseInt(a[0]) : 10;
        String dumpPath = a.length > 1 ? a[1] : null;
        CameraFeedService svc = new CameraFeedService();
        long t0 = System.nanoTime();
        ParcelFileDescriptor pfd = svc.openDirect();
        Bundle info = svc.directBuffers();
        System.out.println("openDirect: " + pfd + " in " + (System.nanoTime() - t0) / 1000000 + " ms, info error=" + info.getString("error"));
        if (pfd == null) return;

        Parcel p = Parcel.obtain();
        p.writeBundle(info);
        p.setDataPosition(0);
        Bundle b = p.readBundle(HardwareBuffer.class.getClassLoader());
        p.recycle();
        Parcelable[] arr = b.getParcelableArray("buffers");
        HardwareBuffer[] bufs = new HardwareBuffer[arr.length];
        for (int i = 0; i < arr.length; i++) bufs[i] = (HardwareBuffer) arr[i];
        System.out.println("buffers after parcel: " + bufs.length + " " + bufs[0].getWidth() + "x" + bufs[0].getHeight() + " fmt=" + bufs[0].getFormat());

        GlFanout fan = new GlFanout(h -> { System.out.println("output lost " + h); return Unit.INSTANCE; });
        System.out.println("GL ready: " + fan.awaitReady(3000));
        ImageReader ir = ImageReader.newInstance(880, 360, PixelFormat.RGBA_8888, 3);
        fan.addOutput(1, "camera", ir.getSurface(), "full", 30);

        final java.io.FileDescriptor fd = pfd.getFileDescriptor();
        final int[] acks = {0};
        fan.setCameraBuffers(bufs, b.getInt("width"), b.getInt("height"), seq -> {
            synchronized (ackLock) {
                if (done) return Unit.INSTANCE;
                byte[] x = {(byte) (seq >>> 24), (byte) (seq >>> 16), (byte) (seq >>> 8), (byte) (int) seq};
                try { Os.write(fd, x, 0, 4); acks[0]++; } catch (Exception ignored) {}
            }
            return Unit.INSTANCE;
        }, why -> { System.out.println("GL IMPORT FAILED: " + why); return Unit.INSTANCE; });

        final int[] images = {0};
        final int[] center = new int[4];
        Thread drain = new Thread(() -> {
            while (!done) {
                Image img = ir.acquireLatestImage();
                if (img == null) { try { Thread.sleep(5); } catch (InterruptedException e) { return; } continue; }
                images[0]++;
                Image.Plane pl = img.getPlanes()[0];
                ByteBuffer bb = pl.getBuffer();
                int stride = pl.getRowStride();
                int off = 180 * stride + 600 * 4; // a point in the camera pane
                for (int k = 0; k < 4; k++) center[k] = bb.get(off + k) & 0xff;
                if (dumpPath != null && images[0] == 60) {
                    byte[] out = new byte[880 * 360 * 4];
                    for (int y = 0; y < 360; y++) { bb.position(y * stride); bb.get(out, y * 880 * 4, 880 * 4); }
                    try (FileOutputStream f = new FileOutputStream(dumpPath)) { f.write(out); } catch (Exception ignored) {}
                }
                img.close();
            }
        }, "drain");
        drain.start();

        long cpu0 = cpuTicks();
        long w0 = System.nanoTime();
        int frames = 0;
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(fd), 4096));
        while ((System.nanoTime() - w0) / 1e9 < seconds) {
            int magic = in.readInt();
            if (magic != AisCamera.MAGIC_BUFFER) { System.out.println("BAD MAGIC " + Integer.toHexString(magic)); break; }
            int idx = in.readInt(), seq = in.readInt();
            fan.submitCameraBuffer(idx, seq);
            frames++;
        }
        double wall = (System.nanoTime() - w0) / 1e9;
        long cpu1 = cpuTicks();
        synchronized (ackLock) { done = true; }
        fan.clearCameraBuffers();
        Os.shutdown(fd, android.system.OsConstants.SHUT_RDWR);
        pfd.close();
        svc.close();
        drain.join(500);
        System.out.printf("RESULT records=%d (%.1f/s) images=%d (%.1f/s) acks=%d cpu=%.1f%% center RGBA=%d,%d,%d,%d%n",
                frames, frames / wall, images[0], images[0] / wall, acks[0], (cpu1 - cpu0) / wall, center[0], center[1], center[2], center[3]);
    }

    static long cpuTicks() throws Exception {
        String[] f = new String(Files.readAllBytes(Paths.get("/proc/self/stat"))).split(" ");
        return Long.parseLong(f[13]) + Long.parseLong(f[14]);
    }
}
