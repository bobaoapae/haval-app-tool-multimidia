// Demo only. scripts/bundle.mjs drops this file, so nothing here can reach the car.
// Opens the theme in a plain browser with sample data and stand-ins for what the car itself
// draws over it: READY, the speed limit sign and ESP. Arrow keys, Enter and Esc are the
// steering wheel (Shift = long press); 0, 1 and 3 change the card. The panel below the cluster
// does the same with the mouse, and changes the readings.
// Query: card, map, day, noback, noitems, wheel, warning, color, speed, rpm, kw, limit, keys=UP,ENTER,...
(function () {
    "use strict";
    var query = new URLSearchParams(window.location.search);
    if (window.Android || query.has("themeLab")) return;   // Theme Lab brings its own data and signs
    function value(name, fallback) { return query.has(name) ? query.get(name) : fallback; }

    var style = document.createElement("style");
    style.textContent = [
        ".g20-demo{position:absolute;left:0;top:0;width:1920px;height:720px;z-index:90;pointer-events:none;font-family:Arial,sans-serif;font-weight:700}",
        ".g20-demo span{position:absolute;display:flex;align-items:center;justify-content:center}",
        ".g20-demo-ready{left:238px;top:315px;width:104px;height:60px;color:#2afc2a;font-size:20px;letter-spacing:1px}",
        ".g20-demo-limit{left:243px;top:493px;width:54px;height:54px;border:6px solid #e3261b;border-radius:50%;background:#fff;color:#111;font-size:24px}",
        ".g20-demo-esp{left:350px;top:466px;width:60px;height:48px;color:#20f640;font-size:15px;border:solid;border-width:0 3px}",
        "html{background:#181b1f!important}body{overflow:auto!important}",
        ".g20-demo-car,.g20-demo-car>*{position:absolute}",
        ".g20-demo-car,.g20-demo-back,.g20-demo-map{left:0;top:0;width:1920px;height:720px}",
        ".g20-demo-car{overflow:hidden;background:#000;font:30px Arial,sans-serif;color:#fff}",
        ".g20-demo-back,.g20-demo-mask{background:url('car-bg.png')}",
        ".g20-demo-car.no-back .g20-demo-back,.g20-demo-car.no-back .g20-demo-mask,.g20-demo-car.no-items .g20-demo-item{display:none}",
        ".g20-demo-ring{box-sizing:border-box;width:462px;height:466px;border:6px solid #2b5dff;border-radius:50%;box-shadow:inset 0 0 24px #2b5dff}",
        ".g20-demo-map{display:none;background:url('../default/src/assets/mapa.jpeg') center/cover}.g20-demo-map.is-on{display:block}",
        ".g20-demo-map.is-day{filter:invert(1) hue-rotate(180deg) brightness(1.15)}",
        ".g20-demo-map.is-cut{-webkit-mask-image:linear-gradient(90deg,#000 1354px,transparent 1498px)}",
        ".g20-demo .g20-demo-wheel{display:none;left:0;top:0;width:1920px;height:150px;background:linear-gradient(to bottom right,#3a3d41 49.8%,transparent 50%) 0 0/150px 70px no-repeat,linear-gradient(to bottom left,#3a3d41 49.8%,transparent 50%) 100% 0/150px 70px no-repeat,linear-gradient(to bottom right,#ffd16655 49.8%,transparent 50%) 0 0/300px 150px no-repeat,linear-gradient(to bottom left,#ffd16655 49.8%,transparent 50%) 100% 0/300px 150px no-repeat}",
        ".g20-demo .g20-demo-wheel.is-on{display:block}",
        ".g20-demo-panel{position:absolute;left:0;top:720px;width:1920px;box-sizing:border-box;padding:24px 30px;font:22px Arial,sans-serif;color:#dbe4ec}",
        ".g20-demo-panel div{display:flex;align-items:center;margin-bottom:18px}",
        ".g20-demo-panel b{flex:none;width:120px;font-weight:400;color:#93a2ae}",
        ".g20-demo-panel button,.g20-demo-panel select{margin-right:10px;padding:10px 18px;font:inherit;color:#fff;background:#2b3138;border:1px solid #4a545e;border-radius:6px;cursor:pointer}",
        ".g20-demo-panel label{white-space:nowrap;display:flex;align-items:center;margin-right:34px}",
        ".g20-demo-panel input{margin:0 10px}.g20-demo-panel input[type=range]{width:240px}.g20-demo-panel input[type=checkbox]{width:22px;height:22px}"
    ].join("");
    document.head.appendChild(style);
    var layer = document.createElement("div");
    layer.className = "g20-demo";
    layer.innerHTML = '<span class="g20-demo-ready">READY</span><span class="g20-demo-limit">' + (parseInt(value("limit", "80"), 10) || 80)
        + '</span><span class="g20-demo-esp">ESP</span><span class="g20-demo-wheel"></span>'
        // The car lights its own lamps above everything (docs/architecture/display-system.md).
        + '<svg class="g20-demo-lamps" style="position:absolute;left:0;top:0;display:none" width="1920" height="720" fill="none" stroke-width="4" font-family="Arial" font-weight="700" text-anchor="middle">'
        + '<g fill="#35c924"><path d="M555 49L582 23V37H610V61H582V75ZM1370 49L1343 25V37H1316V61H1343V74Z"/><path d="M1813 236Q1820 221 1836 218Q1852 221 1859 236L1849 243H1823Z"/><path d="M1764 181h12v20h-12zM1778 206h16v18h-16z"/></g>'
        + '<g stroke="#e0242c"><path d="M642 30L663 66H622ZM642 42V54M642 58V62"/><circle cx="1564" cy="99" r="14"/><path d="M1545 86Q1538 99 1545 113M1583 86Q1590 99 1583 113M1272 24L1300 64M1286 26a6 6 0 1 1-.1 0M1276 46h20v18h-20z"/></g>'
        + '<g stroke="#f08a1c"><circle cx="31" cy="440" r="14"/><path d="M12 427Q6 440 12 453M50 427Q56 440 50 453M346 80Q336 100 348 115H373Q385 100 375 80M360 84V102M360 107V111"/></g>'
        + '<text x="31" y="447" font-size="20" fill="#f08a1c">A</text><text x="1564" y="106" font-size="20" fill="#e0242c">P</text><text x="1836" y="237" font-size="14" fill="#04140a">EV</text></svg>';
    document.getElementById("g20").appendChild(layer);
    // The car's stack below the page: wallpaper, the car's own graphics, the wallpaper again
    // through Impulse's standard mask, then the map. Places measured on a photo of the stock cluster.
    function boxes(name, list, label) {
        return list.map(function (box, index) {
            return '<div class="' + name + '" style="left:' + box[0] + 'px;top:' + box[1] + 'px;width:' + box[2] + 'px;height:' + box[3] + 'px;background-position:-' + box[0] + 'px -' + box[1] + 'px">' + (label ? label[index] : "") + '</div>';
        }).join("");
    }
    var car = document.createElement("div");
    car.innerHTML = '<div class="g20-demo-back"></div>'
        + boxes("g20-demo-item g20-demo-ring", [[58, 197, 462, 466], [1402, 188, 462, 466]])
        + boxes("g20-demo-item", [[810, 18, 320, 40], [405, 660, 260, 44], [1284, 655, 260, 44], [1603, 671, 80, 34]], ["20:38 &nbsp; P &nbsp; LAMA", "E ▬▬▬ 491 km F", "E ▬▬▬ 13 km F", "HEV"])
        // The car's middle panel, measured on a photo: blue ground, its own car, a lane line and traffic.
        + '<svg class="g20-demo-item" style="position:absolute;left:720px;top:64px" width="554" height="630"><defs><linearGradient id="g20-demo-blue" x2="0" y2="1"><stop stop-color="#0d1a29"/><stop offset=".6" stop-color="#1b324c"/><stop offset="1" stop-color="#10202f"/></linearGradient></defs>'
        + '<rect width="554" height="630" fill="url(#g20-demo-blue)"/><path d="M226 200Q262 300 256 440" fill="none" stroke="#d5dee6" stroke-width="3"/><rect x="118" y="418" width="64" height="58" rx="12" fill="#3a4148"/>'
        + '<path d="M196 470Q206 446 248 446Q290 446 300 470L312 520V580Q310 602 290 602H206Q186 602 184 580V520Z" fill="#dcd6d6"/><path d="M208 474Q248 462 288 474L294 500H202Z" fill="#39414a"/><path d="M190 536H306" stroke="#c2333a" stroke-width="7"/></svg>'
        // What the car draws in its ring: the energy flow of card 0, or a warning.
        + '<svg class="g20-demo-item" style="position:absolute;left:1402px;top:188px" width="462" height="466" fill="none" stroke="#aebfd0" stroke-width="3">'
        + '<rect x="160" y="72" width="138" height="326" rx="46"/><path d="M229 110v130" stroke="#3f8cff" stroke-width="12"/><rect x="210" y="92" width="40" height="28" fill="#aebfd0"/>'
        + '<rect x="214" y="236" width="32" height="48" fill="#2bd18b" stroke="#e6edf4"/><path d="M150 110v42M308 110v42M150 326v42M308 326v42" stroke-width="14"/></svg>'
        + boxes("g20-demo-mask", [[0, 0, 601, 720], [710, 0, 501, 67], [0, 653, 731, 67], [1190, 653, 730, 67]])
        + '<div class="g20-demo-map"></div>';
    document.body.insertBefore(car, document.body.firstChild);
    var map = car.lastChild, wheelShade = layer.querySelector(".g20-demo-wheel");
    var background = !query.has("noback"), carItems = !query.has("noitems");
    function showCar() {
        car.className = "g20-demo-car" + (background ? "" : " no-back") + (carItems ? "" : " no-items");
        window.control("clusterBackground", background);
    }
    showCar();
    function showWheel(on) { wheelShade.className = "g20-demo-wheel" + (on ? " is-on" : ""); }
    showWheel(query.has("wheel"));
    function showLamps(on) { layer.querySelector(".g20-demo-lamps").style.display = on ? "block" : "none"; }
    showLamps(query.has("lamps"));
    if (window.VectorContent) window.VectorContent.demoMap = function (allowed) {
        showMap(mapOn, allowed);
    };
    function showMap(on, allowed) {
        mapOn = on;
        if (allowed === undefined && window.VectorContent) allowed = window.VectorContent.allowed();
        if (allowed === false) on = false;
        drawMap();
        window.control("aaClusterInDash", on);
    }
    // Beside the car's card or a warning, Impulse fades the map out before x 1498.
    var mapOn = false, mapDay = query.has("day"), page = document.getElementById("g20");
    function drawMap() {
        map.className = "g20-demo-map" + (mapOn && (!window.VectorContent || window.VectorContent.allowed()) ? " is-on" : "") + (mapDay ? " is-day" : "") + (/card-native|is-warning/.test(page.className) ? " is-cut" : "");
    }
    new MutationObserver(drawMap).observe(page, { attributes: true, attributeFilter: ["class"] });
    showMap(query.has("map"));
    function fit() { document.body.style.zoom = Math.min(1, window.innerWidth / 1920); }
    window.addEventListener("resize", fit);
    fit();

    var sample = {
        "car.basic.vehicle_speed": value("speed", "72"), "car.basic.engine_speed": value("rpm", "1800"), "car.basic.total_odometer": 18654,
        "car.basic.gear_status": 2, "car.basic.outside_temp": 24, "car.basic.inside_temp": 22, "haval.power.flow": value("flow", "v1|drive|1|1|1"), "car.basic.remain_fuel_percentage": 68,
        "car.ev_info.cur_battery_power_percentage": 74, "car.ev_info.fuel_mode_remain_odometer": 455, "car.ev_info.electric_mode_remain_odometer": 84,
        "car.ev_info.power_battery_voltage": 400, "car.ev_info.cur_charge_current": Number(value("kw", "46")) * 2.5,
        "car.basic.cur_journey_odometer": 56.7, "car.basic.cur_journey_drivetime": 92, "car.basic.cur_journey_avg_fuel_consume": 5.9,
        "car.basic.avg_vehicle_speed_since_startup": 42, "car.basic.accumulated_odometer": 2584.6, "car.basic.accumulated_drivetime": 2850,
        "car.basic.avg_fuel_consumption": 7, "car.basic.vehicle_speed_since_reset": 51,
        "car.ev_info.avg_energy_consume_info_since_startup": 15.2, "car.ev_info.avg_energy_consume_info_since_reset": 17.8,
        "car.basic.tire_pressure_front_left": 250, "car.basic.tire_pressure_front_right": 248,
        "car.basic.tire_pressure_rear_left": 240, "car.basic.tire_pressure_rear_right": 249,
        "car.drive_setting.drive_mode": 1, "car.ev_setting.power_model_config": 0, "car.ev_setting.power_reserve_config": 1,
        "car.ev_setting.charge_soc_target_config": 60, "car.drive_setting.steering_wheel_assist_mode": 1,
        "car.ev_setting.energy_recovery_level": 0, "car.ev.setting.pedal_control_enable": 0, "car.drive_setting.esp_enable": 1,
        "car.hvac.power_mode": 1, "car.hvac.fan_speed": 3, "car.hvac.driver_temperature": 22.5, "car.hvac.cycle_mode": 0, "car.hvac.auto_enable": 1
    };
    Object.keys(sample).forEach(function (key) { window.onDataChanged(key, sample[key]); });
    ["g20Odometer", "g20PowerKw", "g20Temperature", "g20Regen", "g20Traction", "g20Car"].forEach(function (name) { if (query.has(name)) window.onDataChanged("app.preferences." + name, query.get(name)); });
    var ROUTES = {
        "Sem rota": { active: false },
        "Virar à direita": { active: true, turn: "TURN_RIGHT", street: "Rua Mariz e Barros", distance: "210 m", distance_m: 210, remaining_m: 4800, remaining_s: 840 },
        "Faixas": { active: true, turn: "KEEP_LEFT", street: "Av. Engenheiro Heitor Antônio Eiras Garcia", distance: "1,2 km", distance_m: 1200, remaining_m: 124000, remaining_s: 5400, lanes: [[{ s: 1, h: true }], [{ s: 1, h: true }, { s: 5, h: false }], [{ s: 5, h: false }]] },
        "Rotatória": { active: true, turn: "ROUNDABOUT", exit_number: 2, turn_angle: 90, street: "Av. Brasil", distance: "90 m", distance_m: 90, remaining_m: 900, remaining_s: 120 },
        "Só texto (CarPlay)": { active: true, street: "Rua Doutor Caramuru Paes Leme", distance: "150 m", remaining_m: 3100, remaining_s: 600 },
        "Radar": { radar: { active: true, limit_kmh: 60, distance_m: 340, over: true } }
    };
    function showRoute(name) {
        var route = ROUTES[name] || ROUTES["Sem rota"];
        window.onDataChanged("app.navigation.radar", JSON.stringify(route.radar || { active: false }));
        window.onDataChanged("app.navigation.directions", JSON.stringify(route.radar ? { active: false } : route));
    }
    if (!window.VectorContent) showRoute(query.get("route"));
    if (query.has("regen")) window.onDataChanged("car.ev_setting.energy_recovery_level", query.get("regen"));
    if (query.has("pedal")) window.onDataChanged("car.ev.setting.pedal_control_enable", 1);
    if (query.has("color")) window.control("g20Color", query.get("color"));
    if (query.has("warning")) window.control("warningActive", true);
    window.onCardChanged(Number(value("card", "1")));
    if (window.VectorContent) showRoute(query.get("route"));
    // Commands answer at once, so the menu can be tried without a car.
    var answering = true;
    window.Android = {
        savePreference: function (name, next) { if (name === "g20Color") document.querySelector(".g20-demo-panel [data-color]").value = next; },
        updateCarData: function (key, next) { if (answering) window.onDataChanged(key, next); },
        triggerSystemAction: function (action) { if (answering && action === "RESET_DRIVE_INFO") window.onDataChanged("car.basic.accumulated_odometer", 0); }
    };
    // One timer after the other: two keys closer than 50 ms count as one press.
    var script = value("keys", "").split(",").filter(Boolean);
    function nextKey() {
        if (!script.length) return;
        window.onKeyEvent(script.shift());
        window.setTimeout(nextKey, 80);
    }
    window.setTimeout(nextKey, 80);
    var wheel = { ArrowUp: "UP", ArrowDown: "DOWN", Enter: "ENTER", Escape: "BACK" };
    window.addEventListener("keydown", function (event) {
        if (wheel[event.key]) event.preventDefault();
        if (["0", "1", "3"].indexOf(event.key) >= 0) window.onCardChanged(Number(event.key));
        else if (wheel[event.key]) window.onKeyEvent(wheel[event.key] + (event.shiftKey && !/^Arrow/.test(event.key) ? "_LONG" : ""));
    });

    // ---- test panel ----
    var panel = document.createElement("div");
    panel.className = "g20-demo-panel";
    function button(label, attribute, data) { return '<button data-' + attribute + '="' + data + '">' + label + '</button>'; }
    function range(label, name, min, max) {
        return '<label>' + label + '<input type="range" data-range="' + name + '" min="' + min + '" max="' + max + '" value="' + value(name, { speed: 72, kw: 46, rpm: 1800, fuel: 68 }[name]) + '"><output></output></label>';
    }
    function check(label, name, on) { return '<label><input type="checkbox" data-check="' + name + '"' + (on ? " checked" : "") + '>' + label + '</label>'; }
    panel.innerHTML = '<div><b>Volante</b>' + button("▲", "key", "UP") + button("▼", "key", "DOWN") + button("OK", "key", "ENTER") + button("Segurar OK", "key", "ENTER_LONG")
        + button("↩ Voltar", "key", "BACK") + button("Segurar ↩", "key", "BACK_LONG") + '</div><div><b>Tela</b>' + button("Menu (card 1)", "card", 1) + button("Clima (card 3)", "card", 3)
        + button("Tela do carro (card 0)", "card", 0) + '<select data-color>' + window.G20Colors.PALETTES.map(function (palette) { return "<option>" + palette.name + "</option>"; }).join("") + '</select></div><div><b>Estado</b>'
        + check("Mapa", "map", query.has("map")) + check("Mapa claro", "day", query.has("day")) + check("Fundo do tema", "back", background) + check("Itens originais do carro", "items", carItems) + check("Luzes", "lamps", query.has("lamps")) + check("Volante", "wheel", query.has("wheel")) + check("Aviso do carro", "warning", query.has("warning")) + check("Carro não responde", "mute", false) + '</div><div><b>Leituras</b>'
        + range("km/h", "speed", 0, 190) + range("kW", "kw", -50, 140) + range("RPM", "rpm", 0, 7000) + range("Combustível %", "fuel", 0, 100) + '</div>';
    // The theme's settings, as in Telas, and what drives the wheels.
    var choices = [["Hodômetro", "app.preferences.g20Odometer", [["Sim", "true"], ["Não", "false"]]], ["kW", "app.preferences.g20PowerKw", [["Sim", "true"], ["Não", "false"]]]].concat(
        [["Temperatura", "g20Temperature"], ["Regen", "g20Regen"], ["Tração", "g20Traction"], ["Carro", "g20Car"]].map(function (item) {
            return [item[0], "app.preferences." + item[1], window.G20Status ? window.G20Status.OPTIONS[item[1]].map(function (option) { return [option, option]; }) : []];
        }), [["Nível de regen", "car.ev_setting.energy_recovery_level", [["Normal", 0], ["Baixa", 2], ["Alta", 1]]],
        ["Rodas", "haval.power.flow", [["4x4", "v1|hybrid|1|1|1"], ["Dianteira", "v1|ev|0|1|0"], ["Traseira", "v1|ev|0|0|1"], ["Regenerando", "v1|regen|0|-1|-1"], ["Parado", "v1|idle|0|0|0"], ["Sem dados", ""]]]]);
    if (window.G20Status) {
        [["Opções", choices.slice(0, 5)], ["Simular", choices.slice(5)]].forEach(function (line) {
        var settings = document.createElement("div");
        settings.innerHTML = "<b>" + line[0] + "</b>" + line[1].map(function (choice) {
            return "<label>" + choice[0] + '&nbsp;<select data-send="' + choice[1] + '">' + choice[2].map(function (option) { return '<option value="' + option[1] + '">' + option[0] + "</option>"; }).join("") + "</select></label>";
        }).join("");
        panel.appendChild(settings);
        });
    }
    if (document.getElementById("g20-tbt")) {
        panel.lastChild.insertAdjacentHTML("beforeend", "<label>Navegação&nbsp;<select data-route>" + Object.keys(ROUTES).map(function (name) { return "<option" + (name === query.get("route") ? " selected" : "") + ">" + name + "</option>"; }).join("") + "</select></label>");
    }
    document.body.appendChild(panel);
    var apply = {
        speed: function (next) { window.onDataChanged("car.basic.vehicle_speed", next); },
        kw: function (next) { window.onDataChanged("car.ev_info.cur_charge_current", next * 2.5); },
        rpm: function (next) { window.onDataChanged("car.basic.engine_speed", next); },
        fuel: function (next) { window.onDataChanged("car.basic.remain_fuel_percentage", next); },
        map: showMap,
        day: function (on) { mapDay = on; drawMap(); },
        back: function (on) { background = on; showCar(); },
        items: function (on) { carItems = on; showCar(); },
        wheel: showWheel,
        lamps: showLamps,
        warning: function (on) { window.control("warningActive", on); },
        mute: function (on) { answering = !on; }
    };
    Array.prototype.forEach.call(panel.querySelectorAll("[data-range]"), function (input) { input.nextSibling.textContent = input.value; });
    panel.querySelector("[data-color]").value = value("color", window.G20Colors.PALETTES[0].name);
    panel.addEventListener("click", function (event) {
        var key = event.target.getAttribute("data-key"), card = event.target.getAttribute("data-card");
        if (key) window.onKeyEvent(key);
        if (card) window.onCardChanged(Number(card));
        if (key || card) event.target.blur();
    });
    panel.addEventListener("input", function (event) {
        var input = event.target, name = input.getAttribute("data-range") || input.getAttribute("data-check");
        if (input.hasAttribute("data-send")) window.onDataChanged(input.getAttribute("data-send"), input.value);
        else if (input.hasAttribute("data-route")) showRoute(input.value);
        else if (input.hasAttribute("data-color")) window.control("g20Color", input.value);
        else if (typeof apply[name] === "function") {
            if (input.type === "checkbox") apply[name](input.checked);
            else { input.nextSibling.textContent = input.value; apply[name](Number(input.value)); }
        }
    });
    panel.addEventListener("change", function (event) { event.target.blur(); });
})();
