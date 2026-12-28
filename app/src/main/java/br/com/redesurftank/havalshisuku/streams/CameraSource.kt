package br.com.redesurftank.havalshisuku.streams

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.hardware.HardwareBuffer
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.util.Log
import br.com.redesurftank.havalshisuku.BuildConfig
import br.com.redesurftank.havalshisuku.cameranative.AisCamera
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import rikka.shizuku.Shizuku
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.FileInputStream
import java.io.IOException

/**
 * Producer for [StreamProtocol.STREAM_CAMERA]: runs [CameraFeedService] (root, via Shizuku) only
 * while someone is attached, and hands its frames to [GlFanout].
 *
 * Lifecycle, all decided on the main thread, every binder call serialized on [ctl]:
 *  - start: bind the root service if needed, then open the stream.
 *  - stop ([STOP_GRACE_MS] after the last viewer, so a widget being resized or moved does not
 *    restart qcarcam): close the stream. The service stays bound.
 *  - unbind only after [UNBIND_IDLE_MS] with nobody watching.
 * Keeping the binding is the fix for what was measured on the car 2026-11-24: unbinding on every
 * stop and rebinding 0.1 s later handed back the dying service (DeadObjectException), and a kill
 * landing in that window orphaned a qcarcam_test that kept the camera.
 *
 * Two stream modes, chosen at each open, invisible to viewers:
 *  - direct (preferred): the root side opens the camera itself into 5 GPU buffers
 *    ([ICameraFeedService.openDirect]); only "frame in buffer k, seq s" records cross the socket,
 *    [GlFanout] samples the buffers in place and acks each seq back when it is done with it.
 *  - dump (fallback): qcarcam_test's frame dumps, read and piped as pixels ([readLoop]).
 * A direct open that fails, or a direct stream that ends before its first frame, switches to the
 * dump path for [DIRECT_RETRY_MS]; both outcomes are logged durably (cluster-diagnostics).
 *
 * A stream that stays open but stops giving frames is closed and opened again ([stallCheck]): neither side gets
 * an error for that, and the last picture would stay up as if it were live.
 */
