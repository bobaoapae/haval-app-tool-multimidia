package br.com.redesurftank.havalshisuku.streams

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.hardware.HardwareBuffer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import br.com.redesurftank.havalshisuku.cameranative.AisCamera
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Draws stream frames into surfaces, on the GPU, on one thread.
 *
 * Why the GPU: on this head unit the GPU sits idle (`gl.finish` 0.1 ms) and the CPU is the
 * bottleneck. A client that drew camera frames itself with a software Canvas paid ~13 % of a core
 * (measured on the car 2026-11-06). Here every frame is uploaded (camera) or received (map) once,
 * then copied into each subscriber's surface by the GPU: a second subscriber costs a blit.
 *
 * Two sources:
 *  - camera: RGBA frames from [CameraSource], uploaded to a 2D texture.
 *  - map: AA's cluster video, decoded by the OEM service straight into [createMapInput]'s
 *    SurfaceTexture (an external OES texture). This is the GPU tee: the same frame goes to the D3
 *    cluster view ("local" outputs, every frame, whole frame) and to hub subscribers (capped).
 *
 * Threading: everything that touches EGL/GL runs on [thread]. Public methods only post, except
 * [createMapInput], which waits for the GL thread because its caller needs the texture back.
 */
class GlFanout(private val onOutputLost: (handle: Int) -> Unit) {

    private class Output(
        val handle: Int,
        val stream: String,
        val surface: Surface,
        @Volatile var variant: String,
        val minIntervalMs: Long,
        /** False for a surface its owner releases (the cluster camera's SurfaceView). */
        val ownsSurface: Boolean = true,
    ) {
        var egl: EGLSurface = EGL14.EGL_NO_SURFACE
        var lastDrawAt = 0L
        /** [setFade]: the right-edge fade, or the soft left/top/bottom edges, and what shows under. */
        var fadeStart = 0
        var fadeWidth = 0
        var softLeft = 0
        var softTopBottom = 0
        var insetTex = 0
        /**
         * Night enhancement and detection are drawn only on the cluster's own picture (the one
         * output Impulse does not own). Hub subscribers - widgets and impulse-home's recorder -
         * get the plain camera: a recording keeps the raw image (owner, 2026-12-10).
         */
        val effects get() = !ownsSurface
    }

    /** A D3 cluster view: drawn on every map frame, uncapped, with the whole coded frame. */
    private class Local(val texture: SurfaceTexture, val surface: Surface) {
        var egl: EGLSurface = EGL14.EGL_NO_SURFACE
        var drawn = 0L
    }

    /** Durable (cluster-diagnostics): the D3 map outputs come and go rarely, and logcat rolls in minutes. */
    private fun localEvent(kind: String, vararg values: Pair<String, Any>) {
        Log.w(TAG, "D3 map output $kind ${values.joinToString(" ") { "${it.first}=${it.second}" }}")
        ClusterPersistentEventLogger.log("aa_cluster_map_local", mapOf<String, Any>("kind" to kind, "locals" to locals.size) + values)
    }

    /**
     * One RGBA frame waiting to be uploaded; the newest replaces an older one not yet drawn.
     * [release] hands the array back to the producer's pool once it is uploaded or dropped.
     */
    private class Frame(val pixels: ByteArray, val width: Int, val height: Int, val bpp: Int,
                        val release: (ByteArray) -> Unit)

