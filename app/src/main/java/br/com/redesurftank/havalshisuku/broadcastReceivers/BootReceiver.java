package br.com.redesurftank.havalshisuku.broadcastReceivers;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;

import br.com.redesurftank.havalshisuku.services.ForegroundService;
import br.com.redesurftank.havalshisuku.managers.ServiceManager;
import br.com.redesurftank.havalshisuku.managers.StartupAppManager;
import br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher;

public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "BootReceiver";

    @SuppressLint("UnsafeProtectedBroadcastReceiver")
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent != null ? intent.getAction() : null;
        // A process started early (EarlyStartListenerService) only ran the AA mount; the rest of
        // the start-up runs now, at the same point it always did. No-op once it has run.
        br.com.redesurftank.App.runDeferredStartup("boot_receiver_" + action);
        if (Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) {
            Log.w(TAG, "Locked boot completed received; waiting for full boot before starting service.");
            return;
        }

        ServiceManager.getInstance().setTimeBootReceived(SystemClock.uptimeMillis());
        Log.w(TAG, "Boot event received (" + action + "), starting service...");
        // Start the BackgroundService
        Intent serviceIntent = new Intent(context, ForegroundService.class);
        context.startForegroundService(serviceIntent);

        // Fired here rather than from the service so the first startActivity lands as early as
        // possible - the OEM launcher is still settling at this point. The manager schedules its
        // own retries and is guarded by a per-boot token, so calling it twice is harmless.
        try {
            StartupAppManager.INSTANCE.onBootCompleted("boot_receiver");
        } catch (Exception e) {
            Log.e(TAG, "Startup app launch failed: " + e.getMessage(), e);
        }

        // A car whose overrides were set before this feature shipped never
        // publishes them until the user happens to edit one otherwise.
        DisplayAppLauncher.INSTANCE.publishIconOverrides();
    }
}
