// The dials: scales, mirror symmetry, and free space around what the car and the menu draw.
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

const context = { window: {} };
vm.runInNewContext(fs.readFileSync(new URL('../src/g20-geometry.js', import.meta.url), 'utf8'), context);
const G = context.window.G20Geometry;
const left = G.dial(false), right = G.dial(true);

assert.equal(G.speedRatio(0), 0);
assert.equal(G.speedRatio(200), 1);
assert.equal(G.speedRatio(260), 1, 'the needle stops at the end of the scale');
assert.equal(G.speedRatio(NaN), 0);
for (let speed = 1; speed <= 200; speed++) assert.ok(G.speedRatio(speed) > G.speedRatio(speed - 1), `speed ${speed}`);
assert.equal(G.powerRatio(-G.MAX_REGEN), 0);
assert.equal(G.powerRatio(0), G.ZERO_POWER);
assert.equal(G.powerRatio(G.MAX_POWER), 1);
assert.equal(G.powerRatio(-300), 0);
assert.equal(G.powerRatio(900), 1);

// x, y, width, height. READY, sign and ESP are the car's (docs: fixed foreground zones).
const zones = {
    ready: [238, 315, 104, 60], sign: [225, 475, 90, 90], esp: [330, 445, 100, 100],
    speedDigits: [343, 284, 196, 156],
};
const menu = { title: [1426, 196, 120, 46], hint: [1353, 586, 266, 34] };
const inside = ([x, y, width, height], px, py) => px > x && px < x + width && py > y && py < y + height;
for (let step = 0; step <= 400; step++) {
    const ratio = step / 400;
    const a = left.outer(ratio), b = right.outer(ratio);
    assert.ok(Math.abs(1920 - a.x - b.x) < 1e-6 && Math.abs(a.y - b.y) < 1e-6, 'right dial mirrors the left');
    for (const [dial, boxes] of [[left, zones], [right, menu]]) {
        const needle = dial.needle(ratio);
        const length = Math.hypot(needle.x2 - needle.x1, needle.y2 - needle.y1);
        assert.ok(length > 46 && length < 75, `needle is ${length} px long at ${ratio}`);
        for (let part = 0; part <= 10; part++) {
            const x = needle.x1 + (needle.x2 - needle.x1) * part / 10, y = needle.y1 + (needle.y2 - needle.y1) * part / 10;
            assert.ok(x >= 0 && x <= 1920 && y >= 0 && y <= 720);
            for (const [name, box] of Object.entries(boxes)) assert.ok(!inside(box, x, y), `needle at ${ratio} crosses ${name}`);
        }
    }
}
// A head-on photo of the real cluster, traced and scaled to 1920x720: the dial must keep that shape.
const traced = [[642, 93], [582, 98], [522, 105], [462, 112], [401, 122], [341, 136], [311, 148], [259, 181], [218, 211], [181, 241], [150, 271], [124, 301],
    [104, 331], [91, 361], [87, 391], [93, 421], [104, 451], [124, 496], [150, 541], [179, 586], [214, 631], [243, 661]];
