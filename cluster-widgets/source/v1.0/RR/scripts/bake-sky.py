"""Draws the night sky. Needs numpy and Pillow.

car-bg.png is the cluster wallpaper: a night valley. Impulse paints it under the car's own graphics and again over
the car's clock, fuel and battery (<nativeMasks>). assets/sky.webp is the same picture without the stars, for the
page: there src/rr-stars.js moves them.
assets/mist.css holds the edge of the map (.c-horizon in src/rr.css). The light of the wings and of the orb is baked by
bake-light.py. The masks are written as data: Chrome refuses a mask from another file when index.html is opened from the disk.
"""
import base64
import io
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

W, H, S = 1920, 720, 2
CX, CY = 960, 222                       # the orb (src/rr.css)
root = Path(__file__).resolve().parents[1]
rng = np.random.default_rng(7)
y, x = np.mgrid[0:H, 0:W].astype(float)
across = np.abs(x - CX)


def smooth(value):
    value = np.clip(value, 0, 1)
    return value * value * (3 - 2 * value)


def drawn(paint):
    image = Image.new("L", (W * S, H * S))
    paint(ImageDraw.Draw(image))
    return np.asarray(image.resize((W, H), Image.LANCZOS), dtype=float) / 255


def noise(cells_x, cells_y, width=W, height=H):
    grid = Image.fromarray((rng.random((cells_y, cells_x)) * 255).astype("uint8"))
    return np.asarray(grid.resize((width, height), Image.BICUBIC), dtype=float) / 255


# Nearly black and nearly grey; the light comes from the top edge, as if from beyond the panel.
light = 5.0 * np.exp(-((y - 60) / 260) ** 2)
light += 128 * np.exp(-(across / 400) ** 2 - y / 9) + 46 * np.exp(-(across / 640) ** 2 - y / 44)
light += 13 * np.exp(-(across / 300) ** 2 - ((y - CY) / 150) ** 2)                # glow behind the orb
# The Milky Way, rising from the valley to the upper right.
along, off = (x - CX) * 0.94 - (y - 330) * 0.34, (x - CX) * 0.30 + (y - 330) * 0.95
dust = 0.5 * noise(18, 8) + 0.3 * noise(44, 18) + 0.2 * noise(110, 44)
band = np.exp(-((off + 90) / 95) ** 2) * smooth((dust - 0.28) / 0.42)
light += 23 * band * smooth((400 - y) / 160) * (0.45 + 0.55 * np.exp(-(along / 620) ** 2))

# Mountains: three ridges, each nearer one lower in the middle and darker. The last light stands behind them.
HORIZON = 392
glow = np.exp(-(across / 560) ** 2) * np.exp(-np.abs(y - HORIZON + 6) / 46)
light += 50 * glow
sky_part = np.ones((H, W))
for height, base, tone, seed in ((58, 0, 9.0, 5), (84, 6, 6.0, 9), (120, 12, 3.0, 14)):
    line = np.interp(np.arange(W), np.linspace(0, W, seed * 4), rng.random(seed * 4))
    line = 0.62 * line + 0.26 * np.interp(np.arange(W), np.linspace(0, W, seed * 13), rng.random(seed * 13)) \
        + 0.12 * np.interp(np.arange(W), np.linspace(0, W, seed * 40), rng.random(seed * 40))
    valley = 0.10 + 0.90 * smooth((np.abs(np.arange(W) - CX) - 60 * (1 + base / 6)) / 780)
    top = HORIZON + base * 0.4 - height * valley * (0.45 + line)
    inside = smooth((y - top) / 1.6) * (y < HORIZON + base * 0.5 + 60)
    haze = tone * (0.55 + 0.9 * np.exp(-(HORIZON - y).clip(0) / 26)) * np.exp(-(across / 760) ** 2)
    rim = 15 * np.exp(-((y - top) / 1.5) ** 2) * np.exp(-(across / 520) ** 2)
    light = light * (1 - inside) + (haze + rim * 0.6) * inside
    sky_part *= 1 - inside

# The floor: still water that carries the last light towards the driver. No lane marks: the car draws its own.
ground = smooth((y - HORIZON - 2) / 5)
far = np.clip((y - HORIZON) / (H - HORIZON), 0, 1)
ripple = noise(7, 150) * 0.6 + noise(16, 240) * 0.4
water = 40 * np.exp(-(across / (90 + 420 * far)) ** 2) * np.exp(-far * 2.1) * (0.5 + 0.9 * ripple)
water += 9 * np.exp(-(across / 620) ** 2) * np.exp(-far * 1.6) * (0.6 + 0.6 * ripple) + 1.6
light = light * (1 - ground) + water * ground
light += 26 * np.exp(-((y - HORIZON - 1) / 1.3) ** 2) * np.exp(-(across / 420) ** 2)
sky_part *= 1 - ground

TONES = (0.85, 0.95, 1.13)              # a cool grey
rgb = np.stack([light * tone for tone in TONES], axis=2)
rgb *= smooth((H - y) / 90)[:, :, None] * 0.85 + 0.15
rgb += ((rng.random((H, W)) - 0.5) * (light > 0.6))[:, :, None]      # hides the steps of the gradients
# Owner, 2026-12-20: no valley and no light. Black, easing into a dark grey only towards the foot; the stars stay on
# top (below). The landscape above is still computed for sky_part, which keeps stars off the lower half.
STARS = 1.45
# Owner, 2026-12-21: very dark, with a subtle light only around the car (its picture sits about x 960, y 585):
# a low, wide pool of cold light on the floor, and a faint floor line fading out to the sides.
CAR_X, CAR_Y = 960, 600
pool = np.exp(-(((x - CAR_X) / 560) ** 2 + ((y - CAR_Y) / 150) ** 2) * 1.6)
floor = np.exp(-((y - 660) / 55) ** 2) * np.exp(-((x - CAR_X) / 900) ** 2) * 0.45
fade = np.clip(pool + floor, 0, 1)
LIGHT = (10, 15, 28)                # the brightest it gets, right under the car
rgb = np.stack([fade * tone for tone in LIGHT], axis=2)
rgb += ((rng.random((H, W)) - 0.5) * (fade > 0.02))[:, :, None]     # dither: no bands in the gradient


