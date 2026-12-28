package br.com.redesurftank.havalshisuku.models

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue

object BottomBarState {
    enum class SliderType {
        DRIVER_TEMP,
        PASS_TEMP,
        FAN,
        VOLUME
    }

    /**
     * Measured width of the bar overlay window, in px. 0 until the first layout. Both overlay windows
     * share this frame, so it is also the coordinate space [sliderPositionX] is expressed in.
     */
    var overlayWindowWidthPx by mutableStateOf(0)

    /**
     * Left inset to apply to overlay *content*, in px, so it stays at a fixed physical position no
     * matter where the window itself was placed.
     *
     * The left navigation pane is a NAVIGATION_BAR window that draws above our APPLICATION_OVERLAY
     * windows and insets the frame they are laid out in. It is `paneWidth - windowLeft`: 0 while the
     * pane is up (the window already starts past it) and the pane's width once a fullscreen app hides
     * it. Either way content lands in the same place, so nothing reflows.
     */
    var overlayLeftGutterPx by mutableStateOf(0)

    /**
     * True when the user has asked to keep the left navigation pane hidden. The content gutter drops
     * to 0 so the bar and the menus get the full display width.
     */
    var leftNavPaneHidden by mutableStateOf(false)

    /**
     * Whether the left navigation pane is actually on screen right now (read from the window manager by
     * BottomBarService). Defaults to true, the safe/compact assumption when it can't be read.
     */
    var leftNavPaneShown by mutableStateOf(true)

    /** What a swipe up on the bar does. Values are [SwipeUpAction.key]. */
    var swipeUpAction by mutableStateOf(SwipeUpAction.DASHBOARD.key)

    /** Package opened when [swipeUpAction] is [SwipeUpAction.CUSTOM_APP]. */
    var swipeUpPackage by mutableStateOf("")

    /**
     * A service Impulse can bring up on the main display: on a swipe up on the bar, and when a
     * projection starts on the cluster (CLUSTER_PROJECTION_START_ACTION). Declaration order is the
     * order of the selector buttons; Impulse Home comes first and only shows while it is installed.
     */
    enum class SwipeUpAction(val key: String, val label: String) {
        IMPULSE_HOME("impulse_home", "Impulse Home"),
        DASHBOARD("dashboard", "Impulse Drive"),
        HAVAL_HOME("haval_home", "Home Haval"),
        APP_LAUNCHER("app_launcher", "Lista de apps Haval"),
        CUSTOM_APP("custom_app", "Escolher app");

