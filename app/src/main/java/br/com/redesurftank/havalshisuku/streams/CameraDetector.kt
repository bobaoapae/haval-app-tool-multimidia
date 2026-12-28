package br.com.redesurftank.havalshisuku.streams

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The rear camera detector: YOLOv8n-seg at 320 on the GPU (TFLite GPU delegate, fp16), on its
 * own thread, at most [INTERVAL_MS] apart. Measured on the car (probe 2026-12-08, YOLOv8n 320):
 * 16-17 ms per run, ~18-20 % of one core at 10 Hz; YOLO11n gives wrong output on this GPU and 416
 * hangs it, so neither is used.
 *
 * [GlFanout] feeds it from its GL thread: [wants] says whether a frame would be taken now, the GL
 * thread reads the letterboxed crop into [input] and calls [submit]. Results come back through
 * [latest]; the GL thread draws them (mask + labels). Never blocks the GL thread: a run that takes
 * longer than [STALL_MS] (the GPU hung in the hypervisor) parks the detector for this process.
 *
 * Warm while the option is on ([warmUp] / [release], from [CameraVisionSettings]): loading the
 * model on the GPU took 10.8 s in the off-app harness on the car (2026-12-09), so loading it when
 * the reverse gear engages would miss most of a manoeuvre. The compiled GPU program is cached on
 * disk ([GpuDelegate] serialization) so later loads are shorter.
 */
class CameraDetector private constructor() {
    class Item(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val alpha: Float,
               val labelRow: Int, val labelWidth: Int)

    /** One published result; [labels] may be the previous result's bitmap (same text). */
    class Result(val seq: Int, val mask: ByteArray, val items: List<Item>, val labels: Bitmap?, val labelsSeq: Int)

    /** RGBA, [CameraDetections.INPUT] square, as glReadPixels writes it (bottom row first). */
    val input: ByteBuffer = ByteBuffer.allocateDirect(CameraDetections.INPUT * CameraDetections.INPUT * 4)
        .order(ByteOrder.nativeOrder())

    @Volatile var latest: Result? = null
        private set

    /** The model is loaded (the GL thread shows a loading chip until then). */
    @Volatile var ready = false
        private set

    /** Gave up (init or run failed, or stalled): no loading chip for a model that is not coming. */
    val failed get() = broken || initFailed

    private val thread = HandlerThread("impulse-cam-detect", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)
    private val busy = AtomicBoolean(false)
    @Volatile private var runStartedAt = 0L
    @Volatile private var lastSubmitAt = 0L
    @Volatile private var broken = false

    // Detector thread only.
    private var interpreter: Interpreter? = null
    private var gpu: GpuDelegate? = null
    private var inputFloats: ByteBuffer? = null
    private var out0: Array<Array<FloatArray>>? = null
    private var out0Index = 0
    private var protos: Array<Array<Array<FloatArray>>>? = null
    private var protoIndex = -1
    private var protoFlat: FloatArray? = null
    private var channels = 0
    private var anchors = 0
    private var maskCoefs = 0
    @Volatile private var initFailed = false
    private val tracker = CameraDetections.Tracker()
    private var seq = 0
    private var labelsSeq = 0
    private var labelsKey = ""
    private var labels: Bitmap? = null
    private var runs = 0
    private var invokeMsSum = 0L
    private var totalMsSum = 0L
    private var statsSince = 0L

    /** Load the model now (on the detector thread), [delayMs] from now. */
    fun warmUp(delayMs: Long = 0) {
        handler.postDelayed({ initFailed = false; ensureInterpreter() }, delayMs)
    }

    /** The option went off: give the GPU memory back. */
    fun release() {
        latest = null
        handler.removeCallbacksAndMessages(null)
        handler.post { close("off") }
    }

    /** True when the GL thread should read a frame into [input] now. */
    fun wants(now: Long): Boolean {
        if (broken) return false
        if (busy.get()) {
            if (runStartedAt > 0 && now - runStartedAt > STALL_MS) {
                broken = true
                event("stalled", "ms" to (now - runStartedAt))
            }
            return false
        }
        return now - lastSubmitAt >= INTERVAL_MS
    }

    /** [input] holds a frame (GL thread). */
    fun submit(now: Long) {
        if (!busy.compareAndSet(false, true)) return
        lastSubmitAt = now
        handler.post { run() }
    }

    /** The detector was switched off or the camera closed: drop what is on screen. */
    fun reset() {
        latest = null
        handler.post { tracker.clear(); lastMask = null }
    }

