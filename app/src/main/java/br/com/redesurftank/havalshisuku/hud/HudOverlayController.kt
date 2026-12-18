package br.com.redesurftank.havalshisuku.hud

import android.app.ActivityManager
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.listeners.IDataChanged
import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry
import br.com.redesurftank.havalshisuku.managers.NavigationOwnership
import br.com.redesurftank.havalshisuku.managers.NavigationSource
import br.com.redesurftank.havalshisuku.managers.PowerFlowMapper
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.models.PowerFlow
import br.com.redesurftank.havalshisuku.navigation.CarPlayTurnCardPolicy
import br.com.redesurftank.havalshisuku.utils.ShizukuUtils
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

/**
 * Owns the HUD overlay window (display 4096) while the owner has a layout other than "original"
 * picked in the Telas tab ([HudOverlaySettings], default original = nothing drawn).
 *
 * The window stays up the whole time that layout is picked: the power/regen and RPM bars (if
 * on) are always drawn, and Android Auto turn-by-turn appears only while guidance runs. It is
 * launched once through Shizuku (the HUD is a private display) after a boot grace period, and
 * relaunched if it dies. State lives on the main thread; the Shizuku calls run on their own.
 */
object HudOverlayController {
    private const val TAG = "HudOverlay"
    /** Guidance drops for a moment while re-routing; keep the last cue up meanwhile. */
    private const val TBT_HIDE_DEBOUNCE_MS = 5_000L
    /** Stay off the shell during boot, where the AA early-mount race is tight. */
    private const val BOOT_GRACE_MS = 30_000L
    /** A launch that never produced an Activity is retried after this long. */
    private const val LAUNCH_TIMEOUT_MS = 5_000L
    /** After a failed launch, wait before trying again so a broken path doesn't spin. */
    private const val LAUNCH_BACKOFF_MS = 30_000L
    private const val COMPONENT = "br.com.redesurftank.havalshisuku/.hud.HudOverlayActivity"
    // NEW_TASK | NO_ANIMATION
    private const val LAUNCH_FLAGS = "0x10010000"

    private val KEY_VOLTAGE = CarConstants.CAR_EV_INFO_POWER_BATTERY_VOLTAGE.value
    private val KEY_CURRENT = CarConstants.CAR_EV_INFO_CUR_CHARGE_CURRENT.value
    private val KEY_RPM = CarConstants.CAR_BASIC_ENGINE_SPEED.value
    private val KEY_SPEED = CarConstants.CAR_BASIC_VEHICLE_SPEED.value
    /**
     * The car's own EV power share (signed, regen < 0), as the cluster shows it. The arc used
     * V x I against a fixed 100 kW and sat at 100 % on the highway while the car showed 60 %
     * (owner, 2026-10-26). V x I stays the fallback until this arrives.
     */
    private val KEY_EV_POWER_PCT = CarConstants.CAR_EV_INFO_ENERGY_OUTPUT_PERCENTAGE.value
    /** AR arrow redraw period while near a maneuver (~10 fps). */
    private const val AR_TICK_MS = 100L
    /** Stop extrapolating if Android Auto goes quiet for this long. */
    private const val AR_EXTRAPOLATE_MAX_MS = 3_000L

    private val main = Handler(Looper.getMainLooper())
    private val shell = Executors.newSingleThreadExecutor { r -> Thread(r, "HudOverlayShell") }

    /** A debug demo frame clears itself after this long. */
    private const val DEMO_TIMEOUT_MS = 60_000L
    /** Time for one empty frame to reach the HUD before a window goes (it latches the last). */
    internal const val CLEAR_FRAME_DELAY_MS = 150L

    // Main thread.
    /** Latest active guidance, kept [TBT_HIDE_DEBOUNCE_MS] past its end; null = no route. */
    private var navDirections: AndroidAutoNavigationTelemetry.Directions? = null
    /** The source [navDirections] came from. */
    private var navSource: NavigationSource? = null
    private var demoDirections: AndroidAutoNavigationTelemetry.Directions? = null
    /** Normal host: a window-manager overlay on the HUD display, no activity behind it. */
    private var overlay: HudOverlayView? = null
    private var overlayWm: WindowManager? = null
    /** Fallback host when the overlay can't be added. */
    private var activity: HudOverlayActivity? = null
    private var launchStartedMs = 0L
    private var launchBlockedUntilMs = 0L
    private var configCache: HudOverlayModel.Config? = null
    private var navReceivedAtMs = 0L
    /** The current maneuver still carries the previous one's distance (see distanceStale). */
    private var navDistanceStale = false
    private var demoSetAtMs = 0L
    private var arTickScheduled = false
    private var startedAtMs = 0L

