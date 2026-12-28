package br.com.redesurftank.havalshisuku.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.redesurftank.havalshisuku.models.ThemeMetadata
import br.com.redesurftank.havalshisuku.ui.screens.CompactThemeCard
import br.com.redesurftank.havalshisuku.ui.screens.rememberThemePreviewSteps
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Frames of the Telas theme cards changing pictures, on the real clock. Push the packages' pictures
 * first: `adb push <Themes/v1.0/X/thumb-*.webp> /data/local/tmp/theme-previews/X/`. "Broken" has a
 * second picture that does not exist: it must be skipped, never shown empty. Saved in hud-renders.
 */
@RunWith(AndroidJUnit4::class)
class ThemeCardSlideshowRenderTest {
    @Test
    fun cardsChangeOneAfterTheOther() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val root = "/data/local/tmp/theme-previews"
        fun theme(name: String, pictures: List<String>) = ThemeMetadata(
            name, "", "1.0.0", "", folderName = name, isDownloaded = true, thumbnails = pictures)
        val themes = listOf("VectorGT", "G20", "RR", "ApexGT", "Default", "minimalist").map { name ->
            theme(name, (1..3).map { "$root/$name/thumb-$it.webp" })
        } + theme("Broken", listOf("$root/G20/thumb-1.webp", "$root/none.webp", "$root/G20/thumb-3.webp"))
        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { it.setContentForTest(themes) }
        val start = System.currentTimeMillis()
        val dir = File(instrumentation.targetContext.filesDir, "hud-renders").apply { mkdirs() }
        for (at in listOf(3000L, 5900L, 8500L, 13200L, 16000L, 23500L)) {
            Thread.sleep((start + at - System.currentTimeMillis()).coerceAtLeast(0))
            instrumentation.uiAutomation.takeScreenshot()?.let { shot ->
                File(dir, "themes_%05d.png".format(at)).outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        scenario.close()
    }

    private fun ComponentActivity.setContentForTest(themes: List<ThemeMetadata>) {
        // No Compose test rule: it puts every ComposeView on a test clock, where the 5 s waits never pass.
        val view = androidx.compose.ui.platform.ComposeView(this)
        setContentView(view)
        view.setContent {
            val steps = rememberThemePreviewSteps(themes)
            FlowRow(
                modifier = Modifier.fillMaxSize().background(Color.Black),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                themes.forEachIndexed { index, theme ->
                    CompactThemeCard(theme = theme, isDownloaded = true, isSelected = index == 0, hasUpdate = false,
                        isDownloading = false, canDelete = false, previewStep = steps[theme.folderName] ?: 0,
                        onAction = {}, onUpdate = {}, onDelete = {})
                }
            }
        }
    }
}