        companion object {
            fun fromKey(key: String?): SwipeUpAction =
                    entries.firstOrNull { it.key == key } ?: DASHBOARD

            const val HAVAL_HOME_PACKAGE = "com.beantechs.mediacenter"
            const val APP_LAUNCHER_PACKAGE = "com.beantechs.applist"
            /** Same package as InstallAppsScreen's IMPULSE_HOME_PACKAGE. */
            const val IMPULSE_HOME_PACKAGE = "com.havalh6.viewer"

            /**
             * The choice as the user sees it. Before Impulse Home had its own option, its setup
             * dialog stored "specific app" + its package; that reads as Impulse Home now.
             */
            fun effective(key: String?, customPackage: String?): SwipeUpAction {
                val action = fromKey(key)
                return if (action == CUSTOM_APP && customPackage == IMPULSE_HOME_PACKAGE) IMPULSE_HOME else action
            }

            /**
             * Package to launch, or null for the Impulse Drive dashboard. Impulse Home that is no
             * longer installed, and "specific app" without one picked, fall back to the dashboard
             * rather than swallowing the request.
             */
            fun packageFor(action: SwipeUpAction, customPackage: String?, impulseHomeInstalled: Boolean): String? =
                    when (action) {
                        IMPULSE_HOME -> IMPULSE_HOME_PACKAGE.takeIf { impulseHomeInstalled }
                        DASHBOARD -> null
                        HAVAL_HOME -> HAVAL_HOME_PACKAGE
                        APP_LAUNCHER -> APP_LAUNCHER_PACKAGE
                        CUSTOM_APP -> customPackage?.takeIf { it.isNotBlank() }
                    }

            /**
             * Buttons to offer: Impulse Home only while installed (or while it is the choice). The
             * Haval app list is no longer offered (owner, 2026-12-04): "Escolher app" picks the app
             * to open instead. A stored app_launcher still works and keeps its button until changed.
             */
            fun options(impulseHomeInstalled: Boolean, current: SwipeUpAction): List<SwipeUpAction> =
                    entries.filter {
                        (it != IMPULSE_HOME || impulseHomeInstalled || current == IMPULSE_HOME) &&
                                (it != APP_LAUNCHER || current == APP_LAUNCHER)
                    }

            fun isImpulseHomeInstalled(pm: android.content.pm.PackageManager): Boolean =
                    try {
                        pm.getPackageInfo(IMPULSE_HOME_PACKAGE, 0)
                        true
                    } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                        false
                    }
        }
    }

    enum class BarVersion(val key: String, val label: String, val description: String) {
        OLD("old", "Clássica (v1.0)", "Layout original com atalhos de AC, botões clássicos e menu lateral"),
        NEW("new", "Moderna (v2.0)", "Novo layout com doca central de até 9 apps, menu de climatização Haval H6 3D e HUDs fluidos");

        companion object {
            /** Moderna is the default when nothing is stored (owner, 2026-12-04). */
            fun fromKey(key: String?): BarVersion = entries.firstOrNull { it.key == key } ?: NEW
        }
    }

    var barVersion by mutableStateOf(BarVersion.NEW.key)

    /** Height of the v2 bar. Independent of [BarVersion]; the classic bar ignores it. */
    enum class BarSize(val key: String, val label: String, val description: String) {
        NORMAL("normal", "Normal", "Altura padrão (60 px)"),
        LARGE("large", "Grande", "Altura 70 px, com ícones e áreas de toque maiores")
    }

    var barSize by mutableStateOf(BarSize.NORMAL.key)

    /** Large bar: how far the side groups move inwards for the current dock (set by the dock). */
    var largeSideInwardDp by mutableStateOf(0f)

    /** Current height of the bar, in dp. Snapshot state: reading it in composition tracks changes. */
    val barHeightDp: Int
        get() = br.com.redesurftank.havalshisuku.utils.BottomBarGeometry.heightDp(barVersion, barSize)

    /**
     * Touch activity on the bar or on one of its popups, for the popup inactivity timeout: bumped when
     * a finger goes down and when the last one lifts; [popupFingerDown] holds the timeout meanwhile.
     */
    var popupTouchTick by mutableStateOf(0)
    var popupFingerDown by mutableStateOf(false)

    data class SwipeHudData(
        val type: SliderType,
        val title: String,
        val valueText: String,
        val fraction: Float,
        val targetCenterX: Float,
        val minLabel: String,
        val maxLabel: String,
        val isFan: Boolean = false,
        val fanSpeed: Int = 0
    )
    var activeSwipeHud by mutableStateOf<SwipeHudData?>(null)
    var isAcMenuExpanded by mutableStateOf(false)

    var activeSliderType by mutableStateOf<SliderType?>(null)
    var sliderPositionX by mutableStateOf(0f)
    var sliderInteractionTrigger by mutableStateOf(0)
    var isSliderDragging by mutableStateOf(false)
    var isVisible by mutableStateOf(true)
    var isDashboardExpanded by mutableStateOf(false)
    var isMenuExpanded by mutableStateOf(false)
    var isSettingsMenuExpanded by mutableStateOf(false)
    var isOverrideMenuExpanded by mutableStateOf(false)
    var selectedPackage by mutableStateOf("")
    var currentPackage by mutableStateOf("")
    /** Packages with a task on display 0 (open, foreground or not); drives the dock's gray underline. */
    var openPackages by mutableStateOf<Set<String>>(emptySet())
    var activeClusterProjectionPackage by mutableStateOf("")
    var mediaTitle by mutableStateOf<String?>(null)
    var mediaArtist by mutableStateOf<String?>(null)
    var mediaAlbum by mutableStateOf<String?>(null)
    var mediaPackageName by mutableStateOf<String?>(null)
    var mediaArtwork by mutableStateOf<Bitmap?>(null)
    var mediaIsPlaying by mutableStateOf(false)
    var mediaIsMuted by mutableStateOf(false)
    var mediaDurationMs by mutableLongStateOf(0L)
    var mediaElapsedMs by mutableLongStateOf(0L)
    var mediaProgressUpdatedAtMs by mutableLongStateOf(0L)
    var mediaCanSeek by mutableStateOf(false)
    var autoHideEnabled by mutableStateOf(false)
    var isFridaRunning by mutableStateOf(false)
    var isDeleteModeEnabled by mutableStateOf(false)
    var isDockEditMode by mutableStateOf(false)
    var isProjectionShortcutEnabled by mutableStateOf(true)
    var dockAddSlotIndex by mutableStateOf<Int?>(null)
    val restoredApps = mutableStateListOf<String>()
    var hasAppsOnSecondaryDisplays by mutableStateOf(false)
    var fanButtonCenterX by mutableStateOf(0f)
    var conducaoCenterX by mutableStateOf(0f)
    var launcherCenterX by mutableStateOf(0f)
    var projectionSlotCenterX by mutableStateOf(0f)

    // Overlay flutuante de CPU/RAM (opt-in). Espelhos observáveis das prefs — UI e service atualizam.
    var resourceOverlayEnabled by mutableStateOf(false)
    var resourceOverlayFontSp by mutableStateOf(14)
    var resourceOverlayCorner by mutableStateOf(3) // 0=sup.esq 1=sup.dir 2=inf.esq 3=inf.dir
    var resourceOverlayX by mutableStateOf(12)
    var resourceOverlayY by mutableStateOf(90)

    /**
     * A phone is linked. Android Auto follows the session value the cluster monitor
     * already publishes. CarPlay follows link-status reads that already run for the
     * system-ui icon. The dock does not poll for either.
     */
    var androidAutoLinked by mutableStateOf(false)
    var carPlayLinked by mutableStateOf(false)
    /** CarPlay's own session (CarPlayNavigationMonitor). The link-status read above is occasional and goes stale. */
    var carPlaySessionActive by mutableStateOf(false)

    fun publishAndroidAutoLinked(linked: Boolean) {
        postOnMain { if (androidAutoLinked != linked) androidAutoLinked = linked }
    }

    fun publishCarPlaySession(active: Boolean) {
        postOnMain { if (carPlaySessionActive != active) carPlaySessionActive = active }
    }

    fun publishCarPlayLinked(linked: Boolean) {
        postOnMain { if (carPlayLinked != linked) carPlayLinked = linked }
    }

    private fun postOnMain(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            block()
        } else {
            android.os.Handler(android.os.Looper.getMainLooper()).post(block)
        }
    }
}
