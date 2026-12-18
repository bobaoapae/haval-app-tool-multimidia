package br.com.redesurftank.havalshisuku.projectors

import org.junit.Assert.assertEquals
import org.junit.Test

class ClusterCardFrostBlurTest {
    private fun blur(p: IntArray, w: Int, h: Int) {
        val m = ClusterCardFrost::class.java.declaredClasses.first { it.simpleName == "Companion" }
        val f = m.getDeclaredMethod("blur", IntArray::class.java, Int::class.java, Int::class.java)
        f.isAccessible = true
        f.invoke(ClusterCardFrost::class.java.getDeclaredField("Companion").apply { isAccessible = true }.get(null), p, w, h)
    }

    @Test fun flatStaysFlatAndOpaque() {
        val p = IntArray(12) { 0x00336699 }
        blur(p, 4, 3)
        p.forEach { assertEquals(0xff336699.toInt(), it) }
    }

    @Test fun aSpotSpreadsToItsNeighbours() {
        val p = IntArray(9) { 0 }.also { it[4] = 0x00900000 }
        blur(p, 3, 3)
        assertEquals(0x10, p[4] shr 16 and 0xff) // 0x90 / 9
        assertEquals(0x10, p[0] shr 16 and 0xff)
    }
}
