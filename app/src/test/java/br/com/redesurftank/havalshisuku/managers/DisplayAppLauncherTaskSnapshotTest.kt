package br.com.redesurftank.havalshisuku.managers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayAppLauncherTaskSnapshotTest {

    private fun serve(onMain: Boolean, cached: String?, cachedFresh: Boolean, lastKnown: String?) =
        DisplayAppLauncher.snapshotForNonBlockingRead(onMain, cached, cachedFresh, lastKnown)

    @Test
    fun freshCacheIsServedOnAnyThread() {
        assertEquals("A", serve(onMain = true, cached = "A", cachedFresh = true, lastKnown = "old"))
        assertEquals("A", serve(onMain = false, cached = "A", cachedFresh = true, lastKnown = "old"))
    }

    @Test
    fun mainThreadServesTheLastSnapshotInsteadOfRunningTheShell() {
        // Stale cache, or cache dropped by a mutation: the last known list is served.
        assertEquals("old", serve(onMain = true, cached = "A", cachedFresh = false, lastKnown = "old"))
        assertEquals("old", serve(onMain = true, cached = null, cachedFresh = false, lastKnown = "old"))
    }

    @Test
    fun mainThreadBlocksOnlyWhenNothingWasEverRead() {
        assertNull(serve(onMain = true, cached = null, cachedFresh = false, lastKnown = null))
        // A failed (blank) read is not a snapshot.
        assertNull(serve(onMain = true, cached = "", cachedFresh = false, lastKnown = null))
    }

    @Test
    fun backgroundReadersStillReadTheShellWhenStale() {
        assertNull(serve(onMain = false, cached = "A", cachedFresh = false, lastKnown = "old"))
        assertNull(serve(onMain = false, cached = null, cachedFresh = false, lastKnown = "old"))
    }
}
