package br.com.redesurftank.havalshisuku.managers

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

    @Test
    fun theMainScreenOffClosesTheMap() =
        assertFalse(AaClusterDemandPolicy.wanted(all.copy(mainScreenOff = true)))
}
