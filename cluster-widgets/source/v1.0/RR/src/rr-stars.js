(function () {
    "use strict";

    // The stars come out of the orb and pass the driver. The faster the car, the faster they fly and the longer the
    // line each one draws. One small canvas; rr-gauges.js calls it, at most 30 times a second. Every star is a copy of a
    // small finished picture: a soft point while it floats, a comet that thins out behind it at warp speed.
    var WIDTH = 1920, HEIGHT = 340, CX = 960, CY = 222, COUNT = 230, NEAR = 0.1;
    // Starlight is not all white: most is, some is blue, a few are warm.
    var LIGHTS = ["236,241,252", "176,203,255", "255,226,196"], CELL = 32, LONG = 256;

    function clamp(value) { return Math.max(0, Math.min(1, value)); }

    // One row for each light: the point (CELL x CELL), then the comet (LONG x CELL) with its head on the right.
    function draughts() {
        var sheet = document.createElement("canvas"), pen = null;
        sheet.width = CELL + LONG;
        sheet.height = CELL * LIGHTS.length;
        pen = sheet.getContext("2d");
        LIGHTS.forEach(function (light, row) {
            var middle = CELL * (row + 0.5), half = CELL / 2, image = pen.createImageData(LONG, CELL), rgb = light.split(",");
            var glow = pen.createRadialGradient(half, middle, 0, half, middle, half);
            [[0, 1], [0.16, 1], [0.27, 0.42], [0.5, 0.12], [1, 0]].forEach(function (stop) { glow.addColorStop(stop[0], "rgba(" + light + "," + stop[1] + ")"); });
            pen.fillStyle = glow;
            pen.fillRect(0, CELL * row, CELL, CELL);
            for (var y = 0; y < CELL; y++) for (var x = 0; x < LONG; x++) {
                var along = x < LONG - half ? x / (LONG - half) : 1, ahead = Math.max(0, x - (LONG - half)) / half;
                var off = Math.sqrt(Math.pow((y + 0.5 - half) / half, 2) + ahead * ahead);
                var core = Math.exp(-Math.pow(off / (0.05 + 0.13 * along), 2)), haze = 0.2 * Math.exp(-Math.pow(off / (0.12 + 0.30 * along), 2));
                var at = (y * LONG + x) * 4, edge = clamp((1 - off) * 4);
                image.data[at] = rgb[0]; image.data[at + 1] = rgb[1]; image.data[at + 2] = rgb[2];
                image.data[at + 3] = 255 * edge * Math.pow(along, 1.7) * Math.min(1, core + haze);
            }
            pen.putImageData(image, CELL, CELL * row);
        });
        return sheet;
    }

    function create(canvas, root) {
        var pen = canvas.getContext("2d"), seed = 7, stars = [], pace = 0, time = 0, sheet = draughts();
        // Always the same sky.
        function random() { seed = (seed * 16807) % 2147483647; return seed / 2147483647; }

        // Anywhere on the sky at that depth; x and y are kept as seen from depth 1.
        function place(star, depth) {
            var angle = random() * 2 * Math.PI, reach = 40 + 1000 * Math.pow(random(), 0.8);
            star.x = Math.cos(angle) * reach * depth;
            star.y = (Math.sin(angle) * reach * 0.3 - 40) * depth;
            star.z = depth;
            star.age = 0;
            star.light = 0.35 + 0.65 * random() * random();
            star.float = 0;                         // px risen while the car is slow (owner, 2026-12-20)
            star.phase = random() * 6.2832;
            star.tone = star.phase < 3.9 ? 0 : star.phase < 5.6 ? 1 : 2;
        }
        for (var i = 0; i < COUNT; i++) {
            var star = {};
            place(star, 0.25 + 0.75 * random());
            star.age = 1;
            stars.push(star);
        }

        function draw() {
            var list = root.classList, guided = list.contains("has-route");
            // The car's warning lies below the wing, as its card does: the sky above stays whole.
            var native = list.contains("card-native") || list.contains("is-warning");
            // How much of a star shows at a place: none behind the title line, the numbers of the wings (and so
            // none over a map, which starts below them), the car's own card or a warning.
            function shows(x, y) {
                if (native && (x - 1633) * (x - 1633) + (y - 421) * (y - 421) < 49729) return 0;
                var floor = 186 + (native ? 0.05 : 0.12) * Math.max(0, Math.abs(x - CX) - 170);
                // Behind the turn-by-turn the stars go on, dimmer and dimmer towards its middle (owner, 2026-12-22).
                var calm = guided ? 0.2 + 0.8 * Math.pow(clamp(Math.sqrt(Math.pow((x - CX) / 420, 2) + Math.pow((y - 135) / 115, 2))), 1.5) : 1;
                return calm * clamp((y - 46) / 40) * clamp((floor - y) / 45);
            }
            var trail = 0.32 * Math.pow(pace, 1.3), dots = 1 - clamp(pace * 3);       // standing still, points need more light than lines
            pen.setTransform(1, 0, 0, 1, 0, 0);
            pen.clearRect(0, 0, WIDTH, HEIGHT);
            stars.forEach(function (star) {
                var x = CX + star.x / star.z, y = CY + star.y / star.z - star.float;
                // Slow: each star breathes on its own beat; the beat fades out as the warp starts.
                var twinkle = 1 - 0.42 * dots * (0.5 + 0.5 * Math.sin(time * (0.9 + 1.4 * star.light) + star.phase));
                var alpha = shows(x, y) * clamp(star.light * clamp(star.age * 1.6) * clamp(0.45 + (1 - star.z) * 0.9) * (1.2 + dots) * twinkle);
                if (alpha < 0.04) return;
                var tail = star.z * (1 + trail), tx = CX + star.x / tail, ty = CY + star.y / tail - star.float;
                if (native && !shows(tx, ty)) { tx = x; ty = y; }
                var dx = x - tx, dy = y - ty, length = Math.sqrt(dx * dx + dy * dy);
                // Nearer and brighter stars are larger; a few of them carry a small halo.
                var size = (0.75 + 1.5 * star.light * star.light) * (0.8 + 0.75 * (1 - star.z)) * (1 + 0.2 * dots);
                pen.globalAlpha = alpha;
                if (length < 3) {
                    var wide = size * 5.6;
                    pen.setTransform(1, 0, 0, 1, x - wide / 2, y - wide / 2);
                    pen.drawImage(sheet, 0, CELL * star.tone, CELL, CELL, 0, 0, wide, wide);
                    return;
                }
                var high = size * (5.4 + 1.6 * pace);
                pen.setTransform(dx / length, dy / length, -dy / length, dx / length, x, y);
                pen.drawImage(sheet, CELL, CELL * star.tone, LONG, CELL, -length, -high / 2, length + high / 2, high);
            });
            pen.globalAlpha = 1;
            pen.setTransform(1, 0, 0, 1, 0, 0);
        }
        draw();

        return {
            draw: draw,
            fly: function (seconds, speed) {
                // Below 50 km/h the stars only float up and twinkle; the warp builds from 50 to 200 km/h.
                pace = clamp(((speed || 0) - 50) / 150);
                time += seconds;
                var floating = 1 - clamp(pace * 4);
                var step = seconds * (0.02 + 0.75 * Math.pow(pace, 1.6));
                stars.forEach(function (star) {
                    star.z -= step * star.z * 1.6;
                    star.age += seconds;
                    star.float += seconds * floating * (3 + 9 * (1 - star.z)) * (0.6 + star.light);
                    var x = star.x / star.z, y = CY + star.y / star.z - star.float;
                    if (star.z < NEAR || Math.abs(x) > 1000 || y < -10 || y > HEIGHT) place(star, 0.8 + 0.2 * random());
                });
                draw();
            }
        };
    }

    window.RRStars = { create: create };
})();
