package br.com.redesurftank.havalshisuku.utils

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.diagnostics.PerfSwitches
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku

/**
 * Pure rules for the persistent Shizuku shell: which commands may use it and how a command is framed
 * so its end and exit code can be found in the shared stdout.
 */
internal object ShellFraming {
    /** First words of the short, read-only queries that make up nearly all of Impulse's traffic. */
    private val READ_HEADS =
            listOf(
                    listOf("am", "stack", "list"),
                    listOf("dumpsys"),
                    listOf("getprop"),
                    listOf("pidof"),
                    listOf("settings", "get"),
                    listOf("cat"),
                    listOf("ls"),
                    listOf("ps"),
                    listOf("wm", "size"),
                    listOf("wm", "density")
            )

    /** Allowed after a pipe. */
    private val FILTER_HEADS = setOf("grep", "head", "tail", "sed", "awk", "cut", "wc", "sort", "uniq", "tr", "true")

    @JvmStatic
    fun scriptText(command: Array<String>): String =
            if (command.size >= 3 && command[0] == "sh" && command[1] == "-c") command[2]
            else command.joinToString(" ")

    /**
     * True only for a read-only query. Plain argv: an allowlisted head (each arg is quoted when sent).
     * `sh -c` script: one pipeline whose head is allowlisted and whose other stages are filters, an
     * optional trailing `|| true`, and only `2>&1` / `2>/dev/null` redirects. No `;`, `&&`, background
     * `&`, `$`, backquotes or other redirects, so nothing can change the shared shell's state.
     */
    @JvmStatic
    fun isEligible(command: Array<String>?): Boolean {
        if (command == null || command.isEmpty()) return false
        if (command.any { it.contains('\n') || it.contains('\u0000') }) return false
        if (command[0] != "sh") return headAllowed(command.toList())
        if (command.size != 3 || command[1] != "-c") return false
        val text = command[2]
        if (text.isBlank() || text.length > 2000) return false
        val parsed = parsePipeline(text) ?: return false
        val (segments, ops) = parsed
        var stages = segments
        if (ops.lastOrNull() == "||") {
            if (segments.last() != listOf("true")) return false
            stages = segments.dropLast(1)
            if (ops.dropLast(1).any { it != "|" }) return false
        } else if (ops.any { it != "|" }) {
            return false
        }
        if (stages.isEmpty() || stages.any { it.isEmpty() }) return false
        if (!headAllowed(stages[0])) return false
        for (stage in stages.drop(1)) {
            if (stage[0] !in FILTER_HEADS) return false
            if (stage[0] == "sed" && stage.any { it.startsWith("-i") }) return false
        }
        return true
    }

    private fun headAllowed(words: List<String>): Boolean =
            READ_HEADS.any { prefix -> words.size >= prefix.size && words.subList(0, prefix.size) == prefix }

    /**
     * Minimal POSIX-ish split of [text] into pipeline stages (lists of unquoted words) and the
     * operators between them (`|` or `||`). Null for anything outside that subset.
     */
    internal fun parsePipeline(text: String): Pair<List<List<String>>, List<String>>? {
        val segments = ArrayList<List<String>>()
        val ops = ArrayList<String>()
        var words = ArrayList<String>()
        val word = StringBuilder()
        var inWord = false
        var i = 0
        fun endWord() {
            if (inWord) { words.add(word.toString()); word.setLength(0); inWord = false }
        }
        while (i < text.length) {
            val c = text[i]
            when {
                c == '\'' -> {
                    val close = text.indexOf('\'', i + 1)
                    if (close < 0) return null
                    word.append(text, i + 1, close); inWord = true; i = close + 1; continue
                }
                c == '"' -> {
                    val close = text.indexOf('"', i + 1)
                    if (close < 0) return null
                    val inner = text.substring(i + 1, close)
                    if (inner.any { it == '$' || it == '`' || it == '\\' }) return null
                    word.append(inner); inWord = true; i = close + 1; continue
                }
                c == ' ' || c == '\t' -> endWord()
                c == '|' -> {
                    endWord()
                    if (i + 1 < text.length && text[i + 1] == '|') { ops.add("||"); i++ } else ops.add("|")
                    segments.add(words); words = ArrayList()
                }
                c == '>' -> {
                    // Only `2>&1` and `2>/dev/null`, and only as a whole word.
                    if (!(inWord && word.toString() == "2")) return null
                    val rest = text.substring(i + 1)
                    val target = when {
                        rest.startsWith("&1") -> "&1"
                        rest.startsWith("/dev/null") -> "/dev/null"
                        else -> return null
                    }
                    val after = i + 1 + target.length
                    if (after < text.length && text[after] != ' ' && text[after] != '\t' && text[after] != '|') return null
                    word.setLength(0); inWord = false
                    i = after; continue
                }
                c == ';' || c == '&' || c == '<' || c == '`' || c == '$' || c == '(' || c == ')' ||
                        c == '\\' || c == '{' || c == '}' || c == '*' || c == '?' || c == '[' || c == '~' || c == '#' -> return null
                else -> { word.append(c); inWord = true }
            }
            i++
        }
        endWord()
        segments.add(words)
        return segments to ops
    }