    // Written from the CAN callback thread; only quantised changes reach the main thread.
    @Volatile private var voltage = Double.NaN
    @Volatile private var current = Double.NaN
    @Volatile private var evPowerPercent = Double.NaN
    @Volatile private var rpm = Double.NaN
    @Volatile private var engineOn = false
    /** km/h; drives the AR arrow between Android Auto's ~1 Hz distance updates. */
    @Volatile private var speedKmh = 0.0
    /** Three-digit speed: wide arcs, with hysteresis (HudOverlayModel.wideArcs). */
    @Volatile private var wideArcs = false
    private val powerPercent = AtomicInteger(0)
    private val rpmTenths = AtomicInteger(NO_RPM)
    private const val NO_RPM = Int.MIN_VALUE

    private var tbtHidePending = false
    private val hideTbtRunnable = Runnable {
        tbtHidePending = false
        navDirections = null
        publish()
    }

    private val dataListener = IDataChanged { key, value -> onCarData(key, value) }

    /** From ServiceManager once the car services are up. */
    fun start() {
        main.post {
            if (startedAtMs != 0L) return@post
            startedAtMs = SystemClock.elapsedRealtime()
            ServiceManager.getInstance().addDataChangedListener(dataListener)
            br.com.redesurftank.havalshisuku.diagnostics.speed.VehicleSpeed.addListener(shownSpeedListener)
            // Not every theme subscribes to it, so ask for it ourselves.
            ServiceManager.getInstance().ensureKeysMonitored(listOf(KEY_EV_POWER_PCT))
            seedFromCache()
            // First launch once the boot grace is over, even if no data arrives.
            main.postDelayed({ publish() }, BOOT_GRACE_MS)
        }
    }

    /** Telas tab: style or one of Personalizado's options changed (already saved). Any thread. */
    fun setConfig(config: HudOverlayModel.Config) {
        main.post {
            configCache = config
            // The demo started from the settings keeps playing, so each change shows on it at
            // once (owner, 2026-10-24: compare options live): a change there makes Personalizado,
            // which the demo now plays. Any other (debug) demo stops: the owner's pick wins.
            if (demoDriveStartMs != 0L && demoConfig != null) {
                demoConfig = config
                publish()
                return@post
            }
            endDemo()
            // Also when nothing is wanted any more: publish() stops the map feed, then closes.
            publish()
        }
    }

    /**
     * Turn-by-turn guidance, already decided by [NavigationOwnership] (the first source to share
     * guidance owns the HUD). [source] is where [update] came from. Any thread.
     */
    fun onDirections(update: AndroidAutoNavigationTelemetry.Directions, source: NavigationSource) {
        main.post {
            if (!update.active) {
                // Arm once; repeated inactive updates must not keep pushing the hide out.
                if (navDirections != null && !tbtHidePending) {
                    tbtHidePending = true
                    main.postDelayed(hideTbtRunnable, TBT_HIDE_DEBOUNCE_MS)
                }
                return@post
            }
            tbtHidePending = false
            main.removeCallbacks(hideTbtRunnable)
            // Another source's last cue says nothing about this one's distance or step.
            val previous = navDirections.takeIf { navSource == source }
            navDistanceStale = HudOverlayModel.distanceStale(previous, update, navDistanceStale)
            navDirections = update
            navSource = source
            roundaboutStep(update)?.let { step ->
                if (update.distanceM != previous?.distanceM || step != roundaboutStep(previous)) {
                    ClusterPersistentEventLogger.log("aa_nav_rb_distance", mapOf("m" to update.distanceM, "text" to update.distance, "step" to step))
                }
            }
            navReceivedAtMs = SystemClock.elapsedRealtime()
            // ~1 Hz feed: only redraw when what the HUD shows changes (turn, distance, trip line).
            val config = config()
            if (previous == null || HudOverlayModel.tbtFor(previous, config) != HudOverlayModel.tbtFor(update, config)) {
                publish()
            }
        }
    }

    private fun config(): HudOverlayModel.Config {
        val saved = configCache ?: HudOverlaySettings.load().also { configCache = it }
        return when {
            // The map demo: the AR theme with the map, whatever the owner picked.
            demoMapStartMs != 0L -> saved.copy(layout = HudOverlayModel.Layout.AR, mapStreets = true)
            // Scripted drive: the style open in Telas, or AR when started from adb.
            demoDriveStartMs != 0L -> (demoConfig ?: saved.copy(layout = HudOverlayModel.Layout.AR)).copy(navigation = true)
            // Static demos draw on "original" too; that layout now draws only the radar.
            demoDirections != null && !saved.active -> saved.copy(layout = HudOverlayModel.Layout.NAVIGATION)
            else -> saved
        }
    }

    /**
     * The radar alert keeps the window up while it is on with "show on HUD", even on the
     * "original" layout (where only the radar card is drawn), so an alert never has to wait
     * for a launch through Shizuku.
     */
    private fun wanted(): Boolean = config().active || demoDirections != null || radarWanted

