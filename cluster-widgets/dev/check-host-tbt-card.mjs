// Host turn-by-turn card (docs/architecture/tbt-host-card.md): the generated asset the APK injects is
// current, and the injected script behaves (install, config, guidance, radar, sample, re-attach)
// in a small fake DOM. The theme-side guard hostOwnsTurnByTurn is checked from the ES module.
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import { HOST_TBT_ASSET, renderHostTbtBundle } from '../source/v1.0/shared/tbt/build-host-card.mjs';
import { normalizeHostTbtConfig } from '../source/v1.0/shared/tbt/hostTbtCard.js';
import { hostOwnsTurnByTurn } from '../source/v1.0/shared/tbt/tbtOwner.js';

let cases = 0;
function test(name, callback) { callback(); cases++; console.log(`PASS ${name}`); }

const bundle = renderHostTbtBundle();

test('generated asset matches the shared sources (run build-host-card.mjs)', () => {
    assert.ok(fs.existsSync(HOST_TBT_ASSET), 'app/src/main/assets/tbt/hostTbtCard.js is missing');
    assert.equal(fs.readFileSync(HOST_TBT_ASSET, 'utf8').replace(/\r\n/g, '\n'), bundle,
        'hostTbtCard.js is stale: node cluster-widgets/source/v1.0/shared/tbt/build-host-card.mjs');
});

test('bundle keeps the unprefixed backdrop-filter only for the experimental style', () => {
    const hostCss = fs.readFileSync(new URL('../source/v1.0/shared/tbt/hostTbtCard.css', import.meta.url), 'utf8');
    const blurs = hostCss.match(/backdrop-filter:\s*blur\([^)]*\)/g) || [];
    assert.deepEqual(blurs, ['backdrop-filter: blur(6px)', 'backdrop-filter: blur(6px)']);
    assert.match(hostCss, /style-glass_blur \.dashboard-tbt-lanes \{\s*backdrop-filter: blur\(6px\)/);
});

test('host card sits above every theme layer, under the Theme Lab foreground', () => {
    const hostCss = fs.readFileSync(new URL('../source/v1.0/shared/tbt/hostTbtCard.css', import.meta.url), 'utf8');
    const rule = /#impulse-tbt-host \{[^}]*\}/.exec(hostCss)[0];
    const z = Number(/z-index:\s*(\d+)/.exec(rule)[1]);
    assert.ok(z > 100000 && z < 2147483647, `z-index ${z}`);
});

// ---- minimal DOM, just what createElement/tbtCard/hostTbtCard touch ----
class FakeElement {
    constructor(tag, doc) {
        this.tagName = String(tag).toUpperCase();
        this.ownerDocument = doc;
        this.children = [];
        this.parentNode = null;
        this.className = '';
        this.id = '';
        this.attributes = {};
        this._text = '';
        this._html = '';
        const vars = {};
        this.style = { setProperty: (k, v) => { vars[k] = v; }, getPropertyValue: (k) => vars[k] || '' };
        const self = this;
        this.classList = {
            _list: () => self.className.split(/\s+/).filter(Boolean),
            add(...names) { const l = this._list(); names.forEach((n) => { if (!l.includes(n)) l.push(n); }); self.className = l.join(' '); },
            remove(...names) { self.className = this._list().filter((n) => !names.includes(n)).join(' '); },
            toggle(name, force) { const has = this._list().includes(name); const on = force === undefined ? !has : !!force; if (on) this.add(name); else this.remove(name); return on; },
            contains(name) { return this._list().includes(name); },
        };
    }
    get isConnected() { let n = this; while (n) { if (n === this.ownerDocument.documentElement) return true; n = n.parentNode; } return false; }
    get firstChild() { return this.children[0] || null; }
    appendChild(child) { if (child.parentNode) child.parentNode.removeChild(child); this.children.push(child); child.parentNode = this; return child; }
    insertBefore(child, ref) {
        if (child.parentNode) child.parentNode.removeChild(child);
        const at = ref ? this.children.indexOf(ref) : -1;
        if (at < 0) this.children.push(child); else this.children.splice(at, 0, child);
        child.parentNode = this;
        return child;
    }
    removeChild(child) { this.children.splice(this.children.indexOf(child), 1); child.parentNode = null; return child; }
    setAttribute(k, v) { this.attributes[k] = String(v); }
    addEventListener() {}
    set textContent(v) { this._text = String(v); this.children = []; }
    get textContent() { return this._text + this.children.map((c) => c.textContent).join(''); }
    set innerHTML(v) { this._html = String(v); this.children = []; }
    get innerHTML() { return this._html; }
    find(cls) {
        if (this.classList.contains(cls)) return this;
        for (const c of this.children) { const f = c.find && c.find(cls); if (f) return f; }
        return null;
    }
}

