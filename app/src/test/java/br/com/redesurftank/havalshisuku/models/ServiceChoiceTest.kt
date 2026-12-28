package br.com.redesurftank.havalshisuku.models

import br.com.redesurftank.havalshisuku.managers.ClusterServiceStartLatch
import br.com.redesurftank.havalshisuku.models.BottomBarState.SwipeUpAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceChoiceTest {

    @Test
    fun impulseHomeSavedAsSpecificAppReadsAsImpulseHome() {
        assertEquals(SwipeUpAction.IMPULSE_HOME, SwipeUpAction.effective("custom_app", SwipeUpAction.IMPULSE_HOME_PACKAGE))
        assertEquals(SwipeUpAction.CUSTOM_APP, SwipeUpAction.effective("custom_app", "com.example"))
        assertEquals(SwipeUpAction.DASHBOARD, SwipeUpAction.effective(null, null))
        assertEquals(SwipeUpAction.DASHBOARD, SwipeUpAction.effective("unknown", ""))
    }

    @Test
    fun packageFallsBackToTheDashboard() {
        assertEquals(SwipeUpAction.IMPULSE_HOME_PACKAGE, SwipeUpAction.packageFor(SwipeUpAction.IMPULSE_HOME, "", true))
        assertNull(SwipeUpAction.packageFor(SwipeUpAction.IMPULSE_HOME, "", false))
        assertNull(SwipeUpAction.packageFor(SwipeUpAction.DASHBOARD, "com.example", true))
        assertNull(SwipeUpAction.packageFor(SwipeUpAction.CUSTOM_APP, " ", true))
        assertEquals("com.example", SwipeUpAction.packageFor(SwipeUpAction.CUSTOM_APP, "com.example", false))
        assertEquals(SwipeUpAction.HAVAL_HOME_PACKAGE, SwipeUpAction.packageFor(SwipeUpAction.HAVAL_HOME, null, false))
    }

    @Test
    fun impulseHomeLeadsOnlyWhileInstalledOrChosen() {
        assertEquals(SwipeUpAction.IMPULSE_HOME, SwipeUpAction.options(true, SwipeUpAction.DASHBOARD).first())
        assertFalse(SwipeUpAction.IMPULSE_HOME in SwipeUpAction.options(false, SwipeUpAction.DASHBOARD))
        assertTrue(SwipeUpAction.IMPULSE_HOME in SwipeUpAction.options(false, SwipeUpAction.IMPULSE_HOME))
        assertEquals(SwipeUpAction.DASHBOARD, SwipeUpAction.options(false, SwipeUpAction.DASHBOARD).first())
    }

    @Test
    fun havalAppListIsOfferedOnlyWhileItIsTheStoredChoice() {
        assertFalse(SwipeUpAction.APP_LAUNCHER in SwipeUpAction.options(true, SwipeUpAction.DASHBOARD))
        assertTrue(SwipeUpAction.APP_LAUNCHER in SwipeUpAction.options(true, SwipeUpAction.APP_LAUNCHER))
        assertTrue(SwipeUpAction.CUSTOM_APP in SwipeUpAction.options(false, SwipeUpAction.DASHBOARD))
    }

    @Test
    fun barDefaultsToModernWhenNothingIsStored() {
        assertEquals(BottomBarState.BarVersion.NEW, BottomBarState.BarVersion.fromKey(null))
        assertEquals(BottomBarState.BarVersion.OLD, BottomBarState.BarVersion.fromKey("old"))
    }

    @Test
    fun clusterMapStartFiresOncePerTripAndSource() {
        ClusterServiceStartLatch.release(ClusterServiceStartLatch.ANDROID_AUTO)
        ClusterServiceStartLatch.release(ClusterServiceStartLatch.CARPLAY)
        assertTrue(ClusterServiceStartLatch.claim(ClusterServiceStartLatch.ANDROID_AUTO))
        assertFalse(ClusterServiceStartLatch.claim(ClusterServiceStartLatch.ANDROID_AUTO))
        assertTrue(ClusterServiceStartLatch.claim(ClusterServiceStartLatch.CARPLAY))
        ClusterServiceStartLatch.release(ClusterServiceStartLatch.ANDROID_AUTO)
        assertTrue(ClusterServiceStartLatch.claim(ClusterServiceStartLatch.ANDROID_AUTO))
        ClusterServiceStartLatch.release(ClusterServiceStartLatch.ANDROID_AUTO)
        ClusterServiceStartLatch.release(ClusterServiceStartLatch.CARPLAY)
    }

    @Test
    fun clusterMapShownBeforeTheBarIsUpStartsWhenItIs() {
        val source = ClusterServiceStartLatch.CARPLAY
        ClusterServiceStartLatch.release(source)
        assertFalse(ClusterServiceStartLatch.request(source, "shown", ready = false))
        assertEquals(mapOf(source to "shown"), ClusterServiceStartLatch.takeWaiting())
        assertTrue(ClusterServiceStartLatch.takeWaiting().isEmpty())
        assertTrue(ClusterServiceStartLatch.request(source, "shown", ready = true))
        // Already started this trip: a re-show neither starts nor waits, with or without the bar.
        assertFalse(ClusterServiceStartLatch.request(source, "shown", ready = true))
        assertFalse(ClusterServiceStartLatch.request(source, "shown", ready = false))
        assertTrue(ClusterServiceStartLatch.takeWaiting().isEmpty())
        ClusterServiceStartLatch.release(source)
    }

    @Test
    fun clusterMapWaitingForTheBarIsDroppedWhenTheTripEnds() {
        val source = ClusterServiceStartLatch.ANDROID_AUTO
        ClusterServiceStartLatch.release(source)
        assertFalse(ClusterServiceStartLatch.request(source, "shown", ready = false))
        ClusterServiceStartLatch.release(source)
        assertTrue(ClusterServiceStartLatch.takeWaiting().isEmpty())
    }
}
