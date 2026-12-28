package br.com.redesurftank.havalshisuku.projectors

import android.content.Context
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.api.AaClusterProtocol
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
import br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
import br.com.redesurftank.havalshisuku.streams.ImpulseStreams
import br.com.redesurftank.havalshisuku.managers.ClusterSurfaceOutput
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import java.lang.ref.WeakReference

/**
 * D3 video under the existing masks/WebView, with retained consumer ownership.
 *
 * In tee mode the map is a SurfaceView the size of the map window, drawn by a [ClusterMapRenderer] that the
 * GPU tee feeds: map frames never redraw the projector window (a TextureView cost ~5 % of a core in
 * RenderThread, measured with CarPlay's map 2026-12-02), and the card's frost is drawn in the same pass. The
 * edge fades and the card-edge fade are in its shader. A SurfaceView punches through the window, so it shows
 * only while frames are live and appears and goes at once. Without the tee, or if GL fails, the TextureView
 * path below is used as before.
 */
object AaClusterVideoHost {
    private const val TAG = "AaClusterVideo"
    val DEFAULT_MAP_BOUNDS = intArrayOf(0, 62, 1920, 658)
    internal const val PANEL_WIDTH = 1920
    private const val PANEL_HEIGHT = 720
    /** Same 70% line apps on D3 clear while the native card or a warning is up. */
    internal const val NATIVE_CARD_LEFT = (PANEL_WIDTH * 0.7f).toInt()

    @Volatile private var nativeCardShown = false
    private var sideFrost = false
    private var routeFrost = false
    private var softSides = false

    fun setSideFrost(enabled: Boolean, route: Boolean = false) {
        if (enabled == sideFrost && route == routeFrost) return
        routeFrost = route
        sideFrost = enabled
        renderer?.setSideFrost(enabled, route)
    }

    /** The active theme's `<mapSides>soft</mapSides>`: see [ClusterMapRenderer.setSoftSides]. Off: the black fades. */
    fun setSoftSides(enabled: Boolean) {
        if (enabled == softSides) return
        softSides = enabled
        renderer?.setSoftSides(enabled)
    }

    /** Edge fades over the map (under the theme): hide Google's guidance card and logo. */
    internal const val RIGHT_FADE_LEFT = 1400
    /** Left of Google Maps' own turn card in the CLUSTER stream (x 1745 on the car); display 3 fades to black there. */
    private const val PHONE_CARD_LEFT = 1735
    /**
     * Google offsets its map focus left of its right-edge card: the vehicle sits at
     * x≈785 of the 1920 band, not 960. Shift the stream right so the vehicle is
     * centred; the card moves mostly past the panel edge and the uncovered left
     * strip falls under the opaque part of the left fade.
     */
    internal const val VEHICLE_CENTER_SHIFT = 175
    internal const val LEFT_FADE_WIDTH = 520
    private var rightFade: View? = null
    private var leftFade: View? = null

    /**
     * While the native card is up the map stops at the 70% line. Instead of a hard edge there,
     * the last [CARD_EDGE_FADE_WIDTH] px fade the map to fully transparent, so it dissolves into
     * the car's card. Purely visual: the stream, its clip and the D3 mask hole are unchanged.
     */
    internal const val CARD_EDGE_FADE_WIDTH = 154
    private var mapLayer: MapLayer? = null

    // Tee mode's SurfaceView path (main thread).
    private var surfaceView: SurfaceView? = null
    private var renderer: ClusterMapRenderer? = null
    private var rendererFailed = false
    private var surfaceMode: Boolean? = null
    private var surfaceClip = Rect()
    private var frostSource: ClusterMapRenderer.FrostSource? = null
    /** Renderer frames when the map last became visible; see [surfaceCheck]. */
    private var framesAtShow = 0L
    private var surfaceOn = false

