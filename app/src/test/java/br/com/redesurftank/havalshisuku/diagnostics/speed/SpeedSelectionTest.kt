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

    /** Owner, 2026-11-24: the HUD reads 100 at a real 94 km/h, about 2 % over the SDK estimate. */
    @Test fun gaugeReadingAboveTheEstimateIsKeptAtEverySpeed() {
        var ms = 0L
        for (tenths in (50..1800) + (1800 downTo 50)) {
            val raw = tenths / 10.0
            val gauge = (raw * 1.07).toLong()
            ms += 100
            val decision = read(ms, feed(ms, gauge * 100), raw)
            assertEquals("$raw km/h: ${decision.reason}", "FDBUS", decision.source)
            assertEquals(gauge.toInt(), decision.kmh)
        }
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
}
