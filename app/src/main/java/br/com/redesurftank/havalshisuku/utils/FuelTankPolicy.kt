package br.com.redesurftank.havalshisuku.utils

import java.util.Locale

/** Project defaults, not a claim that every model year has the same physical tank. */
data class FuelTankConfig(val capacityLiters: Double, val source: String, val variant: String)

object FuelTankPolicy {
    /** Unrecognised model (owner, 2026-12-18). The themes start on the same value. */
    const val DEFAULT_LITERS = 60.0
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
        if (manualCapacity != null && validCapacity(manualCapacity)) return FuelTankConfig(manualCapacity, "manual", code)
        val automatic = capacities[code]
        return FuelTankConfig(automatic ?: DEFAULT_LITERS, if (automatic == null) "default" else "automatic", code)
    }
}
