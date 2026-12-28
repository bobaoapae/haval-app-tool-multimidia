package br.com.redesurftank.havalshisuku.services

import android.graphics.Bitmap

/**
 * What Android Auto is playing, for display on the cluster only. It is read from the LinkCallback
 * [AndroidAutoNavigationMonitor] already registers. Playback control stays with the patched
 * Android Auto app, so nothing here writes BottomBarState or sends a command.
 */
internal class AndroidAutoMediaInfo {
    data class Track(
            val title: String,
            val artist: String,
            val album: String,
            val artwork: Bitmap?,
            val durationMs: Long,
            val elapsedMs: Long,
            val updatedAtMs: Long,
            val playing: Boolean
    )

    /** Null until Android Auto sends a title. */
    @Volatile var track: Track? = null
        private set
    private var playing = false
    private var elapsedMs = 0L
    private var updatedAtMs = 0L

    @Synchronized
    fun onMetadata(
            title: String?, artist: String?, album: String?, durationSeconds: Int, artwork: Bitmap?, nowMs: Long
    ) {
        if (title.isNullOrBlank()) {
            track = null
            return
        }
        val old = track
        if (old != null && (old.title != title || old.artist != artist.orEmpty())) {
            elapsedMs = 0L
            updatedAtMs = nowMs
        }
        track = Track(
                title, artist.orEmpty(), album.orEmpty(), artwork,
                durationSeconds.coerceAtLeast(0) * 1000L, elapsedMs, updatedAtMs, playing
        )
    }

    @Synchronized
    fun onStatus(status: Int, nowMs: Long) {
        val next = status == STATUS_PLAYING
        if (next == playing) return
        // Freeze the clock where it was, or restart it from there.
        elapsedMs = elapsed(elapsedMs, updatedAtMs, track?.durationMs ?: 0L, playing, nowMs)
        updatedAtMs = nowMs
        playing = next
        refresh()
    }

    @Synchronized
    fun onProgress(seconds: Int, nowMs: Long) {
        elapsedMs = seconds.coerceAtLeast(0) * 1000L
        updatedAtMs = nowMs
        refresh()
    }

    @Synchronized
    fun clear() {
        track = null
        playing = false
        elapsedMs = 0L
        updatedAtMs = 0L
    }

    private fun refresh() {
        track = track?.copy(elapsedMs = elapsedMs, updatedAtMs = updatedAtMs, playing = playing)
    }

    companion object {
        private const val STATUS_PLAYING = 1
        private const val PACKAGE_PREFIX = "com.ts.androidauto"

        val shared = AndroidAutoMediaInfo()

        /**
         * True when the cluster should show this track instead of BottomBarState: Android Auto owns
         * the media there but has no title, or it is the one playing.
         */
        fun shouldUse(track: Track?, barPackage: String?, barTitle: String?, barPlaying: Boolean): Boolean =
                track != null && (
                        (track.playing && !barPlaying) ||
                                (barTitle.isNullOrBlank() &&
                                        (barPackage == null || barPackage.startsWith(PACKAGE_PREFIX))))

        fun elapsed(elapsedMs: Long, updatedAtMs: Long, durationMs: Long, playing: Boolean, nowMs: Long): Long {
            val base = elapsedMs.coerceAtLeast(0L)
            val value = if (playing && updatedAtMs in 1..nowMs) base + nowMs - updatedAtMs else base
            return if (durationMs > 0L) value.coerceAtMost(durationMs) else value
        }
    }
}
