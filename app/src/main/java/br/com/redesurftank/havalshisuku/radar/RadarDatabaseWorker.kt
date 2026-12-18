package br.com.redesurftank.havalshisuku.radar

import android.os.Process
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Serial preparation, separate from GPS. Repository operations retain their own transaction lock. */
internal class RadarDatabaseWorker(
    private val executor: Executor = newExecutor(),
    private val clockNs: () -> Long = System::nanoTime
) {
    data class Completion(val failure: Throwable?, val queueMs: Long, val workMs: Long)

    companion object {
        private const val NS_PER_MS = 1_000_000L
        private fun newExecutor(): Executor = Executors.newSingleThreadExecutor { command ->
            Thread({
                // Scope priority to this worker; failure must not prevent a completion callback.
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
                command.run()
            }, "RadarDatabase").apply { isDaemon = true }
        }
        private fun elapsedMs(from: Long, to: Long) = (to - from).coerceAtLeast(0L) / NS_PER_MS
    }

    /**
     * Normal completion runs on [executor]. A rejected submission completes synchronously on
     * the submitting thread because no worker accepted it. Consumers must dispatch as needed.
     * Each submission attempts completion once; a consumer exception cannot stop the queue.
     */
    fun submit(work: () -> Unit, complete: (Completion) -> Unit) {
        val queuedAt = clockNs()
        val delivered = AtomicBoolean(false)
        fun deliver(value: Completion) {
            if (delivered.compareAndSet(false, true)) runCatching { complete(value) }
        }
        try {
            executor.execute {
                val startedAt = clockNs()
                val failure = runCatching(work).exceptionOrNull()
                val endedAt = clockNs()
                deliver(Completion(failure, elapsedMs(queuedAt, startedAt), elapsedMs(startedAt, endedAt)))
            }
        } catch (failure: Throwable) {
            deliver(Completion(failure, elapsedMs(queuedAt, clockNs()), 0L))
        }
    }
}
