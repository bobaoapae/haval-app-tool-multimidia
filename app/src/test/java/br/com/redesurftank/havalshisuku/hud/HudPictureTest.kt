package br.com.redesurftank.havalshisuku.hud

import br.com.redesurftank.havalshisuku.hud.HudOverlayModel.Config
import br.com.redesurftank.havalshisuku.hud.HudOverlayModel.Gauges
import br.com.redesurftank.havalshisuku.hud.HudOverlayModel.Layout
import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry.Directions
import br.com.redesurftank.havalshisuku.navigation.CarPlayTurnCardPolicy.Picture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's own turn card on the HUD (Waze over CarPlay sends no guidance data). */
class HudPictureTest {
    private val waze = Picture(177, 60, IntArray(177 * 60))
    private val right = Directions(active = true, distance = "250 m", distanceM = 250, turn = "TURN_RIGHT")
    private val camera = HudOverlayModel.Radar(300, 60, false)

    private fun shown(config: Config, directions: Directions? = null, radar: HudOverlayModel.Radar? = null) =
        HudOverlayModel.frameFor(config, directions, 0, null, radar = radar, picture = waze).picture

    @Test fun showsInBothLayoutsWithoutGuidance() {
        assertNotNull(shown(Config(layout = Layout.AR)))
        assertNotNull(shown(Config(layout = Layout.NAVIGATION)))
        assertNotNull(shown(Config(layout = Layout.AR), right.copy(active = false)))
    }

    @Test fun guidanceRadarAndTheSwitchesWin() {
        for (layout in listOf(Layout.AR, Layout.NAVIGATION)) {
            assertNull(shown(Config(layout = layout), directions = right))
            assertNull(shown(Config(layout = layout), radar = camera))
            assertNull(shown(Config(layout = layout, navigation = false)))
        }
        assertNull(shown(Config(layout = Layout.ORIGINAL)))
    }

    @Test fun staysInTheFreeAreaLeftOfTheSpeed() {
        for (gauges in listOf(Gauges.BARS, Gauges.ARCS)) for (wide in listOf(false, true))
            for ((w, h) in listOf(177 to 60, 60 to 60, 640 to 240, 300 to 40, 80 to 200, 80 to 99, 30 to 20)) {
                val arcs = gauges == Gauges.ARCS
                val (left, top, scale) = HudOverlayModel.picturePlacement(w, h, arcs, wide)
                val what = "$w x $h arcs=$arcs wide=$wide"
                assertTrue(what, scale in 0.1f..HudOverlayModel.PICTURE_MAX_SCALE)
                assertTrue(what, left >= HudOverlayModel.TRIP_MIN_LEFT - 0.01f)
                assertTrue(what, top >= HudOverlayModel.TBT_TOP - 0.01f && top + h * scale <= HudOverlayModel.TBT_BOTTOM + 0.01f)
                val limit = if (!arcs) HudOverlayModel.BOX_RIGHT
                else HudOverlayModel.columnRightAt(top + h * scale, h * scale, wide)
                assertTrue(what, left + w * scale <= limit + 0.01f)
            }
    }

    @Test fun aStackedArrowAndDistanceKeepsTheChosenSize() {
        // Waze's main line stacked (CarPlayTurnCardPolicy.stacked), 92x96 on the car 12-15: 0.8x, centred.
        val (_, top, scale) = HudOverlayModel.picturePlacement(92, 96, arcs = true, wideArcs = false)
        assertEquals(HudOverlayModel.PICTURE_MAX_SCALE, scale, 0.001f)
        assertEquals(HudOverlayModel.PICTURE_CENTER_Y - 96 * scale / 2, top, 0.01f)
    }

    @Test fun aLongLineNeverShrinksTheArrowAndDistance() {
        val arrowAndDistance = listOf(46 to 56, 76 to 31)
        val short = HudOverlayModel.picturePieces(arrowAndDistance + (169 to 36), arcs = true, wideArcs = false)
        val long = HudOverlayModel.picturePieces(arrowAndDistance + (491 to 26), arcs = true, wideArcs = false)
        assertEquals(HudOverlayModel.PICTURE_MAX_SCALE, short[0]!!.third, 0.001f)
        assertEquals(short[0]!!.third, long[0]!!.third, 0.001f)
        assertEquals(short[1]!!.third, long[1]!!.third, 0.001f)
        assertTrue(short[2]!!.third in HudOverlayModel.PICTURE_PIECE_MIN_SCALE..HudOverlayModel.PICTURE_MAX_SCALE)
        assertNull(long[2]) // 491 px would be ~0.26x: left out
    }

    @Test fun piecesStayInTheTurnArea() {
        for (gauges in listOf(Gauges.BARS, Gauges.ARCS)) for (wide in listOf(false, true))
            for (sizes in listOf(listOf(46 to 56, 76 to 31, 169 to 36), listOf(60 to 120, 76 to 60, 120 to 60), listOf(200 to 40))) {
                val placed = HudOverlayModel.picturePieces(sizes, gauges == Gauges.ARCS, wide)
                assertNotNull(placed[0])
                placed.forEachIndexed { i, p ->
                    val (left, top, scale) = p ?: return@forEachIndexed
                    val (w, h) = sizes[i]
                    val what = "$sizes #$i arcs=$gauges wide=$wide"
                    assertTrue(what, left >= HudOverlayModel.TRIP_MIN_LEFT - 0.01f && left + w * scale <= HudOverlayModel.BOX_RIGHT + 0.01f)
                    assertTrue(what, top >= HudOverlayModel.TBT_TOP - 0.01f && top + h * scale <= HudOverlayModel.TBT_BOTTOM + 0.01f)
                }
            }
    }

    @Test fun theSamePictureDoesNotRedraw() {
        val config = Config(layout = Layout.AR)
        fun frame(p: Picture) = HudOverlayModel.frameFor(config, null, 0, null, picture = p)
        assertEquals(frame(waze), frame(Picture(177, 60, IntArray(177 * 60))))
        assertTrue(frame(waze) != frame(Picture(177, 60, IntArray(177 * 60) { -1 })))
    }
}
