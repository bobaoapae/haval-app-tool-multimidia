package br.com.redesurftank.havalshisuku.managers

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ClusterBackgroundSyncTest {

    @Before
    fun setUp() {
        ClusterBackgroundSync.resetForTests()
    }

    @After
    fun tearDown() {
        ClusterBackgroundSync.resetForTests()
    }

    @Test
    fun holdSkipsWhenD1NotAttached() {
        assertFalse(
            ClusterBackgroundSync.shouldHoldNativeMasks(
                d1Attached = false,
                appOnDisplay1 = false,
                stillWallpaperExpected = true,
                d1Ready = false
            )
        )
    }

    @Test
    fun holdSkipsWhenAppCoversD1() {
        assertFalse(
            ClusterBackgroundSync.shouldHoldNativeMasks(
                d1Attached = true,
                appOnDisplay1 = true,
                stillWallpaperExpected = true,
                d1Ready = false
            )
        )
    }

    @Test
    fun holdSkipsWhenNoStillWallpaperExpected() {
        assertFalse(
            ClusterBackgroundSync.shouldHoldNativeMasks(
                d1Attached = true,
                appOnDisplay1 = false,
                stillWallpaperExpected = false,
                d1Ready = false
            )
        )
    }

    @Test
    fun holdActiveUntilD1Ready() {
        assertTrue(
            ClusterBackgroundSync.shouldHoldNativeMasks(
                d1Attached = true,
                appOnDisplay1 = false,
                stillWallpaperExpected = true,
                d1Ready = false
            )
        )
        assertFalse(
            ClusterBackgroundSync.shouldHoldNativeMasks(
                d1Attached = true,
                appOnDisplay1 = false,
                stillWallpaperExpected = true,
                d1Ready = true
            )
        )
    }

    @Test
    fun readyIdentityMustMatch() {
        ClusterBackgroundSync.markD1Attached()
        ClusterBackgroundSync.markD1Ready("a|THEME|car-bg.png|minimalist")
        assertTrue(ClusterBackgroundSync.isD1Ready("a|THEME|car-bg.png|minimalist"))
        assertFalse(ClusterBackgroundSync.isD1Ready("a|THEME|other.png|minimalist"))
    }

    @Test
    fun markNotReadyClearsAndNotifies() {
        val notifications = AtomicInteger(0)
        val listener = ClusterBackgroundSync.Listener { notifications.incrementAndGet() }
        ClusterBackgroundSync.addListener(listener)
        try {
            ClusterBackgroundSync.markD1Attached()
            ClusterBackgroundSync.markD1Ready("id-1")
            val afterReady = notifications.get()
            assertTrue(afterReady >= 1)
            ClusterBackgroundSync.markD1NotReady()
            assertFalse(ClusterBackgroundSync.isD1Ready("id-1"))
            assertTrue(notifications.get() > afterReady)
        } finally {
            ClusterBackgroundSync.removeListener(listener)
        }
    }

    @Test
    fun detachClearsReadyState() {
        ClusterBackgroundSync.markD1Attached()
        ClusterBackgroundSync.markD1Ready("id-1")
        ClusterBackgroundSync.markD1Detached()
        assertFalse(ClusterBackgroundSync.isD1Attached())
        assertFalse(ClusterBackgroundSync.isD1Ready("id-1"))
    }

    @Test
    fun mirrorNameIsStablePerUrlAndSafe() {
        val a = ClusterBackgroundSync.mirrorFileName("https://w.wallhaven.cc/full/48/wallhaven-483k3k.jpg")
        assertEquals(a, ClusterBackgroundSync.mirrorFileName("https://w.wallhaven.cc/full/48/wallhaven-483k3k.jpg"))
        assertNotEquals(a, ClusterBackgroundSync.mirrorFileName("https://w.wallhaven.cc/full/48/wallhaven-other.jpg"))
        assertTrue(a.matches(Regex("[0-9a-f]{40}[.]img")))
    }

    @Test
    fun pruneKeepsCurrentAndNewestTwoOthers() {
        val files = listOf("old.img" to 1L, "cur.img" to 2L, "mid.img" to 3L, "new.img" to 4L, "older.img" to 0L)
        assertEquals(
            listOf("old.img", "older.img"),
            ClusterBackgroundSync.mirrorsToPrune(files, current = "cur.img", keep = 3)
        )
    }

    @Test
    fun pruneNeverDeletesCurrentEvenWhenOldest() {
        val files = listOf("cur.img" to 0L, "a.img" to 5L)
        assertEquals(emptyList<String>(), ClusterBackgroundSync.mirrorsToPrune(files, current = "cur.img", keep = 3))
        assertEquals(listOf("a.img"), ClusterBackgroundSync.mirrorsToPrune(files, current = "cur.img", keep = 1))
    }
}
