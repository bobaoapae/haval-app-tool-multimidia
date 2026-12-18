package br.com.redesurftank.havalshisuku.radar

import org.junit.Assert.*
import org.junit.Test

class RadarRuntimeMetricsTest {
    private val second = 1_000_000_000L

    private fun sample(metrics: RadarRuntimeMetrics, entry: Long, sensor: Long = entry,
        engine: Long = 1000, passage: Long = 2000, dispatch: Long = 3000,
        total: Long = 9000, dispatchEnd: Long = entry + engine + passage + dispatch,
        diagnosed: Boolean = false) = metrics.record(entry, sensor, engine, passage,
        dispatch, total, dispatchEnd, diagnosed)

    @Test fun tenSecondWindowReportsStageAveragesMaximaAndPositionAgesInExplicitUnits() {
        val m = RadarRuntimeMetrics()
        assertNull(sample(m, second))
        assertNull(sample(m, 6 * second, 3 * second, 3000, 4000, 5000, 18000, diagnosed = true))
        val r = sample(m, 11 * second, 5 * second, 5000, 6000, 7000, 27000)!!
        assertEquals(10_000L, r["window_ms"]); assertEquals(3L, r["samples"])
        assertEquals(3.0, r["engine_avg_us"] as Double, 0.0); assertEquals(5.0, r["engine_max_us"] as Double, 0.0)
        assertEquals(4.0, r["passage_avg_us"] as Double, 0.0); assertEquals(6.0, r["passage_max_us"] as Double, 0.0)
        assertEquals(5.0, r["dispatch_avg_us"] as Double, 0.0); assertEquals(7.0, r["dispatch_max_us"] as Double, 0.0)
        assertEquals(18.0, r["callback_avg_us"] as Double, 0.0); assertEquals(27.0, r["callback_max_us"] as Double, 0.0)
        assertEquals(3L, r["gps_age_n"])
        assertEquals(3000.0, r["gps_age_avg_ms"] as Double, 0.0)
        assertEquals(6000.0, r["gps_age_max_ms"] as Double, 0.0)
        assertEquals(3000.012, r["dispatch_age_avg_ms"] as Double, 0.000001)
        assertEquals(6000.018, r["dispatch_age_max_ms"] as Double, 0.000001)
        assertEquals(2L, r["gps_stale_2s_n"]); assertEquals(1L, r["gps_stale_5s_n"])
        assertEquals(1L, r["engine_probe_n"])
    }

    @Test fun unavailableAndFutureSourceTimestampsAreUnknownRatherThanZeroAge() {
        val m = RadarRuntimeMetrics()
        sample(m, second, 0)
        sample(m, 2 * second, 3 * second)
        val r = sample(m, 11 * second, -1)!!
        assertEquals(3L, r["samples"]); assertEquals(3L, r["gps_age_invalid_n"])
        assertEquals(0L, r["gps_age_n"])
        for (key in listOf("gps_age_avg_ms", "gps_age_max_ms", "dispatch_age_avg_ms", "dispatch_age_max_ms")) assertNull(key, r[key])
    }

    @Test fun legitimateZeroAgeIsKeptSeparateFromUnavailableSamples() {
        val m = RadarRuntimeMetrics()
        sample(m, second, second)
        val r = sample(m, 11 * second, 0)!!
        assertEquals(1L, r["gps_age_n"]); assertEquals(1L, r["gps_age_invalid_n"])
        assertEquals(0.0, r["gps_age_avg_ms"] as Double, 0.0)
        assertEquals(0.0, r["gps_age_max_ms"] as Double, 0.0)
    }

    @Test fun highWaterTimestampIsNotRewoundByAnOutOfOrderSourceFix() {
        val m = RadarRuntimeMetrics()
        sample(m, 2 * second, second)
        sample(m, 4 * second, 3 * second)
        sample(m, 5 * second, 2 * second)
        sample(m, 6 * second, 3 * second)
        val r = sample(m, 12 * second, 4 * second)!!
        assertEquals(1L, r["gps_out_of_order_n"])
        assertEquals(1L, r["gps_duplicate_n"])
        assertEquals(5L, r["gps_age_n"])
    }

