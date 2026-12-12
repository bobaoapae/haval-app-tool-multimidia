package br.com.redesurftank.havalshisuku.streams

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.listeners.IDataChanged
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.utils.TelnetClientWrapper
import java.util.concurrent.Executors

/**
 * Hides the camera ECU's guide lines while Impulse uses the camera (cluster, hub clients), and shows them again while
 * the car's own 360°/reverse screen is open (`sys.avm.preview_status` = 1) and once nobody uses the camera
 * (owner, 2026-12-12). The lines are burned into the host's picture, so this is the only way to drop them.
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

    /** What the ECU's readback (HAP_FD2_GUIDOVLSTS) shows after [value] was written. */
    @JvmStatic fun expectedStatus(value: Int): Int = if (value == HIDE) 3 else 0

    /** The rule: hidden only while the camera is in use and the car's own camera screen is closed. */
    fun wanted(cameraInUse: Boolean, avmOpen: Boolean, enabled: Boolean): Int =
        if (enabled && cameraInUse && !avmOpen) HIDE else SHOW

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "impulse-guide-lines") } }
    private var cameraInUse = false
    private var avmOpen = false
    /** Last value written and confirmed, null until the first write (so a show after a crash still goes out). */
    @Volatile private var applied: Int? = null
    private var listening = false
    private val evaluate = Runnable { apply() }

    private val avmListener = IDataChanged { key, value ->
        if (key == CarConstants.SYS_AVM_PREVIEW_STATUS.value) main.post {
            avmOpen = value == "1"
            schedule(if (avmOpen) 0L else SETTLE_MS)
        }
    }

    /** Main thread: [ImpulseStreams]' camera demand changed. */
    fun onCameraDemand(inUse: Boolean) {
        if (!listening) {
            listening = true
            runCatching {
                val sm = ServiceManager.getInstance()
                avmOpen = sm.getData(CarConstants.SYS_AVM_PREVIEW_STATUS.value) == "1"
                sm.addDataChangedListener(avmListener)
            }.onFailure { Log.w(TAG, "AVM status unavailable", it) }
        }
        if (cameraInUse == inUse) return
        cameraInUse = inUse
        schedule(SETTLE_MS)
    }

    private fun schedule(delayMs: Long) {
        main.removeCallbacks(evaluate)
        main.postDelayed(evaluate, delayMs)
    }

    private fun enabled(): Boolean = runCatching {
        App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE).getBoolean(PREF, true)
    }.getOrDefault(true)

    private fun apply() {
        val want = wanted(cameraInUse, avmOpen, enabled())
        // A show is sent even when nothing was written yet: a crash may have left them hidden.
        if (applied == want || (applied == null && want == SHOW && !cameraInUse && !avmOpen)) return
        val reason = "inUse=$cameraInUse avm=$avmOpen"
        worker.execute { write(want, reason) }
    }

    private fun write(value: Int, reason: String) {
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
        val ok = status == expectedStatus(value).toString()
        if (ok) applied = value
        Log.w(TAG, "guide lines ${if (value == HIDE) "hide" else "show"} ($reason): ${if (ok) "ok" else out.lines().lastOrNull()}")
        ClusterPersistentEventLogger.log("camera_guide_lines", mapOf(
            "value" to value, "status" to status, "ok" to ok, "reason" to reason))
        // The world may have moved on while we wrote: check again (a failure retries in 30 s, not in a loop).
        main.post { schedule(if (ok) 0L else RETRY_MS) }
    }
}
