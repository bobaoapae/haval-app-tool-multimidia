import android.graphics.PixelFormat;
import android.media.Image;
import android.media.ImageReader;
import android.os.SystemClock;
import br.com.redesurftank.havalshisuku.streams.CameraDetector;
import br.com.redesurftank.havalshisuku.streams.CameraVisionSettings;
import br.com.redesurftank.havalshisuku.streams.GlFanout;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;
import kotlin.Unit;

/**
 * Drives Impulse's own GlFanout (from the APK) with a stored BGR frame at 30 fps into an
 * ImageReader, CameraVision options forced on/off, and writes the last output frame as raw RGBA.
 * No camera, no install, shell uid.
 *   FxHarness <frame.raw 1760x720 BGR> <out.rgba> <off|enhance|detect|both> <model.tflite> <seconds> <variant> [w h]
 * Output 1 stands for the cluster's picture (not owned: gets the effects). With FX_SUB=1 in the
 * environment a second output stands for a hub subscriber (widget, recorder: plain camera) and
 * its last frame goes to <out.rgba>.sub.rgba.
 */
public class FxHarness {
    public static void run(String[] a) throws Exception {
        byte[] bgr = Files.readAllBytes(Paths.get(a[0]));
        String mode = a[2];
        int seconds = Integer.parseInt(a[4]);
        String variant = a[5];
        int w = a.length > 7 ? Integer.parseInt(a[6]) : 1054, h = a.length > 7 ? Integer.parseInt(a[7]) : 720;
        CameraDetector.setModelFileForHarness(new File(a[3]));
        GlFanout f = new GlFanout(handle -> { System.out.println("output lost " + handle); return Unit.INSTANCE; });
        System.out.println("gl ready: " + f.awaitReady(5000));
        CameraVisionSettings.INSTANCE.overrideForHarness(mode.equals("enhance") || mode.equals("both"),
            mode.equals("detect") || mode.equals("both"));
        ImageReader reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3);
        f.addOutput(1, "camera", reader.getSurface(), variant, 0, false);
        ImageReader sub = "1".equals(System.getenv("FX_SUB")) ? ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3) : null;
        if (sub != null) f.addOutput(2, "camera", sub.getSurface(), variant, 0, true);
        byte[] subLast = null;
        long t0 = SystemClock.uptimeMillis(), cpu0 = cpuMs(), frames = 0;
        byte[] last = null; int stride = 0;
        while (SystemClock.uptimeMillis() - t0 < seconds * 1000L) {
            f.submitCameraFrame(bgr, 1760, 720, 3, arr -> Unit.INSTANCE);
            frames++;
            SystemClock.sleep(33);
            Image img = reader.acquireLatestImage();
            if (img != null) {
                Image.Plane p = img.getPlanes()[0];
                stride = p.getRowStride();
                ByteBuffer b = p.getBuffer();
                last = new byte[b.remaining()];
                b.get(last);
                img.close();
            }
            Image si = sub != null ? sub.acquireLatestImage() : null;
            if (si != null) {
                ByteBuffer b = si.getPlanes()[0].getBuffer();
                subLast = new byte[b.remaining()];
                b.get(subLast);
                si.close();
            }
        }
        long wall = SystemClock.uptimeMillis() - t0, cpu = cpuMs() - cpu0;
        System.out.println("mode=" + mode + " variant=" + variant + " frames=" + frames + " wall=" + wall
            + "ms process cpu=" + cpu + "ms => " + (100 * cpu / wall) + "% of one core");
        if (last != null) {
            try (FileOutputStream o = new FileOutputStream(a[1])) {
                for (int y = 0; y < h; y++) o.write(last, y * stride, w * 4);
            }
            System.out.println("wrote " + a[1] + " " + w + "x" + h);
            if (subLast != null) {
                try (FileOutputStream o = new FileOutputStream(a[1] + ".sub.rgba")) {
                    for (int y = 0; y < h; y++) o.write(subLast, y * stride, w * 4);
                }
                System.out.println("wrote " + a[1] + ".sub.rgba");
            }
        } else System.out.println("no frame came out");
    }

    private static long cpuMs() throws Exception {
        String stat = new String(Files.readAllBytes(Paths.get("/proc/self/stat")));
        String[] s = stat.substring(stat.lastIndexOf(')') + 2).split(" ");
        return (Long.parseLong(s[11]) + Long.parseLong(s[12])) * 10; // utime+stime, 100 Hz ticks
    }
}
