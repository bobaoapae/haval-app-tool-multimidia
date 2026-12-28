import fs from 'node:fs';
import path from 'node:path';

// One self-contained app.html: every stylesheet (with its pictures) and script in index.html is pasted in place.
// The demo script is the exception. It is for opening the source in a browser and never ships.
export function renderBundle(root) {
    const read = (file) => fs.readFileSync(path.join(root, file), 'utf8').replace(/\r\n/g, '\n');
    const css = (file) => read(file).replace(/url\("\.\.\/(assets\/[^"]+\.webp)"\)/g, (_, picture) => `url("data:image/webp;base64,${fs.readFileSync(path.join(root, picture), 'base64')}")`);
    const html = read('index.html')
        .replace(/\n[ \t]*<script src="\.\/src\/g20-demo\.js" defer><\/script>/, '')
        .replace(/<link rel="stylesheet" href="\.\/([^"]+)">/g, (_, file) => `<style>\n${css(file)}\n</style>`)
        .replace(/<script src="\.\/([^"]+)" defer><\/script>/g, (_, file) => `<script>\n${read(file)}\n</script>`);
    if (/\b(?:src|href)=["']\.\//.test(html) || /url\(["']?(?:https?:|\.\.)/.test(html) || /g20-demo/.test(html)) {
        throw new Error('The bundle must be self-contained and free of demo code');
    }
    return html;
}
