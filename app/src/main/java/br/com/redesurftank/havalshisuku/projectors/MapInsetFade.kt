package br.com.redesurftank.havalshisuku.projectors

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.util.Log
import android.view.View

/**
 * The theme's insets under the map's card-edge fade.
 *
 * A cluster map SurfaceView cuts through the window, masks included, over its whole rect. While the
 * car's native card is up the map fades to transparent over [ClusterMapRenderer.CARD_SOFT_WIDTH] px and
 * stays so to its right edge, and there the car's own cluster showed through, including the range/battery gauge the insets
 * normally hide (owner, 2026-12-04). Drawing the insets over the band as a view left their edges
 * visible on top of the map (owner, 2026-12-06), so the band is captured here into a bitmap and the
 * map's shader draws the map over it ([ClusterMapRenderer.setInset]): the map fades into the insets.
 * Rows without a mask stay transparent and still dissolve into the car's card, as before.
 */
internal object MapInsetFade {
    private const val TAG = "MapInsetFade"

    /** The part of the map [window] that shows less than the whole map for a card at [edge], or null. */
    fun bandFor(window: Rect, edge: Int, width: Int): Rect? =
        if (edge < 0) null else Rect((edge - width).coerceAtLeast(window.left), window.top, window.right, window.bottom)

    /**
     * What [source] (the masks container, a sibling of the map in the projector) shows over [band]
     * (parent px), or null when it shows nothing there. Main thread.
     */
    fun capture(source: View?, band: Rect?): Bitmap? {
        if (source == null || band == null || band.isEmpty || !source.isShown) return null
        return try {
            val bitmap = Bitmap.createBitmap(band.width(), band.height(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate((source.left - band.left).toFloat(), (source.top - band.top).toFloat())
            source.draw(canvas)
            bitmap
        } catch (e: RuntimeException) {
            Log.w(TAG, "inset capture failed", e)
            null
        }
    }

    /** Hands the band's insets to [renderer] while [edge] is set, else clears them. Main thread. */
    fun apply(renderer: ClusterMapRenderer?, source: View?, window: Rect, edge: Int) {
        renderer ?: return
        val band = bandFor(window, edge, ClusterMapRenderer.CARD_SOFT_WIDTH)
        renderer.setInset(capture(source, band), band)
    }
}
