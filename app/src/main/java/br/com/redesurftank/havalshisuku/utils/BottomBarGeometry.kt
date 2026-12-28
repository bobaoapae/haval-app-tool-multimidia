package br.com.redesurftank.havalshisuku.utils

import android.content.SharedPreferences
import br.com.redesurftank.havalshisuku.models.BottomBarState
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys

/**
 * Height of the bottom bar and the app overscan that goes with it, in dp.
 *
 * Stored overscan values (global default and per-app overrides) always refer to the standard 60dp
 * bar. A taller bar adds the difference on top, so the strip of an app that the bar covers stays the
 * same and saved values never need a migration.
 */
object BottomBarGeometry {
    const val STANDARD_HEIGHT_DP = 60
    /** Owner's pick after the 2026-12-02 renders (70/75/80/90): 90 looked too big, then 80 and 75 too. */
    const val LARGE_HEIGHT_DP = 70

    /** Height the large-bar sizes in largeV2Metrics were drawn for; lower heights blend towards 60. */
    const val LARGE_METRICS_REFERENCE_HEIGHT_DP = 90

    /** Height used for the large size; only the offline renders change it, to compare candidates. */
    @JvmStatic
    @Volatile
    var largeHeightDp: Int = LARGE_HEIGHT_DP

    /** Apps restored to display 0 get their overscan multiplied (20dp x 3 = the standard bar). */
    const val RESTORED_OVERSCAN_MULTIPLIER = 3

    /** The larger size only exists for the v2 bar; the classic bar is always the standard height. */
    @JvmStatic
    fun heightDp(barVersion: String?, barSize: String?): Int =
            if (barVersion == BottomBarState.BarVersion.NEW.key &&
                            barSize == BottomBarState.BarSize.LARGE.key
            ) {
                largeHeightDp
            } else {
                STANDARD_HEIGHT_DP
            }

    /** The multiplier applies to the stored value only; the extra height is added once. */
    @JvmStatic
    fun effectiveOverscanDp(storedDp: Int, barHeightDp: Int, restored: Boolean = false): Int {
        val multiplier = if (restored) RESTORED_OVERSCAN_MULTIPLIER else 1
        return storedDp * multiplier + (barHeightDp - STANDARD_HEIGHT_DP)
    }

    /** Tallest strip at the bottom of display 0 that still reads as "full screen, cut for the bar". */
    const val MAX_FITTED_STRIP_PX = 160

    /**
     * Bottom edge of an app window on display 0: the bar's top edge, or the display's end without it.
     * [adjustPx] is the user's correction for one app, 1 to 1 in pixels: positive ends it higher.
     */
    @JvmStatic
    fun fittedBottomPx(displayHeightPx: Int, barHeightPx: Int, adjustPx: Int = 0): Int =
            if (barHeightPx in 1..MAX_FITTED_STRIP_PX) {
                displayHeightPx - (barHeightPx + adjustPx).coerceIn(0, MAX_FITTED_STRIP_PX)
            } else {
                displayHeightPx
            }

    /**
     * Factory screens that open as a sheet with a size of their own. In a resized window Android moves
     * the sheet 64 px right and 30 px down and cuts it at the window's edge (car, 2026-12-22).
     */
    private val FACTORY_SHEETS =
            setOf(
                    "com.beantechs.settings",
                    "com.beantechs.vehiclecenter",
                    "com.beantechs.energyassistant",
                    "com.beantechs.hvac"
            )

    /**
     * The factory app list drops the names under its icons when its window gets shorter. Ending it 15 px
     * above the display's end (owner's pick, 2026-12-22) leaves names on two lines down to y=650, the top
     * of the large bar, so the same window suits both bar sizes; only the page dots go behind the bar.
     */
    private const val FACTORY_APP_LIST = "com.beantechs.applist"
    private const val APP_LIST_STRIP_PX = 15

    /**
     * Apps that look right only in a window nobody resized: they keep the full display and run on
     * behind the bar, unless the user corrects their height.
     */
    @JvmStatic
    fun keepsFullDisplay(packageName: String, adjustPx: Int = 0): Boolean =
            adjustPx == 0 && packageName in FACTORY_SHEETS

    /** [fittedBottomPx] for one app; the app list has the same end for every bar height. */
    @JvmStatic
    fun bottomFor(packageName: String, displayHeightPx: Int, barHeightPx: Int, adjustPx: Int = 0): Int =
            if (packageName == FACTORY_APP_LIST && barHeightPx > 0) {
                displayHeightPx - (APP_LIST_STRIP_PX + adjustPx).coerceIn(0, MAX_FITTED_STRIP_PX)
            } else {
                fittedBottomPx(displayHeightPx, barHeightPx, adjustPx)
            }

    /** Corrections that still change something: from under the whole bar to the tallest strip. */
    @JvmStatic
    fun adjustRangePx(barHeightPx: Int): IntRange = -barHeightPx..(MAX_FITTED_STRIP_PX - barHeightPx)

