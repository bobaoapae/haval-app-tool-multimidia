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

    fun wanted(inputs: Inputs): Boolean = with(inputs) {
        settingOn && requested && sessionActive && navigating && !secondaryAppActive && !mainScreenOff
    }
}
