"""Checks the built package in Chrome with a stand-in for the bridge. Needs playwright. Run `npm run build` first."""
import json
import re
from pathlib import Path

from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
published = root.parents[2] / "Themes/v1.0/RR"
page_file = published / "app.html"
html = page_file.read_text("utf8")
manifest = (root / "theme.xml").read_text("utf8")

assert (published / "theme.xml").read_text("utf8") == manifest, "published manifest is stale"
assert (published / "car-bg.png").read_bytes() == (root / "car-bg.png").read_bytes(), "published wallpaper is stale"
for name in ("../assets/fonts.css", "../assets/mist.css", "rr-route.js", "../assets/light.js", "rr-stars.js", "rr-light.js", "rr-gauges.js", "rr-colors.js", "rr.js", "rr-menu.js", "rr-menu.css", "rr-route.css"):
    assert (root / "src" / name).read_text("utf8").strip() in html, f"package is stale: {name}"
assert "g20-demo" not in html and not re.search(r'(?:src|href)=["\']\.', html), "demo or external file in the package"
for block in re.findall(r"<configuration>.*?</configuration>", manifest, re.S):
    pictures = re.search(r"<optionImages>([^<]*)<", block)
    if pictures:        # one per option, or the app falls back to plain buttons
        files = [name.strip() for name in pictures[1].split(",")]
        assert len(files) == len(re.search(r"<options>([^<]*)<", block)[1].split(",")), files
        assert all((published / name).read_bytes() == (root / name).read_bytes() for name in files), f"stale: {files}"
names = re.findall(r'name: "([^"]+)", primary', (root / "src/rr-colors.js").read_text("utf8"))
assert ", ".join(names) in manifest, "colours differ from theme.xml"

# Where the car lights its own lamps (docs/architecture/display-system.md): x, y, width, height.
LAMPS = {
    "Auto Hold": (8, 423, 47, 33), "tyre": (340, 78, 41, 39), "left": (555, 23, 55, 52), "hazard": (619, 27, 47, 41),
    "READY": (248, 344, 81, 18), "ESP": (365, 472, 36, 37), "belt": (1269, 22, 34, 45), "right": (1316, 25, 54, 49),
    "brake": (1541, 82, 46, 35), "assist": (1762, 181, 32, 45), "EV": (1813, 218, 46, 26), "lights": (391, 52, 102, 46),
    "limit": (225, 475, 90, 90),
}
BRIDGE = """
window.calls = [];
window.Android = {
  getAvailableKeys: () => JSON.stringify(["app.navigation.directions", "app.navigation.radar", "car.basic.vehicle_speed"]),
  getPreference: (name, fallback) => name === "rrLight" ? "Aurora" : fallback,
};
["subscribe", "unsubscribe", "getCarData", "heartbeat", "savePreference", "updateCarData", "triggerSystemAction",
 "setAppDefaultDimensions"].forEach(name => { window.Android[name] = (...args) => { window.calls.push([name, ...args]); }; });
"""
# Every visible piece of text, as its own box.
TEXTS = """() => {
  const found = [], walker = document.createTreeWalker(document.getElementById("g20"), NodeFilter.SHOW_TEXT);
  while (walker.nextNode()) {
    const node = walker.currentNode, text = node.textContent.trim(), range = document.createRange();
    if (!text) continue;
    const style = getComputedStyle(node.parentElement);
    if (!node.parentElement.getClientRects().length) continue;
    range.selectNodeContents(node);
    const box = range.getBoundingClientRect();
    if (box.width && style.visibility !== "hidden") found.push([text, box.x, box.y, box.width, box.height, node.parentElement.closest("#g20-tbt") !== null]);
  }
  return found;
}"""
DATA = {
    "car.basic.vehicle_speed": 160, "car.basic.gear_status": 2, "car.ev_info.power_battery_voltage": 400,
    "car.ev_info.cur_charge_current": 200, "car.basic.engine_speed": 3200, "car.basic.remain_fuel_percentage": 100,
    "car.ev_info.cur_battery_power_percentage": 100, "car.ev_info.fuel_mode_remain_odometer": 1000,
    "car.ev_info.electric_mode_remain_odometer": 188, "car.basic.total_odometer": 188888, "car.basic.outside_temp": -18,
    "car.drive_setting.drive_mode": 0, "car.ev_setting.power_model_config": 0, "car.drive_setting.steering_wheel_assist_mode": 1,
    "car.ev_setting.energy_recovery_level": 0, "car.ev.setting.pedal_control_enable": 0, "car.drive_setting.esp_enable": 1,
    "car.hvac.fan_speed": 3, "car.hvac.driver_temperature": 22.5, "car.hvac.power_mode": 1, "car.hvac.auto_enable": 1,
}
ROUTE = json.dumps({"active": True, "turn": "TURN_RIGHT", "street": "Rua Mariz e Barros", "distance": "210 m", "distance_m": 210})
checked = 0

