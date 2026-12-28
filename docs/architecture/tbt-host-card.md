# Turn-by-turn card owned by the host (theme-agnostic TBT)

Status: **agreed with the owner on 2026-11-24** (changes recorded in §9: the default style is a
dark translucent card without blur on every theme, and the themes' own "Exibir Card de Navegação"
is retired). **Implemented 2026-11-25** on this branch; not yet tried on the car (§7).
Branch: `feature/tbt-host-card` (from local `integration/carplay-v10`).

Owner request (2026-11-22):

- "make the TBT agnostic from the theme and then theme can override it", so the Telas screen gets
  a TBT section with enable/disable, size and position on screen;
- "can we make TBT frost glass transparency? even if car doesnt support, any chance we could do it
  somehow?"

## 1. Today

| Piece | Where | Notes |
|---|---|---|
| Card | `cluster-widgets/source/v1.0/shared/tbt/` (`tbtCard.js`, `tbtCard.css`, `tbtTurnIcons.js`, `tbtLanes.js`) | Stateless: `createTbtCard()` returns `{element, update, setRadar}`. Text-only rule (no arrow without `turn`, `turn_id` or numeric `distance_m`), HUD-angle arrows, lanes sub-card, dynamic roundabout, radar sign. |
| Default mount | `default/src/core/components/dashboardInfo.js` (state in `src/core/main.js`) | Card at `top:80px`, centred. |
| Minimalist mount | `minimalist/src/core/components/dashboardInfo.js` | Same place; its stylesheet makes the card **opaque** (`#080c14`). |
| ApexGT mount | `ApexGT/src/apex-tbt.js` via the generated `src/shared-runtime.js` (`window.ApexShared`) | `apex-tbt.css` moves it to `top:130px`. |
| Data | `app.navigation.directions`, `app.navigation.radar` | Published by `NavigationOwnership` (first source to share navigation wins) and `RadarManager`. |
| Host switch | `SharedPreferencesKeys.CLUSTER_SHOW_NAVIGATION` ("Navegação do Android Auto no painel" in Telas) | Off: `ThemeBridgeImpl.forTheme` sends the theme "no navigation". HUD and radar unaffected. |
| Theme switch | `showNavigationCard` in Default and Minimalist `theme.xml` ("Exibir Card de Navegação") | Off: the theme feeds its card "no navigation". ApexGT has no such setting. |

The card shows on every theme card (0, 1 and 3) while guidance or a radar alert is active. It is
hidden with the rest of the page when the host sends `clusterEnabled=false`
(`html.cluster-disabled`, `shared/runtime/clusterVisibility.css`).

### What the car really draws today (measured on the built packages)

`tbtCard.css` declares `backdrop-filter: blur(18px)` plus the `-webkit-` copy. The packages differ:

| Package | Card surface on the car | Why |
|---|---|---|
| Default 1.4.51 (`res/raw/app.html`) | `rgba(8,12,20,.62)` tint, **no blur** | Parcel's CSS minifier kept only `-webkit-backdrop-filter`. Chromium ignores that prefix; Chrome 157 computes `backdrop-filter: none` on the built page. |
| Minimalist 1.0.11 | Opaque `#080c14`, **no blur** | Same minifier result, and the fill is opaque anyway. |
| ApexGT 1.0.20 | `.62` tint **with a real `blur(18px)`** | Its bundler copies the CSS verbatim. |

Screenshots of ApexGT with and without the blur are indistinguishable: the card sits over a dark,
almost flat background. Over the Android Auto / CarPlay map and the D1 wallpaper, CSS blur cannot do
anything at all. Those are native layers *below* the WebView, so `backdrop-filter` only ever sees
transparent pixels there. Whether Chromium 91 also ignores the `-webkit-` prefix is **a confirmar no
carro** (expected: yes; Chromium never shipped that alias).

## 2. Options

### (a) Native layer drawn by `InstrumentProjector2`

