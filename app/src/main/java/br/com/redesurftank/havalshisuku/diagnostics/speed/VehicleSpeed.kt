package br.com.redesurftank.havalshisuku.diagnostics.speed

import android.content.Context
import android.os.SystemClock
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.utils.ClusterSpeedPolicy
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The one speed the app shows and compares with limits: cluster, themes, HUD, radar and dashboard.
 * It is the car's own gauge speed, with no formula; the old 1.07 formula only covers a missing signal.
 */
object VehicleSpeed {
    private val listeners = CopyOnWriteArrayList<Runnable>()
    @Volatile private var session: Session? = null

    @JvmStatic @Synchronized fun start(context: Context) {
        if (session != null) return
        val active = Session(context.applicationContext)
        session = active
        active.worker.scheduleWithFixedDelay({ runCatching { active.tick() } },
            0, 100, TimeUnit.MILLISECONDS)
    }

    @JvmStatic @Synchronized fun stop() {
        val active = session ?: return
        session = null
        active.worker.shutdownNow()
        active.reader.stop()
        br.com.redesurftank.havalshisuku.services.KeyWarningAlert.stop(active.context)
    }

    fun current(): Int? = session?.decision?.kmh

    /** [current], or the old formula on the SDK speed [sdkKmh] before the first reading. */
    fun shownKmh(sdkKmh: Double?): Int? = current()
        ?: sdkKmh?.takeIf { it in 0.0..300.0 }?.let { ClusterSpeedPolicy.displayed(it) }

    fun addListener(listener: Runnable) { listeners.addIfAbsent(listener) }
    fun removeListener(listener: Runnable) { listeners.remove(listener) }

    private class Session(val context: Context) {
        val worker = Executors.newSingleThreadScheduledExecutor()
        val reader = FdbusSpeedReader(context.applicationInfo.sourceDir)
        private val preferences = context.createDeviceProtectedStorageContext()
            .getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
        private val selector = SpeedSelection()
        private val keyWarning = br.com.redesurftank.havalshisuku.diagnostics.KeyWarningPolicy()
        private var supportedVariant = false
        private var variantCheckedAt = -30_000L

        private fun supportsKeyWarning(): Boolean {
            if (supportedVariant) return true
            val now = SystemClock.elapsedRealtime()
            if (now - variantCheckedAt < 30_000) return false
            variantCheckedAt = now
            supportedVariant = runCatching {
                val proc = ProcessBuilder("/system/bin/getprop", "persist.bean.configure.code").start()
                try {
                    proc.waitFor(1, TimeUnit.SECONDS) && proc.exitValue() == 0 &&
                        proc.inputStream.bufferedReader().use { it.readText().trim() } == "CC6470AH06DHEV"
                } finally {
                    proc.destroy()
                }
            }.getOrDefault(false)
            return supportedVariant
        }
        @Volatile var decision: SpeedDecision? = null
            private set

        fun tick() {
            if (session !== this) return
            reader.ensureRunning()
            val manager = ServiceManager.getInstance()
            val sdk = manager.rawVehicleSpeedSample
            val next = selector.select(SystemClock.elapsedRealtimeNanos(), reader.feed,
                sdk?.kmh, sdk?.receiptNs)
            val alert = br.com.redesurftank.havalshisuku.services.KeyWarningAlert
            val ready = if (alert.isEnabled(preferences) && supportsKeyWarning())
                manager.peekKeyWarningReady() else false
            val movement = when (next.source) {
                "FDBUS" -> next.gauge?.speedRaw?.div(100.0)
                "SDK" -> next.raw?.takeIf {
                    val timestamp = next.sdkNs ?: return@takeIf false
                    next.decisionNs - timestamp in 0L..GaugeFeed.SILENCE_NS
                }
                else -> null
            }
            val previousPhase = keyWarning.phase
            val (warning, clear, activity) = reader.warning()
            val phase = keyWarning.update(next.decisionNs, ready, movement, warning, clear, activity)
            if (phase != previousPhase) alert.publish(context, phase, ready, movement,
                next.source, keyWarning.endReason) { session === this }

            val previous = decision
            decision = next
            if (previous?.kmh != next.kmh) listeners.forEach { runCatching { it.run() } }
        }
    }
}