function makePage() {
    const doc = {};
    doc.documentElement = new FakeElement('html', doc);
    doc.head = doc.documentElement.appendChild(new FakeElement('head', doc));
    doc.body = doc.documentElement.appendChild(new FakeElement('body', doc));
    doc.head.appendChild(new FakeElement('style', doc)).id = 'theme-style';
    doc.createElement = (tag) => new FakeElement(tag, doc);
    doc.createTextNode = (text) => { const t = new FakeElement('#text', doc); t._text = String(text); return t; };
    const timers = [];
    const win = {
        setTimeout: (fn, ms) => { timers.push({ fn, ms }); return timers.length; },
        clearTimeout: (id) => { if (timers[id - 1]) timers[id - 1].fn = null; },
    };
    const context = vm.createContext({ window: win, document: doc, HTMLElement: FakeElement, Date, JSON, Math, Number, String, Object, Array });
    vm.runInContext(bundle, context, { filename: 'hostTbtCard.js' });
    const container = () => doc.body.children.find((c) => c.id === 'impulse-tbt-host');
    const strip = () => container().children[0];
    const runTimers = () => { const t = timers.splice(0); t.forEach((x) => x.fn && x.fn()); };
    return { win, doc, context, container, strip, runTimers, run: (src) => vm.runInContext(src, context) };
}

const ACTIVE = JSON.stringify({ v: 1, active: true, street: 'Av. Paulista', distance: '300 m', distance_m: 300, turn: 'TURN_RIGHT' });

test('installs once: base CSS first in <head>, host CSS last, container in <body>', () => {
    const p = makePage();
    assert.equal(typeof p.win.__impulseTbt, 'object');
    assert.deepEqual(p.doc.head.children.map((c) => c.id), ['impulse-tbt-base-style', 'theme-style', 'impulse-tbt-host-style']);
    assert.ok(p.container(), 'container appended to body');
    assert.equal(p.container().className, 'impulse-tbt-host style-glass');
    assert.equal(p.strip().style.display, 'none', 'no guidance yet, card hidden');
    const api = p.win.__impulseTbt;
    p.run(bundle);
    assert.equal(p.win.__impulseTbt, api, 'second injection is a no-op');
    assert.equal(p.doc.body.children.filter((c) => c.id === 'impulse-tbt-host').length, 1);
});

test('configure applies placement, size, style and fill opacity', () => {
    const p = makePage();
    p.win.__impulseTbt.configure({ x: 1000, y: 130, scale: 1.2, style: 'solid', opacity: 0.5 });
    assert.equal(p.strip().style.left, '1000px');
    assert.equal(p.strip().style.top, '130px');
    assert.equal(p.strip().style.transform, 'translateX(-50%) scale(1.2)');
    assert.equal(p.strip().style.transformOrigin, 'top center');
    assert.equal(p.container().className, 'impulse-tbt-host style-solid');
    assert.equal(p.container().style.getPropertyValue('--impulse-tbt-fill-alpha'), '0.5');
    p.win.__impulseTbt.configure({ x: 960, y: 80, scale: 1, style: 'bogus' });
    assert.equal(p.strip().style.transform, 'translateX(-50%)');
    assert.equal(p.container().className, 'impulse-tbt-host style-glass', 'unknown style falls back to glass');
});

