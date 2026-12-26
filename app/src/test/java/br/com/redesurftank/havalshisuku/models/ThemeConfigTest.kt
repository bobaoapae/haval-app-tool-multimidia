package br.com.redesurftank.havalshisuku.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThemeConfigTest {
    private val hide = ThemeConfig("hide", "Ocultar", "boolean", "false", "hideVar")
    private fun bars(condition: String) =
        ThemeConfig("bars", "Barras", "combo", "A", "barsVar", listOf("A", "B"), disabledWhen = condition)

    private fun check(config: ThemeConfig, value: String) = config.disabledBy(listOf(hide, config)) { value }

    @Test
    fun `follows the value of the other setting`() {
        assertEquals(hide, check(bars("hide=true"), "true"))
        assertEquals(hide, check(bars(" hide = true "), "true"))
        assertNull(check(bars("hide=true"), "false"))
    }

    @Test
    fun `themes without a usable condition stay enabled`() {
        assertNull(check(bars(""), "true"))
        assertNull(check(bars("hide"), "true"))
        assertNull(check(bars("missing=true"), "true"))
        assertNull(check(bars("bars=true"), "true"))
    }
}
