# Themes Architecture (Contract v1.0)

Updated: 2026-09-19

## Ownership

| Concern | Canonical doc | Update when… |
|---|---|---|
| Theme **authoring** (bridge API table, `theme.xml` fields, HTML/JS patterns) | [`cluster-widgets/Themes/THEME_GUIDE.md`](../../cluster-widgets/Themes/THEME_GUIDE.md) | New/changed bridge methods, telemetry keys, manifest fields, or authoring workflow |
| Theme **system** (layout on disk, APK vs OTA, compatibility policy) | **This file** | Deploy path, catalog branch, contract/bridge versioning rules, or host-side theme loading changes |
| Agent guardrails (do not break `v1.0`) | `AGENTS.md` (repo root; may be local-only) | Policy changes only — keep thin; link here / THEME_GUIDE |

Do **not** duplicate the full bridge reference into `docs/`. Link to `THEME_GUIDE.md`.

## Model

Cluster UI is **theme-owned**. The Android host loads a self-contained `app.html` in a WebView (`InstrumentProjector2`), exposes `window.Android`, and streams telemetry the theme subscribed to. Screens, menus, and navigation live in the theme — not in hardcoded Java screen classes.

### Bridge version vs contract version

1. **Bridge** (`minBridgeVersion` / host `CURRENT_BRIDGE_VERSION = "1.0.5"`)
   - Native `@JavascriptInterface` surface on `window.Android` (`subscribe`, `setClusterBackground`, …).
   - Back-compat polyfills: `CompatTranslationLayer.kt`.

2. **Contract** (`contractVersion = "v1.0"`)
   - Telemetry key dictionary, steering key-event protocol, `theme.xml` shape, layout boundaries.
   - Filtered by `ThemeManager.kt` / `TelasScreen.kt` — incompatible themes are hidden from the catalog.

**Breaking change rule:** if existing `v1.0` themes would miss data or break, stop and create a new contract version (e.g. `v2.0`) instead of silently changing `v1.0`.

### Speed shown by the themes

`VehicleSpeed` is the only speed the app shows: the car's own gauge speed, read over FDBus, with an
old 1.07 formula on the SDK speed while that signal is missing or late. "Ajuste de velocidade" was removed.
The SDK speed also cross-checks the gauge, but only while it is alive: once it has been silent for 2 s and the
gauge moved after its last value, the gauge wins (`SpeedSelection`, 2026-12-19).

`v1.0` themes multiply `car.basic.vehicle_speed` by about 1.07 (`getAdjustedSpeed`). The bridge
therefore sends the value for which that formula ends on the gauge speed
(`ClusterSpeedPolicy.themeInput`), so installed themes need no update. Do not remove the formula from
a `v1.0` theme. `enableSpeedAdjustment` and `speedAdjustmentOffset` always read as their defaults.
The legacy `control('carSpeed', …)` channel carries the gauge speed itself.

### Bridge 1.0.1: trip telemetry, tire pressure and accumulated-trip reset

The existing `v1.0` contract gains two additive read-only trip groups through `getAvailableKeys()`
and `subscribe()`: current-journey Trip A (`cur_journey_*` plus
`avg_vehicle_speed_since_startup`) and accumulated Trip B (`accumulated_*`,
`avg_fuel_consumption` and `vehicle_speed_since_reset`). The host starts monitoring these vehicle
keys when subscribed and immediately publishes the value fetched during registration.

Bridge `1.0.1` also adds four optional per-wheel pressure keys:

| Wheel | Key |
|---|---|
| Front left | `car.basic.tire_pressure_front_left` |
| Front right | `car.basic.tire_pressure_front_right` |
| Rear left | `car.basic.tire_pressure_rear_left` |
| Rear right | `car.basic.tire_pressure_rear_right` |

Pressure uses the established vehicle payload order `FL, FR, RL, RR`, is published in raw `kPa`,
and is polled only while a contract theme subscribes or the supported legacy Sport view needs TPMS.
Physical wheel order and values remain **A confirmar na central real**.

