package br.com.redesurftank.havalshisuku.streams;

import android.os.IBinder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Root-only helper run with app_process ({@link CameraGuideLines}): writes the camera ECU's guide-line overlay command
 * and prints the readback. The app's own uid cannot: car_service requires CAR_VENDOR_EXTENSION (signature|privileged).
 *
 * <p>Measured on the car 2026-12-12 ({@code docs/architecture/camera-vision.md}): write 1 hides the guide lines
 * (status 3), write 3 shows them again (status 0); 0 and 2 change nothing. Only 1 and 3 are accepted here.
 */
public final class GuideLinesTool {
    /** HUT6_GUID_OVL_DISPLAY_CMD (Read_Write). */
    static final int CMD = 557854772;
    /** HAP_FD2_GUIDOVLSTS: 0 shown, 3 hidden. */
    static final int STS = 557863853;

    private GuideLinesTool() {}

    public static void main(String[] args) {
        int code = 1;
        try {
            int value = Integer.parseInt(args[0]);
            if (value != CameraGuideLines.HIDE && value != CameraGuideLines.SHOW) throw new IllegalArgumentException("value " + value);
            IBinder car = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "car_service");
            Object icar = Class.forName("android.car.ICar$Stub").getMethod("asInterface", IBinder.class).invoke(null, car);
            IBinder pb = (IBinder) Class.forName("android.car.ICar").getMethod("getCarService", String.class).invoke(icar, "property");
            Object prop = Class.forName("android.car.hardware.property.ICarProperty$Stub").getMethod("asInterface", IBinder.class).invoke(null, pb);
            Class<?> ip = Class.forName("android.car.hardware.property.ICarProperty");
            Class<?> v = Class.forName("android.car.hardware.CarPropertyValue");
            Method get = ip.getMethod("getProperty", int.class, int.class);
            Method set = ip.getMethod("setProperty", v);
            Method val = v.getMethod("getValue");
            set.invoke(prop, v.getConstructor(int.class, int.class, Object.class).newInstance(CMD, 0, value));
            // The ECU answers within ~1.5 s (car, 2026-12-12).
            Object status = null;
            for (int i = 0; i < 20; i++) {
                Thread.sleep(100);
                Object o = get.invoke(prop, STS, 0);
                status = o == null ? null : val.invoke(o);
                if (status != null && status.equals(CameraGuideLines.expectedStatus(value))) break;
            }
            System.out.println("GL_STATUS=" + status);
            code = 0;
        } catch (InvocationTargetException e) {
            System.out.println("GL_FAILED " + e.getCause());
        } catch (Throwable t) {
            System.out.println("GL_FAILED " + t);
        }
        System.out.flush();
        System.exit(code);
    }
}
