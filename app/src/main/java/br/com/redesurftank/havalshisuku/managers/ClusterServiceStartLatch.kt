package br.com.redesurftank.havalshisuku.managers

/**
 * "Iniciar serviço na projeção no cluster" fires once per trip and source when the cluster map
 * starts streaming. The map can hide and show again within one trip (an app on D1/D3, the
 * Presentation being recreated), and each re-show must not launch the service on the main
 * screen again. A source's claim is released when its navigation or session ends.
 */
object ClusterServiceStartLatch {
    private val claimed = HashSet<String>()

    /** True the first time [source] asks during a trip. */
    @Synchronized
    fun claim(source: String): Boolean = claimed.add(source)

    @Synchronized
    fun release(source: String) {
        claimed.remove(source)
    }

    const val ANDROID_AUTO = "android_auto"
    const val CARPLAY = "carplay"
}
