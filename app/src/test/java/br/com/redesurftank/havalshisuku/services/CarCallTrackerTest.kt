package br.com.redesurftank.havalshisuku.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CarCallTrackerTest {
    private val ended = mutableListOf<Pair<String, Int>>()
    private val tracker = CarCallTracker { address, index -> ended += address to index }

    private fun call(state: Int, index: Int = 1, name: String = "Ana", number: String = "5550100",
                     created: Long = 0L, address: String = "phone") =
            CarCallItem(address, index, name, number, state, false, false, created)

    private fun update(now: Long, vararg calls: CarCallItem) = tracker.update("phone", calls.toList(), now)

    @Test fun incomingCallRingsThenRunsFromTheAnswer() {
        val ringing = update(1_000, call(CarCallItem.STATE_INCOMING))
        assertEquals("ringing", ringing.state)
        assertEquals("Ana", ringing.name)
        assertEquals("5550100", ringing.number)
        assertNull(ringing.startElapsedMs)
        assertNull(ringing.hangup)

        val active = update(9_000, call(CarCallItem.STATE_ACTIVE, created = 1_000))
        assertEquals("active", active.state)
        assertEquals(9_000L, active.startElapsedMs)
        assertNotNull(active.hangup)
    }

    @Test fun outgoingCallHasNoRunningTimeUntilAnswered() {
        for (state in listOf(CarCallItem.STATE_DIALING, CarCallItem.STATE_ALERTING)) {
            val dialing = update(1_000, call(state))
            assertEquals("active", dialing.state)
            assertNull(dialing.startElapsedMs)
            assertNotNull(dialing.hangup)
        }
        assertEquals(5_000L, update(5_000, call(CarCallItem.STATE_ACTIVE, created = 1_000)).startElapsedMs)
    }

    @Test fun callJoinedMidwayUsesTheCarsTime() {
        assertEquals(2_000L, update(60_000, call(CarCallItem.STATE_ACTIVE, created = 2_000)).startElapsedMs)
    }

    @Test fun missingOrFutureCreationTimeFallsBackToNow() {
        assertEquals(500L, update(500, call(CarCallItem.STATE_ACTIVE)).startElapsedMs)
        tracker.clear()
        assertEquals(500L, update(500, call(CarCallItem.STATE_ACTIVE, created = 900)).startElapsedMs)
    }

    @Test fun repeatedListsKeepTheSameSnapshot() {
        val first = update(5_000, call(CarCallItem.STATE_ACTIVE, created = 1_000))
        assertSame(first, update(7_000, call(CarCallItem.STATE_ACTIVE, created = 1_000)))
        assertSame(first, update(9_000, call(CarCallItem.STATE_HELD, created = 1_000)))
    }

    @Test fun callEndsOnTerminatedEmptyListAndClear() {
        update(1_000, call(CarCallItem.STATE_ACTIVE))
        assertEquals("idle", update(2_000, call(CarCallItem.STATE_TERMINATED)).state)
        update(3_000, call(CarCallItem.STATE_ACTIVE))
        assertEquals("idle", update(4_000).state)
        update(5_000, call(CarCallItem.STATE_ACTIVE))
        assertEquals("idle", tracker.clear().state)
        assertNull(tracker.selected)
    }

    @Test fun nextCallWithTheSameIndexStartsItsOwnClock() {
        update(1_000, call(CarCallItem.STATE_ACTIVE))
        update(2_000, call(CarCallItem.STATE_TERMINATED))
        assertEquals(8_000L, update(8_000, call(CarCallItem.STATE_ACTIVE)).startElapsedMs)
    }

    @Test fun waitingCallIsShownAndTheFirstOneComesBack() {
        val active = call(CarCallItem.STATE_ACTIVE, 1)
        update(1_000, active)
        val waiting = update(5_000, active, call(CarCallItem.STATE_WAITING, 2, "Rui"))
        assertEquals("ringing", waiting.state)
        assertEquals("Rui", waiting.name)
        val back = update(6_000, active)
        assertEquals("Ana", back.name)
        assertEquals(1_000L, back.startElapsedMs)
    }

    @Test fun hangUpEndsTheShownCall() {
        val shown = update(1_000, call(CarCallItem.STATE_HELD, 1), call(CarCallItem.STATE_ACTIVE, 2))
        shown.hangup!!.invoke()
        assertEquals(listOf("phone" to 2), ended)
    }

    @Test fun appCallHasNoNameOrNumber() {
        for (number in listOf("", "0", "000")) {
            tracker.clear()
            val shown = update(1_000, call(CarCallItem.STATE_ACTIVE, name = "", number = number))
            assertEquals("active", shown.state)
            assertEquals("", shown.name)
            assertEquals("", shown.number)
        }
    }

    @Test fun nameThatRepeatsTheNumberIsDropped() {
        val shown = update(1_000, call(CarCallItem.STATE_ACTIVE, name = "5550100"))
        assertEquals("", shown.name)
        assertEquals("5550100", shown.number)
    }

    @Test fun secondPhoneDoesNotEndTheFirstOnesCall() {
        update(1_000, call(CarCallItem.STATE_ACTIVE))
        assertEquals("active", tracker.update("other", emptyList(), 2_000).state)
    }

    @Test fun unknownStateIsNoCall() {
        assertEquals("idle", update(1_000, call(42)).state)
    }

    @Test fun carItemIsReadInParcelOrder() {
        val values = ArrayDeque<Any?>(listOf(
                "AA:BB", 3, " Ana ", "5550100", 0, "", 0, null, 4, 1, "", "", "", "", "", 1, 0, 77L))
        val item = CarCallItem.read(object : CarCallItem.Reader {
            override fun readInt() = values.removeFirst() as Int
            override fun readLong() = values.removeFirst() as Long
            override fun readString() = values.removeFirst() as String?
        })
        assertEquals(CarCallItem("AA:BB", 3, "Ana", "5550100", 4, true, true, 77L), item)
        assertTrue(values.isEmpty())
        assertTrue(item.ringing)
    }

    @Test fun carCallWinsAndNotificationIsTheFallback() {
        val car = PhoneCallSnapshot("active", "car", "", 1L)
        val note = PhoneCallSnapshot("ringing", "note", "", null)
        val idle = PhoneCallSnapshot.idle
        assertSame(car, PhoneCallSnapshot.select(car, note))
        assertSame(note, PhoneCallSnapshot.select(idle, note))
        assertSame(note, PhoneCallSnapshot.select(null, note))
        assertSame(idle, PhoneCallSnapshot.select(idle, null))
        assertNull(PhoneCallSnapshot.select(null, null))
    }

    @Test fun pausedAppDoesNotReplaceAPlayingOne() {
        fun keeps(current: String?, playing: Boolean, candidatePlaying: Boolean) =
                BottomBarNotificationListenerService.keepsCurrentMedia(current, playing, "b", candidatePlaying)
        assertTrue(keeps("a", true, false))
        assertFalse(keeps("a", true, true))
        assertFalse(keeps("a", false, false))
        assertFalse(keeps("b", true, false))
        assertFalse(keeps(null, true, false))
    }
}
