package br.com.redesurftank.havalshisuku.services

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.utils.ShizukuUtils
import br.com.redesurftank.havalshisuku.utils.ViewerFirstRun

/**
 * Does nothing with notifications. It exists so the system starts the Impulse process when it
 * becomes ready, instead of at the boot broadcast.
 *
 * The Android Auto map Service only loads if App.attachBaseContext bind-mounts the patched APKs
 * before Android Auto starts. Measured on the car (2026-12-06): system ready ~6 s, the OEM apps by
 * ~11 s, then nothing until the boot animation ends and the boot broadcast starts Impulse (13.6 s);
 * Android Auto starts at ~16 s. A slow boot on 2026-12-05 11:23 started Impulse at 21 s, the mount
 * logged MOUNT_LATE and the whole trip had no cluster map (16 such boots in the car's mount log).
 *
 * Enabled notification listeners are bound at system ready, and for a locked user only
 * directBootAware ones; this one is. Impulse enables it itself through Shizuku (no user step), so
 * a fresh install boots as before once and starts early from the next boot.
 */
class EarlyStartListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "EarlyStartListener"
        private const val SETTING = "enabled_notification_listeners"

        /** Adds this listener to the enabled ones if missing. Needs Shizuku; call off the main thread. */
        @JvmStatic
        fun ensureEnabled(context: Context) {
            try {
                val component =
                    ComponentName(context, EarlyStartListenerService::class.java).flattenToString()
                val current = Settings.Secure.getString(context.contentResolver, SETTING)
                val merged = ViewerFirstRun.withComponent(current, component) ?: return
                ShizukuUtils.runCommandAndGetOutput(arrayOf("settings", "put", "secure", SETTING, merged))
                ShizukuUtils.runCommandAndGetOutput(arrayOf("cmd", "notification", "allow_listener", component))
                val after = Settings.Secure.getString(context.contentResolver, SETTING)
                val enabled = ViewerFirstRun.withComponent(after, component) == null
                ClusterPersistentEventLogger.log(
                    "early_start_listener_enabled",
                    mapOf("enabled" to enabled)
                )
            } catch (e: Exception) {
                Log.e(TAG, "Could not enable the early-start listener: ${e.message}", e)
            }
        }
    }
}
