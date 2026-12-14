package br.com.redesurftank.havalshisuku.navigation

import br.com.redesurftank.havalshisuku.navigation.CarPlayTurnCardPolicy.Inputs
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
}