    @JvmStatic
    fun quote(arg: String): String = "'" + arg.replace("'", "'\\''") + "'"

    /**
     * The command runs with stdin from /dev/null (as the one-shot path, which closes stdin at once),
     * then a marker line `<nonce> <exit code>` is printed on its own line.
     */
    @JvmStatic
    fun frame(command: Array<String>, nonce: String): String =
            command.joinToString(" ") { quote(it) } + " </dev/null\n" +
                    "printf '\\n%s %d\\n' '" + nonce + "' \"$?\"\n"

    /** Exit code if [line] is the marker for [nonce], else null. */
    @JvmStatic
    fun markerExitCode(line: String, nonce: String): Int? {
        if (!line.startsWith(nonce) || line.length <= nonce.length + 1 || line[nonce.length] != ' ') return null
        return line.substring(nonce.length + 1).trim().toIntOrNull()
    }
}

/** One long-lived shell process; abstracted so tests can drive it without Shizuku. */
internal interface ShellIo {
    val stdin: OutputStream
    val stdout: InputStream
    val stderr: InputStream?
    /** False once the binder it was made on is gone or replaced. */
    fun isUsable(): Boolean
    fun destroy()
}

internal class ShellResult(@JvmField val output: String, @JvmField val exitCode: Int, @JvmField val timedOut: Boolean)

/**
 * A single persistent shell. One command at a time; the caller holds [lock].
 * [run] returns null when the shell is unusable before the command was sent (caller falls back).
 */
