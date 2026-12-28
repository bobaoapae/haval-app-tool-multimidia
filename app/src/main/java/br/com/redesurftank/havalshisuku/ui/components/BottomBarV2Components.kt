package br.com.redesurftank.havalshisuku.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import br.com.redesurftank.havalshisuku.models.BottomBarState
import br.com.redesurftank.havalshisuku.utils.BottomBarGeometry
import br.com.redesurftank.havalshisuku.ui.theme.Michroma
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

// ==========================================================================================
// Bottom bar v2 shared building blocks.
//
// Everything here is only used by the v2 ("Moderna") bar. The classic v1 bar does not touch it.
// Motion is deliberately limited to graphicsLayer / draw-phase reads (no recomposition per frame)
// because the head unit is embedded hardware.
// ==========================================================================================

internal val DockAccentBlue = Color(0xFF2196F3)

/** Standard tile motion duration for appear / indicator transitions. */
internal const val DOCK_ANIM_MS = 200

/**
 * Dock nav glyphs (owner, 2026-12-04: "increase the apps, phone, wheel and home icons"), before
 * [V2Metrics.iconScale]; they were 28 / 30 / 24. The phone glyph grows inside ic_phone_link itself.
 */
internal const val DOCK_APPS_ICON_DP = 32f
internal const val DOCK_WHEEL_ICON_DP = 34f
internal const val DOCK_HOME_ICON_DP = 28f

/**
 * The override (overscan) button sits this much further right than the original layout, both bar
 * sizes (owner, 2026-12-04); the gap before it grows by the same amount so the temperature stays.
 */
internal const val OVERRIDE_RIGHT_SHIFT_DP = 40f

/** Minimum start margin of the v2 content when the left navigation pane is hidden. */
internal val DOCK_MIN_EDGE_PAD = 16.dp

// ---- Layout budget -----------------------------------------------------------------------

/**
 * Fixed width (dp) of each side cluster. Left: Enviar/Trazer tiles (2 x 52 + 4) + gap ([V2_LEFT_TILES_GAP_DP])
 * + driver temp (172) + 24 + seat (44). Right: seat (44) + 24 + passenger temp (172) + 12 +
 * override (44) + 82 trailing, of which [OVERRIDE_RIGHT_SHIFT_DP] moved into the gap before the
 * override. Both are the same width so the dock is exactly centred.
 */
internal const val V2_SIDE_CLUSTER_WIDTH_DP = 378f

/** Gap after the Enviar/Trazer tiles; absorbs the difference between the two clusters. */
internal const val V2_LEFT_TILES_GAP_DP = 30f

/** Width (dp) of the fan / volume controls (icon + level, no chevrons) between each cluster and the dock. */
internal const val V2_FAN_SLOT_WIDTH_DP = 88f

/** Left cluster + fan control: everything that must fit left of the centred dock. */
internal const val V2_LEFT_GROUP_WIDTH_DP = V2_SIDE_CLUSTER_WIDTH_DP + V2_FAN_SLOT_WIDTH_DP

/** Minimum free space (dp) kept between the left group and the centred dock. */
internal const val V2_MIN_LEFT_CLEARANCE_DP = 12f

/**
 * Every size (dp / sp) that differs between the standard and the large v2 bar. [NORMAL] is the
 * original layout. [largeV2Metrics] is not a plain 1.5x scale - that would be ~2440dp wide - it grows
 * heights, icons and text and pays for the width with tighter gaps. Side clusters, both sizes:
 * left = 2 x 52 + 4 + [leftTilesGap] + [tempWidth] + [seatGap] + [seatWidth];
 * right = [seatWidth] + [seatGap] + [tempWidth] + [overrideGap] + 44 + [trailing].
 */
internal data class V2Metrics(
        val sideCluster: Float = V2_SIDE_CLUSTER_WIDTH_DP,
        val fanSlot: Float = V2_FAN_SLOT_WIDTH_DP,
        val leftTilesGap: Float = V2_LEFT_TILES_GAP_DP,
        val seatGap: Float = 24f,
        val overrideGap: Float = 12f + OVERRIDE_RIGHT_SHIFT_DP,
        val trailing: Float = 82f - OVERRIDE_RIGHT_SHIFT_DP,
        /** Dock: touch tile of an app, and the space between tiles. */
        val appTile: Float = 50f,
        // 12 (was 10) is the narrowest gap of the standard bar; [normalV2Metrics] widens it when the
        // dock has room. The large bar blends from this value, so widening the standard dock leaves it alone.
        val gap: Float = 12f,
        val tempWidth: Float = 172f,
        val tempCenter: Float = 96f,
        val tempChevronWidth: Float = 38f,
        val tempFont: Float = 23f,
        val tempUnitFont: Float = 14f,
        val seatWidth: Float = 44f,
        /** Seat ventilation glyph, on top of [iconScale]; the large bar draws it a little bigger. */
        val seatIconScale: Float = 1f,
        val volumeWidth: Float = 64f,
        /** Height of the temperature / fan / volume / seat controls, and of the Enviar/Trazer tiles. */
        val controlHeight: Float = 44f,
        val transferHeight: Float = 46f,
        val transferFont: Float = 8f,
        val transferWideFont: Float = 10f,
        /** Glyphs (nav icons, fan, seat, volume, chevrons, underline). */
        val iconScale: Float = 1f,
        /**
         * Where fan and volume sit in the free space between their side cluster and the dock: 0 is
         * centred, 1 is against the dock. The large bar pulls them inwards.
         */
        val fanVolumeTowardDock: Float = 0f
) {
        val navTile: Float get() = appTile - 4f
        val appInner: Float get() = appTile - 6f
        /** App glyph: 4dp bigger than before (tile - 14) inside the same tile, so the dock width is unchanged. */
        val appIcon: Float get() = appTile - 10f
        val leftGroup: Float get() = sideCluster + fanSlot

        companion object {
                val NORMAL = V2Metrics()
        }
}

/** Tile sizes tried for the large bar, biggest first; the smallest fits even a full dock in edit mode. */
private val LARGE_APP_TILES = floatArrayOf(72f, 68f, 64f, 60f, 56f)

