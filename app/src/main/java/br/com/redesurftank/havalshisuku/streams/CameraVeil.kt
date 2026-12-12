package br.com.redesurftank.havalshisuku.streams

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * The night enhancer's de-bloom map (pure maths, no GL: unit-tested on the PC).
 *
 * This camera spreads a milky veil around every street lamp and headlight. The veil is smooth and
 * additive, so it is estimated per area as a "dark channel" (as in dark-channel dehazing): the
 * darkest colour channel, its local minimum over [MIN_RADIUS] cells, blurred ([SIGMA] cells).
 * Where the scene has real dark detail the estimate stays low; inside a lamp's glow it rises. The
 * shader then takes the veil out of the pixel's luma (`(y - v) / (1 - v)`, applied as a gain so
 * colour stays) before the tone curve, so the lift no longer brightens the glow itself.
 *
 * Tuned on owner recordings of 2026-12-09 19:43–20:08 (DOCS/handoff/camera-night-debloom-before-after.jpg).
 * Scaled by [night]: by day a lighter version of the same ([DAY_STRENGTH], [DAY_MAX_VEIL]) takes some
 * haze out, and [dayGamma] puts the mean brightness back. At night SCI follows ([CameraSci]).
 */
object CameraVeil {
    const val W = CameraToneCurves.SAMPLE_W
    const val H = CameraToneCurves.SAMPLE_H
    /** How much of the dark channel counts as veil (dehazing's omega). */
    const val STRENGTH = 0.85f
    /** Never take more than this out: caps the gain at 1 / (1 - MAX_VEIL) in a glow. */
    const val MAX_VEIL = 0.65f
    /** The same two by day: a mild contrast boost for hazy or backlit scenes. */
    const val DAY_STRENGTH = 0.45f
    const val DAY_MAX_VEIL = 0.25f
    const val MIN_RADIUS = 2
    const val SIGMA = 3f

    /**
     * How much a frame counts as night: 0 at mean luma >= [CameraToneCurves.DAY_MEAN] (0.32), 1 at
     * <= 0.24. This camera auto-exposes, so a real night street reads ~0.22 (owner recordings
     * 2026-12-09); [CameraToneCurves.darkness] (1 only at 0.08) would apply ~40 % there.
     */
    fun night(mean: Float): Float = ((CameraToneCurves.DAY_MEAN - mean) / NIGHT_SPAN).coerceIn(0f, 1f)
    const val NIGHT_SPAN = 0.08f

    /**
     * [dark]: min(r, g, b) per readback cell (0..255), W x H row-major from the top. [darkness]:
     * [night] of the frame. Returns the veil per cell in 0..MAX_VEIL.
     */
    fun build(dark: ByteArray, darkness: Float, out: FloatArray = FloatArray(W * H)): FloatArray {
        require(dark.size >= W * H)
        val n = darkness.coerceIn(0f, 1f)
        val k = DAY_STRENGTH + (STRENGTH - DAY_STRENGTH) * n
        val cap = DAY_MAX_VEIL + (MAX_VEIL - DAY_MAX_VEIL) * n
        // Local minimum (separable: rows, then columns).
        val a = FloatArray(W * H)
        val b = FloatArray(W * H)
        for (y in 0 until H) for (x in 0 until W) {
            var m = 255
            for (dx in -MIN_RADIUS..MIN_RADIUS) m = min(m, dark[y * W + (x + dx).coerceIn(0, W - 1)].toInt() and 0xff)
            a[y * W + x] = m / 255f
        }
        for (y in 0 until H) for (x in 0 until W) {
            var m = 1f
            for (dy in -MIN_RADIUS..MIN_RADIUS) m = min(m, a[(y + dy).coerceIn(0, H - 1) * W + x])
            b[y * W + x] = m
        }
        // Gaussian blur (separable, clamped edges).
        val r = (3 * SIGMA).toInt() + 1
        val kern = FloatArray(2 * r + 1) { exp(-0.5f * ((it - r) / SIGMA).let { t -> t * t }) }
        val ks = kern.sum()
        for (i in kern.indices) kern[i] /= ks
        for (y in 0 until H) for (x in 0 until W) {
            var s = 0f
            for (i in -r..r) s += kern[i + r] * b[y * W + (x + i).coerceIn(0, W - 1)]
            a[y * W + x] = s
        }
        for (y in 0 until H) for (x in 0 until W) {
            var s = 0f
            for (i in -r..r) s += kern[i + r] * a[(y + i).coerceIn(0, H - 1) * W + x]
            out[y * W + x] = min(s * k, cap)
        }
        return out
    }

    /** The luma with the veil taken out, as the shader does: what the tone curves are built from. */
    fun clear(luma: ByteArray, veil: FloatArray, out: ByteArray = ByteArray(W * H)): ByteArray {
        for (i in 0 until W * H) {
            val y = (luma[i].toInt() and 0xff) / 255f
            val v = veil[i]
            val d = ((y - v) / max(1f - v, 0.05f)).coerceIn(0f, 1f)
            out[i] = (d * 255f + 0.5f).toInt().toByte()
        }
        return out
    }

    /**
     * The exponent that brings the cleared luma's mean back to the frame's own, by day only (1 at
     * [night] 1: there the veil is a glow that should go dark, and SCI does the lifting).
     */
    fun dayGamma(luma: ByteArray, cleared: ByteArray, night: Float): Float {
        fun mean(b: ByteArray): Float {
            var s = 0L
            for (i in 0 until W * H) s += b[i].toInt() and 0xff
            return (s.toFloat() / (W * H) / 255f).coerceIn(0.01f, 0.99f)
        }
        val g = (ln(mean(luma)) / ln(mean(cleared))).coerceIn(0.7f, 1f)
        return g + (1f - g) * night.coerceIn(0f, 1f)
    }

    /** As bytes for a GL_LUMINANCE texture W x H, rows from the top. */
    fun toBytes(veil: FloatArray, out: ByteArray = ByteArray(W * H)): ByteArray {
        for (i in 0 until W * H) out[i] = (veil[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
        return out
    }
}
