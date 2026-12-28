package br.com.redesurftank.havalshisuku.utils

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuPersistentShellTest {

    // ---- eligibility ------------------------------------------------------------------------

    @Test
    fun hotPollersAreEligible() {
        assertTrue(ShellFraming.isEligible(arrayOf("sh", "-c", "am stack list 2>&1")))
        assertTrue(
                ShellFraming.isEligible(
                        arrayOf("sh", "-c", "dumpsys activity activities | grep -E 'Display #|mResumedActivity|mCurrentFocus|mFocusedActivity'")
                )
        )
        assertTrue(ShellFraming.isEligible(arrayOf("sh", "-c", "dumpsys audio 2>/dev/null | grep -i 'USAGE_AAUTO_MEDIA' || true")))
        assertTrue(ShellFraming.isEligible(arrayOf("settings", "get", "secure", "enabled_accessibility_services")))
        assertTrue(ShellFraming.isEligible(arrayOf("dumpsys", "window", "displays")))
        assertTrue(ShellFraming.isEligible(arrayOf("getprop", "sys.boot_completed")))
    }

    @Test
    fun writesLongRunningAndCompoundCommandsAreNotEligible() {
        val rejected =
                listOf(
                        arrayOf("settings", "put", "secure", "x", "1"),
                        arrayOf("am", "start", "-n", "a/.B"),
                        arrayOf("pm", "install", "-r", "/data/local/tmp/a.apk"),
                        arrayOf("sh", "-c", "dumpsys x; reboot"),
                        arrayOf("sh", "-c", "dumpsys x && rm -rf /data/x"),
                        arrayOf("sh", "-c", "dumpsys x > /sdcard/out.txt"),
                        arrayOf("sh", "-c", "dumpsys x 2>&1 > /sdcard/out.txt"),
                        arrayOf("sh", "-c", "dumpsys \$(id)"),
                        arrayOf("sh", "-c", "dumpsys `id`"),
                        arrayOf("sh", "-c", "dumpsys x &"),
                        arrayOf("sh", "-c", "logcat -d | grep x"),
                        arrayOf("sh", "-c", "cat /data/x | sed -i s/a/b/ /data/y"),
                        arrayOf("sh", "-c", "dumpsys x | sh"),
                        arrayOf("sh", "-c", "dumpsys x || reboot"),
                        arrayOf("sh", "-c", "dumpsys 'unterminated"),
                        arrayOf("sh", "-c", "dumpsys x\nreboot"),
                        arrayOf("sh", "-c", "x", "y"),
                        arrayOf("sh"),
                        arrayOf("am", "stack"),
                        arrayOf("sh", "-c", "   ")
                )
        for (command in rejected) {
            assertFalse(command.joinToString(" "), ShellFraming.isEligible(command))
        }
        assertFalse(ShellFraming.isEligible(null))
        assertFalse(ShellFraming.isEligible(emptyArray()))
    }

    @Test
    fun quotedPipesAreNotStageBreaks() {
        val parsed = ShellFraming.parsePipeline("dumpsys activity | grep -E 'a|b' | head -5")!!
        assertEquals(listOf("|", "|"), parsed.second)
        assertEquals(listOf("grep", "-E", "a|b"), parsed.first[1])
    }

    // ---- framing ----------------------------------------------------------------------------

    @Test
    fun quoteEscapesSingleQuotes() {
        assertEquals("'a'", ShellFraming.quote("a"))
        assertEquals("'it'\\''s'", ShellFraming.quote("it's"))
    }

    @Test
    fun frameRunsWithNullStdinAndPrintsMarker() {
        val frame = ShellFraming.frame(arrayOf("sh", "-c", "am stack list 2>&1"), "N1")
        assertEquals("'sh' '-c' 'am stack list 2>&1' </dev/null\nprintf '\\n%s %d\\n' 'N1' \"\$?\"\n", frame)
    }

    @Test
    fun markerParsing() {
        assertEquals(0, ShellFraming.markerExitCode("N1 0", "N1"))
        assertEquals(127, ShellFraming.markerExitCode("N1 127", "N1"))
        assertNull(ShellFraming.markerExitCode("N10 0", "N1"))
        assertNull(ShellFraming.markerExitCode("xN1 0", "N1"))
        assertNull(ShellFraming.markerExitCode("N1", "N1"))
        assertNull(ShellFraming.markerExitCode("N1 abc", "N1"))
    }

    // ---- transport with a fake shell ---------------------------------------------------------

    /** Reads framed commands and answers with [reply] (null = never answer, "EOF" = close stdout). */
    private class FakeShell(private val reply: (String) -> Pair<String, Int>?) : ShellIo {
        private val toShell = PipedOutputStream()
        private val shellIn = PipedInputStream(toShell, 1 shl 16)
        private val shellOut = PipedOutputStream()
        private val fromShell = PipedInputStream(shellOut, 1 shl 20)
        @Volatile var destroyed = false
        val commands = ArrayList<String>()

        override val stdin: OutputStream = toShell
        override val stdout: InputStream = fromShell
        override val stderr: InputStream? = null
        override fun isUsable(): Boolean = !destroyed
        override fun destroy() {
            destroyed = true
            runCatching { shellOut.close() }
            runCatching { toShell.close() }
        }

        init {
            Thread {
                runCatching {
                    val reader = BufferedReader(InputStreamReader(shellIn))
                    while (true) {
                        val commandLine = reader.readLine() ?: break
                        val printfLine = reader.readLine() ?: break
                        val nonce = Regex("""'(__IMPULSE_SHELL_END_[^']+)'""").find(printfLine)!!.groupValues[1]
                        synchronized(commands) { commands.add(commandLine) }
                        val answer = reply(commandLine)
                        if (answer == null) continue
                        if (answer.first == "EOF") { shellOut.close(); break }
                        shellOut.write((answer.first + "\n" + nonce + " " + answer.second + "\n").toByteArray())
                        shellOut.flush()
                    }
                }
            }.apply { isDaemon = true }.start()
        }
    }

    private fun shellWith(spawnCount: AtomicInteger, events: MutableList<String>, maxOutput: Int = 1 shl 20, make: () -> FakeShell): PersistentShell =
            PersistentShell("t", { spawnCount.incrementAndGet(); make() }, maxOutput) { name, _ -> synchronized(events) { events.add(name) } }

    private fun PersistentShell.runLocked(command: Array<String>, timeoutMs: Long = 2_000L): ShellResult? {
        lock.lock()
        try { return run(command, timeoutMs) } finally { lock.unlock() }
    }

    @Test
    fun runsCommandsOnOneShellAndReturnsOutputAndExitCode() {
        val spawns = AtomicInteger()
        val events = ArrayList<String>()
        val shell = shellWith(spawns, events) {
            FakeShell { line -> if (line.contains("missing")) "" to 1 else "Stack #0\n  taskId=12" to 0 }
        }
        val first = shell.runLocked(arrayOf("sh", "-c", "am stack list 2>&1"))!!
        assertEquals("Stack #0\n  taskId=12", first.output.trim())
        assertEquals(0, first.exitCode)
        assertFalse(first.timedOut)
        val second = shell.runLocked(arrayOf("sh", "-c", "dumpsys missing | grep x"))!!
        assertEquals(1, second.exitCode)
        assertEquals("", second.output.trim())
        assertEquals(1, spawns.get())
        assertEquals(listOf("shizuku_shell_started"), events)
    }

    @Test
    fun timeoutKillsTheShellAndTheNextCommandRespawnsIt() {
        val spawns = AtomicInteger()
        val events = ArrayList<String>()
        val made = ArrayList<FakeShell>()
        val shell = shellWith(spawns, events) {
            FakeShell { line -> if (line.contains("hang")) null else "ok" to 0 }.also { made.add(it) }
        }
        val hung = shell.runLocked(arrayOf("dumpsys", "hang"), timeoutMs = 200L)!!
        assertTrue(hung.timedOut)
        assertTrue(made[0].destroyed)
        val next = shell.runLocked(arrayOf("dumpsys", "fine"))!!
        assertEquals("ok", next.output.trim())
        assertEquals(2, spawns.get())
        assertTrue(events.contains("shizuku_shell_stopped"))
    }

    @Test
    fun shellExitMidCommandReturnsNullForFallbackAndRespawns() {
        val spawns = AtomicInteger()
        val shell = shellWith(spawns, ArrayList()) {
            FakeShell { line -> if (spawns.get() == 1) "EOF" to 0 else "ok" to 0 }
        }
        assertNull(shell.runLocked(arrayOf("dumpsys", "x")))
        val next = shell.runLocked(arrayOf("dumpsys", "x"))
        assertNotNull(next)
        assertEquals("ok", next!!.output.trim())
        assertEquals(2, spawns.get())
    }

    @Test
    fun spawnFailureReturnsNull() {
        val shell = PersistentShell("t", { null }, 1024) { _, _ -> }
        assertNull(shell.runLocked(arrayOf("dumpsys", "x")))
    }

    @Test
    fun outputIsCappedButTheCommandStillCompletes() {
        val spawns = AtomicInteger()
        val events = ArrayList<String>()
        val big = (1..200).joinToString("\n") { "line-$it-xxxxxxxxxxxxxxxxxxxx" }
        val shell = shellWith(spawns, events, maxOutput = 300) { FakeShell { big to 0 } }
        val result = shell.runLocked(arrayOf("dumpsys", "big"))!!
        assertTrue(result.output.length < 300)
        assertEquals(0, result.exitCode)
        assertTrue(events.contains("shizuku_shell_output_truncated"))
        // The shell is still in sync: the next command gets its own answer.
        assertEquals(0, shell.runLocked(arrayOf("dumpsys", "big"))!!.exitCode)
        assertEquals(1, spawns.get())
    }

    // ---- pool acquisition --------------------------------------------------------------------

    @Test
    fun acquireTakesTheFirstFreeShell() {
        val locks = listOf(ReentrantLock(), ReentrantLock())
        assertEquals(0, ShizukuPersistentShell.acquire(locks, mayWait = false, AtomicInteger()))
        var other: Int? = -1
        Thread {
            other = ShizukuPersistentShell.acquire(locks, mayWait = false, AtomicInteger())
            other?.let { locks[it].unlock() }
        }.apply { start(); join(2_000) }
        assertEquals(1, other)
        locks[0].unlock()
    }

    @Test
    fun noWaitCallerGetsNullWhenEveryShellIsBusy() {
        val locks = listOf(ReentrantLock(), ReentrantLock())
        val held = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val holder = Thread {
            locks.forEach { it.lock() }
            held.countDown()
            release.await()
            locks.forEach { it.unlock() }
        }.apply { isDaemon = true; start() }
        held.await()
        val started = System.nanoTime()
        assertNull(ShizukuPersistentShell.acquire(locks, mayWait = false, AtomicInteger()))
        assertTrue((System.nanoTime() - started) / 1_000_000 < 100)
        release.countDown()
        holder.join(2_000)
    }

    @Test
    fun waitingCallerBlocksUntilAShellIsReleased() {
        val locks = listOf(ReentrantLock())
        val held = java.util.concurrent.CountDownLatch(1)
        val holder = Thread {
            locks[0].lock()
            held.countDown()
            Thread.sleep(150)
            locks[0].unlock()
        }.apply { isDaemon = true; start() }
        held.await()
        val started = System.nanoTime()
        assertEquals(0, ShizukuPersistentShell.acquire(locks, mayWait = true, AtomicInteger()))
        assertTrue((System.nanoTime() - started) / 1_000_000 >= 100)
        locks[0].unlock()
        holder.join(2_000)
    }
}
