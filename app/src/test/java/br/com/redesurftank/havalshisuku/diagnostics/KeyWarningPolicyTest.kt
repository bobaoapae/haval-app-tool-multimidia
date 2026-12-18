package br.com.redesurftank.havalshisuku.diagnostics

import br.com.redesurftank.havalshisuku.diagnostics.KeyWarningPolicy.Phase
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyWarningPolicyTest {
    private val policy = KeyWarningPolicy()

    private fun step(ms: Long, ready: Boolean?, speed: Double?, warningMs: Long?,
                     clearMs: Long? = null, activityMs: Long = 0) =
        policy.update(ms * 1_000_000L, ready, speed, warningMs?.times(1_000_000L),
            clearMs?.times(1_000_000L), activityMs * 1_000_000L)

    @Test fun twoMissedCyclesEndTheWarningAndAFresh403CanReopenIt() {
        step(100, true, 7.0, 100, activityMs = 100)
        assertEquals(Phase.URGENT, step(600, true, 7.0, 100, activityMs = 500))
        // 65535 occurs between pulses with the key still outside.
        assertEquals(Phase.URGENT, step(3100, true, 7.0, 100, 3100, 3000))
        assertEquals(Phase.URGENT, step(5700, true, 7.0, 5700, 3100, 5600))
        assertEquals(Phase.URGENT, step(16_999, true, 0.0, 5700, 8700, 16_900))
        assertEquals(Phase.IDLE, step(17_000, true, 0.0, 5700, 8700, 16_900))
        assertEquals("oem_warning_quiet", policy.endReason)
        assertEquals(Phase.IDLE, step(17_100, true, 7.0, 5700, 8700, 17_000))
        assertEquals(Phase.URGENT, step(17_600, true, 7.0, 17_600, 8700, 17_500))
    }

    @Test fun staleGaugeOrMissingWarningStreamDoesNotDismiss() {
        step(100, true, 7.0, 100, activityMs = 100)
        assertEquals(Phase.URGENT, step(600, true, 7.0, 100, activityMs = 500))
        assertEquals(Phase.URGENT, step(12_000, true, 7.0, 100, 3100, 8000))
        assertEquals(Phase.URGENT, step(12_100, true, 7.0, null, null, 12_100))
        assertEquals(Phase.URGENT, step(12_200, true, 7.0, 100, 3100, 12_200))
        assertEquals(Phase.URGENT, step(24_000, true, 7.0, 12_500, 3100, 24_000))
    }

    @Test fun staysSilentAtRestAndWarnsAfterSustainedMovement() {
        assertEquals(Phase.IDLE, step(0, true, 0.0, null))
        assertEquals(Phase.IDLE, step(100, true, 0.0, 100))
        assertEquals(Phase.IDLE, step(200, true, 4.0, 100))
        assertEquals(Phase.IDLE, step(699, true, 4.0, 100))
        assertEquals(Phase.URGENT, step(700, true, 4.0, 100))
        assertEquals(Phase.URGENT, step(1000, true, 20.0, 1000))
    }

    @Test fun cannotEscalateFromUnknownSpeedOrAnExpiredWarning() {
        assertEquals(Phase.IDLE, step(100, true, null, 100))
        assertEquals(Phase.IDLE, step(9000, true, 4.0, 100))
        assertEquals(Phase.IDLE, step(9500, true, 4.0, 100))
        assertEquals(Phase.URGENT, step(9700, true, 4.0, 9700))
    }

    @Test fun unknownReadyAndSpeedBreakMovementContinuity() {
        assertEquals(Phase.IDLE, step(100, null, 0.0, 100))
        assertEquals(Phase.IDLE, step(200, true, 4.0, 100))
        assertEquals(Phase.IDLE, step(400, true, null, 100))
        assertEquals(Phase.IDLE, step(500, true, 4.0, 100))
        assertEquals(Phase.IDLE, step(900, null, 4.0, 100))
        assertEquals(Phase.IDLE, step(1000, true, 4.0, 100))
        assertEquals(Phase.URGENT, step(1500, true, 4.0, 100))
    }

    @Test fun alertSurvivesMissingWarningUntilReadyConfirmsNewCycle() {
        assertEquals(Phase.IDLE, step(100, true, 0.0, 100))
        assertEquals(Phase.IDLE, step(200, true, 10.0, 100))
        assertEquals(Phase.URGENT, step(700, true, 10.0, 100))
        assertEquals(Phase.URGENT, step(12000, null, null, null))
        assertEquals(Phase.IDLE, step(12100, false, 0.0, 100))
        assertEquals(Phase.IDLE, step(12200, true, 0.0, 12000))
        assertEquals(Phase.IDLE, step(12300, true, 0.0, 12300))
        assertEquals(Phase.IDLE, step(12400, true, 3.0, 12300))
        assertEquals(Phase.IDLE, step(12900, true, 3.0, 12300))
    }
}