const outline = Array.from({ length: 1001 }, (_, index) => left.outer(index / 1000));
for (const [x, y] of traced) assert.ok(outline.some((p) => Math.hypot(p.x - x, p.y - y) < 5), `the dial leaves the traced shape at ${x},${y}`);
// The five menu rows, cut to the dial's curve: clear of the needle and of the scale numbers.
for (let row = 0; row < 5; row++) {
    const top = 258 + 63 * row, item = G.menuItem(top, 58, 12);
    const cut = [...item.shape.matchAll(/(-?[\d.]+)px (-?[\d.]+)px/g)].map((match) => [item.left + Number(match[1]), top + Number(match[2])]);
    for (const [x, y] of cut.slice(0, 7)) {
        assert.ok(x - 298 >= 1329, `row ${row} starts too far left at ${x - 298}`);
        for (let step = 0; step <= 400; step++) {
            const needle = right.needle(step / 400);
            assert.ok(Math.hypot(needle.x1 - x, needle.y1 - y) > 20, `row ${row} is too close to the needle`);
        }
        for (const [kw, half] of [[0, 9], [35, 17], [70, 17], [105, 17]]) {
            const label = right.inward(G.powerRatio(kw), 65);
            assert.ok(!inside([label.x - half - 4, label.y - 16, half * 2 + 8, 32], x, y), `row ${row} touches the number ${kw}`);
        }
    }
    assert.ok(item.padLeft >= 0 && item.padRight >= 0);
}
// What the driver can see: the steering wheel hides about 150 x 70 px of each top corner; keep twice that free.
// And the car's own lamps, measured on the same photo (docs/architecture/display-system.md).
const hidden = (x, y) => Math.min(x, 1920 - x) / 300 + y / 150 < 1;
const lamps = {
    lights: [391, 52, 102, 46], leftSignal: [555, 23, 55, 52], hazard: [619, 27, 47, 41], tyres: [340, 78, 41, 39], autoHold: [8, 423, 47, 33],
    seatBelt: [1269, 22, 34, 45], rightSignal: [1316, 25, 54, 49], parkingBrake: [1541, 82, 46, 35], assistance: [1762, 181, 32, 45], ev: [1867, 265, 46, 25],
};
const sides = [G.side(false), G.side(true)];
const symbols = [...fs.readFileSync(new URL('../src/g20-gauges.js', import.meta.url), 'utf8').matchAll(/translate\((\d+) (\d+)\) scale\(1\.25\)/g)].map((match) => [Number(match[1]), Number(match[2])]);
assert.equal(symbols.length, 2, 'fuel and battery symbols');
for (const [name, [x, y, width, height]] of Object.entries(lamps)) {
    for (const [left, top] of symbols) assert.ok(left + 30 < x - 4 || left > x + width + 4 || top + 30 < y - 4 || top > y + height + 4, `the symbol at ${left},${top} lies under the car's ${name} lamp`);
}
for (let step = 0; step <= 1000; step++) {
    for (const dial of [left, right, ...sides]) {
        const p = dial.outer(step / 1000);
        assert.ok(!hidden(p.x, p.y), `the dial goes under the steering wheel at ${p.x},${p.y}`);
        for (const [name, box] of Object.entries(lamps)) assert.ok(!inside([box[0] - 4, box[1] - 4, box[2] + 8, box[3] + 8], p.x, p.y), `the dial touches the car's ${name} lamp`);
    }
}
// The regeneration bars (g20-status.js) lie between the needle and the menu rows.
const status = fs.readFileSync(new URL('../src/g20-status.js', import.meta.url), 'utf8');
const [from, to, depth] = ['FROM', 'TO', 'DEPTH'].map((name) => Number(status.match(new RegExp(`REGEN_${name} = ([\\d.]+)`))[1]));
for (let step = 0; step <= 40; step++) {
    const p = right.inward(from + (to - from) * step / 40, depth + 4);
    for (let row = 0; row < 5; row++) {
        const item = G.menuItem(258 + 63 * row, 58, 12);
        const rowRight = [...item.shape.matchAll(/(-?[\d.]+)px (-?[\d.]+)px/g)].slice(0, 7).map((match) => [item.left + Number(match[1]), 258 + 63 * row + Number(match[2])]);
        for (const [x, y] of rowRight) assert.ok(Math.hypot(p.x - x, p.y - y) > 20, 'the regeneration bars touch the menu');
    }
    assert.ok(!inside(menu.hint, p.x, p.y), 'the regeneration bars cross the hint');
    for (let other = 0; other <= 400; other++) {
        const needle = right.needle(other / 400);
        assert.ok(Math.hypot(needle.x1 - p.x, needle.y1 - p.y) > 8, 'the needle touches the regeneration bars');
    }
}
// The rotation bars (g20-gauges.js) lie between the needle, the menu's title and its rows.
const gauges = fs.readFileSync(new URL('../src/g20-gauges.js', import.meta.url), 'utf8');
const [rpmFrom, rpmTo, rpmDepth] = ['FROM', 'TO', 'DEPTH'].map((name) => Number(gauges.match(new RegExp(`RPM_${name} = ([\\d.]+)`))[1]));
for (let step = 0; step <= 60; step++) {
    const p = right.inward(rpmFrom + (rpmTo - rpmFrom) * step / 60, rpmDepth + 5);
    assert.ok(!inside(menu.title, p.x, p.y), 'the rotation bars cross the title');
    for (let row = 0; row < 5; row++) {
        const top = 258 + 63 * row, item = G.menuItem(top, 58, 12);
        // The end of the row's text or colour dot (g20-menu.js keeps 16 px more); the row's own box is see-through.
        const x = item.left + item.width - item.padRight - 16;
        for (const y of [top + 16, top + 29, top + 42]) assert.ok(Math.hypot(p.x - x, p.y - y) > 16, `the rotation bars touch row ${row}`);
    }
}
// The frame of the car's card: clear of the card (radius 196), and its top, bottom and ends lie on the dial's own lines.
const frame = G.cardFrame(), numbers = frame.line.replace(/[MLQ]/g, ' ').trim().split(/\s+/).map(Number);
const corners = Array.from({ length: numbers.length / 2 }, (_, index) => [numbers[index * 2], numbers[index * 2 + 1]]);
for (let i = 1; i < corners.length; i++) {
    for (let part = 0; part <= 20; part++) {
        const at = [0, 1].map((axis) => corners[i - 1][axis] + (corners[i][axis] - corners[i - 1][axis]) * part / 20);
        assert.ok(Math.hypot(at[0] - G.CARD.x, at[1] - G.CARD.y) > 197, `the frame cuts the car's card at ${at}`);
    }
}
const innerLine = [...right.track.matchAll(/(-?[\d.]+) (-?[\d.]+)/g)].map((match) => [Number(match[1]), Number(match[2])]);
const onInnerLine = ([x, y]) => innerLine.some((a, i) => {
    if (!i) return false;
    const b = innerLine[i - 1], t = Math.max(0, Math.min(1, ((x - b[0]) * (a[0] - b[0]) + (y - b[1]) * (a[1] - b[1])) / Math.hypot(a[0] - b[0], a[1] - b[1]) ** 2));
    return Math.hypot(b[0] + (a[0] - b[0]) * t - x, b[1] + (a[1] - b[1]) * t - y) < 2;
});
assert.ok(onInnerLine(G.CARD.line[1]) && onInnerLine(G.CARD.line[3]), "the frame leaves the dial's inner line");
for (const [x, y] of [G.CARD.line[0], G.CARD.line[4]]) {
    assert.ok(Array.from({ length: 1001 }, (_, i) => right.outer(i / 1000)).some((p) => Math.hypot(p.x - x, p.y - y) < 4), `the frame does not reach the white edge at ${x},${y}`);
}
assert.equal(G.powerPercent(null), null);
assert.equal(G.band(left, 0, 0), '', 'nothing is drawn at rest');
assert.match(G.band(left, 0, 0.5), /^M[\d .L-]+Z$/);
assert.equal(G.band(right, 0.28, 0.1), G.band(right, 0.1, 0.28));
console.log('PASS G20 geometry: scales, mirror, needles clear of the car\'s zones, digits, lamps, menu and the steering wheel; rows on the curve.');