    /** Key of the correction inside a package's entry of the saved per-app bar settings. */
    const val ADJUST_KEY = "heightAdjust"

    /**
     * System overscan for display 0. Android applies it once, twice or three times depending on the
     * app and on what ran before (car, 2026-12-21), so apps are fitted by resizing their window
     * instead and overscan stays 0. Two exceptions: the keyboard is a window of its own that only
     * overscan moves above the bar, and CarPlay / Android Auto keep the value they always had.
     */
    @JvmStatic
    fun overscanPx(
            barVisible: Boolean,
            screenOn: Boolean,
            projectionOverscanPx: Int?,
            keyboardVisible: Boolean,
            barHeightPx: Int
    ): Int =
            when {
                !barVisible || !screenOn -> 0
                projectionOverscanPx != null -> projectionOverscanPx
                keyboardVisible -> barHeightPx
                else -> 0
            }

    private val STACK_LINE =
            Regex("""Stack id=(\d+) bounds=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\] displayId=(\d+)""")
    private val TASK_LINE = Regex("""taskId=\d+:\s*([a-zA-Z0-9._]+)/""")

    /**
     * Display 0 stacks from `am stack list` whose window is full width but does not end at
     * their target, as stack id to target. Popups and windows the user sized (any other rectangle) are
     * left alone, and so is a stack holding a package for which [bottomFor] gives null. A package in
     * [keepsFull] is right at the full display; once resized it can only follow the bar.
     */
    @JvmStatic
    fun stacksToFit(
            stackList: String,
            displayWidth: Int,
            displayHeight: Int,
            keepsFull: (String) -> Boolean = { false },
            bottomFor: (String) -> Int?
    ): Map<Int, Int> {
        val packages = linkedMapOf<Int, MutableSet<String>>()
        val bottoms = mutableMapOf<Int, Int>()
        var current: Int? = null
        for (line in stackList.lineSequence()) {
            val stack = STACK_LINE.find(line)
            if (stack != null) {
                val v = stack.groupValues.drop(1).map { it.toInt() }
                val fullWidth = v[1] == 0 && v[2] == 0 && v[3] == displayWidth
                val bottom = v[4]
                val fitted = bottom in (displayHeight - MAX_FITTED_STRIP_PX)..displayHeight
                bottoms[v[0]] = bottom
                current = v[0].takeIf { v[5] == 0 && fullWidth && fitted }
                continue
            }
            if (line.contains("Stack id=")) {
                current = null
                continue
            }
            val id = current ?: continue
            TASK_LINE.find(line)?.let { packages.getOrPut(id) { mutableSetOf() }.add(it.groupValues[1]) }
        }
        val targets = linkedMapOf<Int, Int>()
        for ((id, names) in packages) {
            val wanted = names.map(bottomFor)
            val target = wanted.first() // the task in front
            if (bottoms[id] == displayHeight && keepsFull(names.first())) continue
            if (target != null && null !in wanted && target != bottoms[id]) targets[id] = target
        }
        return targets
    }

    /** An app screen on display 0: its stack and that stack's end, its package and the activity on top. */
    data class FrontScreen(val stackId: Int, val packageName: String, val activity: String, val bottom: Int)

    private val TOP_ACTIVITY = Regex("""topActivity=ComponentInfo\{([^}]+)\}""")

    /**
     * The visible full-width stack in front on display 0, or null when there is none. Popups and picture-in-picture videos float over it and are passed
     * over. `am stack list` goes from front to back.
     */
    @JvmStatic
    fun frontScreen(stackList: String, displayWidth: Int): FrontScreen? {
        var stack: List<Int>? = null
        for (line in stackList.lineSequence()) {
            if (line.contains("Stack id=")) {
                stack = STACK_LINE.find(line)?.groupValues?.drop(1)?.map { it.toInt() }
                continue
            }
            val v = stack?.takeIf { it[5] == 0 } ?: continue
            val task = TASK_LINE.find(line) ?: continue
            if (!line.contains("visible=true")) continue
            val fullWidth = v[1] == 0 && v[2] == 0 && v[3] == displayWidth
            if (!fullWidth) continue
            val packageName = task.groupValues[1]
            val activity = TOP_ACTIVITY.find(line)?.groupValues?.get(1) ?: packageName
            return FrontScreen(v[0], packageName, activity, v[4])
        }
        return null
    }

    /** For callers that run before the bar service has loaded [BottomBarState] (boot, settings). */
    @JvmStatic
    fun heightDpFromPrefs(prefs: SharedPreferences): Int =
            heightDp(
                    prefs.getString(SharedPreferencesKeys.BOTTOM_BAR_VERSION.key, null),
                    prefs.getString(SharedPreferencesKeys.BOTTOM_BAR_SIZE.key, null)
            )
}
