package br.com.redesurftank;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.webkit.WebView;

import br.com.redesurftank.havalshisuku.BuildConfig;
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger;
import br.com.redesurftank.havalshisuku.services.ForegroundService;

public class App extends Application {

    private static Application sApplication;
    private static Context deviceProtectedContext;
    /** 1 = binds before Android Auto, 2 = process already up, leave it. */
    private volatile int earlyMountResult;
    /** The first mount attempt and its retries are over (or auto-mount is off). */
    private static volatile boolean aaMountSettled;
    /** Process started before the boot completed (the early-start listener, see below). */
    private boolean startedBeforeBoot;
    private long attachStartElapsedMs;
    private long attachEndElapsedMs;
    private static final java.util.concurrent.atomic.AtomicBoolean startupRan =
            new java.util.concurrent.atomic.AtomicBoolean();

    public static Application getApplication() {
        return sApplication;
    }

    public static Context getContext() {
        return getApplication().getApplicationContext();
    }

    public synchronized static Context getDeviceProtectedContext() {
        if (deviceProtectedContext == null) {
            deviceProtectedContext = getApplication().createDeviceProtectedStorageContext();
        }
        return deviceProtectedContext;
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        // Earliest app code. A background thread started in onCreate was still
        // queued when Android Auto opened the stock APK (~13 s). This call
        // runs on the main thread as the process is created (~11 s).
        sApplication = this;
        attachStartElapsedMs = android.os.SystemClock.elapsedRealtime();
        startedBeforeBoot = !isBootCompleted();
        deviceProtectedContext = createDeviceProtectedStorageContext();
        boolean autoMount = false;
        // The main thread's StrictMode policy throws NetworkOnMainThreadException on any socket,
        // loopback included, so this call always returned 0 and the mount waited for the
        // background retry (car 2026-12-06: attach 9.67-10.00 s, mount by the retry at 10.42 s).
        android.os.StrictMode.ThreadPolicy policy = android.os.StrictMode.getThreadPolicy();
        try {
            autoMount = autoMountEnabled();
            if (autoMount) {
                android.os.StrictMode.setThreadPolicy(
                        new android.os.StrictMode.ThreadPolicy.Builder(policy).permitNetwork().build());
                earlyMountResult = mountAndroidAutoThroughLocalTelnet();
            }
        } catch (Throwable ignored) {
            earlyMountResult = 0;
        } finally {
            android.os.StrictMode.setThreadPolicy(policy);
        }
        aaMountSettled = !autoMount || earlyMountResult == 1 || earlyMountResult == 2
                || earlyMountResult == -1;
        attachEndElapsedMs = android.os.SystemClock.elapsedRealtime();
        android.util.Log.e("ImpulseAaEarly", "attach mount=" + earlyMountResult
                + " beforeBoot=" + startedBeforeBoot);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sApplication = this;
        // After the Android Auto mount: CarPlay's processes start later (~14-15 s), and its helper
        // copy is too slow for the main thread.
        if (getPackageName().equals(Application.getProcessName())) {
            new Thread(() -> br.com.redesurftank.havalshisuku.managers.CarPlayEarlyMount.runAtStart(
                    getDeviceProtectedContext()), "carplay-early-mount").start();
        }
        if (!aaMountSettled) {
            new Thread(() -> {
                try {
                    mountAndroidAutoAsEarlyAsShizukuAllows();
                } finally {
                    aaMountSettled = true;
                }
            }, "aa-early-mount").start();
        }
        if (startedBeforeBoot) {
            // Started by EarlyStartListenerService at system ready, only so the mount above runs
            // before Android Auto starts. Everything else keeps its old timing: the boot
            // broadcast (BootReceiver) runs it, or this watcher if that broadcast never comes.
            waitForBootThenStart();
            return;
        }
        runStartup("process_start");
    }

    /** runStartup has run (storage and logging are usable). */
    public static boolean isStartupDone() {
        return startupRan.get();
    }

