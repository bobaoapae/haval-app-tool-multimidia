# Plan: one BMW-style cluster theme instead of Sport Colors + Sport Colors Leve

Status: steps 2-4 built as **G20 1.0.0** (not committed, not published, not seen on the car). Written 2026-12-19 on `feature/new-screen-enhancements-v10`.

## 1. What the two themes are

| | `Themes/SportRed` | `Themes/SportRedLite` |
|---|---|---|
| Name in the app | Sport Colors | Sport Colors Leve |
| Version | 0.16.44 | 0.16.44 |
| Source in the repo | none | none |
| Thumbnail | same file (same SHA-256) | same file |
| `index.html` | base bundle | the same bundle + 47 lines at the end |

Both came in already built, in one commit (`b593fae3`, 2026-08-04, Marcelo Pessoa). No branch in our remotes
has the source. `index.html` is otherwise identical, line by line.

What the 47 lines of Leve do:

1. Analógico: no blur or blend on the needle trail.
2. Digital: hides the wave canvas and stops its pulse and halos (a 2 s timer keeps the canvas at size 0).
3. Analógico V2: no glow filter on the four shapes that change on every update.
4. Song title: cut with "…" instead of scrolling.

So Leve is a performance setting shipped as a second theme.

### Why they do not look like a BMW

Each package has six display modes ([render](bmw-theme/current-modes.jpg)). Only **Analógico V2** is the BMW
cockpit: its classes are `g20-v2-*` (G20 = BMW 3 Series), and it is the bundle's default. Normal, Digital, Mapa,
Mapa Graduado and Mapa Limpo are the older Sport look.

The menu is the base theme's: the same seven items, ids and carousel as `noncontract/default/mainMenu.js`,
plus Cores and Tocando. It is drawn in a 456 x 456 circle at (1402, 202), on top of the right gauge, so it
covers the RPM and kW numbers and part of the scale ([render](bmw-theme/current-menu-overlap.jpg)). Regen,
graphs, A/C and Tocando do the same.

### What they cost the app

The packages are frozen by SHA-256, so every fix is made in the host:

- `ProjectionDisplayHtmlPolicy`: rewrites their HTML in memory (layout, needle motion, hidden canvas, map mask).
- `LegacySportThemeNavigationPolicy`, `SportTelemetryBatchPolicy`, and the Sport branches in `MainMenu`,
  `DisplaySelectionScreen`, `ServiceManager`, `TelasScreen`, `TbtHostCard*` and `InstrumentProjector2`.
- `ThemeManager`: a second catalogue and the pinned hashes.

They also miss what v1.0 themes have: the host's navigation card, theme settings in Telas, and the real tank
size (they compute litres from a fixed 55 L).

## 2. Proposal

One new contract v1.0 theme with source, in `cluster-widgets/source/v1.0/<name>/`, published over the air.
Rebuild it; do not unpack the old bundle into the repo.

- **Keep:** the Analógico V2 cluster. The gauge outlines, scales and needle pivots are plain SVG paths in the
  bundle, so they can be copied exactly.
- **Drop:** the other five display modes and the Display menu item.
- **Leve:** becomes the normal behaviour (no filter on moving shapes, no scrolling title). No second theme.
- **Colours:** one CSS variable set, chosen in Telas and in the theme's menu.
- **Structure:** as ApexGT (small modules, own build, checks) plus `source/v1.0/shared`.
- **Name:** avoid "BMW", "M" and any logo in the published name and artwork.

### Menu

It lives inside the right gauge ([mock](bmw-theme/menu-mock.jpg), menu on the right; yellow = areas the car
draws over). The outline, scale and needle stay visible; only the RPM and kW numbers give way. Square list,
accent bar on the focused row, value on the right. No circle and no carousel.

Keys available to a theme are UP, DOWN, ENTER, BACK and their long presses; LEFT and RIGHT belong to the car.

| Level 1: pages (UP / DOWN) | ENTER |
|---|---|
| Potência (default: RPM and kW) | graph of power / consumption |
| Viagem | Trip A / Trip B |
| Mídia | — |
| Pneus | — |
| Veículo | opens the list below |
| Aparência | colour |

| Veículo list | ENTER | Long ENTER |
|---|---|---|
| Modo | Normal / Eco / Sport | |
| Propulsão | HEV / EV priority / EV | HEV reserve |
| Direção | Comfort / Normal / Sport | |
| Regeneração | Low / Normal / High | One-Pedal |
| ESP | On / Off | |

