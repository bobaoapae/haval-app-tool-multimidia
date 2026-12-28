"""Smoke test the exact offline OTA package using Chrome and a minimal host."""
from pathlib import Path
from xml.etree import ElementTree

from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parent
package = root.parents[2] / "Themes/v1.0/VectorGT"
for asset in ("theme.xml", "thumbnail.png", "car-bg.png", "prisma.webp", "fluxo.webp", "matriz.webp", "dark-diamonds.webp",
              "sport-gradiente.webp", "sport-prisma.webp", "sport-fluxo.webp", "sport-matriz.webp",
              "eco-gradiente.webp", "eco-prisma.webp", "eco-fluxo.webp", "eco-matriz.webp"):
    assert (root / asset).read_bytes() == (package / asset).read_bytes()
assert (root / "dist/app.html").read_bytes() == (package / "app.html").read_bytes()
profiles = ElementTree.parse(package / "theme.xml").findtext(".//options").split(", ")

with sync_playwright() as pw:
    browser = pw.chromium.launch(channel="chrome")
    page = browser.new_page(viewport={"width": 1920, "height": 720}, offline=True)
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.add_init_script("""
        window.Android = {
            setAppDefaultDimensions: (...args) => { window.projectedBounds = args; },
            getAvailableKeys: () => '["car.basic.vehicle_speed","car.basic.inside_temp","app.phone.caller_photo","app.phone.can_hangup","app.media.artwork"]',
            getPreference: (key, fallback) => fallback,
            savePreference: (key, value) => { window.saved = [key, value]; },
            setThemeBackground: path => { window.wallPath = path; window.wallWrites = (window.wallWrites || 0) + 1; },
            subscribe: keys => { window.subscribed = JSON.parse(keys); },
            unsubscribe: keys => { window.unsubscribed = JSON.parse(keys); }
        };
    """)
    page.goto((package / "app.html").as_uri())
    run = page.evaluate

    def frame():
        run("new Promise(done => requestAnimationFrame(() => requestAnimationFrame(() => done(true))))")

    frame()
    rect = ElementTree.parse(package / "theme.xml").find("AppDefaultPosition")
    bounds = [int(rect.findtext(k)) for k in ("x","y","width","height")]
    assert run("projectedBounds") == bounds == [240,90,1440,540]
    assert ElementTree.parse(package / "theme.xml").find("TurnByTurn").get("owner") == "theme"
    assert not errors, errors
    run("document.fonts.ready")
    assert run("document.fonts.check('140px Vector')")
    assert run("""() => {
        const reserved = [[238,315,342,375],[225,475,315,565],[330,445,430,545]];
        return [...document.querySelectorAll('.velocity .number,.velocity .tick,.g20-speed strong')]
            .every(node => {
                const r = node.getBoundingClientRect();
                return reserved.every(([x,y,x2,y2]) =>
                    r.right < x || r.left > x2 || r.bottom < y || r.top > y2);
            });
    }""")
    # A diagonal blade can pass beside an OEM sign inside its bounding rectangle.
    # Sample the actual SVG fill at each pixel along the reserved perimeter.
    assert run("""() => {
        const panes = [...document.querySelectorAll('.velocity .sliding-pane path:first-child,.velocity .track,.velocity .meter')];
        if (panes.length !== 4 || new Set(panes.map(p => p.getAttribute('d'))).size !== 4) return false;
        // The gauges are mirrored. Use local coordinates for both sides.
        panes.push(document.querySelector('.velocity .rim'));
        const point = panes[0].ownerSVGElement.createSVGPoint();
        for (const [x,y,w,h,behindGlass] of [[238,315,104,60,true],[225,475,90,90,true],[330,445,100,100,true],
                [0,396,62,78], [330,50,163,78], [116,164,53,62], [0,245,68,60]]) {
            for (let row = y; row <= y+h; row++) {
                point.y = row;
                for (let col = x; col <= x+w; col += row === y || row === y+h ? 1 : w) {
                    point.x = col;
                    // Only the translucent glass may pass behind READY, the fixed sign and ESP.
                    if (panes.some(p => !(behindGlass && p.matches('.sliding-pane path')) &&
                        p.isPointInFill(point))) return false;
                }
            }
        }
        return true;
    }""")
    # The pump and plug must clear the amber lamp, including its lower margin.
    for icon in page.locator(".side-gauge g").all():
        assert icon.bounding_box()["y"] >= 480
    assert run("""async () => {
        await document.fonts.ready;
        const labels = document.querySelectorAll(".number,.g20-level b");
        return labels.length > 2 && [...labels].every(el =>
            getComputedStyle(el).fontFamily.startsWith("VectorDigits"));
    }""")
    # Measure the lower slope on the actual paths, including the inactive modes.
    assert run("""() => {
        const paths = document.querySelectorAll('.velocity .track,.velocity .meter');
        return [...paths].every(p => {
            const a = p.getPointAtLength(1), b = p.getPointAtLength(60);
            return Math.abs((b.x-a.x)/(b.y-a.y) - 128/275) < .002;
        });
    }""")
    # The light clips must use the same outlines as the two visible panes.
    assert run("""() => ['near', 'far'].every((name,i) => {
        const shape = document.querySelectorAll('.velocity .sliding-pane path:first-child')[i];
        return shape.getAttribute('d') === document.querySelector('#'+name+'-window path').getAttribute('d')
            && shape.getBBox().y + shape.getBBox().height === (i ? 661 : 639);
    })""")
    assert "app.preferences.vectorGTProfile" in run("subscribed")
    assert "app.preferences.vectorGTWallpaper" in run("subscribed")
    assert run("G20Colors.WALLPAPERS") == ElementTree.parse(package / "theme.xml").findtext(
        ".//configuration[stateVariable='vectorGTWallpaper']/options").split(", ")
    assert "app.preferences.vectorGTOdometer" in run("subscribed")
    assert "app.preferences.vectorGTPowerAnimation" in run("subscribed")
    for value, off in (("Desligada", True), ("unexpected", True), ("Ligada", False), ("false", True), ("true", False)):
        run(f"onDataChanged('app.preferences.vectorGTPowerAnimation', '{value}')")
        assert run("document.querySelector('#g20').classList.contains('no-facets')") == off
    clock = page.locator("#g20-clock")
    odometer = page.locator(".g20-odometer")

    def check_notch(show_km):
        assert odometer.is_visible() == show_km
        assert clock.is_visible()
        field = odometer if show_km else clock
        box = field.bounding_box()
        assert box["x"] + box["width"] / 2 == 960
        assert 640 <= box["y"] and box["y"] + box["height"] <= 720
        if show_km:
            assert clock.bounding_box()["x"] < 600

    check_notch(False)  # No telemetry yet.
    assert "car.basic.inside_temp" in run("subscribed")
    run("control('vectorGTClock','12h')")
    for raw, display, period in [("00:03", "12:03", "AM"), ("12:15", "12:15", "PM"), ("21:42", "9:42", "PM")]:
        clock.evaluate("(e,t) => e.textContent=t", raw)
        assert clock.text_content() == display and clock.get_attribute("data-period") == period
    run("onDataChanged('app.preferences.vectorGTClock','24h')")
    assert clock.text_content() == "21:42" and clock.get_attribute("data-period") is None
    assert "app.weather.current" in run("subscribed")
    icon = "document.getElementById('vector-ambient').innerHTML"
    mountains, drawn = run(icon), set()
    for sky in ("clear", "clear_night", "cloud", "fog", "rain", "storm"):
        run(f"onDataChanged('app.weather.current','{sky}')")
        drawn.add(run(icon))
    assert len(drawn) == 6 and mountains not in drawn
    for sky in ("snow", "constructor", ""):
        run("onDataChanged('app.weather.current','clear')")
        run(f"onDataChanged('app.weather.current','{sky}')")
        assert run(icon) == mountains
    run("control('vectorGTTemperatures','Interna e externa');onDataChanged('car.basic.inside_temp',22)")
    frame()
    assert page.locator("#vector-temperatures svg + span").count() == 2
    assert page.locator("#g20-outside").bounding_box()["x"] < page.locator("#vector-inside").bounding_box()["x"]
    assert page.locator("#vector-inside").inner_text().startswith("22")
    run("onDataChanged('app.preferences.vectorGTTemperatures','Externa')")
    frame()
    assert page.locator("#vector-cabin").is_hidden()
    run("onDataChanged('car.basic.total_odometer', 0)")
    frame()
    check_notch(True)
    run("onDataChanged('app.preferences.vectorGTOdometer', 'false')")
    frame()
    check_notch(False)
    run("control('enableOdometer', false); onDataChanged('app.preferences.vectorGTOdometer', true)")
    frame()
    check_notch(False)
    run("control('enableOdometer', true); onDataChanged('car.basic.total_odometer', 999999)")
    frame()
    check_notch(True)
    assert page.locator("#g20-odometer").inner_text() == "999999"
    for selector in ["#g20-mode", "#g20-propulsion"]:
        box = page.locator(selector).bounding_box()
        assert box["y"] >= 665 and box["y"] + box["height"] <= 720
        assert 560 <= box["x"] and box["x"] + box["width"] <= 1360
    assert "car.basic.vehicle_speed" in run("subscribed")
    assert page.locator("#g20-speed").inner_text() == "--"
    def nav(data):
        run("d => onDataChanged('app.navigation.directions',JSON.stringify(d))", data)
    def radar(data):
        run("d => onDataChanged('app.navigation.radar',JSON.stringify(d))", data)
    route = page.locator("#g20-tbt")
    nav(dict(active=True, turn="TURN_LEFT", street="Av. Brasil", distance="210 m"))
    page.wait_for_timeout(550)
    assert run("""() => getComputedStyle(document.querySelector('.sill')).clipPath.includes('lane-window')""")
    assert odometer.bounding_box()["y"] >= 670
    assert page.locator(".odo-notch").bounding_box()["y"] >= 669
    assert "champagne" in page.locator(".odo-notch").evaluate("e => getComputedStyle(e).fill")
    assert page.locator(".footer-backing:visible").count() == 1
    notch = route.locator(".route-notch")
    assert notch.bounding_box()["width"] == route.bounding_box()["width"]
    assert "linear-gradient" in notch.evaluate("el => getComputedStyle(el).backgroundImage")
    assert route.bounding_box()["width"] == 760
    assert route.locator(".dashboard-tbt-metric svg").count() == 3
    assert notch.evaluate("el => getComputedStyle(el).clipPath.startsWith('path(')")
    assert route.is_visible() and route.locator(".vector-turn g").get_attribute("transform")
    assert route.bounding_box()["y"] >= 64 and route.bounding_box()["y"] + route.bounding_box()["height"] < 195
    nav(dict(active=True, turn="KEEP_RIGHT", lanes=[[dict(s=1,h=True)],[dict(s=5,h=False)]]))
    assert route.locator(".dashboard-tbt-lane").count() == 2
    assert route.locator(".dashboard-tbt-lanes").bounding_box()["y"] >= 185
    assert route.locator(".vector-turn g").get_attribute("transform") is None
    nav(dict(active=True, turn="ROUNDABOUT", turn_angle=90, exit_number=2))
    assert route.locator(".dashboard-tbt-exit").inner_text() == "2"
    nav(dict(active=True, street="Sem manobra", distance="300 m"))
    assert route.locator(".dashboard-tbt-glyph").is_hidden()
    radar(dict(active=True, limit_kmh=60, distance_m=120, over=True))
    assert route.locator(".dashboard-tbt-radar-sign").is_visible()
    radar(dict(active=False))
    assert route.locator(".dashboard-tbt-glyph").is_hidden()
    nav(dict(active=False))
    page.wait_for_timeout(350)
    assert route.is_hidden()
    assert page.locator("#g20-menu").is_hidden()
    assert page.locator(".power .side-gauge").is_visible()
    assert page.locator(".velocity .side-gauge").is_visible()
    assert page.locator(".g20-lens").is_visible()
    assert page.locator(".power .rim").is_hidden()
    assert page.locator(".single-rail").is_visible()
    page.wait_for_function("""() => ['.rail-pane', '.rail-light'].every(selector =>
        getComputedStyle(document.querySelector(selector)).clipPath.startsWith('inset(0%'))""", timeout=1600)
    assert run("getComputedStyle(document.querySelector('.single-rail')).transform") == "matrix(1, 0, 0, 1, 78, 0)"
    def check_lateral_speed():
        for selector in [".g20-speed strong", ".g20-speed > span"]:
            box = page.locator(selector).bounding_box()
            assert abs(box["x"] + box["width"] / 2 - 585) < 2
            assert box["x"] + box["width"] < 720, (selector, box)
    check_lateral_speed()
    assert page.locator(".rail-trim").evaluate("e => getComputedStyle(e).opacity") == "1"
    assert page.locator(".velocity .wing").is_hidden()
    assert page.locator(".power .live").is_hidden()
    assert page.locator(".power .number").first.is_hidden()
    assert page.locator("#vector-power").is_visible()
    assert run("G20Colors.PALETTES.map(p => p.name)") == profiles
    run("""() => {
        onCardChanged(1);
        onDataChanged("car.basic.vehicle_speed", 111);
        onDataChanged("car.ev_info.power_battery_voltage", 400);
        onDataChanged("car.ev_info.cur_charge_current", -60);
        onDataChanged("car.drive_setting.drive_mode", 2);
    }""")
    frame()
    assert page.locator("#g20.speed-view").count() == 1
    assert page.locator(".vector-docked").text_content() == "01Velocidade"
    assert page.locator(".odo-notch").bounding_box()["height"] == 46
    assert page.locator(".blade-stack .sliding-pane:visible").count() == 4
    assert run("""() => {
        const delay = selector => getComputedStyle(document.querySelector(selector)).animationDelay;
        const panes = [...document.querySelectorAll('.sliding-pane')];
        return panes.length === 4 && panes.every(e => e.getAnimations().some(a =>
            a.animationName === 'pane-enter' && a.playState === 'running')) &&
            delay('.first-glass .sliding-pane') === '0.46s' &&
            delay('.second-glass .sliding-pane') === '0.82s' &&
            [...document.querySelectorAll('.glass-flare')].every(wing =>
                getComputedStyle(wing).clipPath.includes('#blade-window') &&
                [...wing.children].filter(cell => cell.offsetHeight).length === 16);
    }""")
    def right_footer():
        return run("""() => ['.power .dial-frame .gold-trim', '#vector-temperatures',
            '.g20-level-battery b', '.g20-level-battery span', '#g20-propulsion'].map(selector => {
                const box = document.querySelector(selector).getBoundingClientRect();
                return [box.x, box.y, box.width, box.height];
            })""")
    # Let the preceding lateral-to-normal card transition finish first.
    page.wait_for_function("""() => ['.power .wing', '#vector-temperatures'].every(selector =>
        !document.querySelector(selector).getAnimations().some(a => a.playState === 'running'))""")
    # Exercise wallpaper warnings in the centred wallpaper variant.
    assert page.locator("#g20.speed-clear").count() == 1
    for _ in range(2):
        page.wait_for_timeout(80)
        run("onKeyEvent('ENTER')")
        frame()
    resting_footer = right_footer()
    run("control('warningActive',true)")
    frame()
    assert page.locator("#g20.speed-view .vector-wall").is_visible()
    run("control('clusterBackground',true)")
    frame()
    assert run("window.wallPath") == "eco-gradiente.webp"
    assert page.locator(".g20-cover:visible,.g20-lens:visible").count() == 0
    run("control('clusterBackground',false)")
    frame()
    assert page.locator(".g20-cover:visible").count() == 3
    assert run("""() => {
        const wall = document.querySelector('.vector-wall');
        const style = getComputedStyle(wall);
        return style.clipPath === 'none' && style.maskImage.includes('1162px') &&
            wall.offsetLeft + 1162 === 1402 && wall.offsetTop + wall.offsetHeight >= 674;
    }""")
    assert page.locator(".velocity .wing").is_visible()
    assert page.locator(".power .dial-frame .gold-trim").is_visible()
    # The whole scale stays beside a warning on card 1.
    assert page.locator(".power .scale-track .number").evaluate_all("e => e.length === 5 && e.every(n => getComputedStyle(n).opacity === '1')")
    assert page.locator(".power .scale-track").evaluate("e => getComputedStyle(e).maskImage === 'none'")
    assert "champagne" in page.locator(".odo-notch").evaluate("e => getComputedStyle(e).fill")
    assert page.locator(".power .dial-body").evaluate("e => getComputedStyle(e).clipPath.includes('alert-window')")
    assert page.locator(".power .wing").evaluate("e => getComputedStyle(e).clipPath === 'none'")
    assert page.locator(".power .rim").is_visible()
    assert page.locator(".power .rim").get_attribute("d") == page.locator(".velocity .rim").get_attribute("d")
    assert page.locator(".power .dial-body").evaluate("e => getComputedStyle(e).transitionDuration") == "1s"
    page.wait_for_function("getComputedStyle(document.querySelector('.power .dial-body')).opacity === '0'")
    assert resting_footer == right_footer()
    assert page.locator(".power .retract").first.evaluate("e => new DOMMatrix(getComputedStyle(e).transform).m41") == -226
    run("control('warningActive',false)")
    frame()
    assert run("document.querySelector('.power .dial-body').getAnimations().some(a=>a.transitionProperty==='opacity' && a.effect.getTiming().duration===2000)")
    def press(key):
        page.wait_for_timeout(75)
        run("onKeyEvent",key)
        frame()
    press("ENTER")
    assert page.locator("#g20.speed-clear").count() and page.locator(".vector-wall").is_hidden()
    press("ENTER")
    assert page.locator("#g20.speed-left").count() and page.locator(".vector-wall").is_visible()
    press("ENTER")
    assert not page.locator(".speed-left,.speed-clear").count()
    press("ENTER")
    assert page.locator("#g20.speed-clear").count()
    press("BACK")
    picker = page.locator("#vector-picker")
    assert picker.is_visible()
    assert picker.locator("strong").all_text_contents() == ["Normal", "Lateral"]
    press("DOWN")
    assert picker.is_visible() and page.locator("#g20.lateral").count() == 1
    press("BACK")
    assert picker.is_hidden() and page.locator("#g20.lateral").count() == 0
    press("BACK")
    press("DOWN")
    press("ENTER")
    assert picker.is_hidden() and page.locator(".single-rail").is_visible()
    page.locator(".wing").first.wait_for(state="hidden", timeout=1500)
    press("HOME")
    run("onCardChanged(3)")
    frame()
    assert picker.is_hidden()
    assert run("""() => document.getAnimations().some(a => a.animationName === 'climate-in')""")
    assert page.locator(".single-rail").is_visible()
    page.wait_for_timeout(160)
    # Interrupt climate, then return to the saved Lateral view without a delayed reset.
    run("onCardChanged(0)")
    assert page.locator(".power .wing").is_hidden() and page.locator(".g20-lens").is_visible()
    assert page.locator(".single-rail").is_visible()
    run("control('aaClusterInDash',true)")
    frame()
    assert page.locator(".single-rail .lateral-pair").is_visible() and page.locator(".velocity .wing").is_hidden()
    assert page.locator(".power .wing").is_hidden()
    run("control('aaClusterInDash',false)")
    frame()
    run("onCardChanged(1)")
    frame()
    assert page.locator("#g20.lateral").count() == 1
    page.wait_for_function("!document.querySelector('.g20-speed').getAnimations().length")
    assert page.locator("#g20.lateral.speed-clear .vector-wall").is_hidden()
    assert page.locator(".lateral-speed-scale text:visible").count() == 5
    assert page.locator(".lateral-power-scale g > path").count() == 3
    assert page.locator(".lateral-power-scale text").count() == 0
    assert page.locator(".native-rail").is_hidden()
    assert run("""() => {
        const rail = document.querySelector('.lateral-blue-glass');
        const point = rail.ownerSVGElement.createSVGPoint();
        // The monitor's reserved regions end at x342 (READY) and x430 (ESP).
        return [[345,315],[433,445]].every(([x,y]) => {
            point.x = x; point.y = y;
            return !rail.isPointInFill(point);
        });
    }""")
    def speed_centre():
        box = page.locator(".g20-speed strong").bounding_box()
        return box["x"] + box["width"] / 2
    assert abs(speed_centre() - 960) < 2
    press("ENTER")
    page.wait_for_function("!document.querySelector('.g20-speed').getAnimations().length")
    assert page.locator("#g20.lateral.speed-left .vector-wall").is_visible() and speed_centre() < 720
    press("ENTER")
    page.wait_for_function("!document.querySelector('.g20-speed').getAnimations().length")
    assert page.locator("#g20.lateral .vector-wall").is_visible() and abs(speed_centre() - 960) < 2
    press("ENTER")
    run("onCardChanged(1)")
    frame()
    run("control('warningActive',true)")
    frame()
    assert page.locator("#g20.lateral .single-rail").is_visible()
    check_lateral_speed()
    run("control('warningActive',false)")
    frame()
    run("control('aaClusterInDash',true)")
    frame()
    assert page.locator("#g20.is-projecting.lateral .single-rail").is_visible()
    run("control('aaClusterInDash',false)")
    frame()
    for key in ["BACK","UP","ENTER"]:
        press(key)
    page.locator(".single-rail").wait_for(state="hidden", timeout=1500)
    assert page.locator("#g20.speed-clear").count() == 1
    assert page.locator(".vector-docked").text_content() == "01Velocidade"
    run("onKeyEvent('DOWN')")
    frame()
    page.wait_for_timeout(80)
    run("onKeyEvent('DOWN')")
    frame()
    assert page.locator('[data-page="navigation"]').is_visible()
    nav(dict(active=True,street="Avenida Central",distance="600 m",remaining_m=12400,remaining_s=720,eta="16:40"))
    assert "12,4 km" in page.locator('[data-page="navigation"]').inner_text()
    assert "12,4 km" in route.locator(".is-dist").text_content()
    assert "16:40" in page.locator('[data-page="navigation"]').inner_text()
    run("control('aaClusterInDash', true)")
    frame()
    assert route.locator(".dashboard-tbt-remaining").is_hidden()
    assert route.evaluate("el => el.offsetWidth") == 548
    assert page.locator(".nav-trip").evaluate("""el => {
        const [km, time] = el.children;
        return km.offsetTop === time.offsetTop && getComputedStyle(km).fontSize === getComputedStyle(time).fontSize;
    }""")
    press("ENTER")
    assert page.locator(".nav-options").is_visible()
    assert route.locator(".dashboard-tbt-remaining").is_visible()
    press("BACK")
    run("control('aaClusterInDash', false)")
    frame()
    nav(dict(active=False))
    assert "Sem rota" in page.locator('[data-page="navigation"]').inner_text()
    press("DOWN")
    assert page.locator('.vector-choice[aria-current] span').inner_text() == 'Trip'
    page.wait_for_timeout(240)
    run("onKeyEvent('ENTER')")
    frame()
    page.wait_for_timeout(180)
    assert run("""() => {
        const bars = [...document.querySelectorAll('.vector-pager path')];
        return bars.length === 5 && bars[4].getAnimations().length > 0;
    }""")
    press("UP")
    press("UP")
    assert page.locator(".vector-pager path.selected").count() == 1
    page.wait_for_timeout(400)
    assert page.locator(".vector-docked").is_hidden()
    assert page.locator("#g20-speed").inner_text() == "118"
    assert page.locator(".g20-lens").is_hidden()
    assert page.locator(".power .live").is_visible()
    assert page.locator(".vector-car").count() == 0
    # Sweep both pointers through the quadratic corner. The top of each
    # active fill must meet the point of its needle on every sample.
    for speed in range(98, 129, 2):
        run("""speed => {
            onDataChanged("car.basic.vehicle_speed", speed);
            onDataChanged("car.ev_info.cur_charge_current", (speed - 52) * 2.5);
        }""", speed)
        frame()
        assert run("""() => [...document.querySelectorAll('.cursor')].every(cursor => {
            const tip = cursor.getPointAtLength(0);
            const fill = cursor.parentNode.querySelector('.live');
            const track = cursor.parentNode.querySelector('.track');
            const sample = cursor.ownerSVGElement.createSVGPoint();
            sample.x = tip.x + 36;
            sample.y = tip.y + 1;
            return track.isPointInFill(sample) && fill.isPointInFill(sample)
                && Math.abs(fill.getBBox().y - tip.y) < 0.2;
        })"""), speed
    run("onDataChanged('car.basic.vehicle_speed',111); onDataChanged('car.ev_info.cur_charge_current',-60)")
    frame()
    run("""() => {
        onDataChanged("car.ev_info.fuel_mode_remain_odometer", 1250);
        onDataChanged("car.ev_info.electric_mode_remain_odometer", 108);
    }""")
    for pct in [0, 25, 50, 100, None]:
        run("""pct => {
            onDataChanged("car.basic.remain_fuel_percentage", pct);
            onDataChanged("car.ev_info.cur_battery_power_percentage", pct);
        }""", pct)
        frame()
        for side in ["velocity", "power"]:
            group = page.locator("." + side + " .side-gauge")
            assert group.is_visible()
            ratio = group.evaluate("""e => e.querySelector('.level').getBBox().height /
                e.querySelector('.meter').getBBox().height""")
            assert abs(ratio - (pct or 0)/100) < .001
    for side, expected in [("fuel", "1250"), ("battery", "108")]:
        label = page.locator(".g20-level-" + side)
        assert label.locator("em").inner_text() == expected
        pct_box = label.locator("b").bounding_box()
        km_box = label.locator("span").bounding_box()
        assert km_box["y"] == pct_box["y"] + pct_box["height"]
        assert km_box["x"] - pct_box["x"] == (18 if side == "fuel" else -18)
    assert page.locator(".velocity .first-glass").is_visible()
    for rim in page.locator(".wing .rim").all():
        assert rim.get_attribute("d").startswith("M518 138 H302")
        assert rim.get_attribute("d").endswith("H518Z")
    assert run("""() => {
        const marks = [...document.querySelectorAll('.velocity .number')];
        return marks.slice(1).every((node, i) => {
            const prev = marks[i].getBoundingClientRect(), next = node.getBoundingClientRect();
            return next.bottom < prev.top || next.left > prev.right;
        });
    }""")
    def settle():
        page.wait_for_function("!document.querySelector('#g20').hasAttribute('data-sweep')")
        frame()

    def project(enabled):
        run("v => control('aaClusterInDash', v)", enabled)
        frame()

    def sweep(direction):
        assert run("""direction => {
            const root = document.querySelector('#g20');
            const times = side => [...root.querySelectorAll('.' + side + ' .main-cell')].map(cell =>
                parseFloat(getComputedStyle(cell,'::before').animationDelay));
            const delays = times('left');
            return root.dataset.sweep === direction && delays.length === 10 &&
                delays.every((d,i) => !i || (direction === 'open' ? d < delays[i-1] : d > delays[i-1])) &&
                JSON.stringify(delays) === JSON.stringify(times('right')) &&
                document.getAnimations().some(a => a.animationName === 'facet-pass' &&
                    a.effect.getTiming().duration === 300) &&
                Math.abs(Math.abs(delays[1] - delays[0]) - .045) < .001;
        }""", direction)

    project(True)
    sweep("open")
    assert run("document.getAnimations().some(a=>a.animationName==='pane-away')")
    settle()
    assert page.locator(".vector-wall").is_hidden()
    assert page.locator(".glass-flare").first.is_hidden()
    assert page.locator(".velocity .blade-stack").is_hidden()
    assert run("document.getAnimations().every(a => a.animationName !== 'facet-pulse')")
    project(False)
    sweep("close")
    settle()
    assert page.locator(".velocity .first-glass").is_visible()
    assert page.locator(".glass-flare").first.is_visible()
    # A second session ending must not close a still-active map.
    project(True)
    run("control('appInDash', true)")
    project(False)
    assert run("document.querySelector('#g20').classList.contains('is-projecting')")
    run("control('appInDash', false)")
    frame()
    sweep("close")
    run("control('warningActive', true)")
    frame()
    assert page.locator("#g20").get_attribute("data-sweep") is None
    run("control('warningActive', false)")
    frame()
    dial = page.locator("#drive-reading")
    gear = page.locator("#g20-gear")
    assert dial.is_visible()
    def check_compact_gear():
        box = gear.bounding_box()
        assert box["y"] > 118 and box["y"] + box["height"] < 195, box
        assert box["x"] > 1300 and box["x"] + box["width"] < 1402, box
    check_compact_gear()
    wall = page.locator(".vector-wall")
    assert wall.is_visible() and "data:image/png" in wall.evaluate("el => getComputedStyle(el).backgroundImage")
    assert dial.locator("strong").inner_text() == "0,0"
    assert dial.locator("small").inner_text() == "REGEN 24 kW"
    for cmd, clear in [("onCardChanged(0)", "onCardChanged(1)"),
                       ("control('warningActive',true)", "control('warningActive',false)"),
                       ("control('aaClusterInDash',true)", "control('aaClusterInDash',false)")]:
        run(cmd)
        frame()
        assert dial.is_hidden() and gear.is_visible()
        check_compact_gear()
        assert wall.is_visible() == ("warningActive" in cmd)
        run(clear)
        frame()
        assert dial.is_visible()
    settle()
    assert page.locator("#vector-power small").text_content() == "-24 kW"
    assert page.locator("#vector-power b").text_content() == "-48%"
    assert page.locator('.vector-choice[aria-current] b').text_content() == "02"
    for level, count in [(2, 1), (0, 2), (1, 3), (None, 0)]:
        run("v => onDataChanged('car.ev_setting.energy_recovery_level', v)", level)
        frame()
        assert page.locator(".regen-setting path").evaluate_all("""bars =>
            bars.filter(b => getComputedStyle(b).fill === 'rgb(71, 238, 176)').length""") == count
    for enabled, expected_level in [(1, "pedal"), (0, "0")]:
        run("v => onDataChanged('car.ev.setting.pedal_control_enable', v)", enabled)
        frame()
        assert page.locator(".regen-setting").get_attribute("data-level") == expected_level
    assert page.locator(".g20-metric-kw b").inner_text() == "-48%"
    assert page.locator(".power .number").all_text_contents() == ["0","25","50","75","100%"]
    assert run("[-60,-50,-25,0,70,140,180,null].map(G20Gauges.percent)") == [-100,-100,-50,0,50,100,100,None]
    assert page.locator(".power .charging").get_attribute("d")
    # Power pivots at the old 25% position. Speed and footer stay fixed.
    assert run("""() => {
        const marks = [...document.querySelectorAll('.zero-mark')];
        const fill = document.querySelector('.power .charging').getBBox();
        const zone = document.querySelector('.power .recovery-zone').getBBox();
        const speed = document.querySelector('.velocity .track').getBBox();
        return zone.y === 516 && zone.y + zone.height === speed.y + speed.height
            && zone.y + zone.height === 640 && marks.length === 2 && marks.every(mark => {
            const box = mark.getBBox();
            const trim = mark.closest('.wing').querySelector('.gold-trim[stroke]');
            const end = trim.getPointAtLength(trim.getTotalLength());
            return box.y === (mark.closest('.power') ? 516 : 640)
                && box.width === 69 && getComputedStyle(mark).strokeWidth === '8px'
                && end.x === 258 && end.y === 640;
        }) && fill.y === 516 && Math.abs(fill.height - 124 * .48) < .1;
    }""")
    assert page.locator("#g20").get_attribute("data-drive") == "ECO"
    assert page.locator(".edge").first.evaluate("e => getComputedStyle(e).stroke") == "rgb(154, 255, 180)"
    def check_fade(mode):
        assert run("""() => [...document.querySelectorAll('.glass-flare')].every(
            el => getComputedStyle(el).clipPath.includes('#near-window'))""")
        assert page.locator(".second-glass").first.is_hidden()

        assert run("""() => {
            const [a,b] = document.querySelectorAll('.blade-stack');
            const left = [...document.querySelectorAll('.glass-flare.left .facet')];
            const right = document.querySelectorAll('.glass-flare.right .facet');
            return a.innerHTML === b.innerHTML && left.length === right.length && left.every((l,i) => {
                const r = right[i], x = getComputedStyle(l,'::before'), y = getComputedStyle(r,'::before');
                return l.className === r.className && l.style.cssText === r.style.cssText &&
                    getComputedStyle(l).opacity === '1' && getComputedStyle(r).opacity === '1' &&
                    x.backgroundImage === y.backgroundImage && Math.abs(+x.opacity - +y.opacity) < .005;
            });
        }""")

    check_fade(2)

    def pulse_count():
        return run("document.getAnimations().filter(a => a.animationName === 'facet-pulse').length")

    assert pulse_count() == 20
    assert run("""() => {
        const pulses = document.getAnimations().filter(a => a.animationName === 'facet-pulse');
        return new Set(pulses.map(a => a.effect.getTiming().duration)).size >= 10 &&
            new Set(pulses.map(a => a.effect.getTiming().delay)).size >= 10;
    }""")
    page.emulate_media(reduced_motion="reduce")
    frame()
    project(True)
    assert page.locator(".velocity .blade-stack").is_hidden()
    assert page.locator("#g20").get_attribute("data-sweep") is None
    project(False)
    assert run("document.getAnimations().every(a => a.animationName !== 'facet-pulse')")
    page.emulate_media(reduced_motion="no-preference")
    frame()
    # Test the commanded styles, independent of compositor timing.
    flare = page.locator(".glass-flare.left")
    assert page.locator(".velocity .first-glass").is_visible()
    load = page.locator(".glass-flare.right")
    def peak(side):
        return side.evaluate("""e => Math.max(...Array.from(e.querySelectorAll('.facet'),
            cell => Number(cell.dataset.light || 0)))""")

    def halo_time(side):
        return side.evaluate("e => getComputedStyle(e.querySelector('.facet'), '::after').transitionDuration")

    assert halo_time(load) == "0.42s, 0.34s"
    assert not flare.evaluate("e => e.classList.contains('returning')")
    assert load.evaluate("e => e.classList.contains('returning')")
    assert run("""() => {
        const halo = side => getComputedStyle(document.querySelector('.glass-flare.' + side + ' .facet'), '::after');
        return halo('left').backgroundImage !== halo('right').backgroundImage;
    }""")
    assert peak(load) == 4
    assert load.evaluate("e => getComputedStyle(e).mixBlendMode") == "screen"
    assert load.locator(".main-cell").nth(6).get_attribute("data-light") == "4"
    def check_units():
        assert run("""() => [...document.querySelectorAll('[data-page="power"] .g20-metric')].every(metric => {
            const center = selector => {
                const box = metric.querySelector(selector).getBoundingClientRect();
                return box.top + box.height / 2;
            };
            return Math.abs(center('strong') - center('span')) < 0.5;
        })""")
    check_units()
    rpm_field = page.locator(".g20-metric-rpm")
    power_field = page.locator(".g20-metric-kw")
    for rpm in [None, 2400, 0]:
        run("v => onDataChanged('car.basic.engine_speed', v)", rpm)
        frame()
        page.wait_for_function("""[...document.querySelectorAll('[data-page="power"] .g20-metric')]
            .every(el => el.getAnimations().length === 0)""")
        assert rpm_field.is_visible() == bool(rpm)
        box = power_field.bounding_box()
        assert abs(box["x"] + box["width"] / 2 - (1082 if rpm else 960)) < .5
    hint = page.locator("#ev-hint")
    for propulsion, speed, amps, cue in [
        (3, 80, 39, "leaf"), (3, 80, 40, "lift"), (3, 80, 49, "lift"),
        (3, 80, 50, "lift"), (3, 80, 46, "lift"), (3, 80, 39, "lift"), (3, 80, 38, "leaf"),
        (3, 80, -10, None), (3, 9, 30, None), (3, 80, None, None),
        (1, 80, 30, None), (0, 80, 60, None)
    ]:
        run("""([propulsion, speed, amps]) => {
            onDataChanged("car.ev_setting.power_model_config", propulsion);
            onDataChanged("car.basic.vehicle_speed", speed);
            onDataChanged("car.ev_info.cur_charge_current", amps);
        }""", [propulsion, speed, amps])
        frame()
        assert hint.get_attribute("data-hint") == cue and hint.is_visible() == bool(cue), (propulsion, speed, amps)
        if propulsion == 3:
            assert run("document.querySelector('#g20').classList.contains('high-draw')") == (cue == "lift")
        if cue:
            assert hint.locator(".ev-" + cue).is_visible()
            box = hint.bounding_box()
            assert abs(box["x"] + box["width"] / 2 - 960) < .5 and box["y"] > 420
    # At 80 km/h and 400 V each amp represents 0.5 kWh/100 km.
    for amps, extreme in [(79, False), (80, True), (76, True), (75, False), (90, True), (-10, False)]:
        run("a => onDataChanged('car.ev_info.cur_charge_current', a)", amps)
        frame()
        assert run("document.querySelector('#g20').classList.contains('extreme-draw')") == extreme
    # 400 V at 40 A is 16 kW. At 80 km/h that is exactly 20 kWh/100 km.
    for speed, amps, green in [(80, 38, True), (80, 39, True), (80, 40, False), (80, 41, False),
                               (80, -10, False), (5, 1, False), (80, None, False)]:
        run("""([speed, amps]) => {
            onDataChanged("car.basic.vehicle_speed", speed);
            onDataChanged("car.ev_info.cur_charge_current", amps);
        }""", [speed, amps])
        frame()
        assert run("document.querySelector('#g20').classList.contains('efficient')") == green
        assert run("document.querySelector('#g20').classList.contains('high-draw')") == (amps in (40, 41))
        expected = "--" if speed < 10 or amps is None else str(max(0, amps) * 40 / speed).replace(".", ",")
        assert dial.locator("strong").inner_text() == expected
    run("onDataChanged('car.drive_setting.drive_mode', 1); onDataChanged('car.basic.vehicle_speed', 0)")
    frame()
    # Automatic changes never enable D1. Once active, the host receives
    # the Sport file once, even through repeated telemetry and class changes.
    assert run("window.wallPath") == "eco-gradiente.webp"
    run("control('clusterBackground',true)")
    frame()
    assert run("window.wallPath") == "sport-gradiente.webp"
    writes = run("window.wallWrites")
    check_fade(1)
    check_units()
    assert dial.locator("small").text_content() == ""
    assert pulse_count() == 20
    assert page.locator(".velocity .first-glass").is_visible()
    assert peak(flare) == 0
    run("onDataChanged('car.ev_info.cur_charge_current', 0)")
    page.wait_for_timeout(150)
    run("onDataChanged('car.basic.vehicle_speed', 12)")
    frame()
    assert peak(flare) == 6
    assert peak(load) == 0
    assert halo_time(flare) == "0.165s, 0.135s"
    assert page.locator('.glass-flare.left .main-cell[data-light="6"]').count() > 0
    assert page.locator('.glass-flare.right [data-light]:not([data-light="0"])').count() == 0
    # Changing battery flow must not cancel or redirect a speed pulse.
    run("onDataChanged('car.ev_info.cur_charge_current', -60)")
    frame()
    assert load.evaluate("e => e.classList.contains('returning')")
    assert flare.evaluate("e => !e.classList.contains('returning')")
    page.wait_for_timeout(550)
    assert peak(load) == 4
    assert peak(flare) == 0
    run("onDataChanged('car.ev_info.cur_charge_current', 0)")
    frame()
    assert peak(load) == 0
    run("onDataChanged('car.ev_info.cur_charge_current', 210)")
    frame()
    assert peak(flare) > 0
    baseline = peak(load)
    run("onDataChanged('car.basic.engine_speed', 4600)")
    frame()
    assert peak(load) > baseline
    assert dial.locator("strong").inner_text() == "60"
    assert dial.locator("small").inner_text() == "4600 rpm"
    run("onDataChanged('car.basic.engine_speed', 0)")
    frame()
    assert dial.locator("small").text_content() == ""
    assert load.evaluate("""el => {
        const cells = [...el.querySelectorAll('.main-cell')].sort((a,b) =>
            Number(a.dataset.light || 0) - Number(b.dataset.light || 0));
        const spread = cell => Number(getComputedStyle(cell).getPropertyValue('--spread'));
        return spread(cells.at(-1)) > spread(cells[0]);
    }""")
    assert run("window.wallWrites") == writes
    run("onDataChanged('car.drive_setting.drive_mode', 0)")
    frame()
    assert peak(flare) == 0
    assert load.evaluate("e => !e.classList.contains('returning')")
    check_fade(0)
    assert dial.is_hidden()
    page.wait_for_function("document.querySelector('#g20-gear').getAnimations().length === 0")
    assert page.locator(".g20-speed strong").bounding_box()["y"] == gear.bounding_box()["y"]
    assert pulse_count() == 20
    assert page.locator('.glass-flare.right .main-cell[data-light="2"]').count() > 0
    # Stable kW and small fluctuations should cause no new style writes.
    run("""() => {
        window.writes = 0;
        window.probe = new MutationObserver(records => window.writes += records.length);
        document.querySelectorAll('.glass-flare,.glass-flare .facet').forEach(el => probe.observe(el, {attributes:true}));
    }""")
    for amps in [209, 211, 210]:
        run("amps => onDataChanged('car.ev_info.cur_charge_current', amps)", amps)
        frame()
    assert run("probe.disconnect(); window.writes") == 0
    run("onDataChanged('car.ev_info.cur_charge_current', null); onDataChanged('car.basic.vehicle_speed', null)")
    frame()
    assert peak(flare) == 0
    run("onDataChanged('car.basic.vehicle_speed', 111); onDataChanged('car.drive_setting.drive_mode', 0)")
    frame()
    for section in ["power", "navigation", "trip", "vehicle"]:
        if section != "power":
            page.wait_for_timeout(65)  # Wheel events within 50 ms are debounced.
            run("onKeyEvent('DOWN')")
            frame()
        assert page.locator(f'[data-page="{section}"]').is_visible(), section
        if section == "trip":
            # The earlier interruption test selected B. Toggle back to A.
            assert page.locator(".vector-choice[aria-current] span").text_content() == "Trip B"
            page.wait_for_timeout(75)
            run("onKeyEvent('ENTER')")
            frame()
            assert page.locator(".vector-docked span").text_content() == "Trip"
        if section == "vehicle":
            assert page.locator(".vector-choice[aria-current] b").text_content() == "05"
            assert page.locator(".vector-choice[aria-disabled]").count() == 0
            assert "Pneus" not in page.locator(".vector-choice span").all_text_contents()
    for key, expected in [("DOWN", "01"), ("DOWN", "02"), ("UP", "01"), ("UP", "05")]:
        page.wait_for_timeout(70)
        run("onKeyEvent", key)
        frame()
        assert page.locator(".vector-choice[aria-current] b").inner_text() == expected
        if expected == "02":
            assert page.locator("#g20-menu").get_attribute("data-view") == "power"
            run("onCardChanged(3)")
            frame()
            run("onCardChanged(1)")
            frame()
            assert page.locator("#g20-menu").get_attribute("data-view") == "power"
    assert "Direção" not in page.locator(".vector-choice span").all_text_contents()
    pager = page.locator(".vector-pager")
    page.wait_for_timeout(350)
    assert pager.locator(".vector-choice:visible").count() == 5
    assert pager.evaluate("""el => {
        const boxes = [...el.querySelectorAll(".vector-choice")].map(s => s.getBoundingClientRect());
        return boxes.every((b,i) => b.x > 1300 && b.y > 370 && (!i || b.top >= boxes[i-1].bottom))
            && boxes.every((b,i) => !i || b.right < boxes[i-1].right) && boxes[4].bottom < 640;
    }""")
    assert "Configurações" in pager.inner_text()
    assert page.locator('.g20-swatch').evaluate_all("""items => new Set(items.map(
        i => getComputedStyle(i, '::after').animationDelay)).size""") == 4
    pager.locator(".vector-choice").first.wait_for(state="hidden", timeout=4000)
    page.wait_for_timeout(320)
    dock = pager.locator(".vector-docked")
    assert dock.is_visible() and dock.bounding_box()["y"] > 520
    assert dock.text_content().startswith("05")
    assert pager.locator(".vector-choice:visible").count() == 0
    for key in ["ENTER", "UP", "ENTER", "DOWN"]:
        press(key)
    assert run("document.querySelector('#g20').dataset.wall") == "Prisma"
    assert run("window.wallPath") == "car-bg.png" and run("window.saved") is None
    press("ENTER")
    assert run("saved") == ["vectorGTWallpaper", "Prisma"]
    for key in ["ENTER", "DOWN"]:
        press(key)
    assert run("document.querySelector('#g20').dataset.wall") == "Fluxo"
    press("BACK")
    assert run("document.querySelector('#g20').dataset.wall") == "Prisma"
    assert run("saved") == ["vectorGTWallpaper", "Prisma"]
    assert run("wallPath") == "prisma.webp"
    assert "data:image/webp" in wall.evaluate("el => getComputedStyle(el).backgroundImage")
    run("control('vectorGTWallpaper','Matriz')")
    frame()
    assert run("wallPath") == "matriz.webp"
    run("onDataChanged('app.preferences.vectorGTWallpaper','Fluxo')")
    frame()
    assert run("wallPath") == "fluxo.webp"
    for key in ["UP", "ENTER", "DOWN"]:
        press(key)
    assert run("document.querySelector('#g20').dataset.color") == "Azul Polar"
    assert run("saved") == ["vectorGTWallpaper", "Prisma"]
    press("BACK")
    assert run("document.querySelector('#g20').dataset.color") == "Adaptativo"
    for key in ["ENTER", "DOWN", "ENTER", "BACK"]:
        press(key)
    assert run("saved") == ["vectorGTProfile", "Azul Polar"]
    assert page.locator(".number").first.is_visible()
    assert profiles == ["Adaptativo", "Azul Polar", "Vermelho Sport", "Violeta"]
    run("onDataChanged('app.preferences.vectorGTProfile','Reduzido')")
    assert run("document.querySelector('#g20').dataset.color") == "Azul Polar"
    run("onCardChanged(3)")
    frame()
    def check_climate():
        assert wall.is_hidden()
        assert page.locator('[data-page="ac"]').is_visible()
        assert run("""() => {
            const controls = [...document.querySelectorAll('.g20-ac')];
            const [temp, fan] = controls.map(e => e.getBoundingClientRect());
            const power = document.querySelector('#vector-power b');
            const flags = document.querySelector('.g20-ac-flags').getBoundingClientRect();
            return flags.bottom < temp.top && temp.left > fan.left && temp.bottom < fan.top &&
                fan.left > 1440 && fan.bottom < 590 &&
                power.offsetWidth === 0 && document.querySelector('#drive-reading').offsetWidth === 0 &&
                controls.every(e => getComputedStyle(e).backgroundColor === 'rgba(0, 0, 0, 0)');
        }""")
    page.wait_for_timeout(600)
    check_climate()
    assert page.locator(".card-position b:visible").text_content() == "SERVIÇOS"
    run("onDataChanged('car.hvac.power_mode',1)")
    for level in (1, 3, 7):
        run("v => onDataChanged('car.hvac.fan_speed',v)", level)
        frame()
        assert page.locator(".g20-fan i.is-on svg").count() == level
    run("onDataChanged('car.hvac.power_mode',0)")
    frame()
    assert page.locator(".fan-zero").is_visible()
    assert page.locator('[data-focus="temp"]').is_hidden()
    assert page.locator(".g20-fan i.is-on").count() == 0
    run("onDataChanged('car.hvac.power_mode',1)")
    frame()
    assert page.locator('[data-focus="temp"]').is_visible()
    run("onDataChanged('car.hvac.driver_temperature', 22)")
    frame()
    temp = page.locator('[data-g20="ac-temp"]')
    assert temp.inner_text() == "22,0°"
    assert temp.locator(".vector-temperature-fraction").inner_text() == "0"
    flags = page.locator(".g20-ac-flags")
    assert flags.bounding_box()["y"] < page.locator(".g20-ac").first.bounding_box()["y"]
    max_auto = flags.locator(".vector-max-auto")
    assert max_auto.is_hidden()
    run("control('maxauto', 1)")
    assert max_auto.is_visible() and max_auto.inner_text() == "MAX AUTO"
    assert max_auto.evaluate("e => getComputedStyle(e).fontFamily.includes('Vector')")
    run("control('maxauto', '0')")
    assert max_auto.is_hidden()
    assert "app.phone.state" in run("subscribed")
    shortcut = page.locator("#g20-menu footer")
    assert shortcut.text_content() == ""
    services = page.locator("#vector-services")
    def climate_cursor():
        return run("""getComputedStyle(document.querySelector('.g20-ac.is-focused>strong'), '::before').content""")
    assert climate_cursor() != "none"
    press("BACK")
    assert climate_cursor() == "none"
    assert page.locator("#vector-picker").is_hidden()
    page.wait_for_function("""getComputedStyle(document.querySelector('[data-page="ac"]')).opacity === '0.42'""")
    run("""() => {
        window.Android.triggerSystemAction = action => { window.climateAction = action; };
        window.Android.updateCarData = (key, value) => { window.climateWrite = [key, value]; };
        onDataChanged("car.hvac.auto_enable", 1);
        onDataChanged("car.hvac.cycle_mode", 0);
    }""")
    press("ENTER_LONG")
    assert run("window.climateAction") == "CANCEL_MAX_AC"
    assert run("window.climateWrite") == ["car.hvac.auto_enable", "0"]
    press("BACK_LONG")
    assert run("window.climateWrite") == ["car.hvac.cycle_mode", "1"]
    assert climate_cursor() == "none"
    previous_fan = page.locator('[data-g20="ac-fan"]').inner_text()
    press("DOWN")
    assert page.locator('[data-g20="ac-fan"]').inner_text() == previous_fan
    assert services.locator(".service-list div.selected").inner_text().endswith("Mídia")
    assert "expanded" in services.get_attribute("class")
    assert services.locator(".service-detail.media").is_visible()
    assert services.locator(".media-cover").bounding_box()["width"] == 195
    assert services.locator(".service-list").evaluate("e => getComputedStyle(e, '::before').backgroundImage.startsWith('radial-gradient')")
    press("BACK")
    assert "expanded" not in services.get_attribute("class")
    press("BACK")
    assert page.locator("#vector-picker").is_visible()
    press("BACK")
    assert page.locator("#vector-picker").is_hidden() and services.locator(".service-detail.media").is_visible()
    press("HOME")
    press("UP")
    assert page.locator('[data-page="ac"]').is_visible()
    page.wait_for_function("!document.querySelector('#vector-services').classList.contains('expanded')", timeout=2400)
    assert climate_cursor() != "none"
    press("HOME")
    assert climate_cursor() == "none"
    press("BACK")
    assert climate_cursor() != "none"
    press("HOME")
    assert services.locator(".service-list .selected").count() == 1 and "expanded" in services.get_attribute("class")
    press("DOWN")
    press("ENTER")
    for field, val in dict(title="Teste de mídia",artist="Teste",state="playing",position=61000,duration=120000).items():
        run("p => onDataChanged('app.media.' + p[0],p[1])", [field,val])
    assert "1:01" in services.locator("em").inner_text()
    assert services.locator(".service-detail.media").bounding_box()["x"] >= 1300
    assert services.locator(".media-progress").is_visible()
    assert "app.media.artwork" in run("window.subscribed")
    run("""onDataChanged("app.media.artwork", document.createElement("canvas").toDataURL("image/jpeg").split(",")[1])""")
    services.locator(".media-cover img").wait_for(state="visible", timeout=2500)
    run("onDataChanged('app.media.artwork','invalid')")
    assert services.locator(".media-cover img").is_hidden()
    assert page.locator('[data-page="media"]').count() == 0
    assert services.locator("strong").inner_text() == "Teste de mídia"
    run("window.Android.triggerSystemAction = (...args) => { if (args[0] === 'MEDIA_CONTROL') window.lastMediaAction = args; }")
    assert services.locator(".media-controls").count() == 0
    press("UP")
    assert page.locator('[data-page="ac"]').is_visible()
    press("DOWN")
    assert services.locator(".service-detail.media").is_visible()
    press("ENTER")
    press("DOWN")
    assert services.locator(".service-list div.selected").inner_text().endswith("Telefone")
    assert services.locator(".service-detail.telephone").is_visible()
    press("UP")
    assert services.locator(".service-detail.media").is_visible()
    press("ENTER")
    assert run("typeof window.lastMediaAction") == "undefined"
    run("onDataChanged('app.phone.caller_name','Ana');onDataChanged('app.phone.state','ringing')")
    assert services.locator("strong").inner_text() == "Ana"
    assert "app.phone.caller_photo" in run("subscribed")
    avatar = services.locator(".caller-avatar")
    assert avatar.is_visible() and avatar.locator("img").is_hidden()
    run("""() => {
        const image = document.createElement("canvas").toDataURL("image/jpeg").split(",")[1];
        onDataChanged("app.phone.caller_photo", image);
    }""")
    avatar.locator("img").wait_for(state="visible", timeout=2000)
    assert page.locator("#g20-menu").is_hidden()
    run("onDataChanged('app.phone.state','active');onDataChanged('app.phone.call_duration','65')")
    assert services.locator("em").inner_text() == "1:05"
    assert not run("VectorServices.canHangUp('BACK_LONG')")
    run("onDataChanged('app.phone.can_hangup','true')")
    assert run("VectorServices.canHangUp('BACK_LONG')")
    assert not run("VectorServices.canHangUp('ENTER_LONG')")
    run("() => { window.hangupKeyUsed = false; VectorServices.demoHangup = () => { window.hangupKeyUsed = true; }; }")
    press("ENTER_LONG")
    assert not run("window.hangupKeyUsed")
    press("BACK_LONG")
    assert run("window.hangupKeyUsed")
    run("delete VectorServices.demoHangup")
    press("BACK")
    assert not run("VectorServices.canHangUp('BACK_LONG')")
    press("BACK")
    run("onDataChanged('app.phone.state','idle')")
    assert services.locator("strong").inner_text() == "Teste de mídia"
    assert avatar.is_hidden() and not avatar.locator("img").get_attribute("src")
    run("onCardChanged(1);onDataChanged('app.phone.state','active')")
    frame()
    assert page.locator("#g20[data-card-id='1'].service-call-overlay").count() == 1
    assert services.locator("small").first.inner_text().lower() == "em chamada"
    run("onCardChanged(3)")
    frame()
    assert services.locator("small").first.inner_text().lower() == "em chamada"
    assert "Ana" not in services.inner_text()
    run("onDataChanged('app.phone.state','idle')")
    press("HOME")
    press("UP")
    press("ENTER")
    assert page.locator('[data-page="ac"]').is_visible()
    assert page.locator(".g20-odometer").bounding_box()["y"] >= 670
    run("control('warningActive', true)")
    frame()
    assert page.locator("#g20-menu").is_hidden()
    assert page.locator(".power .dial-frame .gold-trim").is_visible()
    # The whole scale stays beside a warning on card 1.
    assert page.locator(".power .scale-track .number").evaluate_all("e => e.length === 5 && e.every(n => getComputedStyle(n).opacity === '1')")
    assert page.locator(".power .scale-track").evaluate("e => getComputedStyle(e).maskImage === 'none'")
    assert page.locator(".power .dial-frame").is_visible()
    assert "champagne" in page.locator(".odo-notch").evaluate("e => getComputedStyle(e).fill")
    assert page.locator("#vector-temperatures").bounding_box()["y"] == 640
    assert page.locator(".power .side-gauge").is_visible()
    assert page.locator("#g20-battery").is_visible()
    run("onCardChanged(0)")
    frame()
    assert page.locator(".power .rim").is_hidden()
    assert page.locator(".right-sill").evaluate("e => getComputedStyle(e).clipPath") != "none"
    assert page.locator(".g20-lens").bounding_box()["width"] <= 342
    run("control('warningActive', false)")
    frame()
    assert page.locator(".power .rim").is_hidden()
    assert page.locator(".single-rail").is_visible()
    assert page.locator(".g20-lens").bounding_box()["width"] > 342
    assert page.locator("#vector-power").is_visible()
    run("onCardChanged(1)")
    run("control('warningActive', false); control('aaClusterInDash', true)")
    frame()
    assert page.locator("#g20-menu").is_visible()
    assert run("document.querySelector('#g20').classList.contains('is-projecting')")
    page.wait_for_timeout(100)
    run("onKeyEvent('DOWN')")
    press("UP")
    page.wait_for_timeout(350)
    assert pager.locator(".vector-choice:visible").count() == 0
    assert dock.is_visible() and dock.text_content().startswith("05")
    assert abs(dock.bounding_box()["y"] - 587) < 2
    assert pager.locator("[aria-current] b").text_content() == "05"
    assert pager.locator("path").count() == 5
    assert pager.locator("path.selected").count() == 1
    assert pager.locator("svg").is_visible()
    assert pager.evaluate("el => getComputedStyle(el, '::before').backgroundImage") == "none"
    assert pager.locator("path.selected").evaluate("el => getComputedStyle(el).opacity") == "1"
    assert page.locator("#g20-menu footer").bounding_box()["y"] + 34 < dock.bounding_box()["y"]
    assert page.locator('[data-page="vehicle"]').evaluate("el => getComputedStyle(el).opacity") == "1"
    def centre(selector):
        box = page.locator(selector).bounding_box()
        return box["x"] + box["width"] / 2
    page.wait_for_function("""() => [["#g20-menu",1498],["#g20-gear",1368]].every(([selector, expected]) => {
        const box = document.querySelector(selector).getBoundingClientRect();
        return Math.abs(box.x + box.width / 2 - expected) < .05;
    })""", timeout=3000)
    delta = abs(centre(".g20-speed strong") - centre(".g20-speed > span"))
    assert delta < .5, delta
    assert page.locator(".g20-speed > span").bounding_box()["y"] > 370
    run("""() => {
        onDataChanged("car.ev_setting.power_model_config", 3);
        onDataChanged("car.ev_info.cur_charge_current", 20);
        onCardChanged(3);
    }""")
    frame()
    assert page.locator("#drive-reading").is_hidden()
    assert page.locator("#vector-power").is_hidden()
    assert hint.is_hidden()
    run("onDataChanged('car.drive_setting.drive_mode', 2)")
    frame()
    assert hint.bounding_box()["y"] >= 650
    page.wait_for_timeout(600)
    check_climate()
    run("control('clusterEnabled', false)")
    assert run("getComputedStyle(document.documentElement).opacity") == "0"
    run("control('clusterEnabled', true); cleanup(); cleanup(); onDataChanged('car.basic.vehicle_speed', 10)")
    frame()
    assert run("subscribed") == run("unsubscribed")
    assert flare.is_hidden() and load.is_hidden()
    assert run("document.getAnimations().every(a => a.animationName !== 'facet-pulse')")
    assert page.locator("#g20-speed").inner_text() == "118"
    assert not errors, errors
    for owner in ("host", "none"):
        other = browser.new_page(offline=True)
        other.add_init_script("""window.Android={getTurnByTurnHost:()=>JSON.stringify({owner:'%s'})}""" % owner)
        other.goto((package / "app.html").as_uri())
        other.evaluate("onDataChanged('app.navigation.directions',{active:true,turn:'TURN_LEFT'})")
        assert other.locator(".dashboard-tbt-strip").count() == 0
        other.close()
    browser.close()
print("VectorGT offline package, telemetry, profiles, cards, warning and cleanup passed")
