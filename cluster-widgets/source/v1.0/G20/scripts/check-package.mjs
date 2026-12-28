// The published package is the current source, self-contained, and has no demo code.
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';
import { renderBundle } from './bundle.mjs';
import { renderSharedRuntimeScript } from './shared-runtime.mjs';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const published = path.resolve(root, '../../../Themes/v1.0/G20');
const read = (...parts) => fs.readFileSync(path.join(...parts), 'utf8').replace(/\r\n/g, '\n');
const html = renderBundle(root);
const manifest = read(root, 'theme.xml');

assert.equal(read(root, 'src/shared-runtime.js'), renderSharedRuntimeScript(root), 'src/shared-runtime.js is stale; run npm run build');
assert.ok(read(published, 'app.html') === html, 'published app.html is stale; run npm run build');
assert.equal(read(published, 'theme.xml'), manifest, 'published theme.xml is stale; run npm run build');
for (const file of ['thumbnail.png', 'thumb-1.webp', 'thumb-2.webp', 'thumb-3.webp', 'car-bg.png']) assert.deepEqual(fs.readFileSync(path.join(published, file)), fs.readFileSync(path.join(root, file)), `${file} is stale; run npm run build`);
// Without both, Impulse leaves the car's clock, fuel and battery on screen.
assert.match(manifest, /<background>car-bg\.png<\/background>/);
for (const mask of ['fuelMask', 'batteryMask', 'topCenterMask']) assert.match(manifest, new RegExp(`<${mask} enabled="true"`));
const png = fs.readFileSync(path.join(root, 'car-bg.png'));
assert.deepEqual([png.readUInt32BE(16), png.readUInt32BE(20)], [1920, 720], 'the wallpaper fills the panel, unscaled');

assert.match(manifest, /<contractVersion>v1\.0<\/contractVersion>/);
assert.match(manifest, /<minBridgeVersion>1\.0\.2<\/minBridgeVersion>/);
assert.match(manifest, /<TurnByTurn owner="theme"\/>/);
const context = { window: {} };
vm.runInNewContext(read(root, 'src/g20-colors.js'), context);
const names = context.window.G20Colors.PALETTES.map((palette) => palette.name).join(', ');
assert.ok(manifest.includes(`<options>${names}</options>`), 'theme.xml colours and PALETTES differ');
assert.ok(manifest.includes(`<default>${names.split(', ')[0]}</default>`));

vm.runInNewContext(read(root, 'src/g20-status.js'), context);
for (const [name, options] of Object.entries(context.window.G20Status.OPTIONS)) {
    const entry = manifest.match(/<configuration>[\s\S]*?<\/configuration>/g).find((item) => item.includes(`<stateVariable>${name}</stateVariable>`));
    assert.ok(entry, `theme.xml has no ${name}`);
    assert.ok(entry.includes(`<default>${options[0]}</default>`), `${name}: defaults differ`);
    const listed = entry.match(/<options>(.*)<\/options>/);
    assert.deepEqual(listed ? listed[1].split(', ').sort() : ['false', 'true'], [...options].sort(), `${name}: options differ`);
}

// The speed limit sign is the car's. Ours exists only in the demo, which never ships.
assert.ok(read(root, 'index.html').includes('src/g20-demo.js'));
const demoCode = html.match(/g20-demo|speed_?limit|["'>]READY["'<]/i);
assert.ok(!demoCode, `demo code in the package: ${demoCode}`);
// Not in the car's Android 9 WebView.
const ownCss = read(root, 'src/g20.css');
assert.doesNotMatch(ownCss, /\binset:|(?:^|[;{\s])gap:|aspect-ratio|backdrop-filter|mask-mode|@keyframes|animation:/);
for (const file of ['g20-geometry', 'g20-gauges', 'g20-colors', 'g20-menu', 'g20-status', 'g20']) {
    assert.doesNotMatch(read(root, `src/${file}.js`), /\?\.|\?\?/, `${file}.js uses syntax the WebView may not have`);
}
assert.ok(Buffer.byteLength(html) < 400000, `bundle is ${Buffer.byteLength(html)} bytes`);
assert.equal((html.match(/data:image\/webp;base64,/g) || []).length, 2, 'both cars of the tyre page are in the package');
const ids = [...read(root, 'index.html').matchAll(/\bid="([^"]+)"/g)].map((match) => match[1]);
assert.equal(ids.length, new Set(ids).size, 'duplicate DOM ids');
console.log('PASS G20 package: current, self-contained, no demo code, colours match theme.xml.');
