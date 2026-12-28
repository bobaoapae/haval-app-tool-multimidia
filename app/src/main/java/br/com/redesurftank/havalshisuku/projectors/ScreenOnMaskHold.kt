package br.com.redesurftank.havalshisuku.projectors

/**
 * Keeps the D3 native masks (insets) down while the car plays its own animation after the main
 * screen turns on.
 *
 * Car logs from 2026-12-18 to 12-20: on every screen-on with the theme already loaded, the masks
 * went up 0.1–0.3 s after screen-on, and the car's card moved off 0 about 2.3 s later. The owner
 * sees the insets before the wallpaper while the car's animation runs. Reading card 0 as "car
 * animation still on" is inferred from that timing, so the hold is capped at [MAX_HOLD_MS]: a
 * car that stays on card 0 only gets its masks that much later.
 */
internal object ScreenOnMaskHold {
    const val MAX_HOLD_MS = 4000L

    /** Deadline to hold until after a screen-on, or 0 for no hold (the car is past card 0). */
    fun deadlineAfterScreenOn(card: Int, nowMs: Long): Long =
            if (card == 0) nowMs + MAX_HOLD_MS else 0L

    fun isHolding(card: Int, deadlineMs: Long, nowMs: Long): Boolean =
            card == 0 && deadlineMs > nowMs
}
