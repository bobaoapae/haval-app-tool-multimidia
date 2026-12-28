"""Bakes the light of the wings and of the orb into assets/light.js. Needs numpy and Pillow.

Every picture is white with only its alpha counting: src/rr-light.js tints it once in the driver's colour, and from
then on the page only moves and fades it (masks and canvases redrawn every frame are what the car's GPU is slow at).

Wing pictures are drawn for the right side, 720 x 380: x = distance from the middle - 170, y = panel y - 120, as
foot() in src/rr-gauges.js. Orb pictures are 440 x 440 with the speed's disc in the middle.
"""
import base64
import io
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

root = Path(__file__).resolve().parents[1]
rng = np.random.default_rng(24)
pictures = {}


def smooth(value):
    value = np.clip(value, 0, 1)
    return value * value * (3 - 2 * value)


def bump(value):
    return np.exp(-value ** 2)


def keep(name, alpha, size=None, quality=82):
    pixels = np.full((*alpha.shape, 4), 255, "uint8")
    pixels[..., 3] = np.clip(np.rint(alpha * 255 + rng.random(alpha.shape) - .5), 0, 255) * (alpha > .003)
    image = Image.fromarray(pixels, "RGBA")
    if size:
        image = image.resize(size, Image.LANCZOS)
    data = io.BytesIO()
    image.save(data, "WEBP", quality=20, alpha_quality=quality, method=6)
    pictures[name] = "data:image/webp;base64," + base64.b64encode(data.getvalue()).decode()


def field(cells_u, cells_v, u, v, wrap=False):
    """Smooth noise 0..1 read at u, v (0..1)."""
    grid = rng.random((cells_v + 3, cells_u + 3))
    if wrap:
        grid[:, cells_u:] = grid[:, :3]
    gu, gv = np.clip(u, 0, 1) * cells_u, np.clip(v, 0, 1) * cells_v
    iu, iv = np.floor(gu).astype(int), np.floor(gv).astype(int)
    fu, fv = smooth(gu - iu), smooth(gv - iv)
    top = grid[iv, iu] * (1 - fu) + grid[iv, iu + 1] * fu
    return top * (1 - fv) + (grid[iv + 1, iu] * (1 - fu) + grid[iv + 1, iu + 1] * fu) * fv


# ---- wings ----
W, H = 720, 380
y, x = np.mgrid[0:H, 0:W].astype(float)
t = x / W
foot, rise = 120 + 206 * t, 46 + 150 * t
up = (foot - y) / rise                          # 0 on the floor, 1 at the top of the light
near = smooth(x / 90) * .92 + .08 * smooth(x / 20)
# Perspective: equal steps of `far` are equal steps on the road. The floor's vanishing point is at x -259, y 46.
far = np.log((x + 259) / 259) / np.log((W + 259) / 259)

