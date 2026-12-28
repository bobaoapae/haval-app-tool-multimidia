package br.com.redesurftank.havalshisuku.utils

import android.content.SharedPreferences
import android.os.SystemClock
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Local-only configuration; no telemetry consent, network or PostHog dependency. */
object FuelTankConfigStore {
    private val executor = Executors.newSingleThreadExecutor { task -> Thread(task, "FuelTankIdentity").apply { isDaemon = true } }
    private var lastRequest = Long.MIN_VALUE
    private var running = false
    private val manualKey get() = SharedPreferencesKeys.FUEL_TANK_CAPACITY_OVERRIDE.key
    private val variantKey get() = SharedPreferencesKeys.FUEL_TANK_VARIANT.key

    fun get(prefs: SharedPreferences): FuelTankConfig {
        val values = prefs.all
        val manual = (values[manualKey] as? Number)?.toDouble()
        val variant = values[variantKey] as? String ?: ""
        return FuelTankPolicy.resolve(variant, manual)
    }
    fun setManualCapacity(prefs: SharedPreferences, text: String): Boolean {
        val value = FuelTankPolicy.parseManualCapacity(text) ?: return false
        return prefs.edit().putFloat(manualKey, value.toFloat()).commit()
    }
    fun resetAutomatic(prefs: SharedPreferences): Boolean = prefs.edit().remove(manualKey).commit()

    /** Trigger at UI/bridge reads and services-ready. Throttled; never blocks rendering. */
    @Synchronized fun requestVariantRefresh(prefs: SharedPreferences) {
        val now = SystemClock.elapsedRealtime()
        val knownIdentity = FuelTankPolicy.isKnownVariant(get(prefs).variant)
        val interval = if (knownIdentity) 300_000L else 30_000L
        if (running || (lastRequest != Long.MIN_VALUE && now - lastRequest < interval)) return
        running = true
        lastRequest = now
        executor.execute {
            try {
                val process = ProcessBuilder("/system/bin/getprop", "persist.bean.configure.code").redirectErrorStream(true).start()
                val code = try {
                    if (!process.waitFor(2, TimeUnit.SECONDS) || process.exitValue() != 0) return@execute
                    process.inputStream.bufferedReader().use { it.readText().trim() }
                } finally {
                    process.destroy()
                }
                // Empty/error output is not a newly identified model. Preserve last known identity.
                if (Regex("[A-Za-z0-9]{5,64}").matches(code)) {
                    val normalized = FuelTankPolicy.normalizeVariant(code)
                    if (prefs.all[variantKey] != normalized) prefs.edit().putString(variantKey, normalized).apply()
                }
            } catch (_: Exception) {
                // Services may not yet be ready. A subsequent lifecycle/read can retry.
            } finally {
                synchronized(this) { running = false }
            }
        }
    }
}
