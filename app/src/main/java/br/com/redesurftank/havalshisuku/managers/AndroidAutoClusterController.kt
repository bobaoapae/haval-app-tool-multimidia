package br.com.redesurftank.havalshisuku.managers

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.api.AaClusterProtocol
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.projectors.AaClusterVideoHost
import br.com.redesurftank.havalshisuku.streams.ImpulseStreams
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Owns AA telemetry and demand for the independent D3 CLUSTER output.
 * The exact-profile Service registers CLUSTER before discovery with automatic
 * projection disabled. Readiness means a current authenticated rendered frame,
 * never a mounted APK, a local focus callback or merely an allocated Surface.
 */
object AndroidAutoClusterController {
    private const val TAG = "AaClusterCtrl"
    /** Guidance can drop for a moment while re-routing; don't tear the map down for that. */
    private const val NAVIGATION_HIDE_DEBOUNCE_MS = 5_000L
    private const val STALL_CHECK_MS = 1_000L
    /** Same gap idea as Rafael's manual stop/start of navigation, just shorter. */
    private const val STALL_RESTART_GAP_MS = 1_500L

    private val sessionDebouncer = AndroidAutoSessionTelemetry.Debouncer()
    private val started = AtomicBoolean(false)
    private val clusterRequested = AtomicBoolean(false)
    private val navigationActive = AtomicBoolean(false)
    private val lastNavigationActiveAtMs = AtomicLong(0L)
    private val sessionStopSuppressed = AtomicBoolean(false)
    /** An app sent to D1/D3 gets the cluster; the map steps aside until it leaves. */
    private val secondaryAppActive = AtomicBoolean(false)
    private val demandEpoch = AtomicLong()
    private val surfaceAttached = AtomicBoolean(false)
    private var deliveredGeneration = -1L // main-thread Surface lifecycle token
    private var deliveredDemandEpoch = -1L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val client by lazy {
        AndroidAutoClusterClient(App.getContext()) { state, reason ->
            // Frames reach the decoder's output (the D3 view, or with the GPU tee its input).
            val streaming = state == AaClusterProtocol.LIVE && streamWanted() &&
                AaClusterVideoHost.peekSurface()?.isValid == true
            streamLive = streaming
            // ...and D3 is what wants them. Unchanged meaning for everything D3-side.
            val live = streaming && wantsOutput()
            // Our own resets clear surfaceAttached first, so only the Service leaving LIVE reads as a drop.
            val wasLive = surfaceAttached.getAndSet(live)
            AaClusterVideoHost.setLive(live)
            notifyHostProjectionFlag(live)
            ImpulseStreams.onMapStreaming(streaming, mapAvailable())
            val previousState = lastClientState
            lastClientState = state
            if (state != previousState || live != wasLive) logClientState(state, reason, streaming, live, wasLive)
            mainHandler.post { onLiveChanged(live, wasLive) }
            Log.w(TAG, "CLUSTER state=$state live=$live streaming=$streaming reason=$reason")
        }
    }

    @Volatile private var lastClientState = -1
    /** The delivered output is getting frames, whoever wants them. Main thread. */
    private var streamLive = false

    /** A new output (or none) starts over: LIVE has to be announced again. Main thread. */
    private fun deliver(surface: ClusterSurfaceOutput?) {
        streamLive = false
        client.setOutput(surface)
    }

    /**
     * Durable: which state the Service reported and why, and - when the map leaves D3 - every demand
     * input, so a map that stopped mid-route can be explained after the trip (logcat holds ~2 min).
     * Only on changes: a handful per route.
     */
    private fun logClientState(state: Int, reason: String, streaming: Boolean, live: Boolean, wasLive: Boolean) {
        val values = mutableMapOf<String, Any?>(
            "state" to state,
            "reason" to reason,
            "streaming" to streaming,
            "live" to live
        )
        if (wasLive && !live) {
            values["settingOn"] = runCatching { navigationShownOnTheme() }.getOrNull()
            values["requested"] = clusterRequested.get()
            values["session"] = isSessionActive()
            values["navigating"] = navigationActive.get()
            values["secondaryApp"] = secondaryAppActive.get()
            values["mainScreenOff"] = MainScreenGate.isOff()
            values["owner"] = NavigationOwnership.mayShowMap(NavigationSource.ANDROID_AUTO)
            values["surfaceValid"] = AaClusterVideoHost.peekSurface()?.isValid
        }
        ClusterPersistentEventLogger.log("aa_cluster_state", values)
    }