for name in ("cloudA", "cloudB"):
    # A nebula: the noise is bent by other noise, so it folds like smoke instead of standing in blobs.
    v = np.clip(up / 1.7, 0, 1)
    bend_u, bend_v = field(9, 4, far, v) - .5, field(11, 5, far, v) - .5
    bu, bv = far + .10 * bend_u, v + .34 * bend_v
    puffs = .46 * field(12, 3, bu, bv) + .30 * field(26, 7, bu, bv) + .16 * field(56, 15, bu, bv) + .08 * field(120, 32, bu, bv)
    rays = .6 * field(34, 1, far + .012 * bend_u, v) + .4 * field(90, 1, far, v)        # thin upright rays
    body = smooth((puffs - .28) / .44) * (.62 + .55 * rays)
    ragged = .56 + .42 * field(20, 1, far, v * 0) + .16 * field(60, 1, far, v * 0)      # an uneven upper edge
    height = np.exp(-(np.clip(up, 0, None) / ragged * 1.18) ** 1.9)
    cloud = np.where(up >= 0, body * height, 0) * smooth(up / .05)
    keep(name, np.clip(cloud * near * .98 * smooth((y - 8) / 62), 0, 1), (W // 2, H // 2), 80)

# What stands still: the glow that lies on the floor, its reflection below, and the bright edge itself.
above, below = np.clip(foot - y, 0, None), np.clip(y - foot, 0, None)
glow = np.where(y <= foot, .60 * np.exp(-above / (7 + 15 * t)) + .24 * np.exp(-(up.clip(0) * 1.5) ** 1.6), 0)
depth = 13 + 32 * t                             # the strip of road that mirrors it, with its own far line
mirror = np.where(y > foot, .50 * np.exp(-below / (4 + 6 * t)) + .20 * smooth(1 - below / depth), 0)
mirror += .10 * bump((below - depth) / (.8 + .5 * t)) * (y > foot)
keep("floor", np.clip((glow + mirror) * near, 0, 1))
line = bump((foot - y) / (.85 + .75 * t)) + .42 * np.exp(-above / (2.2 + 4.5 * t)) * (y <= foot) + .30 * np.exp(-below / (1.6 + 2.6 * t)) * (y > foot)
keep("edge", np.clip(line * (.30 + .70 * smooth(x / 420)) * smooth(x / 70), 0, 1))

# Stardust, gathered along the upper edge of the nebula.
for name in ("dustA", "dustB"):
    dust = np.zeros((H * 2, W * 2))
    for _ in range(980):
        dx = W * rng.random() ** .8
        dt = dx / W
        lift = rng.beta(3.2, 2.2) * 1.18 if rng.random() < .72 else rng.random()
        dy = 120 + 206 * dt - (46 + 150 * dt) * lift
        size = (.52 + .9 * rng.random() ** 4) * (.75 + .6 * dt)
        light = (.25 + .75 * rng.random() ** 2.2) * (.55 + .45 * smooth(dx / 200))
        cx, cy, r = dx * 2, dy * 2, int(size * 2 * 3) + 3
        x0, y0 = max(0, int(cx) - r), max(0, int(cy) - r)
        spot = dust[y0:int(cy) + r, x0:int(cx) + r]
        if not spot.size:
            continue
        py, px = np.mgrid[y0:y0 + spot.shape[0], x0:x0 + spot.shape[1]]
        np.maximum(spot, light * np.exp(-((px - cx) ** 2 + (py - cy) ** 2) / (2 * (size * 1.25) ** 2)), out=spot)
    dust = dust.reshape(H, 2, W, 2).mean(axis=(1, 3))
    keep(name, np.clip(dust * 1.9 * smooth(x / 60) * smooth((y - 10) / 40), 0, 1))

# A shaft of light that travels along the wing: 120 x 220, its foot at x 60, y 180.
sy, sx = np.mgrid[0:220, 0:120].astype(float)
lift = (180 - sy) / 150
wide = 9 + 17 * np.clip(lift, 0, 1.2)
shaft = (.52 * bump((sx - 60) / wide) + .26 * bump((sx - 60) / (wide * .42))) * np.exp(-(np.clip(lift, 0, None) * 1.55) ** 1.5) * smooth(sy / 70)
shaft = np.where(lift >= 0, shaft, .50 * bump((sx - 60) / 10) * np.exp(lift * 150 / 6))
shaft += .55 * bump((sx - 60) / 30) * np.exp(-np.abs(lift) * 150 / 7)
keep("shaft", np.clip(shaft * smooth(np.minimum(sx, 119 - sx) / 14), 0, 1))

# The needle: 160 x 220, crossing the floor at x 80, y 160.
nx, ny = sx[:, :1] * 0 + np.arange(160)[None, :], np.repeat(np.arange(220.)[:, None], 160, 1)
climb = np.where(ny < 160, (160 - ny) / 150, 0)
body = np.where(ny < 160, np.exp(-(climb * 1.12) ** 2.2), np.exp(-((ny - 160) / 21) ** 2))
needle = body * (1.0 * bump((nx - 79.5) / 1.05) + .30 * np.exp(-np.abs(nx - 79.5) / 4.2))
spill = .46 * np.exp(-np.hypot((nx - 79.5) / 11, (ny - 160) / 8) ** 1.2)                 # where it meets the floor
keep("needle", np.clip((needle + spill) * smooth(np.minimum(nx, 159 - nx) / 20) * smooth(ny / 14) * smooth((219 - ny) / 16), 0, 1), quality=92)

# ---- orb ----
N, C, S = 440, 220, 2
oy, ox = (np.mgrid[0:N * S, 0:N * S].astype(float) + .5) / S


def ring(cx, cy):
    dx, dy = ox - cx, oy - cy
    return np.hypot(dx, dy), np.arctan2(dx, dy)     # angle 0 at the bottom, grows to the right


def shrink(alpha):
    return alpha.reshape(N, S, N, S).mean(axis=(1, 3))


r, a = ring(C, C)
ro, ao = ring(C, C + 8)
rg, ag = ring(C, C + 4)
low, lowo = .5 + .5 * np.cos(a), .5 + .5 * np.cos(ao)       # 1 at the bottom, 0 at the top
turn = (a / (2 * np.pi)) % 1
# Smoke that runs around the rings.
silk = .5 * field(9, 6, turn, np.clip((r - 90) / 90, 0, 1), True) + .3 * field(22, 9, turn, np.clip((r - 90) / 90, 0, 1), True) \
    + .2 * field(48, 14, turn, np.clip((r - 90) / 90, 0, 1), True)
border = smooth((214 - np.hypot(ox - C, oy - C)) / 30)

dark = np.maximum(smooth((112.6 - r) / 1.2), .86 * smooth((152 - ro) / 14))
dark = np.maximum(dark, .5 * smooth((186 - r) / 50))
keep("orbDark", shrink(np.clip(dark, 0, 1) * border), quality=95)

inside, outside = r < 112, r >= 112
# Light caught in the thickness of the glass: deep at the bottom, a thin breath of it at the top.
deep = 3.0 + 15 * low ** 1.4
glass = np.where(inside, np.exp(-(112 - r) / deep) * (.13 + .72 * low ** 1.5), 0)
glass += np.where(inside, .15 * bump((r - 84) / 30) * bump(a / .95), 0)                      # a wide caustic at the foot of the dome
glass += np.where(inside, .075 * smooth((110 - r) / 7) * smooth((ring(C + 10, C + 30)[0] - 84) / 62), 0)     # the dome mirrors the sky
halo = np.where(outside, np.exp(-(r - 112) / (2.4 + 3.6 * low)) * (.10 + .34 * low ** 2), 0)
# The crescent between the two rings, and the haze beyond.
lune = np.where((ro < 140) & outside, np.exp(-(140 - ro) / (3 + 5 * lowo)) * (.10 + .34 * lowo ** 1.8), 0)
over = np.where(ro >= 140, np.exp(-(ro - 140) / (2.6 + 6 * lowo ** 2)) * (.07 + .44 * lowo ** 2.4), 0)
haze = np.where(ro >= 140, .13 * np.exp(-(np.clip(ro - 140, 0, None) / 30) ** 1.2) * (.35 + .65 * lowo), 0)
ghost = .10 * bump((rg - 126.5) / 1.3) * (.25 + .75 * smooth(np.abs(ag) / 1.3)) + .055 * bump((ring(C - 5, C + 3)[0] - 150) / 1.6) + .045 * bump((ring(C + 6, C + 5)[0] - 157) / 2.2)
flare = .30 * np.exp(-np.abs(oy - (C + 148)) / 3.4) * bump((ox - C) / 64) + .15 * bump((oy - (C + 150)) / 13) * bump((ox - C) / 88)
keep("orbGlow", shrink(np.clip((np.maximum(glass, halo) + np.maximum(lune, over) + haze) * (.78 + .44 * silk) + ghost + flare, 0, 1) * border), quality=92)
# The smoke alone, in its own picture: it turns slowly over the still glow.
wisp = smooth((silk - .42) / .34) * np.where(outside, bump((ro - 134) / 11), .8 * bump((r - 107) / 7)) * (.16 + .62 * smooth(low * 1.5) * (1 - .72 * bump(a / .55)))
keep("orbSmoke", shrink(np.clip(wisp, 0, 1) * border))


def crest(radius, away, angle, top, swell):
    side = np.abs(angle)
    width = .55 + swell * bump(side / .50) + .35 * bump(side / 1.2)          # the line swells towards the bottom
    core = bump(away / width) * (top + .30 * bump(side / 1.75) + .34 * bump(side / .85) + .50 * bump(side / .36))
    return core + .26 * np.exp(-np.abs(away) / (2 + 1.6 * swell)) * bump(side / .42)


keep("crestInner", shrink(np.clip(crest(112, r - 112, a, .15, 1.0), 0, 1)), quality=95)
keep("crestOuter", shrink(np.clip(crest(140, ro - 140, ao, .055, 1.3), 0, 1) * border), quality=95)


# ---- the other dial: four hexagons, each turned a little more than the last (owner, 2026-12-22) ----
def hexagon(radius):
    """Distance to a hexagon standing on a corner, and how much light its face takes: one tone per face, as cut glass."""
    turns = np.radians(np.arange(6) * 60)                           # 60: the lower right face
    faces = np.stack([(ox - C) * np.cos(q) + (oy - C) * np.sin(q) for q in turns])
    down = (np.sin(turns) + 1) / 2
    return faces.max(0) - radius * np.cos(np.pi / 6), (.10 + .90 * down ** 2.2 * (1 + .10 * np.cos(turns)))[faces.argmax(0)]


def hexline(away, light, width):
    foot = 1 + .45 * bump((ox - C) / 46) * (oy > C)                 # a little brighter where the lower faces meet
    return light * foot * (bump(away / width) + .28 * np.exp(-np.abs(away) / 3.6) + .10 * np.exp(-np.abs(away) / 12))


away, light = hexagon(126)
far = np.hypot(ox - C, oy - C)
keep("hexDark", shrink(np.clip(np.maximum(smooth(-away / 1.2), .88 * smooth((166 - far) / 26)), 0, 1)), quality=95)
grain = .82 + .36 * silk
keep("hexGlow", shrink(np.clip(np.where(away < 0, (np.exp(away / 13) * .50 + .06 * np.exp(away / 42)) * light, .22 * np.exp(-away / 26) * light) * grain * border, 0, 1)), quality=92)
# Light on one of the two lower faces; the page fades one into the other, like a stone that is slowly tilted.
glint = np.where(away < 0, np.exp(away / 20), .5 * np.exp(-away / 12)) * bump((away + 2) / 60) * smooth((oy - C - 8) / 80) * smooth((ox - C) / 26) * bump((ox - C - 56) / 48)
glint = shrink(np.clip(.95 * glint * (.7 + .6 * silk) * border, 0, 1))
keep("hexGlintRight", glint)
keep("hexGlintLeft", glint[:, ::-1])
keep("hexLine1", shrink(np.clip(hexline(away, .16 + .84 * light, 1.1), 0, 1)), quality=95)
for number, (radius, force) in enumerate(((138, .72), (150, .56), (161, .42)), 2):
    away, light = hexagon(radius)
    pane = np.where(away < 0, .10 * np.exp(away / 9) * light, 0)
    keep(f"hexLine{number}", shrink(np.clip((hexline(away, force * (.20 + .80 * light), .95) + pane) * smooth((218 - far) / 20), 0, 1)), quality=95)

text = "// Written by scripts/bake-light.py. Tinted and moved by src/rr-light.js.\nwindow.RRLightPictures = " + json.dumps(pictures, indent=0) + ";\n"
(root / "assets/light.js").write_text(text, "utf8", newline="\n")
print({name: len(value) for name, value in pictures.items()}, len(text))
