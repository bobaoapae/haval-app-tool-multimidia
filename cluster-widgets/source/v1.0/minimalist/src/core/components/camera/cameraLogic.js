// Pure rules of the "Câmera" menu: options, geometry and when the camera is on screen.
// No DOM and no bridge here, so dev/check-minimalist-camera.mjs can run it under node.

export const CAMERA_MENU_ID = 'option_camera';

// First value of each option is its default. Two pages: the main list, and "Avançado", a popup
// opened from it ([opens] moves between them; BACK also leaves Avançado).
export const CAMERA_OPTIONS = [
    { id: 'camera_source', page: 'main', label: 'Câmera', stateKey: 'cameraSource', values: ['avm360', 'principal', 'ambas'], labels: ['360°', 'Principal', 'Ambas'], centeredOnly: ['ambas'] },
    { id: 'camera_position', page: 'main', label: 'Posição', stateKey: 'cameraPosition', values: ['direita', 'centro'], labels: ['Direita', 'Centro'] },
    // When the camera is up: only on its own menu item, or pinned. Pinned only centred, so the whole
    // option is greyed out (and skipped) on the right: it would have one value.
    // "Em curvas" / "Ponto cego" / "Ambos" were removed (1.0.16): the camera lingered after them. A
    // value saved by an older version is not on offer any more and falls back to the default.
    { id: 'camera_show', page: 'main', label: 'Mostrar', stateKey: 'cameraShow', values: ['menu', 'sempre'], labels: ['Neste menu', 'Sempre'], centeredOnly: ['sempre'], onlyCentered: true },
    { id: 'camera_advanced', page: 'main', label: 'Avançado', opens: 'advanced' },
    { id: 'camera_over_map', page: 'advanced', label: 'Sobrepor mapa', stateKey: 'cameraOverMap', values: ['nao', 'sim'], labels: ['Não', 'Sim'], onlyCentered: true },
    // What the turn-by-turn card does while the camera covers the map (only then: it is the map's
    // companion): hidden, one compact line at the top (drawn by this theme), or the usual card.
    { id: 'camera_directions', page: 'advanced', label: 'Turn-by-turn', stateKey: 'cameraDirections', values: ['ocultar', 'compacto', 'padrao'], labels: ['Ocultar', 'Compacto', 'Padrão'], onlyCentered: true, onlyOverMap: true },
    // Drawn by the app on every camera picture (bridge 1.0.5, setClusterCameraVision).
    { id: 'camera_night', page: 'advanced', label: 'Melhoria noturna', stateKey: 'cameraNight', values: ['sim', 'nao'], labels: ['Sim', 'Não'], vision: true },
    { id: 'camera_back', page: 'advanced', label: 'Voltar', opens: 'main' }
];

// The car composes one 1760x720 picture: a 700px top view, then the 1056px selected view.
const SOURCES = {
    avm360: { variant: 'birdseye', aspect: 700 / 720 },
    principal: { variant: 'camera', aspect: 1056 / 720 },
    // Both, side by side; the app gives each its own pane. Centred only: too small on the right.
    ambas: { variant: 'full', aspect: (700 + 1056) / 720 }
};

// A narrow column on the right, clear of the odometer above and the range and regen readings
// below. The app softens its edges (ClusterCameraHost).
const RIGHT_BOX = { x: 1360, y: 95, width: 560, height: 565 };
// The soft edges the app gives a side picture (ClusterCameraHost, GlFanout), as a share of its
// width and in px; dev/check-minimalist-camera.mjs keeps them in step.
export const SIDE_FADE_LEFT = 0.45;
export const SIDE_FADE_TOP_BOTTOM = 48;

/** How much of a side picture shows at [t] (0..1) along its left fade: the side masks' curve. */
export function sideFadeAlpha(t) {
    if (t <= 0) return 0;
    if (t >= 1) return 1;
    if (t < 0.5725) return 0.588 * (t / 0.5725) ** 2;
    return 0.588 + 0.412 * ((t - 0.5725) / 0.4275);
}

// Where the app stops the AA / CarPlay map for the car's own card (AaClusterVideoHost:
// NATIVE_CARD_LEFT + CARD_EDGE_FADE_WIDTH); dev/check-minimalist-camera.mjs keeps them in step.
export const NATIVE_CARD_MAP_RIGHT = 1498;
export const NATIVE_CARD_FADE_WIDTH = 154;

/** The area the map takes between the theme's bars ([insets], as given to setAppDefaultDimensions). */
export function mapArea(insets) {
    return { x: 0, y: insets.top, width: 1920, height: 720 - insets.top - insets.bottom };
}

/** The whole picture, as large as [box] allows. */
function fit(aspect, box) {
    return {
        width: Math.round(Math.min(box.width, box.height * aspect)),
        height: Math.round(Math.min(box.height, box.width / aspect))
    };
}

