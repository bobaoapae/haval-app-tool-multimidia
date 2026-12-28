package br.com.redesurftank.havalshisuku.projectors

import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.streams.CameraGuideLines
import br.com.redesurftank.havalshisuku.streams.ImpulseStreams
import br.com.redesurftank.havalshisuku.streams.StreamProtocol
import java.lang.ref.WeakReference
import kotlin.math.abs

/**
 * The car camera on display 3, asked for by the theme (`window.Android.setClusterCamera`,
 * bridge 1.0.4).
 *
 * A SurfaceView just below the theme WebView, as a media overlay: above the AA/CarPlay map
 * SurfaceViews and the native masks, under everything the theme draws (fades, menus, text).
 * [ImpulseStreams.fanout] draws the frames into it, so camera frames never redraw the projector
 * window. The camera only runs while the view is wanted.
 *
 * The theme decides where and when. The projector can only take away: the whole view (projector
 * hidden, main screen off, a warning over a side picture), or, for the full-screen picture (a
 * rectangle centred on the cluster), what lies under the car's card or a warning - faded out there
 * like the map, without moving or resizing the picture. All state is main-thread; public calls may
 * come from any thread.
 */
object ClusterCameraHost {
    private const val TAG = "ClusterCamera"
    private const val USER = "cluster"
    private const val PANEL_WIDTH = 1920
    private const val PANEL_HEIGHT = 720
    private const val MIN_SIZE = 64
    private const val RETRY_MS = 3000L
    private const val SIDE_FADE_LEFT = 0.45f
    private const val SIDE_FADE_TOP_BOTTOM = 48
    /** The masks settle (layout, mask composite) a frame or two after they change. */
    private const val INSETS_REFRESH_MS = 150L

    const val STATE_OFF = "off"
    const val STATE_STARTING = "starting"
    const val STATE_LIVE = "live"
    const val STATE_UNAVAILABLE = "unavailable"

    private data class Request(val variant: String, val rect: Rect)

    private val main = Handler(Looper.getMainLooper())
    private var parentRef: WeakReference<FrameLayout>? = null
    private var belowRef: WeakReference<View>? = null
    private var masksRef: WeakReference<View>? = null
    private var listener: ((String) -> Unit)? = null
    private var view: SurfaceView? = null
    private var request: Request? = null
    private var warningShown = false
    private var nativeCardShown = false
    private var projectorVisible = true
    /** Where the view is now, and whether its right side fades out for the car's card. */
    private var shownRect: Rect? = null
    private var edgeFaded = false
    private var running = false
    private var reportedState = STATE_OFF
    /** The stream was live and stopped: the view would keep its last frame, over the map too. */
    private var pictureLost = false
    private var handle = 0
    private var nextHandle = -1

    private val streamListener: (String, Int) -> Unit = { stream, _ ->
        if (stream == StreamProtocol.STREAM_CAMERA) report()
    }

    /**
     * The insets are copied when the picture is placed. A camera asked for while the theme is
     * still loading (a warning already up at boot) copies none, since the masks only appear with
     * the theme, and the car's own gauges then show through the card-edge fade. [masksChanged]
     * copies them again.
     */
    private val refreshInsets = Runnable {
        val rect = shownRect ?: return@Runnable
        if (!running || handle == 0 || view?.visibility != View.VISIBLE) return@Runnable
        if (!isFullScreen(rect) || edgeFaded) applyEdge()
    }

    /** CameraSource gives up when Shizuku is not up yet (boot); ask again while still wanted. */
    private val retry = object : Runnable {
        override fun run() {
            if (!running) return
            if (ImpulseStreams.state(StreamProtocol.STREAM_CAMERA) == StreamProtocol.STATE_UNAVAILABLE) {
                ImpulseStreams.useCamera(USER)
                report()
            }
            main.postDelayed(this, RETRY_MS)
        }
    }

    /**
     * Hosts the camera in [parent] directly below [below] (the theme WebView). [masks] are the
     * native masks, drawn under the card-edge fade. Main thread.
     */
    fun attachParent(parent: FrameLayout, below: View?, masks: View?, onState: (String) -> Unit) {
        if (parentRef?.get() !== parent) detachParent()
        parentRef = WeakReference(parent)
        belowRef = below?.let { WeakReference(it) }
        masksRef = masks?.let { WeakReference(it) }
        listener = onState
        ImpulseStreams.addStateListener(streamListener)
        apply()
    }

    /** The native masks changed (theme live, mask composite landed): copy the insets again. Any thread. */
    fun masksChanged() = onMain {
        if (!running) return@onMain
        main.removeCallbacks(refreshInsets)
        main.postDelayed(refreshInsets, INSETS_REFRESH_MS)
    }