/**
 * Large bar: the biggest app tile, as the size it blends to at the 90dp reference height (65 -> 55dp on
 * the shipped 70dp bar). Owner, 2026-12-04: 55dp tiles, one app less, 1dp wider gaps.
 */
internal const val LARGE_APP_TILE_CAP_AT_90_DP = 65f

/** Large bar: dp added to the blended dock gap (owner, 2026-12-04). */
internal const val LARGE_DOCK_GAP_EXTRA_DP = 1f

/** Large bar: it docks this many apps fewer than the standard bar (6 + projection, or 7). */
internal const val LARGE_DOCK_APP_REDUCTION = 1

/** Large bar: the most (dp) temperature and seat move towards the centre; see [largeSideInwardDp]. */
internal const val LARGE_SIDE_INWARD_MAX_DP = 40f

/** Large bar: the temperature digits, this many sp over the blended size (owner, 2026-12-03). */
internal const val LARGE_TEMP_FONT_BOOST_SP = 2f

/** Large bar: the seat ventilation glyph, this much bigger inside its unchanged slot (owner, 2026-12-03). */
internal const val LARGE_SEAT_ICON_SCALE = 1.15f

/** Large bar: fan and volume sit halfway between centred and against the dock. */
private const val LARGE_FAN_VOLUME_TOWARD_DOCK = 0.5f

/**
 * How far (dp, 0..[LARGE_SIDE_INWARD_MAX_DP], whole even dp) the large bar can move temperature and
 * seat inwards for this dock: only the room left once the dock (tiles chosen without the shift, plus
 * the dynamic slot when it fits) keeps [V2_MIN_LEFT_CLEARANCE_DP]. A short dock gets the full shift,
 * a full one little or none, so the shift never costs a tile size or the dynamic slot.
 */
internal fun largeSideInwardDp(
        contentWidthDp: Float,
        appTiles: Int,
        showProjectionTile: Boolean,
        editMode: Boolean,
        heightDp: Int = BottomBarGeometry.LARGE_HEIGHT_DP
): Float {
        val width = minOf(contentWidthDp, V2_PANE_CONTENT_WIDTH_DP)
        val m = largeV2Metrics(width, appTiles, showProjectionTile, editMode, heightDp)
        fun slack(dynamic: Boolean) = resolveLeftGroupClearanceDp(
                width, estimateDockWidthDp(appTiles, showProjectionTile, dynamic, editMode, m), m.leftGroup
        ) - V2_MIN_LEFT_CLEARANCE_DP
        val room = if (!editMode && slack(true) >= 0f) slack(true) else slack(false)
        val even = (room.coerceIn(0f, LARGE_SIDE_INWARD_MAX_DP) / 2f).toInt() * 2f
        return even
}

/** Gaps tried for the standard dock, widest first: wider dead space between icons means fewer wrong taps. */
private val NORMAL_DOCK_GAPS = floatArrayOf(16f, 14f) // 22 was too wide on the car (2026-12-03)

/**
 * Taken off whichever gap [normalV2Metrics] picks (owner, 2026-12-03: "slightly reduce the gap"), so
 * every dock length is 2dp tighter: 14/12, and 10 for a full dock. Subtracted after the fit, because
 * picking from a list 2dp lower would just choose the next wider entry and change nothing.
 */
private const val NORMAL_DOCK_GAP_TRIM_DP = 2f

/**
 * Standard bar sizes: the widest dock gap that fits next to the side groups, keeping room for the
 * dynamic slot so opening an unpinned app never moves the icons. A full dock (7 apps + projection)
 * stays at the base 12dp, the widest that still fits that slot. Each pick then loses
 * [NORMAL_DOCK_GAP_TRIM_DP]; [V2Metrics.NORMAL]'s own 12dp stays, because the large bar blends from it.
 */
internal fun normalV2Metrics(
        contentWidthDp: Float,
        appTiles: Int,
        showProjectionTile: Boolean,
        editMode: Boolean
): V2Metrics {
        val base = V2Metrics.NORMAL
        val width = minOf(contentWidthDp, V2_PANE_CONTENT_WIDTH_DP)
        for (gap in NORMAL_DOCK_GAPS) {
                val candidate = base.copy(gap = gap)
                val dock = estimateDockWidthDp(appTiles, showProjectionTile, !editMode, editMode, candidate)
                if (resolveLeftGroupClearanceDp(width, dock, candidate.leftGroup) >= V2_MIN_LEFT_CLEARANCE_DP) {
                        return candidate.copy(gap = gap - NORMAL_DOCK_GAP_TRIM_DP)
                }
        }
        return base.copy(gap = base.gap - NORMAL_DOCK_GAP_TRIM_DP)
}

/** Content width with the left navigation pane shown; caps the tile choice so it never depends on the pane. */
internal const val V2_PANE_CONTENT_WIDTH_DP = 1768f

/**
 * Large bar sizes; the dock tile is the biggest one that fits next to the side groups. The sizes below
 * are the ones for a 90dp bar; the shipped 70dp [heightDp] blends each of them back towards [V2Metrics.NORMAL].
 */
