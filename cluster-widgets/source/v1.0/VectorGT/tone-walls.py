"""Darken the VectorGT wallpapers and bake the Sport and Eco tints (owner, 2026-12-21).

The four neutral wallpapers get a smooth light that rises from the bottom and fades to black towards the top, darker
and less saturated than before. The Sport and Eco files are then baked from them the way the theme's CSS draws them
live (background-blend-mode: luminosity over --wall-base), so D1 and the WebView keep matching.
Sport is its own artwork instead (owner, 2026-12-21: smooth from the bottom up, the blue one's triangles; 2026-12-26:
dark wine red, the strong red was too much). The
theme shows those same files, so nothing is blended live in Sport.

Run once from this folder: python tone-walls.py [--check]. --violet bakes only the Violeta files from the finished neutral ones, --sport only the Sport ones. Needs NumPy and Pillow. Keeps the originals as *.orig.*.
"""
import shutil
import sys
from pathlib import Path

import numpy as np
from PIL import Image

root = Path(__file__).resolve().parent
NEUTRAL = {"Gradiente": "car-bg.png", "Prisma": "prisma.webp", "Fluxo": "fluxo.webp", "Matriz": "matriz.webp"}
# Must equal --wall-base in src/vector.css.
BASE_OLD = {"SPORT": (0x82, 0x0F, 0x04), "ECO": (0x13, 0x55, 0x4A)}
BASE = {"SPORT": (0x4A, 0x26, 0x22), "ECO": (0x17, 0x40, 0x3A), "VIOLETA": (0x33, 0x21, 0x5C)}
RED = [(0, (0, 0, 0)), (.12, (17, 8, 11)), (.28, (42, 14, 19)), (.5, (84, 24, 31)), (.75, (150, 52, 56)), (1, (225, 160, 155))]
GLOW, LINES = (44, 15, 20), (150, 38, 46)                  # Sport gradient: the soft light, the triangle lines
DARK, GREY = 0.62, 0.45          # overall level, share of each pixel's colour moved to grey


def lum(c):
    return 0.3 * c[..., 0] + 0.59 * c[..., 1] + 0.11 * c[..., 2]


def set_lum(base, l):
    """W3C compositing SetLum(base, l), the luminosity blend mode."""
    c = base + (l - lum(base))[..., None]
    lo, hi, mid = c.min(axis=-1), c.max(axis=-1), lum(c)
    with np.errstate(divide="ignore", invalid="ignore"):
        low = np.where(lo < 0, mid / np.maximum(mid - lo, 1e-6), 1.0)
        high = np.where(hi > 1, (1 - mid) / np.maximum(hi - mid, 1e-6), 1.0)
    scale = np.minimum(low, high)[..., None]
    return np.clip(mid[..., None] + (c - mid[..., None]) * scale, 0, 1)


def tinted(neutral, base):
    return set_lum(np.broadcast_to(np.array(base, float) / 255, neutral.shape), lum(neutral))


def load(name):
    return np.asarray(Image.open(root / name).convert("RGB"), float) / 255


def save(name, rgb):
    image = Image.fromarray(np.rint(np.clip(rgb, 0, 1) * 255).astype("uint8"))
    if name.endswith(".png"):
        image.save(root / name, optimize=True)
    else:
        image.save(root / name, quality=95, use_sharp_yuv=True)   # keeps thin coloured lines


def red(level):
    """Black to wine red. A plain tint went brown in the lights."""
    at = [stop for stop, _ in RED]
    return np.stack([np.interp(level, at, [c[i] / 255 for _, c in RED]) for i in range(3)], axis=-1)


def sport_gradient():
    """The blue wallpaper in red (owner, 2026-12-21): the same soft glow and the same thin triangle lines,
    drawn anew so the lines are more saturated than the glow and the rise from black is long and even."""
    yy, xx = np.mgrid[0:720, 0:1920].astype(float)
    t = np.clip((yy - 70) / (600 - 70), 0, 1)
    rise = (t * t * (3 - 2 * t)) ** 1.7                        # black at the top, full a little above the foot
    foot = np.clip((712 - yy) / 72, 0, 1)
    foot = foot * foot * (3 - 2 * foot)                        # dark under the footer, like the blue one
    side = np.clip(np.minimum(xx, 1920 - xx) / 190, 0, 1)
    side = side * side * (3 - 2 * side) * (.72 + .28 * np.exp(-((xx - 960) / 560) ** 2))
    glow = rise * foot * side
    # The blue artwork's grid: upright lines 76 px apart, slanted ones 38, measured on car-bg.orig.png.
    line = np.zeros_like(glow)
    for x, y, pitch, phase in ((1, 0, 76, 0), (.5, .8660254, 38, 1), (-.5, .8660254, 38, 1)):
        away = np.abs((x * xx + y * yy - phase + pitch / 2) % pitch - pitch / 2)
        line = np.maximum(line, np.exp(-(away / 1.25) ** 2))
    show = (glow ** .8 * .115 * line)[..., None]
    rgb = glow[..., None] * np.array(GLOW, float) / 255
    rgb = rgb + (np.array(LINES, float) / 255 - rgb) * show
    noise = np.random.default_rng(7).uniform(-.5, .5, glow.shape)[..., None] / 255   # no banding in the dark end
    return rgb + noise * (glow > .004)[..., None]


if "--violet" in sys.argv:
    for wall, name in NEUTRAL.items():
        save("violeta-" + wall.lower() + ".webp", tinted(load(name), BASE["VIOLETA"]))
    sys.exit()

if "--check" in sys.argv:
    # The blend math against the shipped Sport/Eco files baked by bake-modes.py in Chrome.
    for mode, base in BASE_OLD.items():
        for wall, name in NEUTRAL.items():
            ours = tinted(load(name), base)
            theirs = load(mode.lower() + "-" + wall.lower() + ".webp")
            print(mode, wall, "mean abs error", round(float(np.abs(ours - theirs).mean() * 255), 2))
    sys.exit()

y = np.arange(720, dtype=float)[:, None, None]
t = np.clip((y - 60) / (650 - 60), 0, 1)
rise = DARK * (0.08 + 0.92 * t * t * (3 - 2 * t))            # black at the top, the light grows towards the bottom
def sport(wall, original):
    return sport_gradient() if wall == "Gradiente" else red(lum(load(original)) * (0.25 + 0.75 * rise / DARK)[..., 0] * 1.05)


if "--sport" in sys.argv:
    for wall, name in NEUTRAL.items():
        save("sport-" + wall.lower() + ".webp", sport(wall, name.replace(".", ".orig.", 1)))
    sys.exit()

for wall, name in NEUTRAL.items():
    original = root / name.replace(".", ".orig.", 1)
    if not original.exists():
        shutil.copy(root / name, original)
    rgb = load(original.name)
    grey = lum(rgb)[..., None]
    rgb = (rgb + (grey - rgb) * GREY) * rise
    save(name, rgb)
    save("sport-" + wall.lower() + ".webp", sport(wall, original.name))
    for mode, base in BASE.items():
        if mode == "SPORT":
            continue
        save(mode.lower() + "-" + wall.lower() + ".webp", tinted(rgb, base))
    print(wall, "mean", round(float(rgb.mean() * 255), 1))