An Android `View` in the projector's root `FrameLayout`, above the theme WebView, drawing the card
with `Canvas` (turn icons could reuse `hud/HudTbtIcons.kt`).

- Theme-proof: theme CSS cannot touch it, and a theme whose bundle aborted still gets it.
- **A second implementation of the card.** Glyph set, dynamic roundabout, lanes, radar sign, the
  three-figure row and the Khand font all have to be redrawn in `Canvas` and kept pixel-equal to the
  JS card, which the theme fallback (older hosts) still uses. Every later card change costs twice
  and drifts.
- The only override a theme gets is on/off: it cannot restyle or paint around a view stacked above it.
- No performance or freeze isolation. It draws on the same RenderThread as the WebView, so the
  WebView's GPU-allocation stalls (libgsl/hab) freeze it too.
- No blur either: `RenderEffect` needs API 31 and the head unit runs Android 9 (API 28).
- The visibility rules the WebView already follows (`clusterEnabled`, warnings, safety UI on D3,
  theme swap) would need duplicating natively.

### (b) Host injects the shared JS card into the theme WebView (chosen)

After `onPageFinished`, the host runs one generated script: the shared card built into a classic
IIFE (the same technique as ApexGT's `scripts/shared-runtime.mjs`). It adds one fixed-position
container to `<body>` and receives directions, radar and its configuration only from the host.

- **One implementation.** The same `shared/tbt` code, so today's visuals, the text-only rule and
  the HUD-angle arrows carry over unchanged.
- Theme override is natural. The card lives in the theme's document, so a theme can restyle it
  with CSS (it already does: Minimalist's opaque fill applies unchanged) and declare its preferences
  in `theme.xml`.
- Follows the page: `html.cluster-disabled` hides it with the theme, and a reload or theme swap
  removes it.
- Independent of the theme's own bundle: the injected script runs separately, so a theme that hits
  the module-abort failure mode still shows guidance.
- Same rendering cost as today's in-theme card, because the themes that hand over stop mounting theirs.
- Risks: CSS collisions (both directions), stacking against theme overlays, re-injection on every
  page load. See §8.

**Decision: (b).** It is the only option that keeps one card implementation, keeps today's look
with no redraw work, and gives themes a real override path. (a) buys theme-proofing, which (b)
already gets in practice (separate script, host-fed). It pays for that with a permanent second
renderer and no blur benefit.

## 3. Host card runtime

| Piece | Implementation |
|---|---|
| Generated asset | `app/src/main/assets/tbt/hostTbtCard.js`, built from `shared/tbt/*` (+ `tbtCard.css` as a string) by `cluster-widgets/source/v1.0/shared/tbt/build-host-card.mjs`. A check fails when the committed asset is stale (like ApexGT's `check-package`). |
| Injection | `TbtHostCard.onPageFinished` (after the heartbeat/polyfills), only when the resolved owner is `host` (§4). Idempotent: `window.__impulseTbt` guards a second run. The owner comes from the theme metadata the projector sets *before* loading the page (`loadedThemeTurnByTurn()`; the bundled Default reads `assets/Default/theme.xml`), so the theme's own init and the injection agree. |
| DOM | `<div id="impulse-tbt-host" class="impulse-tbt-host style-…">` appended to `<body>`: `position:fixed; inset:0; pointer-events:none; z-index:2147483000` (above every theme layer, owner 2026-11-25; one step under the Theme Lab foreground), holding one `createTbtCard()` element. If a theme removes it, the next update re-appends it (`isConnected` check, no observer). |
| Data | `InstrumentProjector2.handleDataChanged` forwards `app.navigation.directions` (through the same `forTheme` gate) and `app.navigation.radar` to `window.__impulseTbt.update/setRadar`. This happens independently of theme subscriptions, after the existing same-value dedup. Directions arrive throttled by `AndroidAutoNavigationTelemetry` (~1 Hz). It adds one `evaluateJavascript` per update, the same rate the theme gets today, and nothing for themes that keep their own card. |
| Config | `window.__impulseTbt.configure({x, y, scale, style, opacity})`, sent at injection and on every Telas preference change (`prefsListener`). Geometry is resolved and clamped in Kotlin (`TbtHostCardPolicy`, §5), so JS only applies it. |
| Sample | `window.__impulseTbt.showSample(15000)`: Telas' "Mostrar no cluster por 15 s" (through `TbtHostCard.requestSample()`) shows a sample maneuver on the host card only; real pushes wait and are drawn after. |
| Placement | `left: x; top: y; transform: translateX(-50%) scale(s); transform-origin: top center` on the card: `x` is the card's centre, `y` its top, in the 1920×720 canvas. |
| Source-agnostic | It reads only the owner-arbitrated `app.navigation.directions`. No Android Auto or CarPlay code is touched; CarPlay's text-only guidance hides the glyph as today. |
| Not injected | Legacy SportRed/SportRedLite (trusted immutable packages; see Q5), and themes whose owner resolves to `theme` or `none`. |
| Diagnostics | `cluster_tbt_host_card` in cluster-diagnostics (through the projector's `logClusterPerfEvent`, so ClusterPerf logs it too in debug builds) on inject, configure and sample, with the config JSON. Gives A/B windows for §6. |

## 4. Theme override (additive to contract v1.0, bridge 1.0.3)

### 4.1 Manifest: optional `<TurnByTurn>` element

```xml
<TurnByTurn owner="host" x="960" y="130" scale="100"/>
```

| Attribute | Values | Meaning |
|---|---|---|
| `owner` | `host` \| `theme` \| `none` | `host`: Impulse draws the card. `theme`: the theme draws its own (today's behaviour). `none`: no card on this theme. |
| `x`, `y` | ints, optional | Where the card goes in the default Topo position (centre x, top y), clamped to the safe area (2026-12-18). Centro, Base and Personalizada ignore them. |
| `scale` | int, optional | Parsed but unused since 2026-12-04 (§11). Kept for compatibility. |

- **Element absent → `owner="theme"`.** Every installed theme (and every third-party theme) keeps
  exactly today's behaviour: the host never injects anything into it.
- Unknown or missing `owner` → `theme`. Bad numbers → host defaults (960, 80, 100).
- Attributes, not child elements, on purpose: `ThemeManager.parseThemeXml` matches tag names
  globally (see the `DisplayMode` comment), so `<x>`/`<width>` children would collide with
  `AppDefaultPosition`. Older hosts ignore the unknown tag (the parser's `when` has no `else`).

### 4.2 Bridge 1.0.3 (one optional method, feature-detected)

| Method | Returns / does |
|---|---|
| `getTurnByTurnHost(): String` | `{"v":1,"owner":"host"\|"theme"\|"none","enabled":bool}` for this page. A theme with `owner="host"` mounts its own card **only** when this method is missing (older host). |

Themes keep `<minBridgeVersion>1.0.2</minBridgeVersion>` and check
`typeof window.Android.getTurnByTurnHost === 'function'`, so a new theme still runs on an older APK.
No existing method, key, payload or layout rule changes.

### 4.3 CSS

The host card uses the shared class names (`.dashboard-tbt-strip`, `::before`, `.dashboard-tbt-lanes`,
…) inside `#impulse-tbt-host`. A theme may restyle it under `.impulse-tbt-host` (best effort: these
names are now documented). The host's own style classes (`style-glass`, `style-solid`, …) are more
specific, so the driver's choice in Telas wins over theme CSS. The `theme` style adds no
surface rules, so the theme's CSS shows unchanged.

### 4.4 Compatibility matrix

| APK | Theme | Result |
|---|---|---|
| older | any | Unchanged (the host knows nothing about TBT). |
| new | installed today (no `<TurnByTurn>`) | Unchanged: owner `theme`, no injection, the theme draws its own card. |
| older | updated (`owner="host"`) | `getTurnByTurnHost` missing → the theme mounts its own card, as today. |
| new | updated (`owner="host"`) | Host card; Telas settings apply; the theme mounts nothing. |

→ 100% backward compatible both ways. No contract v2. **An older theme's own card always wins**:
the decision comes from the loaded page's manifest (`TbtHostCardPolicy.loadedThemeSpec`), and only
an explicit `owner="host"` lets the host inject. A custom theme never inherits the bundled
Default's choice, and a debug build's external HTML (no manifest) keeps its own card too.
`TbtHostCardPolicyTest` pins all three.

### 4.5 The three themes

Each declares `owner="host"` and guards its mount with the feature check. Default and Minimalist
drop their own "Exibir Card de Navegação" setting (owner, 2026-11-24: theme settings are only for
overriding host configuration). The global Telas switch controls the card, and keeps reaching themes
that still draw their own through `forTheme`.

| Theme | Declares | Version |
|---|---|---|
| Default | `x="960" y="80"` | 1.4.52 (APK) |
| Minimalist | `x="960" y="80"` (its opaque CSS keeps applying) | 1.0.12 (OTA) |
| ApexGT | `x="960" y="130"` | 1.0.21 (OTA) |
| G20 | `x="960" y="24"` | 1.0.0 (OTA, not published yet) |

OTA packages are built into `Themes/v1.0/` and committed; publishing them is a separate step.

## 5. Telas: "Card de navegação no cluster"

A section component (`ui/components/TbtCardSection.kt`, like `HudLayoutSection`) inside the
virtual-cluster card. It replaces today's "Navegação do Android Auto no painel" row.

| Control | Preference (`SharedPreferencesKeys`) | Default |
|---|---|---|
| Mostrar card de navegação (Android Auto e CarPlay) | `CLUSTER_SHOW_NAVIGATION` (existing key, same meaning: also feeds "no navigation" to themes that draw their own) | on |
| Who draws it on the active theme | (read-only line: Impulse / o tema / nenhum) | from `theme.xml` |
| Permitir que o tema use o próprio card | `CLUSTER_TBT_HOST_REPLACES_THEME_CARD` (stored inverted) | on (pref `false`) |
| Posição: Topo · Centro · Base · Personalizada | `CLUSTER_TBT_POSITION` = `top`/`center`/`bottom`/`custom` (a stored `theme` reads as `top`) | `top` |
| X / Y (Personalizada) | `CLUSTER_TBT_X` (centre), `CLUSTER_TBT_Y` (top), 10 px steps | 960 / 80 |
| Tamanho 70–130 % | `CLUSTER_TBT_SCALE` (5 % steps) | 100 |
| Estilo: Vidro escuro · Sólido · Do tema · Vidro com desfoque (experimental) | `CLUSTER_TBT_STYLE` = `glass`/`solid`/`theme`/`glass_blur` | `glass` |
| Opacidade do fundo 30–95 % (Vidro escuro and desfoque) | `CLUSTER_TBT_OPACITY` | 70 (was 62 until 11-27: owner asked for a slightly darker card) |
| Preview + "Mostrar no cluster" (15 s sample maneuver, host card only, never the theme key) | none | none |

Since 2026-12-04 the controls live in the "Personalizar" popup of the Telas row "Mostrar mapa no
cluster durante navegação", and they are editable whatever the active theme does (§11); only the
"Mostrar no cluster" sample needs the host card on the cluster.

**Safe area** (`TbtHostCardPolicy`, pure Kotlin, unit-tested): the card's scaled box, including
the lanes sub-card (549 × 224 at 100 %), stays inside the 1920 × 720 canvas with 16 px margins and
must not intersect the OEM foreground no-draw zones (READY 238,315 104×60; speed-limit sign
225,475 90×90; ESP 330,445 100×100; see `cluster-widgets/dev/fixed-cluster-foreground.js`). An
overlapping custom position is pushed to the nearest free side. The preview draws those zones.
Presets: Topo = the theme's `x`/`y` (960, 80 when not given), Centro = 284, Base = 420, the last two
centred on x = 960. Only ApexGT asks for another Topo: y = 130, below its taller header.

## 6. Glass styles and performance

### Proxy measurement (`cluster-widgets/dev/bench-tbt-glass.mjs`)

Headless Chrome 157, software compositing (`--disable-gpu`), 1920×720 page with a needle, a clock
and a block repainting every frame, plus the real `tbtCard.css` card. Median of 3 × 6 s runs. The
figure is GPU-process (compositor) CPU in ms per second:

| Card surface | Damage beside the card | Damage under the card |
|---|---|---|
| no card | 113 | 63 |
| tint + `blur(18px)` (ApexGT today) | **431** | **424** |
| solid (Minimalist today) | 84 | 67 |
| cheap glass (tint + gradient + border + inset highlight) | 91 | 67 |
| tint + `blur(8px)` | **419** | **444** |

Frame pacing stayed at 60 fps in every run: the desktop is too fast to drop frames, so only the cost
column says something. The blur is about **4–6×** the compositing cost, whatever its radius, and
wherever the damage is (the WebView redraws the whole frame). The cheap glass look costs the same
as a solid card. This is a desktop proxy, not the car. On the head unit the same work runs as GPU
passes plus intermediate textures, and GPU memory allocation goes through the hypervisor (the known
1.6–38 s freezes). That makes the blur the riskiest choice there.

### Styles

| Style | Surface | Blur |
|---|---|---|
| `glass` (default, every theme) | Dark `rgba(8,12,20, opacity)` (70 % default since 11-27; 62 % = Default's own tint) + static frost grain (§6.1) + faint top gradient + 1 px `rgba(255,255,255,.14)` border + inset top highlight + today's shadow | none |
| `solid` | Opaque `#080c14` (Minimalist's look today) | none |
| `theme` | No host surface rules: whatever the theme's CSS draws (Default tint, Minimalist opaque, ApexGT tint + its 18 px blur) | as the theme |
| `glass_blur` (experimental) | `glass` + a light real `backdrop-filter: blur(6px)` (written unprefixed, so it survives) | Theme DOM only. Over the map and wallpaper it looks the same as `glass`. Labelled as costly in Telas. |

### 6.1 Frost grain (2026-11-27)

The owner asked for "a slight frost glass blur" and a slightly darker card. Default opacity is now
70 % (was 62 %). `glass` (and `glass_blur` underneath its blur) gains a **static frost**: a 96×96
SVG `feTurbulence` noise tile at 7 % white alpha plus a slightly stronger top sheen. The SVG is an
image, rasterized once and then sampled as a plain texture, so it is not a per-frame filter and
costs what the cheap glass costs; `backdrop-filter` stays `none` for `glass`. A real blur remains the
opt-in `glass_blur` (Telas: "Vidro com desfoque (experimental)"). It only reaches theme graphics,
never the native map or wallpaper, and costs 4–6× (table above). Visual check: headless Edge render
of the host card over a theme-like background, before/after (not yet measured on the car).

### Native blur behind the card (experiment only, not part of this change)

The only way to frost the **map** is outside CSS. Read back the Android Auto map's `TextureView`
(`AaClusterVideoHost`) at ~2 fps into a reused small bitmap (`getBitmap(bitmap)`, card rect at 1/8
scale), blur it on a worker (stack blur or RenderScript, which is deprecated but still on API 28),
and show it in a native `ImageView` placed between the map and the WebView, under a `glass` card.
Limits: Android Auto only (the CarPlay map is not a view we can read back), extra GPU→CPU readback
and allocations on a unit where GPU allocation can stall the whole app, and ~0.5 s lag behind a
moving map. Worth a separate, flagged experiment only after `glass` is measured on the car.

### Car protocol (for the session that owns the car)

Debug build; route active, or the Telas "Mostrar no cluster" sample. For each style
(`glass`, `solid`, `theme`, `glass_blur`), 3 minutes on card 1 with the speedometer moving:

1. `cluster_tbt_host_card` (`action=configure`) marks the style change in cluster-diagnostics.
2. ClusterPerf `webview_heartbeat` (every 60 s): `cpuProcPct` and `cpuSystemPct`.
3. `dumpsys gfxinfo br.com.redesurftank.havalshisuku framestats`, before and after each window.
4. Freeze check: `cluster_input_key` vs `cluster_input_key_projector` lag (normal 6–10 ms).

`glass_blur` stays experimental unless it shows no cost above `glass` there.

## 7. Validation

- JVM: `TbtHostCardPolicyTest` (manifest parsing incl. missing/unknown owner, legacy Sport,
  presets, theme size, 70–130 % limits, canvas clamping, a sweep proving the card never covers the
  OEM zones, nearest-side push-out, config JSON, bridge answer, parser source and the bundled
  Default manifest). `CompatTranslationLayerTest` accepts 1.0.3.
- JS: `cluster-widgets/dev/check-host-tbt-card.mjs` (in `npm run check`): stale-asset parity,
  blur only in the experimental style, and a fake-DOM run of the injected script (install once,
  CSS order, configure, guidance, text-only rule, radar, sample, re-append, theme guard). ApexGT
  `check-tbt.mjs` covers its guard.
- `./gradlew :app:testDebugUnitTest` (Windows: 11 known env-only failures), ApexGT `npm run check`,
  `npm run check` in `cluster-widgets`, and builds of Default, Minimalist and ApexGT.
- Not claimed without the car: look over the map, stacking against theme overlays, the cost table above.

## 8. Risks

- **Stacking.** Owner, 2026-11-25: "Always on top". The host card sits above every theme layer
  (`z-index:2147483000`), so a card the driver moves onto theme graphics stays readable; Chrome
  confirmed it over Default's right-hand menu. It can therefore cover a theme's own popups while
  guidance shows. The OEM READY/sign/ESP stay above it (native, over the whole WebView), and the
  placement policy keeps it off them.
- **CSS collisions.** Theme rules on the shared class names now reach the host card. That is wanted
  for restyling, but an accidental global rule would leak in too. The style classes are scoped
  under `#impulse-tbt-host`.
- **Lifecycle.** Re-inject on every `onPageFinished` (watchdog reloads, theme swaps). A theme that
  wipes `<body>` loses the card until the next update re-appends it.
- **Bridge.** Two additive methods (1.0.3); update `THEME_GUIDE.md` and `themes-contract-v1.md`.
- **OTA.** Minimalist and ApexGT need publishing; until then the car keeps their own cards (fine,
  §4.4).

## 9. Owner decisions (2026-11-24)

- **Q1. Approach (b), host-injected shared card.** Agreed.
- **Q2. Missing `<TurnByTurn>` = the theme draws its own.** Required for 100% compatibility; the
  host card shows only on themes that opt in (the three updated ones).
- **Q3. Blur.** Owner: "its blur is too strong.. we need some transparency but still keeping dark
  background. on all themes". The default style is the dark translucent `glass` on every theme,
  Minimalist included (a requested visual change), with an opacity slider. Real blur survives only
  as the experimental, lighter `glass_blur`.
- **Q4. The themes' "Exibir Card de Navegação".** Owner: "we can retire it, idea is to place only
  for overriding configs. but this one can stay global for existing themes for now". It is removed
  from the updated Default and Minimalist. The global Telas switch (`CLUSTER_SHOW_NAVIGATION`)
  covers both the host card and the themes that still draw their own. No `setTurnByTurnHidden`
  method.
- **Q5. Legacy Sport themes.** Left out for now.
- **Q6. Native blurred backdrop over the Android Auto map.** Documented only (§6), not built.
- **Q7. Stacking (2026-11-25).** Owner: "Always on top". The host card draws above all theme
  content, not at the theme card's old layer (`z-index:40`).

## 10. Native frost over the projection maps (2026-12-02)

Owner: the card was supposed to be soft frosted glass. Over the Android Auto and CarPlay maps CSS can't blur
(§1), so `projectors/ClusterCardFrost` draws it natively, between the map and the WebView, exactly under the
card: every 200 ms the live map view is scaled by the GPU into a 240x90 bitmap, the card's area is cropped
(through the view's transform, for Android Auto's crop and shift) and box-blurred, and shown stretched with
the card's corner radius. The card's tint stays on top. The card rectangle is read from the page twice a
second with a read-only query: the first visible `.dashboard-tbt-strip` with a translucent surface (host glass
styles, Default's own card; Minimalist's opaque card and the solid style get nothing). No bridge change. Not
yet measured on the car.

## 11. Card set apart from the theme, theme override optional (2026-12-04)

Owner: remove "Padrão do tema", configure the default card apart from the theme, and add "allow
theme to override the card with their own (default true)".

- `TbtHostCardPolicy.Position.THEME` is gone. `parse` maps `theme` and unknown tokens to `TOP`;
  `requestedPlacement`/`placement`/`configJson` no longer take the theme. The manifest's
  `x`/`y`/`scale` are still parsed and ignored.
  **Changed 2026-12-18 (owner):** at 80 the card covered ApexGT's drive mode, so Topo uses the
  theme's `x`/`y` again. `scale` stays ignored.
- New pref `CLUSTER_TBT_HOST_REPLACES_THEME_CARD`, stored inverted so the default (and stealth
  mode, which writes `false`) keeps today's behaviour. The popup shows it as "Permitir que o tema
  use o próprio card", on by default.
- With it off, `resolveOwner` turns a declared or implied `theme` owner into `host`: the card is
  injected and `getTurnByTurnHost()` answers `host`. `none` and the legacy Sport packages are
  unchanged.
- An older theme never asks the host, so its own card is hidden through the existing `forTheme`
  gate: `IBridgeContext.themeTurnByTurnReplaced()` (true only when the theme draws its own card and
  the host replaces it) makes `app.navigation.directions` read as inactive for the theme, exactly
  as with the navigation switch off. Anything else a theme does with the directions goes quiet too.
  The host card, HUD and radar keep the real value.
- The owner is decided when the page loads, so the new key is in the projector's theme-reload
  list.
- No new bridge method, telemetry key or manifest attribute: contract v1.0 and bridge 1.0.3 are
  unchanged.

## 12. Customization parked — TODO (2026-12-04)

Owner, after trying it on the car: "this config is not working.. I change the values and it doesnt
change much on the car (neither size, color etc)". The Personalizar button is removed from Telas.
The card always uses the defaults: Topo (960, 80; ApexGT 960, 130), 100 %, `glass` at 70 % with the frost grain
(§6.1) and the native frost over the projection maps (§10). Themes keep their own card
(`hostReplacesThemeCard = false`).

- `TbtHostCardSettings.read` returns those defaults (only the navigation switch is read). Values
  stored while the popup existed are ignored, not deleted. `readCustomized` keeps the old reader.
- `TbtCardCustomizeDialog`, the `CLUSTER_TBT_*` keys and §11's owner logic stay in the code for
  the rework.
- TODO: find out why the choices didn't show on the car (configure() not reaching the cluster
  page, the frost/theme CSS overriding the host styles, or the card being redrawn by a theme), then
  bring back the button (return `readCustomized` from `read`).

## 13. The phone's own card, for apps without guidance data (2026-12-14)

Waze on CarPlay sends no directions, but the iPhone draws its turn card as a small picture stream
(carplay-early-mount-cluster.md, "Map and turn card together"). `window.__impulseTbt.setPicture({src, w, h} | null)`
shows that picture (inline PNG only, gaps already closed up by the app) in the same glass card, at 1.5x and at most 640x150 (the height sets the size; a long street name widens the card, 485 before 12-18), with the other columns hidden
(`.is-picture`). Order: sample, radar, guidance data, picture. It follows the navigation switch in Telas. Host card
only: a theme that draws its own card does not get it. No bridge method, key or manifest change.
