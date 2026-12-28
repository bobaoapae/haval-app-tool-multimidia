package br.com.redesurftank.havalshisuku.managers

/**
 * When [ServiceManager] fetches the voice-adapter binders (IVehicle, IDvr, IVehicleModel) again.
 *
 * Since release 89 the init goes on without them when com.beantechs.voice.adapter is not up yet,
 * and nothing fetched them later: windows, sunroof and curtain stayed silent until the next boot.
 * Each user of the binders now asks for them first; this decides whether a lookup is due.
 */
object VoiceAdapterBinderPolicy {

    /** A lookup is due when any of the three binders is missing or dead. */
    @JvmStatic
    fun needsRefresh(vehicleAlive: Boolean, dvrAlive: Boolean, modelAlive: Boolean): Boolean =
        !vehicleAlive || !dvrAlive || !modelAlive

    /**
     * At most one lookup per [minIntervalMs]: a binder that never exists on a car (IDvr, say) must
     * not cost a lookup on every speed event. [lastAttemptMs] = 0 means never tried.
     */
    @JvmStatic
    fun mayAttempt(nowMs: Long, lastAttemptMs: Long, minIntervalMs: Long): Boolean =
        lastAttemptMs == 0L || nowMs - lastAttemptMs >= minIntervalMs || nowMs < lastAttemptMs
}
