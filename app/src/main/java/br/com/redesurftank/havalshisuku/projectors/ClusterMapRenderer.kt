package br.com.redesurftank.havalshisuku.projectors

import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Draws a projection's cluster map into a SurfaceView on its own GL thread: CarPlay's
 * ([CarPlayClusterVideoHost], its decoder writes into [inputSurface]) and Android Auto's in tee mode
 * ([AaClusterVideoHost], the GPU tee draws into [inputTexture]). Each host has its own instance.
 *
 * Why: drawn through a TextureView, every map frame redrew the whole projector window (RenderThread plus
 * the GPU driver, about 5 % of a core with the map on; measured on the car 2026-12-02). A SurfaceView is
 * composed by SurfaceFlinger on its own, so a new map frame costs one quad drawn here and nothing in the
 * window. The window's look stays: Android Auto's dark side fades, the edge fade at the car's native card
 * and the fade-in are done in the shader; the surface is the size of the map window, so the masks outside
 * it are untouched.
 *
 * The decoder writes into [inputSurface] for the renderer's whole life, whether or not the view exists.
 *
 * The turn-by-turn card's frost is drawn here too ([setFrost]): each new map frame is also drawn at 1/8 size
 * into a small texture, and inside the card's rounded rectangle the shader shows a blur of it instead of the
 * map. No pixels leave the GPU and the projector window is never redrawn for it (the frost used to read the
 * small frame back and redraw an ImageView 5 times a second, about 5 % of a core; measured 2026-12-03).
 *
 * The car's own card ([setCard]): the map turns transparent where the card is, in this shader, with the
 * surface unchanged. Resizing the window for it reallocated its buffers and cut in one frame. The same frame
 * also goes to a second surface on display 1 behind the card ([setUnder]).
 * [snapshotInto] still reads the small frame back, for callers that want the pixels.
 */