    /**
     * Shown and live, the tee has fresh frames, but none reached the renderer: drop to the TextureView
     * path for this process, so the map still shows, and leave the reason in cluster-diagnostics
     * (2026-12-03: D3 stayed black on one boot while the hub widget had the map; logcat had rolled).
     */
    private val surfaceCheck = Runnable {
        val r = renderer ?: return@Runnable
        val view = surfaceView ?: return@Runnable
        if (!shown || !live) return@Runnable
        val got = r.frames - framesAtShow
        val teeAgeMs = SystemClock.elapsedRealtime() - lastFrameAtMs
        mapEvent("check", "rendererFrames" to got, "teeAgeMs" to teeAgeMs,
            "visible" to (view.visibility == View.VISIBLE), "window" to surfaceClip.toShortString())
        if (got == 0L && teeAgeMs < SURFACE_CHECK_MS) fallbackToTexture("no_renderer_frames")
    }
    private const val SURFACE_CHECK_MS = 3000L

    private fun mapEvent(kind: String, vararg values: Pair<String, Any>) {
        Log.w(TAG, "CLUSTER map $kind ${values.joinToString(" ") { "${it.first}=${it.second}" }}")
        ClusterPersistentEventLogger.log("aa_cluster_map", mapOf<String, Any>("kind" to kind) + values)
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    /** Map fade in once frames flow, and out before it hides; matches the D3 mask crossfade. */
    private const val MAP_FADE_MS = 300L
    /** True once the remote side renders frames; until then the shown map stays transparent. */
    private var live = false
    /** elapsedRealtime of the last stream frame the map view drew; feeds the stall watchdog. */
    @Volatile
    private var lastFrameAtMs = 0L

    fun lastFrameAtMs(): Long = lastFrameAtMs

    /** GPU tee (ImpulseStreams): a decoded frame reached the tee. Called on its GL thread. */
    internal fun markFrame() {
        lastFrameAtMs = SystemClock.elapsedRealtime()
    }

    /**
     * Tee mode: AA's decoder writes into ImpulseStreams' GL texture, and this view is one of the
     * tee's outputs (the hub's map widgets are the others). Decided once per process.
     */
    fun isTeeMode(): Boolean = ImpulseStreams.teeEnabled()

    /**
     * Tee mode: make sure the decoder's output (the tee input) exists and the controller has it.
     * It does not depend on the D3 view, so a hub widget can have the map while D3 hides it.
     * Main thread.
     */
    fun ensureTeeOutput() {
        if (!isTeeMode()) return
        val tee = ImpulseStreams.mapInput() ?: return
        if (output === tee) return
        output = tee
        generation++
        AndroidAutoClusterController.onSurfaceAvailable(tee, generation)
    }

    /** Re-reads [mapBounds] (theme bounds changed). Any thread. */
    fun refreshWindow() {
        mainHandler.post {
            textureView?.let { applyStreamTransform(it) }
            applySurfaceWindow()
        }
    }

    /** Pulls the map's right edge in while the car's native card is shown. Any thread. */
    fun setNativeCardShown(shown: Boolean) {
        if (nativeCardShown == shown) return
        nativeCardShown = shown
        if (Looper.myLooper() == Looper.getMainLooper()) {
            textureView?.let { applyStreamTransform(it) }
            syncFades()
            applySurfaceWindow()
        } else {
            mainHandler.post {
                textureView?.let { applyStreamTransform(it) }
                syncFades()
                applySurfaceWindow()
            }
        }
    }

    /**
     * Visible map window on D3 (the native-mask hole) as (left, top, right, bottom).
     * The user's override wins. Otherwise the map spans the full panel width (Google's
     * guidance card shows at its right edge, x≈1570–1910), or stops at the
     * native-card line while that card is up, which also hides Google's card. Top and
     * bottom follow the theme's default cluster app rect — the rect a regular app sent
     * to D1/D3 gets — else [DEFAULT_MAP_BOUNDS].
     */
    fun mapBounds(): IntArray = boundsFor(nativeCardShown)

    /**
     * The map's SurfaceView: the window without the card. It keeps this size while the card is up; the
     * renderer makes the room ([ClusterMapRenderer.setCard]), so nothing is reallocated for a warning.
     */
    internal fun surfaceBounds(): IntArray = boundsFor(card = false)

    /** Where the map has faded out for the car's card: the right edge of the window it used to shrink to. */
    internal fun cardEdge(): Int = boundsFor(card = true)[2]

    private fun boundsFor(card: Boolean): IntArray {
        val custom = App.getDeviceProtectedContext()
            .getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
            .getString(SharedPreferencesKeys.AA_CLUSTER_MAP_CUSTOM_BOUNDS.key, null)
        parseBounds(custom)?.let { return it }
        val theme = try { DisplayAppLauncher.themeClusterAppBounds() } catch (e: RuntimeException) { null }
        val (top, bottom) = if (theme != null && theme[2] > 0 && theme[3] > 0) {
            theme[1] to theme[1] + theme[3]
        } else {
            DEFAULT_MAP_BOUNDS[1] to DEFAULT_MAP_BOUNDS[3]
        }
        // With the native card up the map runs past the 70% line and fades out over the
        // card's left edge ([CARD_EDGE_FADE_WIDTH] px from the line).
        val right = if (card) NATIVE_CARD_LEFT + CARD_EDGE_FADE_WIDTH else PANEL_WIDTH
        return intArrayOf(0, top, right, bottom)
    }

    internal fun parseBounds(value: String?): IntArray? {
        val parts = value?.split(',')?.map { it.trim().toIntOrNull() } ?: return null
        if (parts.size != 4 || parts.any { it == null }) return null
        val (l, t, r, b) = parts.map { it!! }
        return if (l >= 0 && t >= 0 && r - l >= 100 && b - t >= 100) intArrayOf(l, t, r, b) else null
    }
    private var parentRef: WeakReference<FrameLayout>? = null
    private var aboveRef: WeakReference<View>? = null
    private var textureView: TextureView? = null
    private var output: ClusterSurfaceOutput? = null
    private var shown = false
    private var generation = 0L
    private var width = 0
    private var height = 0

    /**
     * Hosts the map in [parent], stacked directly above [above] (the native masks) when it
     * is a child of [parent], else at the bottom.
     */
    fun attachParent(parent: FrameLayout, above: View? = null) {
        if (parentRef?.get() !== parent) detachParent()
        parentRef = WeakReference(parent)
        aboveRef = above?.let { WeakReference(it) }
        ClusterSurfaceOutput.setCapacityListener { adoptPendingConsumer() }
        ensureView(parent.context, parent)
        AndroidAutoClusterController.onHostAvailable()
    }

    fun detachParent() {
        setSideFrost(false)
        setSoftSides(false)
        AndroidAutoClusterController.onSurfaceDestroyed()
        val parent = parentRef?.get()
        // Keep the per-view listener/owner alive. Its destruction callback must
        // return false even when this global current-view pointer has moved on.
        textureView = null
        output = null
        parentRef = null
        aboveRef = null
        shown = false
        live = false
        generation++
        mapLayer?.let { parent?.removeView(it) }
        mapLayer = null
        rightFade = null
        leftFade = null
        // Destroys the surface; the renderer lets go of it first. The renderer and its tee input stay.
        surfaceView?.let { parent?.removeView(it) }
        renderer?.let { ClusterMapUnderlay.setSource(it, false) }
        surfaceView = null
        surfaceClip = Rect()
        surfaceOn = false
        mainHandler.removeCallbacks(surfaceCheck)
    }

    fun show(context: Context): Boolean {
        val parent = parentRef?.get() ?: return false
        ensureView(context, parent)
        if (surfaceView != null) {
            shown = true
            syncSurface()
            adoptPendingConsumer()
            return true
        }
        val view = textureView ?: return false
        applyStreamTransform(view)
        val wasShown = shown
        layerViews().forEach { it.animate().cancel() }
        if (!wasShown) setLayerAlpha(if (live) 1f else 0f)
        view.visibility = View.VISIBLE
        shown = true
        syncFades()
        adoptPendingConsumer()
        return true
    }

    /**
     * Shown before the first frame, the map view is an empty transparent layer while its edge
     * fades are opaque black, which flashed dark bands before the map arrived. It now stays
     * transparent until the stream is live, then fades in. Any thread.
     */
    fun setLive(isLive: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { setLive(isLive) }
            return
        }
        if (live == isLive) return
        live = isLive
        if (surfaceView != null) {
            syncSurface()
            return
        }
        if (isLive && shown) {
            layerViews().forEach { it.animate().alpha(1f).setDuration(MAP_FADE_MS).withLayer().start() }
        }
    }

