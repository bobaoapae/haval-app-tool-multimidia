package br.com.redesurftank.havalshisuku.hud

import br.com.redesurftank.havalshisuku.hud.HudOverlayModel.Config
import br.com.redesurftank.havalshisuku.hud.HudOverlayModel.Layout
import br.com.redesurftank.havalshisuku.hud.HudOverlayModel.TbtStyle
import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry
import br.com.redesurftank.havalshisuku.managers.NavigationSource
import br.com.redesurftank.havalshisuku.managers.NavigationSourceArbiter
import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry.Directions
import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry.LaneDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guard for the CarPlay port's two touch points in the SHARED Android Auto HUD path:
 *   1. HudOverlayModel.tbtFor gained a `textOnly -> TbtStyle.TEXT` branch (and
 *      HudOverlayRenderer.drawTextGuidance is invoked ONLY for TbtStyle.TEXT). These tests assert
 *      TEXT is reachable ONLY for the CarPlay text-only shape (no maneuver + no numeric distance),
 *      so no normal or partial Android Auto guidance is ever diverted off its original HERO/
 *      COMPACT/FAR/AR path.
 *   2. Android Auto never goes through CarPlay code: AndroidAutoClusterController offers its
 *      guidance to the neutral NavigationOwnership and never names CarPlay. CarPlay is a second,
 *      tagged source; NavigationSourceArbiter gives every navigation output to whichever source
 *      shared guidance first (owner, 2026-11-12). These tests pin that an AA frame comes out
 *      unchanged, a live AA route is not taken over by CarPlay, and an AA stop still reaches the
 *      HUD's hide path.
 */
class AndroidAutoCarPlayRegressionTest {

    private val nav = Config(layout = Layout.NAVIGATION)
    private val ar = Config(layout = Layout.AR)

    // ---- 1. TbtStyle.TEXT gating: normal / partial AA must NOT become TEXT ----

    @Test fun `normal complete AA keeps its usual HUD styles, never TEXT`() {
        val near = Directions(active = true, distance = "250 m", distanceM = 250, turn = "TURN_LEFT", turnId = 3)
        val far = near.copy(distance = "1.8 km", distanceM = 1_800)
        val lanes = near.copy(lanes = listOf(listOf(LaneDirection(1, true))))

        assertEquals(TbtStyle.HERO, HudOverlayModel.tbtFor(near, nav)!!.style)
        assertEquals(TbtStyle.FAR, HudOverlayModel.tbtFor(far, nav)!!.style)
        assertEquals(TbtStyle.COMPACT, HudOverlayModel.tbtFor(lanes, nav)!!.style)
        assertEquals(TbtStyle.AR, HudOverlayModel.tbtFor(near, ar)!!.style)
        for (d in listOf(near, far, lanes)) {
            assertNotEquals(TbtStyle.TEXT, HudOverlayModel.tbtFor(d, nav)!!.style)
            assertNotEquals(TbtStyle.TEXT, HudOverlayModel.tbtFor(d, ar)!!.style)
        }
    }

    @Test fun `partial AA (missing one field) stays on the normal path, never TEXT`() {
        val base = Directions(active = true, distance = "250 m", distanceM = 250, turn = "TURN_LEFT", turnId = 3,
            street = "Av. Brasil")
        // AA pushes a new step before its distance arrives: maneuver present, distance absent.
        val noDistance = base.copy(distance = "", distanceM = null)
        // Street not yet resolved.
        val noStreet = base.copy(street = "")
        // Maneuver token absent but a numeric distance is still present (not the text-only shape).
        val noTurn = base.copy(turn = "", turnId = null)
        // Maneuver absent with an id still set (still not the text-only shape).
        val turnIdOnly = base.copy(turn = "", distanceM = null, distance = "")

        for (d in listOf(noDistance, noStreet, noTurn, turnIdOnly)) {
            val navStyle = HudOverlayModel.tbtFor(d, nav)!!.style
            val arStyle = HudOverlayModel.tbtFor(d, ar)!!.style
            assertNotEquals("nav style must not be TEXT for $d", TbtStyle.TEXT, navStyle)
            assertNotEquals("ar style must not be TEXT for $d", TbtStyle.TEXT, arStyle)
        }
        // Missing-distance maneuver keeps the big arrow in NAVIGATION and stays AR in AR layout.
        assertEquals(TbtStyle.HERO, HudOverlayModel.tbtFor(noDistance, nav)!!.style)
        assertEquals(TbtStyle.AR, HudOverlayModel.tbtFor(noDistance, ar)!!.style)
    }

