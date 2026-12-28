package br.com.redesurftank.havalshisuku.navigation

import br.com.redesurftank.havalshisuku.navigation.CarPlayGuidanceRequest.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPlayGuidanceRequestTest {
    private val request = CarPlayGuidanceRequest()

    @Test fun `asks when an app navigates and leaves when it stops`() {
        request.onConnected(appStates = true)
        assertEquals(Action.UNREGISTER, request.onProbeEnded())
        assertFalse(request.registered)
        assertEquals(Action.REGISTER, request.onPhoneNavigating(true))
        assertEquals(Action.NONE, request.onPhoneNavigating(true))
        assertEquals(Action.UNREGISTER, request.onPhoneNavigating(false))
        assertEquals(Action.NONE, request.onPhoneNavigating(false))
    }

    @Test fun `a trip that was already running is kept`() {
        assertEquals(Action.REGISTER, request.onConnected(appStates = true))
        request.onRouteSeen()
        assertEquals(Action.NONE, request.onProbeEnded())
        assertTrue(request.registered)
        assertEquals(Action.UNREGISTER, request.onPhoneNavigating(false))
    }

    @Test fun `navigation starting inside the probe asks again`() {
        request.onConnected(appStates = true)
        assertEquals(Action.REGISTER, request.onPhoneNavigating(true))
        assertEquals(Action.NONE, request.onProbeEnded())
        assertTrue(request.registered)
    }

    @Test fun `without app states it stays registered as before`() {
        assertEquals(Action.REGISTER, request.onConnected(appStates = false))
        assertEquals(Action.NONE, request.onProbeEnded())
        assertEquals(Action.NONE, request.onPhoneNavigating(false))
        assertTrue(request.registered)
    }
}