    // Drop recovery, main thread only. See AaClusterStallPolicy.dropRetryDelayMs.
    private var dropRetries = 0
    private var dropSinceMs = 0L // 0 = not armed
    private var dropKind = ""
    private val dropRecovery = Runnable { recoverDrop() }

    /** The map is wanted on D3 but not LIVE: if it still isn't in [delayMs], re-request it. */
    private fun armDropRecovery(kind: String, delayMs: Long) {
        dropRetries = 0
        dropKind = kind
        dropSinceMs = SystemClock.elapsedRealtime()
        mainHandler.removeCallbacks(dropRecovery)
        mainHandler.postDelayed(dropRecovery, delayMs)
    }

    // Stall watchdog, main thread only. See AaClusterStallPolicy.
    private var liveSinceMs = 0L
    private var stallSinceMs = 0L
    private var lastStallRestartMs = 0L
    private val stallWatchdog = object : Runnable {
        override fun run() {
            checkStall()
            if (surfaceAttached.get()) mainHandler.postDelayed(this, STALL_CHECK_MS)
        }
    }
    private val sessionPollRunnable = object : Runnable {
        override fun run() {
            val status = DisplayAppLauncher.readAndroidAutoLinkStatusIfAlreadyBound("AA_SESSION_POLL")
            val dcmEvidenceRecent =
                DisplayAppLauncher.hasRecentAndroidAutoDcmProjectionActiveEvidenceForSession()
            val next = AndroidAutoSessionTelemetry.statusForPoll(
                linkStatus = status,
                dcmEvidenceRecent = dcmEvidenceRecent,
                sessionActive = isSessionActive()
            )
            if (next != null) {
                onLinkStatus(next)
            }
            mainHandler.postDelayed(this, 1_500L)
        }
    }

    @Volatile
    private var lastSessionValue: String = AndroidAutoTelemetryKeys.SESSION_STOPPED

    fun start() {
        if (!started.compareAndSet(false, true)) return
        Log.i(TAG, "Starting Android Auto cluster session monitor")
        publishSession(AndroidAutoTelemetryKeys.SESSION_STOPPED, force = true)
        NavigationOwnership.publishInactiveAtStart()
        // The map follows whoever shares navigation first; re-check when that changes.
        NavigationOwnership.addOwnerListener { attachIfSessionAllows("navigation_owner") }
        mainHandler.removeCallbacks(sessionPollRunnable)
        mainHandler.post(sessionPollRunnable)
    }

    fun onLinkStatus(status: Int?, nowMs: Long = SystemClock.elapsedRealtime()) {
        val navigationEvidenceRecent =
            AndroidAutoSessionTelemetry.hasRecentNavigationEvidence(
                lastActiveAtMs = lastNavigationActiveAtMs.get(),
                nowMs = nowMs
            )
        val effectiveStatus = AndroidAutoSessionTelemetry.statusWithNavigationEvidence(
            linkStatus = status,
            navigationEvidenceRecent = navigationEvidenceRecent
        )
        if (effectiveStatus != status && sessionStopSuppressed.compareAndSet(false, true)) {
            val navigationAgeMs = nowMs - lastNavigationActiveAtMs.get()
            Log.w(
                TAG,
                "Ignoring transient AA stopped status while navigation evidence is fresh " +
                    "status=$status navigationAgeMs=$navigationAgeMs"
            )
            ClusterPersistentEventLogger.log(
                "aa_cluster_session_stop_suppressed",
                mapOf("link_status" to status, "navigation_age_ms" to navigationAgeMs)
            )
        } else if (effectiveStatus == status) {
            sessionStopSuppressed.set(false)
        }
        val published = sessionDebouncer.onStatus(effectiveStatus, nowMs) ?: return
        publishSession(published, force = false)
    }

    private val sessionListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    /** Called after the phone links or unlinks ([isSessionActive] is already the new value). Any thread. */
    fun addSessionListener(listener: () -> Unit) {
        sessionListeners += listener
    }

    fun currentSessionValue(): String = lastSessionValue

    fun isSessionActive(): Boolean {
        return lastSessionValue == AndroidAutoTelemetryKeys.SESSION_ACTIVE
    }

    fun isClusterRequested(): Boolean = clusterRequested.get()

    /** Read-only: Maps on Android Auto is guiding. Other features may read it; AA never calls out. */
    fun isNavigationActive(): Boolean = navigationActive.get()

