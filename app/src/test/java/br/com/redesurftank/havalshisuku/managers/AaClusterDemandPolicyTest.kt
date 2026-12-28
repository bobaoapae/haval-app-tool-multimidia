package br.com.redesurftank.havalshisuku.managers

import br.com.redesurftank.havalshisuku.managers.AaClusterDemandPolicy.D3Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AaClusterDemandPolicyTest {
    private val all = AaClusterDemandPolicy.Inputs(
        settingOn = true,
        requested = true,
        sessionActive = true,
        navigating = true,
        secondaryAppActive = false
    )

    @Test
    fun showsWhileGuidingWithTheSettingOn() = assertTrue(AaClusterDemandPolicy.wanted(all))

    @Test
    fun theSettingOffKeepsTheMapAway() =
        assertFalse(AaClusterDemandPolicy.wanted(all.copy(settingOn = false)))

    @Test
    fun everyOtherConditionIsStillRequired() {
        assertFalse(AaClusterDemandPolicy.wanted(all.copy(requested = false)))
        assertFalse(AaClusterDemandPolicy.wanted(all.copy(sessionActive = false)))
        assertFalse(AaClusterDemandPolicy.wanted(all.copy(navigating = false)))
        assertFalse(AaClusterDemandPolicy.wanted(all.copy(secondaryAppActive = true)))
    }

    private fun onD3Shown(attached: Boolean = false, delivered: Boolean = true, streamLive: Boolean = false,
                          recoveryArmed: Boolean = false) =
        AaClusterDemandPolicy.onD3Shown(attached, delivered, streamLive, recoveryArmed)

    @Test
    fun aRouteStartingWhileTheWidgetStreamsTakesOverTheRunningStream() {
        // PR #178 review: no second LIVE comes, so D3 stayed without the map and nothing retried.
        assertEquals(D3Action.ADOPT_RUNNING_STREAM, onD3Shown(streamLive = true))
        assertEquals(D3Action.ADOPT_RUNNING_STREAM, onD3Shown(streamLive = true, recoveryArmed = true))
    }

    @Test
    fun aRouteStartingBeforeTheWidgetStreamIsLiveIsWatched() {
        assertEquals(D3Action.WATCH_START, onD3Shown())
        assertEquals(D3Action.NONE, onD3Shown(recoveryArmed = true))
    }

    @Test
    fun nothingToDoWhenAttachedOrWithoutAnOutput() {
        assertEquals(D3Action.NONE, onD3Shown(attached = true, streamLive = true))
        assertEquals(D3Action.NONE, onD3Shown(delivered = false))
    }

    @Test
    fun theMainScreenOffClosesTheMap() =
        assertFalse(AaClusterDemandPolicy.wanted(all.copy(mainScreenOff = true)))
}
