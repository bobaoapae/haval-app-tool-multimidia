package br.com.redesurftank.havalshisuku.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPlayNavigationAppStateTest {
    private val state = CarPlayNavigationAppState()

    @Test fun `the phone navigating turns it on, nobody turns it off`() {
        assertFalse(state.phoneNavigating)
        assertTrue(state.onAppState(1, 1))
        assertTrue(state.phoneNavigating)
        assertTrue(state.onAppState(1, 0))
        assertFalse(state.phoneNavigating)
    }

    @Test fun `repeats are not changes`() {
        assertFalse(state.onAppState(1, 0))
        state.onAppState(1, 1)
        assertFalse(state.onAppState(1, 1))
        assertTrue(state.phoneNavigating)
    }

    @Test fun `the car's own navigation is not the phone's`() {
        state.onAppState(1, 1)
        assertTrue(state.onAppState(1, 2))
        assertFalse(state.phoneNavigating)
    }

    @Test fun `calls and Siri neither start nor stop it`() {
        assertFalse(state.onAppState(0, 1))
        assertFalse(state.onAppState(2, 1))
        assertFalse(state.phoneNavigating)
        state.onAppState(1, 1)
        assertFalse(state.onAppState(0, 0))
        assertFalse(state.onAppState(2, 0))
        assertTrue(state.phoneNavigating)
    }

    @Test fun `losing the service clears it`() {
        assertFalse(state.reset())
        state.onAppState(1, 1)
        assertTrue(state.reset())
        assertFalse(state.phoneNavigating)
    }
}
