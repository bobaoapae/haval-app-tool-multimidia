/**
 * Who draws the turn-by-turn card on this page (docs/architecture/tbt-host-card.md).
 *
 * A theme that declares <TurnByTurn owner="host"/> in theme.xml asks the host
 * through window.Android.getTurnByTurnHost() (bridge 1.0.3). True when Impulse
 * draws the card (`host`) or wants none (`none`): the theme then mounts no card
 * of its own. Older hosts, the browser preview and any failure answer false,
 * and the theme keeps its own card exactly as before.
 */
export function hostOwnsTurnByTurn(android) {
    if (!android || typeof android.getTurnByTurnHost !== 'function') return false;
    try {
        const state = JSON.parse(android.getTurnByTurnHost());
        return !!state && (state.owner === 'host' || state.owner === 'none');
    } catch (e) {
        return false;
    }
}
