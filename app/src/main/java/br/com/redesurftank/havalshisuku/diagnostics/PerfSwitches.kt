package br.com.redesurftank.havalshisuku.diagnostics

import android.os.SystemClock
import br.com.redesurftank.havalshisuku.BuildConfig

/**
 * Live A/B switches for CPU measurements on the car, debug builds only: `adb shell setprop
 * debug.impulse.<name> 0` turns a feature off, `1` or unset leaves it on. Read through a 1 s cache, so
 * the hot paths that ask pay a field read. Release builds always answer "on".
 *
 * - frost: the card frost over the projection maps (ClusterCardFrost)
 * - widgets: drawing into the hub's widget outputs (GlFanout)
 * - map: the CarPlay map view on display 3 (the decoder keeps running)
 * - underlay: the map behind the car's card on display 1 (ClusterMapUnderlay), read when a map goes live
 * - shizuku_shell: the persistent Shizuku shell for read-only commands (ShizukuPersistentShell)
 */
object PerfSwitches {
    private const val REFRESH_MS = 1_000L
    private val names = arrayOf("frost", "widgets", "map", "shizuku_shell", "underlay")
    @Volatile private var values = BooleanArray(names.size) { true }
    @Volatile private var readAtMs = 0L

    private val get: ((String) -> String?)? = runCatching {
        val method = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
        val read: (String) -> String? = { key -> method.invoke(null, key) as? String }
        read
    }.getOrNull()

    fun frost(): Boolean = on(0)
    fun widgets(): Boolean = on(1)
    fun map(): Boolean = on(2)
    fun shizukuShell(): Boolean = on(3)
    fun underlay(): Boolean = on(4)

    private fun on(index: Int): Boolean {
        if (!BuildConfig.DEBUG) return true
        val now = SystemClock.elapsedRealtime()
        if (now - readAtMs > REFRESH_MS) {
            readAtMs = now
            val reader = get
            values = BooleanArray(names.size) { i -> reader?.invoke("debug.impulse.${names[i]}") != "0" }
        }
        return values[index]
    }
}
