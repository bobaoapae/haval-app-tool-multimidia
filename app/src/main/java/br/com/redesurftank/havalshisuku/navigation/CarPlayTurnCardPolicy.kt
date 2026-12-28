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
    class Picture(
        val width: Int,
        val height: Int,
        val pixels: IntArray,
        /** HUD only ([stacked]): where each piece sits in [pixels], top to bottom; the first is the arrow. */
        val pieces: List<Piece> = emptyList()
    ) {
        /** Coarse, so the encoder refining the same picture does not count as a change. */
        val signature: Int = pixels.fold(31 * width + height) { hash, p -> 31 * hash + (p ushr 30) }

        override fun equals(other: Any?): Boolean = other is Picture && other.signature == signature &&
            other.width == width && other.height == height

        override fun hashCode(): Int = signature
    }

    data class Piece(val x: Int, val y: Int, val width: Int, val height: Int)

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

    // ---- Layout only. The phone spreads its card over 640 px: "20 m" on top, "em seguida" and the next arrow
    // ---- ~400 px apart below it (car 12-14 23:43). Only empty rows and columns are measured; nothing is read.

    /** Empty rows that split the card into lines. */
    private const val LINE_GAP = 12
    /** A line gap kept on the cluster at most (the phone left ~75 px). */
    private const val LINE_GAP_SHOWN = 16
    /** Empty columns that are a hole in a line on the cluster (arrow to distance is ~40, a word space ~8). */
    private const val HOLE = 48
    private const val HOLE_SHOWN = 32
    /** Empty columns between the parts stacked on the HUD (arrow | distance). */
    private const val PART_GAP = 24
    private const val STACK_GAP = 8
    /** Before the second line on the HUD, and its hole once closed. */
    private const val NEXT_GAP = 12
    private const val NEXT_HOLE_SHOWN = 12
    /** Empty rows that split a part of the main line (distance over street) into pieces for the HUD. */
    private const val SUB_LINE_GAP = 4
    /** A line this thin is noise, not the main line. */
    private const val MIN_LINE = 4

    /** Runs of true in [ink]; runs fewer than [gap] apart are one. */
    internal fun runs(ink: BooleanArray, gap: Int): List<IntRange> {
        val out = ArrayList<IntRange>()
        var start = -1
        var end = -1
        for (i in ink.indices) {
            if (!ink[i]) continue
            if (start >= 0 && i - end - 1 < gap) {
                end = i
                continue
            }
            if (start >= 0) out += start..end
            start = i
            end = i
        }
        if (start >= 0) out += start..end
        return out
    }

    private fun Picture.ink(x: Int, y: Int) = (pixels[y * width + x] ushr 24) >= INK

    private fun lines(p: Picture) = runs(BooleanArray(p.height) { y -> (0 until p.width).any { p.ink(it, y) } }, LINE_GAP)

    private fun parts(p: Picture, rows: IntRange, gap: Int) =
        runs(BooleanArray(p.width) { x -> rows.any { p.ink(x, it) } }, gap)

    private val IntRange.size get() = last - first + 1

    private fun copy(p: Picture, cols: IntRange, rows: IntRange, out: IntArray, outWidth: Int, x: Int, y: Int) {
        for (row in rows) System.arraycopy(p.pixels, row * p.width + cols.first, out, (y + row - rows.first) * outWidth + x, cols.size)
    }

    /** For the cluster card: the same lines, with the wide holes and the space between lines closed up. */
    fun compact(p: Picture): Picture {
        val lines = lines(p)
        if (lines.isEmpty()) return p
        val layout = lines.map { rows -> rows to parts(p, rows, HOLE) }
        val lead = layout.minOf { it.second.first().first }
        val width = layout.maxOf { (_, parts) ->
            parts.first().first - lead + parts.sumOf { it.size } + (parts.size - 1) * HOLE_SHOWN
        } + 2 * PADDING
        val gaps = lines.zipWithNext { a, b -> minOf(b.first - a.last - 1, LINE_GAP_SHOWN) }
        val height = lines.sumOf { it.size } + gaps.sum() + 2 * PADDING
        if (width >= p.width && height >= p.height) return p
        val out = IntArray(width * height)
        var y = PADDING
        layout.forEachIndexed { i, (rows, parts) ->
            var x = PADDING + parts.first().first - lead
            for (cols in parts) {
                copy(p, cols, rows, out, width, x, y)
                x += cols.size + HOLE_SHOWN
            }
            y += rows.size + (gaps.getOrNull(i) ?: 0)
        }
        return Picture(width, height, out)
    }

    /** The ink of [cols] x [rows], rows trimmed to the ink. */
    private fun crop(p: Picture, cols: IntRange, rows: IntRange): Picture {
        val ink = runs(BooleanArray(rows.size) { r -> cols.any { p.ink(it, rows.first + r) } }, Int.MAX_VALUE).first()
        val tight = (rows.first + ink.first)..(rows.first + ink.last)
        val out = IntArray(cols.size * tight.size)
        copy(p, cols, tight, out, cols.size, 0, 0)
        return Picture(cols.size, tight.size, out)
    }

    /** One line with its holes of [hole] or more columns closed to [shown]. */
    private fun closeUp(p: Picture, rows: IntRange, hole: Int, shown: Int): Picture {
        val parts = parts(p, rows, hole)
        val width = parts.sumOf { it.size } + (parts.size - 1) * shown
        val out = IntArray(width * rows.size)
        var x = 0
        for (cols in parts) {
            copy(p, cols, rows, out, width, x, 0)
            x += cols.size + shown
        }
        return Picture(width, rows.size, out)
    }

    /** [blocks] one above the other, centred; [gaps] between them. Each block is a [Piece]. */
    private fun stack(blocks: List<Picture>, gaps: List<Int>): Picture {
        val width = blocks.maxOf { it.width } + 2 * PADDING
        val height = blocks.sumOf { it.height } + gaps.sum() + 2 * PADDING
        val out = IntArray(width * height)
        val pieces = ArrayList<Piece>(blocks.size)
        var y = PADDING
        blocks.forEachIndexed { i, b ->
            val x = (width - b.width) / 2
            copy(b, 0 until b.width, 0 until b.height, out, width, x, y)
            pieces += Piece(x, y, b.width, b.height)
            y += b.height + (gaps.getOrNull(i) ?: 0)
        }
        return Picture(width, height, out, pieces)
    }

    /** [b]'s rows split where [SUB_LINE_GAP] or more are empty: a distance with a street name under it is two. */
    private fun subLines(b: Picture): List<Picture> {
        val rows = runs(BooleanArray(b.height) { y -> (0 until b.width).any { b.ink(it, y) } }, SUB_LINE_GAP)
        if (rows.size < 2) return listOf(b)
        return rows.map { r ->
            val cols = runs(BooleanArray(b.width) { x -> r.any { b.ink(x, it) } }, Int.MAX_VALUE).first()
            crop(b, cols, r)
        }
    }

    /**
     * For the HUD: the main (first) line with its parts one above the other, arrow over distance (and a street
     * under it, if any); under them the second line ("em seguida" and the next arrow, owner 12-15) with its hole
     * closed. Each is a [Piece] the HUD sizes on its own: a long one is fitted or left out, never the arrow
     * (owner 12-18: long street names made everything small).
     */
    fun stacked(p: Picture): Picture {
        val lines = lines(p).filter { it.size >= MIN_LINE }
        val main = lines.firstOrNull() ?: return p
        val blocks = parts(p, main, PART_GAP).mapIndexed { i, cols ->
            crop(p, cols, main).let { if (i == 0) listOf(it) else subLines(it) }
        }.flatten().toMutableList()
        val gaps = MutableList(blocks.size - 1) { STACK_GAP }
        lines.getOrNull(1)?.let {
            blocks += closeUp(p, it, PART_GAP, NEXT_HOLE_SHOWN)
            gaps += NEXT_GAP
        }
        return stack(blocks, gaps)
    }
}
