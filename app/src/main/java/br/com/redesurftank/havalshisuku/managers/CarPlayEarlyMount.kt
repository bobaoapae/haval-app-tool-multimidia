package br.com.redesurftank.havalshisuku.managers

import android.content.Context
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.utils.TelnetClientWrapper
import java.io.File

/**
 * Binds the CarPlay patches and the cluster helper at Impulse start, before the CarPlay processes start,
 * so CarPlayPatchManager.ensureMounted finds them mounted and the boot needs no host reload and no
 * SystemUI icon refresh (Regra 43).
 *
 * Possible since Impulse starts at system ready (EarlyStartListenerService, ~9 s on the car); the CarPlay
 * processes start at ~14-15 s. Before, Impulse mounted at ~20 s and replaced both processes.
 *
 * Only what Impulse itself verified is mounted early: ensureMounted records a plan (stamped with this
 * build's lastUpdateTime) after the staged patches matched the bundled ones and were mounted. A new
 * Impulse build, a turned-off auto-mount, or a failed check skips this and the boot takes the old path.
 */
object CarPlayEarlyMount {
    private const val TAG = "CarPlayEarlyMount"
    private const val PLAN_KEY = "carPlayEarlyMountPlan"
    private const val SCRIPT_ASSET = "carplay_early/carplay-early-mount.sh"
    private const val MARKER = "CP_EARLY_MOUNT_DONE"
    // Prefs read directly: the owning objects are not initialised this early.
    private const val CLUSTER_MAP_KEY = "carPlayClusterMap"
    private const val FRIDA_BRIDGE_KEY = "carplayBridgeAutomaticEnabled"

    /** This boot's CP_ result, or null when the early mount did not run. */
    @Volatile
    var result: String? = null
        private set

    /** A CarPlay process started while the binds were applied: ensureMounted must reload it. */
    fun raced(): Boolean = result?.startsWith("CP_RACE") == true

    private fun prefs(context: Context) =
        context.getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)

    private fun updateTime(context: Context): Long =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }
            .getOrDefault(-1L)

    /** ensureMounted: patches verified against the bundled ones and mounted; helper as now wanted. */
    fun recordPlan(helper: Pair<String, String>?) {
        val context = App.getDeviceProtectedContext()
        val plan = "${updateTime(context)}|${helper?.first.orEmpty()}|${helper?.second.orEmpty()}"
        if (prefs(context).getString(PLAN_KEY, null) == plan) return
        prefs(context).edit().putString(PLAN_KEY, plan).apply()
        ClusterPersistentEventLogger.log("carplay_early_mount_plan", mapOf("helper" to (helper != null)))
    }

    /** Patches removed, auto-mount off, or ensureMounted failed: the next boot takes the old path. */
    fun clearPlan(reason: String) {
        val context = App.getDeviceProtectedContext()
        if (!prefs(context).contains(PLAN_KEY)) return
        prefs(context).edit().remove(PLAN_KEY).apply()
        ClusterPersistentEventLogger.log("carplay_early_mount_plan", mapOf("cleared" to reason))
    }

    /** App start, off the main thread, right after the Android Auto mount. */
    @JvmStatic
    fun runAtStart(context: Context) {
        val startedMs = android.os.SystemClock.elapsedRealtime()
        val outcome = try {
            mount(context)
        } catch (t: Throwable) {
            "CP_ERROR ${t.javaClass.simpleName}"
        }
        result = outcome
        val endedMs = android.os.SystemClock.elapsedRealtime()
        Log.e(TAG, "early mount: $outcome")
        // The logger needs the start-up to have run (storage); an early start waits for the boot.
        Thread({
            val deadline = android.os.SystemClock.elapsedRealtime() + 120_000L
            while (!App.isStartupDone() && android.os.SystemClock.elapsedRealtime() < deadline) {
                Thread.sleep(500)
            }
            ClusterPersistentEventLogger.log(
                "carplay_early_mount",
                mapOf("result" to outcome, "startMs" to startedMs, "endMs" to endedMs)
            )
        }, "carplay-early-log").apply { isDaemon = true; start() }
    }

    private fun mount(context: Context): String {
        val prefs = prefs(context)
        if (!prefs.getBoolean(SharedPreferencesKeys.CARPLAY_PATCH_AUTO_MOUNT.key, true)) return "CP_OFF"
        val plan = prefs.getString(PLAN_KEY, null) ?: return "CP_NO_PLAN"
        val parts = plan.split("|")
        if (parts.size != 3 || parts[0] != updateTime(context).toString()) return "CP_STALE_PLAN"
        val helperWanted = prefs.getBoolean(CLUSTER_MAP_KEY, true) && !prefs.getBoolean(FRIDA_BRIDGE_KEY, false)
        val helperArgs = if (helperWanted && parts[1].isNotEmpty() && parts[2].isNotEmpty()) {
            " '${parts[1]}' '${parts[2]}'"
        } else {
            ""
        }
        val script = File(context.filesDir, "carplay-early-mount.sh")
        context.assets.open(SCRIPT_ASSET).use { input -> script.outputStream().use { input.copyTo(it) } }
        val telnet = TelnetClientWrapper()
        try {
            telnet.connect("127.0.0.1", 23, 400)
            val output = telnet.executeUntilMarker("sh ${script.absolutePath}$helperArgs", MARKER, 8_000)
            return output.lines().lastOrNull { it.startsWith("CP_") }?.trim() ?: "CP_NO_OUTPUT"
        } finally {
            runCatching { telnet.disconnect() }
        }
    }
}
