package br.com.redesurftank.havalshisuku.services;

import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher;

public class AccessibilityService extends android.accessibilityservice.AccessibilityService {

    private static final String TAG = "AccessibilityService";

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Diagnostic, to be replaced by the handler: what a tap on the car's own bars reports,
        // so the left bar's A/C button can be told apart from the others.
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED
                && String.valueOf(event.getPackageName()).contains("systemui")) {
            Log.w(TAG, "systemui click pkg=" + event.getPackageName()
                    + " class=" + event.getClassName()
                    + " desc=" + event.getContentDescription()
                    + " text=" + event.getText());
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            CharSequence pkg = event.getPackageName();
            if (pkg != null) {
                DisplayAppLauncher.INSTANCE.onAppWindowChanged(pkg.toString());
            }
        }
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