    @Test fun sourceTimeAdvancingInRapidCallbackDeliveryIsOnlyReportedAsABurst() {
        val m = RadarRuntimeMetrics()
        sample(m, second, 500_000_000L)
        sample(m, 1_100_000_000L, second)
        val r = sample(m, 11 * second, 10 * second)!!
        assertEquals(1L, r["arrival_burst_n"])
        assertFalse(r.keys.any { it.contains("backlog") })
    }

    @Test fun eachWindowClearsStatisticsButPreservesOrderingEvidenceAcrossItsBoundary() {
        val m = RadarRuntimeMetrics()
        sample(m, second, second)
        val first = sample(m, 11 * second, 10 * second)!!
        assertEquals(2L, first["samples"])
        assertNull(sample(m, 12 * second, 10 * second))
        val next = sample(m, 21 * second, 20 * second)!!
        assertEquals(2L, next["samples"])
        assertEquals(1L, next["gps_duplicate_n"])
        assertEquals(10_000L, next["window_ms"])
    }

    @Test fun longCallbackIsCountedAgainstTheOneSecondRequestedGpsPeriod() {
        val m = RadarRuntimeMetrics()
        sample(m, second, engine = 100_000_000, total = second)
        val r = sample(m, 11 * second, engine = 100_000_000, total = second + 1)!!
        assertEquals(1L, r["callback_over_1s_n"])
        assertEquals((second + 1) / 1000.0, r["callback_max_us"] as Double, 0.0)
    }

    @Test fun resetDiscardsPartialCaptureAndSourceHighWaterWithoutEmitting() {
        val m = RadarRuntimeMetrics()
        sample(m, second, second)
        m.reset()
        assertNull(sample(m, 11 * second, second))
        val r = sample(m, 21 * second, 20 * second)!!
        assertEquals(2L, r["samples"])
        assertEquals(0L, r["gps_duplicate_n"])
        assertEquals(0L, r["gps_out_of_order_n"])
    }

    @Test fun clockRegressionStartsANewWindowInsteadOfProducingNegativeTiming() {
        val m = RadarRuntimeMetrics()
        sample(m, 20 * second, 19 * second)
        assertNull(sample(m, second, second))
        val r = sample(m, 11 * second, 10 * second)!!
        assertEquals(2L, r["samples"])
        assertEquals(10_000L, r["window_ms"])
        assertEquals(0L, r["gps_out_of_order_n"])
    }

    @Test fun invalidInternalTimingMeasurementsAreIgnoredWithoutThrowing() {
        val m = RadarRuntimeMetrics()
        assertNull(sample(m, second, engine = -1))
        assertNull(sample(m, second, dispatchEnd = second - 1))
        assertNull(sample(m, second, dispatchEnd = second + 20_000))
        assertNull(sample(m, second, passage = 10_000, total = 9000, dispatchEnd = second + 1000))
        assertNull(sample(m, 2 * second))
        val r = sample(m, 12 * second)!!
        assertEquals(2L, r["samples"])
    }

    @Test fun metadataIsFixedBoundedAndContainsNoClockStampsOrLocationIdentity() {
        val m = RadarRuntimeMetrics()
        sample(m, second)
        val r = sample(m, 11 * second)!!
        val allowed = setOf("window_ms", "samples", "engine_avg_us", "engine_max_us", "passage_avg_us", "passage_max_us",
            "dispatch_avg_us", "dispatch_max_us", "callback_avg_us", "callback_max_us", "gps_age_n", "gps_age_avg_ms",
            "gps_age_max_ms", "dispatch_age_avg_ms", "dispatch_age_max_ms", "gps_stale_2s_n", "gps_stale_5s_n", "gps_age_invalid_n",
            "gps_duplicate_n", "gps_out_of_order_n", "arrival_burst_n", "callback_over_1s_n", "engine_probe_n")
        assertEquals(allowed, r.keys)
        assertEquals(23, r.size)
        assertTrue(r.values.all { it.toString().length <= 600 })
        for (key in listOf("lat", "lon", "radar_lat", "radar_lon", "bearing", "heading", "source", "base_sources", "camera_id", "sensor_ns", "entry_ns")) {
            assertFalse(key, r.containsKey(key))
        }
    }
}
