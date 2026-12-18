import { createTbtCard, parseNavigationDirections, parseRadarAlert } from './tbtCard.js';

/**
 * Turn-by-turn card drawn by Impulse itself, on any theme that opts in
 * (docs/architecture/tbt-host-card.md).
 *
 * The host injects this file, built into one classic script
 * (build-host-card.mjs → app/src/main/assets/tbt/hostTbtCard.js), after the
 * theme page loads. It is the same shared card the themes mount, in a
 * fixed container of its own, fed only by the host through
 * window.__impulseTbt. Themes never call that object; they learn whether
 * the host draws the card from hostOwnsTurnByTurn() (tbtOwner.js).
 */

export const HOST_TBT_CONTAINER_ID = 'impulse-tbt-host';
export const HOST_TBT_STYLES = ['glass', 'solid', 'theme', 'glass_blur'];

const DEFAULT_CONFIG = Object.freeze({ x: 960, y: 80, scale: 1, style: 'glass', opacity: 0.70 });

// What "Mostrar no cluster" in Telas shows while the car is parked.
const SAMPLE_DIRECTIONS = Object.freeze({
    v: 1,
    active: true,
    street: 'Rua de exemplo',
    distance: '300 m',
    distance_m: 300,
    turn: 'TURN_RIGHT',
    remaining_s: 1080,
    remaining_m: 12400,
    lanes: [[{ s: 1, h: false }], [{ s: 1, h: true }, { s: 5, h: true }], [{ s: 5, h: false }]]
});

/** Host config as JS applies it; the host has already clamped it to the safe area. */
export function normalizeHostTbtConfig(raw) {
    const c = raw && typeof raw === 'object' ? raw : {};
    const num = (value, fallback, min, max) => {
        const n = Number(value);
        return Number.isFinite(n) ? Math.min(max, Math.max(min, n)) : fallback;
    };
    return {
        x: num(c.x, DEFAULT_CONFIG.x, 0, 1920),
        y: num(c.y, DEFAULT_CONFIG.y, 0, 720),
        scale: num(c.scale, DEFAULT_CONFIG.scale, 0.5, 2),
        style: HOST_TBT_STYLES.includes(c.style) ? c.style : DEFAULT_CONFIG.style,
        opacity: num(c.opacity, DEFAULT_CONFIG.opacity, 0, 1)
    };
}

// The phone's own turn card (CarPlayTurnCard.kt): drawn larger than the phone sends it. The height sets the size
// (a short card is ~213x110: 1.36x); a long street name makes the card wider, up to 640, before anything shrinks
// (owner 12-18; was 485, the normal card's width).
const PICTURE_SCALE = 1.5;
const PICTURE_MAX_WIDTH = 640;
const PICTURE_MAX_HEIGHT = 150;

/** `{src, w, h}` as `{src, width, height}` at the size it is shown, or null. Only an inline PNG is accepted. */
export function parseTurnPicture(raw) {
    if (!raw || typeof raw !== 'object') return null;
    const src = String(raw.src);
    const w = Number(raw.w);
    const h = Number(raw.h);
    if (!src.startsWith('data:image/png;base64,') || !(w > 0) || !(h > 0)) return null;
    const scale = Math.min(PICTURE_SCALE, PICTURE_MAX_WIDTH / w, PICTURE_MAX_HEIGHT / h);
    return { src, width: Math.round(w * scale), height: Math.round(h * scale) };
}

/**
 * Installs the host card once per page and returns its API. `baseCss` is the
 * shared tbtCard.css: it goes first in <head>, so the theme's own copy and
 * overrides (same selectors, later) still win in the `theme` style.
 * `hostCss` (hostTbtCard.css) goes last: the driver's style beats theme CSS.
 */
