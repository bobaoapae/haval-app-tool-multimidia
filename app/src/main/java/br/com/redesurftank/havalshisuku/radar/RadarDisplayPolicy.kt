package br.com.redesurftank.havalshisuku.radar

/** Per-destination visibility. Uses the overspeed flag from the alert engine.
 * Input has already passed TBT priority; filtering must not remove that input from lastAlert
 * or affect sound admission. Demo may override destination switches, never these filters. */
internal object RadarDisplayPolicy {
    data class Outputs(val hud: RadarAlertEngine.Alert?, val theme: RadarAlertEngine.Alert?)

    fun select(
        alert: RadarAlertEngine.Alert?,
        config: RadarConfig,
        showHud: Boolean = config.showOnHud,
        showTheme: Boolean = config.showOnTheme
    ): Outputs = Outputs(
        alert?.takeIf { showHud && (!config.hudOnlyOverLimit || it.over) },
        alert?.takeIf { showTheme && (!config.themeOnlyOverLimit || it.over) }
    )
}
