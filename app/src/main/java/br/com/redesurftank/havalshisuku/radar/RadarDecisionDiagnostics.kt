package br.com.redesurftank.havalshisuku.radar

import kotlin.math.roundToInt

/** Optional metadata only: no coordinates, absolute headings, persistent camera IDs or I/O. */
object RadarDecisionDiagnostics {
    const val INTERVAL_MS = 5_000L
    const val MAX_CANDIDATES = 3

    class Gate {
        private var last: Long? = null
        fun reset() { last = null }
        fun admit(now: Long, enabled: Boolean): Boolean {
            if (!enabled) { reset(); return false }
            if (last?.let { now - it in 0 until INTERVAL_MS } == true) return false
            last = now
            return true
        }
    }

    data class Candidate(val camera: RadarCamera, val road: CameraRoad?, val distance: Double, val reason: String)
    data class Frame(val state: String, val nearby: Int, val headingSource: String,
        val heading: Float?, val candidates: List<Candidate>)

    class Collector(private val heading: Float?, private val headingSource: String) {
        var state = "scan"
        private var seen = 0
        private val nearest = ArrayList<Candidate>(MAX_CANDIDATES + 1)
        fun record(camera: RadarCamera, road: CameraRoad?, distance: Double, reason: String) {
            seen++
            if (nearest.size == MAX_CANDIDATES && distance >= nearest.last().distance) return
            nearest.add(Candidate(camera, road, distance, reason))
            nearest.sortBy { it.distance }
            if (nearest.size > MAX_CANDIDATES) nearest.removeAt(nearest.lastIndex)
        }
        fun includeTarget(camera: RadarCamera, road: CameraRoad?, distance: Double) {
            if (nearest.any { it.camera == camera }) return
            if (nearest.size == MAX_CANDIDATES) nearest.removeAt(nearest.lastIndex)
            nearest.add(Candidate(camera, road, distance, "acquired"))
            nearest.sortBy { it.distance }
        }
        fun finish() = Frame(state, seen, headingSource, heading, nearest.toList())
    }

    /** Emits relative angular comparisons rather than either absolute heading. */
    fun candidateFields(frame: Frame, item: Candidate, slot: Int, fix: RadarAlertEngine.Fix,
        selected: Boolean): Map<String, Any?> {
        val c = item.camera
        fun delta(bearing: Float?) = if (frame.heading != null && bearing != null)
            RadarGeo.angleDiff(bearing, frame.heading).roundToInt() else null
        val normal = delta(c.bearing)
        val opposite = delta(c.bearing?.plus(180f))
        val projection = item.road?.snippet?.project(fix.lat, fix.lon)
        val roadDelta = if (projection != null && frame.heading != null)
            minOf(RadarGeo.angleDiff(frame.heading, projection.dirDeg),
                RadarGeo.angleDiff(frame.heading, projection.dirDeg + 180f)).roundToInt() else null
        fun sourceDelta(source: RadarCamera.Source) = c.observations.filter { it.source == source }
            .mapNotNull { delta(it.bearing) }.minOrNull()
        return linkedMapOf(
            "slot" to slot, "source" to c.source.code,
            "origins" to c.observations.map { it.source.code }.distinct().sorted().joinToString("+"),
            "basis" to c.effectiveDirectionBasis.name, "reason" to item.reason, "selected" to selected,
            "distance_10m" to (item.distance / 10).roundToInt() * 10,
            "bearing_present" to (c.bearing != null), "bidirectional" to c.bidirectional,
            "normal_delta" to normal, "opposite_delta" to opposite,
            "osm_delta" to sourceDelta(RadarCamera.Source.OSM),
            "antt_delta" to sourceDelta(RadarCamera.Source.ANTT),
            "road" to (item.road != null), "oneway" to item.road?.snippet?.oneway,
            "allowed" to item.road?.allowed, "road_axis_delta" to roadDelta,
            "offset_5m" to projection?.let { (it.perpM / 5).roundToInt() * 5 },
            "reverse_aligned" to (normal != null && opposite != null && normal >= 150 && opposite <= 30),
            "origin_basis" to c.observations.map {
                "${it.source.code}:${it.camera().effectiveDirectionBasis.name}"
            }.distinct().sorted().joinToString("+")
        )
    }
}
