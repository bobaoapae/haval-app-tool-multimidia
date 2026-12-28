package br.com.redesurftank.havalshisuku.radar

import java.util.Locale
import kotlin.math.cos
import org.junit.Assert.*
import org.junit.Test

/** Geometric passage evidence, not a test of enforcement, GPS hardware or physical devices. */
class RadarPassageTrackerTest {
    private val lat = -23.0
    private val lon = -46.0
    private fun point(north: Double, east: Double = 0.0) =
        (lat + north / RadarGeo.METERS_PER_DEG) to
            (lon + east / (RadarGeo.METERS_PER_DEG * cos(Math.toRadians(lat))))
    private fun camera(north: Double = 0.0, east: Double = 0.0): RadarCamera {
        val (a, b) = point(north, east)
        // Intentionally opposite to the northbound drive: logging must not apply this veto.
        return RadarCamera(a, b, 60, 180f, RadarCamera.Source.OSM,
            directionBasis = RadarCamera.DirectionBasis.TRAFFIC)
    }
    private fun fix(tracker: RadarPassageTracker, index: RadarIndex?, north: Double,
        time: Long, east: Double = 0.0, heading: Float? = 0f, speed: Float? = 15f,
        accuracy: Float? = 5f): List<RadarPassageTracker.Passage> {
        val (a, b) = point(north, east)
        return tracker.onFix(index, a, b, time, accuracy, heading, speed)
    }
    private fun drive(tracker: RadarPassageTracker, index: RadarIndex, points: List<Double>,
        start: Long = 1000, heading: Float? = 0f, speed: Float? = 15f,
        accuracy: Float? = 5f): List<RadarPassageTracker.Passage> =
        points.flatMapIndexed { i, north -> fix(tracker, index, north, start + i * 1000L,
            heading = heading, speed = speed, accuracy = accuracy) }

    @Test fun physicalPointCrossingIsIndependentOfEnforcedBearingAndNotTwentyMetresEarly() {
        val c = camera(); val i = RadarIndex(listOf(c)); val tracker = RadarPassageTracker()
        for ((n, y) in listOf(-40.0, -20.0, -10.0, 0.0).withIndex()) {
            assertTrue(fix(tracker, i, y, n * 1000L).isEmpty())
        }
        assertTrue(fix(tracker, i, 10.0, 4000).isEmpty()) // 8m margin + reported5m uncertainty.
        val passage = fix(tracker, i, 20.0, 5000).single()
        assertEquals(c, passage.camera)
        assertEquals(0.0, passage.closestM, 0.5)
        assertTrue(fix(tracker, i, 40.0, 6000).isEmpty())
    }

    @Test fun everyNearbyActiveRecordCanPassWithoutBecomingTheAlertTarget() {
        val cameras = listOf(camera(), camera(north = 30.0))
        val i = RadarIndex(cameras); val tracker = RadarPassageTracker()
        val passages = drive(tracker, i, listOf(-60.0, -40.0, -20.0, 0.0, 20.0, 40.0, 60.0))
        assertEquals(2, passages.size)
        assertEquals(cameras.toSet(), passages.map { it.camera }.toSet())
    }

    @Test fun sweptSegmentIncludesARadarNowOutsideTheMonitoringRadius() {
        val c = camera(); val i = RadarIndex(listOf(c)); val tracker = RadarPassageTracker()
        assertTrue(fix(tracker, i, -120.0, 1000, speed = 30f).isEmpty())
        val passages = fix(tracker, i, 120.0, 6000, speed = 30f)
        assertEquals(c, passages.single().camera)
    }

    @Test fun parallelPathOutsideTheCorridorDoesNotCountAsPassingTheRadar() {
        val i = RadarIndex(listOf(camera(east = 40.0))); val tracker = RadarPassageTracker()
        assertTrue(drive(tracker, i, listOf(-60.0, -40.0, -20.0, 0.0, 20.0, 40.0)).isEmpty())
    }

    @Test fun stationaryJitterAndBelowThresholdSpeedCannotGeneratePassages() {
        val i = RadarIndex(listOf(camera()))
        for (speed in listOf<Float?>(0f, 1.9f, null, Float.NaN)) {
            assertTrue(drive(RadarPassageTracker(), i, listOf(-40.0, -20.0, 0.0, 20.0, 40.0), speed = speed).isEmpty())
        }
        assertEquals(2f, RadarPassageTracker.MIN_SPEED_MPS, 0f)
    }

    @Test fun stationaryPositionWobbleInsideAccuracyCannotPassEvenWithErroneousMovingSpeed() {
        val i = RadarIndex(listOf(camera())); val tracker = RadarPassageTracker()
        // These fixes satisfy speed, gap and hop gates; ±10m stays inside the15m accuracy.
        assertTrue(fix(tracker, i, -10.0, 1000, speed = 2f, accuracy = 15f).isEmpty())
        assertTrue(fix(tracker, i, 10.0, 6000, speed = 2f, accuracy = 15f).isEmpty())
        assertTrue(fix(tracker, i, 12.0, 11_000, speed = 2f, accuracy = 15f).isEmpty())
        val edge = RadarPassageTracker()
        assertTrue(fix(edge, i, -22.0, 1000, speed = 2f, accuracy = 15f).isEmpty())
        assertTrue(fix(edge, i, 22.0, 6000, speed = 2f, accuracy = 15f).isEmpty())
    }

