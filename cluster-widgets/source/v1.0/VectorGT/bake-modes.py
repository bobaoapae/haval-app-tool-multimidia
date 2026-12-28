"""Render the VectorGT Sport and Eco blends once, behind the OEM instruments on D1."""
import sys
from io import BytesIO
from pathlib import Path

from PIL import Image
from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parent
with sync_playwright() as pw:
    browser = pw.chromium.launch(channel="chrome")
    page = browser.new_page(viewport={"width": 1920, "height": 720})
    page.goto((root / "src/vector.css").as_uri())
    page.set_content("""
        <link rel="stylesheet" href="vector.css">
        <style>
            body { margin: 0 }
            /* The footer belongs to the live overlay, never to D1. */
            #g20::after { display: none }
            #g20 .vector-wall {
                left: 0!important; top: 0!important; width: 1920px!important;
                height: 720px!important; background-position: center top!important;
                -webkit-mask-image: none!important; mask-image: none!important;
            }
        </style>
        <main id="g20" data-look="SPORT"><div class="vector-wall"></div></main>
    """)
    for mode in ("SPORT", "ECO"):
        page.locator("#g20").evaluate("(el, mode) => el.dataset.look = mode", mode)
        for name in (sys.argv[1:] or ("Gradiente", "Prisma", "Fluxo", "Matriz")):
            page.evaluate("""async name => {
                document.querySelector("#g20").dataset.wall = name;
                const image = new Image();
                image.src = getComputedStyle(document.querySelector(".vector-wall")).backgroundImage.slice(5,-2);
                await image.decode();
            }""", name)
            image = Image.open(BytesIO(page.screenshot()))
            r, g, b = image.getpixel((960, 575))
            assert (r > b if mode == "SPORT" else g > b)
            image.save(root / (mode.lower() + "-" + name.lower() + ".webp"), quality=95)
    browser.close()
