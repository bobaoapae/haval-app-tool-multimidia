"""Render the example picture of every option (owner, 2026-12-22) from the theme itself.

opcao-*.webp (360 x 144) go to the settings in Telas (<optionImages> in theme.xml), and option-chips.webp, one row of
100 x 40 cells per setting, to the theme's own Configurações menu. Order of rows and cells: G20Colors in src/profiles.js.
Run from this folder after changing colours, wallpapers or bar animations: python bake-options.py
Needs Playwright, Pillow and Chrome. No server: the page's requests are answered from cluster-widgets.
"""
import mimetypes
import re
import unicodedata
from io import BytesIO
from pathlib import Path
from urllib.parse import unquote, urlparse

from PIL import Image, ImageDraw
from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parent
site = root.parents[2]
ORIGIN = "http://lab.localhost/"
for ext, kind in ((".js", "text/javascript"), (".webp", "image/webp"), (".woff2", "font/woff2")):
    mimetypes.add_type(kind, ext)
HIDE = """.g20-demo-panel,.g20-head,.g20-speed,#g20-menu,.g20-level,.g20-odometer,#speed-hint,.number,.regen-label,#vector-power,
#drive-reading,.card-position,.g20-demo-ready,.g20-demo-esp,.g20-demo-limit,.g20-demo-wheel{visibility:hidden!important}
*{animation-play-state:paused!important;transition:none!important}
#g20.speed-view .glass-flare{animation:none!important}"""
# The effects are quiet on the panel; a small still needs them stronger.
STRONG = """.flare-glow{opacity:0!important}
[data-bars="Reflexos"] .flare-ambient{animation:none!important;opacity:.6!important}
[data-bars="Listras"] .flare-ambient:not(.late){opacity:.45!important}
[data-bars="Brilho"] .flare-ambient:not(.late){animation:none!important;opacity:.85!important}
[data-bars="Pirâmides"] .flare-ambient:not(.late){opacity:.22!important}
.flare-band{animation:none!important;opacity:0!important}
[data-bars="Listras"] .flare-band:nth-of-type(n){opacity:0!important}
.flare-band[style*="--i: 1"],.flare-band[style*="--i:1"]{opacity:.9!important}
.flare-band[style*="--i: 2"],.flare-band[style*="--i:2"]{opacity:.5!important}"""


def slug(name):
    plain = unicodedata.normalize("NFD", name.lower()).encode("ascii", "ignore").decode()
    return re.sub(r"[^a-z0-9]+", "-", plain)


def answer(route):
    path = site / unquote(urlparse(route.request.url).path).lstrip("/")
    if path.is_file():
        route.fulfill(body=path.read_bytes(), content_type=mimetypes.guess_type(path.name)[0] or "application/octet-stream")
    else:
        route.fulfill(status=404, body="")


