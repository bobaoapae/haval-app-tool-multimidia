package br.com.redesurftank.havalshisuku.navigation

import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry
import br.com.redesurftank.havalshisuku.hud.HudOverlayModel
import org.junit.Assert.*
import org.junit.Test

class CarPlayHudPolicyTest {
    private fun raw(state: Int = 1) = RawCarPlayGuidance(32, "150", 2, "Via de teste", "2,2", 0,
        480, state, 0, 0, -96)

    private fun enabledPolicy() = CarPlayHudPolicy().apply {
        begin("capture")
        connect("capture", 1)
        setEnabled(true)
        onAndroidAutoAvailability(false, 100)
        onPassiveAndroidAutoAvailability(false, 100)
    }

    @Test fun defaultIsDisabledAndRequiresCapture() {
        val policy = CarPlayHudPolicy()
        policy.setEnabled(true)
        assertFalse(policy.enabled)
        policy.onCarPlay("capture", 1, raw(), 100)
        assertFalse(policy.snapshot(100).active)
        policy.begin("capture")
        policy.connect("capture", 1)
        policy.onCarPlay("capture", 1, raw(), 100)
        assertFalse(policy.snapshot(100).active)
    }

    @Test fun combinedTestCanEnableHudAtomicallyAtCaptureStart() {
        val policy = CarPlayHudPolicy()
        policy.begin("capture", enableImmediately = true)
        assertTrue(policy.enabled)
        policy.connect("capture", 1)
        policy.onCarPlay("capture", 1, raw(), 100)
        // No Android Auto evidence needed: the HUD referee decides between sources.
        assertTrue(policy.snapshot(100).active)
        policy.end("capture")
        assertFalse(policy.enabled)
        assertFalse(policy.snapshot(101).active)
    }

    @Test fun activeCarPlayMapsTheManeuverAndTripFigures() {
        // Fixture: maneuver 32 = iAP2 roundabout exit 5, 150 m, 2,2 km and 480 s remaining.
        val directions = CarPlayHudPolicy.textDirections(raw())
        assertTrue(directions.active)
        assertEquals("Via de teste", directions.street)
        assertEquals("150 m", directions.distance)
        assertEquals("ROUNDABOUT", directions.turn)
        assertEquals(5, directions.exitNumber)
        assertNull(directions.turnId)
        assertEquals(150, directions.distanceM)
        assertEquals(2200, directions.remainingM)
        assertEquals(480, directions.remainingS)
        assertEquals("", directions.eta)
        assertEquals("", directions.nextStreet)
        assertTrue(directions.lanes.isEmpty())
        assertNull(directions.turnAngle)
        assertEquals("TURN_LEFT", CarPlayHudPolicy.textDirections(raw().copy(mManeuverType = 1)).turn)
        assertEquals("DEPART", CarPlayHudPolicy.textDirections(raw(6).copy(mManeuverType = 11)).turn)
        assertEquals("SLIGHT_RIGHT", CarPlayHudPolicy.textDirections(raw().copy(mManeuverType = 50)).turn)
    }

    @Test fun unknownManeuverStaysTextOnlyWithoutInventingAAFields() {
        val directions = CarPlayHudPolicy.textDirections(raw().copy(mManeuverType = 999,
            mDistanceRemainingDisplayStr = null, mTimeRemainingToDestination = 0))
        assertTrue(directions.active)
        assertEquals("", directions.turn)
        assertNull(directions.turnId)
        assertNull(directions.remainingM)
        assertNull(directions.remainingS)
        assertEquals("", directions.eta)
        assertEquals("", directions.nextStreet)
        assertTrue(directions.lanes.isEmpty())
        assertNull(directions.turnAngle)
        assertNull(directions.exitNumber)
        val tbt = requireNotNull(HudOverlayModel.tbtFor(directions, HudOverlayModel.Config(layout = HudOverlayModel.Layout.AR)))
        assertEquals("", tbt.icon)
        assertNull(tbt.arAngle)
        assertNull(tbt.guideAngle)
    }

