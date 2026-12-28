// Rules of Minimalist's "Câmera" menu (components/camera/cameraLogic.js).
import assert from 'node:assert/strict';
import fs from 'node:fs';
import {
    CAMERA_OPTIONS, NATIVE_CARD_FADE_WIDTH, NATIVE_CARD_MAP_RIGHT, SIDE_FADE_LEFT, SIDE_FADE_TOP_BOTTOM,
    CAMERA_GIVE_UP_MS, cameraPlacement, cameraView, createCameraWatch, isOptionEnabled, mapArea, pageOptions, stepOption, nextValue, effectiveValue,
    sideFadeAlpha
} from '../source/v1.0/minimalist/src/core/components/camera/cameraLogic.js';

// Defaults are the first value of each option.
assert.deepEqual(
    CAMERA_OPTIONS.filter((o) => o.stateKey).map((o) => [o.stateKey, o.values[0]]),
    [['cameraSource', 'avm360'], ['cameraPosition', 'direita'], ['cameraShow', 'menu'], ['cameraOverMap', 'nao'],
        ['cameraDirections', 'ocultar'], ['cameraNight', 'sim']]
);
assert.deepEqual(CAMERA_OPTIONS[0].values, ['avm360', 'principal', 'ambas']);
// Main list: no Voltar (BACK leaves it); Avançado opens the popup, which ends with Voltar.
const ids = (page, position, overMap, vision) => pageOptions(page, position, overMap, vision).map((o) => o.id);
assert.deepEqual(ids('main', 'centro'), ['camera_source', 'camera_position', 'camera_show', 'camera_advanced']);
// "Mostrar" is only for a centred camera: on the right it is greyed out and skipped.
assert.deepEqual(ids('main', 'direita'), ['camera_source', 'camera_position', 'camera_advanced']);
assert.equal(isOptionEnabled(CAMERA_OPTIONS.find((o) => o.id === 'camera_show'), 'direita', 'nao'), false);
assert.deepEqual(ids('advanced', 'centro', 'sim'),
    ['camera_over_map', 'camera_directions', 'camera_night', 'camera_back']);
assert.equal(CAMERA_OPTIONS.find((o) => o.id === 'camera_advanced').opens, 'advanced');
assert.equal(CAMERA_OPTIONS.find((o) => o.id === 'camera_back').opens, 'main');
// The image options need the app's bridge 1.0.5.
assert.equal(isOptionEnabled(CAMERA_OPTIONS.find((o) => o.id === 'camera_night'), 'direita', 'nao', false), false);
assert.deepEqual(ids('advanced', 'direita', 'nao', false), ['camera_back']);

// Right: the whole picture in a narrow column against the right edge, clear of the readings above and below.
const side = { variant: 'birdseye', x: 1371, y: 95, width: 549, height: 565 };
assert.deepEqual(cameraPlacement('avm360', 'direita'), side);
assert.deepEqual(cameraPlacement('principal', 'direita'), { variant: 'camera', x: 1360, y: 187, width: 560, height: 382 });
// No "Ambas" there: a saved one shows as 360°, and comes back when centred.
assert.deepEqual(cameraPlacement('ambas', 'direita'), side);
assert.equal(effectiveValue(CAMERA_OPTIONS[0], 'ambas', 'direita'), 'avm360');
assert.equal(effectiveValue(CAMERA_OPTIONS[0], 'ambas', 'centro'), 'ambas');

// Centred: the whole picture at the full height of the map's area, in the middle.
const bare = mapArea({ top: 0, bottom: 0 });
assert.deepEqual(bare, { x: 0, y: 0, width: 1920, height: 720 });
const barred = mapArea({ top: 95, bottom: 60 });
assert.deepEqual(barred, { x: 0, y: 95, width: 1920, height: 565 });
assert.deepEqual(cameraPlacement('avm360', 'centro', bare), { variant: 'birdseye', x: 610, y: 0, width: 700, height: 720 });
assert.deepEqual(cameraPlacement('principal', 'centro', bare), { variant: 'camera', x: 432, y: 0, width: 1056, height: 720 });
assert.deepEqual(cameraPlacement('ambas', 'centro', bare), { variant: 'full', x: 82, y: 0, width: 1756, height: 720 });
// The app reads "centred rectangle" as the full-screen picture; a side one must not look like it.
for (const source of ['avm360', 'principal', 'ambas']) {
    for (const area of [bare, barred]) {
        const c = cameraPlacement(source, 'centro', area);
        assert.ok(Math.abs(c.x - (1920 - c.x - c.width)) <= 2);
        assert.deepEqual([c.y, c.height], [area.y, area.height]);
        const r = cameraPlacement(source, 'direita', area);
        assert.ok(Math.abs(r.x - (1920 - r.x - r.width)) > 2);
    }
}

