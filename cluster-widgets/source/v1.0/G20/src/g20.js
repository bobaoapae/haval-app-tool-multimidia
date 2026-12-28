(function () {
    "use strict";

    var root = document.getElementById("g20");
    if (!root) return;
    var shared = window.G20Shared;
    var disposed = false, renderFrame = null, clockTimer = null, beatTimer = null;
    var subscribed = [];
    var received = Object.create(null);     // keys the bridge has already pushed
    var canonical = Object.create(null);    // fields that have had a contract reading

    var KEYS = {
        "car.basic.vehicle_speed": "speed",
        "car.basic.engine_speed": "rpm",
        "car.basic.total_odometer": "odometer",
        "car.basic.gear_status": "gear",
        "car.basic.outside_temp": "outsideTemp",
        "car.basic.inside_temp": "insideTemp",
        "haval.power.flow": "flow",
        "car.configure.default_temp_unit": "tempUnit",
        "car.basic.remain_fuel_percentage": "fuel",
        "car.ev_info.cur_battery_power_percentage": "battery",
        "car.ev_info.fuel_mode_remain_odometer": "fuelRange",
        "car.ev_info.electric_mode_remain_odometer": "batteryRange",
        "car.ev_info.power_battery_voltage": "voltage",
        "car.ev_info.cur_charge_current": "current",
        "car.ev_info.energy_output_percentage": "share",
        "car.basic.cur_journey_odometer": "tripADistance",
        "car.basic.cur_journey_drivetime": "tripATime",
        "car.basic.cur_journey_avg_fuel_consume": "tripAConsumption",
        "car.basic.avg_vehicle_speed_since_startup": "tripASpeed",
        "car.basic.accumulated_odometer": "tripBDistance",
        "car.basic.accumulated_drivetime": "tripBTime",
        "car.basic.avg_fuel_consumption": "tripBConsumption",
        "car.basic.vehicle_speed_since_reset": "tripBSpeed",
        "car.ev_info.avg_energy_consume_info_since_startup": "tripAEnergy",
        "car.ev_info.avg_energy_consume_info_since_reset": "tripBEnergy",
        "car.basic.tire_pressure_front_left": "tireFL",
        "car.basic.tire_pressure_front_right": "tireFR",
        "car.basic.tire_pressure_rear_left": "tireRL",
        "car.basic.tire_pressure_rear_right": "tireRR",
        "car.drive_setting.drive_mode": "driveMode",
        "car.ev_setting.power_model_config": "propulsion",
        "car.ev_setting.power_reserve_config": "reserve",
        "car.ev_setting.charge_soc_target_config": "reserveSoc",
        "car.drive_setting.steering_wheel_assist_mode": "steer",
        "car.ev_setting.energy_recovery_level": "regen",
        "car.ev.setting.pedal_control_enable": "onePedal",
        "car.drive_setting.esp_enable": "esp",
        "car.hvac.power_mode": "acPower",
        "car.hvac.fan_speed": "acFan",
        "car.hvac.driver_temperature": "acTemp",
        "car.hvac.cycle_mode": "acRecycle",
        "car.hvac.auto_enable": "acAuto"
    };
    // Old names the host still pushes through control(). They only fill a field until its
    // contract key has been read once: they carry rounded or translated values.
    var ALIASES = {
        carSpeed: "speed", engineRPM: "rpm", odometer: "odometer", gearState: "gear", outside_temp: "outsideTemp", inside_temp: "insideTemp", tempUnit: "tempUnit",
        fuelPercent: "fuel", batteryPercent: "battery", fuelRange: "fuelRange", batteryRange: "batteryRange",
        drivingMode: "driveMode", evMode: "propulsion", steerMode: "steer", regenMode: "regen", espStatus: "esp",
        onepedal: "onePedal", hevReserve: "reserve",
        power: "acPower", fan: "acFan", temp: "acTemp", recycle: "acRecycle", auto: "acAuto"
    };
    // Where the picture under the theme comes from, and whether the car has a warning up.
    var FLAGS = {
        carPlayInDash: true, projectionMirrorInDash: true, aaClusterInDash: true, carPlayClusterInDash: true,
        appInDash: true, clusterBackground: true, warningActive: true, warningDismissed: true
    };
    var ENUMS = {
        gear: { 0: "N", 1: "N", 2: "D", 3: "P", 4: "R" },
        driveMode: { 0: "NORMAL", 1: "SPORT", 2: "ECO", 3: "NEVE", 4: "AREIA", 5: "LAMA", 11: "AWD" },
        propulsion: { 0: "HEV", 1: "EVP", 3: "EV" },
        steer: { 0: "NORMAL", 1: "ESPORTIVA", 2: "CONFORTO" },
        regen: { 0: "NORMAL", 1: "ALTO", 2: "BAIXO" },
        esp: { 0: "OFF", 1: "ON" }
    };
    var RANGES = {
        fuel: [0, 100], battery: [0, 100], reserveSoc: [0, 100], acTemp: [16, 32], acFan: [0, 7], reserve: [1, 2],
        acPower: [0, 1], acAuto: [0, 1], acRecycle: [0, 1], onePedal: [0, 1], tempUnit: [0, 1],
        outsideTemp: [-60, 160], insideTemp: [-60, 160], current: [-Infinity, Infinity], share: [-150, 150]
    };
    // The cluster maps are asked for while the phone session is active.
    var SESSIONS = {
        "app.androidauto.session": "setAaClusterMapEnabled",
        "app.carplay.session": "setCarPlayClusterMapEnabled"
    };
    var SPEED_PREFERENCES = {
        "app.preferences.enableSpeedAdjustment": "enabled",
        "app.preferences.speedAdjustmentOffset": "offset"
    };
    var TBT = { directions: "app.navigation.directions", radar: "app.navigation.radar" };

    var state = Object.create(null), flags = Object.create(null), sessions = Object.create(null);
    Object.keys(KEYS).forEach(function (key) { state[KEYS[key]] = null; });
    var speedAdjustment = { enabled: false, offset: 0 };

    function call(method) {
        var bridge = window.Android;
        if (!bridge || typeof bridge[method] !== "function") return undefined;
        try { return bridge[method].apply(bridge, Array.prototype.slice.call(arguments, 1)); } catch (error) { return undefined; }
    }

    function numberOrNull(value) {
        if (typeof value === "string" && value.trim() === "") return null;
        if (typeof value !== "number" && typeof value !== "string") return null;
        var parsed = Number(value);
        return Number.isFinite(parsed) ? parsed : null;
    }

    function truthy(value) { return value === true || value === 1 || value === "1" || value === "true"; }

    function normalize(field, value) {
        if (field === "flow") return window.G20Status ? window.G20Status.parseFlow(value) : null;
        if (value === true || value === false) value = value ? 1 : 0;
        var number = numberOrNull(value);
        var labels = ENUMS[field];
        if (labels) {
            if (number !== null) return Object.prototype.hasOwnProperty.call(labels, number) ? number : null;
            var label = String(value === null || value === undefined ? "" : value).trim().toUpperCase();
            if (field === "propulsion" && /^HEV (?:INTELIGENTE|PRIORIDADE \d+%)$/.test(label)) label = "HEV";
            if (field === "esp" && (label === "ATIVO" || label === "INATIVO")) label = label === "ATIVO" ? "ON" : "OFF";
            var found = Object.keys(labels).filter(function (key) { return labels[key] === label; });
            return found.length ? Number(found[0]) : null;
        }
        if (field === "tempUnit" && (value === "°C" || value === "°F")) return value === "°F" ? 1 : 0;
        if (number === null) return null;
        // -1 and 255 are the car's "no reading" for this sensor.
        if ((field === "outsideTemp" || field === "insideTemp") && (number === -1 || number === 255)) return null;
        var range = RANGES[field] || [0, Infinity];
        return number >= range[0] && number <= range[1] ? number : null;
    }

    // The dial shows what the HUD shows: the shared v1.0 calibration plus the driver's setting.
    function shownSpeed() {
        if (state.speed === null) return null;
        var adjusted = Number(shared.getAdjustedSpeed(state.speed, speedAdjustment.enabled, speedAdjustment.offset));
        return Number.isFinite(adjusted) ? adjusted : state.speed;
    }

    function power() {
        return state.voltage === null || state.current === null ? null : state.voltage * state.current / 1000;
    }

    // Share of the dial's power scale. The car's own share (as its cluster and the HUD show it) is
    // already scaled to the model; volts x amps against G20's fixed ends is only the stand-in until
    // it arrives. VectorGT has its own dial and shows kW only.
    function powerPercent() {
        if (state.share !== null) return Math.max(-100, Math.min(100, state.share));
        return window.G20Geometry ? window.G20Geometry.powerPercent(power())
            : window.G20Gauges.percent ? window.G20Gauges.percent(power()) : null;   // R&R has neither
    }

    // What the right needle shows: the share above, carried back onto the dial's kW ends.
    function dialPower() {
        var G = window.G20Geometry, percent = powerPercent();
        if (!G || state.share === null || percent === null) return power();
        return percent * (percent < 0 ? G.MAX_REGEN : G.MAX_POWER) / 100;
    }

    // VectorGT: the car sends the battery current once a second, but its own share of the power scale several times
    // a second. The dial and the percentage follow that share. The kW starts from each measured value and moves with
    // the share until the next one. Both glide there in steps of 100 ms, and nothing runs once they have arrived.
    // Averages, extremes and the graph's history keep to what was measured.
    var GLIDE_MS = 100, STALE_MS = 1500;
    var live = window.G20Geometry || !window.G20Gauges.percent ? null : { kw: null, share: null, anchor: null, waitFrom: 0, timer: null };
    function shareToKw(share) { return share * (share < 0 ? .5 : 1.4); }
    function livePower() { return live ? live.kw : power(); }
    function liveShare() { return live ? live.share : powerPercent(); }
    function measured(field) {
        if (!live) return;
        if (field !== "current" && field !== "share" && field !== "voltage") return;
        if (field === "current") live.anchor = state.share;
        // The wait for the next current starts with it, or with the first change after a steady stretch.
        if (field === "current" || live.timer === null) live.waitFrom = Date.now();
        if (live.anchor === null) live.anchor = state.share;
        if (live.timer === null) glide();
    }
    function approach(now, target) {
        if (now === null || target === null) return target;
        return Math.abs(target - now) < .5 ? target : now + (target - now) * .6;
    }
    function glide() {
        live.timer = null;
        if (disposed) return;
        // A current that stopped changing is still the current: let go of the share it started from.
        if (Date.now() - live.waitFrom > STALE_MS) live.anchor = state.share;
        var kw = power(), share = powerPercent();
        if (kw !== null && state.share !== null) kw += shareToKw(state.share) - shareToKw(live.anchor);
        var nextKw = approach(live.kw, kw), nextShare = approach(live.share, share);
        if (nextKw !== live.kw || nextShare !== live.share) { live.kw = nextKw; live.share = nextShare; schedule(); }
        if (nextKw !== kw || nextShare !== share || live.anchor !== state.share) live.timer = window.setTimeout(glide, GLIDE_MS);
    }

    function warningVisible() { return Boolean(flags.warningActive && !flags.warningDismissed); }

    var elements = Object.create(null);
    Array.prototype.forEach.call(root.querySelectorAll("[id]"), function (node) { elements[node.id] = node; });
    var gauges = window.G20Gauges.create({ mount: elements["g20-gauges"] });
    var menu = null;
    var colors = window.G20Colors.create({ root: root, onChange: function () { if (menu) menu.render(); } });
    menu = window.G20Menu.create({
        root: root, mount: elements["g20-menu"], state: state, colors: colors,
        speed: shownSpeed, power: livePower, measuredPower: power, powerPercent: liveShare, warning: warningVisible
    });

    // Optional readings with their own settings. VectorGT runs this file without them.
    var status = window.G20Status ? window.G20Status.create({ root: root, state: state, power: livePower, powerPercent: liveShare }) : null;

    // Turn-by-turn. G20 draws its own (<TurnByTurn owner="theme"/>): the shared card's logic inside
    // #g20-tbt, with the look in g20.css. VectorGT leaves it to Impulse and mounts the shared card
    // only on an app older than bridge 1.0.3. If the driver gives the card to Impulse, so do we.
    var tbt = null;
    if (!shared.hostOwnsTurnByTurn(window.Android)) {
        tbt = shared.createTbtCard();
        if (!elements["g20-tbt"]) tbt.element.classList.add("g20-tbt");
        (elements["g20-tbt"] || root).appendChild(tbt.element);
    }

    // With a route or a speed camera to show, the gear makes room: small, under the card and its lanes.
    function showRoute() {
        if (!elements["g20-tbt"]) return;
        var lanes = tbt.element.querySelector(".dashboard-tbt-lanes");
        root.classList.toggle("has-route", tbt.element.style.display !== "none");
        root.classList.toggle("has-lanes", lanes.style.display !== "none");
        root.classList.toggle("is-speeding", tbt.element.classList.contains("is-over"));
    }

    function text(id, value) {
        var next = String(value);
        if (elements[id] && elements[id].textContent !== next) elements[id].textContent = next;
    }

    function whole(value) { return value === null ? "--" : String(Math.round(value) || 0); }

    function render() {
        renderFrame = null;
        if (disposed) return;
        var speed = shownSpeed();
        var drive = state.driveMode === null ? "" : ENUMS.driveMode[state.driveMode];
        text("g20-speed", whole(speed));
        root.classList.toggle("speed-three", speed !== null && Math.round(speed) >= 100);
        gauges.set(speed, live ? live.kw : dialPower(), live ? live.share : undefined);
        if (gauges.setRpm) gauges.setRpm(state.rpm);
        gauges.setLevels(state.fuel, state.battery);
        text("g20-fuel", state.fuel === null ? "--" : whole(state.fuel) + "%");
        text("g20-battery", state.battery === null ? "--" : whole(state.battery) + "%");
        text("g20-fuel-range", whole(state.fuelRange));
        text("g20-battery-range", whole(state.batteryRange));
        text("g20-gear", state.gear === null ? "--" : ENUMS.gear[state.gear]);
        text("g20-mode", drive || "--");
        if (root.getAttribute("data-drive") !== drive) root.setAttribute("data-drive", drive);
        text("g20-propulsion", state.propulsion === null ? "--" : ENUMS.propulsion[state.propulsion]);
        text("g20-outside", state.outsideTemp === null ? "--" : whole(state.outsideTemp) + (state.tempUnit === 1 ? "°F" : "°C"));
        text("g20-odometer", whole(state.odometer));
        var kilowatts = livePower(), recovering = kilowatts !== null && Math.round(kilowatts) < 0;
        if (elements["g20-kw"]) {
            text("g20-kw", whole(kilowatts) + " kW");
            elements["g20-kw"].classList.toggle("is-regen", recovering);
        }
        // The right dial gives way to the car's card, so its two readings move beside it.
        if (elements["g20-aside"]) {
            text("g20-aside-rpm", state.rpm === null ? "--" : (state.rpm / 1000).toFixed(1).replace(".", ","));
            var share = powerPercent();
            text("g20-aside-percent", whole(share));
            elements["g20-aside"].classList.toggle("is-regen", share !== null && Math.round(share) < 0);
            elements["g20-aside"].classList.toggle("is-engine-off", !(state.rpm > 0));
        }
        // With a map or app below, the sides fade into it; otherwise they cover the car's dials.
        root.classList.toggle("is-projecting", Boolean(flags.carPlayInDash || flags.projectionMirrorInDash
            || flags.aaClusterInDash || flags.carPlayClusterInDash || flags.appInDash));
        root.classList.toggle("has-background", Boolean(flags.clusterBackground));
        root.classList.toggle("is-warning", warningVisible());
        if (status) status.render();
        menu.render(true);
    }

    function schedule() {
        if (!disposed && renderFrame === null) renderFrame = window.requestAnimationFrame(render);
    }

    function update(key, value, fromControl) {
        if (disposed) return;
        if (key === "clusterEnabled") { shared.applyClusterVisibility(value); return; }
        if (SESSIONS[key]) {
            received[key] = true;
            var session = String(value === null || value === undefined ? "" : value).trim().toLowerCase();
            if (sessions[key] === session) return;
            sessions[key] = session;
            if (menu.navigation) menu.navigation.session(SESSIONS[key], session === "active", call);
            else call(SESSIONS[key], session === "active");
            return;
        }
        if (SPEED_PREFERENCES[key]) {
            if (SPEED_PREFERENCES[key] === "enabled") speedAdjustment.enabled = truthy(value);
            else speedAdjustment.offset = numberOrNull(value) || 0;
            schedule();
            return;
        }
        if (key === TBT.directions && (tbt || (status && status.route))) {
            received[key] = true;
            var route = shared.parseNavigationDirections(value) || {};
            if (status && status.route) status.route(route);
            if (tbt) { tbt.update(route); showRoute(); }
            return;
        }
        if (tbt && key === TBT.radar) { received[key] = true; tbt.setRadar(shared.parseRadarAlert(value)); showRoute(); return; }
        if (FLAGS[key]) {
            received[key] = true;
            var on = truthy(value) || (key === "appInDash" && (value === "left" || value === "right"));
            if (flags[key] !== on) { flags[key] = on; schedule(); }
            return;
        }
        colors.update(key, value, fromControl);
        if (status && status.update(key, value)) { schedule(); return; }
        var field = KEYS[key] || (fromControl ? ALIASES[key] : undefined);
        if (!field) return;
        if (KEYS[key]) received[key] = canonical[field] = true;
        else if (canonical[field]) return;
        var next = normalize(field, value);
        menu.confirm(field, next);
        if (state[field] === next) return;
        state[field] = next;
        measured(field);
        schedule();
    }

    function subscribe() {
        var available;
        try { available = JSON.parse(call("getAvailableKeys") || "[]"); } catch (error) { return; }
        if (!Array.isArray(available)) return;
        var wanted = Object.keys(KEYS).concat(Object.keys(FLAGS), Object.keys(SESSIONS), tbt ? [TBT.directions, TBT.radar] : status && status.route ? [TBT.directions] : []);
        var data = wanted.filter(function (key) { return available.indexOf(key) !== -1; });
        subscribed = data.concat(colors.keys, status ? status.keys : [], Object.keys(SPEED_PREFERENCES));
        call("subscribe", JSON.stringify(subscribed));
        // Anything the bridge pushed while subscribing is newer than this snapshot.
        data.forEach(function (key) {
            if (received[key]) return;
            var value = call("getCarData", key);
            if (value !== undefined && value !== null && value !== "") update(key, value, false);
        });
    }

    function tick() {
        if (disposed) return;
        var now = new Date();
        text("g20-clock", String(now.getHours()).padStart(2, "0") + ":" + String(now.getMinutes()).padStart(2, "0"));
        clockTimer = window.setTimeout(tick, 60000 - (now.getSeconds() * 1000 + now.getMilliseconds()));
    }

    window.onDataChanged = function (key, value) { update(key, value, false); };
    window.control = function (key, value) { update(key, value, true); };
    window.onCardChanged = function (cardId) { if (!disposed) menu.onCardChanged(cardId); };
    window.onKeyEvent = function (keyName) { if (!disposed) menu.onKeyEvent(keyName); };
    // Entry points of the old themes. A v1.0 theme follows onCardChanged instead.
    window.showScreen = function () {};
    window.focus = function () {};
    window.cleanup = function () {
        if (disposed) return;
        disposed = true;
        menu.cleanup();
        gauges.cleanup();
        colors.cleanup();
        if (renderFrame !== null) window.cancelAnimationFrame(renderFrame);
        window.clearTimeout(clockTimer);
        if (live) window.clearTimeout(live.timer);
        window.clearInterval(beatTimer);
        window.removeEventListener("pagehide", window.cleanup);
        if (subscribed.length) call("unsubscribe", JSON.stringify(subscribed));
        subscribed = [];
        window.dispatchEvent(new CustomEvent("g20-cleanup"));
    };
    window.addEventListener("pagehide", window.cleanup);

    speedAdjustment.enabled = truthy(call("getPreference", "enableSpeedAdjustment", "false"));
    speedAdjustment.offset = numberOrNull(call("getPreference", "speedAdjustmentOffset", "0")) || 0;
    // A dial may reserve space above and below the projected app.
    var bounds = window.G20Gauges.appBounds || [0, 0, 1920, 720];
    call("setAppDefaultDimensions", bounds[0], bounds[1], bounds[2], bounds[3]);
    menu.onCardChanged(0);
    subscribe();
    schedule();
    tick();
    beatTimer = window.setInterval(function () { call("heartbeat"); menu.sample(); }, 2000);
})();
