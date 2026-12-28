package br.com.redesurftank.havalshisuku.streams

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The camera image enhancer's curves (pure maths, no GL: unit-tested on the PC).
 *
 * The frame is cut into [TILES_X] x [TILES_Y] tiles. From a small luma readback of the frame
 * ([GlFanout] renders it a few times a second), every tile gets its own tone curve of [BINS]
 * entries, and the shader blends the four nearest tiles' curves per pixel (as CLAHE does):
 *  - brightness: a gamma that pulls the frame's mean luma toward [TARGET_MEAN], only as far as
 *    the frame is dark ([darkness]); a daylight frame keeps an identity curve;
 *  - local contrast: the tile's clipped-histogram equalisation, mixed in by darkness ([EQ_MIX],
 *    0 since the de-bloom: local contrast now comes from taking the veil out, [CameraVeil]);
 *  - bloom: a soft knee above [KNEE] squeezes the brightest part (headlights, street lamps and
 *    the halo around them) so the lift above does not wash the picture around a light out, and
 *    the equalisation spends its range on what is not glare;
 *  - black point: the darkest [BLACK_PERCENTILE] of the frame is kept black (up to [MAX_BLACK]),
 *    so the lift does not turn the night into grey haze (seen on the car 2026-12-09);
 *  - noise: the gain is capped ([MAX_GAIN]) and the curve is smoothed in time ([smooth]) so it
 *    never flickers.
 * Built from the luma with the veil already taken out ([CameraVeil.clear]).
 * Tile order is row-major from the top left of the texture, as the shader reads it.
 */
object CameraToneCurves {
    const val TILES_X = 10
    const val TILES_Y = 4
    const val BINS = 64
    /** Readback size: 16 x 16 luma samples per tile. */
    const val SAMPLE_W = TILES_X * 16
    const val SAMPLE_H = TILES_Y * 16

    /** Lower than before the de-bloom (0.42): the veil is gone, so less lift reads as bright. */
    const val TARGET_MEAN = 0.30f
    const val MAX_GAIN = 5f
    const val KNEE = 0.72f
    /** Mean luma at or above which the frame counts as day (identity), and the fully dark one. */
    const val DAY_MEAN = 0.32f
    const val NIGHT_MEAN = 0.08f
    /**
     * Tile equalisation, off since the de-bloom (was 0.45): on the owner's night recordings it
     * re-stretched every lamp's glow back up in its tile ([CameraVeil]). Kept for tuning.
     */
    const val EQ_MIX = 0f
    /** Histogram clip, in multiples of the mean bin height (CLAHE's clip limit). */
    const val CLIP = 3f
    const val BLACK_PERCENTILE = 0.005f
    const val MAX_BLACK = 0.10f

    fun darkness(mean: Float): Float =
        ((DAY_MEAN - mean) / (DAY_MEAN - NIGHT_MEAN)).coerceIn(0f, 1f)

    /**
     * Curves for one readback. [luma] is SAMPLE_W x SAMPLE_H bytes (0..255), row-major from the
     * top. Returns TILES_X * TILES_Y * BINS values in 0..1, tile after tile.
     */
    fun build(luma: ByteArray, out: FloatArray = FloatArray(TILES_X * TILES_Y * BINS)): FloatArray {
        require(luma.size >= SAMPLE_W * SAMPLE_H)
        var sum = 0L
        val global = IntArray(256)
        for (i in 0 until SAMPLE_W * SAMPLE_H) {
            val v = luma[i].toInt() and 0xff
            sum += v
            global[v]++
        }
        val mean = (sum.toFloat() / (SAMPLE_W * SAMPLE_H) / 255f).coerceIn(0.005f, 0.995f)
        val d = darkness(mean)
        var black = 0f
        var seen = 0
        for (v in 0 until 256) {
            seen += global[v]
            if (seen >= BLACK_PERCENTILE * SAMPLE_W * SAMPLE_H) { black = v / 255f; break }
        }
        black = min(black, MAX_BLACK) * d
        val meanAbove = ((mean - black) / (1f - black)).coerceIn(0.005f, 0.995f)
        val target = meanAbove + (TARGET_MEAN - meanAbove) * d
        // x^g with mean^g = target; never darkens (g <= 1).
        val g = (ln(target) / ln(meanAbove)).coerceIn(0.35f, 1f)
        val eqMix = EQ_MIX * d
        val knee = d

        val hist = FloatArray(BINS)
        val cdf = FloatArray(BINS)
        val tw = SAMPLE_W / TILES_X
        val th = SAMPLE_H / TILES_Y
        for (ty in 0 until TILES_Y) for (tx in 0 until TILES_X) {
            hist.fill(0f)
            for (y in ty * th until (ty + 1) * th) for (x in tx * tw until (tx + 1) * tw) {
                val v = luma[y * SAMPLE_W + x].toInt() and 0xff
                hist[v * BINS / 256] += 1f
            }
            // Clip and spread the excess evenly (CLAHE), so a flat tile does not explode noise.
            val limit = CLIP * (tw * th).toFloat() / BINS
            var excess = 0f
            for (b in 0 until BINS) if (hist[b] > limit) { excess += hist[b] - limit; hist[b] = limit }
            val add = excess / BINS
            var acc = 0f
            for (b in 0 until BINS) { acc += hist[b] + add; cdf[b] = acc }
            val total = max(acc, 1f)
            val base = (ty * TILES_X + tx) * BINS
            var prev = 0f
            for (b in 0 until BINS) {
                val x = (b + 0.5f) / BINS
                val gamma = ((x - black) / (1f - black)).coerceAtLeast(0f).pow(g)
                // The bin's equalised value, centred on the bin (cdf at its middle), from the black point.
                val eq = if (x <= black) 0f else (cdf[b] - (hist[b] + add) * 0.5f) / total
                var y = gamma + (eq - gamma) * eqMix
                y = softKnee(y, knee)
                y = min(y, x * MAX_GAIN)
                y = max(y, prev) // monotonic: no inverted bands
                out[base + b] = y.coerceIn(0f, 1f)
                prev = out[base + b]
            }
        }
        return out
    }

    /**
     * Above [KNEE], squeeze toward 1 with an exponential shoulder, weighted by [amount] (0 = none).
     * Keeps the curve continuous and its slope 1 at the knee.
     */
    fun softKnee(y: Float, amount: Float): Float {
        if (y <= KNEE || amount <= 0f) return y
        val span = 1f - KNEE
        // Shoulder that maps KNEE..inf to KNEE..1 with slope 1 at KNEE, scaled to reach ~0.93 at y=1.
        val s = KNEE + span * 0.93f * (1f - exp(-(y - KNEE) / (span * 0.93f)))
        return y + (s - y) * amount
    }

    /** Exponential smoothing of [next] into [state] (in place); the first call copies. */
    fun smooth(state: FloatArray, next: FloatArray, alpha: Float, first: Boolean) {
        if (first) { next.copyInto(state); return }
        for (i in state.indices) state[i] += (next[i] - state[i]) * alpha
    }

    /** As bytes for a GL_LUMINANCE texture BINS wide, one row per tile. */
    fun toBytes(curves: FloatArray, out: ByteArray = ByteArray(curves.size)): ByteArray {
        for (i in curves.indices) out[i] = (curves[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
        return out
    }
}
