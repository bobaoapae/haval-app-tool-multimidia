(function () {
    "use strict";

    // Turn-by-turn drawn for R&R. The shared card (../shared/tbt/tbtCard.js) still reads the route, the lanes and the
    // speed cameras; it stays off the page, and this file shows what it says with the theme's own arrows and layout.
    var shared = window.G20Shared, createCard = shared.createTbtCard;

    // ---- arrows, on a 100x100 square, the car coming from below ----
    function fixed(value) { return Math.round(value * 10) / 10; }
    function unit(angle) { var a = angle * Math.PI / 180; return [Math.sin(a), -Math.cos(a)]; }

    // A dart with a notched back, pointing at `angle` (0 = ahead, 90 = right).
    function dart(x, y, angle, size) {
        var d = unit(angle), px = -d[1], py = d[0];
        function at(along, across) { return fixed(x + d[0] * along * size + px * across * size) + " " + fixed(y + d[1] * along * size + py * across * size); }
        return '<path class="r-dart" d="M' + at(20, 0) + "L" + at(-9, 17) + "L" + at(-2, 0) + "L" + at(-9, -17) + 'Z"/>';
    }

    // Where a road with one bend runs: up from (x, 96), round the corner at (x, bend), then `run` along `angle`.
    function road(x, bend, angle, run) {
        var d = unit(angle), cut = Math.min(15, run / 2);
        return { d: "M" + x + " 96V" + fixed(bend + cut) + "Q" + x + " " + bend + " " + fixed(x + d[0] * cut) + " " + fixed(bend + d[1] * cut)
            + "L" + fixed(x + d[0] * run) + " " + fixed(bend + d[1] * run), x: x + d[0] * run, y: bend + d[1] * run, angle: angle };
    }
    function turn(angle, centred) {
        if (!angle) return { d: "M50 96V26", x: 50, y: 24, angle: 0 };
        if (angle === 180) return { d: "M70 96V38A20 20 0 0 0 30 38V68", x: 30, y: 70, angle: 180 };
        if (centred) return road(50, angle > 100 ? 26 : angle > 60 ? 42 : 58, angle, 30);
        if (angle > 100) return road(30, 20, angle, 46);
        if (angle > 60) return road(32, 40, angle, 42);
        return road(angle > 40 ? 34 : 40, 60, angle, 42);
    }
    function lit(path) { return '<path class="r-aura" d="' + path + '"/><path class="r-way" d="' + path + '"/>'; }
    function dim(path) { return '<path class="r-side" d="' + path + '"/>'; }
    function route(way) { return lit(way.d) + dart(way.x, way.y, way.angle, 1); }
    function mirror(markup, left) { return left ? '<g transform="matrix(-1 0 0 1 100 0)">' + markup + "</g>" : markup; }

    // The ring with the way round it lit; `degrees` travelled come from the car, else a plain circling arrow.
    function roundabout(degrees, clockwise, exit) {
        var cx = 50, cy = 48, r = 23, known = Number.isInteger(degrees) && degrees >= 1 && degrees <= 360;
        var a = known ? Math.min(degrees, 359) : 285;
        function on(travelled, radius) {
            var angle = (clockwise ? 270 - travelled : 270 + travelled) * Math.PI / 180;
            return [fixed(cx + Math.cos(angle) * radius), fixed(cy - Math.sin(angle) * radius)];
        }
        var end = on(a, r), stubs = "", heading;
        if (known && exit > 1 && a / exit >= 25) {
            for (var k = 1; k < exit; k++) stubs += "M" + on(a / exit * k, r).join(" ") + "L" + on(a / exit * k, r + 12).join(" ");
        }
        var way = "M50 98V" + (cy + r) + "A" + r + " " + r + " 0 " + (a > 180 ? 1 : 0) + " " + (clockwise ? 1 : 0) + " " + end.join(" ");
        if (known) {
            var out = on(a, r + 8);
            way += "L" + out.join(" ");
            end = on(a, r + 9);
            heading = clockwise ? a - 180 : 180 - a;
        } else heading = clockwise ? a - 90 : 90 - a;
        return '<circle class="r-side" cx="50" cy="48" r="23"/>' + dim(stubs) + lit(way) + dart(end[0], end[1], heading, 0.72)
            + (exit ? '<text class="r-exit" x="50" y="49">' + exit + "</text>" : "");
    }

    function destination(side) {
        var x = side ? 66 : 50;
        return (side ? dim("M36 96V8") + lit("M36 96V58Q36 40 " + (x - 20) + " 40") : lit("M50 96V62"))
            + '<circle class="r-aura" cx="' + x + '" cy="40" r="20"/><circle class="r-way is-ring" cx="' + x + '" cy="40" r="20"/><circle class="r-dart" cx="' + x + '" cy="40" r="7"/>';
    }

    var ANGLES = { SLIGHT: 45, TURN: 90, SHARP: 135, KEEP: 25 };
    // One arrow for each manoeuvre the bridge can name (docs/architecture/themes-contract-v1.md).
    function arrow(token, data) {
        var left = /_LEFT$/.test(token), side = /_(LEFT|RIGHT)$/.test(token), body;
        if (/^ROUNDABOUT/.test(token)) {
            var exit = Number(data.exit_number), degrees = data.turn_angle == null || data.turn_angle === "" ? NaN : Number(data.turn_angle);
            return roundabout(degrees, data.roundabout_cw === true, Number.isInteger(exit) && exit > 0 && exit <= 20 ? exit : 0);
        }
        if (/^DESTINATION/.test(token)) return mirror(destination(side), left);
        // Without a side, a U-turn goes left: Brazil drives on the right.
        if (/^U_TURN/.test(token)) return mirror(dim("M70 38V8") + route(turn(180)), /_RIGHT$/.test(token));
        if (/^(OFF_RAMP|EXIT)/.test(token)) return mirror(dim("M36 60V6") + route(road(36, 62, 38, 44)), left);
        if (/^(FORK|KEEP)/.test(token)) {
            var branch = road(50, 66, 28, 42);
            if (side) return mirror(mirror(dim(branch.d), true) + route(branch), left);
            return mirror(lit(branch.d) + dart(branch.x, branch.y, 28, 0.8), true) + lit(branch.d) + dart(branch.x, branch.y, 28, 0.8);
        }
        if (/^(MERGE|ON_RAMP)/.test(token)) {
            // Coming in from the side opposite to where the road is.
            body = "M80 96Q78 74 62 64Q50 56 50 42V26";
            if (!side) return dim("M20 96Q22 74 38 64Q50 56 50 42") + lit(body) + dart(50, 24, 0, 1);
            return mirror(dim("M50 96V44") + lit(body) + dart(50, 24, 0, 1), !left);
        }
        var plain = /^(SLIGHT|TURN|SHARP)_/.exec(token);
        if (plain && side) {
            var way = turn(ANGLES[plain[1]]), stem = way.d.slice(1, 3);
            return mirror((plain[1] === "SLIGHT" ? dim("M" + stem + " 60V8") : plain[1] === "TURN" ? dim("M" + stem + " 40V8M" + stem + " 40H8") : "") + route(way), left);
        }
        if (/^(STRAIGHT|NAME_CHANGE|DEPART|FERRY)/.test(token)) return route(turn(0));
        return dart(50, 52, 0, 1.7);        // a manoeuvre with no known shape: only "go on"
    }

    // LaneDirection.Shape, as in ../shared/tbt/tbtLanes.js.
    var SHAPES = [null, 0, -45, 45, -90, 90, -135, 135, -180, 180];
    function lane(arrows) {
        var known = arrows.filter(function (item) { return item && SHAPES[Number(item.s)] != null; });
        if (!known.length) known = [{ s: 1 }];
        known.sort(function (a, b) { return !!a.h - !!b.h; });      // the route's arrow on top
        return '<svg class="r-lane" viewBox="0 0 100 100">' + known.map(function (item) {
            var angle = SHAPES[Number(item.s)], way = turn(Math.abs(angle), true);
            // A left U-turn is drawn as it is, the others are drawn to the right.
            return '<g class="' + (item.h ? "is-on" : "is-off") + '">'
                + mirror('<path class="r-way" d="' + way.d + '"/>' + dart(way.x, way.y, way.angle, 1.05), Math.abs(angle) === 180 ? angle > 0 : angle < 0) + "</g>";
        }).join("") + "</svg>";
    }

    // ---- the card ----
    var PAINT = '<defs><linearGradient id="r-fade" gradientUnits="userSpaceOnUse" x1="0" y1="98" x2="0" y2="48"><stop class="c-stop-light" stop-opacity="0"/><stop offset="1" class="c-stop-light"/></linearGradient></defs>';

    shared.createTbtCard = function () {
        var source = createCard(), last = {}, drawn = "";
        function from(name) { return source.element.querySelector(".dashboard-tbt-" + name); }
        function shown(name) {
            var cell = source.element.querySelector(".dashboard-tbt-metric." + name);
            return cell.style.visibility === "hidden" ? "" : cell.querySelector(".dashboard-tbt-metric-value").textContent;
        }
        var card = document.createElement("div");
        card.className = "r-route";
        card.innerHTML = '<div class="r-guide"><div class="r-distance dashboard-tbt-distance"><b></b><i></i></div><div class="r-arrow dashboard-tbt-glyph"></div>'
            + '<div class="r-trip"><p><i>Chega</i><b></b></p><p class="r-left"><span></span><span></span></p></div></div>'
            + '<div class="r-street dashboard-tbt-street"></div><div class="r-lanes dashboard-tbt-lanes"></div>';
        function part(selector) { return card.querySelector(selector); }
        var number = part(".r-distance b"), measure = part(".r-distance i"), glyph = part(".r-arrow"), street = part(".r-street"), lanes = part(".r-lanes");
        var arrival = part(".r-trip b"), arrivalLine = arrival.parentNode, left = card.querySelectorAll(".r-left span");
        function write(node, value) { if (node.textContent !== value) node.textContent = value; }

        function show() {
            var old = source.element, radar = old.classList.contains("is-radar");
            card.style.display = old.style.display === "none" ? "none" : "block";
            lanes.style.display = from("lanes").style.display;
            // On a route the round speed leaves (rr.css): the head-up display has it. A speed camera alone keeps it.
            document.getElementById("g20").classList.toggle("is-guided", last.active === true || last.active === "true");
            card.classList.toggle("is-over", old.classList.contains("is-over"));
            if (card.style.display === "none") return;     // keeps the last picture while the card fades out

            var distance = from("distance").textContent.trim(), split = /^([\d.,]+)\s*(\D*)$/.exec(distance);
            write(number, split ? split[1] : distance);
            write(measure, split ? split[2] : "");
            number.classList.toggle("is-words", !split);
            write(street, from("street").textContent);
            var clock = radar ? "" : shown("is-arrival"), time = radar ? "" : shown("is-eta"), length = radar ? "" : shown("is-dist");
            if (time === length) time = "";
            write(arrival, clock);
            arrivalLine.style.display = clock ? "" : "none";
            write(left[0], time);
            write(left[1], length.replace(".", ","));

            var token = String(last.turn || "").toUpperCase(), bare = !radar && from("glyph").style.display === "none";
            var next = radar ? from("glyph").innerHTML : bare ? "" : '<svg viewBox="0 0 100 100">' + PAINT + arrow(token, last) + "</svg>";
            if (next !== drawn) { drawn = next; glyph.innerHTML = next; }
            glyph.style.display = bare ? "none" : "";
            card.classList.toggle("is-bare", bare);
            card.classList.toggle("is-short", !clock && !time && !length);

            var row = lanes.style.display === "none" ? "" : (last.lanes || []).filter(Array.isArray).map(lane).join("");
            if (row && row !== lanes.dataset.row) { lanes.dataset.row = row; lanes.innerHTML = row; }
        }
        card.style.display = lanes.style.display = "none";
        return {
            element: card,
            update: function (directions) { last = directions || {}; source.update(directions); show(); },
            setRadar: function (value) { source.setRadar(value); show(); }
        };
    };
    window.RRArrow = arrow;
})();
