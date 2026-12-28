package br.com.redesurftank.havalshisuku.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomBarV2LayoutBudgetTest {

    // 1920dp display (160dpi), 128dp navigation pane + 16dp margin, 8dp end padding.
    private val contentWidthWithPane = 1920f - 144f - 8f
    private val contentWidthPaneHidden = 1920f - 16f - 8f

    @Test
    fun estimateDockWidth_defaultDock_matchesMeasuredLayout() {
        // back + apps + projection + 7 apps + vehicle + home, 12dp gaps (694 with the old 10dp).
        val width = estimateDockWidthDp(
            appTiles = 7,
            showProjectionTile = true,
            showDynamicSlot = false,
            editMode = false
        )
        assertEquals(716f, width, 0.01f)
    }

    @Test
    fun estimateDockWidth_dynamicSlotAddsSeparatorTileAndTwoGaps() {
        val base = estimateDockWidthDp(7, true, showDynamicSlot = false, editMode = false)
        val withDynamic = estimateDockWidthDp(7, true, showDynamicSlot = true, editMode = false)
        assertEquals(base + 5f + 50f + 24f, withDynamic, 0.01f)
    }

    @Test
    fun clearance_defaultDockWithPane_leavesRoomForLeftGroup() {
        val dock = estimateDockWidthDp(7, true, false, false)
        assertTrue(resolveLeftGroupClearanceDp(contentWidthWithPane, dock) >= V2_MIN_LEFT_CLEARANCE_DP)
    }

    @Test
    fun clearance_worstCaseEditModeWithDynamicSlot_stillFitsAtFullHd() {
        val dock = estimateDockWidthDp(7, true, true, true)
        assertTrue(resolveLeftGroupClearanceDp(contentWidthWithPane, dock) >= V2_MIN_LEFT_CLEARANCE_DP)
    }

    @Test
    fun clearance_paneHiddenGivesMoreRoomThanPaneShown() {
        val dock = estimateDockWidthDp(7, true, true, false)
        assertTrue(
            resolveLeftGroupClearanceDp(contentWidthPaneHidden, dock) >
                resolveLeftGroupClearanceDp(contentWidthWithPane, dock)
        )
    }

    @Test
    fun clearance_narrowContent_reportsOverlapSoDynamicSlotCanBeSkipped() {
        val dock = estimateDockWidthDp(7, true, true, false)
        assertFalse(resolveLeftGroupClearanceDp(1400f, dock) >= V2_MIN_LEFT_CLEARANCE_DP)
    }

    @Test
    fun clearance_unknownWindowWidth_neverBlocksTheSlot() {
        val dock = estimateDockWidthDp(7, true, true, true)
        assertTrue(resolveLeftGroupClearanceDp(Float.MAX_VALUE, dock) >= V2_MIN_LEFT_CLEARANCE_DP)
    }

    private fun largeClearance(tiles: Int, proj: Boolean, dynamic: Boolean, edit: Boolean, width: Float, h: Int = 70): Float {
        val metrics = largeV2Metrics(width, tiles, proj, edit, h)
        val dock = estimateDockWidthDp(tiles, proj, dynamic, edit, metrics)
        return resolveLeftGroupClearanceDp(width, dock, metrics.leftGroup)
    }

    @Test
    fun largeBar_everyAllowedDockFitsWithPaneShown() {
        // The large bar docks one app less: 6 + projection, or 7 without the shortcut.
        for (tiles in 0..6) {
            assertTrue("$tiles", largeClearance(tiles, true, false, false, contentWidthWithPane) >= V2_MIN_LEFT_CLEARANCE_DP)
        }
        assertTrue(largeClearance(7, false, false, false, contentWidthWithPane) >= V2_MIN_LEFT_CLEARANCE_DP)
        assertTrue(largeClearance(6, true, false, true, contentWidthWithPane) >= V2_MIN_LEFT_CLEARANCE_DP)
        // Edit mode with the shortcut removed: 7 app slots plus its [+] slot.
        assertTrue(largeClearance(7, true, false, true, contentWidthWithPane) >= V2_MIN_LEFT_CLEARANCE_DP)
    }

    @Test
    fun largeBar_upToSixAppsAlsoFitTheDynamicSlot() {
        for (tiles in 0..6) {
            assertTrue("$tiles", largeClearance(tiles, true, true, false, contentWidthWithPane) >= V2_MIN_LEFT_CLEARANCE_DP)
        }
    }

    @Test
    fun largeBar_tilesAreBiggerThanStandardAndIndependentOfThePane() {
        assertEquals(LARGE_APP_TILE_CAP_AT_90_DP, largeV2Metrics(contentWidthWithPane, 3, true, false, 90).appTile, 0f)
        // Shipped 70dp bar (owner, 2026-12-04): 55dp tiles even for a full dock, 1dp wider gaps.
        assertEquals(55f, largeV2Metrics(contentWidthWithPane, 3, true, false).appTile, 0f)
        assertEquals(55f, largeV2Metrics(contentWidthWithPane, 6, true, false).appTile, 0f)
        assertEquals(11.5f, largeV2Metrics(contentWidthWithPane, 6, true, false).gap, 0f)
        assertTrue(largeV2Metrics(contentWidthWithPane, 6, true, false).appTile > V2Metrics.NORMAL.appTile)
        for (tiles in 0..8) {
            assertEquals(
                largeV2Metrics(contentWidthWithPane, tiles, true, false),
                largeV2Metrics(contentWidthPaneHidden, tiles, true, false)
            )
        }
    }

    @Test
    fun sideClusters_matchTheirParts() {
        for (m in listOf(V2Metrics.NORMAL, largeV2Metrics(contentWidthWithPane, 5, true, false))) {
            assertEquals(m.sideCluster, 108f + m.leftTilesGap + m.tempWidth + m.seatGap + m.seatWidth, 0.01f)
            assertEquals(
                m.sideCluster,
                m.seatWidth + m.seatGap + m.tempWidth + m.overrideGap + 44f + m.trailing,
                0.01f
            )
            assertEquals(m.tempWidth, m.tempCenter + 2 * m.tempChevronWidth, 0.01f)
        }
    }

    @Test
    fun largeBar_candidateHeightsFitAndKeepTheirSums() {
        for (h in listOf(70, 75, 80, 90)) {
            for (tiles in 0..6) {
                assertTrue("$h/$tiles", largeClearance(tiles, true, false, false, contentWidthWithPane, h) >= V2_MIN_LEFT_CLEARANCE_DP)
            }
            assertTrue("$h edit", largeClearance(7, true, false, true, contentWidthWithPane, h) >= V2_MIN_LEFT_CLEARANCE_DP)
            val m = largeV2Metrics(contentWidthWithPane, 5, true, false, h)
            assertEquals(m.sideCluster, m.seatWidth + m.seatGap + m.tempWidth + m.overrideGap + 44f + m.trailing, 0.01f)
            assertEquals(m.sideCluster, 108f + m.leftTilesGap + m.tempWidth + m.seatGap + m.seatWidth, 0.01f)
            assertEquals(m.tempWidth, m.tempCenter + 2 * m.tempChevronWidth, 0.01f)
        }
        assertEquals(V2Metrics.NORMAL.appTile, largeV2Metrics(contentWidthWithPane, 3, true, false, 60).appTile, 0f)
    }

    @Test
    fun normalBar_sevenAppsStillFitTheDynamicSlot() {
        val dock = estimateDockWidthDp(7, true, showDynamicSlot = true, editMode = false)
        assertTrue(resolveLeftGroupClearanceDp(contentWidthWithPane, dock) >= V2_MIN_LEFT_CLEARANCE_DP)
    }

    @Test
    fun normalBar_gapWidensWithRoomAndAlwaysFitsTheDynamicSlot() {
        var previous = Float.MAX_VALUE
        for (tiles in 0..7) {
            val m = normalV2Metrics(contentWidthWithPane, tiles, true, false)
            val dock = estimateDockWidthDp(tiles, true, true, false, m)
            assertTrue("$tiles", resolveLeftGroupClearanceDp(contentWidthWithPane, dock, m.leftGroup) >= V2_MIN_LEFT_CLEARANCE_DP)
            assertTrue("$tiles", m.gap <= previous)
            previous = m.gap
        }
        assertEquals(14f, normalV2Metrics(contentWidthWithPane, 3, true, false).gap, 0f)
        assertEquals(10f, normalV2Metrics(contentWidthWithPane, 7, true, false).gap, 0f)
        // The wide gap only applies to the standard bar: the large one keeps its own.
        assertEquals(11f, largeV2Metrics(contentWidthWithPane, 3, true, false, 75).gap, 0f)
        val edit = normalV2Metrics(contentWidthWithPane, 7, true, true)
        assertTrue(resolveLeftGroupClearanceDp(contentWidthWithPane, estimateDockWidthDp(7, true, false, true, edit), edit.leftGroup) >= V2_MIN_LEFT_CLEARANCE_DP)
    }

    @Test
    fun largeBar_sideGroupsMoveInwardOnlyIntoFreeRoom() {
        for (h in listOf(70, 75, 80, 90)) {
            for ((tiles, proj, edit) in listOf(
                Triple(0, true, false), Triple(4, true, false), Triple(6, true, false),
                Triple(7, false, false), Triple(6, true, true), Triple(7, true, true)
            )) {
                val inward = largeSideInwardDp(contentWidthWithPane, tiles, proj, edit, h)
                assertTrue(inward in 0f..LARGE_SIDE_INWARD_MAX_DP)
                val plain = largeV2Metrics(contentWidthWithPane, tiles, proj, edit, h)
                val moved = largeV2Metrics(contentWidthWithPane, tiles, proj, edit, h, inward)
                assertEquals("$h/$tiles tile kept", plain.appTile, moved.appTile, 0f)
                val dock = estimateDockWidthDp(tiles, proj, false, edit, moved)
                assertTrue("$h/$tiles/$edit", resolveLeftGroupClearanceDp(contentWidthWithPane, dock, moved.leftGroup) >= V2_MIN_LEFT_CLEARANCE_DP)
                assertEquals(moved.sideCluster, moved.seatWidth + moved.seatGap + moved.tempWidth + moved.overrideGap + 44f + moved.trailing, 0.01f)
            }
        }
        assertEquals(LARGE_SIDE_INWARD_MAX_DP, largeSideInwardDp(contentWidthWithPane, 4, true, false, 70), 0f)
    }

    @Test
    fun largeBar_overrideStaysAtTheRightEdgeWhileTemperaturesMoveInward() {
        val plain = largeV2Metrics(contentWidthWithPane, 4, true, false, 70)
        val moved = largeV2Metrics(contentWidthWithPane, 4, true, false, 70, LARGE_SIDE_INWARD_MAX_DP)
        // Same trailing space: the override button does not drift left with the shift.
        assertEquals(plain.trailing, moved.trailing, 0f)
        assertEquals(plain.overrideGap + LARGE_SIDE_INWARD_MAX_DP, moved.overrideGap, 0f)
        // Each temperature sits the same distance from its own edge (Enviar/Trazer strip on the left,
        // override + trailing on the right), shifted or not.
        for (m in listOf(plain, moved)) {
            assertEquals(108f + m.leftTilesGap, m.trailing + 44f + m.overrideGap, 0.01f)
        }
    }
    @Test
    fun override_movesFurtherRightOnBothBarsWithoutMovingThePassengerTemperature() {
        assertEquals(82f - OVERRIDE_RIGHT_SHIFT_DP, V2Metrics.NORMAL.trailing, 0f)
        assertEquals(12f + OVERRIDE_RIGHT_SHIFT_DP, V2Metrics.NORMAL.overrideGap, 0f)
        val large = largeV2Metrics(contentWidthWithPane, 6, true, false, 70)
        // Blended unshifted trailing at 70dp is 76; the shift comes off it once.
        assertEquals(76f - OVERRIDE_RIGHT_SHIFT_DP, large.trailing, 0f)
    }

    @Test
    fun overscanLabel_showsWhatTheTallerBarApplies() {
        assertEquals("Overscan: 20 dp", overscanLabel(20, 60))
        assertEquals("Overscan: 20 dp (+10 da barra = 30 dp)", overscanLabel(20, 70))
    }
}
