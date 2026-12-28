package br.com.redesurftank.havalshisuku.projectors

/**
 * Keeps the theme (D3) and the wallpaper (D1) hidden for [HOLD_MS] after the car starts, so the
 * car's own start animation plays to its end.
 *
 * "Start" is the main screen going from off to on (`car.basic.engine_state`). When Impulse itself
 * starts with the screen already on, the real start time is unknown: soon after a head-unit boot
 * the hold counts from the first reading; later (the app restarting on a drive) there is no hold.
 * Repeated "on" states (11, 12, 13) never extend it.
 *
 * Owner, 2026-12-23: the theme showed about 2 s before the animation ended, which takes about 3 s.
 */
internal class CarStartHoldState {
    companion object {
        const val HOLD_MS = 3000L
        const val BOOT_WINDOW_MS = 120_000L
    }

    private var screenOn: Boolean? = null
    private var untilMs = 0L

    /** An engine-state event. True when it starts a hold. [nowMs] is time since boot. */
    @Synchronized
    fun onScreen(on: Boolean, nowMs: Long): Boolean {
        val before = screenOn
        screenOn = on
        if (!on) {
            untilMs = 0L
            return false
        }
        if (before == true || (before == null && nowMs >= BOOT_WINDOW_MS)) return false
        untilMs = nowMs + HOLD_MS
        return true
    }

    /**
     * Time left to stay hidden, 0 when free. [readOn] is only used before the first event: later
     * the cached reading can lag behind the event and would restart the hold.
     */
    @Synchronized
    fun remainingMs(readOn: Boolean, nowMs: Long): Long {
        if (screenOn == null && readOn) onScreen(true, nowMs)
        return (untilMs - nowMs).coerceAtLeast(0L)
    }
}

/** The one hold shared by both displays, so they appear together. */
internal object CarStartHold {
    private val state = CarStartHoldState()

    fun onScreen(on: Boolean) {
        if (state.onScreen(on, android.os.SystemClock.elapsedRealtime())) {
            br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger.log(
                "car_start_hold",
                mapOf("maxMs" to CarStartHoldState.HOLD_MS)
            )
        }
    }

    fun remainingMs(readOn: Boolean): Long =
        state.remainingMs(readOn, android.os.SystemClock.elapsedRealtime())
}
