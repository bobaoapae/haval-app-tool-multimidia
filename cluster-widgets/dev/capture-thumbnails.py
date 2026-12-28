"""Render the preview pictures (thumb-1..3.webp) that Telas cycles through on each theme card.

    python dev/capture-thumbnails.py [Theme ...]      needs: pip install playwright pillow, and Chrome

No web server: the browser's requests are answered from this folder. The new themes run on their own
browser demo; Default, Minimalist and Apex GT run as packaged, with sample data sent through the
same calls the app uses. Pictures go to both source/v1.0/<theme> and Themes/v1.0/<theme>
(Default also to the APK assets), 960x360 like the cards' own ratio.
"""
import asyncio, io, mimetypes, os, sys
from datetime import datetime
from urllib.parse import unquote, urlparse

from PIL import Image
from playwright.async_api import async_playwright

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
ORIGIN = "http://lab.localhost/"
SIZE = (960, 360)
for ext, kind in ((".js", "text/javascript"), (".mjs", "text/javascript"), (".webp", "image/webp"), (".woff2", "font/woff2")):
    mimetypes.add_type(kind, ext)

HELPERS = r"""(map) => {
  const send = (values) => { for (const k in values) window.onDataChanged(k, values[k]); };
  window.shot = {
    send,
    sample() {
      send({"car.basic.vehicle_speed":72,"car.basic.engine_speed":1800,"car.basic.total_odometer":18654,"car.basic.gear_status":2,
        "car.basic.outside_temp":24,"car.basic.inside_temp":22,"car.basic.remain_fuel_percentage":68,"car.ev_info.cur_battery_power_percentage":74,
        "car.ev_info.fuel_mode_remain_odometer":455,"car.ev_info.electric_mode_remain_odometer":84,"car.ev_info.power_battery_voltage":400,
        "car.ev_info.cur_charge_current":115,"car.basic.cur_journey_odometer":56.7,"car.basic.cur_journey_drivetime":92,
        "car.basic.cur_journey_avg_fuel_consume":5.9,"car.basic.avg_vehicle_speed_since_startup":42,"car.basic.accumulated_odometer":2584.6,
        "car.basic.accumulated_drivetime":2850,"car.basic.avg_fuel_consumption":7,"car.basic.vehicle_speed_since_reset":51,
        "car.drive_setting.drive_mode":0,"car.ev_setting.power_model_config":0,"car.drive_setting.steering_wheel_assist_mode":1,
        "car.ev_setting.energy_recovery_level":0,"car.ev.setting.pedal_control_enable":0,"car.drive_setting.esp_enable":1,
        "car.hvac.power_mode":1,"car.hvac.fan_speed":3,"car.hvac.driver_temperature":22.5,"car.hvac.cycle_mode":0,"car.hvac.auto_enable":1,
        "app.navigation.directions":JSON.stringify({active:false})});
      for (const [k, v] of [["outside_temp",24],["inside_temp",22],["odometer",18654],["clockTime","15:40"]]) window.control(k, v);
      this.back("#000");
    },
    back(css) {
      const s = document.createElement("style");
      s.textContent = `html{background:${css}!important}body{background:transparent!important}`;
      document.head.appendChild(s);
    },
    map() {
      this.back(`#20282f url("data:image/svg+xml,${encodeURIComponent(map)}") 0 0/1920px 720px`);
      window.control("aaClusterInDash", true);
      window.control("projectionCardOverlayAllowed", true);
      send({"app.navigation.directions":JSON.stringify({active:true,turn:"TURN_RIGHT",street:"Av. Central",distance:"210 m",
        distance_m:210,remaining_m:4800,remaining_s:840})});
    },
    demoMap() {
      const box = document.querySelector(".g20-demo-map");
      box.style.background = `#20282f url("data:image/svg+xml,${encodeURIComponent(map)}") 0 0/1920px 720px`;
    }
  };
}"""

