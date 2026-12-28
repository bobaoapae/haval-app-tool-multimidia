package br.com.redesurftank.havalshisuku.projectors

import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.RelativeLayout
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.diagnostics.PerfSwitches
import java.lang.ref.WeakReference

/**
 * The cluster map behind the car's own card.
 *
 * The panel is three layers: display 1 (the wallpaper), the car's own cluster, display 3 (theme and map).
 * Android only owns the outer two. While the car shows its card the map on display 3 turns transparent there
 * ([ClusterMapRenderer.setCard]); this small surface on display 1, over the wallpaper, carries the same map on
 * behind the card, just as sharp, and toned down only where it is too bright for the car's white text.
 *
 * It is a second output of the same renderer, not a second stream: no decoder, no encoder, nothing asked of
 * the phone. It is created when a map goes live, so no GPU memory is allocated while a warning is opening,
 * and it is drawn only while the card is up. Main thread.
 */
internal object ClusterMapUnderlay {
    /** The map window on display 3 from where it starts to fade: with no card up, it hides all of this. */
    private var rect = Rect()

    private val main = Handler(Looper.getMainLooper())
    private var parentRef: WeakReference<RelativeLayout>? = null
    private var view: SurfaceView? = null
    private var renderer: ClusterMapRenderer? = null

    /** Display 1's projector: [parent] holds the wallpaper, this goes over it. */
    fun attachParent(parent: RelativeLayout) {
        detachParent()
        parentRef = WeakReference(parent)
        sync()
    }

    fun detachParent() {
        removeView()
        parentRef = null
    }

    /**
     * A map host's [source] is on screen ([shown]) or not; also called when its window may have changed.
     * A host only ever clears its own renderer.
     */
    fun setSource(source: ClusterMapRenderer, shown: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { setSource(source, shown) }
            return
        }
        val next = if (shown) source else if (renderer === source) null else return
        val area = area()
        if (next === renderer && area == rect) return
        removeView()
        renderer = next
        rect = area
        sync()
    }

    /** Empty when the driver's own map window stops short of the panel's edge: nothing would hide this. */
    private fun area(): Rect {
        val (left, top, right, bottom) = AaClusterVideoHost.surfaceBounds()
        val line = ClusterMapRenderer.CARD_SOFT_LEFT
        return if (left > line || right < ClusterMapRenderer.PANEL_W) Rect() else Rect(line, top, right, bottom)
    }

    private fun sync() {
        val parent = parentRef?.get() ?: return
        if (renderer == null || rect.isEmpty || view != null || !PerfSwitches.underlay()) return
        val created = SurfaceView(parent.context).apply {
            holder.setFormat(PixelFormat.OPAQUE)
            holder.setFixedSize(rect.width(), rect.height())
            holder.addCallback(Callback(this))
        }
        view = created
        parent.addView(created, RelativeLayout.LayoutParams(rect.width(), rect.height()).apply {
            leftMargin = rect.left
            topMargin = rect.top
        })
        ClusterPersistentEventLogger.log("cluster_map_underlay", mapOf("on" to true))
    }

    /** Destroys the surface; the callback makes the renderer let go of it first. */
    private fun removeView() {
        val old = view ?: return
        (old.parent as? RelativeLayout)?.removeView(old)
        renderer?.setUnder(null, rect)
        view = null
    }

    private class Callback(private val owner: View) : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) = Unit

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            if (owner === view) renderer?.setUnder(holder.surface, rect)
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            if (owner === view) renderer?.setUnder(null, rect)
        }
    }
}
