"""Darken the VectorGT wallpapers and bake the Sport and Eco tints (owner, 2026-12-21).

The four neutral wallpapers get a smooth light that rises from the bottom and fades to black towards the top, darker
and less saturated than before. The Sport and Eco files are then baked from them the way the theme's CSS draws them
live (background-blend-mode: luminosity over --wall-base), so D1 and the WebView keep matching.
Sport and Eco share one almost black picture with faint triangles and a very light red or green foot instead (owner, 2026-12-26: the strong colour
belongs to the inner bars and the dials). The theme shows those same files, so nothing is blended live there.

Run once from this folder: python tone-walls.py [--check]. --violet bakes only the Violeta files from the finished neutral ones, --dark only the Sport and Eco ones. Needs NumPy and Pillow. Keeps the originals as *.orig.*.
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
GLOW, LINES = (11, 12, 15), (120, 132, 148)               # Sport and Eco: the soft light, the triangle lines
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


def dark_gradient():
    """Graphite with the blue wallpaper's soft glow and thin triangle lines, faint enough for the numbers."""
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
    show = (glow ** .8 * .11 * line)[..., None]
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
def dark(wall, original):
    if wall == "Gradiente":
        return dark_gradient()
    level = lum(load(original)) * (0.25 + 0.75 * rise / DARK)[..., 0] * .3
    return level[..., None] * np.array([.88, .95, 1.08])


def save_dark(wall, original):
    """One picture, with a breath of the mode's colour at the foot. Without it, the gradient is Dark Diamonds."""
    rgb = dark(wall, original)
    if wall == "Gradiente":
        save("dark-diamonds.webp", rgb)
    yy, xx = np.mgrid[0:720, 0:1920].astype(float)
    low = np.clip((yy - 400) / 240, 0, 1) ** 1.6 * np.clip((712 - yy) / 72, 0, 1)
    low = (low * np.exp(-((xx - 960) / 640) ** 2))[..., None]
    for mode, tint in (("sport-", (34, 3, 4)), ("eco-", (1, 24, 13))):
        save(mode + wall.lower() + ".webp", rgb + low * np.array(tint, float) / 255)


if "--dark" in sys.argv:
    for wall, name in NEUTRAL.items():
        save_dark(wall, name.replace(".", ".orig.", 1))
    sys.exit()

for wall, name in NEUTRAL.items():
    original = root / name.replace(".", ".orig.", 1)
    if not original.exists():
        shutil.copy(root / name, original)
    rgb = load(original.name)
    grey = lum(rgb)[..., None]
    rgb = (rgb + (grey - rgb) * GREY) * rise
    save(name, rgb)
    save_dark(wall, original.name)
    for mode, base in BASE.items():
        if mode != "VIOLETA":
            continue
        save(mode.lower() + "-" + wall.lower() + ".webp", tinted(rgb, base))
    print(wall, "mean", round(float(rgb.mean() * 255), 1))
