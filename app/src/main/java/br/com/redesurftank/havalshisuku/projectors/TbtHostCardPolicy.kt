package br.com.redesurftank.havalshisuku.projectors

import br.com.redesurftank.havalshisuku.models.TbtOwner
import br.com.redesurftank.havalshisuku.models.ThemeMetadata
import br.com.redesurftank.havalshisuku.models.ThemeTurnByTurn
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure decisions for the host turn-by-turn card (docs/architecture/tbt-host-card.md): who draws
 * the card on the active theme, where the host card goes (the Telas choice, clamped to the
 * cluster's safe area) and what the injected script is told. The host card is configured apart from
 * the theme (owner, 2026-12-04), except the default Topo position: there the theme's
 * `<TurnByTurn x/y>` places it, so it stays clear of that theme's header (owner, 2026-12-18).
 */
object TbtHostCardPolicy {
    const val CANVAS_WIDTH = 1920
    const val CANVAS_HEIGHT = 720
    const val MARGIN = 16

    /** The shared card at 100 %: 549 wide, 152 tall plus the lanes sub-card (bottom at 224). */
    const val CARD_WIDTH = 549
    const val CARD_HEIGHT = 224

    const val DEFAULT_CENTER_X = 960
    const val DEFAULT_TOP = 80
    const val CENTER_TOP = 284
    const val BOTTOM_TOP = 420

    const val DEFAULT_SCALE = 100
    const val MIN_SCALE = 70
    const val MAX_SCALE = 130

    const val DEFAULT_OPACITY = 70
    const val MIN_OPACITY = 30
    const val MAX_OPACITY = 95

    /** How long "Mostrar no cluster" shows the sample maneuver. */
    const val SAMPLE_MS = 15_000L

    data class Box(val x: Int, val y: Int, val width: Int, val height: Int) {
        val right: Int get() = x + width
        val bottom: Int get() = y + height
        fun intersects(other: Box): Boolean =
            x < other.right && other.x < right && y < other.bottom && other.y < bottom
    }

    /**
     * OEM foreground drawn above the WebView (READY, speed-limit sign, ESP): no-draw zones for
     * the card. Same safe zones as cluster-widgets/dev/fixed-cluster-foreground.js.
     */
    val OEM_ZONES: List<Box> = listOf(
        Box(238, 315, 104, 60),
        Box(225, 475, 90, 90),
        Box(330, 445, 100, 100)
    )
    private val OEM_UNION = Box(225, 315, 205, 250)

    enum class Position(val wire: String) {
        TOP("top"), CENTER("center"), BOTTOM("bottom"), CUSTOM("custom");

        companion object {
            /** "theme" (Padrão do tema, removed 2026-12-04) and unknown tokens read as Topo. */
            fun parse(raw: String?): Position = entries.firstOrNull { it.wire == raw } ?: TOP
        }
    }

    enum class Style(val wire: String) {
        GLASS("glass"), SOLID("solid"), THEME("theme"), GLASS_BLUR("glass_blur");

        companion object {
            fun parse(raw: String?): Style = entries.firstOrNull { it.wire == raw } ?: GLASS
        }
    }

    data class Settings(
        val enabled: Boolean = true,
        val position: Position = Position.TOP,
        val customCenterX: Int = DEFAULT_CENTER_X,
        val customTop: Int = DEFAULT_TOP,
        val scalePercent: Int = DEFAULT_SCALE,
        val style: Style = Style.GLASS,
        val opacityPercent: Int = DEFAULT_OPACITY,
        /** "Permitir que o tema use o próprio card" off: the host card also replaces a theme's own. */
        val hostReplacesThemeCard: Boolean = false
    )

    /** Card centre x, top y and size, in the 1920x720 canvas. */
    data class Placement(val centerX: Int, val top: Int, val scalePercent: Int) {
        val scale: Double get() = scalePercent / 100.0
        fun box(): Box {
            val w = (CARD_WIDTH * scale).roundToInt()
            val h = (CARD_HEIGHT * scale).roundToInt()
            return Box(centerX - w / 2, top, w, h)
        }
    }

    /**
     * The `<TurnByTurn>` of the page the projector loaded. A custom theme answers for itself, so an
     * older theme without the element (null) keeps its own card. [customTheme] is null only when
     * the bundled Default is loaded (also as the fallback for a missing or unsupported theme), which
     * reads its embedded manifest. A debug build's external HTML has no manifest: its own card.
     */
    fun loadedThemeSpec(
        customTheme: ThemeMetadata?,
        embeddedDefault: ThemeTurnByTurn?,
        externalDebugPage: Boolean
    ): ThemeTurnByTurn? = when {
        externalDebugPage -> null
        customTheme != null -> customTheme.turnByTurn
        else -> embeddedDefault
    }

    /**
     * Legacy Sport packages are immutable and outside contract v1: never injected. Otherwise the
     * theme's `<TurnByTurn owner>` decides, and a theme without it keeps drawing its own card,
     * unless [hostReplacesThemeCard]: then the host card takes that theme's place too. `none`
     * (a theme that wants no card) is always kept.
     */
    fun resolveOwner(theme: ThemeTurnByTurn?, isLegacySport: Boolean, hostReplacesThemeCard: Boolean = false): TbtOwner {
        if (isLegacySport) return TbtOwner.THEME
        val declared = theme?.owner ?: TbtOwner.THEME
        return if (declared == TbtOwner.THEME && hostReplacesThemeCard) TbtOwner.HOST else declared
    }

    /**
     * True when a theme that draws its own card must not, because the host card replaces it. The
     * theme then reads the directions as inactive, the "no navigation" value it already handles
     * (as with the navigation switch off), so an older theme that never asks the host hides its card.
     */
    fun themeCardReplaced(theme: ThemeTurnByTurn?, isLegacySport: Boolean, hostReplacesThemeCard: Boolean): Boolean =
        !isLegacySport && (theme?.owner ?: TbtOwner.THEME) == TbtOwner.THEME && hostReplacesThemeCard

    /**
     * Where the Telas choice puts the card, before clamping. Topo is where [theme] asks for it
     * (ApexGT's header is taller, so y = 130); the other choices are the driver's own.
     */
    fun requestedPlacement(settings: Settings, theme: ThemeTurnByTurn?): Placement {
        val (x, y) = when (settings.position) {
            Position.TOP -> (theme?.centerX ?: DEFAULT_CENTER_X) to (theme?.top ?: DEFAULT_TOP)
            Position.CENTER -> DEFAULT_CENTER_X to CENTER_TOP
            Position.BOTTOM -> DEFAULT_CENTER_X to BOTTOM_TOP
            Position.CUSTOM -> settings.customCenterX to settings.customTop
        }
        return Placement(x, y, settings.scalePercent)
    }

    /**
     * Keeps the scaled card (lanes included) inside the canvas with [MARGIN] and off the OEM
     * foreground. An overlapping card moves to the nearest free side of those indicators.
     */
    fun clamp(placement: Placement): Placement {
        val scale = placement.scalePercent.coerceIn(MIN_SCALE, MAX_SCALE)
        val w = (CARD_WIDTH * scale / 100.0).roundToInt()
        val h = (CARD_HEIGHT * scale / 100.0).roundToInt()
        val minX = MARGIN + (w + 1) / 2
        val maxX = CANVAS_WIDTH - MARGIN - (w + 1) / 2
        val maxTop = CANVAS_HEIGHT - MARGIN - h
        var x = placement.centerX.coerceIn(minX, maxX)
        var top = placement.top.coerceIn(MARGIN, maxTop.coerceAtLeast(MARGIN))

        val box = Placement(x, top, scale).box()
        if (box.intersects(OEM_UNION)) {
            val candidates = buildList {
                // Right of the indicators.
                val rightX = OEM_UNION.right + MARGIN + (w + 1) / 2
                if (rightX <= maxX) add(Triple(rightX, top, rightX - x))
                // Above them.
                val aboveTop = OEM_UNION.y - MARGIN - h
                if (aboveTop >= MARGIN) add(Triple(x, aboveTop, top - aboveTop))
                // Below them.
                val belowTop = OEM_UNION.bottom + MARGIN
                if (belowTop <= maxTop) add(Triple(x, belowTop, belowTop - top))
            }
            candidates.minByOrNull { kotlin.math.abs(it.third) }?.let { (cx, cy, _) ->
                x = cx
                top = cy
            }
        }
        return Placement(x, top, scale)
    }

    fun placement(settings: Settings, theme: ThemeTurnByTurn?): Placement = clamp(requestedPlacement(settings, theme))

    /** `window.__impulseTbt.configure(...)` argument. Numbers and fixed tokens only. */
    fun configJson(settings: Settings, theme: ThemeTurnByTurn?): String {
        val p = placement(settings, theme)
        val opacity = settings.opacityPercent.coerceIn(MIN_OPACITY, MAX_OPACITY) / 100.0
        return String.format(
            Locale.US,
            "{\"x\":%d,\"y\":%d,\"scale\":%.2f,\"style\":\"%s\",\"opacity\":%.2f}",
            p.centerX, p.top, p.scale, settings.style.wire, opacity
        )
    }

    /** `window.Android.getTurnByTurnHost()` answer (bridge 1.0.3). */
    fun hostStateJson(owner: TbtOwner, enabled: Boolean): String =
        "{\"v\":1,\"owner\":\"${owner.wire}\",\"enabled\":$enabled}"
}