    @Test fun inactivePendingReroutingUnknownAndNullNeverProduceGuidance() {
        for (state in listOf(0, 2, 3, 4, 5, -1, 999)) {
            assertFalse(CarPlayHudPolicy.textDirections(raw(state)).active)
        }
        assertFalse(CarPlayHudPolicy.textDirections(null).active)
    }

    @Test fun proceedToRouteWithACompleteManeuverIsGuidance() {
        // Car 11-27 07:45: Apple Maps, parked off the route after Go: state 6, maneuver 11,
        // meters, distance and road present.
        val directions = CarPlayHudPolicy.textDirections(raw(6))
        assertTrue(directions.active)
        assertEquals(CarPlayHudPolicy.textDirections(raw(1)).street, directions.street)
        assertEquals(CarPlayHudPolicy.textDirections(raw(1)).distance, directions.distance)
        // Still never without the road; without the distance it is a route with no distance.
        assertFalse(CarPlayHudPolicy.textDirections(raw(6).copy(mAfterManeuverRoadName = "")).active)
        assertTrue(CarPlayHudPolicy.textDirections(raw(6).copy(mDistanceBetweenManeuverDisplayStr = null)).active)
    }

    @Test fun arrivalWithStaleRoadAndDistanceStillClearsGuidance() {
        val policy = enabledPolicy()
        policy.onCarPlay("capture", 1, raw(), 100)
        assertTrue(policy.snapshot(100).active)
        policy.onCarPlay("capture", 1, raw(2), 101)
        assertFalse(policy.snapshot(101).active)
    }

    @Test fun missingRoadFailsClosed() {
        for (value in listOf(raw().copy(mAfterManeuverRoadName = " "), raw().copy(mAfterManeuverRoadName = null))) {
            assertFalse(CarPlayHudPolicy.textDirections(value).active)
        }
    }

    @Test fun roadAndManeuverWithoutDistanceIsARouteWithNoDistance() {
        // Google Maps (reported 12-08): road and maneuver, no distance. A missing value or an
        // unknown unit both publish the route without a distance, never a guessed one.
        for (value in listOf(raw().copy(mDistanceBetweenManeuverDisplayStr = null),
            raw().copy(mDistanceBetweenManeuverDisplayStr = " "),
            raw().copy(mDistanceBetweenManeuverDisplayUnits = 999),
            raw().copy(mDistanceBetweenManeuverDisplayUnits = 1))) {
            val directions = CarPlayHudPolicy.textDirections(value)
            assertTrue(directions.active)
            assertEquals("Via de teste", directions.street)
            assertEquals("", directions.distance)
            assertNull(directions.distanceM)
            assertEquals("ROUNDABOUT", directions.turn)
            assertEquals(5, directions.exitNumber)
        }
        // An unmapped maneuver with no distance stays a text-only route.
        val textOnly = CarPlayHudPolicy.textDirections(raw().copy(mDistanceBetweenManeuverDisplayStr = null, mManeuverType = 999))
        assertTrue(textOnly.active)
        assertEquals("", textOnly.turn)
        assertNull(textOnly.distanceM)
    }

    @Test fun kilometersPreserveLocalizedDisplayWithoutGuessingNumbers() {
        val directions = CarPlayHudPolicy.textDirections(raw().copy(
            mDistanceBetweenManeuverDisplayStr = "1,234", mDistanceBetweenManeuverDisplayUnits = 0))
        assertEquals("1,234 km", directions.distance)
        assertNull(directions.distanceM)
    }

    @Test fun androidAutoStateNeverChangesCarPlaysOwnOffer() {
        val policy = enabledPolicy()
        policy.onCarPlay("capture", 1, raw(), 100)
        policy.onAndroidAutoAvailability(true, 101)
        policy.onPassiveAndroidAutoAvailability(true, 101)
        // AA is linked, yet CarPlay still offers its guidance: who shows on the HUD is
        // HudGuidanceArbiter's call (first source to share wins). Only the map gate closes.
        assertEquals("Via de teste", policy.snapshot(101).street)
        assertFalse(policy.isAndroidAutoKnownInactive(101))
    }

