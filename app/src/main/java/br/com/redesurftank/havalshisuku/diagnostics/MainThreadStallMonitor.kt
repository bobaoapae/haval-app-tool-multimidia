package br.com.redesurftank.havalshisuku.diagnostics

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Finds out what holds the app's main thread. Steering-key presses (BACK on a warning) are
 * handled there, and some waited 0.5-6 s shortly after boot (HANDOFF 2026-12-04 00:40).
 *
 * A background thread posts a no-op to the main looper every [PING_MS]. If one is still pending
 * after [STALL_MS], the main thread is busy: its stack is sampled every [SAMPLE_MS] (up to
 * [MAX_SAMPLES]). When the ping finally runs, one durable `main_thread_stall` event is written with
 * the stall length and the distinct stacks seen. Costs one tiny main-thread message per 100 ms.
 */
object MainThreadStallMonitor {
    internal const val PING_MS = 100L
    internal const val STALL_MS = 200L
    private const val SAMPLE_MS = 150L
    private const val MAX_SAMPLES = 8
    private const val MAX_FRAMES = 14
    /** At most one event per this window; the rest are counted into the next one. */
    private const val MIN_EVENT_GAP_MS = 1_000L

    private val started = AtomicBoolean(false)
    private val pendingSince = AtomicLong(0L)
    private val suppressed = AtomicLong(0L)
    @Volatile private var lastEventAt = 0L

    @JvmStatic
    fun start() {
        if (!started.compareAndSet(false, true)) return
        val main = Looper.getMainLooper()
        val handler = Handler(main)
        Thread({ loop(handler, main.thread) }, "MainThreadStallMonitor").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY + 1
        }.start()
    }

    private fun loop(handler: Handler, mainThread: Thread) {
        val samples = LinkedHashMap<String, Int>()
        var lastSampleAt = 0L
        while (true) {
            try {
                Thread.sleep(PING_MS / 2)
                val now = SystemClock.uptimeMillis()
                val since = pendingSince.get()
                if (since == 0L) {
                    synchronized(samples) { samples.clear() }
                    val postedAt = now
                    pendingSince.set(postedAt)
                    handler.post {
                        val doneAt = SystemClock.uptimeMillis()
                        val stallMs = doneAt - postedAt
                        // Copy before releasing the ping: the monitor clears the samples for the next one.
                        val seen = if (stallMs >= STALL_MS) synchronized(samples) { LinkedHashMap(samples) } else null
                        pendingSince.set(0L)
                        if (seen != null) report(stallMs, postedAt, seen)
                    }
                    Thread.sleep(PING_MS / 2)
                    continue
                }
                val age = now - since
                if (age >= STALL_MS && now - lastSampleAt >= SAMPLE_MS) {
                    lastSampleAt = now
                    synchronized(samples) {
                        if (samples.values.sum() < MAX_SAMPLES) {
                            val stack = formatStack(mainThread.stackTrace, MAX_FRAMES)
                            samples[stack] = (samples[stack] ?: 0) + 1
                        }
                    }
                }
            } catch (_: InterruptedException) {
                return
            } catch (_: Throwable) {
            }
        }
    }

    private fun report(stallMs: Long, startedAtUptime: Long, samples: Map<String, Int>) {
        val now = SystemClock.uptimeMillis()
        if (now - lastEventAt < MIN_EVENT_GAP_MS) {
            suppressed.incrementAndGet()
            return
        }
        lastEventAt = now
        val details = LinkedHashMap<String, Any?>()
        details["stallMs"] = stallMs
        details["uptimeMs"] = SystemClock.elapsedRealtime()
        details["startedAgoMs"] = now - startedAtUptime
        details["suppressedSinceLast"] = suppressed.getAndSet(0L)
        details["samples"] = samples.values.sum()
        samples.entries.sortedByDescending { it.value }.take(3).forEachIndexed { i, (stack, count) ->
            details["stack$i"] = "x$count $stack"
        }
        ClusterPersistentEventLogger.log("main_thread_stall", details)
    }

    /**
     * Pure: compact frames, innermost first, joined by " < ". Package prefixes are dropped to fit
     * the logger's value limit; the first app frame is always kept, and so is whoever called our
     * shell helpers: a stall inside a shell read used to end at `ShizukuUtils.runCommandAndGetOutput`
     * with the caller cut off (2026-12-05 09:27:14).
     */
    @JvmStatic
    internal fun formatStack(frames: Array<StackTraceElement>, maxFrames: Int): String {
        if (frames.isEmpty()) return "<no stack>"
        fun short(f: StackTraceElement) = f.className.substringAfterLast('.') + "." + f.methodName + ":" + f.lineNumber
        val parts = frames.take(maxFrames).map(::short).toMutableList()
        val firstApp = frames.indexOfFirst { it.className.startsWith("br.com.redesurftank") }
        if (firstApp >= maxFrames) {
            parts.add("...")
            parts.add(short(frames[firstApp]))
        }
        val caller = frames.indexOfFirst {
            it.className.startsWith("br.com.redesurftank") &&
                    HELPER_CLASSES.none { helper -> it.className.endsWith(helper) }
        }
        if (caller > maxOf(firstApp, maxFrames - 1)) {
            parts.add("...")
            frames.drop(caller).take(CALLER_FRAMES).forEach { parts.add(short(it)) }
        }
        return parts.joinToString(" < ")
    }

    /** Plumbing whose own frames say nothing about who blocked the main thread. */
    private val HELPER_CLASSES = listOf(".ShizukuUtils", ".ShizukuPersistentShell")
    private const val CALLER_FRAMES = 3
}
