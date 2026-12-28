(function () {
    "use strict";

    // Three SVG layers. What never moves is drawn once, below (bands, glow) and above (rims, scales)
    // the moving one, which holds only the fills and the needles. Nothing that moves carries a
    // filter, a shadow or a blend mode.
    var NS = "http://www.w3.org/2000/svg";
    var FRAME_MS = 33;      // 30 fps is enough for a needle and halves the WebView work
    var EASE_MS = 160;
    // One bar per 1000 rpm along the power part of the right dial, behind its numbers.
    var RPM_BARS = 7, RPM_FROM = 0.318, RPM_TO = 0.955, RPM_DEPTH = 61, RPM_GAP = 0.012;
    var LABEL_INSET = 65;   // scale numbers sit inside the band, as in the real cluster

    function node(name, attributes, parent, text) {
        var element = document.createElementNS(NS, name);
        Object.keys(attributes || {}).forEach(function (key) { element.setAttribute(key, attributes[key]); });
        if (text !== undefined) element.textContent = text;
        if (parent) parent.appendChild(element);
        return element;
    }

    function layer(className) {
        return node("svg", { viewBox: "0 0 1920 720", width: 1920, height: 720, "class": className, "aria-hidden": "true" });
    }

    function gradient(defs, id, y1, y2, stops) {
        var element = node("linearGradient", { id: id, gradientUnits: "userSpaceOnUse", x1: 0, y1: y1, x2: 0, y2: y2 }, defs);
        stops.forEach(function (stop) {
            node("stop", { offset: stop[0], style: "stop-color:" + stop[1] + ";stop-opacity:" + (stop[2] === undefined ? 1 : stop[2]) }, element);
        });
    }

    function scale(group, dial, marks) {
        marks.forEach(function (mark) {
            var a = dial.inward(mark.ratio, 4), b = dial.inward(mark.ratio, mark.label === undefined ? 13 : 24);
            if (!mark.end) node("line", { x1: a.x.toFixed(1), y1: a.y.toFixed(1), x2: b.x.toFixed(1), y2: b.y.toFixed(1), "class": mark.label === undefined ? "g20-tick is-minor" : "g20-tick" }, group);
            if (mark.label === undefined) return;
            var p = dial.inward(mark.ratio, LABEL_INSET);
            node("text", { x: (p.x + (mark.dx || 0)).toFixed(1), y: (p.y + (mark.dy || 0)).toFixed(1), "class": "g20-scale-label" }, group, mark.label);
        });
    }

    function create(options) {
        var G = window.G20Geometry;
        var mount = options.mount;
        var left = G.dial(false), right = G.dial(true);
        var fuel = G.side(false), battery = G.side(true);
        var frame = null, lastFrame = 0, disposed = false;
        var target = { speed: 0, power: 0 }, shown = { speed: 0, power: 0 };
        var drawn = Object.create(null);

        // ---- static layer ----
        var back = layer("g20-static");
        var defs = node("defs", {}, back);
        gradient(defs, "g20-band", 690, 94, [["0%", "var(--g20-deep)", 0.5], ["55%", "var(--g20-primary)", 0.2], ["100%", "var(--g20-light)", 0.12]]);
        gradient(defs, "g20-band-regen", 690, 480, [["0%", "#087644", 0.45], ["100%", "#18d779", 0.12]]);
        gradient(defs, "g20-track", 690, 94, [["0%", "var(--g20-deep)"], ["35%", "var(--g20-primary)"], ["70%", "var(--g20-light)"], ["100%", "var(--g20-primary)"]]);
        var blur = node("filter", { id: "g20-glow", x: "-20%", y: "-20%", width: "140%", height: "140%" }, defs);
        node("feGaussianBlur", { stdDeviation: 7 }, blur);

        // Over a map (g20.css shows these only then): black outside the dial, and a shadow that is dark
        // at its curve and clears towards the middle. The rest of the dial is the map.
        [[0, 22], [1, 48]].forEach(function (entry) {
            node("feGaussianBlur", { stdDeviation: entry[1] }, node("filter", { id: "g20-hug-" + entry[0], filterUnits: "userSpaceOnUse", x: 0, y: 0, width: 1920, height: 720 }, defs));
        });
        [left, right].forEach(function (dial, index) {
            var edge = index ? 1920 : 0, way = index ? -1 : 1;
            var fade = node("linearGradient", { id: "g20-outside-" + index, gradientUnits: "userSpaceOnUse", x1: edge + way * 330, y1: 0, x2: edge + way * 655, y2: 0 }, defs);
            [["0%", 1], ["30%", 0.82], ["50%", 0.5], ["70%", 0.18], ["100%", 0]].forEach(function (stop) { node("stop", { offset: stop[0], "stop-color": "#000", "stop-opacity": stop[1] }, fade); });
            var sides = node("g", { "class": "g20-map-side" + (index ? " g20-yields-live" : "") }, back);
            node("path", { d: dial.outside, fill: "url(#g20-outside-" + index + ")", "fill-rule": "evenodd" }, sides);
            node("path", { d: dial.contour, "class": "g20-hug is-wide", filter: "url(#g20-hug-1)" }, sides);
            node("path", { d: dial.contour, "class": "g20-hug", filter: "url(#g20-hug-0)" }, sides);
        });

        // Card 0: black outside the dial and around the frame of the car's card, enough to hide the car's
        // ring. It clears before the two readings on the left, which stand on the map itself.
        var card = G.CARD, outline = G.cardFrame();
        function around(id, stops) {
            var fill = node("radialGradient", { id: id, gradientUnits: "userSpaceOnUse", cx: card.x, cy: card.y, r: 320 }, defs);
            stops.forEach(function (stop) { node("stop", { offset: stop[0], "stop-color": "#000", "stop-opacity": stop[1] }, fill); });
        }
        around("g20-halo", [["0%", 1], ["74%", 1], ["80%", 0.72], ["88%", 0.28], ["94%", 0.07], ["100%", 0]]);
        // Inside the frame: clear over the card, black from just before the car's ring (197 to 211).
        around("g20-card-dark", [["0%", 0], ["61.5%", 0], ["66%", 1], ["100%", 1]]);
        var lens = node("g", { "class": "g20-card" }, back);
        node("path", { d: "M1300 90H1920V720H1300Z" + outline.area, fill: "url(#g20-halo)", "fill-rule": "evenodd" }, lens);
        node("path", { d: right.outside, fill: "url(#g20-outside-1)", "fill-rule": "evenodd" }, lens);
        var veil = node("linearGradient", { id: "g20-veil", gradientUnits: "userSpaceOnUse", x1: 1432, y1: 0, x2: 1480, y2: 0 }, defs);
        [["0%", 0.85], ["50%", 0.4], ["100%", 0]].forEach(function (stop) { node("stop", { offset: stop[0], "stop-color": "#000", "stop-opacity": stop[1] }, veil); });
        node("path", { d: outline.area, fill: "url(#g20-veil)", "class": "g20-card-rim" }, lens);
        node("path", { d: outline.area, fill: "url(#g20-card-dark)" }, lens);
        node("path", { d: "M1590 650H1800L1740 690H1590Z" }, lens);

        [left, right].forEach(function (dial, index) {
            var group = node("g", index ? { "class": "g20-yields" } : {}, back);
            // Dark plate under the band, so the scale stays readable over a light map.
            node("path", { d: G.band(dial, 0, 1), "class": "g20-plate" }, group);
            if (index) {
                node("path", { d: G.band(dial, 0, G.ZERO_POWER), fill: "url(#g20-band-regen)" }, group);
                node("path", { d: G.band(dial, G.ZERO_POWER, 1), fill: "url(#g20-band)" }, group);
            } else node("path", { d: G.band(dial, 0, 1), fill: "url(#g20-band)" }, group);
            node("path", { d: dial.track, "class": "g20-track-glow", filter: "url(#g20-glow)" }, group);
        });

        var top = layer("g20-static");
        // Inner shadow: a blurred dark outline of the band, cut to the band. It lies over the moving
        // fill but never changes itself, so it is rasterised once.
        var topDefs = node("defs", {}, top);
        // While the car's own card shows, the right dial keeps its white edge; everything marked g20-yields ends at the frame, or dissolves around a warning (g20.css).
        var fadeOut = node("radialGradient", { id: "g20-hole-fade", gradientUnits: "userSpaceOnUse", cx: 1633, cy: 420, r: 262 }, topDefs);
        [["0%", "#000"], ["84%", "#000"], ["100%", "#fff"]].forEach(function (stop) { node("stop", { offset: stop[0], "stop-color": stop[1] }, fadeOut); });
        node("rect", { x: 0, y: 0, width: 1920, height: 720, fill: "url(#g20-hole-fade)" }, node("mask", { id: "g20-hole", maskUnits: "userSpaceOnUse", x: 0, y: 0, width: 1920, height: 720 }, topDefs));
        var cut = node("mask", { id: "g20-hole-card", maskUnits: "userSpaceOnUse", x: 0, y: 0, width: 1920, height: 720 }, topDefs);
        node("rect", { x: 0, y: 0, width: 1920, height: 720, fill: "#fff" }, cut);
        node("path", { d: outline.area, fill: "#000" }, cut);
        node("path", { d: right.rim + " Z" }, node("clipPath", { id: "g20-inside" }, topDefs));
        var edge = node("g", { "clip-path": "url(#g20-inside)", "class": "g20-card" }, top);
        node("path", { d: outline.line, "class": "g20-track-glow", filter: "url(#g20-glow)" }, edge);
        node("path", { d: outline.line, "class": "g20-track" }, edge);
        [[left, 18, 7], [right, 18, 7], [fuel, 11, 4.5], [battery, 11, 4.5]].forEach(function (entry, index) {
            var d = G.band(entry[0], 0, 1);
            var id = "g20-shade-" + index;
            node("path", { d: d }, node("clipPath", { id: id }, topDefs));
            node("feGaussianBlur", { stdDeviation: entry[2] }, node("filter", { id: id + "-blur", x: "-20%", y: "-20%", width: "140%", height: "140%" }, topDefs));
            node("path", { d: d, "class": "g20-shade", "stroke-width": entry[1], filter: "url(#" + id + "-blur)" }, node("g", { "clip-path": "url(#" + id + ")" }, index === 1 ? node("g", { "class": "g20-yields" }, top) : top));
            node("path", { d: entry[0].track, "class": index < 2 ? "g20-track" + (index ? " g20-yields" : "") : "g20-side-track g20-side-" + (index === 2 ? "fuel" : "battery") }, top);
        });
        function marks(from, to, step, every, ratio) {
            var list = [];
            for (var value = from; value <= to; value += step) {
                list.push(value % every ? { ratio: ratio(value) } : { ratio: ratio(value), label: String(value) });
            }
            return list;
        }
        // The power scale counts in percent of its two ends; 75 is a bare tick, to leave the title air; the kW stand in the band (g20-kw).
        function share(percent) { return G.powerRatio(percent * (percent < 0 ? G.MAX_REGEN : G.MAX_POWER) / 100); }
        scale(top, left, marks(0, 140, 5, 20, G.speedRatio).concat(marks(150, 190, 10, 200, G.speedRatio), { ratio: 0.97, label: "200", end: true, dx: 12 }));
        scale(node("g", { "class": "g20-yields-scale" }, top), right, marks(-80, -20, 20, 100, share).concat(marks(0, 70, 5, 25, share), { ratio: share(75), label: "" }, marks(80, 95, 5, 25, share), { ratio: 0.97, label: "100%", end: true, dx: -20 }));

        [left, right].forEach(function (dial) { node("path", { d: dial.rim, "class": "g20-rim" }, top); });

        [[fuel, "fuel"], [battery, "battery"]].forEach(function (entry) {
            var shape = entry[0];
            var group = node("g", { "class": "g20-side g20-side-" + entry[1] }, back);
            node("path", { d: G.band(shape, 0, 1), "class": "g20-plate" }, group);
            node("path", { d: G.band(shape, 0, 1), "class": "g20-side-band" }, group);
            node("path", { d: shape.rim, "class": "g20-side-rim" }, top);
            [0.25, 0.5, 0.75].forEach(function (ratio) {
                var a = shape.outer(ratio), b = shape.inner(ratio);
                node("line", { x1: a.x.toFixed(1), y1: a.y.toFixed(1), x2: b.x.toFixed(1), y2: b.y.toFixed(1), "class": "g20-side-tick" }, top);
            });
        });
        // Above the percentages: over the fuel gauge the car lights its Auto Hold lamp.
        var pump = node("g", { transform: "translate(113 594) scale(1.25)", "class": "g20-symbol" }, top);
        node("path", { d: "M22,10V8a2,2,0,0,0-2-2h-3V4a2,2,0,0,0-2-2H9A2,2,0,0,0,7,4v16a2,2,0,0,0,2,2h8a2,2,0,0,0,2-2V12h1v4a2,2,0,0,0,4,0V10ZM9,4h6v6H9Zm6,16H9V12h6Z" }, pump);
        var cell = node("g", { transform: "translate(1769 594) scale(1.25)", "class": "g20-symbol" }, top);
        node("path", { d: "M3,6h18c1.1,0,2,0.9,2,2v10c0,1.1-0.9,2-2,2H3c-1.1,0-2-0.9-2-2V8C1,6.9,1.9,6,3,6ZM3,8v10h18V8ZM5,3h4v3H5ZM15,3h4v3h-4ZM5,12h5v2H5ZM14,12h2v-2h2v2h2v2h-2v2h-2v-2h-2Z", "fill-rule": "evenodd" }, cell);

        // ---- moving layer ----
        var front = layer("g20-motion");
        var liveDefs = node("defs", {}, front);
        gradient(liveDefs, "g20-fill", 690, 94, [["0%", "var(--g20-deep)", 0.95], ["45%", "var(--g20-primary)", 0.92], ["100%", "var(--g20-light)", 0.95]]);
        gradient(liveDefs, "g20-fill-regen", 690, 480, [["0%", "#0a9457"], ["100%", "#63f0ae"]]);
        gradient(liveDefs, "g20-fill-fuel", 699, 493, [["0%", "#075b9f"], ["60%", "#159df1"], ["100%", "#64cfff"]]);
        gradient(liveDefs, "g20-fill-battery", 699, 493, [["0%", "#007145"], ["60%", "#00c878"], ["100%", "#63f0ae"]]);
        var paths = {
            speed: node("path", { fill: "url(#g20-fill)" }, front),
            power: node("path", { fill: "url(#g20-fill)", "class": "g20-yields-live" }, front),
            regen: node("path", { fill: "url(#g20-fill-regen)", "class": "g20-yields-live" }, front),
            fuel: node("path", { fill: "url(#g20-fill-fuel)" }, front),
            battery: node("path", { fill: "url(#g20-fill-battery)" }, front)
        };
        // Lit with the engine running. The bars never move; each number gets a soft shadow over them.
        var rpmLayer = layer("g20-rpm-bars g20-yields-live is-off");
        var shade = node("radialGradient", { id: "g20-number-shade" }, node("defs", {}, rpmLayer));
        [["0%", 0.95], ["55%", 0.85], ["100%", 0]].forEach(function (stop) { node("stop", { offset: stop[0], "stop-color": "#05070b", "stop-opacity": stop[1] }, shade); });
        var rpmBars = [], rpmShown = null;
        for (var bar = 0; bar < RPM_BARS; bar++) {
            var size = (RPM_TO - RPM_FROM) / RPM_BARS, start = RPM_FROM + size * bar;
            rpmBars.push(node("path", { d: right.along(start, start + size - RPM_GAP, RPM_DEPTH) }, rpmLayer));
        }
        [25, 50].forEach(function (percent) {
            var p = right.inward(share(percent), LABEL_INSET);
            node("ellipse", { cx: p.x.toFixed(1), cy: p.y.toFixed(1), rx: 32, ry: 27, fill: "url(#g20-number-shade)" }, rpmLayer);
        });
        // The needles lie over the inner shadow, so they stay fully white.
        var tips = layer("g20-motion");
        var needles = { speed: node("line", { "class": "g20-needle" }, tips), power: node("line", { "class": "g20-needle g20-yields-live" }, tips) };
        mount.appendChild(back);
        mount.appendChild(front);
        mount.appendChild(rpmLayer);
        mount.appendChild(top);
        mount.appendChild(tips);

        function setPath(name, d) {
            if (drawn[name] === d) return;
            drawn[name] = d;
            paths[name].setAttribute("d", d);
        }

        function setNeedle(name, dial, ratio) {
            var key = ratio.toFixed(4);
            if (drawn["needle-" + name] === key) return;
            drawn["needle-" + name] = key;
            var line = dial.needle(ratio);
            ["x1", "y1", "x2", "y2"].forEach(function (attribute) { needles[name].setAttribute(attribute, line[attribute].toFixed(1)); });
        }

        function draw() {
            var speed = G.speedRatio(shown.speed), power = G.powerRatio(shown.power);
            setPath("speed", G.band(left, 0, speed));
            setNeedle("speed", left, speed);
            setPath("power", shown.power > 0 ? G.band(right, G.ZERO_POWER, power) : "");
            setPath("regen", shown.power < 0 ? G.band(right, power, G.ZERO_POWER) : "");
            setNeedle("power", right, power);
        }

        function step(now) {
            frame = null;
            if (disposed) return;
            if (lastFrame && now - lastFrame < FRAME_MS - 2) { frame = window.requestAnimationFrame(step); return; }
            var ease = 1 - Math.exp(-(lastFrame ? Math.min(now - lastFrame, 100) : FRAME_MS) / EASE_MS);
            lastFrame = now;
            var moving = false;
            ["speed", "power"].forEach(function (name) {
                var distance = target[name] - shown[name];
                if (Math.abs(distance) < 0.1) shown[name] = target[name];
                else { shown[name] += distance * ease; moving = true; }
            });
            draw();
            if (moving) frame = window.requestAnimationFrame(step);
            else lastFrame = 0;
        }

        draw();
        return {
            // Missing readings rest at zero; the digits show "--".
            set: function (speed, power) {
                if (disposed) return;
                target.speed = speed === null ? 0 : Math.max(0, Math.min(200, speed));
                target.power = power === null ? 0 : Math.max(-G.MAX_REGEN, Math.min(G.MAX_POWER, power));
                if (frame === null && (target.speed !== shown.speed || target.power !== shown.power)) frame = window.requestAnimationFrame(step);
            },
            // 1800 rpm lights two bars, like the 1,8 in the digits.
            setRpm: function (rpm) {
                var count = rpm > 0 ? Math.max(1, Math.min(RPM_BARS, Math.round(rpm / 1000))) : 0;
                if (disposed || count === rpmShown) return;
                rpmShown = count;
                rpmLayer.setAttribute("class", "g20-rpm-bars g20-yields-live" + (count ? "" : " is-off"));
                rpmBars.forEach(function (item, index) { item.setAttribute("class", index < count ? "is-on" : ""); });
            },
            setLevels: function (fuelPercent, batteryPercent) {
                if (disposed) return;
                setPath("fuel", G.band(fuel, 0, (fuelPercent || 0) / 100));
                setPath("battery", G.band(battery, 0, (batteryPercent || 0) / 100));
            },
            cleanup: function () {
                disposed = true;
                if (frame !== null) window.cancelAnimationFrame(frame);
                frame = null;
            }
        };
    }

    window.G20Gauges = { create: create };
})();
