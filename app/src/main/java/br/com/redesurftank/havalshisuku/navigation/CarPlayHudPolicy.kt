package br.com.redesurftank.havalshisuku.navigation

import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry

/**
 * CarPlay's side of the HUD: which CarPlay guidance is fresh and from the live capture. It does
 * not decide between CarPlay and Android Auto; NavigationOwnership does (first to share
 * guidance wins). The Android Auto observation kept here only feeds [isAndroidAutoKnownInactive],
 * the gate for the CarPlay map on the cluster.
 */
class CarPlayHudPolicy {
    var enabled = false
        private set
    private var capture: String? = null
    private var generation: Long? = null
    private var receivedAtMs: Long? = null
    private var carPlay = AndroidAutoNavigationTelemetry.inactive()
    private var androidAutoAvailable: Boolean? = null
    private var androidAutoObservedAtMs: Long? = null
    private var passiveAndroidAuto: Boolean? = null
    private var passiveObservedAtMs: Long? = null

    fun begin(id: String, enableImmediately: Boolean = false) {
        capture = id
        generation = null
        enabled = enableImmediately
        clearPassiveObservation()
        clearCarPlay()
    }

    fun setEnabled(value: Boolean) {
        enabled = value && capture != null
        clearCarPlay()
    }

    fun connect(id: String, number: Long) {
        if (capture != id) return
        generation = number
        clearCarPlay()
    }

    fun disconnect(id: String, number: Long) {
        if (capture != id || generation != number) return
        generation = null
        clearCarPlay()
    }

    fun end(id: String) {
        if (capture != id) return
        capture = null
        generation = null
        enabled = false
        clearCarPlay()
    }

    fun onAndroidAutoAvailability(active: Boolean, observedAtMs: Long) {
        if (observedAtMs < (androidAutoObservedAtMs ?: Long.MIN_VALUE)) return
        androidAutoAvailable = active
        androidAutoObservedAtMs = observedAtMs
    }

    fun onPassiveAndroidAutoAvailability(active: Boolean?, observedAtMs: Long) {
        if (observedAtMs < (passiveObservedAtMs ?: Long.MIN_VALUE)) return
        passiveAndroidAuto = active
        passiveObservedAtMs = observedAtMs
    }

    fun clearPassiveObservation() { passiveAndroidAuto = null; passiveObservedAtMs = null }

    fun onCarPlay(id: String, number: Long, raw: RawCarPlayGuidance?, nowMs: Long) {
        if (!enabled || capture != id || generation != number) return
        receivedAtMs = nowMs
        carPlay = textDirections(raw)
    }

    /** CarPlay guidance to offer the HUD: fresh data from the live capture, else inactive. */
    fun snapshot(nowMs: Long): AndroidAutoNavigationTelemetry.Directions {
        val received = receivedAtMs ?: return AndroidAutoNavigationTelemetry.inactive()
        return if (enabled && generation != null && nowMs >= received && nowMs - received < FRESHNESS_MS) carPlay
        else AndroidAutoNavigationTelemetry.inactive()
    }

    /** When the offered guidance goes stale, so the host re-publishes it as inactive. */
    fun nextExpiryMs(): Long? {
        val received = receivedAtMs?.takeIf { enabled && generation != null && carPlay.active } ?: return null
        return received + FRESHNESS_MS
    }

    /** An already-expired data lease must not erase the capture's independent hard stop. */
    fun nextRevalidationMs(nowMs: Long, captureDeadlineMs: Long?): Long? =
        listOfNotNull(nextExpiryMs(), captureDeadlineMs).filter { it > nowMs }.minOrNull()

    private fun fresh(observed: Long?, nowMs: Long): Boolean = observed != null &&
        nowMs - observed in 0L until ANDROID_AUTO_OBSERVATION_FRESHNESS_MS

    /**
     * Cluster map gate only (InstrumentProjector2): Android Auto is confirmed off. The host passes
     * Android Auto's live session/surface/navigation state as [hostAndroidAutoActive].
     */
    fun isAndroidAutoKnownInactive(nowMs: Long, hostAndroidAutoActive: Boolean = false): Boolean {
        if (hostAndroidAutoActive) return false
        if (androidAutoAvailable == true && fresh(androidAutoObservedAtMs, nowMs) ||
            passiveAndroidAuto == true && fresh(passiveObservedAtMs, nowMs)) return false
        // Legacy non-linked values include INIT/ACTIVATING/DEACTIVATING. They never authorize CP.
        return passiveAndroidAuto == false && fresh(passiveObservedAtMs, nowMs)
    }

