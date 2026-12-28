import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

// Runs the real boot-time focus alignment block from main.js against fakes.
const main = fs.readFileSync(new URL('../src/core/main.js', import.meta.url), 'utf8');
const start = main.indexOf('    const menuIds = manifest.menu.map(item => item.id);');
const end = main.indexOf('    // Initialize preferences and initial states');
assert(start !== -1 && end > start, 'boot focus block not found in main.js');
const block = main.slice(start, end);

const manifest = { menu: ['option_1', 'option_2', 'option_3', 'option_7', 'option_8'].map(id => ({ id })) };

function runBoot(saved) {
    const state = { focusedMenuItem: 'option_7' }; // static default from state.js
    const prefs = { focus_manifest_menu: saved };
    const controller = { index: 0, saves: [], setIndex(i) {
        if (i !== this.index) { this.index = i; this.saves.push(manifest.menu[i].id); }
    } };
    controller.index = Math.max(0, manifest.menu.findIndex(m => m.id === saved)); // useFocusCycle restore
    controller.saves = [];
    vm.runInNewContext(block, {
        manifest,
        focusController: controller,
        bridge: { getPreference: (k, d) => (k in prefs && prefs[k] !== undefined ? prefs[k] : d) },
        get: k => state[k],
        setState: (k, v) => { state[k] = v; },
    });
    return { state, controller };
}

test('saved menu focus survives boot and is not overwritten', () => {
    const { state, controller } = runBoot('option_3');
    assert.equal(state.focusedMenuItem, 'option_3');
    assert.equal(manifest.menu[controller.index].id, 'option_3');
    assert.deepEqual(controller.saves, []); // no re-save of option_7
});

test('no saved focus keeps the static default option_7', () => {
    const { state, controller } = runBoot(undefined);
    assert.equal(state.focusedMenuItem, 'option_7');
    assert.equal(manifest.menu[controller.index].id, 'option_7');
});

test('unknown saved id falls back to the static default', () => {
    const { state, controller } = runBoot('option_99');
    assert.equal(state.focusedMenuItem, 'option_7');
    assert.equal(manifest.menu[controller.index].id, 'option_7');
});
