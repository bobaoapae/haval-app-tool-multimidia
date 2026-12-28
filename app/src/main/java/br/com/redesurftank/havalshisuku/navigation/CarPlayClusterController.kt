package br.com.redesurftank.havalshisuku.navigation

import android.os.Handler
import android.os.Looper
import android.util.Log
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.experimental.CarPlayCleanMapCoordinator
import br.com.redesurftank.havalshisuku.managers.CarPlayBridgeBootstrapManager
import br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
import br.com.redesurftank.havalshisuku.managers.ClusterServiceStartLatch
import br.com.redesurftank.havalshisuku.managers.NavigationOwnership
import br.com.redesurftank.havalshisuku.managers.NavigationSource
import br.com.redesurftank.havalshisuku.models.BottomBarState
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.navigation.CarPlayMapDemandPolicy.Action
import br.com.redesurftank.havalshisuku.projectors.CarPlayClusterVideoHost
import android.content.Context
import br.com.redesurftank.App
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The CarPlay counterpart of AndroidAutoClusterController: owns the demand for the CarPlay map
 * on display 3, with the same rules ([CarPlayMapDemandPolicy]).
 *
 * The map is wanted while "Mapa no cluster" in the CarPlay card is on, the theme asked for it (`window.Android.setCarPlayClusterMapEnabled(true)`), CarPlay is
 * linked (`app.carplay.session`), CarPlay is guiding or says that the phone navigates (an app that
 * sends no guidance, like Waze: map without arrows), and no other source owns navigation
 * ([NavigationOwnership]: the first to share guidance wins), with no app on D1/D3. It is drawn by
 * [CarPlayClusterVideoHost] from the stream of the helper inside com.ts.carplay. The older Frida bridge
 * ([CarPlayCleanMapCoordinator]) only gets the demand while it is enabled.
 */
object CarPlayClusterController {
    private const val TAG = "CarPlayClusterCtrl"
    /** Same as Android Auto: guidance drops for a moment while re-routing; keep the map meanwhile. */
    private const val NAVIGATION_HIDE_DEBOUNCE_MS = 5_000L

    private val main = Handler(Looper.getMainLooper())
    private val started = AtomicBoolean(false)
    private val clusterRequested = AtomicBoolean(false)
    private val secondaryAppActive = AtomicBoolean(false)
    // Main thread.
    private var shown = false
    private var sessionWasActive = false

    private val hideAfterDebounce = Runnable { reconcile("navigation_ended", debounceElapsed = true) }

    fun start() {
        if (!started.compareAndSet(false, true)) return
        br.com.redesurftank.havalshisuku.streams.CarPlayHubMap.start()
        CarPlayClusterVideoHost.start()
        br.com.redesurftank.havalshisuku.projectors.CarPlayTurnCard.start()
        CarPlayNavigationMonitor.addStateListener {
            BottomBarState.publishCarPlaySession(CarPlayNavigationMonitor.isSessionActive())
            main.post { reconcile("carplay_state") }
        }
        BottomBarState.publishCarPlaySession(CarPlayNavigationMonitor.isSessionActive())
        NavigationOwnership.addOwnerListener { main.post { reconcile("navigation_owner") } }
    }

    fun isClusterRequested(): Boolean = clusterRequested.get()

    /** Theme / projector. Like Android Auto, it does not persist across disconnects. */
    fun setClusterMapEnabled(enabled: Boolean, source: String) {
        Log.w(TAG, "setClusterMapEnabled enabled=$enabled source=$source")
        clusterRequested.set(enabled)
        main.post { reconcile("requested_by_$source") }
    }

    /** Projector: an app, or CarPlay's own screen, is on display 1 or 3. */
    fun setSecondaryAppActive(active: Boolean, source: String) {
        if (secondaryAppActive.getAndSet(active) != active) main.post { reconcile("secondary_app_$source") }
    }

    fun isMapEnabled(): Boolean = runCatching {
        App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
            .getBoolean(SharedPreferencesKeys.CARPLAY_CLUSTER_MAP.key, true)
    }.getOrDefault(true)

    /** "Mapa no cluster" in the CarPlay card. */
    fun setMapEnabled(enabled: Boolean) {
        App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean(SharedPreferencesKeys.CARPLAY_CLUSTER_MAP.key, enabled).apply()
        settingChanged()
    }

    /** "Mapa no cluster" in the CarPlay card, or the cluster navigation switch in Telas, changed. */
    fun settingChanged() {
        main.post { reconcile("setting") }
    }

    private fun inputs() = CarPlayMapDemandPolicy.Inputs(
        // Both switches: CarPlay's own "Mapa no cluster" and Telas' navigation on the cluster.
        settingOn = isMapEnabled() && AndroidAutoClusterController.navigationShownOnTheme(),
        requested = clusterRequested.get(),
        sessionActive = CarPlayNavigationMonitor.isSessionActive(),
        navigating = CarPlayNavigationMonitor.navigationActive,
        phoneNavigating = CarPlayNavigationMonitor.phoneNavigating,
        mayShowMap = NavigationOwnership.mayShowMap(NavigationSource.CARPLAY),
        secondaryAppActive = secondaryAppActive.get(),
        mainScreenOff = br.com.redesurftank.havalshisuku.managers.MainScreenGate.isOff()
    )

    /** MainScreenGate: the car's main screen went off or on. Any thread. */
    fun onMainScreenChanged(reason: String) {
        main.post { reconcile("main_screen_$reason") }
        br.com.redesurftank.havalshisuku.streams.CarPlayHubMap.onMainScreenChanged()
    }

    private fun reconcile(source: String, debounceElapsed: Boolean = false) {
        val sessionActive = CarPlayNavigationMonitor.isSessionActive()
        if (sessionWasActive && !sessionActive) clusterRequested.set(false) // a new link starts over
        sessionWasActive = sessionActive
        val current = inputs()
        if (!current.sessionActive || !current.onRoute) {
            ClusterServiceStartLatch.release(ClusterServiceStartLatch.CARPLAY) // the trip is over
        }
        when (CarPlayMapDemandPolicy.decide(current, shown)) {
            Action.SHOW -> {
                main.removeCallbacks(hideAfterDebounce)
                apply(true, source)
            }
            Action.KEEP -> if (shown) main.removeCallbacks(hideAfterDebounce)
            Action.HIDE_AFTER_DEBOUNCE -> if (debounceElapsed) {
                apply(false, source)
            } else {
                main.removeCallbacks(hideAfterDebounce)
                main.postDelayed(hideAfterDebounce, NAVIGATION_HIDE_DEBOUNCE_MS)
            }
            Action.HIDE_NOW -> {
                main.removeCallbacks(hideAfterDebounce)
                apply(false, source)
            }
        }
    }

    private fun apply(wanted: Boolean, source: String) {
        if (wanted == shown) return
        shown = wanted
        Log.w(TAG, "CarPlay map wanted=$wanted source=$source")
        ClusterPersistentEventLogger.log("carplay_cluster_map_wanted", mapOf("wanted" to wanted, "source" to source))
        CarPlayClusterVideoHost.setWanted(wanted)
        if (wanted) {
            // "Iniciar serviço na projeção no cluster": once per trip.
            br.com.redesurftank.havalshisuku.services.BottomBarService.requestServiceStartForClusterMap(
                ClusterServiceStartLatch.CARPLAY, "CARPLAY_CLUSTER_MAP_SHOWN"
            )
        }
        CarPlayCleanMapCoordinator.setPersistentDemand(
            wanted && CarPlayBridgeBootstrapManager.isAutomaticEnabled(), source)
    }
}
