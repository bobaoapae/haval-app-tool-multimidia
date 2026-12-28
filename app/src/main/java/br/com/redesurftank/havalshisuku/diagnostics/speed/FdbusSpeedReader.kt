package br.com.redesurftank.havalshisuku.diagnostics.speed

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku

internal data class FdbusSpeedSample(val receiptNs: Long, val speedRaw: Long, val unitRaw: Long?) {
    val valid get() = speedRaw in 0L..30_000L && (unitRaw == null || unitRaw == 0L)
}

/** Owns one read-only subscription for the lifetime of a service session. */
internal class FdbusSpeedReader(private val apk: String) {
    @Volatile var feed = GaugeFeed()
        private set
    private var warningNs: Long? = null
    private var clearNs: Long? = null

    @Synchronized fun warning() = Triple(warningNs, clearNs, feed.activityNs)

    private fun resetWarning() {
        warningNs = null
        clearNs = null
    }

    private var stopped = false
    private var busy = false
    private var retryMs = 0L
    private var process: IRemoteProcess? = null

    @Synchronized fun ensureRunning() {
        if (stopped || busy || SystemClock.elapsedRealtime() < retryMs || !Shizuku.pingBinder()) return
        busy = true
        Thread(::read, "FdbusSpeedReader").apply { isDaemon = true; start() }
    }

    fun stop() {
        val child = synchronized(this) {
            stopped = true
            feed = GaugeFeed()
            resetWarning()
            process
        }
        if (child != null) Thread({ runCatching { child.destroy() } }, "FdbusSpeedStop").start()
    }

    private fun read() {
        var child: IRemoteProcess? = null
        try {
            val binder = IShizukuService.Stub.asInterface(Shizuku.getBinder()) ?: return
            val started = binder.newProcess(arrayOf("sh", "-c", COMMAND, "impulse-fdbus",
                apk, FdbusSpeedProcess::class.java.name, "--key-warning"), null, null) ?: return
            child = started
            synchronized(this) {
                if (stopped) return
                process = started
            }
            started.errorStream?.close()
            val input = started.inputStream ?: return
            ParcelFileDescriptor.AutoCloseInputStream(input).bufferedReader().use { stream ->
                val lifetime = started.outputStream ?: return
                lifetime.use {
                    for (line in stream.lineSequence()) {
                        if (line.length > 100 || !line.startsWith("IMPULSE_FDBUS|")) continue
                        synchronized(this) {
                            if (stopped) return
                            accept(line.split('|'))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // OEM runtime and Shizuku availability vary by firmware.
        } finally {
            runCatching { child?.destroy() }
            synchronized(this) {
                feed = GaugeFeed()
                resetWarning()
                process = null
                busy = false
                retryMs = SystemClock.elapsedRealtime() + 5_000
            }
        }
    }

    private fun accept(parts: List<String>) {
        val type = parts.getOrNull(1)
        if (type == "KEY_WARNING_UNAVAILABLE") {
            resetWarning()
            return
        }
        if (type == "KEY_WARNING") {
            val time = parts.getOrNull(2)?.toLongOrNull() ?: return
            if (time <= 0L || time > SystemClock.elapsedRealtimeNanos()) return
            when (parts.getOrNull(3)) {
                "403" -> warningNs = maxOf(time, warningNs ?: time)
                "65535" -> clearNs = maxOf(time, clearNs ?: time)
            }
            return
        }
        if (type in setOf("OFFLINE", "WAITING_PAYLOAD", "SUBSCRIBE_FAILED")) {
            feed = GaugeFeed()
            resetWarning()
            return
        }
        val time = parts.getOrNull(2)?.toLongOrNull() ?: return
        if (time <= feed.activityNs || time > SystemClock.elapsedRealtimeNanos()) return
        when (type) {
            "MISSING" -> feed = feed.heartbeat(time)
            "SAMPLE" -> {
                val raw = parts.getOrNull(3)?.toLongOrNull() ?: return
                val unit = parts.getOrNull(4)?.toLongOrNull() ?: return
                feed = GaugeFeed(FdbusSpeedSample(time, raw, unit.takeUnless { it == -1L }), time)
            }
        }
    }

    private companion object {
        const val COMMAND = "CLASSPATH=\"\$1\" exec /system/bin/app_process64 /system/bin \"\$2\" \"\$3\" 2>/dev/null"
    }
}
