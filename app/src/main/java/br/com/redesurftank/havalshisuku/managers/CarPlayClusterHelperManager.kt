package br.com.redesurftank.havalshisuku.managers

import android.content.Context
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.navigation.CarPlayClusterController
import br.com.redesurftank.havalshisuku.utils.ShizukuUtils
import java.io.File
import java.security.MessageDigest

/**
 * Ships the helper that gives the CarPlay host a cluster display (scripts/carplay-cluster-helper) and
 * mounts it over TsCarPlayService's lib/arm64. It never restarts a process: CarPlayPatchManager already
 * replaces the host once per boot for its own patch, and mounts this right before that.
 */
object CarPlayClusterHelperManager {
    private const val ASSETS = "carplay_cluster"
    private const val SCRIPT = "carplay-cluster-mount.sh"
    private val LIBRARIES = listOf("libcarplay_jni.so", "libimpulse_cp_cluster.so")
    private const val BOTTOM_BAR_DP = 60
    /** The phone's main video, and the CarPlay app's view it is drawn into on D0 (measured 2026-12-01). */
    private const val MAIN_VIDEO_HEIGHT = 720
    private const val MAIN_VIEW_HEIGHT = 700
    private const val D0_HEIGHT = 720
    /** The map's safe area on D3: between the side fades, inside the top and bottom bars. */
    internal const val SAFE_SIDE = 520
    internal const val SAFE_BAR = 62

    /** The old Frida bridge hooks the same host: never both. */
    private fun wanted(): Boolean =
        CarPlayClusterController.isMapEnabled() && !CarPlayBridgeBootstrapManager.isAutomaticEnabled()

    /** Mounts or refreshes it. True when a host started from now on differs from one running already. */
    fun mountIfWanted(reason: String): Boolean {
        if (!wanted()) return false
        val output = runCatching {
            val source = extract()
            run("mount '${source.path}' '${version(source)}'")
        }.getOrElse { it.toString() }
        log("mount", reason, output)
        return output.contains("CPCL_MOUNTED")
    }

    /** Directory and version for CarPlayEarlyMount's next boot, or null when the helper is not wanted. */
    fun earlyMountArgs(): Pair<String, String>? = runCatching {
        if (!wanted()) return null
        val source = directory()
        if (!File(source, SCRIPT).isFile) return null
        source.path to version(source)
    }.getOrNull()

    fun unmount(reason: String) {
        log("unmount", reason, runCatching { run("unmount", extract()) }.getOrElse { it.toString() })
    }

    /** The setting changed. The running host keeps what it loaded; the next one follows the setting. */
    fun settingChanged() {
        if (wanted()) mountIfWanted("setting") else unmount("setting")
    }

    private fun run(arguments: String, source: File = directory()): String =
        ShizukuUtils.runCommandAndGetOutput(
            arrayOf("sh", "-c", "sh '${File(source, SCRIPT).path}' $arguments 2>&1")).orEmpty().trim()

    private fun directory() = File(App.getDeviceProtectedContext().filesDir, ASSETS)

    private fun extract(): File {
        val context = App.getDeviceProtectedContext()
        val target = directory().apply { mkdirs() }
        for (name in LIBRARIES + SCRIPT) {
            context.assets.open("$ASSETS/$name").use { input ->
                File(target, name).outputStream().use { input.copyTo(it) }
            }
        }
        File(target, "config").writeText(config(mainSafeBottom(context)))
        return target
    }

    private fun mainSafeBottom(context: Context): Int {
        val bar = context.getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
            .getBoolean(SharedPreferencesKeys.PERSISTENT_BOTTOM_BAR.key, false)
        return if (bar) videoInset((BOTTOM_BAR_DP * context.resources.displayMetrics.density).toInt()) else 0
    }

    /** Screen pixels under the bar, as video pixels: the view squeezes 720 video lines into 700. */
    internal fun videoInset(barPx: Int): Int {
        val visible = Math.round((D0_HEIGHT - barPx) * MAIN_VIDEO_HEIGHT / MAIN_VIEW_HEIGHT.toFloat())
        return (MAIN_VIDEO_HEIGHT - visible).coerceIn(0, 300)
    }

    internal fun config(mainSafeBottom: Int): String = """
        stage=3
        advertise=1
        profile=0
        width_mm=292
        height_mm=110
        fps=30
        url=maps:/car/instrumentcluster/map
        initial_url=1
        show_ui_ms=5000
        safe_left=$SAFE_SIDE
        safe_right=$SAFE_SIDE
        safe_top=$SAFE_BAR
        safe_bottom=$SAFE_BAR
        main_safe_bottom=$mainSafeBottom
        card=1
        card_width=640
        card_height=240
        card_width_mm=98
        card_height_mm=37
    """.trimIndent() + "\n"

    private fun version(source: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (name in LIBRARIES + SCRIPT) digest.update(File(source, name).readBytes())
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }.take(16)
    }

    private fun log(kind: String, reason: String, output: String) {
        ClusterPersistentEventLogger.log(
            "carplay_cluster_helper",
            mapOf("kind" to kind, "reason" to reason,
                "result" to output.take(120).replace(Regex("[^A-Za-z0-9_.:/-]"), "_"))
        )
    }
}
