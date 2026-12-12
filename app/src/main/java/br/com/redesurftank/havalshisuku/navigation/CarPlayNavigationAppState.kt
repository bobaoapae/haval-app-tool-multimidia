package br.com.redesurftank.havalshisuku.navigation

/**
 * CarPlay's own "turn-by-turn is running" state (AirPlay app states), as the OEM service reports it
 * in `ICarPlayServiceCallback.onAppStatesChanged(appState, entity, speechMode)`. Separate from route
 * guidance: an app may navigate without sending any guidance (Waze, car 12-12 19:21: an active route
 * gave only "no route"). It says that the phone navigates, never which app. Pure; one thread.
 *
 * The OEM service reports changes only and nothing on registering, and it reports "nobody" when the
 * CarPlay session ends, so every session starts over.
 */
class CarPlayNavigationAppState {
    var phoneNavigating: Boolean = false
        private set

    /** Returns true when [phoneNavigating] changed. Calls and Siri (other app states) are ignored. */
    fun onAppState(appState: Int, entity: Int): Boolean {
        if (appState != APP_STATE_NAVIGATION) return false
        return set(entity == ENTITY_PHONE)
    }

    /** The service is gone. Returns true when [phoneNavigating] changed. */
    fun reset(): Boolean = set(false)

    private fun set(value: Boolean): Boolean {
        if (phoneNavigating == value) return false
        phoneNavigating = value
        return true
    }

    companion object {
        /** CarPlayResourceManager.appStateChanged: 0 = phone call, 1 = navigation, 2 = speech. */
        const val APP_STATE_NAVIGATION = 1
        /** CpConst.CarPlayEntity: 0 = nobody, 1 = controller (the phone), 2 = accessory (the car). */
        const val ENTITY_PHONE = 1
    }
}
