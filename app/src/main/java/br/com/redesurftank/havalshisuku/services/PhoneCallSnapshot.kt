package br.com.redesurftank.havalshisuku.services

/**
 * One call as the theme sees it. [state] is idle, ringing or active (contract v1.0),
 * [startElapsedMs] is on the elapsedRealtime clock and null until the call is answered.
 * Holders compare snapshots by identity, so a source must keep the same instance while
 * nothing changed.
 */
internal class PhoneCallSnapshot(
        val state: String,
        val name: String,
        val number: String,
        val startElapsedMs: Long?,
        val hangup: (() -> Unit)? = null
) {
    @Volatile var photo = ""

    companion object {
        const val IDLE = "idle"
        const val RINGING = "ringing"
        const val ACTIVE = "active"

        val idle = PhoneCallSnapshot(IDLE, "", "", null)

        /** The car's phone service wins; a call notification fills in when it has no call. */
        fun select(car: PhoneCallSnapshot?, notification: PhoneCallSnapshot?): PhoneCallSnapshot? =
                car?.takeIf { it.state != IDLE }
                        ?: notification?.takeIf { it.state != IDLE }
                        ?: car
                        ?: notification

        fun current(): PhoneCallSnapshot? =
                select(CarPhoneCallMonitor.currentCall, BottomBarNotificationListenerService.currentCall)
    }
}
