package br.com.redesurftank.havalshisuku.projectors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarWarningCardTrackerTest {
    private val t = CarWarningCardTracker()
    private fun card(v: Int, now: Long = LIVE) = t.onCard(v, now)
    private fun ids(vararg v: Int, now: Long = LIVE) = t.onIds(v, now)

    /** The car recording of 2026-12-14 18:26: door, BACK, door, BACK, fuel door. */
    @Test
    fun recordedSequenceGivesTheRealChangesOnly() {
        val states = mutableListOf<Boolean?>()
        fun shown() { states += t.state }

        card(1); ids(51, 57, NONE); shown()
        card(0); shown() // door closed, card stays
        card(0); ids(51, 57, NONE); shown() // BACK
        card(1); ids(51, 57, NONE); shown()
        card(0); ids(51, 57, NONE); shown() // BACK
        card(0); shown() // door closed
        card(1); ids(51, 57, NONE, 120); shown() // fuel door
        repeat(9) { card(0) }; shown() // unlock %
        card(1); assertEquals(listOf(402), ids(51, 57, NONE, 120, 402)!!.newIds); shown()
        card(0); ids(51, 57, NONE, 120, 402); shown() // closed by itself

        assertEquals(listOf(true, true, false, true, false, false, true, true, true, false), states)
    }

    @Test
    fun unknownUntilTheCarSaysSomething() {
        assertNull(t.state)
        assertNull(card(0))
        assertNull(t.state)
    }

    @Test
    fun repeatedStateIsNotAChange() {
        card(1); ids(51)
        card(1)
        assertNull(ids(51))
    }

    @Test
    fun replayedOneIsTrueInEitherOrder() {
        t.onRegistered(0)
        card(1, now = 5)
        assertEquals(true, ids(51, NONE, now = 6)!!.visible)

        val other = CarWarningCardTracker()
        other.onRegistered(0)
        other.onIds(intArrayOf(51, NONE), 5)
        assertEquals(true, other.onCard(1, 6)!!.visible)
    }

    @Test
    fun replayedZeroIsOnlyBelievedToHideNothing() {
        // Cleared at least once: the 0 may be a detail update, so it stays unknown.
        t.onRegistered(0)
        card(0, now = 5); ids(51, NONE, now = 6)
        assertNull(t.state)

        // Warnings but never a clear: the card is still up.
        val other = CarWarningCardTracker()
        other.onRegistered(0)
        other.onCard(0, 5); other.onIds(intArrayOf(51, 57), 6)
        assertEquals(true, other.state)
    }

    @Test
    fun reRegisteringKeepsAKnownState() {
        card(1); ids(51)
        card(0) // door closed
        t.onRegistered(LIVE)
        ids(51, NONE, now = LIVE + 1); card(0, now = LIVE + 2)
        assertEquals(true, t.state)
        // Live again right after the replay, still inside its time limit.
        card(0, now = LIVE + 3); ids(51, NONE, now = LIVE + 4)
        assertEquals(false, t.state)
    }

    @Test
    fun emptyReplayDoesNotSwallowLaterMessages() {
        t.onRegistered(0)
        card(1, now = 10_000); ids(51, now = 10_000)
        assertEquals(true, t.state)
    }

    @Test
    fun losingTheServiceGoesBackToUnknown() {
        card(1); ids(51)
        assertNull(t.onServiceLost()!!.visible)
        assertNull(t.state)
        assertNull(t.onServiceLost())
    }

    private companion object {
        const val NONE = CarWarningCardTracker.NO_WARNING_ID
        const val LIVE = 100_000L
    }
}
