package br.com.redesurftank.havalshisuku.projectors

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The cluster's preference listener only runs for the keys in its list. A key handled inside that
 * block but missing from the list compiles and never reaches the theme until the page reloads.
 */
class ClusterPreferenceListenerTest {
    private val listener =
            listOf("src/main/java", "app/src/main/java")
                    .map { File("$it/br/com/redesurftank/havalshisuku/projectors/InstrumentProjector2.kt") }
                    .first { it.isFile }
                    .readText()
                    .substringAfter("private val prefsListener =")
                    .substringBefore("updateVirtualClusterVisibility(reason = \"PREFS_CHANGED\")")
                    .replace(Regex("//[^\\n]*"), "")
                    .replace(Regex("\\s+"), "")

    private val listed =
            Regex("SharedPreferencesKeys\\.([A-Z0-9_]+)\\.key")
                    .findAll(listener.substringAfter("if(keyinlistOf(").substringBefore(")){ensureUi{"))
                    .map { it.groupValues[1] }
                    .toSet()

    @Test
    fun everyKeyHandledInTheBlockIsListed() {
        val handled =
                Regex("key==SharedPreferencesKeys\\.([A-Z0-9_]+)\\.key")
                        .findAll(listener.substringAfter(")){ensureUi{"))
                        .map { it.groupValues[1] }
                        .toSet()
        assertTrue("listener block not found", handled.size > 5 && listed.size > 5)
        assertEquals(emptySet<String>(), handled - listed)
    }

    @Test
    fun tankSizeChangesReachTheCluster() {
        assertTrue(listed.containsAll(listOf("FUEL_TANK_CAPACITY_OVERRIDE", "FUEL_TANK_VARIANT")))
    }
}
