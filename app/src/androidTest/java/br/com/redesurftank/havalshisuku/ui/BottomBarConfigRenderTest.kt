package br.com.redesurftank.havalshisuku.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.models.BottomBarState
import br.com.redesurftank.havalshisuku.models.DisplayAppConfig
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.ui.components.BottomBarContent
import br.com.redesurftank.havalshisuku.utils.BottomBarGeometry
import com.google.gson.Gson
import br.com.redesurftank.havalshisuku.ui.components.BottomBarConfigDialog
import br.com.redesurftank.havalshisuku.ui.components.BottomBarConfigureButton
import br.com.redesurftank.havalshisuku.ui.components.BottomBarPreview
import br.com.redesurftank.havalshisuku.ui.components.GroupedSettingsLayout
import br.com.redesurftank.havalshisuku.ui.components.SettingItem
import androidx.compose.foundation.layout.Column
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Screenshots of the bar's summary card and config dialog (owner, 2026-12-03), to review them
 * without the car. Set the emulator to the head unit first: `adb shell wm size 1920x720` and
 * `adb shell wm density 160`. Saved in files/hud-renders, like HudSettingsRenderTest's.
 */
@RunWith(AndroidJUnit4::class)
class BottomBarConfigRenderTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String) {
        compose.waitForIdle()
        Thread.sleep(600)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "hud-renders").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * Regenerates the bar pictures the config dialog shows (res/drawable-nodpi/bar_preview_*.webp):
     * the real BottomBarContent, cropped to the bar. Pull files/hud-renders/bar_preview_*.webp and
     * copy them into res/drawable-nodpi whenever the bar's look changes.
     */
    @Test
    fun renderRealBarsForPreviews() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        App::class.java.getDeclaredField("sApplication").apply { isAccessible = true }
            .set(null, target.applicationContext as Application)
        val field = ServiceManager::class.java.getDeclaredField("dataCache").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(ServiceManager.getInstance()) as MutableMap<String, String>
        cache["car.hvac.driver_temperature"] = "22.5"
        cache["car.hvac.pass_temperature"] = "22.5"
        cache["car.hvac.fan_speed"] = "3"
        cache["car.hvac.power_mode"] = "1"
        cache["sys.settings.audio.media_volume"] = "15"
        val icons = listOf("youtube", "youtube_music", "gwm")
        val configs = (0 until 5).map {
            DisplayAppConfig("app$it", "", 0, 0, 0, 1920, 720, substituteIcon = icons[it % icons.size])
        }
        App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE).edit()
            .putString(SharedPreferencesKeys.DISPLAY_APP_CONFIGS.key, Gson().toJson(configs)).commit()
        with(BottomBarState) {
            overlayWindowWidthPx = 1920
            overlayLeftGutterPx = 128
            leftNavPaneShown = true
            isVisible = true
            isAcMenuExpanded = false
            isSettingsMenuExpanded = false
            isDockEditMode = false
            activeSwipeHud = null
            currentPackage = "app1"
            openPackages = setOf("app1")
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF334455)), contentAlignment = Alignment.BottomCenter) {
                BottomBarContent()
            }
        }
        listOf(
            Triple("bar_preview_classic", BottomBarState.BarVersion.OLD.key, BottomBarState.BarSize.NORMAL.key),
            Triple("bar_preview_modern", BottomBarState.BarVersion.NEW.key, BottomBarState.BarSize.NORMAL.key),
            Triple("bar_preview_modern_large", BottomBarState.BarVersion.NEW.key, BottomBarState.BarSize.LARGE.key)
        ).forEach { (name, version, size) ->
            BottomBarState.barVersion = version
            BottomBarState.barSize = size
            // Switching bars animates: let it finish before the shot.
            repeat(4) { compose.mainClock.advanceTimeBy(1_000); Thread.sleep(400) }
            val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return@forEach
            val barPx = (BottomBarGeometry.heightDp(version, size) * target.resources.displayMetrics.density).toInt()
            val strip = Bitmap.createBitmap(shot, 0, shot.height - barPx, shot.width, barPx)
            val dir = File(target.filesDir, "hud-renders").apply { mkdirs() }
            File(dir, "$name.webp").outputStream().use { strip.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
        }
    }

    /** The Configurações row with the bar on (button by the switch) and off (picture dimmed). */
    @Test
    fun renderSummaryCard() {
        compose.setContent {
            Box(Modifier.background(Color(0xFF13151A)).padding(24.dp).width(1100.dp)) {
                Column {
                    listOf(true, false).forEach { on ->
                        Box(Modifier.height(260.dp)) {
                            GroupedSettingsLayout(
                                items = listOf(
                                    SettingItem(
                                        title = "Habilitar barra inferior de rápido acesso",
                                        description = "Cria uma barra inferior fixa com atalhos para ar condicionado e outras funções",
                                        checked = on,
                                        onCheckedChange = {},
                                        headerAction = if (on) { { BottomBarConfigureButton(onClick = {}) } } else null,
                                        alwaysShowCustomContent = true,
                                        customContent = {
                                            BottomBarPreview(
                                                BottomBarState.BarVersion.NEW.key,
                                                BottomBarState.BarSize.NORMAL.key,
                                                enabled = on
                                            )
                                        }
                                    )
                                )
                            )
                        }
                    }
                }
            }
        }
        shoot("bar_config_1_summary")
    }

    @Test
    fun renderDialogModern() = renderDialog("bar_config_2_dialog_modern", BottomBarState.BarVersion.NEW.key, hideNavPane = true)

    @Test
    fun renderDialogClassic() = renderDialog("bar_config_3_dialog_classic", BottomBarState.BarVersion.OLD.key, hideNavPane = false)

    private fun renderDialog(name: String, startVersion: String, hideNavPane: Boolean) {
        // The behaviour previews loop forever, so the UI never idles: drive the clock by hand and
        // shoot mid-loop (auto-hide: bar gone; side pane: back in).
        compose.mainClock.autoAdvance = false
        compose.setContent {
            var version by remember { mutableStateOf(startVersion) }
            var size by remember { mutableStateOf(BottomBarState.BarSize.NORMAL.key) }
            var autoHide by remember { mutableStateOf(true) }
            var hidePane by remember { mutableStateOf(hideNavPane) }
            var swipe by remember { mutableStateOf(BottomBarState.SwipeUpAction.HAVAL_HOME.key) }
            BottomBarConfigDialog(
                version = version, size = size, autoHide = autoHide, hideNavPane = hidePane,
                swipeUpAction = swipe, swipeUpPackage = "",
                onVersionChange = { version = it }, onSizeChange = { size = it },
                onAutoHideChange = { autoHide = it }, onHideNavPaneChange = { hidePane = it },
                onSwipeUpChange = { swipe = it.key }, onDismiss = {}
            )
        }
        repeat(4) { compose.mainClock.advanceTimeBy(500); Thread.sleep(300) }
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "hud-renders").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
