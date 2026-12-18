package br.com.redesurftank.havalshisuku.models

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraViewTest {
    @Test
    fun buttonViewIsApplied() {
        assertEquals(CameraView.FRONT, CameraView.resolve(CameraView.FRONT, "3"))
        assertEquals(CameraView.SIDES, CameraView.resolve(CameraView.SIDES, "2"))
    }

    @Test
    fun carOpeningByItselfKeepsTheCarView() {
        // Owner, 2026-12-13: no button request = the car chose the view; never override it.
        assertEquals(CameraView.DEFAULT, CameraView.resolve(null, "3"))
        assertEquals(CameraView.DEFAULT, CameraView.resolve(null, "2"))
    }

    @Test
    fun buttonDefaultKeepsTheCarView() {
        assertEquals(CameraView.DEFAULT, CameraView.resolve(CameraView.DEFAULT, "3"))
    }

    @Test
    fun nothingInReverse() {
        assertEquals(CameraView.DEFAULT, CameraView.resolve(CameraView.SIDES, CameraView.GEAR_REVERSE))
        assertEquals(CameraView.DEFAULT, CameraView.resolve(CameraView.FRONT, "4"))
    }

    @Test
    fun keysRoundTripAndUnknownIsDefault() {
        CameraView.entries.forEach { assertEquals(it, CameraView.fromKey(it.key)) }
        assertEquals(CameraView.DEFAULT, CameraView.fromKey(null))
        assertEquals(CameraView.DEFAULT, CameraView.fromKey("bogus"))
    }

    @Test
    fun measuredSignalValues() {
        // Car, 2026-12-11/12: SEL 1..4 -> readback 9..12; side-by-side readback 20.
        assertEquals(listOf(1, 2, 3, 4), listOf(CameraView.FRONT, CameraView.REAR, CameraView.LEFT, CameraView.RIGHT).map { it.sel })
        assertEquals(listOf(9, 10, 11, 12, 20),
            listOf(CameraView.FRONT, CameraView.REAR, CameraView.LEFT, CameraView.RIGHT, CameraView.SIDES).map { it.indication })
    }

    @Test
    fun slotKeysAreDistinctPerButtonAndTap() {
        val keys = listOf(1, 2).flatMap { b -> listOf("SHORT", "DOUBLE", "LONG").map { CameraView.slotPrefKey(b, it) } }
        assertEquals(6, keys.toSet().size)
        assertEquals("steeringAvmView_b1_short", CameraView.slotPrefKey(1, "SHORT"))
    }
}