    private fun run() {
        try {
            if (!ensureInterpreter()) return
            val t0 = SystemClock.uptimeMillis()
            runStartedAt = t0
            fillInput()
            val outputs = HashMap<Int, Any>()
            outputs[out0Index] = out0!!
            if (protoIndex >= 0) outputs[protoIndex] = protos!!
            val t1 = SystemClock.uptimeMillis()
            interpreter!!.runForMultipleInputsOutputs(arrayOf(inputFloats!!), outputs)
            val t2 = SystemClock.uptimeMillis()
            runStartedAt = 0
            publish(t2)
            val t3 = SystemClock.uptimeMillis()
            stats(t2 - t1, t3 - t0, t3)
        } catch (t: Throwable) {
            runStartedAt = 0
            Log.w(TAG, "detector run failed", t)
            event("run_failed", "error" to (t.message ?: t.javaClass.simpleName))
            close("error")
            initFailed = true
        } finally {
            busy.set(false)
        }
    }

    private fun ensureInterpreter(): Boolean {
        if (interpreter != null) return true
        if (initFailed) return false
        val t0 = SystemClock.uptimeMillis()
        return try {
            val file = modelFileForHarness
            val model = if (file != null) {
                FileInputStream(file).channel.use { it.map(FileChannel.MapMode.READ_ONLY, 0, it.size()) }
            } else App.getContext().assets.openFd(MODEL).use { fd ->
                FileInputStream(fd.fileDescriptor).channel.use { ch ->
                    ch.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
                }
            }
            val cacheDir = (file?.parentFile ?: App.getContext().codeCacheDir).absolutePath
            val delegate = GpuDelegate(GpuDelegate.Options().apply {
                setPrecisionLossAllowed(true)
                setInferencePreference(GpuDelegate.Options.INFERENCE_PREFERENCE_SUSTAINED_SPEED)
                setSerializationParams(cacheDir, MODEL_TOKEN)
            })
            val interp = Interpreter(model, Interpreter.Options().addDelegate(delegate))
            // Output 0: [1, 4 + 80 + nm, n]; seg models add the prototypes [1, p, p, nm].
            out0Index = -1
            protoIndex = -1
            for (i in 0 until interp.outputTensorCount) {
                val s = interp.getOutputTensor(i).shape()
                if (s.size == 3) { out0Index = i; channels = s[1]; anchors = s[2] }
                if (s.size == 4) protoIndex = i
            }
            check(out0Index >= 0 && channels >= 84) { "unexpected outputs" }
            maskCoefs = if (protoIndex >= 0) interp.getOutputTensor(protoIndex).shape()[3] else 0
            out0 = Array(1) { Array(channels) { FloatArray(anchors) } }
            if (protoIndex >= 0) {
                val s = interp.getOutputTensor(protoIndex).shape()
                protos = Array(1) { Array(s[1]) { Array(s[2]) { FloatArray(s[3]) } } }
                protoFlat = FloatArray(s[1] * s[2] * s[3])
            }
            val n = CameraDetections.INPUT
            inputFloats = ByteBuffer.allocateDirect(n * n * 3 * 4).order(ByteOrder.nativeOrder())
            gpu = delegate
            interpreter = interp
            ready = true
            event("ready", "ms" to (SystemClock.uptimeMillis() - t0), "channels" to channels,
                "anchors" to anchors, "maskCoefs" to maskCoefs)
            statsSince = SystemClock.uptimeMillis()
            true
        } catch (t: Throwable) {
            initFailed = true
            Log.w(TAG, "detector init failed", t)
            event("init_failed", "error" to (t.message ?: t.javaClass.simpleName))
            close("init_failed")
            false
        }
    }

    /** RGBA bottom-up -> RGB float top-down, 0..1. */
    private fun fillInput() {
        val n = CameraDetections.INPUT
        val src = input
        val dst = inputFloats!!
        dst.rewind()
        val fb = dst.asFloatBuffer()
        val row = ByteArray(n * 4)
        val line = FloatArray(n * 3)
        for (y in 0 until n) {
            src.position((n - 1 - y) * n * 4)
            src.get(row)
            var o = 0
            for (x in 0 until n) {
                line[o++] = (row[x * 4].toInt() and 0xff) * INV255
                line[o++] = (row[x * 4 + 1].toInt() and 0xff) * INV255
                line[o++] = (row[x * 4 + 2].toInt() and 0xff) * INV255
            }
            fb.put(line)
        }
        src.rewind()
        dst.rewind()
    }

