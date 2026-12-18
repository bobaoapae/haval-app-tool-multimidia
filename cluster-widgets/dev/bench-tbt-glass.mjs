// Desktop proxy benchmark for the turn-by-turn card surface (docs/architecture/tbt-host-card.md).
//
// NOT a head-unit measurement. It runs headless Chrome with software compositing and a throttled
// CPU, draws the real shared card (shared/tbt/tbtCard.css) over a busy 1920x720 page, and compares
// frame pacing and main-thread cost for each card surface. It ranks the options; the car (Chromium
// 91, Adreno through the hypervisor) still has to confirm them with ClusterPerf.
//
//   node dev/bench-tbt-glass.mjs            (CHROME=<path to chrome> to override)
//
// Needs Node 22+ (global WebSocket) and a local Chrome. Prints one line per scenario.
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const cardCss = fs.readFileSync(path.resolve(here, '../source/v1.0/shared/tbt/tbtCard.css'), 'utf8');
const chrome = process.env.CHROME || 'C:/Program Files/Google/Chrome/Application/chrome.exe';
const SECONDS = Number(process.env.BENCH_SECONDS || 6);
const THROTTLE = Number(process.env.BENCH_CPU_THROTTLE || 1);
const REPS = Number(process.env.BENCH_REPS || 3);

const SURFACES = {
    none: '.dashboard-tbt-strip{display:none!important}',
    today: '', // tbtCard.css as shipped: rgba tint + backdrop-filter blur(18px) + 32px shadow
    solid: '.dashboard-tbt-strip::before,.dashboard-tbt-lanes{background:#080c14;backdrop-filter:none;-webkit-backdrop-filter:none}',
    glass: `.dashboard-tbt-strip::before,.dashboard-tbt-lanes{backdrop-filter:none;-webkit-backdrop-filter:none;
        background:linear-gradient(180deg,rgba(255,255,255,.10),rgba(255,255,255,.02) 38%,rgba(255,255,255,0)),rgba(14,20,32,.72);
        border:1px solid rgba(255,255,255,.16);box-shadow:inset 0 1px 0 rgba(255,255,255,.22)}`,
    blur8: '.dashboard-tbt-strip::before,.dashboard-tbt-lanes{backdrop-filter:blur(8px);-webkit-backdrop-filter:blur(8px)}',
};

// The page: a theme-like background, gauge arcs, a needle and a ticking clock that animate every
// frame (damage), and the card in the middle. "under" puts an animated block right under the card
// (worst case: the card's backdrop changes every frame); "beside" keeps the damage away from it.
function page(surface, damage) {
    const block = damage === 'under'
        ? '<div id="dmg" style="position:absolute;left:760px;top:110px;width:400px;height:90px;background:linear-gradient(90deg,#1e88e5,#43a047)"></div>'
        : '<div id="dmg" style="position:absolute;left:60px;top:560px;width:220px;height:60px;background:linear-gradient(90deg,#1e88e5,#43a047)"></div>';
    return `<!doctype html><html><head><style>
html,body{margin:0;width:1920px;height:720px;overflow:hidden;background:radial-gradient(circle at 30% 40%,#24324a,#05070b 70%);font-family:sans-serif}
.arc{position:absolute;border-radius:50%;border:18px solid rgba(80,160,255,.35)}
#needle{position:absolute;left:330px;top:150px;width:6px;height:220px;background:#f44;transform-origin:50% 100%}
#clock{position:absolute;left:900px;top:20px;color:#fff;font-size:40px}
${cardCss}
${SURFACES[surface]}
</style></head><body>
<div class="arc" style="left:120px;top:90px;width:440px;height:440px"></div>
<div class="arc" style="left:1360px;top:90px;width:440px;height:440px"></div>
<div id="needle"></div><div id="clock">12:00:00</div>${block}
<div class="dashboard-tbt-strip" style="display:flex">
  <div class="dashboard-tbt-maneuver"><span class="dashboard-tbt-glyph">➤</span><span class="dashboard-tbt-distance">300 m</span></div>
  <div class="dashboard-tbt-text"><span class="dashboard-tbt-street">Av. Paulista</span>
    <div class="dashboard-tbt-remaining"><div class="dashboard-tbt-metric is-dist"><span class="dashboard-tbt-metric-value">12 km</span><span class="dashboard-tbt-metric-label">DISTÂNCIA</span></div>
    <div class="dashboard-tbt-metric is-eta"><span class="dashboard-tbt-metric-value">18 min</span><span class="dashboard-tbt-metric-label">TEMPO</span></div>
    <div class="dashboard-tbt-metric is-arrival"><span class="dashboard-tbt-metric-value">12:18</span><span class="dashboard-tbt-metric-label">CHEGADA</span></div></div></div>
  <div class="dashboard-tbt-lanes" style="display:flex"><span class="dashboard-tbt-lane"></span><span class="dashboard-tbt-lane is-used"></span><span class="dashboard-tbt-lane"></span></div>
</div>
<script>
window.__frames=[];
let a=0;
function tick(t){a=(a+1.7)%240;
 document.getElementById('needle').style.transform='rotate('+(a-120)+'deg)';
 document.getElementById('dmg').style.transform='translateX('+(Math.sin(t/300)*40)+'px)';
 document.getElementById('clock').textContent=new Date(t).toISOString().slice(14,23);
 window.__frames.push(t);requestAnimationFrame(tick);}
requestAnimationFrame(tick);
</script></body></html>`;
}