export function installHostTbtCard(win, doc, baseCss, hostCss) {
    if (win.__impulseTbt) return win.__impulseTbt;

    const head = doc.head || doc.documentElement;
    const base = doc.createElement('style');
    base.id = 'impulse-tbt-base-style';
    base.textContent = baseCss || '';
    head.insertBefore(base, head.firstChild || null);
    const styles = doc.createElement('style');
    styles.id = 'impulse-tbt-host-style';
    styles.textContent = hostCss || '';
    head.appendChild(styles);

    const container = doc.createElement('div');
    container.id = HOST_TBT_CONTAINER_ID;
    const card = createTbtCard();
    const pictureView = doc.createElement('img');
    pictureView.className = 'impulse-tbt-picture';
    card.element.appendChild(pictureView);
    container.appendChild(card.element);

    let config = normalizeHostTbtConfig(null);
    let directions = { active: false };
    let radar = null;
    let picture = null;
    let sampleUntil = 0;
    let sampleTimer = null;

    // A theme that rebuilds <body> drops the container; the next push puts it back.
    const ensureAttached = () => {
        if (container.isConnected) return;
        (doc.body || doc.documentElement).appendChild(container);
    };

    const applyConfig = () => {
        container.className = `impulse-tbt-host style-${config.style}`;
        container.style.setProperty('--impulse-tbt-fill-alpha', String(config.opacity));
        const strip = card.element.style;
        strip.left = `${config.x}px`;
        strip.top = `${config.y}px`;
        strip.transformOrigin = 'top center';
        strip.transform = config.scale === 1 ? 'translateX(-50%)' : `translateX(-50%) scale(${config.scale})`;
    };

    // Apps without guidance data (Waze on CarPlay): the phone's picture, never over guidance, radar or the sample.
    const renderPicture = () => {
        const guiding = directions.active === true || directions.active === 'true';
        const show = !!picture && !guiding && !radar && !sampleTimer;
        card.element.classList.toggle('is-picture', show);
        if (!show) return;
        if (pictureView.src !== picture.src) pictureView.src = picture.src;
        pictureView.style.width = `${picture.width}px`;
        pictureView.style.height = `${picture.height}px`;
        card.element.style.display = 'flex';
    };

    // While the sample shows, real pushes are kept and drawn when it ends.
    const renderDirections = () => {
        ensureAttached();
        if (!sampleTimer) card.update(directions);
        renderPicture();
    };
    const renderRadar = () => {
        ensureAttached();
        if (!sampleTimer) card.setRadar(radar);
        renderPicture();
    };

    const api = {
        configure(raw) {
            config = normalizeHostTbtConfig(raw);
            applyConfig();
            ensureAttached();
        },
        update(raw) {
            directions = parseNavigationDirections(raw);
            renderDirections();
        },
        setRadar(raw) {
            radar = parseRadarAlert(raw);
            if (radar && radar.active !== true && radar.active !== 'true') radar = null;
            renderRadar();
        },
        /** The phone's own turn card, `{src, w, h}` or null. */
        setPicture(raw) {
            picture = parseTurnPicture(raw);
            renderDirections();
        },
        /** Sample maneuver for `ms`, then back to the real guidance. */
        showSample(ms) {
            const duration = Math.max(1000, Math.min(60000, Number(ms) || 15000));
            if (sampleTimer) win.clearTimeout(sampleTimer);
            ensureAttached();
            card.setRadar(null);
            card.element.classList.remove('is-picture');
            card.update(SAMPLE_DIRECTIONS);
            sampleUntil = Date.now() + duration;
            sampleTimer = win.setTimeout(() => {
                sampleTimer = null;
                sampleUntil = 0;
                renderDirections();
                renderRadar();
            }, duration);
        },
        /** For the host's diagnostics and the tests. */
        state() {
            return {
                config: { ...config },
                attached: container.isConnected === true,
                sampling: sampleUntil > Date.now(),
                directionsActive: directions.active === true || directions.active === 'true',
                radarActive: !!radar,
                picture: card.element.classList.contains('is-picture')
            };
        }
    };

    win.__impulseTbt = api;
    applyConfig();
    renderDirections();
    return api;
}