    /**
     * The map shows only while the user's setting is on ([navigationShownOnTheme]), the theme
     * asked for it, AA is linked, Maps is guiding and no app is on D1/D3. The map is drawn inside D3's Presentation, above anything on D1/D3, so it
     * would otherwise cover the app. It also yields while another source owns navigation
     * ([NavigationOwnership]: the first to share guidance wins).
     */
    private fun wantsOutput(): Boolean = AaClusterDemandPolicy.wanted(
        AaClusterDemandPolicy.Inputs(
            settingOn = navigationShownOnTheme(),
            requested = clusterRequested.get(),
            sessionActive = isSessionActive(),
            navigating = navigationActive.get(),
            secondaryAppActive = secondaryAppActive.get(),
            mainScreenOff = MainScreenGate.isOff()
        )
    ) && NavigationOwnership.mayShowMap(NavigationSource.ANDROID_AUTO)

    fun isSurfaceAttached(): Boolean = surfaceAttached.get()

    /** GPU tee on: the stream can feed Impulse hub subscribers, not only D3. */
    private fun teeActive(): Boolean = AaClusterVideoHost.isTeeMode()

    /**
     * AA could send the map right now: linked and guiding (or just linked, with
     * [ImpulseStreams.mapWithoutRoute]), and the tee can hand it out - and AA owns
     * navigation. The first source to share navigation owns every navigation output, so while
     * another source guides, no AA map shows anywhere, hub widgets included. (mayShowMap is true when
     * nobody is guiding.) Owner changes re-run reconcileOutput via the listener in start(), which
     * republishes this.
     */
    private fun mapAvailable(): Boolean = teeActive() && isSessionActive() &&
        (navigationActive.get() || ImpulseStreams.mapWithoutRoute()) &&
        NavigationOwnership.mayShowMap(NavigationSource.ANDROID_AUTO)

    /**
     * The CLUSTER stream is wanted: D3 shows it ([wantsOutput]), or a hub widget does. A widget
     * does not need the cluster theme to ask, nor D1/D3 to be free - D3 stays hidden for it.
     */
    private fun streamWanted(): Boolean =
        !MainScreenGate.isOff() && (wantsOutput() || (mapAvailable() && ImpulseStreams.mapDemand()))

    /** MainScreenGate: the car's main screen went off or on. Any thread. */
    fun onMainScreenChanged(reason: String) {
        attachIfSessionAllows("main_screen_$reason")
    }

    /** ImpulseStreams: the first map subscriber arrived, or the last one left. Any thread. */
    fun onMapDemandChanged() {
        attachIfSessionAllows("hub_map_demand")
    }

    /**
     * Theme / external command. Does not persist across disconnects: a new
     * session starts over and the theme must ask again.
     */
    fun setClusterMapEnabled(enabled: Boolean, source: String) {
        Log.w(TAG, "setClusterMapEnabled enabled=$enabled source=$source session=$lastSessionValue")
        if (clusterRequested.getAndSet(enabled) != enabled) demandEpoch.incrementAndGet()
        if (!enabled) {
            detachSurface("disabled_by_$source")
            return
        }
        if (!isSessionActive()) {
            Log.i(TAG, "CLUSTER map requested with no AA session; will attach after session=active")
            return
        }
        attachIfSessionAllows(source)
    }

    /** D3 projector: whether any app is on D1 or D3 right now. Any thread. */
    fun setSecondaryDisplayAppActive(active: Boolean, source: String) {
        if (secondaryAppActive.getAndSet(active) == active) return
        Log.w(TAG, "CLUSTER secondary-display app active=$active source=$source")
        attachIfSessionAllows(if (active) "secondary_app_arrived" else "secondary_app_left")
    }

    fun onNavigationUpdate(update: AndroidAutoNavigationTelemetry.Directions, nowMs: Long = SystemClock.elapsedRealtime()) {
        onNavigationActive(update.active, nowMs)
        // HUD and theme key, throttled as before; ignored while another source owns navigation.
        NavigationOwnership.offer(NavigationSource.ANDROID_AUTO, update, nowMs)
    }

    fun snapshotDirectionsJson(): String = NavigationOwnership.lastDirectionsJson()

    /**
     * The user's setting for navigation on the cluster ([SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION]):
     * the theme's turn-by-turn and the map on D3, together.
     */
    fun navigationShownOnTheme(): Boolean =
        br.com.redesurftank.App.getDeviceProtectedContext()
            .getSharedPreferences("haval_prefs", android.content.Context.MODE_PRIVATE)
            .getBoolean(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION.key, true)