    private val thread = HandlerThread("impulse-streams-gl").apply { start() }
    private val handler = Handler(thread.looper)

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var idleSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program2d = 0
    /** The raw camera frame is BGR, uploaded as RGB: this one swaps it back. */
    private var program2dBgr = 0
    private var cameraBpp = 4
    private var programOes = 0
    private var programFade = 0
    private var programSoft = 0
    private var programInset = 0
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val identity = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }

    private val outputs = LinkedHashMap<Int, Output>()
    private val locals = LinkedHashMap<SurfaceTexture, Local>()

    // Camera source: an RGBA texture fed by [submitCameraFrame].
    private var cameraTex = 0
    private var cameraW = 0
    private var cameraH = 0
    private val pendingCamera = AtomicReference<Frame?>()
    private val cameraDrainQueued = AtomicBoolean(false)

    /**
     * Camera, direct mode (CameraSource / libimpulsecam): the root side's GPU buffers, imported
     * once as external textures. Frames arrive as (buffer, seq); a buffer is acked (seq back to
     * the root side, which then returns it to the host) once a newer frame has been drawn, so the
     * shown buffer is never rewritten under us. GL thread only, except [directAck].
     */
    private class DirectCamera(val buffers: Array<HardwareBuffer>, val textures: IntArray, val images: LongArray)
    private var direct: DirectCamera? = null
    private var directShown = -1
    private var directShownSeq = 0
    @Volatile private var directAck: ((Int) -> Unit)? = null
    /** Newest (buffer shl 32 | seq) not yet drawn, -1 when none. */
    private val pendingDirect = AtomicLong(-1)
    private val directDrainQueued = AtomicBoolean(false)
    /** External texture of the camera's buffers: BGR bytes in an "RGB" buffer, swapped back here. */
    private var programOesBgr = 0

    // ── CameraVision: the night enhancer and the rear detector ([CameraVisionSettings], both off
    // by default). Off, the camera is drawn with the programs above and none of this runs.
    /** Per camera source kind ([camKind]): the effects program and the luma-readback program. */
    private val camFx = IntArray(3)
    private val camLuma = IntArray(3)
    private val camDet = IntArray(3)
    private var programLabel = 0
    private var lutTex = 0
    private var lutReady = false
    private var lumaFbo = 0
    private var lumaTex = 0
    private val lumaBuf: ByteBuffer = ByteBuffer.allocateDirect(CameraToneCurves.SAMPLE_W * CameraToneCurves.SAMPLE_H * 4)
        .order(ByteOrder.nativeOrder())
    private val lumaBytes = ByteArray(CameraToneCurves.SAMPLE_W * CameraToneCurves.SAMPLE_H)
    private val darkBytes = ByteArray(CameraToneCurves.SAMPLE_W * CameraToneCurves.SAMPLE_H)
    private val clearBytes = ByteArray(CameraToneCurves.SAMPLE_W * CameraToneCurves.SAMPLE_H)
    private val veil = FloatArray(CameraVeil.W * CameraVeil.H)
    private val veilNext = FloatArray(veil.size)
    private val veilBytes = ByteArray(veil.size)
    private var veilTex = 0
    /** How much the frame counts as night (0 day .. 1), from the last luma readback ([CameraVeil.night]). */
    private var night = 0f
    /** Daytime: keeps the mean brightness when the haze is taken out (1 = nothing, as at night). */
    private var dayGamma = 1f
    /** SCI's first convolution, camera-sized, refreshed every camera frame ([CameraSci]). */
    private val camSci1 = IntArray(3)
    private var sciFbo = 0
    private var sciTex = 0
    private var sciW = 0
    private var sciH = 0
    private var sciReady = false
    private val curves = FloatArray(CameraToneCurves.TILES_X * CameraToneCurves.TILES_Y * CameraToneCurves.BINS)
    private val curvesNext = FloatArray(curves.size)
    private val lutBytes = ByteArray(curves.size)
    private var curvesFirst = true
    private var lastLumaAt = 0L
    private var detFbo = 0
    private var detTex = 0
    private val detector get() = CameraDetector.shared
    private var detectorUsed = false
    private var maskTex = 0
    private var maskSeq = -1
    private var maskOn = false
    private var labelTex = 0
    private var labelSeq = -1
    private var detItems: List<CameraDetector.Item> = emptyList()
    /** Detection is on for a shown rear picture but the model is still loading (seconds). */
    private var detectLoading = false
    private var loadingTex = 0
    private var loadingW = 0
    /** The last [fillQuad]'s source window (texture px) and its NDC half-size: maps boxes to the output. */
    private var qU0 = 0f
    private var qU1 = 1f
    private var qV0 = 0f
    private var qV1 = 1f
    private var qNx = 1f
    private var qNy = 1f

    // Map source: the tee input.
    private var mapTex = 0
    private var mapInput: SurfaceTexture? = null
    private var mapFrames = 0L
    private val mapMatrix = FloatArray(16)
    private var onMapFrame: (() -> Unit)? = null

    // Map source 2: CarPlay's cluster stream (CarPlayHubMap). Subscribers only, never display 3.
    private var cpTex = 0
    private var cpInput: SurfaceTexture? = null
    private var cpFrames = 0L
    private var cpW = 0
    private var cpH = 0
    private val cpMatrix = FloatArray(16)
    /** Subscribers of the map are drawn from CarPlay. */
    private var cpActive = false

    @Volatile var ready = false
        private set
    private val readyLatch = CountDownLatch(1)

    init {
        handler.post {
            ready = runCatching { initGl() }.onFailure { Log.e(TAG, "GL init failed", it) }.isSuccess
            readyLatch.countDown()
        }
    }

    /** Waits up to [ms] for GL init; true when it succeeded. */
    fun awaitReady(ms: Long): Boolean {
        readyLatch.await(ms, TimeUnit.MILLISECONDS)
        return ready
    }

    // ── Subscriber outputs ───────────────────────────────────────────────────

    fun addOutput(handle: Int, stream: String, surface: Surface, variant: String, maxFps: Int,
                  ownsSurface: Boolean = true) {
        val interval = if (maxFps > 0) 1000L / maxFps else 0L
        handler.post {
            val out = Output(handle, stream, surface, variant, interval, ownsSurface)
            out.egl = windowSurface(surface)
            if (out.egl == EGL14.EGL_NO_SURFACE) {
                if (ownsSurface) runCatching { surface.release() }
                onOutputLost(handle)
                return@post
            }
            outputs[handle] = out
            // Show the last frame at once rather than a blank surface until the next one.
            if (hasFrame(stream)) draw(out, force = true)
        }
    }

    /**
     * The camera view is the car's side-by-side one (both flanks around a strip with the car and
     * two buttons): draw the flanks only. Set by CameraViewSelector.
     */
    @Volatile var cameraSides = false

    fun setVariant(handle: Int, variant: String) {
        handler.post {
            val out = outputs[handle] ?: return@post
            out.variant = variant
            if (hasFrame(out.stream)) draw(out, force = true)
        }
    }

    /**
     * Makes part of the picture of [handle] transparent, one of two ways (all zero turns both off):
     *  - [width] > 0: fades out over [width] px from surface column [start] and leaves nothing right
     *    of that, as the cluster map does beside the car's card (ClusterMapRenderer);
     *  - [softLeft] > 0: comes in from the left edge over [softLeft] px, on the curve of the themes'
     *    side masks, and softens [softTopBottom] px at the top and bottom.
     * [insets] are the cluster's native masks under the faded area (from [start] to the right edge,
     * or the whole surface), which show through. Takes ownership of the bitmap.
     */
    fun setFade(handle: Int, start: Int = 0, width: Int = 0, softLeft: Int = 0,
                softTopBottom: Int = 0, insets: Bitmap? = null) {
        handler.post {
            val out = outputs[handle]
            if (out != null && makeIdleCurrent()) {
                dropInset(out)
                out.fadeStart = start
                out.fadeWidth = width
                out.softLeft = softLeft
                out.softTopBottom = softTopBottom
                if ((width > 0 || softLeft > 0) && insets != null) {
                    out.insetTex = newTexture(GLES20.GL_TEXTURE_2D)
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, insets, 0)
                }
                if (hasFrame(out.stream)) draw(out, force = true)
            }
            insets?.recycle()
        }
    }

    private fun dropInset(out: Output) {
        if (out.insetTex == 0) return
        GLES20.glDeleteTextures(1, intArrayOf(out.insetTex), 0)
        out.insetTex = 0
    }

    fun removeOutput(handle: Int) {
        handler.post { remove(handle) }
    }

    /** [removeOutput], returning once the GL thread is done with the surface (bounded wait). */
    fun removeOutputAndWait(handle: Int, ms: Long = 200) {
        val done = CountDownLatch(1)
        handler.post {
            remove(handle)
            done.countDown()
        }
        done.await(ms, TimeUnit.MILLISECONDS)
    }

    private fun remove(handle: Int) {
        outputs.remove(handle)?.let {
            dispose(it.egl, it.surface, it.ownsSurface)
            it.egl = EGL14.EGL_NO_SURFACE
            dropInset(it)
        }
    }

    private fun hasFrame(stream: String) =
        when {
            stream == StreamProtocol.STREAM_CAMERA -> if (direct != null) directShown >= 0 else cameraTex != 0 && cameraW > 0
            cpActive -> cpFrames > 0
            else -> mapFrames > 0
        }

    // ── Camera ───────────────────────────────────────────────────────────────

    /**
     * Called on the camera reader thread for every frame. Only the newest frame is kept: if the GL
     * thread is still busy with the previous one, this one replaces whatever was waiting.
     */
    fun submitCameraFrame(pixels: ByteArray, width: Int, height: Int, bpp: Int, release: (ByteArray) -> Unit) {
        pendingCamera.getAndSet(Frame(pixels, width, height, bpp, release))?.let { it.release(it.pixels) }
        if (cameraDrainQueued.compareAndSet(false, true)) handler.post { drainCamera() }
    }

    private fun drainCamera() {
        cameraDrainQueued.set(false)
        val frame = pendingCamera.getAndSet(null) ?: return
        try {
            if (!ready || !makeIdleCurrent()) return
            if (cameraTex == 0) cameraTex = newTexture(GLES20.GL_TEXTURE_2D)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cameraTex)
            val pixels = ByteBuffer.wrap(frame.pixels)
            val format = if (frame.bpp == 3) GLES20.GL_RGB else GLES20.GL_RGBA
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, if (frame.bpp == 3) 1 else 4)
            if (frame.width != cameraW || frame.height != cameraH || frame.bpp != cameraBpp) {
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, format, frame.width, frame.height, 0,
                    format, GLES20.GL_UNSIGNED_BYTE, pixels)
                cameraW = frame.width
                cameraH = frame.height
                cameraBpp = frame.bpp
            } else {
                GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, frame.width, frame.height,
                    format, GLES20.GL_UNSIGNED_BYTE, pixels)
            }
        } finally {
            frame.release(frame.pixels)
        }
        for (out in outputs.values.toList()) {
            if (out.stream == StreamProtocol.STREAM_CAMERA) draw(out, force = false)
        }
        visionTick()
    }

    // ── Camera, direct mode ──────────────────────────────────────────────────

    /**
     * Imports the root side's camera buffers ([AisCamera]) as external textures. [ack] gets a
     * frame's seq once that buffer may be rewritten; it is called on the GL thread (and on the
     * caller's thread for a frame replaced before it was drawn). [onFail] runs on the GL thread
     * if the buffers cannot be imported: the caller then falls back to uploads.
     */
    fun setCameraBuffers(buffers: Array<HardwareBuffer>, width: Int, height: Int,
                         ack: (Int) -> Unit, onFail: (String) -> Unit) {
        directAck = ack
        pendingDirect.set(-1)
        handler.post {
            releaseDirect()
            if (!ready || !makeIdleCurrent()) {
                onFail("GL not ready")
                return@post
            }
            if (!AisCamera.load()) {
                onFail("load: ${AisCamera.loadError()}")
                return@post
            }
            val textures = IntArray(buffers.size)
            val images = LongArray(buffers.size)
            for (k in buffers.indices) {
                textures[k] = newTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
                images[k] = AisCamera.nativeGlImport(buffers[k], textures[k])
                if (images[k] == 0L) {
                    for (j in 0..k) if (images[j] != 0L) AisCamera.nativeGlRelease(images[j])
                    GLES20.glDeleteTextures(k + 1, textures, 0)
                    onFail("EGLImage import of buffer $k failed")
                    return@post
                }
            }
            direct = DirectCamera(buffers, textures, images)
            directShown = -1
            cameraW = width
            cameraH = height
            Log.w(TAG, "camera direct: ${buffers.size} buffers imported (${width}x$height)")
        }
    }

    /** A frame is in [buffer]; called on the camera reader thread. The newest replaces one not yet drawn. */
    fun submitCameraBuffer(buffer: Int, seq: Int) {
        val prev = pendingDirect.getAndSet((buffer.toLong() shl 32) or (seq.toLong() and 0xffffffffL))
        if (prev >= 0) directAck?.invoke(prev.toInt())
        if (directDrainQueued.compareAndSet(false, true)) handler.post { drainDirect() }
    }

    /** The direct stream ended: drop the textures (the buffers go back with the root side's close). */
    fun clearCameraBuffers() {
        directAck = null
        pendingDirect.set(-1)
        handler.post { releaseDirect() }
    }

    private fun drainDirect() {
        directDrainQueued.set(false)
        val packed = pendingDirect.getAndSet(-1)
        if (packed < 0) return
        val buffer = (packed ushr 32).toInt()
        val seq = packed.toInt()
        val cam = direct
        val ack = directAck
        if (cam == null || buffer !in cam.textures.indices || !ready) {
            ack?.invoke(seq)
            return
        }
        val hadShown = directShown >= 0
        val prevSeq = directShownSeq
        directShown = buffer
        directShownSeq = seq
        for (out in outputs.values.toList()) {
            if (out.stream == StreamProtocol.STREAM_CAMERA) draw(out, force = false)
        }
        visionTick()
        // The previous buffer goes back to the host only once the GPU is done reading it.
        if (makeIdleCurrent()) GLES20.glFinish()
        if (hadShown && prevSeq != seq) ack?.invoke(prevSeq)
    }

    private fun releaseDirect() {
        val cam = direct ?: return
        direct = null
        directShown = -1
        if (detectorUsed) {
            detector.reset()
            maskOn = false
        }
        // An upload stream after this one must reallocate its texture (drainCamera keys on size).
        cameraW = 0
        cameraH = 0
        if (makeIdleCurrent()) {
            for (image in cam.images) AisCamera.nativeGlRelease(image)
            GLES20.glDeleteTextures(cam.textures.size, cam.textures, 0)
        }
        for (b in cam.buffers) runCatching { b.close() }
    }

    /**
     * The camera quad from whichever source is live: direct buffers or the uploaded texture. [fx]:
     * with the enhancer's curves and the detector's mask when they are on (never for readbacks).
     */
    private fun drawCameraQuad(fx: Boolean = true) {
        val kind = camKind()
        val target = if (kind == KIND_OES_BGR) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES20.GL_TEXTURE_2D
        val texture = if (kind == KIND_OES_BGR) direct!!.textures[directShown] else cameraTex
        val enhance = fx && lutReady && CameraVisionSettings.enhance
        val mask = fx && maskOn
        if (!enhance && !mask) {
            val raw = when (kind) {
                KIND_OES_BGR -> programOesBgr
                KIND_2D_BGR -> program2dBgr
                else -> program2d
            }
            drawQuad(raw, target, texture, identity)
            return
        }
        val p = camFx[kind]
        GLES20.glUseProgram(p)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTex)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, veilTex)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sciTex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(p, "uF1"), 4)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(p, "uSci"), if (enhance && sciReady) 1f else 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(p, "uNight"), night)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(p, "uGamma"), dayGamma)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(p, "uLut"), 1)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(p, "uMask"), 2)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(p, "uVeil"), 3)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(p, "uTexel"),
            1f / cameraW.coerceAtLeast(1), 1f / cameraH.coerceAtLeast(1))
        GLES20.glUniform1f(GLES20.glGetUniformLocation(p, "uEnh"), if (enhance) 1f else 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(p, "uMaskOn"), if (mask) 1f else 0f)
        val rearX = cameraRegion(StreamProtocol.VARIANT_CAMERA).first / cameraW.coerceAtLeast(1)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(p, "uRear"), rearX,
            CameraDetections.LETTERBOX_TOP / CameraDetections.INPUT,
            CameraDetections.CONTENT_H / CameraDetections.INPUT)
        drawQuad(p, target, texture, identity)
    }

    private fun camKind(): Int = when {
        direct != null && directShown >= 0 -> KIND_OES_BGR
        cameraBpp == 3 -> KIND_2D_BGR
        else -> KIND_2D_RGBA
    }

    // ── CameraVision ─────────────────────────────────────────────────────────

    /** After each camera frame: refresh the curves (a few Hz) and feed / read the detector. */
    private fun visionTick() {
        // Only for the cluster's picture: nothing to compute while only subscribers watch.
        val shown = outputs.values.filter { it.effects && it.stream == StreamProtocol.STREAM_CAMERA }
        val enhance = CameraVisionSettings.enhance && shown.isNotEmpty()
        val detect = CameraVisionSettings.detect && shown.any { it.variant != StreamProtocol.VARIANT_BIRDSEYE }
        detectLoading = detect && !detector.ready && !detector.failed
        if (!enhance && lutReady) {
            lutReady = false
            curvesFirst = true
            sciReady = false
        }
        if (!detect && detectorUsed) {
            detector.reset()
            detectorUsed = false
            maskOn = false
            detItems = emptyList()
        }
        if (!enhance && !detect) return
        if (!hasFrame(StreamProtocol.STREAM_CAMERA) || !makeIdleCurrent()) return
        val now = SystemClock.uptimeMillis()
        if (enhance && now - lastLumaAt >= LUMA_INTERVAL_MS) {
            lastLumaAt = now
            runCatching { updateCurves() }.onFailure { Log.w(TAG, "enhancer readback failed", it) }
        }
        // SCI's first pass on every new frame, once the veil exists (by day it is a no-op in the shader).
        if (enhance && lutReady && night > 0f) {
            runCatching { updateSci() }.onFailure {
                sciReady = false
                Log.w(TAG, "enhancer SCI pass failed", it)
            }
        } else if (night <= 0f) sciReady = false
        if (detect) {
            detectorUsed = true
            val d = detector
            if (d.wants(now)) {
                readDetectorInput(d)
                d.submit(now)
            }
            applyDetections(d.latest)
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun offscreen(width: Int, height: Int): Pair<Int, Int> {
        val tex = newTexture(GLES20.GL_TEXTURE_2D)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        val ids = IntArray(1)
        GLES20.glGenFramebuffers(1, ids, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, ids[0])
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, tex, 0)
        return ids[0] to tex
    }

    private fun cameraTarget(kind: Int) =
        if (kind == KIND_OES_BGR) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES20.GL_TEXTURE_2D

    private fun cameraTexture(kind: Int) =
        if (kind == KIND_OES_BGR) direct!!.textures[directShown] else cameraTex

    /** Luma of the whole frame at [CameraToneCurves.SAMPLE_W] x SAMPLE_H, read back, to curves. */
    private fun updateCurves() {
        val w = CameraToneCurves.SAMPLE_W
        val h = CameraToneCurves.SAMPLE_H
        if (lumaFbo == 0) offscreen(w, h).let { lumaFbo = it.first; lumaTex = it.second }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, lumaFbo)
        GLES20.glViewport(0, 0, w, h)
        fillQuad(0f, 0f, cameraW.toFloat(), cameraH.toFloat(), cameraW.toFloat(), cameraH.toFloat(), w, h,
            contain = false, flipV = false)
        val kind = camKind()
        drawQuad(camLuma[kind], cameraTarget(kind), cameraTexture(kind), identity)
        lumaBuf.rewind()
        GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, lumaBuf)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        // glReadPixels starts at the bottom row; the curves want the top first.
        for (y in 0 until h) {
            val src = (h - 1 - y) * w * 4
            for (x in 0 until w) {
                lumaBytes[y * w + x] = lumaBuf.get(src + x * 4)
                darkBytes[y * w + x] = lumaBuf.get(src + x * 4 + 1)
            }
        }
        // De-bloom first: the curves are built from what the shader will tone (veil taken out).
        var sum = 0L
        for (v in lumaBytes) sum += v.toInt() and 0xff
        night = CameraVeil.night(sum.toFloat() / lumaBytes.size / 255f)
        CameraVeil.build(darkBytes, night, veilNext)
        CameraToneCurves.smooth(veil, veilNext, CURVE_SMOOTHING, curvesFirst)
        CameraVeil.toBytes(veil, veilBytes)
        if (veilTex == 0) veilTex = newTexture(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, veilTex)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, CameraVeil.W, CameraVeil.H, 0,
            GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(veilBytes))
        CameraVeil.clear(lumaBytes, veil, clearBytes)
        val gamma = CameraVeil.dayGamma(lumaBytes, clearBytes, night)
        dayGamma = if (curvesFirst) gamma else dayGamma + (gamma - dayGamma) * CURVE_SMOOTHING
        CameraToneCurves.build(clearBytes, curvesNext)
        CameraToneCurves.smooth(curves, curvesNext, CURVE_SMOOTHING, curvesFirst)
        curvesFirst = false
        CameraToneCurves.toBytes(curves, lutBytes)
        if (lutTex == 0) lutTex = newTexture(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, CameraToneCurves.BINS,
            CameraToneCurves.TILES_X * CameraToneCurves.TILES_Y, 0, GLES20.GL_LUMINANCE,
            GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(lutBytes))
        lutReady = true
    }

    /** SCI conv1 over the de-bloomed camera, at the camera's size ([CameraSci]). */
    private fun updateSci() {
        val w = cameraW
        val h = cameraH
        if (w <= 0 || h <= 0 || veilTex == 0) return
        if (sciFbo == 0 || sciW != w || sciH != h) {
            if (sciFbo != 0) {
                GLES20.glDeleteFramebuffers(1, intArrayOf(sciFbo), 0)
                GLES20.glDeleteTextures(1, intArrayOf(sciTex), 0)
            }
            offscreen(w, h).let { sciFbo = it.first; sciTex = it.second }
            sciW = w
            sciH = h
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sciFbo)
        GLES20.glViewport(0, 0, w, h)
        // flipV: the texture's t must equal the camera's v, as the picture's shader samples both at vUv
        // (unflipped, t = 1 - v: seen as an upside-down ghost on the car, 2026-12-11).
        fillQuad(0f, 0f, w.toFloat(), h.toFloat(), w.toFloat(), h.toFloat(), w, h, contain = false, flipV = true)
        val kind = camKind()
        val p = camSci1[kind]
        GLES20.glUseProgram(p)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, veilTex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(p, "uVeil"), 3)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(p, "uTexel"), 1f / w, 1f / h)
        drawQuad(p, cameraTarget(kind), cameraTexture(kind), identity)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        sciReady = true
    }

    /** The rear crop, raw (no effects), letterboxed into the detector's input, read back. */
    private fun readDetectorInput(d: CameraDetector) {
        val n = CameraDetections.INPUT
        if (detFbo == 0) offscreen(n, n).let { detFbo = it.first; detTex = it.second }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, detFbo)
        GLES20.glViewport(0, 0, n, n)
        GLES20.glClearColor(114f / 255f, 114f / 255f, 114f / 255f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val pad = Math.round(CameraDetections.LETTERBOX_TOP)
        val content = n - 2 * pad
        GLES20.glViewport(0, pad, n, content)
        val (x0, x1) = cameraRegion(StreamProtocol.VARIANT_CAMERA)
        fillQuad(x0, 0f, x1, cameraH.toFloat(), cameraW.toFloat(), cameraH.toFloat(), n, content,
            contain = false, flipV = false)
        // Taps a quarter of an output pixel off centre, in texture units.
        val kind = camKind()
        val p = camDet[kind]
        GLES20.glUseProgram(p)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(p, "uStep"),
            0.25f * (x1 - x0) / n / cameraW.coerceAtLeast(1), 0.25f / content)
        drawQuad(p, cameraTarget(kind), cameraTexture(kind), identity)
        d.input.rewind()
        GLES20.glReadPixels(0, 0, n, n, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, d.input)
        d.input.rewind()
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    /** Uploads a new result's mask and label chips (only when they changed). */
    private fun applyDetections(r: CameraDetector.Result?) {
        if (r == null) {
            maskOn = false
            detItems = emptyList()
            return
        }
        if (r.seq != maskSeq) {
            maskSeq = r.seq
            if (maskTex == 0) maskTex = newTexture(GLES20.GL_TEXTURE_2D)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTex)
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, CameraDetections.MASK,
                CameraDetections.MASK, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(r.mask))
            detItems = r.items
        }
        val labels = r.labels
        if (r.labelsSeq != labelSeq && labels != null) {
            labelSeq = r.labelsSeq
            if (labelTex == 0) labelTex = newTexture(GLES20.GL_TEXTURE_2D)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, labelTex)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, labels, 0)
        }
        maskOn = detItems.isNotEmpty()
    }

    /** On a rear picture with detection on: the label chips, or the loading chip. */
    private fun drawDetectionOverlay(vw: Int, vh: Int, bottomPx: Int) {
        if (detectLoading) drawLoadingChip(vw, vh, bottomPx) else drawLabels(vw, vh)
    }

    /**
     * "Detecção iniciando": a small chip centred at the bottom of the picture, gently pulsing,
     * while the model loads (2-9 s on the car). The top right was mostly under Minimalist's side
     * shading (owner, 2026-12-10); the bottom of a centred picture sits on the theme's bottom bar.
     * [bottomPx]: what to keep clear at the bottom (the soft edge a side picture gets).
     */
    private fun drawLoadingChip(vw: Int, vh: Int, bottomPx: Int) {
        if (loadingTex == 0) {
            val h = CameraDetector.LABEL_H
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textSize = h * 0.5f
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL)
                color = 0xE6FFFFFF.toInt()
            }
            val text = "Detecção iniciando"
            val w = (paint.measureText(text) + h * 1.3f).toInt()
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val bg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
            canvas.drawRoundRect(android.graphics.RectF(0f, 4f, w.toFloat(), h - 4f), h / 2f - 4f, h / 2f - 4f, bg)
            val dot = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF28C8FF.toInt() }
            canvas.drawCircle(h * 0.5f, h / 2f, h * 0.12f, dot)
            canvas.drawText(text, h * 0.85f, h * 0.67f, paint)
            loadingTex = newTexture(GLES20.GL_TEXTURE_2D)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, loadingTex)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
            loadingW = w
            bmp.recycle()
        }
        val chipPx = (vh * 0.06f).coerceIn(16f, 36f)
        val hN = 2f * chipPx / vh
        val wN = 2f * chipPx * loadingW / CameraDetector.LABEL_H / vw
        val left = -wN / 2f
        val right = wN / 2f
        // A centred picture runs under the theme's bottom bar (Minimalist: ~65 px of 720): sit above it.
        val clear = maxOf(bottomPx + 8f, 96f * vh / 720f)
        val top = -qNy + 2f * clear / vh + hN
        val pulse = 0.55f + 0.35f * (0.5f + 0.5f * kotlin.math.sin(SystemClock.uptimeMillis() * (2f * Math.PI.toFloat() / 1400f)))
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        quad.position(0)
        quad.put(floatArrayOf(left, top, 0f, 0f, left, top - hN, 0f, 1f, right, top, 1f, 0f, right, top - hN, 1f, 1f))
        GLES20.glUseProgram(programLabel)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(programLabel, "uAlpha"), pulse)
        drawQuad(programLabel, GLES20.GL_TEXTURE_2D, loadingTex, identity)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    /**
     * The label chips ("pessoa 82%") at the top left of each box, in the current viewport
     * ([vw] x [vh]), mapped through the camera quad just drawn ([fillQuad]'s window).
     */
    private fun drawLabels(vw: Int, vh: Int) {
        if (!maskOn || labelTex == 0 || detItems.isEmpty()) return
        val (rx0, rx1) = cameraRegion(StreamProtocol.VARIANT_CAMERA)
        val sx = (rx1 - rx0) / CameraDetections.INPUT
        val sy = cameraH / CameraDetections.CONTENT_H
        val chipPx = (vh * 0.075f).coerceIn(18f, 44f)
        val hN = 2f * chipPx / vh
        val atlasH = (CameraDetector.LABEL_H * CameraDetections.MAX_DETS).toFloat()
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        for (item in detItems) {
            if (item.labelWidth <= 0 || item.alpha <= 0f) continue
            val tx1 = rx0 + item.x1 * sx
            val tx2 = rx0 + item.x2 * sx
            val ty1 = (item.y1 - CameraDetections.LETTERBOX_TOP) * sy
            val ty2 = (item.y2 - CameraDetections.LETTERBOX_TOP) * sy
            if (tx2 < qU0 || tx1 > qU1 || ty2 < qV0 || ty1 > qV1) continue // off this view's crop
            var x = -qNx + 2f * qNx * (tx1 - qU0) / (qU1 - qU0)
            val yBox = qNy - 2f * qNy * (ty1.coerceAtLeast(qV0) - qV0) / (qV1 - qV0)
            val wN = 2f * chipPx * item.labelWidth / CameraDetector.LABEL_H / vw
            // Above the box when there is room, else just inside its top.
            val top = if (yBox + hN <= qNy) yBox + hN else yBox
            x = x.coerceIn(-qNx, maxOf(-qNx, qNx - wN))
            val u1 = item.labelWidth.toFloat() / CameraDetector.LABEL_W
            val v0 = item.labelRow * CameraDetector.LABEL_H / atlasH
            val v1 = (item.labelRow + 1) * CameraDetector.LABEL_H / atlasH
            quad.position(0)
            quad.put(floatArrayOf(x, top, 0f, v0, x, top - hN, 0f, v1, x + wN, top, u1, v0, x + wN, top - hN, u1, v1))
            GLES20.glUseProgram(programLabel)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programLabel, "uAlpha"), item.alpha)
            drawQuad(programLabel, GLES20.GL_TEXTURE_2D, labelTex, identity)
        }
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    // ── Map (the GPU tee) ────────────────────────────────────────────────────

    /**
     * Creates the tee input: the SurfaceTexture AA's decoder writes into. Waits for the GL thread
     * (it must create the texture with the context current). Null if GL is not up. [onFrame] runs
     * on the GL thread for every decoded frame (the D3 host's stall watchdog reads it).
     */
    fun createMapInput(onFrame: () -> Unit): SurfaceTexture? {
        val result = AtomicReference<SurfaceTexture?>()
        val done = CountDownLatch(1)
        handler.post {
            try {
                if (!ready || !makeIdleCurrent()) return@post
                mapInput?.let { Log.w(TAG, "map input replaced while still open") }
                mapTex = newTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
                val st = SurfaceTexture(mapTex)
                st.setDefaultBufferSize(MAP_CODED_W, MAP_CODED_H)
                st.setOnFrameAvailableListener({ drainMap() }, handler)
                mapInput = st
                mapFrames = 0
                onMapFrame = onFrame
                result.set(st)
            } finally {
                done.countDown()
            }
        }
        done.await(2, TimeUnit.SECONDS)
        return result.get()
    }

    /** Releases a tee input on the GL thread; called by ClusterSurfaceOutput once every borrow closed. */
    fun releaseMapInput(st: SurfaceTexture, surface: Surface) {
        handler.post {
            if (mapInput === st) {
                mapInput = null
                onMapFrame = null
                mapFrames = 0
            }
            runCatching { surface.release() }
            runCatching { st.release() }
            if (mapTex != 0 && makeIdleCurrent()) {
                GLES20.glDeleteTextures(1, intArrayOf(mapTex), 0)
                mapTex = 0
            }
        }
    }

    /** A D3 cluster view's SurfaceTexture: from now on it is drawn on every map frame. */
    fun addLocalMapOutput(texture: SurfaceTexture) {
        handler.post {
            if (locals.containsKey(texture)) return@post
            // The decoder used to size this buffer itself; we are the producer now. Keep the coded
            // size, so AaClusterVideoHost.applyStreamTransform's crop maths still holds.
            texture.setDefaultBufferSize(MAP_CODED_W, MAP_CODED_H)
            val surface = Surface(texture)
            val local = Local(texture, surface)
            local.egl = windowSurface(surface)
            if (local.egl == EGL14.EGL_NO_SURFACE) {
                localEvent("add_failed", "ready" to ready, "egl" to "0x${Integer.toHexString(EGL14.eglGetError())}")
                runCatching { surface.release() }
                return@post
            }
            locals[texture] = local
            localEvent("added", "mapFrames" to mapFrames)
            if (mapFrames > 0) drawLocal(local)
        }
    }

    /** Stop drawing into [texture]; [then] runs afterwards (on the GL thread), so it may release it. */
    fun removeLocalMapOutput(texture: SurfaceTexture, then: Runnable) {
        handler.post {
            locals.remove(texture)?.let { dispose(it.egl, it.surface); it.egl = EGL14.EGL_NO_SURFACE }
            then.run()
        }
    }

    // ── CarPlay's map ────────────────────────────────────────────────────────

    fun setCarPlayMap(on: Boolean) {
        handler.post { cpActive = on }
    }

    /** The texture CarPlay's second decoder writes into. Null if GL is not up. */
    fun createCarPlayInput(width: Int, height: Int): SurfaceTexture? {
        val result = AtomicReference<SurfaceTexture?>()
        val done = CountDownLatch(1)
        handler.post {
            try {
                if (!ready || cpInput != null || !makeIdleCurrent()) return@post
                cpTex = newTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
                val st = SurfaceTexture(cpTex)
                st.setDefaultBufferSize(width, height)
                st.setOnFrameAvailableListener({ drainCarPlay(it) }, handler)
                cpInput = st
                cpFrames = 0
                cpW = width
                cpH = height
                result.set(st)
            } finally {
                done.countDown()
            }
        }
        done.await(2, TimeUnit.SECONDS)
        return result.get()
    }

    fun releaseCarPlayInput(st: SurfaceTexture, surface: Surface) {
        handler.post {
            runCatching { surface.release() }
            runCatching { st.release() }
            if (cpInput !== st) return@post
            cpInput = null
            cpFrames = 0
            if (cpTex != 0 && makeIdleCurrent()) GLES20.glDeleteTextures(1, intArrayOf(cpTex), 0)
            cpTex = 0
        }
    }

    private fun drainCarPlay(st: SurfaceTexture) {
        if (st !== cpInput || !ready || !makeIdleCurrent()) return
        try {
            st.updateTexImage()
            st.getTransformMatrix(cpMatrix)
        } catch (t: RuntimeException) {
            Log.w(TAG, "CarPlay map frame dropped", t)
            return
        }
        cpFrames++
        if (!cpActive) return
        for (out in outputs.values.toList()) {
            if (out.stream == StreamProtocol.STREAM_MAP) draw(out, force = false)
        }
    }

    private fun drainMap() {
        val st = mapInput ?: return
        if (!ready || !makeIdleCurrent()) return
        try {
            st.updateTexImage()
            st.getTransformMatrix(mapMatrix)
        } catch (t: RuntimeException) {
            Log.w(TAG, "map frame dropped", t)
            return
        }
        mapFrames++
        onMapFrame?.invoke()
        for (local in locals.values.toList()) drawLocal(local)
        if (cpActive) return
        for (out in outputs.values.toList()) {
            if (out.stream == StreamProtocol.STREAM_MAP) draw(out, force = false)
        }
    }

    private fun drawLocal(local: Local) {
        if (!EGL14.eglMakeCurrent(display, local.egl, local.egl, context)) {
            val error = "0x${Integer.toHexString(EGL14.eglGetError())}"
            locals.remove(local.texture)
            localEvent("lost", "egl" to error, "drawn" to local.drawn)
            dispose(local.egl, local.surface)
            local.egl = EGL14.EGL_NO_SURFACE
            return
        }
        EGL14.eglSwapInterval(display, 0)
        val (ow, oh) = surfaceSize(local.egl)
        GLES20.glViewport(0, 0, ow, oh)
        // The whole coded frame, 1:1: the view's own transform and clip do the rest, as before.
        fillQuad(0f, 0f, MAP_CODED_W.toFloat(), MAP_CODED_H.toFloat(),
            MAP_CODED_W.toFloat(), MAP_CODED_H.toFloat(), ow, oh, contain = false, flipV = true)
        drawQuad(programOes, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, mapTex, mapMatrix)
        if (!EGL14.eglSwapBuffers(display, local.egl)) {
            Log.w(TAG, "D3 map swap failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
        } else if (++local.drawn == 1L) {
            localEvent("first_frame")
        }
    }

    // ── Drawing ──────────────────────────────────────────────────────────────

    /** One subscriber output, one frame. */
    private fun draw(out: Output, force: Boolean) {
        // The switch is for hub widgets; the cluster's own output (not owned) stays.
        if (out.ownsSurface && !br.com.redesurftank.havalshisuku.diagnostics.PerfSwitches.widgets()) return
        val now = SystemClock.uptimeMillis()
        // A quarter of slack: frames do not arrive on the exact interval, and a strict test drops
        // every one that is a millisecond early - at a cap equal to the source rate (30 on 30)
        // that halves the rate, and at 15 on 30 it falls to 10 whenever the decoder jitters.
        if (!force && out.minIntervalMs > 0 && now - out.lastDrawAt < out.minIntervalMs - out.minIntervalMs / 4) return
        if (!EGL14.eglMakeCurrent(display, out.egl, out.egl, context)) {
            lose(out, "makeCurrent")
            return
        }
        // Never block this thread on a client that is slow to take its buffers.
        EGL14.eglSwapInterval(display, 0)
        val (ow, oh) = surfaceSize(out.egl)
        GLES20.glViewport(0, 0, ow, oh)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        if (out.stream == StreamProtocol.STREAM_CAMERA && out.variant == StreamProtocol.VARIANT_FULL) {
            drawCameraPanes(ow, oh, out.effects, out.softTopBottom)
        } else if (out.stream == StreamProtocol.STREAM_CAMERA && cameraSides &&
            out.variant == StreamProtocol.VARIANT_CAMERA
        ) {
            drawCameraSides(0, ow, ow, oh, out.effects)
        } else if (out.stream == StreamProtocol.STREAM_CAMERA) {
            val (x0, x1) = cameraRegion(out.variant)
            fillQuad(x0, 0f, x1, cameraH.toFloat(), cameraW.toFloat(), cameraH.toFloat(), ow, oh,
                contain = false, flipV = false)
            drawCameraQuad(out.effects)
            if (out.effects && out.variant != StreamProtocol.VARIANT_BIRDSEYE) drawDetectionOverlay(ow, oh, out.softTopBottom)
        } else if (cpActive) {
            // The phone draws the car at the centre of its safe area; a centred crop keeps it.
            fillQuad(0f, 0f, cpW.toFloat(), cpH.toFloat(), cpW.toFloat(), cpH.toFloat(), ow, oh,
                contain = false, flipV = true)
            drawQuad(programOes, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cpTex, cpMatrix)
        } else {
            // The band the phone actually draws, left of Google's guidance card, centred on the
            // vehicle (x≈785, see AaClusterVideoHost.VEHICLE_CENTER_SHIFT).
            fillQuad(0f, MAP_BAND_TOP.toFloat(), MAP_CARD_LEFT.toFloat(), (MAP_CODED_H - MAP_BAND_TOP).toFloat(),
                MAP_CODED_W.toFloat(), MAP_CODED_H.toFloat(), ow, oh, contain = false, flipV = true)
            drawQuad(programOes, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, mapTex, mapMatrix)
        }
        if (out.fadeWidth > 0) fadeEdge(out, ow, oh) else if (out.softLeft > 0) softenEdges(out, ow, oh)

        if (!EGL14.eglSwapBuffers(display, out.egl)) {
            lose(out, "swap")
            return
        }
        out.lastDrawAt = now
    }

    /**
     * "Both": the bird's-eye and the camera view side by side, each filling its own pane (cropped,
     * never stretched or letterboxed). The panes split the width in proportion to the two views'
     * own widths, so both get the same crop. The whole AVM screen letterboxed into a wide card left
     * black bars on both sides of a 3x1 (seen on the car 2026-11-24).
     */
    private fun drawCameraPanes(ow: Int, oh: Int, fx: Boolean, bottomPx: Int) {
        val (bx0, bx1) = cameraRegion(StreamProtocol.VARIANT_BIRDSEYE)
        val (cx0, cx1) = cameraRegion(StreamProtocol.VARIANT_CAMERA)
        val gap = maxOf(2, ow / 400)
        val left = (((ow - gap) * (bx1 - bx0)) / ((bx1 - bx0) + (cx1 - cx0))).toInt().coerceIn(1, ow - gap - 1)
        val h = cameraH.toFloat()
        val tw = cameraW.toFloat()
        GLES20.glViewport(0, 0, left, oh)
        fillQuad(bx0, 0f, bx1, h, tw, h, left, oh, contain = false, flipV = false)
        drawCameraQuad(fx)
        val right = ow - left - gap
        if (cameraSides) {
            drawCameraSides(left + gap, right, ow, oh, fx)
            return
        }
        GLES20.glViewport(left + gap, 0, right, oh)
        fillQuad(cx0, 0f, cx1, h, tw, h, right, oh, contain = false, flipV = false)
        drawCameraQuad(fx)
        if (fx) drawDetectionOverlay(right, oh, bottomPx)
        GLES20.glViewport(0, 0, ow, oh)
    }

    /** A quad over the whole viewport, uv (0,0) at its top left. */
    private fun wholeQuad() {
        quad.position(0)
        quad.put(floatArrayOf(-1f, 1f, 0f, 0f, -1f, -1f, 0f, 1f, 1f, 1f, 1f, 0f, 1f, -1f, 1f, 1f))
    }

    /** See [setFade]: scale the alpha by the soft-edge shape, put the insets under. */
    private fun softenEdges(out: Output, ow: Int, oh: Int) {
        wholeQuad()
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ZERO, GLES20.GL_SRC_ALPHA)
        GLES20.glUseProgram(programSoft)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(programSoft, "uSoft"),
            out.softLeft.toFloat() / ow, maxOf(1, out.softTopBottom).toFloat() / oh)
        drawQuad(programSoft, GLES20.GL_TEXTURE_2D, 0, identity)
        if (out.insetTex != 0) {
            GLES20.glBlendFunc(GLES20.GL_ONE_MINUS_DST_ALPHA, GLES20.GL_ONE)
            drawQuad(programInset, GLES20.GL_TEXTURE_2D, out.insetTex, identity)
        }
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    /** See [setFade]: ramp the alpha to 0, clear what is past it, put the insets under both. */
    private fun fadeEdge(out: Output, ow: Int, oh: Int) {
        val start = out.fadeStart.coerceIn(0, ow)
        val end = start + out.fadeWidth
        GLES20.glViewport(start, 0, out.fadeWidth, oh)
        wholeQuad()
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ZERO, GLES20.GL_SRC_ALPHA)
        drawQuad(programFade, GLES20.GL_TEXTURE_2D, 0, identity)
        if (end < ow) {
            GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
            GLES20.glScissor(end, 0, ow - end, oh)
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        }
        if (out.insetTex != 0 && start < ow) {
            GLES20.glViewport(start, 0, ow - start, oh)
            GLES20.glBlendFunc(GLES20.GL_ONE_MINUS_DST_ALPHA, GLES20.GL_ONE)
            drawQuad(programInset, GLES20.GL_TEXTURE_2D, out.insetTex, identity)
        }
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glViewport(0, 0, ow, oh)
    }

    private fun drawQuad(program: Int, target: Int, texture: Int, texMatrix: FloatArray) {
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(target, texture)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTex"), 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTexMatrix"), 1, false, texMatrix, 0)
        val aPos = GLES20.glGetAttribLocation(program, "aPos")
        val aUv = GLES20.glGetAttribLocation(program, "aUv")
        quad.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(aPos)
        quad.position(2)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(aUv)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    /**
     * The two flanks of the side-by-side view joined in the middle of the pane at [paneLeft],
     * [paneWidth] wide, at the pane's own scale: black stays where the strip's width was.
     */
    private fun drawCameraSides(paneLeft: Int, paneWidth: Int, ow: Int, oh: Int, fx: Boolean) {
        val (x0, x1) = cameraRegion(StreamProtocol.VARIANT_CAMERA)
        val source = (x1 - x0) * SIDE_VIEW_SHARE
        val width = (paneWidth * SIDE_VIEW_SHARE).toInt()
        val gap = maxOf(2, paneWidth / 400)
        val start = paneLeft + (paneWidth - 2 * width - gap) / 2
        val h = cameraH.toFloat()
        val tw = cameraW.toFloat()
        GLES20.glViewport(start, 0, width, oh)
        fillQuad(x0, 0f, x0 + source, h, tw, h, width, oh, contain = false, flipV = false)
        drawCameraQuad(fx)
        GLES20.glViewport(start + width + gap, 0, width, oh)
        fillQuad(x1 - source, 0f, x1, h, tw, h, width, oh, contain = false, flipV = false)
        drawCameraQuad(fx)
        GLES20.glViewport(0, 0, ow, oh)
    }

    private fun cameraRegion(variant: String): Pair<Float, Float> {
        // CameraFeedService.BIRDSEYE_W / CAMERA_X are in its 880-wide output; scale to whatever arrived.
        val k = cameraW / CameraFeedService.OUT_W.toFloat()
        return when (variant) {
            StreamProtocol.VARIANT_BIRDSEYE -> 0f to CameraFeedService.BIRDSEYE_W * k
            StreamProtocol.VARIANT_CAMERA -> CameraFeedService.CAMERA_X * k to cameraW.toFloat()
            else -> 0f to cameraW.toFloat()
        }
    }

    /**
     * Quad for the source rectangle (sx0,sy0)-(sx1,sy1) (pixels, top-left origin) of a texW x texH
     * texture into an ow x oh output. Cover crops the source to fill the output; contain
     * letterboxes the whole source. [flipV]: the texture's v runs bottom-up (a SurfaceTexture,
     * whose transform matrix expects GL convention); otherwise row 0 is the top (an upload).
     * Interleaved x, y, u, v.
     */
    private fun fillQuad(
        sx0: Float, sy0: Float, sx1: Float, sy1: Float,
        texW: Float, texH: Float, ow: Int, oh: Int, contain: Boolean, flipV: Boolean,
    ) {
        val sw = sx1 - sx0
        val sh = sy1 - sy0
        var ux0 = sx0
        var ux1 = sx1
        var vy0 = sy0
        var vy1 = sy1
        var nx = 1f
        var ny = 1f
        if (contain) {
            val scale = minOf(ow / sw, oh / sh)
            nx = sw * scale / ow
            ny = sh * scale / oh
        } else {
            val scale = maxOf(ow / sw, oh / sh)
            val vw = ow / scale
            val vh = oh / scale
            val cx = (sx0 + sx1) / 2f
            val cy = (sy0 + sy1) / 2f
            ux0 = cx - vw / 2f
            ux1 = cx + vw / 2f
            vy0 = cy - vh / 2f
            vy1 = cy + vh / 2f
        }
        qU0 = ux0
        qU1 = ux1
        qV0 = vy0
        qV1 = vy1
        qNx = nx
        qNy = ny
        val u0 = ux0 / texW
        val u1 = ux1 / texW
        val vTop = if (flipV) 1f - vy0 / texH else vy0 / texH
        val vBottom = if (flipV) 1f - vy1 / texH else vy1 / texH
        quad.position(0)
        quad.put(floatArrayOf(
            -nx, ny, u0, vTop,
            -nx, -ny, u0, vBottom,
            nx, ny, u1, vTop,
            nx, -ny, u1, vBottom,
        ))
    }

    private fun surfaceSize(egl: EGLSurface): Pair<Int, Int> {
        val size = IntArray(2)
        EGL14.eglQuerySurface(display, egl, EGL14.EGL_WIDTH, size, 0)
        EGL14.eglQuerySurface(display, egl, EGL14.EGL_HEIGHT, size, 1)
        return size[0].coerceAtLeast(1) to size[1].coerceAtLeast(1)
    }

    private fun windowSurface(surface: Surface): EGLSurface = try {
        if (!ready) EGL14.EGL_NO_SURFACE
        else EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
    } catch (t: RuntimeException) {
        Log.w(TAG, "surface rejected", t)
        EGL14.EGL_NO_SURFACE
    }

    private fun lose(out: Output, where: String) {
        Log.w(TAG, "output ${out.handle} (${out.stream}) lost at $where: 0x${Integer.toHexString(EGL14.eglGetError())}")
        outputs.remove(out.handle)
        dispose(out.egl, out.surface, out.ownsSurface)
        out.egl = EGL14.EGL_NO_SURFACE
        dropInset(out)
        onOutputLost(out.handle)
    }

    private fun dispose(egl: EGLSurface, surface: Surface, release: Boolean = true) {
        makeIdleCurrent()
        if (egl != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, egl)
        if (release) runCatching { surface.release() }
    }

    private fun makeIdleCurrent(): Boolean =
        EGL14.eglMakeCurrent(display, idleSurface, idleSurface, context)

    private fun newTexture(target: Int): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(target, ids[0])
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun initGl() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        EGL14.eglChooseConfig(display, intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        ), 0, configs, 0, 1, count, 0)
        config = checkNotNull(configs[0]) { "no EGL config" }
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        idleSurface = EGL14.eglCreatePbufferSurface(display, config,
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        check(makeIdleCurrent()) { "eglMakeCurrent" }
        val vs = "uniform mat4 uTexMatrix; attribute vec2 aPos; attribute vec2 aUv; varying vec2 vUv;" +
            "void main(){ gl_Position = vec4(aPos, 0.0, 1.0); vUv = (uTexMatrix * vec4(aUv, 0.0, 1.0)).xy; }"
        program2d = buildProgram(vs,
            "precision mediump float; uniform sampler2D uTex; varying vec2 vUv;" +
                "void main(){ gl_FragColor = vec4(texture2D(uTex, vUv).rgb, 1.0); }")
        program2dBgr = buildProgram(vs,
            "precision mediump float; uniform sampler2D uTex; varying vec2 vUv;" +
                "void main(){ gl_FragColor = vec4(texture2D(uTex, vUv).bgr, 1.0); }")
        programOes = buildProgram(vs,
            "#extension GL_OES_EGL_image_external : require\n" +
                "precision mediump float; uniform samplerExternalOES uTex; varying vec2 vUv;" +
                "void main(){ gl_FragColor = vec4(texture2D(uTex, vUv).rgb, 1.0); }")
        programOesBgr = buildProgram(vs,
            "#extension GL_OES_EGL_image_external : require\n" +
                "precision mediump float; uniform samplerExternalOES uTex; varying vec2 vUv;" +
                "void main(){ gl_FragColor = vec4(texture2D(uTex, vUv).bgr, 1.0); }")
        programFade = buildProgram(vs,
            "precision mediump float; varying vec2 vUv;" +
                "void main(){ gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0 - vUv.x); }")
        // The left ramp is the themes' .mask-panel gradient (quadratic to .588 at 57%, then
        // straight to 1), read from the clear end.
        programSoft = buildProgram(vs,
            "precision mediump float; uniform vec2 uSoft; varying vec2 vUv;" +
                "void main(){ float t = clamp(vUv.x / uSoft.x, 0.0, 1.0); float q = t / 0.5725;" +
                "float a = t < 0.5725 ? 0.588 * q * q : mix(0.588, 1.0, (t - 0.5725) / 0.4275);" +
                "a *= clamp(min(vUv.y, 1.0 - vUv.y) / uSoft.y, 0.0, 1.0);" +
                "gl_FragColor = vec4(0.0, 0.0, 0.0, a); }")
        programInset = buildProgram(vs,
            "precision mediump float; uniform sampler2D uTex; varying vec2 vUv;" +
                "void main(){ gl_FragColor = texture2D(uTex, vUv); }")
        for (kind in 0..2) {
            camFx[kind] = buildProgram(vs, cameraFs(kind, fxBody()))
            camSci1[kind] = buildProgram(vs, cameraFs(kind,
                "uniform sampler2D uVeil; uniform vec2 uTexel;" + DEBLOOM_FN + CameraSci.pass1Glsl()))
            camLuma[kind] = buildProgram(vs, cameraFs(kind,
                // r: luma (curves), g: darkest channel (de-bloom veil, [CameraVeil]).
                "void main(){ vec3 c = cam(); float y = dot(c, vec3(0.299, 0.587, 0.114));" +
                    " gl_FragColor = vec4(y, min(c.r, min(c.g, c.b)), y, 1.0); }"))
            // The detector's input is ~3.3x smaller than the camera: one bilinear tap per pixel
            // aliases, which cost a dark SUV 0.44 -> 0.32 (car, 2026-12-10). Four taps spread
            // over the pixel average ~16 source texels.
            camDet[kind] = buildProgram(vs, cameraFs(kind,
                "uniform vec2 uStep; void main(){ gl_FragColor = vec4(0.25 * (camAt(vUv - uStep) +" +
                    " camAt(vUv + uStep) + camAt(vUv + vec2(uStep.x, -uStep.y)) + camAt(vUv + vec2(-uStep.x, uStep.y))), 1.0); }"))
        }
        programLabel = buildProgram(vs,
            "precision mediump float; uniform sampler2D uTex; uniform float uAlpha; varying vec2 vUv;" +
                "void main(){ gl_FragColor = texture2D(uTex, vUv) * uAlpha; }")
        CameraVisionSettings.start()
        Log.w(TAG, "GL ready: EGL ${version[0]}.${version[1]}")
    }

    /** A camera fragment shader for source [kind]: `cam()` is the pixel, `camAt(uv)` any, in RGB. */
    private fun cameraFs(kind: Int, body: String): String {
        val oes = kind == KIND_OES_BGR
        return (if (oes) "#extension GL_OES_EGL_image_external : require\n" else "") +
            "precision highp float; uniform ${if (oes) "samplerExternalOES" else "sampler2D"} uTex; varying vec2 vUv;" +
            "vec3 camAt(vec2 p){ return texture2D(uTex, p).${if (kind == KIND_2D_RGBA) "rgb" else "bgr"}; }" +
            "vec3 cam(){ return camAt(vUv); }" + body
    }

    private fun buildProgram(vs: String, fs: String): Int {
        fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "shader: " + GLES20.glGetShaderInfoLog(s) }
            return s
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "program: " + GLES20.glGetProgramInfoLog(p) }
        return p
    }

    companion object {
        // WARN: this head unit drops Log.i/Log.d (persist.log.tag=WARN).
        private const val TAG = "ImpulseStreamsGl"
        /** AaClusterProtocol: the coded CLUSTER video is 1920x1080, the phone draws the middle 720. */
        const val MAP_CODED_W = 1920
        const val MAP_CODED_H = 1080
        /** Each flank's share of the side-by-side view: 452 of its 1056 columns (measured 2026-12-12). */
        private const val SIDE_VIEW_SHARE = 452f / 1056f
        const val MAP_BAND_TOP = 180
        /** Google's guidance card sits right of here (AaClusterVideoHost: x≈1570-1910). */
        const val MAP_CARD_LEFT = 1570

        private const val KIND_OES_BGR = 0
        private const val KIND_2D_BGR = 1
        private const val KIND_2D_RGBA = 2
        /** Curves refresh: ~3 Hz, smoothed (~1 s to settle) so the picture never pumps. */
        private const val LUMA_INTERVAL_MS = 300L
        private const val CURVE_SMOOTHING = 0.3f
        /** Gain on fine detail (real edges), and how far past its neighbours a pixel may go. */
        private const val SHARPEN = "3.5"
        private const val OVERSHOOT_DAY = "0.10"
        private const val OVERSHOOT_NIGHT = "0.10"
        /** Extra contrast in fine detail: the difference to a ~2 px blur (8 taps), added this much. */
        private const val LOCAL_CONTRAST = "0.4"

        /**
         * The camera with effects. Enhancer, day and night: noise reduction and sharpening
         * ([CLEAN_FN]), then the veil taken out ([CameraVeil]: lamp glow at night, a little haze by
         * day, with [dayGamma] keeping the brightness). At night SCI's illumination ([CameraSci],
         * pass 1 in [updateSci]) is mixed in by [night]; until SCI's first pass exists, the luma
         * goes through the four nearest tiles' curves ([CameraToneCurves]). All applied as one gain
         * so colour stays.
         * Detector: inside the mask (rear crop -> letterboxed 320 input), brighten and tint, plus an
         * outline from the mask's gradient.
         */
        /**
         * Noise reduction and sharpening in one step, 13 taps. Luma: the difference to a 3x3 blur is
         * shrunk when it is small (grain) and grown when it is large (an edge), then held within the
         * four neighbours' range plus a small overshoot, so edges get no halo. Colour: averaged over
         * the taps of similar brightness, which takes colour noise out without smearing edges.
         */
        private val CLEAN_FN: String = run {
            val ring = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
            val diag = listOf(1 to 1, -1 to 1, 1 to -1, -1 to -1)
            val far = listOf(3 to 1, -3 to -1, -1 to 3, 1 to -3)
            val taps = (ring + diag + far).mapIndexed { i, (dx, dy) ->
                "q = camAt(p + vec2($dx.0, $dy.0) * uTexel); l = luma(q); d = (l - y) * k; w = exp(-d * d);" +
                    " acc += w * (q - l); sum += w;" +
                    (if (i < 4) " blur += 2.0 * l; lo = min(lo, l); hi = max(hi, l);" else "") +
                    (if (i in 4..7) " blur += l;" else "")
            }.joinToString("")
            "vec3 clean(vec2 p, vec3 c, float y){ vec3 q; float l; float d; float w;" +
                " vec3 acc = c - y; float sum = 1.0; float blur = 4.0 * y; float lo = y; float hi = y;" +
                " float k = 1.0 / mix(0.04, 0.08, uNight);" + taps +
                " blur *= 0.0625; d = y - blur; float core = mix(0.006, 0.012, uNight);" +
                " float g = mix(mix(0.8, 0.35, uNight), 1.0 + $SHARPEN, smoothstep(core * 0.5, core * 1.5, abs(d)));" +
                " float over = mix($OVERSHOOT_DAY, $OVERSHOOT_NIGHT, uNight);" +
                " float ys = clamp(blur + d * g, lo - over, hi + over);" +
                " float wide = 0.0;" +
                listOf(2.5f to 0f, -2.5f to 0f, 0f to 2.5f, 0f to -2.5f, 1.8f to 1.8f, -1.8f to 1.8f, 1.8f to -1.8f, -1.8f to -1.8f)
                    .joinToString("") { (dx, dy) -> " wide += luma(camAt(p + vec2($dx, $dy) * uTexel));" } +
                " ys += $LOCAL_CONTRAST * (ys - (0.4 * blur + 0.075 * wide));" +
                " return clamp(ys + mix(c - y, acc / sum, mix(0.5, 1.0, uNight)), 0.0, 1.0); }"
        }

        /** The de-bloomed pixel at p (no sharpening): SCI's input. Needs uVeil. */
        private const val DEBLOOM_FN =
            "float luma(vec3 c){ return dot(c, vec3(0.299, 0.587, 0.114)); }" +
                "vec3 deb(vec2 p){ vec3 c = camAt(p); float y = luma(c); float v = texture2D(uVeil, p).r;" +
                " float yd = clamp((y - v) / max(1.0 - v, 0.05), 0.0, 1.0);" +
                " return clamp(c * (yd / max(y, 0.004)), 0.0, 1.0); }"

        private fun fxBody() =
            "uniform sampler2D uLut; uniform sampler2D uMask; uniform sampler2D uVeil; uniform vec2 uTexel;" +
                " uniform sampler2D uF1; uniform float uSci; uniform float uNight; uniform float uGamma;" +
                " uniform float uEnh; uniform float uMaskOn; uniform vec3 uRear;" +
                "float tone(vec2 t, float y){ return texture2D(uLut, vec2((y * 63.0 + 0.5) / 64.0, (t.y * 10.0 + t.x + 0.5) / 40.0)).r; }" +
                "float luma(vec3 c){ return dot(c, vec3(0.299, 0.587, 0.114)); }" +
                CLEAN_FN + CameraSci.pass2Glsl() +
                "void main(){ vec3 c = cam();" +
                " if (uEnh > 0.5) {" +
                "  c = clean(vUv, c, luma(c)); float y = max(luma(c), 0.004);" +
                // The veil out of the luma ([CameraVeil]).
                "  float v = texture2D(uVeil, vUv).r;" +
                "  float yd = clamp((y - v) / max(1.0 - v, 0.05), 0.0, 1.0);" +
                "  float day = pow(max(yd, 0.0001), uGamma) / y;" +
                // Night: SCI's illumination on the de-bloomed pixel, used as a luma gain (colour stays).
                "  if (uSci > 0.5) {" +
                "   vec3 bc = clamp(c * (yd / y), 0.0, 1.0);" +
                "   vec3 r = clamp(bc / sciIllum(vUv, bc), 0.0, 1.0);" +
                // Shadows never end up darker than the camera's own picture (owner 2026-12-12: too dark in low
                // light); the de-bloom keeps working where it matters, in the brighter glow.
                "   float gn = luma(r) / y; gn = max(gn, mix(1.0, gn, smoothstep(0.25, 0.5, y)));" +
                "   c = clamp(c * mix(day, gn, uNight), 0.0, 1.0);" +
                "  } else if (uNight <= 0.0) {" +
                "   c = clamp(c * day, 0.0, 1.0);" +
                "  } else {" +
                "  vec2 f = clamp(vUv * vec2(10.0, 4.0) - 0.5, vec2(0.0), vec2(9.0, 3.0));" +
                "  vec2 i0 = floor(f); vec2 w = f - i0; vec2 i1 = min(i0 + 1.0, vec2(9.0, 3.0));" +
                "  float a = mix(tone(i0, yd), tone(vec2(i1.x, i0.y), yd), w.x);" +
                "  float b = mix(tone(vec2(i0.x, i1.y), yd), tone(i1, yd), w.x);" +
                "  c = clamp(c * (mix(a, b, w.y) / y), 0.0, 1.0);" +
                "  }" +
                " }" +
                " if (uMaskOn > 0.5 && vUv.x >= uRear.x) {" +
                "  vec2 m = vec2((vUv.x - uRear.x) / (1.0 - uRear.x), uRear.y + vUv.y * uRear.z);" +
                "  float d = 1.0 / ${CameraDetections.MASK}.0;" +
                "  vec4 k = texture2D(uMask, m);" +
                // rgb = tint x fade, and 0 just outside the object: take the neighbours' too.
                "  vec3 t = max(max(k.rgb, texture2D(uMask, m - vec2(d, 0.0)).rgb), max(texture2D(uMask, m + vec2(d, 0.0)).rgb," +
                "   max(texture2D(uMask, m - vec2(0.0, d)).rgb, texture2D(uMask, m + vec2(0.0, d)).rgb)));" +
                "  float f = max(t.r, max(t.g, t.b));" +
                "  vec3 tint = t / max(f, 0.004);" +
                "  float a = smoothstep(0.35, 0.65, k.a) * f;" +
                // A thin line where a crosses 0.5 (the model's edge): a few px on the cluster.
                "  float e = (1.0 - smoothstep(0.0, 0.2, abs(k.a - 0.5))) * f;" +
                "  c = mix(c, min(c * 1.35 + 0.06, vec3(1.0)), a * 0.8);" +
                "  c = mix(c, tint, a * 0.14 + e * 0.9);" +
                " }" +
                " gl_FragColor = vec4(c, 1.0); }"
    }
}
