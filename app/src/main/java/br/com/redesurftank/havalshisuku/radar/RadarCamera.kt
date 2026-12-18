package br.com.redesurftank.havalshisuku.radar

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * One fixed speed camera. [bearing] retains the source azimuth (degrees, 0 = north,
 * clockwise). [directionBasis] identifies its meaning for travel and road association.
 * [limitKmh] is null when the source has no usable limit.
 */
data class RadarCamera(
    val lat: Double,
    val lon: Double,
    val limitKmh: Int?,
    val bearing: Float?,
    val source: Source,
    val bidirectional: Boolean = false,
    val kind: Int? = null,
    val directionBasis: DirectionBasis = DirectionBasis.LEGACY,
    /** Unmerged source observations; source caches remain independent. */
    val origins: List<Observation> = emptyList()
) {
    enum class DirectionBasis { LEGACY, TRAFFIC, ANTT_INFERRED, OSM_ORIENTATION, OSM_WAY_ORIENTATION, UNKNOWN }

    data class Observation(
        val lat: Double,
        val lon: Double,
        val limitKmh: Int?,
        val bearing: Float?,
        val source: Source,
        val bidirectional: Boolean,
        val kind: Int?,
        val directionBasis: DirectionBasis
    ) {
        fun camera() = RadarCamera(lat, lon, limitKmh, bearing, source, bidirectional, kind, directionBasis)
    }

    val effectiveDirectionBasis: DirectionBasis
        get() = if (directionBasis != DirectionBasis.LEGACY) directionBasis else when (source) {
            Source.OSM -> DirectionBasis.OSM_ORIENTATION
            Source.ANTT -> DirectionBasis.ANTT_INFERRED
        }

    /**
     * An orientation alone cannot rule out an approach from either direction. OSM's
     * `direction=forward|backward` can: on a node of the way it names the traffic the camera
     * applies to, relative to the way (port to v10, 2026-12-03: as an axis only, OSM-only
     * cameras on two-way roads would alert the opposite way too).
     */
    val enforcedBearing: Float?
        get() = bearing.takeIf {
            effectiveDirectionBasis == DirectionBasis.TRAFFIC || effectiveDirectionBasis == DirectionBasis.ANTT_INFERRED ||
                effectiveDirectionBasis == DirectionBasis.OSM_WAY_ORIENTATION
        }

    val observations: List<Observation>
        get() = origins.ifEmpty {
            listOf(Observation(lat, lon, limitKmh, bearing, source, bidirectional, kind, directionBasis))
        }

    enum class Source(val code: String) {
        /** OpenStreetMap `highway=speed_camera` (ODbL). */
        OSM("o"),
        /** ANTT "Dados dos Radares", federal concession highways (CC-BY). */
        ANTT("a");

        companion object {
            fun fromCode(code: String): Source? = entries.firstOrNull { it.code == code }
        }
    }
}

/** Flat-earth maths: good to well under 1 % at the few-km range alerts work in. */
object RadarGeo {
    private const val EARTH_M = 6_371_000.0
    /** Metres per degree of latitude (and of longitude at the equator). */
    const val METERS_PER_DEG = 111_320.0

    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val x = Math.toRadians(lon2 - lon1) * cos(Math.toRadians((lat1 + lat2) / 2))
        val y = Math.toRadians(lat2 - lat1)
        return EARTH_M * hypot(x, y)
    }

    /** Initial bearing from point 1 to point 2, degrees 0..360 (0 = north, clockwise). */
    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val x = Math.toRadians(lon2 - lon1) * cos(Math.toRadians((lat1 + lat2) / 2))
        val y = Math.toRadians(lat2 - lat1)
        return normalize(Math.toDegrees(atan2(x, y)).toFloat())
    }

    /** Smallest angle between two bearings, 0..180. */
    fun angleDiff(a: Float, b: Float): Float {
        val d = abs(normalize(a) - normalize(b))
        return if (d > 180f) 360f - d else d
    }

    fun normalize(deg: Float): Float = ((deg % 360f) + 360f) % 360f

    /** OSM `direction`: degrees or a compass point; null for anything else (both, forward, ...). */
    fun parseCompass(raw: String?): Float? {
        val text = raw?.trim()?.uppercase() ?: return null
        text.toFloatOrNull()?.let { return if (it.isFinite()) normalize(it) else null }
        val points = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
        val i = points.indexOf(text)
        return if (i >= 0) i * 22.5f else null
    }

    /** "60", "60 km/h", "60;80" -> 60. Plausible limits only (10..150), else null. */
    fun parseLimit(raw: String?): Int? {
        val digits = raw?.trim()?.takeWhile { it.isDigit() } ?: return null
        val n = digits.toIntOrNull() ?: return null
        return n.takeIf { it in 10..150 }
    }

    fun roundBearing(deg: Float?): Int? = deg?.let { normalize(it).roundToInt() % 360 }
}