    /** "No navigation", as a theme sees it while [navigationShownOnTheme] is off. */
    val INACTIVE_DIRECTIONS_JSON: String by lazy { AndroidAutoNavigationTelemetry.inactive().toJson() }

    /** The user's setting changed: the turn-by-turn and the map on D3 follow at once, mid-route too. */
    fun onNavigationSettingChanged() {
        republishDirections()
        demandEpoch.incrementAndGet()
        attachIfSessionAllows("user_setting")
    }

    private fun republishDirections() {
        ServiceManager.getInstance().dispatchTelemetryOnly(AndroidAutoTelemetryKeys.DIRECTIONS, snapshotDirectionsJson())
    }

    fun peekSurface(): Surface? = AaClusterVideoHost.peekSurface()

    private val navigationEndedRunnable = Runnable {
        if (navigationActive.getAndSet(false)) {
            Log.w(TAG, "CLUSTER navigation ended; hiding map")
            ClusterServiceStartLatch.release(ClusterServiceStartLatch.ANDROID_AUTO)
            attachIfSessionAllows("navigation_ended")
        }
    }

    private fun onNavigationActive(active: Boolean, nowMs: Long) {
        if (active) {
            lastNavigationActiveAtMs.set(nowMs)
            mainHandler.removeCallbacks(navigationEndedRunnable)
            if (!navigationActive.getAndSet(true)) {
                Log.w(TAG, "CLUSTER navigation started")
                ImpulseStreams.onMapAvailability(mapAvailable())
                if (clusterRequested.get() || ImpulseStreams.mapDemand()) attachIfSessionAllows("navigation_started")
            }
            if (AndroidAutoSessionTelemetry.shouldReviveSessionFromNavigation(
                    navigationActive = true,
                    sessionActive = isSessionActive()
                )
            ) {
                // Guidance only comes from a linked phone. The fresh evidence just recorded
                // makes onLinkStatus publish active; main thread, like the session poll.
                mainHandler.post {
                    if (!isSessionActive()) onLinkStatus(null)
                }
            }
        } else if (navigationActive.get()) {
            mainHandler.removeCallbacks(navigationEndedRunnable)
            mainHandler.postDelayed(navigationEndedRunnable, NAVIGATION_HIDE_DEBOUNCE_MS)
        }
    }

    private fun publishSession(value: String, force: Boolean) {
        if (!force && value == lastSessionValue) return
        lastSessionValue = value
        br.com.redesurftank.havalshisuku.models.BottomBarState.publishAndroidAutoLinked(
            value == AndroidAutoTelemetryKeys.SESSION_ACTIVE
        )
        ServiceManager.getInstance().dispatchTelemetryOnly(AndroidAutoTelemetryKeys.SESSION, value)
        if (value == AndroidAutoTelemetryKeys.SESSION_STOPPED) {
            onSessionStopped()
        } else {
            ImpulseStreams.onMapAvailability(mapAvailable())
            if (clusterRequested.get() || ImpulseStreams.mapDemand()) attachIfSessionAllows("session_active")
        }
        for (listener in sessionListeners) {
            runCatching { listener() }.onFailure { Log.e(TAG, "Session listener failed", it) }
        }
    }

    private fun onSessionStopped() {
        if (clusterRequested.getAndSet(false)) demandEpoch.incrementAndGet()
        mainHandler.removeCallbacks(navigationEndedRunnable)
        navigationActive.set(false)
        ClusterServiceStartLatch.release(ClusterServiceStartLatch.ANDROID_AUTO)
        lastNavigationActiveAtMs.set(0L)
        sessionStopSuppressed.set(false)
        detachSurface("session_stopped")
        // Clears the HUD and sends "no navigation" to themes at once, when AA owned navigation.
        NavigationOwnership.offer(NavigationSource.ANDROID_AUTO, AndroidAutoNavigationTelemetry.inactive(), force = true)
        sessionDebouncer.reset()
        lastSessionValue = AndroidAutoTelemetryKeys.SESSION_STOPPED
    }

    private fun attachIfSessionAllows(source: String) {
        mainHandler.post { reconcileOutput(source) }
    }

