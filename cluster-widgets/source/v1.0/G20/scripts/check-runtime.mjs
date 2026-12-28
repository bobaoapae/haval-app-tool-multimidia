// Runs the theme's real scripts against a small DOM and a fake bridge: readings, keys, cards,
// warnings, writes, colour setting and cleanup.
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

const read = (file) => fs.readFileSync(new URL(`../${file}`, import.meta.url), 'utf8');
const page = read('index.html');
const body = page.slice(page.indexOf('<main'), page.indexOf('</main>') + 7);
const scripts = [...page.matchAll(/<script src="\.\/(src\/[^"]+)"/g)].map((match) => match[1]).filter((file) => !file.includes('demo'));

// ---- just enough DOM for this theme ----
class Node {
    constructor(tag) {
        Object.assign(this, { tag, attributes: {}, children: [], parentNode: null, own: '', hidden: false });
        this.style = { setProperty(name, value) { this[name] = value; } };
        const names = () => (this.attributes.class || '').split(/\s+/).filter(Boolean);
        const set = (list) => { this.attributes.class = list.join(' '); };
        this.classList = {
            contains: (name) => names().includes(name),
            add: (...added) => set([...new Set([...names(), ...added])]),
            remove: (...removed) => set(names().filter((name) => !removed.includes(name))),
            toggle: (name, on = !names().includes(name)) => { set(on ? [...new Set([...names(), name])] : names().filter((item) => item !== name)); return on; },
        };
    }
    get id() { return this.attributes.id || ''; }
    get className() { return this.attributes.class || ''; }
    set className(value) { this.attributes.class = value; }
    get textContent() { return this.own + this.children.map((child) => child.textContent).join(''); }
    set textContent(value) { this.children = []; this.own = String(value); }
    set innerHTML(html) { this.children = []; this.own = ''; parse(html, this); }
    getAttribute(name) { return name in this.attributes ? this.attributes[name] : null; }
    setAttribute(name, value) { this.attributes[name] = String(value); if (name === 'hidden') this.hidden = true; }
    appendChild(child) { child.parentNode = this; this.children.push(child); return child; }
    removeChild(child) { this.children = this.children.filter((item) => item !== child); child.parentNode = null; return child; }
    addEventListener() {}
    all() { return this.children.flatMap((child) => [child, ...child.all()]); }
    matches(selector) {
        return [...selector.matchAll(/\[([\w-]+)(?:="([^"]*)")?\]|\.([\w-]+)/g)].every(([, name, value, className]) =>
            className ? this.classList.contains(className) : name in this.attributes && (value === undefined || this.attributes[name] === value));
    }
    querySelectorAll(selector) {
        const steps = selector.split(' ');
        return steps.reduce((scope, step) => scope.flatMap((node) => node.all().filter((child) => child.matches(step))), [this]);
    }
    querySelector(selector) { return this.querySelectorAll(selector)[0] || null; }
}
function parse(html, root) {
    let current = root;
    for (const [, close, tag, attributes, selfClosing, text] of html.matchAll(/<(\/?)([\w-]+)([^>]*?)(\/?)>|([^<]+)/g)) {
        if (text !== undefined) { if (text.trim()) current.appendChild(new Node('#text')).own = text; continue; }
        if (close) { current = current.parentNode; continue; }
        const node = current.appendChild(new Node(tag));
        for (const [, name, value = ''] of attributes.matchAll(/([\w-]+)(?:="([^"]*)")?/g)) node.setAttribute(name, value);
        if (!selfClosing) current = node;
    }
}

const KEYS = {
    speed: 'car.basic.vehicle_speed', volts: 'car.ev_info.power_battery_voltage', amps: 'car.ev_info.cur_charge_current', share: 'car.ev_info.energy_output_percentage',
    drive: 'car.drive_setting.drive_mode', power: 'car.ev_setting.power_model_config', reserve: 'car.ev_setting.power_reserve_config',
    regen: 'car.ev_setting.energy_recovery_level', pedal: 'car.ev.setting.pedal_control_enable', esp: 'car.drive_setting.esp_enable',
    acPower: 'car.hvac.power_mode', fan: 'car.hvac.fan_speed', temp: 'car.hvac.driver_temperature', auto: 'car.hvac.auto_enable',
    recycle: 'car.hvac.cycle_mode', tripB: 'car.basic.accumulated_odometer',
};

function start({ data = {}, preferences = {}, bridge = {}, answer = true, between = {} } = {}) {
    const documentElement = new Node('html');
    parse(body, documentElement);
    let now = 0, nextId = 1;
    const tasks = new Map(), listeners = new Map(), calls = [];
    const later = (callback, delay, every) => { tasks.set(nextId, { callback, at: now + delay, every }); return nextId++; };
    const window = {
        requestAnimationFrame: (callback) => later(() => callback(now), 16), cancelAnimationFrame: (id) => tasks.delete(id),
        setTimeout: (callback, delay) => later(callback, delay), clearTimeout: (id) => tasks.delete(id),
        setInterval: (callback, delay) => later(callback, delay, delay), clearInterval: (id) => tasks.delete(id),
        addEventListener: (name, callback) => listeners.set(name, (listeners.get(name) || new Set()).add(callback)),
        removeEventListener: (name, callback) => listeners.get(name)?.delete(callback),
        dispatchEvent: (event) => { for (const callback of [...(listeners.get(event.type) || [])]) callback(event); },
        location: { search: '' },
    };
    const record = (name, result) => (...args) => { calls.push([name, ...args]); return typeof result === 'function' ? result(...args) : result; };
    window.Android = {
        getAvailableKeys: () => JSON.stringify([...Object.values(KEYS), 'warningActive', 'warningDismissed', 'app.androidauto.session', 'app.carplay.session', 'app.navigation.directions', 'app.navigation.radar']),
        subscribe: record('subscribe'), unsubscribe: record('unsubscribe'), heartbeat: record('heartbeat'),
        getCarData: (key) => (key in data ? String(data[key]) : ''),
        getPreference: (key, fallback) => (key in preferences ? preferences[key] : fallback),
        savePreference: record('savePreference'), setAppDefaultDimensions: record('setAppDefaultDimensions'),
        setAaClusterMapEnabled: record('setAaClusterMapEnabled'), setCarPlayClusterMapEnabled: record('setCarPlayClusterMapEnabled'),
        triggerSystemAction: record('triggerSystemAction'), getTurnByTurnHost: () => '{"owner":"theme"}',
        getClusterAcFocus: () => 'temp', saveClusterAcFocus: record('saveClusterAcFocus', true),
        updateCarData: record('updateCarData', (key, value) => { if (answer) window.onDataChanged(key, value); }),
        ...bridge,
    };
    const document = {
        documentElement, body: documentElement, createElement: (tag) => new Node(tag), createElementNS: (_, tag) => new Node(tag),
        createTextNode: (value) => Object.assign(new Node('#text'), { own: String(value) }),
        getElementById: (id) => documentElement.all().find((node) => node.id === id) || null,
    };
    class Clock extends Date { constructor(...args) { super(...(args.length ? args : [1.7e12 + now])); } static now() { return 1.7e12 + now; } }
    const context = vm.createContext({ window, document, console: { log() {}, info() {}, warn() {}, error() {} }, Date: Clock, CustomEvent: class { constructor(type) { this.type = type; } } });
    for (const file of scripts) {
        vm.runInContext(read(file), context, { filename: file });
        for (const [name, change] of Object.entries(between)) if (file.endsWith(name)) change(window);
    }
    const theme = {
        window, calls, tasks, listeners,
        run(ms = 60) {
            const end = now + ms;
            for (;;) {
                const due = [...tasks].filter(([, task]) => task.at <= end).sort((a, b) => a[1].at - b[1].at || a[0] - b[0])[0];
                if (!due) break;
                const [id, task] = due;
                now = Math.max(now, task.at);
                if (task.every) task.at += task.every; else tasks.delete(id);
                task.callback();
            }
            now = end;
        },
        push(values) { for (const [key, value] of Object.entries(values)) window.onDataChanged(KEYS[key] || key, value); theme.run(); },
        key(...names) { for (const name of names) { window.onKeyEvent(name); theme.run(80); } },
        card(id) { window.onCardChanged(id); theme.run(); },
        text: (id) => document.getElementById(id).textContent,
        menu: (name) => document.getElementById('g20-menu').querySelector(`[data-g20="${name}"]`).textContent,
        view: () => document.getElementById('g20-menu').getAttribute('data-view'),
        root: document.getElementById('g20'), menuNode: document.getElementById('g20-menu'),
        needles: () => document.getElementById('g20-gauges').querySelectorAll('.g20-needle').map((node) => [node.getAttribute('x2'), node.getAttribute('y2')].map(Number)),
        writes: () => calls.filter(([name]) => name === 'updateCarData' || name === 'triggerSystemAction').map((call) => call.slice(1).join('=')),
        clear() { calls.length = 0; },
    };
    theme.run();
    return theme;
}

let cases = 0;
function test(name, callback) { callback(); cases++; console.log(`PASS ${name}`); }
const car = { [KEYS.speed]: 0, [KEYS.volts]: 400, [KEYS.amps]: 0, [KEYS.drive]: 0, [KEYS.power]: 0, [KEYS.reserve]: 1, [KEYS.regen]: 1, [KEYS.pedal]: 0, [KEYS.esp]: 1,
    [KEYS.acPower]: 1, [KEYS.fan]: 2, [KEYS.temp]: 22, [KEYS.auto]: 0, [KEYS.recycle]: 0, [KEYS.tripB]: 120 };
const openVehicle = (theme) => { theme.card(1); theme.key('DOWN', 'DOWN', 'DOWN', 'ENTER'); theme.clear(); };

test('missing readings show "--" and never zero', () => {
    const theme = start();
    for (const id of ['g20-speed', 'g20-gear', 'g20-fuel', 'g20-battery-range', 'g20-odometer']) assert.equal(theme.text(id), '--', id);
    theme.push({ 'car.basic.outside_temp': 255, 'car.basic.remain_fuel_percentage': '' });
    assert.equal(theme.text('g20-temps'), 'EXT --');
    assert.equal(theme.text('g20-fuel'), '--');
});

test('needles settle exactly on the reading, then stop asking for frames', () => {
    const theme = start({ data: car });
    const G = theme.window.G20Geometry;
    for (const [raw, kw] of [[72, 46], [182, 138], [43, -38], [0, 0]]) {
        theme.push({ speed: raw, amps: kw * 2.5 });
        theme.run(3000);
        const shown = theme.window.G20Shared.getAdjustedSpeed(raw, false, 0);
        assert.equal(theme.text('g20-speed'), String(Math.round(shown)));
        const expected = [G.dial(false).outer(G.speedRatio(shown)), G.dial(true).outer(G.powerRatio(kw))];
        theme.needles().forEach(([x, y], index) => assert.ok(Math.hypot(x - expected[index].x, y - expected[index].y) < 0.2, `needle ${index} at ${raw}/${kw}`));
        assert.deepEqual([...theme.tasks.values()].map((task) => task.every || 'clock').sort(), [2000, 'clock'], 'idle: only the clock and the heartbeat');
    }
});

test('contract keys win over the old aliases', () => {
    const theme = start();
    theme.window.control('drivingMode', 'Eco'); theme.run();
    assert.equal(theme.text('g20-mode'), 'ECO');
    theme.push({ drive: 1 });
    theme.window.control('drivingMode', 'Normal'); theme.run();
    assert.equal(theme.text('g20-mode'), 'SPORT');
});

test('card 0 hides the menu and ignores the wheel; the card is only the host\'s', () => {
    const theme = start({ data: car });
    assert.ok(theme.menuNode.hidden && theme.root.classList.contains('card-native'));
    theme.key('DOWN', 'ENTER', 'ENTER_LONG', 'UP');
    assert.deepEqual(theme.writes(), []);
    theme.card(1);
    assert.ok(!theme.menuNode.hidden && !theme.root.classList.contains('card-native'));
    assert.equal(theme.view(), 'power');
    theme.window.onCardChanged(7); theme.window.onCardChanged(null); theme.run();
    assert.equal(theme.root.getAttribute('data-card-id'), '1');
});

test('pages: UP/DOWN go round, BACK climbs one level', () => {
    const theme = start({ data: car });
    theme.card(1);
    const seen = [];
    for (let index = 0; index < 5; index++) { seen.push(theme.view()); theme.key('DOWN'); }
    assert.deepEqual(seen, ['power', 'trip', 'tires', 'vehicle', 'look']);
    assert.equal(theme.view(), 'power');
    theme.key('ENTER'); assert.equal(theme.view(), 'graph');
    theme.key('DOWN'); assert.equal(theme.menu('title'), 'Velocidade');
    theme.key('BACK'); assert.equal(theme.view(), 'power');
    theme.key('UP', 'UP', 'ENTER', 'BACK'); assert.equal(theme.view(), 'vehicle');
    theme.key('BACK'); assert.equal(theme.view(), 'power');
    assert.deepEqual(theme.writes(), [], 'browsing never writes to the car');
});

test('vehicle settings: one write per press, shown value comes from the car', () => {
    const theme = start({ data: car, answer: false });
    openVehicle(theme);
    theme.key('ENTER');
    assert.deepEqual(theme.writes(), [`${KEYS.drive}=2`]);
    assert.equal(theme.menu('set-driveMode'), 'Normal', 'not confirmed yet');
    theme.run(2700);
    assert.equal(theme.menu('hint'), 'Sem resposta do carro');
    theme.push({ drive: 2 });
    assert.equal(theme.menu('set-driveMode'), 'Eco');
    theme.run(3000);
    assert.equal(theme.menu('hint'), 'OK: aplicar · ↩: voltar');
});

test('a setting the car has not reported is never written', () => {
    const theme = start();
    openVehicle(theme);
    theme.key('ENTER', 'DOWN', 'ENTER', 'ENTER_LONG', 'DOWN', 'DOWN', 'ENTER_LONG');
    assert.deepEqual(theme.writes(), []);
    assert.equal(theme.menu('hint'), 'Aguardando dados');
});

test('One-Pedal: long press turns it on, OK turns it off and restores the level', () => {
    const theme = start({ data: car });
    openVehicle(theme);
    theme.key('DOWN', 'DOWN', 'DOWN', 'ENTER_LONG');
    assert.deepEqual(theme.writes(), [`${KEYS.pedal}=1`]);
    assert.equal(theme.menu('set-regen'), 'One-Pedal');
    theme.clear();
    theme.key('ENTER');
    assert.deepEqual(theme.writes(), [`${KEYS.pedal}=0`, `${KEYS.regen}=1`]);
    assert.equal(theme.menu('set-regen'), 'Alta');
});

test('battery reserve: long press on Propulsão, only in HEV', () => {
    const theme = start({ data: car });
    openVehicle(theme);
    theme.key('DOWN', 'ENTER_LONG');
    assert.deepEqual(theme.writes(), [`${KEYS.reserve}=2`]);
    theme.push({ power: 3 });
    theme.clear();
    theme.key('ENTER_LONG');
    assert.deepEqual(theme.writes(), []);
});

test('trip reset: long press, only on Viagem B', () => {
    const theme = start({ data: car });
    theme.card(1);
    theme.key('DOWN', 'ENTER_LONG');
    assert.deepEqual(theme.writes(), []);
    theme.key('ENTER', 'ENTER_LONG');
    assert.deepEqual(theme.writes(), ['RESET_DRIVE_INFO']);
});

test('climate: focus, limits, fan off and on, Auto and recirculation', () => {
    const theme = start({ data: { ...car, [KEYS.temp]: 31.5, [KEYS.fan]: 1 } });
    theme.card(3);
    assert.equal(theme.view(), 'ac');
    theme.key('UP'); assert.equal(theme.menu('ac-temp'), 'HI');
    theme.key('UP');
    assert.deepEqual(theme.writes(), [`${KEYS.temp}=32.0`], 'stops at the limit');
    theme.clear();
    theme.key('ENTER');
    assert.deepEqual(theme.calls.filter(([name]) => name === 'saveClusterAcFocus'), [['saveClusterAcFocus', 'fan']]);
    theme.key('DOWN');
    assert.deepEqual(theme.writes(), [`${KEYS.acPower}=0`, `${KEYS.fan}=0`]);
    assert.equal(theme.menu('ac-fan'), 'OFF');
    theme.clear();
    theme.key('UP');
    assert.deepEqual(theme.writes(), [`${KEYS.acPower}=1`, `${KEYS.fan}=1`]);
    theme.clear();
    theme.key('ENTER_LONG', 'BACK_LONG');
    assert.deepEqual(theme.writes(), ['CANCEL_MAX_AC', `${KEYS.auto}=1`, `${KEYS.recycle}=1`]);
    theme.key('BACK');
    assert.equal(theme.view(), 'ac', 'BACK stays on card 3');
});

test('a car warning hides the menu and keeps the wheel', () => {
    const theme = start({ data: car });
    openVehicle(theme);
    theme.window.control('warningActive', true); theme.run();
    assert.ok(theme.root.classList.contains('is-warning'));
    theme.key('ENTER', 'BACK');
    assert.deepEqual(theme.writes(), []);
    theme.window.control('warningDismissed', true); theme.run();
    assert.ok(!theme.root.classList.contains('is-warning'));
    assert.equal(theme.view(), 'vehicle');
    theme.key('ENTER');
    assert.equal(theme.writes().length, 1, 'the list is still open where it was');
});

test('map: full panel, asked for once per session, sides follow the projection', () => {
    const theme = start({ data: car });
    assert.deepEqual(theme.calls.filter(([name]) => name === 'setAppDefaultDimensions'), [['setAppDefaultDimensions', 0, 0, 1920, 720]]);
    theme.push({ 'app.androidauto.session': 'active' }); theme.push({ 'app.androidauto.session': 'active' });
    assert.deepEqual(theme.calls.filter(([name]) => name === 'setAaClusterMapEnabled'), [['setAaClusterMapEnabled', true]]);
    assert.ok(!theme.calls.some(([name, value]) => name === 'setCarPlayClusterMapEnabled' && value), 'CarPlay untouched');
    for (const flag of ['carPlayInDash', 'projectionMirrorInDash', 'aaClusterInDash', 'carPlayClusterInDash', 'appInDash']) {
        theme.window.control(flag, flag === 'appInDash' ? 'left' : true); theme.run();
        assert.ok(theme.root.classList.contains('is-projecting'), flag);
        theme.window.control(flag, false); theme.run();
        assert.ok(!theme.root.classList.contains('is-projecting'), flag);
    }
});

test('colour: saved setting, live change, menu choice', () => {
    const theme = start({ data: car, preferences: { g20Color: 'Azul Oceano' } });
    assert.equal(theme.root.style['--g20-primary'], '#22b8ff');
    theme.push({ 'app.preferences.g20Color': 'Roxo' });
    assert.equal(theme.root.getAttribute('data-color'), 'Roxo');
    theme.push({ 'app.preferences.g20Color': 'Inexistente' });
    assert.equal(theme.root.getAttribute('data-color'), 'Roxo');
    theme.card(1);
    theme.key('UP', 'ENTER', 'DOWN');
    const rows = theme.menuNode.querySelectorAll('[data-page="look"] .g20-row').filter((row) => !row.hidden);
    assert.equal(rows.length, 5);
    assert.equal(new Set(rows.map((row) => row.style.clipPath)).size, 5, 'each visible row has the curve of its own place');
    const saves = () => theme.calls.filter(([name]) => name === 'savePreference').map((call) => call[2]);
    const shown = () => theme.root.getAttribute('data-color');
    const ticked = () => theme.menuNode.querySelectorAll('[data-page="look"] .is-active').map((row) => row.textContent);
    assert.equal(shown(), 'Vermelho Sport', 'moving previews the colour');
    assert.deepEqual(ticked(), ['Roxo'], 'the tick stays on the saved colour');
    theme.push({ 'app.preferences.g20Color': 'Roxo' });
    assert.equal(shown(), 'Vermelho Sport', 'the setting sent again does not end the preview');
    theme.key('BACK');
    assert.deepEqual([shown(), theme.view(), theme.menu('hint')], ['Roxo', 'look', 'OK: escolher cor'], 'BACK cancels');
    theme.key('ENTER', 'UP');
    assert.equal(shown(), 'Âmbar');
    theme.card(3);
    assert.equal(shown(), 'Roxo', 'leaving the card cancels');
    theme.card(1);
    assert.deepEqual(saves(), [], 'a preview is never saved');
    theme.key('ENTER', 'DOWN', 'DOWN', 'ENTER');
    assert.deepEqual([shown(), theme.menu('hint')], ['Vermelho GT', 'OK: escolher cor'], 'ENTER keeps it and closes the list');
    assert.deepEqual(saves(), ['Vermelho GT']);
    assert.deepEqual(ticked(), ['Vermelho GT']);
    theme.key('ENTER', 'ENTER');
    assert.deepEqual(saves(), ['Vermelho GT'], 'choosing the same colour writes nothing');
    theme.key('ENTER', 'DOWN');
    theme.push({ 'app.preferences.g20Color': 'Verde' });
    theme.key('BACK');
    assert.equal(shown(), 'Verde', 'a change made in Telas wins over the preview');
});

test('beside the car card: power and engine speed, with regeneration and engine off', () => {
    const theme = start({ data: car });
    const at = (id) => theme.root.all().find((node) => node.id === id);
    theme.card(0);
    theme.push({ 'car.basic.engine_speed': 1840, [KEYS.volts]: 400, [KEYS.amps]: 115 });
    assert.deepEqual(['g20-aside-rpm', 'g20-aside-percent', 'g20-kw'].map(theme.text), ['1,8', '33', '46 kW']);
    assert.ok(!at('g20-aside').classList.contains('is-regen') && !at('g20-aside').classList.contains('is-engine-off'));
    theme.push({ 'car.basic.engine_speed': 0, [KEYS.amps]: -60 });
    assert.deepEqual(['g20-aside-rpm', 'g20-aside-percent', 'g20-kw'].map(theme.text), ['0,0', '-48', '-24 kW']);
    assert.ok(at('g20-aside').classList.contains('is-regen') && at('g20-aside').classList.contains('is-engine-off'));
});

test('power in percent of the dial, with kW beside it; one bar per 1000 rpm only with the engine on', () => {
    const theme = start({ data: car });
    const layer = () => theme.root.querySelector('.g20-rpm-bars');
    const rpmBars = () => layer().children.filter((node) => node.tag === 'path');
    const lit = () => rpmBars().filter((bar) => bar.classList.contains('is-on')).length;
    assert.ok(layer().classList.contains('is-off'), 'no reading, no bars');
    theme.card(1);
    assert.ok(theme.menuNode.classList.contains('is-engine-off'));
    for (const [kw, percent] of [[140, '100'], [200, '100'], [70, '50'], [0, '0'], [-25, '-50'], [-90, '-100']]) {
        theme.push({ [KEYS.amps]: kw * 2.5 });
        assert.deepEqual([theme.menu('percent'), theme.text('g20-kw')], [percent, `${kw} kW`]);
    }
    assert.equal(rpmBars().length, 7);
    for (const [rpm, count] of [[0, 0], [300, 1], [1400, 1], [1800, 2], [6900, 7], [9000, 7]]) {
        theme.push({ 'car.basic.engine_speed': rpm });
        assert.equal(lit(), count, `${rpm} rpm`);
        assert.equal(layer().classList.contains('is-off'), rpm === 0);
        assert.equal(theme.menuNode.classList.contains('is-engine-off'), rpm === 0);
    }
    const blank = start();
    blank.card(1);
    assert.deepEqual([blank.menu('percent'), blank.text('g20-kw')], ['--', '-- kW']);
});

test("the car's own power share wins over volts x amps, whatever the model's maximum", () => {
    const theme = start({ data: car });
    const G = theme.window.G20Geometry;
    const at = (id) => theme.root.all().find((node) => node.id === id);
    theme.card(1);
    // 53 kW measured on the car at 38 %: its own 100 % is not G20's 140 kW.
    theme.push({ [KEYS.volts]: 326, [KEYS.amps]: 162.6, [KEYS.share]: 38 });
    theme.run(3000);
    assert.deepEqual([theme.menu('percent'), theme.text('g20-kw')], ['38', '53 kW']);
    const expected = G.dial(true).outer(G.powerRatio(0.38 * G.MAX_POWER));
    const [x, y] = theme.needles()[1];
    assert.ok(Math.hypot(x - expected.x, y - expected.y) < 0.2, 'the needle follows the share');
    theme.push({ [KEYS.amps]: -97, [KEYS.share]: -81 });
    theme.card(0);
    assert.deepEqual([theme.text('g20-aside-percent'), theme.text('g20-kw')], ['-81', '-32 kW']);
    assert.ok(at('g20-aside').classList.contains('is-regen'));
    theme.push({ [KEYS.share]: 130 });
    assert.equal(theme.text('g20-aside-percent'), '100', 'clamped to the scale');
    theme.push({ [KEYS.share]: 'x' });
    assert.equal(theme.text('g20-aside-percent'), '-63', 'no reading: back to volts x amps (-32 kW of the 50 kW end)');
});

test('page names: open on a page change, follow it, close by themselves and on any other key', () => {
    const theme = start({ data: car });
    const open = () => theme.menuNode.classList.contains('is-paging');
    const names = () => theme.menuNode.querySelector('[data-g20="names"]').children.slice(1, 4).map((node) => node.textContent);
    theme.card(1);
    assert.ok(!open() && theme.menuNode.classList.contains('has-pages'));
    theme.key('DOWN');
    assert.ok(open());
    assert.deepEqual(names(), ['Potência', 'Viagem', 'Pneus']);
    theme.run(2000);
    theme.key('UP', 'UP');
    assert.deepEqual(names(), ['Veículo', 'Aparência', 'Potência'], 'the ring goes round');
    theme.run(2000);
    assert.ok(open(), 'each change starts the time again');
    theme.run(1000);
    assert.ok(!open());
    theme.key('UP');
    assert.ok(open());
    theme.key('ENTER');
    assert.ok(!open() && !theme.menuNode.classList.contains('has-pages'), 'inside a page the arrows move its rows');
    theme.key('DOWN');
    assert.ok(!open());
    theme.key('BACK', 'DOWN');
    assert.ok(open());
    theme.card(3);
    assert.ok(!open() && !theme.menuNode.classList.contains('has-pages'));
    theme.card(1);
    theme.key('DOWN');
    theme.window.cleanup();
    assert.equal(theme.tasks.size, 0, 'no timer survives');
});

test('colour list: opens on the saved colour even far down the list', () => {
    const theme = start({ data: car, preferences: { g20Color: 'Roxo' } });
    theme.card(1);
    theme.key('UP');
    const shown = theme.menuNode.querySelectorAll('[data-page="look"] .g20-row').filter((row) => !row.hidden).map((row) => row.textContent);
    assert.ok(shown.includes('Roxo'), shown.join());
});

const bars = (theme) => theme.root.querySelector('.g20-regen-bars').children.filter((bar) => bar.classList.contains('is-on')).length;

test('temperatures say which one they are, in the car unit', () => {
    const theme = start({ data: car });
    theme.push({ 'car.basic.outside_temp': 24.4, 'car.basic.inside_temp': 21.6 });
    assert.equal(theme.text('g20-temps'), 'EXT 24°C');
    theme.push({ 'app.preferences.g20Temperature': 'Externa e Interna', 'car.configure.default_temp_unit': 1 });
    assert.equal(theme.text('g20-temps'), 'EXT 24°F   INT 22°F');
    theme.push({ 'car.basic.inside_temp': 255, 'app.preferences.g20Temperature': 'Interna' });
    assert.equal(theme.text('g20-temps'), 'INT --');
    theme.push({ 'app.preferences.g20Temperature': 'Nenhuma' });
    assert.equal(theme.text('g20-temps'), '');
    theme.push({ 'app.preferences.g20Temperature': 'nonsense' });
    assert.equal(theme.text('g20-temps'), '', 'an unknown option changes nothing');
});

test('regeneration level: low, normal, high, One-Pedal, off', () => {
    const theme = start({ data: car });
    const root = theme.root.querySelector('.g20-regen-bars');
    for (const [level, count, label] of [[2, 1, 'REGEN BAIXA'], [0, 2, 'REGEN NORMAL'], [1, 3, 'REGEN ALTA']]) {
        theme.push({ regen: level, pedal: 0 });
        assert.deepEqual([bars(theme), theme.text('g20-regen')], [count, label]);
    }
    theme.push({ regen: 2, pedal: 1 });
    assert.deepEqual([bars(theme), theme.text('g20-regen')], [3, 'REGEN 1-PEDAL']);
    theme.push({ volts: 400, amps: -60 });
    assert.ok(root.classList.contains('is-recovering'));
    theme.push({ 'app.preferences.g20Regen': 'Barras' });
    assert.deepEqual([bars(theme), theme.text('g20-regen')], [3, '']);
    theme.push({ 'app.preferences.g20Regen': 'Nenhum' });
    assert.ok(root.classList.contains('is-off'));
});

test('driven wheels follow haval.power.flow and vanish without it', () => {
    const theme = start({ data: { ...car } });
    const wheels = theme.root.all().find((node) => node.id === 'g20-wheels');
    const on = () => ['is-off', 'front-drives', 'rear-drives', 'front-recovers', 'rear-recovers'].filter((name) => wheels.classList.contains(name)).join();
    assert.deepEqual([on(), theme.text('g20-traction')], ['is-off', '']);
    for (const [flow, classes, label] of [
        ['v1|hybrid|1|1|1', 'front-drives,rear-drives', '4x4'], ['v1|ev|0|0|1', 'rear-drives', '4x2'], ['v1|regen|0|-1|-1', 'front-recovers,rear-recovers', ''],
        ['v1|hybrid|1|-1|1', 'rear-drives,front-recovers', '4x2'], ['v1|idle|0|0|0', '', ''], ['v2|x', 'is-off', ''], ['', 'is-off', ''],
    ]) {
        theme.push({ 'haval.power.flow': flow });
        assert.deepEqual([on(), theme.text('g20-traction')], [classes, label], flow);
    }
    theme.push({ 'haval.power.flow': 'v1|hybrid|1|1|1', 'app.preferences.g20Traction': 'Ícone' });
    assert.deepEqual([on(), theme.text('g20-traction')], ['front-drives,rear-drives', '']);
    const label = theme.root.all().find((node) => node.id === 'g20-traction');
    theme.push({ 'app.preferences.g20Traction': 'Texto' });
    assert.ok(wheels.classList.contains('is-off'));
    assert.deepEqual([label.textContent, label.hidden], ['4x4', false]);
    theme.push({ 'haval.power.flow': 'v1|regen|0|-1|-1' });
    assert.deepEqual([label.textContent, label.hidden], ['', false], 'the empty line stays, so nothing moves');
    theme.push({ 'app.preferences.g20Traction': 'Nenhum' });
    assert.ok(wheels.classList.contains('is-off') && label.hidden);
});

test('saved settings are read at start and changes are subscribed to', () => {
    const theme = start({ data: car, preferences: { g20Odometer: 'false', g20Temperature: 'Interna' } });
    assert.ok(theme.root.classList.contains('no-odometer'));
    assert.match(theme.text('g20-temps'), /^INT /);
    const keys = JSON.parse(theme.calls.find(([name]) => name === 'subscribe')[1]);
    for (const name of ['g20Odometer', 'g20PowerKw', 'g20Temperature', 'g20Regen', 'g20Traction', 'g20Car', 'g20Color']) assert.ok(keys.includes(`app.preferences.${name}`), name);
    assert.ok(!theme.root.classList.contains('no-kw'), 'kW show unless turned off');
    theme.push({ 'app.preferences.g20PowerKw': false });
    assert.ok(theme.root.classList.contains('no-kw'));
    theme.push({ 'app.preferences.g20PowerKw': '1' });
    assert.ok(!theme.root.classList.contains('no-kw'));
    theme.push({ 'app.preferences.g20Odometer': 'true' });
    assert.ok(!theme.root.classList.contains('no-odometer'));
    assert.ok(!theme.root.classList.contains('is-gt'), 'the H6 unless chosen otherwise');
    theme.push({ 'app.preferences.g20Car': 'H6 GT' });
    assert.ok(theme.root.classList.contains('is-gt'));
});

test('a theme with its own dial and colours keeps straight rows and plain selection', () => {
    let current = 'Um';
    const colors = { keys: [], names: ['Um', 'Dois'], palettes: [{ name: 'Um', primary: '#fff' }, { name: 'Dois', primary: '#000' }], current: () => current, update() {}, select(name) { current = name; }, cleanup() {} };
    const theme = start({ data: car, between: {
        'g20-colors.js': (window) => { window.G20Colors = { create: () => colors, PALETTES: colors.palettes }; },
        'g20-gauges.js': (window) => { delete window.G20Geometry.menuItem; },
    } });
    theme.card(1);
    theme.key('UP', 'ENTER', 'DOWN');
    assert.equal(theme.menu('hint'), 'OK: aplicar · ↩: voltar');
    assert.equal(theme.menuNode.querySelector('[data-page="look"] .g20-row').style.clipPath, undefined);
    assert.equal(current, 'Um');
    theme.key('ENTER');
    assert.equal(current, 'Dois');
    theme.card(3);
    assert.equal(theme.view(), 'ac');
});

test('turn-by-turn: shows and hides its card, makes the gear give way, steps aside for Impulse', () => {
    const theme = start({ data: { 'app.navigation.directions': '{"active":true,"turn":"TURN_LEFT","street":"Rua A","distance":"80 m","distance_m":80,"remaining_m":4800,"remaining_s":840}' } });
    const open = () => theme.root.classList.contains('has-route');
    const part = (name) => theme.root.querySelector(`.dashboard-tbt-${name}`);
    assert.ok(open(), 'a route already running when the page loads');
    assert.deepEqual([part('street').textContent, part('distance').textContent], ['Rua A', '80 m']);
    const root = theme.root.classList;
    assert.ok(!root.contains('has-lanes'));
    theme.push({ 'app.navigation.directions': '{"active":true,"turn":"TURN_LEFT","street":"Rua A","lanes":[[{"s":1,"h":true}],[{"s":5,"h":false}]]}' });
    assert.ok(root.contains('has-lanes'), 'the gear goes below the lanes');
    theme.push({ 'app.navigation.directions': '{"active":false}' });
    assert.ok(!open());
    theme.push({ 'app.navigation.radar': '{"active":true,"limit_kmh":60,"distance_m":340,"over":true}' });
    assert.ok(root.contains('is-speeding') && !root.contains('has-lanes'));
    assert.ok(open() && part('street').textContent.includes('60'), 'a speed camera shows without a route');
    theme.push({ 'app.navigation.radar': '{"active":false}' });
    assert.ok(!open() && !root.contains('is-speeding'));
    theme.push({ 'app.navigation.directions': '{"active":true,"street":"Rua B","distance":"150 m"}' });
    assert.ok(open() && part('maneuver').classList.contains('is-text-only'), 'no arrow without a manoeuvre');
    for (const bad of ['', 'x', 'null']) { theme.push({ 'app.navigation.directions': bad }); assert.ok(!open(), `unreadable: "${bad}"`); }
    const given = start({ bridge: { getTurnByTurnHost: () => '{"owner":"host"}' } });
    assert.equal(given.root.querySelector('.dashboard-tbt-strip'), null, 'the driver gave the card to Impulse');
    assert.ok(!JSON.parse(given.calls.find(([name]) => name === 'subscribe')[1]).includes('app.navigation.directions'));
    assert.ok(start({ bridge: { getTurnByTurnHost: undefined } }).root.querySelector('.dashboard-tbt-strip'), 'older app');
});

test('cluster switch: only a real false hides the page', () => {
    const theme = start();
    const html = theme.root.parentNode;
    theme.window.control('clusterEnabled', false); assert.ok(html.classList.contains('cluster-disabled'));
    theme.window.control('clusterEnabled', true); assert.ok(!html.classList.contains('cluster-disabled'));
});

test('a bridge that throws does not stop the dials', () => {
    const fail = () => { throw new Error('bridge'); };
    const theme = start({ data: car, bridge: { subscribe: fail, getPreference: fail, setAppDefaultDimensions: fail, heartbeat: fail, updateCarData: fail } });
    theme.push({ speed: 50 });
    assert.notEqual(theme.text('g20-speed'), '--');
    openVehicle(theme);
    theme.key('ENTER');
    assert.equal(theme.menu('hint'), 'Indisponível');
    theme.run(5000);
});

test('cleanup leaves no timer, frame or listener, and is safe to repeat', () => {
    const theme = start({ data: car });
    theme.card(1);
    theme.window.onDataChanged(KEYS.speed, 90);
    theme.run(50);
    theme.window.cleanup(); theme.window.cleanup();
    assert.equal(theme.tasks.size, 0);
    assert.equal([...theme.listeners.values()].reduce((sum, set) => sum + set.size, 0), 0);
    assert.equal(theme.calls.filter(([name]) => name === 'unsubscribe').length, 1);
    theme.window.onDataChanged(KEYS.speed, 10); theme.window.onKeyEvent('ENTER'); theme.window.onCardChanged(3);
    assert.equal(theme.tasks.size, 0);
});

console.log(`PASS G20 runtime: ${cases} cases.`);
