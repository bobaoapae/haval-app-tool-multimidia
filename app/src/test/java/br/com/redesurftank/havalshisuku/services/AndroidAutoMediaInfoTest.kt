package br.com.redesurftank.havalshisuku.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAutoMediaInfoTest {
    private val info = AndroidAutoMediaInfo()

    private fun song(title: String?, now: Long = 0) = info.onMetadata(title, "Artist", null, 200, null, now)
    private fun position(now: Long) = info.track!!.let {
        AndroidAutoMediaInfo.elapsed(it.elapsedMs, it.updatedAtMs, it.durationMs, it.playing, now)
    }

    @Test fun positionRunsWhilePlayingAndStopsOnPause() {
        info.onStatus(1, 1_000)
        song("One", 1_000)
        info.onProgress(30, 2_000)
        assertEquals(35_000L, position(7_000))
        info.onStatus(2, 7_000)
        assertFalse(info.track!!.playing)
        assertEquals(35_000L, position(20_000))
        info.onStatus(1, 20_000)
        assertEquals(36_000L, position(21_000))
    }

    @Test fun positionNeverPassesTheDuration() {
        info.onStatus(1, 1_000)
        song("One", 1_000)
        info.onProgress(199, 1_000)
        assertEquals(200_000L, position(60_000))
    }

    @Test fun newSongStartsAtZeroAndLateCoverKeepsThePosition() {
        info.onStatus(1, 1_000)
        song("One", 1_000)
        info.onProgress(30, 1_000)
        song("One", 3_000)
        assertEquals(32_000L, position(3_000))
        song("Two", 5_000)
        assertEquals(1_000L, position(6_000))
    }

    @Test fun blankTitleOrDisconnectClearsTheTrack() {
        song("One")
        song(" ")
        assertNull(info.track)
        song("One")
        info.clear()
        assertNull(info.track)
    }

    @Test fun clusterUsesAndroidAutoOnlyWhenTheBottomBarHasNothingBetter() {
        song("One")
        val paused = info.track
        info.onStatus(1, 1_000)
        val playing = info.track
        fun use(track: AndroidAutoMediaInfo.Track?, pkg: String?, title: String?, barPlaying: Boolean) =
                AndroidAutoMediaInfo.shouldUse(track, pkg, title, barPlaying)
        assertTrue(use(playing, "com.ts.androidauto", null, false))
        assertTrue(use(paused, "com.ts.androidauto", null, false))
        assertTrue(use(paused, null, null, false))
        assertTrue(use(playing, "youtube", "Video", false))
        assertFalse(use(paused, "youtube", "Video", false))
        assertFalse(use(playing, "youtube", "Video", true))
        assertFalse(use(playing, "com.ts.androidauto", "Song", true))
        assertFalse(use(null, "com.ts.androidauto", null, false))
    }
}
