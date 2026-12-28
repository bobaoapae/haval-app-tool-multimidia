package br.com.redesurftank.havalshisuku.streams

import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
import br.com.redesurftank.havalshisuku.managers.MainScreenGate
import br.com.redesurftank.havalshisuku.managers.NavigationOwnership
import br.com.redesurftank.havalshisuku.managers.NavigationSource
import br.com.redesurftank.havalshisuku.navigation.CarPlayClusterStreamProtocol
import br.com.redesurftank.havalshisuku.navigation.CarPlayNavigationMonitor
import br.com.redesurftank.havalshisuku.projectors.CarPlayClusterDecoder
import br.com.redesurftank.havalshisuku.projectors.CarPlayClusterVideoHost
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * CarPlay's side of [StreamProtocol.STREAM_MAP]: the phone's cluster stream, decoded a second time
 * into [GlFanout] for the hub's widgets. Its own decoder on purpose: the map on display 3 keeps its
 * direct path, and nothing here can stall or restart it. It runs only while a widget asks for the
 * map, CarPlay is guiding (or only linked, with ImpulseStreams.mapWithoutRoute) and owns
 * navigation, the phone is sending the stream and the main screen is on ([CarPlayHubMapPolicy]).
 */
object CarPlayHubMap {
    private const val TAG = "ImpulseCarPlayMap"
    /** Guidance drops for a moment while re-routing; keep the map meanwhile (as on display 3). */
    private const val END_DEBOUNCE_MS = 5_000L
    private const val RETRY_MS = 3_000L
    private const val QUEUE = 8

    private class Packet(val data: ByteArray, val timestampNs: Long)

    private val main = Handler(Looper.getMainLooper())
    private val started = AtomicBoolean(false)
    private val queue = ArrayBlockingQueue<Packet>(QUEUE)

    @Volatile private var config: CarPlayClusterStreamProtocol.Config? = null
    @Volatile private var decoder: CarPlayClusterDecoder? = null
    /** A packet was lost: everything up to the next key frame is useless. */
    @Volatile private var lost = false

    // Main thread.
    private var running: CarPlayClusterStreamProtocol.Config? = null
    private var releasing = false
    private var live = false
    private var lastNavigatingMs = 0L
    private var retryAtMs = 0L
    private val again = Runnable { reconcile() }

    /** From CarPlayClusterController.start(). */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        CarPlayNavigationMonitor.addStateListener { main.post(again) }
        NavigationOwnership.addOwnerListener { main.post(again) }
        ImpulseStreams.addMapDemandListener { main.post(again) }
        // With nobody guiding, a linked Android Auto keeps the map: take it when that phone leaves.
        AndroidAutoClusterController.addSessionListener { main.post(again) }
        Thread({ drainQueue() }, "ImpulseCarPlayMap").apply { isDaemon = true }.start()
    }

    /** MainScreenGate: the car's main screen went off or on. Any thread. */
    fun onMainScreenChanged() {
        main.post(again)
    }

    /** Stream reader thread. Null = the phone stopped sending. */
    fun onConfig(next: CarPlayClusterStreamProtocol.Config?) {
        config = next
        main.post(again)
    }

    /**
     * Stream reader thread, before display 3's decoder rewrites [buffer] in place. Copies only
     * while a widget is showing the map, and never waits: a full queue drops to the next key frame.
     */
    fun feed(buffer: ByteArray, from: Int, size: Int, timestampNs: Long) {
        if (decoder == null) return
        if (!queue.offer(Packet(buffer.copyOfRange(from, from + size), timestampNs))) lost = true
    }

    private fun drainQueue() {
        while (true) {
            val packet = try { queue.take() } catch (_: InterruptedException) { return }
            val d = decoder ?: continue
            if (lost) {
                lost = false
                queue.clear()
                d.skipToKey()
                continue
            }
            d.feed(packet.data, 0, packet.data.size, packet.timestampNs)
        }
    }

    /** Main thread. */
    private fun reconcile() {
        main.removeCallbacks(again)
        val now = SystemClock.elapsedRealtime()
        if (CarPlayNavigationMonitor.navigationActive) lastNavigatingMs = now
        val grace = lastNavigatingMs + END_DEBOUNCE_MS - now
        val guiding = CarPlayNavigationMonitor.navigationActive || (lastNavigatingMs > 0 && grace > 0)
        if (guiding && !CarPlayNavigationMonitor.navigationActive) main.postDelayed(again, grace)
        val setup = config
        val inputs = CarPlayHubMapPolicy.Inputs(
            streamConfigured = setup != null,
            sessionActive = CarPlayNavigationMonitor.isSessionActive(),
            guiding = guiding,
            mapWithoutRoute = ImpulseStreams.mapWithoutRoute(),
            androidAutoLinked = AndroidAutoClusterController.isSessionActive(),
            mayShowMap = NavigationOwnership.mayShowMap(NavigationSource.CARPLAY),
            gpuReady = ImpulseStreams.fanout.ready,
            widgetAsks = ImpulseStreams.mapDemand(),
            mainScreenOff = MainScreenGate.isOff()
        )
        val available = CarPlayHubMapPolicy.available(inputs)
        val want = CarPlayHubMapPolicy.wanted(inputs)
        if (decoder != null && (!want || setup !== running)) stopDecoder()
        if (want && decoder == null && !releasing) {
            if (now < retryAtMs) main.postDelayed(again, retryAtMs - now) else startDecoder(setup!!)
        }
        ImpulseStreams.onCarPlayMap(when {
            !available -> StreamProtocol.STATE_UNAVAILABLE
            live -> StreamProtocol.STATE_LIVE
            else -> StreamProtocol.STATE_AVAILABLE
        })
    }

    private fun startDecoder(setup: CarPlayClusterStreamProtocol.Config) {
        val texture = ImpulseStreams.fanout.createCarPlayInput(setup.width, setup.height)
        if (texture == null) {
            retry()
            return
        }
        val surface = Surface(texture)
        queue.clear()
        lost = false
        running = setup
        releasing = true
        lateinit var next: CarPlayClusterDecoder
        next = CarPlayClusterDecoder(
            surface, setup, { CarPlayClusterVideoHost.requestKeyFrame() },
            onFirstFrame = { main.post { if (decoder === next) setLive(true) } },
            onFailed = { failure ->
                Log.w(TAG, "decoder failed: $failure")
                main.post { if (decoder === next) stopDecoder() }
            },
            onReleased = { main.post { released(texture, surface) } }
        )
        decoder = next
        next.start()
        Log.w(TAG, "decoding ${setup.width}x${setup.height} for widgets")
    }

    private fun stopDecoder() {
        decoder?.stop()
        decoder = null
        running = null
        setLive(false)
    }

    private fun released(texture: SurfaceTexture, surface: Surface) {
        releasing = false
        ImpulseStreams.fanout.releaseCarPlayInput(texture, surface)
        // Gone without being asked to: it failed. Do not spin.
        if (decoder != null) stopDecoder()
        retryAtMs = SystemClock.elapsedRealtime() + RETRY_MS
        reconcile()
    }

    private fun retry() {
        retryAtMs = SystemClock.elapsedRealtime() + RETRY_MS
        main.postDelayed(again, RETRY_MS)
    }

    private fun setLive(value: Boolean) {
        if (live == value) return
        live = value
        main.post(again)
    }
}
