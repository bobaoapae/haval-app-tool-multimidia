package br.com.redesurftank.havalshisuku.projectors

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.Base64
import android.view.Display
import android.view.View
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isVisible
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.R
import br.com.redesurftank.havalshisuku.utils.VirtualClusterPreferences
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.experimental.CarPlayCleanMapCoordinator
import br.com.redesurftank.havalshisuku.experimental.CarPlayClusterHostPolicy
import br.com.redesurftank.havalshisuku.experimental.CarPlaySecondaryClusterHost
import br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
import br.com.redesurftank.havalshisuku.managers.ClusterBackgroundSync
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.managers.VehiclePropertyReader
import br.com.redesurftank.havalshisuku.listeners.IDataChanged
import br.com.redesurftank.havalshisuku.models.BottomBarState
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.models.ClusterKey
import br.com.redesurftank.havalshisuku.models.MainUiManager
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.models.ServiceManagerEventType
import br.com.redesurftank.havalshisuku.models.SteeringWheelAcControlType
import br.com.redesurftank.havalshisuku.models.screens.GraphicsScreen
import br.com.redesurftank.havalshisuku.models.screens.MainMenu
import br.com.redesurftank.havalshisuku.models.screens.RegenScreen
import br.com.redesurftank.havalshisuku.models.screens.Screen
import br.com.redesurftank.havalshisuku.services.AndroidAutoMediaInfo
import br.com.redesurftank.havalshisuku.services.CarPhoneCallMonitor
import br.com.redesurftank.havalshisuku.services.PhoneCallSnapshot
import br.com.redesurftank.havalshisuku.bridge.IBridgeContext
import br.com.redesurftank.havalshisuku.bridge.ThemeTelemetryKeys
import java.io.File
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.collections.get
import kotlinx.coroutines.*
import org.json.JSONObject

