package br.com.redesurftank.havalshisuku.radar

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Geometric crossings of active database points; independent of alert admission and display.
 * Coordinates used for motion stay in memory. Only format() projects radar coordinates to logs. */
class RadarPassageTracker {
    companion object {
        const val CORRIDOR_M = 20.0
        const val SIDE_M = 8.0
        const val MONITOR_M = 100.0
        const val REARM_M = 80.0
        const val OPPOSITE_REARM_M = 30.0
        const val MAX_ACCURACY_M = 15f
        const val MIN_SPEED_MPS = 2f
        const val MAX_SPEED_MPS = 70f
        const val MAX_GAP_MS = 5_000L
        const val MAX_TRACKED = 256
        const val MAX_EXAMINED = 4_096
        private const val MAX_ORIGINS = 4
        private const val TURN_DEG = 60f
        private const val REVERSE_DEG = 120f
    }

    data class Passage(val camera: RadarCamera, val closestM: Double, val accuracyM: Float)
    private data class Point(val lat: Double, val lon: Double, val time: Long,
        val accuracy: Float, val bearing: Float?, val speed: Float)
    private class Track {
        var approach: Float? = null
        var crossed = false
        var closest = Double.POSITIVE_INFINITY
        var accuracy = 0f
        var locked = false
        var passageHeading: Float? = null
        var reverseDistance: Double? = null
        var reverseHeading: Float? = null
        fun clearApproach() { approach = null; crossed = false; closest = Double.POSITIVE_INFINITY; accuracy = 0f }
        fun unlock() { clearApproach(); locked = false; passageHeading = null; reverseDistance = null; reverseHeading = null }
    }

    private var activeIndex: RadarIndex? = null
    private var previous: Point? = null
    private var headingAnchor: Point? = null
    private var lastHeading: Float? = null
    private val tracks = LinkedHashMap<RadarCamera, Track>()
    /** Admission/check limits, not a count of confirmed missed passages. Reset per tracking session. */
    var droppedCandidates: Long = 0
        private set
    val trackedCount: Int get() = tracks.size

    fun reset() {
        activeIndex = null; previous = null; headingAnchor = null; lastHeading = null
        tracks.clear(); droppedCandidates = 0
    }

    private fun breakMotion() {
        previous = null; headingAnchor = null; lastHeading = null
        val entries = tracks.entries.iterator()
        while (entries.hasNext()) {
            val track = entries.next().value
            if (!track.locked) entries.remove() else {
                track.clearApproach(); track.reverseDistance = null; track.reverseHeading = null
            }
        }
    }

    fun onFix(index: RadarIndex?, lat: Double, lon: Double, elapsedMs: Long,
        accuracyM: Float?, bearing: Float?, speedMps: Float?): List<Passage> {
        if (index !== activeIndex) { reset(); activeIndex = index }
        if (index == null) return emptyList()
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0 ||
            elapsedMs < 0 || accuracyM == null || !accuracyM.isFinite() || accuracyM !in 0f..MAX_ACCURACY_M ||
            speedMps == null || !speedMps.isFinite() || speedMps !in MIN_SPEED_MPS..MAX_SPEED_MPS) {
            breakMotion(); return emptyList()
        }
        val point = Point(lat, lon, elapsedMs, accuracyM,
            bearing?.takeIf { it.isFinite() }?.let(RadarGeo::normalize), speedMps)
        val old = previous
        val step = old?.let { RadarGeo.distanceM(it.lat, it.lon, lat, lon) } ?: 0.0
        if (old != null) {
            val gap = elapsedMs - old.time
            val seconds = gap / 1000.0
            val error = old.accuracy + accuracyM
            val maxHop = minOf(MAX_SPEED_MPS * seconds + error,
                2 * maxOf(old.speed, speedMps) * seconds + error + 5.0)
            if (gap <= 0 || gap > MAX_GAP_MS || step > maxHop) {
                breakMotion(); previous = point; headingAnchor = point; lastHeading = point.bearing
                return emptyList()
            }
        }
        val segmentHeading = old?.takeIf { step >= 5.0 }?.let { RadarGeo.bearingDeg(it.lat, it.lon, lat, lon) }
        if (point.bearing != null && segmentHeading != null && RadarGeo.angleDiff(point.bearing, segmentHeading) > TURN_DEG) {
            breakMotion(); previous = point; headingAnchor = point; lastHeading = point.bearing
            return emptyList()
        }
        val anchor = headingAnchor ?: point.also { headingAnchor = it }
        val displacementHeading = if (RadarGeo.distanceM(anchor.lat, anchor.lon, lat, lon) >= 5.0)
            RadarGeo.bearingDeg(anchor.lat, anchor.lon, lat, lon).also { headingAnchor = point } else null
        val heading = point.bearing ?: displacementHeading ?: lastHeading
        if (point.bearing != null) headingAnchor = point
        lastHeading = heading
        val turned = point.bearing != null && old?.bearing != null && RadarGeo.angleDiff(point.bearing, old.bearing) > TURN_DEG
        val continuous = old != null && !turned
        val entries = tracks.entries.iterator()
        while (entries.hasNext()) {
            val (camera, track) = entries.next()
            val distance = RadarGeo.distanceM(lat, lon, camera.lat, camera.lon)
            if (distance > MONITOR_M) entries.remove()
            else if (track.locked && distance > REARM_M) track.unlock()
            else if (turned && !track.locked) track.clearApproach()
        }

