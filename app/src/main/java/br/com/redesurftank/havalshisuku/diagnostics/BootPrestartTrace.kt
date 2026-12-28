package br.com.redesurftank.havalshisuku.diagnostics

import android.os.Process
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.havalshisuku.utils.ShizukuUtils
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Discovery-only (docs/handoff/PLAN-BOOT-BACK-AND-SHIZUKU-2026-12-02.md, section 1 step 1).
 *
 * Copies the steering-key and warning lines that the car logged between power-on and Impulse
 * start out of the short logcat ring (rolls in ~2-3 min) into cluster-diagnostics, so a boot where
 * BACK was pressed before Impulse was live can be analysed afterwards. It changes no behaviour:
 * nothing reads these events back.
 */
object BootPrestartTrace {
    private const val TAG = "BootPrestartTrace"

    /** Only worth capturing while the ring still reaches back to power-on. */
    internal const val MAX_UPTIME_MS = 5 * 60_000L
    internal const val MAX_LINES = 400

    /** Broad device-side grep; [filter] narrows it. */
    internal const val DEVICE_GREP =
            "keyevent_notify|seat_belt|tirepress|ipk_light|alarm_his|Msg_IP|door_warning|warning_tts|_warning"

    private val PATTERN = Regex(DEVICE_GREP, RegexOption.IGNORE_CASE)
    private val KEY_NOTIFY = Regex("keyevent_notify", RegexOption.IGNORE_CASE)
    internal const val KEY_NOTIFY_FOLLOWING_LINES = 2
    /** Continuation lines are logged in the same instant; a later line is something else. */
    internal const val KEY_NOTIFY_FOLLOWING_WINDOW_MS = 20L
    private val EPOCH_LINE = Regex("""^\s*(\d+)\.(\d{3})\s+(\d+)\s+(\d+)\s+([VDIWEF])\s+(.*)$""")

    private val started = AtomicBoolean(false)

    data class TraceLine(val epochMs: Long, val elapsedMs: Long, val pid: Int, val text: String)

    /**
     * Pure: parses `logcat -v epoch` output, keeps matching lines from other processes, and maps
     * each wall-clock stamp to elapsedRealtime (bootEpochMs = now - elapsedRealtime) so the lines
     * line up with the `elapsedMs=` of Impulse's own events.
     */
    @JvmStatic
    fun filter(output: String, ownPid: Int, bootEpochMs: Long, maxLines: Int = MAX_LINES): List<TraceLine> {
        val result = ArrayList<TraceLine>()
        // On the car the key code of a keyevent_notify line is on the next logcat line(s) of the
        // same process (2026-12-06: the matched line ended in "keyevent_notify,"), so those are
        // kept too, even though they do not match.
        var continuationPid = -1
        var continuationLeft = 0
        var continuationFromMs = 0L
        for (raw in output.lineSequence()) {
            val m = EPOCH_LINE.matchEntire(raw) ?: continue
            val pid = m.groupValues[3].toIntOrNull() ?: continue
            if (pid == ownPid) continue
            val text = m.groupValues[5] + " " + m.groupValues[6].trim()
            val epochMs = m.groupValues[1].toLong() * 1000L + m.groupValues[2].toLong()
            val isContinuation =
                    pid == continuationPid && continuationLeft > 0 &&
                            epochMs - continuationFromMs in 0..KEY_NOTIFY_FOLLOWING_WINDOW_MS
            if (isContinuation) continuationLeft--
            val matches = PATTERN.containsMatchIn(text)
            if (matches && KEY_NOTIFY.containsMatchIn(text)) {
                continuationPid = pid
                continuationLeft = KEY_NOTIFY_FOLLOWING_LINES
                continuationFromMs = epochMs
            }
            if (!matches && !isContinuation) continue
            result.add(TraceLine(epochMs, epochMs - bootEpochMs, pid, text))
            if (result.size >= maxLines) break
        }
        return result
    }

    /** Once per process, and only early in the boot. Runs on its own thread. */
    @JvmStatic
    fun captureOnceAsync(reason: String) {
        val uptimeMs = SystemClock.elapsedRealtime()
        if (uptimeMs > MAX_UPTIME_MS) return
        if (!started.compareAndSet(false, true)) return
        Thread({ capture(reason, uptimeMs) }, TAG).start()
    }

    private fun capture(reason: String, requestedAtUptimeMs: Long) {
        try {
            val output =
                    ShizukuUtils.runCommandAndGetOutput(
                            arrayOf(
                                    "sh", "-c",
                                    "logcat -d -b all -v epoch 2>/dev/null | grep -iE -A$KEY_NOTIFY_FOLLOWING_LINES '$DEVICE_GREP' || true"
                            )
                    ).orEmpty()
            val bootEpochMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
            val lines = filter(output, Process.myPid(), bootEpochMs)
            ClusterPersistentEventLogger.log(
                    "boot_prestart_trace",
                    linkedMapOf(
                            "reason" to reason,
                            "requestedAtUptimeMs" to requestedAtUptimeMs,
                            "capturedAtUptimeMs" to SystemClock.elapsedRealtime(),
                            "bootEpochMs" to bootEpochMs,
                            "rawChars" to output.length,
                            "lines" to lines.size,
                            "firstLineElapsedMs" to (lines.firstOrNull()?.elapsedMs ?: -1L)
                    )
            )
            lines.forEachIndexed { index, line ->
                ClusterPersistentEventLogger.log(
                        "boot_prestart_trace_line",
                        linkedMapOf(
                                "seq" to index,
                                "lineElapsedMs" to line.elapsedMs,
                                "lineEpochMs" to line.epochMs,
                                "pid" to line.pid,
                                "text" to line.text
                        )
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "boot prestart trace failed: ${t.message}")
            ClusterPersistentEventLogger.logText("boot_prestart_trace_failed", t.javaClass.simpleName + ": " + t.message)
        }
    }
}
