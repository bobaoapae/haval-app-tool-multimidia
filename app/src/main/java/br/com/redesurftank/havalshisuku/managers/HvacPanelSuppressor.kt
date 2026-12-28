package br.com.redesurftank.havalshisuku.managers

import android.content.Context
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.listeners.IDataChanged
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.models.EngineState
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.services.BottomBarService
import br.com.redesurftank.havalshisuku.services.ViewerClimateBridgeService
import br.com.redesurftank.havalshisuku.utils.ShizukuUtils
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Holds the OEM HVAC app (`com.beantechs.hvac`) disabled while something has a lease on it, so the
 * car's own A/C popup stays away. Two holders exist: a bound viewer (which shows its own popup) and
 * the user's "Nao mostrar a tela do ar-condicionado ao mudar o ar" option ([USER_HOLDER]).
 *
 * Measured on the car 2026-09-22, and this is what makes the whole approach acceptable:
 *
 *  * physical A/C buttons and the temperature knob still actuate with the app disabled;
 *  * `car.hvac.panel_display_notify` still fires, so the trigger for our own popup survives;
 *  * the popup is launched by the system bar, not by the HVAC app, and that launch simply fails
 *    (a caught ActivityNotFoundException) — nothing crashes;
 *  * what IS lost is the left bar's A/C icon, which opens the same missing screen; our accessibility
 *    service hears that tap and opens our own A/C popup instead ([LeftBarAcTapPolicy]).
 *
 * So a suppression that gets stuck costs the A/C SCREEN, never the A/C. That is the failure this is
 * designed around, and there are four ways back:
 *
 *  1. the lease drops when the viewer unbinds OR its process dies (the bound service links to the
 *     client's token), which is an event from the OS, not a poll;
 *  2. Impulse reconciles on service start;
 *  3. and on BOOT_COMPLETED, which is the only cover for "Impulse was killed and the car rebooted",
 *     because `pm disable-user` persists across reboots;
 *  4. whenever the car's main screen goes off ([start]), so the next start has the car's own A/C
 *     screen until our controls are up. The head unit stays awake ~2.5 min after that signal.
 *
 * [ServiceManager.updateData] also suspends this app briefly around its OWN writes, and its resume
 * runs `pm enable` unconditionally — so that path checks [isHeld] first, or it would undo a lease
 * held here on the first climate write from a theme.
 */
object HvacPanelSuppressor {

    private const val TAG = "HVAC_SUPPRESSOR"

    /** The OEM climate app. Also read by [ServiceManager] for its own short suspensions. */
    const val HVAC_PACKAGE = "com.beantechs.hvac"

    private const val WAIT_CHECK_MS = 3_000L

    /** Runs the `pm` calls that our own listeners and timers ask for. */
    private val worker by lazy {
        Executors.newSingleThreadScheduledExecutor { Thread(it, "hvac-suppressor") }
    }

    @Volatile
    private var mainScreenOff = false

    private var powerListener: IDataChanged? = null

    /** See [HvacSuppressionPolicy.userOptionApplies]. */
    private var waitDeadlineMs =
        HvacSuppressionPolicy.waitDeadlineAtStart(SystemClock.elapsedRealtime())
    private var waitCheckQueued = false
    private var lastNotified: Boolean? = null

    /** Elapsed-realtime end of the current OEM window (0 = none). See [openOemWindow]. */
    @Volatile
    private var oemWindowUntilMs = 0L

    private fun oemWindowOpen(): Boolean = SystemClock.elapsedRealtime() < oemWindowUntilMs

    /** The car's A/C app has shown a window during the current OEM window. */
    private var oemSeenInFront = false

    /** Holders of the lease, by tag ("viewer", [USER_HOLDER]). Held while this is not empty. */
    private val holders = mutableSetOf<String>()

    /**
     * Told whenever suppression actually starts or stops. The bound viewer needs this: if it
     * assumed its request was granted it would show its own popup while the car still shows the OEM
     * one — the declared API level and the signer can both refuse the lease.
     */
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(Boolean) -> Unit>()

    /** Registers [listener] and hands it the current state. Returns an unregister function. */
    fun addListener(listener: (Boolean) -> Unit): () -> Unit {
        listeners.add(listener)
        runCatching { listener(isHeld()) }
        return { listeners.remove(listener) }
    }

    private fun notifyListeners(active: Boolean) {
        listeners.forEach { listener ->
            runCatching { listener(active) }
                .onFailure { Log.e(TAG, "Suppression listener failed", it) }
        }
    }

    private fun prefs() =
        App.getDeviceProtectedContext()
            .getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)

    /**
     * Holder for the user's "Nao mostrar a tela do ar-condicionado ao mudar o ar" option
     * ([SharedPreferencesKeys.HIDE_HVAC_SCREEN]). It is derived from the preference on every
     * [reconcile], so service start, BOOT_COMPLETED and stealth mode all follow the stored choice.
     */
    const val USER_HOLDER = "user_hide_screen"

    /** The user's "keep the car's A/C screen away" option. */
    fun isHideScreenEnabled(): Boolean =
        prefs().getBoolean(SharedPreferencesKeys.HIDE_HVAC_SCREEN.key, false)

    /**
     * Follows the car's main screen (the signal that also resets the bar's overscan): off gives the
     * OEM app back, on takes it again. Idempotent; call at service start.
     */
    @Synchronized
    fun start() {
        if (powerListener != null) return
        powerListener = object : IDataChanged {
            override fun onDataChanged(key: String, value: String?) {
                if (key != CarConstants.CAR_BASIC_ENGINE_STATE.getValue()) return
                val off = !EngineState.isMainScreenOn(value)
                if (off == mainScreenOff) return
                mainScreenOff = off
                worker.execute { onMainScreenChanged(off) }
            }
        }.also { ServiceManager.getInstance().addDataChangedListener(it) }
    }

    @Synchronized
    private fun onMainScreenChanged(off: Boolean) {
        if (!off) {
            waitDeadlineMs =
                SystemClock.elapsedRealtime() + HvacSuppressionPolicy.REPLACEMENT_WAIT_MS
        }
        runCatching { reconcile(if (off) "main_screen_off" else "main_screen_on") }
            .onFailure { Log.e(TAG, "Could not follow the main screen", it) }
    }

    /**
     * Something of ours can show A/C controls: Impulse Home's popup where it takes the hand-off,
     * the bottom bar otherwise.
     */
    private fun replacementReady(): Boolean =
        ViewerClimateBridgeService.hasPanel() ||
            (!ViewerPresence.supports(ViewerPresencePolicy.API_CLIMATE_HANDOFF) &&
                BottomBarService.occupiedHeightPx() > 0)

    /**
     * Writes the user's option and applies it at once: on disables the OEM app now, off gives it
     * back now (unless a viewer still holds its own lease).
     */
    @Synchronized
    fun setHideScreenEnabled(enabled: Boolean) {
        prefs().edit().putBoolean(SharedPreferencesKeys.HIDE_HVAC_SCREEN.key, enabled).commit()
        waitDeadlineMs = 0L // chosen just now, on a screen of ours: nothing to wait for
        Log.w(TAG, "Hide A/C screen ${if (enabled) "enabled" else "disabled"} by the user")
        reconcile("user_option")
    }

    /** Keeps [USER_HOLDER] in [holders] while the preference is on and has nothing to wait for. */
    private fun syncUserHolder() {
        val enabled = isHideScreenEnabled()
        val applies = HvacSuppressionPolicy.userOptionApplies(
            enabled, enabled && replacementReady(), SystemClock.elapsedRealtime(), waitDeadlineMs
        )
        if (enabled && !applies) queueWaitCheck()
        val changed = if (applies) holders.add(USER_HOLDER) else holders.remove(USER_HOLDER)
        if (changed) Log.w(TAG, "User option holder synced (holders=$holders)")
    }

    /** Looks again shortly; ends by itself once the option applies or is turned off. */
    private fun queueWaitCheck() {
        if (waitCheckQueued) return
        waitCheckQueued = true
        worker.schedule({
            synchronized(this) {
                waitCheckQueued = false
                runCatching { apply("replacement_wait") }
                    .onFailure { Log.e(TAG, "Wait check failed", it) }
            }
        }, WAIT_CHECK_MS, TimeUnit.MILLISECONDS)
    }

    /**
     * "We disabled it and have not put it back."
     *
     * Written with `commit()`, not `apply()`: it has to be on disk BEFORE the disable runs, or a
     * process killed in between leaves a disabled HVAC app with nothing recording that we did it —
     * and the reconcile would then leave it disabled forever.
     */
    private fun markerSet(): Boolean =
        prefs().getBoolean(SharedPreferencesKeys.HVAC_SUPPRESSED_BY_APP.key, false)

    private fun setMarker(value: Boolean) {
        prefs().edit().putBoolean(SharedPreferencesKeys.HVAC_SUPPRESSED_BY_APP.key, value).commit()
    }

    /**
     * [isHeld] without the lock, for the main thread: the lock is kept while `pm` runs, which can
     * take seconds. Written under the lock on every decision.
     */
    @Volatile
    var heldOff: Boolean = false
        private set

    /** True while the OEM app is being held disabled by this object. */
    @Synchronized
    fun isHeld(): Boolean =
        HvacSuppressionPolicy.heldOff(holders, mainScreenOff, oemWindowOpen())

    /**
     * Lets the car's own A/C app through for [durationMs] whatever holds the lease - the viewer's OEM
     * button. Without this the user's "hide the A/C screen" option kept the app disabled for good,
     * so the button had nothing to open. Every holder keeps its place; the suppression resumes by
     * itself when the window closes.
     */
    @Synchronized
    fun openOemWindow(durationMs: Long) {
        oemWindowUntilMs = SystemClock.elapsedRealtime() + durationMs
        oemSeenInFront = false
        Log.w(TAG, "OEM window open for ${durationMs / 1000}s (holders=$holders)")
        apply("oem_window")
        worker.schedule({
            synchronized(this) {
                if (oemWindowOpen()) return@synchronized // extended meanwhile; its own timer closes it
                runCatching { apply("oem_window_end") }
                    .onFailure { Log.e(TAG, "Could not close the OEM window", it) }
            }
        }, durationMs + 250L, TimeUnit.MILLISECONDS)
    }

    /**
     * A window of [packageName] came up. Ends the OEM window once the driver has left the car's A/C
     * app, so our own A/C popup answers the bar's A/C button again instead of waiting out the
     * minute. Everything past the first check runs on [worker]: the caller is the main thread, and
     * this object's lock is held during `pm` calls.
     */
    fun onTopPackageChanged(packageName: String) {
        if (!oemWindowOpen()) return
        worker.execute {
            synchronized(this) {
                if (!oemWindowOpen()) return@execute
                if (packageName == HVAC_PACKAGE) {
                    oemSeenInFront = true
                    return@execute
                }
                if (!HvacSuppressionPolicy.leftOemApp(oemSeenInFront, packageName, HVAC_PACKAGE)) return@execute
                oemWindowUntilMs = 0L
                oemSeenInFront = false
                Log.w(TAG, "OEM window closed: the driver moved to $packageName")
                runCatching { apply("oem_window_left") }
                    .onFailure { Log.e(TAG, "Could not close the OEM window", it) }
            }
        }
    }

    /** Takes the lease for [holder]. Idempotent per holder. */
    @Synchronized
    fun acquire(holder: String) {
        if (holders.add(holder)) Log.w(TAG, "Lease taken by '$holder' (holders=$holders)")
        apply("acquire:$holder")
    }

    /** Drops [holder]'s lease. The OEM app comes back when the last holder goes. */
    @Synchronized
    fun release(holder: String) {
        if (holders.remove(holder)) Log.w(TAG, "Lease dropped by '$holder' (holders=$holders)")
        apply("release:$holder")
    }

    /**
     * Re-applies the decision. Only the user-option holder is re-derived (from its preference);
     * viewer leases are left alone. Call at service start, at boot, and whenever the option
     * changes — this is what recovers a car that was left with the OEM app disabled by a crash or
     * a reboot. A marker the car contradicts (something else ran `pm enable`) is dropped first, so
     * a held lease is enforced again instead of reading as already done.
     */
    @Synchronized
    fun reconcile(reason: String) {
        if (markerSet() && isHvacEnabled()) {
            Log.w(TAG, "[$reason] Marker set but $HVAC_PACKAGE is enabled; dropping the marker")
            setMarker(false)
        }
        apply("reconcile:$reason")
    }

    /**
     * `pm list packages -e` lists ENABLED packages only, so a match is positive confirmation. An
     * unreadable result returns false — "not confirmed" — which keeps the marker and makes the next
     * reconcile try again. Erring the other way would abandon a car with no A/C screen.
     */
    private fun isHvacEnabled(): Boolean = runCatching {
        val out = ShizukuUtils.runCommandAndGetOutput(
            arrayOf("pm", "list", "packages", "-e", HVAC_PACKAGE)
        )
        out != null && out.lineSequence().any { it.trim() == "package:$HVAC_PACKAGE" }
    }.getOrDefault(false)

    private fun apply(reason: String) {
        syncUserHolder()
        val held = HvacSuppressionPolicy.heldOff(holders, mainScreenOff, oemWindowOpen())
        heldOff = held
        val action = HvacSuppressionPolicy.decide(held, markerSet())
        when (action) {
            HvacSuppressionPolicy.Action.NONE -> Unit

            HvacSuppressionPolicy.Action.DISABLE -> {
                // Marker first: a kill between here and the enable must read as "still disabled".
                setMarker(true)
                Log.w(TAG, "[$reason] Disabling $HVAC_PACKAGE")
                ClusterPersistentEventLogger.log(
                    "hvac_suppress_on",
                    mapOf("reason" to reason, "holders" to holders.joinToString(","))
                )
                ShizukuUtils.runCommandAndGetOutput(
                    arrayOf("pm", "disable-user", "--user", "0", HVAC_PACKAGE)
                )
                ShizukuUtils.runCommandAndGetOutput(arrayOf("am", "force-stop", HVAC_PACKAGE))
                // A disable that silently did nothing (Shizuku not bound yet) must not leave the
                // marker claiming otherwise, or every later reconcile reads NONE and the user's
                // option never takes effect. The app is enabled, so clearing the marker is safe.
                if (isHvacEnabled()) {
                    Log.e(TAG, "[$reason] $HVAC_PACKAGE still enabled after disable; clearing marker")
                    setMarker(false)
                }
            }

            HvacSuppressionPolicy.Action.ENABLE -> {
                Log.w(TAG, "[$reason] Re-enabling $HVAC_PACKAGE")
                ShizukuUtils.runCommandAndGetOutput(arrayOf("pm", "enable", HVAC_PACKAGE))

                // Clear the marker only once the package is CONFIRMED enabled. A `pm enable` that
                // silently did nothing - Shizuku not bound yet is the realistic case, since this
                // runs at service start - would otherwise clear the one record that a later
                // reconcile needs, and the car would keep its A/C screen missing for good.
                val enabled = isHvacEnabled()
                if (enabled) {
                    setMarker(false)
                } else {
                    Log.e(TAG, "[$reason] $HVAC_PACKAGE still disabled after pm enable; keeping marker")
                }
                ClusterPersistentEventLogger.log(
                    "hvac_suppress_off",
                    mapOf("reason" to reason, "confirmed" to enabled.toString())
                )
            }
        }

        // Only on a real transition, so a bound viewer is told when the state changed under it
        // rather than assuming its request succeeded.
        if (action != HvacSuppressionPolicy.Action.NONE || lastNotified != held) {
            lastNotified = held
            notifyListeners(held)
        }
    }
}