    private fun reconcileOutput(source: String) {
        ImpulseStreams.onMapAvailability(mapAvailable())
        // Re-read demand on the main thread: an older posted enable must not
        // recreate output after a rapid disable or session disconnect.
        if (!streamWanted()) {
            surfaceAttached.set(false)
            notifyHostProjectionFlag(false)
            if (deliveredGeneration != -1L) deliver(null)
            deliveredGeneration = -1L
            AaClusterVideoHost.hide()
            return
        }
        if (!wantsOutput()) {
            // Only a hub widget wants the map: the stream runs into the tee, D3 stays hidden.
            if (surfaceAttached.getAndSet(false)) notifyHostProjectionFlag(false)
            AaClusterVideoHost.hide()
        } else if (!AaClusterVideoHost.isShown()) {
            surfaceAttached.set(false)
            notifyHostProjectionFlag(false)
            if (!AaClusterVideoHost.show(App.getContext())) {
                Log.w(TAG, "CLUSTER awaits Presentation ($source)")
                // The tee input does not need the Presentation; without the tee there is nothing yet.
                if (!teeActive()) return
            } else {
                // "Iniciar serviço na projeção no cluster": once per trip.
                br.com.redesurftank.havalshisuku.services.BottomBarService.requestServiceStartForClusterMap(
                    ClusterServiceStartLatch.ANDROID_AUTO, "AA_CLUSTER_MAP_SHOWN"
                )
            }
        }
        AaClusterVideoHost.ensureTeeOutput()
        AaClusterVideoHost.peekOutput()?.let {
            onSurfaceAvailable(it, AaClusterVideoHost.surfaceGeneration())
        }
        if (wantsOutput() && AaClusterVideoHost.isShown()) syncD3WithStream(source)
    }

    /** Main thread. See [AaClusterDemandPolicy.onD3Shown]. */
    private fun syncD3WithStream(source: String) {
        val action = AaClusterDemandPolicy.onD3Shown(
            attached = surfaceAttached.get(),
            delivered = deliveredGeneration != -1L,
            streamLive = streamLive && AaClusterVideoHost.peekSurface()?.isValid == true,
            recoveryArmed = dropSinceMs != 0L
        )
        when (action) {
            AaClusterDemandPolicy.D3Action.NONE -> Unit
            AaClusterDemandPolicy.D3Action.WATCH_START ->
                armDropRecovery("start", AaClusterStallPolicy.START_TIMEOUT_MS)
            AaClusterDemandPolicy.D3Action.ADOPT_RUNNING_STREAM -> {
                Log.w(TAG, "CLUSTER D3 takes over the running stream ($source)")
                ClusterPersistentEventLogger.log("aa_cluster_state", mapOf(
                    "state" to lastClientState, "reason" to "d3_adopted_$source", "streaming" to true, "live" to true))
                surfaceAttached.set(true)
                AaClusterVideoHost.setLive(true)
                notifyHostProjectionFlag(true)
                // Starts the stall watchdog, as a LIVE from the Service does.
                onLiveChanged(live = true, wasLive = false)
            }
        }
    }

    /** The client borrows the owned consumer until an authenticated terminal release. */
    internal fun onSurfaceAvailable(surface: ClusterSurfaceOutput, generation: Long) {
        val epoch = demandEpoch.get()
        if (streamWanted() && surface.isAvailable && deliveredGeneration == generation && deliveredDemandEpoch == epoch) return
        surfaceAttached.set(false)
        notifyHostProjectionFlag(false)
        if (streamWanted() && surface.isAvailable) {
            deliveredGeneration = generation
            deliveredDemandEpoch = epoch
            deliver(surface)
            // Field 2026-12-06 18:20: AA owned navigation for 3 min and the map never went LIVE
            // (normally ~2 s). A request that is not LIVE in time is retried like a drop.
            if (wantsOutput() && dropSinceMs == 0L) armDropRecovery("start", AaClusterStallPolicy.START_TIMEOUT_MS)
        } else {
            deliveredGeneration = -1L
            deliver(null)
        }
    }

    internal fun onSurfaceDestroyed() {
        deliveredGeneration = -1L
        surfaceAttached.set(false)
        notifyHostProjectionFlag(false)
        deliver(null)
    }

    internal fun onHostAvailable() {
        mainHandler.post { reconcileOutput("presentation_available") }
    }

    private fun detachSurface(reason: String) {
        surfaceAttached.set(false)
        notifyHostProjectionFlag(false)
        mainHandler.post {
            reconcileOutput(reason)
        }
    }

