package br.com.redesurftank.havalshisuku.projectors

import br.com.redesurftank.havalshisuku.models.TbtOwner
import br.com.redesurftank.havalshisuku.models.ThemeMetadata
import br.com.redesurftank.havalshisuku.models.ThemeTurnByTurn
import br.com.redesurftank.havalshisuku.projectors.TbtHostCardPolicy.Placement
import br.com.redesurftank.havalshisuku.projectors.TbtHostCardPolicy.Position
import br.com.redesurftank.havalshisuku.projectors.TbtHostCardPolicy.Settings
import br.com.redesurftank.havalshisuku.projectors.TbtHostCardPolicy.Style
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TbtHostCardPolicyTest {
    private val apex = ThemeTurnByTurn(TbtOwner.HOST, centerX = 960, top = 130, scalePercent = null)

    @Test
    fun `manifest owner parses host theme none and defaults to theme`() {
        assertEquals(TbtOwner.HOST, ThemeTurnByTurn.fromAttributes("host", null, null, null).owner)
        assertEquals(TbtOwner.HOST, ThemeTurnByTurn.fromAttributes(" HOST ", null, null, null).owner)
        assertEquals(TbtOwner.NONE, ThemeTurnByTurn.fromAttributes("none", null, null, null).owner)
        assertEquals(TbtOwner.THEME, ThemeTurnByTurn.fromAttributes("theme", null, null, null).owner)
        assertEquals(TbtOwner.THEME, ThemeTurnByTurn.fromAttributes(null, null, null, null).owner)
        assertEquals(TbtOwner.THEME, ThemeTurnByTurn.fromAttributes("hostt", null, null, null).owner)
        val spec = ThemeTurnByTurn.fromAttributes("host", " 900 ", "130", "abc")
        assertEquals(900, spec.centerX)
        assertEquals(130, spec.top)
        assertNull(spec.scalePercent)
    }

    @Test
    fun `a theme without the element keeps drawing its own card`() {
        assertEquals(TbtOwner.THEME, TbtHostCardPolicy.resolveOwner(null, isLegacySport = false))
        assertEquals(TbtOwner.HOST, TbtHostCardPolicy.resolveOwner(apex, isLegacySport = false))
        assertEquals(
            TbtOwner.NONE,
            TbtHostCardPolicy.resolveOwner(ThemeTurnByTurn(TbtOwner.NONE), isLegacySport = false)
        )
    }

    @Test
    fun `with the theme override off the host card replaces a theme's own card`() {
        assertEquals(TbtOwner.HOST, TbtHostCardPolicy.resolveOwner(null, isLegacySport = false, hostReplacesThemeCard = true))
        assertEquals(
            TbtOwner.HOST,
            TbtHostCardPolicy.resolveOwner(ThemeTurnByTurn(TbtOwner.THEME), isLegacySport = false, hostReplacesThemeCard = true)
        )
        // A theme that wants no card, and the legacy Sport packages, are left alone.
        assertEquals(
            TbtOwner.NONE,
            TbtHostCardPolicy.resolveOwner(ThemeTurnByTurn(TbtOwner.NONE), isLegacySport = false, hostReplacesThemeCard = true)
        )
        assertEquals(TbtOwner.THEME, TbtHostCardPolicy.resolveOwner(null, isLegacySport = true, hostReplacesThemeCard = true))
    }

    @Test
    fun `only a theme drawing its own card is told the directions are inactive`() {
        assertTrue(TbtHostCardPolicy.themeCardReplaced(null, isLegacySport = false, hostReplacesThemeCard = true))
        assertFalse(TbtHostCardPolicy.themeCardReplaced(null, isLegacySport = false, hostReplacesThemeCard = false))
        assertFalse(TbtHostCardPolicy.themeCardReplaced(apex, isLegacySport = false, hostReplacesThemeCard = true))
        assertFalse(TbtHostCardPolicy.themeCardReplaced(ThemeTurnByTurn(TbtOwner.NONE), isLegacySport = false, hostReplacesThemeCard = true))
        assertFalse(TbtHostCardPolicy.themeCardReplaced(null, isLegacySport = true, hostReplacesThemeCard = true))
    }

    @Test
    fun `an installed older theme with its own card keeps it on the new app`() {
        // e.g. Minimalist 1.0.11 / ApexGT 1.0.20 or any third-party theme: no <TurnByTurn>.
        val oldTheme = ThemeMetadata(name = "Minimalist", description = "", version = "1.0.11", thumbnailUrl = "")
        val defaultSpec = ThemeTurnByTurn(TbtOwner.HOST, 960, 80)
        val spec = TbtHostCardPolicy.loadedThemeSpec(oldTheme, defaultSpec, externalDebugPage = false)
        assertNull("the bundled Default's choice must not leak into a custom theme", spec)
        assertEquals(TbtOwner.THEME, TbtHostCardPolicy.resolveOwner(spec, isLegacySport = false))
    }

    @Test
    fun `the loaded page decides - custom theme, bundled Default or debug HTML`() {
        val defaultSpec = ThemeTurnByTurn(TbtOwner.HOST, 960, 80)
        val newTheme = ThemeMetadata(name = "Apex GT", description = "", version = "1.0.21", thumbnailUrl = "", turnByTurn = apex)
        assertEquals(apex, TbtHostCardPolicy.loadedThemeSpec(newTheme, defaultSpec, externalDebugPage = false))
        assertEquals(defaultSpec, TbtHostCardPolicy.loadedThemeSpec(null, defaultSpec, externalDebugPage = false))
        assertNull(TbtHostCardPolicy.loadedThemeSpec(null, defaultSpec, externalDebugPage = true))
        assertNull(TbtHostCardPolicy.loadedThemeSpec(newTheme, defaultSpec, externalDebugPage = true))
    }

    @Test
    fun `legacy Sport packages are never handed to the host`() {
        assertEquals(TbtOwner.THEME, TbtHostCardPolicy.resolveOwner(apex, isLegacySport = true))
    }

    @Test
    fun `the default card is the top one at 100 percent, where the theme asks for it`() {
        assertEquals(Placement(960, 80, 100), TbtHostCardPolicy.placement(Settings(), null))
        assertEquals(Settings(), Settings(position = Position.TOP))
        // ApexGT's header shows the drive mode down to y ~ 97: at 80 the card covered it.
        assertEquals(Placement(960, 130, 100), TbtHostCardPolicy.placement(Settings(), apex))
        assertTrue(TbtHostCardPolicy.configJson(Settings(), apex).contains("\"y\":130"))
        // A theme without coordinates, and one asking for a spot outside the canvas.
        assertEquals(Placement(960, 80, 100), TbtHostCardPolicy.placement(Settings(), ThemeTurnByTurn(TbtOwner.HOST)))
        assertEquals(TbtHostCardPolicy.MARGIN, TbtHostCardPolicy.placement(Settings(), apex.copy(top = -50)).top)
    }

    @Test
    fun `the theme only places the Topo position`() {
        assertEquals(Placement(960, 284, 100), TbtHostCardPolicy.placement(Settings(position = Position.CENTER), apex))
        assertEquals(Placement(960, 420, 100), TbtHostCardPolicy.placement(Settings(position = Position.BOTTOM), apex))
        assertEquals(
            Placement(1400, 200, 100),
            TbtHostCardPolicy.placement(Settings(position = Position.CUSTOM, customCenterX = 1400, customTop = 200), apex)
        )
    }

    @Test
    fun `presets and custom positions`() {
        assertEquals(Placement(960, 80, 100), TbtHostCardPolicy.placement(Settings(position = Position.TOP), null))
        assertEquals(Placement(960, 284, 100), TbtHostCardPolicy.placement(Settings(position = Position.CENTER), null))
        assertEquals(Placement(960, 420, 100), TbtHostCardPolicy.placement(Settings(position = Position.BOTTOM), null))
        assertEquals(
            Placement(1400, 200, 100),
            TbtHostCardPolicy.placement(Settings(position = Position.CUSTOM, customCenterX = 1400, customTop = 200), null)
        )
    }

    @Test
    fun `size is limited to 70-130 percent`() {
        assertEquals(70, TbtHostCardPolicy.placement(Settings(scalePercent = 10), null).scalePercent)
        assertEquals(130, TbtHostCardPolicy.placement(Settings(scalePercent = 300), null).scalePercent)
    }

    @Test
    fun `the card never leaves the canvas`() {
        val corner = TbtHostCardPolicy.placement(
            Settings(position = Position.CUSTOM, customCenterX = 5000, customTop = 5000, scalePercent = 130), null)
        val box = corner.box()
        assertTrue(box.right <= TbtHostCardPolicy.CANVAS_WIDTH - TbtHostCardPolicy.MARGIN)
        assertTrue(box.bottom <= TbtHostCardPolicy.CANVAS_HEIGHT - TbtHostCardPolicy.MARGIN)
        val origin = TbtHostCardPolicy.placement(
            Settings(position = Position.CUSTOM, customCenterX = -100, customTop = -100), null).box()
        assertTrue(origin.x >= TbtHostCardPolicy.MARGIN)
        assertTrue(origin.y >= TbtHostCardPolicy.MARGIN)
    }

    @Test
    fun `the card never covers READY, the speed-limit sign or ESP`() {
        for (x in 0..1920 step 40) {
            for (y in 0..720 step 20) {
                for (scale in listOf(70, 100, 130)) {
                    val p = TbtHostCardPolicy.placement(
                        Settings(position = Position.CUSTOM, customCenterX = x, customTop = y, scalePercent = scale), null)
                    val box = p.box()
                    TbtHostCardPolicy.OEM_ZONES.forEach { zone ->
                        assertFalse("x=$x y=$y scale=$scale -> $p covers $zone", box.intersects(zone))
                    }
                }
            }
        }
    }

    @Test
    fun `an overlapping card moves to the nearest free side`() {
        // Left third, level with READY: moving right is the smallest move.
        val p = TbtHostCardPolicy.placement(Settings(position = Position.CUSTOM, customCenterX = 500, customTop = 350), null)
        assertEquals(350, p.top)
        assertEquals(430 + TbtHostCardPolicy.MARGIN + 275, p.centerX)
    }

    @Test
    fun `config json carries placement style and opacity`() {
        assertEquals(
            "{\"x\":960,\"y\":80,\"scale\":1.00,\"style\":\"glass\",\"opacity\":0.70}",
            TbtHostCardPolicy.configJson(Settings(), null)
        )
        assertEquals(
            "{\"x\":960,\"y\":284,\"scale\":1.15,\"style\":\"glass_blur\",\"opacity\":0.95}",
            TbtHostCardPolicy.configJson(
                Settings(position = Position.CENTER, scalePercent = 115, style = Style.GLASS_BLUR, opacityPercent = 120), null)
        )
        assertEquals(
            "{\"x\":960,\"y\":80,\"scale\":1.00,\"style\":\"solid\",\"opacity\":0.30}",
            TbtHostCardPolicy.configJson(Settings(style = Style.SOLID, opacityPercent = 0), null)
        )
    }

    @Test
    fun `unknown stored tokens fall back to the defaults`() {
        assertEquals(Position.TOP, Position.parse(null))
        assertEquals(Position.TOP, Position.parse("left"))
        // "Padrão do tema" was removed (2026-12-04): a stored choice reads as Topo.
        assertEquals(Position.TOP, Position.parse("theme"))
        assertEquals(Style.GLASS, Style.parse(null))
        assertEquals(Style.GLASS, Style.parse("original"))
        assertEquals(Style.THEME, Style.parse("theme"))
    }

    @Test
    fun `bridge answer`() {
        assertEquals("{\"v\":1,\"owner\":\"host\",\"enabled\":true}", TbtHostCardPolicy.hostStateJson(TbtOwner.HOST, true))
        assertEquals("{\"v\":1,\"owner\":\"theme\",\"enabled\":false}", TbtHostCardPolicy.hostStateJson(TbtOwner.THEME, false))
    }

    @Test
    fun `theme manifest parser reads TurnByTurn from attributes`() {
        val source = File("src/main/java/br/com/redesurftank/havalshisuku/managers/ThemeManager.kt").readText()
        assertTrue(source.contains("\"TurnByTurn\" -> turnByTurn ="))
        assertTrue(source.contains("parser.getAttributeValue(null, \"owner\")"))
        assertTrue(source.contains("turnByTurn = turnByTurn"))
    }

    @Test
    fun `bundled themes declare the host card at today's position`() {
        fun manifest(path: String) = File(path).readText()
        val default = manifest("src/main/assets/Default/theme.xml")
        assertTrue(default.contains("<TurnByTurn owner=\"host\" x=\"960\" y=\"80\"/>"))
        assertFalse("Default no longer has its own switch", default.contains("showNavigationCard"))
    }
}