The existing `triggerSystemAction()` allowlist now accepts `RESET_DRIVE_INFO`, which requests reset
of the accumulated Trip B dataset. It does not reset Trip A and has no native acknowledgement; a
theme must require an explicit interaction and wait for telemetry to confirm the resulting state.

These additions are backward compatible. They do not rename existing keys, change existing
payloads or method signatures, expand generic vehicle writes, or alter layout and steering
contracts. Default, Minimalist and legacy Sport keep their prior behavior because they do not
subscribe to the new keys. Themes using pressure telemetry or reset must declare
`<minBridgeVersion>1.0.1</minBridgeVersion>`.

### Bridge 1.0.2: global AC focus

Adds optional global focus read/save methods; see the canonical
[API reference](../../cluster-widgets/Themes/THEME_GUIDE.md#global-ac-focus-102).
No prior method, telemetry key, scoped preference, layout or v1.0 event contract changes.
Older themes remain supported; no compatibility polyfill pretends to persist a global
selection on hosts that lack the API.

Updated packages are Default1.4.44, Minimalist1.0.4 and ApexGT1.0.16, each requiring
bridge1.0.2. Default's regenerated HTML/manifest are bundled in the APK. Minimalist and
ApexGT remain separate OTA packages under `Themes/v1.0/`; updating the APK alone does
not update their installed theme files. No ThemeManager/download/install mechanism is
changed by this feature.

### Bridge 1.0.3: turn-by-turn card drawn by the host

Adds the optional `<TurnByTurn owner="host|theme|none" x y scale/>` manifest element and one
optional method, `getTurnByTurnHost()`. A theme that declares `owner="host"` lets Impulse inject
the shared turn-by-turn card into its page, placed and styled from Telas. It mounts its own card
only when the method is missing (older host). Without the element a theme keeps drawing its own
card, so every existing theme is unchanged. Design, owner decisions and measurements:
[`tbt-host-card.md`](tbt-host-card.md); authoring:
[`THEME_GUIDE.md`](../../cluster-widgets/Themes/THEME_GUIDE.md#turn-by-turn-card-drawn-by-the-host-103).

Updated packages are Default 1.4.52, Minimalist 1.0.12 and ApexGT 1.0.21. They still declare
`minBridgeVersion 1.0.2` and feature-detect the method. Default and Minimalist drop their
"Exibir Card de Navegação" setting; the Telas switch (`CLUSTER_SHOW_NAVIGATION`) covers every theme.

### Bridge 1.0.4: car camera on the cluster

Adds one optional method, `setClusterCamera(visible, view, x, y, width, height)`, and one
host → theme `control('clusterCameraState', …)` value. The host draws the camera on a native
Surface **under** the theme WebView and above the AA/CarPlay map surfaces; the theme leaves
that rectangle transparent. A full-screen picture (a centred rectangle) is faded out beside the car's
card or a warning like the map; other pictures get soft left, top and bottom edges from the host and
are hidden during warnings. Authoring:
[`THEME_GUIDE.md`](../../cluster-widgets/Themes/THEME_GUIDE.md#car-camera-on-the-cluster-104).

Backward compatible: nothing is renamed or removed, existing themes never call the method and
keep their behavior. Minimalist 1.0.10 uses it for its "Câmera" menu, still declares
`minBridgeVersion 1.0.2` and hides the menu when the method is missing. On-car behavior is
**A confirmar na central real**.

### Bridge 1.0.5: camera image options

Adds one optional method, `setClusterCameraVision(enhance, detect)`: night enhancement and the rear
camera's people/animal/vehicle highlight, saved by the host and applied to every camera picture it draws.
The two switches it replaces leave the app's Configurações screen. Authoring:
[`THEME_GUIDE.md`](../../cluster-widgets/Themes/THEME_GUIDE.md#camera-image-options-105).

Backward compatible: nothing is renamed or removed. A theme that never calls it leaves both options off,
as they were by default. Minimalist 1.0.11 uses it (Câmera > Avançado), still declares
`minBridgeVersion 1.0.2` and greys the options out when the method is missing.

### Additive read keys: turn lights and steering wheel (v1.0)

Themes may now read and subscribe to `car.basic.left_turn_light_status`,
`car.basic.right_turn_light_status`, `car.basic.hazard_light_status` (`"1"` = lamp lit, so a turn
signal alternates while blinking) and `car.basic.steering_wheel_angle` (signed degrees, about 0 going
straight; the host rounds to whole degrees). Read-only: none is writable by a theme.

Backward compatible: only additions, no method or bridge version change. On an older host the
subscription is refused (`hasKey` is false), so a theme simply gets no values. Minimalist used them
for its camera's "Mostrar > Em curvas" until 1.0.16 removed that option; the keys stay available.

### Additive trip energy keys and `OPEN_PROJECTION` (v1.0)

- `car.ev_info.avg_energy_consume_info_since_startup` (Trip A) and `car.ev_info.avg_energy_consume_info_since_reset`
  (Trip B): average electric consumption, read only, taken as kWh/100 km. Negative means no reading. Unit, and the
  Trip B value itself: **A confirmar na central real**.
- `triggerSystemAction("OPEN_PROJECTION")` opens on the main screen what the bottom bar's phone tile would: CarPlay or
  Android Auto when linked, otherwise the phone connection screen. Ignored while the car shows a warning. Older hosts
  ignore the action and do not list the keys, so a theme must work without them.

### VectorGT media and route summary

VectorGT 1.0.41 reads the existing app.navigation.directions payload even when
the host owns TBT. Its summary does not take over the map or change routing.
The projector publishes changed values for the existing app.media.title,
app.media.artist, app.media.album, app.media.state (playing or paused),
app.media.duration and app.media.position (milliseconds) from BottomBarState.
For Android Auto they come from its link callback, and the app.phone keys come from the
car's hands-free service with call notifications as fallback; keys and values are unchanged.
See car-phone-calls.md.
This path requires VectorGT and a title subscription. It reuses the projector
media callback at 1 Hz, resyncs on page load and stops on unsubscribe or teardown.
No artwork or playback commands are required. Older APKs can show an empty
media page. Other themes retain their existing delivery paths.

### Additive `<thumbnails>` (v1.0)

Optional comma-separated picture names in the package folder (up to 5). The theme's card in Telas cycles
through them instead of the single `<thumbnail>`; hosts that do not know the tag ignore it, so keep both.
The catalog uses only names present in the published folder; an installed theme, only files on disk.

### Additive `<mapSides>` (v1.0)

Optional. `<mapSides>soft</mapSides>` asks the host not to fade Android Auto's cluster map to black at the
sides. The map then goes on, blurred, to both edges under a light shade (30 % at the edge, none from 420 px
in). Missing or any other value: the black sides, as before. Hosts that do not know the tag ignore it, so a
theme must stay legible with both. CarPlay's map and the TextureView fallback always keep the black sides.

The ends are not real map: the stream starts at x 175 and Google's own turn card at about x 1745, so
`ClusterMapRenderer.setSoftSides` shows the map beside them mirrored and blurred, and also covers Google's
logo at the bottom left.

## On-disk layout

```text
cluster-widgets/
├── source/
│   ├── noncontract/          # Legacy themes (not contract-compatible)
│   └── v1.0/                 # Active contract sources (default, minimalist, …)
│       └── shared/           # Shared bridge/adapters used by v1.0 themes
├── Themes/
│   ├── THEME_GUIDE.md        # Author guide (API + build)
│   └── v1.0/<theme>/         # Packaged OTA artifacts (app.html + theme.xml + assets)
└── …
```

Unless the user asks otherwise, edit **`source/v1.0/`**, not `noncontract/`.

## Default (APK) vs dynamic (OTA)

| Kind | Source | Build output | How the car gets it |
|---|---|---|---|
| **Default** | `source/v1.0/default/` | `app/src/main/res/raw/app.html` + `app/src/main/assets/Default/theme.xml` | Bundled in the APK |
| **OTA** (e.g. Minimalist) | `source/v1.0/<theme>/` | `Themes/v1.0/<theme>/app.html` + `theme.xml` | In-app catalog downloads from GitHub (`ThemeManager`) |

OTA publish checklist:

1. Bump `<version>` in the theme’s `theme.xml`.
2. `npm run build` in the theme source (Parcel + `inline.js`).
3. Commit **source and** `Themes/v1.0/<theme>/` artifacts.
4. Push to the branch `ThemeManager` crawls (currently `preview` in `bobaoapae/haval-app-tool-multimidia` — see `ThemeManager.THEME_REPO_URL`).

`theme.xml` must ship with `app.html`; the updater compares `<version>` there.

## Published catalogue sources

The production picker aggregates two deliberately separate paths on the same `preview` branch:

- `Themes/v1.0` for contract-compatible themes such as Minimalist;
- `Themes` only for the explicitly allowlisted legacy packages `SportRed` and `SportRedLite`.

The legacy root is not a second contract catalogue. `ThemeManager` skips every other folder there,
requires the exact expected folder/name/version/main-file metadata, downloads Sport from that root,
and activates it only when the complete three-file package matches the host-pinned SHA-256 allowlist.
A renamed, repackaged, extra-file or hash-mismatched package fails closed. Sport therefore remains a
temporary legacy compatibility path and must not be moved into `v1.0` without a real contract port.

`fetchPublishedThemes()` tolerates one catalogue source being temporarily unavailable so a Sport
failure does not hide Minimalist and a v1.0 failure does not hide an otherwise valid pinned Sport
package. If both sources fail, the picker reports the catalogue error as before.

## User-owned display mode

The active cluster display mode is always the persisted `display` selected by the driver.
Starting CarPlay, Android Auto, navigation or another projected app must not rewrite it.
In particular, `Mapa` is an explicit option in the theme's display picker; it is never an
automatic side effect of projection.

`navigation_display_mode` and `app_display_mode`, when a theme declares them, may tune
projection viewport/mask geometry only. They must not replace `display` or change the
theme's visual mode. The host also applies `ProjectionDisplayHtmlPolicy` to trusted legacy
Sport packages so they obey the same invariant.

## Compatibility and package trust

The host loads only packages whose `contractVersion` is `v1.0` and whose
`minBridgeVersion` is supported. The two installed legacy Sport packages remain available
through a temporary compatibility adapter only when all packaged files match the
host-pinned SHA-256 allowlist; they are not presented as contract-v1 themes. A changed or
unrecognized legacy package is rejected rather than receiving the native bridge.

That temporary adapter also translates the host's canonical one-way
`window.onCardChanged(cardId)` notification to the legacy
`window.control('cardId', cardId)` state update when, and only when, the trusted Sport
bundle has no `onCardChanged` handler. New `v1.0` themes do not receive this fallback and
must implement the canonical handler.

The same trusted legacy boundary covers wheel navigation for those two immutable packages. Since
they do not implement `window.onKeyEvent`, the host may translate the result of its pre-existing
Sport menu state machine to `focus`, `showScreen` and `control`. This is a private compatibility
adapter, not a contract method: v1.0 themes continue to own all internal navigation through
`onKeyEvent` and must not depend on host-driven focus or screen changes.

## Fixed OEM foreground and reserved zones

`READY`, the detected speed-limit sign and the ESP indicator are owned by the OEM compositor and
remain above the theme WebView on Display 3. Themes cannot hide or reposition them. Consequently,
every theme must treat their 1920×720 coordinates as no-draw zones for gauge marks, decorative
lines and important information.

The Theme Lab injects one simulator-only foreground layer into every source, OTA and legacy theme
in its catalog. This keeps all previews on the same physical coordinates, uses the maximum CSS
stacking level, and replaces any duplicate theme-owned mock. Nothing from that development layer
is copied into the APK or an OTA package; the real vehicle supplies the OEM layer.

This rule documents an existing physical boundary and is therefore an additive `v1.0`
clarification: no bridge API, telemetry dictionary, manifest schema or compatibility filter changes.
Exact coordinates and authoring guidance are canonical in
[`THEME_GUIDE.md` — Fixed native foreground](../../cluster-widgets/Themes/THEME_GUIDE.md#fixed-native-foreground-mandatory-exclusion-zones).
Other fixed indicators remain **A confirmar** until their vehicle positions are mapped.

## Native masks (OEM chrome cover)

The cluster still shows **OEM** gauges/strips outside what a WebView alone can paint. Themes
declare `<nativeMasks>` in `theme.xml`; `InstrumentProjector2` draws those regions natively on
Display 3 (wallpaper × optional `d3_mask.png`) so stock chrome can be hidden and the theme
owns the look.

When AA/CarPlay/an app is on D3, the host punches a **hole** in the mask layer for that app
rect so projection is not buried under the masks.

Author details (XML schema, named children, JS APIs): [`THEME_GUIDE.md` — Native masks](../../cluster-widgets/Themes/THEME_GUIDE.md#native-masks-covering-oem-chrome).

Host touchpoints: `ThemeManager` (parse), `InstrumentProjector2` (`updateNativeMaskViews`, punch), `ThemeBridgeImpl.setNativeMaskState` / `setNativeMasksConfig`.

## Additive Android Auto CLUSTER keys (v1.0)

These are additive. Existing themes that never subscribe or call the new method keep working. No contract `v2.0`.

| Key / method | Values | Notes |
|---|---|---|
| `app.androidauto.session` | `stopped` \| `active` | From Autolink GET_LINK_STATUS 3/7/8. Also on `EVENT_CHANGED` / snapshot. |
| `app.navigation.directions` | JSON (`v`, `active`, `street`, `distance`, `turn`, `remaining_s`, `remaining_m`, `eta`, …) | Host-normalized guidance. Inactive = `{"v":1,"active":false}`. **Theme contract:** `remaining_s` = seconds left (usable number or null — never rely on raw AA/Waze quirks); `remaining_m` = metres left; `eta` = arrival clock `"HH:mm"` when known. Themes only format these fields; AA/Waze quirks (e.g. Waze `seconds=0` with a real clock) are fixed in Impulse before publish. `lanes` (additive, 2026-10-13) = lane guidance for the next manoeuvre, left to right: an array per lane of `{"s":shape,"h":bool}` arrows, where `s` is Google's `LaneDirection.Shape` (0 UNKNOWN, 1 STRAIGHT, 2/3 SLIGHT_L/R, 4/5 NORMAL_L/R, 6/7 SHARP_L/R, 8/9 U_TURN_L/R) and `h` marks the arrows the route uses. `[]` when the junction has none (Google sends lanes only where its map has them); absent from older hosts, so treat a missing field as `[]`. `exit_number` / `turn_angle` / `roundabout_cw` (additive, 2026-10-17) = roundabout exit to take (integer 1–20, 1 = first exit), that exit's angle in degrees (degrees travelled around the ring from the entry, 1–360 in the direction of travel, 180 = straight across, as Android for Cars defines it) and the travel direction (`true` clockwise = left-hand traffic, `false` counter-clockwise = right-hand traffic, as in Brazil), from AA's `turn_number` / `turn_angle` on step 0 (code 10) or code 8 and the vendor maneuver; all `null` unless `turn` is a `ROUNDABOUT*` token, and the first two `null` when AA sends 0. Meaning per Google's AA protocol; **a confirmar no carro** (never measured through a roundabout; trace `aa_nav_roundabout` in cluster-diagnostics). Absent from older hosts, so treat a missing field as `null`. The shared card draws the roundabout with its real exit (ring, entry at the bottom, travelled arc, arrow at `turn_angle`, short dim stubs for the `exit_number - 1` exits passed first, spaced evenly because AA sends only the chosen exit) and `exit_number` in the ring's centre; without `turn_angle` it keeps the static icon with the number in its ring. Android Auto only. |
| `app.navigation.radar` | JSON (`v`, `active`, `distance_m`, `limit_kmh`, `over`, `phase`) | Speed camera ahead (additive, 2026-10-17; see `docs/architecture/radar-alerts.md`). Inactive = `{"v":1,"active":false}` (also while the owner hides the alert from the theme). `distance_m` = metres to the camera in 10 m steps; `limit_kmh` = the camera's limit (integer, or `null` when the data has none); `over` = the car's own speed is above it; `phase` = `"approach"` or `"near"` (owner's two alert distances). Independent of `app.navigation.directions`: it shows with or without a route. The shared card (`tbtCard.setRadar`) shows a speed-limit sign with the distance in place of the maneuver while active and returns to the guidance after. Absent from older hosts (treat as inactive). |
| `app.weather.current` | `clear` \| `clear_night` \| `cloud` \| `fog` \| `rain` \| `storm` \| empty | Current sky near the car (additive, 2026-12-22). Empty = unknown: no position or internet, snow, or data older than 2 h; the theme then shows whatever it shows today. Treat any other word, or a missing key on older hosts, as empty. The host (`WeatherFeed.kt`) asks Open-Meteo every 30 min, only while the active theme subscribes (there is no switch: owner, 2026-12-22), and sends the position rounded to 0.1° (about 11 km). Each theme draws its own icons; the temperature stays the car's `car.basic.outside_temp`. The free Open-Meteo API is for non-commercial use, under 10,000 calls a day. |
| `app.impulse.api_version` | `"1"` | Version of the external API. Sent on every snapshot (`REQUEST_SNAPSHOT` / `ACTION_DISPATCH_ALL_DATAS`). |
| `app.impulse.max_ac_active` | `"0"` / `"1"` | Whether the automatic Max A/C is running. Read-only. Sent when it starts or ends and on every snapshot. |
| `aaClusterInDash` | boolean via `control()` | CLUSTER Surface under the theme WebView. Treat like `projectionMirrorInDash` for masks. Do **not** rewrite persisted `display`. |
| `setAaClusterMapEnabled(boolean)` | — | Theme request to attach/tear down D3 CLUSTER Surface. MAIN stays on D0. |

## Additive warning label kind (v1.0)

| Key | Type | Meaning |
|---|---|---|
| `warningKind` | `"warn"` \| `"info"` (via `control()`) | What the warning label should say while `warningActive` is true (added 2026-12-04). `"info"` = a notice the host raised through the warning mechanism, today only the fuel door being ready (`docs/architecture/refuel-ready-alert.md`); the car's popup shows through exactly as for a warning. Pushed just before `warningActive` and in the page-load snapshot. Default 1.4.54 and Minimalist 1.0.16 render a white `INFO` / `PRESS` label for it. Absent from older hosts and ignored by older themes, which keep the red `WARN`: additive, no contract version change. |

## Additive CarPlay CLUSTER keys (v1.0)

The CarPlay twins of the Android Auto keys above (added 2026-11-22). They are additive: themes that never subscribe or call the method keep working, so no contract `v2.0`. Same request flow as Android Auto: ask on `session=active`, the host answers with the `InDash` flag once the map draws.

| Key / method | Values | Notes |
|---|---|---|
| `app.carplay.session` | `stopped` \| `active` | CarPlay link, from the OEM CarPlay service's GET_LINK_STATUS (the read the dock uses). Debounced 5 s on drops. Also on `EVENT_CHANGED` / snapshot. |
| `fuelTankLiters` | number via `control()` | Tank size in litres, from the car's model or the owner's manual value (added 2026-12-18). The theme shows `fuelPercent` × this, the same sum as the dashboard card. Sent in the page-load snapshot and on a change. Default 60 when absent. Additive: older themes ignore it and keep their fixed 55 L. |
| `carPlayClusterInDash` | boolean via `control()` | The CarPlay map draws on D3 under the theme WebView. Treat exactly like `aaClusterInDash`. Do **not** rewrite persisted `display`. Different from `carPlayInDash`, which means the whole CarPlay activity moved to D3. |
| `setCarPlayClusterMapEnabled(boolean)` | — | Theme request for the CarPlay map on D3. CarPlay's main screen stays on D0. Check `typeof window.Android.setCarPlayClusterMapEnabled === 'function'`: older hosts lack it. |

Shared rules for both projections:

- **One owner.** The first source to share navigation owns every navigation output: the HUD, `app.navigation.directions` and the D3 map (`NavigationOwnership`, see `docs/architecture/hud-guidance-arbitration.md`). While Android Auto guides, CarPlay's map and guidance wait, and vice versa.
- **CarPlay guidance in `app.navigation.directions`.** CarPlay publishes the same v1 payload with `street` and `distance` only. `turn` is `""`, `turn_id`, `distance_m`, `remaining_*`, `eta` and `lanes` are absent or empty, because the maneuver codes are not confirmed yet. A theme must not draw an arrow for that text-only shape (no `turn`, no `turn_id`, no numeric `distance_m`). The shared `tbtCard` hides its maneuver glyph for it, like the HUD's text style.
- **Map conditions on the host.** The map shows only while "Mapa no cluster" is on in the CarPlay card (default on; it also arms the CarPlay bridge at boot), the theme asked, CarPlay is linked and guiding, it owns navigation, CarPlay's main screen is on D0, and no app or safety UI holds D3.

### Versioning the external API

Applies to what other apps consume: `EVENT_CHANGED` keys, the `ACTION_*` command broadcasts and their extras, and structured values (`haval.power.flow` is `v1|…`, `app.navigation.directions` carries `v`).

- **Same version:** new keys, new actions, new optional extras, new JSON fields, new enum values a client can ignore. Clients must ignore what they do not know.
- **New version:** renaming or removing a key, action or extra; changing a value's type, unit or meaning; making an extra required. Bump `app.impulse.api_version`, and the payload's own `v` when the change is inside it.

Handshake constraint: CLUSTER must be advertised before the AAP session starts. Theme enable after `session=active` only attaches the Surface; the Service patch advertises CLUSTER when mounted.

## Host-side touchpoints

- `ThemeManager.kt` — catalog crawl, download, contract filter, metadata parse (incl. `nativeMasks`)
- `ThemeBridgeImpl.kt` / bridge translators — `window.Android` implementation
- `InstrumentProjector2.kt` — WebView load, theme swap, native masks, JS readiness / heartbeat
- `TelasScreen.kt` — UI listing of compatible themes; `ui/components/TbtCardSection.kt` — the turn-by-turn card section
- `projectors/TbtHostCard.kt` / `TbtHostCardPolicy.kt` — host turn-by-turn card injection and placement (`assets/tbt/hostTbtCard.js`, generated from `shared/tbt`)
- `DisplayAppLauncher.kt` — D3 projection prep / mask punch coordination

## Related architecture notes

- Bridge runtime details (including legacy `control()` path): [`kotlin-js-bridge.md`](kotlin-js-bridge.md)
- WebView load / reload: [`webview-flow.md`](webview-flow.md)
- Frontend package shape: [`frontend-flow.md`](frontend-flow.md)
- Module-abort failure mode (orphan top-level call freezes theme): `.cursor/memory/project_theme_module_abort_failure_mode.md` (agent memory)

## Risks

- Editing bridge/contract without a compatibility check breaks installed OTA themes.
- Building Default but forgetting APK raw/assets paths leaves the car on stale HTML.
- Building an OTA theme but not pushing `Themes/v1.0/` means the catalog never sees the update.
- On case-insensitive disks, never introduce a parallel `DOCS/` folder beside `docs/`.

## Optional caller image (v1.0)

Hosts may advertise `app.phone.caller_photo` through getAvailableKeys. Subscribe
only when listed. The value is a base64 JPEG (no URI prefix, maximum 16 KiB
decoded) or an empty string to clear it. VectorGT displays it only during an
active or ringing call. Treat absent or invalid data as a placeholder. Clear
on hangup and cleanup. Do not log, persist or fetch remote contact images.
All existing phone fields and older themes are unchanged.

Optional `app.phone.can_hangup` is a read-only boolean string. Missing means
unavailable. VectorGT 1.0.103 uses a long Back press for an active call with an
explicit end-call action. The projector checks the key declared by the theme,
then calls VectorServices.canHangUp(key) and rechecks the call and visible card
before dispatch. Older VectorGT versions continue to use a long OK press.
No JS call action or new permission.

VectorGT 1.0.103 displays media information and leaves playback to the dedicated steering-wheel buttons. The host still accepts the existing MEDIA_CONTROL payloads from older VectorGT packages.

Optional app.media.artwork carries an embedded 96×96 JPEG in Base64, up to 16 KiB before encoding. VectorGT subscribes only if advertised; an empty, invalid or unavailable value uses the local placeholder.