internal fun largeV2Metrics(
        contentWidthDp: Float,
        appTiles: Int,
        showProjectionTile: Boolean,
        editMode: Boolean,
        heightDp: Int = BottomBarGeometry.LARGE_HEIGHT_DP,
        /** Extra room (dp) before the temperature on both sides; from [largeSideInwardDp]. */
        inwardDp: Float = 0f
): V2Metrics {
        val full = largeV2MetricsAt90()
        val t = ((heightDp - BottomBarGeometry.STANDARD_HEIGHT_DP).toFloat() /
                (BottomBarGeometry.LARGE_METRICS_REFERENCE_HEIGHT_DP - BottomBarGeometry.STANDARD_HEIGHT_DP)).coerceIn(0f, 1f)
        val n = V2Metrics.NORMAL
        fun mix(a: Float, b: Float) = Math.round((a + (b - a) * t) * 2f) / 2f
        // Text sizes stay whole sp: half sizes make Michroma's glyphs run together ("ENVIAR" -> "ENMAR").
        fun font(a: Float, b: Float) = Math.round(a + (b - a) * t).toFloat()
        // Widths that are sums of others are derived, so rounding never breaks the side-cluster sums.
        val leftTilesGap = mix(n.leftTilesGap, full.leftTilesGap)
        val seatGap = mix(n.seatGap, full.seatGap)
        val seatWidth = mix(n.seatWidth, full.seatWidth)
        // Blended from the unshifted gap; [OVERRIDE_RIGHT_SHIFT_DP] is added once, below.
        val overrideGap = mix(n.overrideGap - OVERRIDE_RIGHT_SHIFT_DP, full.overrideGap)
        val chevron = mix(n.tempChevronWidth, full.tempChevronWidth)
        val tempWidth = mix(n.tempWidth, full.tempWidth)
        // Temperature and seat move inwards by this much (wider gap after Enviar/Trazer on the left,
        // before the override button on the right), for a more even spread. The override button itself
        // stays put at the right edge (owner, 2026-12-04: it used to drift left with the shift); its
        // trailing space is the unshifted mirror of the Enviar/Trazer strip, so both temperatures stay
        // the same distance from their edge.
        val inward = inwardDp
        val sideCluster = 108f + leftTilesGap + inward + tempWidth + seatGap + seatWidth
        val trailing = 108f + leftTilesGap - overrideGap - 44f - OVERRIDE_RIGHT_SHIFT_DP
        val tileCap = mix(n.appTile, LARGE_APP_TILE_CAP_AT_90_DP)
        val base = V2Metrics(
                sideCluster = sideCluster,
                fanSlot = mix(n.fanSlot, full.fanSlot),
                leftTilesGap = leftTilesGap + inward,
                seatGap = seatGap,
                overrideGap = overrideGap + inward + OVERRIDE_RIGHT_SHIFT_DP,
                trailing = trailing,
                appTile = mix(n.appTile, LARGE_APP_TILES.last()),
                gap = mix(n.gap, full.gap) + LARGE_DOCK_GAP_EXTRA_DP,
                tempWidth = tempWidth,
                tempCenter = tempWidth - 2 * chevron,
                tempChevronWidth = chevron,
                // A little bigger than the blend (owner, 2026-12-03); whole sp, see [font].
                tempFont = font(n.tempFont, full.tempFont) + LARGE_TEMP_FONT_BOOST_SP,
                tempUnitFont = font(n.tempUnitFont, full.tempUnitFont),
                seatWidth = seatWidth,
                seatIconScale = LARGE_SEAT_ICON_SCALE,
                volumeWidth = mix(n.volumeWidth, full.volumeWidth),
                controlHeight = mix(n.controlHeight, full.controlHeight),
                transferHeight = mix(n.transferHeight, full.transferHeight),
                transferFont = font(n.transferFont, full.transferFont),
                transferWideFont = font(n.transferWideFont, full.transferWideFont),
                iconScale = n.iconScale + (full.iconScale - n.iconScale) * t,
                fanVolumeTowardDock = LARGE_FAN_VOLUME_TOWARD_DOCK
        )
        val width = minOf(contentWidthDp, V2_PANE_CONTENT_WIDTH_DP)
        // Prefer sizes that leave room for the dynamic slot, so opening an unpinned app never resizes
        // the tiles; a full dock gives that slot up (it is skipped when it does not fit).
        for (reserveDynamicSlot in if (editMode) listOf(false) else listOf(true, false)) {
                for (fullTile in LARGE_APP_TILES) {
                        val candidate = base.copy(appTile = minOf(tileCap, mix(n.appTile, fullTile)))
                        val dock = estimateDockWidthDp(
                                appTiles, showProjectionTile, reserveDynamicSlot, editMode, candidate
                        )
                        if (resolveLeftGroupClearanceDp(width, dock, candidate.leftGroup) >= V2_MIN_LEFT_CLEARANCE_DP) {
                                return candidate
                        }
                }
        }
        return base
}

private fun largeV2MetricsAt90(): V2Metrics {
        val base = V2Metrics(
                sideCluster = 368f,
                fanSlot = 96f,
                leftTilesGap = 8f,
                seatGap = 12f,
                overrideGap = 8f,
                trailing = 64f,
                appTile = LARGE_APP_TILES.last(),
                gap = 8f,
                tempWidth = 188f,
                tempCenter = 120f,
                tempChevronWidth = 34f,
                tempFont = 30f,
                tempUnitFont = 17f,
                seatWidth = 52f,
                volumeWidth = 88f,
                controlHeight = 72f,
                transferHeight = 72f,
                transferFont = 9f,
                transferWideFont = 12f,
                iconScale = 1.35f
        )
        return base
}

/**
 * Estimated width (dp) of the centred v2 dock: nav tiles (back/apps/vehicle/home) and app tiles
 * (projection + apps) of [metrics] with its gap; the dynamic slot adds a 5dp separator and one tile;
 * edit mode swaps vehicle+home for the ~112dp "Concluir" button.
 */
internal fun estimateDockWidthDp(
        appTiles: Int,
        showProjectionTile: Boolean,
        showDynamicSlot: Boolean,
        editMode: Boolean,
        metrics: V2Metrics = V2Metrics.NORMAL
): Float {
        val nav = metrics.navTile
        val app = metrics.appTile
        var width = nav + nav
        var items = 2
        if (showProjectionTile) {
                width += app
                items++
        }
        width += appTiles.coerceAtLeast(0) * app
        items += appTiles.coerceAtLeast(0)
        if (showDynamicSlot) {
                width += 5f + app
                items += 2
        }
        if (editMode) {
                width += 112f
                items += 1
        } else {
                width += nav + nav
                items += 2
        }
        return width + metrics.gap * (items - 1)
}

/**
 * Free space (dp) between the end of the left group and the start of the centred dock.
 * [contentWidthDp] is the width of the padded content box the dock is centred in.
 * Negative means the two overlap.
 */
internal fun resolveLeftGroupClearanceDp(
        contentWidthDp: Float,
        dockWidthDp: Float,
        leftGroupWidthDp: Float = V2_LEFT_GROUP_WIDTH_DP
): Float = (contentWidthDp - dockWidthDp) / 2f - leftGroupWidthDp

// ---- Popup inactivity timeout ---------------------------------------------------------------

