package br.com.redesurftank.havalshisuku.managers

/**
 * Decides when a LIVE AA cluster map has frozen. The Service only times out the FIRST frame of
 * a stream; after that, if the phone simply stops sending CLUSTER frames the map stays LIVE on
 * its last frame forever (reported mid-drive with Waze; stopping and restarting navigation,
 * which re-requests the stream, brings it back). A parked car legitimately produces no new
 * frames, so a restart needs the car to be moving.
 */
object AaClusterStallPolicy {
    /** No new frame for this long counts as a stall. */
    const val STALL_MS = 5_000L
    /** Below this the map may simply not change; don't restart for it. */
    const val MIN_SPEED_KMH = 10f
    /** One restart per stall window; a stream that does not come back is left alone. */
    const val RESTART_BACKOFF_MS = 30_000L

    fun isStalled(frameAgeMs: Long): Boolean = frameAgeMs >= STALL_MS

    fun shouldRestart(frameAgeMs: Long, speedKmh: Float, msSinceLastRestart: Long): Boolean =
        isStalled(frameAgeMs) && speedKmh >= MIN_SPEED_KMH && msSinceLastRestart >= RESTART_BACKOFF_MS

    /**
     * A LIVE map can also DROP: the Service leaves LIVE mid-route while the map is still wanted
     * (field 2026-12-05 13:57/14:01/16:44, 12-06 22:25, 12-07 18:04: Maps still guiding, AA still
     * the navigation owner, the map never came back). Re-requesting the stream, as for a stall,
     * brings it back; it also came back each time navigation re-took ownership. First wait a
     * moment (the Service may resume by itself), then back off up to a minute per retry.
     */
    const val DROP_FIRST_RETRY_MS = 5_000L
    /** A request goes LIVE in ~2 s once AA guides (field 12-05..07); one not LIVE by now is retried. */
    const val START_TIMEOUT_MS = 10_000L
    const val DROP_MAX_RETRY_MS = 60_000L

    /** Delay before retry number [attempt] (0-based) of a dropped stream. */
    fun dropRetryDelayMs(attempt: Int): Long =
        if (attempt >= 4) DROP_MAX_RETRY_MS
        else minOf(DROP_FIRST_RETRY_MS shl attempt.coerceAtLeast(0), DROP_MAX_RETRY_MS)
}
