package br.com.redesurftank.havalshisuku.streams

/** When CarPlay's map is offered to, and decoded for, the hub's widgets. Pure; [CarPlayHubMap] applies it. */
object CarPlayHubMapPolicy {
    data class Inputs(
        /** The phone is sending its cluster stream. */
        val streamConfigured: Boolean,
        val sessionActive: Boolean,
        /** CarPlay is guiding, or stopped only a moment ago. */
        val guiding: Boolean,
        /** [ImpulseStreams.mapWithoutRoute]. */
        val mapWithoutRoute: Boolean,
        val androidAutoLinked: Boolean,
        /** No other source owns navigation. */
        val mayShowMap: Boolean,
        val gpuReady: Boolean,
        /** A widget is asking for the map. */
        val widgetAsks: Boolean,
        /** The car's main screen is off (MainScreenGate): nobody sees the widget. */
        val mainScreenOff: Boolean
    )

    /**
     * Linked but not guiding: the map still shows when wanted, unless Android Auto is linked too -
     * with nobody guiding, AA keeps the map (it was the only source before CarPlay).
     */
    fun available(inputs: Inputs): Boolean = with(inputs) {
        streamConfigured && sessionActive && mayShowMap && gpuReady &&
            (guiding || (mapWithoutRoute && !androidAutoLinked))
    }

    /** Decode now. Screen off stops only this, like Android Auto: the widget may keep asking. */
    fun wanted(inputs: Inputs): Boolean = available(inputs) && inputs.widgetAsks && !inputs.mainScreenOff
}
