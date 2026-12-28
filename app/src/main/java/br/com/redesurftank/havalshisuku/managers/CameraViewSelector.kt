package br.com.redesurftank.havalshisuku.managers

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.models.CameraView
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.streams.ImpulseStreams
import br.com.redesurftank.havalshisuku.utils.TelnetClientWrapper
import java.io.File
import java.util.concurrent.Executors

/**
 * Picks the 360° camera view when the wheel button ("Abrir a camera sem interrupções") opens the car's camera
 * screen, with the view chosen for that button. Only that open: when the car opens the screen by itself (R, radar,
 * the OEM button) it keeps the view the car chose (owner, 2026-12-13; a general "always this view" setting was
 * dropped for that reason). Nothing in reverse, and side-by-side is let go when the screen closes or the car goes
 * into R, so the car's rear view is never held off.
 *
 * Written as root through the local telnet ([CameraViewTool] via app_process): ~1-2 s per change. Each write
 * goes to cluster-diagnostics (`camera_view`).
 */
object CameraViewSelector {
    private const val TAG = "CameraViewSelector"
    private const val MARKER = "CV_DONE"
    /** The camera unit ignored writes made right at the open; 0.8 s after it they took (car, 2026-12-12). */
    private const val OPEN_SETTLE_MS = 800L
    /** A wheel-button view only counts for the open it asked for. */
    private const val PENDING_TTL_MS = 6_000L

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "impulse-camera-view") } }

    @Volatile private var pendingView: CameraView? = null
    @Volatile private var pendingAt = 0L
    /** Side-by-side was switched on by us and not let go yet. */
    @Volatile private var sidesHeld = false
    private var scheduled: Runnable? = null
    /** R as last reported to [onGear]; set before [cancelFile] so a write starting now sees one or the other. */
    @Volatile private var inReverse = false
    /** [apply] is running; only then is there something to cancel. */
    @Volatile private var writing = false
    /** Exists once a view request no longer applies; the root helper checks it before each write. */
    private val cancelFile by lazy { File(App.getDeviceProtectedContext().filesDir, "camera-view-cancel") }

    /** The wheel button is about to open the screen and wants [view] (DEFAULT = leave the car's view). */
    @JvmStatic
    fun requestForNextOpen(view: CameraView) {
        pendingView = view
        pendingAt = SystemClock.elapsedRealtime()
    }

    /** ServiceManager: `sys.avm.preview_status` changed. */
    @JvmStatic
    fun onAvmPreviewStatus(value: String?) {
        if (value != "1") cancelRunningWrite()
        main.post {
            scheduled?.let { main.removeCallbacks(it) }
            scheduled = null
            if (value == "1") {
                val fresh = SystemClock.elapsedRealtime() - pendingAt < PENDING_TTL_MS
                val buttonView = if (fresh) pendingView else null
                pendingView = null
                val view = CameraView.resolve(buttonView, gear())
                if (view == CameraView.DEFAULT) return@post
                val r = Runnable { worker.execute { applyOrRelease(view, "button") } }
                scheduled = r
                main.postDelayed(r, OPEN_SETTLE_MS)
            } else {
                pendingView = null
                showSides(false)
                if (sidesHeld) worker.execute { release("closed") }
            }
        }
    }

    /** ServiceManager: `car.basic.gear_status` changed. */
    @JvmStatic
    fun onGear(value: String?) {
        inReverse = value == CameraView.GEAR_REVERSE
        if (!inReverse) return
        cancelRunningWrite()
        // At once: the rear view must never be drawn as a side-by-side one.
        showSides(false)
        if (sidesHeld) worker.execute { release("reverse") }
    }

    /** A view request may be between its gear check and its write, or waiting to repeat it: stop it there. */
    private fun cancelRunningWrite() {
        if (!writing) return
        runCatching { cancelFile.createNewFile() }.onFailure { Log.w(TAG, "cancel file", it) }
    }

    /** Tells the cluster camera whether the picture is the side-by-side one. */
    private fun showSides(on: Boolean) {
        ImpulseStreams.fanout.cameraSides = on
    }

    private fun gear(): String? = runCatching {
        ServiceManager.getInstance().getData(CarConstants.CAR_BASIC_GEAR_STATUS.value)
    }.getOrNull()

    private fun screenOpen(): Boolean = runCatching {
        ServiceManager.getInstance().getData(CarConstants.SYS_AVM_PREVIEW_STATUS.value) == "1"
    }.getOrDefault(false)

    private fun applyOrRelease(view: CameraView, reason: String) {
        if (!screenOpen() || gear() == CameraView.GEAR_REVERSE) return
        // Held from before the write: a close or R that lands while it runs then queues the release behind it.
        if (view == CameraView.SIDES) sidesHeld = true
        if (!apply(view, reason) && view == CameraView.SIDES) {
            // Not confirmed may still have been taken.
            showSides(false)
            release("unconfirmed")
        }
    }

    private fun apply(view: CameraView, reason: String): Boolean {
        // From here on R or a close creates the file; what happened before it is caught by the check below.
        writing = true
        try {
            runCatching { cancelFile.delete() }
            // The world may have moved on during the settle delay.
            if (!screenOpen() || inReverse || gear() == CameraView.GEAR_REVERSE) return false
            return write(view, reason)
        } finally {
            writing = false
        }
    }

    private fun write(view: CameraView, reason: String): Boolean {
        val ok = if (view == CameraView.SIDES) {
            run("soft 1 ${view.indication} $cancelFile", view.indication, view, reason).also {
                if (it) {
                    sidesHeld = true
                    // The screen may have closed or R engaged while the write ran.
                    showSides(screenOpen() && gear() != CameraView.GEAR_REVERSE)
                }
            }
        } else {
            run("sel ${view.sel} ${view.indication} $cancelFile", view.indication, view, reason).also {
                if (it) {
                    sidesHeld = false
                    showSides(false)
                }
            }
        }
        if (!ok) Log.w(TAG, "view ${view.key} not confirmed")
        return ok
    }

    private fun release(reason: String) {
        if (!sidesHeld) return
        // -1: nothing to wait for (the screen may be closing).
        run("soft 0 -1", -1, null, reason)
        sidesHeld = false
    }

    private fun run(args: String, expected: Int, view: CameraView?, reason: String): Boolean {
        val apk = App.getContext().applicationInfo.sourceDir
        val telnet = TelnetClientWrapper()
        val out = try {
            telnet.connect("127.0.0.1", 23, 400)
            telnet.executeUntilMarker(
                "CLASSPATH=$apk app_process /system/bin ${CameraViewTool::class.java.name} $args", MARKER, 8_000)
        } catch (t: Throwable) {
            "CV_FAILED $t"
        } finally {
            runCatching { telnet.disconnect() }
        }
        val ind = out.lines().firstOrNull { it.startsWith("CV_IND=") }?.substringAfter('=')?.trim()
        val ok = if (expected < 0) ind != null else ind == expected.toString()
        Log.w(TAG, "camera view $args ($reason): ${if (ok) "ok" else out.lines().lastOrNull()}")
        ClusterPersistentEventLogger.log("camera_view", mapOf(
            "view" to (view?.key ?: "release"), "args" to args, "indication" to ind, "ok" to ok, "reason" to reason,
            "cancelled" to ("CV_CANCELLED" in out), "canCancel" to ("CV_NO_CANCEL" !in out)))
        return ok
    }
}
