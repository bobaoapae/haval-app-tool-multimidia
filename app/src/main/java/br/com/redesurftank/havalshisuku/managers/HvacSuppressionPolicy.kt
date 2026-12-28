package br.com.redesurftank.havalshisuku.managers

/**
 * When the OEM HVAC app should be disabled, and when it must be put back. Free of Android types so
 * it can be unit tested — the failure this guards against is a car left with no A/C screen, which
 * is not something to discover by trying it.
 *
 * Measured on the car 2026-09-22: with `com.beantechs.hvac` disabled the physical A/C controls
 * still actuate and `car.hvac.panel_display_notify` still fires; only the OEM popup stops, because
 * the system bar's `startActivity` for it fails harmlessly. So the worst case of a stuck
 * suppression is "no OEM A/C screen", not "no A/C" — but it survives a reboot (`pm disable-user` is
 * persisted), which is why [decide] is driven by a PERSISTED marker rather than by memory alone.
 */
object HvacSuppressionPolicy {

    enum class Action {
        /** State already matches; touch nothing. */
        NONE,

        /** `pm disable-user` + `am force-stop`, then record the marker. */
        DISABLE,

        /** `pm enable`, then clear the marker. */
        ENABLE
    }

    /**
     * The single decision, used by every caller — taking a lease, dropping one, Impulse starting,
     * and BOOT_COMPLETED.
     *
     * @param leaseHeld someone (a bound viewer, or the user's "hide the A/C screen" option) wants
     * the OEM popup suppressed right now.
     * @param markerSet the persisted "we disabled it and have not put it back" flag. It is written
     * BEFORE the disable and cleared AFTER the enable, so a process killed mid-way is recovered as
     * "still disabled", which is the safe direction: the reconcile then enables.
     */
    fun decide(leaseHeld: Boolean, markerSet: Boolean): Action = when {
        leaseHeld && !markerSet -> Action.DISABLE
        !leaseHeld && markerSet -> Action.ENABLE
        else -> Action.NONE
    }

    /**
     * How long the car's own A/C app is let through when the driver asks for it from the viewer
     * (the OEM button in the A/C popup). Long enough to launch it and use it; the suppression then
     * resumes by itself.
     */
    const val OEM_WINDOW_MS = 60_000L

    /**
     * Windows that never mean "the driver left the car's A/C app": the car's bars, which the A/C app
     * is always shown with, and Impulse's own bar.
     */
    val NEUTRAL_WINDOW_PACKAGES = setOf("com.android.systemui", "br.com.redesurftank.havalshisuku")

    /**
     * Whether an OEM window should close now: the car's A/C app has been in front during it
     * ([oemSeenInFront]) and a window of some other app has come up since. Until the A/C app shows,
     * other windows are just the viewer launching it.
     */
    fun leftOemApp(oemSeenInFront: Boolean, packageName: String, oemPackage: String): Boolean =
        oemSeenInFront && packageName != oemPackage && packageName !in NEUTRAL_WINDOW_PACKAGES

    /** How long the user's option waits for something that can show A/C controls. */
    const val REPLACEMENT_WAIT_MS = 60_000L

    /** A process that starts this soon after the head unit booted started with the car. */
    const val BOOT_WINDOW_MS = 180_000L

    /**
     * When the user's option stops waiting (elapsed realtime), for a process that has just started.
     * Only a start with the car waits: after a crash or an update mid-drive the option applies at once.
     */
    fun waitDeadlineAtStart(elapsedMs: Long): Long =
        if (elapsedMs < BOOT_WINDOW_MS) elapsedMs + REPLACEMENT_WAIT_MS else 0L

    /**
     * Whether the user's "hide the A/C screen" option counts right now. While the car starts it waits
     * for our own A/C controls: disabling the OEM app earlier leaves the driver with no A/C screen
     * at all while Impulse loads (owner, 2026-12-22). It never waits past [deadlineMs].
     */
    fun userOptionApplies(
        enabled: Boolean,
        replacementReady: Boolean,
        nowMs: Long,
        deadlineMs: Long
    ): Boolean = enabled && (replacementReady || nowMs >= deadlineMs)

    /**
     * Whether the OEM app is held off. Never while the car's main screen is off: the disable is
     * persisted, so it would still be there at the next start, before Impulse is up. Never during
     * an OEM window either: the driver asked for the car's own A/C app, and every holder - the
     * user's "hide the A/C screen" option included - steps aside until the window closes.
     */
    fun heldOff(
        holders: Set<String>,
        mainScreenOff: Boolean,
        oemWindowOpen: Boolean = false
    ): Boolean = !mainScreenOff && !oemWindowOpen && leaseHeld(holders)

    /**
     * Whether a lease is held, given the holders currently registered. Kept here rather than
     * inlined so "no holders means release" is covered by a test — this is the line that decides
     * whether a car gets its A/C screen back.
     *
     * No separate opt-in since 2026-11-27 (owner): a holder IS the opt-in. The viewer only asks
     * when it declares the hand-off, and the user's option registers its own holder.
     */
    fun leaseHeld(holders: Set<String>): Boolean = holders.isNotEmpty()
}