/**
 * The fan/A-C, temperature, volume and drive-mode popups close after this long without a touch; a tap on
 * temperature or volume (the swipe HUD) and the classic bar's sliders use it too (owner, 2026-12-04).
 */
internal const val POPUP_IDLE_TIMEOUT_MS = 5_000L

/**
 * Reports touches to the popup inactivity timeout. It only watches (Initial pass, nothing consumed),
 * so gestures underneath are unaffected.
 */
internal fun Modifier.trackPopupTouches(): Modifier = this.pointerInput(Unit) {
        awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                BottomBarState.popupFingerDown = true
                BottomBarState.popupTouchTick++
                try {
                        do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                } finally {
                        BottomBarState.popupFingerDown = false
                        BottomBarState.popupTouchTick++
                }
        }
}

/** Closes the v2 quick popups after [POPUP_IDLE_TIMEOUT_MS] without a touch on them or on the bar. */
@Composable
internal fun PopupIdleTimeout() {
        val acOpen = BottomBarState.isAcMenuExpanded
        val modesOpen = BottomBarState.isSettingsMenuExpanded
        val hudOpen = BottomBarState.activeSwipeHud != null
        val fingerDown = BottomBarState.popupFingerDown
        LaunchedEffect(acOpen, modesOpen, hudOpen, fingerDown, BottomBarState.popupTouchTick) {
                if (fingerDown || !(acOpen || modesOpen || hudOpen)) return@LaunchedEffect
                kotlinx.coroutines.delay(POPUP_IDLE_TIMEOUT_MS)
                BottomBarState.isAcMenuExpanded = false
                BottomBarState.isSettingsMenuExpanded = false
                BottomBarState.activeSwipeHud = null
        }
}

// ---- Press / selection feedback ------------------------------------------------------------

/** Springy press scale. State is read in the graphicsLayer lambda, so it never recomposes. */
@Composable
internal fun Modifier.dockPressScale(pressed: Boolean, pressedScale: Float = 0.92f): Modifier {
        val scale = animateFloatAsState(
                targetValue = if (pressed) pressedScale else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 700f),
                label = "dockPressScale"
        )
        return this.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
        }
}

/** Tint that eases between idle and active instead of flipping instantly. */
@Composable
internal fun animatedDockTint(
        active: Boolean,
        activeColor: Color = DockAccentBlue,
        idleColor: Color = Color.White.copy(alpha = 0.90f)
): Color {
        val tint by animateColorAsState(
                targetValue = if (active) activeColor else idleColor,
                animationSpec = tween(durationMillis = 150),
                label = "dockTint"
        )
        return tint
}

/** Dark gray underline for an app that is open but not in front. */
internal val DockOpenIndicatorGray = Color(0xFF30343A)

/** Indicator width; wide enough to read at arm's length on the head unit. */
internal val DOCK_INDICATOR_WIDTH = 30.dp

/**
 * Underline under a dock tile, drawn flush with the bottom edge of the bar: blue for the foreground
 * app, dark gray for an app that is open behind it. Grows / shrinks from the centre.
 */
@Composable
internal fun DockAppIndicator(
        active: Boolean,
        open: Boolean,
        modifier: Modifier = Modifier,
        sizeScale: Float = 1f
) {
        val width by animateDpAsState(
                targetValue = if (active || open) DOCK_INDICATOR_WIDTH * sizeScale else 0.dp,
                animationSpec = tween(durationMillis = DOCK_ANIM_MS, easing = FastOutSlowInEasing),
                label = "dockIndicatorWidth"
        )
        val color by animateColorAsState(
                targetValue = if (active) DockAccentBlue else DockOpenIndicatorGray,
                animationSpec = tween(durationMillis = 150),
                label = "dockIndicatorColor"
        )
        if (width > 0.dp) {
                Box(
                        modifier = modifier
                                .size(width = width, height = 3.dp * sizeScale)
                                .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                .background(color)
                )
        }
}

internal enum class DockReleaseAction { CLOSE, OPEN, NONE }

/** What letting go of a tile dragged upwards does. Offsets are negative upwards; [peak] is the furthest one reached. */
internal fun resolveDockRelease(
        released: Boolean,
        dy: Float,
        peak: Float,
        velocityY: Float,
        closeDistance: Float,
        flickMinDistance: Float,
        flickVelocity: Float
): DockReleaseAction = when {
        dy <= -closeDistance || (dy <= -flickMinDistance && velocityY <= -flickVelocity) -> DockReleaseAction.CLOSE
        released && peak > -closeDistance -> DockReleaseAction.OPEN
        else -> DockReleaseAction.NONE
}

/**
 * Swipe up on a tile to close its app: no press-and-hold needed, a quick flick or a long drag both
 * count. The tile follows the finger, and on release it slides up and fades, [onClose] runs, and the
 * tile fades back in. A swipe too short to close springs back and runs [onShortSwipe]: it was a tap
 * with a moving finger. One pulled past the close distance and brought back does nothing.
 *
 * The gesture is read on the Initial pass and the vertical moves are consumed once it is clearly an
 * upward swipe, so neither the tile's own click handler nor the bar's swipe-up action (dashboard /
 * Impulse Home) also reacts to it. The pointer handler sits outside the graphicsLayer on purpose:
 * inside it, the moving layer would feed back into the drag deltas.
 */