// Same line as the app's map beside the car's card.
const host = fs.readFileSync(new URL('../../app/src/main/java/br/com/redesurftank/havalshisuku/projectors/AaClusterVideoHost.kt', import.meta.url), 'utf8');
const panel = Number(host.match(/PANEL_WIDTH = (\d+)/)[1]);
const share = Number(host.match(/NATIVE_CARD_LEFT = \(PANEL_WIDTH \* ([\d.]+)f\)/)[1]);
const fade = Number(host.match(/CARD_EDGE_FADE_WIDTH = (\d+)/)[1]);
assert.equal(NATIVE_CARD_MAP_RIGHT, Math.trunc(panel * share) + fade);
assert.equal(NATIVE_CARD_FADE_WIDTH, fade);

// Same soft edges as the app draws on a side picture.
const camera = fs.readFileSync(new URL('../../app/src/main/java/br/com/redesurftank/havalshisuku/projectors/ClusterCameraHost.kt', import.meta.url), 'utf8');
assert.equal(SIDE_FADE_LEFT, Number(camera.match(/SIDE_FADE_LEFT = ([\d.]+)f/)[1]));
assert.equal(SIDE_FADE_TOP_BOTTOM, Number(camera.match(/SIDE_FADE_TOP_BOTTOM = (\d+)/)[1]));
const shader = fs.readFileSync(new URL('../../app/src/main/java/br/com/redesurftank/havalshisuku/streams/GlFanout.kt', import.meta.url), 'utf8');
assert.ok(shader.includes('0.588 * q * q : mix(0.588, 1.0, (t - 0.5725) / 0.4275)'));
assert.deepEqual([0, 0.5725, 1].map(sideFadeAlpha), [0, 0.588, 1]);

// "Mostrar" has two choices: only centred can the camera be pinned. A value saved by an older
// version ("Em curvas", "Ponto cego", "Ambos") is not on offer and shows as the default.
const mostrar = CAMERA_OPTIONS.find((o) => o.id === 'camera_show');
assert.deepEqual(mostrar.values, ['menu', 'sempre']);
assert.deepEqual(mostrar.labels, ['Neste menu', 'Sempre']);
assert.equal(nextValue(mostrar, 'menu', 'centro'), 'sempre');
assert.equal(nextValue(mostrar, 'sempre', 'centro'), 'menu');
assert.equal(nextValue(mostrar, 'menu', 'direita'), 'menu');
for (const old of ['curvas', 'pontocego', 'ambos']) assert.equal(effectiveValue(mostrar, old, 'centro'), 'menu');
assert.equal(effectiveValue(mostrar, 'sempre', 'direita'), 'menu');
assert.equal(CAMERA_OPTIONS.find((o) => o.id === 'camera_directions').label, 'Turn-by-turn');

// "Sobrepor mapa" is skipped unless centred.
assert.equal(stepOption('camera_position', 1, 'direita'), 'camera_advanced');
assert.equal(stepOption('camera_position', 1, 'centro'), 'camera_show');
assert.equal(stepOption('camera_show', 1, 'centro'), 'camera_advanced');
assert.equal(stepOption('camera_advanced', 1, 'centro'), 'camera_source');
assert.equal(stepOption('camera_source', -1, 'direita'), 'camera_advanced');
// "Turn-by-turn" only matters while the camera covers the map.
assert.equal(stepOption('camera_over_map', 1, 'centro', 'nao', 'advanced'), 'camera_night');
assert.equal(stepOption('camera_over_map', 1, 'centro', 'sim', 'advanced'), 'camera_directions');
assert.equal(stepOption('camera_back', 1, 'direita', 'sim', 'advanced'), 'camera_night');
assert.deepEqual(CAMERA_OPTIONS.find((o) => o.id === 'camera_directions').values, ['ocultar', 'compacto', 'padrao']);
assert.equal(nextValue(CAMERA_OPTIONS[0], 'principal', 'centro'), 'ambas');
assert.equal(nextValue(CAMERA_OPTIONS[0], 'ambas', 'centro'), 'avm360');
assert.equal(nextValue(CAMERA_OPTIONS[0], 'principal', 'direita'), 'avm360');
assert.equal(nextValue(CAMERA_OPTIONS[0], 'ambas', 'direita'), 'principal');

const base = {
    cardId: 1, screen: 'main_menu', focusedMenuItem: 'option_camera', clusterEnabled: true,
    warning: false, position: 'direita', mode: 'menu', overMap: 'nao', projection: false
};
const view = (patch) => cameraView({ ...base, ...patch });

assert.equal(view({}).show, true);
assert.equal(view({}).blocksMap, false);
assert.equal(view({ focusedMenuItem: 'option_7' }).show, false);
assert.equal(view({ cardId: 0 }).show, false);
assert.equal(view({ cardId: 3, screen: 'aircon' }).show, false);
assert.equal(view({ warning: true }).wanted, false);
assert.equal(view({ clusterEnabled: false }).wanted, false);

// On the right the camera shows with or without a map, and never stops it.
for (const overMap of ['nao', 'sim']) {
    const right = view({ overMap, projection: true });
    assert.deepEqual([right.show, right.hiddenByMap, right.blocksMap], [true, false, false]);
}

