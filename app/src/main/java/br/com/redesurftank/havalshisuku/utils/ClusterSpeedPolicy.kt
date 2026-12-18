package br.com.redesurftank.havalshisuku.utils

import java.util.Locale

/** Speed conversions that remain now that the app shows the car's own gauge speed (VehicleSpeed). */
object ClusterSpeedPolicy {
    /** What v1.0 themes multiply `car.basic.vehicle_speed` by (getAdjustedSpeed in carDerivations.js). */
    private const val THEME_FACTOR = 1.07 - 0.02 / 180.0

    /** "Ajuste de velocidade" was removed; themes still ask for it and must always read it as off. */
    val RETIRED_PREFERENCES = setOf("enableSpeedAdjustment", "speedAdjustmentOffset")

    /** Backup only, while the gauge signal is missing: the gauge speed estimated from the SDK's. */
    fun displayed(raw: Double): Int =
        // Ramp the 1.8 km/h correction in from rest over the first 0.5 km/h.
        (raw * 1.03 + 1.8 * (raw / 0.5).coerceIn(0.0, 1.0)).toInt()

    /**
     * The value to send a v1.0 theme so that its built-in formula ends on exactly [shownKmh].
     * Doing it here keeps the contract: themes already installed on a car need no update.
     */
    fun themeInput(shownKmh: Int): String =
        if (shownKmh <= 0) "0" else String.format(Locale.US, "%.3f", (shownKmh + 0.5) / THEME_FACTOR)
}