    fun detachParent() {
        main.removeCallbacks(refreshInsets)
        listener = null
        request = null
        warningShown = false
        nativeCardShown = false
        projectorVisible = true
        apply()
        ImpulseStreams.removeStateListener(streamListener)
        view?.let { parentRef?.get()?.removeView(it) }
        view = null
        parentRef = null
        belowRef = null
        masksRef = null
        reportedState = STATE_OFF
    }

    /**
     * The theme's request. [variant] is `birdseye` (360), `camera` (the view the AVM has
     * selected) or `full` (both side by side); the rect is in the 1920x720 cluster and is filled
     * by a centred crop.
     */
    fun request(visible: Boolean, variant: String, x: Int, y: Int, width: Int, height: Int) = onMain {
        val next = if (visible) sanitize(variant, x, y, width, height) else null
        if (next != request) {
            request = next
            apply()
        }
    }

    /** A page (re)load: the new page asks again if it wants the camera. */
    fun clearRequest() = onMain {
        request = null
        reportedState = STATE_OFF
        apply()
    }

    /** [nativeCard]: the car's card or a warning holds the right side. [warning]: a warning does. */
    fun setCarArea(nativeCard: Boolean, warning: Boolean) = onMain {
        if (nativeCardShown != nativeCard || warningShown != warning) {
            nativeCardShown = nativeCard
            warningShown = warning
            apply()
        }
    }

    fun setProjectorVisible(visible: Boolean) = onMain {
        if (projectorVisible != visible) {
            projectorVisible = visible
            apply()
        }
    }

    private fun sanitize(variant: String, x: Int, y: Int, width: Int, height: Int): Request? {
        val v = when (variant) {
            StreamProtocol.VARIANT_BIRDSEYE, StreamProtocol.VARIANT_CAMERA,
            StreamProtocol.VARIANT_FULL -> variant
            else -> return null
        }
        val left = x.coerceIn(0, PANEL_WIDTH - MIN_SIZE)
        val top = y.coerceIn(0, PANEL_HEIGHT - MIN_SIZE)
        val w = width.coerceIn(MIN_SIZE, PANEL_WIDTH - left)
        val h = height.coerceIn(MIN_SIZE, PANEL_HEIGHT - top)
        return Request(v, Rect(left, top, left + w, top + h))
    }

    private fun apply() {
        val parent = parentRef?.get()
        // A side picture would sit on the warning; the full-screen one only gives up its right part.
        val wanted = request?.takeIf {
            parent != null && projectorVisible && (!warningShown || isFullScreen(it.rect))
        }
        // `birdseye` is the 360° view and `full` holds it too: the guide lines stay there.
        CameraGuideLines.onClusterSurroundView(
            wanted != null && wanted.variant != StreamProtocol.VARIANT_CAMERA
        )
        if (wanted == null || parent == null) {
            view?.visibility = View.GONE
            if (running) {
                running = false
                main.removeCallbacks(retry)
                ImpulseStreams.releaseCamera(USER)
                event("off", "warning" to warningShown, "projectorVisible" to projectorVisible)
            }
            report()
            return
        }
        val surfaceView = view ?: create(parent)
        val rect = wanted.rect
        val faded = nativeCardShown && isFullScreen(rect) && rect.right > AaClusterVideoHost.NATIVE_CARD_LEFT
        if (faded != edgeFaded) event("card_edge", "faded" to faded, "rect" to rect.toShortString())
        shownRect = rect
        edgeFaded = faded
        val params = surfaceView.layoutParams as FrameLayout.LayoutParams
        if (params.width != rect.width() || params.height != rect.height() ||
            params.leftMargin != rect.left || params.topMargin != rect.top
        ) {
            params.width = rect.width()
            params.height = rect.height()
            params.leftMargin = rect.left
            params.topMargin = rect.top
            surfaceView.layoutParams = params
        }
        if (handle != 0) {
            ImpulseStreams.fanout.setVariant(handle, wanted.variant)
            applyEdge()
        }
        if (!running) {
            running = true
            ImpulseStreams.useCamera(USER)
            main.postDelayed(retry, RETRY_MS)
            event("on", "variant" to wanted.variant, "rect" to rect.toShortString())
        }
        report()
    }

    private fun isFullScreen(rect: Rect) = abs(rect.left - (PANEL_WIDTH - rect.right)) <= 2

