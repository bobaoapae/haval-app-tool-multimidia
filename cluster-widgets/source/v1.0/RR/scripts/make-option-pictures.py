"""Pictures for the options "Velocímetro" and "Luz" in Telas (<optionImages> in theme.xml), taken from the theme itself.

    python scripts/make-option-pictures.py      needs: pip install playwright pillow numpy, and Chrome

Run it again when the dials or the colours change, then `npm run build`. 360x144, on a see-through ground: the app draws
them on its own dark tile.
"""
import io
from pathlib import Path

import numpy as np
from PIL import Image
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[1]
PAGE = (ROOT / "index.html").as_uri() + "?noitems&noback&card=1&speed=78&kw="
DIAL = (535, 52, 850, 340)          # the whole dial with the start of both gauges
LIGHT = (1140, 150, 700, 280)        # the light of the right gauge
SHOTS = [("dial-redondo", DIAL, "Luar", "Redondo"), ("dial-hexagono", DIAL, "Luar", "Hexágono")] + [
    (f"luz-{name.lower()}", LIGHT, name, "Redondo") for name in ("Luar", "Champanhe", "Aurora", "Rubi")]


def see_through(picture, sides):
    """Light on black becomes light on nothing, and the cut edges fade out."""
    light = np.asarray(picture.convert("RGB")).astype(float)
    light = np.clip(light - 7, 0, None) * 255 / 248
    alpha = light.max(2)
    colour = np.where(alpha[..., None] > 0, light * 255 / np.maximum(alpha, 1)[..., None], 0)
    across = np.arange(alpha.shape[1]) + .5
    fade = np.clip(np.minimum(across, alpha.shape[1] - across) / sides, 0, 1)
    return Image.fromarray(np.dstack([colour, alpha * fade * fade * (3 - 2 * fade)]).round().astype("uint8"), "RGBA")


with sync_playwright() as playwright:
    browser = playwright.chromium.launch(channel="chrome")
    for name, (x, y, width, height), light, dial in SHOTS:
        page = browser.new_page(viewport={"width": 1920, "height": 720})
        page.goto(PAGE + ("125" if name.startswith("luz") else "62"))
        page.evaluate("([light, dial]) => { window.onDataChanged('app.preferences.rrLight', light); window.onDataChanged('app.preferences.rrDial', dial); }", [light, dial])
        if name.startswith("luz"):
            page.add_style_tag(content=".c-orb,#c-top,#g20-menu,.c-scale,#c-stars{display:none!important}")
        page.wait_for_timeout(3500)
        shot = Image.open(io.BytesIO(page.screenshot(clip={"x": x, "y": y, "width": width, "height": height})))
        page.close()
        picture = see_through(shot, 90).resize((360, 144), Image.LANCZOS)
        picture.save(ROOT / f"{name}.webp", "WEBP", quality=88, method=6)
        print(name, (ROOT / f"{name}.webp").stat().st_size)
    browser.close()