    /** The AA early mount and its retries are over; boot work that competes with it can go. */
    public static boolean isAaMountSettled() {
        return aaMountSettled;
    }

    /**
     * The start-up that used to run in onCreate. Runs once per process: at process start, or for
     * an early-started process when the boot completes. BootReceiver calls this on every boot
     * broadcast; after the first run it is a no-op.
     */
    public static void runDeferredStartup(String reason) {
        Application app = sApplication;
        if (app instanceof App) ((App) app).runStartup(reason);
    }

    private void runStartup(String reason) {
        if (!startupRan.compareAndSet(false, true)) return;
        br.com.redesurftank.havalshisuku.utils.SessionApkCache.clear(
                getCacheDir(), getExternalFilesDir(null));
        if (BuildConfig.DEBUG) {
            // This process is directBootAware. WebView reads credential storage and
            // throws before the user is unlocked, which used to kill the process
            // and push the Android Auto mount until after AA had already started.
            try {
                WebView.setWebContentsDebuggingEnabled(true);
            } catch (Throwable ignored) {
            }
        }
        br.com.redesurftank.havalshisuku.diagnostics.MainThreadStallMonitor.start();
        ClusterPersistentEventLogger.logText(
                "app_start",
                "versionCode=" + BuildConfig.VERSION_CODE + " versionName=" + BuildConfig.VERSION_NAME
        );
        java.util.Map<String, Object> mount = new java.util.LinkedHashMap<>();
        mount.put("result", earlyMountResult);
        mount.put("beforeBoot", startedBeforeBoot);
        mount.put("processStartMs", android.os.Process.getStartElapsedRealtime());
        mount.put("attachStartMs", attachStartElapsedMs);
        mount.put("attachEndMs", attachEndElapsedMs);
        mount.put("startupMs", android.os.SystemClock.elapsedRealtime());
        mount.put("startupReason", reason);
        ClusterPersistentEventLogger.log("aa_early_mount", mount);
        br.com.redesurftank.havalshisuku.managers.CarPlayBridgeBootstrapManager.start(this);
        br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.ensureDefaultDesktopShortcuts();

        // Before ForegroundService / cluster projector start: if the active theme is
        // legacy or contract-incompatible, fall back to the APK-bundled Default.
        //
        // This process is started by a directBootAware receiver, so onCreate can run while
        // credential-protected storage is still locked — and themes/ lives there. Every theme
        // then reads as missing and a perfectly valid one gets reset. The migration reports
        // that case instead of guessing, and we retry once the user is unlocked.
        if (!br.com.redesurftank.havalshisuku.managers.ThemeManager.getInstance(this).runStartupThemeMigrations()) {
            scheduleThemeMigrationOnUserUnlock();
        }

        var context = getContext();
        Intent serviceIntent = new Intent(context, ForegroundService.class);
        context.startForegroundService(serviceIntent);
    }

