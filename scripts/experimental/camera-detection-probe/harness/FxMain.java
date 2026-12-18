import java.lang.reflect.Method;

/**
 * app_process entry: builds an ISOLATED classloader namespace over "<apk>:<harness.dex>" with the
 * APK's own native library dir (as the framework does for an APK, and so for Shizuku user services),
 * then runs FxHarness (GlFanout with stored frames, no camera) inside it.
 * app_process -Djava.class.path=<harness.dex> /system/bin FxMain <apk> <harness.dex> [seconds] [dump]
 */
public class FxMain {
    public static void main(String[] a) throws Throwable {
        String apk = a[0], dex = a[1];
        Class<?> f = Class.forName("com.android.internal.os.ClassLoaderFactory");
        Method m = null;
        for (Method x : f.getDeclaredMethods()) {
            if (x.getName().equals("createClassLoader") && x.getParameterTypes().length == 7) m = x;
        }
        m.setAccessible(true);
        String libPath = apk + "!/lib/arm64-v8a";
        ClassLoader parent = ClassLoader.getSystemClassLoader().getParent();
        ClassLoader cl = (ClassLoader) m.invoke(null, apk + ":" + dex, libPath, libPath, parent, 28, false, null);
        System.out.println("loader: " + cl);
        String[] rest = new String[Math.max(0, a.length - 2)];
        System.arraycopy(a, 2, rest, 0, rest.length);
        cl.loadClass("FxHarness").getMethod("run", String[].class).invoke(null, (Object) rest);
        System.exit(0);
    }
}
