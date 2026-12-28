package br.com.redesurftank.havalshisuku.diagnostics.speed

import org.junit.Assert.*
import org.junit.Test

class SpeedSelectionTest {
    private val selector = SpeedSelection()
    private fun feed(ms: Long, speed: Long = 6700, unit: Long? = null) =
        GaugeFeed(FdbusSpeedSample(ms * 1_000_000L, speed, unit), ms * 1_000_000L)

    private fun read(ms: Long, input: GaugeFeed, raw: Double? = 64.3) =
        selector.select(ms * 1_000_000L, input, raw, ms * 1_000_000L)

    @Test fun fallbackUsesDecimalBeforeRounding() {
        assertEquals(68, read(0, GaugeFeed()).kmh)
        assertEquals(67, read(10, feed(10)).kmh)
        assertEquals(68, read(20, GaugeFeed()).kmh)
        assertEquals(67, read(30, feed(30, unit = 0)).kmh)
    }

    @Test fun unchangedSpeedSurvivesOtherMessagesButNotSilence() {
        var f = feed(1)
        assertEquals("FDBUS", read(1, f).source)
        for (second in 1L..60L) {
            f = f.heartbeat(second * 1_000_000_000L)
            assertEquals("HELD", read(second * 1000L, f).reason)
        }
        assertEquals("SILENT", read(63001, f).reason)
        assertNull(f.heartbeat(64_000_000_000L).sample)
        assertEquals("SDK", read(64000, f).source)
        assertEquals("FDBUS", read(65000, feed(65000)).source)
    }

    @Test fun sustainedChangeFallsBackEvenWithoutAnotherSdkCallback() {
        val f = feed(100)
        read(100, f)
        assertEquals("FDBUS", read(200, f, 66.0).source)
        assertEquals("FDBUS", read(599, f, 66.0).source)
        assertEquals("SDK_CHANGED", read(600, f, 66.0).reason)
        assertEquals("SDK", read(610, f).source)
        assertEquals("FDBUS", read(650, feed(650, 6900), 66.0).source)
    }

    @Test fun gaugeUpdateDuringExtraWaitAvoidsFallback() {
        val f = feed(100)
        read(100, f)
        assertEquals("FDBUS", read(200, f, 66.0).source)
        assertEquals("FDBUS", read(500, f, 66.0).source)
        assertEquals(69, read(575, feed(575, 6900), 66.0).kmh)
    }

    /** Gauges differ by car: the owner's reads about 1.07x, PR #30's HEV2 about 1.03x + 1.8. */
    @Test fun healthyGaugeIsKeptAtEverySpeedOnBothKnownCars() {
        var ms = 0L
        for (car in listOf<(Double) -> Double>({ it * 1.07 }, { it * 1.03 + 1.8 })) {
            for (tenths in (50..1800) + (1800 downTo 50)) {
                val raw = tenths / 10.0
                val gauge = car(raw).toLong()
                ms += 100
                val decision = read(ms, feed(ms, gauge * 100), raw)
                assertEquals("$raw km/h: ${decision.reason}", "FDBUS", decision.source)
                assertEquals(gauge.toInt(), decision.kmh)
            }
        }
    }

    @Test fun oldFormulaCoversALateGaugeThenGivesWayToIt() {
        assertEquals(100, read(0, GaugeFeed(), 94.0).kmh)
        assertEquals("SDK", read(5000, GaugeFeed(), 94.0).source)
        val first = read(5100, feed(5100, 9900), 94.0)
        assertEquals("FDBUS", first.source)
        assertEquals(99, first.kmh)
    }

    @Test fun frozenGaugeIsStillRejectedWhenTheCarSpeedsUp() {
        val f = feed(100, 10000)
        assertEquals("FDBUS", read(100, f, 94.0).source)
        read(200, f.heartbeat(200_000_000L), 98.0)
        assertEquals("SDK_CHANGED", read(700, f.heartbeat(700_000_000L), 98.0).reason)
    }

    @Test fun offlineFeedFallsBackDuringExtraWait() {
        val f = feed(100)
        read(100, f)
        read(200, f, 66.0)
        assertEquals("FDBUS", read(500, f, 66.0).source)
        assertEquals("SDK", read(501, GaugeFeed(), 66.0).source)
    }

