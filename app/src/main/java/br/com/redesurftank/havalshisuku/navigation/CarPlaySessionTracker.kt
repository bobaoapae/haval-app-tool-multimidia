package br.com.redesurftank.havalshisuku.navigation

/**
 * `app.carplay.session` from the OEM CarPlay service's link status (the same GET_LINK_STATUS the
 * dock reads). Active as soon as the link is activated; stopped only after the link has been
 * down for [stopDebounceMs], so a re-link blip doesn't drop the map. Pure; one thread.
 */
class CarPlaySessionTracker(private val stopDebounceMs: Long = 5_000L) {
    var active: Boolean = false
        private set
    private var downSinceMs: Long? = null

    /** [linked] null = unreadable (service gone): counts as down. Returns true when [active] changed. */
    fun onLinkStatus(linked: Boolean?, nowMs: Long): Boolean {
        if (linked == true) {
            downSinceMs = null
            if (active) return false
            active = true
            return true
        }
        if (!active) return false
        val since = downSinceMs ?: nowMs.also { downSinceMs = it }
        if (nowMs - since < stopDebounceMs) return false
        active = false
        downSinceMs = null
        return true
    }

    fun reset() {
        active = false
        downSinceMs = null
    }
}
