package br.com.redesurftank.havalshisuku.managers

import br.com.redesurftank.havalshisuku.managers.LeftBarAcTapPolicy.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeftBarAcTapPolicyTest {

    @Test
    fun onlyTheCarsOwnAcIconCounts() {
        assertTrue(LeftBarAcTapPolicy.isAcButton("com.android.systemui", "air_wind_button"))
        assertFalse(LeftBarAcTapPolicy.isAcButton("com.android.systemui", "vehicle_control_button"))
        assertFalse(LeftBarAcTapPolicy.isAcButton("com.android.systemui", null))
        assertFalse(LeftBarAcTapPolicy.isAcButton("com.havalh6.viewer", "air_wind_button"))
        assertFalse(LeftBarAcTapPolicy.isAcButton(null, "air_wind_button"))
    }

    /** With the factory app enabled the car opens it; a popup of ours would land on top. */
    @Test
    fun theFactoryScreenIsLeftAloneWhenItCanOpen() {
        assertEquals(Target.NONE, LeftBarAcTapPolicy.target(false, homePanel = true, barMenu = true))
    }

    @Test
    fun impulseHomeComesBeforeTheBarMenu() {
        assertEquals(Target.HOME_PANEL, LeftBarAcTapPolicy.target(true, homePanel = true, barMenu = true))
        assertEquals(Target.BAR_MENU, LeftBarAcTapPolicy.target(true, homePanel = false, barMenu = true))
        assertEquals(Target.NONE, LeftBarAcTapPolicy.target(true, homePanel = false, barMenu = false))
    }

    @Test
    fun aDoubleTapDoesNotCloseWhatItOpened() {
        assertFalse(LeftBarAcTapPolicy.isRepeat(nowMs = 100L, lastHandledMs = 0L))
        assertTrue(LeftBarAcTapPolicy.isRepeat(nowMs = 1_134L, lastHandledMs = 1_000L))
        assertFalse(LeftBarAcTapPolicy.isRepeat(nowMs = 1_300L, lastHandledMs = 1_000L))
    }

    @Test
    fun reRegisteringKeepsOtherAppsServices() {
        assertEquals(
            "com.havalh6.viewer/.Hit",
            LeftBarAcTapPolicy.withoutPackage("com.havalh6.viewer/.Hit:a.b/.S:a.b/a.b.S", "a.b")
        )
        assertEquals("a.bc/.S", LeftBarAcTapPolicy.withoutPackage("a.bc/.S:a.b/.S", "a.b"))
    }
}
