package br.com.redesurftank.havalshisuku.utils

/** Shared native-cluster conversion; keep the displayed integer identical across consumers. */
object ClusterSpeedPolicy {
    fun displayed(raw: Double, offsetEnabled: Boolean, offsetPercent: Double): Int {
        // Ramp the 1.8 km/h correction in from rest over the first 0.5 km/h.
        val adjusted = raw * 1.03 + 1.8 * (raw / 0.5).coerceIn(0.0, 1.0)
        return withOffset(adjusted, offsetEnabled, offsetPercent)
    }

    internal fun legacyDisplayed(raw: Double, offsetEnabled: Boolean, offsetPercent: Double): Int =
        withOffset(raw * 1.07 - raw / 180.0 * 0.02, offsetEnabled, offsetPercent)

    private fun withOffset(adjusted: Double, offsetEnabled: Boolean, offsetPercent: Double): Int {
        return (if (offsetEnabled) adjusted * (1.0 + offsetPercent / 100.0) else adjusted).toInt()
    }
}
