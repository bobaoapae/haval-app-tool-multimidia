package br.com.redesurftank.havalshisuku.navigation

/**
 * iAP2 route guidance maneuver types (RouteGuidanceManeuverUpdate.ManeuverType), as the OEM
 * RouteGuidanceInfo.mManeuverType carries them, mapped to the AA turn tokens the HUD and the
 * shared TBT card already draw.
 *
 * Evidence: on the car (11-27 07:45) Apple Maps sent type 11 ("proceed to the beginning of the
 * route") exactly while the route state was 6 (proceed to route), as the iAP2 table predicts.
 * Every type is still recorded in carplay_guidance_trace, so a wrong entry shows up on a drive.
 * Unknown types return "" and the card stays text-only (no invented arrow).
 */
object CarPlayManeuvers {
    data class Turn(val token: String, val roundaboutExit: Int? = null)

    private val TABLE: Map<Int, String> = mapOf(
        1 to "TURN_LEFT", 2 to "TURN_RIGHT", 3 to "STRAIGHT", 4 to "U_TURN", 5 to "STRAIGHT",
        6 to "ROUNDABOUT", 7 to "ROUNDABOUT", 8 to "OFF_RAMP", 9 to "ON_RAMP",
        10 to "DESTINATION", 11 to "DEPART", 12 to "DESTINATION",
        13 to "KEEP_LEFT", 14 to "KEEP_RIGHT", 15 to "FERRY", 16 to "FERRY", 17 to "FERRY",
        18 to "U_TURN", 19 to "U_TURN", 20 to "TURN_LEFT", 21 to "TURN_RIGHT",
        22 to "OFF_RAMP_LEFT", 23 to "OFF_RAMP_RIGHT", 24 to "DESTINATION", 25 to "DESTINATION",
        26 to "U_TURN", 27 to "DESTINATION",
        47 to "SHARP_LEFT", 48 to "SHARP_RIGHT", 49 to "SLIGHT_LEFT", 50 to "SLIGHT_RIGHT",
        51 to "MERGE", 52 to "KEEP_LEFT", 53 to "KEEP_RIGHT"
    )

    /** 28..46 are "roundabout exit 1..19". 0 (no turn) and unknown types give null. */
    fun turnFor(maneuverType: Int): Turn? = when (maneuverType) {
        in 28..46 -> Turn("ROUNDABOUT", maneuverType - 27)
        else -> TABLE[maneuverType]?.let { Turn(it) }
    }

    /** Whole number, or one decimal separator with 1-2 digits: never a thousands-grouped value. */
    private val UNAMBIGUOUS = Regex("""\d{1,6}([.,]\d{1,2})?""")

    /**
     * Display strings are locale-formatted ("150", "2,2"). "1,234" may be 1.234 or 1234, so a
     * separator followed by three digits gives null instead of a guess. Meters only for metric
     * units; other units keep their text and give null rather than a converted guess.
     */
    fun meters(display: String?, unit: CarPlayDistanceUnit): Int? {
        val text = display?.trim()?.takeIf { UNAMBIGUOUS.matches(it) } ?: return null
        val value = text.replace(',', '.').toDoubleOrNull() ?: return null
        if (value < 0 || value > 20_000_000) return null
        return when (unit) {
            CarPlayDistanceUnit.METERS -> value.toInt()
            CarPlayDistanceUnit.KILOMETERS -> (value * 1000).toInt()
            else -> null
        }
    }
}
