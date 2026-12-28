package br.com.redesurftank.havalshisuku.navigation

/**
 * When to be registered for route guidance in the OEM CarPlay service. The service asks the iPhone
 * for guidance (iAP2 0x5200) only when its first listener registers and stops when the last one
 * leaves. The OEM CarPlay app registers when an app starts navigating (NavigationProxy,
 * onAppStatesChanged 1/1) and leaves when it stops; registering earlier makes its request a no-op,
 * so the iPhone is only ever asked before the app navigates. This follows the OEM timing.
 *
 * The service reports state changes only: after connecting, a route may already be running unseen.
 * A short probe settles that: registering replays the current guidance at once. Pure; one thread.
 */
class CarPlayGuidanceRequest {
    enum class Action { NONE, REGISTER, UNREGISTER }

    var registered = false
        private set
    var probing = false
        private set
    private var followsAppState = false

    /** [appStates] false = the app-state callback was refused: stay registered, as before. */
    fun onConnected(appStates: Boolean): Action {
        followsAppState = appStates
        probing = appStates
        registered = true
        return Action.REGISTER
    }

    fun onPhoneNavigating(navigating: Boolean): Action {
        if (!followsAppState) return Action.NONE
        val wasProbing = probing
        probing = false
        if (navigating == registered) {
            // Registered only by the probe, so before the app navigated: the caller asks again.
            return if (navigating && wasProbing) Action.REGISTER else Action.NONE
        }
        registered = navigating
        return if (navigating) Action.REGISTER else Action.UNREGISTER
    }

    /** Guidance with a route arrived while probing: the trip was already running. */
    fun onRouteSeen() {
        probing = false
    }

    fun onProbeEnded(): Action {
        if (!probing) return Action.NONE
        probing = false
        registered = false
        return Action.UNREGISTER
    }

    fun onDisconnected() {
        registered = false
        probing = false
    }
}
