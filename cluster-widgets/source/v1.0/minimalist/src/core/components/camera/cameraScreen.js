import { getState, setState, subscribe } from '../../state.js';
import { div, span } from '../../../../../shared/utils/createElement.js';
import { loadPref, loadPrefIn, savePref } from '../../../../../shared/utils/preferences.js';
import {
    CAMERA_OPTIONS, NATIVE_CARD_FADE_WIDTH, NATIVE_CARD_MAP_RIGHT, SIDE_FADE_LEFT,
    SIDE_FADE_TOP_BOTTOM, cameraPlacement, cameraView, effectiveValue, isOptionEnabled, mapArea,
    nextValue, pageOptions, sideFadeAlpha, stepOption
} from './cameraLogic.js';
import { createCompactTbt } from './compactTbt.js';
import { createCameraTriggers } from './cameraTriggers.js';

// Scrolling past "Câmera" in the menu must not stop and restart the map.
const MAP_BLOCK_SETTLE_MS = 1200;
// "OK para config" is a reminder: it leaves the picture clear after a while.
const HINT_MS = 5000;
// "Câmera oculta pelo mapa" is news, not a state: it goes away by itself.
const NOTICE_MS = 4000;
const HIDDEN_BY_MAP = 'Câmera oculta pelo mapa';

const STATE_KEYS = [
    'cardId', 'screen', 'focusedMenuItem', 'menuFocusArea', 'clusterEnabled', 'warningActive',
    'warningDismissed', 'cameraSource', 'cameraPosition', 'cameraOverMap', 'cameraShow',
    'cameraCurve', 'cameraBlindSpot',
    'cameraDirections', 'cameraNight', 'cameraConfigPage',
    'cameraConfigFocus', 'clusterCameraState', 'projectionMirrorInDash', 'carPlayInDash',
    'aaClusterInDash', 'carPlayClusterInDash', 'projectionPreparingD3',
    // What moves the theme's bars, and with them the map's area.
    'topBarVisibility', 'bottomBarVisibility', 'mapInDash', 'appInDash'
];

const hostCamera = () =>
    typeof window.Android?.setClusterCamera === 'function' ? window.Android : null;

/** The image options are the app's from bridge 1.0.5 (only the night one now: detection is parked). */
const hostVision = () =>
    typeof window.Android?.setClusterCameraVision === 'function' ? window.Android : null;
const visionSupported = () => !!hostVision() || process.env.NODE_ENV === 'development';

/** Tells the app the saved image options; it keeps them, so once per load and on each change. */
let sentVision = '';
function sendVision() {
    const night = getState('cameraNight') === 'sim';
    const key = `${night}`;
    if (key === sentVision || !hostVision()) return;
    sentVision = key;
    // Detection is parked (owner 2026-12-11): always off; a value saved before stays unused.
    hostVision().setClusterCameraVision(night, false);
}

/** The camera under the theme exists from bridge 1.0.4; the simulator fakes it. */
export function isCameraSupported() {
    return !!hostCamera() || process.env.NODE_ENV === 'development';
}

/**
 * A CSS mask for the right side panel ([width] px, against the right edge): opaque, except where
 * the app lets a side picture at [hole] show, and thinned by exactly that much.
 */
function sidePanelMask(width, hole) {
    const picture = document.createElement('canvas');
    picture.width = hole.width;
    picture.height = hole.height;
    const p = picture.getContext('2d');
    const across = p.createLinearGradient(0, 0, hole.width * SIDE_FADE_LEFT, 0);
    for (let i = 0; i <= 12; i++) across.addColorStop(i / 12, `rgba(0,0,0,${sideFadeAlpha(i / 12)})`);
    p.fillStyle = across;
    p.fillRect(0, 0, hole.width, hole.height);
    p.globalCompositeOperation = 'destination-in';
    const edge = SIDE_FADE_TOP_BOTTOM / hole.height;
    const down = p.createLinearGradient(0, 0, 0, hole.height);
    [[0, 0], [edge, 1], [1 - edge, 1], [1, 0]].forEach(([at, a]) => down.addColorStop(at, `rgba(0,0,0,${a})`));
    p.fillStyle = down;
    p.fillRect(0, 0, hole.width, hole.height);

    const mask = document.createElement('canvas');
    mask.width = width;
    mask.height = 720;
    const m = mask.getContext('2d');
    m.fillStyle = '#000';
    m.fillRect(0, 0, width, 720);
    m.globalCompositeOperation = 'destination-out';
    m.drawImage(picture, hole.x - (1920 - width), hole.y);
    return mask.toDataURL();
}

