package br.com.redesurftank.havalshisuku.managers

import br.com.redesurftank.havalshisuku.models.CarConstants
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Rules of the automatic Max A/C that need no Android: when a fan/temperature change is the person
 * taking over, what goes back to the car afterwards, and whether a saved snapshot is still valid.
 */
object MaxAcPolicy {
    /** Same value the settings screen shows while the owner has not chosen one. */
    const val DEFAULT_START_TEMP = 34.0f

    /** After Max A/C writes, the car still reports older values for a moment. */
    const val CAR_ECHO_WINDOW_MS = 4_000L

    private const val MAX_FAN = "7"
    private const val MAX_TEMP_SETPOINT = 16.0f

    private val FAN = CarConstants.CAR_HVAC_FAN_SPEED.value
    private val DRIVER = CarConstants.CAR_HVAC_DRIVER_TEMPERATURE.value
    private val PASSENGER = CarConstants.CAR_HVAC_PASS_TEMPERATURE.value
    private val POWER = CarConstants.CAR_HVAC_POWER_MODE.value
    private val AC = CarConstants.CAR_HVAC_AC_ENABLE.value
    private val AUTO = CarConstants.CAR_HVAC_AUTO_ENABLE.value
    private val SYNC = CarConstants.CAR_HVAC_SYNC_ENABLE.value

    @JvmStatic
    fun isSetpointKey(key: String?): Boolean = key == FAN || key == DRIVER || key == PASSENGER

    /**
     * A write from our own controls (bar, theme, steering wheel, viewer) ends Max A/C when it
     * changes [shown], the value on screen. Turning A/C off or AUTO on counts too: otherwise Max
     * A/C would switch it back.
     */
    @JvmStatic
    fun isUserWrite(key: String?, shown: String?, value: String?): Boolean {
        if (value == null) return false
        return when (key) {
            FAN, DRIVER, PASSENGER -> !sameNumber(shown, value, 0.05f)
            POWER, AC -> value == "0" && shown != "0"
            AUTO -> value == "1" && shown != "1"
            else -> false
        }
    }

    /**
     * A change reported by the car (its own buttons or screen). Only fan and temperature, and only
     * once the echo of our last write has passed. Fan 0 and out-of-range values are the car
     * shutting down or a missing signal, not a person.
     */
    @JvmStatic
    fun isCarSideChange(key: String?, commanded: String?, value: String?, sinceWriteMs: Long): Boolean {
        if (commanded == null || sinceWriteMs < CAR_ECHO_WINDOW_MS) return false
        val number = value?.trim()?.toFloatOrNull() ?: return false
        return when (key) {
            FAN -> number in 1f..7f && !sameNumber(commanded, value, 0.05f)
            DRIVER, PASSENGER -> number in 16f..32f && !sameNumber(commanded, value, 0.45f)
            else -> false
        }
    }

    /** Trigger of the one check made some seconds after the app starts with the car already on. */
    const val STARTUP_TRIGGER = "startup_ready_poll"

    /**
     * The start-up check runs late (20 s): a climate choice made meanwhile stands. Turning the car
     * on again is a new start and is not held back.
     */
    @JvmStatic
    fun yieldsToUser(trigger: String?, userChanged: Boolean): Boolean =
        userChanged && trigger == STARTUP_TRIGGER

    /**
     * Before Max A/C runs there is no write of ours to compare with, so a choice made on the car
     * shows as one valid setting replacing another. With AUTO on the car moves the fan by itself.
     */
    @JvmStatic
    fun isCarSideChoice(key: String?, previous: String?, value: String?, auto: String?): Boolean {
        val before = previous?.trim()?.toFloatOrNull() ?: return false
        val range = when (key) {
            FAN -> if (auto?.trim() == "1") return false else 1f..7f
            DRIVER, PASSENGER -> 16f..32f
            else -> return false
        }
        return before in range && isCarSideChange(key, previous, value, CAR_ECHO_WINDOW_MS)
    }

    /**
     * What to write after the person took over [touchedKey] with [touchedValue]: the settings from
     * before Max A/C, without undoing what was just chosen. Ordered: sync first (it makes one
     * temperature follow the other), power last (other writes can turn the A/C on).
     */
    @JvmStatic
    fun restoreAfterUserChange(
        previous: Map<String, String?>,
        touchedKey: String,
        touchedValue: String
    ): LinkedHashMap<String, String> {
        val plan = LinkedHashMap<String, String>()
        previous[SYNC]?.let { plan[SYNC] = it }
        val fanOrAuto = touchedKey == FAN || touchedKey == AUTO
        for ((key, value) in previous) {
            if (value == null || key == SYNC || key == POWER || key == AC) continue
            // The fan level belongs to whoever chose it, and restoring AUTO would override it.
            if (fanOrAuto && (key == FAN || key == AUTO)) continue
            // With AUTO on before, the car picks the fan; writing a level would leave AUTO.
            if (key == FAN && previous[AUTO] == "1") continue
            plan[key] = value
        }
        if (touchedKey == DRIVER || touchedKey == PASSENGER) {
            plan.remove(touchedKey)
            val other = if (touchedKey == DRIVER) PASSENGER else DRIVER
            if (previous[SYNC] == "1") plan[other] = touchedValue
        }
        if (touchedKey == POWER || touchedKey == AC) plan[touchedKey] = touchedValue
        return plan
    }

    /**
     * The snapshot survives a process restart so the original settings are not lost while the car
     * sits at fan 7 / 16 °C. If the car is no longer there, it is left over from another trip.
     */
    @JvmStatic
    fun isSnapshotStillValid(currentFan: String?, currentDriverTemp: String?): Boolean =
        sameNumber(currentFan, MAX_FAN, 0.05f) &&
            sameNumber(currentDriverTemp, MAX_TEMP_SETPOINT.toString(), 0.05f)

    /** The car only takes half degrees (it turned 17.9 into 17.5). */
    @JvmStatic
    fun toHalfDegree(value: Float): String =
        String.format(Locale.US, "%.1f", (value * 2f).roundToInt() / 2f)

    private fun sameNumber(a: String?, b: String?, tolerance: Float): Boolean {
        val x = a?.trim()?.toFloatOrNull() ?: return false
        val y = b?.trim()?.toFloatOrNull() ?: return false
        return abs(x - y) <= tolerance
    }
}
