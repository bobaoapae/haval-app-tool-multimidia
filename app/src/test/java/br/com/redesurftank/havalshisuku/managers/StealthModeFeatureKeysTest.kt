package br.com.redesurftank.havalshisuku.managers

import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StealthModeFeatureKeysTest {
    @Test fun `dealer mode turns the key warning off`() {
        // The stored name must not change: it holds the choice users already made.
        assertEquals("key_warning_enabled", SharedPreferencesKeys.KEY_WARNING_ENABLED.key)
        assertTrue(SharedPreferencesKeys.KEY_WARNING_ENABLED.key in StealthModeManager.featureKeysToDisable())
    }
}