function restoreSettings() {
    CAMERA_OPTIONS.filter((o) => o.stateKey).forEach((o) => {
        // "Mostrar" replaces "Sempre visível": a pinned camera stays pinned.
        const fallback = o.stateKey === 'cameraShow' && loadPref('cameraAlways', 'nao') === 'sim'
            ? 'sempre'
            : o.values[0];
        setState(o.stateKey, loadPrefIn(o.stateKey, o.values, fallback));
    });
}

/**
 * The native camera sits UNDER the WebView, so the theme only leaves a hole for it and draws
 * around and on top: the fade (backdrop, in the mask layer), the texts (element, above the
 * dashboard) and the options (menu, in the same slot as Ajustes and Informações).
 * [getInsets] returns the {top, bottom} the theme's bars take.
 */
export function createCameraScreen(getInsets) {
    restoreSettings();
    setState('cameraConfigFocus', CAMERA_OPTIONS[0].id);

    // Black left and right of a centred picture; on the right nothing is painted around it.
    const before = div({ className: 'camera-surround' });
    const after = div({ className: 'camera-surround' });
    const frame = div({ className: 'camera-frame' });
    const backdrop = div({ className: 'camera-backdrop', children: [before, after, frame] });

    const status = div({ className: 'camera-status' });
    const hint = div({
        className: 'camera-hint',
        children: [span({ className: 'camera-hint-key', children: ['OK'] }), ' para config']
    });
    const rows = CAMERA_OPTIONS.map((option) => {
        const value = span({ className: 'ajustes-item-value', children: [option.opens === 'advanced' ? '›' : ''] });
        const row = div({
            className: 'ajustes-item',
            children: [span({ className: 'ajustes-item-label', children: [option.label] }), value]
        });
        return { option, row, value };
    });
    const pageRows = (page) => rows.filter((r) => r.option.page === page).map((r) => r.row);
    // Ajustes' own classes, so position and look stay the same as the other menus.
    const mainList = div({ className: 'ajustes-list', children: pageRows('main') });
    // "Avançado": a popup box in the same slot, over the main list.
    const advancedList = div({
        className: 'ajustes-list camera-advanced',
        children: [div({ className: 'camera-menu-title', children: ['Avançado'] }), ...pageRows('advanced')]
    });
    const menu = div({
        className: 'ajustes-screen camera-menu',
        children: [mainList, advancedList]
    });
    const element = div({ className: 'camera-overlay', children: [status, hint] });
    const compact = createCompactTbt();

    let sentRequest = null;
    let directionsListener = null;
    let directionsAsked = false;
    let curveListener = null;
    let curveAsked = false;
    const triggers = createCameraTriggers((cause, on) =>
        setState(cause === 'curve' ? 'cameraCurve' : 'cameraBlindSpot', on));
    let mapBlocked = null;
    let mapBlockTimer = null;
    let mapBlockListener = null;

    const place = (node, x, y, width, height) => {
        node.style.left = `${x}px`;
        node.style.top = `${y}px`;
        node.style.width = `${width}px`;
        node.style.height = `${height}px`;
    };

    // Beside the car's card or a warning, fade out along the same line as the map; [left] is
    // where the node starts. The app does the same to the picture itself.
    const fadeAtCard = (node, left, on) => {
        const end = NATIVE_CARD_MAP_RIGHT - left;
        node.style.webkitMaskImage = on
            ? `linear-gradient(to right, #000 ${end - NATIVE_CARD_FADE_WIDTH}px, transparent ${end}px)`
            : '';
    };

    // The theme's side fades would black out much of a centred picture: cut them out there and
    // let the backdrop draw lighter ones.
    const cutSidePanels = (hole) => {
        const left = document.querySelector('.mask-panel.left');
        const right = document.querySelector('.mask-panel.right');
        let leftClip = '';
        let rightClip = '';
        if (hole) {
            const top = `${hole.y}px`;
            const bottom = `${hole.y + hole.height}px`;
            const from = `${hole.x}px`;
            // The right panel hangs from the right edge, whatever its width in each mask mode.
            const to = `calc(100% - ${1920 - hole.x - hole.width}px)`;
            leftClip = `polygon(0 0, 100% 0, 100% ${top}, ${from} ${top}, ${from} ${bottom}, `
                + `100% ${bottom}, 100% 100%, 0 100%)`;
            rightClip = `polygon(0 0, 100% 0, 100% 100%, 0 100%, 0 ${bottom}, ${to} ${bottom}, `
                + `${to} ${top}, 0 ${top})`;
        }
        if (left) left.style.clipPath = leftClip;
        if (right) right.style.clipPath = rightClip;
    };

    // On the right the theme keeps its side fade, and the picture comes out of it.
    let shadeKey = '';
    const shadeMasks = new Map(); // drawing one takes tens of ms on the car: keep what was drawn
    const shadeSidePanel = (hole) => {
        const panel = document.querySelector('.mask-panel.right');
        if (!panel) return;
        const width = panel.offsetWidth || 800;
        const key = hole ? [width, hole.x, hole.y, hole.width, hole.height].join(',') : '';
        if (key === shadeKey) return;
        shadeKey = key;
        if (hole && !shadeMasks.has(key)) shadeMasks.set(key, sidePanelMask(width, hole));
        panel.style.webkitMaskImage = hole ? `url(${shadeMasks.get(key)})` : '';
        panel.style.webkitMaskSize = hole ? '100% 100%' : '';
    };

    // Each time the hint would appear (on arriving, or back from the options) it gets HINT_MS.
    // Hidden until wanted: the first update may not want it, and would then leave it on.
    hint.style.display = 'none';
    let hintWanted = false;
    let hintTimer = null;
    const showHint = (wanted) => {
        if (wanted === hintWanted) return;
        hintWanted = wanted;
        clearTimeout(hintTimer);
        hint.style.display = wanted ? 'block' : 'none';
        if (wanted) hintTimer = setTimeout(() => { hint.style.display = 'none'; }, HINT_MS);
    };

    // A message that fades by itself, once per appearance.
    let noticeShown = '';
    let noticeTimer = null;
    let noticeExpired = false;
    const showStatus = (message, visible) => {
        if (message !== noticeShown) {
            noticeShown = message;
            noticeExpired = false;
            clearTimeout(noticeTimer);
            status.textContent = message;
            if (message === HIDDEN_BY_MAP) {
                noticeTimer = setTimeout(() => {
                    noticeExpired = true;
                    status.style.display = 'none';
                }, NOTICE_MS);
            }
        }
        status.style.display = message && visible && !noticeExpired ? 'block' : 'none';
    };

    // The host draws the usual card; the compact line needs the directions, which a theme with
    // a host card has not asked for. Said once, when the line is first wanted.
    const wantDirections = (on) => {
        if (!on || directionsAsked) return;
        directionsAsked = true;
        directionsListener?.();
    };

    // Turn lights and steering angle are asked for only once a mode uses them (the angle changes
    // all the time while driving).
    const wantCurves = (mode) => {
        if (curveAsked || (mode !== 'curvas' && mode !== 'ambos')) return;
        curveAsked = true;
        curveListener?.();
    };

    const sendRequest = (visible, p) => {
        const key = visible ? [p.variant, p.x, p.y, p.width, p.height].join(',') : 'off';
        if (key === sentRequest) return;
        sentRequest = key;
        hostCamera()?.setClusterCamera(visible, p.variant, p.x, p.y, p.width, p.height);
    };

    const applyMapBlock = (blocked) => {
        clearTimeout(mapBlockTimer);
        if (mapBlocked === null) {
            mapBlocked = blocked;
            return;
        }
        if (blocked === mapBlocked) return;
        mapBlockTimer = setTimeout(() => {
            mapBlocked = blocked;
            mapBlockListener?.(blocked);
        }, MAP_BLOCK_SETTLE_MS);
    };

    const update = () => {
        const position = getState('cameraPosition');
        const warning = getState('warningActive') === true && getState('warningDismissed') !== true;
        const view = cameraView({
            cardId: getState('cardId'),
            screen: getState('screen'),
            focusedMenuItem: getState('focusedMenuItem'),
            clusterEnabled: getState('clusterEnabled'),
            warning,
            position,
            mode: getState('cameraShow'),
            curve: getState('cameraCurve'),
            blindSpot: getState('cameraBlindSpot'),
            overMap: getState('cameraOverMap'),
            projection: ['projectionMirrorInDash', 'carPlayInDash', 'aaClusterInDash',
                'carPlayClusterInDash', 'projectionPreparingD3'].some((k) => getState(k) === true)
        });
        const centered = position === 'centro';
        // The car's card or a warning holds the right side, as for the map.
        const nativeCard = Number(getState('cardId')) === 0 || warning;
        const area = mapArea(getInsets());
        const placement = cameraPlacement(getState('cameraSource'), position, area);
        const { x, y, width, height } = placement;
        const overMap = getState('cameraOverMap');
        const focusInConfig = view.selected && getState('menuFocusArea') === 'sub';
        // Centred, the options are a regular menu; with the camera on the right they are a popup.
        const configOpen = centered ? view.selected : focusInConfig;
        const advanced = focusInConfig && getState('cameraConfigPage') === 'advanced';
        const vision = visionSupported();
        const hostState = hostCamera() ? getState('clusterCameraState') : 'live';

        wantCurves(getState('cameraShow'));
        sendRequest(view.show, placement);
        applyMapBlock(view.blocksMap);

        const app = document.getElementById('app');
        app?.classList.toggle('camera-center-active', view.show && centered);

        // Over the map the turn-by-turn card follows "Turn-by-turn": hidden (also the compact line's
        // reason to exist), compact, or left as it is.
        const directions = view.show && view.coversMap
            ? effectiveValue(CAMERA_OPTIONS.find((o) => o.id === 'camera_directions'), getState('cameraDirections'), position)
            : 'padrao';
        document.documentElement.classList.toggle('camera-tbt-off', directions !== 'padrao');
        wantDirections(directions === 'compacto');
        compact.setEnabled(directions === 'compacto');

        // A side camera that came up by itself takes the slot from the screen that is in it.
        document.documentElement.classList.toggle('camera-side-called',
            view.show && !centered && !view.selected && hostState === 'live');

        cutSidePanels(view.show && centered ? placement : null);
        // Only once the picture is there: until then the fade stays whole.
        shadeSidePanel(view.show && !centered && hostState === 'live' ? placement : null);
        backdrop.style.display = view.show ? 'block' : 'none';
        backdrop.classList.toggle('centered', centered);
        backdrop.classList.toggle('dual', placement.variant === 'full');
        backdrop.classList.toggle('principal', placement.variant === 'camera');
        backdrop.classList.toggle('live', hostState === 'live');
        backdrop.classList.toggle('native-card', centered && nativeCard);
        place(before, 0, area.y, x, area.height);
        place(after, x + width, area.y, 1920 - x - width, area.height);
        place(frame, x, y, width, height);
        fadeAtCard(frame, x, centered && nativeCard);
        fadeAtCard(after, x + width, centered && nativeCard);

        element.style.display = view.wanted ? 'block' : 'none';
        place(element, x, y, width, height);
        element.classList.toggle('centered', centered);
        element.classList.toggle('short', height < 400);
        element.classList.toggle('over-map', view.hiddenByMap);

        // No "loading" text: the picture simply appears once the camera is ready.
        let message = '';
        if (view.hiddenByMap) message = view.selected ? HIDDEN_BY_MAP : '';
        else if (hostState === 'unavailable') message = 'Câmera indisponível';
        showStatus(message, centered || !configOpen);
        // A pinned camera hidden by the map leaves nothing behind.
        showHint(view.selected && !centered && !configOpen);
        menu.style.display = configOpen ? 'flex' : 'none';
        menu.classList.toggle('popup', !centered || advanced);
        mainList.style.display = advanced ? 'none' : '';
        advancedList.style.display = advanced ? '' : 'none';

        const focused = getState('cameraConfigFocus');
        rows.forEach(({ option, row, value }) => {
            row.classList.toggle('focused', option.id === focused);
            row.classList.toggle('active-focus', focusInConfig && option.id === focused);
            row.classList.toggle('disabled', !isOptionEnabled(option, position, overMap, vision));
            if (option.stateKey) {
                const shown = effectiveValue(option, getState(option.stateKey), position);
                value.textContent = option.labels[option.values.indexOf(shown)];
            }
        });
    };

    // Focus [focusId] on [page], or its first option that can be focused.
    const openPage = (page, focusId) => {
        setState('cameraConfigPage', page);
        const first = pageOptions(page, getState('cameraPosition'), getState('cameraOverMap'), visionSupported())[0];
        setState('cameraConfigFocus', focusId || first?.id || CAMERA_OPTIONS[0].id);
    };

    const unsubscribers = STATE_KEYS.map((key) => subscribe(key, update));
    unsubscribers.push(subscribe('cameraNight', sendVision));
    sendVision();
    // The directions change about once a second: only the compact line follows them.
    unsubscribers.push(subscribe('navigationDirections', () => compact.update(getState('navigationDirections'))));
    // The app already tells the theme about the blind spot (its arrows).
    ['bsdLeft', 'bsdRight'].forEach((key) => unsubscribers.push(subscribe(key,
        () => triggers.setBlindSpot(getState('bsdLeft'), getState('bsdRight')))));
    update();

    return {
        element,
        backdrop,
        menu,
        /** The compact turn-by-turn line, to mount over the dashboard. */
        compact: compact.element,
        /** True while the theme must not ask for the AA / CarPlay map. */
        blocksMap: () => mapBlocked === true,
        onMapBlockChange: (listener) => { mapBlockListener = listener; },
        /** Takes the turn lights' and the wheel's car values, once asked for with onCurvesWanted. */
        triggers,
        /** Called once, when "Mostrar" first needs curves: the theme then subscribes to the car. */
        onCurvesWanted: (listener) => {
            curveListener = listener;
            if (curveAsked) listener();
        },
        /** Called once, when the compact line is first wanted: the theme then subscribes to the directions. */
        onDirectionsWanted: (listener) => {
            directionsListener = listener;
            if (directionsAsked) listener();
        },
        /** ENTER on the "Câmera" menu item. */
        openConfig: () => {
            setState('cameraConfigPage', 'main');
            setState('cameraConfigFocus', CAMERA_OPTIONS[0].id);
            setState('menuFocusArea', 'sub');
        },
        /** BACK in the options: Avançado goes back to the main list (true); else not ours. */
        handleBack: () => {
            if (getState('cameraConfigPage') !== 'advanced') return false;
            openPage('main', 'camera_advanced');
            return true;
        },
        /** Wheel keys while the config menu is open. */
        handleConfigKey: (keyName) => {
            const focused = getState('cameraConfigFocus');
            const page = getState('cameraConfigPage');
            if (keyName === 'UP' || keyName === 'DOWN') {
                setState('cameraConfigFocus', stepOption(focused, keyName === 'UP' ? -1 : 1,
                    getState('cameraPosition'), getState('cameraOverMap'), page, visionSupported()));
                return;
            }
            if (keyName !== 'ENTER') return;
            const option = CAMERA_OPTIONS.find((o) => o.id === focused);
            if (!option) return;
            if (option.opens) {
                openPage(option.opens, option.opens === 'main' ? 'camera_advanced' : null);
                return;
            }
            if (!isOptionEnabled(option, getState('cameraPosition'), getState('cameraOverMap'), visionSupported())) return;
            const value = nextValue(option, getState(option.stateKey), getState('cameraPosition'));
            savePref(option.stateKey, value);
            setState(option.stateKey, value);
        },
        cleanup: () => {
            clearTimeout(mapBlockTimer);
            clearTimeout(hintTimer);
            clearTimeout(noticeTimer);
            triggers.cleanup();
            document.documentElement.classList.remove('camera-tbt-off', 'camera-side-called');
            unsubscribers.forEach((unsubscribe) => unsubscribe());
            sendRequest(false, { variant: '', x: 0, y: 0, width: 0, height: 0 });
        }
    };
}
