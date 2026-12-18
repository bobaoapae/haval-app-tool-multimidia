package br.com.redesurftank.havalshisuku.diagnostics.speed

import br.com.redesurftank.havalshisuku.utils.ClusterSpeedPolicy
import kotlin.math.abs

internal data class GaugeFeed(val sample: FdbusSpeedSample? = null, val activityNs: Long = 0) {
    // Gauge events may contain only other fields. They prove activity, not a new speed.
    fun heartbeat(time: Long) = if (time - activityNs in 0L..SILENCE_NS) copy(activityNs = time)
        else GaugeFeed(null, time)

    companion object { const val SILENCE_NS = 3_000_000_000L }
}

internal data class SpeedDecision(
    val kmh: Int?, val source: String, val reason: String, val raw: Double?,
    val sdkCalculated: Int?, val gauge: FdbusSpeedSample?, val receiptNs: Long?,
    val decisionNs: Long, val sdkNs: Long?, val activityNs: Long, val sdkBase: Int?
)

/** Single monotonic timeline for the cluster and the radar engine. No GPS dependency. */
internal class SpeedSelection {
    private var rejectedThrough = -1L
    private var rejection = "WAIT_NEW_SPEED"
    private var divergenceSince: Long? = null
    private var currentSample = -1L
    private var currentSpeed = -1L
    private var sdkAtSample: Double? = null

    fun select(now: Long, feed: GaugeFeed, sdk: Double?, sdkNs: Long?): SpeedDecision {
        val raw = sdk?.takeIf { it in 0.0..300.0 }
        val calibrated = raw?.let { ClusterSpeedPolicy.displayed(it) }
        val sample = feed.sample
        fun useSdk(reason: String): SpeedDecision {
            if (sample != null && sample.receiptNs > rejectedThrough) {
                rejectedThrough = sample.receiptNs
                rejection = reason
            }
            divergenceSince = null
            return SpeedDecision(calibrated, if (calibrated == null) "NONE" else "SDK", reason,
                raw, calibrated, sample, sdkNs?.takeIf { raw != null }, now, sdkNs, feed.activityNs, calibrated)
        }
        if (sample == null) {
            currentSpeed = -1L
            return useSdk("NO_SAMPLE")
        }
        val time = sample.receiptNs
        if (time <= rejectedThrough) return useSdk(rejection)
        if (!sample.valid)
            return useSdk("INVALID_GAUGE")
        if (time > feed.activityNs || now - feed.activityNs !in 0L..GaugeFeed.SILENCE_NS)
            return useSdk("SILENT")
        if (time != currentSample) {
            if (now - time > 500_000_000L) return useSdk("LATE_SAMPLE")
            currentSample = time
            if (currentSpeed != sample.speedRaw) {
                currentSpeed = sample.speedRaw
                sdkAtSample = raw
                divergenceSince = null
            }
        }
        val indicated = (sample.speedRaw / 100L).toInt()
        if (raw == null || calibrated == null) {
            if (now - time > 1_000_000_000L) return useSdk("NO_CROSSCHECK")
        } else {
            if (sdkAtSample == null) sdkAtSample = raw
            val difference = abs(calibrated - indicated)
            // Only count movement away from the gauge. The SDK can catch up after the gauge.
            val movement = raw - (sdkAtSample ?: raw)
            if (raw == 0.0 && indicated != 0 && (sdkNs ?: now) >= time) return useSdk("STOP")
            // The estimate is only approximate and gauges differ by car (about 3 % seen), so the
            // allowed gap grows with speed: a healthy gauge must not be dropped for it.
            val calibrationGap = raw * 0.03
            if (difference >= 5 + calibrationGap) return useSdk("DISAGREEMENT")
            val movedAway = abs(movement) >= 1.0 && movement * (calibrated - indicated) > 0
            if (difference >= 2 + calibrationGap || movedAway) {
                val since = divergenceSince ?: now
                divergenceSince = since
                // Give the next gauge update another 100 ms to confirm SDK movement.
                if (now - since >= 400_000_000L) return useSdk("SDK_CHANGED")
            } else divergenceSince = null
        }
        return SpeedDecision(indicated, "FDBUS", if (now - time > 500_000_000L) "HELD" else "FRESH",
            raw, calibrated, sample, time, now, sdkNs, feed.activityNs, calibrated)
    }
}