    @Test fun mapGateFailsClosedOnUnknownActiveStaleAndFutureAndroidAutoEvidence() {
        val policy = CarPlayHudPolicy().apply {
            begin("capture")
            connect("capture", 1)
            setEnabled(true)
            onCarPlay("capture", 1, raw(), 100)
        }
        assertFalse(policy.isAndroidAutoKnownInactive(100))
        policy.onAndroidAutoAvailability(true, 100)
        assertFalse(policy.isAndroidAutoKnownInactive(100))
        policy.onAndroidAutoAvailability(false, 101)
        policy.onPassiveAndroidAutoAvailability(false, 101)
        assertTrue(policy.isAndroidAutoKnownInactive(101))
        assertFalse(policy.isAndroidAutoKnownInactive(5_101))
        policy.onAndroidAutoAvailability(false, 6_000)
        assertFalse(policy.isAndroidAutoKnownInactive(5_999))
    }

    @Test fun carPlayGuidanceExpiresOnItsOwnFreshnessNotOnAndroidAutoObservation() {
        val policy = enabledPolicy()
        policy.onCarPlay("capture", 1, raw(), 1_000)
        assertTrue(policy.snapshot(5_100).active)
        assertTrue(policy.snapshot(5_999).active)
        assertFalse(policy.snapshot(6_000).active)
        assertEquals(6_000L, policy.nextExpiryMs())
    }

    @Test fun recomputingAfterLongSleepClearsExpiredGuidanceImmediately() {
        val policy = enabledPolicy()
        policy.onCarPlay("capture", 1, raw(), 100)
        assertTrue(policy.snapshot(100).active)
        assertFalse(policy.snapshot(60_000).active)
    }

    @Test fun expiryBoundaryAndFutureTimestampFailClosed() {
        val policy = enabledPolicy()
        policy.onCarPlay("capture", 1, raw(), 100)
        assertFalse(policy.snapshot(99).active)
        assertTrue(policy.snapshot(5_099).active)
        assertFalse(policy.snapshot(5_100).active)
        assertEquals(5_100L, policy.nextExpiryMs())
    }

    @Test fun oldBindingCannotClearOrOverwriteNewGeneration() {
        val policy = enabledPolicy()
        policy.connect("capture", 2)
        policy.onCarPlay("capture", 2, raw(), 100)
        policy.disconnect("capture", 1)
        policy.onCarPlay("capture", 1, raw(0), 101)
        assertTrue(policy.snapshot(101).active)
        policy.disconnect("capture", 2)
        assertFalse(policy.snapshot(101).active)
        assertNull(policy.nextExpiryMs())
    }

    @Test fun oldCaptureCannotTerminateNewCaptureAndNewCaptureDefaultsOff() {
        val policy = enabledPolicy()
        policy.begin("new")
        assertFalse(policy.enabled)
        policy.connect("new", 1)
        policy.setEnabled(true)
        policy.onCarPlay("new", 1, raw(), 100)
        policy.onPassiveAndroidAutoAvailability(false, 100)
        policy.end("capture")
        policy.onCarPlay("capture", 1, raw(0), 101)
        assertTrue(policy.snapshot(101).active)
        policy.end("new")
        assertFalse(policy.enabled)
        assertFalse(policy.snapshot(101).active)
    }

    @Test fun disablingRequiresAFreshCallbackAfterEnablingAgain() {
        val policy = enabledPolicy()
        policy.onCarPlay("capture", 1, raw(), 100)
        policy.setEnabled(false)
        assertFalse(policy.snapshot(100).active)
        policy.setEnabled(true)
        assertFalse(policy.snapshot(101).active)
        policy.onCarPlay("capture", 1, raw(), 102)
        assertTrue(policy.snapshot(102).active)
    }

    @Test fun rebindingClearsPreviouslyReceivedCarPlay() {
        val policy = enabledPolicy()
        policy.onCarPlay("capture", 1, raw(), 100)
        policy.connect("capture", 2)
        assertFalse(policy.snapshot(101).active)
    }

