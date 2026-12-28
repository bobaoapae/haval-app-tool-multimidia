package br.com.redesurftank.havalshisuku.projectors

import br.com.redesurftank.havalshisuku.models.CarConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterWarningPolicyTest {
    @Test
    fun activeValuesAreRecognized() {
        assertTrue(ClusterWarningPolicy.isWarningValueActive("1121"))
        assertTrue(ClusterWarningPolicy.isWarningValueActive("1"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive("0"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive("{0,0,0,0}"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive("{0,0,0,0,0}"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive("false"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive(""))
        assertFalse(ClusterWarningPolicy.isWarningValueActive("null"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive("undefined"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive("unknown"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive("--"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive("NaN"))
        assertFalse(ClusterWarningPolicy.isWarningValueActive(null))
    }

    @Test
    fun visualOnlyWarningKeysDoNotTriggerCriticalWarningFlow() {
        assertFalse(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_IPK_INFO_WARNING_TTS_NOTIFY.value,
                        "1121",
                        noLampLit
                )
        )
        assertFalse(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_IPK_INFO_BSD_LCA_WARNING_REQLEFT.value,
                        "1",
                        noLampLit
                )
        )
        assertFalse(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_IPK_INFO_BSD_LCA_WARNING_REQRIGHT.value,
                        "1",
                        noLampLit
                )
        )
        assertTrue(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_BASIC_SEAT_BELT_WARNING.value,
                        "1",
                        lampLit
                )
        )
        assertTrue(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_IPK_LIGHT_DOOR_WARNING.value,
                        "1",
                        noLampLit
                )
        )
        assertTrue(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_IPK_LIGHT_FUEL_LOW.value,
                        "1",
                        noLampLit
                )
        )
        assertTrue(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_IPK_LIGHT_TPMS_WARNING.value,
                        "1",
                        noLampLit
                )
        )
    }

    @Test
    fun criticalWarningKeysTriggerCriticalWarningFlowOnlyWhenActive() {
        assertTrue(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_BASIC_TIREPRESS_WARNING.value,
                        "1",
                        noLampLit
                )
        )
        assertFalse(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_BASIC_TIREPRESS_WARNING.value,
                        "0",
                        noLampLit
                )
        )
    }

    private val noLampLit: (String) -> Boolean = { false }
    private val lampLit: (String) -> Boolean = { true }

    private val belt = CarConstants.CAR_BASIC_SEAT_BELT_WARNING.value
    private val door = CarConstants.CAR_IPK_LIGHT_DOOR_WARNING.value
    private val tirepress = CarConstants.CAR_BASIC_TIREPRESS_WARNING.value

    @Test
    fun keysBehindOneCardShareOneIdentity() {
        assertEquals(
                ClusterWarningPolicy.cardIdFor(belt),
                ClusterWarningPolicy.cardIdFor(
                        CarConstants.CAR_IPK_LIGHT_SEAT_BELT_WARNING_INDICATOR.value
                )
        )
        assertEquals(
                ClusterWarningPolicy.cardIdFor(tirepress),
                ClusterWarningPolicy.cardIdFor(CarConstants.CAR_IPK_LIGHT_TPMS_WARNING.value)
        )
        val fuelLow = CarConstants.CAR_IPK_LIGHT_FUEL_LOW.value
        assertEquals(setOf(fuelLow), ClusterWarningPolicy.cardKeysFor(fuelLow))
    }

    @Test
    fun doorAndBeltAreOneCard() {
        // 2026-12-04 12:42: door and belt share one badge on the car; one BACK closes both.
        assertEquals(ClusterWarningPolicy.cardIdFor(belt), ClusterWarningPolicy.cardIdFor(door))
        assertTrue(door in ClusterWarningPolicy.cardKeysFor(belt))
        // The id stays the belt key, so acknowledgements saved before the merge still match.
        assertEquals(belt, ClusterWarningPolicy.cardIdFor(door))
    }

    @Test
    fun onlyADoorOpeningReopensTheDismissedCard() {
        assertTrue(ClusterWarningPolicy.reopensDismissedCard(door, "0", "1"))
        assertTrue(ClusterWarningPolicy.reopensDismissedCard(door, null, "1"))
        // The door re-emitting while open, or closing, is not a new opening.
        assertFalse(ClusterWarningPolicy.reopensDismissedCard(door, "1", "1"))
        assertFalse(ClusterWarningPolicy.reopensDismissedCard(door, "1", "0"))
        // The belt lamp blinks and the belt vector repaints its seats: neither reopens it.
        val beltLamp = CarConstants.CAR_IPK_LIGHT_SEAT_BELT_WARNING_INDICATOR.value
        assertFalse(ClusterWarningPolicy.reopensDismissedCard(beltLamp, "0", "1"))
        assertFalse(ClusterWarningPolicy.reopensDismissedCard(belt, "{0,0,0,0,0}", "{1,0,0,0,0}"))
        assertFalse(ClusterWarningPolicy.reopensDismissedCard(belt, "{1,0,0,0,0}", "{1,1,1,1,1}"))
    }

    @Test
    fun aNewCardRearmsStandingCardsItPreempts() {
        val beltCard = ClusterWarningPolicy.cardIdFor(belt)
        val oilCard = ClusterWarningPolicy.cardIdFor(CarConstants.CAR_BASIC_OIL_LOW_WARNING.value)
        assertEquals(
                setOf(beltCard),
                ClusterWarningPolicy.cardsToRearm(oilCard, setOf(beltCard)) { true }
        )
    }

    @Test
    fun rearmLeavesTheRaisedCardAndClearedCardsAlone() {
        val beltCard = ClusterWarningPolicy.cardIdFor(belt)
        val oilCard = ClusterWarningPolicy.cardIdFor(CarConstants.CAR_BASIC_OIL_LOW_WARNING.value)
        // The raised card's own repaint must not undo its dismissal, and the door has
        // cleared, so there is nothing for the car to bring back.
        assertEquals(
                setOf(oilCard),
                ClusterWarningPolicy.cardsToRearm(beltCard, setOf(beltCard, oilCard, door)) {
                    it != door
                }
        )
    }

    @Test
    fun theTyreCardIsNeverRearmed() {
        // 2026-10-19 20:04: belt off and on again; the cluster cleared, the tyre card stayed gone.
        val beltCard = ClusterWarningPolicy.cardIdFor(belt)
        val tyreCard = ClusterWarningPolicy.cardIdFor(tirepress)
        assertEquals(
                emptySet<String>(),
                ClusterWarningPolicy.cardsToRearm(beltCard, setOf(tyreCard)) { true }
        )
        // The belt card is still re-armed when another card preempts it.
        val oilCard = ClusterWarningPolicy.cardIdFor(CarConstants.CAR_BASIC_OIL_LOW_WARNING.value)
        assertEquals(
                setOf(beltCard),
                ClusterWarningPolicy.cardsToRearm(oilCard, setOf(beltCard, tyreCard)) { true }
        )
    }

    @Test
    fun aSavedDismissalBelongsOnlyToTheBootItWasMadeIn() {
        // Reinstall mid-drive: same boot, the clock kept running.
        assertTrue(ClusterWarningPolicy.isSameBoot(2579, 1_000L, 2579, 5_000L))
        // Power cycle: a new drive, and the car re-shows its warnings.
        assertFalse(ClusterWarningPolicy.isSameBoot(2579, 1_000L, 2580, 5_000L))
        // Elapsed time went backwards: rebooted, whatever the counter says.
        assertFalse(ClusterWarningPolicy.isSameBoot(2579, 9_000L, 2579, 5_000L))
        // Boot count unknown: restore nothing.
        assertFalse(ClusterWarningPolicy.isSameBoot(-1, 1_000L, -1, 5_000L))
    }

    @Test
    fun aStandingCardWithIdenticalReadingsSurvivesARestart() {
        // 2026-10-19: tyre dismissed at 07:07:56, app reinstalled at 07:24:12, the vector never
        // moved, and the card came straight back.
        val tyreCard = ClusterWarningPolicy.cardIdFor(tirepress)
        val lamp = CarConstants.CAR_IPK_LIGHT_TPMS_WARNING.value
        val readings = mapOf(tirepress to "{0,0,1,0}", lamp to "0")
        val saved = listOf(ClusterWarningPolicy.SavedDismissal(tyreCard, readings))

        assertEquals(
                setOf(tyreCard),
                ClusterWarningPolicy.dismissalsToRestore(saved, true) { readings[it] }
        )
        // Never across a reboot.
        assertEquals(
                emptySet<String>(),
                ClusterWarningPolicy.dismissalsToRestore(saved, false) { readings[it] }
        )
    }

    @Test
    fun aChangedOrClearedCardIsNotRestored() {
        val beltCard = ClusterWarningPolicy.cardIdFor(belt)
        val indicator = CarConstants.CAR_IPK_LIGHT_SEAT_BELT_WARNING_INDICATOR.value
        val saved =
                listOf(
                        ClusterWarningPolicy.SavedDismissal(
                                beltCard,
                                mapOf(belt to "{1,0,0,0,0}", indicator to "1")
                        )
                )
        // The seat vector was repainted: not provably the same warning, so it shows again.
        assertEquals(
                emptySet<String>(),
                ClusterWarningPolicy.dismissalsToRestore(saved, true) {
                    mapOf(belt to "{1,1,1,1,1}", indicator to "1")[it]
                }
        )
        // A key with no value yet can't be compared, so nothing is restored on it.
        assertEquals(
                emptySet<String>(),
                ClusterWarningPolicy.dismissalsToRestore(saved, true) { null }
        )
        // Saved while already clear, and still clear: nothing standing to acknowledge.
        val cleared =
                listOf(
                        ClusterWarningPolicy.SavedDismissal(
                                beltCard,
                                mapOf(belt to "0", indicator to "0")
                        )
                )
        assertEquals(
                emptySet<String>(),
                ClusterWarningPolicy.dismissalsToRestore(cleared, true) {
                    mapOf(belt to "0", indicator to "0")[it]
                }
        )
    }

    @Test
    fun beltVectorRaisesOnlyWhileItsLampIsLit() {
        // 2026-10-19 18:43-19:04: {1,0,0,0,0} with the lamp dark and nothing on the cluster.
        assertFalse(ClusterWarningPolicy.raisesWarningBadge(belt, "{1,0,0,0,0}", noLampLit))
        assertTrue(ClusterWarningPolicy.raisesWarningBadge(belt, "{1,0,0,0,0}", lampLit))
        // The lamp itself is never gated.
        assertTrue(
                ClusterWarningPolicy.raisesWarningBadge(
                        CarConstants.CAR_IPK_LIGHT_SEAT_BELT_WARNING_INDICATOR.value,
                        "1",
                        noLampLit
                )
        )
        // The tyre vector stays ungated: its lamp has never been seen lit (ba4444fb).
        assertTrue(ClusterWarningPolicy.raisesWarningBadge(tirepress, "{0,0,1,0}", noLampLit))
    }

    @Test
    fun lampLatchCoversTheBlinkButNotARealClear() {
        // Lit now.
        assertTrue(ClusterWarningPolicy.isLampLitWithLatch("1", null, 10_000L))
        // A ~500 ms dark phase of the 1 Hz blink: still lit.
        assertTrue(ClusterWarningPolicy.isLampLitWithLatch("0", 10_000L, 10_500L))
        // Dark past the latch: genuinely off.
        assertFalse(ClusterWarningPolicy.isLampLitWithLatch("0", 10_000L, 12_001L))
        // Never lit.
        assertFalse(ClusterWarningPolicy.isLampLitWithLatch("0", null, 10_000L))
    }

    @Test
    fun lampGatedKeysNamesTheHeldBackBeltVector() {
        val values = mapOf(belt to "{1,0,0,0,0}")
        assertEquals(listOf(belt), ClusterWarningPolicy.lampGatedKeys({ values[it] }, noLampLit))
        assertEquals(emptyList<String>(), ClusterWarningPolicy.lampGatedKeys({ values[it] }, lampLit))
    }

    @Test
    fun dismissLockoutMatchesTheCarsMeasuredCooldown() {
        // 2026-10-19 20:56, five belt rounds, ms from the lamp: the press the car ignored last,
        // then the press that closed its card.
        val ignoredByCar = listOf(2952L, 2592L, 2230L, 2560L, 2330L)
        val acceptedByCar = listOf(3761L, 3746L, 2994L, 3278L, 2989L)
        ignoredByCar.forEach { assertTrue("$it ms", ClusterWarningPolicy.isDismissLockedOut(it)) }
        acceptedByCar.forEach { assertFalse("$it ms", ClusterWarningPolicy.isDismissLockedOut(it)) }
    }

    @Test
    fun onlyAnOffToOnTransitionCountsAsPowerOn() {
        // 2026-10-23 08:06: switched back on after a soft power-off.
        assertTrue(ClusterWarningPolicy.isPowerOn(wasOff = true, isOff = false))
        // Still on, or still off: nothing to clear.
        assertFalse(ClusterWarningPolicy.isPowerOn(wasOff = false, isOff = false))
        assertFalse(ClusterWarningPolicy.isPowerOn(wasOff = true, isOff = true))
        // Switching off clears nothing; the car re-shows on the way back on.
        assertFalse(ClusterWarningPolicy.isPowerOn(wasOff = false, isOff = true))
        // No previous reading: not a transition.
        assertFalse(ClusterWarningPolicy.isPowerOn(wasOff = null, isOff = false))
    }

    @Test
    fun dismissLockoutUsesLaterOfKeyOnsetAndBecameTop() {
        // Seatbelt armed at t=0; door rose on top; door cleared at t=4000 and seatbelt
        // became top again. BACK at t=4500 must still see a fresh lockout anchor.
        assertEquals(4000L, ClusterWarningPolicy.dismissLockoutOnsetMs(0L, 4000L, -1L))
        assertEquals(5000L, ClusterWarningPolicy.dismissLockoutOnsetMs(5000L, 4000L, -1L))
        assertEquals(123L, ClusterWarningPolicy.dismissLockoutOnsetMs(null, null, 123L))
        assertEquals(50L, ClusterWarningPolicy.dismissLockoutOnsetMs(50L, null, 123L))
    }

    @Test
    fun cardRevealedByBackKeepsItsOwnOnset() {
        // 18:15 boot: tyre rose at t=0, belt above it; BACK closed belt at t=12_943 and
        // revealed tyre; second BACK at t=15_900 cleared it on the car (2.957 s later).
        val onset = ClusterWarningPolicy.dismissLockoutOnsetMs(0L, 12_943L, -1L, revealedByDismiss = true)
        assertEquals(0L, onset)
        assertTrue(ClusterWarningPolicy.warningAgeAtPressMs(15_900L, 15_950L, onset) >=
                ClusterWarningPolicy.DISMISS_LOCKOUT_MS)
        // No key onset known: fall back, never the became-top time.
        assertEquals(-1L, ClusterWarningPolicy.dismissLockoutOnsetMs(null, 12_943L, -1L, revealedByDismiss = true))
        // Card above cleared by itself: the became-top re-arm still holds.
        assertEquals(12_943L, ClusterWarningPolicy.dismissLockoutOnsetMs(0L, 12_943L, -1L, revealedByDismiss = false))
    }

    @Test
    fun aBackThatClosedTheWarningIsNotTheThemes() {
        // 2026-12-22 08:50:31: pressed .582, car closed its card .689, key handled .939.
        assertTrue(ClusterWarningPolicy.warningClosedByPress(31_582L, 31_939L, 31_689L))
        // The car acted on the press just before the key's release reached us.
        assertTrue(ClusterWarningPolicy.warningClosedByPress(31_582L, 31_600L, 31_500L))
        // The next BACK, 3.3 s after the one that closed it, is the theme's.
        assertFalse(ClusterWarningPolicy.warningClosedByPress(17_005L, 17_161L, 13_738L))
        // No warning ever shown.
        assertFalse(ClusterWarningPolicy.warningClosedByPress(500L, 510L, 0L))
        // Unknown press time: judged at handling.
        assertTrue(ClusterWarningPolicy.warningClosedByPress(null, 31_700L, 31_689L))
    }

    @Test
    fun warningAgeIsMeasuredAtThePress() {
        // Pressed at 2_500, main thread handled it at 4_000: age is judged at the press.
        assertEquals(2_500L, ClusterWarningPolicy.warningAgeAtPressMs(2_500L, 4_000L, 0L))
        // Unknown press time (theme call): handling time.
        assertEquals(4_000L, ClusterWarningPolicy.warningAgeAtPressMs(null, 4_000L, 0L))
        // A press time in the future or absurdly old is not trusted.
        assertEquals(4_000L, ClusterWarningPolicy.warningAgeAtPressMs(9_000L, 4_000L, 0L))
        assertEquals(40_000L, ClusterWarningPolicy.warningAgeAtPressMs(1_000L, 40_000L, 0L))
    }

    @Test
    fun doorOpeningHoldsTheBeltOnTheCardAfterTheDoorCloses() {
        val door = CarConstants.CAR_IPK_LIGHT_DOOR_WARNING.value
        val belt = CarConstants.CAR_BASIC_SEAT_BELT_WARNING.value
        val beltLamp = CarConstants.CAR_IPK_LIGHT_SEAT_BELT_WARNING_INDICATOR.value
        // 2026-12-05 09:27:53: belt vector {1,0,0,0,0} standing, lamp dark, door opens.
        assertTrue(ClusterWarningPolicy.doorHoldsBeltOnCard(door, "0", "1", "{1,0,0,0,0}"))
        // No belt standing, a door already open, or another key: no hold.
        assertFalse(ClusterWarningPolicy.doorHoldsBeltOnCard(door, "0", "1", "{0,0,0,0,0}"))
        assertFalse(ClusterWarningPolicy.doorHoldsBeltOnCard(door, "1", "1", "{1,0,0,0,0}"))
        assertFalse(ClusterWarningPolicy.doorHoldsBeltOnCard(belt, "0", "{1,0,0,0,0}", "{1,0,0,0,0}"))

        // Door closed, lamp dark: the gated belt keeps the card up only while held.
        val dark: (String) -> Boolean = { false }
        val held: (String) -> Boolean = { ClusterWarningPolicy.lampLitOrBeltHeld(it, true, dark) }
        val notHeld: (String) -> Boolean = { ClusterWarningPolicy.lampLitOrBeltHeld(it, false, dark) }
        assertTrue(ClusterWarningPolicy.raisesWarningBadge(belt, "{1,0,0,0,0}", held))
        assertFalse(ClusterWarningPolicy.raisesWarningBadge(belt, "{1,0,0,0,0}", notHeld))
        // The hold never lights another lamp, and a cleared belt raises nothing.
        assertFalse(ClusterWarningPolicy.lampLitOrBeltHeld("some.other.lamp", true, dark))
        assertTrue(ClusterWarningPolicy.lampLitOrBeltHeld(beltLamp, true, dark))
        assertFalse(ClusterWarningPolicy.raisesWarningBadge(belt, "{0,0,0,0,0}", held))
    }

    @Test
    fun bootPressesCloseOneCardEachTopFirst() {
        val now = 1_000_000L
        // 2026-12-06 13:53: two presses 1.2 s apart, ~8 s before the warnings were read.
        val presses = listOf(now - 9_200L, now - 7_800L)
        assertEquals(
            listOf("belt", "tpms"),
            ClusterWarningPolicy.bootPressDismissals(presses, listOf("belt", "tpms"), now)
        )
        assertEquals(
            listOf("belt"),
            ClusterWarningPolicy.bootPressDismissals(presses.take(1), listOf("belt", "tpms"), now)
        )
    }

    @Test
    fun bootPressesIgnoreStaleOrFuturePressesAndExtraPresses() {
        val now = 1_000_000L
        val stale = now - ClusterWarningPolicy.BOOT_PRESS_MAX_AGE_MS - 1
        assertEquals(
            emptyList<String>(),
            ClusterWarningPolicy.bootPressDismissals(listOf(stale, now + 5), listOf("belt"), now)
        )
        assertEquals(
            listOf("belt"),
            ClusterWarningPolicy.bootPressDismissals(listOf(now - 3, now - 2, now - 1), listOf("belt", "belt"), now)
        )
        assertEquals(emptyList<String>(), ClusterWarningPolicy.bootPressDismissals(listOf(now - 1), emptyList(), now))
    }
}
