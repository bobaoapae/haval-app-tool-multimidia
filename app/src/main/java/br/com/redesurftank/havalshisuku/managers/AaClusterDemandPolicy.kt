package br.com.redesurftank.havalshisuku.managers

/** When the Android Auto map is wanted on display 3. Pure; AndroidAutoClusterController applies it. */
object AaClusterDemandPolicy {
    data class Inputs(
        /** Telas: "Iniciar projeção AA ou CarPlay no cluster..." (CLUSTER_SHOW_NAVIGATION). */
        val settingOn: Boolean,
        /** The theme asked (`setAaClusterMapEnabled(true)`). */
        val requested: Boolean,
        val sessionActive: Boolean,
        val navigating: Boolean,
        /** An app on D1/D3 has the cluster; the map steps aside. */
        val secondaryAppActive: Boolean,
        /** The car's main screen is off (MainScreenGate): the D3 layer is hidden, the map closes. */
        val mainScreenOff: Boolean = false
    )

    enum class D3Action { NONE, ADOPT_RUNNING_STREAM, WATCH_START }

    /**
     * D3 wants the map and its view is up. The stream may already run for a hub widget, and the Service
     * announces LIVE only once per stream: D3 has to take the running one over itself.
     */
    fun onD3Shown(attached: Boolean, delivered: Boolean, streamLive: Boolean, recoveryArmed: Boolean): D3Action = when {
        attached || !delivered -> D3Action.NONE
        streamLive -> D3Action.ADOPT_RUNNING_STREAM
        recoveryArmed -> D3Action.NONE
        else -> D3Action.WATCH_START
    }

    fun wanted(inputs: Inputs): Boolean = with(inputs) {
        settingOn && requested && sessionActive && navigating && !secondaryAppActive && !mainScreenOff
    }
}
