package br.com.redesurftank.havalshisuku.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger

/**
 * GPS for the HUD map and the radar. A fresh install leaves the permission off, and nothing
 * granted it again (owner, 2026-11-24: from a reinstall on 11-22 the HUD showed only the
 * fallback arrows and the radar stayed idle, "radar_no_location_permission" on every boot).
 * Granted to ourselves through Shizuku, as AutoBrightnessManager does for the sun mode.
 */
object LocationPermission {
    fun granted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * True once the app holds the permission, granting it through Shizuku when it is ready.
     * Blocking (a shell command): call off the main thread. [who] names the caller in the log.
     */
    fun ensure(context: Context, who: String): Boolean {
        if (granted(context)) return true
        if (!ShizukuUtils.isShizukuAvailable()) return false
        runCatching {
            ShizukuUtils.runCommandAndGetOutput(arrayOf("pm", "grant", context.packageName, Manifest.permission.ACCESS_FINE_LOCATION))
        }
        val ok = granted(context)
        ClusterPersistentEventLogger.log("location_permission_grant", mapOf("by" to who, "ok" to ok))
        return ok
    }
}