test('renders guidance, keeps the text-only rule, hides when inactive', () => {
    const p = makePage();
    p.win.__impulseTbt.update(ACTIVE);
    assert.equal(p.strip().style.display, 'flex');
    assert.equal(p.strip().find('dashboard-tbt-street').textContent, 'Av. Paulista');
    assert.notEqual(p.strip().find('dashboard-tbt-maneuver').style.display, 'none');
    p.win.__impulseTbt.update(JSON.stringify({ v: 1, active: true, street: 'Rua A', distance: '200 m', turn: '' }));
    assert.equal(p.strip().find('dashboard-tbt-glyph').style.display, 'none', 'CarPlay text-only: no arrow');
    // Car 11-27: hiding the whole maneuver column also hid CarPlay's distance.
    assert.notEqual(p.strip().find('dashboard-tbt-maneuver').style.display, 'none', 'distance column stays');
    assert.equal(p.strip().find('dashboard-tbt-distance').textContent, '200 m', 'CarPlay text-only: distance shown');
    p.win.__impulseTbt.update('{"v":1,"active":false}');
    assert.equal(p.strip().style.display, 'none');
    p.win.__impulseTbt.update('not json');
    assert.equal(p.strip().style.display, 'none', 'unreadable = no guidance');
});

test('radar shows without a route and hands back to the guidance', () => {
    const p = makePage();
    p.win.__impulseTbt.setRadar(JSON.stringify({ v: 1, active: true, distance_m: 340, limit_kmh: 60, over: true }));
    assert.equal(p.strip().style.display, 'flex');
    assert.ok(p.strip().classList.contains('is-radar'));
    assert.ok(p.strip().classList.contains('is-over'));
    p.win.__impulseTbt.update(ACTIVE);
    assert.ok(p.strip().classList.contains('is-radar'), 'radar keeps the card while active');
    p.win.__impulseTbt.setRadar('{"v":1,"active":false}');
    assert.ok(!p.strip().classList.contains('is-radar'));
    assert.equal(p.strip().find('dashboard-tbt-street').textContent, 'Av. Paulista');
});

test('sample shows over no guidance, real pushes wait, then the real state returns', () => {
    const p = makePage();
    p.win.__impulseTbt.showSample(15000);
    assert.equal(p.strip().style.display, 'flex');
    assert.equal(p.strip().find('dashboard-tbt-street').textContent, 'Rua de exemplo');
    p.win.__impulseTbt.update(ACTIVE);
    assert.equal(p.strip().find('dashboard-tbt-street').textContent, 'Rua de exemplo', 'sample not replaced mid-way');
    p.runTimers();
    assert.equal(p.strip().find('dashboard-tbt-street').textContent, 'Av. Paulista');
    p.win.__impulseTbt.update('{"v":1,"active":false}');
    p.win.__impulseTbt.showSample(5000);
    p.runTimers();
    assert.equal(p.strip().style.display, 'none', 'back to hidden after the sample');
});

const PICTURE = { src: 'data:image/png;base64,AAAA', w: 180, h: 60 };

