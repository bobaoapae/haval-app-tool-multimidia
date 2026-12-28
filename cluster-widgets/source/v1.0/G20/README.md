# G20

Cluster theme with two angular dials, the map in the centre and its own menu inside the right dial.
Contract v1.0, bridge 1.0.2, published over the air from `cluster-widgets/Themes/v1.0/G20`.

| File | Job |
|---|---|
| `src/g20-geometry.js` | Dial shape (`DIAL_OUTER`), scales, needles. Traced from a head-on photo of the real cluster, and `check-geometry.mjs` holds it there. The inner edge, the right dial and the menu rows' curve (`menuItem`) are computed from it |
| `src/g20-gauges.js` | Draws the dials and moves the needles (30 fps at most, stops when settled) |
| `src/g20-menu.js` | Pages, vehicle settings, A/C page, wheel keys |
| `src/g20-colors.js` | The seven colours. Names must match `theme.xml` (checked) |
| `src/g20-status.js` | Settings and their readings: odometer, temperatures, regeneration bars, driven wheels. Options must match `theme.xml` (checked) |
| `src/g20-cars.css`, `assets/car-*.webp` | The car of the tyre page, H6 and H6 GT from above at twice their size on screen. Rendered from Impulse Home's 3D models (same author, `LICENSE-ASSETS` in that repository; used here with the author's permission): geometry only, neutral grey, see-through, tyres showing through the body |
| `src/g20.js` | Car data, projection and warning state, cleanup |
| `car-bg.png` | Wallpaper, drawn by `scripts/bake-background.py`. Impulse also covers the car's clock, fuel and battery with it (`<nativeMasks>`), so there are no black bars. With the wallpaper off, the black strips in `g20.css` do it |
| `src/g20-demo.js` | Opening `index.html` in a browser: sample data, speed limit sign, READY, ESP and a test panel. Never packaged |
| `src/shared-runtime.js` | Generated from `../shared` by the build |

```
npm run build   # dist/app.html and Themes/v1.0/G20
npm run check   # geometry, runtime, package
```

## Settings

In the app: Telas, G20's settings. Colour is also on the theme's own Aparência page.

| Setting | Options (first is the default) |
|---|---|
| Cor | Vermelho Sport, Vermelho GT, Azul Oceano, Azul Escuro, Verde, Âmbar, Roxo |
| Carro na Tela de Pneus | H6, H6 GT. Chosen by hand: the bridge does not give themes the car's model |
| Hodômetro | on, off |
| Potência em kW | on, off (the percentage stays) |
| Temperatura | Externa, Interna, Externa e Interna, Nenhuma (`EXT` / `INT` before the value) |
| Indicador de Regen | Barras e Texto, Barras, Nenhum. One bar low, two normal, three high and One-Pedal; brighter while power is recovered |
| Indicador de Tração | Ícone e Texto, Ícone, Texto, Nenhum. Right of the car's ESP lamp. `4x4` when both axles drive, `4x2` when one does. Axles from above, front on top: white drives, green recovers, grey rests. Hidden when `haval.power.flow` has no reading |

The gear stands large in the middle, above the car's own drawing; over a map it is smaller and higher, clear of the route. With a
route or a speed camera, G20's own turn-by-turn card comes in 80 px from the top, where Impulse's card stands by default
(`#g20-tbt`, `has-route`), and the gear travels to a small place below it (and below the lanes, `has-lanes`). The moves are CSS
transitions of transform and opacity. The top corners stay empty, because the steering wheel hides them. Along the foot: clock and driving mode against the ends of the two
dials, odometer in the middle under the car's own drawing. The card uses the logic of `shared/tbt/tbtCard.js` and only its own
styles. `<TurnByTurn owner="theme"/>` keeps Impulse's card away; place and style of that card in Telas do not apply, its
on/off switch does. If "Permitir que o tema use o próprio card" is off, Impulse draws its card and this one is not mounted.
Not here: the phone's picture that Impulse's card shows for apps without guidance data (Waze on CarPlay).

The map fades out at the height of the dials.
The fuel and battery symbols stand above the percentages, because the car lights its Auto Hold lamp over the fuel gauge.

A map also fills the inside of the dials: black only outside their curve, and a shadow that is dark at the curve and clears
towards the middle. "Mapa claro" in the demo shows the hardest case for the digits and for the car's READY and ESP.

Power and its scale are in percent: the car's own share (`car.ev_info.energy_output_percentage`, the one its
cluster and Impulse's HUD use), so 100% is the model's own maximum. Until the car sends it, volts x amps stand in,
with 100% = 140 kW and recovering -100% = 50 kW. The kW stand small in the band, at the upper end
of the right dial, on every page. With the engine off the percentage stands alone. With the engine on, rotation joins it and seven bars light along the top of the right dial,
one per 1000 rpm, behind the scale's numbers.

## Test

1. Browser: open `index.html?map=1`. The panel below the cluster has the wheel keys, the cards, the map, a car
   warning, a car that does not answer, the colours, the settings and the readings. It also shows the car's own graphics below the
   page, the wallpaper, and what the steering wheel hides (grey) with its margin (yellow). Keyboard: arrows, Enter, Esc, Shift for a
   long press; 0, 1 and 3 change the card. Any state can be opened directly:
   `index.html?map=1&speed=72&kw=46&color=Roxo&card=1&keys=DOWN,ENTER`. `lamps` ("Luzes") shows the car's own lamps, `route=Faixas` ("Navegação") a route.
2. Theme Lab: `npm run dev` in `cluster-widgets`, then pick G20.
3. Car, debug build of the app: `scripts/Deploy-Theme-To-Car.ps1`.

Menu: UP/DOWN change page. A line then runs from under the title to three bars on its left, with the names of the previous, current
and next page; it goes away after 2.6 s or with any other key (`showPager`). Potência (OK: graph), Viagem (OK: A/B, hold on B: reset), Pneus,
Veículo (OK: list), Aparência (OK: colours; moving previews, OK keeps it and closes, BACK cancels). BACK goes up one level. Card 3 is the A/C page.
On card 0 the right dial frames the car's card: the white edge stays, the rest ends at a frame that grows out of the dial
(`cardFrame`, `g20-yields`, `g20-card`): its top and bottom are the dial's inner line carried on straight to the white edge, and
two diagonals close it on the left, with the corner below the middle. Power stands to its left; with the engine on, power moves up and
engine speed comes in below it. Both stand on the map, with no dark box. A warning gets the same readings without the
frame: nothing dark is drawn there, because the car may use everything from x 1402 on.