// Centred, map and camera are exclusive.
const centro = { position: 'centro' };
assert.deepEqual([view({ ...centro, projection: true }).show, view({ ...centro, projection: true }).hiddenByMap], [false, true]);
assert.equal(view({ ...centro, overMap: 'sim', projection: true }).show, true);
assert.equal(view({ ...centro, overMap: 'sim', projection: true }).coversMap, true);
assert.equal(view({ ...centro, projection: true }).coversMap, false);
// Passing over the menu item does not stop the map (starting it again takes seconds): only a
// pinned camera does, and leaving the menu or unpinning gives it back.
assert.equal(view({ ...centro, overMap: 'sim', projection: true }).blocksMap, false);
assert.equal(view({ ...centro, overMap: 'sim', mode: 'sempre', focusedMenuItem: 'option_7' }).blocksMap, true);
assert.equal(view({ ...centro, overMap: 'sim', mode: 'menu', focusedMenuItem: 'option_info' }).blocksMap, false);
assert.equal(view({ ...centro, overMap: 'nao', mode: 'sempre', focusedMenuItem: 'option_7' }).blocksMap, false);

// A camera with no picture does not keep the map away, and its turn-by-turn card comes back; the
// host is still asked for the camera, so it can return.
const failed = { ...centro, overMap: 'sim', mode: 'sempre', focusedMenuItem: 'option_7', cameraFailed: true };
assert.deepEqual(
    (({ ask, blocksMap, coversMap, show }) => ({ ask, blocksMap, coversMap, show }))(view(failed)),
    { ask: true, blocksMap: false, coversMap: false, show: true }
);
assert.deepEqual(
    (({ ask, show, hiddenByMap }) => ({ ask, show, hiddenByMap }))(view({ ...failed, projection: true })),
    { ask: true, show: false, hiddenByMap: true }
);
// With "Sobrepor mapa" off the map simply wins: nothing is asked for under it.
assert.equal(view({ ...centro, projection: true }).ask, false);
assert.equal(view({ ...centro, overMap: 'sim', projection: true }).ask, true);

// It has failed only after a while without a picture, and only a picture (or "off") clears that.
{
    let pending = null;
    let changes = 0;
    const timers = {
        setTimeout: (run, ms) => { assert.equal(ms, CAMERA_GIVE_UP_MS); pending = run; return 1; },
        clearTimeout: () => { pending = null; }
    };
    const watch = createCameraWatch(() => { changes += 1; }, timers);
    const fire = () => { const run = pending; pending = null; run(); };
    watch.update('off');
    assert.equal(pending, null);
    watch.update('starting');
    watch.update('live');
    assert.deepEqual([pending, watch.failed()], [null, false]);
    watch.update('unavailable');
    const first = pending;
    watch.update('starting'); // the host's retry does not restart the count
    assert.equal(pending, first);
    fire();
    assert.deepEqual([watch.failed(), changes], [true, 1]);
    watch.update('starting');
    watch.update('unavailable');
    assert.deepEqual([watch.failed(), pending], [true, null]);
    watch.update('live');
    assert.equal(watch.failed(), false);
}

// "Ocultar" and "Compacto" hide the card's guidance, never its speed camera alert.
const css = fs.readFileSync(new URL('../source/v1.0/minimalist/src/styles/night.style.css', import.meta.url), 'utf8');
const hidden = css.match(/[^{}]*\.camera-tbt-off[^{}]*\{/g) || [];
assert.equal(hidden.length, 1);
assert.match(hidden[0], /\.camera-tbt-off \.dashboard-tbt-strip:not\(\.is-radar\) \{$/);
assert.doesNotMatch(hidden[0], /#impulse-tbt-host/);

// Pinned only when centred.
const pinned = { position: 'centro', mode: 'sempre', focusedMenuItem: 'option_7' };
assert.equal(view(pinned).show, true);
assert.equal(view({ ...pinned, cardId: 3, screen: 'aircon' }).show, true);
assert.equal(view({ ...pinned, cardId: 0 }).show, true);
// A warning leaves the centred picture up (cut short of it), not the side one.
assert.equal(view({ ...pinned, warning: true }).show, true);
assert.equal(view({ position: 'centro', warning: true }).show, true);
assert.equal(view({ ...pinned, clusterEnabled: false }).show, false);
assert.equal(view({ ...pinned, position: 'direita' }).show, false);

// Away from its menu item the camera shows only when pinned; nothing else calls it up (no turn,
// no blind spot: they used to, and it lingered).
const away = { focusedMenuItem: 'option_7' };
for (const mode of ['menu', 'curvas', 'pontocego', 'ambos']) {
    assert.equal(view({ ...away, mode, curve: true, blindSpot: true }).show, false);
    assert.equal(view({ ...away, mode, position: 'centro', curve: true, blindSpot: true }).show, false);
}
assert.equal(view({ ...away, mode: 'menu' }).show, false);
assert.equal(view({ mode: 'menu' }).show, true);

console.log('minimalist camera: ok');
