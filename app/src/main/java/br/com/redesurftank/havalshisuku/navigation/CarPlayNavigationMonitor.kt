package br.com.redesurftank.havalshisuku.navigation

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry
import br.com.redesurftank.havalshisuku.managers.AndroidAutoTelemetryKeys
import br.com.redesurftank.havalshisuku.managers.NavigationOwnership
import br.com.redesurftank.havalshisuku.managers.NavigationSource
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The CarPlay counterpart of AndroidAutoNavigationMonitor, always on: binds the OEM CarPlay
 * service, subscribes to route guidance and offers it to [NavigationOwnership] exactly like
 * Android Auto does, so the HUD and the theme key follow the first source to share navigation.
 * Also publishes `app.carplay.session` from the service's link status.
 *
 * CarPlay reports street + distance only (no confirmed maneuver yet, see CarPlayHudPolicy):
 * the HUD draws its text style and themes get a v1 payload with an empty `turn`.
 * Also follows CarPlay's own navigation state ([CarPlayNavigationAppState]), for the map only:
 * an app that sends no guidance (Waze) has no street or arrow to offer.
 * Read-only towards the OEM: subscribe/unsubscribe and a link-status read, nothing else.
 */
object CarPlayNavigationMonitor {
    private const val TAG = "CarPlayNavMonitor"
    private const val SERVICE_PACKAGE = "com.ts.carplay"
    private const val SERVICE_CLASS = "com.ts.carplay.CarPlayService"
    private const val SERVICE_DESCRIPTOR = "com.ts.carplay.common.aidl.ICarPlayService"
    private const val CALLBACK_DESCRIPTOR = "com.ts.carplay.common.aidl.IRouteGuidanceUpdateCallback"
    private const val APP_STATE_DESCRIPTOR = "com.ts.carplay.common.aidl.ICarPlayServiceCallback"
    private const val TRANSACTION_ADD_SERVICE_CALLBACK = 1
    private const val TRANSACTION_REMOVE_SERVICE_CALLBACK = 2
    private const val CALLBACK_APP_STATES_CHANGED = 4
    private const val TRANSACTION_SUBSCRIBE = 7
    private const val TRANSACTION_UNSUBSCRIBE = 8
    private const val CALLBACK_GUIDANCE_UPDATE = 1
    private const val TRANSACTION_GET_LINK_STATUS = 29
    private const val LINK_STATUS_ACTIVATED = 2
    /** Same silence limit as Android Auto (AndroidAutoNavigationMonitor.STALE_GUIDANCE_MS). */
    private const val STALE_GUIDANCE_MS = 60_000L
    /** Same cadence as Android Auto's session poll. */
    private const val LINK_POLL_MS = 1_500L
    /** The 5-minute capture test unsubscribes its own callback; re-assert ours now and then. */
    private const val RESUBSCRIBE_MS = 30_000L
    /** How long a fresh connection waits for an already running trip to show up. */
    private const val PROBE_MS = 3_000L
    private const val GUIDANCE_TRACE_BUDGET = 40
    // A restart replays "no route/loading" first, so never sooner than stale guidance is cleared.
    private const val STREAM_SILENCE_RESTART_MS = 60_000L
    private const val SESSION_UP_RESTART_DELAY_MS = 3_000L

    private val thread = HandlerThread("CarPlayNavMonitor").apply { start() }
    private val worker = Handler(thread.looper)
    private val stateListeners = CopyOnWriteArrayList<() -> Unit>()
    private val session = CarPlaySessionTracker()
    private val appState = CarPlayNavigationAppState()
    private val request = CarPlayGuidanceRequest()

    // Worker thread only.
    private var context: Context? = null
    private var started = false
    private var binding: Binding? = null
    private var generation = 0L
    private var failures = 0
    private var lastOffered: AndroidAutoNavigationTelemetry.Directions = AndroidAutoNavigationTelemetry.inactive()

    @Volatile var navigationActive: Boolean = false
        private set
    /** The phone navigates, with or without guidance (CarPlay's own state). For the map only. */
    @Volatile var phoneNavigating: Boolean = false
        private set
    /** The navigating app reports a route of its own. Stays false for one that sends none (Waze): CarPlayTurnCard. */
    @Volatile var guidanceSeen: Boolean = false
        private set
    @Volatile private var sessionValue: String = AndroidAutoTelemetryKeys.SESSION_STOPPED