    // ---- radar ----

    private var radarWanted = false
    private var radar: HudOverlayModel.Radar? = null

    /** RadarManager: the alert feature (with "show on HUD") switched on or off. Any thread. */
    fun setRadarHudWanted(wanted: Boolean) {
        main.post {
            if (radarWanted == wanted) return@post
            radarWanted = wanted
            if (!wanted) radar = null
            publish()
        }
    }

    /** RadarManager: camera ahead (null = none). ~1 Hz; redraws only on a visible change. Any thread. */
    fun onRadar(update: HudOverlayModel.Radar?) {
        main.post {
            val shown = update?.copy(distanceM = (update.distanceM / 10.0).roundToInt() * 10)
            if (shown == radar) return@post
            radar = shown
            publish()
        }
    }

    // ---- the phone's own turn card ----

    private var picture: CarPlayTurnCardPolicy.Picture? = null

    /** CarPlayTurnCard: the card the phone draws when its app sends no guidance (null = none). Any thread. */
    fun onPicture(update: CarPlayTurnCardPolicy.Picture?) {
        main.post {
            if (update == picture) return@post
            picture = update
            publish()
        }
    }

    // ---- car data ----

    private val shownSpeedListener = Runnable { if (refreshWideArcs()) main.post { publish() } }

    /** Follows the speed the car's HUD shows. True when the arcs changed width. Any thread. */
    @Synchronized private fun refreshWideArcs(): Boolean {
        val shown = br.com.redesurftank.havalshisuku.diagnostics.speed.VehicleSpeed.shownKmh(speedKmh)?.toDouble() ?: return false
        val wide = HudOverlayModel.wideArcs(shown, wideArcs)
        if (wide == wideArcs) return false
        wideArcs = wide
        return true
    }

    private fun seedFromCache() {
        val sm = ServiceManager.getInstance()
        sm.getData(KEY_VOLTAGE)?.let { onCarData(KEY_VOLTAGE, it) }
        sm.getData(KEY_CURRENT)?.let { onCarData(KEY_CURRENT, it) }
        sm.getData(PowerFlow.KEY_ICE)?.let { onCarData(PowerFlow.KEY_ICE, it) }
        sm.getData(KEY_RPM)?.let { onCarData(KEY_RPM, it) }
        sm.getData(KEY_SPEED)?.let { onCarData(KEY_SPEED, it) }
        sm.getData(KEY_EV_POWER_PCT)?.let { onCarData(KEY_EV_POWER_PCT, it) }
    }

    /** CAN callback thread. Cheap: posts to main only when a shown value (%, 0.1k rpm) changes. */
    private fun onCarData(key: String?, value: String?) {
        when (key) {
            KEY_VOLTAGE -> voltage = PowerFlowMapper.parseNumber(value)
            KEY_CURRENT -> current = PowerFlowMapper.parseNumber(value)
            KEY_RPM -> rpm = PowerFlowMapper.parseNumber(value)
            KEY_EV_POWER_PCT -> evPowerPercent = PowerFlowMapper.parseNumber(value).takeIf { it.isFinite() && it in -100.0..100.0 } ?: Double.NaN
            PowerFlow.KEY_ICE -> engineOn = value?.trim() == "1"
            KEY_SPEED -> {
                // Feeds the AR extrapolation (redraws on its own tick) and the wide arcs (redraw on a change).
                // Crossing a stop also redraws: the blue chevrons hide at 0.
                val wasMoving = speedKmh > 0.0
                speedKmh = PowerFlowMapper.parseNumber(value).takeIf { it.isFinite() && it in 0.0..300.0 } ?: 0.0
                HudMapFeed.setCarSpeed(speedKmh)
                val arcsChanged = refreshWideArcs()
                val moving = speedKmh > 0.0
                val stopDemo = !wasMoving && moving && demoDriveStartMs != 0L
                if (arcsChanged || wasMoving != moving || stopDemo) {
                    main.post {
                        if (stopDemo) stopDemoDrive()
                        publish()
                        notifyDemoUi()
                    }
                }
                return
            }
            else -> return
        }
        val changed = if (key == KEY_VOLTAGE || key == KEY_CURRENT || key == KEY_EV_POWER_PCT) {
            val percent = if (evPowerPercent.isFinite()) {
                evPowerPercent.roundToInt()
            } else {
                val kw = if (voltage.isFinite() && current.isFinite()) voltage * current / 1000.0 else 0.0
                HudOverlayModel.powerPercent(kw)
            }
            powerPercent.getAndSet(percent) != percent
        } else {
            val tenths = HudOverlayModel.rpmTenths(rpm, engineOn) ?: NO_RPM
            rpmTenths.getAndSet(tenths) != tenths
        }
        if (changed) main.post { publish() }
    }

    // ---- window ----