    fun hide() {
        val wasShown = shown
        shown = false
        live = false
        if (surfaceView != null) {
            syncSurface()
            return
        }
        val view = textureView
        if (!wasShown || view == null || view.visibility != View.VISIBLE) {
            view?.visibility = View.GONE
            syncFades()
            return
        }
        // Fade the last frame out, then drop the views; show() cancels this if it comes back.
        layerViews().forEach { layer ->
            layer.animate().alpha(0f).setDuration(MAP_FADE_MS).withLayer().withEndAction {
                if (!shown) {
                    layer.visibility = View.GONE
                    layer.alpha = 1f
                }
            }.start()
        }
    }

    private fun layerViews(): List<View> = listOfNotNull(textureView, leftFade, rightFade)

    private fun setLayerAlpha(alpha: Float) {
        layerViews().forEach { it.alpha = alpha }
    }
    fun isShown(): Boolean = shown

    /** The map while frames are on screen, for the card's frost (ClusterCardFrost). Main thread. */
    internal fun frostSource(): ClusterCardFrost.Source? {
        surfaceView?.let { view ->
            if (!shown || !live || view.visibility != View.VISIBLE) return null
            return frostSource
        }
        return textureView?.takeIf { shown && live }?.let { ClusterCardFrost.TextureSource(it) }
    }

