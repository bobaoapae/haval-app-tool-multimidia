"""Draws car-bg.png, the cluster wallpaper. Needs numpy and Pillow.

Impulse paints it under the car's own graphics, and again over them in the places its
standard mask covers, so both always match and no bar shows. It is black below the dials
and the bottom readings: the page's side fades end on the same black.

The picture: a dark floor running to a horizon behind the car's own car and lanes, held
between two angled panels that answer the dials.
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

W, H, S = 1920, 720, 3
y, x = np.mgrid[0:H, 0:W].astype(float)
across = np.abs(x - W / 2)
HORIZON = 268


def smooth(value):
    value = np.clip(value, 0, 1)
    return value * value * (3 - 2 * value)


def drawn(paint, blur=0):
    """Both halves of a shape, as 0..1. Coordinates are for the left half."""
    image = Image.new("L", (W * S, H * S))
    paint(ImageDraw.Draw(image))
    image = image.resize((W, H), Image.LANCZOS)
    if blur:
        image = image.filter(ImageFilter.GaussianBlur(blur))
    half = np.asarray(image, dtype=float) / 255
    return np.maximum(half, half[:, ::-1])


def points(*pairs):
    return [(px * S, py * S) for px, py in pairs]


# Floor: lines to one vanishing point and cross lines that close up towards the horizon.
def lanes(draw):
    for step in range(-14, 15):
        draw.line(points((960 + step * 9, HORIZON), (960 + step * 150, H)), fill=255, width=S)


def rungs(draw):
    for step in range(1, 12):
        level = HORIZON + (H - HORIZON) / (1 + (11 - step) * 0.42) ** 1.25
        draw.line(points((0, level), (W, level)), fill=255, width=S)


below = smooth((y - HORIZON) / 190)
floor = (drawn(lanes) * 17 + drawn(rungs) * 12) * below
floor += np.exp(-(across / 300) ** 2 - ((y - 560) / 130) ** 2) * 30 * (y > HORIZON)
sky = np.exp(-(across / 260) ** 2 - ((y - HORIZON) / 46) ** 2) * np.where(y > HORIZON, 0.55, 1) * 34
line = np.exp(-((y - HORIZON) / 1.1) ** 2) * np.exp(-(across / 170) ** 2) * 62

# Panels: three planes each side, every edge catching a little light.
EDGES = [((738, 78), (842, 330), (748, 664)), ((700, 78), (796, 330), (704, 664)), ((662, 78), (750, 330), (660, 664))]
panels = np.zeros((H, W))
for level, edge in zip((11, 17, 23), EDGES):
    shape = points((0, 78), *edge, (0, 664))
    plane = drawn(lambda draw: draw.polygon(shape, fill=255))
    panels = panels * (1 - plane) + plane * level * (0.55 + 0.45 * np.exp(-((y - 330) / 190) ** 2))
    shine = drawn(lambda draw: draw.line(points(*edge), fill=255, width=2 * S, joint="curve"))
    panels += shine * 46 * np.exp(-((y - 330) / 170) ** 2)
    shadow = drawn(lambda draw: draw.line(points(*[(px + 9, py) for px, py in edge]), fill=255, width=12 * S, joint="curve"), 6)
    floor, sky, line = (part * (1 - 0.5 * shadow) for part in (floor, sky, line))
covered = drawn(lambda draw: draw.polygon(points((0, 78), *EDGES[0], (0, 664)), fill=255))

light = (floor + sky + line) * (1 - covered) + panels
light *= (1 - smooth((across - 250) / 170)) * smooth((y - 62) / 70) * smooth((H - 50 - y) / 110)
noise = np.random.default_rng(20).random((H, W)) - 0.5   # hides the steps of a dark gradient
noise = np.where(light > 0.4, noise, 0)
rgb = np.stack([light * tone + noise for tone in (0.80, 0.92, 1.12)], axis=2)
Image.fromarray(np.clip(np.rint(rgb), 0, 255).astype("uint8")).save(Path(__file__).resolve().parents[1] / "car-bg.png", optimize=True)
