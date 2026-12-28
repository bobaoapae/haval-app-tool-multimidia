package br.com.redesurftank.havalshisuku.managers

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherFeedTest {
    @Test
    fun `reads an Open-Meteo answer`() {
        val json = """{"latitude":-23.5,"current":{"time":"2026-12-22T12:30","weather_code":51,"is_day":1}}"""
        assertEquals("rain", WeatherFeed.parse(json))
    }

    @Test
    fun `maps weather codes to theme words`() {
        assertEquals("clear", WeatherFeed.sky(1, true))
        assertEquals("clear_night", WeatherFeed.sky(0, false))
        assertEquals("cloud", WeatherFeed.sky(3, false))
        assertEquals("fog", WeatherFeed.sky(45, true))
        assertEquals("rain", WeatherFeed.sky(82, true))
        assertEquals("storm", WeatherFeed.sky(95, true))
        assertEquals("", WeatherFeed.sky(73, true))
        assertEquals("", WeatherFeed.sky(-1, true))
    }

    @Test
    fun `position is rounded to a tenth of a degree`() {
        assertEquals(-23.6, WeatherFeed.coarse(-23.5614), 0.0)
        assertEquals(-46.7, WeatherFeed.coarse(-46.6559), 0.0)
    }
}
