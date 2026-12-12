package br.com.redesurftank.havalshisuku.navigation

/**
 * When the CarPlay map on display 3 is wanted: the same rules as Android Auto's map
 * (AndroidAutoClusterController.wantsOutput), with CarPlay's inputs. Pure.
 */
object CarPlayMapDemandPolicy {
    data class Inputs(
        /** "Mapa no cluster" in the CarPlay card. */
        val settingOn: Boolean,
        /** The theme asked (`setCarPlayClusterMapEnabled(true)`). */
        val requested: Boolean,
        /** `app.carplay.session` = active. */
        val sessionActive: Boolean,
        /** CarPlay is guiding. */
        val navigating: Boolean,
        /** No other source owns navigation (first to share wins). */
        val mayShowMap: Boolean,
        /** An app (or CarPlay itself) is on display 1 or 3: the map would draw over it. */
        val secondaryAppActive: Boolean = false,
        /** The car's main screen is off (MainScreenGate): the D3 layer is hidden, the map closes at once. */
        val mainScreenOff: Boolean = false,
        /** CarPlay says that the phone navigates, even when the app sends no guidance (Waze). */
        val phoneNavigating: Boolean = false
    ) {
        /** A trip is on, with or without guidance. */
        val onRoute: Boolean get() = navigating || phoneNavigating
    }

    enum class Action { SHOW, KEEP, HIDE_AFTER_DEBOUNCE, HIDE_NOW }

    fun wanted(inputs: Inputs): Boolean = with(inputs) {
        settingOn && requested && sessionActive && onRoute && mayShowMap && !secondaryAppActive && !mainScreenOff
    }

    /**
     * [shown]: the map is currently wanted. A navigation gap alone (re-routing) hides only after
     * the debounce, like Android Auto; any other reason hides at once.
     */
    fun decide(inputs: Inputs, shown: Boolean): Action = when {
        wanted(inputs) -> if (shown) Action.KEEP else Action.SHOW
        !shown -> Action.KEEP
        inputs.copy(navigating = true).let(::wanted) -> Action.HIDE_AFTER_DEBOUNCE
        else -> Action.HIDE_NOW
    }
}
