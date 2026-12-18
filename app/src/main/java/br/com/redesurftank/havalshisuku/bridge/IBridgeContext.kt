package br.com.redesurftank.havalshisuku.bridge

import android.content.SharedPreferences
import android.webkit.WebView

interface IBridgeContext {
    val webView: WebView?
    val preferences: SharedPreferences
    val subscribedKeys: MutableSet<String>
    fun runOnUiThread(action: Runnable)
    fun updateWarningUI(isActive: Boolean)
    val isWarningActive: Boolean
    val isWarningDismissed: Boolean
    fun dismissWarnings()
    // No setCardId: the active card is owned by the car and flows one way only,
    // car -> backend -> theme via window.onCardChanged(cardId). A frontend->backend
    // card channel gave currentCard two writers and let a theme's view of the card
    // overwrite the car's.
    fun saveClusterDisplay(value: String)
    fun updateHeartbeat()
    fun refreshDisplayBounds()
    /** `setClusterCamera` (bridge 1.0.4): the car camera under the theme, in cluster pixels. */
    fun setClusterCamera(visible: Boolean, view: String, x: Int, y: Int, width: Int, height: Int) {}
    fun setNativeMaskState(maskName: String, visible: Boolean) {}
    fun setNativeMasksConfig(jsonConfig: String) {}
    fun getExtendedTelemetryValue(key: String): String? = null
    fun onThemeSubscriptionsChanged() {}
    /**
     * True while the host card replaces this theme's own card ("Permitir que o tema use o próprio
     * card" off): the theme then reads the directions as inactive and hides its card.
     */
    fun themeTurnByTurnReplaced(): Boolean = false
    /** `getTurnByTurnHost()` answer (bridge 1.0.3). Default: the theme draws its own card. */
    fun turnByTurnHostJson(): String =
        br.com.redesurftank.havalshisuku.projectors.TbtHostCardPolicy.hostStateJson(
            br.com.redesurftank.havalshisuku.models.TbtOwner.THEME,
            true
        )
}