with sync_playwright() as pw:
    browser = pw.chromium.launch(channel="chrome")
    page = browser.new_page(viewport={"width": 1920, "height": 720})
    page.route(ORIGIN + "**", answer)
    page.goto(ORIGIN + "source/v1.0/VectorGT/index.html?noitems&mode=normal")
    page.wait_for_selector("#g20.speed-view", timeout=30000)
    page.wait_for_timeout(3000)
    # The power page as it is, with and without its facets. Telas only: the theme's own menu does not offer it.
    page.evaluate("window.onCardChanged(1)")
    page.wait_for_timeout(500)
    page.evaluate("window.onKeyEvent('UP'); window.onDataChanged('car.ev_info.cur_charge_current', 200)")
    for value in ("Ligada", "Desligada"):
        page.evaluate("value => window.control('vectorGTPowerAnimation', value)", value)
        page.wait_for_timeout(2500)
        image = Image.open(BytesIO(page.screenshot(clip={"x": 692, "y": 254, "width": 540, "height": 216}))).convert("RGB")
        image.resize((360, 144), Image.LANCZOS).save(root / f"opcao-potencia-{slug(value)}.webp", quality=88)
    page.reload()
    page.wait_for_selector("#g20.speed-view", timeout=30000)
    page.wait_for_timeout(3000)
    page.add_style_tag(content=HIDE)
    names = page.evaluate("({cor: G20Colors.PALETTES.map(p => p.name), fundo: G20Colors.WALLPAPERS, barras: G20Colors.SHEETS, animacao: G20Colors.BARS, internas: G20Colors.INNER, velocidade: G20Colors.SPEED_BARS})")

    def shot(box, **values):
        base = {"vectorGTProfile": "Adaptativo", "vectorGTWallpaper": "Gradiente", "vectorGTSheets": "Dourado", "vectorGTBars": "Brilho", "vectorGTHideInnerBars": "false", "vectorGTSpeedBars": "2 barras"}
        page.evaluate("values => { for (const key in values) window.control(key, values[key]); }", {**base, **values})
        page.wait_for_timeout(700)
        x, y, width = box
        return Image.open(BytesIO(page.screenshot(clip={"x": x, "y": y, "width": width, "height": width * .4}))).convert("RGB")

    def drive(mode):
        page.evaluate("mode => window.onDataChanged('car.drive_setting.drive_mode', mode)", mode)

    WING, BARS, GLASS = (0, 128, 900), (225, 318, 500), (372, 420, 150)
    pictures = {"cor": [], "fundo": [], "barras": [], "animacao": [], "internas": [], "velocidade": []}
    # Adaptativo: Normal, Sport and Eco side by side, cut along the slope of the bars.
    adaptive = Image.new("RGB", (360, 144))
    for part, mode in enumerate((0, 1, 2)):
        drive(mode)
        page.evaluate("amps => window.onDataChanged('car.ev_info.cur_charge_current', amps)", 10 if mode == 2 else 115)   # calm Eco is green
        image = shot(BARS).resize((360, 144), Image.LANCZOS)
        mask = Image.new("L", (360, 144), 0)
        left, right = 120 * part + (0 if part else -100), 120 * part + (120 if part < 2 else 260)
        ImageDraw.Draw(mask).polygon([(left - 46, 0), (right - 46, 0), (right + 46, 144), (left + 46, 144)], fill=255)
        moved = Image.new("RGB", (360, 144))
        moved.paste(image, (120 * part - 22, 0))              # its outer bar starts where the part starts
        adaptive.paste(moved, (0, 0), mask)
    drive(0)
    page.evaluate("window.onDataChanged('car.ev_info.cur_charge_current', 115)")
    pictures["cor"] = [adaptive] + [shot(WING, vectorGTProfile=name) for name in names["cor"][1:]]
    for name in names["fundo"]:
        file = page.evaluate("name => G20Colors.backgroundFile(name, 'NORMAL')", name)
        wall = Image.open(root / file).convert("RGB").crop((60, 0, 1860, 720))
        pictures["fundo"].append(wall.point(lambda v: round(255 * (v / 255) ** .62)))   # dark on purpose; a small still has to show the shape
    pictures["barras"] = [shot(BARS, vectorGTSheets=name) for name in names["barras"][:-1]]
    # Personalizada: the bars in a run of hues, for any colour.
    hues = Image.new("RGB", (360, 144))
    for part, color in enumerate(("#E5383B", "#FFD23F", "#3DDC84", "#4A7DFF", "#9B5CFF")):
        image = shot(BARS, vectorGTSheets="Personalizada", vectorGTCustomSheet=color).resize((360, 144), Image.LANCZOS)
        hues.paste(image.crop((72 * part, 0, 72 * part + 72, 144)), (72 * part, 0))
    pictures["barras"].append(hues)
    pictures["internas"] = [shot(BARS, vectorGTHideInnerBars=value) for value in ("false", "true")]
    pictures["velocidade"] = [shot(BARS, vectorGTSpeedBars=name) for name in names["velocidade"]]
    page.add_style_tag(content=STRONG)
    pictures["animacao"] = [shot(GLASS, vectorGTBars=name) for name in names["animacao"]]
    browser.close()

chips = Image.new("RGB", (100 * max(map(len, pictures.values())), 40 * len(pictures)))
for row, (group, images) in enumerate(pictures.items()):
    for column, image in enumerate(images):
        if group != "internas":   # an on/off switch in Telas
            image.resize((360, 144), Image.LANCZOS).save(root / f"opcao-{group}-{slug(names[group][column])}.webp", quality=88)
        chips.paste(image.resize((100, 40), Image.LANCZOS), (100 * column, 40 * row))
chips.save(root / "option-chips.webp", quality=90)
print(chips.size, (root / "option-chips.webp").stat().st_size)
