import java.lang.reflect.Method;

/**
 * Loads NsInner through an ISOLATED classloader namespace built the way the framework builds an
 * app's (ClassLoaderFactory.createClassLoader, isNamespaceShared=false) - i.e. the same linker
 * rules a Shizuku user service's APK classloader gets - then calls its JNI probe.
 * Run: app_process -Djava.class.path=<dex> /system/bin NsTest <dex> <libdir> [init]
 */
public class NsTest {
    public static void main(String[] a) throws Throwable {
        Class<?> f = Class.forName("com.android.internal.os.ClassLoaderFactory");
        Method m = null;
        for (Method x : f.getDeclaredMethods()) {
            if (x.getName().equals("createClassLoader") && x.getParameterTypes().length == 7) m = x;
        }
        System.out.println("factory=" + m);
        m.setAccessible(true);
        ClassLoader parent = ClassLoader.getSystemClassLoader().getParent();
        ClassLoader cl = (ClassLoader) m.invoke(null, a[0], a[1], a[1], parent, 28, false, null);
        System.out.println("isolated loader=" + cl);
        Class<?> inner = cl.loadClass("NsInner");
        Object r = inner.getMethod("run", boolean.class).invoke(null, a.length > 2);
        System.out.println(r);
    }
}
