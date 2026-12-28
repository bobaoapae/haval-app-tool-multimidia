package br.com.redesurftank.havalshisuku.managers;

import android.os.IBinder;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Root-only helper run with app_process ({@link CameraViewSelector}): asks the 360° camera unit for a view and
 * prints the readback. The app's own uid cannot: car_service requires CAR_VENDOR_EXTENSION (signature|privileged).
 *
 * <p>Usage: {@code sel <1-4> <expected>} (one camera; leaves side-by-side first) or {@code soft <0|1> <expected>}
 * (side-by-side on/off). {@code expected} is the {@code HAP_FD2_SIGVIEWINDCN} value to wait for, -1 not to wait.
 * Measured on the car 2026-12-11/12: sel 1..4 → 9..12, soft 1 → 20, soft 0 → back to the previous view.
 * Only works while the car's 360° screen is open.
 *
 * <p>Optional 4th argument: a file the app creates the moment R is engaged or the screen closes. It is checked
 * right before every write, because starting this process and waiting for the camera unit take ~1-3 s and the
 * gear can change meanwhile. Nothing is written once it exists.
 */
public final class CameraViewTool {
    /** HUT6_SGL_VIEW_SEL (Read_Write). */
    static final int SEL = 557854845;
    /** HUT6_VIEW_SOFTSWITCHCMD (Write). */
    static final int SOFT = 557854773;
    /** HAP_FD2_SIGVIEWINDCN (Read). */
    static final int IND = 557863861;
    static final int SIDES_INDICATION = 20;

    private CameraViewTool() {}

    /** The camera unit, as {@link #request} sees it. */
    interface Unit360 {
        void write(int id, int value) throws Exception;
        int indication() throws Exception;
        void pause(long ms) throws Exception;
        /** The request no longer applies: R engaged or the 360° screen closed. */
        boolean cancelled();
        /** Whether {@link #cancelled} can be trusted to notice; without it nothing is written twice. */
        boolean canCancel();
    }

    /** Asks for the view and returns the last readback. */
    static int request(Unit360 unit, boolean sel, int value, int expected) throws Exception {
        int id = sel ? SEL : SOFT;
        if (unit.cancelled()) return unit.indication();
        if (sel && SIDES_INDICATION == unit.indication()) {
            // A single camera from side-by-side: leave it first (soft 0), as the OEM button release does.
            unit.write(SOFT, 0);
            unit.pause(300);
        }
        int before = unit.indication();
        if (unit.cancelled()) return before;
        unit.write(id, value);
        int ind = unit.indication();
        // The camera unit answered within ~0.3-1.5 s on the car; one rewrite if it missed the first. Not if the
        // view moved to something else meanwhile: then the car chose it.
        for (int i = 0; expected >= 0 && ind != expected && i < 30; i++) {
            unit.pause(100);
            if (unit.cancelled()) return unit.indication();
            if (i == 15 && unit.canCancel() && ind == before) unit.write(id, value);
            ind = unit.indication();
        }
        return ind;
    }

    public static void main(String[] args) {
        int code = 1;
        try {
            String mode = args[0];
            int value = Integer.parseInt(args[1]);
            int expected = Integer.parseInt(args[2]);
            boolean sel = mode.equals("sel");
            if (sel ? (value < 1 || value > 4) : !mode.equals("soft") || (value != 0 && value != 1)) {
                throw new IllegalArgumentException(mode + " " + value);
            }
            IBinder car = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "car_service");
            Object icar = Class.forName("android.car.ICar$Stub").getMethod("asInterface", IBinder.class).invoke(null, car);
            IBinder pb = (IBinder) Class.forName("android.car.ICar").getMethod("getCarService", String.class).invoke(icar, "property");
            Object prop = Class.forName("android.car.hardware.property.ICarProperty$Stub").getMethod("asInterface", IBinder.class).invoke(null, pb);
            Class<?> ip = Class.forName("android.car.hardware.property.ICarProperty");
            Class<?> v = Class.forName("android.car.hardware.CarPropertyValue");
            Method get = ip.getMethod("getProperty", int.class, int.class);
            Method set = ip.getMethod("setProperty", v);
            Method val = v.getMethod("getValue");
            Constructor<?> mk = v.getConstructor(int.class, int.class, Object.class);

            File cancel = args.length > 3 ? new File(args[3]) : null;
            boolean canCancel = cancel != null && cancel.getParentFile() != null && cancel.getParentFile().isDirectory();
            Unit360 unit = new Unit360() {
                @Override public void write(int id, int v360) throws Exception { set.invoke(prop, mk.newInstance(id, 0, v360)); }
                @Override public int indication() throws Exception { return read(prop, get, val); }
                @Override public void pause(long ms) throws Exception { Thread.sleep(ms); }
                @Override public boolean cancelled() { return canCancel && cancel.exists(); }
                @Override public boolean canCancel() { return canCancel; }
            };
            int ind = request(unit, sel, value, expected);
            if (unit.cancelled()) System.out.println("CV_CANCELLED");
            if (cancel != null && !canCancel) System.out.println("CV_NO_CANCEL");
            System.out.println("CV_IND=" + ind);
            code = 0;
        } catch (InvocationTargetException e) {
            System.out.println("CV_FAILED " + e.getCause());
        } catch (Throwable t) {
            System.out.println("CV_FAILED " + t);
        }
        System.out.flush();
        System.exit(code);
    }

    private static int read(Object prop, Method get, Method val) throws Exception {
        Object o = get.invoke(prop, IND, 0);
        Object x = o == null ? null : val.invoke(o);
        return x instanceof Integer ? (Integer) x : -1;
    }
}