    fun diagnostic(nowMs: Long, hostAndroidAutoActive: Boolean = false): Map<String, Any> {
        val next = snapshot(nowMs)
        val inactive = isAndroidAutoKnownInactive(nowMs, hostAndroidAutoActive)
        // Reason for CarPlay's own offer; whether it is shown is NavigationOwnership's call.
        val reason = when {
            !enabled -> "EXPERIMENT_DISABLED"
            capture == null -> "CAPTURE_MISSING"
            generation == null -> "BINDING_MISSING"
            receivedAtMs == null -> "CP_DATA_MISSING"
            !fresh(receivedAtMs, nowMs) -> "CP_DATA_NOT_FRESH"
            !carPlay.active -> "CP_GUIDANCE_INELIGIBLE"
            else -> "CARPLAY_TEXT"
        }
        return mapOf("reason" to reason, "aa_known_inactive" to inactive,
            "aa_host_active" to hostAndroidAutoActive,
            "aa_controller_age" to ageBucket(androidAutoObservedAtMs, nowMs),
            "aa_passive_age" to ageBucket(passiveObservedAtMs, nowMs),
            "cp_data_present" to (receivedAtMs != null), "cp_data_eligible" to carPlay.active,
            "cp_data_age" to ageBucket(receivedAtMs, nowMs), "generation_valid" to (generation != null),
            "published_active" to next.active)
    }

    private fun ageBucket(at: Long?, now: Long): String = when {
        at == null -> "missing"
        now < at -> "future"
        now - at < 1000 -> "under_1s"
        now - at < FRESHNESS_MS -> "under_5s"
        else -> "expired"
    }

    private fun clearCarPlay() {
        carPlay = AndroidAutoNavigationTelemetry.inactive()
        receivedAtMs = null
    }

    companion object {
        const val FRESHNESS_MS = 5_000L
        const val ANDROID_AUTO_OBSERVATION_FRESHNESS_MS = 5_000L

        /**
         * Guiding states. PROCEED_TO_ROUTE is real guidance onto the route once Go was pressed:
         * on the car (11-27 07:45) Apple Maps sent maneuver 11 with a distance and a road in state
         * 6 while parked off the route. It still needs the same complete maneuver as ROUTE_SET.
         */
        private val GUIDING_STATES = setOf(CarPlayRouteGuidanceState.ROUTE_SET, CarPlayRouteGuidanceState.PROCEED_TO_ROUTE)

        fun textDirections(raw: RawCarPlayGuidance?): AndroidAutoNavigationTelemetry.Directions {
            if (raw == null || raw.routeGuidanceState !in GUIDING_STATES) {
                return AndroidAutoNavigationTelemetry.inactive()
            }
            val road = raw.mAfterManeuverRoadName?.trim().orEmpty()
            val value = raw.mDistanceBetweenManeuverDisplayStr?.trim().orEmpty()
            val suffix = when (raw.distanceBetweenManeuverUnits) {
                CarPlayDistanceUnit.METERS -> "m"
                CarPlayDistanceUnit.KILOMETERS -> "km"
                else -> ""
            }
            if (road.isEmpty()) {
                return AndroidAutoNavigationTelemetry.inactive()
            }
            // Report 12-08 (other car, not measured here): Google Maps sent the road and the maneuver
            // with no distance, and was ignored - no arrows, and no cluster map, since the map follows
            // active guidance. A guiding state with a road is a route: publish it without the distance.
            // A distance in an unknown unit is dropped, not guessed.
            val hasDistance = value.isNotEmpty() && suffix.isNotEmpty()
            // The user wants the arrow and the trip figures, not just text (car 11-27): add the
            // mapped maneuver (CarPlayManeuvers) plus the remaining distance and time when they
            // read as plausible. An unmapped maneuver keeps the text-only card.
            val turn = CarPlayManeuvers.turnFor(raw.mManeuverType)
            val remainingM = CarPlayManeuvers.meters(raw.mDistanceRemainingDisplayStr, raw.distanceRemainingUnits)
            val remainingS = raw.mTimeRemainingToDestination.takeIf { it in 1..86_400 }?.toInt()
            return AndroidAutoNavigationTelemetry.Directions(
                active = true, street = road, distance = if (hasDistance) "$value $suffix" else "",
                // The HUD and the card read a numeric distance as "has a maneuver": without a mapped
                // turn it would draw a default arrow, so it stays text-only then.
                distanceM = turn?.takeIf { hasDistance }?.let { CarPlayManeuvers.meters(value, raw.distanceBetweenManeuverUnits) },
                turn = turn?.token.orEmpty(), exitNumber = turn?.roundaboutExit,
                remainingM = remainingM, remainingS = remainingS
            )
        }
    }
}