class CameraSource(
    private val context: Context,
    private val fanout: GlFanout,
    private val onState: (Int) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val ctl: Handler by lazy { Handler(HandlerThread("impulse-cam-ctl").apply { start() }.looper) }
    private var connection: ServiceConnection? = null
    @Volatile private var service: ICameraFeedService? = null
    @Volatile private var reader: Thread? = null
    @Volatile private var stream: ParcelFileDescriptor? = null
    /** The open direct stream (also in [stream]); null in dump mode. */
    @Volatile private var directStream: DirectStream? = null
    /** Uptime until which direct mode is not tried (it failed); 0 = try it. */
    @Volatile private var directOffUntil = 0L
    private var wanted = false
    /** qcarcam keeps every Nth frame of its 30: 1 for viewers above 15 fps, else 2. */
    private var wantEvery = FULL_RATE
    /** The rate the open stream was started with; a change reopens it. */
    private var openEvery = 0
    /** An open is queued or running on [ctl]; do not queue another. */
    private var opening = false

    /** Frame arrays in flight between the reader and the GL thread; a frame is dropped when all are busy. */
    private val pool = FramePool(POOL_SIZE)

    /** uptimeMillis of the open stream's last frame (of its open, before the first one). */
    @Volatile private var lastFrameMs = 0L
    @Volatile private var anyFrame = false
    /** Streams in a row that never gave a frame. Main thread. */
    private var emptyStreams = 0

    private val stallCheck = object : Runnable {
        override fun run() {
            if (reader == null) return
            val quietMs = SystemClock.uptimeMillis() - lastFrameMs
            if (!CameraStreamPolicy.stalled(quietMs, anyFrame)) {
                if (anyFrame) emptyStreams = 0
                main.postDelayed(this, CameraStreamPolicy.CHECK_MS)
                return
            }
            val direct = directStream != null
            Log.w(TAG, "camera gave no frame for $quietMs ms (direct=$direct anyFrame=$anyFrame); reopening")
            ClusterPersistentEventLogger.log("camera_stream", mapOf("mode" to if (direct) "direct" else "dump",
                "state" to "stalled", "quietMs" to quietMs, "anyFrame" to anyFrame))
            if (!anyFrame) {
                emptyStreams++
                if (direct) directOff("no first frame")
            }
            closeStreamAndRetry(CameraStreamPolicy.retryDelayMs(emptyStreams))
        }
    }

    /** Reader threads, per frame. */
    private fun frameArrived() {
        if (reader !== Thread.currentThread()) return
        lastFrameMs = SystemClock.uptimeMillis()
        anyFrame = true
    }

    /** Can this unit and this Impulse serve the camera at all right now? */
    fun available(): Boolean = CameraFeedService.supported() && shizukuReady()

    /**
     * {@code fps}: the fastest viewer's cap (ImpulseHubService.cameraFps). Above 15 the dump runs at
     * the source's full 30, which roughly doubles this side's cost (the dump, the RGBA pump and the
     * upload) - NOT YET MEASURED ON THE CAR at 30. No argument (the retries below) keeps the rate.
     */
    fun start(fps: Int = -1) {
        wanted = true
        // Always the source's full rate (owner, 2026-12-02): each output takes what it needs
        // (GlFanout caps it), so a viewer coming or going never reopens qcarcam. Following the
        // fastest viewer did, and every reopen froze the pictures and the recording for 0.6-1.7 s
        // (4 times in 11 minutes of driving, 2026-12-02). Cost: the 30 fps camera path (~26 % of a
        // core instead of ~14 %) whenever anything watches, the recording included.
        wantEvery = FULL_RATE
        main.removeCallbacks(stopNow)
        main.removeCallbacks(unbindNow)
        if (!available()) {
            onState(StreamProtocol.STATE_UNAVAILABLE)
            return
        }
        when {
            connection == null -> bind()
            service != null && reader == null -> openStream()
            // Streaming at another rate: reopen. The root side's open() closes the old qcarcam first.
            service != null && reader != null && openEvery != wantEvery && !opening -> {
                closeStream()
                openStream()
            }
            // else: bound and streaming, or the binding is still coming (onServiceConnected opens).
        }
    }

    fun stopSoon() {
        wanted = false
        main.removeCallbacks(stopNow)
        main.postDelayed(stopNow, STOP_GRACE_MS)
    }

    private val stopNow = Runnable {
        if (wanted) return@Runnable
        closeStream()
        val svc = service
        if (svc != null) ctl.post { runCatching { svc.close() } }
        onState(if (available()) StreamProtocol.STATE_AVAILABLE else StreamProtocol.STATE_UNAVAILABLE)
        main.removeCallbacks(unbindNow)
        main.postDelayed(unbindNow, UNBIND_IDLE_MS)
    }

    private val unbindNow = Runnable {
        if (wanted) return@Runnable
        val svc = service
        val conn = connection ?: return@Runnable
        service = null
        connection = null
        ctl.post {
            runCatching { svc?.close() }
            main.post { runCatching { Shizuku.unbindUserService(args(), conn, true) } }
        }
        Log.w(TAG, "camera feed service released after idle")
    }

    private fun bind() {
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (connection !== this) return
                service = ICameraFeedService.Stub.asInterface(binder)
                if (wanted) openStream()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (connection !== this) return
                service = null
                connection = null
                closeStream()
                // Shizuku restarted or the root process died: try again while still wanted.
                if (wanted) main.postDelayed({ if (wanted && connection == null) start() }, RETRY_MS)
            }
        }
        connection = conn
        try {
            Log.w(TAG, "binding camera feed service")
            Shizuku.bindUserService(args(), conn)
        } catch (t: Throwable) {
            Log.w(TAG, "camera feed bind failed", t)
            connection = null
            onState(StreamProtocol.STATE_UNAVAILABLE)
        }
    }

    /** Main thread. The open runs on [ctl], so it always follows a close queued before it. */
    private fun openStream() {
        val svc = service ?: return
        if (opening || reader != null) return
        opening = true
        val every = wantEvery
        ctl.post {
            val direct = if (SystemClock.uptimeMillis() >= directOffUntil) openDirect(svc) else null
            val pfd = direct?.socket ?: runCatching { svc.open(every) }
                .onFailure { Log.w(TAG, "camera open failed", it) }
                .getOrNull()
            main.post {
                opening = false
                if (pfd == null) {
                    if (wanted) main.postDelayed({ if (wanted && reader == null) start() }, RETRY_MS)
                    return@post
                }
                if (!wanted || service !== svc) {
                    direct?.close() ?: runCatching { pfd.close() }
                    // Unwanted by now: make sure the root side closes too.
                    ctl.post { runCatching { svc.close() } }
                    return@post
                }
                closeStream()
                stream = pfd
                directStream = direct
                openEvery = every
                Log.w(TAG, if (direct != null) "camera open, direct" else "camera open at " + (30 / every) + " fps")
                val t = Thread({ if (direct != null) readLoopDirect(direct) else readLoop(pfd) }, "impulse-cam-read")
                anyFrame = false
                lastFrameMs = SystemClock.uptimeMillis()
                reader = t
                t.start()
                main.removeCallbacks(stallCheck)
                main.postDelayed(stallCheck, CameraStreamPolicy.CHECK_MS)
                // The rate changed while this open was in flight: reopen at the new one.
                if (wantEvery != every) main.post { if (wanted) start() }
            }
        }
    }

    private fun closeStream() {
        main.removeCallbacks(stallCheck)
        val pfd = stream
        val direct = directStream
        stream = null
        directStream = null
        reader = null
        if (direct != null) direct.close() // shuts the socket down: unblocks the reader
        else runCatching { pfd?.close() } // unblocks the reader
    }

    /**
     * The direct stream: the socket (frame records in, acks out) and the root side's buffers.
     * Acks come from the GL thread; [close] fences them off so one can never land on a reused fd.
     */
    private class DirectStream(val socket: ParcelFileDescriptor, val buffers: Array<HardwareBuffer>,
                               val width: Int, val height: Int) {
        private var open = true
        private val ackBytes = ByteArray(4)

        fun ack(seq: Int) {
            synchronized(this) {
                if (!open) return
                ackBytes[0] = (seq ushr 24).toByte()
                ackBytes[1] = (seq ushr 16).toByte()
                ackBytes[2] = (seq ushr 8).toByte()
                ackBytes[3] = seq.toByte()
                try {
                    Os.write(socket.fileDescriptor, ackBytes, 0, 4)
                } catch (e: Exception) {
                    // The root side is gone; the reader sees it too.
                }
            }
        }

        fun close() {
            synchronized(this) {
                if (!open) return
                open = false
                runCatching { Os.shutdown(socket.fileDescriptor, OsConstants.SHUT_RDWR) }
                runCatching { socket.close() }
            }
        }
    }

    /** On [ctl]. Null (and direct mode off for a while) when the root side cannot stream directly. */
    private fun openDirect(svc: ICameraFeedService): DirectStream? {
        val pfd = try {
            svc.openDirect()
        } catch (t: Throwable) {
            directOff("openDirect: $t")
            return null
        }
        val info = runCatching { svc.directBuffers() }.getOrNull()
        info?.classLoader = HardwareBuffer::class.java.classLoader
        if (pfd == null) {
            // Also an older root service that does not know openDirect (an unknown call returns null).
            directOff(info?.getString("error") ?: "no stream")
            return null
        }
        val buffers = runCatching { info?.getParcelableArray("buffers")?.map { it as HardwareBuffer } }.getOrNull()
        if (info == null || buffers.isNullOrEmpty()) {
            runCatching { pfd.close() }
            directOff("no buffers")
            return null
        }
        return DirectStream(pfd, buffers.toTypedArray(), info.getInt("width"), info.getInt("height"))
    }

    private fun directOff(why: String) {
        directOffUntil = SystemClock.uptimeMillis() + DIRECT_RETRY_MS
        Log.w(TAG, "camera direct mode off: $why")
        ClusterPersistentEventLogger.log("camera_stream", mapOf("mode" to "dump", "reason" to why.take(200)))
    }

    private fun readLoopDirect(d: DirectStream) {
        var announced = false
        fanout.setCameraBuffers(d.buffers, d.width, d.height, d::ack) { why ->
            directOff("gl: $why")
            // Reopen in dump mode: closing makes the reader below end, and it reopens.
            main.post { if (directStream === d) closeStreamAndRetry() }
        }
        try {
            // Not closed here: the fd belongs to d.socket (d.close()).
            val input = DataInputStream(BufferedInputStream(FileInputStream(d.socket.fileDescriptor), 4096))
            while (reader === Thread.currentThread()) {
                if (input.readInt() != AisCamera.MAGIC_BUFFER) throw IOException("bad frame record")
                val buffer = input.readInt()
                val seq = input.readInt()
                frameArrived()
                fanout.submitCameraBuffer(buffer, seq)
                if (!announced) {
                    announced = true
                    Log.w(TAG, "camera live, direct ${d.width}x${d.height}")
                    ClusterPersistentEventLogger.log("camera_stream", mapOf("mode" to "direct", "state" to "live"))
                    main.post { onState(StreamProtocol.STATE_LIVE) }
                }
            }
        } catch (e: IOException) {
            if (reader === Thread.currentThread()) Log.w(TAG, "camera direct stream ended: ${e.message}")
        }
        fanout.clearCameraBuffers()
        d.close()
        if (reader === Thread.currentThread()) {
            if (!announced) directOff("ended before the first frame")
            main.post {
                reader = null
                stream = null
                directStream = null
                onState(StreamProtocol.STATE_AVAILABLE)
                if (wanted) main.postDelayed({ if (wanted && reader == null) start() }, RETRY_MS)
            }
        }
    }

    /** Main thread: drop the current stream and open again (the next open picks the mode). */
    private fun closeStreamAndRetry(delayMs: Long = RETRY_MS) {
        closeStream()
        onState(StreamProtocol.STATE_AVAILABLE)
        if (wanted) main.postDelayed({ if (wanted && reader == null) start() }, delayMs)
    }

    private fun readLoop(pfd: ParcelFileDescriptor) {
        var announced = false
        var scratch = ByteArray(0)
        try {
            DataInputStream(BufferedInputStream(ParcelFileDescriptor.AutoCloseInputStream(pfd), 1 shl 16)).use { input ->
                while (reader === Thread.currentThread()) {
                    val magic = input.readInt()
                    val bpp = when (magic) {
                        CameraFeedService.MAGIC_RAW -> 3
                        CameraFeedService.MAGIC -> 4 // an older feed service still running
                        else -> throw IOException("bad frame header")
                    }
                    val w = input.readInt()
                    val h = input.readInt()
                    if (w <= 0 || h <= 0 || w > 4096 || h > 4096) throw IOException("bad frame size")
                    val size = w * h * bpp
                    val buf = pool.takeAndFill(size) { input.readFully(it) }
                    if (buf == null) {
                        // GL is behind: consume this frame and drop it.
                        if (scratch.size != size) scratch = ByteArray(size)
                        input.readFully(scratch)
                        frameArrived()
                        continue
                    }
                    frameArrived()
                    fanout.submitCameraFrame(buf, w, h, bpp) { pool.give(it) }
                    if (!announced) {
                        announced = true
                        Log.w(TAG, "camera live ${w}x$h")
                        main.post { onState(StreamProtocol.STATE_LIVE) }
                    }
                }
            }
        } catch (e: IOException) {
            if (reader === Thread.currentThread()) Log.w(TAG, "camera stream ended: ${e.message}")
        }
        if (reader === Thread.currentThread()) {
            // qcarcam exited or the root side died: reopen while still wanted.
            main.post {
                reader = null
                stream = null
                onState(StreamProtocol.STATE_AVAILABLE)
                if (wanted) main.postDelayed({ if (wanted && reader == null) start() }, RETRY_MS)
            }
        }
    }

    private fun args() = Shizuku.UserServiceArgs(ComponentName(context.packageName, CameraFeedService::class.java.name))
        .daemon(false)
        .processNameSuffix("camera")
        .debuggable(false)
        // A new Impulse build replaces a feed service still running the old code.
        .version(BuildConfig.VERSION_CODE)

    private fun shizukuReady(): Boolean = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (t: Throwable) {
        false
    }

    companion object {
        // WARN: this head unit drops Log.i/Log.d (persist.log.tag=WARN).
        private const val TAG = "ImpulseCamera"
        /** Every 2nd frame: 15 fps from the source's 30. The default; see [start] for 30. */
        private const val DUMP_EVERY = 2
        private const val FULL_RATE = 1
        private const val POOL_SIZE = 3
        private const val STOP_GRACE_MS = 5000L
        private const val UNBIND_IDLE_MS = 60_000L
        private const val RETRY_MS = CameraStreamPolicy.RETRY_MS
        /** After a direct-mode failure, the dump path is used for this long before direct is tried again. */
        private const val DIRECT_RETRY_MS = 10 * 60_000L
    }
}
