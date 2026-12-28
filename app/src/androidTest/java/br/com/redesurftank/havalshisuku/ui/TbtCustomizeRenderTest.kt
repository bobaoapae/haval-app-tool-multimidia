package br.com.redesurftank.havalshisuku.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.models.TbtOwner
import br.com.redesurftank.havalshisuku.models.ThemeTurnByTurn
import br.com.redesurftank.havalshisuku.ui.components.TbtCardCustomizeDialog
import br.com.redesurftank.havalshisuku.ui.screens.TelasTab
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Screenshots of the Telas cluster rows and the turn-by-turn card's Personalizar popup (owner,
 * 2026-12-04), to review them without the car. Set the emulator to the head unit first:
 * `adb shell wm size 1920x720` and `adb shell wm density 160`. Saved in files/hud-renders.
 */
@RunWith(AndroidJUnit4::class)
class TbtCustomizeRenderTest {
    @get:Rule
    val compose = createComposeRule()

    private val target get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        App::class.java.getDeclaredField("sApplication").apply { isAccessible = true }
            .set(null, target.applicationContext as Application)
        App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean(SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION.key, true)
            .putBoolean(SharedPreferencesKeys.CLUSTER_PROJECTION_OPENS_DASHBOARD.key, true)
            .commit()
    }

    private fun shoot(name: String, settleMs: Long) {
        compose.waitForIdle()
        Thread.sleep(settleMs)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(target.filesDir, "hud-renders").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun renderTelasRows() {
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0A))) { TelasTab() }
        }
        compose.waitForIdle()
        // Scroll to the cluster rows (below the themes).
        compose.onRoot().performTouchInput { swipeUp(startY = bottom - 40f, endY = bottom - 520f, durationMillis = 600) }
        shoot("telas_1_rows", 1500)
    }

    @Test
    fun renderCustomizeDialog() {
        val prefs = App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
        compose.setContent {
            TbtCardCustomizeDialog(
                prefs = prefs,
                themeTurnByTurn = ThemeTurnByTurn(TbtOwner.HOST, centerX = 960, top = 80),
                isLegacySport = false,
                enabled = true,
                onDismiss = {}
            )
        }
        // The WebView loads, then the card script goes in: give it time.
        shoot("telas_2_tbt_customize", 4000)
    }
}