@Composable
internal fun Modifier.dockSwipeUpToClose(
        enabled: Boolean,
        onShortSwipe: () -> Unit,
        onClose: () -> Unit
): Modifier {
        val offset = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val closeDistancePx = with(density) { 16.dp.toPx() }
        val flickMinDistancePx = with(density) { 8.dp.toPx() }
        val flickVelocityPx = with(density) { 600.dp.toPx() }
        val travelPx = with(density) { 44.dp.toPx() }
        val currentOnClose by rememberUpdatedState(onClose)
        val currentOnShortSwipe by rememberUpdatedState(onShortSwipe)

        val gesture = if (!enabled) this else this.pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var dragging = false
                        var dy = 0f
                        var peak = 0f
                        var released = false
                        while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                        released = true
                                        break
                                }
                                val dx = change.position.x - down.position.x
                                dy = change.position.y - down.position.y
                                peak = minOf(peak, dy)
                                tracker.addPosition(change.uptimeMillis, change.position)
                                if (!dragging && dy < -slop && abs(dy) > abs(dx)) dragging = true
                                if (dragging) {
                                        change.consume()
                                        val target = dy.coerceIn(-travelPx, 0f)
                                        scope.launch { offset.snapTo(target) }
                                }
                        }
                        if (!dragging) return@awaitEachGesture
                        val velocityY = tracker.calculateVelocity().y
                        val action = resolveDockRelease(
                                released, dy, peak, velocityY, closeDistancePx, flickMinDistancePx, flickVelocityPx
                        )
                        val close = action == DockReleaseAction.CLOSE
                        android.util.Log.w("DockSwipe", "release dy=$dy velocityY=$velocityY action=$action")
                        if (action == DockReleaseAction.OPEN) currentOnShortSwipe()
                        scope.launch {
                                if (close) {
                                        offset.animateTo(-travelPx, tween(140, easing = FastOutSlowInEasing))
                                        currentOnClose()
                                        offset.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                                } else {
                                        offset.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 500f))
                                }
                        }
                }
        }
        return gesture.graphicsLayer {
                translationY = offset.value
                alpha = 1f - (-offset.value / travelPx).coerceIn(0f, 1f)
        }
}

// ---- Dock edit mode ----------------------------------------------------------------------

/**
 * Rotation (degrees) for the edit-mode wobble. The infinite transition only exists while
 * [enabled], so the idle bar does not tick a frame clock. [phaseMs] de-syncs neighbouring tiles.
 */
@Composable
internal fun rememberDockJiggle(enabled: Boolean, phaseMs: Int = 0): State<Float> {
        if (!enabled) return remember { mutableStateOf(0f) }
        val transition = rememberInfiniteTransition(label = "dockJiggle")
        return transition.animateFloat(
                initialValue = -1.1f,
                targetValue = 1.1f,
                animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 170, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse,
                        initialStartOffset = StartOffset(phaseMs)
                ),
                label = "jiggleRotation"
        )
}

/** One-shot fade + scale-in for tiles that join the dock (edit slots, dynamic app). */
@Composable
internal fun Modifier.dockAppear(): Modifier {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
                progress.animateTo(1f, tween(DOCK_ANIM_MS, easing = FastOutSlowInEasing))
        }
        return this.graphicsLayer {
                val p = progress.value
                alpha = p
                scaleX = 0.8f + 0.2f * p
                scaleY = 0.8f + 0.2f * p
        }
}

/** Round edit-mode badge (remove / pin) with a 24dp touch area and a pop-in animation. */
@Composable
internal fun DockEditBadge(
        visible: Boolean,
        color: Color,
        icon: ImageVector,
        contentDescription: String,
        onClick: () -> Unit,
        modifier: Modifier = Modifier
) {
        AnimatedVisibility(
                visible = visible,
                enter = scaleIn(tween(DOCK_ANIM_MS), initialScale = 0.4f) + fadeIn(tween(DOCK_ANIM_MS)),
                exit = scaleOut(tween(120), targetScale = 0.4f) + fadeOut(tween(120)),
                modifier = modifier
        ) {
                Box(
                        modifier = Modifier.size(24.dp).clickable(onClick = onClick),
                        contentAlignment = Alignment.Center
                ) {
                        Box(
                                modifier = Modifier.size(18.dp).clip(CircleShape).background(color),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        imageVector = icon,
                                        contentDescription = contentDescription,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                )
                        }
                }
        }
}

// ---- Fan icon -----------------------------------------------------------------------------

private const val FAN_LEVELS = 7

// Swirl 3-blade rotor: wide curved blades (64-unit grid, hub at the origin, blade pointing up).
private const val FAN_BLADE = "M0 -4 C-9 -8 -11 -20 -2 -26.5 C7 -31 13 -22 9 -14.5 C7 -10 4 -7 0 -4 Z"

/**
 * CoffeeOS-style fan: three wide swirl blades inside a ring of 7 segments, one per strength level. The
 * segments fill in order up to [speed] (0..7), the rest stay dim; level 0 dims everything. The ring
 * never rotates; only the blades do ([rotationDegrees] is a lambda so a spinning fan only re-runs the
 * draw phase). Paths are built once per size ([drawWithCache]); the ring fill eases between levels.
 */
@Composable
fun CoffeeOsFanIcon(
        speed: Int = 7,
        modifier: Modifier = Modifier.size(22.dp),
        tint: Color = Color.White,
        rotationDegrees: () -> Float = { 0f }
) {
        val level = animateFloatAsState(
                targetValue = speed.coerceIn(0, FAN_LEVELS).toFloat(),
                animationSpec = tween(durationMillis = 180),
                label = "fanLevel"
        )
        val isOff = speed <= 0
        Box(
                modifier = modifier.drawWithCache {
                        val u = size.minDimension / 64f
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val blade = PathParser().parsePathString(FAN_BLADE).toPath()
                        val ringRadius = 29f * u
                        val ringStroke = Stroke(width = 3.4f * u, cap = StrokeCap.Round)
                        val ringTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                        val ringSize = androidx.compose.ui.geometry.Size(ringRadius * 2, ringRadius * 2)
                        onDrawBehind {
                                // Level ring: 7 arcs, starting at 12 o'clock, clockwise.
                                val gap = 11f
                                val sweep = (360f - gap * FAN_LEVELS) / FAN_LEVELS
                                for (i in 0 until FAN_LEVELS) {
                                        val fill = (level.value - i).coerceIn(0f, 1f)
                                        drawArc(
                                                color = tint.copy(alpha = tint.alpha * (FAN_DIM_ALPHA + (1f - FAN_DIM_ALPHA) * fill)),
                                                startAngle = -90f + gap / 2f + i * (sweep + gap),
                                                sweepAngle = sweep,
                                                useCenter = false,
                                                topLeft = ringTopLeft,
                                                size = ringSize,
                                                style = ringStroke
                                        )
                                }
                                val bladeColor = tint.copy(alpha = tint.alpha * if (isOff) 0.45f else 1f)
                                withTransform({
                                        translate(center.x, center.y)
                                        scale(u * 0.80f, u * 0.80f, pivot = Offset.Zero)
                                        rotate(degrees = rotationDegrees(), pivot = Offset.Zero)
                                }) {
                                        for (b in 0 until 3) {
                                                rotate(degrees = b * 120f, pivot = Offset.Zero) {
                                                        drawPath(blade, bladeColor)
                                                }
                                        }
                                        drawCircle(bladeColor, radius = 5.4f, center = Offset.Zero)
                                }
                        }
                }
        )
}