    fun currentSessionValue(): String = sessionValue
    fun isSessionActive(): Boolean = sessionValue == AndroidAutoTelemetryKeys.SESSION_ACTIVE

    /** Session or navigation changed. Called on the monitor thread. */
    fun addStateListener(listener: () -> Unit) {
        stateListeners += listener
    }

    fun start(context: Context) {
        val app = context.applicationContext
        worker.post {
            if (started) return@post
            started = true
            this.context = app
            publishSession(force = true)
            bind()
            worker.post(linkPoll)
        }
    }

    private val linkPoll = object : Runnable {
        override fun run() {
            val linked = binding?.takeIf { it.subscribed }?.let { readLinkStatus(it) }
            if (session.onLinkStatus(linked, SystemClock.elapsedRealtime())) publishSession(force = false)
            worker.postDelayed(this, LINK_POLL_MS)
        }
    }

    private val staleGuidance = Runnable {
        Log.w(TAG, "No CarPlay guidance for $STALE_GUIDANCE_MS ms; clearing")
        offer(AndroidAutoNavigationTelemetry.inactive(), force = false)
    }

    private val probeEnd = Runnable { binding?.let { apply(it, request.onProbeEnded(), "probe_end") } }

    private fun apply(active: Binding, action: CarPlayGuidanceRequest.Action, reason: String) {
        when (action) {
            CarPlayGuidanceRequest.Action.NONE -> return
            CarPlayGuidanceRequest.Action.REGISTER -> {
                // Already in from the probe: leave first, so the service asks the iPhone again.
                transactCallback(active, TRANSACTION_UNSUBSCRIBE)
                transactCallback(active, TRANSACTION_SUBSCRIBE)
            }
            CarPlayGuidanceRequest.Action.UNREGISTER -> {
                transactCallback(active, TRANSACTION_UNSUBSCRIBE)
                offer(AndroidAutoNavigationTelemetry.inactive(), force = false)
            }
        }
        traceGuidance(active, "request", mapOf("action" to action.name, "reason" to reason))
    }

    private val resubscribe = object : Runnable {
        override fun run() {
            binding?.takeIf { it.subscribed && request.registered }?.let {
                val silentMs = SystemClock.elapsedRealtime() - it.lastGuidanceAtMs
                if (it.lastGuidanceAtMs == 0L || silentMs > STREAM_SILENCE_RESTART_MS) restartGuidanceStream(it, "silent")
                else if (!transactCallback(it, TRANSACTION_SUBSCRIBE)) traceGuidance(it, "resubscribe_refused", emptyMap())
            }
            worker.postDelayed(this, RESUBSCRIBE_MS)
        }
    }

    /**
     * The OEM service asks the iPhone for route guidance only when its listener set changes, and
     * the shared iAP2 stream can be stopped by the OEM app without our listener leaving it. A plain
     * re-subscribe then never revives it: car 11-27 07:18-07:33 got nothing with a route set,
     * while a fresh subscription at 07:33 got the route state at once. Stop then start forces it.
     * Only when the stream is silent or a CarPlay link just came up, never under live guidance.
     */
    private fun restartGuidanceStream(active: Binding, reason: String) {
        transactCallback(active, TRANSACTION_UNSUBSCRIBE)
        val started = transactCallback(active, TRANSACTION_SUBSCRIBE)
        if (active.restarts++ < 3 || !started) {
            traceGuidance(active, "stream_restart", mapOf("reason" to reason, "started" to started))
        }
    }