class InstrumentProjector2(private val outerContext: Context, display: Display) :
        BaseProjector(outerContext, display), IBridgeContext {

    private val TAG = "InstrumentProjector2"
    private val CURRENT_BRIDGE_VERSION = 1
    private val DEBUG_EXTERNAL_APP_HTML = "/data/local/tmp/app.html"
    private val FORCE_MAP_DISPLAY_AS_DEFAULT_FOR_TESTS = false
    private val MAP_DISPLAY_TEST_VALUE = "Mapa"
    private val PROJECTION_NATIVE_PANEL_RESTORE_HOLD_MS = 1200L
    private val PROJECTION_PROJECTOR_WARMUP_BYPASS_MS = 1600L
    private val PROJECTION_D3_FALSE_NEGATIVE_HOLD_MS = 12_000L
    private val PERF_HEARTBEAT_INTERVAL_MS = 60_000L
    /** How long a warning must have been standing before BACK is allowed to dismiss it, so
     *  a BACK press already in flight cannot swallow a warning the driver never saw. Matches
     *  the car's own cooldown; see ClusterWarningPolicy.DISMISS_LOCKOUT_MS. */
    private val WARNING_DISMISS_LOCKOUT_MS = ClusterWarningPolicy.DISMISS_LOCKOUT_MS
    /** Grace period before the layout follows a warning that cleared by itself, so it does
     *  not snap back while the car's own popup is still finishing its own close. */
    private val WARNING_CLEAR_HOLDOFF_MS = 2000L

    /** Cap on the traced alarm-list payload, so one line stays readable. */
    private val ALARM_LIST_TRACE_MAX_CHARS = 400
    /** Mask crossfade when an app/map hole opens or closes; in step with the theme's own fades. */
    private val MASK_FADE_MS = 300L
    private val MAX_PENDING_JS_COMMANDS = 250
    private val vehiclePropertyReader = VehiclePropertyReader()
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val clockRunnable =
            object : Runnable {
                override fun run() {
                    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                    evaluateJsIfReady(webView, "control('clockTime', '$time')")
                    handler.postDelayed(this, 30000) // Update every 30s
                }
            }
    private val vectorMedia = mutableMapOf<String, String>()
    private val mediaRunnable =
            object : Runnable {
                override fun run() {
                    when {
                        isSportThemeActive() -> publishNowPlayingState()
                        wantsVectorMedia() -> publishVectorMedia()
                        else -> return
                    }
                    handler.postDelayed(this, 1000L)
                }
            }
    override val preferences: SharedPreferences =
            App.getDeviceProtectedContext()
                    .getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
    override var webView: WebView? = null
    private val webViewsLoaded = mutableMapOf<WebView, Boolean>()
    private val pendingJsQueues = mutableMapOf<WebView, MutableList<String>>()
    private lateinit var root: FrameLayout
    private var carPlayCleanMapSlot: FrameLayout? = null
    private var carPlayCleanMapSlotLease: AutoCloseable? = null
    private var dataChangedListener: IDataChanged? = null
    private var tsrJob: Job? = null
    private var tpmsJob: Job? = null
    private var artworkEncodingJob: Job? = null
    private var lastTsrPayload: String? = null
    @Volatile private var lastTpmsPressures: String? = null
    @Volatile private var lastTpmsTemperatures: String? = null
    private var nowPlayingResyncPending = true
    private var lastNowPlayingTitle: String? = null
    private var lastNowPlayingArtwork: Bitmap? = null
    private var lastNowPlayingDurationMs = Long.MIN_VALUE
    private var lastNowPlayingElapsedMs = Long.MIN_VALUE
    private var lastNowPlayingState: Boolean? = null

    // Dedup cache: skip a JS push when the same key:value pair was the most
    // recently pushed one. Car CAN bus often re-emits identical values back
    // to back; pushing them all the way through to the WebView causes wasted
    // DOM mutations + Chrome compositor renders. Cleared on full bootstrap
    // syncs where we intentionally re-establish the whole JS state.
    private val lastSentValues = java.util.concurrent.ConcurrentHashMap<String, String>()
    override val subscribedKeys: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    // Cached EV power values for kW calculation
    private var batteryVoltage = 0f
    private var batteryCurrent = 0f
    private val sportTelemetryBatchLock = Any()
    private val pendingSportTelemetry = linkedMapOf<String, String>()
    private var sportTelemetryBatchScheduled = false
    private val sportTelemetryBatchRunnable = Runnable { flushSportTelemetryBatch() }
    private var isAnyAppOnDisplay3 = false
    private var isAnyAppOnDisplay1 = false
    // Seeded from the host-side cache rather than assumed to be 0. ServiceManager tracks
    // the card the car last reported and outlives this projector, so a restart or a
    // projector re-creation while the cluster sits on card 1/3 starts from the real card
    // instead of believing card 0 until the next msgId=133 happens to arrive.
    private var currentCard = ServiceManager.getInstance().clusterCardView
    override var isWarningActive = false
    private var testDefaultDisplayOverrideActive = FORCE_MAP_DISPLAY_AS_DEFAULT_FOR_TESTS
    /**
     * Cards the driver has acknowledged, by [ClusterWarningPolicy.cardIdFor].
     *
     * Held against the card rather than the key's value: the car rewrites warning values
     * while a condition stands, and keying on the value made every repaint look like a fresh
     * fault. An entry is dropped only once every key behind that card reads inactive, so a
     * condition that genuinely goes away and comes back warns again.
     */
    private val dismissedCards: MutableSet<String> =
            java.util.Collections.newSetFromMap(
                    java.util.concurrent.ConcurrentHashMap<String, Boolean>())
    /**
     * What every key behind each acknowledged card read when it was dismissed. Saved with the boot
     * identity so a mid-drive restart can tell the same standing condition from a new one; see
     * ClusterWarningPolicy.dismissalsToRestore.
     */
    private val dismissedCardSnapshots =
            java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()
    /** Elapsed-realtime ms each gate lamp was last seen lit; see ClusterWarningPolicy.LAMP_OFF_LATCH_MS. */
    private val lampLastLitAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /**
     * Re-judges the badge once a lamp's latch has run out. A lamp that stays dark sends no more
     * telemetry, so without this a gated vector would keep the label up until some other key moved.
     */
    private val lampLatchExpired = Runnable {
        for (cardId in dismissedCards.toList()) {
            if (!isCardConditionStanding(cardId)) {
                dismissedCards.remove(cardId)
                dismissedCardSnapshots.remove(cardId)
            }
        }
        persistDismissals()
        recomputeWarningState("LAMP_LATCH_EXPIRED")
    }
    /** Last car.basic.driving_ready_state seen as off/on; null until the first reading. */
    @Volatile private var lastReadyStateOff: Boolean? = null
    /** Saved acknowledgements read back once; null until loaded. */
    private var savedDismissals: List<ClusterWarningPolicy.SavedDismissal>? = null
    private var savedDismissalsSameBoot = false
    private var dismissalsRestored = false
    override var isWarningDismissed = false
    private var lastWarningActiveTime = 0L
    /** When a shown warning last went away, 0 = never. For [backClosedWarning]. */
    private var lastWarningHiddenAtMs = 0L
    /** The BACK press being handled closed a warning: it is not the theme's too. */
    private var backClosedWarning = false
    /** Last value seen per monitored warning key, so a re-emission of an unchanged value
     *  can be told apart from a genuinely new warning. */
    private val lastWarningValues = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** When each currently-active warning started. BACK dismisses the newest one and the
     *  lockout is measured against that warning, not against whichever fired first. */
    private val warningOnsetTimes = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /**
     * When each card last became the top unacknowledged warning.
     *
     * Door + seatbelt look like one OEM popup, but they are two cards here. Seatbelt often
     * arms first; door rises on top; closing the door leaves seatbelt alone. Lockout must
     * restart when seatbelt becomes top again — otherwise BACK uses the old seatbelt CAN
     * onset and clears a card that has only just reappeared.
     */
    private val warningCardTopSince = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private var lastTopWarningCardId: String? = null
    /** Cards that reached the top because BACK closed the card above them (no lockout restart). */
    private val topRevealedByDismiss: MutableSet<String> =
            java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Pending hold-off before the layout follows a warning that cleared on its own. */
    private var warningClearRunnable: Runnable? = null
    private var projectionOverlayBypassActive: Boolean? = null
    private var hvacNativePanelActive = false
    private var avmNativePreviewActive = false
    private var nativePanelBypassHoldUntilMs = 0L
    private var projectorWarmupBypassUntilMs = 0L
    private var projectionBypassRestoreScheduledUntilMs = 0L
    private var nativeCardPassThroughActive: Boolean? = null

    private fun isWarningValueActive(value: String?): Boolean {
        return ClusterWarningPolicy.isWarningValueActive(value)
    }

    private var hasAutoLaunched = false
    private val lastAppliedConfigs =
            mutableMapOf<String, br.com.redesurftank.havalshisuku.models.DisplayAppConfig>()

    // Volatile: the bridge's getTurnByTurnHost reads it from the JavaScript thread.
    @Volatile
    private var activeThemeMetadata: br.com.redesurftank.havalshisuku.models.ThemeMetadata? = null
    // The host's own turn-by-turn card (docs/architecture/tbt-host-card.md).
    private val tbtHostCard by lazy {
        TbtHostCard(outerContext, preferences) { event, details -> logClusterPerfEvent(event, details) }
    }
    private val tbtSampleHandler: () -> Boolean = { tbtHostCard.showSample(webView) }
    private val turnCardListener: () -> Unit = { tbtHostCard.onPicture(webView) }
    // Frosted glass of the card over a projection map (it cannot come from CSS there).
    private var cardFrost: ClusterCardFrost? = null
    // A debug build's external HTML has no manifest, so it keeps its own turn-by-turn card.
    @Volatile
    private var loadedExternalDebugHtml = false
    private val embeddedDefaultTurnByTurn by lazy {
        runCatching {
            br.com.redesurftank.havalshisuku.managers.ThemeManager.getInstance(outerContext)
                    .getEmbeddedDefaultTheme()
                    .turnByTurn
        }.getOrNull()
    }
    private var nativeMaskContainer: FrameLayout? = null
    private var fuelMaskView: android.widget.ImageView? = null
    private var batteryMaskView: android.widget.ImageView? = null
    private var speedMaskView: android.widget.ImageView? = null
    private var infoMaskView: android.widget.ImageView? = null
    private var topCenterMaskView: android.widget.ImageView? = null
    private var globalMaskView: android.widget.ImageView? = null

    /**
     * Where an app currently sits on display 3, in display pixels, or null when none does.
     *
     * This Presentation is a TYPE_PRESENTATION window, so it is unconditionally above every
     * activity on the same display — an app moved to display 3 can never be brought out in
     * front of it. The native mask layer is opaque wherever d3_mask.png is, which is most of
     * the panel, so the app ended up buried under the cluster wallpaper. Punching the app's
     * own rectangle out of that layer (mask only — not the WebView) gives the same result as
     * the app being on top, while the masks keep covering the car's native gauges everywhere
     * the app is not.
     *
     * Display 1 does not need a matching hole: InstrumentProjector already hides its wallpaper
     * when an app is on D1, and when the app is on D3 the D1 wallpaper should stay for continuity.
     *
     * Recomputed by updateVirtualClusterVisibility(), which already walks these bounds for
     * appInDash, so knowing this costs no extra Shizuku round trip.
     */
    private var display3AppRect: android.graphics.Rect? = null

    /**
     * Cached wallpaper × d3_mask composite with no app hole. App-rect changes copy this and
     * CLEAR the hole instead of reloading assets and re-running DST_IN every time.
     */
    private var cachedGlobalMaskBase: android.graphics.Bitmap? = null
    private var cachedGlobalMaskKey: String? = null
    /** Last bitmap handed to [globalMaskView]; recycled when replaced. */
    private var displayedGlobalMaskBitmap: android.graphics.Bitmap? = null

    /**
     * Crossfade layer over [globalMaskView]. When the app/map hole opens, the hole moves or it
     * closes, the mask used to swap in one frame while the theme faded its own panels over
     * 0.25-1 s, so the cluster stepped through visibly mismatched states. The curtain holds
     * one side of the swap and fades for [MASK_FADE_MS]: the wallpaper dissolves into the app
     * or map, and back.
     */
    private var maskCurtainView: android.widget.ImageView? = null
    /** Bitmap the curtain is drawing; never recycled while it is shown. */
    private var maskCurtainBitmap: android.graphics.Bitmap? = null
    /** Closing fade: the curtain holds the new mask, which replaces the displayed one at the end. */
    private var maskCurtainPendingSwap = false
    /** Hole cut into [displayedGlobalMaskBitmap]; a change in it is what triggers a fade. */
    private var displayedMaskHole: android.graphics.Rect? = null

    /**
     * When D1 paints (or IMAGE_URL lands in [ClusterBackgroundSync]), re-run the mask pass so
     * insets appear together with the wallpaper instead of framing an empty D1.
     */
    /** Elapsed-realtime deadline of the post-screen-on mask hold; 0 = none. UI thread. */
    private var screenOnMaskHoldUntilMs = 0L

    private val backgroundSyncListener = ClusterBackgroundSync.Listener {
        ensureUi {
            invalidateGlobalMaskCache()
            // Rebuild off the main thread now; the mask on screen stays until the new one lands.
            prewarmGlobalMask("D1_BACKGROUND")
            updateNativeMaskViews()
        }
    }

    private val maskVisibilityOverrides = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private var themeBridge: br.com.redesurftank.havalshisuku.bridge.ThemeBridgeImpl? = null
    private var bridgePrefsListener: br.com.redesurftank.havalshisuku.bridge.PreferencePushListener? = null

    private var lastHeartbeatTime = System.currentTimeMillis()
    private var lastCarPlayInDash: Boolean? = null
    private var lastProjectionMirrorInDash: Boolean? = null
    /** Dedupes control('appInDash'|...) pushes so theme render does not re-enter bounds sync. */
    private var lastAppInDashJsKey: String? = null
    private var lastProjectionPreparingD3: Boolean? = null
    private var lastAaClusterInDash: Boolean? = null
    private var lastCarPlayClusterInDash: Boolean? = null
    private var lastProjectionCardOverlayAllowed: Boolean? = null
    private var lastHealthyCarPlayD3AtMs = 0L
    private var lastCarPlayD3HoldLogAtMs = 0L
    private var lastProjectionVisibilityLog = ""
    private var lastProjectionDomDiagnosticAt = 0L
    private var lastPerfHeartbeatLogAtMs = 0L
    private var lastMenuNavigationPerfLogAtMs = 0L
    private var currentClusterScreenName = "unknown"
    private var currentGraphName = "unknown"

    private data class ProjectionSnapshot(
            val carPlayInDash: Boolean,
            val projectionMirrorInDash: Boolean,
            val projectionPreparingD3: Boolean,
            val usedFastPath: Boolean,
            val aaClusterInDash: Boolean = false
    ) {
        val active: Boolean
            get() = carPlayInDash || projectionMirrorInDash || projectionPreparingD3 || aaClusterInDash
    }
    /**
     * Main-thread task reads are served from the last `am stack list` snapshot (see
     * DisplayAppLauncher.snapshotForNonBlockingRead); when the background refresh finds the task
     * list changed, recompute visibility and the mask hole now instead of at the next 5 s watchdog.
     */
    private val taskSnapshotListener = Runnable {
        if (!::root.isInitialized) return@Runnable
        updateVirtualClusterVisibility(reason = "TASK_SNAPSHOT_CHANGED", forceNativeMaskRefresh = true)
    }

    private val watchdogRunnable =
            object : Runnable {
                override fun run() {
                    val now = System.currentTimeMillis()
                    // If no heartbeat for 15 seconds, and the projector should be visible, reload
                    if (now - lastHeartbeatTime > 15000 &&
                                    shouldShowProjector() &&
                                    ::root.isInitialized &&
                                    root.isVisible
                    ) {
                        Log.e(
                                TAG,
                                "WebView watchdog triggered: No heartbeat for ${now - lastHeartbeatTime}ms. Reloading..."
                        )
                        ClusterPersistentEventLogger.log(
                                "webview_watchdog_reload",
                                mapOf(
                                        "missedHeartbeatMs" to (now - lastHeartbeatTime),
                                        "card" to currentCard,
                                        "screen" to currentClusterScreenName,
                                        "rootVisible" to (::root.isInitialized && root.isVisible)
                                )
                        )
                        ensureUi {
                            webView?.let { wv ->
                                markWebViewLoading(wv, "WATCHDOG_RELOAD")
                                wv.reload()
                            }
                        }
                        lastHeartbeatTime =
                                System.currentTimeMillis() // Reset to avoid immediate re-trigger
                    }
                    refreshProjectionStateFromDisplay("WATCHDOG")
                    handler.postDelayed(this, 5000) // Check every 5s
                }
            }

    val monitoredWarningKeys =
            setOf(
                    CarConstants.CAR_BASIC_COOLANT_TEMP_WARNING.value,
                    CarConstants.CAR_BASIC_ENGINE_OIL_LOW_PRESSURE_WARNING.value,
                    CarConstants.CAR_BASIC_FATIGUE_WARNING.value,
                    CarConstants.CAR_BASIC_MAINTENANCE_WARNING.value,
                    CarConstants.CAR_BASIC_OIL_LOW_WARNING.value,
                    CarConstants.CAR_BASIC_SEAT_BELT_WARNING.value,
                    CarConstants.CAR_BASIC_TIREPRESS_WARNING.value,
                    CarConstants.CAR_BASIC_TIRETEMP_WARNING.value,
                    CarConstants.CAR_BASIC_TPMS_WARNING.value,
                    CarConstants.CAR_IPK_INFO_BSD_LCA_WARNING_REQLEFT.value,
                    CarConstants.CAR_IPK_INFO_BSD_LCA_WARNING_REQRIGHT.value,
                    CarConstants.CAR_IPK_INFO_DOW_WARNING_REQLEFT.value,
                    CarConstants.CAR_IPK_INFO_DOW_WARNING_REQRIGHT.value,
                    CarConstants.CAR_IPK_INFO_FCTA_WARNING.value,
                    CarConstants.CAR_IPK_INFO_FCW_WARNING.value,
                    CarConstants.CAR_IPK_INFO_WARNING_TTS_NOTIFY.value,
                    CarConstants.CAR_IPK_LIGHT_DOOR_WARNING.value,
                    CarConstants.CAR_IPK_LIGHT_ENGINE_OIL_LOW_PRESSURE_WARNING.value,
                    CarConstants.CAR_IPK_LIGHT_SEAT_BELT_WARNING_INDICATOR.value,
                    CarConstants.CAR_IPK_LIGHT_TPMS_WARNING.value,
                    CarConstants.CAR_IPK_LIGHT_FUEL_LOW.value
            )

    private val prefsListener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION.key ||
                                key in TbtHostCardSettings.LAYOUT_KEYS
                ) {
                    ensureUi { tbtHostCard.onPreferenceChanged(webView, key) }
                }
                if (key in
                                listOf(
                                        SharedPreferencesKeys
                                                .ENABLE_INSTRUMENT_CUSTOM_MEDIA_INTEGRATION
                                                .key,
                                        SharedPreferencesKeys.ENABLE_INSTRUMENT_PROJECTOR.key,
                                        SharedPreferencesKeys.ENABLE_VIRTUAL_CLUSTER.key,
                                        SharedPreferencesKeys.VIRTUAL_CLUSTER_DISPLAY_ID.key,
                                        SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key,
                                        SharedPreferencesKeys.THEME_RELOAD_NONCE.key,
                                        // Who draws the turn-by-turn card is decided at page load.
                                        SharedPreferencesKeys.CLUSTER_TBT_HOST_REPLACES_THEME_CARD.key,
                                        SharedPreferencesKeys.VIRTUAL_CLUSTER_THEME.key,
                                        SharedPreferencesKeys.CLUSTER_FUEL_DISPLAY_UNIT.key,
                                        SharedPreferencesKeys.FUEL_TANK_CAPACITY_OVERRIDE.key,
                                        SharedPreferencesKeys.FUEL_TANK_VARIANT.key,
                                        // Background keys: the theme needs to know
                                        // whether anything opaque is painted behind
                                        // it, so re-push clusterBackground via the
                                        // PREFS_CHANGED visibility pass below.
                                        SharedPreferencesKeys.ENABLE_CUSTOM_BACKGROUND_D1.key,
                                        SharedPreferencesKeys.CUSTOM_BACKGROUND_TYPE_D1.key,
                                        SharedPreferencesKeys.CUSTOM_BACKGROUND_VALUE_D1.key,
                                        SharedPreferencesKeys.CLUSTER_HIDE_SPEEDOMETER_ON_MAPS.key,
                                        SharedPreferencesKeys.CLUSTER_V2_TRIP_INFO.key,
                                        SharedPreferencesKeys.TRIP_CONSISTENCY_CLUSTER_ACTIVE.key,
                                        SharedPreferencesKeys.TRIP_CONSISTENCY_CLUSTER_SCORE.key,
                                        SharedPreferencesKeys
                                                .ENABLE_INSTRUMENT_ODOMETER_AND_REVISION
                                                .key
                                )
                ) {
                    ensureUi {

                        if (!VirtualClusterPreferences.isEnabled(preferences)) {
                            // Cover the frame before ProjectorManager dismisses the Presentation,
                            // and drop any native insets even if the app-hole geometry is unchanged.
                            applyProjectorViewVisibility(
                                    false,
                                    false
                            )
                            updateNativeMaskViews()
                            lastAppInDashJsKey = null
                            evaluateJsIfReady(webView, "control('clusterEnabled', false)")
                            return@ensureUi
                        }

                        if (key == SharedPreferencesKeys.ENABLE_VIRTUAL_CLUSTER.key) {
                            // A rapid off/on may be coalesced before the manager dismisses us.
                            updateNativeMaskViews()
                        }

                        if (key == SharedPreferencesKeys.ENABLE_INSTRUMENT_ODOMETER_AND_REVISION.key
                        ) {
                            val enabled = preferences.getBoolean(key, true)
                            val nextKm =
                                    preferences.getInt(
                                            SharedPreferencesKeys.INSTRUMENT_REVISION_KM.key,
                                            0
                                    )
                            evaluateJsIfReady(webView, "control('enableOdometer', $enabled)")
                            evaluateJsIfReady(
                                    webView,
                                    "control('enableRevisionWarning', ${enabled && nextKm > 0})"
                            )
                        }
                        if (key == SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key || key == SharedPreferencesKeys.THEME_RELOAD_NONCE.key) {
                            // ACTIVE_CUSTOM_THEME is the sole source of truth for what
                            // content loads (see getActiveCustomThemeName()); it's also
                            // the only key some flows (e.g. download-then-activate) write.
                            // VIRTUAL_CLUSTER_THEME is UI-display bookkeeping only (Telas'
                            // selectedTheme) and is always written in the same transaction
                            // as ACTIVE_CUSTOM_THEME when switching via the theme picker, so
                            // reacting to it too only double-fired this reload per switch.
                            Log.w(TAG, "Theme changed, reloading WebView (key=$key)")
                            invalidateGlobalMaskCache()
                            nowPlayingResyncPending = true
                            updateSportFeaturePolling()
                            br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.dynamicThemeBounds = null
                            webView?.let { wv ->
                                markWebViewLoading(wv, "THEME_CHANGED")
                                wv.loadDataWithBaseURL(
                                        getThemeBaseUrl(),
                                        readAppContent(outerContext),
                                        "text/html",
                                        "UTF-8",
                                        null
                                )
                            }
                        }
                        if (key == SharedPreferencesKeys.FUEL_TANK_CAPACITY_OVERRIDE.key ||
                            key == SharedPreferencesKeys.FUEL_TANK_VARIANT.key) {
                            evaluateJsIfReady(webView, "control('fuelTankLiters', '${fuelTankLiters()}')")
                        }
                        if (key == SharedPreferencesKeys.CLUSTER_FUEL_DISPLAY_UNIT.key) {
                            val unit = getClusterFuelDisplayUnit()
                            Log.d(TAG, "[HavalDev] Cluster fuel display unit changed: $unit")
                            evaluateJsIfReady(webView, "control('fuelDisplayUnit', '$unit')")
                        }
                        if (key == SharedPreferencesKeys.ENABLE_CUSTOM_BACKGROUND_D1.key ||
                            key == SharedPreferencesKeys.CUSTOM_BACKGROUND_TYPE_D1.key ||
                            key == SharedPreferencesKeys.CUSTOM_BACKGROUND_VALUE_D1.key) {
                            invalidateGlobalMaskCache()
                            updateNativeMaskViews()
                        }
                        if (key == SharedPreferencesKeys.CLUSTER_HIDE_SPEEDOMETER_ON_MAPS.key) {
                            evaluateJsIfReady(
                                    webView,
                                    "control('hideSpeedometerOnMaps', ${getHideSpeedometerOnMaps()})"
                            )
                        }
                        if (key == SharedPreferencesKeys.CLUSTER_V2_TRIP_INFO.key) {
                            val enabled = getV2TripInfo()
                            evaluateJsIfReady(webView, "control('v2TripInfo', $enabled)")
                            if (shouldPollTpms()) {
                                startTpmsPolling()
                            } else {
                                stopTpmsPolling()
                            }
                        }
                        if (key == SharedPreferencesKeys.TRIP_CONSISTENCY_CLUSTER_ACTIVE.key) {
                            val active = preferences.getBoolean(key, false)
                            evaluateJsIfReady(webView, "control('tripAnalysisActive', $active)")
                        }
                        if (key == SharedPreferencesKeys.TRIP_CONSISTENCY_CLUSTER_SCORE.key) {
                            val score =
                                    preferences.getInt(
                                            SharedPreferencesKeys.TRIP_CONSISTENCY_CLUSTER_SCORE
                                                    .key,
                                            -1
                                    )
                            evaluateJsIfReady(
                                    webView,
                                    "control('tripAnalysisScore', ${if (score >= 0) score else "null"})"
                            )
                        }
                        root.isVisible =
                                shouldShowProjector() && isCarScreenReady()
                        updateVirtualClusterVisibility(reason = "PREFS_CHANGED")
                    }
                } else if (key == SharedPreferencesKeys.INSTRUMENT_REVISION_KM.key) {
                    val nextRevisionKm = preferences.getInt(key, 0)
                    val enabled =
                            preferences.getBoolean(
                                    SharedPreferencesKeys.ENABLE_INSTRUMENT_ODOMETER_AND_REVISION
                                            .key,
                                    true
                            )
                    ensureUi {
                        evaluateJsIfReady(webView, "control('nextRevisionKm', $nextRevisionKm)")
                        evaluateJsIfReady(
                                webView,
                                "control('enableRevisionWarning', ${enabled && nextRevisionKm > 0})"
                        )
                    }
                } else if (key == SharedPreferencesKeys.INSTRUMENT_REVISION_NEXT_DATE.key) {
                    val nextRevisionDate = preferences.getLong(key, 0L)
                    ensureUi {
                        evaluateJsIfReady(webView, "control('nextRevisionDate', $nextRevisionDate)")
                    }
                }
            }

    /** The car's screen is on and its start animation is over (see [CarStartHold]). */
    private fun isCarScreenReady(): Boolean {
        val on = ServiceManager.getInstance().isMainScreenOn
        return on && !isHeldByCarStart(on)
    }

    override fun onCarStartHoldEnded() {
        if (!::root.isInitialized) return
        applyProjectorViewVisibility(
                shouldShowProjector() && isCarScreenReady(),
                projectionOverlayBypassActive == true
        )
        ClusterPersistentEventLogger.log(
                "car_start_hold_end",
                mapOf("card" to currentCard, "rootVisible" to root.isVisible)
        )
    }

    private fun shouldShowProjector(): Boolean {
        return VirtualClusterPreferences.isEnabled(preferences) && preferences.getBoolean(
                SharedPreferencesKeys.ENABLE_INSTRUMENT_PROJECTOR.key,
                false
        ) &&
                preferences.getBoolean(
                        SharedPreferencesKeys.ENABLE_INSTRUMENT_CUSTOM_MEDIA_INTEGRATION.key,
                        false
                )
    }

    /**
     * Whether InstrumentProjector actually paints something opaque behind this
     * WebView. Mirrors the branches of InstrumentProjector.applyCustomBackground:
     * PRESET/FILE/IMAGE_URL/COLOR always end up covering (black at worst), while
     * THEME only covers when the active theme package declares a wallpaper — the
     * Default theme never does, so it stays transparent and the car's native dash
     * shows through.
     *
     * The theme uses this to decide whether the no-app masks may shrink with the
     * dials in reduzido, or must stay full size to keep the native dash hidden.
     */
    private fun isClusterBackgroundApplied(): Boolean {
        val enabled =
                preferences.getBoolean(
                        SharedPreferencesKeys.ENABLE_CUSTOM_BACKGROUND_D1.key,
                        true
                )
        if (!enabled) return false

        val type =
                preferences.getString(
                        SharedPreferencesKeys.CUSTOM_BACKGROUND_TYPE_D1.key,
                        "THEME"
                )
                        ?: "THEME"
        val value =
                preferences.getString(SharedPreferencesKeys.CUSTOM_BACKGROUND_VALUE_D1.key, "")
                        ?: ""

        return when (type) {
            "THEME" ->
                    br.com.redesurftank.havalshisuku.managers.ThemeManager
                            .getInstance(outerContext)
                            .getActiveThemeBackgroundFile(value.ifBlank { null }) != null
            "PRESET",
            "FILE",
            "IMAGE_URL",
            br.com.redesurftank.havalshisuku.models.SolidBackgroundSpec.TYPE -> true
            "WEB_URL" -> value.isNotEmpty()
            else -> false
        }
    }

    private fun isCarPlayInDash(): Boolean {
        val rawCarPlayOnD3 =
                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.isCarPlayOnDisplay(3)
        val now = SystemClock.elapsedRealtime()
        if (rawCarPlayOnD3) {
            lastHealthyCarPlayD3AtMs = now
            return true
        }

        return shouldHoldCarPlayD3State(now)
    }

    private fun isProjectionMirrorInDash(): Boolean {
        val rawProjectionOnD3 =
                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                        .isProjectionMirrorOnDisplay(3)
        if (rawProjectionOnD3) return true

        return shouldHoldCarPlayD3State(SystemClock.elapsedRealtime())
    }

    private fun isProjectionPreparingD3(): Boolean {
        return br.com.redesurftank.havalshisuku.managers.CarPlayDisplayOrchestrator.isPreparingD3()
    }

    private fun shouldHoldCarPlayD3State(now: Long): Boolean {
        val desiredCluster =
                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                        .isCarPlayDesiredOnCluster()
        val preparingD3 = isProjectionPreparingD3()
        val shouldHold =
                ProjectionD3StateHoldPolicy.shouldHoldCarPlayInDash(
                        lastHealthyCarPlayD3AtMs,
                        now,
                        desiredCluster,
                        preparingD3,
                        PROJECTION_D3_FALSE_NEGATIVE_HOLD_MS
                )
        if (shouldHold && now - lastCarPlayD3HoldLogAtMs > 2_000L) {
            Log.w(
                    TAG,
                    "[PROJECTION_D3_STATE_HOLD] Keeping projection overlay active on the user-selected display after transient D3 proof loss; " +
                            "lastHealthyAgoMs=${now - lastHealthyCarPlayD3AtMs} " +
                            "desiredCluster=$desiredCluster preparingD3=$preparingD3"
            )
            lastCarPlayD3HoldLogAtMs = now
        }
        return shouldHold
    }

    private fun isNativeProjectionPanelKey(key: String): Boolean {
        return key == CarConstants.CAR_HVAC_PANEL_DISPLAY_NOTIFY.value ||
                key == CarConstants.SYS_AVM_PREVIEW_STATUS.value
    }

    private fun isNativePanelValueActive(value: String?): Boolean {
        val normalized = value?.trim()?.lowercase(Locale.ROOT) ?: return false
        return normalized.isNotEmpty() &&
                normalized != "0" &&
                normalized != "false" &&
                normalized != "off" &&
                normalized != "null" &&
                normalized != "{0,0,0,0}" &&
                normalized != "{0,0,0,0,0}"
    }

    private fun isNativeProjectionPanelActive(): Boolean {
        return hvacNativePanelActive || avmNativePreviewActive
    }

    private fun updateNativeProjectionPanelStateFromSignal(key: String, value: String): Boolean {
        val active = isNativePanelValueActive(value)
        val changed =
                when (key) {
                    CarConstants.CAR_HVAC_PANEL_DISPLAY_NOTIFY.value -> {
                        if (hvacNativePanelActive == active) {
                            false
                        } else {
                            hvacNativePanelActive = active
                            true
                        }
                    }
                    CarConstants.SYS_AVM_PREVIEW_STATUS.value -> {
                        if (avmNativePreviewActive == active) {
                            false
                        } else {
                            avmNativePreviewActive = active
                            true
                        }
                    }
                    else -> false
                }

        if (changed) {
            if (!active) {
                nativePanelBypassHoldUntilMs =
                        SystemClock.uptimeMillis() + PROJECTION_NATIVE_PANEL_RESTORE_HOLD_MS
            }
            Log.w(
                    TAG,
                    "Native projection panel state changed: key=$key value=$value active=$active hvac=$hvacNativePanelActive avm=$avmNativePreviewActive"
            )
        }
        return changed
    }

    private fun refreshNativeProjectionPanelStateFromCache(): Boolean {
        val sm = ServiceManager.getInstance()
        val hvacActive =
                isNativePanelValueActive(sm.getData(CarConstants.CAR_HVAC_PANEL_DISPLAY_NOTIFY.value))
        val avmActive =
                isNativePanelValueActive(sm.getData(CarConstants.SYS_AVM_PREVIEW_STATUS.value))
        val changed = hvacNativePanelActive != hvacActive || avmNativePreviewActive != avmActive
        if (changed) {
            hvacNativePanelActive = hvacActive
            avmNativePreviewActive = avmActive
            Log.w(
                    TAG,
                    "Native projection panel state refreshed from cache: hvac=$hvacNativePanelActive avm=$avmNativePreviewActive"
            )
        }
        return changed
    }

    private fun scheduleProjectionBypassRestore(untilMs: Long) {
        val now = SystemClock.uptimeMillis()
        if (untilMs <= now || projectionBypassRestoreScheduledUntilMs >= untilMs) return

        projectionBypassRestoreScheduledUntilMs = untilMs
        handler.postDelayed(
                {
                    projectionBypassRestoreScheduledUntilMs = 0L
                    updateVirtualClusterVisibility(reason = "PROJECTION_BYPASS_RESTORE")
                },
                untilMs - now + 80L
        )
    }

    private fun isProjectionOverlayBypassActive(
            carPlayInDash: Boolean,
            androidAutoInDash: Boolean
    ): Boolean {
        if (androidAutoInDash) return false
        if (!carPlayInDash) return false

        // Camera/AVM/HVAC no longer hide the cluster Presentation. The native
        // CarPlay patch keeps the video route alive, and hiding this WebView
        // removes the user-selected display overlay while the projection is healthy
        // on display 3.
        return false
    }

    private fun applyProjectionOverlayBypass(active: Boolean) {
        if (projectionOverlayBypassActive == active) return

        projectionOverlayBypassActive = active
        val alpha = if (active) 0f else 1f
        window?.let { win ->
            val attrs = win.attributes
            attrs.alpha = alpha
            win.attributes = attrs
        }
        Log.w(
                TAG,
                "Projection overlay bypass active=$active windowAlpha=$alpha hvac=$hvacNativePanelActive avm=$avmNativePreviewActive"
        )
    }

    private fun applyProjectorViewVisibility(
            visible: Boolean,
            bypassActive: Boolean,
            projectionActive: Boolean = isCachedProjectionActive()
    ) {
        if (!::root.isInitialized) return

        val nativeCardPassThrough =
                ClusterCardFlowPolicy.shouldUseNativeCardPassThrough(
                        currentCard,
                        isWarningActive,
                        projectionActive
                )
        val hidden = !VirtualClusterPreferences.isEnabled(preferences) ||
                bypassActive || nativeCardPassThrough
        val alpha = if (hidden) 0f else 1f
        root.alpha = alpha
        root.isVisible = visible && !hidden
        // A SurfaceView ignores the root's alpha, and a hidden camera must not keep running.
        ClusterCameraHost.setProjectorVisible(visible && !hidden)
        webView?.alpha = alpha
        webView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        if (nativeCardPassThroughActive != nativeCardPassThrough) {
            nativeCardPassThroughActive = nativeCardPassThrough
            Log.w(
                    TAG,
                    "Native card pass-through active=$nativeCardPassThrough currentCard=$currentCard warningActive=$isWarningActive projectionActive=$projectionActive"
            )
        }
    }

    /** The AA map steps aside while an app is on D1 or D3 (it would draw over the app). */
    private fun syncAaClusterMapForSecondaryApps(source: String) {
        AndroidAutoClusterController.setSecondaryDisplayAppActive(
                isAnyAppOnDisplay1 || isAnyAppOnDisplay3,
                source
        )
        syncCarPlayMapForSecondaryApps(source)
    }

    /** Same rule for the CarPlay map, plus CarPlay's own screen when it is sent to the cluster. */
    private fun syncCarPlayMapForSecondaryApps(source: String) {
        br.com.redesurftank.havalshisuku.navigation.CarPlayClusterController.setSecondaryAppActive(
                isAnyAppOnDisplay1 || isAnyAppOnDisplay3 || lastCarPlayInDash == true ||
                        lastProjectionMirrorInDash == true,
                source
        )
    }

    private fun isAaClusterInDash(): Boolean {
        return AndroidAutoClusterController.isSurfaceAttached()
    }

    /** The CarPlay map is drawing on D3 (CarPlayClusterController / CarPlayCleanMapCoordinator). */
    private fun isCarPlayClusterInDash(): Boolean =
            CarPlayClusterVideoHost.live || CarPlayCleanMapCoordinator.mapLive

    /** A projection map (Android Auto or CarPlay) covers D3: same layout rules for both. */
    private fun isClusterMapInDash(): Boolean = isAaClusterInDash() || isCarPlayClusterInDash()

    private fun isCachedProjectionActive(): Boolean {
        return lastCarPlayInDash == true ||
                lastProjectionMirrorInDash == true ||
                lastProjectionPreparingD3 == true ||
                lastAaClusterInDash == true ||
                lastCarPlayClusterInDash == true ||
                isProjectionPreparingD3()
    }

    private fun resetProjectionStateCache() {
        lastCarPlayInDash = null
        lastProjectionMirrorInDash = null
        lastProjectionPreparingD3 = null
        lastAaClusterInDash = null
        lastCarPlayClusterInDash = null
        lastProjectionCardOverlayAllowed = null
    }

    private fun isProjectionActive(
            carPlayInDash: Boolean = isCarPlayInDash(),
            projectionMirrorInDash: Boolean = isProjectionMirrorInDash(),
            projectionPreparingD3: Boolean = isProjectionPreparingD3(),
            aaClusterInDash: Boolean = isClusterMapInDash()
    ): Boolean {
        return carPlayInDash || projectionMirrorInDash || projectionPreparingD3 || aaClusterInDash
    }

    private fun updateKnownScreenForCard(cardId: Int) {
        currentClusterScreenName =
                when (cardId) {
                    ClusterCardIds.MAIN_MENU_CARD -> "main_menu"
                    ClusterCardIds.AIRCON_CARD -> "aircon"
                    ClusterCardIds.NATIVE_CARD -> "hidden"
                    else -> currentClusterScreenName
                }
    }

    private fun logClusterPerfEvent(event: String, details: Map<String, Any?> = emptyMap()) {
        val commonDetails =
                mapOf(
                        "card" to currentCard,
                        "screen" to currentClusterScreenName,
                        "graph" to currentGraphName,
                        "warningActive" to isWarningActive,
                        "display1Active" to isAnyAppOnDisplay1,
                        "display3Active" to isAnyAppOnDisplay3
                ) + details
        ClusterPersistentEventLogger.log("cluster_$event", commonDetails)
        ClusterPerfEventLogger.log(
                event,
                commonDetails
        )
    }

    private fun logPerfHeartbeatIfNeeded() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPerfHeartbeatLogAtMs < PERF_HEARTBEAT_INTERVAL_MS) return
        lastPerfHeartbeatLogAtMs = now
        logClusterPerfEvent(
                "webview_heartbeat",
                mapOf(
                        "webViewLoaded" to (webView?.let { webViewsLoaded.getOrDefault(it, false) } ?: false),
                        "rootVisible" to (::root.isInitialized && root.isVisible)
                )
        )
    }

    private fun logMenuNavigationPerfEventIfNeeded(targetItem: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastMenuNavigationPerfLogAtMs < 2_000L) return
        lastMenuNavigationPerfLogAtMs = now
        logClusterPerfEvent("menu_item_navigation", mapOf("targetItem" to targetItem))
    }

    private fun pushLegacySportNavigation(kind: String, target: String, javascript: String) {
        if (!isSportThemeActive()) return
        val activeWebView = webView ?: return
        if (!webViewsLoaded.getOrDefault(activeWebView, false)) {
            ClusterPersistentEventLogger.log(
                    "legacy_sport_navigation_queued",
                    mapOf("kind" to kind, "target" to target)
            )
            evaluateJsIfReady(activeWebView, javascript)
            return
        }
        activeWebView.evaluateJavascript(javascript) { result ->
            ClusterPersistentEventLogger.log(
                    "legacy_sport_navigation_delivery",
                    mapOf(
                            "kind" to kind,
                            "target" to target,
                            "result" to (result ?: "null")
                    )
            )
        }
    }

    private fun readProjectionSnapshotForCardChange(): ProjectionSnapshot {
        val projectionPreparingD3 = isProjectionPreparingD3()
        val heldCarPlayD3 = shouldHoldCarPlayD3State(SystemClock.elapsedRealtime())
        val cachedProjectionActive =
                lastCarPlayInDash == true ||
                        lastProjectionMirrorInDash == true ||
                        lastProjectionPreparingD3 == true

        if (!isAnyAppOnDisplay3 &&
                        !projectionPreparingD3 &&
                        !heldCarPlayD3 &&
                        !cachedProjectionActive
        ) {
            return ProjectionSnapshot(
                    carPlayInDash = false,
                    projectionMirrorInDash = false,
                    projectionPreparingD3 = false,
                    usedFastPath = true,
                    aaClusterInDash = isClusterMapInDash()
            )
        }

        val carPlayInDash = isCarPlayInDash()
        val projectionMirrorInDash = isProjectionMirrorInDash()
        return ProjectionSnapshot(
                carPlayInDash = carPlayInDash,
                projectionMirrorInDash = projectionMirrorInDash,
                projectionPreparingD3 = projectionPreparingD3,
                usedFastPath = false,
                aaClusterInDash = isClusterMapInDash()
        )
    }

    private fun isProjectionStateMayBeStale(snapshot: ProjectionSnapshot): Boolean {
        return (lastCarPlayInDash == true && !snapshot.carPlayInDash) ||
                (lastProjectionMirrorInDash == true && !snapshot.projectionMirrorInDash) ||
                (lastProjectionPreparingD3 == true && !snapshot.projectionPreparingD3)
    }

    private fun shouldInspectConfigForDisplay(
            config: br.com.redesurftank.havalshisuku.models.DisplayAppConfig,
            displayId: Int
    ): Boolean {
        if (config.displayId != displayId) return false
        if (br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                        .isProjectionMirrorPackage(config.packageName)
        ) {
            return false
        }
        return config.packageName != outerContext.packageName || displayId != 1
    }

    private fun getManagedSecondaryDisplayConfigs(
            displayIds: Set<Int>,
            requireKnownActive: Boolean = true
    ): List<br.com.redesurftank.havalshisuku.models.DisplayAppConfig> {
        if (displayIds.isEmpty()) return emptyList()
        return br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.getAllConfigs()
                .filter { config ->
                    displayIds.any { displayId ->
                        shouldInspectConfigForDisplay(config, displayId) &&
                                (!requireKnownActive || isDisplayKnownActive(displayId))
                    }
                }
    }

    private fun hasManagedSecondaryDisplayWork(displayId: Int): Boolean {
        if (!isDisplayKnownActive(displayId)) return false
        return getManagedSecondaryDisplayConfigs(setOf(displayId)).isNotEmpty()
    }

    private fun hasManagedSecondaryDisplayWork(): Boolean {
        if (!isAnyAppOnDisplay1 && !isAnyAppOnDisplay3) return false
        return getManagedSecondaryDisplayConfigs(setOf(1, 3)).isNotEmpty()
    }

    private fun isDisplayKnownActive(displayId: Int): Boolean {
        return when (displayId) {
            1 -> isAnyAppOnDisplay1
            3 -> isAnyAppOnDisplay3
            else -> false
        }
    }

    /**
     * Live bounds for AA/CarPlay on display 3. Those packages are filtered out of
     * [getManagedSecondaryDisplayConfigs], so the normal hole walk never sees them.
     */
    private fun resolveProjectionDisplay3AppRect(): android.graphics.Rect? {
        val launcher = br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
        val pkg =
                launcher.resolveActiveProjectionPackageForDisplay(3)
                        ?: return null
        val task = launcher.findFirstTasksForPackages(listOf(pkg))[pkg] ?: return null
        if (task.displayId != 3) return null
        val live = task.bounds
        return if (live != null && live.size >= 4) {
            android.graphics.Rect(live[0], live[1], live[2], live[3])
        } else {
            // Full cluster panel fallback — projection activities are normally fullscreen.
            val res = launcher.getDisplayResolution(3)
            if (res.first <= 0 || res.second <= 0) null
            else android.graphics.Rect(0, 0, res.first, res.second)
        }
    }

    /**
     * Punch the native-mask hole using the bounds we are about to place on D3,
     * before the activity is moved/started — avoids a frame of the app buried under
     * the opaque mask.
     */
    fun prepareDisplay3AppHole(bounds: IntArray, reason: String = "PREPARE_DISPLAY3_APP_HOLE") {
        if (bounds.size < 4) return
        ensureUi {
            val res =
                    br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                            .getDisplayResolution(3)
            val fullWidth = res.first
            val baseX = bounds[0]
            val baseY = bounds[1]
            val baseRight = bounds[2]
            val baseBottom = bounds[3]
            val baseWidth = baseRight - baseX
            val actualWidth =
                    if (fullWidth > 0 &&
                                    !isWarningDismissed &&
                                    (currentCard == ClusterCardIds.NATIVE_CARD || isWarningActive)
                    ) {
                        (fullWidth * 0.7f).toInt() - baseX
                    } else {
                        baseWidth
                    }
            val appliedWidth = kotlin.math.max(100, kotlin.math.min(baseWidth, actualWidth))
            val rect =
                    android.graphics.Rect(baseX, baseY, baseX + appliedWidth, baseBottom)
            if (rect != display3AppRect) {
                display3AppRect = rect
                Log.w(TAG, "display3AppRect hole prepare reason=$reason rect=$rect")
                updateNativeMaskViews()
            } else {
                // Same rect, but force a redraw in case the mask was rebuilt without the hole.
                updateNativeMaskViews()
            }
        }
    }

    private fun logClusterInputKey(keyName: String, keyCode: Int, action: Int) {
        Log.d(
                TAG,
                "[CLUSTER_INPUT_KEY] key=$keyName($keyCode) action=$action"
        )
        ClusterPersistentEventLogger.log(
                "cluster_input_key_projector",
                mapOf(
                        "key" to keyName,
                        "keyCode" to keyCode,
                        "action" to action,
                        "card" to currentCard,
                        "screen" to currentClusterScreenName
                )
        )
    }

    private fun pushProjectionStateToWebView(
            carPlayInDash: Boolean,
            projectionMirrorInDash: Boolean,
            projectionPreparingD3: Boolean = isProjectionPreparingD3(),
            force: Boolean = false
    ) {
        val aaClusterInDash = isAaClusterInDash()
        val carPlayClusterInDash = isCarPlayClusterInDash()
        val sendCarPlayCluster = force || lastCarPlayClusterInDash != carPlayClusterInDash
        val sendCarPlay = force || lastCarPlayInDash != carPlayInDash
        val sendProjectionMirror = force || lastProjectionMirrorInDash != projectionMirrorInDash
        val sendProjectionPreparing = force || lastProjectionPreparingD3 != projectionPreparingD3
        val sendAaCluster = force || lastAaClusterInDash != aaClusterInDash
        if (sendCarPlay || sendProjectionMirror || sendProjectionPreparing || sendAaCluster) {
            Log.w(
                    TAG,
                    "[PROJECTION_STATE_PUSH] force=$force carPlayInDash=$carPlayInDash projectionMirrorInDash=$projectionMirrorInDash projectionPreparingD3=$projectionPreparingD3 loaded=${
                        webView?.let { webViewsLoaded.getOrDefault(it, false) } ?: false
                    } lastCarPlayInDash=$lastCarPlayInDash lastProjectionMirrorInDash=$lastProjectionMirrorInDash lastProjectionPreparingD3=$lastProjectionPreparingD3"
            )
            ClusterPersistentEventLogger.log(
                    "projection_state_push",
                    mapOf(
                            "force" to force,
                            "carPlayInDash" to carPlayInDash,
                            "projectionMirrorInDash" to projectionMirrorInDash,
                            "projectionPreparingD3" to projectionPreparingD3,
                            "loaded" to
                                    (webView?.let {
                                        webViewsLoaded.getOrDefault(it, false)
                                    }
                                            ?: false),
                            "lastCarPlayInDash" to lastCarPlayInDash,
                            "lastProjectionMirrorInDash" to lastProjectionMirrorInDash,
                            "lastProjectionPreparingD3" to lastProjectionPreparingD3,
                            "card" to currentCard,
                            "screen" to currentClusterScreenName
                    )
            )
        }
        if (sendCarPlay) {
            evaluateJsIfReady(webView, "control('carPlayInDash', $carPlayInDash)")
            lastCarPlayInDash = carPlayInDash
        }
        if (sendProjectionMirror) {
            evaluateJsIfReady(webView, "control('projectionMirrorInDash', $projectionMirrorInDash)")
            lastProjectionMirrorInDash = projectionMirrorInDash
        }
        if (sendProjectionPreparing) {
            evaluateJsIfReady(webView, "control('projectionPreparingD3', $projectionPreparingD3)")
            lastProjectionPreparingD3 = projectionPreparingD3
        }
        if (sendAaCluster) {
            evaluateJsIfReady(webView, "control('aaClusterInDash', $aaClusterInDash)")
            lastAaClusterInDash = aaClusterInDash
        }
        if (sendCarPlayCluster) {
            evaluateJsIfReady(webView, "control('carPlayClusterInDash', $carPlayClusterInDash)")
            lastCarPlayClusterInDash = carPlayClusterInDash
        }
        syncCarPlayMapForSecondaryApps("projection_state")

        // May the card menu be drawn over the projection? Only a card-backed menu has
        // anything to draw — card 0 is the car's own content and must stay clear.
        //
        // getAvailableKeys() has always advertised this key and the Default theme has
        // always subscribed to it, but nothing here ever sent a value, so it sat on its
        // `false` default for the theme's whole lifetime. The theme reads that as "never
        // overlay", which is why the right-hand circle went blank for the entire time a
        // map was in the dash: every rule meant to bring the menu back is written against
        // .projection-card-overlay-active.
        val cardOverlayAllowed = ClusterCardFlowPolicy.isCardBackedMenu(currentCard)
        if (force || lastProjectionCardOverlayAllowed != cardOverlayAllowed) {
            evaluateJsIfReady(
                    webView,
                    "control('projectionCardOverlayAllowed', $cardOverlayAllowed)"
            )
            lastProjectionCardOverlayAllowed = cardOverlayAllowed
        }
        if (carPlayInDash || projectionMirrorInDash || projectionPreparingD3 || force) {
            scheduleProjectionDomDiagnostic("PROJECTION_STATE_PUSH")
        }
    }

    private fun refreshProjectionStateFromDisplay(reason: String) {
        val carPlayInDash = isCarPlayInDash()
        val projectionMirrorInDash = isProjectionMirrorInDash()
        val projectionPreparingD3 = isProjectionPreparingD3()
        if (
                lastCarPlayInDash != carPlayInDash ||
                        lastProjectionMirrorInDash != projectionMirrorInDash ||
                        lastProjectionPreparingD3 != projectionPreparingD3
        ) {
            Log.w(
                    TAG,
                    "[$reason] Projection state changed: carPlayInDash=$carPlayInDash projectionMirrorInDash=$projectionMirrorInDash projectionPreparingD3=$projectionPreparingD3"
            )
            ClusterPersistentEventLogger.log(
                    "projection_state_changed",
                    mapOf(
                            "reason" to reason,
                            "carPlayInDash" to carPlayInDash,
                            "projectionMirrorInDash" to projectionMirrorInDash,
                            "projectionPreparingD3" to projectionPreparingD3,
                            "lastCarPlayInDash" to lastCarPlayInDash,
                            "lastProjectionMirrorInDash" to lastProjectionMirrorInDash,
                            "lastProjectionPreparingD3" to lastProjectionPreparingD3,
                            "card" to currentCard,
                            "screen" to currentClusterScreenName
                    )
            )
            updateVirtualClusterVisibility(
                    carPlayInDash,
                    projectionMirrorInDash,
                    reason,
                    projectionPreparingD3
            )
        }
    }

    private fun handleClusterCardChanged(nextCard: Int) {
        val startedAt = SystemClock.uptimeMillis()
        val previousCard = currentCard
        currentCard = nextCard
        if (screenOnMaskHoldUntilMs > 0L && nextCard != 0) {
            val holding =
                    ScreenOnMaskHold.isHolding(
                            previousCard,
                            screenOnMaskHoldUntilMs,
                            SystemClock.elapsedRealtime()
                    )
            screenOnMaskHoldUntilMs = 0L
            if (holding) {
                ClusterPersistentEventLogger.log(
                        "native_masks_release",
                        mapOf("reason" to "car_card_changed", "card" to nextCard)
                )
            }
        }
        syncAaClusterMapWindow()
        updateNativeMaskViews()
        updateKnownScreenForCard(nextCard)

        val snapshot = readProjectionSnapshotForCardChange()
        val projectionStateMayBeStale = isProjectionStateMayBeStale(snapshot)
        val hasManagedSecondaryDisplayWork = hasManagedSecondaryDisplayWork()
        val cardCanAffectManagedAppBounds =
                ClusterCardFlowPolicy.cardCanAffectManagedAppBounds(previousCard, nextCard)
        val decision =
                ClusterCardFlowPolicy.decideCardChange(
                        nextCard = nextCard,
                        projectionActive = snapshot.active,
                        projectionStateMayBeStale = projectionStateMayBeStale,
                        hasManagedSecondaryDisplayWork = hasManagedSecondaryDisplayWork,
                        cardCanAffectManagedAppBounds = cardCanAffectManagedAppBounds
                )

        if (decision.clearAppliedAppConfigCache) {
            lastAppliedConfigs.clear()
        }

        if (decision.pushProjectionStateBeforeCard) {
            // During projection, projection classes must reach JS before
            // cardId to avoid a one-frame opaque AC/main menu repaint.
            pushProjectionStateToWebView(
                    snapshot.carPlayInDash,
                    snapshot.projectionMirrorInDash,
                    snapshot.projectionPreparingD3,
                    force = decision.forceProjectionStateBeforeCard
            )
        }

        applyProjectorViewVisibility(
                shouldShowProjector() && isCarScreenReady(),
                projectionOverlayBypassActive == true,
                snapshot.active
        )

        // Contract (THEME_GUIDE): backend owns the active card and informs the frontend
        // via window.onCardChanged(cardId), the single canonical channel. The two trusted
        // legacy Sport packages predate that handler, so delivery capability detection may
        // adapt this same one-way notification to control('cardId', ...) for those packages
        // only. Both channels are never invoked for the same event.
        pushActiveCardToTheme(currentCard)

        if (decision.updateVirtualClusterVisibility) {
            updateVirtualClusterVisibility(
                    snapshot.carPlayInDash,
                    snapshot.projectionMirrorInDash,
                    "CLUSTER_CARD_CHANGED",
                    snapshot.projectionPreparingD3
            )
        }

        if (decision.syncSecondaryDisplayApps) {
            syncSecondaryDisplayApps(3)
        }

        if (isSportThemeActive()) {
            MainUiManager.getInstance().handleCardChange(currentCard)
        }

        if (ClusterCardFlowPolicy.isCardBackedMenu(currentCard)) {
            isWarningDismissed = false
            syncAaClusterMapWindow()
        }
        if (decision.syncVisibleCardValues) {
            updateCardEntryValuesWebView(currentCard)
        }

        val elapsedMs = SystemClock.uptimeMillis() - startedAt
        if (elapsedMs > 80L || !snapshot.usedFastPath || decision.updateVirtualClusterVisibility) {
            Log.w(
                    TAG,
                    "[CARD_FLOW] card=$previousCard->$currentCard elapsedMs=$elapsedMs fastPath=${snapshot.usedFastPath} " +
                            "projectionActive=${snapshot.active} projectionStale=$projectionStateMayBeStale " +
                            "managedSecondary=$hasManagedSecondaryDisplayWork boundsMayChange=$cardCanAffectManagedAppBounds decision=$decision"
            )
        }
        logClusterPerfEvent(
                "card_change",
                mapOf(
                        "from" to previousCard,
                        "to" to currentCard,
                        "elapsedMs" to elapsedMs,
                        "fastPath" to snapshot.usedFastPath,
                        "projectionActive" to snapshot.active,
                        "projectionStale" to projectionStateMayBeStale,
                        "managedSecondary" to hasManagedSecondaryDisplayWork,
                        "boundsMayChange" to cardCanAffectManagedAppBounds,
                        "visibilityWork" to decision.updateVirtualClusterVisibility,
                        "syncApps" to decision.syncSecondaryDisplayApps
                )
        )
    }

    private val eventListener =
            br.com.redesurftank.havalshisuku.listeners.IServiceManagerEvent { event, args ->
                ensureUi {
                    when (event) {
                        ServiceManagerEventType.CLUSTER_CARD_CHANGED -> {
                            handleClusterCardChanged(args[0] as Int)
                        }
                        ServiceManagerEventType.CLUSTER_INPUT_KEY -> {
                            val keyName = args.getOrNull(0) as? String ?: "UNKNOWN"
                            val keyCode = args.getOrNull(1) as? Int ?: -1
                            val action = args.getOrNull(2) as? Int ?: -1
                            logClusterInputKey(keyName, keyCode, action)
                        }
                        ServiceManagerEventType.STEERING_WHEEL_AC_CONTROL -> {
                            val action = args[0]
                            ClusterPersistentEventLogger.log(
                                    "steering_wheel_ac_control",
                                    mapOf(
                                            "action" to action,
                                            "card" to currentCard,
                                            "screen" to currentClusterScreenName
                                    )
                            )
                            if (isSportThemeActive()) {
                                when (action) {
                                    SteeringWheelAcControlType.FAN_SPEED ->
                                            pushLegacySportNavigation(
                                                    "ac_focus",
                                                    "fan",
                                                    LegacySportThemeNavigationPolicy
                                                            .buildFocusJavascript("fan")
                                            )
                                    SteeringWheelAcControlType.TEMPERATURE ->
                                            pushLegacySportNavigation(
                                                    "ac_focus",
                                                    "temp",
                                                    LegacySportThemeNavigationPolicy
                                                            .buildFocusJavascript("temp")
                                            )
                                    SteeringWheelAcControlType.POWER ->
                                            pushLegacySportNavigation(
                                                    "ac_focus",
                                                    "power",
                                                    LegacySportThemeNavigationPolicy
                                                            .buildFocusJavascript("power")
                                            )
                                    is String ->
                                            pushLegacySportNavigation(
                                                    "ac_action",
                                                    action,
                                                    LegacySportThemeNavigationPolicy
                                                            .buildControlJavascript("acAction", action)
                                            )
                                }
                            }
                            br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                                    .preserveCarPlayClusterContract("STEERING_WHEEL_AC_CONTROL")
                            br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                                    .preserveAndroidAutoNativePanelContract("STEERING_WHEEL_AC_CONTROL")
                        }
                        ServiceManagerEventType.GRAPH_SCREEN_NAVIGATION -> {
                            val screen = args[0]
                            if (screen is String) {
                                currentGraphName = screen
                                logClusterPerfEvent("graph_navigation", mapOf("targetGraph" to screen))
                                pushLegacySportNavigation(
                                        "graph",
                                        screen,
                                        LegacySportThemeNavigationPolicy.buildControlJavascript(
                                                "currentGraph",
                                                screen
                                        )
                                )
                            }
                        }
                        ServiceManagerEventType.UPDATE_SCREEN -> {
                            val arg0 = args[0]
                            val screenName =
                                    when (arg0) {
                                        is String -> arg0
                                        is Screen -> arg0.jsName
                                        else -> null
                                    }
                            if (screenName != null) {
                                currentClusterScreenName = screenName
                                logClusterPerfEvent(
                                        "screen_update",
                                        mapOf("targetScreen" to screenName)
                                )
                                pushLegacySportNavigation(
                                        "screen",
                                        screenName,
                                        LegacySportThemeNavigationPolicy.buildShowScreenJavascript(
                                                screenName
                                        )
                                )
                                if (screenName == "aircon") {
                                    br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                                            .preserveCarPlayClusterContract("UPDATE_SCREEN_AIRCON")
                                    br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                                            .preserveAndroidAutoNativePanelContract("UPDATE_SCREEN_AIRCON")
                                }
                            } else {
                                evaluateJsIfReady(webView, "control('updateScreen', true)")
                            }
                        }
                        ServiceManagerEventType.MENU_ITEM_NAVIGATION -> {
                            val menuNav = args[0] as String
                            logMenuNavigationPerfEventIfNeeded(menuNav)
                            pushLegacySportNavigation(
                                    "menu_focus",
                                    menuNav,
                                    LegacySportThemeNavigationPolicy.buildMenuFocusJavascript(menuNav)
                            )
                        }
                        ServiceManagerEventType.MAX_AUTO_AC_STATUS_CHANGED -> {
                            val status = args[0]
                            val intStatus =
                                    when (status) {
                                        is Int -> status
                                        is Boolean -> if (status) 1 else 0
                                        else -> 0
                                    }
                            evaluateJsIfReady(webView, "control('maxauto', $intStatus)")
                        }
                        ServiceManagerEventType.DISPLAY_SCREEN_SELECTION -> {
                            val arg0 = args[0] as String
                            logClusterPerfEvent("display_screen_selection", mapOf("scriptOrUrl" to arg0.take(80)))
                            if (args.size > 1 && args[1] == 3) {
                                webView?.loadUrl(arg0)
                            } else {
                                evaluateJsIfReady(webView, arg0)
                            }
                        }
                        ServiceManagerEventType.DISPLAY_3_APP_STATE_CHANGED -> {
                            isAnyAppOnDisplay3 = args[0] as Boolean
                            Log.w(
                                    TAG,
                                    "Display 3 app state changed in cluster projector: $isAnyAppOnDisplay3"
                            )
                            logClusterPerfEvent(
                                    "display3_app_state",
                                    mapOf("active" to isAnyAppOnDisplay3)
                            )
                            if (!isAnyAppOnDisplay3) {
                                lastAppliedConfigs.clear()
                            }
                            syncAaClusterMapForSecondaryApps("display3_app_state")
                            // Force hole refresh even when the rect object compares equal:
                            // the flag flip is the authoritative "app arrived/left" signal.
                            updateVirtualClusterVisibility(
                                    reason = "DISPLAY_3_APP_STATE_CHANGED",
                                    forceNativeMaskRefresh = true
                            )
                            syncSecondaryDisplayApps(3)
                            pushVirtualDisplayState(3)
                        }
                        ServiceManagerEventType.DISPLAY_1_APP_STATE_CHANGED -> {
                            isAnyAppOnDisplay1 = args[0] as Boolean
                            Log.w(
                                    TAG,
                                    "Display 1 app state changed in cluster projector: $isAnyAppOnDisplay1"
                            )
                            logClusterPerfEvent(
                                    "display1_app_state",
                                    mapOf("active" to isAnyAppOnDisplay1)
                            )
                            syncAaClusterMapForSecondaryApps("display1_app_state")
                            updateVirtualClusterVisibility(reason = "DISPLAY_1_APP_STATE_CHANGED")
                            pushVirtualDisplayState(1)
                        }
                        ServiceManagerEventType.DISMISS_WARNING -> {
                            val pressedAtMs = args.firstOrNull() as? Long
                            // Before dismissing: the car may already have closed its card for this
                            // same press, and then there is nothing left to dismiss here.
                            backClosedWarning =
                                    ClusterWarningPolicy.warningClosedByPress(
                                            pressedAtMs,
                                            System.currentTimeMillis(),
                                            lastWarningHiddenAtMs
                                    )
                            dismissWarnings(
                                    pressedAtMs,
                                    args.getOrNull(1) as? Boolean ?: false
                            )
                        }
                        ServiceManagerEventType.CAR_WARNING_CARD_CHANGED ->
                                ensureUi {
                                    recomputeWarningState("CAR_CARD", immediate = true)
                                    watchCarCardForRefuel()
                                }
                        ServiceManagerEventType.APP_GEOMETRY_CHANGED -> {
                            // Mask hole only. Do NOT syncSecondaryDisplayApps here:
                            // sync → resizeApp → this event was a feedback loop that
                            // hammered Shizuku (~200-450 geometry events/min) and briefly
                            // flipped display3Active=false, burying the D3 app under d3_mask.
                            logClusterPerfEvent("app_geometry_changed")
                            updateVirtualClusterVisibility(
                                    reason = "APP_GEOMETRY_CHANGED",
                                    forceNativeMaskRefresh = true
                            )
                        }
                        ServiceManagerEventType.PREPARE_DISPLAY3_APP_HOLE -> {
                            val bounds = args.getOrNull(0) as? IntArray
                            if (bounds != null && bounds.size >= 4) {
                                prepareDisplay3AppHole(bounds, reason = "PREPARE_DISPLAY3_APP_HOLE")
                            }
                        }
                        ServiceManagerEventType.AA_CLUSTER_SURFACE,
                        ServiceManagerEventType.CARPLAY_CLUSTER_SURFACE -> {
                            // Either map draws above the native masks, so it needs no mask hole;
                            // this only tells the theme the map covers both sides.
                            updateVirtualClusterVisibility(
                                    reason = event.name,
                                    forceNativeMaskRefresh = true
                            )
                        }
                        ServiceManagerEventType.RAW_KEY_EVENT -> {
                            val key = args[0] as br.com.redesurftank.havalshisuku.models.ClusterKey
                            // LEFT/RIGHT are the cluster card-navigation keys. Card changes are
                            // backend-driven (native msgId=133 -> onCardChanged), so we do NOT forward
                            // them to the theme; doing so lets a theme consume them and the card
                            // change gets lost. Matches the THEME_GUIDE contract (UP/DOWN/ENTER/BACK...).
                            // ServiceManager sends DISMISS_WARNING first for the same BACK press. By now
                            // the theme already knows the warning is gone, so it would take this BACK as
                            // one on its root screen (VectorGT opened its layout choice, 2026-12-22).
                            if (key == br.com.redesurftank.havalshisuku.models.ClusterKey.BACK && backClosedWarning) {
                                backClosedWarning = false
                                logClusterPerfEvent("theme_back_consumed", mapOf("reason" to "warning"))
                            } else if (key != br.com.redesurftank.havalshisuku.models.ClusterKey.LEFT &&
                                    key != br.com.redesurftank.havalshisuku.models.ClusterKey.RIGHT) {
                                if (key == br.com.redesurftank.havalshisuku.models.ClusterKey.ENTER_LONG ||
                                        key == br.com.redesurftank.havalshisuku.models.ClusterKey.BACK_LONG) {
                                    checkVectorHangup(key)
                                }
                                evaluateJsIfReady(webView, "if (window.onKeyEvent) window.onKeyEvent('${key.name}');")
                            }
                        }
                        else -> {}
                    }
                }
            }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setUpProjector()
        } catch (failure: Throwable) {
            // show() failed (e.g. WebView not ready before user unlock). Android never calls
            // onStop for a dialog that was never shown, so without this the dead instance's
            // watchdog, clock and listeners keep running next to the retried projector.
            Log.e(TAG, "onCreate failed; releasing what it set up", failure)
            ClusterPersistentEventLogger.log(
                    "projector_create_cleanup",
                    mapOf("error" to (failure.javaClass.simpleName + ": " + failure.message))
            )
            runCatching { releaseProjectorResources() }
                    .onFailure { Log.e(TAG, "Cleanup after failed onCreate threw", it) }
            throw failure
        }
    }

    private fun setUpProjector() {
        handler.post(clockRunnable)
        handler.post(watchdogRunnable)
        preferences.registerOnSharedPreferenceChangeListener(prefsListener)
        TbtHostCard.sampleHandler = tbtSampleHandler
        CarPlayTurnCard.listener = turnCardListener
        bridgePrefsListener = br.com.redesurftank.havalshisuku.bridge.PreferencePushListener(this@InstrumentProjector2) { virtualKey, value ->
            themeBridge?.pushOnDataChanged(virtualKey, value)
        }
        preferences.registerOnSharedPreferenceChangeListener(bridgePrefsListener)
        ClusterBackgroundSync.addListener(backgroundSyncListener)
        ServiceManager.getInstance().addServiceManagerEventListener(eventListener)
        br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.addTaskSnapshotListener(taskSnapshotListener)
        // The theme page takes 1.2-8 s to finish; build the global mask meanwhile so both show together.
        handler.post { prewarmGlobalMask("PROJECTOR_CREATE") }
        window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        window?.addFlags(
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )
        window?.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
        )
        projectorWarmupBypassUntilMs =
                SystemClock.uptimeMillis() + PROJECTION_PROJECTOR_WARMUP_BYPASS_MS

        root = FrameLayout(outerContext).apply { setBackgroundColor(Color.TRANSPARENT) }
        setContentView(root)
        setupControlView(root)
        attachCarPlayCleanMapSlot()
        // Directly above the native masks, below the theme WebView: the masks can never
        // cover the map, so the map needs no mask hole.
        AaClusterVideoHost.attachParent(root, above = nativeMaskContainer)
        CarPlayClusterVideoHost.attachParent(root, above = nativeMaskContainer)
        ClusterCameraHost.attachParent(root, below = webView, masks = nativeMaskContainer) { state ->
            evaluateJsIfReady(webView, "control('clusterCameraState', '$state')")
        }
        cardFrost = ClusterCardFrost(root, { webView }) {
            CarPlayClusterVideoHost.frostSource()
                ?: AaClusterVideoHost.frostSource()
        }.also { it.start() }
        syncAaClusterMapWindow()
        if (AndroidAutoClusterController.isClusterRequested()) {
            AndroidAutoClusterController.setClusterMapEnabled(true, "projector_attach")
        }
        isAnyAppOnDisplay3 =
                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.isAnyAppOnDisplay(3)
        isAnyAppOnDisplay1 =
                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.isAnyAppOnDisplay(1)
        syncAaClusterMapForSecondaryApps("on_create")
        updateValuesWebView() // Queue initial values for state sync
        syncInitialWarnings() // Fresh JS state on init — warnings need to be primed
        refreshNativeProjectionPanelStateFromCache()
        updateVirtualClusterVisibility(reason = "ON_CREATE")
        setupDataListeners()
        updateSportFeaturePolling()
    }

    override fun onStop() {
        Log.w(TAG, "onStop: Cleaning up resources")
        logClusterPerfEvent("projector_on_stop")
        releaseProjectorResources()
        super.onStop()
    }

    private fun releaseProjectorResources() {
        handler.removeCallbacks(clockRunnable)
        handler.removeCallbacks(watchdogRunnable)
        cancelPendingWarningClear()
        handler.removeCallbacks(lampLatchExpired)
        handler.removeCallbacks(mediaRunnable)
        CarPhoneCallMonitor.release(this)
        clearPendingSportTelemetryBatch()
        tsrJob?.cancel()
        tsrJob = null
        tpmsJob?.cancel()
        tpmsJob = null
        refuelInfoJob?.cancel()
        refuelInfoJob = null
        refuelWatchJob?.cancel()
        refuelWatchJob = null
        artworkEncodingJob?.cancel()
        artworkEncodingJob = null
        scope.cancel()
        runCatching { carPlayCleanMapSlotLease?.close() }
        carPlayCleanMapSlotLease = null
        carPlayCleanMapSlot = null
        preferences.unregisterOnSharedPreferenceChangeListener(prefsListener)
        bridgePrefsListener?.let {
            preferences.unregisterOnSharedPreferenceChangeListener(it)
        }
        ClusterBackgroundSync.removeListener(backgroundSyncListener)
        ServiceManager.getInstance().removeServiceManagerEventListener(eventListener)
        br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.removeTaskSnapshotListener(taskSnapshotListener)
        dataChangedListener?.let { ServiceManager.getInstance().removeDataChangedListener(it) }
        dataChangedListener = null
        br.com.redesurftank.havalshisuku.diagnostics.speed.VehicleSpeed.removeListener(shownSpeedListener)
        vehiclePropertyReader.close()
        cardFrost?.stop()
        cardFrost = null
        AaClusterVideoHost.detachParent()
        CarPlayClusterVideoHost.detachParent()
        ClusterCameraHost.detachParent()
        if (TbtHostCard.sampleHandler === tbtSampleHandler) TbtHostCard.sampleHandler = null
        if (CarPlayTurnCard.listener === turnCardListener) CarPlayTurnCard.listener = null
        tbtHostCard.clear()

        // Hardening: Explicitly destroy WebView to prevent leaks and broken channels
        webView?.let { wv: WebView ->
            Log.w(TAG, "Destroying WebView")
            runCatching {
                wv.evaluateJavascript(
                        "(function(){if(window.__havalHeartbeatTimer){clearInterval(window.__havalHeartbeatTimer);window.__havalHeartbeatTimer=null;}if(typeof window.cleanup==='function'){window.cleanup();}})()",
                        null
                )
            }
            root.removeView(wv)
            wv.stopLoading()
            wv.clearHistory()
            wv.clearCache(true)
            wv.loadUrl("about:blank")
            wv.onPause()
            wv.removeAllViews()
            wv.destroy()
            webView = null
        }
        webViewsLoaded.clear()
        pendingJsQueues.clear()
        lastSentValues.clear()
        lastAppliedConfigs.clear()

        setDisplayedGlobalMask(null)
        invalidateGlobalMaskCache()
    }

    private fun attachCarPlayCleanMapSlot() {
        val slot = FrameLayout(outerContext).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = false
            isFocusable = false
        }
        val maskIndex = nativeMaskContainer?.let(root::indexOfChild)?.takeIf { it >= 0 } ?: 0
        root.addView(slot, maskIndex + 1, FrameLayout.LayoutParams(1920, 720))
        carPlayCleanMapSlot = slot
        carPlayCleanMapSlotLease = CarPlayCleanMapCoordinator.attachSlot(
            slot,
            CarPlaySecondaryClusterHost.SnapshotProvider {
                val tasks = CarPlayCleanMapCoordinator.currentTaskObservation()
                CarPlayClusterHostPolicy.Snapshot(
                    tasks.observedAtElapsedMs,
                    slot.display?.displayId ?: -1,
                    CarPlayCleanMapCoordinator.isExperimentEnabled(),
                    carPlayCleanMapSlot === slot && slot.parent === root,
                    // First source to share navigation wins (NavigationOwnership); wait for
                    // Android Auto's map to leave D3 before drawing over it.
                    br.com.redesurftank.havalshisuku.managers.NavigationOwnership.mayShowMap(
                        br.com.redesurftank.havalshisuku.managers.NavigationSource.CARPLAY) &&
                        !AndroidAutoClusterController.isSurfaceAttached(),
                    tasks.carPlayOnMain,
                    // A warning blocks only while it is shown (active and not dismissed), the
                    // same condition the AA map yields to (syncAaClusterMapWindow). A persistent
                    // TPMS/belt warning blocked the CarPlay map for good (car 11-27 20:46).
                    !(isWarningActive && !isWarningDismissed) && !hvacNativePanelActive && !avmNativePreviewActive,
                    !isAnyAppOnDisplay3,
                    tasks.known,
                    tasks.carPlayOnSecondary,
                    AndroidAutoClusterController.isClusterRequested()
                )
            }
        )
    }

    private fun setupDataListeners() {
        if (dataChangedListener != null) return
        // Baseline, so the first power-on after the projector starts is recognised as a transition.
        lastReadyStateOff =
                ServiceManager.getInstance()
                        .getData(CarConstants.CAR_BASIC_DRIVING_READY_STATE.value)
                        ?.let { ServiceManager.isVehicleReadyStateOff(it) }
        val listener = IDataChanged { key, value ->
            if (value != null) {
                handleDataChanged(key, value)
            }
        }
        dataChangedListener = listener
        ServiceManager.getInstance().addDataChangedListener(listener)
        br.com.redesurftank.havalshisuku.diagnostics.speed.VehicleSpeed.addListener(shownSpeedListener)
    }

    private val shownSpeedListener = Runnable { publishShownSpeed() }

    /** Any thread. The only publisher of speed while [VehicleSpeed] has a reading. */
    private fun publishShownSpeed() {
        val shown = br.com.redesurftank.havalshisuku.diagnostics.speed.VehicleSpeed.current()?.toString() ?: return
        val key = CarConstants.CAR_BASIC_VEHICLE_SPEED.value
        if (SportTelemetryBatchPolicy.shouldBatch(
                        isSportTheme = isSportThemeActive(),
                        key = key,
                        hasThemeSubscription = { hasThemeSubscription(key) }
                )
        ) {
            enqueueSportTelemetry(key, shown)
            return
        }
        ensureUi {
            val themeKey = br.com.redesurftank.havalshisuku.bridge.BridgeContractTranslator.translateCanonicalToThemeKey(key)
            listOf(themeKey, key).firstOrNull { subscribedKeys.contains(it) }
                    ?.let { themeBridge?.pushOnDataChanged(it, shown) }
            evaluateJsIfReady(webView, "control('carSpeed', '$shown')")
        }
    }

    private fun handleDataChanged(key: String, value: String) {

            // Trace only, changes nothing. car.ipk_setting.alarm_his_info_list is the cluster's own
            // list of active warnings (Msg_IP_Notification_Important_NNN — BeanAdapterService
            // enumerates 001..118). The badge reconstructs that list from individual CAN keys and
            // gets it wrong both ways: on 2026-10-19 a per-wheel tyre vector stayed set whether or
            // not the car was showing its card. Log every change so the IDs can be matched against
            // the keys that move with them.
            if (key == CarConstants.CAR_IPK_SETTING_ALARM_HIS_INFO_LIST.value &&
                            value != lastTracedAlarmList
            ) {
                logClusterPerfEvent(
                        "alarm_list_changed",
                        mapOf(
                                "value" to value.take(ALARM_LIST_TRACE_MAX_CHARS),
                                "previous" to
                                        (lastTracedAlarmList?.take(ALARM_LIST_TRACE_MAX_CHARS)
                                                ?: "none")
                        )
                )
                lastTracedAlarmList = value
            }

            // Fuel-door button: the car adds the refuel id to its warning list (measured
            // 2026-12-04). Raise the warning state as INFO only when the id is newly added; the
            // list keeps it for the rest of the trip. See RefuelReadyAlert.
            if (key == CarConstants.CAR_IPK_SETTING_ALARM_HIS_INFO_LIST.value) {
                val previousList = lastAlarmListForRefuel
                lastAlarmListForRefuel = value
                if (RefuelReadyAlert.isNewlyAdded(previousList, value)) {
                    ensureUi { startRefuelInfo() }
                }
            }

            // The car re-shows its standing warnings at every power-on, soft ones included, so
            // acknowledgements made before it switched off must not carry over.
            // See ClusterWarningPolicy.isPowerOn.
            if (key == CarConstants.CAR_BASIC_DRIVING_READY_STATE.value) {
                val isOff = ServiceManager.isVehicleReadyStateOff(value)
                val powerOn = ClusterWarningPolicy.isPowerOn(lastReadyStateOff, isOff)
                lastReadyStateOff = isOff
                if (powerOn) ensureUi { clearAcknowledgements("POWER_ON") }
            }

            if (isNativeProjectionPanelKey(key)) {
                ensureUi {
                    if (updateNativeProjectionPanelStateFromSignal(key, value.toString())) {
                        updateVirtualClusterVisibility(reason = "NATIVE_PANEL_SIGNAL")
                    }
                }
            }

            // Same-value dedup. Cars commonly re-emit identical values
            // back-to-back (e.g. unchanged HVAC settings, sticky CAN
            // signals). Skipping them avoids round-tripping a no-op DOM
            // mutation through the WebView and Chrome compositor — that
            // was a big chunk of the ~30%+ sandbox-process CPU we saw.
            // Cache is cleared in updateValuesWebView() (init / card change
            // / page-finished) so the next telemetry burst is pushed
            // through even when values match the post-bootstrap snapshot.
            // NOTE: We intentionally do NOT gate on shouldShowProjector()
            // or isMainScreenOn here — even when the projector is briefly
            // hidden or the main screen is "off", we still want the
            // WebView's internal state to stay current so it's correct
            // the moment visibility returns.
            // The start-up snapshot can replay an old "stopped" after the live "active", and a theme then left the
            // map off for good (car, 2026-12-22). So this key always carries the value of the moment it is delivered,
            // and is never deduplicated by what arrived here.
            val isAaSession = key == br.com.redesurftank.havalshisuku.managers.AndroidAutoTelemetryKeys.SESSION
            val previous = lastSentValues[key]
            if (previous == value && !isAaSession) return
            lastSentValues[key] = value

            // publishShownSpeed sends the gauge speed; the SDK's is only used before the first reading.
            if (key == CarConstants.CAR_BASIC_VEHICLE_SPEED.value && br.com.redesurftank.havalshisuku.diagnostics.speed.VehicleSpeed.current() != null) return

            // Sport 0.16.44 consumes these rapidly-changing values through the legacy control()
            // channel. Keep only the latest sample inside one 30 fps frame so the UI Handler is
            // not flooded with evaluateJavascript calls ahead of steering-wheel input. A theme
            // that explicitly subscribes to this key stays on the original contract bridge path.
            if (SportTelemetryBatchPolicy.shouldBatch(
                            isSportTheme = isSportThemeActive(),
                            key = key,
                            hasThemeSubscription = { hasThemeSubscription(key) }
                        )
            ) {
                enqueueSportTelemetry(key, value)
                return
            }

            ensureUi {
                // Symmetrical bridge push
                val themeBridge = this.themeBridge
                if (themeBridge != null) {
                    val themeKey = br.com.redesurftank.havalshisuku.bridge.BridgeContractTranslator.translateCanonicalToThemeKey(key)
                    val current = if (isAaSession) br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController.currentSessionValue() else value
                    if (subscribedKeys.contains(themeKey)) {
                        themeBridge.pushOnDataChanged(themeKey, current)
                    } else if (subscribedKeys.contains(key)) {
                        themeBridge.pushOnDataChanged(key, current)
                    }
                }
                // Directions and radar for the host turn-by-turn card, whatever the theme subscribed.
                tbtHostCard.onData(webView, key, value)
                if (key == br.com.redesurftank.havalshisuku.managers.AndroidAutoTelemetryKeys.DIRECTIONS) {
                    syncVectorMapGlass()
                }
                when (key) {
                    CarConstants.CAR_BASIC_VEHICLE_SPEED.value -> {
                        val speedStr = shownSpeed(value)
                        evaluateJsIfReady(webView, "control('carSpeed', '$speedStr')")
                    }
                    CarConstants.CAR_BASIC_TOTAL_ODOMETER.value -> {
                        evaluateJsIfReady(webView, "control('odometer', '$value')")
                    }
                    CarConstants.CAR_MAP_TSR_NAV_SPEED_LIMIT_SIGN_STATUS.value -> {
                        if (isSportThemeActive()) {
                            val active = normalizeSpeedLimitActive(value)
                            if (active == "0") {
                                publishSpeedLimit(null)
                            } else {
                                publishTsrVisibility(lastTsrPayload?.isNotEmpty() == true)
                            }
                        }
                    }
                    CarConstants.CAR_BASIC_REMAIN_FUEL_PERCENTAGE.value -> {
                        evaluateJsIfReady(webView, "control('fuelPercent', '$value')")
                    }
                    CarConstants.CAR_EV_INFO_CUR_BATTERY_POWER_PERCENTAGE.value -> {
                        evaluateJsIfReady(webView, "control('batteryPercent', '$value')")
                    }
                    CarConstants.CAR_EV_INFO_FUEL_MODE_REMAIN_ODOMETER.value -> {
                        evaluateJsIfReady(webView, "control('fuelRange', '$value')")
                    }
                    CarConstants.CAR_EV_INFO_ELECTRIC_MODE_REMAIN_ODOMETER.value -> {
                        evaluateJsIfReady(webView, "control('batteryRange', '$value')")
                    }
                    CarConstants.CAR_BASIC_GEAR_STATUS.value -> {
                        val gear = getGearLabel(value.toString())
                        evaluateJsIfReady(webView, "control('gearState', '$gear')")
                    }
                    CarConstants.CAR_HVAC_FAN_SPEED.value ->
                            evaluateJsIfReady(webView, "control('fan', '$value')")
                    CarConstants.CAR_HVAC_DRIVER_TEMPERATURE.value ->
                            evaluateJsIfReady(webView, "control('temp', '$value')")
                    CarConstants.CAR_HVAC_POWER_MODE.value ->
                            evaluateJsIfReady(webView, "control('power', '$value')")
                    CarConstants.CAR_HVAC_CYCLE_MODE.value ->
                            evaluateJsIfReady(webView, "control('recycle', '$value')")
                    CarConstants.CAR_HVAC_AUTO_ENABLE.value ->
                            evaluateJsIfReady(webView, "control('auto', '$value')")
                    CarConstants.CAR_HVAC_ANION_ENABLE.value ->
                            evaluateJsIfReady(webView, "control('aion', '$value')")
                    CarConstants.CAR_CONFIGURE_DEFAULT_TEMP_UNIT.value -> {
                        val unitLabel = if (value == "1") "°F" else "°C"
                        evaluateJsIfReady(webView, "control('tempUnit', '$unitLabel')")
                    }
                    CarConstants.CAR_BASIC_OUTSIDE_TEMP.value -> {
                        evaluateJsIfReady(
                                webView,
                                "control('outside_temp', ${formatTemp(value.toString())})"
                        )
                    }
                    CarConstants.CAR_BASIC_INSIDE_TEMP.value -> {
                        evaluateJsIfReady(
                                webView,
                                "control('inside_temp', ${formatTemp(value.toString())})"
                        )
                    }
                    CarConstants.CAR_EV_SETTING_POWER_MODEL_CONFIG.value -> {
                        // Raw label only (HEV/EV/EVP). Themes compose Inteligente/Prioritário
                        // from hevReserve + hevSocTarget — do not stuff compounds into evMode.
                        evaluateJsIfReady(
                                webView,
                                "control('evMode', '${MainMenu.EvModeOptions.getLabel(value)}')"
                        )
                    }
                    CarConstants.CAR_EV_SETTING_POWER_RESERVE_CONFIG.value -> {
                        evaluateJsIfReady(webView, "control('hevReserve', '${value}')")
                    }
                    CarConstants.CAR_EV_SETTING_CHARGE_SOC_TARGET_CONFIG.value -> {
                        evaluateJsIfReady(webView, "control('hevSocTarget', '${value}')")
                    }
                    CarConstants.CAR_DRIVE_SETTING_DRIVE_MODE.value -> {
                        val label = MainMenu.DrivingModeOptions.getLabel(value)
                        evaluateJsIfReady(webView, "control('drivingMode', '$label')")
                        evaluateJsIfReady(webView, "control('evModeLabel', '$label')")
                    }
                    CarConstants.CAR_DRIVE_SETTING_STEERING_WHEEL_ASSIST_MODE.value -> {
                        evaluateJsIfReady(
                                webView,
                                "control('steerMode', '${MainMenu.SteerModeOptions.getLabel(value)}')"
                        )
                    }
                    CarConstants.CAR_DRIVE_SETTING_ESP_ENABLE.value -> {
                        evaluateJsIfReady(
                                webView,
                                "control('espStatus', '${MainMenu.EspOptions.getLabel(value)}')"
                        )
                    }
                    CarConstants.CAR_CONFIGURE_PEDAL_CONTROL_ENABLE.value -> {
                        evaluateJsIfReady(webView, "control('onepedal', '${value}')")
                    }
                    CarConstants.CAR_EV_SETTING_ENERGY_RECOVERY_LEVEL.value -> {
                        evaluateJsIfReady(
                                webView,
                                "control('regenMode', '${RegenScreen.RegenOptions.getLabel(value)}')"
                        )
                    }
                    CarConstants.CAR_EV_INFO_ENERGY_OUTPUT_PERCENTAGE.value -> {
                        val floatVal = value.toString().toFloatOrNull() ?: 0.0f
                        val regenValue = kotlin.math.max(0.0f, -1 * floatVal)
                        evaluateJsIfReady(
                                webView,
                                "control('${GraphicsScreen.GraphOptions.EV_POWER_FACTOR}','$floatVal')"
                        )
                        evaluateJsIfReady(
                                webView,
                                "control('${RegenScreen.RegenOptions.REGEN_GRAPH_STATE_NAME}', '$regenValue')"
                        )
                    }
                    CarConstants.CAR_EV_INFO_POWER_BATTERY_VOLTAGE.value -> {
                        batteryVoltage = value.toString().toFloatOrNull() ?: 0f
                        val kw = batteryVoltage * batteryCurrent / 1000f
                        evaluateJsIfReady(
                                webView,
                                "control('${GraphicsScreen.GraphOptions.EV_POWER_KW}', '$kw')"
                        )
                    }
                    CarConstants.CAR_EV_INFO_CUR_CHARGE_CURRENT.value -> {
                        batteryCurrent = value.toString().toFloatOrNull() ?: 0f
                        val kw = batteryVoltage * batteryCurrent / 1000f
                        evaluateJsIfReady(
                                webView,
                                "control('${GraphicsScreen.GraphOptions.EV_POWER_KW}', '$kw')"
                        )
                    }
                    CarConstants.CAR_BASIC_ENGINE_SPEED.value -> {
                        evaluateJsIfReady(webView, "control('engineRPM', '$value')")
                    }
                    CarConstants.CAR_BASIC_INSTANT_FUEL_CONSUMPTION.value,
                    CarConstants.CAR_EV_INFO_FUEL_CONSUME_INFO.value -> {
                        updateGasConsumption(value)
                    }
                    CarConstants.CAR_EV_INFO_INSTANT_ENERGY_CONSUMPTION.value -> {
                        evaluateJsIfReady(webView, "control('instantEVConsumption', '$value')")
                    }
                    CarConstants.CAR_BASIC_AVG_FUEL_CONSUMPTION.value -> {
                        evaluateJsIfReady(webView, controlStringJs("tripAvgConsumption", value))
                    }
                    CarConstants.CAR_BASIC_ACCUMULATED_DIRVETIME.value -> {
                        evaluateJsIfReady(webView, controlStringJs("tripDriveTime", value))
                    }
                    CarConstants.CAR_BASIC_ACCUMULATED_ODOMETER.value -> {
                        evaluateJsIfReady(webView, controlStringJs("tripOdometer", value))
                    }
                    CarConstants.CAR_BASIC_AVG_VEHICLE_SPEED_SINCE_RESET.value -> {
                        evaluateJsIfReady(webView, controlStringJs("tripAvgSpeed", value))
                    }
                }

                // --- Warning Management Logic ---
                if (key in monitoredWarningKeys) {
                    val currentValue = value?.toString() ?: "0"
                    val cardId = ClusterWarningPolicy.cardIdFor(key)
                    val cardWasStanding = isCardConditionStanding(cardId)
                    if (key in ClusterWarningPolicy.vectorLampGates.values) {
                        // Stamp before the new value lands: a blink's dark phase must still read
                        // as lit, or it looks like the warning clearing and drops the dismissal.
                        if (ClusterWarningPolicy.isWarningValueActive(currentWarningValue(key)) ||
                                        ClusterWarningPolicy.isWarningValueActive(currentValue)
                        ) {
                            lampLastLitAt[key] = SystemClock.elapsedRealtime()
                        }
                        handler.removeCallbacks(lampLatchExpired)
                        if (!ClusterWarningPolicy.isWarningValueActive(currentValue)) {
                            handler.postDelayed(
                                    lampLatchExpired,
                                    ClusterWarningPolicy.LAMP_OFF_LATCH_MS + 100
                            )
                        }
                    }
                    val previousValue = currentWarningValue(key)
                    if (ClusterWarningPolicy.doorHoldsBeltOnCard(
                                    key,
                                    previousValue,
                                    currentValue,
                                    currentWarningValue(CarConstants.CAR_BASIC_SEAT_BELT_WARNING.value)
                            )
                    ) {
                        setBeltHeldByDoorCard(true, "DOOR_OPENED")
                    } else if (key == CarConstants.CAR_BASIC_SEAT_BELT_WARNING.value &&
                                    !ClusterWarningPolicy.isWarningValueActive(currentValue)
                    ) {
                        setBeltHeldByDoorCard(false, "BELT_CLEARED")
                    }
                    trackWarningOnset(key, currentValue)
                    val cardStanding = isCardConditionStanding(cardId)

                    // A door opening reopens the door+belt card the driver closed, as the car
                    // does, even though the belt behind it still stands.
                    // See ClusterWarningPolicy.reopensDismissedCard.
                    val reopened =
                            cardId in dismissedCards &&
                                    ClusterWarningPolicy.reopensDismissedCard(
                                            key,
                                            previousValue,
                                            currentValue
                                    )
                    if (reopened) {
                        dismissedCards.remove(cardId)
                        dismissedCardSnapshots.remove(cardId)
                        persistDismissals()
                        logClusterPerfEvent(
                                "warning_card_reopened",
                                mapOf("warningCard" to cardId, "key" to key, "value" to currentValue)
                        )
                    }

                    // An acknowledgement lapses only when the condition behind the card
                    // actually goes away — not when the car rewrites the value while it
                    // stands. A belt fault alternating {1,0,0,0,0} / {1,1,1,1,1} is one
                    // standing fault being repainted; treating each value as a new warning
                    // un-dismissed it, and clearing the whole map on "new onset" took every
                    // other card down with it, seconds after the driver dealt with them.
                    if (cardId in dismissedCards && !cardStanding) {
                        Log.d(TAG, "Card $cardId cleared; acknowledgement dropped")
                        dismissedCards.remove(cardId)
                        dismissedCardSnapshots.remove(cardId)
                        persistDismissals()
                    }

                    // A different card newly rising is another matter: the car brings the
                    // standing cards it preempted back once it closes. See
                    // ClusterWarningPolicy.cardsToRearm.
                    if ((!cardWasStanding && cardStanding) || reopened) {
                        val rearmed =
                                ClusterWarningPolicy.cardsToRearm(
                                        cardId,
                                        dismissedCards,
                                        ::isCardConditionStanding
                                )
                        if (rearmed.isNotEmpty()) {
                            dismissedCards.removeAll(rearmed)
                            rearmed.forEach { dismissedCardSnapshots.remove(it) }
                            persistDismissals()
                            logClusterPerfEvent(
                                    "warning_rearm",
                                    mapOf(
                                            "raisedCard" to cardId,
                                            "rearmed" to rearmed.joinToString("|")
                                    )
                            )
                        }
                    }

                    // Informational only — the theme renders from the warningActive boolean
                    // below, not from this. Kept so a theme that wants to list individual
                    // warnings has the raw material.
                    evaluateJsIfReady(webView, "updateWarning('$key', '$currentValue')")
                    if (key in ClusterWarningPolicy.bsdIndicatorKeys) {
                        pushBsdIndicatorsToTheme()
                    }
                    recomputeWarningState("TELEMETRY:$key")
                }
            }
    }

    private fun hasThemeSubscription(canonicalKey: String): Boolean {
        val themeKey =
            br.com.redesurftank.havalshisuku.bridge.BridgeContractTranslator
                .translateCanonicalToThemeKey(canonicalKey)
        return subscribedKeys.contains(themeKey) || subscribedKeys.contains(canonicalKey)
    }

    private fun enqueueSportTelemetry(key: String, value: String) {
        val shouldSchedule =
            synchronized(sportTelemetryBatchLock) {
                pendingSportTelemetry[key] = value
                if (sportTelemetryBatchScheduled) {
                    false
                } else {
                    sportTelemetryBatchScheduled = true
                    true
                }
            }
        if (shouldSchedule) {
            handler.postDelayed(
                sportTelemetryBatchRunnable,
                SportTelemetryBatchPolicy.FRAME_INTERVAL_MS
            )
        }
    }

    private fun flushSportTelemetryBatch() {
        val values =
            synchronized(sportTelemetryBatchLock) {
                sportTelemetryBatchScheduled = false
                LinkedHashMap(pendingSportTelemetry).also { pendingSportTelemetry.clear() }
            }
        if (values.isEmpty() || !isSportThemeActive()) return

        val result =
            SportTelemetryBatchPolicy.buildControlUpdates(
                values = values,
                previousBatteryVoltage = batteryVoltage,
                previousBatteryCurrent = batteryCurrent,
                adjustSpeed = ::shownSpeed
            )
        batteryVoltage = result.batteryVoltage
        batteryCurrent = result.batteryCurrent
        batchEvaluateLegacyControlStrings(webView, result.controlUpdates)
    }

    private fun clearPendingSportTelemetryBatch() {
        handler.removeCallbacks(sportTelemetryBatchRunnable)
        synchronized(sportTelemetryBatchLock) {
            pendingSportTelemetry.clear()
            sportTelemetryBatchScheduled = false
        }
    }

    private fun triggerAutoLaunch() {
        ensureUi {
            val defaultPackage =
                    preferences.getString(SharedPreferencesKeys.DEFAULT_DISPLAY_APP_PACKAGE.key, "")
                            ?: ""
            if (defaultPackage.isNotEmpty()) {
                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.getAllConfigs()
                        .find { it.packageName == defaultPackage }
                        ?.let { storedConfig ->
                            // Startup auto-launch is the one path the
                            // "move projection to cluster" setting gates; an explicit
                            // send-to-display from the UI stays honoured.
                            val config =
                                    br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                                            .resolveAutoLaunchConfig(storedConfig)
                            Log.d(
                                    TAG,
                                    "Auto-launching default app: $defaultPackage on display ${config.displayId}"
                            )
                            scope.launch {
                                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                                        .launchApp(config)
                            }
                        }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupControlView(parent: FrameLayout) {
        initNativeMaskViews(parent)
        if (webView == null) {
            webView =
                    WebView(this@InstrumentProjector2.context).apply {
                        layoutParams =
                                FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT
                                )
                        setBackgroundColor(Color.TRANSPARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowContentAccess = true
                        webViewClient =
                                object : WebViewClient() {
                                    override fun onPageStarted(
                                            view: WebView?,
                                            url: String?,
                                            favicon: android.graphics.Bitmap?
                                    ) {
                                        super.onPageStarted(view, url, favicon)
                                        view?.let { markWebViewLoading(it, "PAGE_STARTED", url) }
                                        tbtHostCard.onPageStarted()
                                        ClusterCameraHost.clearRequest()
                                    }

                                    override fun onReceivedError(
                                            view: WebView?,
                                            request: android.webkit.WebResourceRequest?,
                                            error: android.webkit.WebResourceError?
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        // A missing icon or font must not take the theme down; only a
                                        // main-frame failure means there is nothing behind the masks.
                                        if (request?.isForMainFrame != true) return
                                        handleThemeLoadFailure(
                                                view,
                                                reason = "RESOURCE_ERROR",
                                                detail = error?.errorCode?.toString() ?: "unknown",
                                                url = request.url?.toString()
                                        )
                                    }

                                    override fun onReceivedHttpError(
                                            view: WebView?,
                                            request: android.webkit.WebResourceRequest?,
                                            errorResponse: android.webkit.WebResourceResponse?
                                    ) {
                                        super.onReceivedHttpError(view, request, errorResponse)
                                        if (request?.isForMainFrame != true) return
                                        handleThemeLoadFailure(
                                                view,
                                                reason = "HTTP_ERROR",
                                                detail = errorResponse?.statusCode?.toString()
                                                        ?: "unknown",
                                                url = request.url?.toString()
                                        )
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        view?.let { wv: android.webkit.WebView ->
                                            Log.w(
                                                    TAG,
                                                    "WebView finished loading (PID: ${android.os.Process.myPid()}): $url"
                                            )
                                            logClusterPerfEvent(
                                                    "webview_page_finished",
                                                    mapOf("url" to (url ?: "null"))
                                            )

                                            // Mark the WebView as fully loaded first so that any new incoming
                                            // telemetry events are processed instantly instead of being queued.
                                            lastHeartbeatTime = System.currentTimeMillis()
                                            webViewsLoaded[wv] = true

                                            // Replay any JS queued while the page was loading instead of
                                            // discarding it silently — it may include one-off, authoritative
                                            // calls (e.g. window.onCardChanged) that have no other delivery
                                            // path. Stale telemetry values it also contains get overwritten
                                            // by the full-state sync below, so replaying first is harmless.
                                            pendingJsQueues.remove(wv)?.forEach { queuedJs ->
                                                wv.evaluateJavascript(queuedJs, null)
                                            }

                                            // Perform a single, consolidated, full-state synchronization
                                            // using the latest car metrics to guarantee perfect UI consistency.
                                            updateValuesWebView()
                                            updateNativeMaskViews()
                                            nowPlayingResyncPending = true
                                            updateSportFeaturePolling()

                                            // Prime the warning state once so the UI reflects the current car warnings.
                                            syncInitialWarnings()

                                            // Pending JS is intentionally dropped on load; re-send projection
                                            // state immediately so CarPlay/AA display overrides never stay stale.
                                            resetProjectionStateCache()
                                            updateVirtualClusterVisibility(reason = "WEBVIEW_PAGE_FINISHED")

                                            // Inject Heartbeat
                                            wv.evaluateJavascript(
                                                    "(function(){if(window.__havalHeartbeatTimer){clearInterval(window.__havalHeartbeatTimer);}window.__havalHeartbeatTimer=setInterval(function(){if(window.Android&&typeof window.Android.heartbeat==='function'){window.Android.heartbeat();}},2000);})()",
                                                    null
                                            )
                                            // Inject polyfills if necessary
                                            br.com.redesurftank.havalshisuku.bridge.CompatTranslationLayer.injectPolyfillsIfNecessary(wv, activeThemeMetadata)
                                            // Impulse's own turn-by-turn card, on themes that hand it over.
                                            tbtHostCard.onPageFinished(wv, url, loadedThemeTurnByTurn(), isSportThemeActive())
                                        }
                                    }
                                }
                        webChromeClient =
                                object : WebChromeClient() {
                                    override fun onConsoleMessage(
                                            consoleMessage: ConsoleMessage?
                                    ): Boolean {
                                        if (consoleMessage != null) {
                                            ClusterPersistentEventLogger.log(
                                                    "webview_console",
                                                    mapOf(
                                                            "level" to
                                                                    consoleMessage.messageLevel()
                                                                            ?.name,
                                                            "line" to
                                                                    consoleMessage.lineNumber(),
                                                            "source" to
                                                                    consoleMessage
                                                                            .sourceId()
                                                                            .orEmpty()
                                                                            .takeLast(120),
                                                            "message" to
                                                                    consoleMessage
                                                                            .message()
                                                                            .orEmpty()
                                                    )
                                            )
                                        }
                                        return super.onConsoleMessage(consoleMessage)
                                    }
                                }
                        // addJavascriptInterface MUST run before the page load starts: WebView
                        // only guarantees window.Android is visible to a page's own scripts
                        // (including deferred <script type="module">) if the interface is
                        // registered before loadDataWithBaseURL kicks off loading. Registering
                        // after is a race — themes' bridge.init()/Android.subscribe() calls can
                        // silently no-op if they run before the interface actually attaches.
                        themeBridge = br.com.redesurftank.havalshisuku.bridge.ThemeBridgeImpl(this@InstrumentProjector2)
                        addJavascriptInterface(themeBridge!!, "Android")
                        loadDataWithBaseURL(
                                getThemeBaseUrl(),
                                readAppContent(outerContext),
                                "text/html",
                                "UTF-8",
                                null
                        )
                    }
            parent.addView(webView)
        }
    }



    private fun updateValuesWebView() {
        val sm = ServiceManager.getInstance()
        val webView = this.webView
        if (webView == null) return

        clearPendingSportTelemetryBatch()

        val updates = mutableMapOf<String, String>()

        val carPlayInDash = isCarPlayInDash()
        val projectionMirrorInDash = isProjectionMirrorInDash()
        val projectionPreparingD3 = isProjectionPreparingD3()
        // Projection state must be established before card/screen state reaches
        // JS. Otherwise a stale card such as Display can render an opaque menu
        // over the native CarPlay Surface before mirror classes are active.
        updates["carPlayInDash"] = carPlayInDash.toString()
        updates["projectionMirrorInDash"] = projectionMirrorInDash.toString()
        updates["projectionPreparingD3"] = projectionPreparingD3.toString()
        updates["aaClusterInDash"] = isAaClusterInDash().toString()
        updates["carPlayClusterInDash"] = isCarPlayClusterInDash().toString()
        updates["warningKind"] = warningKind
        updates["warningActive"] = isWarningActive.toString()
        updates["warningDismissed"] = isWarningDismissed.toString()
        // cardId is deliberately NOT in this map: batchEvaluateJs would emit it as
        // control('cardId', ...), the legacy channel. The card goes out via
        // window.onCardChanged below so the contract has exactly one channel on both the
        // per-change and the page-load path.
        updates["display"] = getSavedClusterDisplay()
        updates["colorTheme"] = getSavedClusterColor()
        Log.w(
                TAG,
                "[WEBVIEW_STATE_SYNC] carPlayInDash=$carPlayInDash projectionMirrorInDash=$projectionMirrorInDash projectionPreparingD3=$projectionPreparingD3 cardId=$currentCard display=${updates["display"]} loaded=${
                    webViewsLoaded.getOrDefault(webView, false)
                }"
        )
        ClusterPersistentEventLogger.log(
                "webview_state_sync",
                mapOf(
                        "carPlayInDash" to carPlayInDash,
                        "projectionMirrorInDash" to projectionMirrorInDash,
                        "projectionPreparingD3" to projectionPreparingD3,
                        "cardId" to currentCard,
                        "display" to updates["display"],
                        "loaded" to webViewsLoaded.getOrDefault(webView, false),
                        "screen" to currentClusterScreenName
                )
        )

        // Gears
        updates["gearState"] = getGearLabel(sm.getData(CarConstants.CAR_BASIC_GEAR_STATUS.value))

        // AC and Core info
        updates["fan"] = sm.getData(CarConstants.CAR_HVAC_FAN_SPEED.value) ?: "0"
        updates["temp"] = sm.getData(CarConstants.CAR_HVAC_DRIVER_TEMPERATURE.value) ?: "22"
        updates["power"] = sm.getData(CarConstants.CAR_HVAC_POWER_MODE.value) ?: "0"
        updates["recycle"] = sm.getData(CarConstants.CAR_HVAC_CYCLE_MODE.value) ?: "0"
        updates["auto"] = sm.getData(CarConstants.CAR_HVAC_AUTO_ENABLE.value) ?: "0"
        updates["aion"] = sm.getData(CarConstants.CAR_HVAC_ANION_ENABLE.value) ?: "0"
        updates["maxauto"] = if (sm.isMaxAcActive) "1" else "0"

        val tempUnit = sm.getData(CarConstants.CAR_CONFIGURE_DEFAULT_TEMP_UNIT.value)
        updates["tempUnit"] = if (tempUnit == "1") "°F" else "°C"

        updates["outside_temp"] = formatTemp(sm.getData(CarConstants.CAR_BASIC_OUTSIDE_TEMP.value))
        updates["inside_temp"] = formatTemp(sm.getData(CarConstants.CAR_BASIC_INSIDE_TEMP.value))

        // Revision info
        val enableOdometerAndRevision =
                preferences.getBoolean(
                        SharedPreferencesKeys.ENABLE_INSTRUMENT_ODOMETER_AND_REVISION.key,
                        true
                )
        val nextRevisionKm = preferences.getInt(SharedPreferencesKeys.INSTRUMENT_REVISION_KM.key, 0)
        updates["enableOdometer"] = enableOdometerAndRevision.toString()
        updates["enableRevisionWarning"] =
                (enableOdometerAndRevision && nextRevisionKm > 0).toString()

        val odometer = sm.getData(CarConstants.CAR_BASIC_TOTAL_ODOMETER.value) ?: "0"
        updates["odometer"] = odometer

        updates["nextRevisionKm"] = nextRevisionKm.toString()
        updates["nextRevisionDate"] =
                preferences
                        .getLong(SharedPreferencesKeys.INSTRUMENT_REVISION_NEXT_DATE.key, 0L)
                        .toString()

        // Fuel and Battery Percentages/Range
        updates["fuelPercent"] =
                sm.getData(CarConstants.CAR_BASIC_REMAIN_FUEL_PERCENTAGE.value) ?: "0"
        updates["batteryPercent"] =
                sm.getData(CarConstants.CAR_EV_INFO_CUR_BATTERY_POWER_PERCENTAGE.value) ?: "0"
        updates["fuelRange"] =
                sm.getData(CarConstants.CAR_EV_INFO_FUEL_MODE_REMAIN_ODOMETER.value) ?: "0"
        updates["batteryRange"] =
                sm.getData(CarConstants.CAR_EV_INFO_ELECTRIC_MODE_REMAIN_ODOMETER.value) ?: "0"
        br.com.redesurftank.havalshisuku.utils.FuelTankConfigStore.requestVariantRefresh(preferences)
        updates["fuelTankLiters"] = fuelTankLiters()
        updates["fuelDisplayUnit"] = getClusterFuelDisplayUnit()
        updates["hideSpeedometerOnMaps"] = getHideSpeedometerOnMaps().toString()
        updates["v2TripInfo"] = getV2TripInfo().toString()
        updates["tripAvgConsumption"] =
                sm.getData(CarConstants.CAR_BASIC_AVG_FUEL_CONSUMPTION.value) ?: ""
        updates["tripDriveTime"] =
                sm.getData(CarConstants.CAR_BASIC_ACCUMULATED_DIRVETIME.value) ?: ""
        updates["tripOdometer"] =
                sm.getData(CarConstants.CAR_BASIC_ACCUMULATED_ODOMETER.value) ?: ""
        updates["tripAvgSpeed"] =
                sm.getData(CarConstants.CAR_BASIC_AVG_VEHICLE_SPEED_SINCE_RESET.value) ?: ""
        updates["tirePressures"] = lastTpmsPressures ?: ""
        updates["tireTemperatures"] = lastTpmsTemperatures ?: ""
        updates["speedLimit"] = lastTsrPayload.orEmpty()
        updates["speedLimitActive"] =
                if (lastTsrPayload?.isNotEmpty() == true && !isTsrExplicitlyInactive()) "1" else "0"
        val tripAnalysisActive =
                preferences.getBoolean(
                        SharedPreferencesKeys.TRIP_CONSISTENCY_CLUSTER_ACTIVE.key,
                        false
                )
        val tripAnalysisScore =
                preferences.getInt(SharedPreferencesKeys.TRIP_CONSISTENCY_CLUSTER_SCORE.key, -1)
        updates["tripAnalysisActive"] = tripAnalysisActive.toString()
        updates["tripAnalysisScore"] = if (tripAnalysisScore >= 0) tripAnalysisScore.toString() else "null"

        // Speed and Engine
        updates["carSpeed"] = shownSpeed(sm.getData(CarConstants.CAR_BASIC_VEHICLE_SPEED.value))
        updates["engineRPM"] = sm.getData(CarConstants.CAR_BASIC_ENGINE_SPEED.value) ?: "0"

        // Modes and Settings
        val evMode = sm.getData(CarConstants.CAR_EV_SETTING_POWER_MODEL_CONFIG.value)
        updates["evMode"] = MainMenu.EvModeOptions.getLabel(evMode)

        val drivingMode = sm.getData(CarConstants.CAR_DRIVE_SETTING_DRIVE_MODE.value)
        val drivingModeLabel = MainMenu.DrivingModeOptions.getLabel(drivingMode)
        updates["drivingMode"] = drivingModeLabel
        updates["evModeLabel"] = drivingModeLabel

        val steerMode = sm.getData(CarConstants.CAR_DRIVE_SETTING_STEERING_WHEEL_ASSIST_MODE.value)
        updates["steerMode"] = MainMenu.SteerModeOptions.getLabel(steerMode)

        val espStatus = sm.getData(CarConstants.CAR_DRIVE_SETTING_ESP_ENABLE.value)
        updates["espStatus"] = MainMenu.EspOptions.getLabel(espStatus)

        val regenLevel = sm.getData(CarConstants.CAR_EV_SETTING_ENERGY_RECOVERY_LEVEL.value)
        updates["regenMode"] = RegenScreen.RegenOptions.getLabel(regenLevel)
        val pedal = sm.getData(CarConstants.CAR_CONFIGURE_PEDAL_CONTROL_ENABLE.value)
        updates["onepedal"] =
                if (pedal != null && (pedal.trim() == "1" || pedal.equals("true", ignoreCase = true)))
                        "1"
                else "0"
        updates["hevReserve"] =
                sm.getData(CarConstants.CAR_EV_SETTING_POWER_RESERVE_CONFIG.value) ?: "1"
        updates["hevSocTarget"] =
                sm.getData(CarConstants.CAR_EV_SETTING_CHARGE_SOC_TARGET_CONFIG.value) ?: "50"
        // Power and Regen Graph
        val outputPower =
                sm.getData(CarConstants.CAR_EV_INFO_ENERGY_OUTPUT_PERCENTAGE.value)?.toFloatOrNull()
                        ?: 0.0f
        val regenValue = kotlin.math.max(0.0f, -1 * outputPower)
        updates["evPowerFactor"] = outputPower.toString()
        updates["evPowerRegen"] = regenValue.toString()

        // Battery KW Calculation
        batteryVoltage =
                sm.getData(CarConstants.CAR_EV_INFO_POWER_BATTERY_VOLTAGE.value)?.toFloatOrNull()
                        ?: 0f
        batteryCurrent =
                sm.getData(CarConstants.CAR_EV_INFO_CUR_CHARGE_CURRENT.value)?.toFloatOrNull() ?: 0f
        val kw = batteryVoltage * batteryCurrent / 1000f
        updates["evPowerKw"] = kw.toString()

        // Consumption initial values
        updateGasConsumption(
                sm.getData(CarConstants.CAR_BASIC_INSTANT_FUEL_CONSUMPTION.value),
                updates
        )
        updates["instantEVConsumption"] =
                sm.getData(CarConstants.CAR_EV_INFO_INSTANT_ENERGY_CONSUMPTION.value) ?: "0"

        // Bootstrap: clear the dedup cache so the next telemetry burst is
        // pushed through even if values match. The batchEvaluateJs below
        // re-establishes the WebView's full state.
        lastSentValues.clear()

        batchEvaluateJs(webView, updates)
        // The active card, on the canonical channel. Must come after the batch above so
        // projection state is already in place — otherwise a card such as AC can paint an
        // opaque menu over a native CarPlay surface for a frame. pushActiveCardToTheme
        // reports "missing" if the theme has not defined onCardChanged yet, which makes an
        // ordering problem on this path visible instead of silent.
        pushActiveCardToTheme(currentCard)
        if (isSportThemeActive()) {
            publishTsrVisibility(lastTsrPayload?.isNotEmpty() == true && !isTsrExplicitlyInactive())
        }
    }

    private fun updateCardEntryValuesWebView(cardId: Int) {
        val sm = ServiceManager.getInstance()
        val updates = mutableMapOf<String, String>()

        when (cardId) {
            ClusterCardIds.AIRCON_CARD -> {
                updates["fan"] = sm.getData(CarConstants.CAR_HVAC_FAN_SPEED.value) ?: "0"
                updates["temp"] =
                        sm.getData(CarConstants.CAR_HVAC_DRIVER_TEMPERATURE.value) ?: "22"
                updates["power"] = sm.getData(CarConstants.CAR_HVAC_POWER_MODE.value) ?: "0"
                updates["recycle"] = sm.getData(CarConstants.CAR_HVAC_CYCLE_MODE.value) ?: "0"
                updates["auto"] = sm.getData(CarConstants.CAR_HVAC_AUTO_ENABLE.value) ?: "0"
                updates["aion"] = sm.getData(CarConstants.CAR_HVAC_ANION_ENABLE.value) ?: "0"
                updates["maxauto"] = if (sm.isMaxAcActive) "1" else "0"
                val tempUnit = sm.getData(CarConstants.CAR_CONFIGURE_DEFAULT_TEMP_UNIT.value)
                updates["tempUnit"] = if (tempUnit == "1") "°F" else "°C"
                updates["outside_temp"] =
                        formatTemp(sm.getData(CarConstants.CAR_BASIC_OUTSIDE_TEMP.value))
                updates["inside_temp"] =
                        formatTemp(sm.getData(CarConstants.CAR_BASIC_INSIDE_TEMP.value))
            }
            ClusterCardIds.MAIN_MENU_CARD -> {
                val evMode = sm.getData(CarConstants.CAR_EV_SETTING_POWER_MODEL_CONFIG.value)
                updates["evMode"] = MainMenu.EvModeOptions.getLabel(evMode)

                val drivingMode = sm.getData(CarConstants.CAR_DRIVE_SETTING_DRIVE_MODE.value)
                val drivingModeLabel = MainMenu.DrivingModeOptions.getLabel(drivingMode)
                updates["drivingMode"] = drivingModeLabel
                updates["evModeLabel"] = drivingModeLabel

                val steerMode =
                        sm.getData(CarConstants.CAR_DRIVE_SETTING_STEERING_WHEEL_ASSIST_MODE.value)
                updates["steerMode"] = MainMenu.SteerModeOptions.getLabel(steerMode)

                val espStatus = sm.getData(CarConstants.CAR_DRIVE_SETTING_ESP_ENABLE.value)
                updates["espStatus"] = MainMenu.EspOptions.getLabel(espStatus)

                val regenLevel = sm.getData(CarConstants.CAR_EV_SETTING_ENERGY_RECOVERY_LEVEL.value)
                updates["regenMode"] = RegenScreen.RegenOptions.getLabel(regenLevel)

                // One-Pedal + HEV reserve/SOC: raw values. Themes compose display labels
                // (do NOT stuff "HEV Inteligente" into evMode — that breaks FRIENDLY_KEY translation).
                val pedal = sm.getData(CarConstants.CAR_CONFIGURE_PEDAL_CONTROL_ENABLE.value)
                updates["onepedal"] =
                        if (pedal != null && (pedal.trim() == "1" || pedal.equals("true", ignoreCase = true)))
                                "1"
                        else "0"
                updates["hevReserve"] =
                        sm.getData(CarConstants.CAR_EV_SETTING_POWER_RESERVE_CONFIG.value) ?: "1"
                updates["hevSocTarget"] =
                        sm.getData(CarConstants.CAR_EV_SETTING_CHARGE_SOC_TARGET_CONFIG.value) ?: "50"
            }
        }

        batchEvaluateJs(webView, updates)
    }

    /**
     * Prime a freshly-loaded theme (init / page-finished / theme switch).
     *
     * This is the case the whole dismissal mechanism exists for: a theme starts with an
     * empty warning state, so without the backend replaying what it knows, a warning the
     * driver already dismissed would pop straight back up. [recomputeWarningState] decides
     * the badge from the backend's own record, and a key still sitting at the value it was
     * acknowledged at is withheld below so the theme never even hears about it.
     */
    private fun syncInitialWarnings() {
        val webView = this.webView ?: return
        restoreDismissalsIfDue()
        replayBootPressesIfDue("THEME_LOAD")

        for (key in monitoredWarningKeys) {
            // Momentary alerts reach the theme from live telemetry only — never replayed
            // from ServiceManager's cache, which still holds whatever the last event left
            // behind. See ClusterWarningPolicy.transientWarningKeys.
            if (key in ClusterWarningPolicy.transientWarningKeys) continue
            // On a theme switch the projector has been running and already has a live view
            // that is fresher than the cache; on a genuine first load this falls through to
            // the cache. Either way it is the same value the badge is computed from.
            val value = currentWarningValue(key) ?: "0"
            trackWarningOnset(key, value)
            if (ClusterWarningPolicy.cardIdFor(key) in dismissedCards) continue
            evaluateJsIfReady(webView, "updateWarning('$key', '$value')")
        }

        recomputeWarningState("THEME_LOAD")
    }

    /**
     * Single source of truth for the warning badge.
     *
     * The badge used to be computed inside each theme and pushed *back* here via
     * `Android.setWarningActive()`, which left a downloadable theme deciding a value the
     * backend uses for cluster visibility and app widths — and left two "which keys count"
     * lists to drift apart. The backend owns it now; themes render what they are told.
     */
    private fun recomputeWarningState(reason: String, immediate: Boolean = false) {
        // Retried here because theme load can come before the car connection has any values.
        restoreDismissalsIfDue()
        seedAlarmListForRefuel()
        replayBootPressesIfDue(reason)
        refreshWarningCardTopAnchor()
        val hasCanWarning = unacknowledgedBadgeWarnings().isNotEmpty()
        val carCard = CarWarningCard.badge
        val active = carCard ?: (hasCanWarning || refuelInfoActive)
        // Only while something is up: a clear keeps the last label through its hold-off. The refuel
        // INFO's own timer may end just before the car's popup does; keep INFO until the car clears.
        if (active && (hasCanWarning || refuelInfoActive || !isWarningActive)) {
            warningKind = RefuelReadyAlert.warningKind(hasCanWarning, refuelInfoActive)
        }

        if (active) {
            cancelPendingWarningClear()
            applyWarningState(true, reason)
            return
        }

        // Raising is instant; clearing is not. When the last warning goes inactive the car's
        // own popup lingers for a moment before it closes, and dropping the layout out from
        // under it looks like the same mismatch as leaving it up too long — just in the other
        // direction. A BACK press is exempt: the popup closes with it, so the layout should
        // follow immediately. So is the car saying its card is gone: nothing lingers.
        if (isWarningActive && !immediate && carCard == null) {
            scheduleWarningClear(reason)
            return
        }

        cancelPendingWarningClear()
        applyWarningState(false, reason)
    }

    private fun scheduleWarningClear(reason: String) {
        if (warningClearRunnable != null) return // a hold-off is already running
        val runnable = Runnable {
            warningClearRunnable = null
            // Re-check rather than trusting the decision made when this was queued: a warning
            // may have arrived, or been acknowledged, during the hold-off.
            val stillUp =
                    CarWarningCard.badge
                            ?: (unacknowledgedBadgeWarnings().isNotEmpty() || refuelInfoActive)
            if (!stillUp) {
                applyWarningState(false, "$reason+holdoff")
            }
        }
        warningClearRunnable = runnable
        handler.postDelayed(runnable, WARNING_CLEAR_HOLDOFF_MS)
        Log.d(TAG, "Warning clear held off ${WARNING_CLEAR_HOLDOFF_MS}ms ($reason)")
    }

    private fun cancelPendingWarningClear() {
        warningClearRunnable?.let { handler.removeCallbacks(it) }
        warningClearRunnable = null
    }

    /**
     * The native card is up on card 0, or while an undismissed warning shows. A dismissed
     * warning only cancels the warning case: it used to drop card 0 too, so after any
     * warning was dismissed the map went full width (and lost its fade) while still on
     * card 0 (car, 2026-10-14 19:13).
     */
    private fun syncAaClusterMapWindow() {
        syncVectorMapGlass()
        AaClusterVideoHost.setNativeCardShown(
                currentCard == ClusterCardIds.NATIVE_CARD || (isWarningActive && !isWarningDismissed)
        )
        CarPlayClusterVideoHost.setNativeCardShown(
                currentCard == ClusterCardIds.NATIVE_CARD || (isWarningActive && !isWarningDismissed)
        )
        syncClusterCameraArea()
        // The CarPlay map's eligibility reads the same warning/card state; nothing re-checked it
        // when that state changed, so a dismissed warning never let the map in.
        CarPlayCleanMapCoordinator.inputsChanged()
    }

    private fun syncClusterCameraArea() {
        val warning = isWarningActive && !isWarningDismissed
        ClusterCameraHost.setCarArea(currentCard == ClusterCardIds.NATIVE_CARD || warning, warning)
    }

    private fun applyWarningState(active: Boolean, reason: String) {
        val dismissed = !active && dismissedCards.isNotEmpty()
        val changed = active != isWarningActive || dismissed != isWarningDismissed

        if (active && !isWarningActive) {
            lastWarningActiveTime = System.currentTimeMillis()
            Log.w(TAG, "Warning onset ($reason). currentCard=$currentCard")
        }

        if (!active && isWarningActive) lastWarningHiddenAtMs = System.currentTimeMillis()

        isWarningActive = active
        isWarningDismissed = dismissed
        syncAaClusterMapWindow()

        // Tell the theme BEFORE visibility/sync work. updateVirtualClusterVisibility can
        // spend multi-seconds on this UI thread (stack list + AA probe); previously
        // pushWarningStateToTheme ran after that, so WARN stayed painted while backend
        // already logged active=false. Same lesson as the appInDash reorder above.
        pushWarningStateToTheme(reason)

        if (changed) {
            lastAppliedConfigs.clear() // Invalidate cache on warning toggle to force re-sync
            // Record which keys are holding the badge up, and at what raw value. Without this
            // a badge with nothing behind it is unreadable after the fact: a key that reports
            // sensor data rather than a lamp state trips the denylist in isWarningValueActive
            // and looks exactly like a real warning in the log.
            logClusterPerfEvent(
                    "warning_state_changed",
                    mapOf(
                            "active" to active,
                            "dismissed" to dismissed,
                            "reason" to reason,
                            // What decided: the car's own card, or unknown = the CAN keys below.
                            "carCard" to (CarWarningCard.badge?.toString() ?: "unknown"),
                            "holding" to
                                    unacknowledgedBadgeWarnings()
                                            .take(6)
                                            .joinToString("|") { (k, v) -> "$k=$v" }
                                            .ifEmpty { "none" },
                            // Every monitored key the denylist currently calls "active",
                            // exempt ones included. Exempting a key hides it from `holding`,
                            // which is precisely when you most want to see what it carries:
                            // a data channel stuck at a non-idle value looks identical to a
                            // real fault until you can read the value itself.
                            "activeRaw" to
                                    monitoredWarningKeys
                                            .mapNotNull { k ->
                                                currentWarningValue(k)
                                                        ?.takeIf { ClusterWarningPolicy.isWarningValueActive(it) }
                                                        ?.let { "$k=$it" }
                                            }
                                            .take(10)
                                            .joinToString("|")
                                            .ifEmpty { "none" },
                            // Vectors reading active while their lamp is dark, so a badge the
                            // gate held back is never silent.
                            "gated" to
                                    ClusterWarningPolicy.lampGatedKeys(::currentWarningValue, ::isLampLit)
                                            .joinToString("|")
                                            .ifEmpty { "none" },
                            // Trace only: what the car itself says is active, next to what the
                            // CAN keys above made of it.
                            "alarmList" to alarmListForTrace()
                    )
            )
            val postPushWorkStartedAt = SystemClock.elapsedRealtime()
            updateVirtualClusterVisibility(
                    reason = "WARNING_STATE_CHANGED",
                    forceNativeMaskRefresh = true
            )
            val visibilityMs = SystemClock.elapsedRealtime() - postPushWorkStartedAt
            syncSecondaryDisplayApps(3)
            ClusterPersistentEventLogger.log(
                    "cluster_warning_post_push_work",
                    mapOf(
                            "reason" to reason,
                            "active" to active,
                            "dismissed" to dismissed,
                            "visibilityMs" to visibilityMs,
                            "visibilityPlusSyncMs" to
                                    (SystemClock.elapsedRealtime() - postPushWorkStartedAt)
                    )
            )
        }
    }

    private fun pushWarningStateToTheme(reason: String = "unknown") {
        // control() delivers real booleans. pushOnDataChanged() would deliver the string
        // "false", which is truthy in JS and would pin the badge on — see the note beside
        // keysToSubscribe in the themes' main.js.
        val wv = webView
        // warningKind first, so the label is already right when warningActive shows it. Themes
        // without it ignore the key and keep their red WARN (additive, contract v1.0).
        val js =
                "control('warningKind', '$warningKind'); " +
                        "control('warningActive', $isWarningActive); control('warningDismissed', $isWarningDismissed);"
        val loaded = wv != null && webViewsLoaded.getOrDefault(wv, false)
        ClusterPersistentEventLogger.log(
                "cluster_warning_theme_push",
                mapOf(
                        "active" to isWarningActive,
                        "dismissed" to isWarningDismissed,
                        "reason" to reason,
                        "loaded" to loaded,
                        "queued" to (wv != null && !loaded),
                        "webViewNull" to (wv == null)
                )
        )
        if (wv == null) return
        if (loaded) {
            if (!hasAutoLaunched) {
                hasAutoLaunched = true
                triggerAutoLaunch()
            }
            val pushAtMs = SystemClock.elapsedRealtime()
            wv.evaluateJavascript(js) { result ->
                ClusterPersistentEventLogger.log(
                        "cluster_warning_theme_push_done",
                        mapOf(
                                "active" to isWarningActive,
                                "dismissed" to isWarningDismissed,
                                "reason" to reason,
                                "elapsedMs" to (SystemClock.elapsedRealtime() - pushAtMs),
                                "result" to (result ?: "null")
                        )
                )
            }
        } else {
            evaluateJsIfReady(wv, js)
        }
    }

    private fun pushBsdIndicatorsToTheme() {
        // Same live-view rule as the badge: this runs from the telemetry listener, where the
        // cache may not yet reflect the event that triggered it — reading it here would latch
        // an arrow on after the alert had already passed.
        val left = ClusterWarningPolicy.isWarningValueActive(
                currentWarningValue(CarConstants.CAR_IPK_INFO_BSD_LCA_WARNING_REQLEFT.value))
        val right = ClusterWarningPolicy.isWarningValueActive(
                currentWarningValue(CarConstants.CAR_IPK_INFO_BSD_LCA_WARNING_REQRIGHT.value))
        evaluateJsIfReady(
                webView,
                "control('bsdLeft', $left); control('bsdRight', $right);"
        )
    }

    /**
     * Per-key onset bookkeeping, feeding both the dismissal lockout and the "newest
     * warning wins" pick in [dismissWarnings]. Must see every telemetry event, including
     * a warning re-arriving at a value the driver already acknowledged.
     */
    private fun trackWarningOnset(key: String, value: String): Boolean {
        val previous = lastWarningValues.put(key, value)
        if (!ClusterWarningPolicy.isWarningValueActive(value)) {
            warningOnsetTimes.remove(key)
            return false
        }
        // A repeat of the same value is the same warning still standing, not a new one.
        // The car re-emits these while they are active, so re-arming the lockout on every
        // emission would keep pushing it into the future and make BACK permanently inert.
        if (previous != value || !warningOnsetTimes.containsKey(key)) {
            warningOnsetTimes[key] = System.currentTimeMillis()
            return true
        }
        return false
    }

    /**
     * The value this projector believes a warning key currently holds.
     *
     * Deliberately NOT ServiceManager.getData(). The telemetry listener hands us the new
     * value directly, and ServiceManager's cache is not guaranteed to have caught up by the
     * time the listener runs — so a warning that had just cleared could still read as active
     * here, leaving the badge latched on with no further event coming to clear it. It also
     * kept dismissal fragile: an acknowledgement recorded from the getData form of a value
     * would stop matching the listener form of the same value, and the warning would come
     * back on its next re-emission.
     *
     * [lastWarningValues] is fed from the live event before the state is recomputed, and
     * seeded from the cache at theme load, so it is both the freshest and the only view the
     * comparisons here are made against.
     */
    private fun currentWarningValue(key: String): String? =
            lastWarningValues[key] ?: ServiceManager.getInstance().getData(key)

    /** Forget every acknowledgement, saved ones included, so standing warnings show again. */
    private fun clearAcknowledgements(reason: String) {
        setBeltHeldByDoorCard(false, reason)
        val cleared = dismissedCards.toList()
        dismissedCards.clear()
        dismissedCardSnapshots.clear()
        // A restore still pending from before the power-on must not bring them back.
        savedDismissals = emptyList()
        dismissalsRestored = true
        persistDismissals()
        logClusterPerfEvent(
                "warning_acks_cleared",
                mapOf("reason" to reason, "cleared" to cleared.joinToString("|").ifEmpty { "none" })
        )
        recomputeWarningState(reason)
    }

    /** Android's boot counter; -1 when unavailable, which restores nothing. */
    private fun currentBootCount(): Int =
            runCatching {
                        android.provider.Settings.Global.getInt(
                                outerContext.contentResolver,
                                android.provider.Settings.Global.BOOT_COUNT,
                                -1
                        )
                    }
                    .getOrDefault(-1)

    /** Save the current acknowledgements, tagged with this boot. */
    private fun persistDismissals() {
        val cards = JSONObject()
        for ((cardId, values) in dismissedCardSnapshots) {
            if (cardId in dismissedCards) cards.put(cardId, JSONObject(values))
        }
        val json =
                JSONObject()
                        .put("bootCount", currentBootCount())
                        .put("elapsedMs", SystemClock.elapsedRealtime())
                        .put("cards", cards)
        preferences
                .edit()
                .putString(SharedPreferencesKeys.CLUSTER_WARNING_DISMISSED_CARDS.key, json.toString())
                .apply()
    }

    /**
     * Bring back acknowledgements made before the app restarted, once per process.
     *
     * Waits until every saved key has a value: right after a restart the car connection may not
     * be up yet, and judging then would read every key as missing and restore nothing for good.
     */
    private fun restoreDismissalsIfDue() {
        if (dismissalsRestored) return
        val saved = savedDismissals ?: loadSavedDismissals().also { savedDismissals = it }
        if (saved.isEmpty() || !savedDismissalsSameBoot) {
            dismissalsRestored = true
            if (saved.isNotEmpty()) logDismissalRestore(saved, emptySet())
            return
        }
        if (saved.any { dismissal -> dismissal.values.keys.any { currentWarningValue(it) == null } }) {
            return
        }
        dismissalsRestored = true
        val restored = ClusterWarningPolicy.dismissalsToRestore(saved, true, ::currentWarningValue)
        for (dismissal in saved) {
            if (dismissal.cardId !in restored) continue
            dismissedCards.add(dismissal.cardId)
            dismissedCardSnapshots[dismissal.cardId] = dismissal.values
        }
        logDismissalRestore(saved, restored)
        // Rewrite, so a card that did not survive is not offered again.
        persistDismissals()
    }

    /** Main thread. True once this projector took (or found taken) ServiceManager's early presses. */
    private var bootPressesClaimed = false

    /**
     * Apply the BACK presses made before the warnings were known (ClusterWarningPolicy.
     * bootPressDismissals), once. Waits for the car's warning values: judging before them
     * would see no cards and drop the presses for good. True when a card was closed.
     */
    private fun replayBootPressesIfDue(reason: String): Boolean {
        if (bootPressesClaimed) return false
        if (currentWarningValue(CarConstants.CAR_BASIC_SEAT_BELT_WARNING.value) == null) return false
        bootPressesClaimed = true
        // Logged even with no presses, so every boot shows the replay ran and what it saw
        // (2026-12-09 17:28: nothing reached the head unit, and the boot left no trace of that).
        val claimed = ServiceManager.getInstance().claimEarlyBackPresses()
        val presses = claimed.orEmpty()
        val nowMs = System.currentTimeMillis()
        val cardsTopFirst =
                unacknowledgedBadgeWarnings().map { ClusterWarningPolicy.cardIdFor(it.first) }.distinct()
        val closed = ClusterWarningPolicy.bootPressDismissals(presses, cardsTopFirst, nowMs)
        val beltCard = ClusterWarningPolicy.cardIdFor(CarConstants.CAR_BASIC_SEAT_BELT_WARNING.value)
        for (cardId in closed) {
            if (cardId == beltCard) setBeltHeldByDoorCard(false, "BOOT_PRESS")
            dismissedCards.add(cardId)
            dismissedCardSnapshots[cardId] =
                    ClusterWarningPolicy.cardKeysFor(cardId).associateWith {
                        currentWarningValue(it) ?: ""
                    }
        }
        if (closed.isNotEmpty()) persistDismissals()
        logClusterPerfEvent(
                "warning_boot_presses_replayed",
                mapOf(
                        "reason" to reason,
                        "presses" to presses.size,
                        "uptimeMs" to SystemClock.elapsedRealtime(),
                        "claimedEarlier" to (claimed == null),
                        "pressAgesMs" to presses.joinToString("/") { (nowMs - it).toString() }.ifEmpty { "none" },
                        "cardsShowing" to cardsTopFirst.joinToString("/").ifEmpty { "none" },
                        "closed" to closed.joinToString("/").ifEmpty { "none" },
                        "alarmList" to alarmListForTrace()
                )
        )
        return closed.isNotEmpty()
    }

    private fun loadSavedDismissals(): List<ClusterWarningPolicy.SavedDismissal> {
        val raw =
                preferences.getString(SharedPreferencesKeys.CLUSTER_WARNING_DISMISSED_CARDS.key, null)
                        ?: return emptyList()
        return runCatching {
                    val json = JSONObject(raw)
                    savedDismissalsSameBoot =
                            ClusterWarningPolicy.isSameBoot(
                                    json.optInt("bootCount", -1),
                                    json.optLong("elapsedMs", Long.MAX_VALUE),
                                    currentBootCount(),
                                    SystemClock.elapsedRealtime()
                            )
                    val cards = json.optJSONObject("cards") ?: JSONObject()
                    cards.keys().asSequence().map { cardId ->
                        val values = cards.getJSONObject(cardId)
                        ClusterWarningPolicy.SavedDismissal(
                                cardId,
                                values.keys().asSequence().associateWith { values.getString(it) }
                        )
                    }.toList()
                }
                .getOrElse {
                    Log.w(TAG, "Saved warning dismissals unreadable; ignoring", it)
                    emptyList()
                }
    }

    private fun logDismissalRestore(
            saved: List<ClusterWarningPolicy.SavedDismissal>,
            restored: Set<String>
    ) {
        logClusterPerfEvent(
                "warning_dismissals_restored",
                mapOf(
                        "saved" to saved.joinToString("|") { it.cardId },
                        "restored" to restored.joinToString("|").ifEmpty { "none" },
                        "sameBoot" to savedDismissalsSameBoot
                )
        )
    }

    /** The lamp is lit now, or was within ClusterWarningPolicy.LAMP_OFF_LATCH_MS. */
    private fun isLampLit(lamp: String): Boolean =
            ClusterWarningPolicy.lampLitOrBeltHeld(lamp, beltHeldByDoorCard) {
                ClusterWarningPolicy.isLampLitWithLatch(
                        currentWarningValue(it),
                        lampLastLitAt[it],
                        SystemClock.elapsedRealtime()
                )
            }

    /** See ClusterWarningPolicy.doorHoldsBeltOnCard. */
    @Volatile private var beltHeldByDoorCard = false

    private fun setBeltHeldByDoorCard(held: Boolean, reason: String) {
        if (beltHeldByDoorCard == held) return
        beltHeldByDoorCard = held
        logClusterPerfEvent("warning_belt_hold", mapOf("held" to held, "reason" to reason))
    }

    /** Last alarm-list value traced, so the car re-emitting an unchanged list logs nothing. */
    @Volatile private var lastTracedAlarmList: String? = null
    @Volatile private var lastAlarmListForRefuel: String? = null
    /** The refuel INFO holds the warning state up (RefuelReadyAlert). Main thread. */
    private var refuelInfoActive = false
    /** What the theme's label shows: RefuelReadyAlert.KIND_WARN or KIND_INFO. */
    private var warningKind = RefuelReadyAlert.KIND_WARN
    /** Reads the unlock percentage while the refuel INFO is up; null otherwise. */
    private var refuelInfoJob: Job? = null
    /** Looks for a tank release just after a car card appears; null otherwise. */
    private var refuelWatchJob: Job? = null

    /**
     * The list as it stands before the car changes it. The car pushes the list only on a change,
     * so without this the first fuel-door press after a start was taken as the baseline and
     * missed: no INFO, and the side camera stayed over the car's popup (2026-12-14 18:26).
     */
    private fun seedAlarmListForRefuel() {
        if (lastAlarmListForRefuel != null) return
        lastAlarmListForRefuel = ServiceManager.getInstance()
                .getData(CarConstants.CAR_IPK_SETTING_ALARM_HIS_INFO_LIST.value)
                ?.takeIf { it.isNotBlank() }
    }

    /**
     * Raises the INFO, then reads the unlock percentage every [RefuelReadyAlert.POLL_MS] until
     * [RefuelReadyAlert.decide] says the car's popup has closed. Polling runs only for these few
     * seconds, never in the background.
     */
    private fun startRefuelInfo() {
        refuelInfoActive = true
        refuelInfoJob?.cancel()
        logClusterPerfEvent("refuel_ready_info", mapOf("action" to "show"))
        recomputeWarningState("REFUEL_INFO")
        refuelInfoJob =
                scope.launch(Dispatchers.IO) {
                    val startedAt = SystemClock.elapsedRealtime()
                    var unlockedAt: Long? = null
                    var anyReading = false
                    while (isActive) {
                        val percent =
                                RefuelReadyAlert.parsePercent(
                                        vehiclePropertyReader.readPropertyAsString(
                                                RefuelReadyAlert.UNLOCK_PERCENT_PROPERTY_ID
                                        )
                                )
                        val now = SystemClock.elapsedRealtime()
                        if (percent != null) anyReading = true
                        if (unlockedAt == null && percent != null && percent >= 100) {
                            unlockedAt = now
                            logClusterPerfEvent(
                                    "refuel_ready_info",
                                    mapOf("action" to "unlocked", "afterMs" to (now - startedAt))
                            )
                        }
                        if (RefuelReadyAlert.decide(now - startedAt, unlockedAt?.let { now - it }, anyReading)) {
                            val reason =
                                    when {
                                        unlockedAt != null -> "REFUEL_UNLOCKED"
                                        anyReading -> "REFUEL_INFO_MAX"
                                        else -> "REFUEL_INFO_NO_READING"
                                    }
                            // The car's popup is already gone by now: no extra hold-off.
                            withContext(Dispatchers.Main.immediate) {
                                stopRefuelInfo(reason, immediate = true)
                            }
                            break
                        }
                        delay(RefuelReadyAlert.POLL_MS)
                    }
                }
    }

    /**
     * The alarm list names the fuel-door popup only on the first press of a trip (it is a history).
     * The unlock percentage climbs on every press, within about 1 s of the car's card, so a card
     * that comes with a climbing percentage is that popup. The car clearing its card ends the INFO.
     */
    private fun watchCarCardForRefuel() {
        refuelWatchJob?.cancel()
        refuelWatchJob = null
        when (CarWarningCard.badge) {
            null -> return
            false -> {
                stopRefuelInfo("CAR_CARD_CLEARED", immediate = true)
                return
            }
            true -> if (refuelInfoActive) return
        }
        refuelWatchJob =
                scope.launch(Dispatchers.IO) {
                    val startedAt = SystemClock.elapsedRealtime()
                    var previous: Int? = null
                    while (isActive &&
                            SystemClock.elapsedRealtime() - startedAt < RefuelReadyAlert.WATCH_MS) {
                        val percent =
                                RefuelReadyAlert.parsePercent(
                                        vehiclePropertyReader.readPropertyAsString(
                                                RefuelReadyAlert.UNLOCK_PERCENT_PROPERTY_ID
                                        )
                                )
                        if (RefuelReadyAlert.isReleasing(previous, percent)) {
                            logClusterPerfEvent(
                                    "refuel_ready_info",
                                    mapOf(
                                            "action" to "release_seen",
                                            "percent" to (percent ?: -1),
                                            "afterMs" to (SystemClock.elapsedRealtime() - startedAt)
                                    )
                            )
                            withContext(Dispatchers.Main.immediate) {
                                if (CarWarningCard.badge == true && !refuelInfoActive) startRefuelInfo()
                            }
                            break
                        }
                        previous = percent ?: previous
                        delay(RefuelReadyAlert.WATCH_POLL_MS)
                    }
                }
    }

    private fun stopRefuelInfo(reason: String, immediate: Boolean) {
        if (!refuelInfoActive) return
        refuelInfoActive = false
        refuelInfoJob?.cancel()
        refuelInfoJob = null
        logClusterPerfEvent("refuel_ready_info", mapOf("action" to "hide", "reason" to reason))
        recomputeWarningState(reason, immediate)
    }

    /**
     * The car's alarm list for a trace line. Live, not a first-read snapshot: the key is in
     * ServiceManager.DEFAULT_KEYS, so every change the car pushes refreshes the cache this reads.
     */
    private fun alarmListForTrace(): String =
            ServiceManager.getInstance()
                    .getData(CarConstants.CAR_IPK_SETTING_ALARM_HIS_INFO_LIST.value)
                    ?.take(ALARM_LIST_TRACE_MAX_CHARS)
                    ?: "null"

    /** Warnings the driver can currently see and has not acknowledged, newest first. */
    private fun unacknowledgedBadgeWarnings(): List<Pair<String, String>> {
        return monitoredWarningKeys
                .mapNotNull { key -> currentWarningValue(key)?.let { key to it } }
                .filter { (key, value) ->
                    ClusterWarningPolicy.raisesWarningBadge(key, value, ::isLampLit) &&
                            ClusterWarningPolicy.cardIdFor(key) !in dismissedCards
                }
                .sortedByDescending { (key, _) -> warningOnsetTimes[key] ?: 0L }
    }

    /**
     * Keep [warningCardTopSince] aligned with the card the driver would dismiss next.
     * Called from [recomputeWarningState] so door-clear (badge stays up on seatbelt) still
     * re-arms the 2.5s lockout when seatbelt becomes top.
     */
    private fun refreshWarningCardTopAnchor(nowMs: Long = System.currentTimeMillis()) {
        val showing = unacknowledgedBadgeWarnings()
        val showingCardIds =
                showing.map { ClusterWarningPolicy.cardIdFor(it.first) }.toSet()
        warningCardTopSince.keys.retainAll(showingCardIds)
        topRevealedByDismiss.retainAll(showingCardIds)

        val topId = showing.firstOrNull()?.let { ClusterWarningPolicy.cardIdFor(it.first) }
        if (topId != lastTopWarningCardId) {
            if (topId != null) {
                warningCardTopSince[topId] = nowMs
                // The card above left because the driver closed it (still acknowledged), not
                // because its condition cleared: the car keeps this card's original cooldown.
                val previousTop = lastTopWarningCardId
                if (previousTop != null && previousTop in dismissedCards) {
                    topRevealedByDismiss.add(topId)
                } else {
                    topRevealedByDismiss.remove(topId)
                }
                logClusterPerfEvent(
                        "warning_card_became_top",
                        mapOf(
                                "card" to topId,
                                "previousTop" to (lastTopWarningCardId ?: "none"),
                                "revealedByDismiss" to (topId in topRevealedByDismiss),
                                "cardsShowing" to showingCardIds.size
                        )
                )
            }
            lastTopWarningCardId = topId
        }
    }

    /** True while any key behind [cardId] still reports an active value. */
    private fun isCardConditionStanding(cardId: String): Boolean =
            ClusterWarningPolicy.cardKeysFor(cardId).any { key ->
                ClusterWarningPolicy.raisesWarningBadge(key, currentWarningValue(key), ::isLampLit)
            }

    /** Tank size for the theme, which turns the fuel percentage into litres like the dashboard card. */
    private fun fuelTankLiters(): String =
            br.com.redesurftank.havalshisuku.utils.FuelTankConfigStore.get(preferences).capacityLiters.toString()

    private fun getClusterFuelDisplayUnit(): String {
        val unit =
                preferences.getString(
                        SharedPreferencesKeys.CLUSTER_FUEL_DISPLAY_UNIT.key,
                        "liters"
                ) ?: "liters"
        return if (unit == "percent") "percent" else "liters"
    }

    private fun getHideSpeedometerOnMaps(): Boolean {
        return preferences.getBoolean(
                SharedPreferencesKeys.CLUSTER_HIDE_SPEEDOMETER_ON_MAPS.key,
                false
        )
    }

    private fun getV2TripInfo(): Boolean {
        return preferences.getBoolean(SharedPreferencesKeys.CLUSTER_V2_TRIP_INFO.key, false)
    }

    private fun isSportThemeActive(): Boolean {
        val theme = getActiveCustomThemeName()
        return theme.equals("SportRed", ignoreCase = true) ||
                theme.equals("SportRedLite", ignoreCase = true)
    }

    private fun wantsVectorMedia() =
        getActiveCustomThemeName().equals("VectorGT", ignoreCase = true) &&
            subscribedKeys.contains("app.media.title")

    private var vectorArtworkSource: java.lang.ref.WeakReference<Bitmap>? = null
    private var vectorArtwork = ""

    // Encode artwork once per bitmap, off the main thread. The media poll
    // publishes it alongside track data, with no extra timer or URI fetch.
    private fun vectorMediaArtwork(source: Bitmap?): String {
        if (source == null) {
            vectorArtworkSource = null
            vectorArtwork = ""
            return ""
        }
        if (source === vectorArtworkSource?.get()) return vectorArtwork
        vectorArtworkSource = java.lang.ref.WeakReference(source)
        vectorArtwork = ""
        if (source.isRecycled || source.config == Bitmap.Config.HARDWARE) return ""
        scope.launch {
            val encoded = kotlinx.coroutines.withContext(Dispatchers.Default) {
                runCatching {
                    val size = minOf(source.width, source.height)
                    val x = (source.width - size) / 2
                    val y = (source.height - size) / 2
                    val thumbnail = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                    try {
                        android.graphics.Canvas(thumbnail).drawBitmap(source,
                            android.graphics.Rect(x, y, x + size, y + size),
                            android.graphics.Rect(0, 0, 96, 96),
                            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                        val bytes = java.io.ByteArrayOutputStream()
                        if (thumbnail.compress(Bitmap.CompressFormat.JPEG, 78, bytes) && bytes.size() <= 16384) {
                            android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP)
                        } else ""
                    } finally {
                        thumbnail.recycle()
                    }
                }.getOrDefault("")
            }
            if (vectorArtworkSource?.get() === source) {
                vectorArtwork = encoded
            }
        }
        return ""
    }

    // Reuse the bottom bar session and its millisecond clock.
    private fun publishVectorMedia() {
        val bridge = themeBridge ?: return
        fun send(key: String, value: String) {
            if (key in subscribedKeys && vectorMedia[key] != value) {
                vectorMedia[key] = value
                bridge.pushOnDataChanged(key, value)
            }
        }
        if ("app.phone.state" in subscribedKeys) {
            val call = PhoneCallSnapshot.current()
            val seconds = call?.startElapsedMs?.let {
                (android.os.SystemClock.elapsedRealtime() - it).coerceAtLeast(0) / 1000
            }
            send("app.phone.caller_name", call?.name.orEmpty())
            send("app.phone.caller_number", call?.number.orEmpty())
            send("app.phone.call_duration", seconds?.toString().orEmpty())
            send("app.phone.caller_photo", call?.photo.orEmpty())
            send("app.phone.can_hangup", (call?.hangup != null).toString())
            displayedCall = call?.takeIf { it.hangup != null }?.let { java.lang.ref.WeakReference(it) }
            send("app.phone.state", call?.state.orEmpty())
        }
        // The bottom bar holds no title for Android Auto: its media monitor is off on purpose.
        val aa = AndroidAutoMediaInfo.shared.track.takeIf {
            AndroidAutoMediaInfo.shouldUse(it, BottomBarState.mediaPackageName,
                BottomBarState.mediaTitle, BottomBarState.mediaIsPlaying)
        }
        val title = aa?.title ?: BottomBarState.mediaTitle.orEmpty()
        val playing = aa?.playing ?: BottomBarState.mediaIsPlaying
        val duration = aa?.durationMs ?: BottomBarState.mediaDurationMs.coerceAtLeast(0L)
        val position = if (aa == null) calculateCurrentMediaElapsedMs(duration, playing)
            else AndroidAutoMediaInfo.elapsed(aa.elapsedMs, aa.updatedAtMs, duration, playing,
                android.os.SystemClock.elapsedRealtime())
        send("app.media.title", title)
        if ("app.media.artwork" in subscribedKeys) {
            send("app.media.artwork", if (title.isBlank()) "" else
                vectorMediaArtwork(if (aa != null) aa.artwork else BottomBarState.mediaArtwork))
        }
        send("app.media.artist", aa?.artist ?: BottomBarState.mediaArtist.orEmpty())
        send("app.media.album", aa?.album ?: BottomBarState.mediaAlbum.orEmpty())
        send("app.media.state", if (playing) "playing" else "paused")
        send("app.media.duration", duration.toString())
        send("app.media.position", position.toString())
    }

    private var displayedCall: java.lang.ref.WeakReference<PhoneCallSnapshot>? = null

    // Never queue a destructive command during reload or accept one from a JS bridge.
    private fun checkVectorHangup(key: br.com.redesurftank.havalshisuku.models.ClusterKey) {
        val view = webView ?: return
        val call = displayedCall?.get() ?: return
        val action = call.hangup ?: return
        fun eligible() = currentCard == 3 && !isWarningActive && isShowing && view.isShown &&
            webView === view && webViewsLoaded[view] == true && "app.phone.can_hangup" in subscribedKeys &&
            getActiveCustomThemeName().equals("VectorGT", ignoreCase = true) &&
            PhoneCallSnapshot.current() === call
        if (!eligible()) return
        val pressed = android.os.SystemClock.elapsedRealtime()
        // Older VectorGT packages use a long OK press.
        val script = "window.VectorServices && " +
            "(window.VectorServices.hangupKey || 'ENTER_LONG') === '${key.name}' && " +
            "window.VectorServices.canHangUp('${key.name}')"
        view.evaluateJavascript(script, { result ->
            if (result == "true" && android.os.SystemClock.elapsedRealtime() - pressed < 750 &&
                    displayedCall?.get() === call && eligible()) {
                displayedCall = null
                runCatching { action() }
            }
        })
    }

    private fun syncVectorMapGlass() {
        AaClusterVideoHost.setSoftSides(isShowing && activeThemeMetadata?.softMapSides == true)
        AaClusterVideoHost.setSideFrost(
            isShowing && getActiveCustomThemeName().equals("VectorGT", ignoreCase = true) &&
                br.com.redesurftank.havalshisuku.diagnostics.PerfSwitches.frost(),
            route = br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController.isNavigationActive() &&
                tbtHostCard.isEnabled()
        )
    }

    private fun restartMediaPolling() {
        syncVectorMapGlass()
        handler.removeCallbacks(mediaRunnable)
        vectorMedia.clear()
        if (wantsVectorMedia() && "app.phone.state" in subscribedKeys) {
            CarPhoneCallMonitor.acquire(this, App.getContext())
        } else CarPhoneCallMonitor.release(this)
        if (isSportThemeActive() || wantsVectorMedia()) handler.post(mediaRunnable)
    }

    private fun updateSportFeaturePolling() {
        restartMediaPolling()
        if (isSportThemeActive()) {
            startTsrPolling()
        } else {
            tsrJob?.cancel()
            tsrJob = null
            lastTsrPayload = null
            artworkEncodingJob?.cancel()
            artworkEncodingJob = null
            nowPlayingResyncPending = true
        }
        if (shouldPollTpms()) startTpmsPolling() else stopTpmsPolling()
    }

    private fun startTsrPolling() {
        if (tsrJob?.isActive == true) return
        tsrJob =
                scope.launch(Dispatchers.IO) {
                    while (isActive) {
                        val directPayload =
                                VehiclePropertyReader.normalizeSpeedLimit(
                                        vehiclePropertyReader.readPropertyAsString(
                                                VehiclePropertyReader.TSR_SPEED_LIMIT_PROPERTY_ID
                                        )
                                )
                        val payload =
                                if (isTsrExplicitlyInactive()) null
                                else directPayload
                        withContext(Dispatchers.Main.immediate) {
                            if (isSportThemeActive()) {
                                publishSpeedLimit(payload)
                            }
                        }
                        delay(1500L)
                    }
                }
    }

    private fun publishSpeedLimit(speedLimit: String?) {
        val payload = speedLimit ?: ""
        publishTsrVisibility(payload.isNotEmpty() && !isTsrExplicitlyInactive())
        if (lastTsrPayload == payload) return
        lastTsrPayload = payload
        evaluateJsIfReady(webView, controlStringJs("speedLimit", payload))
    }

    private fun publishTsrVisibility(active: Boolean) {
        val activeValue = if (active) "1" else "0"
        evaluateJsIfReady(webView, "control('speedLimitActive', '$activeValue')")
        evaluateJsIfReady(
                webView,
                """
                (function(){
                  var root=document.documentElement;
                  if(!root){return;}
                  var style=document.getElementById('haval-tsr-visibility-style');
                  if(!style){
                    style=document.createElement('style');
                    style.id='haval-tsr-visibility-style';
                    style.textContent='.haval-tsr-inactive .dashboard-sport-tsr-overlay,.haval-tsr-inactive .g20-v2-simulated-tsr{display:none!important}';
                    (document.head||root).appendChild(style);
                  }
                  root.classList.toggle('haval-tsr-inactive',${!active});
                })()
                """.trimIndent().replace("\n", " ")
        )
    }

    private fun normalizeSpeedLimitActive(value: String?): String {
        return when (value?.trim()?.lowercase(Locale.ROOT)) {
            "1", "true", "on", "active" -> "1"
            else -> "0"
        }
    }

    private fun isTsrExplicitlyInactive(): Boolean {
        val rawStatus =
                ServiceManager.getInstance()
                        .getData(CarConstants.CAR_MAP_TSR_NAV_SPEED_LIMIT_SIGN_STATUS.value)
                        ?: return false
        return normalizeSpeedLimitActive(rawStatus) == "0"
    }

    private fun startTpmsPolling() {
        if (tpmsJob?.isActive == true || !shouldPollTpms()) return
        tpmsJob =
                scope.launch(Dispatchers.IO) {
                    while (isActive && shouldPollTpms()) {
                        val legacySportTpms = getV2TripInfo() && isSportThemeActive()
                        val pressures =
                                VehiclePropertyReader.TPMS_PRESSURE_PROPERTY_IDS.joinToString(",") {
                                    vehiclePropertyReader.readPropertyAsString(it).orEmpty()
                                }
                        val temperatures =
                                if (legacySportTpms) {
                                    VehiclePropertyReader.TPMS_TEMPERATURE_PROPERTY_IDS.joinToString(",") {
                                        vehiclePropertyReader.readPropertyAsString(it).orEmpty()
                                    }
                                } else {
                                    lastTpmsTemperatures.orEmpty()
                                }
                        if (
                                pressures != lastTpmsPressures ||
                                        temperatures != lastTpmsTemperatures
                        ) {
                            lastTpmsPressures = pressures
                            lastTpmsTemperatures = temperatures
                            withContext(Dispatchers.Main.immediate) {
                                publishContractTpmsPressures(pressures)
                                if (legacySportTpms) {
                                    evaluateJsIfReady(
                                            webView,
                                            controlStringJs("tirePressures", pressures)
                                    )
                                    evaluateJsIfReady(
                                            webView,
                                            controlStringJs("tireTemperatures", temperatures)
                                    )
                                }
                            }
                        }
                        delay(5000L)
                    }
                }
    }

    private fun stopTpmsPolling() {
        tpmsJob?.cancel()
        tpmsJob = null
        lastTpmsPressures = null
        lastTpmsTemperatures = null
    }

    private fun shouldPollTpms(): Boolean {
        return (getV2TripInfo() && isSportThemeActive()) ||
            ThemeTelemetryKeys.tirePressureKeys.any(::hasThemeSubscription)
    }

    private fun publishContractTpmsPressures(payload: String) {
        val bridge = themeBridge ?: return
        ThemeTelemetryKeys.tirePressureKeys.forEach { key ->
            if (hasThemeSubscription(key)) {
                bridge.pushOnDataChanged(
                    key,
                    ThemeTelemetryKeys.tirePressureValue(payload, key).orEmpty()
                )
            }
        }
    }

    private fun publishNowPlayingState() {
        val playing = BottomBarState.mediaIsPlaying
        val title =
                BottomBarState.mediaTitle
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        .orEmpty()
        val artwork = BottomBarState.mediaArtwork?.takeIf { title.isNotEmpty() }
        val durationMs = BottomBarState.mediaDurationMs.coerceAtLeast(0L)
        val elapsedMs = calculateCurrentMediaElapsedMs(durationMs, playing)
        val force = nowPlayingResyncPending
        nowPlayingResyncPending = false

        if (force || title != lastNowPlayingTitle) {
            lastNowPlayingTitle = title
            evaluateJsIfReady(webView, controlStringJs("nowPlayingTitle", title))
        }
        if (force || artwork !== lastNowPlayingArtwork) {
            lastNowPlayingArtwork = artwork
            artworkEncodingJob?.cancel()
            artworkEncodingJob = null
            if (artwork == null) {
                evaluateJsIfReady(webView, controlStringJs("nowPlayingArt", ""))
            } else {
                artworkEncodingJob =
                        scope.launch(Dispatchers.Default) {
                            val encoded = encodeArtwork(artwork)
                            withContext(Dispatchers.Main.immediate) {
                                if (isSportThemeActive() && artwork === lastNowPlayingArtwork) {
                                    evaluateJsIfReady(
                                            webView,
                                            controlStringJs("nowPlayingArt", encoded)
                                    )
                                }
                            }
                        }
            }
        }
        if (force || durationMs != lastNowPlayingDurationMs) {
            lastNowPlayingDurationMs = durationMs
            evaluateJsIfReady(webView, "control('nowPlayingDurationMs', $durationMs)")
        }
        if (force || elapsedMs != lastNowPlayingElapsedMs) {
            lastNowPlayingElapsedMs = elapsedMs
            evaluateJsIfReady(webView, "control('nowPlayingElapsedMs', $elapsedMs)")
        }
        if (force || playing != lastNowPlayingState) {
            lastNowPlayingState = playing
            evaluateJsIfReady(webView, "control('nowPlayingPlaying', $playing)")
        }
    }

    private fun calculateCurrentMediaElapsedMs(durationMs: Long, playing: Boolean): Long {
        var elapsedMs = BottomBarState.mediaElapsedMs.coerceAtLeast(0L)
        val updatedAtMs = BottomBarState.mediaProgressUpdatedAtMs
        if (playing && updatedAtMs > 0L) {
            val now = SystemClock.elapsedRealtime()
            if (now >= updatedAtMs) {
                elapsedMs += now - updatedAtMs
            }
        }
        return if (durationMs > 0L) elapsedMs.coerceIn(0L, durationMs) else elapsedMs
    }

    private fun encodeArtwork(source: Bitmap): String {
        var encodedBitmap = source
        var createdScaledBitmap = false
        return try {
            if (source.width > 320 || source.height > 320) {
                val scale = minOf(320f / source.width, 320f / source.height)
                encodedBitmap =
                        Bitmap.createScaledBitmap(
                                source,
                                (source.width * scale).toInt().coerceAtLeast(1),
                                (source.height * scale).toInt().coerceAtLeast(1),
                                true
                        )
                createdScaledBitmap = encodedBitmap !== source
            }
            ByteArrayOutputStream().use { output ->
                if (!encodedBitmap.compress(Bitmap.CompressFormat.JPEG, 80, output)) {
                    return ""
                }
                "data:image/jpeg;base64," +
                        Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            }
        } catch (_: Throwable) {
            ""
        } finally {
            if (createdScaledBitmap) {
                encodedBitmap.recycle()
            }
        }
    }

    private fun batchEvaluateJs(view: WebView?, updates: Map<String, String>) {
        if (view == null || updates.isEmpty()) return
        val jsBuilder = StringBuilder("(function(){")
        updates.forEach { (key, value) ->
            val formattedValue =
                    if (value == "true" ||
                                    value == "false" ||
                                    value == "null" ||
                                    value.toDoubleOrNull() != null
                    )
                            value
                    else JSONObject.quote(value)
            jsBuilder.append("control(${JSONObject.quote(key)}, $formattedValue);")
        }
        jsBuilder.append("})()")
        evaluateJsIfReady(view, jsBuilder.toString())
    }

    private fun batchEvaluateLegacyControlStrings(view: WebView?, updates: Map<String, String>) {
        if (view == null || updates.isEmpty()) return
        val jsBuilder = StringBuilder("(function(){")
        updates.forEach { (key, value) ->
            jsBuilder.append(
                "control(${JSONObject.quote(key)}, ${JSONObject.quote(value)});"
            )
        }
        jsBuilder.append("})()")
        evaluateJsIfReady(view, jsBuilder.toString())
    }

    private fun controlStringJs(key: String, value: String): String {
        return "control(${JSONObject.quote(key)}, ${JSONObject.quote(value)})"
    }

    private fun updateVirtualClusterVisibility(
            carPlayInDash: Boolean = isCarPlayInDash(),
            projectionMirrorInDash: Boolean = isProjectionMirrorInDash(),
            reason: String = "UPDATE_VIRTUAL_CLUSTER_VISIBILITY",
            projectionPreparingD3: Boolean = isProjectionPreparingD3(),
            forceNativeMaskRefresh: Boolean = false
    ) {
        val clusterEnabled = VirtualClusterPreferences.isEnabled(preferences)
        if (!clusterEnabled) {
            applyProjectorViewVisibility(false, false)
            updateNativeMaskViews()
            lastAppInDashJsKey = null
            evaluateJsIfReady(webView, "control('clusterEnabled', false)")
            return
        }
        val projectorVisible =
                shouldShowProjector() && isCarScreenReady()
        var isLeftCovered = false
        var isRightCovered = false

        // NOTE ON ORDERING: everything down to the appInDash push below is cheap
        // (prefs + one cached `am stack list`). The Android Auto probe further
        // down is not — it fans out into several stack queries and only feeds the
        // overlay-bypass decision, never appInDash. This whole method runs on the
        // UI thread via ensureUi{}, which is the same thread that paints the theme
        // WebView, so doing the expensive probe first made the theme wait seconds
        // to learn that an app had left the cluster. Compute coverage and tell the
        // theme first; do the projection/overlay bookkeeping afterwards.
        if (projectionMirrorInDash || projectionPreparingD3 || isClusterMapInDash()) {
            isLeftCovered = true
            isRightCovered = true
        }

        // Always include display 3 when resolving the native-mask hole so a stale
        // isAnyAppOnDisplay3 flag cannot leave the app buried under d3_mask. Configs
        // without a live task on D3 still yield no hole (filtered below).
        val displayIdsToInspect =
                buildSet {
                    if (isAnyAppOnDisplay1) add(1)
                    add(3)
                }
        val configs =
                getManagedSecondaryDisplayConfigs(
                        displayIdsToInspect,
                        requireKnownActive = false
                )
        val tasksByPackage =
                if (configs.isEmpty()) {
                    emptyMap()
                } else {
                    br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                            .findFirstTasksForPackages(configs.map { it.packageName })
                }

        var appRectOnDisplay3: android.graphics.Rect? = null

        for (displayId in listOf(1, 3)) {
            val res =
                    br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                            .getDisplayResolution(displayId)
            val fullWidth = res.first
            if (fullWidth <= 0) continue

            val appsOnDisplay =
                    configs.filter { config ->
                        val task = tasksByPackage[config.packageName]
                        task != null && task.displayId == displayId
                    }

            for (app in appsOnDisplay) {
                val task = tasksByPackage[app.packageName]
                val liveBounds = task?.bounds
                val bounds =
                        if (liveBounds != null && liveBounds.size >= 4) {
                            liveBounds
                        } else {
                            br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                                    .getEffectiveBounds(app)
                        }
                val baseX = bounds[0]
                val baseY = bounds[1]
                val baseRight = bounds[2]
                val baseBottom = bounds[3]
                val baseWidth = baseRight - baseX

                if (baseX <= (fullWidth * 0.1f).toInt()) {
                    isLeftCovered = true
                }

                val actualWidth =
                        if (displayId == 3 &&
                                        (!isWarningDismissed &&
                                                (currentCard == ClusterCardIds.NATIVE_CARD ||
                                                        isWarningActive))
                        ) {
                            (fullWidth * 0.7f).toInt() - baseX
                        } else {
                            baseWidth
                        }

                if (baseX + actualWidth >= (fullWidth * 0.7f).toInt()) {
                    isRightCovered = true
                }

                if (displayId == 3) {
                    // Same clamp syncSecondaryDisplayApps() applies, so the hole matches the
                    // window that was actually resized rather than the unsqueezed request.
                    val appliedWidth =
                            kotlin.math.max(100, kotlin.math.min(baseWidth, actualWidth))
                    val rect =
                            android.graphics.Rect(
                                    baseX,
                                    baseY,
                                    baseX + appliedWidth,
                                    baseBottom
                            )
                    appRectOnDisplay3 =
                            appRectOnDisplay3?.apply { union(rect) } ?: rect
                }
            }
        }

        // AA/CarPlay projections are intentionally excluded from managed secondary configs
        // (resize/sync paths), but they still need a native-mask hole on D3 — otherwise the
        // opaque d3_mask wallpaper stays on top of the projection. The AA cluster map does
        // not: it is drawn above the masks inside this window (AaClusterVideoHost).
        if (appRectOnDisplay3 == null) {
            val projectionHole = resolveProjectionDisplay3AppRect()
            if (projectionHole != null) {
                appRectOnDisplay3 = projectionHole
                isLeftCovered = true
                isRightCovered = true
            }
        }

        val rectChanged = appRectOnDisplay3 != display3AppRect
        if (rectChanged) {
            display3AppRect = appRectOnDisplay3?.let { android.graphics.Rect(it) }
        }
        if (rectChanged || forceNativeMaskRefresh) {
            Log.w(
                    TAG,
                    "display3AppRect hole update reason=$reason rect=$display3AppRect " +
                            "force=$forceNativeMaskRefresh"
            )
            updateNativeMaskViews()
        }

        val appInDashValue =
                when {
                    isLeftCovered && isRightCovered -> "true"
                    isLeftCovered -> "'left'"
                    isRightCovered -> "'right'"
                    else -> "false"
                }

        val clusterBackground = isClusterBackgroundApplied()
        val visibilityJsKey =
                "clusterEnabled=$clusterEnabled|clusterBackground=$clusterBackground|appInDash=$appInDashValue"
        if (visibilityJsKey != lastAppInDashJsKey) {
            lastAppInDashJsKey = visibilityJsKey
            evaluateJsIfReady(
                    webView,
                    "(function(){control('clusterEnabled', $clusterEnabled);control('clusterBackground', $clusterBackground);control('appInDash', $appInDashValue);})()"
            )
        }

        // Deferred until after the theme has been told: the AA probe is the
        // expensive part of this method and nothing above depends on it.
        val androidAutoInDash =
                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                        .isAndroidAutoOnDisplay(3)
        val overlayBypassActive =
                isProjectionOverlayBypassActive(carPlayInDash, androidAutoInDash)

        logProjectionVisibility(
                reason,
                carPlayInDash,
                projectionMirrorInDash,
                projectionPreparingD3,
                clusterEnabled,
                projectorVisible,
                overlayBypassActive
        )

        applyProjectionOverlayBypass(overlayBypassActive)
        applyProjectorViewVisibility(
                projectorVisible,
                overlayBypassActive,
                carPlayInDash || projectionMirrorInDash || projectionPreparingD3 || isClusterMapInDash()
        )

        pushProjectionStateToWebView(carPlayInDash, projectionMirrorInDash, projectionPreparingD3)
    }

    private fun logProjectionVisibility(
            reason: String,
            carPlayInDash: Boolean,
            projectionMirrorInDash: Boolean,
            projectionPreparingD3: Boolean,
            clusterEnabled: Boolean,
            projectorVisible: Boolean,
            overlayBypassActive: Boolean
    ) {
        val snapshot =
                "carPlayInDash=$carPlayInDash projectionMirrorInDash=$projectionMirrorInDash projectionPreparingD3=$projectionPreparingD3 " +
                        "cardId=$currentCard clusterEnabled=$clusterEnabled projectorVisible=$projectorVisible " +
                        "overlayBypass=$overlayBypassActive anyD3=$isAnyAppOnDisplay3 anyD1=$isAnyAppOnDisplay1"
        if (snapshot != lastProjectionVisibilityLog ||
                        reason == "ON_CREATE" ||
                        reason == "WEBVIEW_PAGE_FINISHED" ||
                        reason == "CLUSTER_CARD_CHANGED"
        ) {
            Log.w(TAG, "[$reason] Projection visibility: $snapshot")
            lastProjectionVisibilityLog = snapshot
        }
    }

    private fun scheduleProjectionDomDiagnostic(reason: String) {
        val view = webView ?: return
        if (!webViewsLoaded.getOrDefault(view, false)) return

        val now = SystemClock.uptimeMillis()
        if (now - lastProjectionDomDiagnosticAt < 1_500L) return
        lastProjectionDomDiagnosticAt = now

        handler.postDelayed(
                {
                    val js =
                            """
                            (function(){
                              try {
                                if (window.__havalProjectionDebug) {
                                  return JSON.stringify(window.__havalProjectionDebug());
                                }
                                var app = document.getElementById('app');
                                var menu = document.querySelector('.dashboard-menu-container');
                                return JSON.stringify({
                                  debugHook: false,
                                  appClass: app ? app.className : null,
                                  menuDisplay: menu ? getComputedStyle(menu).display : null,
                                  menuVisibility: menu ? getComputedStyle(menu).visibility : null,
                                  menuOpacity: menu ? getComputedStyle(menu).opacity : null
                                });
                              } catch (e) {
                                return 'error:' + e.message;
                              }
                            })()
                            """.trimIndent()
                    view.evaluateJavascript(js) { result ->
                        Log.w(TAG, "[$reason] Projection DOM: $result")
                    }
                },
                250L
        )
    }

    private fun syncSecondaryDisplayApps(displayId: Int) {
        if (!hasManagedSecondaryDisplayWork(displayId)) return

        val res =
                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.getDisplayResolution(
                        displayId
                )
        val fullWidth = res.first
        if (fullWidth <= 0) return

        val configs = getManagedSecondaryDisplayConfigs(setOf(displayId))
        val tasksByPackage =
                br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
                        .findFirstTasksForPackages(configs.map { it.packageName })
        val appsOnDisplay =
                configs.filter { config -> tasksByPackage[config.packageName]?.displayId == displayId }

        for (app in appsOnDisplay) {
            val bounds =
                    br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.getEffectiveBounds(
                            app
                    )
            val baseX = bounds[0]
            val baseY = bounds[1]
            val baseWidth = bounds[2] - bounds[0]
            val baseHeight = bounds[3] - bounds[1]

            val targetWidth =
                    if (displayId == 3 &&
                                    (!isWarningDismissed &&
                                            (currentCard == ClusterCardIds.NATIVE_CARD ||
                                                    isWarningActive))
                    ) {
                        val calculated = (fullWidth * 0.7f).toInt() - baseX
                        kotlin.math.max(100, kotlin.math.min(baseWidth, calculated))
                    } else {
                        baseWidth
                    }

            val targetConfig =
                    app.copy(
                            x = baseX,
                            y = baseY,
                            width = targetWidth,
                            height = baseHeight,
                            displayId = displayId
                    )
            val lastConfig = lastAppliedConfigs[app.packageName]

            if (lastConfig == null ||
                            lastConfig.x != targetConfig.x ||
                            lastConfig.y != targetConfig.y ||
                            lastConfig.width != targetConfig.width ||
                            lastConfig.height != targetConfig.height ||
                            lastConfig.displayId != targetConfig.displayId
            ) {

                lastAppliedConfigs[app.packageName] = targetConfig
                Log.w(
                        TAG,
                        "Syncing app ${app.packageName} (Display $displayId): card=$currentCard warn=$isWarningActive -> width=$targetWidth"
                )
                scope.launch {
                    // notifyGeometry=false: we already own the hole refresh path; echoing
                    // APP_GEOMETRY_CHANGED would re-enter sync and storm Shizuku.
                    br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher.resizeApp(
                            targetConfig,
                            notifyGeometry = false
                    )
                }
            }
        }
    }

    /**
     * Deliver the active card to the theme and report what actually happened.
     *
     * The card is the one piece of state with no periodic re-push: telemetry is resent
     * constantly via onDataChanged, but a dropped card leaves the theme rendering a
     * different card from the one the cluster is on, with nothing to correct it. The
     * result callback distinguishes "delivered", "theme has no handler" and "the handler
     * threw" — which is otherwise invisible from the Kotlin side.
     */
    private fun pushActiveCardToTheme(cardId: Int) {
        val wv = webView ?: return
        val allowLegacyControlFallback = isSportThemeActive()
        val js =
                ClusterCardThemeDeliveryPolicy.buildJavascript(
                        cardId,
                        allowLegacyControlFallback
                )
        if (webViewsLoaded.getOrDefault(wv, false)) {
            wv.evaluateJavascript(js) { result ->
                when (ClusterCardThemeDeliveryPolicy.classifyResult(result)) {
                    ClusterCardThemeDeliveryPolicy.Result.CONTRACT ->
                            Log.w(TAG, "[CARD_PUSH] card=$cardId delivered via contract")
                    ClusterCardThemeDeliveryPolicy.Result.LEGACY_CONTROL -> {
                        Log.w(TAG, "[CARD_PUSH] card=$cardId delivered via Sport compatibility")
                        ClusterPersistentEventLogger.log(
                                "card_push_legacy_fallback",
                                mapOf("card" to cardId, "theme" to getActiveCustomThemeName())
                        )
                    }
                    ClusterCardThemeDeliveryPolicy.Result.FAILED -> {
                        Log.e(TAG, "[CARD_PUSH] card=$cardId not delivered to theme: $result")
                        ClusterPersistentEventLogger.log(
                                "card_push_failed",
                                mapOf("card" to cardId, "result" to (result ?: "null"))
                        )
                    }
                }
            }
        } else {
            Log.w(TAG, "[CARD_PUSH] card=$cardId queued (webview not loaded)")
            ClusterPersistentEventLogger.log("card_push_queued", mapOf("card" to cardId))
            evaluateJsIfReady(wv, js)
        }
    }

    private fun evaluateJsIfReady(webView: WebView?, js: String) {
        if (webView == null) return
        if (webViewsLoaded.getOrDefault(webView, false)) {
            if (!hasAutoLaunched) {
                hasAutoLaunched = true
                triggerAutoLaunch()
            }
            webView.evaluateJavascript(js, null)
        } else {
            val queue = pendingJsQueues.getOrPut(webView) { mutableListOf() }
            if (queue.size >= MAX_PENDING_JS_COMMANDS) {
                queue.removeAt(0)
            }
            queue.add(js)
        }
    }

    /**
     * A main-frame load failure on display 3. Until this existed the theme had no failure path
     * at all: [webViewsLoaded] simply never flipped true, which is indistinguishable from a page
     * still loading, and the native masks painted regardless. Drop the loaded flag and re-run the
     * mask pass so the insets come down instead of framing an empty dash.
     *
     * Deliberately does NOT touch [lastHeartbeatTime] — the watchdog should still see a stale
     * heartbeat and attempt its reload, which is the only automatic recovery here.
     */
    private fun handleThemeLoadFailure(
            view: WebView?,
            reason: String,
            detail: String,
            url: String?
    ) {
        val wv = view ?: return
        webViewsLoaded[wv] = false
        Log.e(TAG, "Theme load failed on display 3: reason=$reason detail=$detail url=$url")
        ClusterPersistentEventLogger.log(
                "cluster_theme_load_failed",
                mapOf(
                        "reason" to reason,
                        "detail" to detail,
                        "url" to (url ?: ""),
                        "card" to currentCard
                )
        )
        ensureUi { updateNativeMaskViews() }
    }

    private fun markWebViewLoading(webView: WebView, reason: String, url: String? = null) {
        webViewsLoaded[webView] = false
        pendingJsQueues.remove(webView)
        // The queue just dropped may hold the last clusterEnabled/clusterBackground/appInDash push; forget it so
        // the visibility pass after the page loads sends it again. Without this the theme never learned D1 was
        // on after a restart, so VectorGT stopped following the drive mode on D1 (Sport red behind a warning).
        lastAppInDashJsKey = null
        lastHeartbeatTime = System.currentTimeMillis()
        logClusterPerfEvent(
                "webview_loading",
                mapOf(
                        "reason" to reason,
                        "url" to (url ?: "")
                )
        )
    }

    private fun getThemeBaseUrl(): String {
        val customThemeName = getActiveCustomThemeName()
        if (customThemeName.isNotEmpty()) {
            val themeDir = File(File(outerContext.filesDir, "themes"), customThemeName)
            val themeManager =
                    br.com.redesurftank.havalshisuku.managers.ThemeManager.getInstance(
                            outerContext
                    )
            val metadata = themeManager.getThemeMetadata(customThemeName)
            if (themeDir.exists() && metadata != null && themeManager.isThemeSupported(metadata)) {
                return "file://${themeDir.absolutePath}/"
            }
        }
        return "file:///android_asset/"
    }

    private fun readAppContent(context: Context): String {
        loadedExternalDebugHtml = false
        if (isDebuggableApp()) {
            tryLoadExternalDebugHtml()?.let { externalHtml ->
                loadedExternalDebugHtml = true
                return externalHtml
            }
        }

        val customThemeName = getActiveCustomThemeName()
        if (customThemeName.isNotEmpty()) {
            try {
                val themeManager =
                        br.com.redesurftank.havalshisuku.managers.ThemeManager.getInstance(
                                outerContext
                        )
                val metadata = themeManager.getThemeMetadata(customThemeName)
                if (metadata == null || !themeManager.isThemeSupported(metadata)) {
                    Log.w(
                            TAG,
                            "Theme '$customThemeName' is missing, untrusted, contract-incompatible, " +
                                    "or requires a newer bridge. Falling back to default raw asset."
                    )
                    activeThemeMetadata = null
                    return context.resources.openRawResource(R.raw.app).bufferedReader().use {
                        it.readText()
                    }
                }

                activeThemeMetadata = metadata
                Log.d(TAG, "Theme $customThemeName isThemeDecentralized = ${metadata.decentralized}")

                val mainFile = metadata.mainFile.ifBlank { "index.html" }

                val themeFile = themeManager.getThemeFile(customThemeName, mainFile)
                if (themeFile != null && themeFile.exists()) {
                    Log.d(
                            TAG,
                            "Loading custom HTML from: ${themeFile.absolutePath} (mainFile: $mainFile)"
                    )
                    val compatibilityResult =
                            ProjectionDisplayHtmlPolicy.preserveUserDisplaySelection(
                                    themeFile.readText(),
                                    customThemeName
                            )
                    if (compatibilityResult.removedLegacyOverrides > 0 ||
                                    compatibilityResult.injectedCarPlayFullBleedMask ||
                                    compatibilityResult.injectedSportVisualPolish ||
                                    compatibilityResult.tunedSportGaugeMotion ||
                                    compatibilityResult.pausedHiddenSportCanvas
                    ) {
                        Log.i(
                                TAG,
                                "Applied custom projection compatibility to $customThemeName: " +
                                        "removedDisplayOverrides=${compatibilityResult.removedLegacyOverrides} " +
                                        "carPlayFullBleedMask=${compatibilityResult.injectedCarPlayFullBleedMask} " +
                                        "sportVisualPolish=${compatibilityResult.injectedSportVisualPolish} " +
                                        "sportGaugeMotion=${compatibilityResult.tunedSportGaugeMotion} " +
                                        "sportHiddenCanvasPaused=${compatibilityResult.pausedHiddenSportCanvas}"
                        )
                        ClusterPersistentEventLogger.log(
                                "custom_theme_projection_display_compat",
                                mapOf(
                                        "theme" to customThemeName,
                                        "removedOverrides" to
                                                compatibilityResult.removedLegacyOverrides,
                                        "carPlayFullBleedMask" to
                                                compatibilityResult.injectedCarPlayFullBleedMask,
                                        "sportVisualPolish" to
                                                compatibilityResult.injectedSportVisualPolish,
                                        "sportGaugeMotion" to
                                                compatibilityResult.tunedSportGaugeMotion,
                                        "sportHiddenCanvasPaused" to
                                                compatibilityResult.pausedHiddenSportCanvas
                                )
                        )
                    }
                    return compatibilityResult.html
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error reading custom theme file, falling back to raw asset", e)
            }
        } else {
            activeThemeMetadata = null

        }

        Log.d(TAG, "Loading base HTML from resource: app.html")
        return context.resources.openRawResource(R.raw.app).bufferedReader().use { it.readText() }
    }

    private fun getActiveCustomThemeName(): String {
        val themeName =
                preferences.getString(SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key, "") ?: ""
        return if (themeName.equals("Default", ignoreCase = true)) "" else themeName
    }

    private fun tryLoadExternalDebugHtml(): String? {
        val externalFile = File(DEBUG_EXTERNAL_APP_HTML)
        if (!externalFile.exists() || !externalFile.isFile || !externalFile.canRead()) {
            Log.d(TAG, "[HavalDev] External debug HTML not available at $DEBUG_EXTERNAL_APP_HTML")
            return null
        }

        val html = externalFile.readText()
        val normalized = html.lowercase(Locale.ROOT)
        val isValidHtml =
                html.isNotBlank() &&
                        (normalized.contains("<html") || normalized.contains("<!doctype html"))

        if (!isValidHtml) {
            Log.w(
                    TAG,
                    "[HavalDev] External debug HTML exists but is invalid. Falling back to packaged app.html"
            )
            return null
        }

        Log.i(TAG, "[HavalDev] Loading external debug HTML from $DEBUG_EXTERNAL_APP_HTML")
        return html
    }

    private fun isDebuggableApp(): Boolean {
        return (outerContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    override fun carMainScreenOff() {
        ensureUi {
            root.visibility = View.INVISIBLE
            ClusterCameraHost.setProjectorVisible(false)
        }
    }

    override fun carMainScreenOn() {
        ensureUi {
            // Not isMainScreenOn: the engine-state event reaches listeners before
            // ServiceManager caches it (see InstrumentProjector.carMainScreenOn).
            val now = SystemClock.elapsedRealtime()
            screenOnMaskHoldUntilMs = ScreenOnMaskHold.deadlineAfterScreenOn(currentCard, now)
            if (screenOnMaskHoldUntilMs > 0L) {
                ClusterPersistentEventLogger.log(
                        "native_masks_hold",
                        mapOf(
                                "reason" to "car_screen_on_animation",
                                "card" to currentCard,
                                "maxMs" to ScreenOnMaskHold.MAX_HOLD_MS
                        )
                )
                // Masks come up when the card leaves 0 (handleClusterCardChanged) or here.
                root.postDelayed(
                        { updateNativeMaskViews() },
                        ScreenOnMaskHold.MAX_HOLD_MS + 50L
                )
            }
            applyProjectorViewVisibility(
                    shouldShowProjector() && !isHeldByCarStart(true),
                    projectionOverlayBypassActive == true
            )
        }
    }

    fun getGearLabel(gear: String?): String {
        val gearLabel =
                when (gear.toString().toIntOrNull()) {
                    2 -> "D"
                    3 -> "P"
                    4 -> "R"
                    else -> "N"
                }
        return gearLabel
    }

    private fun formatTemp(value: String?): String {
        if (value == null || value == "--" || value == "-1" || value == "255") return "null"
        return try {
            val floatVal = value.toFloat()
            // Format to 1 decimal place. Use dot as decimal separator for JS.
            String.format(java.util.Locale.US, "%.1f", floatVal)
        } catch (e: Exception) {
            "null"
        }
    }

    private fun updateGasConsumption(value: Any?, updates: MutableMap<String, String>? = null) {
        val view = webView
        val stringValue = value.toString()
        var metricValue = 0.0f
        var consumptionValue = 0.0f
        var adjustedValue = 0.0f
        var adjustedValueIdle = 0.0f

        if (stringValue.startsWith("{") && stringValue.endsWith("}") && stringValue.contains(",")) {
            try {
                val cleanedString = stringValue.substring(1, stringValue.length - 1)
                val parts = cleanedString.split(',')
                if (parts.size >= 2) {
                    metricValue = parts[0].trim().toFloat()
                    consumptionValue = parts[1].trim().toFloat()
                }
            } catch (e: Exception) {
                metricValue = 0.0f
                consumptionValue = 0.0f
            }
        } else {
            consumptionValue = stringValue.toFloatOrNull() ?: 0.0f
            metricValue = 1.0f
        }

        var mode = "Running"
        if (metricValue == 4.0f) {
            if (consumptionValue > 0.0f) {
                adjustedValueIdle = kotlin.math.truncate(consumptionValue * 10) / 10
                adjustedValue = 0.0f
                mode = "Idle"
            }
        } else if (metricValue == 1.0f) {
            if (consumptionValue > 0.0f) {
                adjustedValue = kotlin.math.truncate(10 * 100 / consumptionValue) / 10
                adjustedValueIdle = 0.0f
                mode = "Running"
            }
        }

        if (updates != null) {
            updates["gasConsumptionMode"] = mode
            updates["gasConsumptionIdle"] = adjustedValueIdle.toString()
            updates["gasConsumption"] = adjustedValue.toString()
        } else {
            evaluateJsIfReady(
                    view,
                    "control('gasConsumptionMode', '$mode')"
            )
            evaluateJsIfReady(
                    view,
                    "control('gasConsumptionIdle', $adjustedValueIdle)"
            )
            evaluateJsIfReady(
                    view,
                    "control('gasConsumption', $adjustedValue)"
            )
        }
    }

    private fun shownSpeed(sdkValue: String?): String =
            (br.com.redesurftank.havalshisuku.diagnostics.speed.VehicleSpeed.shownKmh(sdkValue?.toDoubleOrNull()) ?: 0).toString()

    private fun getSavedClusterDisplay(): String {
        if (testDefaultDisplayOverrideActive) {
            return MAP_DISPLAY_TEST_VALUE
        }

        val savedDisplay =
                preferences.getString(
                        SharedPreferencesKeys.CURRENT_CLUSTER_DISPLAY.key,
                        "Normal"
                ) ?: "Normal"

        return normalizeClusterDisplay(savedDisplay)
    }

    private fun getSavedClusterColor(): String {
        val savedColor =
                preferences.getString(
                        SharedPreferencesKeys.CURRENT_CLUSTER_COLOR.key,
                        "Red Sport"
                ) ?: "Red Sport"
        return normalizeClusterColor(savedColor)
    }

    private fun normalizeClusterColor(color: String): String {
        return when (color) {
            "Red Sport",
            "Red GT",
            "Ocean Blue",
            "Green",
            "Dark Blue",
            "Amber Gold",
            "Purple GT" -> color
            else -> "Red Sport"
        }
    }

    private fun normalizeClusterDisplay(display: String): String {
        return if (isSportThemeActive()) {
            when (display) {
                "Normal", "Analógico V2", "Digital", "Mapa", "Mapa Graduado", "Mapa Limpo" ->
                        display
                else -> "Normal"
            }
        } else {
            when (display) {
                "Normal", "Esportivo", "Reduzido", "Clean", "Mapa" -> display
                else -> "Normal"
            }
        }
    }

    private fun saveClusterColor(color: String) {
        val normalizedColor = normalizeClusterColor(color)
        preferences.edit()
                .putString(SharedPreferencesKeys.CURRENT_CLUSTER_COLOR.key, normalizedColor)
                .apply()
        Log.d(TAG, "Cluster color saved: $normalizedColor")
    }

    override fun saveClusterDisplay(value: String) {
        testDefaultDisplayOverrideActive = false
        val normalizedDisplay = normalizeClusterDisplay(value)
        preferences.edit()
                .putString(SharedPreferencesKeys.CURRENT_CLUSTER_DISPLAY.key, normalizedDisplay)
                .apply()
        Log.d(TAG, "Cluster display saved: $normalizedDisplay")
    }

    /**
     * Legacy bridge entry point: themes built before the backend owned the badge compute
     * `warningActive` themselves and push it here. Advisory only now — acting on it would
     * let a downloadable theme override cluster visibility and app widths, and would fight
     * [recomputeWarningState]. Older themes are unaffected: they still receive the
     * authoritative value through `control('warningActive', …)` and render that.
     *
     * Deliberately does no work at all. This used to fire every ~580ms while a warning was
     * standing, and each call invalidated caches, recomputed visibility and called
     * syncSecondaryDisplayApps(), which pegged Impulse's main thread at ~87% CPU.
     */
    override fun updateWarningUI(isActive: Boolean) {
        if (isActive != isWarningActive) {
            Log.d(TAG, "updateWarningUI($isActive) ignored; backend computed $isWarningActive")
        }
    }

    /**
     * BACK closes one of the car's warning cards, so it acknowledges one card here.
     *
     * Acknowledging every active warning at once was tried and is wrong: the car stacks a
     * card per condition and pops a single card per BACK. Clearing the lot dropped our badge
     * while a card the driver had not dealt with was still on screen — start the car with a
     * belt and a tyre warning, press BACK once, and the tyre card stays up.
     *
     * A card is a group of CAN keys ([ClusterWarningPolicy.cardKeysFor]), so a condition the
     * car reports over several keys still clears in a single press, and the acknowledgement
     * is recorded against the card rather than the values — the car repaints those while the
     * condition stands.
     *
     * The lockout measures against the newer of (a) CAN onset within the card and (b) when
     * that card last became top, so a card that has only just appeared — including seatbelt
     * left alone after a door warning drops — cannot be swallowed by an early BACK.
     */
    override fun dismissWarnings() = dismissWarnings(null)

    /**
     * [pressedAtMs]: wall-clock time of the steering BACK press, null when unknown (theme call).
     * [keptForReplay]: ServiceManager also kept this press because the warnings were not known
     * yet; it is applied with the other early presses by [replayBootPressesIfDue], not here.
     */
    private fun dismissWarnings(pressedAtMs: Long?, keptForReplay: Boolean = false) {
        ensureUi {
            if (keptForReplay) {
                if (replayBootPressesIfDue("DISMISS")) {
                    recomputeWarningState("BOOT_PRESS_REPLAY", immediate = true)
                }
                return@ensureUi
            }
            refreshWarningCardTopAnchor()
            val showing = unacknowledgedBadgeWarnings()
            if (showing.isEmpty() && refuelInfoActive) {
                // BACK closes the refuel INFO at once, like the car's own popup.
                backClosedWarning = true
                stopRefuelInfo("BACK", immediate = true)
                return@ensureUi
            }
            if (showing.isEmpty()) {
                Log.d(TAG, "dismissWarnings: nothing un-acknowledged to dismiss")
                return@ensureUi
            }

            // Sorted newest-first, so the head names the card the car is showing on top.
            val topKey = showing.first().first
            val cardId = ClusterWarningPolicy.cardIdFor(topKey)
            val card = ClusterWarningPolicy.cardKeysFor(topKey)
            val cardsShowing =
                    showing.map { ClusterWarningPolicy.cardIdFor(it.first) }.distinct().size
            val keyOnsetMs = card.mapNotNull { warningOnsetTimes[it] }.maxOrNull()
            val topSinceMs = warningCardTopSince[cardId]
            val revealedByDismiss = cardId in topRevealedByDismiss
            val onset =
                    ClusterWarningPolicy.dismissLockoutOnsetMs(
                            keyOnsetMs,
                            topSinceMs,
                            lastWarningActiveTime,
                            revealedByDismiss
                    )
            val handledAtMs = System.currentTimeMillis()
            val timeSinceWarning =
                    ClusterWarningPolicy.warningAgeAtPressMs(pressedAtMs, handledAtMs, onset)

            Log.d(
                    TAG,
                    "dismissWarnings called. card=$cardId timeSinceWarning=${timeSinceWarning}ms " +
                            "(onset=$onset keyOnset=$keyOnsetMs topSince=$topSinceMs)"
            )
            logClusterPerfEvent(
                    "dismiss_warning",
                    mapOf(
                            "card" to cardId,
                            "cardsShowing" to cardsShowing,
                            // Trace only: [cardId] is inferred from CAN keys; this is the car's own
                            // list at the moment of the press, so a mismatch is visible.
                            "alarmList" to alarmListForTrace(),
                            "timeSinceWarningMs" to timeSinceWarning,
                            "revealedByDismiss" to revealedByDismiss,
                            "pressLagMs" to (pressedAtMs?.let { handledAtMs - it } ?: -1L),
                            "keyOnsetAgeMs" to
                                    (keyOnsetMs?.let { System.currentTimeMillis() - it } ?: -1L),
                            "topSinceAgeMs" to
                                    (topSinceMs?.let { System.currentTimeMillis() - it } ?: -1L)
                    )
            )
            if (ClusterWarningPolicy.isDismissLockedOut(timeSinceWarning)) {
                Log.w(
                        TAG,
                        "DISMISS_WARNING ignored: card=$cardId timeSinceWarning=${timeSinceWarning}ms < ${WARNING_DISMISS_LOCKOUT_MS}ms lockout"
                )
                logClusterPerfEvent(
                        "dismiss_warning_ignored",
                        mapOf(
                                "card" to cardId,
                                "timeSinceWarningMs" to timeSinceWarning,
                                "lockoutMs" to WARNING_DISMISS_LOCKOUT_MS,
                                "keyOnsetAgeMs" to
                                        (keyOnsetMs?.let { System.currentTimeMillis() - it } ?: -1L),
                                "topSinceAgeMs" to
                                        (topSinceMs?.let { System.currentTimeMillis() - it } ?: -1L)
                        )
                )
                return@ensureUi
            }

            backClosedWarning = true
            if (cardId == ClusterWarningPolicy.cardIdFor(CarConstants.CAR_BASIC_SEAT_BELT_WARNING.value)) {
                setBeltHeldByDoorCard(false, "DISMISS")
            }
            dismissedCards.add(cardId)
            dismissedCardSnapshots[cardId] =
                    ClusterWarningPolicy.cardKeysFor(cardId).associateWith {
                        currentWarningValue(it) ?: ""
                    }
            persistDismissals()
            Log.d(TAG, "dismissWarnings: acknowledged card=$cardId; ${cardsShowing - 1} card(s) still showing")
            // No hold-off here: that card closes with the same BACK press.
            recomputeWarningState("DISMISS", immediate = true)
        }
    }

    override fun runOnUiThread(action: Runnable) {
        ensureUi { action.run() }
    }

    /**
     * The loaded theme's `<TurnByTurn>`. The bundled Default is loaded with no custom metadata
     * (also as the fallback for a missing theme), so it reads the embedded manifest.
     */
    private fun loadedThemeTurnByTurn(): br.com.redesurftank.havalshisuku.models.ThemeTurnByTurn? =
            TbtHostCardPolicy.loadedThemeSpec(
                    customTheme = activeThemeMetadata,
                    embeddedDefault = embeddedDefaultTurnByTurn,
                    externalDebugPage = loadedExternalDebugHtml
            )

    // Fixed to false while card customization is parked (TbtHostCardSettings.read).
    private fun hostReplacesThemeTurnByTurn(): Boolean =
            TbtHostCardSettings.read(preferences).hostReplacesThemeCard

    override fun turnByTurnHostJson(): String =
            TbtHostCardPolicy.hostStateJson(
                    TbtHostCardPolicy.resolveOwner(
                            loadedThemeTurnByTurn(),
                            isSportThemeActive(),
                            hostReplacesThemeTurnByTurn()
                    ),
                    tbtHostCard.isEnabled()
            )

    override fun themeTurnByTurnReplaced(): Boolean =
            TbtHostCardPolicy.themeCardReplaced(
                    loadedThemeTurnByTurn(),
                    isSportThemeActive(),
                    hostReplacesThemeTurnByTurn()
            )

    override fun getExtendedTelemetryValue(key: String): String? {
        return ThemeTelemetryKeys.tirePressureValue(lastTpmsPressures, key)
    }

    override fun onThemeSubscriptionsChanged() {
        br.com.redesurftank.havalshisuku.managers.WeatherFeed.setWanted(
                br.com.redesurftank.havalshisuku.managers.WeatherFeed.KEY in subscribedKeys)
        ensureUi {
            syncVectorMapGlass()
            if (isShowing && getActiveCustomThemeName().equals("VectorGT", ignoreCase = true)) {
                restartMediaPolling()
            }
            if (shouldPollTpms()) startTpmsPolling() else stopTpmsPolling()
        }
    }

    // setCardId is intentionally gone. The theme used to echo the card back here, which
    // made currentCard writable from JS and let a theme's stale view overwrite the card
    // the car had reported. Card state flows one way: car -> backend -> theme.

    override fun updateHeartbeat() {
        lastHeartbeatTime = System.currentTimeMillis()
    }

    override fun setClusterCamera(visible: Boolean, view: String, x: Int, y: Int, width: Int, height: Int) {
        ClusterCameraHost.request(visible, view, x, y, width, height)
    }

    override fun refreshDisplayBounds() {
        Log.w(TAG, "refreshDisplayBounds: Triggering display app sync from frontend")
        ensureUi {
            // Do not clear lastAppliedConfigs up front. Clearing forced a resize on every
            // identical setAppDefaultDimensions call from theme render(); sync itself
            // compares target vs lastApplied and only resizes when the rect changed.
            listOf(1, 3).forEach { displayId ->
                if (hasManagedSecondaryDisplayWork(displayId)) {
                    syncSecondaryDisplayApps(displayId)
                }
            }
        }
    }

    private fun pushVirtualDisplayState(displayId: Int) {
        val themeBridge = this.themeBridge ?: return
        val contextApp = outerContext.applicationContext

        val activeAppKey = "app.display.$displayId.active_app"
        val activeAppLabelKey = "app.display.$displayId.active_app_label"
        val activeAppIconKey = "app.display.$displayId.active_app_icon"

        if (subscribedKeys.contains(activeAppKey)) {
            val value = br.com.redesurftank.havalshisuku.bridge.VirtualTelemetryManager.getVirtualValue(contextApp, activeAppKey)
            themeBridge.pushOnDataChanged(activeAppKey, value)
        }
        if (subscribedKeys.contains(activeAppLabelKey)) {
            val value = br.com.redesurftank.havalshisuku.bridge.VirtualTelemetryManager.getVirtualValue(contextApp, activeAppLabelKey)
            themeBridge.pushOnDataChanged(activeAppLabelKey, value)
        }
        if (subscribedKeys.contains(activeAppIconKey)) {
            val value = br.com.redesurftank.havalshisuku.bridge.VirtualTelemetryManager.getVirtualValue(contextApp, activeAppIconKey)
            themeBridge.pushOnDataChanged(activeAppIconKey, value)
        }
    }

    private fun initNativeMaskViews(parent: FrameLayout) {
        if (nativeMaskContainer != null) return
        val container = FrameLayout(outerContext).apply {
            layoutParams = FrameLayout.LayoutParams(1920, 720)
            isClickable = false
        }

        fuelMaskView = android.widget.ImageView(outerContext).apply {
            id = View.generateViewId()
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            visibility = View.GONE
        }
        batteryMaskView = android.widget.ImageView(outerContext).apply {
            id = View.generateViewId()
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            visibility = View.GONE
        }
        speedMaskView = android.widget.ImageView(outerContext).apply {
            id = View.generateViewId()
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            visibility = View.GONE
        }
        infoMaskView = android.widget.ImageView(outerContext).apply {
            id = View.generateViewId()
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            visibility = View.GONE
        }
        topCenterMaskView = android.widget.ImageView(outerContext).apply {
            id = View.generateViewId()
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            visibility = View.GONE
        }
        globalMaskView = android.widget.ImageView(outerContext).apply {
            id = View.generateViewId()
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            layoutParams = FrameLayout.LayoutParams(1920, 720)
            visibility = View.GONE
        }

        maskCurtainView = android.widget.ImageView(outerContext).apply {
            id = View.generateViewId()
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            layoutParams = FrameLayout.LayoutParams(1920, 720)
            visibility = View.GONE
        }

        container.addView(globalMaskView)
        container.addView(maskCurtainView)
        container.addView(fuelMaskView)
        container.addView(batteryMaskView)
        container.addView(speedMaskView)
        container.addView(infoMaskView)
        container.addView(topCenterMaskView)

        nativeMaskContainer = container
        parent.addView(container, 0)
    }

    /**
     * Whether the theme is actually painting on display 3 right now.
     *
     * The native masks exist to hide parts of the car's own dash *behind the theme*. On their
     * own they are just opaque rectangles, so painting them while the theme is absent leaves
     * insets framing nothing — which is exactly what a failed or still-loading theme looked
     * like before this gate existed. [webViewsLoaded] flips true in onPageFinished and back to
     * false in [markWebViewLoading] (page start, watchdog reload) and on a load error, so it is
     * the honest "there is something behind the masks" signal.
     */
    private fun isThemeLiveOnDisplay3(): Boolean {
        val view = webView ?: return false
        return webViewsLoaded.getOrDefault(view, false)
    }

    fun updateNativeMaskViews() {
        applyNativeMaskViews()
        // The camera's card-edge fade shows these masks under it: it copies them again.
        ClusterCameraHost.masksChanged()
        // So do the maps, in the opening for the car's card.
        AaClusterVideoHost.masksChanged()
        CarPlayClusterVideoHost.masksChanged()
    }

    private fun applyNativeMaskViews() {
        if (!VirtualClusterPreferences.isEnabled(preferences)) {
            nativeMaskContainer?.isVisible = false
            setDisplayedGlobalMask(null)
            return
        }

        if (!isThemeLiveOnDisplay3()) {
            // Re-runs on its own: onPageFinished calls back into this method once the theme
            // is up, so the masks appear together with the content they belong to.
            Log.d(TAG, "updateNativeMaskViews: theme not live on display 3; keeping masks down")
            nativeMaskContainer?.isVisible = false
            setDisplayedGlobalMask(null)
            return
        }

        // Same philosophy as the theme-live gate: do not paint wallpaper-composited insets while
        // D1 has not yet painted that wallpaper. ClusterBackgroundSync skips the hold when D1 is
        // detached, an app covers D1, or no still wallpaper is expected.
        if (ClusterBackgroundSync.shouldHoldNativeMasks(preferences, isAnyAppOnDisplay1)) {
            Log.w(TAG, "updateNativeMaskViews: waiting for D1 wallpaper; keeping masks down")
            ClusterPersistentEventLogger.log(
                    "native_masks_hold",
                    mapOf(
                            "reason" to "waiting_for_d1",
                            "d1Attached" to ClusterBackgroundSync.isD1Attached(),
                            "appOnDisplay1" to isAnyAppOnDisplay1,
                            "identity" to ClusterBackgroundSync.identityFromPrefs(preferences)
                    )
            )
            nativeMaskContainer?.isVisible = false
            setDisplayedGlobalMask(null)
            return
        }

        // The car's own animation after a screen-on: see ScreenOnMaskHold.
        if (ScreenOnMaskHold.isHolding(
                        currentCard,
                        screenOnMaskHoldUntilMs,
                        SystemClock.elapsedRealtime()
                )
        ) {
            nativeMaskContainer?.isVisible = false
            setDisplayedGlobalMask(null)
            return
        }

        val customThemeDir = getActiveCustomThemeName()
        val themeMgr = br.com.redesurftank.havalshisuku.managers.ThemeManager.getInstance(outerContext)
        val metadata = activeThemeMetadata ?: if (customThemeDir.isNotEmpty()) {
            themeMgr.getThemeMetadata(customThemeDir)
        } else {
            themeMgr.getEmbeddedDefaultTheme()
        }
        val config = metadata?.nativeMasks
        Log.d(TAG, "updateNativeMaskViews: customThemeDir='$customThemeDir' metadata='${metadata?.name}' hasConfig=${config != null && config.hasAnyActiveMask()} hole=$display3AppRect")
        if (config == null || !config.hasAnyActiveMask()) {
            nativeMaskContainer?.isVisible = false
            setDisplayedGlobalMask(null)
            return
        }

        nativeMaskContainer?.isVisible = true
        val folderName = metadata?.folderName ?: customThemeDir
        val isCard0 = (currentCard == 0)

        val cacheKey = buildGlobalMaskCacheKey(folderName)
        val base = obtainGlobalMaskBase(folderName, cacheKey, themeMgr)
        if (base == null && globalMaskBuildKey == cacheKey) {
            // The composite is being built off the main thread and calls back here when ready.
            // Keep whatever mask is up (none on first load) rather than the per-mask fallback.
            if (displayedGlobalMaskBitmap == null && globalMaskWaitStartedAtMs == 0L) {
                globalMaskWaitStartedAtMs = SystemClock.elapsedRealtime()
            }
            return
        }
        if (base != null) {
            val framed = applyDisplay3AppHoleToBase(base)
            val hole = display3AppRect?.let { android.graphics.Rect(it) }
            val previous = displayedGlobalMaskBitmap
            val canFade = hole != displayedMaskHole &&
                    previous != null && !previous.isRecycled && previous !== framed &&
                    globalMaskView?.isShown == true
            displayedMaskHole = hole
            if (canFade) {
                crossfadeGlobalMask(previous!!, framed, closing = hole == null)
            } else {
                setDisplayedGlobalMask(framed)
            }
            globalMaskView?.isVisible = true

            fuelMaskView?.isVisible = false
            batteryMaskView?.isVisible = false
            speedMaskView?.isVisible = false
            infoMaskView?.isVisible = false
            topCenterMaskView?.isVisible = false
            return
        }

        setDisplayedGlobalMask(null)
        globalMaskView?.isVisible = false

        fun bindMask(
            view: android.widget.ImageView?,
            spec: br.com.redesurftank.havalshisuku.models.NativeMaskSpec,
            name: String,
            forceHide: Boolean = false
        ) {
            if (view == null) return
            val overrideVisible = maskVisibilityOverrides[name] ?: true
            val shouldShow = spec.enabled && overrideVisible && !forceHide

            if (!shouldShow) {
                view.isVisible = false
                return
            }

            val params = (view.layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(spec.width, spec.height)
            params.width = spec.width
            params.height = spec.height
            params.leftMargin = spec.x
            params.topMargin = spec.y
            view.layoutParams = params
            view.alpha = spec.opacity

            val artwork: android.graphics.drawable.Drawable =
                    if (spec.image.isNotBlank()) {
                        val themeFile = br.com.redesurftank.havalshisuku.managers.ThemeManager.getInstance(outerContext).getThemeFile(folderName, spec.image)
                        if (themeFile != null && themeFile.exists()) {
                            android.graphics.drawable.BitmapDrawable(
                                    outerContext.resources,
                                    android.graphics.BitmapFactory.decodeFile(themeFile.absolutePath)
                            )
                        } else {
                            getThemeMaskFallbackDrawable(folderName, spec)
                        }
                    } else {
                        getThemeMaskFallbackDrawable(folderName, spec)
                    }

            view.setImageDrawable(withDisplay3AppHole(artwork, spec))
            view.isVisible = true
        }

        bindMask(fuelMaskView, config.fuelMask, "fuel")
        bindMask(batteryMaskView, config.batteryMask, "battery")
        bindMask(speedMaskView, config.speedMask, "speed")
        // Mask 2.2 Info Mask: ALWAYS hidden by backend when card = 0
        bindMask(infoMaskView, config.infoMask, "info", forceHide = isCard0)
        bindMask(topCenterMaskView, config.topCenterMask, "topcenter")
    }

    private fun buildGlobalMaskCacheKey(folderName: String): String {
        val bgEnabled = preferences.getBoolean(SharedPreferencesKeys.ENABLE_CUSTOM_BACKGROUND_D1.key, true)
        val bgType = preferences.getString(SharedPreferencesKeys.CUSTOM_BACKGROUND_TYPE_D1.key, "THEME") ?: "THEME"
        val bgValue = preferences.getString(SharedPreferencesKeys.CUSTOM_BACKGROUND_VALUE_D1.key, "") ?: ""
        return "folder=$folderName|bgEnabled=$bgEnabled|bgType=$bgType|bgValue=$bgValue"
    }

    /**
     * Returns the cached wallpaper × d3_mask composite (no app hole), or null while it is being
     * built. A missing or stale composite is built on [ClusterMaskComposer]'s thread, never on
     * the caller's (it froze the cluster 0.4–1.4 s per build on the main thread); the build calls
     * [updateNativeMaskViews] again when it lands. Null with no build pending means the
     * composite cannot be made (no mask or no wallpaper): the per-mask path applies, as before.
     */
    private fun obtainGlobalMaskBase(
            folderName: String,
            cacheKey: String,
            themeMgr: br.com.redesurftank.havalshisuku.managers.ThemeManager,
            reason: String = "UPDATE"
    ): android.graphics.Bitmap? {
        val cached = cachedGlobalMaskBase
        if (cached != null && !cached.isRecycled && cachedGlobalMaskKey == cacheKey) {
            return cached
        }
        if (globalMaskFailedKey == cacheKey) return null
        requestGlobalMaskBuild(folderName, cacheKey, themeMgr, reason)
        return null
    }

    /** Key of the composite being built off the main thread, null when none. Main thread. */
    private var globalMaskBuildKey: String? = null
    /** Bumped by every request and [invalidateGlobalMaskCache]; a build from an older one is dropped. */
    private var globalMaskBuildGen = 0
    /** Key whose build found no mask or wallpaper; cleared by [invalidateGlobalMaskCache]. */
    private var globalMaskFailedKey: String? = null
    /** When the theme was live with no mask up, waiting on a build; 0 when not waiting. */
    private var globalMaskWaitStartedAtMs = 0L

    private fun requestGlobalMaskBuild(
            folderName: String,
            cacheKey: String,
            themeMgr: br.com.redesurftank.havalshisuku.managers.ThemeManager,
            reason: String
    ) {
        if (globalMaskBuildKey == cacheKey) return
        val gen = ++globalMaskBuildGen
        globalMaskBuildKey = cacheKey
        val requestedAt = SystemClock.elapsedRealtime()
        ClusterMaskComposer.execute {
            val result =
                    try {
                        composeGlobalMaskBase(folderName, themeMgr)
                    } catch (e: Throwable) {
                        ClusterMaskComposer.logFailure("compose", e)
                        null
                    }
            val buildMs = SystemClock.elapsedRealtime() - requestedAt
            handler.post { onGlobalMaskBuilt(gen, cacheKey, result, buildMs, reason) }
        }
    }

    private fun onGlobalMaskBuilt(
            gen: Int,
            cacheKey: String,
            result: android.graphics.Bitmap?,
            buildMs: Long,
            reason: String
    ) {
        if (gen != globalMaskBuildGen) {
            // Superseded (theme/wallpaper changed, or D1 repainted) while building.
            if (result != null && !result.isRecycled) result.recycle()
            return
        }
        invalidateGlobalMaskCache()
        if (result != null) {
            cachedGlobalMaskBase = result
            cachedGlobalMaskKey = cacheKey
        } else {
            globalMaskFailedKey = cacheKey
        }
        val waitedMs =
                if (globalMaskWaitStartedAtMs > 0L) {
                    SystemClock.elapsedRealtime() - globalMaskWaitStartedAtMs
                } else 0L
        globalMaskWaitStartedAtMs = 0L
        logClusterPerfEvent(
                "native_mask_built",
                mapOf(
                        "ok" to (result != null),
                        "buildMs" to buildMs,
                        "reason" to reason,
                        "themeWaitedMs" to waitedMs,
                        "themeLive" to isThemeLiveOnDisplay3()
                )
        )
        if (::root.isInitialized) updateNativeMaskViews()
    }

    /** The composite itself; runs on [ClusterMaskComposer]'s thread. */
    private fun composeGlobalMaskBase(
            folderName: String,
            themeMgr: br.com.redesurftank.havalshisuku.managers.ThemeManager
    ): android.graphics.Bitmap? {
        val alphaMask =
                ClusterMaskComposer.bundledAlphaMask(outerContext) {
                    getCoverScaledBitmap(it, ClusterMaskComposer.WIDTH, ClusterMaskComposer.HEIGHT)
                }
                        ?: run {
                            // No bundled mask: the theme's own, which may carry alpha, so the
                            // exact per-pixel conversion.
                            val globalMaskFile = themeMgr.getThemeFile(folderName, "d3_mask.png")
                            val maskBitmap =
                                    if (globalMaskFile != null && globalMaskFile.exists()) {
                                        android.graphics.BitmapFactory.decodeFile(globalMaskFile.absolutePath)
                                    } else null
                            maskBitmap?.let {
                                convertLuminanceToAlpha(
                                        getCoverScaledBitmap(it, ClusterMaskComposer.WIDTH, ClusterMaskComposer.HEIGHT)
                                )
                            }
                        }
                        ?: return null

        val bgBitmap = getBackgroundBitmap(folderName) ?: return null
        val scaledBg = getCoverScaledBitmap(bgBitmap, ClusterMaskComposer.WIDTH, ClusterMaskComposer.HEIGHT)

        val result = android.graphics.Bitmap.createBitmap(
                ClusterMaskComposer.WIDTH,
                ClusterMaskComposer.HEIGHT,
                android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(result)
        canvas.drawBitmap(scaledBg, 0f, 0f, null)

        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        }
        canvas.drawBitmap(alphaMask, 0f, 0f, paint)
        return result
    }

    /**
     * Start building the global mask now, so it is ready when the theme page finishes. Cheap
     * on the main thread: reads the theme metadata and prefs, the build itself runs elsewhere.
     */
    private fun prewarmGlobalMask(reason: String) {
        if (!VirtualClusterPreferences.isEnabled(preferences)) return
        val customThemeDir = getActiveCustomThemeName()
        val themeMgr = br.com.redesurftank.havalshisuku.managers.ThemeManager.getInstance(outerContext)
        val metadata = activeThemeMetadata ?: if (customThemeDir.isNotEmpty()) {
            themeMgr.getThemeMetadata(customThemeDir)
        } else {
            themeMgr.getEmbeddedDefaultTheme()
        }
        val config = metadata?.nativeMasks ?: return
        if (!config.hasAnyActiveMask()) return
        val folderName = metadata.folderName ?: customThemeDir
        obtainGlobalMaskBase(folderName, buildGlobalMaskCacheKey(folderName), themeMgr, reason)
    }

    /** Copy [base] and CLEAR [display3AppRect], or return [base] itself when there is no hole. */
    private fun applyDisplay3AppHoleToBase(base: android.graphics.Bitmap): android.graphics.Bitmap {
        val hole = display3AppRect ?: return base
        return try {
            val framed = base.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
            val canvas = android.graphics.Canvas(framed)
            clearDisplay3AppRect(canvas, 0, 0)
            framed
        } catch (e: Exception) {
            Log.w(TAG, "Failed to punch display-3 app hole out of global mask", e)
            base
        }
    }

    private fun setDisplayedGlobalMask(bitmap: android.graphics.Bitmap?) {
        if (bitmap == null) {
            cancelMaskCurtain()
            displayedMaskHole = null
        }
        val previous = displayedGlobalMaskBitmap
        globalMaskView?.setImageBitmap(bitmap)
        displayedGlobalMaskBitmap = bitmap
        // Recycle the previous framed copy, but never the cached base or what the curtain shows.
        if (previous != null &&
                        previous !== bitmap &&
                        previous !== cachedGlobalMaskBase &&
                        previous !== maskCurtainBitmap &&
                        !previous.isRecycled
        ) {
            previous.recycle()
        }
    }

    /**
     * Opening (or moving) a hole: [globalMaskView] takes [next] at once and the curtain fades
     * [old] out over it. Closing: the curtain fades [next] in over the holed mask, which would
     * otherwise show the full mask inside the hole on the first frame.
     */
    private fun crossfadeGlobalMask(
            old: android.graphics.Bitmap,
            next: android.graphics.Bitmap,
            closing: Boolean
    ) {
        cancelMaskCurtain()
        val curtain = maskCurtainView
        if (curtain == null) {
            setDisplayedGlobalMask(next)
            return
        }
        if (closing) {
            maskCurtainBitmap = next
            maskCurtainPendingSwap = true
            curtain.setImageBitmap(next)
            curtain.alpha = 0f
            curtain.visibility = View.VISIBLE
            curtain.animate().alpha(1f).setDuration(MASK_FADE_MS).withLayer()
                    .withEndAction { finishMaskCurtain() }.start()
        } else {
            maskCurtainBitmap = old
            maskCurtainPendingSwap = false
            curtain.setImageBitmap(old)
            curtain.alpha = 1f
            curtain.visibility = View.VISIBLE
            setDisplayedGlobalMask(next)
            curtain.animate().alpha(0f).setDuration(MASK_FADE_MS).withLayer()
                    .withEndAction { finishMaskCurtain() }.start()
        }
    }

    /** Stops a running fade at its end state, so the next mask update starts from a settled one. */
    private fun cancelMaskCurtain() {
        val curtain = maskCurtainView ?: return
        if (maskCurtainBitmap == null) return
        curtain.animate().cancel()
        finishMaskCurtain()
    }

    private fun finishMaskCurtain() {
        val curtain = maskCurtainView
        val shown = maskCurtainBitmap
        val swap = maskCurtainPendingSwap
        maskCurtainBitmap = null
        maskCurtainPendingSwap = false
        curtain?.visibility = View.GONE
        curtain?.setImageBitmap(null)
        curtain?.alpha = 1f
        if (shown == null) return
        if (swap) {
            setDisplayedGlobalMask(shown)
        } else if (shown !== displayedGlobalMaskBitmap &&
                        shown !== cachedGlobalMaskBase &&
                        !shown.isRecycled
        ) {
            shown.recycle()
        }
    }

    private fun invalidateGlobalMaskCache() {
        val base = cachedGlobalMaskBase
        cachedGlobalMaskBase = null
        cachedGlobalMaskKey = null
        globalMaskBuildGen++
        globalMaskBuildKey = null
        globalMaskFailedKey = null
        if (base != null && base !== displayedGlobalMaskBitmap && base !== maskCurtainBitmap &&
                !base.isRecycled) {
            base.recycle()
        }
    }

    /**
     * Erase whatever the display-3 app covers from a mask being composed onto [canvas],
     * whose top-left corner sits at ([originX], [originY]) in display coordinates.
     *
     * PorterDuff.CLEAR rather than skipping the mask outright: an app rarely spans the whole
     * panel, and the parts of the car's native cluster it does not reach still need covering.
     * Does not touch the WebView — only native mask pixels.
     */
    private fun clearDisplay3AppRect(
            canvas: android.graphics.Canvas,
            originX: Int,
            originY: Int
    ) {
        val hole = display3AppRect ?: return
        val clearPaint =
                android.graphics.Paint().apply {
                    xfermode =
                            android.graphics.PorterDuffXfermode(
                                    android.graphics.PorterDuff.Mode.CLEAR
                            )
                }
        canvas.drawRect(
                (hole.left - originX).toFloat(),
                (hole.top - originY).toFloat(),
                (hole.right - originX).toFloat(),
                (hole.bottom - originY).toFloat(),
                clearPaint
        )
    }

    /**
     * Same hole, for the per-mask views. Each one is laid out at its spec's position and
     * scaled FIT_XY, so rendering into a bitmap of exactly the spec's size keeps display
     * coordinates and drawable coordinates in step and the cut lands where the app is.
     */
    private fun withDisplay3AppHole(
            drawable: android.graphics.drawable.Drawable,
            spec: br.com.redesurftank.havalshisuku.models.NativeMaskSpec
    ): android.graphics.drawable.Drawable {
        val hole = display3AppRect ?: return drawable
        if (spec.width <= 0 || spec.height <= 0) return drawable
        val maskRect =
                android.graphics.Rect(
                        spec.x,
                        spec.y,
                        spec.x + spec.width,
                        spec.y + spec.height
                )
        if (!android.graphics.Rect.intersects(maskRect, hole)) return drawable

        return try {
            val bitmap =
                    android.graphics.Bitmap.createBitmap(
                            spec.width,
                            spec.height,
                            android.graphics.Bitmap.Config.ARGB_8888
                    )
            val canvas = android.graphics.Canvas(bitmap)
            drawable.setBounds(0, 0, spec.width, spec.height)
            drawable.draw(canvas)
            clearDisplay3AppRect(canvas, spec.x, spec.y)
            android.graphics.drawable.BitmapDrawable(outerContext.resources, bitmap)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to punch display-3 app hole out of mask", e)
            drawable
        }
    }

    private fun getBackgroundBitmap(@Suppress("UNUSED_PARAMETER") folderName: String): android.graphics.Bitmap? {
        // folderName kept for call-site compatibility; resolution is prefs-driven via the shared
        // helper so D1 and D3 never disagree (no asymmetric car-bg.png fallback).
        return ClusterBackgroundSync.decodeStillBitmap(outerContext, preferences)
    }

    private fun getCoverScaledBitmap(bitmap: android.graphics.Bitmap, targetW: Int, targetH: Int): android.graphics.Bitmap {
        if (bitmap.width == targetW && bitmap.height == targetH) return bitmap

        val scale = Math.max(targetW.toFloat() / bitmap.width, targetH.toFloat() / bitmap.height)
        val scaledW = Math.round(bitmap.width * scale)
        val scaledH = Math.round(bitmap.height * scale)

        val scaledBitmap = android.graphics.Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true)

        val x = ((scaledW - targetW) / 2).coerceIn(0, Math.max(0, scaledW - targetW))
        val y = ((scaledH - targetH) / 2).coerceIn(0, Math.max(0, scaledH - targetH))

        return android.graphics.Bitmap.createBitmap(scaledBitmap, x, y, targetW, targetH)
    }

    private fun getThemeMaskFallbackDrawable(folderName: String, spec: br.com.redesurftank.havalshisuku.models.NativeMaskSpec): android.graphics.drawable.Drawable {
        val fullBitmap = getBackgroundBitmap(folderName)

        if (fullBitmap != null) {
            try {
                val scaledBitmap = getCoverScaledBitmap(fullBitmap, 1920, 720)

                val cropX = spec.x.coerceIn(0, scaledBitmap.width - 1)
                val cropY = spec.y.coerceIn(0, scaledBitmap.height - 1)
                val cropW = spec.width.coerceAtMost(scaledBitmap.width - cropX)
                val cropH = spec.height.coerceAtMost(scaledBitmap.height - cropY)
                if (cropW > 0 && cropH > 0) {
                    val cropped = android.graphics.Bitmap.createBitmap(scaledBitmap, cropX, cropY, cropW, cropH)
                    return android.graphics.drawable.BitmapDrawable(outerContext.resources, cropped)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to crop theme background for mask fallback", e)
            }
        }

        // Return TRANSPARENT for large side mask fallbacks to avoid black side bars
        return if (spec.width >= 500 && spec.height >= 500) {
            android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        } else {
            android.graphics.drawable.ColorDrawable(Color.BLACK)
        }
    }

    private fun convertLuminanceToAlpha(mask: android.graphics.Bitmap): android.graphics.Bitmap {
        val width = mask.width
        val height = mask.height
        val result = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        mask.getPixels(pixels, 0, width, 0, 0, width, height)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = (p ushr 24) and 0xFF
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val lum = (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
            val newAlpha = (lum * (a / 255f)).toInt().coerceIn(0, 255)
            pixels[i] = (newAlpha shl 24) or 0x00FFFFFF
        }
        result.setPixels(pixels, 0, width, 0, 0, width, height)
        return result
    }

    override fun setNativeMaskState(maskName: String, visible: Boolean) {
        maskVisibilityOverrides[maskName.lowercase(Locale.ROOT)] = visible
        ensureUi { updateNativeMaskViews() }
    }

    override fun setNativeMasksConfig(jsonConfig: String) {
        ensureUi { updateNativeMaskViews() }
    }
}