/** The values on offer at [position]: some exist only for a centred camera. */
export function optionValues(option, position) {
    if (!option.centeredOnly || position === 'centro') return option.values;
    return option.values.filter((value) => !option.centeredOnly.includes(value));
}

/**
 * What an option shows and uses: on the right a saved "Ambas" stands for 360°, and a saved
 * "Sempre" for "Neste menu".
 */
export function effectiveValue(option, current, position) {
    return optionValues(option, position).includes(current) ? current : option.values[0];
}

/**
 * Never cropped. Centred: the full height of the map's [area], in the middle of the cluster (the
 * theme paints black beside it). Right: against the right edge, nothing painted around it.
 * The app tells the two apart by the rectangle being centred or not.
 */
export function cameraPlacement(source, position, area) {
    const { variant, aspect } = SOURCES[effectiveValue(CAMERA_OPTIONS[0], source, position)];
    const centered = position === 'centro';
    const box = centered ? area : RIGHT_BOX;
    const { width, height } = fit(aspect, box);
    const x = centered ? box.x + Math.round((box.width - width) / 2) : box.x + box.width - width;
    const y = box.y + Math.round((box.height - height) / 2);
    return { variant, x, y, width, height };
}

/** [vision]: the app takes the image options (bridge 1.0.5); without it they are greyed out. */
export function isOptionEnabled(option, position, overMap, vision = true) {
    if (option.vision && !vision) return false;
    if (option.onlyCentered && position !== 'centro') return false;
    return !option.onlyOverMap || overMap === 'sim';
}

/** The options of [page] that can be focused. */
export function pageOptions(page, position, overMap, vision = true) {
    return CAMERA_OPTIONS.filter((o) => o.page === page && isOptionEnabled(o, position, overMap, vision));
}

/** Next enabled option of [page] above (-1) or below (+1), wrapping. */
export function stepOption(currentId, step, position, overMap, page = 'main', vision = true) {
    const ids = pageOptions(page, position, overMap, vision).map((o) => o.id);
    const index = ids.indexOf(currentId);
    if (index === -1) return ids[0];
    return ids[(index + step + ids.length) % ids.length];
}

export function nextValue(option, current, position) {
    const values = optionValues(option, position);
    const index = values.indexOf(effectiveValue(option, current, position));
    return values[(index + 1) % values.length];
}

/**
 * On the right the camera always shows, over a running map too.
 * Centred it takes the map's area, so only one of them is up; "Sobrepor mapa" decides who wins:
 *  - sim: the camera does, drawn over the map;
 *  - nao: the map does, and the camera steps aside while one is on the cluster.
 * "Mostrar" adds to the menu item: "sempre" pins it.
 * The theme stops asking for the map only while the camera is pinned: merely passing over the
 * menu item, or a curve, must not stop it, since starting it again takes seconds.
 * A camera that never shows a picture ([cameraFailed]) wins nothing: the map and its
 * turn-by-turn card come back, while the camera is still asked for ([ask]) in case it returns.
 */
export function cameraView(s) {
    const selected = Number(s.cardId) === 1 && s.screen === 'main_menu' && s.focusedMenuItem === CAMERA_MENU_ID;
    const centered = s.position === 'centro';
    const pinned = centered && s.mode === 'sempre';
    // A warning takes the right side: a side picture goes, a centred one is cut short of it.
    const wanted = (!s.warning || centered) && s.clusterEnabled !== false && (selected || pinned);
    const overMap = centered && s.overMap === 'sim';
    const covers = overMap && !s.cameraFailed;
    const hiddenByMap = wanted && centered && !covers && !!s.projection;
    return {
        selected: selected && wanted,
        wanted,
        hiddenByMap,
        show: wanted && !hiddenByMap,
        // The host keeps trying a failed camera under the map.
        ask: wanted && (!hiddenByMap || overMap),
        // The camera covers the map: the turn-by-turn card follows the "Turn-by-turn" option.
        coversMap: wanted && covers,
        blocksMap: wanted && pinned && covers
    };
}

/** A camera asked for and still without a picture after this long has failed. */
export const CAMERA_GIVE_UP_MS = 10000;

/**
 * Tells a camera that is slow to start from one that does not come. [update] takes each host
 * state; [onChange] runs when the camera fails. Only a picture (or no longer asking) clears it:
 * the host retries every few seconds, and "starting" again must not take the map back each time.
 */
export function createCameraWatch(onChange, timers = globalThis) {
    let failed = false;
    let timer = null;
    const stop = () => {
        timers.clearTimeout(timer);
        timer = null;
    };
    return {
        failed: () => failed,
        update(hostState) {
            if (hostState !== 'starting' && hostState !== 'unavailable') {
                stop();
                failed = false;
                return;
            }
            if (failed || timer !== null) return;
            timer = timers.setTimeout(() => {
                timer = null;
                failed = true;
                onChange();
            }, CAMERA_GIVE_UP_MS);
        },
        cleanup: stop
    };
}
