(function () {
    "use strict";

    // The light of the theme. The pictures in assets/light.js (scripts/bake-light.py) are tinted here once for each
    // colour and layout; from then on they are only moved and faded. Measured on the car (2026-12-21): masks and
    // canvases redrawn every frame are what its GPU is slow at, finished pictures that move are cheap.
    var PICTURES = window.RRLightPictures || {}, images = {}, waiting = [], pending = 0;
    var W = 720, H = 380;                   // the light of a wing, as in rr-gauges.js
    var VANISH = 259, STRETCH = Math.log((W + VANISH) / VANISH);    // the floor's vanishing point: 259 px behind the start

    Object.keys(PICTURES).forEach(function (name) {
        var image = new Image();
        pending++;
        image.onload = image.onerror = function () { if (--pending === 0) waiting.splice(0).forEach(function (run) { run(); }); };
        image.src = PICTURES[name];
        images[name] = image;
    });
    function whenReady(run) { if (pending) waiting.push(run); else run(); }

    function clamp(value) { return Math.max(0, Math.min(1, value)); }
    function smooth(value) { value = clamp(value); return value * value * (3 - 2 * value); }

    function sheet(name, width, height, parent) {
        var canvas = document.createElement("canvas");
        canvas.className = name;
        canvas.width = width;
        canvas.height = height;
        parent.appendChild(canvas);
        return canvas;
    }

    // Lays pictures on a canvas, each in its own colour or gradient.
    function tint(canvas, layers) {
        var pen = canvas.getContext("2d"), width = canvas.width, height = canvas.height;
        pen.clearRect(0, 0, width, height);
        layers.forEach(function (layer) {
            var image = images[layer[0]];
            if (!image || !image.naturalWidth) return;
            var target = canvas, brush = pen;
            if (layers.length > 1) {
                target = document.createElement("canvas");
                target.width = width;
                target.height = height;
                brush = target.getContext("2d");
            }
            brush.globalCompositeOperation = "source-over";
            brush.drawImage(image, 0, 0, width, height);
            brush.globalCompositeOperation = "source-in";
            brush.fillStyle = typeof layer[1] === "function" ? layer[1](brush, width) : layer[1];
            brush.fillRect(0, 0, width, height);
            brush.globalCompositeOperation = "source-over";
            if (target !== canvas) pen.drawImage(target, 0, 0);
        });
    }

    function colours(element) {
        var style = window.getComputedStyle(element);
        function read(name, fallback) { return style.getPropertyValue(name).trim() || fallback; }
        return { deep: read("--c-deep", "#5b84cc"), primary: read("--c-primary", "#8097bd"), light: read("--c-light", "#e9eef7"), regen: read("--c-regen", "#4fe39a") };
    }

    // One colour along the wing, from `from` to the tip. Never red: that belongs to the car's own warning lamps, which
    // light up right beside the end of the scales (owner, 2026-12-22).
    function along(range, tone) {
        return function (pen, width) {
            var paint = pen.createLinearGradient(0, 0, width, 0);
            paint.addColorStop(0, range.from ? "rgba(255,255,255,0)" : tone);
            if (range.from) {
                paint.addColorStop(range.from, fade(tone));
                paint.addColorStop(range.soft, tone);
            }
            paint.addColorStop(1, tone);
            return paint;
        };
    }
    function fade(hex) {
        var n = parseInt(hex.slice(1), 16);
        return "rgba(" + (n >> 16) + "," + (n >> 8 & 255) + "," + (n & 255) + ",0)";
    }

    // Pale on the floor, the colour of the nebula above it.
    function rising(pale, deep) {
        return function (pen) {
            var paint = pen.createLinearGradient(0, 185, 0, 60);
            paint.addColorStop(0, pale);
            paint.addColorStop(1, deep);
            return paint;
        };
    }

    function wing(mist, blade, seed, recovers) {
        function random() { seed = (seed * 16807) % 2147483647; return seed / 2147483647; }
        // Used and recovered power each have their own finished set, so the change between them paints nothing.
        var suits = (recovers ? ["use", "regen"] : ["use"]).map(function (kind) {
            var host = document.createElement("div");
            host.className = "c-suit is-" + kind;
            mist.appendChild(host);
            var suit = { kind: kind, clouds: [], shafts: [], dust: [] };
            suit.clouds = [sheet("c-flow c-cloud", W / 2, H / 2, host), sheet("c-flow c-cloud", W / 2, H / 2, host)];
            suit.floor = sheet("c-still", W, H, host);
            suit.shafts = [sheet("c-shaft", 120, 220, host), sheet("c-shaft", 120, 220, host)];
            suit.dust = [sheet("c-flow c-dust", W, H, host), sheet("c-flow c-dust", W, H, host)];
            return suit;
        });
        var needle = sheet("c-needle", 160, 220, blade), painted = "", first = 0;      // first: px where the scale begins
        var cloud = random(), dust = random(), time = 0;
        var shafts = [{ at: 0.15, light: 0.8 }, { at: 0.68, light: 0.6 }];

        function paint(range) {
            var tone = colours(mist), key = JSON.stringify([tone, range]);
            if (key === painted) return;
            painted = key;
            first = range.from * W;
            whenReady(function () {
                if (painted !== key) return;
                suits.forEach(function (suit) {
                    var regen = suit.kind === "regen";
                    var deep = regen ? along(range, "#21b877") : along(range, tone.deep);
                    var pale = regen ? along(range, "#d5ffe7") : along(range, tone.light);
                    var glow = regen ? along(range, tone.regen) : along(range, tone.primary);
                    tint(suit.clouds[0], [["cloudA", deep]]);
                    tint(suit.clouds[1], [["cloudB", deep]]);
                    tint(suit.floor, [["floor", glow], ["edge", pale], ["edge", pale]]);
                    tint(suit.dust[0], [["dustA", pale]]);
                    tint(suit.dust[1], [["dustB", pale]]);
                    suit.shafts.forEach(function (shaft) { tint(shaft, [["shaft", rising(regen ? "#d5ffe7" : tone.light, regen ? tone.regen : tone.deep)]]); });
                });
                tint(needle, [["needle", tone.light], ["needle", "#ffffff"]]);
            });
        }

        function set(element, move, opacity) {
            element.style.transform = move;
            element.style.opacity = opacity.toFixed(3);
        }

        return {
            paint: paint,
            // Everything grows out of the vanishing point, so it streams towards the driver and stays on the floor.
            // Two pictures take turns: one fades in as the other, already stretched, fades out.
            fly: function (seconds, energy, surge, regen) {
                time += seconds;
                var rush = 1 + 1.1 * energy + 6 * surge;
                cloud = (cloud + seconds * rush / 15) % 1;
                dust = (dust + seconds * rush / 6) % 1;         // 11 s looked halted from the seat (owner, 2026-12-22)
                var suit = suits[regen && recovers ? 1 : 0], bright = Math.min(1, 0.74 + 0.18 * energy + 0.35 * surge);
                [0, 1].forEach(function (index) {
                    var p = (cloud + index / 2) % 1, q = (dust + index / 2) % 1, wave = Math.sin(Math.PI * p), beat = Math.sin(Math.PI * q);
                    set(suit.clouds[index], "scale(" + (0.94 + 0.26 * p).toFixed(4) + ")", bright * wave * wave);
                    set(suit.dust[index], "translate3d(0," + (6 - 20 * q).toFixed(2) + "px,0) scale(" + (0.92 + 0.36 * q).toFixed(4) + ")",
                        Math.min(1, beat * beat * (0.86 + 0.14 * Math.sin(time * 2.3 + index * 2)) * (0.8 + 0.3 * energy + 0.4 * surge)));
                });
                shafts.forEach(function (shaft, index) {
                    shaft.at += seconds * (0.075 + 0.05 * energy + 0.55 * surge);
                    if (shaft.at >= 1) { shaft.at -= 1; shaft.light = 0.45 + 0.5 * random(); }
                    var x = VANISH * (Math.exp(shaft.at * STRETCH) - 1), t = x / W;
                    set(suit.shafts[index], "translate3d(" + (x - 60).toFixed(1) + "px," + (120 + 206 * t - 180).toFixed(1) + "px,0) scale(" + (0.55 + 0.95 * t).toFixed(3) + ")",
                        shaft.light * smooth(shaft.at / 0.16) * smooth((x - first) / 70) * smooth((1 - shaft.at) / 0.14) * Math.min(1, 0.62 + 0.4 * surge + 0.2 * energy));
                });
            }
        };
    }

    // The orb: a dome of dark glass in two rings of light, or four hexagons of light.
    function orb(host) {
        var still = sheet("c-orb-still", 440, 440, host), smoke = sheet("c-orb-smoke", 440, 440, host);
        var outer = sheet("c-orb-outer", 440, 440, host), inner = sheet("c-orb-inner", 440, 440, host);
        var painted = "", time = 0, swell = 0, root = document.getElementById("g20"), hexagons = null;
        // The other dial (option "Velocímetro"): made only when it is chosen. None of its sheets is shared with the
        // round one: on the car a sheet painted over could go on showing the old picture (2026-12-22).
        function geometry() {
            if (!hexagons) hexagons = { back: sheet("c-hex", 440, 440, host), left: sheet("c-hex", 440, 440, host), right: sheet("c-hex", 440, 440, host), lines: [1, 2, 3, 4].map(function () { return sheet("c-hex", 440, 440, host); }) };
            return hexagons;
        }
        function sunken(tone) {         // deep colour at the sides, paler where the light gathers
            return function (pen) {
                var paint = pen.createRadialGradient(220, 366, 10, 220, 300, 250);
                paint.addColorStop(0, tone.primary);
                paint.addColorStop(0.5, tone.deep);
                paint.addColorStop(1, tone.deep);
                return paint;
            };
        }
        function lit(tone) {
            return function (pen) {
                var paint = pen.createLinearGradient(0, 80, 0, 368);
                paint.addColorStop(0, tone.primary);
                paint.addColorStop(0.72, tone.light);
                paint.addColorStop(1, "#ffffff");
                return paint;
            };
        }
        // The hexagons open and close like a slow fan, about 18 seconds each way round, a little further with power. Turning
        // all the way round would look like a machine. The light crosses from one lower face to the other.
        function turn() {
            if (!hexagons) return;
            var open = 4.5 + 4.5 * (0.5 - 0.5 * Math.cos(time * 0.35)) + 3 * swell, tilt = 0.5 + 0.5 * Math.sin(time * 0.5);
            hexagons.lines.forEach(function (line, index) { line.style.transform = "rotate(" + (open * index).toFixed(2) + "deg)"; });
            hexagons.left.style.opacity = Math.min(1, 0.15 + 0.6 * tilt + 0.25 * swell).toFixed(3);
            hexagons.right.style.opacity = Math.min(1, 0.15 + 0.6 * (1 - tilt) + 0.25 * swell).toFixed(3);
        }
        return {
            paint: function () {
                var tone = colours(host), hexagon = root.classList.contains("is-hexagon"), key = JSON.stringify(tone) + hexagon;
                if (key === painted) return;
                painted = key;
                whenReady(function () {
                    if (painted !== key) return;
                    if (hexagon) {
                        var parts = geometry();
                        tint(parts.back, [["hexDark", "#010204"], ["hexGlow", sunken(tone)]]);
                        tint(parts.left, [["hexGlintLeft", sunken(tone)]]);
                        tint(parts.right, [["hexGlintRight", sunken(tone)]]);
                        parts.lines.forEach(function (line, index) { tint(line, [["hexLine" + (index + 1), lit(tone)]]); });
                        turn();
                        host.classList.add("is-lit");
                        return;
                    }
                    tint(still, [["orbDark", "#010204"], ["orbGlow", sunken(tone)]]);
                    tint(smoke, [["orbSmoke", sunken(tone)]]);
                    tint(inner, [["crestInner", lit(tone)]]);
                    tint(outer, [["crestOuter", lit(tone)]]);
                    host.classList.add("is-lit");
                });
            },
            // A breath of about seven seconds; the two crests sway against each other, and all of it swells with power.
            fly: function (seconds, energy, surge) {
                time += seconds;
                swell += (Math.min(1, 0.45 * energy + surge) - swell) * Math.min(1, seconds * 3);
                if (root.classList.contains("is-hexagon")) { turn(); return; }
                var breath = 0.5 + 0.5 * Math.sin(time * 0.9);
                smoke.style.transform = "rotate(" + (26 * Math.sin(time * 0.21)).toFixed(2) + "deg)";
                smoke.style.opacity = Math.min(1, 0.42 + 0.26 * breath + 0.4 * swell).toFixed(3);
                inner.style.transform = "rotate(" + (9 * Math.sin(time * 0.47)).toFixed(2) + "deg)";
                inner.style.opacity = Math.min(1, 0.84 + 0.10 * breath + 0.12 * swell).toFixed(3);
                outer.style.transform = "rotate(" + (-12 * Math.sin(time * 0.36 + 0.6)).toFixed(2) + "deg)";
                outer.style.opacity = Math.min(1, 0.80 + 0.14 * (1 - breath) + 0.2 * swell).toFixed(3);
            }
        };
    }

    window.RRLight = { wing: wing, orb: orb };
})();
