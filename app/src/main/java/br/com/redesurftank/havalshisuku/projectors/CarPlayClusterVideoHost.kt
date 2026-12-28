package br.com.redesurftank.havalshisuku.projectors

import android.graphics.PixelFormat
import android.graphics.Rect
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.models.ServiceManagerEventType
import br.com.redesurftank.havalshisuku.navigation.CarPlayClusterStreamProtocol
import br.com.redesurftank.havalshisuku.streams.CarPlayHubMap
import java.io.DataInputStream
import java.io.OutputStream
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The CarPlay map on display 3: receives the cluster stream from the helper inside com.ts.carplay,
 * decodes it and draws it under the theme, above the native masks, like [AaClusterVideoHost] does for
 * Android Auto. Whether it is wanted is CarPlayClusterController's decision.
 *
 * The phone streams 1920x720, the panel's own size, so there is no crop or shift. The visible window and
 * the dark side fades (the map sits behind the theme's panels) are Android Auto's; the stream's safe area
 * (CarPlayClusterHelperManager) keeps the car and the labels between them.
 *
 * The map is a SurfaceView the size of that window, drawn by [ClusterMapRenderer] on its own thread:
 * map frames never redraw the projector window (see the renderer). It sits where the TextureView was,
 * above the native masks and under the theme, so the theme and the card's frost still draw over it.
 * A SurfaceView punches through the window: where it is transparent, the car's own cluster under the
 * masks would show. So the view exists only while frames are on screen, and the map appears and goes
 * at once instead of fading.
 */
object CarPlayClusterVideoHost {
    private const val TAG = "CarPlayClusterVideo"

    private val main = Handler(Looper.getMainLooper())
    private val started = AtomicBoolean(false)
    private val writer = Executors.newSingleThreadExecutor { task ->
        Thread(task, "CarPlayClusterCommands").apply { isDaemon = true }
    }

    // Main thread.
    private var parentRef: WeakReference<FrameLayout>? = null
    private var aboveRef: WeakReference<View>? = null
    private var view: SurfaceView? = null
    private var renderer: ClusterMapRenderer? = null
    private var rendererFailed = false
    private var clip = Rect()
    private var wanted = false
    private var nativeCardShown = false
    private var restartAllowedAtMs = 0L

    /** Frames are on screen. */
    @Volatile
    var live = false
        private set

    // Reader thread publishes, main thread reads.
    @Volatile private var config: CarPlayClusterStreamProtocol.Config? = null
    @Volatile private var decoder: CarPlayClusterDecoder? = null
    @Volatile private var client: LocalSocket? = null

    // ---- Helper link -------------------------------------------------------------------------

    /** The map while frames are on screen, for the card's frost (ClusterCardFrost). Main thread. */
    internal fun frostSource(): ClusterCardFrost.Source? {
        val r = renderer ?: return null
        if (!wanted || !live || view?.visibility != View.VISIBLE) return null
        frost.renderer = r
        return frost
    }

    private class FrostSource : ClusterCardFrost.Source {
        var renderer: ClusterMapRenderer? = null
        override val width = ClusterMapRenderer.PANEL_W
        override val height = ClusterMapRenderer.PANEL_H
        override fun copyInto(bitmap: android.graphics.Bitmap): Boolean = renderer?.snapshotInto(bitmap) == true
        override fun panelToSource(rect: android.graphics.RectF) = Unit // the stream is the panel, 1:1
        override fun drawFrost(rect: android.graphics.RectF?, radius: Float, slant: FloatArray?): Boolean {
            val r = renderer ?: return false
            r.setFrost(rect, radius, slant)
            return true
        }
    }
    private val frost = FrostSource()

    /** PerfSwitches "map": hide only the view. Main thread. */
    internal fun applyPerfSwitch() {
        val surfaceView = view ?: return
        if (!wanted) return
        if (!live) return
        val visible = if (br.com.redesurftank.havalshisuku.diagnostics.PerfSwitches.map()) View.VISIBLE else View.INVISIBLE
        if (surfaceView.visibility != visible) surfaceView.visibility = visible
    }

    /** Opens the socket the helper connects to. Safe to call more than once. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        Thread({ serve() }, "CarPlayClusterLink").apply { isDaemon = true }.start()
    }

    private fun serve() {
        while (true) {
            try {
                val server = LocalServerSocket(CarPlayClusterStreamProtocol.SOCKET_NAME)
                while (true) {
                    val socket = server.accept()
                    if (socket.peerCredentials?.uid != Process.SYSTEM_UID) {
                        Log.w(TAG, "link refused uid=${socket.peerCredentials?.uid}")
                        runCatching { socket.close() }
                        continue
                    }
                    read(socket)
                }
            } catch (failure: Exception) {
                Log.e(TAG, "link server failed", failure)
                try { Thread.sleep(5_000) } catch (_: InterruptedException) { return }
            }
        }
    }

    private fun read(socket: LocalSocket) {
        event("link", "open" to true)
        client = socket
        var frames = 0L
        try {
            val input = DataInputStream(socket.inputStream.buffered(256 * 1024))
            val head = ByteArray(CarPlayClusterStreamProtocol.HEADER_SIZE)
            var payload = ByteArray(256 * 1024)
            while (true) {
                input.readFully(head)
                val header = CarPlayClusterStreamProtocol.header(head) ?: break
                if (payload.size < header.length) payload = ByteArray(header.length + header.length / 2)
                input.readFully(payload, 0, header.length)
                when (header.type) {
                    CarPlayClusterStreamProtocol.TYPE_CONFIG -> {
                        val next = CarPlayClusterStreamProtocol.config(payload, header.length)
                        val current = config
                        val action = when {
                            next == null -> "invalid"
                            next.sameAs(current) -> "same"
                            next.keepsDecoderOf(current) -> "keep"
                            current == null -> "start"
                            else -> "restart"
                        }
                        // What changed in the phone's setup, so a restart can be told apart (car 12-20).
                        event("config", "width" to (next?.width ?: -1), "height" to (next?.height ?: -1),
                            "action" to action, "profile" to (next?.profile ?: -1),
                            "constraints" to (next?.constraints ?: -1), "level" to (next?.level ?: -1),
                            "sps" to (next?.sps?.size ?: -1), "pps" to (next?.pps?.size ?: -1),
                            "hash" to (next?.hash ?: "-"))
                        if (action != "keep") onConfig(next)
                    }
                    CarPlayClusterStreamProtocol.TYPE_FRAME -> if (header.length > 8) {
                        frames++
                        val at = CarPlayClusterStreamProtocol.int64(payload, 0)
                        CarPlayHubMap.feed(payload, 8, header.length - 8, at) // first: feed() rewrites payload
                        decoder?.feed(payload, 8, header.length - 8, at)
                    }
                    CarPlayClusterStreamProtocol.TYPE_STOP -> {
                        event("stream_stop", "frames" to frames)
                        onConfig(null)
                    }
                }
            }
        } catch (_: Exception) {
            // The host died or closed the stream.
        }
        client = null
        runCatching { socket.close() }
        event("link", "open" to false, "frames" to frames)
        onConfig(null)
    }

    private fun onConfig(next: CarPlayClusterStreamProtocol.Config?) {
        if (next != null && next.sameAs(config)) return
        config = next
        CarPlayHubMap.onConfig(next)
        main.post { syncDecoder(restart = true) }
    }

    fun requestKeyFrame() {
        writer.execute {
            runCatching {
                val out: OutputStream = client?.outputStream ?: return@runCatching
                out.write(CarPlayClusterStreamProtocol.COMMAND_KEY_FRAME)
                out.flush()
            }
        }
    }

    // ---- Decoder (main thread) ---------------------------------------------------------------

    private fun syncDecoder(restart: Boolean = false) {
        val current = decoder
        val target = if (wanted) ensureRenderer()?.inputSurface else renderer?.inputSurface
        val setup = config
        val shouldRun = wanted && target != null && setup != null
        if (current != null && (restart || !shouldRun)) {
            decoder = null
            current.stop() // its release runs syncDecoder again
            setLive(false)
            return
        }
        if (!shouldRun || current != null || releasing > 0) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now < restartAllowedAtMs) {
            main.postDelayed({ syncDecoder() }, restartAllowedAtMs - now)
            return
        }
        releasing++
        lateinit var next: CarPlayClusterDecoder
        next = CarPlayClusterDecoder(
            target!!, setup!!, { requestKeyFrame() },
            onFirstFrame = { main.post { if (decoder === next) setLive(true) } },
            onFailed = { failure ->
                event("decoder_failed", "error" to failure.toString().take(160))
                main.post {
                    if (decoder === next) decoder = null
                    setLive(false)
                }
                restartAllowedAtMs = android.os.SystemClock.elapsedRealtime() + 3_000L
            },
            onReleased = {
                main.post {
                    releasing--
                    syncDecoder()
                }
            }
        )
        decoder = next
        next.start()
        event("decoder_start", "width" to setup.width, "height" to setup.height)
    }

    /** Decoders created and not yet released: at most one, so the input is never shared. */
    private var releasing = 0

    /** The GL renderer, created once and kept: the decoder's input lives as long as it does. Main thread. */
    private fun ensureRenderer(): ClusterMapRenderer? {
        renderer?.let { return it }
        if (rendererFailed) return null
        val created = ClusterMapRenderer("CarPlayClusterGl") { error -> event("renderer_error", "error" to error.take(120)) }
        if (!created.start()) {
            rendererFailed = true
            created.release()
            event("renderer_failed")
            return null
        }
        renderer = created
        applyLook()
        return created
    }

    // ---- View (main thread) ------------------------------------------------------------------

    /** Hosts the map in [parent], directly above [above] (the native masks) when it is a child of it. */
    fun attachParent(parent: FrameLayout, above: View?) {
        if (parentRef?.get() !== parent) detachParent()
        parentRef = WeakReference(parent)
        aboveRef = above?.let { WeakReference(it) }
        if (wanted) show()
    }

    fun detachParent() {
        val parent = parentRef?.get()
        view?.let { parent?.removeView(it) } // destroys the surface; the renderer lets go of it first
        renderer?.let { ClusterMapUnderlay.setSource(it, false) }
        view = null

        parentRef = null
        aboveRef = null
    }

    /** Any thread. */
    fun setWanted(value: Boolean) {
        main.post {
            if (wanted == value) return@post
            wanted = value
            if (value) show() else hide()
        }
    }

    /** The visible window follows the car's native card, like Android Auto's map. Main thread. */
    fun setNativeCardShown(shown: Boolean) {
        nativeCardShown = shown
        applyWindow()
    }

    private fun show() {
        val parent = parentRef?.get() ?: return
        if (view == null) create(parent)
        syncDecoder()
        syncView()
    }

    private fun hide() {
        syncView()
        syncDecoder()
    }

    /** Visible only while wanted and frames are on screen: a transparent hole would show the car's cluster. */
    private fun syncView() {
        val surfaceView = view ?: return
        val show = wanted && live
        renderer?.fadeTo(if (show) 1f else 0f, 0)
        val visible = if (show) View.VISIBLE else View.GONE
        if (surfaceView.visibility != visible) surfaceView.visibility = visible
        if (!show) renderer?.let { ClusterMapUnderlay.setSource(it, false) }
        if (show) applyWindow()
    }

    private fun setLive(value: Boolean) {
        if (live == value) return
        live = value
        event("live", "live" to value)
        syncView()
        runCatching {
            ServiceManager.getInstance().dispatchServiceManagerEvent(ServiceManagerEventType.CARPLAY_CLUSTER_SURFACE, value)
        }
    }

    private fun applyWindow() {
        val surfaceView = view ?: return
        val bounds = AaClusterVideoHost.surfaceBounds()
        val next = Rect(bounds[0], bounds[1], bounds[2], bounds[3])
        if (next != clip) {
            clip = next
            surfaceView.layoutParams = FrameLayout.LayoutParams(next.width(), next.height()).apply {
                leftMargin = next.left
                topMargin = next.top
                gravity = Gravity.TOP or Gravity.START
            }
            Log.w(TAG, "map window=${bounds.joinToString(",")}")
        }
        if (wanted && live) renderer?.let { ClusterMapUnderlay.setSource(it, true) }
        applyLook()
    }

    private fun applyLook() {
        renderer?.setLook(leftFade = true, rightFade = true)
        val edge = if (nativeCardShown) AaClusterVideoHost.cardEdge() else -1
        // The theme's insets in the card's opening, so the car's own gauges don't show through it.
        MapInsetFade.apply(renderer, aboveRef?.get(), clip, edge)
        renderer?.setCard(edge)
    }

    /** The masks changed: the ones shown under the card's opening are copied again. Main thread. */
    fun masksChanged() {
        if (nativeCardShown && live && view != null) applyLook()
    }

    private fun create(parent: FrameLayout): SurfaceView {
        val created = SurfaceView(parent.context).apply {
            holder.setFormat(PixelFormat.TRANSLUCENT)
            holder.addCallback(SurfaceCallback())
        }
        view = created
        clip = Rect()
        val above = aboveRef?.get()?.let { parent.indexOfChild(it) } ?: -1
        created.visibility = View.GONE
        parent.addView(created, above + 1, FrameLayout.LayoutParams(1, 1))
        applyWindow()
        return created
    }

    private class SurfaceCallback : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) = Unit

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            ensureRenderer()?.setOutput(holder.surface, Rect(clip))
            syncDecoder()
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            renderer?.setOutput(null, Rect(clip))
        }
    }

    private fun event(kind: String, vararg values: Pair<String, Any>) {
        Log.w(TAG, "$kind ${values.joinToString(" ") { "${it.first}=${it.second}" }}")
        ClusterPersistentEventLogger.log("carplay_cluster_video", mapOf<String, Any>("kind" to kind) + values)
    }
}
