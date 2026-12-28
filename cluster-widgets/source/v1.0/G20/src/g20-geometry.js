(function () {
    "use strict";

    // Shape of the G20 cockpit, in final 1920x720 cluster pixels. Only the left half is written
    // down: the right dial and the battery gauge are its mirror image. No DOM here, so the
    // same code runs in the Node checks.
    var WIDTH = 1920;

    function sideY(y) { return 1.1 * y + 74; }  // drawn in a shorter box, stretched to the cluster
    function same(y) { return y; }

    // Measured on a head-on photo of the real cluster: one continuous curve, with a round tip on the
    // outside, a low upper shoulder and an almost flat top. The scale starts on the bottom line.
    var DIAL_OUTER = "M 330 690 C 290 690 260 676 236 653 C 196 613 141 527 116 477 C 98 438 83 410 89 376 "
        + "C 95 342 121 303 150 271 C 190 230 255 182 311 148 C 350 126 420 116 470 111 L 655 92";
    var DIAL_RIM = "M 620 662 L 592 690 L 330 690" + DIAL_OUTER.slice(9) + " L 649 114";
    var BAND_WIDTH = 46;
    var TRACK_END = 500;    // the inner line runs on this far past 0
    var SIDE_INNER = "M 110 544 C 92 538 84 523 75 503 L 36 442 C 30 431 32 424 36 416 L 51 399";
    var SIDE_OUTER = "M 102 568 C 76 562 62 541 51 519 L 18 454 C 10 435 14 414 26 398 L 45 381";
    var SIDE_RIM = "M 140 568 L 102 568 C 76 562 62 541 51 519 L 18 454 C 10 435 14 414 26 398 L 45 381 L 75 381";

    // Needles point at the contour from here, but only their outer part, NEEDLE_DEPTH deep, is
    // drawn: the inside of both dials stays free for the digits and the menu.
    var PIVOT = { x: 418, y: 390 };
    var NEEDLE_DEPTH = 47;

    // Frame around the car's own card (card 0). Its top and bottom are the dial's inner line, carried on
    // straight to the white edge; two diagonals close it on the left, with the corner below the middle.
    // The card lies within radius 196 of x, y; the car's ring runs from 222 to 231.
    var CARD = { x: 1633, y: 420, line: [[1676, 192], [1500, 164], [1408, 478], [1490, 644], [1692, 644]], corners: [0, 28, 44, 28, 0] };

    var MENU_GAP = 120;     // from the contour to the menu: band, scale numbers and some air
    var MENU_WIDTH = 298;     // "Regeneração" beside "One-Pedal", the widest row
    var MENU_EDGE = 5;

    // Speed scale: wide below 140 km/h, compressed above.
    var SPEED_SCALE = [[0, 0], [20, 0.12], [40, 0.25], [60, 0.36], [80, 0.46], [100, 0.56], [120, 0.66], [140, 0.76], [170, 0.885], [200, 1]];
    var ZERO_POWER = 0.28;
    var MAX_POWER = 140;
    var MAX_REGEN = 50;

    function clamp(value, min, max) { return Math.max(min, Math.min(max, value)); }

    // Absolute M/L/C commands only, which is all the contours use.
    function parse(d, mapY, mirror) {
        var commands = [];
        d.replace(/([MLC])([^MLC]*)/g, function (_, type, raw) {
            var numbers = raw.trim().split(/\s+/).map(Number);
            var points = [];
            for (var i = 0; i < numbers.length; i += 2) {
                points.push({ x: mirror ? WIDTH - numbers[i] : numbers[i], y: mapY(numbers[i + 1]) });
            }
            commands.push({ type: type, points: points });
            return "";
        });
        return commands;
    }

    function pathData(d, mapY, mirror) {
        return parse(d, mapY, mirror).map(function (command) {
            return command.type + command.points.map(function (p) { return p.x.toFixed(1) + " " + p.y.toFixed(1); }).join(" ");
        }).join("");
    }

    // Contour as short straight steps.
    function flatten(d, mapY, mirror) {
        var points = [];
        parse(d, mapY, mirror).forEach(function (command) {
            if (command.type !== "C") { points.push(command.points[0]); return; }
            var a = points[points.length - 1], b = command.points[0], c = command.points[1], e = command.points[2];
            for (var i = 1; i <= 16; i++) {
                var t = i / 16, u = 1 - t;
                points.push({
                    x: u * u * u * a.x + 3 * u * u * t * b.x + 3 * u * t * t * c.x + t * t * t * e.x,
                    y: u * u * u * a.y + 3 * u * u * t * b.y + 3 * u * t * t * c.y + t * t * t * e.y
                });
            }
        });
        return points;
    }

    // The same line moved `distance` pixels towards the inside of the dial.
    function inset(points, distance, mirror) {
        return points.map(function (p, i) {
            var a = points[Math.max(0, i - 1)], b = points[Math.min(points.length - 1, i + 1)];
            var dx = b.x - a.x, dy = b.y - a.y, scale = (mirror ? -1 : 1) * distance / Math.hypot(dx, dy);
            return { x: p.x - dy * scale, y: p.y + dx * scale };
        });
    }

    // Maps a ratio to a point by running length, without the DOM.
    function walker(points) {
        var lengths = [0];
        for (var i = 1; i < points.length; i++) {
            lengths.push(lengths[i - 1] + Math.hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y));
        }
        var total = lengths[lengths.length - 1];
        return function (ratio) {
            var target = clamp(ratio, 0, 1) * total;
            var low = 1;
            while (low < lengths.length - 1 && lengths[low] < target) low++;
            var span = lengths[low] - lengths[low - 1];
            var t = span > 0 ? (target - lengths[low - 1]) / span : 0;
            var p = points[low - 1], q = points[low];
            return { x: p.x + (q.x - p.x) * t, y: p.y + (q.y - p.y) * t };
        };
    }

    function cardFrame() {
        var points = CARD.line;
        var line = points.map(function (p, i) {
            var corner = CARD.corners[i];
            if (!corner) return (i ? "L" : "M") + p.join(" ");
            function towards(other) {
                var t = corner / Math.hypot(other[0] - p[0], other[1] - p[1]);
                return (p[0] + (other[0] - p[0]) * t).toFixed(1) + " " + (p[1] + (other[1] - p[1]) * t).toFixed(1);
            }
            return "L" + towards(points[i - 1]) + "Q" + p.join(" ") + " " + towards(points[i + 1]);
        }).join("");
        // The area runs on past the white edge, where the page is black anyway.
        return { line: line, area: line + "L1900 644L1900 192Z" };
    }

    function dial(mirror) {
        var line = flatten(DIAL_OUTER, same, mirror), innerPoints = inset(line, BAND_WIDTH, mirror);
        var outer = walker(line);
        var pivot = { x: mirror ? WIDTH - PIVOT.x : PIVOT.x, y: PIVOT.y };
        // The point on the needle's line that lies `depth` pixels inside the contour. Depth is
        // measured square to the contour, so bands, ticks and numbers keep one width all along it.
        function inward(ratio, depth) {
            var p = outer(ratio), a = outer(ratio - 0.005), b = outer(ratio + 0.005);
            var dx = pivot.x - p.x, dy = pivot.y - p.y;
            var across = Math.abs(dx * (b.y - a.y) - dy * (b.x - a.x)) / Math.hypot(b.x - a.x, b.y - a.y);
            return { x: p.x + dx / across * depth, y: p.y + dy / across * depth };
        }
        function inner(ratio) { return inward(ratio, BAND_WIDTH); }
        return {
            outer: outer,
            inner: inner,
            track: "M" + (mirror ? WIDTH - TRACK_END : TRACK_END) + " " + innerPoints[0].y.toFixed(1)
                + innerPoints.map(function (p) { return "L" + p.x.toFixed(1) + " " + p.y.toFixed(1); }).join(""),
            rim: pathData(DIAL_RIM, same, mirror),
            contour: pathData(DIAL_OUTER, same, mirror),
            // Everything on this side that is not inside the dial (even-odd fill).
            outside: pathData("M 0 0 L 820 0 L 820 720 L 0 720", same, mirror) + "Z"
                + pathData("M 820 690 L 330 690" + DIAL_OUTER.slice(9) + " L 820 77", same, mirror) + "Z",
            needle: function (ratio) {
                var tip = outer(ratio), tail = inward(ratio, NEEDLE_DEPTH);
                return { x1: tail.x, y1: tail.y, x2: tip.x, y2: tip.y };
            },
            inward: inward,
            // A line that keeps one depth between two places of the scale.
            along: function (from, to, depth) {
                var line = "";
                for (var i = 0; i <= 8; i++) {
                    var p = inward(from + (to - from) * i / 8, depth);
                    line += (i ? "L" : "M") + p.x.toFixed(1) + " " + p.y.toFixed(1);
                }
                return line;
            }
        };
    }

    // Menu items follow the inside of the right dial. For an item between two heights: its box,
    // the curved shape to cut it to, the bright line along its right end, and how far the text
    // must keep from the box's sides (textHalf: half the height the text takes).
    var rightLine = flatten(DIAL_OUTER, same, true);
    function rightEdge(y) {
        for (var i = 1; i < rightLine.length; i++) {
            var a = rightLine[i - 1], b = rightLine[i];
            if (a.y >= y && b.y <= y) return b.x + (a.x - b.x) * (a.y === b.y ? 0 : (y - b.y) / (a.y - b.y));
        }
        return rightLine[rightLine.length - 1].x;
    }
    function menuItem(top, height, textHalf) {
        var ends = [], text = [], i;
        for (i = 0; i <= 6; i++) ends.push(rightEdge(top + height * i / 6) - MENU_GAP);
        for (i = -1; i <= 1; i++) text.push(rightEdge(top + height / 2 + textHalf * i) - MENU_GAP);
        var high = Math.max.apply(null, ends), left = Math.min.apply(null, ends) - MENU_WIDTH;
        function shape(inset, width) {
            var out = [], back = [];
            ends.forEach(function (x, index) {
                var y = (height * index / 6).toFixed(1) + "px";
                out.push((x - left - inset).toFixed(1) + "px " + y);
                back.unshift((x - left - inset - width).toFixed(1) + "px " + y);
            });
            return "polygon(" + out.concat(back).join(",") + ")";
        }
        return {
            left: left, width: high - left, shape: shape(0, MENU_WIDTH), edge: shape(0, MENU_EDGE),
            padLeft: Math.max.apply(null, text) - MENU_WIDTH - left, padRight: high - Math.min.apply(null, text)
        };
    }

    function side(mirror) {
        return {
            outer: walker(flatten(SIDE_OUTER, sideY, mirror)),
            inner: walker(flatten(SIDE_INNER, sideY, mirror)),
            rim: pathData(SIDE_RIM, sideY, mirror),
            track: pathData(SIDE_INNER, sideY, mirror)
        };
    }

    // Closed band between the two contours from ratio `from` to `to`.
    function band(shape, from, to) {
        var low = clamp(Math.min(from, to), 0, 1), high = clamp(Math.max(from, to), 0, 1);
        if (high - low < 0.002) return "";
        var steps = Math.max(2, Math.ceil((high - low) * 48));
        var out = "", back = "";
        for (var i = 0; i <= steps; i++) {
            var ratio = low + (high - low) * i / steps;
            var p = shape.outer(ratio), q = shape.inner(ratio);
            out += (i ? "L" : "M") + p.x.toFixed(1) + " " + p.y.toFixed(1);
            back = "L" + q.x.toFixed(1) + " " + q.y.toFixed(1) + back;
        }
        return out + back + "Z";
    }

    function speedRatio(kmh) {
        var speed = clamp(Number(kmh) || 0, 0, 200);
        for (var i = 1; i < SPEED_SCALE.length; i++) {
            if (speed > SPEED_SCALE[i][0]) continue;
            var a = SPEED_SCALE[i - 1], b = SPEED_SCALE[i];
            return a[1] + (b[1] - a[1]) * (speed - a[0]) / (b[0] - a[0]);
        }
        return 1;
    }

    // 0 kW sits at ZERO_POWER; regeneration runs down from there, power runs up.
    function powerRatio(kw) {
        var power = Number(kw) || 0;
        if (power < 0) return ZERO_POWER * (1 - clamp(-power / MAX_REGEN, 0, 1));
        return ZERO_POWER + (1 - ZERO_POWER) * clamp(power / MAX_POWER, 0, 1);
    }

    // Share of the scale in use, -100 to 100: the same end points as the needle.
    function powerPercent(kw) {
        return kw === null ? null : 100 * clamp(kw < 0 ? kw / MAX_REGEN : kw / MAX_POWER, -1, 1);
    }

    window.G20Geometry = {
        ZERO_POWER: ZERO_POWER, MAX_POWER: MAX_POWER, MAX_REGEN: MAX_REGEN,
        CARD: CARD, cardFrame: cardFrame, dial: dial, side: side, menuItem: menuItem, band: band, speedRatio: speedRatio, powerRatio: powerRatio, powerPercent: powerPercent, sideY: sideY
    };
})();
