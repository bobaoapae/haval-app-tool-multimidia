package br.com.redesurftank.havalshisuku.diagnostics

/** Ends a recurring OEM warning after two missed cycles on an active feed. */
internal class KeyWarningPolicy {
    enum class Phase { IDLE, URGENT }

    var phase = Phase.IDLE
        private set
    var endReason = "ready_ended"
        private set
    private var warningAfterNs = Long.MIN_VALUE
    private var movingSinceNs: Long? = null
    private var unhealthyThroughNs = 0L

    fun update(nowNs: Long, ready: Boolean?, speedKmh: Double?, last403Ns: Long?,
               lastClearNs: Long?, busActivityNs: Long): Phase {
        if (ready == false) {
            phase = Phase.IDLE
            warningAfterNs = nowNs
            endReason = "ready_ended"
        }
        val healthy = ready == true && busActivityNs > 0L &&
            nowNs - busActivityNs in 0L..BUS_SILENCE_NS && last403Ns != null
        if (!healthy) unhealthyThroughNs = nowNs
        if (ready != true || speedKmh == null || speedKmh <= 3.0) {
            movingSinceNs = null
        } else if (movingSinceNs == null) {
            movingSinceNs = nowNs
        }
        if (phase == Phase.URGENT) {
            if (healthy && last403Ns != null && lastClearNs != null && lastClearNs in (last403Ns + 1)..nowNs &&
                nowNs - maxOf(last403Ns, unhealthyThroughNs) >= TWO_CYCLES_NS) {
                phase = Phase.IDLE
                warningAfterNs = last403Ns
                endReason = "oem_warning_quiet"
            }
            return phase
        }
        if (ready != true || last403Ns == null ||
            last403Ns <= warningAfterNs || nowNs - last403Ns !in 0L..WARNING_FRESH_NS) return phase

        val movingSince = movingSinceNs
        if (movingSince != null && nowNs - movingSince >= MIN_MOVING_NS) {
            phase = Phase.URGENT
        }
        return phase
    }

    private companion object {
        const val MIN_MOVING_NS = 500_000_000L
        const val WARNING_FRESH_NS = 8_000_000_000L
        const val BUS_SILENCE_NS = 3_000_000_000L
        const val TWO_CYCLES_NS = 11_300_000_000L
    }
}
