package br.com.redesurftank.havalshisuku.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.models.BottomBarState
import br.com.redesurftank.havalshisuku.models.DisplayAppConfig
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.ui.components.BottomBarContent
import br.com.redesurftank.havalshisuku.ui.components.BottomBarMenus
import br.com.redesurftank.havalshisuku.utils.BottomBarGeometry
import com.google.gson.Gson
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Screenshots of the v2 bottom bar in both sizes, and the popup inactivity timeout, without the car.
 * Run with HudRenderRunner; set the emulator to the head unit's screen first
 * (`wm size 1920x720`, `wm density 160`). Saved in files/bar-renders.
 */
@RunWith(AndroidJUnit4::class)
class BottomBarRenderTest {
    @get:Rule
    val compose = createComposeRule()

    private val target get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun prepare() {
        // HudRenderRunner uses a plain Application; the bar only needs App's contexts.
        App::class.java.getDeclaredField("sApplication").apply { isAccessible = true }
            .set(null, target.applicationContext as Application)
        val field = ServiceManager::class.java.getDeclaredField("dataCache").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(ServiceManager.getInstance()) as MutableMap<String, String>
        cache["car.hvac.driver_temperature"] = "23.5"
        cache["car.hvac.pass_temperature"] = "22.0"
        cache["car.hvac.fan_speed"] = "4"
        cache["car.hvac.power_mode"] = "1"
        cache["sys.settings.audio.media_volume"] = "17"
        cache["car.comfort_setting.driver_seat_ventilation_level"] = "2"
        with(BottomBarState) {
            barVersion = BottomBarState.BarVersion.NEW.key
            barSize = BottomBarState.BarSize.NORMAL.key
            overlayWindowWidthPx = 1920
            overlayLeftGutterPx = 128
            leftNavPaneShown = true
            isVisible = true
            isAcMenuExpanded = false
            isSettingsMenuExpanded = false
            isDockEditMode = false
            activeSwipeHud = null
            popupFingerDown = false
            currentPackage = "app3"
            openPackages = setOf("app1", "app3")
        }
    }

    private fun apps(count: Int) {
        val icons = listOf("youtube", "youtube_music", "gwm")
        val configs = (0 until count).map {
            DisplayAppConfig("app$it", "", 0, 0, 0, 1920, 720, substituteIcon = icons[it % icons.size])
        }
        App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE).edit()
            .putString(SharedPreferencesKeys.DISPLAY_APP_CONFIGS.key, Gson().toJson(configs)).commit()
    }

    private fun content(menus: Boolean = false) = compose.setContent {
        Box(Modifier.fillMaxSize().background(Color(0xFF334455)), contentAlignment = Alignment.BottomCenter) {
            BottomBarContent()
            if (menus) BottomBarMenus()
        }
    }

    private fun shoot(name: String) {
        compose.mainClock.advanceTimeBy(1_000)
        Thread.sleep(600)
        val dir = File(target.filesDir, "bar-renders").apply { mkdirs() }
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bmp ->
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun render(count: Int) {
        compose.mainClock.autoAdvance = false
        apps(count)
        content()
        shoot("normal_$count")
        BottomBarState.barSize = BottomBarState.BarSize.LARGE.key
        shoot("large_$count")
    }

    /** Candidate heights for the large size, side by side; the shipped one stays 90 until chosen. */
    @Test
    fun renderCandidateHeights() {
        compose.mainClock.autoAdvance = false
        apps(7)
        BottomBarState.isMenuExpanded = false
        BottomBarState.barSize = BottomBarState.BarSize.LARGE.key
        try {
            BottomBarGeometry.largeHeightDp = 70
            content(menus = true)
            for (h in listOf(70, 75, 80, 90)) {
                BottomBarGeometry.largeHeightDp = h
                // barHeightDp is not snapshot state for the override: nudge the size to recompose.
                BottomBarState.barSize = BottomBarState.BarSize.NORMAL.key
                compose.mainClock.advanceTimeBy(100)
                BottomBarState.barSize = BottomBarState.BarSize.LARGE.key
                shoot("height_${h}_7apps")
            }
            BottomBarState.isMenuExpanded = true
            shoot("height_90_apps_menu")
            BottomBarState.isMenuExpanded = false
            BottomBarState.isAcMenuExpanded = true
            shoot("height_90_ac_menu")
            BottomBarState.isAcMenuExpanded = false
            BottomBarGeometry.largeHeightDp = 75
            BottomBarState.barSize = BottomBarState.BarSize.NORMAL.key
            compose.mainClock.advanceTimeBy(100)
            BottomBarState.barSize = BottomBarState.BarSize.LARGE.key
            BottomBarState.isAcMenuExpanded = true
            shoot("height_75_ac_menu")
        } finally {
            BottomBarGeometry.largeHeightDp = BottomBarGeometry.LARGE_HEIGHT_DP
            BottomBarState.isMenuExpanded = false
        }
    }

    /** Automatic Max A/C running: MAX beside the fan and MAX AUTO ON in the A/C menu. */
    @Test
    fun renderMaxAc() {
        compose.mainClock.autoAdvance = false
        apps(7)
        val active = ServiceManager::class.java.getDeclaredField("isMaxAcActive").apply { isAccessible = true }
        active.setBoolean(ServiceManager.getInstance(), true)
        try {
            BottomBarState.isAcMenuExpanded = true
            content(menus = true)
            shoot("maxac_normal")
            BottomBarState.barSize = BottomBarState.BarSize.LARGE.key
            shoot("maxac_large")
        } finally {
            active.setBoolean(ServiceManager.getInstance(), false)
            BottomBarState.isAcMenuExpanded = false
        }
    }

    @Test fun render4Apps() = render(4)

    @Test fun render7Apps() = render(7)

    @Test
    fun renderLargeEditAndMenus() {
        compose.mainClock.autoAdvance = false
        apps(5)
        BottomBarState.barSize = BottomBarState.BarSize.LARGE.key
        BottomBarState.isDockEditMode = true
        content(menus = true)
        shoot("large_edit")
        BottomBarState.isDockEditMode = false
        BottomBarState.isAcMenuExpanded = true
        shoot("large_ac_menu")
        BottomBarState.isAcMenuExpanded = false
        BottomBarState.isSettingsMenuExpanded = true
        shoot("large_modes")
    }

    @Test
    fun popupClosesAfterFiveSecondsWithoutTouch_andTouchRestartsTheWait() {
        compose.mainClock.autoAdvance = false
        apps(4)
        content(menus = true)
        compose.mainClock.advanceTimeBy(500)
        BottomBarState.isAcMenuExpanded = true
        compose.mainClock.advanceTimeBy(4_000)
        assertTrue(BottomBarState.isAcMenuExpanded)

        // On the menu, so it is not an outside tap. A held finger keeps it open.
        val x = 420f
        compose.onRoot().performTouchInput { down(Offset(x, height - 120f)) }
        compose.mainClock.advanceTimeBy(8_000)
        assertTrue("held finger", BottomBarState.isAcMenuExpanded)
        compose.onRoot().performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(4_500)
        assertTrue("wait restarts on release", BottomBarState.isAcMenuExpanded)
        compose.mainClock.advanceTimeBy(1_500)
        assertFalse("closed after 5 s", BottomBarState.isAcMenuExpanded)
    }

    @Test
    fun modesPopupAlsoCloses() {
        compose.mainClock.autoAdvance = false
        apps(4)
        content(menus = true)
        BottomBarState.isSettingsMenuExpanded = true
        compose.mainClock.advanceTimeBy(6_000)
        assertFalse(BottomBarState.isSettingsMenuExpanded)
    }
}
