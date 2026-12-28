package br.com.redesurftank.havalshisuku.managers

/**
 * "Iniciar serviço na projeção no cluster" fires once per trip and source when the cluster map
 * starts streaming. The map can hide and show again within one trip (an app on D1/D3, the
 * Presentation being recreated), and each re-show must not launch the service on the main
 * screen again. A source's claim is released when its navigation or session ends.
 *
 * The bar's service does the launch. A map that shows before it is up (boot) is not a start yet:
 * it waits here and the service takes it when it is ready, unless the trip ended first.
 */
object ClusterServiceStartLatch {
    private val claimed = HashSet<String>()
    private val waiting = LinkedHashMap<String, String>()

    /** True the first time [source] asks during a trip. */
    @Synchronized
    fun claim(source: String): Boolean = claimed.add(source)

    /** Like [claim], but with no service to launch it ([ready]) the request only waits. */
    @Synchronized
    fun request(source: String, reason: String, ready: Boolean): Boolean {
        if (ready) {
            waiting.remove(source)
            return claim(source)
        }
        if (source !in claimed) waiting[source] = reason
        return false
    }

    /** The requests (source to reason) that came before the service; each is handed over once. */
    @Synchronized
    fun takeWaiting(): Map<String, String> = LinkedHashMap(waiting).also { waiting.clear() }

    @Synchronized
    fun release(source: String) {
        claimed.remove(source)
        waiting.remove(source)
    }

    const val ANDROID_AUTO = "android_auto"
    const val CARPLAY = "carplay"
}
