package br.com.redesurftank.havalshisuku.projectors

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import org.json.JSONArray
import kotlin.math.roundToInt

/**
 * Frosted glass behind the turn-by-turn card over a projection map (owner request 2026-12-02).
 *
 * The map is a native layer under the theme WebView, so the card's CSS backdrop-filter never sees it
 * (docs/architecture/tbt-host-card.md section 1). This view sits between the map and the WebView, exactly
 * under the card, and shows a heavily downscaled and blurred copy of the map there; the card's own
 * translucent fill is drawn on top, as before.
 *
 * Cost, measured per tick: one GPU scale of the map into a 240x90 bitmap and a box blur of a ~70x20 px crop,
 * at [FRAME_MS]; the card rectangle is read from the page twice a second. Nothing runs without a live map
 * and a visible translucent card. Main thread only.
 *
 * A source that can draw the frost itself ([Source.drawFrost], CarPlay's GL renderer) only gets the card
 * rectangle: no copy, no blur here and no view, so the projector window is not redrawn for it.
 */
internal class ClusterCardFrost(
    private val root: FrameLayout,
    private val webView: () -> WebView?,
    /** The live map, or null. */
    private val mapSource: () -> Source?
) {
    /** Where the map pixels come from. Main thread. */
    interface Source {
        /** Size of the space [panelToSource] maps into. */
        val width: Int
        val height: Int
        /** The whole map scaled into [bitmap]; false when there is nothing yet. */
        fun copyInto(bitmap: Bitmap): Boolean
        /** Panel pixels to this source's space, in place. */
        fun panelToSource(rect: RectF)
        /**
         * Draws the frost itself at [rect] (panel pixels), or stops when null; false when it cannot. [slant] is
         * the card's leaning side, or null for a rectangle: inset x, y, inset x, y from the rectangle's nearest
         * side and top, mirrored on the other side.
         */
        fun drawFrost(rect: RectF?, radius: Float, slant: FloatArray?): Boolean = false
    }

    /** A map drawn by a TextureView (Android Auto's): its buffer stretched to the view, under the view's transform. */
    class TextureSource(private val view: TextureView) : Source {
        override val width get() = view.width
        override val height get() = view.height
        override fun copyInto(bitmap: Bitmap): Boolean {
            if (!view.isAvailable || !view.isShown) return false
            view.getBitmap(bitmap)
            return true
        }
        override fun panelToSource(rect: RectF) {
            val inverse = Matrix()
            view.getTransform(null).invert(inverse)
            inverse.mapRect(rect)
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val view = ImageView(root.context).apply {
        scaleType = ImageView.ScaleType.FIT_XY
        visibility = View.GONE
        isClickable = false
        isFocusable = false
        clipToOutline = true
    }
    private val small = Bitmap.createBitmap(SMALL_W, SMALL_H, Bitmap.Config.ARGB_8888)
    private val pixels = IntArray(SMALL_W * SMALL_H)
    private var output: Bitmap? = null
    private var card: RectF? = null
    private var radius = 22f
    private var slant: FloatArray? = null
    private var running = false
    private var lastQueryMs = 0L
    private var failures = 0
    /** The source drawing the frost itself, if any. */
    private var selfDrawing: Source? = null

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            runCatching { frame() }.onFailure {
                if (failures++ < 3) Log.w(TAG, "frost frame failed", it)
                hide()
            }
            main.postDelayed(this, FRAME_MS)
        }
    }

    fun start() {
        if (running) return
        running = true
        main.post(tick)
    }

    fun stop() {
        running = false
        main.removeCallbacks(tick)
        hide()
        (view.parent as? FrameLayout)?.removeView(view)
    }

    private fun frame() {
        CarPlayClusterVideoHost.applyPerfSwitch()
        AaClusterVideoHost.applyPerfSwitch()
        if (!br.com.redesurftank.havalshisuku.diagnostics.PerfSwitches.frost()) { hide(); return }
        val page = webView()
        val map = mapSource()
        if (page == null || map == null) { hide(); card = null; return }
        val now = SystemClock.elapsedRealtime()
        if (now - lastQueryMs >= QUERY_MS) {
            lastQueryMs = now
            page.evaluateJavascript(CARD_QUERY) { value -> card = parseCard(value, page) }
        }
        val target = card ?: run { hide(); return }
        if (selfDrawing != null && selfDrawing !== map) stopSelfDrawing()
        if (map.drawFrost(target, radius, slant)) {
            selfDrawing = map
            hideView()
            return
        }
        place(page, target)
        render(map, target)
    }

    private fun stopSelfDrawing() {
        selfDrawing?.drawFrost(null, 0f, null)
        selfDrawing = null
    }

    /** Directly under the WebView, so the theme, the card and its tint stay on top. */
    private fun place(page: WebView, target: RectF) {
        if (view.parent == null) {
            val index = root.indexOfChild(page).takeIf { it >= 0 } ?: root.childCount
            root.addView(view, index)
        } else if (root.indexOfChild(view) > root.indexOfChild(page)) {
            root.removeView(view)
            root.addView(view, root.indexOfChild(page))
        }
        val params = (view.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(0, 0)
        val w = target.width().roundToInt()
        val h = target.height().roundToInt()
        val x = target.left.roundToInt()
        val y = target.top.roundToInt()
        if (params.width != w || params.height != h || params.leftMargin != x || params.topMargin != y ||
            view.layoutParams == null) {
            params.width = w
            params.height = h
            params.leftMargin = x
            params.topMargin = y
            view.layoutParams = params
            val r = radius
            view.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: Outline) = outline.setRoundRect(0, 0, v.width, v.height, r)
            }
        }
        view.visibility = View.VISIBLE
    }

    private fun render(map: Source, target: RectF) {
        if (!map.copyInto(small) || map.width <= 0 || map.height <= 0) { hide(); return }
        val area = RectF(target)
        map.panelToSource(area)
        val sx = SMALL_W / map.width.toFloat()
        val sy = SMALL_H / map.height.toFloat()
        val left = (area.left * sx).toInt().coerceIn(0, SMALL_W - 2)
        val top = (area.top * sy).toInt().coerceIn(0, SMALL_H - 2)
        val right = (area.right * sx).roundToInt().coerceIn(left + 2, SMALL_W)
        val bottom = (area.bottom * sy).roundToInt().coerceIn(top + 2, SMALL_H)
        val w = right - left
        val h = bottom - top
        small.getPixels(pixels, 0, w, left, top, w, h)
        blur(pixels, w, h)
        blur(pixels, w, h)
        val out = output?.takeIf { it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { output = it }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        if (view.drawable == null || (view.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap !== out) {
            view.setImageBitmap(out)
        } else {
            view.invalidate()
        }
    }

    private fun hide() {
        stopSelfDrawing()
        hideView()
    }

    private fun hideView() {
        if (view.visibility != View.GONE) view.visibility = View.GONE
    }

    private fun parseCard(value: String?, page: WebView): RectF? = runCatching {
        if (value == null || value == "null") return null
        val a = JSONArray(value)
        val pageWidth = a.getDouble(4).takeIf { it > 0 } ?: return null
        val scale = (page.width / pageWidth).toFloat()
        val rect = RectF(
            (a.getDouble(0) * scale).toFloat(), (a.getDouble(1) * scale).toFloat(),
            ((a.getDouble(0) + a.getDouble(2)) * scale).toFloat(), ((a.getDouble(1) + a.getDouble(3)) * scale).toFloat()
        )
        radius = (a.getDouble(5) * scale).toFloat()
        slant = a.optJSONArray(6)?.let { s -> FloatArray(4) { (s.getDouble(it) * scale).toFloat() } }
        rect.takeIf { it.width() >= 40 && it.height() >= 20 }
    }.getOrNull()

    private companion object {
        const val TAG = "ClusterCardFrost"
        const val FRAME_MS = 200L
        const val QUERY_MS = 500L
        /** 1/8 of the panel: the downscale itself does most of the blurring. */
        const val SMALL_W = 240
        const val SMALL_H = 90

        /**
         * The visible card with a translucent surface (host glass styles, Default's own card):
         * [left, top, width, height, page width, corner radius, slant] in CSS pixels, or null. The slant is the
         * leaning right side of a surface cut with clip-path: path() (VectorGT's route card), see Source.drawFrost;
         * a plain rectangle of frost left a lighter corner of map beside that card (car, 2026-12-21).
         */
        val CARD_QUERY = """
            (function(){
              var cards = document.querySelectorAll('.dashboard-tbt-strip');
              for (var i = 0; i < cards.length; i++) {
                var c = cards[i];
                if (!c.getClientRects().length) continue;
                var r = c.getBoundingClientRect();
                if (r.width < 40 || r.height < 20) continue;
                var s = getComputedStyle(c);
                if (s.visibility === 'hidden' || parseFloat(s.opacity) < 0.05) continue;
                var e = c, hidden = false;
                while (e && e !== document.body) {
                  var es = getComputedStyle(e);
                  if (es.display === 'none' || es.visibility === 'hidden' || parseFloat(es.opacity) < 0.05) { hidden = true; break; }
                  e = e.parentElement;
                }
                if (hidden) continue;
                var bg = getComputedStyle(c, '::before').backgroundColor || '';
                var m = bg.match(/rgba?\(([^)]+)\)/);
                var alpha = m ? (m[1].split(',')[3] === undefined ? 1 : parseFloat(m[1].split(',')[3])) : 1;
                if (alpha >= 0.95) continue;
                var slant = null, faces = c.parentElement ? c.parentElement.children : [];
                for (var j = 0; j < faces.length && !slant; j++) {
                  var f = faces[j].getBoundingClientRect();
                  if (Math.abs(f.left - r.left) > 1 || Math.abs(f.width - r.width) > 1 || Math.abs(f.height - r.height) > 1) continue;
                  var side = (getComputedStyle(faces[j]).clipPath || '').match(/([\d.]+)[ ,]+([\d.]+) L ?([\d.]+)[ ,]+([\d.]+)/);
                  if (side && side[1] !== side[3] && side[2] !== side[4]) {
                    slant = [r.width - side[1], +side[2], r.width - side[3], +side[4]];
                  }
                }
                return [r.left, r.top, r.width, r.height, window.innerWidth, parseFloat(s.borderTopLeftRadius) || 0, slant];
              }
              return null;
            })()
        """.trimIndent()

        /** One horizontal and one vertical pass of a 3-tap box blur, clamped at the edges. */
        fun blur(p: IntArray, w: Int, h: Int) {
            val row = IntArray(maxOf(w, h))
            for (y in 0 until h) {
                for (x in 0 until w) row[x] = p[y * w + x]
                for (x in 0 until w) p[y * w + x] = avg(row[maxOf(x - 1, 0)], row[x], row[minOf(x + 1, w - 1)])
            }
            for (x in 0 until w) {
                for (y in 0 until h) row[y] = p[y * w + x]
                for (y in 0 until h) p[y * w + x] = avg(row[maxOf(y - 1, 0)], row[y], row[minOf(y + 1, h - 1)])
            }
        }

        private fun avg(a: Int, b: Int, c: Int): Int {
            val r = ((a shr 16 and 0xff) + (b shr 16 and 0xff) + (c shr 16 and 0xff)) / 3
            val g = ((a shr 8 and 0xff) + (b shr 8 and 0xff) + (c shr 8 and 0xff)) / 3
            val bl = ((a and 0xff) + (b and 0xff) + (c and 0xff)) / 3
            return (0xff shl 24) or (r shl 16) or (g shl 8) or bl
        }
    }
}
