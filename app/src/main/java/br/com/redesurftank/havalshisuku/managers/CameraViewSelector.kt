package br.com.redesurftank.havalshisuku.managers

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.models.CameraView
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.utils.TelnetClientWrapper
import java.util.concurrent.Executors

/**
 * Picks the 360° camera view when the car's camera screen opens (owner, 2026-12-12): the wheel button's own view
 * ("Abrir a camera sem interrupções") or else the general setting [SharedPreferencesKeys.AVM_DEFAULT_VIEW].
 * Nothing in reverse, and side-by-side is let go when the screen closes or the car goes into R, so the car's
 * rear view is never held off.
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

    /** The wheel button is about to open the screen and wants [view] (DEFAULT = the general setting). */
    @JvmStatic
    fun requestForNextOpen(view: CameraView) {
        pendingView = view
        pendingAt = SystemClock.elapsedRealtime()
    }

    @JvmStatic
    fun generalView(): CameraView = runCatching {
        CameraView.fromKey(
            App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
                .getString(SharedPreferencesKeys.AVM_DEFAULT_VIEW.key, CameraView.DEFAULT.key))
    }.getOrDefault(CameraView.DEFAULT)

    /** ServiceManager: `sys.avm.preview_status` changed. */
    @JvmStatic
    fun onAvmPreviewStatus(value: String?) {
        main.post {
            scheduled?.let { main.removeCallbacks(it) }
            scheduled = null
            if (value == "1") {
                val fresh = SystemClock.elapsedRealtime() - pendingAt < PENDING_TTL_MS
                val buttonView = if (fresh) pendingView else null
                pendingView = null
                val view = CameraView.resolve(buttonView, generalView(), gear())
                if (view == CameraView.DEFAULT) return@post
                val reason = if (buttonView != null && buttonView != CameraView.DEFAULT) "button" else "setting"
                val r = Runnable { worker.execute { apply(view, reason) } }
                scheduled = r
                main.postDelayed(r, OPEN_SETTLE_MS)
            } else {
                pendingView = null
                if (sidesHeld) worker.execute { release("closed") }
            }
        }
    }

    /** ServiceManager: `car.basic.gear_status` changed. */
    @JvmStatic
    fun onGear(value: String?) {
        if (value == CameraView.GEAR_REVERSE && sidesHeld) worker.execute { release("reverse") }
    }

    private fun gear(): String? = runCatching {
        ServiceManager.getInstance().getData(CarConstants.CAR_BASIC_GEAR_STATUS.value)
    }.getOrNull()

    private fun screenOpen(): Boolean = runCatching {
        ServiceManager.getInstance().getData(CarConstants.SYS_AVM_PREVIEW_STATUS.value) == "1"
    }.getOrDefault(false)

    private fun apply(view: CameraView, reason: String) {
        // The world may have moved on during the settle delay.
        if (!screenOpen() || gear() == CameraView.GEAR_REVERSE) return
        val ok = if (view == CameraView.SIDES) {
            run("soft 1 ${view.indication}", view.indication, view, reason).also { if (it) sidesHeld = true }
        } else {
            run("sel ${view.sel} ${view.indication}", view.indication, view, reason).also { if (it) sidesHeld = false }
        }
        if (!ok) Log.w(TAG, "view ${view.key} not confirmed")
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
            "view" to (view?.key ?: "release"), "args" to args, "indication" to ind, "ok" to ok, "reason" to reason))
        return ok
    }
}
