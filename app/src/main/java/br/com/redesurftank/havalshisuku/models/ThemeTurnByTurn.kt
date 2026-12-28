package br.com.redesurftank.havalshisuku.models

/**
 * Who draws the cluster's turn-by-turn card for a theme (docs/architecture/tbt-host-card.md).
 *
 * [HOST]: Impulse injects its own card (the shared one) into the theme page.
 * [THEME]: the theme draws its own, which is every theme written before this existed.
 * [NONE]: no card on this theme.
 */
enum class TbtOwner(val wire: String) {
    HOST("host"),
    THEME("theme"),
    NONE("none");

    companion object {
        /** Missing or unknown means [THEME], so an older or third-party theme is never doubled up. */
        fun parse(raw: String?): TbtOwner {
            val value = raw?.trim()?.lowercase() ?: return THEME
            return entries.firstOrNull { it.wire == value } ?: THEME
        }
    }
}

/**
 * The optional `<TurnByTurn owner="host" x="960" y="80" scale="100"/>` element of `theme.xml`
 * (additive to contract v1.0). [centerX] / [top] place the host card in its default Topo position,
 * or null when not given. [scalePercent] is parsed but unused.
 */
data class ThemeTurnByTurn(
    val owner: TbtOwner,
    val centerX: Int? = null,
    val top: Int? = null,
    val scalePercent: Int? = null
) {
    companion object {
        fun fromAttributes(owner: String?, x: String?, y: String?, scale: String?): ThemeTurnByTurn =
            ThemeTurnByTurn(
                owner = TbtOwner.parse(owner),
                centerX = x?.trim()?.toIntOrNull(),
                top = y?.trim()?.toIntOrNull(),
                scalePercent = scale?.trim()?.toIntOrNull()
            )
    }
}
