package br.com.redesurftank.havalshisuku.projectors

/**
 * "Ready to refuel" as an INFO warning (docs/architecture/refuel-ready-alert.md).
 *
 * Measured on the car 2026-12-04, twice: pressing the fuel-door button adds
 * [REFUEL_READY_ID] to `car.ipk_setting.alarm_his_info_list`, the cluster's own warning list,
 * at the moment the stock cluster shows its refuel popup. The list is a history: the id stays
 * there until the head unit restarts, long after the popup is gone. So only the id being newly
 * added counts.
 *
 * The projector then raises the normal warning state, which lets the car's own popup through, and
 * tells the theme `warningKind = "info"` so its label reads a white INFO instead of the red WARN.
 * A real CAN warning showing at the same time wins: the kind stays "warn".
 *
 * How long: the popup shows the tank's pressure release as a percentage and closes a few seconds
 * after it reaches 100 % (owner, 2026-12-05). The car reports that percentage as the unnamed
 * vendor property [UNLOCK_PERCENT_PROPERTY_ID] (11 updates 0..100, then it stays 100 while the door
 * is unlocked, ~11 min). Nothing marks the popup closing, so the INFO ends [AFTER_UNLOCK_MS] after
 * 100 %, which follows a slow release too. See [decide].
 */
internal object RefuelReadyAlert {
    const val REFUEL_READY_ID = "Msg_IP_Notification_Important_063"

    /** Unlock percentage, 0..100 (measured 2026-12-04; name unknown, hex id only). */
    const val UNLOCK_PERCENT_PROPERTY_ID = 0x214053fc

    /** INFO kept up after 100 %: ~4 s for the popup to close, plus 500 ms the owner asked for. */
    const val AFTER_UNLOCK_MS = 4500L

    /** Never hold the INFO longer than this, whatever the percentage does. */
    const val MAX_MS = 30_000L

    /** When the percentage cannot be read at all, fall back to the observed 5 s plus the same 500 ms. */
    const val NO_READING_MS = 5500L

    /** How often the percentage is read while the INFO is up. */
    const val POLL_MS = 250L

    /** After a car card appears, how long and how often to look for a release in progress. */
    const val WATCH_MS = 2_000L
    const val WATCH_POLL_MS = 100L

    const val KIND_WARN = "warn"
    const val KIND_INFO = "info"

    /**
     * True when [current] holds the refuel id and [previous] did not. The first list seen
     * (previous == null) never triggers: after an app restart mid-trip the id may be left over
     * from an earlier press, and the car's list resets at every head-unit start anyway.
     */
    fun isNewlyAdded(previous: String?, current: String?): Boolean {
        if (previous == null || current == null) return false
        return hasRefuelId(current) && !hasRefuelId(previous)
    }

    /** Exact match on one list item: the list looks like `{Msg_..._001,Msg_..._063}`. */
    fun hasRefuelId(list: String): Boolean =
        list.trim().removePrefix("{").removeSuffix("}")
            .split(',')
            .any { it.trim() == REFUEL_READY_ID }

    /** The label the theme shows: INFO only when the refuel info alone holds the state up. */
    fun warningKind(hasCanWarning: Boolean, refuelInfoActive: Boolean): String =
        if (refuelInfoActive && !hasCanWarning) KIND_INFO else KIND_WARN

    /** The raw property value as a percentage, or null when it is missing or not a number. */
    fun parsePercent(raw: String?): Int? =
        raw?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() }?.toInt()

    /**
     * True while the tank is being released: the percentage is between its two resting values
     * (0 locked, 100 unlocked) or went up since [previous]. The fall back to 0 does not count.
     */
    fun isReleasing(previous: Int?, current: Int?): Boolean =
        current != null && (current in 1..99 || (previous != null && current > previous))

    /**
     * Whether the INFO should end now.
     *
     * @param elapsedMs time since the INFO started
     * @param unlockedForMs time since the percentage first read 100, or null if it has not yet
     * @param anyReading whether the percentage has been read at least once
     */
    fun decide(elapsedMs: Long, unlockedForMs: Long?, anyReading: Boolean): Boolean = when {
        elapsedMs >= MAX_MS -> true
        unlockedForMs != null -> unlockedForMs >= AFTER_UNLOCK_MS
        !anyReading -> elapsedMs >= NO_READING_MS
        else -> false
    }
}
