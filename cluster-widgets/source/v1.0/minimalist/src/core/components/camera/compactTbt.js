import { div, span } from '../../../../../shared/utils/createElement.js';
import {
    TBT_TURN_ANGLES, TBT_TURN_GLYPHS, TBT_TURN_SVGS, angledTurnSvg, resolveTurnIcon
} from '../../../../../shared/tbt/tbtTurnIcons.js';

/**
 * One-line turn-by-turn for the top of the cluster: the "Compacto" choice of the camera's
 * "Turn-by-turn" option, used while the camera covers the map. Same data and icons as the shared
 * card (the host draws that one), without lanes, trip figures or radar. Stateless like it: the
 * caller hands over the directions.
 */
export function createCompactTbt() {
    const glyph = span({ className: 'camera-tbt-glyph' });
    const distance = span({ className: 'camera-tbt-distance' });
    const street = span({ className: 'camera-tbt-street' });
    const element = div({ className: 'camera-tbt-compact', children: [glyph, distance, street] });
    element.style.display = 'none';

    let lastDirections = null;
    let enabled = false;

    const render = () => {
        const d = lastDirections || {};
        const active = d.active === true || d.active === 'true';
        element.style.display = enabled && active ? 'flex' : 'none';
        if (!enabled || !active) return;

        const distanceM = d.distance_m;
        const hasDistanceM = distanceM != null && distanceM !== '' && Number.isFinite(Number(distanceM));
        // Text-only guidance (CarPlay) has no confirmed maneuver: no invented arrow.
        const textOnly = !String(d.turn || '').trim() && (d.turn_id == null || d.turn_id === '') && !hasDistanceM;
        glyph.style.display = textOnly ? 'none' : '';
        if (!textOnly) {
            const turn = resolveTurnIcon(String(d.turn || '').toUpperCase());
            const svg = TBT_TURN_SVGS[turn] ||
                (TBT_TURN_ANGLES[turn] != null ? angledTurnSvg(TBT_TURN_ANGLES[turn]) : '');
            if (svg) glyph.innerHTML = svg;
            else glyph.textContent = TBT_TURN_GLYPHS[turn] || '➤';
        }
        distance.textContent = d.distance || (hasDistanceM ? `${Math.round(Number(distanceM))} m` : '');
        street.textContent = d.street || '';
    };

    return {
        element,
        /** Shows or hides the line; while hidden it does no work. */
        setEnabled: (on) => {
            if (on === enabled) return;
            enabled = on;
            render();
        },
        update: (directions) => {
            lastDirections = directions;
            if (enabled) render();
        }
    };
}
