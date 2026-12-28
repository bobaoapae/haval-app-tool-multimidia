package br.com.redesurftank.havalshisuku.projectors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarStartHoldTest {
    private val hold = CarStartHoldState()

    @Test
    fun startHoldsForThreeSeconds() {
        hold.onScreen(false, 500_000L)
        assertTrue(hold.onScreen(true, 600_000L))
        assertEquals(3_000L, hold.remainingMs(true, 600_000L))
        assertEquals(1L, hold.remainingMs(true, 602_999L))
        assertEquals(0L, hold.remainingMs(true, 603_000L))
    }

    @Test
    fun repeatedOnStatesDoNotExtendIt() {
        hold.onScreen(false, 500_000L)
        hold.onScreen(true, 600_000L)
        assertFalse(hold.onScreen(true, 602_000L))
        assertEquals(0L, hold.remainingMs(true, 603_000L))
    }

    @Test
    fun aLateCachedOffReadingDoesNotRestartIt() {
        hold.onScreen(false, 500_000L)
        hold.onScreen(true, 600_000L)
        assertEquals(2_900L, hold.remainingMs(false, 600_100L))
        assertEquals(0L, hold.remainingMs(true, 603_000L))
    }

    @Test
    fun screenOffClearsItAndTheNextStartHoldsAgain() {
        hold.onScreen(false, 500_000L)
        hold.onScreen(true, 600_000L)
        hold.onScreen(false, 601_000L)
        assertEquals(0L, hold.remainingMs(false, 601_000L))
        assertTrue(hold.onScreen(true, 700_000L))
        assertEquals(3_000L, hold.remainingMs(true, 700_000L))
    }

    @Test
    fun bootWithTheScreenAlreadyOnHoldsOnceFromTheFirstReading() {
        assertEquals(3_000L, hold.remainingMs(true, 17_000L))
        assertFalse(hold.onScreen(true, 19_000L))
        assertEquals(0L, hold.remainingMs(true, 20_000L))
    }

    @Test
    fun appRestartOnADriveDoesNotHold() {
        assertEquals(0L, hold.remainingMs(true, 900_000L))
        assertFalse(hold.onScreen(true, 901_000L))
        assertEquals(0L, hold.remainingMs(true, 901_000L))
    }
}
