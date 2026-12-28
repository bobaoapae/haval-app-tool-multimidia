package br.com.redesurftank.havalshisuku.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.models.ThemeConfig
import br.com.redesurftank.havalshisuku.models.ThemeMetadata
import br.com.redesurftank.havalshisuku.ui.screens.ThemeSettingsDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Screenshots of the theme settings dialog (Telas) with VectorGT's own settings, the longest option lists of any theme.
 * Set the emulator to the head unit first: `adb shell wm size 1920x720` and `adb shell wm density 160`.
 */
@RunWith(AndroidJUnit4::class)
class ThemeSettingsRenderTest {
    @get:Rule
    val compose = createComposeRule()

    private fun combo(id: String, label: String, group: String, vararg options: String) =
        ThemeConfig(id, label, "combo", options.first(), id, options.toList(), group)

    private fun shoot(name: String) {
        compose.waitForIdle()
        Thread.sleep(600)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "hud-renders").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun renderVectorGT() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        App::class.java.getDeclaredField("sApplication").apply { isAccessible = true }
            .set(null, target.applicationContext as Application)
        val theme = ThemeMetadata(
            name = "VectorGT", description = "", version = "1", thumbnailUrl = "", folderName = "VectorGT",
            configurations = listOf(
                combo("color", "Cor", "Aparência", "Adaptativo", "Azul Polar", "Vermelho Sport", "Violeta"),
                combo("wall", "Papel de parede", "Aparência", "Gradiente", "Prisma", "Fluxo", "Matriz"),
                combo("sheets", "Cor das barras (modo Normal)", "Aparência",
                    "Dourado", "Azul gelo", "Bronze", "Azul M", "Platina", "Grafite e ciano"),
                combo("bars", "Animação das barras", "Aparência", "Reflexos", "Listras", "Brilho", "Pirâmides"),
                ThemeConfig("odometer", "Hodômetro", "boolean", "true", "odometer", group = "Informações"),
                combo("temps", "Temperaturas", "Informações", "Externa", "Interna e externa"),
                combo("clock", "Formato da hora", "Informações", "24h", "12h")
            )
        )
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF13151A))) { ThemeSettingsDialog(theme, onDismiss = {}) }
        }
        shoot("theme_settings_1")
        compose.onAllNodesWithText("Informações").onFirst().performClick()
        shoot("theme_settings_2")
    }
}