    @Test fun `inactive AA produces no frame and does not crash`() {
        assertNull(HudOverlayModel.tbtFor(Directions(active = false)))
        assertNull(HudOverlayModel.tbtFor(Directions(active = false), nav))
        assertNull(HudOverlayModel.tbtFor(Directions(active = false), ar))
    }

    @Test fun `TEXT triggers ONLY for the CarPlay text-only shape`() {
        // The CarPlay text-only shape: active, a road + display distance string, but NO maneuver
        // token, NO turnId and NO numeric distanceM.
        val textOnly = Directions(active = true, street = "Rua das Flores", distance = "300 m",
            distanceM = null, turn = "", turnId = null)
        assertEquals(TbtStyle.TEXT, HudOverlayModel.tbtFor(textOnly, nav)!!.style)
        // textOnly forces the plain box even under AR, and never invents an arrow.
        val arTbt = HudOverlayModel.tbtFor(textOnly, ar)!!
        assertEquals(TbtStyle.TEXT, arTbt.style)
        assertNull(arTbt.arAngle)
        assertEquals("Rua das Flores", arTbt.street)
        assertEquals("300", arTbt.distanceValue)

        // Any single piece of AA maneuver/distance evidence pulls it back off TEXT.
        assertNotEquals(TbtStyle.TEXT, HudOverlayModel.tbtFor(textOnly.copy(turn = "TURN_LEFT"), nav)!!.style)
        assertNotEquals(TbtStyle.TEXT, HudOverlayModel.tbtFor(textOnly.copy(turnId = 9), nav)!!.style)
        assertNotEquals(TbtStyle.TEXT, HudOverlayModel.tbtFor(textOnly.copy(distanceM = 300), nav)!!.style)
    }

    // ---- 2. Android Auto reaches its outputs without CarPlay code in between ----

    private fun source(relative: String): String {
        for (prefix in listOf("src/main/java/", "app/src/main/java/")) {
            val file = java.io.File(prefix + relative)
            if (file.isFile) return file.readText(Charsets.UTF_8)
        }
        throw AssertionError("Missing checkout source: $relative")
    }

    @Test fun `AndroidAutoClusterController offers to the neutral owner and never names CarPlay`() {
        val controller = source("br/com/redesurftank/havalshisuku/managers/AndroidAutoClusterController.kt")
        assertFalse("AA must not depend on CarPlay code", controller.contains("CarPlay"))
        assertFalse("AA must not depend on CarPlay code", controller.contains("CARPLAY"))
        assertTrue(controller.contains("NavigationOwnership.offer(NavigationSource.ANDROID_AUTO, update, nowMs)"))
        assertTrue(controller.contains(
            "NavigationOwnership.offer(NavigationSource.ANDROID_AUTO, AndroidAutoNavigationTelemetry.inactive(), force = true)"))
        assertTrue(controller.contains("NavigationOwnership.mayShowMap(NavigationSource.ANDROID_AUTO)"))
    }

    private val aa = Directions(active = true, street = "Av. Brasil", distance = "250 m", distanceM = 250,
        turn = "TURN_RIGHT", turnId = 5)
    private val carPlayText = Directions(active = true, street = "Rua das Flores", distance = "300 m")

    @Test fun `an AA frame reaches the HUD unchanged`() {
        val arbiter = NavigationSourceArbiter()
        val shown = arbiter.offer(NavigationSource.ANDROID_AUTO, aa)
        assertTrue(shown === aa)
        assertEquals(aa.toJson(), shown!!.toJson())
    }

    @Test fun `a live AA route is not taken over by CarPlay starting later`() {
        val arbiter = NavigationSourceArbiter()
        arbiter.offer(NavigationSource.ANDROID_AUTO, aa)
        assertNull(arbiter.offer(NavigationSource.CARPLAY, carPlayText))
        assertNull(arbiter.offer(NavigationSource.CARPLAY, AndroidAutoNavigationTelemetry.inactive()))
        assertEquals(NavigationSource.ANDROID_AUTO, arbiter.owner)
    }

    @Test fun `an AA stop still reaches the HUD hide path`() {
        val arbiter = NavigationSourceArbiter()
        arbiter.offer(NavigationSource.ANDROID_AUTO, aa)
        assertFalse(arbiter.offer(NavigationSource.ANDROID_AUTO, AndroidAutoNavigationTelemetry.inactive())!!.active)
    }
}
