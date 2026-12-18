package br.com.redesurftank.havalshisuku.streams

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * The rear camera detector's maths (pure Kotlin, unit-tested on the PC): YOLOv8(-seg) output
 * decode, NMS, a small IoU tracker that keeps one-frame flickers off the screen, and the mask.
 *
 * Coordinates: the model sees the rear camera crop letterboxed into [INPUT] x [INPUT] (the crop is
 * wider than tall, so it fills the width with grey bars above and below). Boxes are kept in that
 * input space (pixels); [GlFanout] maps them back with [LETTERBOX_TOP].
 */
object CameraDetections {
    const val INPUT = 320
    /** Rear crop 1054 x 720 into 320 wide: 218.6 px tall, centred. */
    const val CROP_W = 1054f
    const val CROP_H = 720f
    val CONTENT_H = INPUT * CROP_H / CROP_W
    val LETTERBOX_TOP = (INPUT - CONTENT_H) / 2f

    /** COCO ids shown, and the label each gets (Portuguese, as the rest of the UI). */
    val LABELS: Map<Int, String> = mapOf(
        0 to "pessoa", 1 to "bicicleta", 2 to "carro", 3 to "moto", 5 to "ônibus", 7 to "caminhão",
        14 to "pássaro", 15 to "gato", 16 to "cachorro", 17 to "cavalo", 18 to "ovelha", 19 to "vaca",
    )
    private val VULNERABLE = setOf(0, 1, 3, 14, 15, 16, 17, 18, 19)

    fun isVulnerable(cls: Int) = cls in VULNERABLE

    /**
     * Score to be considered at all, every class. Probe 2026-12-08: a person at ~10 m scored
     * 0.30-0.39. Car 2026-12-10: a dark SUV parked ~8 m behind scored 0.32-0.44, so the old 0.40
     * for vehicles lost it. The tracker's 2-of-3 rule keeps one-run false hits off the screen.
     */
    @Suppress("UNUSED_PARAMETER")
    fun threshold(cls: Int) = 0.30f

    class Det(val cls: Int, val score: Float, val x1: Float, val y1: Float, val x2: Float, val y2: Float,
              val coef: FloatArray? = null) {
        val area get() = max(0f, x2 - x1) * max(0f, y2 - y1)
    }

    fun iou(a: Det, b: Det): Float {
        val w = min(a.x2, b.x2) - max(a.x1, b.x1)
        val h = min(a.y2, b.y2) - max(a.y1, b.y1)
        if (w <= 0f || h <= 0f) return 0f
        val i = w * h
        return i / (a.area + b.area - i)
    }

    /**
     * Decodes output 0 of a YOLOv8 export, [1, 4 + 80 (+ nm), n] channel-first: cx, cy, w, h in
     * input pixels (or 0..1, scaled here), then class scores, then the mask coefficients. Keeps
     * the classes of [LABELS] above their [threshold], then per-class NMS.
     */
    fun decode(out: FloatArray, channels: Int, n: Int, maskCoefs: Int, iouLimit: Float = 0.45f): List<Det> {
        val classes = channels - 4 - maskCoefs
        require(classes >= 80 && out.size >= channels * n)
        // Normalised boxes (some exports) are all <= ~1: look at the widths.
        var maxWh = 0f
        for (i in 0 until n) maxWh = max(maxWh, out[2 * n + i])
        val scale = if (maxWh <= 1.5f) INPUT.toFloat() else 1f
        val found = ArrayList<Det>()
        for (i in 0 until n) {
            var best = -1
            var bestScore = 0f
            for (c in LABELS.keys) {
                val s = out[(4 + c) * n + i]
                if (s > bestScore) { bestScore = s; best = c }
            }
            if (best < 0 || bestScore < threshold(best)) continue
            val cx = out[i] * scale
            val cy = out[n + i] * scale
            val w = out[2 * n + i] * scale
            val h = out[3 * n + i] * scale
            val coef = if (maskCoefs > 0) FloatArray(maskCoefs) { k -> out[(4 + classes + k) * n + i] } else null
            found.add(Det(best, bestScore, cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, coef))
        }
        found.sortByDescending { it.score }
        val kept = ArrayList<Det>()
        for (d in found) {
            if (kept.none { it.cls == d.cls && iou(it, d) > iouLimit }) kept.add(d)
            if (kept.size >= MAX_DETS) break
        }
        return kept
    }

    const val MAX_DETS = 8

