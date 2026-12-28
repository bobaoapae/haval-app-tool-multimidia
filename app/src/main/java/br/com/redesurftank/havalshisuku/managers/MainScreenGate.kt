package br.com.redesurftank.havalshisuku.managers

import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.models.EngineState
import br.com.redesurftank.havalshisuku.navigation.CarPlayClusterController
import br.com.redesurftank.havalshisuku.projectors.CarStartHold

/**
 * The Android Auto and CarPlay maps on D3 follow the same signal as the rest of the cluster:
 * `car.basic.engine_state` read by [EngineState.isMainScreenOn]. When the main screen goes off,
 * ProjectorManager hides D3 and D1 and closes the apps on them; the maps now close too, instead
 * of streaming into a hidden layer. Screen on brings them back if still wanted.
 *
 * Field 2026-12-05: switched off and locked at 00:27, `car_main_screen_off` hid D3 at 00:27:40,
 * but the CarPlay map kept decoding its stream until the head unit slept at 02:27 (52k frames).
 * Charging keeps the main screen on, so a route while charging still shows its map (owner's rule).
 */
object MainScreenGate {
    // null until the first engine-state event; until then ServiceManager's cached reading counts.
    @Volatile private var off: Boolean? = null

    /** The car's main screen is off. Any thread. */
    fun isOff(): Boolean = off
        ?: runCatching { !ServiceManager.getInstance().isMainScreenOn }.getOrDefault(false)

    /** ProjectorManager: an engine-state event (it reaches listeners before ServiceManager caches it). */
    @JvmStatic
    fun onEngineState(value: String?) {
        val first = off == null
        val nowOff = !EngineState.isMainScreenOn(value)
        // Before the projectors hear about it: they ask the hold when they show themselves.
        CarStartHold.onScreen(!nowOff)
        val wasOff = isOff()
        off = nowOff
        if (!first && wasOff == nowOff) return
        if (wasOff != nowOff) {
            ClusterPersistentEventLogger.log(
                "cluster_map_main_screen",
                mapOf("screenOn" to !nowOff, "engineState" to value)
            )
        }
        val reason = if (nowOff) "off" else "on"
        AndroidAutoClusterController.onMainScreenChanged(reason)
        CarPlayClusterController.onMainScreenChanged(reason)
    }
}
