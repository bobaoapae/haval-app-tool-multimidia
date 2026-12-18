package br.com.redesurftank.havalshisuku.managers

import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry.Directions
import br.com.redesurftank.havalshisuku.managers.NavigationSource.ANDROID_AUTO
import br.com.redesurftank.havalshisuku.managers.NavigationSource.CARPLAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shared navigation owner: what the HUD and the theme key get. With Android Auto alone the
 * theme sequence must equal what AndroidAutoClusterController published before (same Publisher).
 */
class NavigationOwnershipCoreTest {
    private val inactive = AndroidAutoNavigationTelemetry.inactive()
    private val aa = Directions(active = true, street = "Av. Brasil", distance = "250 m", distanceM = 250,
        turn = "TURN_LEFT", turnId = 3)
    private val cp = Directions(active = true, street = "Rua das Flores", distance = "300 m")

    /** The pre-change Android Auto path: one Publisher, onUpdate per update, reset + inactive on stop. */
    private class OldAndroidAutoPath {
        val publisher = AndroidAutoNavigationTelemetry.Publisher()
        fun update(d: Directions, now: Long): String? = publisher.onUpdate(d, now)
        fun flush(now: Long): String? = publisher.flushPending(now)
        fun sessionStop(): String { publisher.reset(); return inactive().toJson() }
        private fun inactive() = AndroidAutoNavigationTelemetry.inactive()
    }

    @Test fun `Android Auto alone publishes the same theme sequence as before`() {
        val old = OldAndroidAutoPath()
        val core = NavigationOwnershipCore()
        val t = AndroidAutoNavigationTelemetry.THROTTLE_MS
        // Route starts, distance ticks inside and past the throttle, new step, route ends, restarts, session stops.
        val steps = listOf(
            aa to 1_000L,
            aa.copy(distance = "240 m", distanceM = 240) to 1_100L,
            aa.copy(distance = "230 m", distanceM = 230) to 1_000L + t + 10,
            aa.copy(turn = "TURN_RIGHT", turnId = 5, distance = "900 m", distanceM = 900) to 1_000L + t + 50,
            inactive to 1_000L + 2 * t,
            aa to 1_000L + 3 * t,
        )
        for ((d, now) in steps) {
            assertEquals("update at $now", old.update(d, now), core.offer(ANDROID_AUTO, d, now)!!.themeJson)
        }
        assertEquals(old.flush(9_999), core.flushPending(9_999))
        assertEquals(old.sessionStop(), core.offer(ANDROID_AUTO, inactive, 10_000, force = true)!!.themeJson)
        assertEquals(old.publisher.lastJson(), core.lastJson())
    }

    @Test fun `CarPlay cannot clobber Android Auto's theme or HUD while Android Auto guides`() {
        val core = NavigationOwnershipCore()
        core.offer(ANDROID_AUTO, aa, 1_000)
        assertNull(core.offer(CARPLAY, cp, 1_100))
        assertNull(core.offer(CARPLAY, inactive, 1_200))
        assertEquals(aa.toJson(), core.lastJson())
        assertEquals(ANDROID_AUTO, core.owner)
    }

    @Test fun `Android Auto session stop while CarPlay guides publishes nothing`() {
        val core = NavigationOwnershipCore()
        core.offer(CARPLAY, cp, 1_000)
        assertNull(core.offer(ANDROID_AUTO, inactive, 2_000, force = true))
        assertEquals(cp.toJson(), core.lastJson())
    }

    @Test fun `owner stop hands the HUD and theme to the source still guiding, at once`() {
        val core = NavigationOwnershipCore()
        core.offer(ANDROID_AUTO, aa, 1_000)
        core.offer(CARPLAY, cp, 1_050)
        val handover = core.offer(ANDROID_AUTO, inactive, 1_100)!!
        assertEquals(cp, handover.shown)
        assertEquals(CARPLAY, handover.source)
        assertTrue(handover.ownerChanged)
        assertEquals(cp.toJson(), handover.themeJson)
    }

    @Test fun `the map follows the owner and is free for either source when nobody guides`() {
        val core = NavigationOwnershipCore()
        assertTrue(core.mayShowMap(ANDROID_AUTO))
        assertTrue(core.mayShowMap(CARPLAY))
        core.offer(CARPLAY, cp, 1_000)
        assertFalse(core.mayShowMap(ANDROID_AUTO))
        assertTrue(core.mayShowMap(CARPLAY))
        core.offer(CARPLAY, inactive, 2_000)
        assertTrue(core.mayShowMap(ANDROID_AUTO))
    }

    @Test fun `app start publishes no navigation`() {
        val core = NavigationOwnershipCore()
        assertEquals(inactive.toJson(), core.resetToInactive())
        assertEquals(inactive.toJson(), core.lastJson())
    }
}