test("the phone's own card shows only without guidance, radar or sample", () => {
    const p = makePage();
    const t = p.win.__impulseTbt;
    const shown = () => p.strip().classList.contains('is-picture') && p.strip().style.display === 'flex';
    t.setPicture(PICTURE);
    assert.ok(shown());
    assert.equal(p.strip().find('impulse-tbt-picture').style.width, '270px');
    t.update('{"v":1,"active":false}');
    assert.ok(shown(), 'inactive guidance keeps it');
    t.setRadar(JSON.stringify({ v: 1, active: true, distance_m: 340, limit_kmh: 60 }));
    assert.ok(!shown() && p.strip().classList.contains('is-radar'), 'radar first');
    t.setRadar('{"v":1,"active":false}');
    assert.ok(shown(), 'back after the radar');
    t.update(ACTIVE);
    assert.ok(!shown() && p.strip().style.display === 'flex', 'guidance data wins');
    t.update('{"v":1,"active":false}');
    t.showSample(5000);
    assert.ok(!shown(), 'the sample is the normal card');
    p.runTimers();
    assert.ok(shown());
    t.setPicture(null);
    assert.equal(p.strip().style.display, 'none');
    assert.ok(!p.strip().classList.contains('is-picture'));
    for (const bad of [{ ...PICTURE, src: 'http://x/y.png' }, { ...PICTURE, w: 0 }, 'x']) {
        t.setPicture(bad);
        assert.equal(p.strip().style.display, 'none');
    }
    t.setPicture({ ...PICTURE, w: 640, h: 240 });
    assert.ok(parseInt(p.strip().find('impulse-tbt-picture').style.height, 10) <= 150, 'stays inside the card');
});

test('a long street name widens the card instead of shrinking the arrow', () => {
    const p = makePage();
    const t = p.win.__impulseTbt;
    const size = () => {
        const img = p.strip().find('impulse-tbt-picture');
        return [parseInt(img.style.width, 10), parseInt(img.style.height, 10)];
    };
    t.setPicture({ ...PICTURE, w: 213, h: 110 }); // Waze, car 12-15: the height sets the size
    assert.deepEqual(size(), [290, 150]);
    t.setPicture({ ...PICTURE, w: 420, h: 110 }); // same height, long name: same scale, wider
    assert.deepEqual(size(), [573, 150]);
    t.setPicture({ ...PICTURE, w: 640, h: 110 }); // past 640 wide it has to shrink
    assert.ok(size()[0] <= 640 && size()[1] < 150);
});

test('a theme that rebuilds <body> gets the card back on the next push', () => {
    const p = makePage();
    p.doc.body.children.splice(0).forEach((c) => { c.parentNode = null; });
    assert.equal(p.win.__impulseTbt.state().attached, false);
    p.win.__impulseTbt.update(ACTIVE);
    assert.equal(p.win.__impulseTbt.state().attached, true);
});

test('theme guard: only a host that says host/none takes the card from the theme', () => {
    assert.equal(hostOwnsTurnByTurn(undefined), false, 'browser / no bridge');
    assert.equal(hostOwnsTurnByTurn({}), false, 'older host without the method');
    assert.equal(hostOwnsTurnByTurn({ getTurnByTurnHost: () => '{"v":1,"owner":"host","enabled":true}' }), true);
    assert.equal(hostOwnsTurnByTurn({ getTurnByTurnHost: () => '{"v":1,"owner":"host","enabled":false}' }), true, 'switched off in Telas: still not the theme\'s');
    assert.equal(hostOwnsTurnByTurn({ getTurnByTurnHost: () => '{"v":1,"owner":"none"}' }), true);
    assert.equal(hostOwnsTurnByTurn({ getTurnByTurnHost: () => '{"v":1,"owner":"theme"}' }), false);
    assert.equal(hostOwnsTurnByTurn({ getTurnByTurnHost: () => 'garbage' }), false);
    assert.equal(hostOwnsTurnByTurn({ getTurnByTurnHost: () => { throw new Error('bridge'); } }), false);
});

test('config normalisation clamps and falls back', () => {
    assert.deepEqual(normalizeHostTbtConfig(null), { x: 960, y: 80, scale: 1, style: 'glass', opacity: 0.70 });
    assert.deepEqual(normalizeHostTbtConfig({ x: -5, y: 9999, scale: 9, style: 'theme', opacity: 2 }),
        { x: 0, y: 720, scale: 2, style: 'theme', opacity: 1 });
});

console.log(`Host turn-by-turn card: ${cases} cases passed.`);
