package br.com.redesurftank.havalshisuku.projectors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenOnMaskHoldTest {

    @Test
    fun screenOnOnCardZeroHoldsUntilTheCap() {
        val deadline = ScreenOnMaskHold.deadlineAfterScreenOn(card = 0, nowMs = 1_000L)
        assertEquals(1_000L + ScreenOnMaskHold.MAX_HOLD_MS, deadline)
        assertTrue(ScreenOnMaskHold.isHolding(card = 0, deadlineMs = deadline, nowMs = 3_300L))
        assertFalse(ScreenOnMaskHold.isHolding(card = 0, deadlineMs = deadline, nowMs = deadline))
    }

    @Test
    fun cardLeavingZeroReleasesAtOnce() {
        val deadline = ScreenOnMaskHold.deadlineAfterScreenOn(card = 0, nowMs = 1_000L)
        assertFalse(ScreenOnMaskHold.isHolding(card = 1, deadlineMs = deadline, nowMs = 1_500L))
    }

    @Test
    fun screenOnPastCardZeroDoesNotHold() {
        assertEquals(0L, ScreenOnMaskHold.deadlineAfterScreenOn(card = 3, nowMs = 1_000L))
        assertFalse(ScreenOnMaskHold.isHolding(card = 0, deadlineMs = 0L, nowMs = 1_000L))
    }
}
