package br.com.redesurftank.havalshisuku.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class BottomBarGeometryTest {

    @Test
    fun height_largeOnlyAppliesToTheModernBar() {
        assertEquals(70, BottomBarGeometry.heightDp("new", "large"))
        assertEquals(60, BottomBarGeometry.heightDp("new", "normal"))
        assertEquals(60, BottomBarGeometry.heightDp("old", "large"))
        assertEquals(60, BottomBarGeometry.heightDp(null, null))
        assertEquals(60, BottomBarGeometry.heightDp("new", "unknown"))
    }

    @Test
    fun overscan_standardBarKeepsStoredValues() {
        assertEquals(20, BottomBarGeometry.effectiveOverscanDp(20, 60))
        assertEquals(0, BottomBarGeometry.effectiveOverscanDp(0, 60))
        assertEquals(60, BottomBarGeometry.effectiveOverscanDp(20, 60, restored = true))
    }

    @Test
    fun overscan_largeBarCoversTheSameStripOfTheApp() {
        for (stored in listOf(0, 20, 45, 60)) {
            assertEquals(
                60 - BottomBarGeometry.effectiveOverscanDp(stored, 60),
                90 - BottomBarGeometry.effectiveOverscanDp(stored, 90)
            )
        }
    }

    @Test
    fun overscan_restoredAppEndsExactlyAtTheLargeBar() {
        assertEquals(90, BottomBarGeometry.effectiveOverscanDp(20, 90, restored = true))
    }

    @Test
    fun overscan_youTubeMusicAlwaysGetsTheRestoredMultiplier() {
        val ytMusic = "app.revanced.android.apps.youtube.music"
        assertEquals(true, BottomBarGeometry.usesRestoredOverscan(ytMusic, restored = false))
        assertEquals(true, BottomBarGeometry.usesRestoredOverscan("com.google.android.apps.youtube.music", false))
        assertEquals(false, BottomBarGeometry.usesRestoredOverscan("org.mozilla.firefox", false))
        assertEquals(true, BottomBarGeometry.usesRestoredOverscan("org.mozilla.firefox", true))
        assertEquals(false, BottomBarGeometry.usesRestoredOverscan(null, false))
        // 20 dp override on the 70 dp bar: 70 dp, the bar's full height, on every launch.
        assertEquals(
            70,
            BottomBarGeometry.effectiveOverscanDp(20, 70, BottomBarGeometry.usesRestoredOverscan(ytMusic, false))
        )
    }
}
