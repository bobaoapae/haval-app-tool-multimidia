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
}