    // Lane freezing for stored Android Auto guidance now lives in HudGuidanceArbiterTest.

    @Test fun legacyNegativeAloneAndPassiveUnknownNeverOpenTheMapGate() {
        val policy = CarPlayHudPolicy().apply {
            begin("capture", true); connect("capture", 1); onCarPlay("capture", 1, raw(), 100)
            onAndroidAutoAvailability(false, 100)
        }
        assertFalse(policy.isAndroidAutoKnownInactive(100))
        policy.onPassiveAndroidAutoAvailability(false, 100)
        assertTrue(policy.isAndroidAutoKnownInactive(100))
        policy.onPassiveAndroidAutoAvailability(null, 101)
        assertFalse(policy.isAndroidAutoKnownInactive(101))
        // CarPlay's own HUD offer does not wait on any of this.
        assertTrue(policy.snapshot(101).active)
    }

    @Test fun positiveFromEitherSourceAndRealHostAlwaysWinOverPassiveNegative() {
        val policy = enabledPolicy()
        policy.onAndroidAutoAvailability(true, 101)
        policy.onPassiveAndroidAutoAvailability(false, 102)
        assertFalse(policy.isAndroidAutoKnownInactive(102))
        policy.onAndroidAutoAvailability(false, 103)
        assertTrue(policy.isAndroidAutoKnownInactive(103))
        assertFalse(policy.isAndroidAutoKnownInactive(103, hostAndroidAutoActive = true))
        policy.onPassiveAndroidAutoAvailability(true, 104)
        policy.onAndroidAutoAvailability(false, 105)
        assertFalse(policy.isAndroidAutoKnownInactive(105))
    }

    @Test fun outOfOrderNegativesCannotReplaceMoreRecentPositiveOrUnknownEvidence() {
        val policy = enabledPolicy()
        policy.onPassiveAndroidAutoAvailability(true, 200)
        policy.onPassiveAndroidAutoAvailability(false, 199)
        assertFalse(policy.isAndroidAutoKnownInactive(200))
        policy.onPassiveAndroidAutoAvailability(null, 201)
        policy.onPassiveAndroidAutoAvailability(false, 200)
        assertFalse(policy.isAndroidAutoKnownInactive(201))
        policy.onPassiveAndroidAutoAvailability(false, 202)
        assertTrue(policy.isAndroidAutoKnownInactive(202))
    }

    @Test fun passiveObservationExpiryAndClearingNeverBorrowTheLegacyNegative() {
        val policy = enabledPolicy()
        policy.onAndroidAutoAvailability(false, 5000)
        assertFalse(policy.isAndroidAutoKnownInactive(5100))
        policy.onPassiveAndroidAutoAvailability(false, 5100)
        assertTrue(policy.isAndroidAutoKnownInactive(5100))
        policy.clearPassiveObservation()
        assertFalse(policy.isAndroidAutoKnownInactive(5101))
    }

    @Test fun privateDiagnosticsContainOnlyReasonsAgeBucketsAndBooleans() {
        val policy = enabledPolicy()
        policy.onCarPlay("capture", 1, raw(), 100)
        val diagnostic = policy.diagnostic(101)
        assertEquals("CARPLAY_TEXT", diagnostic["reason"])
        assertEquals(true, diagnostic["published_active"])
        assertFalse(diagnostic.toString().contains("Via de teste"))
        assertFalse(diagnostic.toString().contains("150"))
        assertTrue(diagnostic.keys.none { it.contains("street") || it.contains("distance") || it.contains("capture") })
    }

    @Test fun expiredGuidanceCannotCancelTheIndependentCaptureDeadline() {
        val policy = enabledPolicy()
        policy.onCarPlay("capture", 1, raw(), 100)
        assertEquals(5100L, policy.nextRevalidationMs(100, 300100))
        assertFalse(policy.snapshot(5100).active)
        assertEquals(300100L, policy.nextRevalidationMs(5100, 300100))
        assertNull(policy.nextRevalidationMs(300100, 300100))
        assertNull(policy.nextRevalidationMs(5100, null))
    }
}
