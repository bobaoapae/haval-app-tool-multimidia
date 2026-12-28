# Opening the cluster map for the car's card

Applies to the Android Auto and CarPlay maps on display 3, while a warning or card 0 is up.
Status: prototype, installed on the car 2026-12-21, **the opening works there with a live Android Auto map (owner, 2026-12-21 23:52)**; the refinements below are installed since 2026-12-22 07:43 and checked with a live night map at 08:34. The pictures made for it are mock-ups.

## The three layers

1. Display 1 (`local:1`, layer stack 1): wallpaper, `InstrumentProjector`. Bottom.
2. The car's own cluster: gauges, energy card, warning popup. Not an Android layer: no such layer is in
   `dumpsys SurfaceFlinger`, where displays 1 and 3 are separate outputs, each with only Impulse's window.
3. Display 3 (`local:4`, layer stack 3): theme, masks, map. Over 1 and 2. The car's lamps still light above it.

SurfaceFlinger cannot show the order between displays, only that Android does not mix them. The order comes from
the car: the masks on display 3 exist to hide the car's gauges, and those gauges show over the wallpaper where
display 3 is transparent. So a map on display 1 does show behind the card. How transparent the car draws the
card's own background is to be confirmed on the car.

## What it does

- `ClusterMapRenderer.setCard(edge)`: the map fades out in the shader (300 ms), on an S-curve over 1274..1498 and
  transparent right of it. 1274 is where the car's middle panel ends. The SurfaceView keeps its size. Before, it was resized to 1498 px, which reallocated its buffers and
  cut in one frame.
- `ClusterMapUnderlay`: a surface on display 1 (646x720 for a full-panel map), over the map window from x 1274. The same renderer
  draws the same frame into it, as sharp as on display 3 and every frame, only while the card is up (owner, 2026-12-22; it was a
  blur at about 16 fps). It fades to black over the last 235 px before the phone's own turn card (x 1735 on Android Auto). Light
  parts of a day map get a soft shade around the card (`UNDER_SHADE`), never a flat ceiling (owner, 2026-12-21).
- `MapInsetFade` now copies the masks for the whole opening, not only the fade band, and again when they change.
- One stream, one decoder. Android Auto and CarPlay keep their own renderer. The TextureView fallback is unchanged.
- Debug builds: `setprop debug.impulse.underlay 0` turns the display 1 part off from the next time a map goes live.

## Theme side (VectorGT)

With a map, `.g20-lens` paints a black column, opaque over x 1240..1380, across the band where the map fades. Until
it goes, the new fade is mostly hidden. In `src/vector.css`, drop `:not(.is-projecting)` from:

```css
#g20.card-native .g20-lens,
#g20.is-warning .g20-lens{background:none}
```

The owner approved removing the column (2026-12-21). On card 0 the same element also covers the area around the
card, so check on the car whether the car's blue ring shows there.

### Second round: gauges stay (owner, 2026-12-21)

A warning over the map uses the layout of a warning without it; the map takes the wallpaper's part. Rules, in VectorGT since 1.0.131, at
the end of `src/vector.css`. Standard layout only; Lateral and card 0 keep their own layouts. Seen in the mock-up only.

```css
/* A warning over the map is laid out like one without it; the map takes the wallpaper's part. */
#g20.is-projecting.is-warning:not(.card-native):not(.lateral) .power{clip-path:none;visibility:visible;opacity:1}
#g20.is-projecting.is-warning:not(.card-native):not(.lateral) .power .dial-body{clip-path:url(#alert-window)}
#g20.is-projecting.is-warning:not(.card-native):not(.lateral) .power .side-gauge{display:inline}
#g20.is-projecting.is-warning:not(.card-native):not(.lateral) .g20-level-battery{top:603px;right:0}
#g20.is-projecting.is-warning:not(.card-native):not(.lateral) .g20-level-battery span{top:38px;right:96px}
#g20.is-projecting.is-warning:not(.card-native):not(.lateral):not(.oem-view) .vector-outer-right{
    display:block;position:absolute;right:0;top:0;width:400px;height:720px;z-index:1;pointer-events:none;background:#000;
    clip-path:path("M400 0H116V144L131.6 156.4L147.2 168.8L162.7 181.2L178.3 193.6L193.9 206L209.5 218.4L225.1 230.8L240.6 243.2L256.2 255.6L271.8 268L287.4 280.4L303 292.8L318.6 305.2L331.8 317.6L340.6 330L345.1 342.4L345.2 354.8L341 367.2L335.2 379.6L329.5 392L323.7 404.4L317.9 416.8L312.2 429.2L306.4 441.6L300.6 454L294.8 466.4L289.1 478.8L283.3 491.2L277.5 503.6L271.8 516L266 528.4L260.2 540.8L254.4 553.2L248.7 565.6L242.9 578L237.1 590.4L231.4 602.8L225.6 615.2L219.8 627.6L214 640L176.8 720H400Z")
}
/* No step in the foot at the car's card: its upper part fades out towards the card. */
#g20.is-projecting.is-warning::after{
    clip-path:none;
    -webkit-mask:linear-gradient(#000,#000) 0 100%/100% 67px no-repeat,linear-gradient(90deg,#000 1300px,transparent 1498px) 0 0/100% 48px no-repeat
}
/* Above the instrument the map fades out before the black outside its rim, down to the metal lip. */
#g20.is-projecting.is-warning:not(.card-native):not(.lateral):not(.oem-view) .g20-cover-top::before{
    content:"";position:absolute;left:1380px;top:0;width:540px;height:142px;background:linear-gradient(90deg,transparent,#000 256px)
}
```

App side, same round: the frost behind the route card follows its leaning sides (it was a rectangle), and display 3 stays
black at the phone's own turn card while it fades.

Third round (2026-12-22, mock-up only so far): no dark band above the odometer. Rules handed to the VectorGT session:

```css
/* The foot of a warning over the map is the normal one: the map runs down to the sill (owner, 2026-12-22). */
#g20.is-projecting.is-warning::after{content:none}
#g20.is-projecting.is-warning:not(.lateral):not(.layout-lateral) .footer-standard,
#g20.is-projecting.is-warning:is(.lateral,.layout-lateral) .footer-lateral{display:inline}
#g20.is-projecting.is-warning .footer-backing path+path{clip-path:url(#warning-sill)}
```

## To check on the car

- Fade in and out, a second warning during the fade, card 0 to warning, map ending while a card is up.
- White text over a day map: `UNDER_SHADE`.
- Frame rate with the underlay on and off. Battery and drive type of the car stay hidden at the bottom.
