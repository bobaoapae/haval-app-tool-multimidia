package br.com.redesurftank.havalshisuku.streams

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPlayHubMapPolicyTest {
    private val noRoute = CarPlayHubMapPolicy.Inputs(
        streamConfigured = true, sessionActive = true, guiding = false, mapWithoutRoute = true,
        androidAutoLinked = false, mayShowMap = true, gpuReady = true, widgetAsks = true, mainScreenOff = false
    )

    @Test fun `screen off stops decoding but keeps the map on offer`() {
        for (on in listOf(noRoute, noRoute.copy(guiding = true))) {
            assertTrue(CarPlayHubMapPolicy.wanted(on))
            val off = on.copy(mainScreenOff = true)
            assertFalse(CarPlayHubMapPolicy.wanted(off))
            assertTrue(CarPlayHubMapPolicy.available(off))
        }
    }

    @Test fun `without a route a linked Android Auto keeps the map until it leaves`() {
        assertFalse(CarPlayHubMapPolicy.available(noRoute.copy(androidAutoLinked = true)))
        assertTrue(CarPlayHubMapPolicy.wanted(noRoute))
        assertTrue(CarPlayHubMapPolicy.wanted(noRoute.copy(androidAutoLinked = true, guiding = true)))
    }

    @Test fun `every other gate still closes it`() {
        for (closed in listOf(
            noRoute.copy(streamConfigured = false), noRoute.copy(sessionActive = false),
            noRoute.copy(mapWithoutRoute = false), noRoute.copy(mayShowMap = false), noRoute.copy(gpuReady = false)
        )) assertFalse("$closed", CarPlayHubMapPolicy.available(closed))
        assertFalse(CarPlayHubMapPolicy.wanted(noRoute.copy(widgetAsks = false)))
    }
}