BACK goes up one level, then back to Potência. A/C is the car's card 3 and gets its own page in the same frame.
Wheel keys are ignored on card 0, as the contract requires.

Where the old items go: ESP, EV, Modo, Direção, Regeneração -> Veículo; Gráficos -> Potência; Cores -> Aparência;
Tocando -> Mídia; Display -> removed.

The mock already shows two things to solve: the last row meets the needle at 0 kW (shorten the needle while a
list is open, or show four rows), and the "2/5" counter touches the scale (narrower header). On the left, the
speed digits overlap the ESP and TSR reserved areas by a few pixels, today as well; the rebuild should fix it.

## 3. Data the new theme needs

| Data | v1.0 today | Work |
|---|---|---|
| Speed, RPM, kW, fuel, battery, trips, tyre pressure, A/C, drive settings | yes | none |
| Tank size | `fuelTankLiters` | none |
| Song, cover, progress | the `app.media.*` keys are listed, but no code in the host was found sending them | host: publish them |
| Speed limit sign | only read while a Sport theme is active | host: new read key, or leave it to the car's own sign |
| Tyre temperature | same | host: new read key, or leave out |

All of these are additions, so contract v1.0 stays. New keys need `THEME_GUIDE.md` and `themes-contract-v1.md`.

## 4. Steps

1. **Ask Marcelo Pessoa for the source** and confirm it may be reused. Useful even if we rebuild.
2. **Frame:** gauges, scales, needles, side gauges, header and footer, checked against a render of the old V2.
3. **Menu and pages** as above, then A/C and the warning state.
4. **Maps and apps:** centre window, Android Auto and CarPlay maps, host navigation card. Read
   `docs/carplay-cluster-regression-contract.md` first. The window position must be approved by the owner.
5. **Host data:** media, plus the two optional keys if wanted. Separate change.
6. **Publish** the theme and test it on the car next to the old ones.
7. **Retire the old two** in a later release: remove them from the catalogue and move anyone still using them to
   the new theme. Without that move the app would put them on Default at the next start. The new theme is a
   download, so switch only once it is on disk.
8. **Remove the host code** listed in section 1, with its tests, `validate_sport_themes.sh` and the hashes.

Steps 2-4 change no app code. Steps 7 and 8 must not go out before the new theme has been used on the car.

## 5. Checks

- Theme build and its own checks; `npm run check` in `cluster-widgets`, with the Sport entries updated at step 8.
- Side-by-side render with the old V2 at 0, 87 and 200 km/h, regen and full power.
- Every menu key path, including card 0 ignored and BACK on card 3.
- On the car: smoothness against Leve, Android Auto and CarPlay maps, native icons, warnings.

## 6. Owner decisions (2026-12-19)

1. Map: full panel behind the theme, sides fading behind the dials as in Minimalist.
2. Colours: a theme setting; all seven are in.
3. Speed limit sign: demo only. In the car, the car draws its own.
4. Name: G20.
5. Dial shape: as the real cluster. Straight diagonals were tried and rejected (too straight); the outline is now
   traced from [BMW's press photo](https://www.carscoops.com/wp-content/uploads/2018/09/82b49ac8-bmw-digital-cockpit-09.jpg), 1.2 px off on average at 1920x720.
6. Menu: rows follow the inside curve of the right dial (a mirrored C).
7. Gauges have an inner shadow. Moving in the colour list previews; OK keeps the colour and closes, BACK cancels.
8. Wallpaper with Impulse's standard mask instead of black bars. Nothing readable in the top corners (steering wheel).
9. Card 0 and warnings: the right dial neither stays nor goes. White edge kept, round opening for the car's card, power and engine speed to its left.
10. Nothing at the top. Clock, gear and mode over the odometer; temperature (EXT/INT) and drive type in the foot of the dials. Regeneration bars and driven wheels, both optional.
11. Goes to v11, not v10: branch `feature/new-screen-enhancements-v11`.

## 7. What was built

`cluster-widgets/source/v1.0/G20` (see its README) and `cluster-widgets/Themes/v1.0/G20`.
Renders: [main view](bmw-theme/g20-main.jpg), [pages](bmw-theme/g20-pages.jpg).

Different from the proposal above: no Mídia page (the host sends no `app.media.*`), no tyre temperature (no
key), and the dial outline comes from the photo, not from the old bundle. No app code, bridge or contract change.

Left: steps 1 and 5-8.

## How this was checked

Both bundles were diffed and rendered in headless Chrome at 1920 x 720 with sample values and the host's Sport
CSS. The host's script rewrites (needle motion, hidden canvas) were not applied. Nothing was tested on the car.
