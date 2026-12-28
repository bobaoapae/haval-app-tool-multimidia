package br.com.redesurftank.havalshisuku.managers

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAdapterBinderPolicyTest {

    @Test
    fun allAliveNeedsNoLookup() {
        assertFalse(VoiceAdapterBinderPolicy.needsRefresh(true, true, true))
    }

    @Test
    fun anyMissingOrDeadBinderNeedsALookup() {
        // The 2026-12-19 07:55 case: no IVehicle for the whole boot.
        assertTrue(VoiceAdapterBinderPolicy.needsRefresh(false, true, true))
        assertTrue(VoiceAdapterBinderPolicy.needsRefresh(true, false, true))
        assertTrue(VoiceAdapterBinderPolicy.needsRefresh(true, true, false))
    }

    @Test
    fun firstLookupIsAlwaysAllowed() {
        assertTrue(VoiceAdapterBinderPolicy.mayAttempt(500L, 0L, 2_000L))
    }

    @Test
    fun lookupsAreThrottled() {
        assertFalse(VoiceAdapterBinderPolicy.mayAttempt(11_999L, 10_000L, 2_000L))
        assertTrue(VoiceAdapterBinderPolicy.mayAttempt(12_000L, 10_000L, 2_000L))
    }

    @Test
    fun clockGoingBackwardsDoesNotBlockForever() {
        assertTrue(VoiceAdapterBinderPolicy.mayAttempt(1_000L, 50_000L, 2_000L))
    }
}