    private class Binding(val number: Long, val uid: Int) {
        /** Durable guidance traces left for this binding (Log.w rolls out of logcat in ~5 min). */
        val traceBudget = java.util.concurrent.atomic.AtomicInteger(GUIDANCE_TRACE_BUDGET)
        @Volatile var lastTracedState = Int.MIN_VALUE
        /** elapsedRealtime of the last guidance callback; 0 = none yet on this binding. */
        @Volatile var lastGuidanceAtMs = 0L
        var restarts = 0
        var requested = false
        var binder: IBinder? = null
        var subscribed = false
        val callback = GuidanceCallback(this)
        val appStateCallback = AppStateCallback(this)
        val death = IBinder.DeathRecipient { worker.post { lost(this, "binder_died") } }
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                worker.post { connected(this@Binding, service) }
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                worker.post { lost(this@Binding, "service_disconnected") }
            }
            override fun onBindingDied(name: ComponentName?) {
                worker.post { lost(this@Binding, "binding_died") }
            }
            override fun onNullBinding(name: ComponentName?) {
                worker.post { lost(this@Binding, "null_binding") }
            }
        }
    }

    private fun bind() {
        val ctx = context ?: return
        try {
            val uid = ctx.packageManager.getApplicationInfo(SERVICE_PACKAGE, 0).uid
            val active = Binding(++generation, uid)
            binding = active
            active.requested = ctx.bindService(
                Intent().setComponent(ComponentName(SERVICE_PACKAGE, SERVICE_CLASS)), active.connection, 0)
            if (!active.requested) lost(active, "bind_refused")
        } catch (error: Exception) {
            binding?.let { release(it) }
            retry("bind_error_${error.javaClass.simpleName}")
        }
    }

    private fun connected(active: Binding, remote: IBinder?) {
        if (binding !== active) return
        if (remote == null) { lost(active, "missing_binder"); return }
        try {
            require(remote.interfaceDescriptor == SERVICE_DESCRIPTOR) { "unexpected service descriptor" }
            active.binder = remote
            remote.linkToDeath(active.death, 0)
            // First the app states: they decide when to ask for guidance (CarPlayGuidanceRequest).
            val appStates = transact(active, TRANSACTION_ADD_SERVICE_CALLBACK, active.appStateCallback)
            active.subscribed = transactCallback(active, TRANSACTION_SUBSCRIBE)
            require(active.subscribed) { "subscription refused" }
            request.onConnected(appStates)
            worker.removeCallbacks(probeEnd)
            worker.postDelayed(probeEnd, PROBE_MS)
            failures = 0
            worker.removeCallbacks(resubscribe)
            worker.postDelayed(resubscribe, RESUBSCRIBE_MS)
            ClusterPersistentEventLogger.log("carplay_nav_monitor", mapOf("state" to "subscribed", "generation" to active.number, "appStates" to appStates))
        } catch (error: Exception) {
            Log.w(TAG, "CarPlay guidance subscription failed", error)
            lost(active, "subscribe_${error.javaClass.simpleName}")
        }
    }

    private fun transactCallback(active: Binding, transaction: Int): Boolean =
        transact(active, transaction, active.callback)

    private fun transact(active: Binding, transaction: Int, callback: IBinder): Boolean {
        val data = Parcel.obtain()
        return try {
            data.writeInterfaceToken(SERVICE_DESCRIPTOR)
            data.writeStrongBinder(callback)
            active.binder?.transact(transaction, data, null, IBinder.FLAG_ONEWAY) == true
        } catch (error: Exception) {
            false
        } finally {
            data.recycle()
        }
    }

    private fun readLinkStatus(active: Binding): Boolean? {
        val binder = active.binder ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(SERVICE_DESCRIPTOR)
            if (!binder.transact(TRANSACTION_GET_LINK_STATUS, data, reply, 0)) return null
            reply.readException()
            reply.readInt() == LINK_STATUS_ACTIVATED
        } catch (error: Exception) {
            null
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    private fun release(active: Binding) {
        if (binding === active) binding = null
        if (active.subscribed) {
            transact(active, TRANSACTION_REMOVE_SERVICE_CALLBACK, active.appStateCallback)
            transactCallback(active, TRANSACTION_UNSUBSCRIBE)
            active.subscribed = false
        }
        runCatching { active.binder?.unlinkToDeath(active.death, 0) }
        if (active.requested) {
            runCatching { context?.unbindService(active.connection) }
            active.requested = false
        }
        active.binder = null
        request.onDisconnected()
        worker.removeCallbacks(probeEnd)
        worker.removeCallbacks(resubscribe)
    }

    private fun lost(active: Binding, reason: String) {
        if (binding !== active) return
        release(active)
        offer(AndroidAutoNavigationTelemetry.inactive(), force = true)
        if (appState.reset()) publishPhoneNavigating(reason)
        retry(reason)
    }

    private fun retry(reason: String) {
        failures = minOf(failures + 1, 4)
        val delay = minOf(15_000L * failures, 60_000L)
        Log.w(TAG, "CarPlay service unavailable ($reason); retry in ${delay}ms")
        ClusterPersistentEventLogger.log("carplay_nav_monitor", mapOf("state" to "retry", "reason" to reason, "retryMs" to delay))
        worker.postDelayed({ if (binding == null) bind() }, delay)
    }

    private fun onAppState(owner: Binding, state: Int, entity: Int) {
        if (binding !== owner) return
        if (appState.onAppState(state, entity)) {
            apply(owner, request.onPhoneNavigating(appState.phoneNavigating), "phone_navigating")
            publishPhoneNavigating("entity_$entity")
        }
    }

    private fun publishPhoneNavigating(reason: String) {
        phoneNavigating = appState.phoneNavigating
        guidanceSeen = false // a new trip, or none
        ClusterPersistentEventLogger.log("carplay_phone_navigating", mapOf(
            "active" to phoneNavigating, "reason" to reason, "guidance" to navigationActive))
        notifyState()
    }

    private fun onGuidance(owner: Binding, raw: RawCarPlayGuidance?) {
        if (binding !== owner || !request.registered) return
        val directions = CarPlayHudPolicy.textDirections(raw)
        // First real CarPlay sessions (11-27) produced no guidance event at all. Record what
        // arrives: every state change, plus the first samples. Presence only, never road names.
        val state = raw?.mRouteGuidanceState ?: -1
        if (state > 0) request.onRouteSeen()
        if (guidanceSeen != (state > 0)) {
            guidanceSeen = state > 0
            notifyState()
        }
        val maneuver = raw?.mManeuverType ?: -1
        // State or maneuver change, plus the first samples: enough to check each mapped arrow and
        // the time unit against what the phone shows (CarPlayManeuvers).
        val key = state * 1000 + maneuver
        if (key != owner.lastTracedState || owner.traceBudget.get() > GUIDANCE_TRACE_BUDGET - 4) {
            owner.lastTracedState = key
            traceGuidance(owner, "sample", mapOf("state" to state, "maneuver" to maneuver,
                "turn" to directions.turn.ifEmpty { "-" },
                "units" to (raw?.mDistanceBetweenManeuverDisplayUnits ?: -1),
                "hasDistance" to !raw?.mDistanceBetweenManeuverDisplayStr.isNullOrBlank(),
                "hasRoad" to !raw?.mAfterManeuverRoadName.isNullOrBlank(),
                "timeLeftRaw" to (raw?.mTimeRemainingToDestination ?: -1L),
                "remainingM" to (directions.remainingM ?: -1), "active" to directions.active))
        }
        worker.removeCallbacks(staleGuidance)
        if (directions.active) worker.postDelayed(staleGuidance, STALE_GUIDANCE_MS)
        offer(directions, force = false)
    }

    /** Bounded durable trace of what the guidance callback receives, per binding. */
    private fun traceGuidance(owner: Binding, kind: String, fields: Map<String, Any?>) {
        if (owner.traceBudget.getAndDecrement() <= 0) return
        ClusterPersistentEventLogger.log("carplay_guidance_trace",
            mapOf("kind" to kind, "generation" to owner.number) + fields)
    }

    private fun offer(directions: AndroidAutoNavigationTelemetry.Directions, force: Boolean) {
        val wasActive = navigationActive
        if (!force && directions == lastOffered) return
        lastOffered = directions
        navigationActive = directions.active
        NavigationOwnership.offer(NavigationSource.CARPLAY, directions, force = force)
        if (wasActive != directions.active) {
            if (!directions.active) worker.removeCallbacks(staleGuidance)
            ClusterPersistentEventLogger.log("carplay_navigation", mapOf("active" to directions.active))
            notifyState()
        }
    }

    private fun publishSession(force: Boolean) {
        val value = if (session.active) AndroidAutoTelemetryKeys.SESSION_ACTIVE else AndroidAutoTelemetryKeys.SESSION_STOPPED
        if (!force && value == sessionValue) return
        sessionValue = value
        ServiceManager.getInstance().dispatchTelemetryOnly(AndroidAutoTelemetryKeys.CARPLAY_SESSION, value)
        ClusterPersistentEventLogger.log("carplay_session", mapOf("value" to value))
        if (!session.active) offer(AndroidAutoNavigationTelemetry.inactive(), force = true)
        // A new CarPlay session does not inherit the previous session's route guidance request
        // (car 11-27 07:31-07:32 reconnect: silent until a fresh subscription). Ask again once the
        // link has settled.
        // Only if nothing arrived since the link came up: restarting a live stream replays
        // no-route/loading first, which blinked the card and let NavigationOwnership go to NONE for
        // 0.4 s (car 11-27 07:49:54), long enough for another source to take the outputs.
        if (session.active) {
            val upAt = SystemClock.elapsedRealtime()
            worker.postDelayed({
                binding?.takeIf { it.subscribed && request.registered && session.active && it.lastGuidanceAtMs < upAt }
                    ?.let { restartGuidanceStream(it, "session_up") }
            }, SESSION_UP_RESTART_DELAY_MS)
        }
        notifyState()
    }

    private fun notifyState() {
        for (listener in stateListeners) runCatching { listener() }.onFailure { Log.e(TAG, "State listener failed", it) }
    }

    /** The OEM service's general callback; only the app states are read, the rest is ignored. */
    private class AppStateCallback(private val owner: Binding) : Binder() {
        init {
            attachInterface(object : IInterface {
                override fun asBinder(): IBinder = this@AppStateCallback
            }, APP_STATE_DESCRIPTOR)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) {
                reply?.writeString(APP_STATE_DESCRIPTOR)
                return true
            }
            if (code < FIRST_CALL_TRANSACTION || code > LAST_CALL_TRANSACTION) {
                return super.onTransact(code, data, reply, flags)
            }
            if (code != CALLBACK_APP_STATES_CHANGED || Binder.getCallingUid() != owner.uid) return true
            val read = runCatching {
                data.enforceInterface(APP_STATE_DESCRIPTOR)
                data.readInt() to data.readInt()
            }.getOrElse {
                Log.w(TAG, "Unreadable CarPlay app state callback", it)
                return true
            }
            worker.post { onAppState(owner, read.first, read.second) }
            return true
        }
    }

    private class GuidanceCallback(private val owner: Binding) : Binder() {
        init {
            attachInterface(object : IInterface {
                override fun asBinder(): IBinder = this@GuidanceCallback
            }, CALLBACK_DESCRIPTOR)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) {
                reply?.writeString(CALLBACK_DESCRIPTOR)
                return true
            }
            if (code != CALLBACK_GUIDANCE_UPDATE) {
                traceGuidance(owner, "unexpected_code", mapOf("code" to code))
                return super.onTransact(code, data, reply, flags)
            }
            val caller = Binder.getCallingUid()
            if (caller != owner.uid) {
                traceGuidance(owner, "dropped_uid", mapOf("caller" to caller, "expected" to owner.uid))
                return true
            }
            owner.lastGuidanceAtMs = SystemClock.elapsedRealtime()
            val parsed = runCatching {
                require(data.dataAvail() <= CarPlayGuidanceParcel.MAX_BYTES + 512) { "oversized transaction" }
                data.enforceInterface(CALLBACK_DESCRIPTOR)
                CarPlayGuidanceReader.read(CarPlayGuidanceParcel(data))
            }
            if (parsed.isFailure) {
                Log.w(TAG, "Unreadable CarPlay guidance callback", parsed.exceptionOrNull())
                val error = parsed.exceptionOrNull()
                traceGuidance(owner, "unreadable", mapOf("error" to (error?.javaClass?.simpleName ?: "?"),
                    "message" to (error?.message.orEmpty().take(80))))
                return true
            }
            worker.post { onGuidance(owner, parsed.getOrNull()) }
            return true
        }
    }
}
