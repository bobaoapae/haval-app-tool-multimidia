package br.com.redesurftank.havalshisuku.projectors

import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.hud.HudOverlayController
import br.com.redesurftank.havalshisuku.managers.NavigationOwnership
import br.com.redesurftank.havalshisuku.managers.NavigationSource
import br.com.redesurftank.havalshisuku.navigation.CarPlayClusterStreamProtocol
import br.com.redesurftank.havalshisuku.navigation.CarPlayNavigationMonitor
import br.com.redesurftank.havalshisuku.navigation.CarPlayTurnCardPolicy
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The turn card of apps that send no route guidance (Waze). The iPhone draws it on a second, small cluster
 * display (card=1 in CarPlayClusterHelperManager); the helper forwards that stream here, apart from the map's
 * ([CarPlayClusterVideoHost]) so neither can disturb the other. Each new picture goes to the host card
 * ([TbtHostCard]) and to the HUD, which show it only while they have no guidance data and no radar alert.
 *
 * The phone sends frames only when the card changes, so the decoder is idle nearly all the time.
 */
object CarPlayTurnCard {
    private const val TAG = "CarPlayTurnCard"
    const val SOCKET_NAME = "impulse_cp_card"
    private const val RETRY_MS = 3_000L
    private const val FRAME_MS = 200L
    private const val KEY_RETRY_MS = 1_500L
    private const val IDLE_WAIT_MS = 500L
    private const val OUTPUT_WAIT_US = 20_000L
    /** Frames since a key frame: past the first, ask the phone for a new one; past the second, give them up. */
    private const val MANY_FRAMES = 300
    private const val TOO_MANY_FRAMES = 3_000

    private val main = Handler(Looper.getMainLooper())
    private val started = AtomicBoolean(false)
    private val writer = Executors.newSingleThreadExecutor { task ->
        Thread(task, "CarPlayTurnCardCommands").apply { isDaemon = true }
    }

    @Volatile private var client: LocalSocket? = null
    @Volatile private var config: CarPlayClusterStreamProtocol.Config? = null
    @Volatile private var decoder: Decoder? = null

    /**
     * Annex B frames from the last key frame on, guarded by itself. The decoder reads them at its own pace: a
     * dropped frame would blank the card until the phone sends a key frame, and a card that does not change
     * sends nothing. Small: 12 frames were 2 KB (car 12-14).
     */
    private val frames = ArrayList<ByteArray>()
    private var generation = 0

    // Main thread.
    private var navigatingSinceMs = 0L
    private var retryAtMs = 0L
    private val again = Runnable { reconcile() }

    /** `{"src":"data:image/png;base64,…","w":…,"h":…}`, or "null" with nothing to show. Main thread. */
    var json: String = "null"
        private set

    /** Set by the live projector (one at a time). Main thread. */
    var listener: (() -> Unit)? = null

