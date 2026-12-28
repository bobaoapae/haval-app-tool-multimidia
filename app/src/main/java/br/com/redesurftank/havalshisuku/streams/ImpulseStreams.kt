package br.com.redesurftank.havalshisuku.streams

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
import br.com.redesurftank.havalshisuku.managers.ClusterSurfaceOutput
import br.com.redesurftank.havalshisuku.projectors.AaClusterVideoHost
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * Process-wide owner of the live streams. [ImpulseHubService] exposes them to client apps, but the
 * map's GPU tee also feeds the D3 cluster view, so none of this may depend on that service being
 * bound: it lives as long as Impulse's process.
 *
 * Map: AA's cluster video is decoded into [mapInput] (a GL texture of ours) instead of straight
 * into the D3 TextureView, and [GlFanout] copies each frame to D3 and to hub subscribers. Off with
 * `haval_prefs.aa_cluster_gpu_tee = false`, or when Impulse's GL does not come up: then D3 keeps the
 * original direct path (decoder -> TextureView) and the map stream is simply unavailable.
 */
object ImpulseStreams {
    private const val TAG = "ImpulseStreams"
    const val PREF_TEE = "aa_cluster_gpu_tee"
    /**
     * Hub widgets get the projection's map while its phone is linked, not only while it guides
     * (owner, 2026-12-04: the MAPA widget fell back to Impulse Home's own map the moment a route
     * ended). D3 is unaffected: its map still follows guidance. Off = the old rule.
     */
    const val PREF_MAP_WITHOUT_ROUTE = "hub_map_without_route"

    private val main = Handler(Looper.getMainLooper())
    private val states = ConcurrentHashMap<String, Int>()
    private val stateListeners = CopyOnWriteArrayList<(String, Int) -> Unit>()
    private val mapSubscribers = AtomicInteger()

    /** Set by [ImpulseHubService] while it runs: an output the GPU could no longer draw into. */
    @Volatile var onOutputLost: ((Int) -> Unit)? = null

    val fanout: GlFanout by lazy { GlFanout { handle -> main.post { onOutputLost?.invoke(handle) } } }

    val camera: CameraSource by lazy {
        CameraSource(App.getContext(), fanout) { state -> setState(StreamProtocol.STREAM_CAMERA, state) }
    }

    // ── Camera demand ────────────────────────────────────────────────────────

    /** Who is watching the camera (the hub's clients, the cluster). Main thread only. */
    private val cameraUsers = HashSet<String>()

    /** Start (or keep) the camera for [user]. Also the retry after it was unavailable. */
    fun useCamera(user: String) {
        cameraUsers.add(user)
        camera.start()
        CameraGuideLines.onCameraDemand(true)
    }

    /** [user] is done; the camera stops only when nobody else is watching. */
    fun releaseCamera(user: String) {
        if (cameraUsers.remove(user) && cameraUsers.isEmpty()) {
            camera.stopSoon()
            CameraGuideLines.onCameraDemand(false)
        }
    }

    // ── States ───────────────────────────────────────────────────────────────

    fun state(stream: String): Int = states[stream] ?: StreamProtocol.STATE_UNAVAILABLE

    fun snapshot(): Map<String, Int> {
        refreshCamera()
        states.putIfAbsent(StreamProtocol.STREAM_MAP, StreamProtocol.STATE_UNAVAILABLE)
        return HashMap(states)
    }

    /** Shizuku is up and allowed. Any thread. Widgets told "unavailable" at boot hear of it now. */
    @JvmStatic
    fun onShizukuReady() {
        // Nobody asked for the streams yet: the first snapshot will find out.
        if (states.containsKey(StreamProtocol.STREAM_CAMERA)) refreshCamera()
    }

    private fun refreshCamera() {
        val stream = StreamProtocol.STREAM_CAMERA
        val old = states[stream]
        val next = CameraStreamPolicy.refreshed(old) { camera.available() }
        if (old == null) {
            states.putIfAbsent(stream, next)
            return
        }
        // replace: the camera may have gone live meanwhile.
        if (next == old || !states.replace(stream, old, next)) return
        Log.w(TAG, "stream $stream -> $next (available now)")
        main.post {
            stateListeners.forEach { runCatching { it(stream, next) } }
            // Users that asked while it was unavailable only retry while they see that state.
            if (cameraUsers.isNotEmpty()) camera.start()
        }
    }

    fun addStateListener(l: (String, Int) -> Unit) = stateListeners.add(l)
    fun removeStateListener(l: (String, Int) -> Unit) = stateListeners.remove(l)