    /**
     * A detection on screen: confirmed once seen in 2 of the last 3 runs, held [HOLD_MS] after its
     * last sighting (fading), so a run that misses it does not make it blink.
     */
    class Track(var det: Det, val id: Int, var lastSeenMs: Long) {
        var hits = 1
        /** Bit history of the last runs, newest in bit 0. */
        var history = 1
        val confirmed get() = Integer.bitCount(history and 0b111) >= 2 || hits >= 3
    }

    const val HOLD_MS = 350L
    /** Share of a new box taken per run (~9 runs/s): follows within ~0.3 s, drops the jitter. */
    const val BOX_EASE = 0.6f

    class Tracker {
        private val tracks = ArrayList<Track>()
        private var nextId = 1

        fun clear() = tracks.clear()

        /** One detector run at [nowMs]; returns the tracks to draw with their alpha (0..1). */
        fun update(dets: List<Det>, nowMs: Long): List<Pair<Track, Float>> {
            val used = BooleanArray(dets.size)
            for (t in tracks) {
                var best = -1
                var bestIou = 0.3f
                for ((k, d) in dets.withIndex()) {
                    if (used[k] || d.cls != t.det.cls && !(sameKind(d.cls, t.det.cls))) continue
                    val v = iou(t.det, d)
                    if (v > bestIou) { bestIou = v; best = k }
                }
                t.history = t.history shl 1
                if (best >= 0) {
                    used[best] = true
                    t.det = smoothed(t.det, dets[best])
                    t.lastSeenMs = nowMs
                    t.hits++
                    t.history = t.history or 1
                }
            }
            tracks.removeAll { nowMs - it.lastSeenMs > HOLD_MS }
            for ((k, d) in dets.withIndex()) if (!used[k]) tracks.add(Track(d, nextId++, nowMs))
            return tracks.filter { it.confirmed }.map { t ->
                val age = nowMs - t.lastSeenMs
                t to if (age <= 0) 1f else (1f - age.toFloat() / HOLD_MS).coerceIn(0f, 1f)
            }
        }

        /**
         * The new sighting, its box eased toward the last one: the box crops the mask, and a box
         * that jumped a few px each run made the outline shiver.
         */
        private fun smoothed(old: Det, new: Det): Det {
            fun ease(a: Float, b: Float) = a + (b - a) * BOX_EASE
            return Det(new.cls, new.score, ease(old.x1, new.x1), ease(old.y1, new.y1),
                ease(old.x2, new.x2), ease(old.y2, new.y2), new.coef)
        }

        /** Car/truck/bus swap labels on the same object from run to run. */
        private fun sameKind(a: Int, b: Int) = a in VEHICLES && b in VEHICLES
        private val VEHICLES = setOf(2, 5, 7)
    }