internal class PersistentShell(
        private val name: String,
        private val spawner: () -> ShellIo?,
        private val maxOutputChars: Int,
        private val onEvent: (String, Map<String, Any?>) -> Unit
) {
    val lock = ReentrantLock()

    private var io: ShellIo? = null
    private var lines: LinkedBlockingQueue<Any>? = null
    private val stderrTail = StringBuilder()
    private val nonceCounter = AtomicLong()
    @Volatile private var dead = false

    private object Eof

    fun run(command: Array<String>, timeoutMs: Long): ShellResult? {
        check(lock.isHeldByCurrentThread)
        val current = ensureStarted() ?: return null
        val queue = lines!!
        val nonce = "__IMPULSE_SHELL_END_" + nonceCounter.incrementAndGet() + "_" + nowMs()
        try {
            current.stdin.write(ShellFraming.frame(command, nonce).toByteArray(Charsets.UTF_8))
            current.stdin.flush()
        } catch (e: Exception) {
            kill("write_failed", e.message)
            return null
        }
        val output = StringBuilder()
        val deadline = nowMs() + timeoutMs
        var truncated = false
        while (true) {
            val remaining = deadline - nowMs()
            val item = if (remaining > 0) queue.poll(remaining, TimeUnit.MILLISECONDS) else null
            if (item == null) {
                kill("timeout", ShizukuCommandStats.commandHead(command))
                return ShellResult(output.toString(), -1, true)
            }
            if (item === Eof) {
                kill("eof", ShizukuCommandStats.commandHead(command))
                return null
            }
            val line = item as String
            val exit = ShellFraming.markerExitCode(line, nonce)
            if (exit != null) {
                return ShellResult(output.toString(), exit, false)
            }
            if (output.length + line.length >= maxOutputChars) {
                if (!truncated) {
                    truncated = true
                    onEvent("shizuku_shell_output_truncated", mapOf("shell" to name, "command" to ShizukuCommandStats.commandHead(command)))
                }
                continue
            }
            output.append(line).append('\n')
        }
    }

    /** Recent stderr of this shell (not attributed to one command), cleared on read. */
    fun takeStderrTail(): String = synchronized(stderrTail) { stderrTail.toString().also { stderrTail.setLength(0) } }

    private fun ensureStarted(): ShellIo? {
        val existing = io
        if (existing != null && !dead && existing.isUsable()) return existing
        if (existing != null) kill(if (dead) "dead" else "binder_changed", null)
        val spawned = try { spawner() } catch (e: Exception) { null } ?: return null
        val queue = LinkedBlockingQueue<Any>()
        dead = false
        io = spawned
        lines = queue
        Thread({
            try {
                BufferedReader(InputStreamReader(spawned.stdout, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        queue.put(line)
                    }
                }
            } catch (_: Exception) {
            } finally {
                dead = true
                queue.put(Eof)
            }
        }, "ShizukuShell-$name-out").apply { isDaemon = true }.start()
        spawned.stderr?.let { err ->
            Thread({
                try {
                    BufferedReader(InputStreamReader(err, Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            synchronized(stderrTail) {
                                stderrTail.append(line).append('\n')
                                if (stderrTail.length > STDERR_TAIL_CHARS) {
                                    stderrTail.delete(0, stderrTail.length - STDERR_TAIL_CHARS)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }, "ShizukuShell-$name-err").apply { isDaemon = true }.start()
        }
        onEvent("shizuku_shell_started", mapOf("shell" to name))
        return spawned
    }

    private fun kill(reason: String, detail: String?) {
        val current = io
        io = null
        lines = null
        dead = true
        if (current != null) {
            try { current.destroy() } catch (_: Exception) {}
            onEvent("shizuku_shell_stopped", mapOf("shell" to name, "reason" to reason, "detail" to detail))
        }
    }

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L

    companion object {
        private const val STDERR_TAIL_CHARS = 2048
    }
}

/**
 * Persistent-shell transport for [ShizukuUtils.runCommandAndGetOutput].
 *
 * Why: shizuku_server 13.6 links a DeathRecipient to Impulse's binder for every `newProcess` and never
 * unlinks it, so each one-shot command stays in the server heap until Impulse dies (~160/min → OOM).
 * Here a couple of long-lived `sh` processes run the eligible commands ([ShellFraming.isEligible]), so
 * the holder count stays at one per shell start. Everything else, and every command while no shell
 * can start, keeps the one-shot path. Debug builds: `setprop debug.impulse.shizuku_shell 0` turns it off.
 */
internal object ShizukuPersistentShell {
    private const val TAG = "ShizukuShell"
    private const val SHELLS = 2
    private const val COMMAND_TIMEOUT_MS = 20_000L
    private const val SPAWN_BACKOFF_MS = 30_000L
    /** A runaway respawn loop would recreate the leak; past this the transport switches itself off. */
    private const val MAX_SPAWNS = 40

    private val spawns = AtomicInteger()
    @Volatile private var lastSpawnFailureAt = 0L
    private val roundRobin = AtomicInteger()

    private val shells = Array(SHELLS) { index ->
        PersistentShell("s$index", ::spawn, ShizukuUtils.MAX_OUTPUT_CHARS, ::event)
    }

    @JvmStatic
    fun enabled(): Boolean = PerfSwitches.shizukuShell() && spawns.get() < MAX_SPAWNS

    /** A caller that waited this long for a shell is logged (`shizuku_shell_wait`). */
    internal const val SLOW_WAIT_MS = 100L
    private const val WAIT_EVENT_GAP_MS = 5_000L
    private val lastWaitEventAt = AtomicLong(0L)
    private val waitsSinceEvent = AtomicInteger()
    private val mainFallbacksSinceEvent = AtomicInteger()

    /**
     * Null: not run here, use the one-shot path. The main thread never waits for a busy shell (steering
     * keys and the cluster are handled there): it takes a free one or falls back to the one-shot path.
     */
    @JvmStatic
    fun run(command: Array<String>): ShellResult? {
        val onMain = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
        val startedAt = SystemClock.uptimeMillis()
        val index = acquire(shells.map { it.lock }, mayWait = !onMain, roundRobin)
        if (index == null) {
            mainFallbacksSinceEvent.incrementAndGet()
            reportWait("shizuku_shell_main_fallback", command, 0L, onMain)
            return null
        }
        val waitedMs = SystemClock.uptimeMillis() - startedAt
        if (waitedMs >= SLOW_WAIT_MS) {
            waitsSinceEvent.incrementAndGet()
            reportWait("shizuku_shell_wait", command, waitedMs, onMain)
        }
        val shell = shells[index]
        try {
            return shell.run(command, COMMAND_TIMEOUT_MS)
        } finally {
            shell.lock.unlock()
        }
    }

    /**
     * Pure: locks the first free lock, else (only if [mayWait]) blocks on a round-robin one.
     * Returns the locked index, or null when every lock is busy and waiting is not allowed.
     */
    @JvmStatic
    internal fun acquire(locks: List<ReentrantLock>, mayWait: Boolean, roundRobin: AtomicInteger): Int? {
        locks.forEachIndexed { i, lock -> if (lock.tryLock()) return i }
        if (!mayWait) return null
        val i = Math.floorMod(roundRobin.getAndIncrement(), locks.size)
        locks[i].lock()
        return i
    }

    /** Rate-limited: one event per [WAIT_EVENT_GAP_MS], with how many happened since the last one. */
    private fun reportWait(name: String, command: Array<String>, waitedMs: Long, onMain: Boolean) {
        val now = SystemClock.uptimeMillis()
        val last = lastWaitEventAt.get()
        if (last != 0L && now - last < WAIT_EVENT_GAP_MS) return
        if (!lastWaitEventAt.compareAndSet(last, now)) return
        val head = command.joinToString(" ").take(80)
        event(
                name,
                mapOf(
                        "waitMs" to waitedMs,
                        "onMain" to onMain,
                        "command" to head,
                        "slowWaits" to waitsSinceEvent.getAndSet(0),
                        "mainFallbacks" to mainFallbacksSinceEvent.getAndSet(0)
                )
        )
    }

    @JvmStatic
    fun stderrTail(): String = shells.joinToString("") { it.takeStderrTail() }

    private fun spawn(): ShellIo? {
        val now = SystemClock.elapsedRealtime()
        if (lastSpawnFailureAt > 0 && now - lastSpawnFailureAt < SPAWN_BACKOFF_MS) return null
        if (spawns.get() >= MAX_SPAWNS) return null
        val binder = Shizuku.getBinder() ?: return null.also { lastSpawnFailureAt = now }
        val count = spawns.incrementAndGet()
        if (count == MAX_SPAWNS) event("shizuku_shell_disabled", mapOf("spawns" to count))
        return try {
            val service = IShizukuService.Stub.asInterface(binder)
            val process = service.newProcess(arrayOf("sh"), null, null) ?: throw IllegalStateException("null process")
            val stdinPfd = process.outputStream
            val stdoutPfd = process.inputStream
            val stderrPfd = process.errorStream
            object : ShellIo {
                override val stdin: OutputStream = ParcelFileDescriptor.AutoCloseOutputStream(stdinPfd)
                override val stdout: InputStream = ParcelFileDescriptor.AutoCloseInputStream(stdoutPfd)
                override val stderr: InputStream? = stderrPfd?.let { ParcelFileDescriptor.AutoCloseInputStream(it) }
                override fun isUsable(): Boolean = binder.isBinderAlive && Shizuku.getBinder() === binder
                override fun destroy() {
                    try { process.destroy() } catch (_: Exception) {}
                    try { stdin.close() } catch (_: Exception) {}
                }
            }
        } catch (e: Exception) {
            lastSpawnFailureAt = now
            Log.w(TAG, "shell spawn failed: ${e.message}")
            event("shizuku_shell_spawn_failed", mapOf("error" to e.javaClass.simpleName + ": " + e.message))
            null
        }
    }

    private fun event(name: String, details: Map<String, Any?>) {
        if (name != "shizuku_shell_started") Log.w(TAG, "$name $details")
        try {
            ClusterPersistentEventLogger.log(name, details + ("spawns" to spawns.get()))
        } catch (_: Throwable) {
        }
    }
}