        // The swept circle also sees a radar between two valid fixes even if it is now >100 m away.
        val centerLat = if (continuous) (old!!.lat + lat) / 2 else lat
        val centerLon = if (continuous) (old!!.lon + lon) / 2 else lon
        val radius = if (continuous) step / 2 + MONITOR_M else MONITOR_M
        val candidates = index.candidates(centerLat, centerLon, radius)
        val passages = ArrayList<Passage>()
        for ((position, cameraIndex) in candidates.withIndex()) {
            if (position >= MAX_EXAMINED) {
                droppedCandidates += candidates.size - position
                break
            }
            val camera = index.cameras[cameraIndex]
            val distance = RadarGeo.distanceM(lat, lon, camera.lat, camera.lon)
            val nearest = if (continuous) segmentDistance(old!!, point, camera) else distance
            if (distance > MONITOR_M && nearest > CORRIDOR_M) continue
            var track = tracks[camera]
            if (track == null) {
                if (tracks.size >= MAX_TRACKED) { droppedCandidates++; continue }
                track = Track()
                tracks[camera] = track
            }
            if (heading == null) continue
            val current = relative(point, camera, heading)
            if (track.locked) {
                val reversed = track.passageHeading?.let { RadarGeo.angleDiff(it, heading) >= REVERSE_DEG } == true
                if (reversed && distance >= OPPOSITE_REARM_M && current.first >= SIDE_M + accuracyM && current.second <= CORRIDOR_M) {
                    val before = track.reverseDistance
                    val sameHeading = track.reverseHeading?.let { RadarGeo.angleDiff(it, heading) <= TURN_DEG } == true
                    track.reverseDistance = distance; track.reverseHeading = heading
                    if (before != null && sameHeading && distance <= before - 2.0) track.unlock() else continue
                } else { track.reverseDistance = null; track.reverseHeading = null; continue }
            }
            val approach = track.approach
            if (approach != null && RadarGeo.angleDiff(approach, heading) > TURN_DEG) track.clearApproach()
            if (track.approach == null) {
                val oldSide = if (continuous) relative(old!!, camera, heading) else null
                if ((current.first >= SIDE_M + accuracyM && current.second <= CORRIDOR_M) ||
                    (oldSide != null && oldSide.first >= SIDE_M + old!!.accuracy && oldSide.second <= CORRIDOR_M && nearest <= CORRIDOR_M)) {
                    track.approach = heading
                    track.closest = nearest
                    track.accuracy = maxOf(accuracyM, old?.accuracy ?: accuracyM)
                } else continue
            }
            val direction = track.approach!!
            val side = relative(point, camera, direction)
            if (side.second > CORRIDOR_M) { track.clearApproach(); continue }
            track.closest = minOf(track.closest, nearest)
            track.accuracy = maxOf(track.accuracy, accuracyM)
            if (continuous) {
                val priorSide = relative(old!!, camera, direction)
                if (priorSide.first >= 0 && side.first <= 0 && nearest <= CORRIDOR_M) track.crossed = true
            }
            // Each side must exceed the geometric margin AND the reported uncertainty.
            // At accuracy15m, a stationary ±10m wobble cannot arm/cross the point.
            if (track.crossed && side.first <= -(SIDE_M + track.accuracy) && track.closest <= CORRIDOR_M) {
                passages.add(Passage(camera, track.closest, track.accuracy))
                track.locked = true; track.passageHeading = direction
                track.clearApproach(); track.reverseDistance = null; track.reverseHeading = null
            }
        }
        previous = point
        return passages
    }

    /** Signed metres to the radar in the approach direction, and absolute lateral offset. */
    private fun relative(point: Point, camera: RadarCamera, heading: Float): Pair<Double, Double> {
        val north = (camera.lat - point.lat) * RadarGeo.METERS_PER_DEG
        val east = (camera.lon - point.lon) * RadarGeo.METERS_PER_DEG * cos(Math.toRadians((camera.lat + point.lat) / 2))
        val angle = Math.toRadians(heading.toDouble())
        return (north * cos(angle) + east * sin(angle)) to abs(east * cos(angle) - north * sin(angle))
    }

    private fun segmentDistance(a: Point, b: Point, camera: RadarCamera): Double {
        val scale = RadarGeo.METERS_PER_DEG * cos(Math.toRadians(camera.lat))
        val x = (a.lon - camera.lon) * scale
        val y = (a.lat - camera.lat) * RadarGeo.METERS_PER_DEG
        val dx = (b.lon - a.lon) * scale
        val dy = (b.lat - a.lat) * RadarGeo.METERS_PER_DEG
        val square = dx * dx + dy * dy
        val t = if (square > 0) (-(x * dx + y * dy) / square).coerceIn(0.0, 1.0) else 0.0
        return hypot(x + t * dx, y + t * dy)
    }

    /** Authorized exception: positions belong to database observations, never to GPS fixes. */
    fun format(passage: Passage): Map<String, Any?> {
        data class Origin(val source: String, val lat: Double, val lon: Double)
        fun coordinate(value: Double) = if (value == 0.0) 0.0 else value
        val originals = passage.camera.observations.map { Origin(it.source.name, coordinate(it.lat), coordinate(it.lon)) }
            .distinct().sortedWith(compareBy<Origin> { it.source }.thenBy { it.lat }.thenBy { it.lon })
        val retained = originals.take(MAX_ORIGINS)
        return linkedMapOf(
            "passage_schema" to 1, "method" to "geometric_crossing", "coordinate_basis" to "active_index",
            "radar_lat" to coordinate(passage.camera.lat), "radar_lon" to coordinate(passage.camera.lon),
            "base_sources" to originals.map { it.source }.distinct().sorted().joinToString("+"),
            "origin_coords" to retained.joinToString(";") { "${it.source}:${it.lat},${it.lon}" },
            "origin_count" to originals.size, "origins_omitted" to (originals.size - retained.size),
            "closest_m" to passage.closestM.roundToInt(), "accuracy_m" to passage.accuracyM.roundToInt()
        )
    }
}