    /**
     * Paints the tracks into an [MASK] x [MASK] RGBA mask, in input space: rgb = the class tint
     * times the track's fade (0..1); a = how surely the pixel is the object, 0.5 on its edge.
     * The shader draws the outline where a crosses 0.5 and gets the fade back as max(rgb).
     * With protos ([protoW] x [protoW] x nm, NHWC, input/4 resolution): the instance logit
     * coef . proto, interpolated between proto cells (it is linear in them, so this is exact)
     * and so not stepped, inside the box. Without: a soft ellipse in the box.
     * [prev], the last mask, is blended in by [MASK_KEEP] so the edge does not shimmer.
     */
    fun paintMask(tracks: List<Pair<Track, Float>>, protos: FloatArray?, protoW: Int, nm: Int,
                  out: ByteArray = ByteArray(MASK * MASK * 4), prev: ByteArray? = null): ByteArray {
        out.fill(0)
        val k = INPUT.toFloat() / MASK
        var logits = FloatArray(0)
        for ((t, alpha) in tracks) {
            val d = t.det
            val tint = if (isVulnerable(d.cls)) TINT_VULNERABLE else TINT_VEHICLE
            // A little past the box: its edges are often a touch tight, and a cut exactly on
            // them leaves straight lines in the outline.
            val bx1 = d.x1 - BOX_PAD
            val bx2 = d.x2 + BOX_PAD
            val by1 = d.y1 - BOX_PAD
            val by2 = d.y2 + BOX_PAD
            val x0 = max(0, (bx1 / k).toInt())
            val x1 = min(MASK - 1, (bx2 / k).toInt())
            val y0 = max(0, (by1 / k).toInt())
            val y1 = min(MASK - 1, (by2 / k).toInt())
            if (x1 < x0 || y1 < y0) continue
            val coef = d.coef
            val seg = protos != null && coef != null && protoW > 1
            // The logits of the proto cells under the box, one cell around it to interpolate.
            val cell = INPUT.toFloat() / max(1, protoW)
            var cx0 = 0; var cy0 = 0; var cx1 = 0; var cy1 = 0
            if (seg) {
                cx0 = max(0, (x0 * k / cell).toInt() - 1)
                cy0 = max(0, (y0 * k / cell).toInt() - 1)
                cx1 = min(protoW - 1, ((x1 + 1) * k / cell).toInt() + 1)
                cy1 = min(protoW - 1, ((y1 + 1) * k / cell).toInt() + 1)
                if (cx1 <= cx0) cx0 = cx1 - 1 // a box past the last cell: still two to blend
                if (cy1 <= cy0) cy0 = cy1 - 1
            }
            val lw = cx1 - cx0 + 1
            if (seg) {
                val need = lw * (cy1 - cy0 + 1)
                if (logits.size < need) logits = FloatArray(need)
                for (py in cy0..cy1) for (px in cx0..cx1) {
                    val base = (py * protoW + px) * nm
                    var acc = 0f
                    for (c in 0 until nm) acc += coef!![c] * protos!![base + c]
                    logits[(py - cy0) * lw + (px - cx0)] = acc
                }
            }
            val r = ((tint[0].toInt() and 0xff) * alpha).toInt().toByte()
            val g = ((tint[1].toInt() and 0xff) * alpha).toInt().toByte()
            val b = ((tint[2].toInt() and 0xff) * alpha).toInt().toByte()
            val ecx = (d.x1 + d.x2) / 2f
            val ecy = (d.y1 + d.y2) / 2f
            val erx = max(1f, (d.x2 - d.x1) / 2f)
            val ery = max(1f, (d.y2 - d.y1) / 2f)
            for (y in y0..y1) {
                val iy = (y + 0.5f) * k
                if (iy < by1 || iy > by2) continue
                for (x in x0..x1) {
                    val ix = (x + 0.5f) * k
                    if (ix < bx1 || ix > bx2) continue
                    val m = if (seg) {
                        // Cell centres sit at (i + 0.5) * cell.
                        val fx = (ix / cell - 0.5f).coerceIn(cx0.toFloat(), cx1.toFloat())
                        val fy = (iy / cell - 0.5f).coerceIn(cy0.toFloat(), cy1.toFloat())
                        val gx = min(fx.toInt(), cx1 - 1)
                        val gy = min(fy.toInt(), cy1 - 1)
                        val wx = fx - gx
                        val wy = fy - gy
                        val o0 = (gy - cy0) * lw + (gx - cx0)
                        val top = logits[o0] + (logits[o0 + 1] - logits[o0]) * wx
                        val bot = logits[o0 + lw] + (logits[o0 + lw + 1] - logits[o0 + lw]) * wx
                        val logit = top + (bot - top) * wy
                        // 0.5 exactly where the model puts the edge (logit 0), steep around it,
                        // so the GPU's linear filtering gives a thin, smooth contour.
                        ((logit + EDGE_LOGIT) / (2f * EDGE_LOGIT)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                    } else {
                        val q = ((ix - ecx) / erx).let { it * it } + ((iy - ecy) / ery).let { it * it }
                        ((1.25f - q) / 0.5f).coerceIn(0f, 1f) // 0.5 on the ellipse
                    }
                    val a = (m * 255f).toInt()
                    val o = (y * MASK + x) * 4
                    if (a > (out[o + 3].toInt() and 0xff)) {
                        out[o] = r; out[o + 1] = g; out[o + 2] = b; out[o + 3] = a.toByte()
                    }
                }
            }
        }
        if (prev != null && prev.size == out.size) {
            for (i in out.indices) {
                val n = out[i].toInt() and 0xff
                val p = prev[i].toInt() and 0xff
                out[i] = (n + (p - n) * MASK_KEEP + 0.5f).toInt().toByte()
            }
        }
        return out
    }

    /**
     * Mask resolution: twice the seg model's prototypes (input/4 = 80), the logit interpolated
     * between them. One texel is ~6.6 px on the cluster, so the outline can be a few px wide.
     */
    const val MASK = 160
    /** Input px the mask may pass the box by. */
    const val BOX_PAD = 3f
    /** |logit| at which a pixel counts as surely in or out (sigmoid 0.12 / 0.88). */
    const val EDGE_LOGIT = 2f
    /** Share of the last mask kept each run. */
    const val MASK_KEEP = 0.4f
    private val TINT_VULNERABLE = byteArrayOf(255.toByte(), 70, 60)
    private val TINT_VEHICLE = byteArrayOf(40, 200.toByte(), 255.toByte())
    fun tintArgb(cls: Int): Int = if (isVulnerable(cls)) 0xFFFF463C.toInt() else 0xFF28C8FF.toInt()
}
