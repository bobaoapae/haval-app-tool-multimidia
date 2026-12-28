package br.com.redesurftank.havalshisuku.utils

import java.util.Locale

/** Speed conversions that remain now that the app shows the car's own gauge speed (VehicleSpeed). */
object ClusterSpeedPolicy {
    /** What v1.0 themes multiply `car.basic.vehicle_speed` by (getAdjustedSpeed in carDerivations.js). */
    private const val THEME_FACTOR = 1.07 - 0.02 / 180.0

    /** "Ajuste de velocidade" was removed; themes still ask for it and must always read it as off. */
    val RETIRED_PREFERENCES = setOf("enableSpeedAdjustment", "speedAdjustmentOffset")

    /** Fallback only, while the gauge signal is missing or late: the formula the app used before it. */
    fun displayed(raw: Double): Int = (raw * 1.07 - raw / 180 * 0.02).toInt()

    /**
     * The value to send a v1.0 theme so that its built-in formula ends on exactly [shownKmh].
     * Doing it here keeps the contract: themes already installed on a car need no update.
     */
    fun themeInput(shownKmh: Int): String =
        if (shownKmh <= 0) "0" else String.format(Locale.US, "%.3f", (shownKmh + 0.5) / THEME_FACTOR)
}