    private fun currentFrame(): HudOverlayModel.Frame {
        trackRoundabout()
        return buildFrame().also { trace(it) }
    }

    private var traceAtMs = 0L

    /**
     * Drive trace (owner, 2026-10-27): once a second while Android Auto navigates on the map,
     * where the map put the car and what it drew, so a drive can be replayed on the car's own
     * OSM cache (the 2026-10-27 left turns drawn to the right near the beach couldn't be).
     */
    private fun trace(frame: HudOverlayModel.Frame) {
        val dirs = navDirections ?: return
        if (!dirs.active || demoDirections != null || demoMapStartMs != 0L || HudMapFeed.poseLat.isNaN()) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - traceAtMs < TRACE_EVERY_MS) return
        traceAtMs = now
        val tbt = frame.tbt
        val route = tbt?.route
        fun r(v: Double, d: Int) = "%.${d}f".format(java.util.Locale.US, v)
        fun r(v: Float, d: Int) = r(v.toDouble(), d)
        val end = route?.takeIf { it.size >= 2 }?.let { "${r(it[it.size - 2], 0)},${r(it[it.size - 1], 0)}" }
        ClusterPersistentEventLogger.log(
            "hud_trace",
            mapOf(
                "lat" to r(HudMapFeed.poseLat, 6),
                "lon" to r(HudMapFeed.poseLon, 6),
                "hdg" to r(HudMapFeed.poseHeading, 0),
                "gps_hdg" to r(HudMapFeed.gpsBearing, 0),
                "kmh" to r(HudMapFeed.gpsSpeedMps() * 3.6f, 0),
                "fix_ms" to HudMapFeed.fixAgeMs(),
                "acc" to HudMapFeed.lastAccuracyM.takeIf { it.isFinite() }?.let { r(it, 0) },
                "dr" to HudMapFeed.deadReckoning,
                "turn" to dirs.turn,
                "aa_m" to dirs.distanceM,
                "ar_m" to tbt?.arMeters?.let { r(it, 0) },
                "street" to dirs.street.take(28).replace(' ', '_'),
                "rb" to dirs.exitNumber?.let { "${it}/${dirs.turnAngle}" },
                "roads" to HudMapFeed.lines.size,
                "matched" to tbt?.routeMatched,
                "clear" to tbt?.routeClear,
                "pts" to route?.let { it.size / 2 },
                "end" to end
            )
        )
    }

    private fun buildFrame(): HudOverlayModel.Frame {
        return HudOverlayModel.frameFor(
            config = config(),
            directions = demoDirections ?: navDirections,
            powerPercent = if (demoDriveStartMs != 0L) demoPower else powerPercent.get(),
            rpmTenths = if (demoDriveStartMs != 0L) demoRpm else rpmTenths.get().takeIf { it != NO_RPM },
            // On the ring AA's distance is to the exit: the roundabout itself is here.
            arMetersOverride = if (rbTracker.entered) 0f else arMetersEstimate(),
            arProgress = roundaboutProgress(),
            arDistanceKnown = !distanceStale(),
            radar = radar,
            streets = HudMapFeed.lines,
            wideArcs = wideArcs,
            mapPending = HudMapFeed.pending,
            mapProgress = HudMapFeed.progress,
            onRoundabout = rbTracker.entered || roundaboutProgress() > 0f,
            // A demo is a moving drive even with the car parked. Otherwise the real speed:
            // 0 hides the blue approach chevrons.
            speedKmh = if (demoDriveStartMs != 0L || demoMapStartMs != 0L) DEMO_DRIVE_SPEED_MPS * 3.6 else speedKmh,
            scriptedDemo = demoDriveStartMs != 0L,
            picture = picture
        )
    }

    /** [trace] period. */
    private val TRACE_EVERY_MS = 1_000L

    /** Roundabout progress from AA's own countdown to the exit (see [RoundaboutTracker]). */
    private val rbTracker = RoundaboutTracker()

    /** The current roundabout step's identity, or null on any other maneuver. */
    private fun roundaboutStep(dirs: AndroidAutoNavigationTelemetry.Directions?): String? {
        if (dirs == null || !dirs.active || HudOverlayModel.resolveTurnIcon(dirs.turn) != "ROUNDABOUT") return null
        // Street and maneuver id change when AA names the exit road. The exit number and
        // angle do not, and the tracker needs the approach minimum to see the jump.
        return HudOverlayModel.roundaboutIdentity(dirs.exitNumber, dirs.turnAngle, dirs.roundaboutClockwise, dirs.turnId)
    }

    private fun trackRoundabout() {
        val dirs = demoDirections ?: navDirections
        val step = roundaboutStep(dirs)
        val meters = if (distanceStale()) null else dirs?.let { HudOverlayModel.distanceMeters(it.distance, it.distanceM)?.toFloat() }
        if (rbTracker.onUpdate(step, meters)) {
            ClusterPersistentEventLogger.log(
                "hud_rb_entered",
                mapOf("start_m" to rbTracker.startM, "exit" to dirs?.exitNumber, "angle" to dirs?.turnAngle, "demo" to (demoDirections != null))
            )
        }
    }

    private fun distanceStale() = demoDirections == null && navDistanceStale

    /** m/s the AR arrow moves at: the car's speed, or the demo drive's. */
    private fun speedMps(): Double = if (demoDriveStartMs != 0L) DEMO_DRIVE_SPEED_MPS.toDouble() else speedKmh / 3.6

    private var roundaboutZeroAtMs = 0L

    /**
     * How far round the ring the left-hand icon is. From AA's countdown once a jump at the entry
     * says the car is on the ring ([rbTracker]). Until then AA's distance is to the entry
     * (drive log 2026-10-22: 100 -> 2 m, then the 157 m lap), so it never counts as the lap.
     * Without a jump: speed since the distance reached ~0. 0 before the roundabout or on
     * other maneuvers.
     */
    private fun roundaboutProgress(): Float {
        val dirs = (demoDirections ?: navDirections)?.takeIf { it.active }
        val travel = dirs?.turnAngle?.takeIf { it in 1..360 }
        val isRoundabout = dirs != null &&
            HudOverlayModel.resolveTurnIcon(dirs.turn) == "ROUNDABOUT"
        val meters = if (isRoundabout && !distanceStale()) {
            arMetersEstimate() ?: HudOverlayModel.distanceMeters(dirs!!.distance, dirs.distanceM)?.toFloat()
        } else null
        // Prefer AA's exit countdown once the entry jump is known — even if this tick's
        // turn_angle was briefly zeroed (telemetry normally holds the approach pair).
        if (rbTracker.entered && meters != null) return rbTracker.progress(meters)
        val speedFallback = config().layout == HudOverlayModel.Layout.AR && isRoundabout && travel != null
        if (!speedFallback || meters == null || meters > 3f) {
            roundaboutZeroAtMs = 0L
            return 0f
        }
        val now = SystemClock.elapsedRealtime()
        if (roundaboutZeroAtMs == 0L) roundaboutZeroAtMs = now
        val driven = (speedMps() * (now - roundaboutZeroAtMs) / 1000.0).toFloat()
        return HudArArrow.roundaboutProgress(driven, travel!!.toFloat())
    }

    /**
     * AR layout, within [HudArArrow.SMOOTH_WITHIN_M] of a maneuver: Android Auto's last distance
     * minus what the car covered since, so the corner glides instead of jumping once a second.
     * Null when not applicable (the reported distance is used as is).
     */
    private fun arMetersEstimate(): Float? {
        if (config().layout != HudOverlayModel.Layout.AR) return null
        val dirs = (demoDirections ?: navDirections)?.takeIf { it.active } ?: return null
        if (distanceStale()) return null
        val base = HudOverlayModel.distanceMeters(dirs.distance, dirs.distanceM) ?: return null
        if (base > HudArArrow.SMOOTH_WITHIN_M) return null
        val since = if (demoDirections != null) demoSetAtMs else navReceivedAtMs
        val elapsedMs = (SystemClock.elapsedRealtime() - since).coerceIn(0L, AR_EXTRAPOLATE_MAX_MS)
        return (base - speedKmh / 3.6 * elapsedMs / 1000.0).coerceAtLeast(0.0).toFloat()
    }

    private val arTick = Runnable {
        arTickScheduled = false
        publish()
    }

    /** Keep redrawing while the AR arrow is near a maneuver and the car is moving. */
    private fun scheduleArTick(frame: HudOverlayModel.Frame) {
        val near = frame.tbt?.style == HudOverlayModel.TbtStyle.AR &&
            (frame.tbt?.arMeters ?: Float.MAX_VALUE) <= HudArArrow.SMOOTH_WITHIN_M
        if (near && speedKmh > 0.5 && !arTickScheduled) {
            arTickScheduled = true
            main.postDelayed(arTick, AR_TICK_MS)
        }
    }

    /** Main thread. Push the frame, or bring the window up if it should exist and doesn't. */
    private fun publish() {
        // Map (beta): GPS + streets only while the AR layout with the map is up.
        HudMapFeed.setEnabled(wanted() && config().layout == HudOverlayModel.Layout.AR && config().mapStreets) {
            main.post { publish() }
        }
        if (!wanted()) {
            closeHosts()
            return
        }
        overlay?.let {
            val frame = currentFrame()
            it.show(frame)
            scheduleArTick(frame)
            return
        }
        activity?.let {
            val frame = currentFrame()
            it.show(frame)
            scheduleArTick(frame)
            return
        }
        if (startedAtMs == 0L || SystemClock.elapsedRealtime() - startedAtMs < BOOT_GRACE_MS) {
            if (demoDirections == null) return
        }
        requestLaunch()
    }

    private fun requestLaunch() {
        val now = SystemClock.elapsedRealtime()
        if (now < launchBlockedUntilMs) return
        if (launchStartedMs != 0L && now - launchStartedMs < LAUNCH_TIMEOUT_MS) return
        launchStartedMs = now
        shell.execute {
            val ok = launch()
            main.post {
                if (!ok) {
                    launchStartedMs = 0L
                    launchBlockedUntilMs = SystemClock.elapsedRealtime() + LAUNCH_BACKOFF_MS
                }
            }
        }
    }

    private fun launch(): Boolean {
        if (!ShizukuUtils.isShizukuAvailable()) {
            Log.w(TAG, "launch skipped: Shizuku unavailable")
            ClusterPersistentEventLogger.log("hud_overlay_launch", mapOf("ok" to false, "why" to "no_shizuku"))
            return false
        }
        val output = ShizukuUtils.runCommandAndGetOutput(
            arrayOf(
                "sh", "-c",
                "am start --display ${HudOverlayModel.DISPLAY_ID} -f $LAUNCH_FLAGS -n $COMPONENT 2>&1"
            )
        ).orEmpty()
        val ok = !output.contains("Error") && !output.contains("Exception")
        Log.w(TAG, "launch ok=$ok output=${output.trim().take(200)}")
        ClusterPersistentEventLogger.log(
            "hud_overlay_launch",
            mapOf("ok" to ok, "output" to output.trim().take(200))
        )
        return ok
    }

    /**
     * Android 9 resumes one activity at a time, and starting ours on 4096 moves focus there
     * (seen on the car: AA on D0 went paused). Give it back to whatever D0 shows on top.
     * Main thread; the stack lookup runs on the shell thread.
     */
    private fun restoreFocus(host: HudOverlayActivity) {
        val am = host.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        shell.execute {
            val taskId = HudOverlayModel.topTaskOnDisplay(
                ShizukuUtils.runCommandAndGetOutput(arrayOf("sh", "-c", "am stack list 2>&1")).orEmpty(),
                displayId = 0
            )
            if (taskId <= 0) return@execute
            val ok = try {
                am.moveTaskToFront(taskId, ActivityManager.MOVE_TASK_NO_USER_ACTION)
                true
            } catch (t: Throwable) {
                Log.w(TAG, "focus restore failed task=$taskId", t)
                false
            }
            Log.w(TAG, "focus restored task=$taskId ok=$ok")
            ClusterPersistentEventLogger.log("hud_overlay_focus_restore", mapOf("task" to taskId, "ok" to ok))
        }
    }

    /**
     * Debug-only layout check, from HudOverlayActivity's `hudDemo` extra: `on` = right turn at
     * 250 m with three lanes (the R. Nóbrega shape measured on the car), `nolanes` = the same
     * turn without lanes, `far` = keep left in 1.8 km, `drive` = a looping scripted drive in the
     * AR theme (see [stepDemoDrive]), `off` = back to live data. Static ones with
     * 4.8 km / 12 min to go. Shows even on the "original" layout, so it ends after [DEMO_TIMEOUT_MS] or as soon
     * as the layout is touched.
     */
    /**
     * Debug `--es hudMap on|off`: the map's streets (off = the 3D arrows it falls back to, no
     * longer a Telas option), saved into Personalizado.
     */
    internal fun setMapDebug(on: Boolean) {
        main.post { saveCustomDebug { it.copy(mapStreets = on) } }
    }

    /** Debug `--es hudMapEdges on|off`: the map's streets as edge lines, saved into Personalizado. */
    internal fun setMapEdgesDebug(on: Boolean) {
        main.post { saveCustomDebug { it.copy(mapEdges = on) } }
    }

    /** The shown style (Mapa 3D when it is Original) with [change], saved as Personalizado. */
    private fun saveCustomDebug(change: (HudOverlayModel.Config) -> HudOverlayModel.Config) {
        val prefs = HudOverlaySettings.prefs()
        val preset = HudOverlaySettings.preset(prefs)
        val base = preset.takeIf { it in HudOverlayModel.Preset.FIXED }
            ?: HudOverlaySettings.customBase(prefs) ?: HudOverlayModel.Preset.MAP
        val current = HudOverlaySettings.load(prefs).takeIf { it.active } ?: base.config!!
        HudOverlaySettings.saveCustom(change(current), base, prefs)
    }

    internal fun demo(mode: String) {
        val threeLanes = listOf(
            listOf(AndroidAutoNavigationTelemetry.LaneDirection(1, false)),
            listOf(AndroidAutoNavigationTelemetry.LaneDirection(1, false)),
            listOf(
                AndroidAutoNavigationTelemetry.LaneDirection(5, true),
                AndroidAutoNavigationTelemetry.LaneDirection(1, false)
            )
        )
        val demo = AndroidAutoNavigationTelemetry.Directions(
            active = true, distance = "250 m", distanceM = 250, turn = "TURN_RIGHT",
            remainingM = 4_800, remainingS = 720
        )
        main.removeCallbacks(demoExpiry)
        stopDemoDrive()
        stopDemoMap()
        if (mode == "drive") {
            demoConfig = null
            startDemoDrive()
            return
        }
        if (mode == "map") {
            startDemoMap()
            return
        }
        demoSetAtMs = SystemClock.elapsedRealtime()
        demoDirections = when (mode) {
            "on" -> demo.copy(lanes = threeLanes)
            "nolanes" -> demo
            "far" -> demo.copy(distance = "1.8 km", distanceM = 1_800, turn = "KEEP_LEFT")
            else -> null
        }
        // A demo left up looks like a live route with the HUD off (owner hit this): expire it.
        if (demoDirections != null) main.postDelayed(demoExpiry, DEMO_TIMEOUT_MS)
    }

    private val demoExpiry = Runnable {
        if (demoDirections == null) return@Runnable
        demoDirections = null
        publish()
    }

    private fun endDemo() {
        main.removeCallbacks(demoExpiry)
        stopDemoDrive()
        stopDemoMap()
        demoDirections = null
    }

    // ---- map demo (debug `--es hudDemo map`): driving along the real streets round the car ----

    private var demoMapStartMs = 0L
    private val demoMapTick = Runnable { stepDemoMap() }

    private fun startDemoMap() {
        demoMapStartMs = SystemClock.elapsedRealtime()
        publish() // brings the map feed up (AR + map forced on)
        HudMapFeed.startDemo()
        stepDemoMap()
    }

    private fun stopDemoMap() {
        if (demoMapStartMs == 0L) return
        main.removeCallbacks(demoMapTick)
        demoMapStartMs = 0L
        HudMapFeed.stopDemo()
        demoDirections = null
    }

    private fun stepDemoMap() {
        val now = SystemClock.elapsedRealtime()
        if (now - demoMapStartMs > DEMO_DRIVE_TIMEOUT_MS) {
            stopDemoMap()
            publish()
            return
        }
        HudMapFeed.demoState?.let { st ->
            val toTurn = st.toTurnM.coerceAtLeast(0f)
            val a = kotlin.math.abs(st.turnDeg)
            val side = if (st.turnDeg >= 0f) "RIGHT" else "LEFT"
            val turn = when {
                a < 20f -> "STRAIGHT"
                a <= 60f -> "SLIGHT_$side"
                a <= 120f -> "TURN_$side"
                else -> "SHARP_$side"
            }
            val rounded = (toTurn / 10f).roundToInt() * 10
            demoDirections = AndroidAutoNavigationTelemetry.Directions(
                active = true, distance = "$rounded m", distanceM = toTurn.roundToInt(), turn = turn,
                street = st.street.ifEmpty { "Rua" },
                remainingM = (st.leftM + 2_000f).roundToInt(), remainingS = ((st.leftM + 2_000f) / 11f).roundToInt()
            )
            demoSetAtMs = now
        }
        publish()
        main.postDelayed(demoMapTick, DEMO_DRIVE_TICK_MS)
    }

    /** Options the Telas button asked the scripted drive to play. Null keeps the adb default (AR). */
    private var demoConfig: HudOverlayModel.Config? = null
    private val demoUiListeners = java.util.concurrent.CopyOnWriteArrayList<(Boolean, Boolean) -> Unit>()

    /** True while the car's own speed is 0. The scripted demo must not start above that. */
    fun isVehicleStopped(): Boolean = speedKmh <= 0.0

    fun isDemoDriveRunning(): Boolean = demoDriveStartMs != 0L

    /** [listener] receives (demo running, car stopped). Called once immediately, on the caller thread. */
    fun addDemoUiListener(listener: (Boolean, Boolean) -> Unit) {
        demoUiListeners += listener
        listener(isDemoDriveRunning(), isVehicleStopped())
    }

    fun removeDemoUiListener(listener: (Boolean, Boolean) -> Unit) {
        demoUiListeners -= listener
    }

    private fun notifyDemoUi() {
        val running = demoDriveStartMs != 0L
        val stopped = speedKmh <= 0.0
        demoUiListeners.forEach { it(running, stopped) }
    }

    /**
     * Telas: start or stop the scripted drive with [config] (the style open in the settings).
     * Start is ignored while the car is moving. Any thread.
     */
    fun setDemoDrive(on: Boolean, config: HudOverlayModel.Config) {
        main.post {
            if (on) {
                if (speedKmh > 0.0) {
                    notifyDemoUi()
                    return@post
                }
                demoConfig = config
                stopDemoMap()
                startDemoDrive()
            } else {
                stopDemoDrive()
                publish()
            }
            notifyDemoUi()
        }
    }

    // ---- drive demo (debug): the AR theme animating on the real HUD with the car parked ----

    /** Drive demo runs at most this long. */
    private const val DEMO_DRIVE_TIMEOUT_MS = 300_000L
    private const val DEMO_DRIVE_TICK_MS = 100L
    private const val DEMO_DRIVE_SPEED_MPS = 15f
    private var demoDriveStartMs = 0L
    private var demoPower = 0
    private var demoRpm: Int? = null

    private val demoDriveTick = Runnable { stepDemoDrive() }

    private fun startDemoDrive() {
        demoDriveStartMs = SystemClock.elapsedRealtime()
        stepDemoDrive()
        notifyDemoUi()
    }

    private fun stopDemoDrive() {
        if (demoDriveStartMs == 0L) return
        main.removeCallbacks(demoDriveTick)
        demoDriveStartMs = 0L
        demoConfig = null
        demoDirections = null
        notifyDemoUi()
    }

    /**
     * One step of the scripted drive, looping at 54 km/h (see [HudOverlayModel.DemoDrive]): a
     * right turn, a sharp left with lane guidance, then a roundabout taken at the 3rd exit.
     */
    private fun stepDemoDrive() {
        val now = SystemClock.elapsedRealtime()
        if (now - demoDriveStartMs > DEMO_DRIVE_TIMEOUT_MS) {
            stopDemoDrive()
            publish()
            return
        }
        val t = ((now - demoDriveStartMs) % HudOverlayModel.DemoDrive.LOOP_MS) / 1000f
        val step = HudOverlayModel.DemoDrive.at(t, DEMO_DRIVE_SPEED_MPS)
        demoDirections = step.directions
        demoPower = step.powerPercent
        demoRpm = step.rpmTenths
        demoSetAtMs = now
        publish()
        main.postDelayed(demoDriveTick, DEMO_DRIVE_TICK_MS)
    }

    /**
     * The door activity is up on the HUD display: add our overlay window there. While one of
     * our activities is on a private display the WindowManager accepts windows from our uid on
     * it, and the overlay outlives the activity, which then finishes. Returns false when the
     * overlay can't be added, so the activity hosts the view itself. Main thread.
     */
    internal fun adoptDisplay(host: HudOverlayActivity): Boolean {
        launchStartedMs = 0L
        if (!wanted()) {
            // Nothing to show (e.g. demo off with the toggle off): close what's up, shut the door.
            closeHosts()
            return true
        }
        overlay?.let {
            it.show(currentFrame())
            return true
        }
        return try {
            val display = host.windowManager.defaultDisplay
            val ctx = host.applicationContext.createDisplayContext(display)
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val view = HudOverlayView(ctx)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { title = "ImpulseHudOverlay" }
            wm.addView(view, params)
            overlay = view
            overlayWm = wm
            view.show(currentFrame())
            Log.w(TAG, "overlay added on display=${display.displayId}")
            ClusterPersistentEventLogger.log("hud_overlay_window", mapOf("ok" to true, "display" to display.displayId))
            true
        } catch (t: Throwable) {
            Log.w(TAG, "overlay add failed; activity hosts the view", t)
            ClusterPersistentEventLogger.log(
                "hud_overlay_window",
                mapOf("ok" to false, "error" to (t.message ?: t.javaClass.simpleName).take(160))
            )
            false
        }
    }

    /** Toggle off (or nothing wanted): clear the HUD, then remove whatever hosts the view. */
    private fun closeHosts() {
        val v = overlay
        val wm = overlayWm
        overlay = null
        overlayWm = null
        if (v != null && wm != null) {
            v.show(null)
            // The HUD latches its last frame, so let the empty one land before the window goes.
            v.postOnAnimation {
                v.postDelayed({ runCatching { wm.removeViewImmediate(v) } }, CLEAR_FRAME_DELAY_MS)
            }
            ClusterPersistentEventLogger.log("hud_overlay_closed", mapOf("host" to "overlay"))
        }
        activity?.dismiss()
    }

    /** Fallback host activity created (or re-intented). Main thread. */
    internal fun attach(host: HudOverlayActivity) {
        launchStartedMs = 0L
        activity = host
        if (!wanted()) {
            // Toggle went off while the launch was in flight, or someone else started us.
            host.dismiss()
            return
        }
        host.show(currentFrame())
        // Every start, new window or not: a repeat `am start` brings our task to the front and
        // takes focus again (seen on the car).
        restoreFocus(host)
    }

    /** Activity destroyed. Main thread. */
    internal fun detach(host: HudOverlayActivity) {
        if (activity !== host) return
        activity = null
        ClusterPersistentEventLogger.log("hud_overlay_closed", mapOf("wanted" to wanted()))
        // Died while it should be up (killed, display reset): bring it back.
        if (wanted()) requestLaunch()
    }
}