    @Test fun shortSkewDoesNotForceASwitchAndStopIsImmediate() {
        val f = feed(10)
        read(10, f, 66.0)
        assertEquals("FDBUS", read(250, f).source)
        assertEquals("FDBUS", read(400, f).source)
        assertEquals(0, read(401, f, 0.0).kmh)
        assertEquals("FDBUS", read(420, feed(420, 0), 0.0).source)
    }

    @Test fun rejectInvalidLateOrImplausibleSpeed() {
        assertEquals("INVALID_GAUGE", read(10, feed(10, 0xffffffffL)).reason)
        assertEquals("INVALID_GAUGE", read(20, feed(20, unit = 42)).reason)
        assertEquals("LATE_SAMPLE", read(600, feed(30)).reason)
        assertEquals("DISAGREEMENT", read(610, feed(610, 9000)).reason)
        assertNull(read(700, GaugeFeed(), Double.NaN).kmh)
    }

    @Test fun absentSdkDoesNotTurnMissingSpeedIntoZero() {
        val f = feed(1)
        assertEquals(67, read(1, f, null).kmh)
        assertNull(read(1010, f.heartbeat(1_000_000_000L), null).kmh)
        assertEquals("SDK", read(1100, f).source)
        assertEquals("FDBUS", read(1200, feed(1200)).source)
    }

    /** [sdkMs]: when the SDK last called back. [read] always passes "now", so it cannot see a frozen SDK. */
    private fun readSdkAt(ms: Long, input: GaugeFeed, raw: Double, sdkMs: Long) =
        selector.select(ms * 1_000_000L, input, raw, sdkMs * 1_000_000L)

    @Test fun frozenSdkDoesNotHoldAnOldSpeedWhileTheGaugeStops() {
        // PR #178 review: SDK stuck at 80 (85 on the gauge), the car brakes to 0 in 1.5 s.
        assertEquals(85, readSdkAt(100, feed(100, 8500), 80.0, 100).kmh)
        for (ms in 200L..1600L step 100) readSdkAt(ms, feed(ms, 8500 * (1600 - ms) / 1500), 80.0, 100)
        // The gauge stays at 0: only other fields arrive, so there is no new speed sample.
        var f = feed(1600, 0)
        for (ms in 1700L..2100L step 100) {
            f = f.heartbeat(ms * 1_000_000L)
            readSdkAt(ms, f, 80.0, 100)
        }
        for (ms in 2200L..60_000L step 100) {
            f = f.heartbeat(ms * 1_000_000L)
            assertEquals("$ms ms", 0, readSdkAt(ms, f, 80.0, 100).kmh)
        }
    }

    @Test fun frozenSdkDoesNotHoldAnOldSpeedWhileTheGaugeClimbs() {
        readSdkAt(100, feed(100, 0), 0.0, 100)
        for (ms in 200L..10_000L step 100) {
            val decision = readSdkAt(ms, feed(ms, ms), 0.0, 100)
            if (ms > 2200) assertEquals("$ms ms", (ms / 100).toInt(), decision.kmh)
        }
    }

    @Test fun frozenGaugeIsStillRejectedWhenTheSdkMovedLast() {
        // The SDK only reports changes: it went to 98 and then cruised, while the gauge keeps repeating 100.
        for (ms in 100L..1000L step 100) readSdkAt(ms, feed(ms, 10000), 94.0, 100)
        readSdkAt(1100, feed(1100, 10000), 110.0, 1100)
        for (ms in 1200L..10_000L step 100) {
            val decision = readSdkAt(ms, feed(ms, 10000), 110.0, 1100)
            if (ms > 1600) assertEquals("$ms ms", "SDK", decision.source)
        }
    }

    @Test fun sdkThatComesBackIsCheckedAgain() {
        readSdkAt(100, feed(100, 8500), 80.0, 100)
        assertEquals("FDBUS", readSdkAt(5000, feed(5000, 4000), 80.0, 100).source)
        assertEquals("DISAGREEMENT", readSdkAt(5100, feed(5100, 4000), 80.0, 5100).reason)
    }
}
