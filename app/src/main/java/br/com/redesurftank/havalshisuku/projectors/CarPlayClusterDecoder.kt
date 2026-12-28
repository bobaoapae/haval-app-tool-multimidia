package br.com.redesurftank.havalshisuku.projectors

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import br.com.redesurftank.havalshisuku.navigation.CarPlayClusterStreamProtocol
import java.nio.ByteBuffer

/**
 * Decodes the phone's cluster stream into one Surface. [feed] runs on the socket reader thread; a drain
 * thread renders and, when stopped, releases the codec. One instance per decoder life.
 */
class CarPlayClusterDecoder(
    private val surface: Surface,
    private val config: CarPlayClusterStreamProtocol.Config,
    private val requestKeyFrame: () -> Unit,
    private val onFirstFrame: () -> Unit,
    private val onFailed: (Throwable) -> Unit,
    /** The codec no longer uses the surface. */
    private val onReleased: () -> Unit
) {
    private val lock = Any()
    private var codec: MediaCodec? = null
    @Volatile private var stopping = false
    @Volatile private var waitKey = true
    @Volatile private var rendered = 0L
    private var lastKeyRequestMs = 0L

    fun start() {
        Thread({ run() }, "CarPlayClusterDecoder").apply { isDaemon = true }.start()
    }

    fun stop() {
        stopping = true
    }

    private fun run() {
        try {
            val format = MediaFormat.createVideoFormat("video/avc", config.width, config.height).apply {
                // The level raised (CarPlayClusterStreamProtocol.Config.keepsDecoderOf): a level change keeps it running.
                setByteBuffer("csd-0", ByteBuffer.wrap(config.decoderSps()))
                setByteBuffer("csd-1", ByteBuffer.wrap(config.pps))
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1024 * 1024)
                setInteger(MediaFormat.KEY_PRIORITY, 0)
            }
            val created = MediaCodec.createDecoderByType("video/avc")
            synchronized(lock) { codec = created }
            created.configure(format, surface, null, 0)
            created.start()
            drain(created)
        } catch (failure: Throwable) {
            if (!stopping) {
                Log.e(TAG, "decoder failed", failure)
                onFailed(failure)
            }
        } finally {
            synchronized(lock) {
                codec?.let { c ->
                    runCatching { c.stop() }
                    runCatching { c.release() }
                }
                codec = null
            }
            onReleased()
        }
    }

    private fun drain(c: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        requestKey()
        while (!stopping) {
            val index = c.dequeueOutputBuffer(info, 20_000)
            if (index >= 0) {
                c.releaseOutputBuffer(index, true)
                if (rendered++ == 0L) onFirstFrame()
            }
            if (waitKey && SystemClock.elapsedRealtime() - lastKeyRequestMs > KEY_RETRY_MS) requestKey()
        }
    }

    /** The caller dropped a frame: nothing until the next key frame can be decoded. */
    fun skipToKey() {
        waitKey = true
    }

    private fun requestKey() {
        lastKeyRequestMs = SystemClock.elapsedRealtime()
        requestKeyFrame()
    }

    /** [buffer] is rewritten in place. Drops until a key frame, and again after any dropped frame. */
    fun feed(buffer: ByteArray, from: Int, size: Int, timestampNs: Long) {
        if (stopping) return
        var key = false
        if (!CarPlayClusterStreamProtocol.toAnnexB(buffer, from, size, config.nalLength) { if (it == 5) key = true }) {
            waitKey = true
            return
        }
        if (waitKey && !key) return
        synchronized(lock) {
            val c = codec ?: return
            if (stopping) return
            try {
                val index = c.dequeueInputBuffer(INPUT_WAIT_US)
                if (index < 0) {
                    waitKey = true // the next frames depend on this one
                    return
                }
                val input = c.getInputBuffer(index) ?: return
                if (size > input.capacity()) {
                    c.queueInputBuffer(index, 0, 0, timestampNs / 1000, 0)
                    waitKey = true
                    return
                }
                input.clear()
                input.put(buffer, from, size)
                c.queueInputBuffer(index, 0, size, timestampNs / 1000, 0)
                waitKey = false
            } catch (failure: IllegalStateException) {
                waitKey = true // not started yet, or already stopping
            }
        }
    }

    private companion object {
        const val TAG = "CarPlayClusterVideo"
        const val KEY_RETRY_MS = 1_500L
        const val INPUT_WAIT_US = 30_000L
    }
}
