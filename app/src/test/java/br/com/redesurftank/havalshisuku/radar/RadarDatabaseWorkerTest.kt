package br.com.redesurftank.havalshisuku.radar

import java.util.ArrayDeque
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import org.junit.Assert.*
import org.junit.Test

/** Injected executor and monotonic clock; no Android services or wall-clock waits. */
class RadarDatabaseWorkerTest {
    private class Queued : Executor {
        val jobs = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { jobs.addLast(command) }
        fun next() { jobs.removeFirst().run() }
    }

    @Test fun queueAndWorkDurationsAreIndependentAndExcludeTheCompletionCallback() {
        val executor = Queued()
        var now = 10_000_000L
        val worker = RadarDatabaseWorker(executor) { now }
        var completion: RadarDatabaseWorker.Completion? = null
        worker.submit({ now = 85_000_000L }) {
            completion = it
            now += 700_000_000L
        }
        assertNull(completion)
        assertEquals(1, executor.jobs.size)
        now = 30_000_000L
        executor.next()
        assertNull(completion!!.failure)
        assertEquals(20L, completion!!.queueMs)
        assertEquals(55L, completion!!.workMs)
    }

    @Test fun originalWorkFailureIsDeliveredOnceAndAThrowingConsumerDoesNotStopTheNextJob() {
        val executor = Queued()
        val worker = RadarDatabaseWorker(executor) { 0L }
        val original = IllegalStateException("work fixture")
        val completions = mutableListOf<RadarDatabaseWorker.Completion>()
        var secondRan = false
        worker.submit({ throw original }) {
            completions.add(it)
            throw IllegalArgumentException("consumer fixture")
        }
        worker.submit({ secondRan = true }) { completions.add(it) }
        executor.next()
        assertEquals(1, completions.size)
        assertSame(original, completions.single().failure)
        assertFalse(secondRan)
        executor.next()
        assertTrue(secondRan)
        assertEquals(2, completions.size)
        assertNull(completions.last().failure)
        assertTrue(executor.jobs.isEmpty())
    }

    @Test fun rejectedSubmissionCompletesOnceWithoutExecutingWorkAndDoesNotPreventASecondSubmission() {
        val rejection = RejectedExecutionException("executor fixture")
        var reject = true
        val executor = Executor { command -> if (reject) throw rejection else command.run() }
        val worker = RadarDatabaseWorker(executor) { 0L }
        val submittedFrom = Thread.currentThread()
        val completions = mutableListOf<RadarDatabaseWorker.Completion>()
        var executions = 0
        worker.submit({ executions++ }) {
            assertSame(submittedFrom, Thread.currentThread())
            completions.add(it)
        }
        assertEquals(0, executions)
        assertEquals(1, completions.size)
        assertSame(rejection, completions.single().failure)
        assertEquals(0L, completions.single().workMs)
        reject = false
        worker.submit({ executions++ }) { completions.add(it) }
        assertEquals(1, executions)
        assertEquals(2, completions.size)
        assertNull(completions.last().failure)
    }
}
