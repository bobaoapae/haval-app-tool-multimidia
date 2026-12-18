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
 * [snapshotInto] still reads the small frame back, for callers that want the pixels.
 */
internal class ClusterMapRenderer(
    /** Thread name and log tag. */
    private val name: String,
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
    private var edge = -1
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

    // The theme's insets under the card-edge fade band (MapInsetFade), panel pixels. GL thread.
    private var insetTex = 0
    private var insetRect: Rect? = null

    private val animate = object : Runnable {
        override fun run() {
            if (!stepAlpha()) return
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

    fun setLook(leftFade: Boolean, rightFade: Boolean, edge: Int) {
        gl.post {
            this.leftFade = leftFade
            this.rightFade = rightFade
            this.edge = edge
            draw()
        }
    }

    /**
     * Draws [insets] (the theme's native masks, captured over [rect] in panel pixels) under the map's
     * card-edge fade, so the map fades into them instead of into the car's own cluster. Null stops.
     * Takes ownership of the bitmap. Any thread.
     */
    fun setInset(insets: Bitmap?, rect: Rect?) {
        gl.post {
            if (insets == null || rect == null) {
                insetRect = null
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
            } else {
                fadeMs = durationMs
                gl.post(animate)
            }
        }
    }
    private var fadeMs = 300L

    /** Frosts the card at [rect] (panel pixels, corner [radius]) or stops when null. Any thread. */
    fun setFrost(rect: RectF?, radius: Float) {
        val next = rect?.let { RectF(it) }
        gl.post {
            if (next == frostRect && radius == frostRadius) return@post
            val wasOff = frostRect == null
            frostRect = next
            frostRadius = radius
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
        if (frostRect != null) runCatching { renderSmall() }
        draw()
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
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uSampler"), 0)
        // uSmall must always point at unit 1: left at its default (unit 0) it shares a unit with the
        // external sampler, and every draw fails with GL_INVALID_OPERATION (blank map whenever the frost
        // was never on; seen on the car 2026-12-03). The small texture is the target of the small pass,
        // so unit 1 holds it only for the window pass.
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uSmall"), 1)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFrost"), if (frost != null) 1f else 0f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (frost != null) snapshotTex else 0)
        if (frost != null) {
            GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uFrostRect"), frost.left, frost.top, frost.right, frost.bottom)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFrostRadius"), frostRadius)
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
            varying float vX;
            varying float vY;
            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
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
            uniform float uFrost;
            uniform vec4 uFrostRect;
            uniform float uFrostRadius;
            uniform sampler2D uInset;
            uniform float uInsetOn;
            uniform vec4 uInsetRect;
            varying vec2 vTex;
            varying float vX;
            varying float vY;
            vec3 small(vec2 uv) { return texture2D(uSmall, uv).rgb; }
            void main() {
                vec3 rgb = texture2D(uSampler, vTex).rgb;
                float black = 0.0;
                if (uLeft > 0.5) black = max(black, clamp((${AaClusterVideoHost.LEFT_FADE_WIDTH}.0 - vX) / ${AaClusterVideoHost.LEFT_FADE_WIDTH / 2}.0, 0.0, 1.0));
                if (uRight > 0.5) black = max(black, clamp((vX - ${AaClusterVideoHost.RIGHT_FADE_LEFT}.0) / ${(AaClusterVideoHost.PANEL_WIDTH - AaClusterVideoHost.RIGHT_FADE_LEFT) / 2}.0, 0.0, 1.0));
                rgb = mix(rgb, vec3(0.0), black);
                float a = uAlpha;
                if (uEdge >= 0.0) a *= clamp((uEdge - vX) / ${AaClusterVideoHost.CARD_EDGE_FADE_WIDTH}.0, 0.0, 1.0);
                if (uFrost > 0.5) {
                    vec2 p = vec2(vX, vY);
                    vec2 c = (uFrostRect.xy + uFrostRect.zw) * 0.5;
                    vec2 q = abs(p - c) - (uFrostRect.zw - uFrostRect.xy) * 0.5 + vec2(uFrostRadius);
                    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uFrostRadius;
                    float inside = clamp(0.5 - d, 0.0, 1.0);
                    if (inside > 0.0) {
                        vec2 uv = p / vec2(${PANEL_W}.0, ${PANEL_H}.0);
                        vec2 o = vec2(1.25 / ${SNAPSHOT_W}.0, 1.25 / ${SNAPSHOT_H}.0);
                        vec3 f = small(uv) * 4.0
                            + (small(uv + vec2(o.x, 0.0)) + small(uv - vec2(o.x, 0.0))
                             + small(uv + vec2(0.0, o.y)) + small(uv - vec2(0.0, o.y))) * 2.0
                            + small(uv + o) + small(uv - o) + small(uv + vec2(o.x, -o.y)) + small(uv + vec2(-o.x, o.y));
                        rgb = mix(rgb, f / 16.0, inside);
                        a = mix(a, uAlpha, inside);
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
        override fun drawFrost(rect: RectF?, radius: Float): Boolean {
            renderer.setFrost(rect, radius)
            return true
        }
    }

    companion object {
        const val PANEL_W = 1920
        const val PANEL_H = 720
        /** Same size as ClusterCardFrost's downscaled copy. */
        const val SNAPSHOT_W = 240
        const val SNAPSHOT_H = 90
    }
}