async function cdp(wsUrl) {
    const ws = new WebSocket(wsUrl);
    await new Promise((ok, fail) => { ws.onopen = ok; ws.onerror = fail; });
    let id = 0;
    const pending = new Map();
    ws.onmessage = (m) => {
        const msg = JSON.parse(m.data);
        if (msg.id && pending.has(msg.id)) { pending.get(msg.id)(msg); pending.delete(msg.id); }
    };
    const send = (method, params = {}) => new Promise((ok) => {
        id += 1; pending.set(id, ok); ws.send(JSON.stringify({ id, method, params }));
    });
    return { send, close: () => ws.close() };
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function main() {
    const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'tbt-bench-'));
    const proc = spawn(chrome, [
        '--headless=new', '--remote-debugging-port=0', `--user-data-dir=${profile}`,
        '--disable-gpu', '--window-size=1920,720', '--no-first-run', '--no-default-browser-check',
        '--disable-background-timer-throttling', '--disable-renderer-backgrounding', 'about:blank',
    ], { stdio: ['ignore', 'ignore', 'pipe'] });
    const wsBrowser = await new Promise((ok, fail) => {
        let buf = '';
        proc.stderr.on('data', (d) => {
            buf += d;
            const m = /DevTools listening on (ws:\/\/\S+)/.exec(buf);
            if (m) ok(m[1]);
        });
        setTimeout(() => fail(new Error('Chrome did not start')), 20000);
    });
    const port = new URL(wsBrowser).port;
    const targets = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
    const pageTarget = targets.find((t) => t.type === 'page');
    const c = await cdp(pageTarget.webSocketDebuggerUrl);
    const b = await cdp(wsBrowser);
    // CPU seconds per process type (browser-level SystemInfo). Blur and compositing cost lands in the
    // GPU process (software compositing with --disable-gpu), not on the renderer's main thread.
    const cpuByType = async () => {
        const r = await b.send('SystemInfo.getProcessInfo');
        const out = {};
        for (const p of r.result.processInfo) out[p.type] = (out[p.type] || 0) + p.cpuTime;
        return out;
    };
    await c.send('Page.enable');
    await c.send('Performance.enable');
    await c.send('Emulation.setDeviceMetricsOverride', { width: 1920, height: 720, deviceScaleFactor: 1, mobile: false });
    await c.send('Emulation.setCPUThrottlingRate', { rate: THROTTLE });

    const results = [];
    const median = (xs) => xs.slice().sort((x, y) => x - y)[Math.floor(xs.length / 2)];
    for (const damage of ['beside', 'under']) {
        for (const surface of Object.keys(SURFACES)) {
          const reps = [];
          for (let rep = 0; rep < REPS; rep++) {
            const file = path.join(profile, `${surface}-${damage}.html`);
            fs.writeFileSync(file, page(surface, damage));
            await c.send('Page.navigate', { url: 'file:///' + file.replace(/\\/g, '/') });
            await sleep(1500); // settle
            await c.send('Runtime.evaluate', { expression: 'window.__frames=[]' });
            const before = await c.send('Performance.getMetrics');
            const cpuBefore = await cpuByType();
            await sleep(SECONDS * 1000);
            const after = await c.send('Performance.getMetrics');
            const cpuAfter = await cpuByType();
            const cpuMsPerS = (type) => +(((cpuAfter[type] || 0) - (cpuBefore[type] || 0)) * 1000 / SECONDS).toFixed(1);
            const res = await c.send('Runtime.evaluate', { expression: 'JSON.stringify(window.__frames)', returnByValue: true });
            const frames = JSON.parse(res.result.result.value);
            const gaps = frames.slice(1).map((t, i) => t - frames[i]).sort((x, y) => x - y);
            const metric = (r, name) => r.result.metrics.find((m) => m.name === name)?.value || 0;
            const taskMs = (metric(after, 'TaskDuration') - metric(before, 'TaskDuration')) * 1000;
            const row = {
                damage, surface,
                fps: +(frames.length / SECONDS).toFixed(1),
                p50: +gaps[Math.floor(gaps.length * 0.5)]?.toFixed(1),
                p95: +gaps[Math.floor(gaps.length * 0.95)]?.toFixed(1),
                over33: gaps.filter((g) => g > 33.4).length,
                mainMsPerS: +(taskMs / SECONDS).toFixed(1),
                gpuProcMsPerS: cpuMsPerS('GPU'),
                rendererMsPerS: cpuMsPerS('renderer'),
                browserMsPerS: cpuMsPerS('browser'),
            };
            reps.push(row);
          }
          // Median of the repetitions, per figure.
          const row = { ...reps[0] };
          for (const k of Object.keys(row)) if (typeof row[k] === 'number') row[k] = median(reps.map((r) => r[k]));
          results.push(row);
          console.log(JSON.stringify(row));
        }
    }
    c.close();
    b.close();
    proc.kill();
    return results;
}

main().catch((e) => { console.error(e); process.exit(1); });