def save(pixels):
    return Image.fromarray(np.clip(np.rint(pixels), 0, 255).astype("uint8"))


(root / "assets").mkdir(exist_ok=True)
save(rgb).save(root / "assets/sky.webp", quality=88, method=6)


def alpha_webp(alpha):
    pixels = np.full((*alpha.shape, 4), 255, "uint8")
    pixels[..., 3] = np.clip(np.rint(alpha * 255), 0, 255)
    data = io.BytesIO()
    Image.fromarray(pixels, "RGBA").save(data, "WEBP", quality=60, alpha_quality=82, method=6)
    return data.getvalue()


def mask(selector, alpha):
    value = "url(data:image/webp;base64," + base64.b64encode(alpha_webp(alpha)).decode() + ")"
    return f"{selector}{{-webkit-mask-image:{value};mask-image:{value}}}\n"


# Stars: dense at the top, thinning out towards the horizon.
SH = 340
stars = np.zeros((SH, W))
sy = np.mgrid[0:SH, 0:W][0]
for size, count, peak in ((1, 720, 130), (2, 230, 205), (3, 46, 255)):
    layer = Image.new("L", (W * S, SH * S))
    draw = ImageDraw.Draw(layer)
    for _ in range(count):
        px, py = rng.uniform(6, W - 6), 56 + 280 * rng.beta(1.0, 1.7)
        radius, tone = size * 0.55 * S, int(peak * rng.uniform(0.35, 1))
        draw.ellipse((px * S - radius, py * S - radius, px * S + radius, py * S + radius), fill=tone)
    layer = layer.resize((W, SH), Image.LANCZOS)
    stars += np.asarray(layer, dtype=float)
    if size == 3:
        stars += np.asarray(layer.filter(ImageFilter.GaussianBlur(3)), dtype=float) * 1.4
# The wallpaper keeps its stars still, and none where the page leaves an opening for the car's own drawing.
still = np.zeros((H, W))
still[:SH] = stars * smooth((sy - 10) / 40) * smooth((SH - sy) / 120)
still *= sky_part * smooth((np.hypot((x - CX) / 262, (y - 540) / 290) - 1) / 0.15)
save(rgb + STARS * still[:, :, None]).save(root / "car-bg.png", optimize=True)

css = ""
# Over a map (.c-horizon): the lower line of the wings is the horizon. Nothing of the map shows inside the speed and
# power bars (owner, 2026-12-22); it starts at that line (foot() in src/rr-gauges.js) and lies below it from side to side, barely darker at the sides and behind the menu (owner, 2026-12-22; Impulse adds its own black sides) (the foot is .c-shade in rr.css). One picture, so no edge shows.
hy, hx = np.mgrid[0:360, 0:640].astype(float)
hy, hx = hy * 2 + 1, hx * 3 + 1.5
aside = np.abs(hx - CX)
foot = 240 + (446 - 240) * np.maximum(aside - 170, 0) / 720
# Below the turn-by-turn the sky lets go of the map slowly: the short fade of the wings was a black band there (owner,
# 2026-12-22). It widens only between the wings, so nothing of the map gets into them.
calm = 1 - smooth((aside - 200) / 330)
sky_above = 1 - smooth((hy - foot - 2) / (84 + 76 * calm))
borders = 0.15 * (1 - smooth(np.minimum(hx, W - hx) / 150))
menu = 0.5 * np.exp(-(((hx - 1505) / 340) ** 2 + ((hy - 505) / 180) ** 2) ** 1.25)      # wide and weak: no patch to be seen
# The car lights ESP there, in thin green.
for lx, ly, rx, ry in ((380, 490, 74, 58),):
    borders = 1 - (1 - borders) * (1 - 0.10 * np.exp(-((hx - lx) / rx) ** 2 - ((hy - ly) / ry) ** 2))
ground = 1 - (1 - sky_above) * (1 - borders)
full = 1 - (1 - ground) * (1 - menu)
# Card 0: the map runs on behind the car's card, with no hole and no dark band around it (owner, 2026-12-22). Both wings
# are lower and almost horizontal there (foot() in src/rr-gauges.js), so the sky ends higher; on the right it ends sooner
# below the line, for the car's card.
raised = 240 + 62 * np.maximum(aside - 170, 0) / 720
right = smooth((hx - 1200) / 220)
above = 1 - smooth((hy - raised + 6 * right - 2) / (84 + 76 * calm - 46 * right))
native = 1 - (1 - above) * (1 - borders)
# Black towards both edges of the panel (owner, 2026-12-22); on the right only outside the car's card (x 1417..1849).
edges = 0.94 * np.maximum(1 - smooth(hx / 330), 1 - smooth((W - hx) / 75))
native = 1 - (1 - native) * (1 - edges)
css += mask(".c-horizon.is-high", full) + mask(".c-horizon.is-low", native)
# A warning lies below the power line (owner, 2026-12-22): the sky above it is whole, and nothing is painted
# below it from x 1402 on.
css += mask(".is-warning .c-horizon.is-low", np.maximum(above, native * smooth((1402 - hx) / 60)))
(root / "assets/mist.css").write_text(css, "utf8", newline="\n")
