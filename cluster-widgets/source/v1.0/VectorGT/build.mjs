import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { renderSharedRuntimeScript } from '../G20/scripts/shared-runtime.mjs';

const root = path.dirname(fileURLToPath(import.meta.url));
const read = file => fs.readFileSync(path.join(root, file), 'utf8').replace(/\r\n/g, '\n');
fs.writeFileSync(path.join(root, 'src/shared-runtime.js'), renderSharedRuntimeScript(root));
const font = fs.readFileSync(path.resolve(root, 'src/plex-regular.woff2'));
const html = read('index.html')
    .replace(/^[ \t]*<script src="[^"]+(?:g20|vector)-demo\.js" defer><\/script>\n/gm, '')
    .replace(/<link rel="stylesheet" href="\.\/([^"]+)">/g, (_, file) => `<style>\n${read(file)}\n</style>`)
    .replace('../car-bg.png', 'data:image/png;base64,' + fs.readFileSync(path.join(root, 'car-bg.png')).toString('base64'))
    .replace(/\.\.\/((?:sport-|eco-)?(?:prisma|fluxo|matriz)|(?:sport|eco)-gradiente|dark-diamonds)\.webp/g, file => 'data:image/webp;base64,' + fs.readFileSync(path.join(root, path.basename(file))).toString('base64'))
    .replace('../option-chips.webp', 'data:image/webp;base64,' + fs.readFileSync(path.join(root, 'option-chips.webp')).toString('base64'))
    .replace('./vector-digits.woff2', 'data:font/woff2;base64,' + fs.readFileSync(path.join(root, 'src/vector-digits.woff2')).toString('base64'))
    .replace('./vector-back.woff2', 'data:font/woff2;base64,' + fs.readFileSync(path.join(root, 'src/vector-back.woff2')).toString('base64'))
    .replace('./plex-regular.woff2', 'data:font/woff2;base64,' + font.toString('base64'))
    .replace(/<script src="\.\/([^"]+)" defer><\/script>/g, (_, file) => `<script>\n${read(file)}\n</script>`);
if (/(?:g20|vector)-demo|\b(?:src|href)=["']\.\/|url\(["']?(?:https?:|\.\.)/.test(html)) throw Error('External resource or demo in package');
const output = path.resolve(root, '../../../Themes/v1.0/VectorGT');
for (const dir of [path.join(root, 'dist'), output]) {
    fs.mkdirSync(dir, { recursive: true });
    fs.writeFileSync(path.join(dir, 'app.html'), html);
}
const pictures = fs.readdirSync(root).filter(file => /^(?:violeta|opcao)-[a-z0-9-]+\.webp$/.test(file));
for (const file of [...pictures, 'theme.xml', 'thumbnail.png', 'thumb-1.webp', 'thumb-2.webp', 'thumb-3.webp', 'car-bg.png', 'prisma.webp', 'fluxo.webp', 'matriz.webp', 'dark-diamonds.webp', 'sport-gradiente.webp', 'sport-prisma.webp', 'sport-fluxo.webp', 'sport-matriz.webp', 'eco-gradiente.webp', 'eco-prisma.webp', 'eco-fluxo.webp', 'eco-matriz.webp']) fs.copyFileSync(path.join(root, file), path.join(output, file));
console.log('VectorGT', Buffer.byteLength(html), 'bytes');