    /** PerfSwitches "map": hide only the SurfaceView. Main thread. */
    internal fun applyPerfSwitch() {
        val view = surfaceView ?: return
        if (!shown || !live) return
        val visible = if (br.com.redesurftank.havalshisuku.diagnostics.PerfSwitches.map()) View.VISIBLE else View.INVISIBLE
        if (view.visibility != visible) view.visibility = visible
    }

    // ---- Tee mode's SurfaceView ------------------------------------------------------------------

    /** Decided at the first view: tee mode with a working GL renderer. Main thread. */
    private fun useSurface(): Boolean {
        surfaceMode?.let { return it }
        val on = isTeeMode() && ensureRenderer() != null
        surfaceMode = on
        mapEvent("view", "view" to if (on) "surface" else "texture", "tee" to isTeeMode())
        return on
    }

    /** Created once and kept; the tee draws into its input from then on. Main thread. */
    private fun ensureRenderer(): ClusterMapRenderer? {
        renderer?.let { return it }
        if (rendererFailed) return null
        val created = ClusterMapRenderer("AaClusterGl", supportsSideFrost = true, chromeLeft = PHONE_CARD_LEFT) { error -> mapEvent("renderer_error", "error" to error.take(120)) }
        val input = if (created.start()) created.inputTexture else null
        if (input == null) {
            rendererFailed = true
            created.release()
            mapEvent("renderer_failed")
            return null
        }
        created.setSource(streamRect())
        created.setSideFrost(sideFrost, routeFrost)
        created.setSoftSides(softSides)
        renderer = created
        frostSource = ClusterMapRenderer.FrostSource(created)
        ImpulseStreams.fanout.addLocalMapOutput(input)
        return created
    }

    /** Where the whole stream frame lands on the panel: the TextureView transform's crop and shift. */
    private fun streamRect(): RectF {
        val sw = AaClusterProtocol.STREAM_WIDTH.toFloat()
        val sh = AaClusterProtocol.STREAM_HEIGHT.toFloat()
        val crop = maxOf(PANEL_WIDTH / sw, PANEL_HEIGHT / sh)
        val w = sw * crop
        val h = sh * crop
        val left = (PANEL_WIDTH - w) / 2f + VEHICLE_CENTER_SHIFT
        val top = (PANEL_HEIGHT - h) / 2f
        return RectF(left, top, left + w, top + h)
    }

