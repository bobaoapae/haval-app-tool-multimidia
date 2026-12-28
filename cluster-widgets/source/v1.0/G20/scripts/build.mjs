import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { renderBundle } from './bundle.mjs';
import { renderSharedRuntimeScript } from './shared-runtime.mjs';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const published = path.resolve(root, '../../../Themes/v1.0/G20');
fs.writeFileSync(path.join(root, 'src/shared-runtime.js'), renderSharedRuntimeScript(root));
const html = renderBundle(root);
for (const directory of [path.join(root, 'dist'), published]) {
    fs.mkdirSync(directory, { recursive: true });
    fs.writeFileSync(path.join(directory, 'app.html'), html);
}
for (const file of ['theme.xml', 'thumbnail.png', 'thumb-1.webp', 'thumb-2.webp', 'thumb-3.webp', 'car-bg.png']) fs.copyFileSync(path.join(root, file), path.join(published, file));
console.log(`G20: ${Buffer.byteLength(html)} bytes, self-contained.\n${published}`);
