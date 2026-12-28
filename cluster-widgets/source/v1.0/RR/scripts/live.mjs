// Shows the styles of the last build on the cluster at once: no install, no reload. Debug builds of Impulse only.
//   node scripts/build.mjs && node scripts/live.mjs [serial]      node scripts/live.mjs --off [serial]
// Lasts until the theme is loaded again. Changes in the scripts (.js) or in index.html still need the files copied and
// the theme selected again. It reads the page's title first and stops when another theme is showing.
import { execFileSync } from "node:child_process";
import { readFileSync } from "node:fs";
const args = process.argv.slice(2), off = args.includes("--off"), serial = args.find(a => !a.startsWith("--"));
const adb = (...a) => execFileSync("adb", [...(serial ? ["-s", serial] : []), ...a], { encoding: "utf8" }).trim();
const pid = adb("shell", "pidof", "br.com.redesurftank.havalshisuku");
const port = adb("forward", "tcp:0", "localabstract:webview_devtools_remote_" + pid);
try {
    const html = readFileSync(new URL("../../../../Themes/v1.0/RR/app.html", import.meta.url), "utf8");
    const css = off ? "" : [...html.matchAll(/<style[^>]*>([\s\S]*?)<\/style>/g)].map(m => m[1]).join("\n");
    const page = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find(p => /^R&(amp;)?R$/.test(p.title));
    if (!page) throw Error("R&R is not the theme on the cluster");
    const socket = new WebSocket(page.webSocketDebuggerUrl);
    await new Promise((ok, no) => { socket.onopen = ok; socket.onerror = no; });
    const expression = `(() => { let s = document.getElementById("rr-live"); if (!s) { s = document.createElement("style"); s.id = "rr-live"; document.head.append(s); } s.textContent = ${JSON.stringify(css)}; return s.textContent.length; })()`;
    const reply = await new Promise(ok => { socket.onmessage = m => ok(JSON.parse(m.data)); socket.send(JSON.stringify({ id: 1, method: "Runtime.evaluate", params: { expression, returnByValue: true } })); });
    if (reply.result?.exceptionDetails) throw Error(JSON.stringify(reply.result.exceptionDetails));
    console.log(off ? "Back to the installed styles." : `Live: ${reply.result.result.value} characters of styles.`);
    socket.close();
} finally { adb("forward", "--remove", "tcp:" + port); }
