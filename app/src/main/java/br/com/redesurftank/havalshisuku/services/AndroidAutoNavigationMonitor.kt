package br.com.redesurftank.havalshisuku.services

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Binder
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry

/**
 * Registers a `LinkCallback` on the vendor projection service purely to receive
 * turn-by-turn, and feeds [AndroidAutoClusterController.onNavigationUpdate].
 *
 * Deliberately separate from [AndroidAutoNowPlayingMonitor]: that one is held
 * off by `ANDROID_AUTO_NOW_PLAYING_MONITOR_ENABLED = false` because AA media is
 * owned by the patched AA App's MediaSession bridge, and re-enabling it to get
 * nav would double-fire the media path. This monitor handles only the
 * navigation transactions, plus media for display on the cluster
 * ([AndroidAutoMediaInfo]); it never controls playback.
 *
 * Transaction codes come from the vendor decompile,
 * `apks/AndroidAutoAdapter_decompiled/.../sdk/aidl/LinkCallback$Stub.smali`.
 */
object AndroidAutoNavigationMonitor {
    private const val TAG = "AaNavMonitor"
    private const val ANDROID_AUTO_SERVICE_PACKAGE = "com.ts.androidauto.projectionservice"
    private const val ANDROID_AUTO_SERVICE_ACTION = "com.ts.androidauto.action.AndroidAutoService"
    private const val LINK_CALLBACK_DESCRIPTOR = "com.ts.androidauto.sdk.aidl.LinkCallback"

    private const val TRANSACTION_ADD_LINK_CALLBACK = 1
    private const val TRANSACTION_REMOVE_LINK_CALLBACK = 2
    private const val TRANSACTION_GET_MUSIC_STATUS = 27
    private const val TRANSACTION_ON_STATUS_CHANGED = 1
    private const val TRANSACTION_ON_REQUEST_VIDEO_FOCUS = 2
    private const val TRANSACTION_ON_NAVIGATION_FOCUS_CHANGED = 3
    private const val TRANSACTION_ON_MUSIC_STATUS_CHANGED = 4
    private const val TRANSACTION_ON_MEDIA_METADATA_CHANGE = 5
    private const val TRANSACTION_ON_MEDIA_PROGRESS_CHANGE = 6
    private const val TRANSACTION_NOTIFY_WIFI_CONNECT_ERROR = 14
    private const val TRANSACTION_ON_VIDEO_FOCUS_STATUS_CHANGED = 15
    private const val TRANSACTION_ON_NOTIFY_NAVIGATION_STATE = 7
    private const val TRANSACTION_ON_NOTIFY_NEXT_TURN = 8
    private const val TRANSACTION_ON_NOTIFY_NEXT_TURN_DISTANCE = 9

    // What this head unit actually sends. Codes 7/8/9 stay handled above
    // because other builds do use them, but on this car the route arrives as
    // state + position at ~1 Hz.
    private const val TRANSACTION_ON_NAVIGATION_STATE = 10
    private const val TRANSACTION_ON_NAVIGATION_CURRENT_POSITION = 11

    private const val BIND_RETRY_INTERVAL_MS = 5_000L
    private const val MAX_ARTWORK_BYTES = 1_000_000
    private val MEDIA_GONE_STATUS = setOf("DEACTIVATED", "CONNECT_FAILED", "CONNECT_ERROR")

    // Guidance is meant to stream ~1 Hz (Maps does). Waze often goes quiet for
    // tens of seconds between manoeuvre ticks — measured 2026-09-24 on the car:
    // one state+position frame, then nothing until STALE_GUIDANCE_MS fired and
    // the TBT popup vanished while AA session was still active. 10 s was fine
    // for Maps and wrong for Waze; keep the safety net, just give Waze room.
    private const val STALE_GUIDANCE_MS = 60_000L

    private val accumulator = AndroidAutoNavigationTelemetry.Accumulator()
    private val callback = LinkCallbackBinder()
    private val lock = Any()

    private var appContext: Context? = null
    private var serviceBinder: IBinder? = null
    private var bound = false
    private var started = false
    private var retryScheduled = false
    @Volatile private var lastLaneSignature: String? = null
    @Volatile private var lastRoundaboutSignature: String? = null

    private val retryHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private val staleGuidanceRunnable = Runnable {
        if (accumulator.current().active) {
            clearNavigation("no navigation update for $STALE_GUIDANCE_MS ms")
        }
    }

