package br.com.redesurftank.havalshisuku.services;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher;
import br.com.redesurftank.havalshisuku.managers.HvacPanelSuppressor;
import br.com.redesurftank.havalshisuku.managers.LeftBarAcTapPolicy;

public class AccessibilityService extends android.accessibilityservice.AccessibilityService {

    private static final String TAG = "AccessibilityService";

    /** One attempt per process: a service that still lacks the capability must not loop. */
    private static boolean reRegistered = false;

    private long lastLeftBarAcTapMs = 0L;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        AccessibilityServiceInfo info = getServiceInfo();
        if (reRegistered || info == null || (info.getCapabilities()
                & AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT) != 0) return;
        reRegistered = true;
        new Thread(this::reRegister, "a11y-reregister").start();
    }

    /**
     * After an app update Android keeps the service configuration of the old version until the next
     * boot, so the left bar's taps would not arrive (car, 2026-12-22). Leaving the enabled list and
     * coming back makes it read ours. Needs WRITE_SECURE_SETTINGS, granted by ServiceManager.
     */
    private void reRegister() {
        String key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
        try {
            String current = Settings.Secure.getString(getContentResolver(), key);
            if (current == null) return;
            try {
                Settings.Secure.putString(getContentResolver(), key,
                        LeftBarAcTapPolicy.INSTANCE.withoutPackage(current, getPackageName()));
                SystemClock.sleep(1500L);
            } finally {
                Settings.Secure.putString(getContentResolver(), key, current);
            }
            Log.w(TAG, "Re-registered to load the new service configuration");
        } catch (Exception e) {
            Log.w(TAG, "Could not re-register; the next boot loads the new configuration", e);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED
                && LeftBarAcTapPolicy.INSTANCE.isAcButton(
                        event.getPackageName(), event.getContentDescription())) {
            onLeftBarAcTap();
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            CharSequence pkg = event.getPackageName();
            if (pkg != null) {
                DisplayAppLauncher.INSTANCE.onAppWindowChanged(pkg.toString());
                HvacPanelSuppressor.INSTANCE.onTopPackageChanged(pkg.toString());
            }
        }
    }

    /**
     * The A/C icon of the car's left bar. SystemUI only knows the factory A/C app, which opens
     * nothing while it is held disabled, so our own A/C popup answers instead.
     */
    private void onLeftBarAcTap() {
        long now = SystemClock.uptimeMillis();
        if (LeftBarAcTapPolicy.INSTANCE.isRepeat(now, lastLeftBarAcTapMs)) return;
        lastLeftBarAcTapMs = now;

        LeftBarAcTapPolicy.Target target = LeftBarAcTapPolicy.INSTANCE.target(
                HvacPanelSuppressor.INSTANCE.getHeldOff(),
                ViewerClimateBridgeService.Companion.hasPanel(),
                BottomBarService.Companion.canShowAcMenu());
        boolean opened = false;
        switch (target) {
            case HOME_PANEL:
                opened = ViewerClimateBridgeService.Companion.requestPanel();
                break;
            case BAR_MENU:
                opened = BottomBarService.Companion.toggleAcMenu();
                break;
            default:
                break;
        }
        Log.w(TAG, "Left bar A/C icon tapped: target=" + target + " opened=" + opened);
    }

    @Override
    public void onInterrupt() {

    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        Log.w(TAG, "onKeyEvent: " + event.getKeyCode());
        if (DisplayAppLauncher.INSTANCE.shouldConsumeAndroidAutoAccessibilityMediaKey(
                event.getKeyCode(),
                event.getAction()
        )) {
            Log.w(
                    TAG,
                    "Consumed Android Auto toggle media key: "
                            + event.getKeyCode()
                            + " action="
                            + event.getAction()
            );
            return true;
        }
        return false;
    }
}
