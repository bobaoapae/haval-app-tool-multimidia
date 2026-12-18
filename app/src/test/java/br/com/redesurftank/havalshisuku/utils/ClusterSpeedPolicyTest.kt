package br.com.redesurftank.havalshisuku.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.floor

class ClusterSpeedPolicyTest {
    /** getAdjustedSpeed in cluster-widgets/source/v1.0/shared/car/carDerivations.js, adjustment off. */
    private fun themeFormula(value: String): Int {
        val speed = value.toDouble()
        return floor(speed * 1.07 - (speed / 180.0) * 0.02).toInt()
    }

    @Test fun everyV1ThemeEndsOnTheGaugeSpeed() {
        for (shown in 0..300) assertEquals(shown, themeFormula(ClusterSpeedPolicy.themeInput(shown)))
    }

    @Test fun stoppedStaysExactlyZero() {
        assertEquals("0", ClusterSpeedPolicy.themeInput(0))
        assertEquals(0, ClusterSpeedPolicy.displayed(0.0))
    }
}
