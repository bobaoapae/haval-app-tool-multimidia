package br.com.redesurftank.havalshisuku.navigation

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPlayClusterStreamProtocolTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    /** The avcC the iPhone sent on the car (2026-11-30), after width and height. */
    private val config = hex("00 00 07 80 00 00 02 d0 " +
        "01 64 00 2a ff e1 00 14 27 64 00 2a ac 13 14 50 1e 01 6e 9b 80 80 83 03 68 22 11 96 01 00 04 28 ee 3c b0 02 00 00 00")

    @Test fun parsesTheRealConfig() {
        val c = CarPlayClusterStreamProtocol.config(config, config.size)!!
        assertEquals(1920, c.width)
        assertEquals(720, c.height)
        assertEquals(4, c.nalLength)
        assertEquals(4 + 0x14, c.sps.size)
        assertEquals(0x27, c.sps[4].toInt())
        assertArrayEquals(hex("00 00 00 01 28 ee 3c b0"), c.pps)
    }

    @Test fun repeatedConfigIsTheSameAndAnotherLevelIsNot() {
        val a = CarPlayClusterStreamProtocol.config(config, config.size)!!
        assertTrue(a.sameAs(CarPlayClusterStreamProtocol.config(config.clone(), config.size)))
        val other = config.clone().also { it[8 + 3] = 0x29; it[8 + 8 + 3] = 0x29 }
        assertFalse(a.sameAs(CarPlayClusterStreamProtocol.config(other, other.size)))
        assertFalse(a.sameAs(null))
    }

    @Test fun truncatedOrAbsurdConfigsAreRefused() {
        for (n in 0 until config.size - 4) CarPlayClusterStreamProtocol.config(config, n)?.let {
            assertTrue("length $n", it.pps.isNotEmpty() && it.sps.isNotEmpty())
        }
        assertNull(CarPlayClusterStreamProtocol.config(config, 20))
        val huge = config.clone().also { it[0] = 0x7f }
        assertNull(CarPlayClusterStreamProtocol.config(huge, huge.size))
    }

    @Test fun headerChecksMagicTypeAndLength() {
        assertEquals(CarPlayClusterStreamProtocol.Header(2, 258), CarPlayClusterStreamProtocol.header(hex("49 43 50 4d 00 00 00 02 00 00 01 02")))
        assertNull(CarPlayClusterStreamProtocol.header(hex("49 43 50 4e 00 00 00 02 00 00 01 02")))
        assertNull(CarPlayClusterStreamProtocol.header(hex("49 43 50 4d 00 00 00 09 00 00 01 02")))
        assertNull(CarPlayClusterStreamProtocol.header(hex("49 43 50 4d 00 00 00 02 7f 00 01 02")))
        assertNull(CarPlayClusterStreamProtocol.header(hex("49 43 50 4d 00 00 00 02 ff 00 01 02")))
    }

    @Test fun rewritesNalLengthsInPlace() {
        val b = hex("aa bb 00 00 00 02 25 b8 00 00 00 03 21 e0 04")
        val types = mutableListOf<Int>()
        assertTrue(CarPlayClusterStreamProtocol.toAnnexB(b, 2, b.size - 2, 4) { types += it })
        assertEquals(listOf(5, 1), types)
        assertArrayEquals(hex("aa bb 00 00 00 01 25 b8 00 00 00 01 21 e0 04"), b)
    }

    @Test fun malformedFramesAreRefused() {
        assertFalse(CarPlayClusterStreamProtocol.toAnnexB(hex("00 00 00 09 25 b8"), 0, 6, 4))
        assertFalse(CarPlayClusterStreamProtocol.toAnnexB(hex("00 00 00 00 25"), 0, 5, 4))
        assertFalse(CarPlayClusterStreamProtocol.toAnnexB(hex("ff ff ff ff 25"), 0, 5, 4))
        assertFalse(CarPlayClusterStreamProtocol.toAnnexB(hex("00 00 00 01"), 0, 4, 4))
        assertFalse(CarPlayClusterStreamProtocol.toAnnexB(hex("00 02 25 b8"), 0, 4, 2))
    }

    @Test fun timestampIsBigEndian64() {
        assertEquals(4294967298L, CarPlayClusterStreamProtocol.int64(hex("00 00 00 01 00 00 00 02"), 0))
        assertEquals(0xffffffffL, CarPlayClusterStreamProtocol.int64(hex("00 00 00 00 ff ff ff ff"), 0))
        assertNotNull(CarPlayClusterStreamProtocol.SOCKET_NAME)
    }
}
