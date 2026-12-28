package br.com.redesurftank.havalshisuku.streams

/** Pure decisions behind [CameraSource] and the camera's state in [ImpulseStreams]. */
internal object CameraStreamPolicy {
    const val CHECK_MS = 1_000L
    /** The source runs at 30 fps and the root side gives a held buffer back after 1 s. */
    const val STALL_MS = 3_000L
    /** Opening takes 0.6-1.7 s on the car (2026-12-02). */
    const val FIRST_FRAME_MS = 8_000L
    const val RETRY_MS = 3_000L
    const val MAX_RETRY_MS = 30_000L

    /** An open stream with no frame for [quietMs]: what is on screen is an old picture. */
    fun stalled(quietMs: Long, anyFrame: Boolean): Boolean = quietMs >= if (anyFrame) STALL_MS else FIRST_FRAME_MS

    /** [failures]: streams in a row that never gave a frame. */
    fun retryDelayMs(failures: Int): Long = minOf(RETRY_MS shl failures.coerceIn(0, 5), MAX_RETRY_MS)

    /**
     * Unavailable is only ever a moment's answer (Shizuku not up yet at boot), so it is asked again; the other
     * states belong to [CameraSource].
     */
    fun refreshed(current: Int?, available: () -> Boolean): Int = when (current) {
        null, StreamProtocol.STATE_UNAVAILABLE ->
            if (available()) StreamProtocol.STATE_AVAILABLE else StreamProtocol.STATE_UNAVAILABLE
        else -> current
    }
}

/** At most [max] frame arrays, shared by the reader and the GL thread. Every [take] needs a [give]. */
internal class FramePool(private val max: Int) {
    private val free = ArrayList<ByteArray>()
    private var allocated = 0

    /** Null when all are in use. Arrays of another size are retired. */
    @Synchronized fun take(size: Int): ByteArray? {
        while (free.isNotEmpty()) {
            val buf = free.removeAt(free.size - 1)
            if (buf.size == size) return buf
            allocated--
        }
        if (allocated >= max) return null
        allocated++
        return ByteArray(size)
    }

    @Synchronized fun give(buf: ByteArray) { free.add(buf) }

    /** [take], filled by [read]; given back if [read] fails. */
    inline fun takeAndFill(size: Int, read: (ByteArray) -> Unit): ByteArray? {
        val buf = take(size) ?: return null
        try {
            read(buf)
        } catch (t: Throwable) {
            give(buf)
            throw t
        }
        return buf
    }
}