with sync_playwright() as playwright:
    browser = playwright.chromium.launch(channel="chrome")
    page = browser.new_page(viewport={"width": 1920, "height": 720})
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.add_init_script(BRIDGE)
    page.goto(page_file.as_uri())
    page.evaluate("data => Object.entries(data).forEach(([key, value]) => window.onDataChanged(key, value))", DATA)
    page.wait_for_selector("#c-gears .is-on")      # the page draws once per frame
    has = lambda name: page.evaluate("name => document.getElementById('g20').classList.contains(name)", name)

    def key(name):
        page.evaluate("name => window.onKeyEvent(name)", name)
        page.wait_for_timeout(70)

    assert page.evaluate("getComputedStyle(document.getElementById('g20')).getPropertyValue('--c-primary').trim()") == "#9179dc", "saved colour not restored"
    assert page.evaluate("document.querySelector('#c-gears .is-on').textContent") == "D"

    # Nothing readable under a lamp or in the corners that the steering wheel hides, in every layout.
    for card in (0, 1, 3):
        for map_on in (False, True):
            for route in (False, True):
                for warning in (False, True):
                    page.evaluate("""([card, map, route, warning, data]) => { window.onCardChanged(card); window.control('aaClusterInDash', map);
                        window.control('warningActive', warning); window.onDataChanged('app.navigation.directions', route ? data : '{"active":false}'); }""",
                                  [card, map_on, route, warning, ROUTE])
                    page.wait_for_timeout(750)
                    state = f"card {card} map {map_on} route {route} warning {warning}"
                    assert has("is-docked") == route, state
                    assert page.locator(".c-orb").is_visible() == (not route), state
                    for text, x, y, width, height, in_route in page.evaluate(TEXTS):
                        if in_route and not route:
                            continue
                        for lamp, (lx, ly, lw, lh) in LAMPS.items():
                            # Line boxes are taller than the glyphs: leave a fifth of the height out on each side.
                            assert x + width <= lx or lx + lw <= x or y + height * .8 <= ly or ly + lh <= y + height * .2, f"{state}: '{text}' under {lamp}"
                        side = min(x, 1920 - x - width)
                        assert side / 300 + (y + height * .2) / 150 >= 1, f"{state}: '{text}' behind the steering wheel"
                        if warning:
                            # The whole power scale stays, above y 310 (owner, 2026-12-22).
                            assert x + width <= 1402 or y > 650 or text.isdigit() and y + height * .8 < 310, f"{state}: '{text}' over the warning"
                        checked += 1

    page.evaluate("""() => { window.control('aaClusterInDash', false); window.control('warningActive', false);
        window.onDataChanged('app.navigation.directions', '{"active":false}'); window.onCardChanged(1);
        window.onDataChanged('car.ev_info.cur_charge_current', -75); }""")
    page.wait_for_timeout(900)
    # The colour of the light on the floor of the right wing, read from the set that shows.
    tone = """() => { const c = [...document.querySelectorAll('.c-light-power .c-still')].find(e => e.offsetParent !== null);
        const d = c.getContext('2d').getImageData(200, 176, 1, 1).data; return [d[0], d[1], d[2], d[3]]; }"""
    green = lambda pixel: pixel[3] > 100 and pixel[1] > pixel[0] + 20 and pixel[1] > pixel[2] + 10
    assert green(page.evaluate(tone)) and page.locator(".c-halo").is_visible(), "recovered power must be green"
    assert page.text_content(".c-wing-power .is-open .is-last") == "100" and page.text_content(".c-wing-speed .is-open .is-last") == "200"
    page.evaluate("window.onDataChanged('car.ev_info.cur_charge_current', 175)")
    page.wait_for_timeout(500)
    assert not green(page.evaluate(tone)), "used power must not be green"

    # The sky moves with the car, floats when parked, and rests only over a map with the car parked.
    sky = "document.getElementById('c-stars').toDataURL()"
    drawn = """(below) => { const c = document.getElementById("c-stars"); const d = c.getContext("2d").getImageData(0, below, 1920, 340 - below).data;
        let n = 0; for (let i = 3; i < d.length; i += 4) if (d[i] > 8) n++; return n; }"""
    def moves():
        before = page.evaluate(sky)
        page.wait_for_timeout(300)
        return page.evaluate(sky) != before
    assert moves(), "stars must drift while driving"
    page.evaluate("window.control('aaClusterInDash', true)")
    page.wait_for_timeout(100)
    assert moves() and page.evaluate(drawn, 0) > 300, "stars must fly over a map too"
    assert page.evaluate(drawn, 276) == 0, "no star on the map"
    orb = "document.querySelector('.c-orb-inner').style.transform"
    before = page.evaluate(orb)
    page.wait_for_timeout(200)
    assert page.evaluate(orb) == before, "the orb rests over a map"
    page.evaluate("window.control('aaClusterInDash', false)")
    page.wait_for_timeout(100)
    assert moves(), "stars must resume after a map"
    page.evaluate("window.onDataChanged('car.basic.vehicle_speed', 0)")
    page.wait_for_timeout(100)
    assert moves(), "parked, the stars float (owner, 2026-12-20)"
    page.evaluate("window.control('aaClusterInDash', true)")
    page.wait_for_timeout(1200)
    assert not moves(), "nothing moves over a map with the car parked"
    page.evaluate("window.control('aaClusterInDash', false)")

    # Notches: off unless chosen in the app.
    assert not has("has-notch") and not page.locator(".c-notch").is_visible()
    page.evaluate("window.onDataChanged('app.preferences.rrNotch', 'Ligado')")
    assert page.locator(".c-notch").is_visible()
    page.evaluate("window.onDataChanged('app.preferences.rrNotch', 'Desligado')")
    assert not page.locator(".c-notch").is_visible()

    # Turn-by-turn: every manoeuvre has an arrow, both sides differ, and nothing is made up for text alone.
    go = lambda data: page.evaluate("data => window.onDataChanged('app.navigation.directions', JSON.stringify(data))", {"active": True, **data})
    glyph = lambda: page.inner_html(".r-arrow")
    for turn in ("TURN", "SLIGHT", "SHARP", "KEEP", "FORK", "OFF_RAMP", "ON_RAMP", "MERGE", "U_TURN", "DESTINATION"):
        drawn_sides = []
        for side in ("LEFT", "RIGHT"):
            go({"turn": f"{turn}_{side}", "distance_m": 300})
            drawn_sides.append(glyph())
        assert "r-dart" in drawn_sides[0] and "NaN" not in "".join(drawn_sides) and drawn_sides[0] != drawn_sides[1], turn
    for degrees in (1, 90, 180, 270, 360, None, "x"):
        go({"turn": "ROUNDABOUT", "exit_number": 3, "turn_angle": degrees, "distance_m": 300})
        assert page.text_content(".r-exit") == "3" and "NaN" not in glyph()
    go({"turn": "TURN_LEFT", "street": "Rua A <b>", "distance": "1,2 km", "remaining_m": 86200, "remaining_s": 5400, "eta": "23:04",
        "lanes": [[{"s": 4, "h": True}], [{"s": 1}, {"s": 9}], [{"s": 77}], "bad"]})
    text = lambda name: page.text_content(name)
    assert (text(".r-distance b"), text(".r-distance i"), text(".r-street"), text(".r-trip b")) == ("1,2", "km", "Rua A <b>", "23:04")
    page.wait_for_timeout(300)
    assert not page.locator(".c-orb").is_visible(), "the round speed leaves on a route"
    page.evaluate("window.onDataChanged('app.preferences.rrRouteSpeed', 'Mostrar')")
    assert page.locator(".c-orb").is_visible(), "unless the driver wants it"
    page.evaluate("window.onDataChanged('app.preferences.rrRouteSpeed', 'Ocultar')")
    assert page.locator(".r-lane").count() == 3 and page.locator(".r-lane .is-on").count() == 1 and has("has-lanes")
    page.evaluate("window.onDataChanged('app.navigation.radar', '{\"active\":true,\"limit_kmh\":60,\"distance_m\":340,\"over\":true}')")
    assert text(".r-distance b") == "340" and has("is-speeding") and not has("has-lanes") and "radar" in glyph()
    page.evaluate("window.onDataChanged('app.navigation.radar', '{\"active\":false}')")
    assert text(".r-street") == "Rua A <b>" and has("has-lanes") and page.locator(".r-lane").count() == 3, "the route returns after a camera"
    go({"street": "Rua B", "distance": "150 m"})
    assert not page.locator(".r-arrow").is_visible() and text(".r-distance b") == "150"
    page.evaluate("window.onDataChanged('app.navigation.directions', '{\"active\":false}')")
    assert not has("has-route") and page.locator(".c-orb").is_visible()
    page.evaluate("window.onDataChanged('app.navigation.radar', JSON.stringify({active: true, distance_m: 340}))")
    page.wait_for_timeout(300)
    assert has("has-route") and page.locator(".c-orb").is_visible(), "a camera alone keeps the speed"
    page.evaluate("window.onDataChanged('app.navigation.radar', JSON.stringify({active: false}))")

    # One line at a time. The value waits for the car's answer.
    line = lambda: page.text_content("#g20-menu .r-lines:not([hidden]) .r-line[data-place='0']")
    calls = lambda: page.evaluate("window.calls")
    menu_text = page.text_content("#g20-menu")
    assert not re.search(r"kW|rpm|Pot|Viagem|Pneus", menu_text), "settings only"
    assert line() == "ConduçãoSport" or line() == "ConduçãoNormal", line()
    key("ENTER")
    assert ["updateCarData", "car.drive_setting.drive_mode", "2"] in calls() and line() == "ConduçãoNormal"
    page.evaluate("window.onDataChanged('car.drive_setting.drive_mode', 2)")
    page.wait_for_timeout(70)
    assert line() == "ConduçãoEco"
    key("DOWN")
    assert line() == "PropulsãoHEV"
    for name in ("UP", "UP"):
        key(name)
    assert line() == "LuzAurora", "the list goes round"
    key("ENTER")
    assert line() == "LuzRubi" and ["savePreference", "rrLight", "Rubi"] in calls()
    # Climate: OK opens the line, UP raises, BACK returns; closed, the same keys only move.
    page.evaluate("window.onCardChanged(3)")
    page.wait_for_timeout(70)
    while line()[:4] != "Temp":
        key("UP")
    before = len(calls())
    key("ENTER")
    assert page.locator(".r-other.is-above").text_content() == "23°" and page.locator(".r-other.is-below").text_content() == "22°"
    key("UP")
    assert ["updateCarData", "car.hvac.driver_temperature", "23.0"] in calls()[before:] and line() == "Temperatura22,5°"
    page.evaluate("window.onDataChanged('car.hvac.driver_temperature', 23)")
    page.wait_for_timeout(70)
    assert line() == "Temperatura23°"
    key("BACK")
    key("DOWN")
    assert line() == "Ventilação3"
    for name in ("ENTER", "DOWN"):
        key(name)
    assert ["updateCarData", "car.hvac.fan_speed", "2"] in calls()
    for name in ("BACK", "DOWN", "ENTER", "DOWN"):
        key(name)
    assert line() == "AutomáticoLigado" and ["updateCarData", "car.hvac.auto_enable", "0"] in calls()

    # The other dial: chosen in the app, it replaces the round one at once, and its hexagons move.
    shown = "[...document.querySelectorAll('.c-glass canvas')].filter(c => getComputedStyle(c).display !== 'none').map(c => c.className).join()"
    spiral = "[...document.querySelectorAll('.c-hex')].map(c => c.style.transform + c.style.opacity).join()"
    page.evaluate("window.onDataChanged('app.preferences.rrDial', 'Hexágono')")
    page.wait_for_timeout(300)
    assert page.evaluate(shown) == ",".join(["c-hex"] * 7), page.evaluate(shown)
    assert page.evaluate("[...document.querySelectorAll('.c-hex')].every(c => c.getContext('2d').getImageData(0, 0, 440, 440).data.some(v => v))")
    before = page.evaluate(spiral)
    page.wait_for_timeout(300)
    assert page.evaluate(spiral) != before, "the hexagons must move"
    page.evaluate("window.onDataChanged('app.preferences.rrDial', 'Redondo')")
    page.wait_for_timeout(300)
    assert page.evaluate(shown) == "c-orb-still,c-orb-smoke,c-orb-outer,c-orb-inner", page.evaluate(shown)

    # A wallpaper picked in Telas fills the space below the gauges; the theme's own picture changes nothing.
    wall = "(source) => { window.Android.getClusterBackdropSource = () => JSON.stringify(source); }"
    seen = """() => { const sky = getComputedStyle(document.querySelector('.c-sky-left')), edge = getComputedStyle(document.querySelector('.c-horizon.is-high'));
        return [sky.backgroundImage.includes('thumbnail.png'), sky.backgroundColor, edge.display]; }"""
    for source, wanted in (({"kind": "IMAGE", "url": (root / "thumbnail.png").as_uri()}, [True, "rgb(0, 0, 0)", "block"]),
                           ({"kind": "COLOR", "color": "#102030", "vignette": 40}, [False, "rgb(16, 32, 48)", "block"]),
                           ({"kind": "IMAGE", "url": "file:///themes/RR/car-bg.png"}, [False, "rgba(0, 0, 0, 0)", "none"])):
        page.evaluate(wall, source)
        page.evaluate("window.onDataChanged('app.preferences.customBackgroundValueD1', 'x')")
        page.wait_for_timeout(300)      # by the app's push, well before the slow question
        assert page.evaluate(seen) == wanted, f"wallpaper {source}: {page.evaluate(seen)}"

    page.evaluate("window.control('clusterEnabled', false)")
    assert page.evaluate("getComputedStyle(document.documentElement).opacity") == "0"
    page.evaluate("window.cleanup()")
    assert any(call[0] == "unsubscribe" for call in page.evaluate("window.calls"))
    assert not errors, errors
    browser.close()
print(f"RR: package, {checked} readings in 24 layouts, route, notches, menu, colours and cleanup passed.")
