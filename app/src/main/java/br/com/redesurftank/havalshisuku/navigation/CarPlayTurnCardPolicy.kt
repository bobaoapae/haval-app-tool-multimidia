package br.com.redesurftank.havalshisuku.navigation

import java.nio.ByteBuffer

/**
 * The turn card an iPhone app draws for the cluster (`instrumentcluster/instructioncard`), shown in Impulse's own
 * card when the app sends no route guidance (Waze). It is only a picture: nothing is read from it. Pure.
 */
object CarPlayTurnCardPolicy {
    /** An app that does send guidance answers at once (0.03 s, car 12-13); give it time before the picture. */
    const val GUIDANCE_WAIT_MS = 2_000L

    data class Inputs(
        val sessionActive: Boolean,
        /** CarPlay says that the phone navigates. */
        val phoneNavigating: Boolean,
        /** The app reports a route of its own: its data feeds the normal card. */
        val guidanceSeen: Boolean,
        /** No other source owns navigation (first to share wins). */
        val mayShowMap: Boolean
    )

    fun wanted(inputs: Inputs): Boolean = with(inputs) {
        sessionActive && phoneNavigating && !guidanceSeen && mayShowMap
    }

    /** One plane of a decoded frame. */
    class Plane(val data: ByteBuffer, val rowStride: Int, val pixelStride: Int) {
        fun at(x: Int, y: Int): Int = data.get(y * rowStride + x * pixelStride).toInt() and 0xff
    }

    /** ARGB, not premultiplied; black became transparent. */
    class Picture(val width: Int, val height: Int, val pixels: IntArray) {
        /** Coarse, so the encoder refining the same picture does not count as a change. */
        val signature: Int = pixels.fold(31 * width + height) { hash, p -> 31 * hash + (p ushr 30) }

        override fun equals(other: Any?): Boolean = other is Picture && other.signature == signature &&
            other.width == width && other.height == height

        override fun hashCode(): Int = signature
    }

    /** Below this brightness a pixel is the card's black background or its compression noise. */
    private const val INK = 48
    private const val PADDING = 2

    /** The drawn part of a full-range YUV 4:2:0 frame inside left/top/right/bottom; null = an empty card. */
    fun picture(y: Plane, u: Plane, v: Plane, left: Int, top: Int, right: Int, bottom: Int): Picture? {
        var x0 = right
        var x1 = -1
        var y0 = bottom
        var y1 = -1
        for (row in top until bottom) for (col in left until right) {
            if (y.at(col, row) < INK) continue
            if (col < x0) x0 = col
            if (col > x1) x1 = col
            if (row < y0) y0 = row
            y1 = row
        }
        if (x1 < 0) return null
        x0 = maxOf(left, x0 - PADDING)
        y0 = maxOf(top, y0 - PADDING)
        x1 = minOf(right - 1, x1 + PADDING)
        y1 = minOf(bottom - 1, y1 + PADDING)
        val width = x1 - x0 + 1
        val height = y1 - y0 + 1
        val pixels = IntArray(width * height)
        for (row in 0 until height) for (col in 0 until width) {
            val px = x0 + col
            val py = y0 + row
            pixels[row * width + col] = argb(y.at(px, py), u.at(px / 2, py / 2), v.at(px / 2, py / 2))
        }
        return Picture(width, height, pixels)
    }

    /** Light on black becomes colour with alpha, so the card's glass shows around and through the edges. */
    internal fun argb(y: Int, u: Int, v: Int): Int {
        val r = (y + 1.402f * (v - 128)).toInt().coerceIn(0, 255)
        val g = (y - 0.344f * (u - 128) - 0.714f * (v - 128)).toInt().coerceIn(0, 255)
        val b = (y + 1.772f * (u - 128)).toInt().coerceIn(0, 255)
        val peak = maxOf(r, g, b)
        if (peak < 16) return 0
        return (peak shl 24) or (r * 255 / peak shl 16) or (g * 255 / peak shl 8) or (b * 255 / peak)
    }
}