    @Test fun missingPoorOrNonFiniteAccuracyCannotGeneratePassages() {
        val i = RadarIndex(listOf(camera()))
        for (accuracy in listOf<Float?>(null, 16f, Float.NaN, Float.POSITIVE_INFINITY, -1f)) {
            assertTrue(drive(RadarPassageTracker(), i, listOf(-40.0, -20.0, 0.0, 20.0, 40.0), accuracy = accuracy).isEmpty())
        }
    }

    @Test fun excessiveGapOrHopDoesNotConnectTwoSidesIntoAFictitiousPassage() {
        val i = RadarIndex(listOf(camera()))
        val gap = RadarPassageTracker()
        assertTrue(fix(gap, i, -40.0, 1000).isEmpty())
        assertTrue(fix(gap, i, 40.0, 7000).isEmpty())
        assertTrue(fix(gap, i, 60.0, 8000).isEmpty())
        val hop = RadarPassageTracker()
        assertTrue(fix(hop, i, -100.0, 1000, speed = 10f).isEmpty())
        assertTrue(fix(hop, i, 100.0, 2000, speed = 10f).isEmpty())
        assertTrue(fix(hop, i, 120.0, 3000, speed = 10f).isEmpty())
    }

    @Test fun invalidQualityBreaksAnUnfinishedApproachButDoesNotMakeALaterBehindFixAPassage() {
        val i = RadarIndex(listOf(camera())); val tracker = RadarPassageTracker()
        assertTrue(fix(tracker, i, -40.0, 1000).isEmpty())
        assertTrue(fix(tracker, i, -20.0, 2000).isEmpty())
        assertTrue(fix(tracker, i, 0.0, 3000, accuracy = 50f).isEmpty())
        assertTrue(fix(tracker, i, 20.0, 4000).isEmpty())
        assertTrue(fix(tracker, i, 40.0, 5000).isEmpty())
    }

    @Test fun reversalBeforeThePointDoesNotCreateAPassage() {
        val i = RadarIndex(listOf(camera())); val tracker = RadarPassageTracker()
        assertTrue(fix(tracker, i, -60.0, 1000).isEmpty())
        assertTrue(fix(tracker, i, -40.0, 2000).isEmpty())
        assertTrue(fix(tracker, i, -50.0, 3000, heading = 180f).isEmpty())
        assertTrue(fix(tracker, i, -60.0, 4000, heading = 180f).isEmpty())
    }

    @Test fun oppositeReturnNeedsMovementAndClosingBeforeRearmingAndLogsOncePerPass() {
        val c = camera(); val i = RadarIndex(listOf(c)); val tracker = RadarPassageTracker()
        val outbound = drive(tracker, i, listOf(-60.0, -40.0, -20.0, 0.0, 20.0, 40.0))
        assertEquals(1, outbound.size)
        // Heading alone at the same location cannot emit a new passage.
        assertTrue(fix(tracker, i, 40.0, 7000, heading = 180f).isEmpty())
        assertTrue(fix(tracker, i, 35.0, 8000, heading = 180f).isEmpty())
        val returning = drive(tracker, i, listOf(20.0, 0.0, -20.0, -40.0), 9000, heading = 180f)
        assertEquals(1, returning.size)
        assertEquals(c, returning.single().camera)
    }

    @Test fun leavingTheRearmRadiusAllowsANewSameDirectionPassAfterAParallelLoop() {
        val i = RadarIndex(listOf(camera())); val tracker = RadarPassageTracker()
        var time = 1000L
        val passages = ArrayList<RadarPassageTracker.Passage>()
        fun sample(north: Double, east: Double = 0.0, heading: Float = 0f) {
            passages.addAll(fix(tracker, i, north, time, east, heading))
            time += 1000
        }
        for (y in -40..100 step 20) sample(y.toDouble())
        assertEquals(1, passages.size)
        sample(100.0, 20.0, 90f); sample(100.0, 40.0, 90f)
        for (y in 80 downTo -100 step 20) sample(y.toDouble(), 40.0, 180f)
        sample(-100.0, 20.0, 270f); sample(-100.0, 0.0, 270f)
        assertEquals(1, passages.size) // Parallel return is outside the20m corridor.
        for (y in -80..40 step 20) sample(y.toDouble())
        assertEquals(2, passages.size)
    }

    @Test fun missingGpsBearingCanUseConsistentDisplacement() {
        val i = RadarIndex(listOf(camera()))
        val passages = drive(RadarPassageTracker(), i, listOf(-60.0, -40.0, -20.0, 0.0, 20.0, 40.0), heading = null)
        assertEquals(1, passages.size)
    }