    private fun createSurface(parent: FrameLayout) {
        val created = SurfaceView(parent.context).apply {
            holder.setFormat(PixelFormat.TRANSLUCENT)
            holder.addCallback(SurfaceCallback(this))
            visibility = View.GONE
        }
        surfaceView = created
        surfaceClip = Rect()
        val above = aboveRef?.get()?.let { parent.indexOfChild(it) } ?: -1
        parent.addView(created, above + 1, FrameLayout.LayoutParams(1, 1))
        applySurfaceWindow()
    }

    /** Visible only while shown and live: a transparent hole would show the car's own cluster. */
    private fun syncSurface() {
        val view = surfaceView ?: return
        val on = shown && live
        renderer?.fadeTo(if (on) 1f else 0f, 0)
        val visible = if (on) View.VISIBLE else View.GONE
        if (view.visibility != visible) view.visibility = visible
        if (!on) renderer?.let { ClusterMapUnderlay.setSource(it, false) }
        if (on) applySurfaceWindow()
        if (on == surfaceOn) return
        surfaceOn = on
        mainHandler.removeCallbacks(surfaceCheck)
        val r = renderer
        mapEvent("surface", "on" to on, "shown" to shown, "live" to live, "rendererFrames" to (r?.frames ?: -1L))
        if (on && r != null) {
            // Idempotent; puts the renderer back on the tee if the GL thread dropped it.
            r.inputTexture?.let { ImpulseStreams.fanout.addLocalMapOutput(it) }
            framesAtShow = r.frames
            mainHandler.postDelayed(surfaceCheck, SURFACE_CHECK_MS)
        }
    }

    /** The TextureView path for the rest of this process. Main thread. */
    private fun fallbackToTexture(reason: String) {
        mapEvent("fallback", "reason" to reason)
        mainHandler.removeCallbacks(surfaceCheck)
        surfaceMode = false
        surfaceOn = false
        val parent = parentRef?.get()
        surfaceView?.let { parent?.removeView(it) }
        renderer?.let { ClusterMapUnderlay.setSource(it, false) }
        surfaceView = null
        surfaceClip = Rect()
        renderer?.inputTexture?.let { ImpulseStreams.fanout.removeLocalMapOutput(it) {} }
        if (parent == null) return
        ensureView(parent.context, parent)
        if (shown) {
            shown = false
            show(parent.context)
        }
    }

    /** The masks changed: the ones shown under the card's opening are copied again. Main thread. */
    fun masksChanged() {
        if (nativeCardShown && shown && surfaceView != null) applyCard()
    }

    private fun applyCard() {
        val edge = if (nativeCardShown) cardEdge() else -1
        // The theme's insets in the opening, so the car's own gauges don't show through it.
        MapInsetFade.apply(renderer, aboveRef?.get(), surfaceClip, edge)
        renderer?.setCard(edge)
    }

    /** The view is the map window ([surfaceBounds]); the shader does the fades. Main thread. */
    private fun applySurfaceWindow() {
        val view = surfaceView ?: return
        val bounds = surfaceBounds()
        val next = Rect(bounds[0], bounds[1], bounds[2], bounds[3])
        if (next != surfaceClip) {
            surfaceClip = next
            view.layoutParams = FrameLayout.LayoutParams(next.width(), next.height()).apply {
                leftMargin = next.left
                topMargin = next.top
                gravity = Gravity.TOP or Gravity.START
            }
            Log.w(TAG, "CLUSTER map window=${bounds.joinToString(",")}")
        }
        if (shown && live) renderer?.let { ClusterMapUnderlay.setSource(it, true) }
        renderer?.setLook(leftFade = true, rightFade = true)
        applyCard()
    }