private const val FAN_DIM_ALPHA = 0.26f

/** How long the blades keep spinning after the fan is used. */
private const val FAN_SPIN_BURST_MS = 3000L

/**
 * Fan icon used by the v2 fan control. The blades only spin for a few seconds after the fan is
 * used (level change, power change, or [kick] bumped by a tap), then glide to rest on a
 * blade-symmetric angle. The first composition (bar just shown) never spins. The ring stays still.
 */
@Composable
internal fun SpinningFanIndicator(
        speed: Int,
        isPowerOn: Boolean,
        tint: Color,
        kick: Int = 0,
        modifier: Modifier = Modifier,
        sizeScale: Float = 1f
) {
        val rotation = remember { Animatable(0f) }
        var primed by remember { mutableStateOf(false) }
        LaunchedEffect(speed, isPowerOn, kick) {
                val shouldSpin = primed && isPowerOn && speed > 0
                primed = true
                if (shouldSpin) {
                        val periodMs = (2600 - speed.coerceIn(1, FAN_LEVELS) * 320).coerceAtLeast(450)
                        withTimeoutOrNull(FAN_SPIN_BURST_MS) {
                                while (true) {
                                        rotation.animateTo(rotation.value + 360f, tween(periodMs, easing = LinearEasing))
                                }
                        }
                }
                // Blades are 90-degree symmetric: settle on the next multiple of 90.
                val rest = ceil(rotation.value / 90f) * 90f
                if (rest != rotation.value) {
                        rotation.animateTo(rest, tween(if (shouldSpin) 700 else 300, easing = LinearOutSlowInEasing))
                }
                rotation.snapTo(rest % 360f)
        }
        CoffeeOsFanIcon(
                speed = if (isPowerOn) speed else 0,
                modifier = modifier.size(38.dp * sizeScale),
                tint = tint,
                rotationDegrees = { rotation.value }
        )
}

internal val MaxAcGreen = Color(0xFF26D07C)

/** Whether the automatic Max A/C is running, kept up to date. */
@Composable
internal fun rememberMaxAcActive(): Boolean {
        val serviceManager = br.com.redesurftank.havalshisuku.managers.ServiceManager.getInstance()
        var active by remember { mutableStateOf(serviceManager.isMaxAcActive) }
        androidx.compose.runtime.DisposableEffect(Unit) {
                val listener =
                        br.com.redesurftank.havalshisuku.listeners.IServiceManagerEvent { event, _ ->
                                if (event == br.com.redesurftank.havalshisuku.models.ServiceManagerEventType.MAX_AUTO_AC_STATUS_CHANGED) {
                                        active = serviceManager.isMaxAcActive
                                }
                        }
                serviceManager.addServiceManagerEventListener(listener)
                active = serviceManager.isMaxAcActive
                onDispose { serviceManager.removeServiceManagerEventListener(listener) }
        }
        return active
}

/** "MAX" at the fan icon's lower-left corner, mirroring [FanLevelLabel] on the right. */
@Composable
internal fun FanMaxLabel(modifier: Modifier = Modifier, sizeScale: Float = 1f) {
        Box(modifier = modifier.size(width = 34.dp, height = 14.dp * sizeScale), contentAlignment = Alignment.BottomEnd) {
                Text(
                        text = "MAX",
                        maxLines = 1,
                        softWrap = false,
                        style = TextStyle(
                                fontFamily = Michroma,
                                fontSize = 8.sp * sizeScale,
                                fontWeight = FontWeight.Bold,
                                color = MaxAcGreen
                        )
                )
        }
}

/**
 * Fan level set as a subscript at the icon's lower-right corner (0 -> "OFF"). Changing it gives feedback: the value cross-fades, pops
 * (spring scale) and flashes the accent colour for a moment. The first composition stays quiet.
 */
@Composable
internal fun FanLevelLabel(
        speed: Int,
        isPowerOn: Boolean,
        color: Color,
        modifier: Modifier = Modifier,
        sizeScale: Float = 1f
) {
        val text = if (!isPowerOn || speed == 0) "OFF" else "$speed"
        var seen by remember { mutableStateOf(false) }
        var flash by remember { mutableStateOf(false) }
        val pop = remember { Animatable(1f) }
        LaunchedEffect(text) {
                if (seen) {
                        flash = true
                        pop.snapTo(1.35f)
                        pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 450f))
                        kotlinx.coroutines.delay(250)
                        flash = false
                } else {
                        seen = true
                }
        }
        val shown by animateColorAsState(
                targetValue = if (flash) DockAccentBlue else color,
                animationSpec = tween(durationMillis = 140),
                label = "fanLevelColor"
        )
        Box(modifier = modifier.size(width = 30.dp, height = 14.dp * sizeScale), contentAlignment = Alignment.BottomStart) {
                AnimatedContent(
                        targetState = text,
                        transitionSpec = { (fadeIn(tween(120)) togetherWith fadeOut(tween(90))).using(SizeTransform(clip = false)) },
                        label = "fanLevelLabel"
                ) { value ->
                        Text(
                                text = value,
                                maxLines = 1,
                                softWrap = false,
                                style = TextStyle(
                                        fontFamily = Michroma,
                                        fontSize = if (value == "OFF") 8.sp * sizeScale else 11.sp * sizeScale,
                                        fontWeight = FontWeight.Bold,
                                        color = shown
                                ),
                                modifier = Modifier.graphicsLayer {
                                        scaleX = pop.value
                                        scaleY = pop.value
                                }
                        )
                }
        }
}

// ---- Enviar / Trazer ----------------------------------------------------------------------

/** Compact width (dp) of an Enviar/Trazer tile; the wide width is this plus half of the left gap. */
internal const val V2_TRANSFER_COMPACT_WIDTH_DP = 52f

