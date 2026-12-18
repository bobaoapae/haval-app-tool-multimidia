package br.com.redesurftank.havalshisuku.streams

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.listeners.IDataChanged
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.models.CameraView
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.utils.TelnetClientWrapper
import java.util.concurrent.Executors

/**
 * Hides the camera ECU's guide lines while Impulse uses the camera (cluster, hub clients), and shows them again while
 * the car's own 360°/reverse screen is open (`sys.avm.preview_status` = 1) and once nobody uses the camera
 * (owner, 2026-12-12). They also stay in reverse and while the cluster camera shows the 360° view, alone or beside
 * the other one (owner, 2026-12-14). The lines are burned into the host's picture, so one switch covers every view.
 *
 * Written as root through the local telnet ([GuideLinesTool] via app_process): ~1-2 s per change. Off with
 * `haval_prefs.camera_hide_guide_lines = false`. Each applied change goes to cluster-diagnostics
 * (`camera_guide_lines`).
 */
object CameraGuideLines {
    const val HIDE = 1
    const val SHOW = 3
    const val PREF = "camera_hide_guide_lines"
    private const val TAG = "CameraGuideLines"
    private const val MARKER = "GL_DONE"
    /** Lets a quick release/use pair (or an AVM flicker) settle before forking a root process. */
    private const val SETTLE_MS = 400L
    private const val RETRY_MS = 30_000L
    /** A failed write is tried again soon (a few times) before settling into [RETRY_MS]. */
    private const val FAST_RETRY_MS = 1_000L
    private const val FAST_RETRIES = 3

    /** What the ECU's readback (HAP_FD2_GUIDOVLSTS) shows after [value] was written. */
    @JvmStatic fun expectedStatus(value: Int): Int = if (value == HIDE) 3 else 0

    /**
     * When to try again after a write: at once when it worked (the world may have moved on), soon
     * for the first few failures, then slowly. 30 s alone left the lines hidden in reverse for as long
     * when the ECU let the first show go by (car, 2026-12-18).
     */
    @JvmStatic fun retryDelayMs(ok: Boolean, failuresInARow: Int): Long = when {
        ok -> 0L
        failuresInARow <= FAST_RETRIES -> FAST_RETRY_MS
        else -> RETRY_MS
    }

    /** The rule: hidden only while the camera is in use, out of reverse, with no 360° view and no car screen. */
    fun wanted(cameraInUse: Boolean, avmOpen: Boolean, enabled: Boolean, reverse: Boolean, surround: Boolean): Int =
        if (enabled && cameraInUse && !avmOpen && !reverse && !surround) HIDE else SHOW

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "impulse-guide-lines") } }
    private var cameraInUse = false
    private var avmOpen = false
    private var reverse = false
    /** The cluster camera shows the 360° view. */
    private var surround = false
    /** Last value written and confirmed, null until the first write (so a show after a crash still goes out). */
    @Volatile private var applied: Int? = null
    /** When the change being written was first wanted (elapsedRealtime), 0 when none; to log how long it took. */
    private var wantedSince = 0L
    private var failures = 0
    private var listening = false
    private val evaluate = Runnable { apply() }

    private val carListener = IDataChanged { key, value ->
        if (key == CarConstants.SYS_AVM_PREVIEW_STATUS.value) main.post {
            avmOpen = value == "1"
            schedule(if (avmOpen) 0L else SETTLE_MS)
        } else if (key == CarConstants.CAR_BASIC_GEAR_STATUS.value) main.post {
            val engaged = value == CameraView.GEAR_REVERSE
            if (engaged != reverse) {
                reverse = engaged
                schedule(if (engaged) 0L else SETTLE_MS)
            }
        }
    }

    /** Main thread: [ImpulseStreams]' camera demand changed. */
    fun onCameraDemand(inUse: Boolean) {
        if (!listening) {
            listening = true
            runCatching {
                val sm = ServiceManager.getInstance()
                avmOpen = sm.getData(CarConstants.SYS_AVM_PREVIEW_STATUS.value) == "1"
                reverse = sm.getData(CarConstants.CAR_BASIC_GEAR_STATUS.value) == CameraView.GEAR_REVERSE
                sm.addDataChangedListener(carListener)
            }.onFailure { Log.w(TAG, "AVM/gear status unavailable", it) }
        }
        if (cameraInUse == inUse) return
        cameraInUse = inUse
        schedule(SETTLE_MS)
    }

    /** Main thread: the cluster camera shows (or stopped showing) the 360° view. */
    fun onClusterSurroundView(shown: Boolean) {
        if (surround == shown) return
        surround = shown
        if (listening) schedule(SETTLE_MS)
    }

    private fun schedule(delayMs: Long) {
        main.removeCallbacks(evaluate)
        main.postDelayed(evaluate, delayMs)
    }

    private fun enabled(): Boolean = runCatching {
        App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE).getBoolean(PREF, true)
    }.getOrDefault(true)

    private fun apply() {
        val want = wanted(cameraInUse, avmOpen, enabled(), reverse, surround)
        // A show is sent even when nothing was written yet: a crash may have left them hidden.
        if (applied == want || (applied == null && want == SHOW && !cameraInUse && !avmOpen)) return
        val reason = "inUse=$cameraInUse avm=$avmOpen reverse=$reverse surround=$surround"
        if (wantedSince == 0L) wantedSince = SystemClock.elapsedRealtime()
        val since = wantedSince
        worker.execute { write(want, reason, since) }
    }

    private fun write(value: Int, reason: String, since: Long) {
        if (applied == value) return
        val apk = App.getContext().applicationInfo.sourceDir
        val telnet = TelnetClientWrapper()
        val out = try {
            telnet.connect("127.0.0.1", 23, 400)
            telnet.executeUntilMarker(
                "CLASSPATH=$apk app_process /system/bin ${GuideLinesTool::class.java.name} $value",
                MARKER, 8_000)
        } catch (t: Throwable) {
            "GL_FAILED $t"
        } finally {
            runCatching { telnet.disconnect() }
        }
        val status = out.lines().firstOrNull { it.startsWith("GL_STATUS=") }?.substringAfter('=')?.trim()
        val tries = out.lines().firstOrNull { it.startsWith("GL_TRIES=") }?.substringAfter('=')?.trim()
        val ok = status == expectedStatus(value).toString()
        val tookMs = SystemClock.elapsedRealtime() - since
        if (ok) applied = value
        Log.w(TAG, "guide lines ${if (value == HIDE) "hide" else "show"} ($reason): ${if (ok) "ok" else out.lines().lastOrNull()}")
        ClusterPersistentEventLogger.log("camera_guide_lines", mapOf(
            "value" to value, "status" to status, "ok" to ok, "reason" to reason,
            "tries" to tries, "sinceWantedMs" to tookMs))
        // The world may have moved on while we wrote: check again. A failure is retried a few times soon,
        // then every 30 s, never in a tight loop.
        main.post {
            if (ok) { failures = 0; wantedSince = 0L } else failures++
            schedule(retryDelayMs(ok, failures))
        }
    }
}
