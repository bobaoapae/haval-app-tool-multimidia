package br.com.redesurftank.havalshisuku.utils

import java.util.Locale

/** Project defaults, not a claim that every model year has the same physical tank. */
data class FuelTankConfig(val capacityLiters: Double?, val source: String, val variant: String) {
    val available: Boolean get() = capacityLiters != null
}

object FuelTankPolicy {
    private val capacities = mapOf(
        "CC6470AH06DHEV" to 60.0, "CC6470AH06JHEV" to 60.0,
        "CC6470AH05NPHEV" to 55.0, "CC6470AH25DPHEV" to 55.0,
        "CC6470AH25MPHEV" to 55.0, "CC6470BK23CPHEV" to 55.0,
        "CC6470BK23EPHEV" to 55.0
    )
    fun isKnownVariant(value: String): Boolean = capacities.containsKey(normalizeVariant(value))
    fun normalizeVariant(value: String) = value.trim().uppercase(Locale.ROOT)
    fun validCapacity(value: Double?) = value != null && value.isFinite() && value > 0 && value <= 200
    fun parseManualCapacity(text: String): Double? {
        val normalized = text.trim().replace(',', '.')
        if (!Regex("[0-9]+(?:\\.[0-9]+)?").matches(normalized)) return null
        return normalized.toDoubleOrNull()?.takeIf { validCapacity(it) }
    }
    fun resolve(variant: String, manualCapacity: Double?): FuelTankConfig {
        val code = normalizeVariant(variant)
        if (validCapacity(manualCapacity)) return FuelTankConfig(manualCapacity, "manual", code)
        val automatic = capacities[code]
        return FuelTankConfig(automatic ?: 55.0, if (automatic == null) "default" else "automatic", code)
    }
    // Anchors from the measured HEV2 MY25 profile. Below the lowest anchor use SDK.
    private val calibration = listOf(41 to 7.0, 94 to 9.0, 200 to 15.0,
        500 to 30.5, 800 to 46.2, 1000 to 59.0)

    fun displayLiters(percent: Double?, raw113: Int?, config: FuelTankConfig): Double? {
        if (config.variant == "CC6470AH06DHEV" && config.capacityLiters == 60.0 && raw113 != null) {
            for ((left, right) in calibration.zipWithNext()) {
                if (raw113 in left.first..right.first) {
                    val fraction = (raw113 - left.first).toDouble() / (right.first - left.first)
                    return left.second + fraction * (right.second - left.second)
                }
            }
        }
        return estimatedLiters(percent, config.capacityLiters)
    }

    fun estimatedLiters(percent: Double?, capacity: Double?): Double? =
        if (percent != null && percent.isFinite() && percent in 0.0..100.0 && validCapacity(capacity))
            percent * capacity!! / 100.0 else null
}
