package br.com.redesurftank.havalshisuku.radar

/** Capture-gated callback metrics. No clocks, coordinates, identifiers, sorting or I/O here.
 * All supplied timestamps must use elapsedRealtimeNanos(), including the GPS source stamp.
 * Manager calls only while existing capture is enabled and resets on tracking/capture changes. */
class RadarRuntimeMetrics {
    companion object {
        const val WINDOW_NS = 10_000_000_000L
        private const val SECOND_NS = 1_000_000_000L
        private const val MILLIS_NS = 1_000_000.0
        private const val MICROS_NS = 1_000.0
    }

    private class Stats {
        var count = 0L
        var sumNs = 0.0
        var maxNs = 0L
        fun add(value: Long) { count++; sumNs += value.toDouble(); if (value > maxNs) maxNs = value }
        fun average(unit: Double): Double? = if (count == 0L) null else sumNs / count / unit
        fun maximum(unit: Double): Double? = if (count == 0L) null else maxNs / unit
        fun clear() { count = 0; sumNs = 0.0; maxNs = 0 }
    }

    private val engine = Stats()
    private val passage = Stats()
    private val dispatch = Stats()
    private val callback = Stats()
    private val age = Stats()
    private val dispatchAge = Stats()
    private var windowStartNs: Long? = null
    private var lastEntryNs: Long? = null
    private var sensorHighWaterNs: Long? = null
    private var sensorHighWaterArrivalNs: Long? = null
    private var stale2s = 0L
    private var stale5s = 0L
    private var invalidAge = 0L
    private var duplicates = 0L
    private var outOfOrder = 0L
    private var burstDeliveries = 0L
    private var overOneSecond = 0L
    private var diagnosedSamples = 0L

    /** Drops partial statistics; does not emit after the owner disables capture. */
    fun reset() {
        clearWindow(null)
        lastEntryNs = null
        sensorHighWaterNs = null
        sensorHighWaterArrivalNs = null
    }

    private fun clearWindow(start: Long?) {
        windowStartNs = start
        engine.clear(); passage.clear(); dispatch.clear(); callback.clear(); age.clear(); dispatchAge.clear()
        stale2s = 0; stale5s = 0; invalidAge = 0; duplicates = 0; outOfOrder = 0
        burstDeliveries = 0; overOneSecond = 0; diagnosedSamples = 0
    }

    /** Stage durations cover their caller-defined blocks, not GPU paint, audible sound or disk flush.
     * entryNs-sensorNs includes provider latency AND any callback queue delay; it does not isolate backlog.
     * Returns at most one fixed metadata record per10s, after observing every admitted callback. */
    fun record(entryNs: Long, sensorNs: Long, engineNs: Long, passageNs: Long,
        dispatchNs: Long, totalNs: Long, dispatchEndNs: Long, diagnosed: Boolean): Map<String, Any?>? {
        if (entryNs < 0 || engineNs < 0 || passageNs < 0 || dispatchNs < 0 || totalNs < 0 ||
            dispatchEndNs < entryNs || dispatchEndNs - entryNs > totalNs ||
            engineNs > totalNs || passageNs > totalNs || dispatchNs > totalNs) return null
        if (lastEntryNs?.let { entryNs < it } == true) reset()
        if (windowStartNs == null) windowStartNs = entryNs
        lastEntryNs = entryNs
        engine.add(engineNs); passage.add(passageNs); dispatch.add(dispatchNs); callback.add(totalNs)
        if (totalNs > SECOND_NS) overOneSecond++
        if (diagnosed) diagnosedSamples++

        if (sensorNs <= 0 || sensorNs > entryNs) invalidAge++ else {
            val receivedAge = entryNs - sensorNs
            age.add(receivedAge)
            dispatchAge.add(dispatchEndNs - sensorNs)
            if (receivedAge > 2 * SECOND_NS) stale2s++
            if (receivedAge > 5 * SECOND_NS) stale5s++
            val high = sensorHighWaterNs
            when {
                high != null && sensorNs == high -> duplicates++
                high != null && sensorNs < high -> outOfOrder++
                else -> {
                    val previousArrival = sensorHighWaterArrivalNs
                    if (high != null && previousArrival != null && sensorNs - high >= 500_000_000L &&
                        entryNs - previousArrival in 0 until 250_000_000L) burstDeliveries++
                    sensorHighWaterNs = sensorNs
                    sensorHighWaterArrivalNs = entryNs
                }
            }
        }
        val window = entryNs - windowStartNs!!
        if (window < WINDOW_NS) return null
        val result = linkedMapOf<String, Any?>(
            "window_ms" to window / 1_000_000L, "samples" to callback.count,
            "engine_avg_us" to engine.average(MICROS_NS), "engine_max_us" to engine.maximum(MICROS_NS),
            "passage_avg_us" to passage.average(MICROS_NS), "passage_max_us" to passage.maximum(MICROS_NS),
            "dispatch_avg_us" to dispatch.average(MICROS_NS), "dispatch_max_us" to dispatch.maximum(MICROS_NS),
            "callback_avg_us" to callback.average(MICROS_NS), "callback_max_us" to callback.maximum(MICROS_NS),
            "gps_age_n" to age.count, "gps_age_avg_ms" to age.average(MILLIS_NS), "gps_age_max_ms" to age.maximum(MILLIS_NS),
            "dispatch_age_avg_ms" to dispatchAge.average(MILLIS_NS), "dispatch_age_max_ms" to dispatchAge.maximum(MILLIS_NS),
            "gps_stale_2s_n" to stale2s, "gps_stale_5s_n" to stale5s, "gps_age_invalid_n" to invalidAge,
            "gps_duplicate_n" to duplicates, "gps_out_of_order_n" to outOfOrder, "arrival_burst_n" to burstDeliveries,
            "callback_over_1s_n" to overOneSecond, "engine_probe_n" to diagnosedSamples
        )
        clearWindow(entryNs)
        return result
    }
}
