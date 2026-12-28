package br.com.redesurftank.havalshisuku.radar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class RadarDisplayPolicyTest {
    private val camera = RadarCamera(0.004, 0.0, 80, null, RadarCamera.Source.OSM)
    private val booleans = listOf(false, true)

    private fun alert(over: Boolean) =
        RadarAlertEngine.Alert(camera, 200, 80, over, RadarAlertEngine.Phase.APPROACH, false)

    @Test fun destinationsAndFiltersAreIndependentOfSoundPreference() {
        for (showHud in booleans) for (showTheme in booleans)
            for (hudOnlyOver in booleans) for (themeOnlyOver in booleans)
                for (over in booleans) for (soundOnlyOver in booleans) {
                    val config = RadarConfig(
                        showOnHud = showHud,
                        showOnTheme = showTheme,
                        hudOnlyOverLimit = hudOnlyOver,
                        themeOnlyOverLimit = themeOnlyOver,
                        soundOnlyOverLimit = soundOnlyOver
                    )
                    val current = alert(over)
                    val output = RadarDisplayPolicy.select(current, config)
                    assertSame(current.takeIf { showHud && (!hudOnlyOver || over) }, output.hud)
                    assertSame(current.takeIf { showTheme && (!themeOnlyOver || over) }, output.theme)
                }
    }

    @Test fun defaultsShowBelowLimitAndInactiveAlertClearsBothDestinations() {
        val current = alert(false)
        val config = RadarConfig()
        val output = RadarDisplayPolicy.select(current, config)
        assertSame(current, output.hud)
        assertSame(current, output.theme)
        assertEquals(RadarDisplayPolicy.Outputs(null, null), RadarDisplayPolicy.select(null, config))
    }

    @Test fun demoOverridesDestinationSwitchesButKeepsTheirFilters() {
        val config = RadarConfig(showOnHud = false, showOnTheme = false, hudOnlyOverLimit = true)
        val below = RadarDisplayPolicy.select(alert(false), config, showHud = true, showTheme = true)
        assertNull(below.hud)
        assertNotNull(below.theme)
        val above = RadarDisplayPolicy.select(alert(true), config, showHud = true, showTheme = true)
        assertNotNull(above.hud)
        assertNotNull(above.theme)
    }
}