    private fun publish(now: Long) {
        val o = out0!![0]
        val flat = FloatArray(channels * anchors)
        for (c in 0 until channels) System.arraycopy(o[c], 0, flat, c * anchors, anchors)
        val dets = CameraDetections.decode(flat, channels, anchors, maskCoefs)
        val shown = tracker.update(dets, now)
        var protoW = 0
        val pf = protoFlat
        if (pf != null && shown.isNotEmpty()) {
            val p = protos!![0]
            protoW = p.size
            var k = 0
            for (y in p.indices) for (x in p[y].indices) { System.arraycopy(p[y][x], 0, pf, k, maskCoefs); k += maskCoefs }
        }
        // A new array each run: the GL thread may still be uploading the last one (read only here).
        val mask = CameraDetections.paintMask(shown, if (protoW > 0) pf else null, protoW, maskCoefs,
            prev = lastMask)
        lastMask = if (shown.isEmpty()) null else mask
        val texts = shown.map { (t, _) -> "${CameraDetections.LABELS[t.det.cls]} ${(t.det.score * 20f).toInt() * 5}%" }
        val key = texts.joinToString("|")
        val widths = IntArray(texts.size)
        if (key != labelsKey) {
            labelsKey = key
            labels = if (texts.isEmpty()) null else drawLabels(texts, shown.map { it.first.det.cls }, widths)
            labelsSeq++
            lastWidths = widths
        }
        val items = shown.mapIndexed { i, (t, alpha) ->
            Item(t.det.x1, t.det.y1, t.det.x2, t.det.y2, alpha, i, lastWidths.getOrElse(i) { 0 })
        }
        latest = Result(++seq, mask, items, labels, labelsSeq)
    }

    private var lastWidths = IntArray(0)
    private var lastMask: ByteArray? = null

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = LABEL_H * 0.62f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = 0xFFFFFFFF.toInt()
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** One row per label, [LABEL_H] tall: a rounded chip in the class's tint, white text. */
    private fun drawLabels(texts: List<String>, classes: List<Int>, widths: IntArray): Bitmap {
        val bmp = Bitmap.createBitmap(LABEL_W, LABEL_H * CameraDetections.MAX_DETS, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for ((i, text) in texts.withIndex()) {
            val w = (textPaint.measureText(text) + LABEL_H * 0.5f).toInt().coerceAtMost(LABEL_W)
            widths[i] = w
            val top = i * LABEL_H.toFloat()
            bgPaint.color = (CameraDetections.tintArgb(classes[i]) and 0x00FFFFFF) or (0xD0 shl 24)
            canvas.drawRoundRect(RectF(0f, top + 2f, w.toFloat(), top + LABEL_H - 2f), 10f, 10f, bgPaint)
            canvas.drawText(text, LABEL_H * 0.25f, top + LABEL_H * 0.72f, textPaint)
        }
        return bmp
    }

    private fun stats(invokeMs: Long, totalMs: Long, now: Long) {
        runs++
        invokeMsSum += invokeMs
        totalMsSum += totalMs
        if (now - statsSince >= STATS_MS) {
            event("stats", "runs" to runs, "invokeMs" to invokeMsSum / runs, "totalMs" to totalMsSum / runs,
                "sec" to (now - statsSince) / 1000)
            runs = 0; invokeMsSum = 0; totalMsSum = 0; statsSince = now
        }
    }

    private fun close(why: String) {
        val had = interpreter != null
        runCatching { interpreter?.close() }
        runCatching { gpu?.close() }
        interpreter = null
        gpu = null
        ready = false
        tracker.clear()
        lastMask = null
        latest = null
        if (had) event("released", "why" to why)
    }

    private fun event(kind: String, vararg values: Pair<String, Any>) {
        Log.w(TAG, "detector $kind ${values.joinToString(" ") { "${it.first}=${it.second}" }}")
        ClusterPersistentEventLogger.log("camera_detect", mapOf<String, Any>("kind" to kind) + values)
    }

    companion object {
        private const val TAG = "ImpulseCamDetect"
        const val MODEL = "camera_detect/yolov8n_seg_320_f16.tflite"
        /** Off-app harness only: the model from a file instead of the APK's assets. */
        @JvmStatic @Volatile var modelFileForHarness: java.io.File? = null
        /** 10 Hz at most. */
        const val INTERVAL_MS = 100L
        const val STALL_MS = 2_000L
        /** Names the cached GPU program: change it with the model. */
        const val MODEL_TOKEN = "yolov8n_seg_320_f16_v1"
        val shared: CameraDetector by lazy { CameraDetector() }
        const val STATS_MS = 60_000L
        const val LABEL_W = 320
        const val LABEL_H = 48
        private const val INV255 = 1f / 255f
    }
}