    private fun onLiveChanged(live: Boolean, wasLive: Boolean) {
        mainHandler.removeCallbacks(stallWatchdog)
        if (!live) {
            // The Service left LIVE by itself. If the map is still wanted, ask for it again.
            if (wasLive) armDropRecovery("drop", AaClusterStallPolicy.dropRetryDelayMs(0))
            return
        }
        mainHandler.removeCallbacks(dropRecovery)
        if (dropSinceMs != 0L) {
            // Only a recovery that had to retry is news; a normal start resumes on its own.
            if (dropRetries > 0 || dropKind != "start") {
                ClusterPersistentEventLogger.log(
                    "aa_cluster_drop_resumed",
                    mapOf(
                        "kind" to dropKind,
                        "gapMs" to (SystemClock.elapsedRealtime() - dropSinceMs),
                        "retries" to dropRetries
                    )
                )
            }
            dropSinceMs = 0L
        }
        dropRetries = 0
        liveSinceMs = SystemClock.elapsedRealtime()
        mainHandler.postDelayed(stallWatchdog, STALL_CHECK_MS)
    }

    private fun recoverDrop() {
        if (surfaceAttached.get() || !streamWanted() || !wantsOutput()) {
            // Live again, or not a drop any more: the route ended, the session stopped, the screen went off...
            dropSinceMs = 0L
            dropRetries = 0
            return
        }
        ClusterPersistentEventLogger.log(
            "aa_cluster_drop_restart",
            mapOf(
                "kind" to dropKind,
                "attempt" to (dropRetries + 1),
                "state" to lastClientState,
                "dropAgeMs" to (SystemClock.elapsedRealtime() - dropSinceMs)
            )
        )
        Log.w(TAG, "CLUSTER dropped while wanted (state=$lastClientState); re-requesting the stream")
        // Same as a stall restart: release the decoder, then ask again for a fresh stream.
        deliveredGeneration = -1L
        surfaceAttached.set(false)
        deliver(null)
        mainHandler.postDelayed({ reconcileOutput("drop_restart") }, STALL_RESTART_GAP_MS)
        dropRetries++
        mainHandler.postDelayed(
            dropRecovery,
            STALL_RESTART_GAP_MS + AaClusterStallPolicy.dropRetryDelayMs(dropRetries)
        )
    }

    private fun checkStall() {
        if (!surfaceAttached.get() || !AaClusterVideoHost.isShown()) return
        val now = SystemClock.elapsedRealtime()
        val ageMs = now - maxOf(AaClusterVideoHost.lastFrameAtMs(), liveSinceMs)
        if (!AaClusterStallPolicy.isStalled(ageMs)) {
            if (stallSinceMs != 0L) {
                ClusterPersistentEventLogger.log(
                    "aa_cluster_stall_resumed",
                    mapOf(
                        "gapMs" to (now - stallSinceMs),
                        "restarted" to (lastStallRestartMs >= stallSinceMs)
                    )
                )
                stallSinceMs = 0L
            }
            return
        }
        val speedKmh = ServiceManager.getInstance()
            .getData(CarConstants.CAR_BASIC_VEHICLE_SPEED.value)?.toFloatOrNull() ?: 0f
        if (stallSinceMs == 0L) {
            stallSinceMs = now - ageMs
            ClusterPersistentEventLogger.log(
                "aa_cluster_stall",
                mapOf("frameAgeMs" to ageMs, "speedKmh" to speedKmh)
            )
        }
        if (!AaClusterStallPolicy.shouldRestart(ageMs, speedKmh, now - lastStallRestartMs)) return
        lastStallRestartMs = now
        ClusterPersistentEventLogger.log(
            "aa_cluster_stall_restart",
            mapOf("frameAgeMs" to ageMs, "speedKmh" to speedKmh)
        )
        Log.w(TAG, "CLUSTER stalled ${ageMs}ms at ${speedKmh}km/h; restarting the stream")
        // Drop the request and ask again, as stopping/restarting navigation does: the Service
        // releases this decoder and the phone starts a fresh stream from a keyframe. The map
        // keeps its last frame on screen meanwhile (setLive(false) does not fade it out).
        deliveredGeneration = -1L
        surfaceAttached.set(false)
        deliver(null)
        mainHandler.postDelayed({ reconcileOutput("stall_restart") }, STALL_RESTART_GAP_MS)
        // If the fresh stream does not come back LIVE, keep asking as for a drop.
        armDropRecovery("stall", STALL_RESTART_GAP_MS + AaClusterStallPolicy.dropRetryDelayMs(0))
    }

    private fun notifyHostProjectionFlag(enabled: Boolean) {
        ServiceManager.getInstance().dispatchServiceManagerEvent(
            br.com.redesurftank.havalshisuku.models.ServiceManagerEventType.AA_CLUSTER_SURFACE,
            enabled
        )
    }

}
