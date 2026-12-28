package br.com.redesurftank.havalshisuku.ui.navigation

/**
 * One-shot requests that arrive with the intent that opens MainActivity, for screens deep inside
 * the settings tabs. Set in MainActivity.onCreate, consumed by the screen that honours it.
 */
object PendingSettingsRequest {
    /** The bar's override popup asked to open the bottom bar configuration (BottomBarConfigDialog). */
    @Volatile
    private var openBottomBarConfig = false

    fun requestBottomBarConfig() {
        openBottomBarConfig = true
    }

    /** True once after [requestBottomBarConfig]; later calls return false. */
    fun consumeBottomBarConfig(): Boolean {
        val pending = openBottomBarConfig
        openBottomBarConfig = false
        return pending
    }
}