    /** From CarPlayClusterController.start(). */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        CarPlayNavigationMonitor.addStateListener { main.post(again) }
        NavigationOwnership.addOwnerListener { main.post(again) }
        Thread({ serve() }, "CarPlayTurnCardLink").apply { isDaemon = true }.start()
    }

    // ---- Helper link -------------------------------------------------------------------------

    private fun serve() {
        while (true) {
            try {
                val server = LocalServerSocket(SOCKET_NAME)
                while (true) {
                    val socket = server.accept()
                    if (socket.peerCredentials?.uid != Process.SYSTEM_UID) {
                        runCatching { socket.close() }
                        continue
                    }
                    read(socket)
                }
            } catch (failure: Exception) {
                Log.e(TAG, "link server failed", failure)
                try { Thread.sleep(5_000) } catch (_: InterruptedException) { return }
            }
        }
    }

    private fun read(socket: LocalSocket) {
        client = socket
        try {
            val input = DataInputStream(socket.inputStream.buffered(64 * 1024))
            val head = ByteArray(CarPlayClusterStreamProtocol.HEADER_SIZE)
            var payload = ByteArray(64 * 1024)
            while (true) {
                input.readFully(head)
                val header = CarPlayClusterStreamProtocol.header(head) ?: break
                if (payload.size < header.length) payload = ByteArray(header.length)
                input.readFully(payload, 0, header.length)
                when (header.type) {
                    CarPlayClusterStreamProtocol.TYPE_CONFIG ->
                        onConfig(CarPlayClusterStreamProtocol.config(payload, header.length))
                    CarPlayClusterStreamProtocol.TYPE_FRAME ->
                        if (header.length > 8) onFrame(payload, config?.nalLength ?: 0, header.length)
                    CarPlayClusterStreamProtocol.TYPE_STOP -> onConfig(null)
                }
            }
        } catch (_: Exception) {
            // The host died or closed the stream.
        }
        client = null
        runCatching { socket.close() }
        onConfig(null)
    }

    /** [payload] is 8 bytes of timestamp and the frame, rewritten in place. */
    private fun onFrame(payload: ByteArray, nalLength: Int, length: Int) {
        var key = false
        val valid = CarPlayClusterStreamProtocol.toAnnexB(payload, 8, length - 8, nalLength) { if (it == 5) key = true }
        synchronized(frames) {
            if (key || !valid || frames.size >= TOO_MANY_FRAMES) {
                frames.clear()
                generation++
            }
            if (valid && (key || frames.isNotEmpty())) frames.add(payload.copyOfRange(8, length))
            @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
            (frames as Object).notifyAll()
        }
    }

    private fun onConfig(next: CarPlayClusterStreamProtocol.Config?) {
        if (next === config || (next != null && next.sameAs(config))) return
        config = next
        synchronized(frames) {
            frames.clear()
            generation++
        }
        event("config", "width" to (next?.width ?: 0), "height" to (next?.height ?: 0))
        main.post(again)
    }

    private fun requestKeyFrame() {
        writer.execute {
            runCatching {
                client?.outputStream?.run {
                    write(CarPlayClusterStreamProtocol.COMMAND_KEY_FRAME)
                    flush()
                }
            }
        }
    }

    // ---- Demand (main thread) ----------------------------------------------------------------

    private fun reconcile() {
        main.removeCallbacks(again)
        val now = SystemClock.elapsedRealtime()
        val wanted = CarPlayTurnCardPolicy.wanted(
            CarPlayTurnCardPolicy.Inputs(
                sessionActive = CarPlayNavigationMonitor.isSessionActive(),
                phoneNavigating = CarPlayNavigationMonitor.phoneNavigating,
                guidanceSeen = CarPlayNavigationMonitor.guidanceSeen,
                mayShowMap = NavigationOwnership.mayShowMap(NavigationSource.CARPLAY)
            )
        )
        if (!wanted) navigatingSinceMs = 0L else if (navigatingSinceMs == 0L) navigatingSinceMs = now
        val setup = config
        decoder?.let {
            if (!wanted || setup !== it.setup || it.failed) {
                if (it.failed) retryAtMs = now + RETRY_MS
                it.stop()
                decoder = null
            }
        }
        if (!wanted || setup == null) {
            publish("null", null)
            return
        }
        if (decoder != null) return
        val startAt = maxOf(navigatingSinceMs + CarPlayTurnCardPolicy.GUIDANCE_WAIT_MS, retryAtMs)
        if (now < startAt) {
            main.postDelayed(again, startAt - now)
            return
        }
        decoder = Decoder(setup).also { it.start() }
    }

    private fun publish(next: String, picture: CarPlayTurnCardPolicy.Picture?) {
        if (next == json) return
        if ((next == "null") != (json == "null")) event(if (next == "null") "hidden" else "shown")
        json = next
        listener?.invoke()
        HudOverlayController.onPicture(picture)
    }

    private fun encode(picture: CarPlayTurnCardPolicy.Picture): String {
        val bitmap = Bitmap.createBitmap(picture.pixels, picture.width, picture.height, Bitmap.Config.ARGB_8888)
        val png = ByteArrayOutputStream(8 * 1024)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, png)
        bitmap.recycle()
        val data = Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP)
        return """{"src":"data:image/png;base64,$data","w":${picture.width},"h":${picture.height}}"""
    }

    /** One decoder life, on its own thread. */
    private class Decoder(val setup: CarPlayClusterStreamProtocol.Config) {
        private var signature: Int? = null
        private var pictures = 0
        @Volatile private var stopping = false
        @Volatile var failed = false
            private set

        fun start() = Thread({ run() }, "CarPlayTurnCardDecoder").apply { isDaemon = true }.start()

        fun stop() {
            stopping = true
        }

        private fun run() {
            var codec: MediaCodec? = null
            try {
                val format = MediaFormat.createVideoFormat("video/avc", setup.width, setup.height).apply {
                    setByteBuffer("csd-0", ByteBuffer.wrap(setup.sps))
                    setByteBuffer("csd-1", ByteBuffer.wrap(setup.pps))
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                }
                codec = MediaCodec.createDecoderByType("video/avc")
                codec.configure(format, null, null, 0)
                codec.start()
                event("decoder_start")
                decode(codec)
            } catch (failure: Throwable) {
                if (!stopping) {
                    Log.e(TAG, "decoder failed", failure)
                    event("decoder_failed", "error" to failure.toString().take(160))
                    failed = true
                    main.post(again)
                }
            } finally {
                codec?.let { c ->
                    runCatching { c.stop() }
                    runCatching { c.release() }
                }
            }
        }

        /** Only the newest picture matters, and at most one per [FRAME_MS]: the phone animates small changes. */
        private fun decode(c: MediaCodec) {
            val info = MediaCodec.BufferInfo()
            var seen = -1
            var next = 0
            var inside = 0 // frames given to the codec and not back yet
            var held = -1
            var drawnAtMs = 0L
            var keyAtMs = 0L
            while (!stopping) {
                var frame: ByteArray? = null
                var wantKey = false
                synchronized(frames) {
                    if (seen != generation) {
                        seen = generation
                        next = 0
                    }
                    if (next >= frames.size && inside <= 0 && held < 0) {
                        @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
                        (frames as Object).wait(IDLE_WAIT_MS)
                    }
                    if (seen == generation) frame = frames.getOrNull(next)
                    wantKey = frames.isEmpty() || frames.size > MANY_FRAMES
                }
                frame?.let {
                    val index = c.dequeueInputBuffer(0)
                    if (index >= 0) {
                        val input = c.getInputBuffer(index)
                        val size = if (input != null && it.size <= input.capacity()) it.size else 0
                        if (size > 0) {
                            input!!.clear()
                            input.put(it)
                        }
                        c.queueInputBuffer(index, 0, size, SystemClock.elapsedRealtimeNanos() / 1000, 0)
                        next++
                        inside++
                    }
                }
                if (inside > 0 || held >= 0) {
                    val index = c.dequeueOutputBuffer(info, OUTPUT_WAIT_US)
                    if (index >= 0) {
                        if (held >= 0) c.releaseOutputBuffer(held, false)
                        held = index
                        inside--
                    }
                }
                val now = SystemClock.elapsedRealtime()
                if (held >= 0 && now - drawnAtMs >= FRAME_MS) {
                    c.getOutputImage(held)?.let { draw(it) }
                    c.releaseOutputBuffer(held, false)
                    held = -1
                    drawnAtMs = now
                }
                if (wantKey && now - keyAtMs >= KEY_RETRY_MS) {
                    keyAtMs = now
                    requestKeyFrame()
                }
            }
        }

        private fun draw(image: Image) {
            val planes = image.planes.map { CarPlayTurnCardPolicy.Plane(it.buffer, it.rowStride, it.pixelStride) }
            val area = image.cropRect
            val picture = CarPlayTurnCardPolicy.picture(
                planes[0], planes[1], planes[2], area.left, area.top, area.right, area.bottom
            )
            if (pictures > 0 && picture?.signature == signature) return
            signature = picture?.signature
            // The cluster gets the lines closed up, the HUD the main line stacked (owner 12-14: card too wide,
            // HUD too small).
            val card = picture?.let { CarPlayTurnCardPolicy.compact(it) }
            val hud = picture?.let { CarPlayTurnCardPolicy.stacked(it) }
            if (pictures++ < 3) event(
                "picture", "width" to (picture?.width ?: 0), "height" to (picture?.height ?: 0),
                "card" to "${card?.width ?: 0}x${card?.height ?: 0}", "hud" to "${hud?.width ?: 0}x${hud?.height ?: 0}"
            )
            val next = card?.let { encode(it) } ?: "null"
            main.post { if (decoder === this && !stopping) publish(next, hud) }
        }
    }

    private fun event(kind: String, vararg values: Pair<String, Any>) {
        Log.w(TAG, "$kind ${values.joinToString(" ") { "${it.first}=${it.second}" }}")
        ClusterPersistentEventLogger.log("carplay_turn_card", mapOf<String, Any>("kind" to kind) + values)
    }
}
