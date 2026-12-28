package br.com.redesurftank.havalshisuku.projectors

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.webkit.WebView
import br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
import br.com.redesurftank.havalshisuku.managers.AndroidAutoTelemetryKeys
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.models.TbtOwner
import br.com.redesurftank.havalshisuku.models.ThemeTurnByTurn
import br.com.redesurftank.havalshisuku.radar.RadarManager
import org.json.JSONObject

/**
 * The host turn-by-turn card on one projector's theme WebView (docs/architecture/tbt-host-card.md).
 *
 * On each page load it decides who draws the card ([TbtHostCardPolicy.resolveOwner]); when the
 * host does, it injects assets/tbt/hostTbtCard.js (generated from cluster-widgets shared/tbt) and
 * then feeds it directions, radar and the Telas configuration. Main thread only, like the WebView.
 */
internal class TbtHostCard(
    private val context: Context,
    private val preferences: SharedPreferences,
    private val log: (String, Map<String, Any?>) -> Unit
) {
    private var theme: ThemeTurnByTurn? = null
    private var injectedInto: WebView? = null

    fun isEnabled(): Boolean = AndroidAutoClusterController.navigationShownOnTheme()

    /** A new page is loading: whatever was injected went with the old one. */
    fun onPageStarted() {
        injectedInto = null
    }

    /**
     * Injects the card when [spec] (the loaded theme's `<TurnByTurn>`) resolves to the host. The
     * owner comes from the theme metadata the projector set before loading the page, the same
     * answer the theme already got from getTurnByTurnHost during its init.
     */
    fun onPageFinished(webView: WebView, url: String?, spec: ThemeTurnByTurn?, isLegacySport: Boolean) {
        injectedInto = null
        if (url == "about:blank") return
        val settings = TbtHostCardSettings.read(preferences)
        if (TbtHostCardPolicy.resolveOwner(spec, isLegacySport, settings.hostReplacesThemeCard) != TbtOwner.HOST) return
        val script = asset(context) ?: return
        theme = spec
        val config = TbtHostCardPolicy.configJson(settings, spec)
        val js = buildString {
            append(script)
            append("\n;(function(){var t=window.__impulseTbt;if(!t)return;")
            append("t.configure(").append(config).append(");")
            append("t.update(").append(JSONObject.quote(shownDirections(currentDirections()))).append(");")
            append("t.setRadar(").append(JSONObject.quote(currentRadar())).append(");")
            append("t.setPicture(").append(shownPicture()).append(");")
            append("})();")
        }
        webView.evaluateJavascript(js, null)
        injectedInto = webView
        log("tbt_host_card", mapOf("action" to "inject", "config" to config, "enabled" to isEnabled()))
    }

    /** Directions and radar for the host card; other keys are ignored. */
    fun onData(webView: WebView?, key: String, value: String) {
        if (webView == null || webView !== injectedInto) return
        when (key) {
            AndroidAutoTelemetryKeys.DIRECTIONS -> call(webView, "update", JSONObject.quote(shownDirections(value)))
            RadarManager.KEY -> call(webView, "setRadar", JSONObject.quote(value))
        }
    }

    /** [CarPlayTurnCard] has a new picture, or none, of the phone's own turn card. */
    fun onPicture(webView: WebView?) {
        if (webView == null || webView !== injectedInto) return
        call(webView, "setPicture", shownPicture())
    }

    /** A Telas setting changed: apply it at once, without a reload. */
    fun onPreferenceChanged(webView: WebView?, key: String?) {
        if (webView == null || webView !== injectedInto || key == null) return
        when (key) {
            SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION.key -> {
                call(webView, "update", JSONObject.quote(shownDirections(currentDirections())))
                call(webView, "setPicture", shownPicture())
            }
            in TbtHostCardSettings.LAYOUT_KEYS -> {
                val config = TbtHostCardPolicy.configJson(TbtHostCardSettings.read(preferences), theme)
                call(webView, "configure", config)
                log("tbt_host_card", mapOf("action" to "configure", "config" to config))
            }
        }
    }

    /** "Mostrar no cluster" in Telas: a sample maneuver on the host card only. */
    fun showSample(webView: WebView?): Boolean {
        if (webView == null || webView !== injectedInto) return false
        call(webView, "showSample", TbtHostCardPolicy.SAMPLE_MS.toString())
        log("tbt_host_card", mapOf("action" to "sample"))
        return true
    }

    fun clear() {
        injectedInto = null
    }

    private fun call(webView: WebView, method: String, argument: String) {
        webView.evaluateJavascript(
            "window.__impulseTbt&&window.__impulseTbt.$method($argument);",
            null
        )
    }

    // The same gate ThemeBridgeImpl.forTheme applies to themes that draw their own card.
    private fun shownDirections(value: String): String =
        if (isEnabled()) value else AndroidAutoClusterController.INACTIVE_DIRECTIONS_JSON

    private fun shownPicture(): String = if (isEnabled()) CarPlayTurnCard.json else "null"

    private fun currentDirections(): String = AndroidAutoClusterController.snapshotDirectionsJson()

    private fun currentRadar(): String = RadarManager.snapshotJson()

    companion object {
        private const val TAG = "TbtHostCard"
        private const val ASSET = "tbt/hostTbtCard.js"

        @Volatile private var cachedAsset: String? = null

        /**
         * Set by the live projector (one at a time) so Telas can ask for the sample without a
         * reference to it. Returns true when the active theme uses the host card.
         */
        @Volatile var sampleHandler: (() -> Boolean)? = null

        private fun asset(context: Context): String? {
            cachedAsset?.let { return it }
            return runCatching {
                context.assets.open(ASSET).bufferedReader().use { it.readText() }
            }.onFailure { Log.e(TAG, "Cannot read $ASSET", it) }
                .getOrNull()
                ?.also { cachedAsset = it }
        }

        /** "Mostrar no cluster": true when a projector showed the sample. */
        fun requestSample(): Boolean = sampleHandler?.invoke() ?: false
    }
}