    /**
     * A side picture has no hard edge: it comes in from its left over [SIDE_FADE_LEFT] of its width
     * and softens at the top and bottom, so the wallpaper (or the map) shows through. The
     * full-screen one gets the fade and insets of the map beside the car's card: out over
     * [AaClusterVideoHost.CARD_EDGE_FADE_WIDTH] px from [AaClusterVideoHost.NATIVE_CARD_LEFT], and
     * nothing but the insets beyond.
     */
    private fun applyEdge() {
        val rect = shownRect ?: return
        val masks = masksRef?.get()
        val line = AaClusterVideoHost.NATIVE_CARD_LEFT
        when {
            !isFullScreen(rect) -> ImpulseStreams.fanout.setFade(
                handle,
                softLeft = (rect.width() * SIDE_FADE_LEFT).toInt(),
                softTopBottom = SIDE_FADE_TOP_BOTTOM,
                insets = MapInsetFade.capture(masks, rect)
            )
            edgeFaded -> {
                val band = Rect(line, rect.top, rect.right, rect.bottom)
                val insets = MapInsetFade.capture(masks, band)
                logInsets(masks, band, insets)
                ImpulseStreams.fanout.setFade(
                    handle,
                    start = line - rect.left,
                    width = AaClusterVideoHost.CARD_EDGE_FADE_WIDTH,
                    insets = insets
                )
            }
            else -> ImpulseStreams.fanout.setFade(handle)
        }
    }

    /** What the card-edge insets hold: how much of the bottom strip (range gauge) and the rest is opaque. */
    private fun logInsets(masks: View?, band: Rect, insets: android.graphics.Bitmap?) {
        var bottom = -1
        var rest = -1
        if (insets != null) {
            val stripTop = (653 - band.top).coerceIn(0, insets.height - 1)
            var bottomHit = 0
            var bottomAll = 0
            var restHit = 0
            var restAll = 0
            for (y in 0 until insets.height step 6) for (x in 0 until insets.width step 6) {
                val opaque = android.graphics.Color.alpha(insets.getPixel(x, y)) >= 250
                if (y >= stripTop) { bottomAll++; if (opaque) bottomHit++ } else { restAll++; if (opaque) restHit++ }
            }
            bottom = if (bottomAll == 0) -1 else bottomHit * 100 / bottomAll
            rest = if (restAll == 0) -1 else restHit * 100 / restAll
        }
        event(
            "insets", "masks" to (masks != null), "shown" to (masks?.isShown == true),
            "size" to (insets?.let { "${it.width}x${it.height}" } ?: "none"),
            "bottomOpaquePct" to bottom, "restOpaquePct" to rest
        )
    }

    private fun create(parent: FrameLayout): SurfaceView {
        val created = SurfaceView(parent.context).apply {
            setZOrderMediaOverlay(true)
            // Translucent for the soft edges and the card-edge fade.
            holder.setFormat(PixelFormat.TRANSLUCENT)
            visibility = View.GONE
        }
        created.holder.addCallback(SurfaceCallback(created))
        val below = belowRef?.get()?.let { parent.indexOfChild(it) } ?: -1
        val params = FrameLayout.LayoutParams(1, 1).apply { gravity = Gravity.TOP or Gravity.START }
        if (below >= 0) parent.addView(created, below, params) else parent.addView(created, params)
        view = created
        return created
    }

    private class SurfaceCallback(private val owner: SurfaceView) : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) = Unit

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            val variant = request?.variant ?: return
            if (owner !== view || handle != 0) return
            handle = nextHandle--
            ImpulseStreams.fanout.addOutput(
                handle, StreamProtocol.STREAM_CAMERA, holder.surface, variant, 0, ownsSurface = false
            )
            applyEdge()
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            if (handle == 0) return
            // Wait for the GL thread: the surface dies when this returns.
            ImpulseStreams.fanout.removeOutputAndWait(handle)
            handle = 0
        }
    }

    private fun report() {
        val state = when {
            !running -> STATE_OFF
            else -> when (ImpulseStreams.state(StreamProtocol.STREAM_CAMERA)) {
                StreamProtocol.STATE_LIVE -> STATE_LIVE
                StreamProtocol.STATE_AVAILABLE -> STATE_STARTING
                else -> STATE_UNAVAILABLE
            }
        }
        pictureLost = when (state) {
            STATE_LIVE, STATE_OFF -> false
            else -> pictureLost || reportedState == STATE_LIVE
        }
        // The fanout draws the newest frame as soon as the view has a surface again.
        if (running) view?.visibility = if (pictureLost) View.GONE else View.VISIBLE
        if (state == reportedState) return
        reportedState = state
        listener?.invoke(state)
    }

    private fun event(kind: String, vararg values: Pair<String, Any>) {
        Log.w(TAG, "$kind ${values.joinToString(" ") { "${it.first}=${it.second}" }}")
        ClusterPersistentEventLogger.log("cluster_camera", mapOf<String, Any>("kind" to kind) + values)
    }

    private fun onMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) action() else main.post { action() }
    }
}