/** Smallest left gap (dp) that is worth widening the tiles into. */
internal const val V2_MIN_WIDE_GAP_DP = 28f

/**
 * Moves the foreground app between the main display and the cluster.
 * [ChevronDirection.LEFT] = "Enviar" (towards the cluster), [ChevronDirection.RIGHT] = "Trazer".
 *
 * [widthProgress] morphs the tile: 0 = compact (arrow with its caption underneath, 52dp), 1 = wide
 * ([wideWidthDp]: arrow beside the caption). Wide is used when the left navigation pane is hidden; compact
 * when the pane or Android Auto / CarPlay takes the left of the screen. The arrow nudges in the
 * direction of travel on tap and when Trazer becomes available.
 */
@Composable
internal fun ClusterTransferTile(
        direction: ChevronDirection,
        enabled: Boolean,
        description: String,
        widthProgress: Float,
        wideWidthDp: Float,
        metrics: V2Metrics = V2Metrics.NORMAL,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
) {
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val pressBg by animateColorAsState(
                targetValue = if (pressed && enabled) DockAccentBlue.copy(alpha = 0.35f) else Color.Transparent,
                animationSpec = tween(durationMillis = if (pressed) 50 else 300),
                label = "transferBg"
        )
        val tint = animatedDockTint(
                active = pressed && enabled,
                idleColor = if (enabled) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.28f)
        )

        val scope = rememberCoroutineScope()
        val sweep = remember { Animatable(0f) }
        suspend fun playSweep() {
                sweep.snapTo(0f)
                sweep.animateTo(1f, tween(420, easing = LinearEasing))
                sweep.snapTo(0f)
        }
        var wasEnabled by remember { mutableStateOf(enabled) }
        LaunchedEffect(enabled) {
                if (enabled && !wasEnabled) playSweep()
                wasEnabled = enabled
        }

        val progress = widthProgress.coerceIn(0f, 1f)
        val toCluster = direction == ChevronDirection.LEFT
        val tileWidth = (V2_TRANSFER_COMPACT_WIDTH_DP + (wideWidthDp - V2_TRANSFER_COMPACT_WIDTH_DP) * progress).dp
        val caption = if (toCluster) "ENVIAR" else "TRAZER"
        val captionStyle = TextStyle(
                fontFamily = Michroma,
                fontSize = metrics.transferFont.sp,
                fontWeight = FontWeight.Bold,
                color = tint
        )

        Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                        .dockPressScale(pressed && enabled)
                        .size(width = tileWidth, height = metrics.transferHeight.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(pressBg)
                        .semantics { this.contentDescription = description }
                        .clickable(
                                enabled = enabled,
                                interactionSource = interaction,
                                indication = null
                        ) {
                                scope.launch { playSweep() }
                                onClick()
                        }
        ) {
                if (progress < 0.99f) {
                        // Compact: long arrow with the caption underneath.
                        Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.graphicsLayer { alpha = 1f - progress }
                        ) {
                                TransferArrow(toCluster, tint, { sweep.value }, Modifier.size(width = 30.dp * metrics.iconScale, height = 18.dp * metrics.iconScale))
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(text = caption, maxLines = 1, softWrap = false, style = captionStyle)
                        }
                }
                if (progress > 0.01f) {
                        // Wide: arrow beside the caption.
                        Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.graphicsLayer { alpha = progress }
                        ) {
                                val arrow = @Composable {
                                        TransferArrow(toCluster, tint, { sweep.value }, Modifier.size(width = 28.dp, height = 20.dp))
                                }
                                if (toCluster) {
                                        arrow()
                                        Text(text = caption, maxLines = 1, softWrap = false, style = captionStyle.copy(fontSize = metrics.transferWideFont.sp))
                                } else {
                                        Text(text = caption, maxLines = 1, softWrap = false, style = captionStyle.copy(fontSize = metrics.transferWideFont.sp))
                                        arrow()
                                }
                        }
                }
        }
}