/** The Telas settings of the host card, read from `haval_prefs`. */
internal object TbtHostCardSettings {
    val LAYOUT_KEYS: Set<String> = setOf(
        SharedPreferencesKeys.CLUSTER_TBT_POSITION.key,
        SharedPreferencesKeys.CLUSTER_TBT_X.key,
        SharedPreferencesKeys.CLUSTER_TBT_Y.key,
        SharedPreferencesKeys.CLUSTER_TBT_SCALE.key,
        SharedPreferencesKeys.CLUSTER_TBT_STYLE.key,
        SharedPreferencesKeys.CLUSTER_TBT_OPACITY.key
    )

    /**
     * TODO(owner, 2026-12-04): customization parked. The Personalizar popup did not visibly change
     * the card on the car, so it is gone from Telas and the card always uses the defaults: Topo,
     * 100 %, dark glass at 70 % (frost grain + the native frost over the maps), themes keep their
     * own card. Values stored while the popup existed are ignored. To bring it back, return
     * [readCustomized] here and re-add the button (docs/architecture/tbt-host-card.md §12).
     */
    fun read(prefs: SharedPreferences): TbtHostCardPolicy.Settings = TbtHostCardPolicy.Settings(
        enabled = prefs.getBoolean(SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION.key, true)
    )

    /** The stored Personalizar choices; unused until customization comes back (see [read]). */
    fun readCustomized(prefs: SharedPreferences): TbtHostCardPolicy.Settings = TbtHostCardPolicy.Settings(
        enabled = prefs.getBoolean(SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION.key, true),
        position = TbtHostCardPolicy.Position.parse(
            prefs.getString(SharedPreferencesKeys.CLUSTER_TBT_POSITION.key, null)
        ),
        customCenterX = prefs.getInt(SharedPreferencesKeys.CLUSTER_TBT_X.key, TbtHostCardPolicy.DEFAULT_CENTER_X),
        customTop = prefs.getInt(SharedPreferencesKeys.CLUSTER_TBT_Y.key, TbtHostCardPolicy.DEFAULT_TOP),
        scalePercent = prefs.getInt(SharedPreferencesKeys.CLUSTER_TBT_SCALE.key, TbtHostCardPolicy.DEFAULT_SCALE),
        style = TbtHostCardPolicy.Style.parse(
            prefs.getString(SharedPreferencesKeys.CLUSTER_TBT_STYLE.key, null)
        ),
        opacityPercent = prefs.getInt(SharedPreferencesKeys.CLUSTER_TBT_OPACITY.key, TbtHostCardPolicy.DEFAULT_OPACITY),
        hostReplacesThemeCard = prefs.getBoolean(SharedPreferencesKeys.CLUSTER_TBT_HOST_REPLACES_THEME_CARD.key, false)
    )
}