    private fun setState(stream: String, state: Int) {
        val old = states.put(stream, state)
        if (old == state) return
        Log.w(TAG, "stream $stream -> $state")
        main.post { stateListeners.forEach { runCatching { it(stream, state) } } }
    }

    // ── Map (the GPU tee) ────────────────────────────────────────────────────

    private var mapOutput: ClusterSurfaceOutput? = null
    private var teeDecided: Boolean? = null

    /**
     * Whether the cluster map goes through the tee in this process. Decided once (the D3 host must
     * not switch paths under a live decoder): the preference allows it and GL came up.
     */
    fun teeEnabled(): Boolean {
        teeDecided?.let { return it }
        val allowed = App.getDeviceProtectedContext()
            .getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
            .getBoolean(PREF_TEE, true)
        val on = allowed && fanout.awaitReady(1500)
        Log.w(TAG, "AA cluster GPU tee ${if (on) "ON" else "OFF"} (pref=$allowed)")
        teeDecided = on
        return on
    }

    /**
     * Main thread. The tee input AA's decoder writes into, created on first use and kept for the
     * life of the process (the lease barrier in ClusterSurfaceOutput still guards it). Null when
     * the tee is off or could not be built.
     */
    fun mapInput(): ClusterSurfaceOutput? {
        mapOutput?.takeIf { it.isAvailable }?.let { return it }
        if (!teeEnabled()) return null
        val texture = fanout.createMapInput { AaClusterVideoHost.markFrame() } ?: return null
        var created: ClusterSurfaceOutput? = null
        created = ClusterSurfaceOutput.teeInput(texture) {
            created?.let { fanout.releaseMapInput(it.texture, it.surface) }
        }
        if (created == null) {
            Log.w(TAG, "CLUSTER consumer pool full; tee input not created")
            fanout.releaseMapInput(texture, android.view.Surface(texture))
            return null
        }
        mapOutput = created
        Log.w(TAG, "AA cluster tee input ready")
        return created
    }

    fun mapDemand(): Boolean = mapSubscribers.get() > 0

    /** [PREF_MAP_WITHOUT_ROUTE]. Read each time: cheap, and a change applies on the next reconcile. */
    fun mapWithoutRoute(): Boolean = runCatching {
        App.getDeviceProtectedContext()
            .getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
            .getBoolean(PREF_MAP_WITHOUT_ROUTE, true)
    }.getOrDefault(true)

    private val mapDemandListeners = CopyOnWriteArrayList<() -> Unit>()
    fun addMapDemandListener(l: () -> Unit) = mapDemandListeners.add(l)

    private fun mapDemandChanged() {
        AndroidAutoClusterController.onMapDemandChanged()
        mapDemandListeners.forEach { runCatching { it() } }
    }

    fun mapSubscriberAdded() {
        if (mapSubscribers.incrementAndGet() == 1) mapDemandChanged()
    }

    fun mapSubscriberRemoved() {
        if (mapSubscribers.decrementAndGet() <= 0) {
            mapSubscribers.set(0)
            mapDemandChanged()
        }
    }

    /** From the cluster controller: AA could send the map now (linked, guiding, tee on). */
    fun onMapAvailability(available: Boolean) {
        if (!available) aaMap = StreamProtocol.STATE_UNAVAILABLE
        else if (aaMap != StreamProtocol.STATE_LIVE) aaMap = StreamProtocol.STATE_AVAILABLE
        publishMap()
    }

    /** From the cluster controller: frames are (not) flowing into the tee. */
    fun onMapStreaming(streaming: Boolean, available: Boolean) {
        aaMap = when {
            streaming -> StreamProtocol.STATE_LIVE
            available -> StreamProtocol.STATE_AVAILABLE
            else -> StreamProtocol.STATE_UNAVAILABLE
        }
        publishMap()
    }

    /** From [CarPlayHubMap]: what CarPlay can give the widgets. */
    fun onCarPlayMap(state: Int) {
        carPlayMap = state
        publishMap()
    }

    @Volatile private var aaMap = StreamProtocol.STATE_UNAVAILABLE
    @Volatile private var carPlayMap = StreamProtocol.STATE_UNAVAILABLE

    /** One map stream, two sources. Only one can own navigation, so the better state is its state. */
    @Synchronized
    private fun publishMap() {
        fanout.setCarPlayMap(carPlayMap > aaMap)
        setState(StreamProtocol.STREAM_MAP, maxOf(aaMap, carPlayMap))
    }
}
