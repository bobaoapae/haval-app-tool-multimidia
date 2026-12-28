import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { renderSharedRuntimeScript } from '../../G20/scripts/shared-runtime.mjs';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8').replace(/\r\n/g, '\n');
fs.writeFileSync(path.join(root, 'src/shared-runtime.js'), renderSharedRuntimeScript(root));
// The shared menu and runtime are G20's; its demo and this theme's never ship.
const picture = (file) => 'data:image/webp;base64,' + fs.readFileSync(path.join(root, 'assets', file)).toString('base64');
const html = read('index.html')
    .replace(/^[ \t]*<script src="[^"]+-demo\.js" defer><\/script>\n/gm, '')
    .replace(/<link rel="stylesheet" href="\.\/([^"]+)">/g, (_, file) => `<style>\n${read(file).replace(/\.\.\/assets\/([\w-]+\.webp)/g, (_, name) => picture(name))}\n</style>`)
    .replace(/<script src="\.\/([^"]+)" defer><\/script>/g, (_, file) => `<script>\n${read(file)}\n</script>`);
if (/-demo\.js"|\b(?:src|href)=["']\.\/|url\(["']?(?:https?:|\.\.)/.test(html)) throw new Error('External resource or demo in package');

const published = path.resolve(root, '../../../Themes/v1.0/RR');
for (const directory of [path.join(root, 'dist'), published]) {
    fs.mkdirSync(directory, { recursive: true });
    fs.writeFileSync(path.join(directory, 'app.html'), html);
}
// The pictures of the options travel beside theme.xml, which names them (scripts/make-option-pictures.py).
const options = [...read('theme.xml').matchAll(/<optionImages>([^<]*)</g)].flatMap((match) => match[1].split(',').map((name) => name.trim()));
for (const file of ['theme.xml', 'thumbnail.png', 'thumb-1.webp', 'thumb-2.webp', 'thumb-3.webp', 'car-bg.png', ...options]) fs.copyFileSync(path.join(root, file), path.join(published, file));
console.log(`RR: ${Buffer.byteLength(html)} bytes, self-contained.`);
