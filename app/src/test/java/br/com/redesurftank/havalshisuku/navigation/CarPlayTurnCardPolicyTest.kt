package br.com.redesurftank.havalshisuku.navigation

import br.com.redesurftank.havalshisuku.navigation.CarPlayTurnCardPolicy.Inputs
import br.com.redesurftank.havalshisuku.navigation.CarPlayTurnCardPolicy.Picture
import br.com.redesurftank.havalshisuku.navigation.CarPlayTurnCardPolicy.Piece
import br.com.redesurftank.havalshisuku.navigation.CarPlayTurnCardPolicy.Plane
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class CarPlayTurnCardPolicyTest {
    private val waze = Inputs(sessionActive = true, phoneNavigating = true, guidanceSeen = false, mayShowMap = true)

    @Test fun onlyForAnAppThatNavigatesWithoutGuidance() {
        assertTrue(CarPlayTurnCardPolicy.wanted(waze))
        assertFalse(CarPlayTurnCardPolicy.wanted(waze.copy(guidanceSeen = true))) // Google/Apple Maps
        assertFalse(CarPlayTurnCardPolicy.wanted(waze.copy(phoneNavigating = false)))
        assertFalse(CarPlayTurnCardPolicy.wanted(waze.copy(sessionActive = false)))
        assertFalse(CarPlayTurnCardPolicy.wanted(waze.copy(mayShowMap = false))) // Android Auto guides
    }

    /** 32x16 frame, stride 40, interleaved neutral chroma; [ink] paints the brightness. */
    private fun frame(ink: (Int, Int) -> Int): CarPlayTurnCardPolicy.Picture? {
        val y = ByteArray(40 * 16) { i -> ink(i % 40, i / 40).toByte() }
        val uv = ByteArray(40 * 8) { 128.toByte() }
        val chroma = Plane(ByteBuffer.wrap(uv), 40, 2)
        return CarPlayTurnCardPolicy.picture(Plane(ByteBuffer.wrap(y), 40, 1), chroma, chroma, 0, 0, 32, 16)
    }

    @Test fun trimsToTheDrawnPart() {
        val p = frame { x, y -> if (x in 10..19 && y in 5..8) 255 else if (x >= 32) 255 else 6 }!!
        assertEquals(14, p.width) // 10 + 2 px around; the stride's padding is not part of the picture
        assertEquals(8, p.height)
        assertEquals(0, p.pixels[0])
        assertEquals(-1, p.pixels[2 * 14 + 2]) // opaque white
    }

    @Test fun anEmptyCardIsNothing() = assertNull(frame { _, _ -> 10 })

    @Test fun inkAtTheEdgeStaysInside() {
        val p = frame { x, y -> if (x < 2 && y < 2) 255 else 0 }!!
        assertEquals(4, p.width)
        assertEquals(4, p.height)
    }

    @Test fun onlyARealChangeChangesTheSignature() {
        fun bar(level: Int) = frame { x, y -> if (x in 10..13 && y in 5..8) level else 0 }!!.signature
        assertEquals(bar(255), bar(250))
        val diagonal = frame { x, y -> if (y in 5..8 && x == y + 5) 255 else 0 }!!
        assertNotEquals(bar(255), diagonal.signature)
    }

    @Test fun greyBecomesAlphaAndColourStays() {
        assertEquals(0x80ffffff.toInt(), CarPlayTurnCardPolicy.argb(128, 128, 128))
        val red = CarPlayTurnCardPolicy.argb(76, 85, 255)
        assertEquals(255, red shr 16 and 0xff)
        assertTrue((red shr 8 and 0xff) < 10 && (red and 0xff) < 10)
    }

    /** Waze's two lines as the phone spread them (car 12-14 23:43): arrow and distance, then "em seguida" and the next arrow. */
    private val twoLines: Picture = run {
        val w = 410
        val px = IntArray(w * 240)
        fun box(x: IntRange, y: IntRange) { for (r in y) for (c in x) px[r * w + c] = -1 }
        box(30..75, 10..65) // arrow
        box(115..150, 25..55); box(160..190, 25..55) // "20" "m"
        box(0..40, 170..195); box(50..130, 170..195) // "em" "seguida"
        box(380..405, 165..200) // next arrow, far right
        Picture(w, 240, px)
    }

    private fun Picture.ink(x: Int, y: Int) = pixels[y * width + x] != 0

    @Test fun theClusterGetsTheWideHolesClosed() {
        val c = CarPlayTurnCardPolicy.compact(twoLines)
        assertEquals(195, c.width) // the top line decides; "em seguida" and its arrow are 32 px apart
        assertEquals(112, c.height) // 56 + 36, line gap 99 -> 16, 2 px around
        assertTrue(c.ink(2 + 30, 2)) // arrow where it was
        assertTrue(c.ink(2 + 115 + 5, 2 + 15)) // the distance keeps its 39 px from the arrow
        assertTrue(c.ink(2 + 131 + 32, 2 + 56 + 16)) // next arrow right after "seguida"
        assertFalse(c.ink(2 + 135, 2 + 56 + 16 + 10))
    }

    @Test fun aTightCardStaysAsItIs() {
        val one = Picture(20, 10, IntArray(200) { -1 })
        assertTrue(CarPlayTurnCardPolicy.compact(one) === one)
    }

    @Test fun theHudGetsTheMainLineStackedAndTheNextLineUnder() {
        val h = CarPlayTurnCardPolicy.stacked(twoLines)
        assertEquals(173, h.width) // "em seguida" + 12 + next arrow = 169, 2 px around
        assertEquals(147, h.height) // arrow 56 + 8 + distance 31 + 12 + next line 36, 2 px around
        assertTrue(h.ink(2 + (169 - 46) / 2, 2)) // arrow centred on top
        assertTrue(h.ink(2 + (169 - 76) / 2, 2 + 56 + 8)) // distance below it
        assertTrue(h.ink(2, 2 + 56 + 8 + 31 + 12 + 5)) // "em seguida"
        assertTrue(h.ink(2 + 131 + 12, 2 + 56 + 8 + 31 + 12)) // next arrow, 12 px after it
        assertFalse(h.ink(2 + 135, 2 + 56 + 8 + 31 + 12 + 10))
        assertEquals( // arrow, distance, next line: each sized on its own by the HUD
            listOf(Piece(63, 2, 46, 56), Piece(48, 66, 76, 31), Piece(2, 109, 169, 36)), h.pieces
        )
    }

    @Test fun aStreetUnderTheDistanceIsItsOwnPiece() {
        val w = 640
        val px = IntArray(w * 200)
        fun box(x: IntRange, y: IntRange) { for (r in y) for (c in x) px[r * w + c] = -1 }
        box(20..70, 20..80) // arrow
        box(110..180, 20..50) // distance
        box(110..600, 60..85) // a long street under it
        val h = CarPlayTurnCardPolicy.stacked(Picture(w, 200, px))
        assertEquals(listOf(51 to 61, 71 to 31, 491 to 26), h.pieces.map { it.width to it.height })
    }

    @Test fun oneLineIsJustStacked() {
        val one = Picture(80, 20, IntArray(80 * 20)).also { p ->
            for (r in 0 until 20) { for (c in 0..9) p.pixels[r * 80 + c] = -1; for (c in 50..79) p.pixels[r * 80 + c] = -1 }
        }
        val h = CarPlayTurnCardPolicy.stacked(one)
        assertEquals(34, h.width)
        assertEquals(20 + 8 + 20 + 4, h.height)
    }

    @Test fun gapsAreMeasuredNotRead() {
        assertEquals(listOf(0..2, 10..12), CarPlayTurnCardPolicy.runs(BooleanArray(13) { it < 3 || it >= 10 }, 5))
        assertEquals(listOf(0..12), CarPlayTurnCardPolicy.runs(BooleanArray(13) { it < 3 || it >= 10 }, 8))
        assertEquals(emptyList<IntRange>(), CarPlayTurnCardPolicy.runs(BooleanArray(4), 1))
    }
}
