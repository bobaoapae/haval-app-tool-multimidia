package br.com.redesurftank.havalshisuku.projectors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefuelReadyAlertTest {
    private val before = "{Msg_IP_Notification_Important_001,Msg_IP_Notification_Important_007}"
    private val after =
        "{Msg_IP_Notification_Important_001,Msg_IP_Notification_Important_007,Msg_IP_Notification_Important_063}"

    @Test
    fun triggersWhenTheCarAddsTheRefuelId() {
        // The exact transition logged on the car on 2026-12-04 (second press).
        assertTrue(RefuelReadyAlert.isNewlyAdded(before, after))
        assertTrue(
            RefuelReadyAlert.isNewlyAdded(
                "Msg_IP_Notification_Important_001",
                "{Msg_IP_Notification_Important_001,Msg_IP_Notification_Important_063}"
            )
        )
    }

    @Test
    fun staysQuietWhileTheIdRemainsInTheHistory() {
        assertFalse(RefuelReadyAlert.isNewlyAdded(after, after))
        // Another warning arriving later must not re-show the popup.
        assertFalse(RefuelReadyAlert.isNewlyAdded(after, after.dropLast(1) + ",Msg_IP_Notification_Important_010}"))
    }

    @Test
    fun firstListSeenNeverTriggers() {
        assertFalse(RefuelReadyAlert.isNewlyAdded(null, after))
        assertFalse(RefuelReadyAlert.isNewlyAdded(before, null))
    }

    @Test
    fun matchesTheWholeIdOnly() {
        assertFalse(RefuelReadyAlert.hasRefuelId("{Msg_IP_Notification_Important_0630}"))
        assertFalse(RefuelReadyAlert.hasRefuelId("{Msg_IP_Notification_Important_06}"))
        assertTrue(RefuelReadyAlert.hasRefuelId(" { Msg_IP_Notification_Important_063 } "))
        assertFalse(RefuelReadyAlert.hasRefuelId(""))
    }

    @Test
    fun labelReadsInfoOnlyWhenTheRefuelAloneHoldsTheWarning() {
        assertEquals(RefuelReadyAlert.KIND_INFO, RefuelReadyAlert.warningKind(hasCanWarning = false, refuelInfoActive = true))
        // A real CAN warning at the same time keeps the red WARN.
        assertEquals(RefuelReadyAlert.KIND_WARN, RefuelReadyAlert.warningKind(hasCanWarning = true, refuelInfoActive = true))
        assertEquals(RefuelReadyAlert.KIND_WARN, RefuelReadyAlert.warningKind(hasCanWarning = true, refuelInfoActive = false))
        // Values the themes compare against.
        assertEquals("info", RefuelReadyAlert.KIND_INFO)
        assertEquals("warn", RefuelReadyAlert.KIND_WARN)
    }

    @Test
    fun readsThePercentageAsTheCarReportsIt() {
        assertEquals(100, RefuelReadyAlert.parsePercent("100"))
        assertEquals(40, RefuelReadyAlert.parsePercent(" 40.0 "))
        assertEquals(null, RefuelReadyAlert.parsePercent(null))
        assertEquals(null, RefuelReadyAlert.parsePercent(""))
        assertEquals(null, RefuelReadyAlert.parsePercent("NaN"))
        assertEquals(null, RefuelReadyAlert.parsePercent("abc"))
    }

    @Test
    fun aClimbingPercentageIsARelease() {
        assertTrue(RefuelReadyAlert.isReleasing(previous = null, current = 10))
        assertTrue(RefuelReadyAlert.isReleasing(previous = 0, current = 100))
        // Resting values, the relock and no reading are not.
        assertFalse(RefuelReadyAlert.isReleasing(previous = null, current = 0))
        assertFalse(RefuelReadyAlert.isReleasing(previous = null, current = 100))
        assertFalse(RefuelReadyAlert.isReleasing(previous = 100, current = 100))
        assertFalse(RefuelReadyAlert.isReleasing(previous = 100, current = 0))
        assertFalse(RefuelReadyAlert.isReleasing(previous = 0, current = null))
    }

    @Test
    fun endsFourSecondsAfterTheDoorUnlocks() {
        // 100 % at ~1 s (measured): the INFO holds until 4.5 s after that.
        assertFalse(RefuelReadyAlert.decide(elapsedMs = 1000, unlockedForMs = 0, anyReading = true))
        assertFalse(RefuelReadyAlert.decide(elapsedMs = 5400, unlockedForMs = 4400, anyReading = true))
        assertTrue(RefuelReadyAlert.decide(elapsedMs = 5500, unlockedForMs = 4500, anyReading = true))
    }

    @Test
    fun followsASlowRelease() {
        // Still releasing after 10 s: keep the INFO up.
        assertFalse(RefuelReadyAlert.decide(elapsedMs = 10_000, unlockedForMs = null, anyReading = true))
        assertTrue(RefuelReadyAlert.decide(elapsedMs = 14_500, unlockedForMs = 4500, anyReading = true))
    }

    @Test
    fun fallsBackWhenThePercentageCannotBeRead() {
        assertFalse(RefuelReadyAlert.decide(elapsedMs = 5499, unlockedForMs = null, anyReading = false))
        assertTrue(RefuelReadyAlert.decide(elapsedMs = 5500, unlockedForMs = null, anyReading = false))
    }

    @Test
    fun neverHoldsLongerThanTheCap() {
        assertTrue(RefuelReadyAlert.decide(elapsedMs = RefuelReadyAlert.MAX_MS, unlockedForMs = null, anyReading = true))
        assertTrue(RefuelReadyAlert.decide(elapsedMs = RefuelReadyAlert.MAX_MS, unlockedForMs = 0, anyReading = true))
    }
}