internal class ClusterMapRenderer(
    /** Thread name and log tag. */
    private val name: String,
    private val supportsSideFrost: Boolean = false,
    /** Panel x where the phone draws its own turn card into the map; display 1's map is black from there. */
    private val chromeLeft: Int = PANEL_W,
    private val onError: (String) -> Unit
) {
    private val thread = HandlerThread(name).apply { start() }
    private val gl = Handler(thread.looper)

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var idle: EGLSurface = EGL14.EGL_NO_SURFACE
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var texture = 0
    private var input: SurfaceTexture? = null
    @Volatile var inputSurface: Surface? = null
        private set
    /** The input itself, for a producer that makes its own Surface (Android Auto's GPU tee). */
    val inputTexture: SurfaceTexture? get() = input
    private val matrix = FloatArray(16)
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(4 * 4 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var hasFrame = false
    /** Input frames taken so far; the hosts use it to prove frames arrive. */
    @Volatile var frames = 0L
        private set
    /** GL errors after a draw, reported (onError) at most 3 times. GL thread. */
    private var drawErrors = 0

    // GL thread.
    private var output = Rect()
    /** Where the whole input frame lands on the panel (CarPlay: the panel itself). */
    private var source = RectF(0f, 0f, PANEL_W.toFloat(), PANEL_H.toFloat())
    private var outputWidth = 0
    private var outputHeight = 0
    private var leftFade = true
    private var rightFade = true
    /** Panel x where the map has faded out for the car's card, -1 when no card is up. */
    private var edge = -1
    /** How far the map has made room for the card, 0..1. */
    private var open = 0f
    private var openFrom = 0f
    private var openTo = 0f
    private var openStartMs = 0L
    private var openMs = 0L

    // The second output, behind the car's card on display 1.
    private var under: EGLSurface = EGL14.EGL_NO_SURFACE
    private var underRect = Rect()
    private var underWidth = 0
    private var underHeight = 0
    private var underProgram = 0
    private var alpha = 0f
    private var alphaFrom = 0f
    private var alphaTo = 0f
    private var alphaStartMs = 0L
    private var onFaded: (() -> Unit)? = null

    // Frost snapshot: drawn small into a framebuffer and read back on request.
    private var snapshotFbo = 0
    private var snapshotTex = 0
    private val snapshotPixels = ByteBuffer.allocateDirect(SNAPSHOT_W * SNAPSHOT_H * 4).order(ByteOrder.nativeOrder())
    private val snapshotLock = Any()
    private var snapshotReady = false
    private var snapshotPending = false
    /** The small texture holds the current frame. GL thread. */
    private var smallFresh = false

    // Card frost, panel pixels; null when off. GL thread.
    private var frostRect: RectF? = null
    private var frostRadius = 0f
    private var frostSlant: FloatArray? = null
    private var sideFrost = false
    private var routeFrost = false
    private var softSides = false

    // The theme's insets under the card-edge fade band (MapInsetFade), panel pixels. GL thread.
    private var insetTex = 0
    private var insetRect: Rect? = null

    private val animate = object : Runnable {
        override fun run() {
            val fading = stepAlpha()
            val opening = stepOpen()
            if (!fading && !opening) return
            draw()
            gl.postDelayed(this, 16)
        }
    }

    /** Sets up EGL and the input. False when the GPU refused: nothing else may be called then. */
    fun start(): Boolean {
        val done = CountDownLatch(1)
        var ok = false
        gl.post {
            ok = runCatching { setup() }.onFailure { Log.e(name, "GL setup failed", it) }.getOrDefault(false)
            done.countDown()
        }
        done.await(3, TimeUnit.SECONDS)
        return ok
    }

    /** The map window in panel pixels and the surface that shows it; null when the view is gone. */
    fun setOutput(surface: Surface?, rect: Rect) {
        val done = CountDownLatch(1)
        gl.post {
            runCatching { applyOutput(surface, rect) }.onFailure {
                Log.e(name, "output failed", it)
                onError("output: $it")
            }
            done.countDown()
        }
        // A destroyed surface must not be used after the view's callback returns.
        done.await(1, TimeUnit.SECONDS)
    }

    /** The panel rectangle the whole input frame covers (crop and shift). Any thread. */
    fun setSource(rect: RectF) {
        val next = RectF(rect)
        gl.post {
            if (next == source) return@post
            source = next
            smallFresh = false
            draw()
        }
    }

    fun setLook(leftFade: Boolean, rightFade: Boolean) {
        gl.post {
            this.leftFade = leftFade
            this.rightFade = rightFade
            draw()
        }
    }

    /**
     * Makes room for the car's card: the map fades out over the last CARD_SOFT_WIDTH px before [edge] and
     * is transparent right of it. -1 brings the map back. Off screen it applies at once. Any thread.
     */
    fun setCard(edge: Int) {
        gl.post {
            val target = if (edge >= 0) 1f else 0f
            if (edge >= 0) this.edge = edge
            if (target == openTo) {
                if (openStartMs == 0L) draw()
                return@post
            }
            openFrom = open
            openTo = target
            openMs = if (window == EGL14.EGL_NO_SURFACE || !hasFrame || alpha == 0f) 0 else CARD_FADE_MS
            openStartMs = SystemClock.uptimeMillis()
            // Behind first: what the opening uncovers is already there when it starts.
            if (target > 0f) runCatching { drawUnder() }
            gl.removeCallbacks(animate)
            gl.post(animate)
        }
    }

    /** The surface behind the car's card and the part of the panel it covers; null when it is gone. */
    fun setUnder(surface: Surface?, rect: Rect) {
        val done = CountDownLatch(1)
        gl.post {
            runCatching { applyUnder(surface, Rect(rect)) }.onFailure { onError("under: $it") }
            done.countDown()
        }
        // As in setOutput: a destroyed surface must not be used after the view's callback returns.
        done.await(1, TimeUnit.SECONDS)
    }

    /**
     * Draws [insets] (the theme's native masks, captured over [rect] in panel pixels) under the map's
     * card-edge fade, so the map fades into them instead of into the car's own cluster. Null stops.
     * Takes ownership of the bitmap. Any thread.
     */
    fun setInset(insets: Bitmap?, rect: Rect?) {
        gl.post {
            if (insets == null || rect == null) {
                // While the card closes its insets still cover the car's gauges; stepOpen drops them.
                if (rect != null || open == 0f) insetRect = null
            } else if (EGL14.eglMakeCurrent(display, idle, idle, context)) {
                if (insetTex == 0) {
                    insetTex = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
                }
                GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, insetTex)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, insets, 0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                insetRect = Rect(rect)
            }
            insets?.recycle()
            draw()
        }
    }

    /** Fades the map to [target] (0..1) over [durationMs]; [then] runs on the GL thread when done. */
    fun fadeTo(target: Float, durationMs: Long, then: (() -> Unit)? = null) {
        gl.post {
            alphaFrom = alpha
            alphaTo = target
            alphaStartMs = SystemClock.uptimeMillis()
            onFaded = then
            gl.removeCallbacks(animate)
            if (durationMs <= 0) {
                alpha = target
                alphaStartMs = 0
                draw()
                onFaded?.let { onFaded = null; it() }
                // The card's opening shares this callback; keep it moving.
                if (openStartMs != 0L) gl.post(animate)
            } else {
                fadeMs = durationMs
                gl.post(animate)
            }
        }
    }
    private var fadeMs = 300L

    // Optional AA treatment, independent of the TBT rectangle and its alpha.
    fun setSideFrost(enabled: Boolean, route: Boolean = false) {
        if (!supportsSideFrost) return
        gl.post {
            if (sideFrost == enabled && routeFrost == route) return@post
            routeFrost = route
            sideFrost = enabled
            if (enabled && !smallFresh) runCatching { renderSmall() }
            draw()
        }
    }

    /**
     * The map goes on, blurred, to both edges of the panel instead of fading to black. The stream itself has
     * nothing left of [AaClusterVideoHost.VEHICLE_CENTER_SHIFT] and Google's turn card near the right edge, so
     * both ends are the map beside them, mirrored and blurred. Android Auto only.
     */
    fun setSoftSides(enabled: Boolean) {
        if (!supportsSideFrost) return
        gl.post {
            if (softSides == enabled) return@post
            softSides = enabled
            if (enabled && !smallFresh) runCatching { renderSmall() }
            draw()
        }
    }

    /** Frosts the card at [rect] (panel pixels, corner [radius], leaning sides [slant]) or stops when null. Any thread. */
    fun setFrost(rect: RectF?, radius: Float, slant: FloatArray? = null) {
        val next = rect?.let { RectF(it) }
        gl.post {
            if (next == frostRect && radius == frostRadius && slant.contentEquals(frostSlant)) return@post
            val wasOff = frostRect == null
            frostRect = next
            frostRadius = radius
            frostSlant = slant
            if (next != null && wasOff && !smallFresh) runCatching { renderSmall() }
            draw()
        }
    }

    /**
     * Copies the latest small frame (SNAPSHOT_W x SNAPSHOT_H) into [bitmap] and asks for a fresh one.
     * False until a first one exists. Any thread.
     */
    fun snapshotInto(bitmap: Bitmap): Boolean {
        if (bitmap.width != SNAPSHOT_W || bitmap.height != SNAPSHOT_H) return false
        val copied = synchronized(snapshotLock) {
            if (!snapshotReady) false else {
                snapshotPixels.rewind()
                bitmap.copyPixelsFromBuffer(snapshotPixels)
                true
            }
        }
        if (!snapshotPending) {
            snapshotPending = true
            gl.post { snapshotPending = false; runCatching { snapshot() } }
        }
        return copied
    }

    fun release() {
        gl.post {
            runCatching {
                applyOutput(null, Rect())
                applyUnder(null, Rect())
                if (underProgram != 0) GLES20.glDeleteProgram(underProgram)
                input?.release()
                inputSurface?.release()
                if (program != 0) GLES20.glDeleteProgram(program)
                if (texture != 0) GLES20.glDeleteTextures(1, intArrayOf(texture), 0)
                if (snapshotTex != 0) GLES20.glDeleteTextures(1, intArrayOf(snapshotTex), 0)
                if (insetTex != 0) GLES20.glDeleteTextures(1, intArrayOf(insetTex), 0)
                if (snapshotFbo != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(snapshotFbo), 0)
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (idle != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, idle)
                EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
            inputSurface = null
            thread.quitSafely()
        }
    }

    // ---- GL thread ------------------------------------------------------------------------------

    private fun setup(): Boolean {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false
        val attributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) || count[0] == 0) return false
        config = configs[0]
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        if (context == EGL14.EGL_NO_CONTEXT) return false
        idle = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        if (!EGL14.eglMakeCurrent(display, idle, idle, context)) return false
        program = buildProgram()
        if (program == 0) return false

        texture = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val st = SurfaceTexture(texture)
        st.setDefaultBufferSize(PANEL_W, PANEL_H)
        st.setOnFrameAvailableListener({ onFrame(it) }, gl)
        input = st
        inputSurface = Surface(st)

        snapshotTex = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, snapshotTex)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, SNAPSHOT_W, SNAPSHOT_H, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        snapshotFbo = IntArray(1).also { GLES20.glGenFramebuffers(1, it, 0) }[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, snapshotFbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, snapshotTex, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        return true
    }

    private fun applyOutput(surface: Surface?, rect: Rect) {
        if (window != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(display, idle, idle, context)
            EGL14.eglDestroySurface(display, window)
            window = EGL14.EGL_NO_SURFACE
        }
        output = Rect(rect)
        if (surface == null || !surface.isValid || rect.isEmpty) return
        window = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        if (window == EGL14.EGL_NO_SURFACE) {
            onError("window surface: 0x${Integer.toHexString(EGL14.eglGetError())}")
            return
        }
        val size = IntArray(1)
        EGL14.eglQuerySurface(display, window, EGL14.EGL_WIDTH, size, 0)
        outputWidth = size[0]
        EGL14.eglQuerySurface(display, window, EGL14.EGL_HEIGHT, size, 0)
        outputHeight = size[0]
        draw()
    }

    private fun onFrame(st: SurfaceTexture) {
        if (st !== input) return
        if (!EGL14.eglMakeCurrent(display, idle, idle, context)) return
        try {
            st.updateTexImage()
            st.getTransformMatrix(matrix)
            hasFrame = true
            smallFresh = false
            frames++
        } catch (failure: RuntimeException) {
            Log.w(name, "frame dropped", failure)
            return
        }
        if (frostRect != null || sideFrost || softSides) runCatching { renderSmall() }
        if (openTo > 0f || open > 0f) runCatching { drawUnder() }
        draw()
    }

    private fun applyUnder(surface: Surface?, rect: Rect) {
        if (under != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(display, idle, idle, context)
            EGL14.eglDestroySurface(display, under)
            under = EGL14.EGL_NO_SURFACE
        }
        if (surface == null || !surface.isValid || rect.isEmpty) return
        if (underProgram == 0) underProgram = buildUnderProgram()
        if (underProgram == 0) return
        val created = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        if (created == EGL14.EGL_NO_SURFACE) {
            onError("under surface: 0x${Integer.toHexString(EGL14.eglGetError())}")
            return
        }
        under = created
        underRect = rect
        val size = IntArray(1)
        EGL14.eglQuerySurface(display, under, EGL14.EGL_WIDTH, size, 0)
        underWidth = size[0]
        EGL14.eglQuerySurface(display, under, EGL14.EGL_HEIGHT, size, 0)
        underHeight = size[0]
        // Its display must never hold back the map's frames on display 3.
        if (EGL14.eglMakeCurrent(display, under, under, context)) EGL14.eglSwapInterval(display, 0)
        drawUnder()
    }

    /**
     * The map behind the car's card: the same frame, as sharp as on display 3 (owner, 2026-12-22), and every
     * frame, so the two never part while the map moves. The 1/8 frame only tells the shade how bright it is.
     */
    private fun drawUnder() {
        if (under == EGL14.EGL_NO_SURFACE) return
        if (hasFrame && !smallFresh) renderSmall()
        if (!EGL14.eglMakeCurrent(display, under, under, context)) return
        GLES20.glViewport(0, 0, underWidth, underHeight)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (smallFresh) {
            val r = underRect
            GLES20.glUseProgram(underProgram)
            quad.clear()
            quad.put(floatArrayOf(
                -1f, -1f, r.left.toFloat(), r.bottom.toFloat(),
                1f, -1f, r.right.toFloat(), r.bottom.toFloat(),
                -1f, 1f, r.left.toFloat(), r.top.toFloat(),
                1f, 1f, r.right.toFloat(), r.top.toFloat()
            ))
            val position = GLES20.glGetAttribLocation(underProgram, "aPos")
            val panel = GLES20.glGetAttribLocation(underProgram, "aPanel")
            quad.position(0)
            GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(position)
            quad.position(2)
            GLES20.glVertexAttribPointer(panel, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(panel)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(underProgram, "uTex"), 1, false, matrix, 0)
            GLES20.glUniform4f(GLES20.glGetUniformLocation(underProgram, "uSrc"), source.left, source.top, source.width(), source.height())
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, snapshotTex)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(underProgram, "uSmall"), 1)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(underProgram, "uSampler"), 0)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            // Unit 1 must be free again: the small texture is the target of the next small pass.
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glDisableVertexAttribArray(position)
            GLES20.glDisableVertexAttribArray(panel)
        }
        if (!EGL14.eglSwapBuffers(display, under)) {
            // Only the backdrop is lost: the map on display 3 carries on without it.
            onError("under swap: 0x${Integer.toHexString(EGL14.eglGetError())}")
            applyUnder(null, Rect())
        }
    }

    /** True while the card's opening is still moving. */
    private fun stepOpen(): Boolean {
        if (openStartMs == 0L) return false
        val t = if (openMs <= 0) 1f else
            ((SystemClock.uptimeMillis() - openStartMs).toFloat() / openMs).coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        open = openFrom + (openTo - openFrom) * eased
        if (t < 1f) return true
        openStartMs = 0
        if (openTo == 0f) {
            edge = -1
            insetRect = null
        }
        draw()
        return false
    }

    /** True while the fade is still running. */
    private fun stepAlpha(): Boolean {
        if (alphaStartMs == 0L) return false
        val t = ((SystemClock.uptimeMillis() - alphaStartMs).toFloat() / fadeMs).coerceIn(0f, 1f)
        alpha = alphaFrom + (alphaTo - alphaFrom) * t
        if (t >= 1f) {
            alphaStartMs = 0
            draw()
            onFaded?.let { onFaded = null; it() }
            return false
        }
        return true
    }

    private fun draw() {
        if (window == EGL14.EGL_NO_SURFACE || !hasFrame) {
            if (window != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(display, window, window, context)) {
                GLES20.glClearColor(0f, 0f, 0f, 0f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                EGL14.eglSwapBuffers(display, window)
            }
            return
        }
        if (!EGL14.eglMakeCurrent(display, window, window, context)) return
        GLES20.glViewport(0, 0, outputWidth, outputHeight)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        drawQuad(output, flip = false, leftFade, rightFade, edge, alpha, frostRect)
        if (!EGL14.eglSwapBuffers(display, window)) onError("swap: 0x${Integer.toHexString(EGL14.eglGetError())}")
    }

    /** The current frame at 1/8 size into the small texture, panel top row first. Leaves the idle surface current. */
    private fun renderSmall() {
        if (!hasFrame || !EGL14.eglMakeCurrent(display, idle, idle, context)) return
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, snapshotFbo)
        GLES20.glViewport(0, 0, SNAPSHOT_W, SNAPSHOT_H)
        drawQuad(Rect(0, 0, PANEL_W, PANEL_H), flip = true, left = false, right = false, edgeX = -1, a = 1f, frost = null)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        smallFresh = true
    }

    private fun snapshot() {
        if (!hasFrame) return
        if (!smallFresh) renderSmall()
        if (!smallFresh || !EGL14.eglMakeCurrent(display, idle, idle, context)) return
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, snapshotFbo)
        synchronized(snapshotLock) {
            snapshotPixels.rewind()
            GLES20.glReadPixels(0, 0, SNAPSHOT_W, SNAPSHOT_H, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, snapshotPixels)
            snapshotReady = true
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    /**
     * One quad over the viewport showing [rect] of the panel. [flip] writes the panel's top row first, so
     * a glReadPixels of the result is top-down like a Bitmap.
     */
    private fun drawQuad(rect: Rect, flip: Boolean, left: Boolean, right: Boolean, edgeX: Int, a: Float, frost: RectF?) {
        GLES20.glUseProgram(program)
        val top = if (flip) -1f else 1f
        val bottom = -top
        // x, y (clip space), panel x, panel y
        quad.clear()
        quad.put(floatArrayOf(
            -1f, bottom, rect.left.toFloat(), rect.bottom.toFloat(),
            1f, bottom, rect.right.toFloat(), rect.bottom.toFloat(),
            -1f, top, rect.left.toFloat(), rect.top.toFloat(),
            1f, top, rect.right.toFloat(), rect.top.toFloat()
        ))
        val position = GLES20.glGetAttribLocation(program, "aPos")
        val panel = GLES20.glGetAttribLocation(program, "aPanel")
        quad.position(0)
        GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(position)
        quad.position(2)
        GLES20.glVertexAttribPointer(panel, 2, GLES20.GL_FLOAT, false, 16, quad)
        GLES20.glEnableVertexAttribArray(panel)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTex"), 1, false, matrix, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uSrc"), source.left, source.top, source.width(), source.height())
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uAlpha"), a)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLeft"), if (left) 1f else 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uRight"), if (right) 1f else 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uEdge"), edgeX.toFloat())
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uOpen"), open)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uSampler"), 0)
        // uSmall must always point at unit 1: left at its default (unit 0) it shares a unit with the
        // external sampler, and every draw fails with GL_INVALID_OPERATION (blank map whenever the frost
        // was never on; seen on the car 2026-12-03). The small texture is the target of the small pass,
        // so unit 1 holds it only for the window pass.
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uSmall"), 1)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFrost"), if (frost != null) 1f else 0f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uDown"), if (flip) 1f else 0f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        val sides = !flip && (sideFrost || softSides) && smallFresh
        if (supportsSideFrost) {
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSides"), if (!sides) 0f else if (softSides) 3f else if (routeFrost) 2f else 1f)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (frost != null || sides) snapshotTex else 0)
        if (frost != null) {
            GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uFrostRect"), frost.left, frost.top, frost.right, frost.bottom)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFrostRadius"), frostRadius)
            val s = frostSlant
            GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uFrostSlant"), s?.get(0) ?: 0f, s?.get(1) ?: 0f, s?.get(2) ?: 0f, s?.get(3) ?: 0f)
        }
        // Same rule as uSmall: uInset always on its own unit (2), bound or not.
        val inset = insetRect?.takeIf { !flip && edgeX >= 0 }
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uInset"), 2)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uInsetOn"), if (inset != null) 1f else 0f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (inset != null) insetTex else 0)
        if (inset != null) {
            GLES20.glUniform4f(
                GLES20.glGetUniformLocation(program, "uInsetRect"),
                inset.left.toFloat(), inset.top.toFloat(), inset.width().toFloat(), inset.height().toFloat()
            )
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        if (frost != null) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        }
        val error = GLES20.glGetError()
        if (error != GLES20.GL_NO_ERROR && drawErrors++ < 3) onError("draw: 0x${Integer.toHexString(error)}")
        GLES20.glDisableVertexAttribArray(position)
        GLES20.glDisableVertexAttribArray(panel)
    }

    private fun buildProgram(): Int {
        val vertex = """
            attribute vec2 aPos;
            attribute vec2 aPanel;
            uniform mat4 uTex;
            uniform vec4 uSrc;
            varying vec2 vTex;
            varying vec2 vDx;
            varying vec2 vDy;
            varying float vX;
            varying float vY;
            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
                // One panel pixel along x and along y, in stream texture coordinates (for the small pass).
                vDx = (uTex * vec4(1.0 / uSrc.z, 0.0, 0.0, 0.0)).xy;
                vDy = (uTex * vec4(0.0, -1.0 / uSrc.w, 0.0, 0.0)).xy;
                vTex = (uTex * vec4((aPanel.x - uSrc.x) / uSrc.z, 1.0 - (aPanel.y - uSrc.y) / uSrc.w, 0.0, 1.0)).xy;
                vX = aPanel.x;
                vY = aPanel.y;
            }
        """.trimIndent()
        // Android Auto's look (AaClusterVideoHost): black from the left edge to 260 px fading out at 520, black
        // from 1660 px fading in from 1400; at the native card the map fades to transparent over its last
        // CARD_EDGE_FADE_WIDTH px. Inside the card's rounded rectangle (uFrost) it shows the small frame blurred
        // over about +-2 of its pixels, like ClusterCardFrost's two box passes, fully opaque: the card's own
        // translucent fill is drawn over it by the theme. Output premultiplied.
        // Four bilinear taps of the existing 1/8 texture. The centre, card
        // cutout and inset alpha stay intact. CarPlay omits this shader block.
        val sides = if (!supportsSideFrost) "" else """
            float soft = step(2.5, uSides);
            if (soft > 0.5) {
                // setSoftSides: mirrored about SOFT_LEFT / SOFT_RIGHT, and Google's logo (bottom left) about SOFT_FOOT.
                float m = max(1.0 - smoothstep(${SOFT_LEFT}.0, ${SOFT_LEFT + 140}.0, vX), smoothstep(${SOFT_RIGHT - 150}.0, ${SOFT_RIGHT}.0, vX));
                float logo = 1.0 - smoothstep(340.0, 390.0, vX);
                m = max(m, logo * smoothstep(${SOFT_FOOT - 4}.0, ${SOFT_FOOT + 16}.0, vY));
                if (m > 0.0) {
                    vec2 p = vec2(vX, vY);
                    if (p.x < 390.0 && p.y > ${SOFT_FOOT}.0) p.y = ${2 * SOFT_FOOT}.0 - p.y;
                    if (p.x < ${SOFT_LEFT}.0) p.x = ${2 * SOFT_LEFT}.0 - p.x;
                    if (p.x > ${SOFT_RIGHT}.0) p.x = ${2 * SOFT_RIGHT}.0 - p.x;
                    vec2 uv = p / vec2(${PANEL_W}.0, ${PANEL_H}.0);
                    vec2 o = vec2(1.6 / ${SNAPSHOT_W}.0, 1.6 / ${SNAPSHOT_H}.0);
                    vec2 w = o * 1.75;
                    vec3 f = small(uv) * 2.0
                        + small(uv + o) + small(uv - o) + small(uv + vec2(o.x, -o.y)) + small(uv + vec2(-o.x, o.y))
                        + small(uv + vec2(w.x, 0.0)) + small(uv - vec2(w.x, 0.0))
                        + small(uv + vec2(0.0, w.y)) + small(uv - vec2(0.0, w.y));
                    rgb = mix(rgb, f * 0.1, m);
                }
            } else if (uSides > 0.5) {
                float side = min(vX, ${PANEL_W}.0 - vX);
                // Feather between the compact and full VectorGT notches. The
                // native renderer does not track the local page selection.
                float notch = 0.0;
                if (uSides > 1.5 && vY < 192.0) {
                    float edge = 580.0 + max(0.0, vY - 107.0) * 0.59;
                    notch = smoothstep(0.0, 106.0, side - edge) * smoothstep(0.0, 28.0, 192.0 - vY);
                }
                if (side > 258.0 && (side < 690.0 || notch > 0.0)) {
                    vec2 uv = vec2(vX, vY) / vec2(${PANEL_W}.0, ${PANEL_H}.0);
                    float spread = 0.60 + 0.52 * notch * smoothstep(720.0, 950.0, side);
                    vec2 d = vec2(spread / ${SNAPSHOT_W}.0, spread / ${SNAPSHOT_H}.0);
                    vec3 blur = small(uv + d) + small(uv - d)
                        + small(uv + vec2(d.x,-d.y)) + small(uv + vec2(-d.x,d.y));
                    float glass = 0.87 * (1.0 - smoothstep(525.0, 690.0, side));
                    // Sharp towards the car's card, like the map behind it on display 1.
                    if (vX > ${PANEL_W / 2}.0) glass *= 1.0 - uOpen;
                    rgb = mix(rgb, blur * 0.25, max(notch, glass));
                }
            }
        """.trimIndent()
        // Soft sides keep only a light shade, so the theme's white readings stand out over a light map too.
        val softBlack = if (!supportsSideFrost) "" else
            "if (soft > 0.5) black = 0.3 * (1.0 - smoothstep(0.0, 420.0, min(vX, ${PANEL_W}.0 - vX)));"
        val fragment = """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform samplerExternalOES uSampler;
            uniform sampler2D uSmall;
            uniform float uAlpha;
            uniform float uLeft;
            uniform float uRight;
            uniform float uEdge;
            uniform float uOpen;
            uniform float uFrost;
            uniform float uDown;
            ${if (supportsSideFrost) "uniform float uSides;" else ""}
            uniform vec4 uFrostRect;
            uniform float uFrostRadius;
            uniform vec4 uFrostSlant;
            uniform sampler2D uInset;
            uniform float uInsetOn;
            uniform vec4 uInsetRect;
            varying vec2 vTex;
            varying vec2 vDx;
            varying vec2 vDy;
            varying float vX;
            varying float vY;
            vec3 small(vec2 uv) { return texture2D(uSmall, uv).rgb; }
            void main() {
                vec3 rgb;
                if (uDown > 0.5) {
                    // The 1/8 pass: average the whole 8 x 8 block (16 bilinear taps at +-1 and +-3 px). One tap per
                    // block made thin roads and labels pop in and out as the map moved, and every frost built on
                    // this texture (the VectorGT side glass, the turn card) shimmered as pixelation (2026-12-21).
                    rgb = vec3(0.0);
                    for (int i = 0; i < 4; i++) {
                        float ox = float(i) * 2.0 - 3.0;
                        for (int j = 0; j < 4; j++) {
                            float oy = float(j) * 2.0 - 3.0;
                            rgb += texture2D(uSampler, vTex + vDx * ox + vDy * oy).rgb;
                        }
                    }
                    rgb *= 0.0625;
                } else {
                    rgb = texture2D(uSampler, vTex).rgb;
                }
                $sides
                float black = 0.0;
                if (uLeft > 0.5) black = max(black, clamp((${AaClusterVideoHost.LEFT_FADE_WIDTH}.0 - vX) / ${AaClusterVideoHost.LEFT_FADE_WIDTH / 2}.0, 0.0, 1.0));
                if (uRight > 0.5) black = max(black, clamp((vX - ${AaClusterVideoHost.RIGHT_FADE_LEFT}.0) / ${(AaClusterVideoHost.PANEL_WIDTH - AaClusterVideoHost.RIGHT_FADE_LEFT) / 2}.0, 0.0, 1.0)
                    // Past the opening's edge it stays black while it goes, or the phone's own turn card flashes up.
                    * (1.0 - uOpen * (1.0 - smoothstep(${CARD_SOFT_LEFT + CARD_SOFT_WIDTH}.0, 1660.0, vX))));
                $softBlack
                rgb = mix(rgb, vec3(0.0), black);
                float a = uAlpha;
                if (uEdge >= 0.0) a *= mix(1.0, smoothstep(0.0, ${CARD_SOFT_WIDTH}.0, uEdge - vX), uOpen);
                if (uFrost > 0.5) {
                    vec2 p = vec2(vX, vY);
                    vec2 c = (uFrostRect.xy + uFrostRect.zw) * 0.5;
                    vec2 q = abs(p - c) - (uFrostRect.zw - uFrostRect.xy) * 0.5 + vec2(uFrostRadius);
                    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uFrostRadius;
                    if (uFrostSlant.w > 0.0) {
                        // Inset from the nearer side, and the leaning side's line; frost only on its inner side.
                        vec2 i = vec2(min(vX - uFrostRect.x, uFrostRect.z - vX), vY - uFrostRect.y) - uFrostSlant.xy;
                        vec2 side = normalize(uFrostSlant.zw - uFrostSlant.xy);
                        d = max(d, i.y * side.x - i.x * side.y);
                    }
                    float inside = clamp(0.5 - d, 0.0, 1.0);
                    if (inside > 0.0) {
                        vec2 uv = p / vec2(${PANEL_W}.0, ${PANEL_H}.0);
                        vec2 o = vec2(1.25 / ${SNAPSHOT_W}.0, 1.25 / ${SNAPSHOT_H}.0);
                        vec3 f = small(uv) * 4.0
                            + (small(uv + vec2(o.x, 0.0)) + small(uv - vec2(o.x, 0.0))
                             + small(uv + vec2(0.0, o.y)) + small(uv - vec2(0.0, o.y))) * 2.0
                            + small(uv + o) + small(uv - o) + small(uv + vec2(o.x, -o.y)) + small(uv + vec2(-o.x, o.y));
                        rgb = mix(rgb, f / 16.0, inside);
                    }
                }
                vec4 outColor = vec4(rgb * a, a);
                if (uInsetOn > 0.5) {
                    // The map over the theme's insets: where it fades out, the insets show, not the car.
                    vec2 iuv = (vec2(vX, vY) - uInsetRect.xy) / uInsetRect.zw;
                    if (iuv.x >= 0.0 && iuv.x <= 1.0 && iuv.y >= 0.0 && iuv.y <= 1.0) {
                        vec4 inset = texture2D(uInset, iuv) * uAlpha;
                        outColor = outColor + inset * (1.0 - a);
                    }
                }
                gl_FragColor = outColor;
            }
        """.trimIndent()
        return link(vertex, fragment)
    }

    /**
     * Behind the car's card: the map as bright as it is on display 3 where the opening starts, so the two melt
     * together. The car's text is white, so the light parts of a day map are shaded around the card, down to
     * UNDER_SHADE of their light at its centre. A factor, not a ceiling: a ceiling left a flat grey block that
     * ended abruptly. A night map is hardly darkened (owner, 2026-12-21).
     */
    private fun buildUnderProgram(): Int = link(
        """
            attribute vec2 aPos;
            attribute vec2 aPanel;
            uniform mat4 uTex;
            uniform vec4 uSrc;
            varying vec2 vTex;
            varying vec2 vPanel;
            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
                vTex = (uTex * vec4((aPanel.x - uSrc.x) / uSrc.z, 1.0 - (aPanel.y - uSrc.y) / uSrc.w, 0.0, 1.0)).xy;
                vPanel = aPanel;
            }
        """.trimIndent(),
        """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform samplerExternalOES uSampler;
            uniform sampler2D uSmall;
            varying vec2 vTex;
            varying vec2 vPanel;
            vec3 small(vec2 uv) { return texture2D(uSmall, uv).rgb; }
            void main() {
                vec3 rgb = texture2D(uSampler, vTex).rgb;
                // The light around this pixel, not its own: shading by its own would flatten roads and labels.
                vec2 uv = vPanel / vec2(${PANEL_W}.0, ${PANEL_H}.0);
                vec2 o = vec2(3.0 / ${SNAPSHOT_W}.0, 3.0 / ${SNAPSHOT_H}.0);
                vec3 around = (small(uv + o) + small(uv - o) + small(uv + vec2(o.x, -o.y)) + small(uv + vec2(-o.x, o.y))) * 0.25;
                float light = dot(around, vec3(0.299, 0.587, 0.114));
                // A soft pool of shade around the card, gone before the opening's left and top edges.
                float pool = 1.0 - smoothstep(0.28, 1.0, length((vPanel - vec2(1633.0, 440.0)) / vec2(350.0, 390.0)));
                rgb *= mix(1.0, $UNDER_SHADE, pool * smoothstep(0.2, 0.7, light));
                // Dark before the phone's own turn card, and under the theme's battery scale.
                rgb *= 1.0 - smoothstep(${chromeLeft - UNDER_SIDE_FADE}.0, ${chromeLeft}.0, vPanel.x);
                gl_FragColor = vec4(rgb, 1.0);
            }
        """.trimIndent()
    )

    private fun link(vertex: String, fragment: String): Int {
        fun shader(type: Int, source: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, source)
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) {
                Log.e(name, "shader: ${GLES20.glGetShaderInfoLog(s)}")
                GLES20.glDeleteShader(s)
                return 0
            }
            return s
        }
        val vs = shader(GLES20.GL_VERTEX_SHADER, vertex)
        val fs = shader(GLES20.GL_FRAGMENT_SHADER, fragment)
        if (vs == 0 || fs == 0) return 0
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, vs)
        GLES20.glAttachShader(p, fs)
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (ok[0] == 0) {
            Log.e(name, "link: ${GLES20.glGetProgramInfoLog(p)}")
            GLES20.glDeleteProgram(p)
            return 0
        }
        return p
    }

    /** The card's frost for [ClusterCardFrost], drawn here ([setFrost]). Main thread. */
    class FrostSource(private val renderer: ClusterMapRenderer) : ClusterCardFrost.Source {
        override val width = PANEL_W
        override val height = PANEL_H
        override fun copyInto(bitmap: Bitmap): Boolean = renderer.snapshotInto(bitmap)
        override fun panelToSource(rect: RectF) = Unit // the small frame is the panel, 1:1
        override fun drawFrost(rect: RectF?, radius: Float, slant: FloatArray?): Boolean {
            renderer.setFrost(rect, radius, slant)
            return true
        }
    }

    companion object {
        const val PANEL_W = 1920
        const val PANEL_H = 720
        /** [setSoftSides]: the stream starts at x 175 and Google's turn card at 1745; the blur reaches about 22 px. */
        private const val SOFT_LEFT = AaClusterVideoHost.VEHICLE_CENTER_SHIFT + 27
        private const val SOFT_RIGHT = 1712
        /** Google's logo stands below this line: on the car it ends at x 324 and starts at y 685 (2026-12-22). */
        private const val SOFT_FOOT = 660
        /** Same size as ClusterCardFrost's downscaled copy. */
        const val SNAPSHOT_W = 240
        const val SNAPSHOT_H = 90
        /** The opening for the car's card, and its way back. */
        private const val CARD_FADE_MS = 300L
        private const val UNDER_SHADE = 0.50
        private const val UNDER_SIDE_FADE = 235
        /** The car's middle panel ends at x 1274; starting here, the fade never shows it. */
        const val CARD_SOFT_LEFT = 1274
        /** To x 1498, where the map has always ended beside the car's card. */
        const val CARD_SOFT_WIDTH = 224
    }
}
