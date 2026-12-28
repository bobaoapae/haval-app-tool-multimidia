(function () {
    "use strict";

    // The optional readings and their settings (theme.xml): odometer, power in kW, temperatures, regeneration
    // level, driven wheels and the car's body. Each one is a class or a text on elements that are always there, so
    // a change of setting never rebuilds anything. Options must match <options> in theme.xml; the
    // first one listed here is the default.
    var OPTIONS = {
        g20Odometer: ["true", "false"],
        g20PowerKw: ["true", "false"],
        g20Temperature: ["Externa", "Interna", "Externa e Interna", "Nenhuma"],
        g20Regen: ["Barras e Texto", "Barras", "Nenhum"],
        g20Traction: ["Ícone e Texto", "Ícone", "Texto", "Nenhum"],
        g20Car: ["H6", "H6 GT"]
    };
    var PREFIX = "app.preferences.";
    var REGEN_BARS = { 2: 1, 0: 2, 1: 3 };          // the car's codes: 2 low, 0 normal, 1 high
    var REGEN_LABELS = { 2: "BAIXA", 0: "NORMAL", 1: "ALTA" };
    // The bars run along the inside of the dial below 0 kW, where recovered power shows.
    var REGEN_FROM = 0.06, REGEN_TO = 0.235, REGEN_DEPTH = 62, REGEN_GAP = 0.008;
    var SVG = "http://www.w3.org/2000/svg";

    function find(name, value) {
        var wanted = String(value === null || value === undefined ? "" : value).trim().toLowerCase();
        if (OPTIONS[name][0] === "true" && (wanted === "1" || wanted === "0")) wanted = wanted === "1" ? "true" : "false";
        return OPTIONS[name].filter(function (option) { return option.toLowerCase() === wanted; })[0] || null;
    }

    // `v1|state|ice|front|rear`; an axle is 1 driving, -1 recovering, 0 resting.
    function parseFlow(value) {
        var parts = typeof value === "string" ? value.split("|") : [];
        if (parts[0] !== "v1" || parts.length < 5) return null;
        return { front: Math.sign(Number(parts[3])) || 0, rear: Math.sign(Number(parts[4])) || 0 };
    }

    function create(options) {
        var root = options.root, state = options.state;
        var chosen = Object.create(null);
        var el = Object.create(null);
        ["temps", "regen", "traction", "wheels"].forEach(function (id) { el[id] = document.getElementById("g20-" + id); });

        Object.keys(OPTIONS).forEach(function (name) {
            var stored = null;
            try { stored = window.Android && find(name, window.Android.getPreference(name, OPTIONS[name][0])); } catch (error) {}
            chosen[name] = stored || OPTIONS[name][0];
        });

        var right = window.G20Geometry.dial(true);
        var svg = document.createElementNS(SVG, "svg");
        svg.setAttribute("class", "g20-regen-bars g20-yields-live");
        svg.setAttribute("width", "1920");
        svg.setAttribute("height", "720");
        svg.setAttribute("viewBox", "0 0 1920 720");
        var bars = [0, 1, 2].map(function (index) {
            // The first bar is the one next to 0 kW: more of them reach further down the dial.
            var size = (REGEN_TO - REGEN_FROM) / 3, top = REGEN_TO - size * index;
            var bar = document.createElementNS(SVG, "path");
            bar.setAttribute("d", right.along(top, top - size + REGEN_GAP, REGEN_DEPTH));
            svg.appendChild(bar);
            return bar;
        });
        root.appendChild(svg);

        function text(node, value) { if (node.textContent !== value) node.textContent = value; }
        function degrees(value) { return value === null ? "--" : String(Math.round(value) || 0) + (state.tempUnit === 1 ? "°F" : "°C"); }

        return {
            keys: Object.keys(OPTIONS).map(function (name) { return PREFIX + name; }),
            update: function (key, value) {
                var name = key.indexOf(PREFIX) === 0 ? key.slice(PREFIX.length) : key;
                if (!Object.prototype.hasOwnProperty.call(OPTIONS, name)) return false;
                chosen[name] = find(name, value) || chosen[name];
                return true;
            },
            render: function () {
                root.classList.toggle("no-odometer", chosen.g20Odometer === "false");
                root.classList.toggle("is-gt", chosen.g20Car === "H6 GT");
                root.classList.toggle("no-kw", chosen.g20PowerKw === "false");

                var temperature = chosen.g20Temperature;
                var shown = [];
                if (/^Externa/.test(temperature)) shown.push("EXT " + degrees(state.outsideTemp));
                if (/Interna$/.test(temperature)) shown.push("INT " + degrees(state.insideTemp));
                text(el.temps, shown.join("   "));

                var onePedal = state.onePedal === 1;
                var count = chosen.g20Regen === "Nenhum" || (state.regen === null && !onePedal) ? 0 : onePedal ? 3 : REGEN_BARS[state.regen];
                var power = options.power();
                svg.classList.toggle("is-off", count === 0);
                svg.classList.toggle("is-recovering", power !== null && Math.round(power) < 0);
                bars.forEach(function (bar, index) { bar.setAttribute("class", index < count ? "is-on" : ""); });
                text(el.regen, count && chosen.g20Regen === "Barras e Texto" ? "REGEN " + (onePedal ? "1-PEDAL" : REGEN_LABELS[state.regen]) : "");

                // No wheels without a reading: grey ones would claim that nothing drives the car.
                var traction = chosen.g20Traction;
                var flow = traction === "Nenhum" ? null : state.flow;
                el.wheels.classList.toggle("is-off", !flow || traction === "Texto");
                ["front", "rear"].forEach(function (axle) {
                    var turn = flow ? flow[axle] : 0;
                    el.wheels.classList.toggle(axle + "-drives", turn > 0);
                    el.wheels.classList.toggle(axle + "-recovers", turn < 0);
                });
                var driven = flow ? (flow.front > 0 ? 1 : 0) + (flow.rear > 0 ? 1 : 0) : 0;
                el.traction.hidden = !flow || traction === "Ícone";
                text(el.traction, !el.traction.hidden && driven ? (driven === 2 ? "4x4" : "4x2") : "");
                el.traction.classList.toggle("is-both", driven === 2);
            }
        };
    }

    window.G20Status = { create: create, parseFlow: parseFlow, OPTIONS: OPTIONS };
})();