    /** Fallback for an early start: run the start-up when sys.boot_completed turns 1. */
    private void waitForBootThenStart() {
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            long deadline = android.os.SystemClock.elapsedRealtime() + 180_000L;
            while (!startupRan.get() && !isBootCompleted()
                    && android.os.SystemClock.elapsedRealtime() < deadline) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException stopped) {
                    break;
                }
            }
            main.post(() -> runStartup("boot_completed_watch"));
        }, "boot-wait").start();
    }

    private static boolean isBootCompleted() {
        try {
            Object value = Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class)
                    .invoke(null, "sys.boot_completed");
            return "1".equals(value);
        } catch (Throwable unknown) {
            return true; // can't tell: behave exactly as before
        }
    }

    /**
     * @return 1 when the binds landed before Android Auto started, 2 when the
     *         process was already up (do not swap under it), -1 when the staged
     *         APK is missing, 0 when telnet is not up yet.
     */
    private int mountAndroidAutoThroughLocalTelnet() {
        java.io.File script = new java.io.File(
                getDeviceProtectedContext().getFilesDir(), "aa-cluster-mount-early.sh");
        if (!copyAssetTo("aa_cluster/aa-cluster-mount-early.sh", script)) return 0;
        br.com.redesurftank.havalshisuku.utils.TelnetClientWrapper telnet =
                new br.com.redesurftank.havalshisuku.utils.TelnetClientWrapper();
        try {
            telnet.connect("127.0.0.1", 23, 400);
            // "app-only" while "Mapa no cluster" is off: the D0 fit needs the App patch,
            // the map Service is opt-in.
            String mode = clusterServiceEnabled() ? "" : " app-only";
            // Read until the script's end marker: executeCommand stopped at telnetd's login
            // prompt and returned "" before the script ran (result 0 on every boot).
            String output = telnet.executeUntilMarker(
                    "sh " + script.getAbsolutePath() + mode, "AA_EARLY_MOUNT_DONE", 3000);
            if (output == null) return 0;
            if (output.contains("MOUNT_EARLY")) return 1;
            if (output.contains("MOUNT_LATE")) return 2;
            if (output.contains("MOUNT_NO_SOURCE")) return -1;
            return 0;
        } catch (Throwable ignored) {
            return 0;
        } finally {
            try {
                telnet.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    private boolean copyAssetTo(String assetPath, java.io.File script) {
        try (java.io.InputStream in = getAssets().open(assetPath);
             java.io.OutputStream out = new java.io.FileOutputStream(script)) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = in.read(buf)) > 0) {
                out.write(buf, 0, read);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean clusterServiceEnabled() {
        return getDeviceProtectedContext()
                .getSharedPreferences("haval_prefs", MODE_PRIVATE)
                .getBoolean("aaClusterServiceAutoMount",
                        br.com.redesurftank.havalshisuku.managers.AndroidAutoPatchManager.CLUSTER_SERVICE_DEFAULT);
    }

    private boolean autoMountEnabled() {
        return getDeviceProtectedContext()
                .getSharedPreferences("haval_prefs", MODE_PRIVATE)
                .getBoolean("aaPatchAutoMount", false);
    }

    private void mountAndroidAutoAsEarlyAsShizukuAllows() {
        for (int i = 0; i < 40; i++) {
            try {
                if (!autoMountEnabled()) return;
                int mounted = mountAndroidAutoThroughLocalTelnet();
                if (mounted == 1 || mounted == 2) return;
                if (mounted < 0) break;
            } catch (Throwable ignored) {
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException stopped) {
                return;
            }
        }
        for (int i = 0; i < 200; i++) {
            try {
                if (rikka.shizuku.Shizuku.pingBinder()) {
                    boolean autoMount = getDeviceProtectedContext()
                            .getSharedPreferences("haval_prefs", MODE_PRIVATE)
                            .getBoolean("aaPatchAutoMount", false);
                    if (!autoMount) return;
                    br.com.redesurftank.havalshisuku.managers.AndroidAutoPatchManager.INSTANCE
                            .ensureMountedWithService();
                    if (br.com.redesurftank.havalshisuku.managers.AndroidAutoPatchManager.INSTANCE.isMounted()) {
                        return;
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                Thread.sleep(250);
            } catch (InterruptedException stopped) {
                return;
            }
        }
    }

    /**
     * Runs the theme migration again as soon as credential-protected storage unlocks.
     * Registered on the device-protected context because the app is still locked here.
     */
    private void scheduleThemeMigrationOnUserUnlock() {
        Context deviceContext = getDeviceProtectedContext();
        deviceContext.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context received, Intent intent) {
                br.com.redesurftank.havalshisuku.managers.ThemeManager
                        .getInstance(App.this)
                        .runStartupThemeMigrations();
                try {
                    deviceContext.unregisterReceiver(this);
                } catch (IllegalArgumentException alreadyGone) {
                    // Already unregistered - nothing to undo.
                }
            }
        }, new IntentFilter(Intent.ACTION_USER_UNLOCKED));
    }
}