    @Test fun resetOrIndexReplacementNeverConnectsThePreviousApproachToANewSession() {
        val c = camera(); val i = RadarIndex(listOf(c)); val tracker = RadarPassageTracker()
        fix(tracker, i, -40.0, 1000)
        tracker.reset()
        assertEquals(0, tracker.trackedCount)
        assertEquals(0L, tracker.droppedCandidates)
        assertTrue(fix(tracker, i, 40.0, 2000).isEmpty())
        assertTrue(fix(tracker, i, 60.0, 3000).isEmpty())
        tracker.reset()
        fix(tracker, i, -40.0, 1000)
        assertTrue(fix(tracker, RadarIndex(listOf(c)), 40.0, 2000).isEmpty())
        assertTrue(fix(tracker, null, 60.0, 3000).isEmpty())
    }

    @Test fun denseInputsHaveBoundedTrackingAndExposeOmittedAdmissions() {
        val cameras = List(RadarPassageTracker.MAX_TRACKED + 44) { camera(east = it * 0.01) }
        val tracker = RadarPassageTracker(); val i = RadarIndex(cameras)
        fix(tracker, i, -40.0, 1000)
        assertEquals(RadarPassageTracker.MAX_TRACKED, tracker.trackedCount)
        assertTrue(tracker.droppedCandidates >= 44)
        fix(tracker, i, -20.0, 2000)
        assertTrue(tracker.trackedCount <= RadarPassageTracker.MAX_TRACKED)
        assertTrue(tracker.droppedCandidates >= 88)
    }

    @Test fun formatKeepsCanonicalAndEachOriginalDatabasePositionUnambiguousAndLocaleIndependent() {
        val origins = RadarCamera.Source.entries.mapIndexed { n, source ->
            RadarCamera.Observation(-23.1 + n * 0.00001, -46.2 - n * 0.00001, 60,
                180f, source, false, null, RadarCamera.DirectionBasis.UNKNOWN)
        }
        val c = camera().copy(origins = origins.reversed() + origins.first())
        val tracker = RadarPassageTracker()
        val priorLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val fields = tracker.format(RadarPassageTracker.Passage(c, 0.4, 5f))
            assertEquals(c.lat, fields["radar_lat"] as Double, 0.0)
            assertEquals(c.lon, fields["radar_lon"] as Double, 0.0)
            assertEquals(RadarCamera.Source.entries.map { it.name }.sorted().joinToString("+"), fields["base_sources"])
            assertEquals(origins.size, fields["origin_count"])
            assertEquals(0, fields["origins_omitted"])
            val text = fields["origin_coords"].toString()
            for (origin in origins) assertTrue(text.contains("${origin.source.name}:${origin.lat},${origin.lon}"))
            assertTrue(text.contains("-23.1"))
            assertEquals("active_index", fields["coordinate_basis"])
            assertTrue(fields.size <= 24)
            assertTrue(fields.values.all { it.toString().length <= 600 })
        } finally { Locale.setDefault(priorLocale) }
    }

    @Test fun exceptionalOriginOverflowIsExplicitAndValuesStayBounded() {
        val originals = List(5) { n -> RadarCamera.Observation(-23.0 + n * 0.00001,
            -46.0, 60, null, RadarCamera.Source.OSM, false, null, RadarCamera.DirectionBasis.UNKNOWN) }
        val fields = RadarPassageTracker().format(RadarPassageTracker.Passage(camera().copy(origins = originals), 0.0, 5f))
        assertEquals(5, fields["origin_count"])
        assertEquals(1, fields["origins_omitted"])
        assertEquals(4, fields["origin_coords"].toString().split(';').size)
        assertEquals("OSM", fields["base_sources"])
        assertTrue(fields.values.all { it.toString().length <= 600 })
    }

    @Test fun formattedPassageContainsRadarCoordinatesButNoVehicleFixOrAbsoluteCourse() {
        val c = camera(); val tracker = RadarPassageTracker(); val i = RadarIndex(listOf(c))
        val passage = drive(tracker, i, listOf(-40.0, -20.0, 0.0, 20.0, 40.0)).single()
        val fields = tracker.format(passage)
        val allowed = setOf("passage_schema", "method", "coordinate_basis", "radar_lat", "radar_lon",
            "base_sources", "origin_coords", "origin_count", "origins_omitted", "closest_m", "accuracy_m")
        assertEquals(allowed, fields.keys)
        for (key in listOf("lat", "lon", "gps_lat", "gps_lon", "vehicle_lat", "vehicle_lon", "bearing", "heading", "gps_hdg", "route")) {
            assertFalse(key, fields.containsKey(key))
        }
        assertTrue(fields["origin_coords"].toString().contains("OSM:${c.lat},${c.lon}"))
        assertFalse(fields.toString().contains(point(20.0).first.toString()))
    }
}
