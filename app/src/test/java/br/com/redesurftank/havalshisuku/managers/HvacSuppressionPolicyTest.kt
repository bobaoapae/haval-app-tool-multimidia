package br.com.redesurftank.havalshisuku.managers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HvacSuppressionPolicyTest {

    // --- the lease --------------------------------------------------------

    @Test
    fun noHoldersMeansNoSuppression() {
        assertFalse(HvacSuppressionPolicy.leaseHeld(emptySet()))
    }

    @Test
    fun anyHolderSuppresses() {
        assertTrue(HvacSuppressionPolicy.leaseHeld(setOf("viewer")))
        assertTrue(HvacSuppressionPolicy.leaseHeld(setOf("user_hide_screen")))
        assertTrue(HvacSuppressionPolicy.leaseHeld(setOf("viewer", "user_hide_screen")))
    }

    /** The viewer leaving must not hand the screen back while the user's option still holds. */
    @Test
    fun theUserOptionOutlivesTheViewer() {
        val held = HvacSuppressionPolicy.leaseHeld(setOf("user_hide_screen"))
        assertEquals(
            HvacSuppressionPolicy.Action.NONE,
            HvacSuppressionPolicy.decide(leaseHeld = held, markerSet = true)
        )
    }

    // --- the decision -----------------------------------------------------

    @Test
    fun takingTheLeaseDisablesTheOemApp() {
        assertEquals(
            HvacSuppressionPolicy.Action.DISABLE,
            HvacSuppressionPolicy.decide(leaseHeld = true, markerSet = false)
        )
    }

    @Test
    fun droppingTheLeaseGivesTheOemAppBack() {
        assertEquals(
            HvacSuppressionPolicy.Action.ENABLE,
            HvacSuppressionPolicy.decide(leaseHeld = false, markerSet = true)
        )
    }

    @Test
    fun aMatchingStateIsLeftAlone() {
        assertEquals(
            HvacSuppressionPolicy.Action.NONE,
            HvacSuppressionPolicy.decide(leaseHeld = true, markerSet = true)
        )
        assertEquals(
            HvacSuppressionPolicy.Action.NONE,
            HvacSuppressionPolicy.decide(leaseHeld = false, markerSet = false)
        )
    }

    /**
     * The case this whole object exists for: Impulse died holding the lease, or the car rebooted
     * with the OEM app disabled (`pm disable-user` persists). At the next reconcile nothing holds a
     * lease and the marker is still set, so the app must come back.
     */
    @Test
    fun aCrashOrRebootIsRecoveredOnReconcile() {
        val holdersAfterRestart = emptySet<String>()
        val held = HvacSuppressionPolicy.leaseHeld(holdersAfterRestart)
        assertEquals(
            HvacSuppressionPolicy.Action.ENABLE,
            HvacSuppressionPolicy.decide(leaseHeld = held, markerSet = true)
        )
    }

    /** Switching the user's option off with no viewer bound hands the car's popup back. */
    @Test
    fun droppingTheLastHolderReleases() {
        val held = HvacSuppressionPolicy.leaseHeld(emptySet())
        assertEquals(
            HvacSuppressionPolicy.Action.ENABLE,
            HvacSuppressionPolicy.decide(leaseHeld = held, markerSet = true)
        )
    }

    // --- power cycle ------------------------------------------------------

    /** The disable survives a reboot, so the car must sleep with its own A/C app enabled. */
    @Test
    fun theOemAppComesBackWhenTheMainScreenGoesOff() {
        val holders = setOf("viewer", "user_hide_screen")
        assertTrue(HvacSuppressionPolicy.heldOff(holders, mainScreenOff = false))
        assertFalse(HvacSuppressionPolicy.heldOff(holders, mainScreenOff = true))
        assertEquals(
            HvacSuppressionPolicy.Action.ENABLE,
            HvacSuppressionPolicy.decide(HvacSuppressionPolicy.heldOff(holders, true), markerSet = true)
        )
    }

    @Test
    fun theUserOptionWaitsForOurControlsWhenTheCarStarts() {
        val deadline = HvacSuppressionPolicy.waitDeadlineAtStart(13_000L)
        assertEquals(73_000L, deadline)
        assertFalse(HvacSuppressionPolicy.userOptionApplies(true, false, 20_000L, deadline))
        assertTrue(HvacSuppressionPolicy.userOptionApplies(true, true, 20_000L, deadline))
        assertTrue(HvacSuppressionPolicy.userOptionApplies(true, false, 73_000L, deadline))
        assertFalse(HvacSuppressionPolicy.userOptionApplies(false, true, 80_000L, deadline))
    }

    @Test
    fun aRestartMidDriveDoesNotWait() {
        val deadline = HvacSuppressionPolicy.waitDeadlineAtStart(2_000_000L)
        assertTrue(HvacSuppressionPolicy.userOptionApplies(true, false, 2_000_000L, deadline))
    }

    // --- the OEM window ----------------------------------------------------

    /** The viewer's OEM button: every holder, the user's option included, steps aside. */
    @Test
    fun anOemWindowLetsTheCarsAppThroughWhateverHolds() {
        val holders = setOf("viewer", "user_hide_screen")
        assertTrue(HvacSuppressionPolicy.heldOff(holders, mainScreenOff = false))
        assertFalse(HvacSuppressionPolicy.heldOff(holders, mainScreenOff = false, oemWindowOpen = true))
        assertEquals(
            HvacSuppressionPolicy.Action.ENABLE,
            HvacSuppressionPolicy.decide(
                HvacSuppressionPolicy.heldOff(holders, false, oemWindowOpen = true), markerSet = true
            )
        )
    }

    /** When the window closes the same holders suppress again, and the marker says to disable. */
    @Test
    fun theSuppressionResumesWhenTheWindowCloses() {
        val holders = setOf("user_hide_screen")
        assertEquals(
            HvacSuppressionPolicy.Action.DISABLE,
            HvacSuppressionPolicy.decide(
                HvacSuppressionPolicy.heldOff(holders, false, oemWindowOpen = false), markerSet = false
            )
        )
    }

    @Test
    fun theWindowClosesWhenTheDriverLeavesTheCarsApp() {
        val oem = "com.beantechs.hvac"
        assertTrue(HvacSuppressionPolicy.leftOemApp(true, "com.beantechs.mediacenter", oem))
        assertTrue(HvacSuppressionPolicy.leftOemApp(true, "com.havalh6.viewer", oem))
    }

    /** The viewer launching the A/C app, and the bars around it, must not close the window early. */
    @Test
    fun theWindowStaysOpenUntilTheCarsAppHasShown() {
        val oem = "com.beantechs.hvac"
        assertFalse(HvacSuppressionPolicy.leftOemApp(false, "com.havalh6.viewer", oem))
        assertFalse(HvacSuppressionPolicy.leftOemApp(true, oem, oem))
        assertFalse(HvacSuppressionPolicy.leftOemApp(true, "com.android.systemui", oem))
        assertFalse(HvacSuppressionPolicy.leftOemApp(true, "br.com.redesurftank.havalshisuku", oem))
    }

    @Test
    fun aWindowWithNoHoldersChangesNothing() {
        assertFalse(HvacSuppressionPolicy.heldOff(emptySet(), false, oemWindowOpen = true))
        assertTrue(HvacSuppressionPolicy.OEM_WINDOW_MS in 30_000L..120_000L)
    }
}