DEMO = "source/v1.0/%s/index.html?noitems&%s"
APEX = "Themes/v1.0/ApexGT/app.html"
DEFAULT = "Themes/v1.0/Default/index.html"
MINIMALIST = "Themes/v1.0/minimalist/app.html"
WALL = "shot.back(\"url('car-bg.png') 0 0/1920px 720px\");"
# Per theme: what the driver sees first, the climate screen, the map. RR's climate screen is only
# a three-line list, so it also takes another light, speed and dial; Apex GT shows its second display there.
SHOTS = {
    "VectorGT": [(DEMO % ("VectorGT", "card=1&mode=normal&speed=77&kw=12"), ""),
                 (DEMO % ("VectorGT", "card=3&mode=sport&speed=100&kw=60"), ""),
                 (DEMO % ("VectorGT", "card=1&mode=eco&map=1&route=Faixas&speed=72&kw=12"), "")],
    "G20": [(DEMO % ("G20", "card=1&speed=72&kw=46"), ""),
            (DEMO % ("G20", "card=3&speed=72&kw=46&color=Azul%20Oceano"), ""),
            (DEMO % ("G20", "card=1&map=1&route=Faixas&speed=72&kw=46"), "shot.demoMap()")],
    "RR": [(DEMO % ("RR", "card=1&speed=96&kw=70&rrDial=Hex%C3%A1gono"), ""),
           (DEMO % ("RR", "card=3&speed=140&kw=90&color=Champanhe"), ""),
           (DEMO % ("RR", "card=1&map=1&route=Faixas&speed=80&kw=45"), "shot.demoMap()")],
    "ApexGT": [(APEX, "shot.sample();window.onCardChanged(1)"),
               (APEX, "shot.sample();window.onCardChanged(3);shot.send({'app.preferences.apexDisplayMode':'Vector','car.drive_setting.drive_mode':1})"),
               (APEX, "shot.sample();window.onCardChanged(1);shot.map()")],
    "Default": [(DEFAULT, "shot.sample();window.onCardChanged(1)"),
                (DEFAULT, "shot.sample();window.onCardChanged(3)"),
                (DEFAULT, "shot.sample();window.onCardChanged(1);shot.map()")],
    "minimalist": [(MINIMALIST, "shot.sample();%swindow.onCardChanged(1)" % WALL),
                   (MINIMALIST, "shot.sample();%swindow.onCardChanged(3)" % WALL),
                   (MINIMALIST, "shot.sample();window.onCardChanged(1);shot.map()")],
}


def outputs(theme):
    source = "default" if theme == "Default" else theme
    folders = [os.path.join(ROOT, "source", "v1.0", source), os.path.join(ROOT, "Themes", "v1.0", theme)]
    if theme == "Default":
        folders.append(os.path.join(ROOT, "..", "app", "src", "main", "assets", "Default"))
    return folders


async def serve(route):
    url = route.request.url
    path = os.path.join(ROOT, unquote(urlparse(url).path).lstrip("/"))
    if url.startswith(ORIGIN) and os.path.isfile(path):
        with open(path, "rb") as file:
            await route.fulfill(body=file.read(), content_type=mimetypes.guess_type(path)[0] or "application/octet-stream")
    else:
        await route.abort()


async def capture(browser, gate, theme, number, url, script, city):
    async with gate:
        context = await browser.new_context(viewport={"width": 1920, "height": 720})
        try:
            await context.route("**/*", serve)
            page = await context.new_page()
            errors = []
            page.on("pageerror", lambda error: errors.append(str(error)))
            await page.clock.set_fixed_time(datetime(2026, 1, 5, 15, 40))
            await page.goto(ORIGIN + url, timeout=10000)
            await page.wait_for_timeout(1000)
            await page.evaluate(HELPERS, city)
            if script:
                await page.evaluate("() => {" + script + "}")
            await page.wait_for_timeout(2000)
            png = await page.screenshot(clip=dict(x=0, y=0, width=1920, height=720), timeout=10000)
        finally:
            await context.close()
        if errors:
            raise RuntimeError(f"{theme} {number}: {errors[0]}")
        data = io.BytesIO()
        Image.open(io.BytesIO(png)).convert("RGB").resize(SIZE, Image.LANCZOS).save(data, "WEBP", quality=86, method=6)
        for folder in outputs(theme):
            with open(os.path.join(folder, f"thumb-{number}.webp"), "wb") as file:
                file.write(data.getvalue())
        print(f"{theme} thumb-{number}.webp {len(data.getvalue()) // 1024} KB")


async def city_map(browser):
    """VectorGT's drawn sample map, so no picture shows a real address."""
    context = await browser.new_context()
    await context.route("**/*", serve)
    page = await context.new_page()
    await page.goto(ORIGIN + DEMO % ("VectorGT", "map=1"), timeout=10000)
    svg = await page.evaluate("""() => {
      const atlas = document.querySelector('.vector-demo-atlas'), svg = atlas.querySelector('svg').cloneNode(true);
      const colours = getComputedStyle(atlas);
      svg.setAttribute('xmlns', 'http://www.w3.org/2000/svg');
      return new XMLSerializer().serializeToString(svg).replace(/var\\((--[a-z]+)\\)/g, (_, name) => colours.getPropertyValue(name).trim());
    }""")
    await context.close()
    return svg


async def main():
    themes = sys.argv[1:] or list(SHOTS)
    async with async_playwright() as playwright:
        browser = await playwright.chromium.launch(channel="chrome")
        city, gate = await city_map(browser), asyncio.Semaphore(6)
        results = await asyncio.gather(*(capture(browser, gate, theme, number, url, script, city)
            for theme in themes for number, (url, script) in enumerate(SHOTS[theme], 1)), return_exceptions=True)
        await browser.close()
    failed = [result for result in results if isinstance(result, BaseException)]
    for error in failed:
        print("FAILED", str(error)[:300])
    sys.exit(1 if failed else 0)


asyncio.run(main())
