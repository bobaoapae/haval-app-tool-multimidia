package br.com.redesurftank.havalshisuku.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** `app.carplay.session` from the OEM link status: up at once, down only after a sustained drop. */
class CarPlaySessionTrackerTest {
    @Test fun `link activated starts the session at once`() {
        val tracker = CarPlaySessionTracker(stopDebounceMs = 5_000)
        assertTrue(tracker.onLinkStatus(true, 1_000))
        assertTrue(tracker.active)
        assertFalse("no change on repeat", tracker.onLinkStatus(true, 1_500))
    }

    @Test fun `a short drop keeps the session, a sustained one stops it`() {
        val tracker = CarPlaySessionTracker(stopDebounceMs = 5_000)
        tracker.onLinkStatus(true, 0)
        assertFalse(tracker.onLinkStatus(false, 1_000))
        assertFalse(tracker.onLinkStatus(null, 5_999))
        assertTrue(tracker.active)
        assertTrue(tracker.onLinkStatus(false, 6_000))
        assertFalse(tracker.active)
    }

    @Test fun `relinking inside the window cancels the pending stop`() {
        val tracker = CarPlaySessionTracker(stopDebounceMs = 5_000)
        tracker.onLinkStatus(true, 0)
        tracker.onLinkStatus(false, 1_000)
        tracker.onLinkStatus(true, 3_000)
        assertFalse(tracker.onLinkStatus(false, 7_000))
        assertTrue("the drop clock restarted at 7 s", tracker.active)
        assertTrue(tracker.onLinkStatus(false, 12_000))
    }

    @Test fun `unknown or down before any link never starts a session`() {
        val tracker = CarPlaySessionTracker()
        assertFalse(tracker.onLinkStatus(null, 0))
        assertFalse(tracker.onLinkStatus(false, 10_000))
        assertFalse(tracker.active)
    }
}
