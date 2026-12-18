package br.com.redesurftank.havalshisuku.diagnostics.speed

import android.content.Context
import android.os.SystemClock
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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
    }

    fun current(): Int? = session?.decision?.kmh
    fun addListener(listener: Runnable) { listeners.addIfAbsent(listener) }
    fun removeListener(listener: Runnable) { listeners.remove(listener) }

    private class Session(context: Context) {
        val worker = Executors.newSingleThreadScheduledExecutor()
        val reader = FdbusSpeedReader(context.applicationInfo.sourceDir)
        private val preferences = context.createDeviceProtectedStorageContext()
            .getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
        private val selector = SpeedSelection()
        @Volatile var decision: SpeedDecision? = null
            private set

        fun tick() {
            if (session !== this) return
            reader.ensureRunning()
            val manager = ServiceManager.getInstance()
            val sdk = manager.rawVehicleSpeedSample
            val next = selector.select(SystemClock.elapsedRealtimeNanos(), reader.feed,
                sdk?.kmh, sdk?.receiptNs,
                preferences.getBoolean(SharedPreferencesKeys.ENABLE_SPEED_ADJUSTMENT.key, false),
                preferences.getFloat(SharedPreferencesKeys.SPEED_ADJUSTMENT_OFFSET.key, 0f).toDouble())
            val previous = decision
            decision = next
            if (previous?.kmh != next.kmh) listeners.forEach { runCatching { it.run() } }
        }
    }
}