    private val deathRecipient =
        IBinder.DeathRecipient {
            Log.w(TAG, "Projection service binder died; will rebind")
            AndroidAutoMediaInfo.shared.clear()
            AndroidAutoLinkTrace.binding("binder_died")
            synchronized(lock) {
                serviceBinder = null
                bound = false
            }
            clearNavigation("binder died")
            scheduleRetry()
        }

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                synchronized(lock) {
                    serviceBinder = service
                    bound = true
                }
                runCatching { service?.linkToDeath(deathRecipient, 0) }
                registerCallback(service)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                synchronized(lock) {
                    serviceBinder = null
                    bound = false
                }
                AndroidAutoLinkTrace.binding("service_disconnected")
                AndroidAutoMediaInfo.shared.clear()
                clearNavigation("service disconnected")
                scheduleRetry()
            }
        }

    fun start(context: Context) {
        synchronized(lock) {
            if (started) return
            started = true
            appContext = context.applicationContext
        }
        Log.w(TAG, "Starting Android Auto navigation monitor")
        bindProjectionService()
    }

    private fun bindProjectionService() {
        val ctx = synchronized(lock) { appContext } ?: return
        if (synchronized(lock) { serviceBinder?.isBinderAlive == true }) return
        val intent = Intent(ANDROID_AUTO_SERVICE_ACTION).apply {
            setPackage(ANDROID_AUTO_SERVICE_PACKAGE)
        }
        val requested =
            runCatching { ctx.bindService(intent, connection, Context.BIND_AUTO_CREATE) }
                .getOrDefault(false)
        if (!requested) {
            Log.w(TAG, "bindService refused for navigation callback; retrying")
            scheduleRetry()
        }
    }

    private fun scheduleRetry() {
        synchronized(lock) {
            if (retryScheduled) return
            retryScheduled = true
        }
        retryHandler.postDelayed({
            synchronized(lock) { retryScheduled = false }
            if (synchronized(lock) { serviceBinder?.isBinderAlive != true }) {
                bindProjectionService()
            }
        }, BIND_RETRY_INTERVAL_MS)
    }

    private fun registerCallback(binder: IBinder?) {
        if (binder == null) return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken("com.ts.androidauto.sdk.aidl.LinkCommand")
            data.writeStrongBinder(callback)
            val ok = binder.transact(TRANSACTION_ADD_LINK_CALLBACK, data, reply, 0)
            Log.w(TAG, "Registered navigation LinkCallback ok=$ok")
            AndroidAutoLinkTrace.binding(if (ok) "registered" else "register_refused")
            if (ok) readMusicStatus(binder)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to register navigation LinkCallback", t)
            AndroidAutoLinkTrace.binding("register_failed")
            scheduleRetry()
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    /** The callback only reports changes, so ask once: music may already be playing. */
    private fun readMusicStatus(binder: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken("com.ts.androidauto.sdk.aidl.LinkCommand")
            if (binder.transact(TRANSACTION_GET_MUSIC_STATUS, data, reply, 0)) {
                reply.readException()
                AndroidAutoMediaInfo.shared.onStatus(reply.readInt(), SystemClock.elapsedRealtime())
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read the music status", t)
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    /** `IfMediaMetadata` up to the cover; the fields after it are not used. */
    private fun readMediaMetadata(parcel: Parcel) {
        val title = parcel.readString()
        val album = parcel.readString()
        val artist = parcel.readString()
        val durationSeconds = parcel.readInt()
        val artLength = parcel.readInt()
        val art = if (artLength in 1..MAX_ARTWORK_BYTES) {
            runCatching { ByteArray(artLength).also { parcel.readByteArray(it) } }.getOrNull()
        } else null
        AndroidAutoLinkTrace.value("aa_media", "received",
            "title=${!title.isNullOrBlank()} artist=${!artist.isNullOrBlank()} " +
                "duration=${durationSeconds > 0} art=${artLength > 0}")
        AndroidAutoMediaInfo.shared.onMetadata(title, artist, album, durationSeconds,
            art?.let(::decodeArtwork), SystemClock.elapsedRealtime())
    }

    /** Runs on a binder thread. The cluster shows the cover at 96 px. */
    private fun decodeArtwork(bytes: ByteArray): Bitmap? = runCatching {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val size = minOf(options.outWidth, options.outHeight)
        if (size <= 0) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = Integer.highestOneBit((size / 96).coerceAtLeast(1))
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }.getOrNull()

    private fun clearNavigation(reason: String) {
        Log.w(TAG, "Clearing navigation: $reason")
        retryHandler.removeCallbacks(staleGuidanceRunnable)
        accumulator.reset()
        lastLaneSignature = null
        lastRoundaboutSignature = null
        AndroidAutoClusterController.onNavigationUpdate(accumulator.current())
    }

    /**
     * Reads an `IfNavigationData` body in the field order of its `(Parcel)`
     * constructor. The image length is its own int and the byte array is only
     * on the wire when that length is positive — mis-reading that branch
     * desyncs the two ints after it.
     */
    private fun readNextTurn(parcel: Parcel) {
        val road = parcel.readString()
        val turnSide = parcel.readInt()
        val event = parcel.readInt()
        val imageLength = parcel.readInt()
        if (imageLength > 0) {
            parcel.readByteArray(ByteArray(imageLength))
        }
        val turnAngle = parcel.readInt()
        val turnNumber = parcel.readInt()
        Log.w(
            TAG,
            "onNotifyNextTurn road=$road event=$event side=$turnSide " +
                "angle=$turnAngle number=$turnNumber image=$imageLength"
        )
        logRoundaboutOnChange(TRANSACTION_ON_NOTIFY_NEXT_TURN, road, event, turnNumber, turnAngle)
        publish(accumulator.onNextTurn(road, event, turnSide, turnAngle, turnNumber))
    }

    /**
     * `IfNavigationStateData`: a destination string list then a step list. Each
     * list is preceded by its own explicit count int, and the list itself then
     * re-reads its length — the same double-count shape the byte array uses.
     *
     * Step 0's road and turn are read first, then its cue and lane lists via
     * [AndroidAutoNavigationTelemetry.readStepTail]. A failed tail read only
     * drops the lanes; the road and turn still publish.
     */
    private fun readNavigationState(parcel: Parcel) {
        val destCount = parcel.readInt()
        if (destCount > 0) {
            val n = parcel.readInt()
            for (i in 0 until maxOf(n, 0)) {
                parcel.readString()
            }
        }
        val stepCount = parcel.readInt()
        var road: String? = null
        var event = 0
        var turnAngle = 0
        var turnNumber = 0
        var hasRoute = false
        var listSize = 0
        if (stepCount > 0) {
            listSize = parcel.readInt()
            if (listSize > 0 && parcel.readInt() != 0) {
                road = parcel.readString()
                event = parcel.readInt()
                turnAngle = parcel.readInt()
                turnNumber = parcel.readInt()
                hasRoute = true
            }
        }
        Log.w(
            TAG,
            "onNavigationState steps=$stepCount road=$road event=$event " +
                "angle=$turnAngle number=$turnNumber"
        )
        var lanes = emptyList<List<AndroidAutoNavigationTelemetry.LaneDirection>>()
        if (hasRoute) {
            val reader = object : AndroidAutoNavigationTelemetry.ParcelReader {
                override fun readInt(): Int = parcel.readInt()
                override fun readString(): String? = parcel.readString()
            }
            val summary =
                runCatching { AndroidAutoNavigationTelemetry.readStepTail(reader, listSize) }
                    .fold(
                        onSuccess = { tail ->
                            lanes = tail.lanes
                            // The cue text too (owner, 2026-10-25): AA never sends a 2nd step on this car
                            // (189/189 steps=1), so a "then turn ..." hint could only ride in the cue.
                            "lanes=${tail.lanes.size} [${AndroidAutoNavigationTelemetry.describeLanes(tail.lanes)}] " +
                                "cues=${tail.cues.size} steps=$listSize next=${tail.nextRoad}/${tail.nextEvent} " +
                                "cue=${tail.cues.joinToString(" | ").take(160)}"
                        },
                        onFailure = { "parse_failed ${it.javaClass.simpleName}: ${it.message}" }
                    )
            logLanesOnChange(road, event, summary)
        }
        if (hasRoute) {
            logRoundaboutOnChange(TRANSACTION_ON_NAVIGATION_STATE, road, event, turnNumber, turnAngle)
        }
        publish(accumulator.onRouteStep(road, event, hasRoute, lanes, turnAngle, turnNumber))
    }

    /**
     * One persisted line per roundabout step (raw `turnNumber` / `turnAngle`
     * as the car sent them, before [AndroidAutoNavigationTelemetry.roundaboutExit]
     * filters them), so the owner can check on a drive that the number really
     * is the exit AA announces. Never measured on this car yet.
     */
    private fun logRoundaboutOnChange(code: Int, road: String?, event: Int, turnNumber: Int, turnAngle: Int) {
        if (!AndroidAutoNavigationTelemetry.isRoundabout(event)) return
        val signature = "$code|$road|$event|$turnNumber|$turnAngle"
        if (signature == lastRoundaboutSignature) return
        lastRoundaboutSignature = signature
        Log.w(TAG, "AA_ROUNDABOUT code=$code road=$road event=$event turnNumber=$turnNumber turnAngle=$turnAngle")
        ClusterPersistentEventLogger.log(
            "aa_nav_roundabout",
            mapOf(
                "code" to code,
                "road" to road,
                "maneuver" to event,
                "turn_number" to turnNumber,
                "turn_angle" to turnAngle
            )
        )
    }

    /**
     * One persisted line per manoeuvre/lane change. Lanes print as
     * `|`-separated lanes of `,`-separated shapes, `*` = highlighted; the
     * diagnostics file rewrites `|` as `/`.
     */
    private fun logLanesOnChange(road: String?, event: Int, summary: String) {
        val signature = "$road|$event|$summary"
        if (signature == lastLaneSignature) return
        lastLaneSignature = signature
        Log.w(TAG, "AA_LANES road=$road event=$event $summary")
        ClusterPersistentEventLogger.log(
            "aa_nav_lanes",
            mapOf("road" to road, "maneuver" to event, "summary" to summary)
        )
    }

    /**
     * `IfNavigationPositionData`: display string, metres, units, time, current
     * road, then a list of `IfNavigationDestDistanceData`. The first entry of
     * that list is the trip total the AA screen shows as "4,8 km · 10:35".
     */
    private fun readNavigationPosition(parcel: Parcel) {
        val displayValue = parcel.readString()
        val meters = parcel.readInt()
        val displayUnits = parcel.readInt()
        val timeSeconds = parcel.readLong()
        val currentRoad = parcel.readString()

        var remainingMeters: Int? = null
        var remainingSeconds: Int? = null
        var estimatedTime: String? = null
        val destCount = parcel.readInt()
        if (destCount > 0) {
            val n = parcel.readInt()
            if (n > 0 && parcel.readInt() != 0) {
                // IfNavigationDestDistanceData: value, metres, units, eta, seconds.
                parcel.readString()
                remainingMeters = parcel.readInt()
                parcel.readInt()
                estimatedTime = parcel.readString()
                remainingSeconds = parcel.readLong().toInt()
            }
        }
        Log.w(
            TAG,
            "onNavigationCurrentPosition display=$displayValue m=$meters " +
                "units=$displayUnits s=$timeSeconds road=$currentRoad " +
                "remainingM=$remainingMeters remainingS=$remainingSeconds eta=$estimatedTime"
        )
        publish(
            accumulator.onPosition(
                meters,
                displayValue,
                displayUnits,
                remainingMeters,
                remainingSeconds,
                estimatedTime
            )
        )
    }

    private fun publish(update: AndroidAutoNavigationTelemetry.Directions) {
        AndroidAutoClusterController.onNavigationUpdate(update, SystemClock.elapsedRealtime())
        // Every nav transaction lands here, so each one pushes the deadline out.
        retryHandler.removeCallbacks(staleGuidanceRunnable)
        if (update.active) {
            retryHandler.postDelayed(staleGuidanceRunnable, STALE_GUIDANCE_MS)
        }
    }

    /**
     * onStatusChanged(IfDeviceMirrorDevice, status, error): the device parcelable carries USB and
     * Bluetooth parcelables, so only its first two ints (mCurrentMode, mStatus) are read; status
     * and error are the parcel's last two ints (written right after the device).
     */
    private fun readStatusChanged(data: Parcel) {
        val start = data.dataPosition()
        var deviceMode: Int? = null
        var deviceStatus: Int? = null
        if (data.readInt() != 0) {
            deviceMode = data.readInt()
            deviceStatus = data.readInt()
        }
        val end = data.dataSize() - 8
        if (end < start) return
        data.setDataPosition(end)
        val status = data.readInt()
        val error = data.readInt()
        Log.w(
            TAG,
            "onStatusChanged status=${AndroidAutoLinkTrace.statusName(status)} " +
                "error=${AndroidAutoLinkTrace.errorName(error)} mode=$deviceMode device=$deviceStatus"
        )
        AndroidAutoLinkTrace.linkStatus(status, error, deviceMode, deviceStatus)
        if (AndroidAutoLinkTrace.statusName(status) in MEDIA_GONE_STATUS) AndroidAutoMediaInfo.shared.clear()
    }

    private class LinkCallbackBinder : Binder() {
        private val localInterface =
            object : IInterface {
                override fun asBinder(): IBinder = this@LinkCallbackBinder
            }

        init {
            attachInterface(localInterface, LINK_CALLBACK_DESCRIPTOR)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            return when (code) {
                INTERFACE_TRANSACTION -> {
                    reply?.writeString(LINK_CALLBACK_DESCRIPTOR)
                    true
                }
                TRANSACTION_ON_NOTIFY_NEXT_TURN -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    if (data.readInt() != 0) {
                        readNextTurn(data)
                    } else {
                        Log.w(TAG, "onNotifyNextTurn with null navigation data")
                    }
                    true
                }
                TRANSACTION_ON_NOTIFY_NEXT_TURN_DISTANCE -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    val distanceMeters = data.readInt()
                    val timeSeconds = data.readInt()
                    val displayDistanceE3 = data.readInt()
                    val displayDistanceUnit = data.readInt()
                    Log.w(
                        TAG,
                        "onNotifyNextTurnDistance m=$distanceMeters s=$timeSeconds " +
                            "e3=$displayDistanceE3 unit=$displayDistanceUnit"
                    )
                    publish(
                        accumulator.onNextTurnDistance(
                            distanceMeters,
                            displayDistanceE3,
                            displayDistanceUnit
                        )
                    )
                    true
                }
                TRANSACTION_ON_NOTIFY_NAVIGATION_STATE -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    val state = data.readInt()
                    Log.w(TAG, "onNotifyNavigationState state=$state (1=active 2=inactive 3=rerouting 0=device lost)")
                    publish(accumulator.onNavigationState(state))
                    true
                }
                TRANSACTION_ON_NAVIGATION_STATE -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    if (data.readInt() != 0) {
                        readNavigationState(data)
                    } else {
                        publish(accumulator.onRouteStep(null, 0, hasRoute = false))
                    }
                    true
                }
                TRANSACTION_ON_NAVIGATION_CURRENT_POSITION -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    if (data.readInt() != 0) {
                        readNavigationPosition(data)
                    }
                    true
                }
                TRANSACTION_ON_NAVIGATION_FOCUS_CHANGED -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    val focused = data.readInt() != 0
                    Log.w(TAG, "onNavigationFocusChanged focused=$focused")
                    AndroidAutoLinkTrace.value("aa_nav_focus", "focused", focused)
                    true
                }
                TRANSACTION_ON_MUSIC_STATUS_CHANGED -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    val status = data.readInt()
                    AndroidAutoLinkTrace.value("aa_media_status", "status", status)
                    AndroidAutoMediaInfo.shared.onStatus(status, SystemClock.elapsedRealtime())
                    true
                }
                TRANSACTION_ON_MEDIA_METADATA_CHANGE -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    if (data.readInt() != 0) readMediaMetadata(data) else AndroidAutoMediaInfo.shared.clear()
                    true
                }
                TRANSACTION_ON_MEDIA_PROGRESS_CHANGE -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    AndroidAutoMediaInfo.shared.onProgress(data.readInt(), SystemClock.elapsedRealtime())
                    true
                }
                TRANSACTION_ON_STATUS_CHANGED -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    readStatusChanged(data)
                    true
                }
                TRANSACTION_ON_REQUEST_VIDEO_FOCUS -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    val value = data.readInt()
                    Log.w(TAG, "onRequestVideoFocus value=$value")
                    AndroidAutoLinkTrace.value("aa_video_focus_request", "value", value)
                    true
                }
                TRANSACTION_ON_VIDEO_FOCUS_STATUS_CHANGED -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    val value = data.readInt()
                    Log.w(TAG, "onVideoFocusStatusChanged value=$value")
                    AndroidAutoLinkTrace.value("aa_video_focus", "value", value)
                    true
                }
                TRANSACTION_NOTIFY_WIFI_CONNECT_ERROR -> {
                    data.enforceInterface(LINK_CALLBACK_DESCRIPTOR)
                    val code = data.readInt()
                    val message = data.readString()?.take(120)
                    Log.w(TAG, "notifyWifiConnectErrorMessage code=$code message=$message")
                    AndroidAutoLinkTrace.value("aa_wifi_error", "code", "$code $message")
                    true
                }
                else -> {
                    Log.w(TAG, "Nav monitor ignoring LinkCallback code=$code")
                    super.onTransact(code, data, reply, flags)
                }
            }
        }
    }
}