    private class SurfaceCallback(private val owner: SurfaceView) : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) = Unit

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            if (owner !== surfaceView) return
            renderer?.setOutput(holder.surface, Rect(surfaceClip))
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            renderer?.setOutput(null, Rect(surfaceClip))
        }
    }
    fun peekSurface(): Surface? = output?.takeIf { it.isAvailable }?.surface
    internal fun peekOutput(): ClusterSurfaceOutput? = output?.takeIf { it.isAvailable }
    internal fun surfaceGeneration(): Long = generation

    /** Capacity can return after an old terminal ACK; no polling or forced release. */
    private fun adoptPendingConsumer() {
        if (isTeeMode()) {
            ensureTeeOutput()
            return
        }
        val view = textureView ?: return
        val owner = view.surfaceTextureListener as? TextureOwner ?: return
        if (owner.adoptIfPossible()) {
            output = owner.owned
            generation++
            width = view.width
            height = view.height
            output?.let { AndroidAutoClusterController.onSurfaceAvailable(it, generation) }
        }
    }

    private class TextureOwner(private val view: TextureView) : TextureView.SurfaceTextureListener {
        var owned: ClusterSurfaceOutput? = null
            private set
        private var currentTexture: SurfaceTexture? = null
        /** This view's texture is a tee output (drawn by ImpulseStreams), never the decoder's. */
        private var teeLocal = false

        fun adoptIfPossible(): Boolean {
            if (view !== textureView || owned != null) return false
            val texture = currentTexture ?: return false
            if (!view.isAvailable || view.surfaceTexture !== texture) return false
            owned = try { ClusterSurfaceOutput.adopt(texture) } catch (failure: RuntimeException) {
                Log.e(TAG, "Cannot adopt CLUSTER consumer", failure)
                null
            }
            return owned != null
        }
        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, newWidth: Int, newHeight: Int) {
            currentTexture = texture
            applyStreamTransform(view)
            if (view !== textureView) return
            if (isTeeMode()) {
                // The tee draws into us; the decoder's output is the tee input.
                teeLocal = true
                ImpulseStreams.fanout.addLocalMapOutput(texture)
                ensureTeeOutput()
                return
            }
            adoptPendingConsumer()
        }
        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, newWidth: Int, newHeight: Int) {
            if (texture !== currentTexture || view !== textureView) return
            applyStreamTransform(view)
            // Tee: we set the buffer size ourselves and the decoder never sees this surface.
            if (teeLocal) return
            if (width != newWidth || height != newHeight) {
                width = newWidth
                height = newHeight
                generation++
                owned?.let { AndroidAutoClusterController.onSurfaceAvailable(it, generation) }
            }
        }
        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            if (teeLocal && texture === currentTexture) {
                // Only a tee output went away: the stream (and any hub widget) carries on. Release
                // the texture once the GL thread has stopped drawing into it, not before.
                teeLocal = false
                currentTexture = null
                ImpulseStreams.fanout.removeLocalMapOutput(texture) {
                    mainHandler.post { runCatching { texture.release() } }
                }
                return false
            }
            val matchesCurrent = texture === currentTexture
            val retiring = owned?.takeIf { it.texture === texture }
                ?: ClusterSurfaceOutput.retained(texture)
            if (view === textureView && matchesCurrent) {
                output = null
                generation++
                AndroidAutoClusterController.onSurfaceDestroyed()
            }
            if (matchesCurrent) currentTexture = null
            if (owned === retiring) owned = null
            if (retiring == null) return true // Never exposed; framework retains normal ownership.
            // Android 9 has detached its hardware layer before this callback.
            // Return false so forced display loss cannot abandon the consumer
            // while the remote decoder/transport still has a live borrow.
            retiring.detachViewOwner()
            return false
        }
        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
            // Framework RenderThread owns updateTexImage and GL attachment.
            lastFrameAtMs = SystemClock.elapsedRealtime()
        }
    }

    /**
     * Maps the stream 1:1 onto the D3 panel (centre-crop, so the 1920x1080 frame's
     * margins fall off) and clips the view to [mapBounds]. Nothing outside the map
     * window is ever drawn, so Google's edge card and logo stay hidden even under a
     * translucent theme panel. The view itself always fills the panel: moving only
     * the clip keeps the SurfaceTexture size fixed, so a card change never restarts
     * the decoder.
     */
    private fun applyStreamTransform(view: TextureView) {
        val parent = view.parent as? View
        val panelW = parent?.width?.takeIf { it > 0 } ?: PANEL_WIDTH
        val panelH = parent?.height?.takeIf { it > 0 } ?: PANEL_HEIGHT
        val bounds = mapBounds()
        val clip = Rect(bounds[0], bounds[1], bounds[2], bounds[3])
        if (view.clipBounds != clip) {
            view.clipBounds = clip
            Log.w(TAG, "CLUSTER map window=${bounds.joinToString(",")}")
        }
        val sw = AaClusterProtocol.STREAM_WIDTH.toFloat()
        val sh = AaClusterProtocol.STREAM_HEIGHT.toFloat()
        val crop = maxOf(panelW / sw, panelH / sh)
        // TextureView stretches the buffer to the view; undo that per axis.
        val matrix = Matrix()
        matrix.setScale(sw * crop / panelW, sh * crop / panelH, panelW / 2f, panelH / 2f)
        matrix.postTranslate(VEHICLE_CENTER_SHIFT.toFloat(), 0f)
        view.setTransform(matrix)
    }

    /** On card 0 the clip already stops before Google's card; the right fade is not needed. */
    private fun syncFades() {
        leftFade?.visibility = if (shown) View.VISIBLE else View.GONE
        rightFade?.visibility = if (shown && !nativeCardShown) View.VISIBLE else View.GONE
        val edge = textureView?.clipBounds?.right ?: NATIVE_CARD_LEFT
        mapLayer?.setEdgeFade(if (shown && nativeCardShown) edge else -1)
    }

    /** Fade band [end - CARD_EDGE_FADE_WIDTH, end] for a map edge at [end]. */
    internal fun cardEdgeFadeBand(end: Int): Pair<Int, Int> =
        (end - CARD_EDGE_FADE_WIDTH).coerceAtLeast(0) to end

    /**
     * Holds the map and its edge fades. With an edge set it renders through a hardware layer
     * and erases the band before the edge with a transparent gradient (DST_OUT); the layer
     * exists only while that fade is on (card 0).
     */
    internal class MapLayer(context: Context) : FrameLayout(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
        private var fadeEnd = -1

        init {
            setWillNotDraw(false)
        }

        fun setEdgeFade(end: Int) {
            if (fadeEnd == end) return
            fadeEnd = end
            if (end >= 0) {
                val (start, stop) = cardEdgeFadeBand(end)
                paint.shader = LinearGradient(
                    start.toFloat(), 0f, stop.toFloat(), 0f,
                    0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP
                )
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
            } else {
                paint.shader = null
                setLayerType(View.LAYER_TYPE_NONE, null)
            }
            invalidate()
        }

        override fun dispatchDraw(canvas: Canvas) {
            super.dispatchDraw(canvas)
            if (fadeEnd < 0) return
            val (start, _) = cardEdgeFadeBand(fadeEnd)
            // Clamped shader: fully erased from the edge onwards.
            canvas.drawRect(start.toFloat(), 0f, width.toFloat(), height.toFloat(), paint)
        }
    }

    internal fun fade(context: Context, left: Int, width: Int, colors: IntArray) =
        View(context).apply {
            layoutParams = FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.MATCH_PARENT).apply {
                leftMargin = left
                gravity = Gravity.TOP or Gravity.START
            }
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors)
            visibility = View.GONE
        }

    private fun ensureView(context: Context, parent: FrameLayout) {
        if (textureView != null || surfaceView != null) return
        if (useSurface()) {
            createSurface(parent)
            return
        }
        val view = TextureView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.FILL
            )
            isOpaque = false
            visibility = View.GONE
        }
        view.surfaceTextureListener = TextureOwner(view)
        textureView = view
        // The container takes the video's old slot: lowest child, under the masks and the
        // theme WebView. The edge fades sit directly above the video inside it.
        val layer = MapLayer(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        mapLayer = layer
        layer.addView(view)
        val black = 0xFF000000.toInt()
        leftFade = fade(context, 0, LEFT_FADE_WIDTH, intArrayOf(black, black, 0)).also { layer.addView(it) }
        rightFade = fade(context, RIGHT_FADE_LEFT, PANEL_WIDTH - RIGHT_FADE_LEFT, intArrayOf(0, black, black))
            .also { layer.addView(it) }
        val above = aboveRef?.get()?.let { parent.indexOfChild(it) } ?: -1
        parent.addView(layer, above + 1)
    }
}