/** Long arrow (shaft + open head) pointing left for "Enviar" and right for "Trazer"; nudges while [sweep] plays. */
@Composable
private fun TransferArrow(
        toCluster: Boolean,
        tint: Color,
        sweep: () -> Float,
        modifier: Modifier = Modifier
) {
        Canvas(
                modifier = modifier.graphicsLayer {
                        val nudge = kotlin.math.sin(Math.PI.toFloat() * sweep()) * 4.dp.toPx()
                        translationX = if (toCluster) -nudge else nudge
                }
        ) {
                val w = size.width
                val h = size.height
                val stroke = 2.4.dp.toPx()
                val edge = 1.2.dp.toPx()
                val tail = if (toCluster) w - edge else edge
                val tip = if (toCluster) edge else w - edge
                val headDx = (if (toCluster) 1f else -1f) * minOf(7.dp.toPx(), w * 0.32f)
                val headDy = minOf(6.dp.toPx(), h * 0.34f)
                drawLine(tint, Offset(tail, h / 2f), Offset(tip, h / 2f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawPath(
                        Path().apply {
                                moveTo(tip + headDx, h / 2f - headDy)
                                lineTo(tip, h / 2f)
                                lineTo(tip + headDx, h / 2f + headDy)
                        },
                        color = tint,
                        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
        }
}

// ---- Drive-mode wheel ---------------------------------------------------------------------

/** Badge shown on the vehicle-modes button for the current drive mode. Normal has no badge. */
internal enum class DriveModeBadge(val label: String) {
        ECO("Eco"),
        SPORT("Sport"),
        SNOW("Neve"),
        SAND("Areia"),
        MUD("Lama")
}

/** Drive-mode values as used by the settings menu: 0 Normal, 1 Sport, 2 Eco, 3 Neve, 4 Areia, 5 Lama. */
internal fun resolveDriveModeBadge(driveMode: String?): DriveModeBadge? = when (driveMode) {
        "1" -> DriveModeBadge.SPORT
        "2" -> DriveModeBadge.ECO
        "3" -> DriveModeBadge.SNOW
        "4" -> DriveModeBadge.SAND
        "5" -> DriveModeBadge.MUD
        else -> null
}

internal fun driveModeDescription(driveMode: String?): String =
        "Modos do veículo" + (resolveDriveModeBadge(driveMode)?.let { ": ${it.label}" } ?: "")

// Symbol outlines, centred on (0, 0) in a +-7 unit box (SVG path syntax).
private const val SYMBOL_FLAME =
        "M0 -6.8 C3.6 -3.2 5 -0.6 5 2 A5 5 0 0 1 -5 2 C-5 0 -3.7 -1.4 -2.5 -2.5 C-2.3 -0.6 -1.4 0.3 -0.4 0.3 C-1 -2.3 -0.7 -4.6 0 -6.8 Z"
private const val SYMBOL_LEAF =
        "M-4.8 4.8 C-5.8 -2.5 -0.8 -6 5.2 -5.6 C5.6 0.6 1.9 5.6 -4.8 4.8 Z"
private const val SYMBOL_DUNES = "M-6.8 4.6 L-2.2 -2.4 L1.4 2.4 L3.6 -0.4 L6.8 4.6 Z"
private const val SYMBOL_DROP =
        "M0 -6.6 C3.2 -2.2 4.8 0 4.8 2.6 A4.8 4.8 0 0 1 -4.8 2.6 C-4.8 0 -3.2 -2.2 0 -6.6 Z"

/**
 * Material "tune" icon for the vehicle-modes button (was a hand-drawn steering wheel). The icon is
 * the fixed identity of the button; a
 * small badge in the top-right corner tells the current drive mode (none for Normal). The icon
 * eases towards the lower-left while a badge is present so the pair stays visually balanced, and
 * the badge pops in/out when the mode changes.
 */
@Composable
internal fun DriveModeWheelIcon(
        driveMode: String?,
        tint: Color,
        modifier: Modifier = Modifier,
        sizeScale: Float = 1f
) {
        val badge = resolveDriveModeBadge(driveMode)
        val shift = animateFloatAsState(
                targetValue = if (badge != null) 1f else 0f,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "wheelShift"
        )
        Box(
                modifier = modifier
                        .size(DOCK_WHEEL_ICON_DP.dp * sizeScale)
                        .semantics { this.contentDescription = driveModeDescription(driveMode) }
        ) {
                // Material "tune" (owner pick, 2026-12-04), replacing the hand-drawn wheel.
                Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                        val p = shift.value
                                        val u = size.minDimension / 64f
                                        translationX = -2.5f * p * u
                                        translationY = 2.5f * p * u
                                        scaleX = 1f - 0.08f * p
                                        scaleY = 1f - 0.08f * p
                                }
                )
                AnimatedContent(
                        targetState = badge,
                        transitionSpec = {
                                (scaleIn(spring(dampingRatio = 0.55f, stiffness = 500f), initialScale = 0.3f) + fadeIn(tween(120))) togetherWith
                                        (scaleOut(tween(110), targetScale = 0.3f) + fadeOut(tween(110)))
                        },
                        modifier = Modifier.align(Alignment.TopEnd),
                        label = "driveModeBadge"
                ) { current ->
                        if (current == null) {
                                Box(modifier = Modifier.size(15.dp * sizeScale))
                        } else {
                                DriveModeBadgeGlyph(current, Modifier.size(15.dp * sizeScale))
                        }
                }
        }
}

@Composable
private fun DriveModeBadgeGlyph(badge: DriveModeBadge, modifier: Modifier = Modifier) {
        Canvas(modifier = modifier) {
                val u = size.minDimension / 30f
                val c = Offset(size.width / 2f, size.height / 2f)
                // Black separator ring so the badge reads as cut out of the wheel.
                drawCircle(Color.Black, radius = size.minDimension / 2f, center = c)
                drawCircle(DockAccentBlue, radius = size.minDimension / 2f - 1.4f * u, center = c)
                withTransform({
                        translate(c.x, c.y)
                        scale(u * 1.35f, u * 1.35f, pivot = Offset.Zero)
                }) {
                        when (badge) {
                                DriveModeBadge.SPORT -> drawPath(parseSymbol(SYMBOL_FLAME), Color.White)
                                DriveModeBadge.ECO -> {
                                        drawPath(parseSymbol(SYMBOL_LEAF), Color.White)
                                        drawLine(DockAccentBlue, Offset(-4.4f, 4.4f), Offset(1.4f, -1.4f), strokeWidth = 1.1f, cap = StrokeCap.Round)
                                }
                                DriveModeBadge.SAND -> drawPath(parseSymbol(SYMBOL_DUNES), Color.White)
                                DriveModeBadge.MUD -> drawPath(parseSymbol(SYMBOL_DROP), Color.White)
                                DriveModeBadge.SNOW -> {
                                        val arm = 6f
                                        for (a in 0 until 3) {
                                                val ang = Math.toRadians(a * 60.0 + 90.0)
                                                val dx = (kotlin.math.cos(ang) * arm).toFloat()
                                                val dy = (kotlin.math.sin(ang) * arm).toFloat()
                                                drawLine(Color.White, Offset(-dx, -dy), Offset(dx, dy), strokeWidth = 1.7f, cap = StrokeCap.Round)
                                        }
                                }
                        }
                }
        }
}

private fun parseSymbol(data: String): Path = PathParser().parsePathString(data).toPath()

// ---- Car writes off the main thread -----------------------------------------------------------

private val carWriteExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BottomBarCarWrite").apply { isDaemon = true }
}

/**
 * Sends a car write from a single background thread, in call order.
 *
 * [ServiceManager.updateData] is synchronous: for HVAC keys the first write also checks the
 * foreground app, runs `pm disable-user` / `am force-stop` through Shizuku and sleeps 150 ms before
 * the request goes out. Called from a tap or a drag it froze the bar, so the optimistic UI update
 * (already applied by the caller) was not drawn until the car call returned. One thread keeps
 * related writes ordered (for example fan speed, then power).
 */
internal fun br.com.redesurftank.havalshisuku.managers.ServiceManager.updateDataAsync(key: String, value: String) {
        carWriteExecutor.execute {
                try {
                        updateData(key, value)
                } catch (t: Throwable) {
                        android.util.Log.e("BottomBarV2", "Async car write failed for $key", t)
                }
        }
}
