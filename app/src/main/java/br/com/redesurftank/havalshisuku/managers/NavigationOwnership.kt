package br.com.redesurftank.havalshisuku.managers

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.hud.HudOverlayController
import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry.Directions
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Owns every navigation output when Android Auto and CarPlay can both guide. Rule (owner,
 * 2026-11-12): the first source to share navigation wins the windshield HUD, the theme key
 * `app.navigation.directions` and the map on display 3, until it stops. With one source this is
 * a pass-through. Neutral on purpose: sources call in here, never into each other.
 *
 * Decisions live in [NavigationOwnershipCore]; this wrapper serialises them and applies the
 * outputs in decision order. Any thread.
 */
object NavigationOwnership {
    private const val TAG = "NavOwnership"
    private val core = NavigationOwnershipCore()
    private val main = Handler(Looper.getMainLooper())
    private val ownerListeners = CopyOnWriteArrayList<(NavigationSource?) -> Unit>()
    private val flush = Runnable {
        synchronized(core) {
            val json = core.flushPending(SystemClock.elapsedRealtime()) ?: return@synchronized
            dispatch(json)
        }
    }

    fun owner(): NavigationSource? = synchronized(core) { core.owner }

    /** Whether [source] may put its map on display 3: nobody else is guiding. */
    fun mayShowMap(source: NavigationSource): Boolean = synchronized(core) { core.mayShowMap(source) }

    /** Called with the new owner (null = nobody guiding), off the decision lock. */
    fun addOwnerListener(listener: (NavigationSource?) -> Unit) {
        ownerListeners += listener
    }

    /** App start: themes get "no navigation" until a source shares guidance. */
    fun publishInactiveAtStart() {
        synchronized(core) { dispatch(core.resetToInactive()) }
    }

    /** Latest theme payload, for themes that read the key instead of waiting for a push. */
    fun lastDirectionsJson(): String = synchronized(core) { core.lastJson() }

    fun offer(
        source: NavigationSource,
        update: Directions,
        nowMs: Long = SystemClock.elapsedRealtime(),
        force: Boolean = false
    ) {
        val outcome = synchronized(core) {
            val outcome = core.offer(source, update, nowMs, force) ?: return
            // Inside the lock, so two sources' outputs can't be applied out of decision order.
            HudOverlayController.onDirections(outcome.shown, outcome.source)
            outcome.themeJson?.let(::dispatch)
            main.removeCallbacks(flush)
            main.postDelayed(flush, AndroidAutoNavigationTelemetry.THROTTLE_MS)
            outcome
        }
        if (outcome.ownerChanged) {
            val from = outcome.ownerBefore?.name ?: "NONE"
            val to = outcome.ownerAfter?.name ?: "NONE"
            Log.w(TAG, "navigation owner $from -> $to")
            ClusterPersistentEventLogger.log("navigation_owner", mapOf("from" to from, "to" to to))
            for (listener in ownerListeners) {
                runCatching { listener(outcome.ownerAfter) }
                    .onFailure { Log.e(TAG, "Owner listener failed", it) }
            }
        }
    }

    private fun dispatch(json: String) {
        ServiceManager.getInstance().dispatchTelemetryOnly(AndroidAutoTelemetryKeys.DIRECTIONS, json)
    }
}
