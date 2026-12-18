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

    /**
     * Apps that always get the restored multiplier. YouTube Music only cleared the bar after a
     * move back from the cluster (restored, x3) and sat under it after a plain launch; the owner
     * chose the x3 value for every launch (2026-12-18).
     */
    private val ALWAYS_RESTORED_OVERSCAN_PACKAGES = setOf(
            "app.revanced.android.apps.youtube.music",
            "com.google.android.apps.youtube.music"
    )

    /** Whether [packageName] gets the restored multiplier: restored now, or always. */
    @JvmStatic
    fun usesRestoredOverscan(packageName: String?, restored: Boolean): Boolean =
            restored || packageName in ALWAYS_RESTORED_OVERSCAN_PACKAGES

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

    /** For callers that run before the bar service has loaded [BottomBarState] (boot, settings). */
    @JvmStatic
    fun heightDpFromPrefs(prefs: SharedPreferences): Int =
            heightDp(
                    prefs.getString(SharedPreferencesKeys.BOTTOM_BAR_VERSION.key, null),
                    prefs.getString(SharedPreferencesKeys.BOTTOM_BAR_SIZE.key, null)
            )
}
