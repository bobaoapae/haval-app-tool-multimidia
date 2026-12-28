(function () {
    "use strict";

    // The main scale contours are horizontal offsets of one C. The scale runs bottom
    // to top. A quadratic join replaces the tip without changing either slope.
    var fold = 275 / 466, bend = 0.065;
    var lower = (42 - 170) / fold, upper = (282 - 42) / (1 - fold);
    function x(t) {
        var u = t - fold;
        if (u <= -bend) return 42 + lower * u;
        if (u >= bend) return 42 + upper * u;
        return 42 + lower * u + (upper - lower) * (u + bend) * (u + bend) / (4 * bend);
    }
    function y(t) { return 610 - 466 * t; }
    function point(t, offset) { return (x(t) + offset).toFixed(1) + "," + y(t).toFixed(1); }

    // Trace even a partial bend exactly, so a moving needle and fill never
    // separate. The control point is the intersection of the two tangents.
    function trace(a, b, offset) {
        var lo = Math.max(Math.min(a, b), fold - bend);
        var hi = Math.min(Math.max(a, b), fold + bend);
        if (lo >= hi) return " L" + point(b, offset);
        var start = a < b ? lo : hi, end = a < b ? hi : lo;
        var slope = lower + (upper - lower) * (start - fold + bend) / (2 * bend);
        var control = x(start) + offset + slope * (end - start) / 2;
        return (a === start ? "" : " L" + point(start, offset))
            + " Q" + control.toFixed(1) + "," + y((start + end) / 2).toFixed(1) + " " + point(end, offset)
            + (end === b ? "" : " L" + point(b, offset));
    }
    function rail(a, b, offset) {
        return "M" + point(a, offset) + trace(a, b, offset);
    }
    function ribbon(a, b, left, right) {
        if (a === b) return "";
        return rail(a, b, left) + " L" + point(b, right) + trace(b, a, right) + "Z";
    }

    // Continue the lower tangent beyond the last tick. Both metal lips
    // turn into the sill at y=706, leaving the scale calibration untouched.
    function rim() {
        return "M518 138 H302 Q290 138 " + point(.966, 0)
            + trace(.966, -.15, 0) + " Q214.7 706 234 706 H533 L536 703 H243"
            + " Q223.3 703 " + point(-.15, 10)
            + trace(-.15, .966, 10) + " Q296 144 306 144 H518Z";
    }

    // Leave the central lane window and the native warning strip open.
    function lateralTrim() {
        var half = '<path fill="url(#rail-gold)" d="M86 162L118 124H648V127H130L100 162Z'
            + ' M212 642L228 658H778V662H220L204 642Z"/>'
            + '<path fill="url(#glint)" d="M118 119H648V132H118Z M222 651H778V669H222Z"/>';
        return '<g class="rail-trim">' + half
            + '<g transform="translate(1920 0) scale(-1 1)">' + half + '</g></g>';
    }

    function footerBacking() {
        var standard = "M0 640H564Q568 640 571 644L581 658Q584 662 588 662H752Q756 662 759 665L773 679Q776 682 780 682H960V720H0Z";
        var lateral = "M0 658H778L805 674H960V720H0Z";
        function pair(name, shape) {
            return '<g class="footer-backing ' + name + '" fill="#000"><path d="' + shape
                + '"/><path transform="translate(1920 0) scale(-1 1)" d="' + shape + '"/></g>';
        }
        return pair("footer-standard", standard) + pair("footer-lateral", lateral);
    }

    function sill() {
        // Stop the metal lips before the mode labels. With a warning, the right
        // extension stops at the existing lower OEM cover boundary.
        var half = '<path fill="url(#glass)" d="M181 610H234L270 687H217Z"/>'
            + '<path fill="none" stroke="#8baac0" stroke-width="1.5" d="M234 610L267 680Q272 690 288 690H531"/>';
        return footerBacking() + '<path class="odo-notch" fill="url(#champagne)" d="M755 720C796 720 801 674 846 674H1074C1119 674 1124 720 1165 720Z"/><g class="sill">'
            + '<clipPath id="warning-sill"><path d="M0 653H518V0H960V720H0Z"/></clipPath>'
            + half + '<g class="right-sill" transform="translate(1920 0) scale(-1 1)">' + half + '</g></g>';
    }

    // Static glass and etching are shared across both instruments. A separate
    // pair of small CSS highlights responds to load without repainting the glass.
    function gradient(id, axis, stops) {
        return '<linearGradient id="' + id + '" ' + axis + '>' + stops.map(function (stop) {
            return '<stop offset="' + stop[0] + '" stop-color="' + stop[1] +
                '" stop-opacity="' + (stop.length > 2 ? stop[2] : 1) + '"/>';
        }).join("") + '</linearGradient>';
    }

    function paints() {
        var vertical = 'x2="0" y2="1"';
        return gradient("metal", vertical, [
            [0,"#c8dbe7"], [.18,"#f7fbff"], [.36,"#aac1d4"], [.41,"#fff"],
            [.54,"#c2d1e1"], [.77,"#8398b0"], [.94,"#f4fbff"], [1,"#fff4da"]
        ]) + gradient("blade", vertical, [
            // A clean gradient in the mode's colour, dark at the top and bright at the foot (owner 2026-12-21:
            // vivid and clean, BMW-like).
            [0,"var(--glass-shadow)",.12],[.3,"var(--glass-mid)",.32],[.55,"var(--glass-mid)",.55],
            [.75,"var(--glass-hot)",.75],[.9,"var(--glass-hot)",.85],
            [.98,"var(--glass-gold)",.92],[1,"var(--glass-gold)",.95]
        ]) + gradient("blade-sky", 'x1=".3" y1="0" x2=".7" y2="1"', [
            [0,"#daeaff",0],[.24,"#bdd8ff",.04],[.35,"#a1bfe2",.14],
            [.45,"#44506b",.08],[.68,"#020516",.02],[1,"#fff5d7",.24]
        ]) + gradient("rail-gold", 'x2="1" y2="0"', [
            [0,"#a66844"], [.19,"#ffbe83"], [.47,"#ffe2b7"], [.82,"#df9660"], [1,"#fff2d1",.72]
        ]) + gradient("champagne", vertical, [[0,"#fff5db"],[.55,"#ffcf94"],[1,"#b37750"]])
        + gradient("glass", vertical, [
            [0,"#102336"], [.15,"#244565"], [.38,"#030b17"], [.52,"#214868"],
            [.72,"#07192b"], [.87,"#193b54"], [.97,"#436177"], [1,"#0c2132"]
        ]) + gradient("level-lens", 'gradientUnits="userSpaceOnUse" x1="50" y1="610" x2="68.1" y2="601.6"', [
            [0,"#000",.5],[.12,"#000",.1],[.23,"#fff",.46],[.45,"#fff",.08],
            [.68,"#000",.04],[.92,"#000",.4],[1,"#fff",.35]
        ]) + gradient("prism", 'x1=".25" y1=".1" x2=".78" y2=".65"', [
            [0,"#17415b",.74], [.6,"#0c1f36",.42], [1,"#020813",0]
        ]) + gradient("projected-glass", 'gradientUnits="userSpaceOnUse" x1="0" y1="80" x2="0" y2="145"', [
            [0,"#132941",0],[1,"#132941",1]
        ]) + gradient("backing", 'gradientUnits="userSpaceOnUse" x1="0" y1="100" x2="0" y2="610"', [
            [0,"#15354b",.8], [.36,"#08182d",.47], [.5,"#071223",.34],
            [.86,"#0d182e",.54], [1,"#233858",.68]
        ]) + gradient("gauge-status-bed", 'gradientUnits="userSpaceOnUse" x1="0" y1="369" x2="0" y2="640"', [
            [0,"#050b13",0],[.19,"#050b13"],[1,"#050b13"]
        ]) + gradient("lens", 'x1="0" y1="0" x2=".95" y2=".3"', [
            [0,"#070d1a",.52], [.19,"#eaf6ff",.24], [.32,"#41688d",.12],
            [.64,"#12233b",.04], [.85,"#010613",.48], [1,"#c1efff",.15]
        ]) + gradient("signal", 'gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="610" y2="-600"', [
            // The deep tone lies far above the bar, so its top stays bright.
            [0,"var(--g20-light)"], [.106,"var(--g20-primary)"], [1,"var(--g20-deep)"]
        ])
            + '<pattern id="recovery-hatch" width="12" height="12" patternUnits="userSpaceOnUse" patternTransform="rotate(-25)">'
            + '<rect width="12" height="12" fill="#063e32"/>'
            + '<path d="M0 2H12" stroke="#52d9a4" stroke-opacity=".40" stroke-width="3"/></pattern>'
            + '<pattern id="facets" width="40" height="69.282" patternUnits="userSpaceOnUse">'
            + '<path fill="#edf8ff" opacity=".065" d="M0 0H40L20 34.641Z"/>'
            + '<path fill="#000817" opacity=".09" d="M0 69.282H40L20 34.641Z"/>'
            + '<path fill="none" stroke="#dcf3ff" stroke-opacity=".17" stroke-width="1.3" d="M0 0L40 69.282M40 0L0 69.282M0 0H40M0 34.641H40M0 69.282H40"/></pattern>'
            + '<radialGradient id="glint"><stop stop-color="#ffe7b6"/><stop offset="1" stop-color="#fdb976" stop-opacity="0"/></radialGradient>';
    }

    // Fuel and state of charge use the very same lower tangent as the main
    // gauge. Percent grows from the foot up toward the outside corner.
    var levelTop = 86 / 466, levelBase = -82 / 466, levelBend = -64 / 466;
    function levelBand(percent) {
        if (!percent) return "";
        var top = levelBase + (levelTop - levelBase) * percent / 100;
        // Trim the quadratic foot at the actual fill height, even below 11%.
        var u = Math.sqrt(Math.min(1, percent * 168 / 1800));
        var corner = x(levelBend) - 120 + 18 * 128 / 275;
        var start = 108 + 2 * (corner - 108) * u + (108 - corner - 18 * 128 / 275) * u * u;
        var outer = top >= levelBend ? rail(top, levelBend, -120) : "M" + start + "," + y(top);
        return outer + " Q" + (108 + (corner - 108) * u) + " 692 108 692" +
            " L" + point(levelBase,-98) + trace(levelBase,top,-98) + "Z";
    }

    // Two translucent strokes reuse the live geometry, with no frame-sized blur.
    function halo(id, small) {
        // Wide to narrow: the light falls off softly without a filter. It stops short of the scale's numbers (owner, 2026-12-26).
        return (small ? [[30, .05], [24, .06], [18, .08], [13, .11], [8, .16], [4, .24]] : [[36, .07], [29, .09], [22, .13], [16, .18], [10, .27], [4, .45]]).map(function (ring) {
            return '<use class="detail outer-light" xlink:href="#' + id + '" stroke-width="' + ring[0] + '" opacity="' + ring[1] + '"/>';
        }).join('');
    }

    function sideGauge(right) {
        var id = right ? "charge-fill" : "fuel-fill";
        var icon = right
            ? '<path d="M7 2H21V6H25V32H3V6H7Z"/><path fill="currentColor" stroke="none" d="M16 8L7 21H13L11 30 21 16H15Z"/>'
            : '<path d="M1 31H22M4 31V4H19V31M4 16H19M19 19H22Q25 19 25 22V26Q25 30 28 30T31 26V12L25 5M27 8V14H31"/>';
        var html = '<g class="side-gauge"><path class="meter" d="' + levelBand(100) + '"/>'
            + halo(id, true) + '<path class="level" id="' + id + '"/>'
            + '<path class="detail" fill="url(#level-lens)" d="' + levelBand(100) + '"/>'
            + '<path fill="none" stroke="url(#metal)" stroke-width="3" d="M72 519 H21 Q7.6 519 '
            + point(levelTop-.02,-121) + trace(levelTop-.02,levelBend,-121) + ' Q88 694 108 694H195"/>'
            + '<path fill="none" stroke="currentColor" stroke-opacity=".65" d="' + rail(levelBase,levelTop,-97) + '"/>';
        for (var i = 1; i < 4; i++) {
            var t = levelBase + (levelTop - levelBase) * i / 4;
            html += '<path stroke="#06101d" stroke-width="3" d="M' + point(t,-119) + 'h' + (i === 2 ? 22 : 12) + '"/>';
        }
        return html + '<g transform="translate(34 480)" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linejoin="round">'
            + icon + '</g></g>';
    }

    // Keep the footer at y=640. Power pivots at the former 25% mark.
    var zeroMark = (610 - 640) / 466;
    var powerZero = (610 - 516) / 466;
    function speedPosition(value) { return zeroMark + (1 - zeroMark) * (value / 200); }
    function percent(kw) {
        return kw === null ? null : Math.max(-100, Math.min(100, 100 * kw / (kw < 0 ? 50 : 140)));
    }
    function powerPosition(value) {
        return powerZero + (value < 0 ? powerZero - zeroMark : 1 - powerZero) * (value / 100);
    }

    // Fixed apertures let the two glass sheets slide out from behind the scale.
    // The same edges constrain the live HTML reflections in the speed view.
    // Their top ends run parallel to the upper half of the C (1.256 px right per px up, see upper/fold), owner
    // 2026-12-21. The near sheet's outer side also follows the lower C (0.4655 px per px), with a rounded
    // corner where the two meet, like the C's own bend. That side sits 140 px from the C, as close as the scale's
    // numbers allow. Its inner side runs parallel to the far sheet's outer side (0.6405 px per px) down to the
    // corner of the gold step at (569,640), the angle blade-depth's highlight already has. The far sheet and the
    // dark panel (backing-cut) share that edge, and the far sheet's foot traces the gold step. Both top ends sit on one line parallel to the upper C (the C offset 165), and
    // the gold accent's diagonal runs parallel to it as well (owner 2026-12-21).
    var nearGlass = "M200.4 374.5Q188.8 349.5 213.9 329.5L317.8 246.8L569 639H323.5Z";
    var farGlass = "M317.8 246.8L431.7 156.2L755 661L756 662H588Q584 662 581 658L571 644L569 639Z";
    // Light on the glass (owner, 2026-12-21), all static: a bevel (a wide stroke the sheet's own clip halves into
    // an inner glow), the lit leading edge fading down the sheet, the top cut catching the light, a sheen band across
    // and a warm glint at the foot. No filters, so nothing is rasterized per frame.
    var GLASS_EDGES = {
        near: { lead: "M317.8 246.8L569 639", top: "M213.9 329.5L317.8 246.8", foot: [567, 637] },
        far: { lead: "M431.7 156.2L755 661", top: "M317.8 246.8L431.7 156.2", foot: [591, 660] }
    };
    function blade(shape, rear) {
        var edges = GLASS_EDGES[rear ? "far" : "near"];
        return '<g class="' + (rear ? 'second-glass' : 'first-glass') + '" clip-path="url(#' + (rear ? 'far' : 'near') + '-window)">'
            + '<g class="retract"><g class="sliding-pane"><path fill="url(#blade)" d="' + shape + '"/>'
            + '<path fill="none" stroke="url(#edge-light)" stroke-width="2" stroke-linecap="round" d="' + edges.lead + '"/>'
            + '<path fill="none" stroke="var(--glass-gold)" stroke-width="1.5" stroke-opacity=".4" stroke-linecap="round" d="' + edges.top + '"/>'
            + '<ellipse class="foot-glint" cx="' + edges.foot[0] + '" cy="' + edges.foot[1] + '" rx="' + (rear ? 56 : 44)
            + '" ry="' + (rear ? 25 : 18) + '" fill="url(#foot-light)"/>'
            + '</g></g></g>'
            // The sheet by the scale lies over the inner one: both stay flat, and only what is under the outer one gets
            // its shadow, along the seam (owner 2026-12-22). It is the outer sheet's, so it slides in with it and stays
            // there without the inner sheet, which comes out already shaded (owner 2026-12-23).
            + (rear ? '<g class="first-glass sheet-shadow" clip-path="url(#far-window)"><g class="retract"><g class="sliding-pane">'
                + '<path fill="url(#sheet-shadow)" d="' + shape + '"/></g></g></g>' : '');
    }

    function face(right) {
        var id = right ? "power-fill" : "speed-fill";
        var start = zeroMark;
        var html = '<g class="' + (right ? 'power' : 'velocity') + '"' + (right ? ' transform="translate(1920 0) scale(-1 1)"' : '') + '>';
        html += '<g class="wing"><g class="dial-body">'
            + '<path class="map-glass" fill="url(#projected-glass)" d="' + ribbon(zeroMark,1.16,60,350) + '"/>'
            // The panel ends on the sheets' own edges (backing-cut), so its border never shows beside or through them.
            + '<path class="detail inner-bar" fill="url(#backing)" clip-path="url(#backing-cut)" d="' + ribbon(zeroMark,.99,60,400) + '"/>'
            + '<path class="scale-bed" fill="#050b13" fill-opacity=".86" d="' + ribbon(zeroMark,.988,75,151) + '"/>'
            + '<path class="gauge-status-bed" fill="url(#gauge-status-bed)" d="'
            + rail(zeroMark, (610 - 369) / 466, 75) + 'H197.8L323.5 639V640Z"/>'
            // The sheets sit on the dark panel, behind the scale ring, ticks and numbers drawn after them. Under the
            // panel their colours went muddy (owner 2026-12-21: wants them clean and vivid).
            + '<g class="blade-stack detail">'
            + blade(nearGlass, false) + blade(farGlass, true)
            + '</g>'
            + '</g>'

            + '<g class="scale-track"><path class="track" fill="url(#glass)" d="' + ribbon(start,1,4,74) + '"/>'
            + (right ? '<path class="recovery-zone" fill="url(#recovery-hatch)" d="' + ribbon(start, powerZero, 5, 74) + '"/>' : '')
            // The glass and its triangles lie under the fill, which reads as solid colour with only a trace of them
            // above (owner, 2026-12-28).
            + '<path class="detail" fill="url(#facets)" d="' + ribbon(right ? powerZero : start,1,6,73) + '"/>'
            + '<path class="detail" fill="url(#lens)" d="' + ribbon(start,1,6,73) + '"/>'
            + '<path class="detail" fill="none" stroke="#000" stroke-opacity=".32" stroke-width="9" d="' + rail(start,.969,69) + '"/>'
            + halo(id) + '<path class="live" id="' + id + '" fill="url(#signal)" fill-opacity=".95"/>'
            + '<path class="detail" opacity=".3" fill="url(#facets)" d="' + ribbon(right ? powerZero : start,1,6,73) + '"/>'
            // The scale's blue sheen ends on the sheets' top line (the C offset 165), so it never shades their tips.
            + '<path class="detail" fill="url(#prism)" d="' + ribbon(.61, .99, 75, 165) + '"/>'
            + '<path class="detail" fill="none" stroke="#e4f9ff" stroke-width="1.2" stroke-opacity=".36" d="' + rail(start,.98,18) + '"/>'
            + '<path fill="none" stroke="#030a15" stroke-width="6" d="' + rail(start,.993,75) + '"/>'
            + '<path fill="none" stroke="#87aac6" stroke-width="1.5" d="' + rail(start,.993,75) + '"/>';
        if (right) html += '<g class="detail regen-setting" transform="translate(265 589) rotate(65) scale(-1 1)">'
            + '<text class="regen-label" text-anchor="middle">REGEN</text>'
            + '<path d="M-47 7h27l3 7h-27Z"/><path d="M-14 7h27l3 7h-27Z"/><path d="M19 7h27l3 7h-27Z"/></g>';
        var marks = right ? [0, 25, 50, 75, 100] : [0, 40, 80, 120, 160, 200];
        marks.forEach(function (value) {
            var t = right ? powerPosition(value) : speedPosition(value);
            var baseline = t === 1 ? 175 : !right && value === 0 ? 630 : y(t) + 10;
            // The end labels sit inside the two horizontal caps.
            var labelX = x(t) + 86;
            if (value === 40) labelX -= 13; // Leave room for the fixed speed sign.
            if (value === 200) labelX += 6;
            var size = value === 40 ? 27 : 33;
            // The top cap is the last mark. A second horizontal tick cuts through the bend.
            if (!value) html += '<path class="detail tick zero-mark" d="M' + point(t, 5) + 'h69"/>';
            else if (t < .999) html += '<path class="detail tick" d="M' + point(t, 5) + 'h30"/>';
            html += '<text class="detail number" style="font-size:' + size + 'px" transform="translate(' + labelX + ' ' + baseline + ')' +
                (right ? ' scale(-.88 1)' : ' scale(.88 1)') + '" text-anchor="' + (right ? 'end' : 'start') + '">' + value + (right && value === 100 ? '%' : '') + '</text>';
        });
        html += '<path class="cursor" stroke="#011023" stroke-width="1" fill="#fff"/></g><g class="dial-frame">'
            // Beside a car warning the scale leaves only this light along the inside of the metal.
            + (right ? '<g class="alert-glow">' + [8, 11, 15, 19, 23, 27, 32, 37, 42, 47, 53, 59, 66, 74].map(function (width) {
                return '<path d="' + ribbon(start,1,4,width) + '"/>';
            }).join('') + '</g>' : '')
            + '<path class="rim" fill="url(#metal)" d="' + rim() + '"/>'
            + '<path class="edge" d="' + rail(-.15,.966,10) + " Q296 144 306 144 H518" + '"/>'
            // The gold accent sits in front of the scale's blue sheen (owner 2026-12-21).
            + '<path class="detail gold-trim gold-accent" fill="url(#champagne)" d="M367.5 231L429 182H545V186H435L378.5 231Z"/>'
            + '<path class="detail gold-trim" fill="none" stroke="url(#rail-gold)" stroke-width="3" stroke-linecap="round" d="M812 682H780Q776 682 773 679L759 665Q756 662 752 662H588Q584 662 581 658L571 644Q568 640 564 640H258"/></g></g>';
        html += sideGauge(right);
        return html + '</g>';
    }

    var GAIN = [0, .15, .25, .36, .48, .68, .85];

    // "transparent" would fade a canvas gradient through grey, so fade the colour itself.
    function fade(color, alpha) {
        var parts = /^#(..)(..)(..)/.exec(color);
        return parts ? "rgba(" + parts.slice(1).map(function (part) { return parseInt(part, 16); }).join() + "," + alpha.toFixed(3) + ")" : "transparent";
    }

    // Draws the light once per colour and lets the compositor move it (2026-12-21). 64 masked DOM cells took 90
    // render passes a frame (2-3 fps on the car with the speed moving), and redrawing a canvas stalls in this head
    // unit's GPU driver. So nothing here repaints while driving: only transform and opacity change.
    // Per wing: two still layers, six bands that light up in turn, and one glow that climbs with the load.
    function flares(root, hosts) {
        var S = 1, BANDS = 6, REACH = 330, SEAM = 245, REAR = 172, LEAN = .6405, disposed = false, drawn, api;
        function canvas(host, kind, width, height) {
            var el = document.createElement("canvas");
            el.className = kind;
            el.width = width * S;
            el.height = height * S;
            host.appendChild(el);
            return el;
        }
        function bandMiddle(i) { return i * 88; }
        function bandTop(i) { return 623 - bandMiddle(i) - 115; }
        var wings = hosts.map(function (host) {
            var slope = document.createElement("div");   // leans like the seam between the sheets, see .flare-slope
            slope.className = "flare-slope";
            var wing = { host: host, colors: "", halo: "", ambient: [canvas(host, "flare-ambient", 566, 512)], bands: [], glow: canvas(slope, "flare-glow", SEAM + REAR, REACH * 2) };
            for (var i = 0; i < BANDS; i++) {
                var band = canvas(host, "flare-band", 1, 1);   // sized when a style draws in it
                band.style.top = bandTop(i) + "px";
                band.style.setProperty("--i", i);
                wing.bands.push(band);
            }
            host.appendChild(slope);
            return wing;
        });
        // The other styles draw in the sheets' own leaning coordinates: x from the near sheet's foot, y up from the
        // glow's resting line. One period up the slope lands on the same pattern, so stepped layers stay aligned.
        function lean(el, still, top) {
            var pen = el.getContext("2d");
            pen.setTransform(1, 0, 0, 1, 0, 0);
            pen.globalAlpha = 1;
            pen.clearRect(0, 0, el.width, el.height);
            // The glow's canvas already leans (it lives in .flare-slope); the still ones do not.
            if (still) pen.setTransform(S, 0, -LEAN * S, -S, (324 - 16 * LEAN - 190) * S, (623 - (top === undefined ? 150 : top)) * S);
            else pen.setTransform(S, 0, 0, -S, 0, REACH * S);
            return pen;
        }
        // One flat colour per sheet. Shading across it made the bars look round.
        function sides(pen, color, draw) {
            pen.fillStyle = color;
            draw(0, SEAM, 1);
            draw(SEAM, REAR, .6);
        }
        function bell(y, reach) { return Math.exp(-Math.pow(y / reach, 2)); }
        // On the outer sheet every pattern sits half a period higher and is cut at the seam. Running straight across,
        // it made the two sheets look like one flat block (owner 2026-12-21).
        var STRIPE = 10, FACE = 26;
        function stripes(pen, color, from, to, strength) {
            sides(pen, color, function (left, width, share) {
                for (var n = from; n <= to; n++) {
                    pen.globalAlpha = share * strength(n * STRIPE);
                    pen.fillRect(left, n * STRIPE + (left ? STRIPE / 2 : 0), width, 1);
                }
            });
        }
        function light(pen, color, reach, middle) {
            sides(pen, color, function (left, width, share) {
                for (var y = -REACH; y < REACH + 170; y += 1) {
                    pen.globalAlpha = share * bell(y - middle, reach);
                    pen.fillRect(left, y, width, 1);
                }
            });
        }
        // A reflection crosses the sheet at a slant and breaks at the seam, as on two panes at different depths.
        function sheen(pen, color, middle, half, rise) {
            [[0, SEAM, 1, 0], [SEAM, REAR, .6, -46]].forEach(function (side) {
                var y = middle + side[3], along = rise * half * 2 / (1 + rise * rise), up = half * 2 / (1 + rise * rise);
                // Square to the slant, so the band keeps one width.
                var paint = pen.createLinearGradient(side[0] + along / 2, y - up / 2, side[0] - along / 2, y + up / 2);
                [0, .2, .4, .5, .6, .8, 1].forEach(function (at) {
                    var level = Math.pow(Math.sin(Math.PI * at), 2);
                    paint.addColorStop(at, fade(color, level));
                });
                pen.fillStyle = paint;
                pen.fillRect(side[0], -REACH, side[1], REACH * 2 + 200);
            });
        }
        // The triangle mesh of the scale and the wallpaper: thin lines only, the glass shows through evenly. Two sides follow the
        // seam and its mirror, so one row up the slope lands on the same mesh.
        function mesh(pen, color, width, from, to, strength) {
            var w = FACE * LEAN * 2;
            pen.strokeStyle = color;
            pen.lineWidth = width;
            [[0, SEAM, 1, 0], [SEAM, REAR, .7, .5]].forEach(function (side) {
                pen.save();
                pen.beginPath();
                pen.rect(side[0], -2000, side[1], 4000);
                pen.clip();
                pen.translate(side[0], side[3] * FACE);
                for (var j = from - 1; j <= to; j++) for (var i = -1; i * w < side[1]; i++) {
                    pen.globalAlpha = strength(j) * side[2];
                    pen.beginPath();   // the upright ones carry all three directions
                    [[0, 0], [1, 0], [1, 1]].forEach(function (c) { pen.lineTo((i + c[0]) * w, (j + c[1]) * FACE); });
                    pen.closePath();
                    pen.stroke();
                }
                pen.restore();
            });
        }
        // The bands of a wave: a piece of the drawing each, soft at both ends so neighbours melt into each other.
        function wave(wing, draw) {
            wing.bands.forEach(function (band, i) {
                if (band.width === 1) { band.width = 566 * S; band.height = 230 * S; }
                draw(lean(band, true, bandTop(i)), bandMiddle(i));
            });
        }
        // How the layers move is in vector.css.
        var STYLES = {
            "Reflexos": function (wing, colors) {
                sheen(lean(wing.ambient[0], true), colors[1], 235, 150, .55);
            },
            "Listras": function (wing, colors) {
                stripes(lean(wing.ambient[0], true), colors[1], -4, 48, function () { return 1; });
                wave(wing, function (pen, middle) {
                    stripes(pen, colors[1], -14, 60, function (y) { return bell(y - middle, 52); });
                });
            },
            "Brilho": function (wing, colors) {
                light(lean(wing.ambient[0], true), colors[0], 80, 135);   // fades out before the canvas ends, and only ever moves away from it
            },
            "Pirâmides": function (wing, colors) {
                mesh(lean(wing.ambient[0], true), colors[1], 1, -2, 19, function () { return 1; });
                wave(wing, function (pen, middle) {
                    light(pen, fade(colors[0], .16), 52, middle);
                    mesh(pen, colors[1], 1, -4, 22, function (j) { return bell(j * FACE + 13 - middle, 52); });
                });
            }
        };
        // The glow that follows the load: the same clean light for all, with the mesh lit in Pirâmides.
        function glow(pen, halo) {
            var lines = drawn === "Pirâmides";
            light(pen, lines ? fade(halo[0], .45) : halo[0], 150, 0);
            if (lines) mesh(pen, halo[1], 1, -12, 12, function (j) { return .5 * bell(j * FACE + 13, 130); });
        }
        function paint() {
            if (disposed) return;
            var restyle = drawn !== root.getAttribute("data-bars");
            drawn = root.getAttribute("data-bars");
            if (restyle && api) api.restyled.forEach(function (place) { place(); });
            wings.forEach(function (wing) {
                var css = getComputedStyle(wing.host);
                var colors = ["--tint", "--core", "--halo-tint", "--halo-core"].map(function (name) { return css.getPropertyValue(name).trim(); });
                var tint = colors.slice(0, 2), halo = colors.slice(2);
                if (wing.colors !== drawn + tint) {
                    wing.colors = drawn + tint;
                    wing.ambient.forEach(function (el) { lean(el, true); });
                    if (STYLES[drawn]) STYLES[drawn](wing, tint);
                }
                if (wing.halo === drawn + halo) return;   // regen changes only this one
                wing.halo = drawn + halo;
                glow(lean(wing.glow), halo);
            });
        }
        var watcher = new MutationObserver(paint);
        watcher.observe(root, { attributes: true, attributeFilter: ["class", "data-look", "data-sheets", "data-custom", "data-bars"] });
        paint();
        api = {
            paint: paint,
            restyled: [],
            // How far one step up the sheets is, so patterned glows stop on the pattern.
            pitch: function () { return { "Pirâmides": FACE }[root.getAttribute("data-bars")] || 0; },
            cleanup: function () { disposed = true; watcher.disconnect(); }
        };
        return api;
    }

    function highlight(light, host) {
        var previous = 0, glow = host.querySelector(".flare-glow");
        // The glow climbs from the foot with the load. Negative current reverses the direction,
        // while magnitude controls its reach and strength.
        function place() {
            var step = previous, row = step < 0 ? 12 + step : Math.min(9, step), strength = Math.abs(step);
            var level = step ? Math.min(6, Math.round((strength + 2) * .44)) : 0;
            var pitch = light.pitch(), rise = pitch ? Math.round(40 * row / pitch) * pitch : 40 * row;
            glow.style.transform = "translateY(" + -rise + "px) scaleY(" + (pitch ? 1 : (strength + 2) / 14).toFixed(2) + ")";
            glow.style.opacity = (GAIN[level] * .62).toFixed(2);
        }
        light.restyled.push(place);
        return function (value) {
            var target = value * 12;
            if (target && Math.abs(target - previous) < .7) return;
            var step = Math.round(target);
            if (step === previous) return;
            if ((step < 0) !== (previous < 0)) {
                host.classList.toggle("returning", step < 0);
                light.paint();
            }
            previous = step;
            place();
        };
    }

    function reflection(root) {
        var left = root.querySelector(".glass-flare.left");
        var right = root.querySelector(".glass-flare.right");
        var light = flares(root, [left, right]);
        var acceleration = highlight(light, left);
        var power = highlight(light, right);
        var observed = null, lastSpeed = null, lastTime = 0, release = null;
        var pulse = 0, sportLoad = 0, efficient = false, highDraw = false, extremeDraw = false, ecoStep = -1;

        function settle() {
            release = null;
            pulse = 0;
            acceleration(sportLoad * .55);
        }

        function sampleSpeed(kmh, moving) {
            if (kmh === observed) return;
            observed = kmh;
            var now = performance.now(), elapsed = now - lastTime;
            // Accumulate rapid samples over at least 100 ms. Discard stale
            // baselines and never infer acceleration from a first reading.
            if (moving && lastSpeed !== null && elapsed < 100 && kmh > lastSpeed) return;
            var rate = moving && lastSpeed !== null && elapsed >= 100 && elapsed < 1500
                ? (kmh - lastSpeed) * 1000 / elapsed : 0;
            lastSpeed = kmh;
            lastTime = now;
            if (release !== null) window.clearTimeout(release);
            if (rate > .7) {
                pulse = Math.min(1, rate / 12);
                release = window.setTimeout(settle, 480);
            } else {
                release = null;
                pulse = 0;
            }
        }

        return {
            update: function (kmh, kw, rpm, mode, consumption) {
                var moving = kmh !== null && kmh > 2;
                var draw = !moving || kw === null ? 0 : Math.max(0, Math.min(1, (kw - 4) / 120));
                var regen = moving && kw !== null && kw < -3;
                // Blend normalized electrical load and engine speed for colour
                // only. RPM does not measure combustion engine power.
                sportLoad = moving && mode === "SPORT" && !regen
                    ? Math.min(1, draw * .8 + Math.min(1, (rpm || 0) / 5000) * .45) : 0;
                sampleSpeed(kmh, moving);
                acceleration(Math.min(1, pulse + sportLoad * .55));
                var green = consumption !== null && kw >= 0 && consumption < 20;
                var high = mode === "ECO" && kw >= 0 && consumption !== null &&
                    consumption >= (highDraw ? 19.5 : 20);
                // Red at twice the Eco target. Keep a dead band on the way down.
                var extreme = high && consumption >= (extremeDraw ? 38 : 40);
                if (extreme !== extremeDraw) {
                    extremeDraw = extreme;
                    root.classList.toggle("extreme-draw", extreme);
                }
                // Quantize the existing consumption sample, with no extra animation loop.
                var step = mode === "ECO" && kw >= 0 && consumption !== null
                    ? Math.min(16, Math.round(Math.abs(consumption - 20))) : -1;
                if (step !== ecoStep) {
                    ecoStep = step;
                    var blade = root.querySelector("#blade");
                    if (step < 0) blade.style.removeProperty("--eco-strength");
                    else blade.style.setProperty("--eco-strength", (.55 + step * .025).toFixed(3));
                }
                if (high !== highDraw) {
                    highDraw = high;
                    root.classList.toggle("high-draw", high);
                }
                if (green !== efficient) {
                    efficient = green;
                    root.classList.toggle("efficient", green);
                }
                if (regen) power(-Math.min(1, (-kw - 3) / 42));
                else if (green) power(.48 + .42 * (1 - consumption / 20));
                else power(mode === "SPORT" ? sportLoad : draw);
            },
            cleanup: function () {
                if (release !== null) window.clearTimeout(release);
                release = null;
                light.cleanup();
                left.style.display = right.style.display = "none";
            }
        };
    }

    function lateralTicks(topX, topY, baseX, baseY, marks, maximum, labels) {
        return marks.map(function (value, index) {
            var fraction = value / maximum;
            var x = baseX + (topX - baseX) * fraction;
            var y = baseY + (topY - baseY) * fraction;
            // Leave a gap above the fixed speed-limit sign and card markers.
            var labelY = value <= 50 ? y - 8 : y + 5;
            var labelX = value === maximum ? x + 43 : x - 18;
            var label = labels ? '<text x="' + labelX + '" y="' + labelY + '">' + value + '</text>' : "";
            return '<g style="--tick-delay:' + index * 65 + 'ms"><path d="M' + (x - 4) + ' ' + y
                + 'h-10"/>' + label + '</g>';
        }).join("");
    }

    // Global panel coordinates for the paired Lateral rails. The bright edge
    // passes just to the right of the fixed READY and ESP apertures.
    var lateralRail = { x: 232, y: 144, baseX: 580, baseY: 651, width: 120, rear: 75, rearWidth: 94 };
    function lateralPoint(fraction, offset) {
        var r = lateralRail;
        return (r.baseX + (r.x - r.baseX) * fraction + offset) + " "
            + (r.baseY + (r.y - r.baseY) * fraction);
    }
    function panePath(low, high, offset, width) {
        return "M" + lateralPoint(low, offset) + "L" + lateralPoint(high, offset)
            + "L" + lateralPoint(high, offset + width) + "L" + lateralPoint(low, offset + width) + "Z";
    }
    // A short spark that starts below the foot and leaves over the top; the window hides both ends.
    function spark(width, foot, top) {
        var length = Math.hypot(foot[0] - top[0], foot[1] - top[1]), k = 62 / length;
        var dx = (foot[0] - top[0]) * k, dy = (foot[1] - top[1]) * k;
        return '<g clip-path="url(#glint-window)"><path class="rail-glint" stroke="#ffd6a0" stroke-width="' + width
            + '" d="M' + (foot[0] + dx).toFixed(1) + ' ' + (foot[1] + dy).toFixed(1) + 'L' + foot.join(" ") + '"/></g>';
    }
    function lateralPair() {
        var r = lateralRail, gold = panePath(0, 1, r.rear, r.rearWidth);
        var blue = panePath(0, 1, 0, r.width);
        var edge = "M" + lateralPoint(0, 50) + "H" + r.baseX + "L" + lateralPoint(1, 0) + "h88";
        return '<g class="lateral-pair">'
            + '<g class="rail-pane"><path class="lateral-blue-glass" fill="url(#glass)" d="' + blue + '"/>'
            + '<path fill="url(#facets)" d="' + blue + '"/><path id="lateral-speed" fill="url(#signal)"/>'
            + '<path opacity=".3" fill="url(#facets)" d="' + blue + '"/></g>'
            + '<g class="rail-light"><path fill="url(#blade)" d="' + gold + '"/>'
            + '<path d="M' + lateralPoint(1, r.rear) + 'L' + lateralPoint(0, r.rear) + 'h' + r.rearWidth
            + '" fill="none" stroke="#bcd7eb" stroke-opacity=".55" stroke-width="2"/>'
            + '<path class="lateral-power-live" d="M' + lateralPoint(0, r.rear + r.rearWidth - 14)
            + 'L' + lateralPoint(1, r.rear + r.rearWidth - 14) + '" pathLength="100" opacity="0"/></g>'
            + '<g class="lateral-speed-scale lateral-ticks">'
            + lateralTicks(r.x + 8, r.y + 10, r.baseX - 9, r.baseY - 11, [0, 50, 100, 150, 200], 200, true) + '</g>'
            + '<g class="lateral-power-scale lateral-ticks">'
            + lateralTicks(r.x + r.rear + r.rearWidth - 4, r.y, r.baseX + r.rear + r.rearWidth - 4,
                r.baseY, [25, 50, 75], 100, false) + '</g>'
            + '<path class="rail-rim" fill="none" stroke="#ecf5ff" stroke-width="6" d="' + edge + '"/>'
            + spark(8, [r.baseX, r.baseY], [r.x, r.y]) + '</g>';
    }

    // Lateral over the map: two crossed bars between the ends of the gold lines. The front one
    // leans like the Lateral rail, so it can slide between both places. The one behind climbs
    // from its end to the top line. y runs down; offsets are horizontal.
    var edge = { x: 24, y: 342, lean: 212 / 309, foot: 651, top: 144, glass: 72, width: 125 };
    function front(offset, y) { return [edge.x + offset + edge.lean * (y - edge.y), y]; }
    function behind(offset, y) { return [edge.x + offset + edge.lean * (edge.y - y), y]; }
    // Where a line of the front bar crosses a line of the one behind.
    function crossing(frontOffset, behindOffset) {
        return front(frontOffset, edge.y - (frontOffset - behindOffset) / (2 * edge.lean));
    }
    function shape(points) {
        return points.length ? "M" + points.map(function (p) { return p[0].toFixed(1) + " " + p[1].toFixed(1); }).join("L") + "Z" : "";
    }
    function frontPane(left, right, y) {
        return shape([front(left, edge.foot), front(left, y), front(right, y), front(right, edge.foot)]);
    }
    // The part of the rear glass the front bar leaves in sight, filled up to y.
    function rearFill(y) {
        var pane = [crossing(edge.glass, 5), behind(5, edge.top), behind(edge.glass - 4, edge.top), crossing(edge.glass, edge.glass - 4)];
        var kept = [];
        pane.forEach(function (p, i) {
            var q = pane[(i + 1) % pane.length], inside = p[1] >= y;
            if (inside) kept.push(p);
            if (inside !== (q[1] >= y)) kept.push([p[0] + (q[0] - p[0]) * (y - p[1]) / (q[1] - p[1]), y]);
        });
        return shape(kept);
    }
    function edgeTicks(values, side) {
        return '<g class="lateral-ticks">' + values.map(function (value) {
            var p = side(edge.glass, edge.foot - (.02 + .96 * value / 200) * (edge.foot - edge.top));
            return '<path d="M' + p[0].toFixed(1) + ' ' + p[1].toFixed(1) + 'h-10"/><text x="' + (p[0] + (value === 50 ? -13 : 43)).toFixed(1)   /* 50: clear of the speed sign */
                + '" y="' + (p[1] + (value === 200 ? 12 : value ? 5 : -2)).toFixed(1) + '">' + value + '</text>';
        }).join("") + '</g>';
    }
    function edgeRail() {
        var g = edge.glass, w = edge.width, tip = front(0, edge.y), top = behind(0, edge.top), foot = front(0, edge.foot);
        var rearGlass = shape([crossing(g, 0), top, behind(g, edge.top), front(g, edge.y)]);
        var rearGold = shape([crossing(w, g), behind(g, edge.top), behind(w, edge.top), front(w, edge.y)]);
        var blue = frontPane(0, g, edge.top), gold = frontPane(g, w, edge.top);
        // Everything to the right of a line of the bar behind.
        function limit(id, offset) {
            var low = behind(offset, edge.y + 40), high = behind(offset, edge.top);
            return '<clipPath id="' + id + '"><path d="M' + low.join(" ") + 'L' + high.join(" ") + 'V0H1920V720H0V' + low[1] + 'Z"/></clipPath>';
        }
        function shade(id, offset) {   // square to the front bar, fading over 58 px
            return '<linearGradient id="' + id + '" gradientUnits="userSpaceOnUse" x1="' + (edge.x + offset) + '" y1="' + edge.y
                + '" x2="' + (edge.x + offset + 47.8) + '" y2="' + (edge.y - 32.8) + '"><stop stop-color="#000" stop-opacity=".85"/>'
                + '<stop offset=".35" stop-color="#000" stop-opacity=".45"/><stop offset="1" stop-color="#000" stop-opacity="0"/></linearGradient>';
        }
        return '<defs>' + limit("edge-glass", 0) + limit("edge-gold", g) + shade("edge-shade-glass", g) + shade("edge-shade-gold", w)
            + '<clipPath id="edge-front"><path d="' + frontPane(0, w, edge.y) + '"/></clipPath>'
            + '<radialGradient id="edge-sign-shade" gradientUnits="userSpaceOnUse" cx="264" cy="528" r="50"><stop offset=".45" stop-color="#000" stop-opacity=".8"/>'
            + '<stop offset="1" stop-color="#000" stop-opacity="0"/></radialGradient></defs>'
            + '<g class="edge-rail"><g class="edge-behind">'
            + '<g class="inner-bar"><path fill="#050b13" fill-opacity=".55" d="' + rearGold + '"/><path fill="url(#blade)" d="' + rearGold + '"/>'
            + '<path fill="url(#edge-shade-gold)" d="' + rearGold + '"/></g>'
            + '<path fill="url(#glass)" d="' + rearGlass + '"/><path fill="url(#facets)" d="' + rearGlass + '"/><path id="edge-rear-speed" fill="url(#signal)"/>'
            + '<path opacity=".3" fill="url(#facets)" d="' + rearGlass + '"/><path fill="url(#edge-shade-glass)" d="' + rearGlass + '"/>'
            + '<path d="M' + crossing(w, g).join(" ") + 'L' + behind(g, edge.top).join(" ") + '" stroke="#bcd7eb" stroke-opacity=".55" stroke-width="2"/>'
            + '<path fill="none" stroke="#ecf5ff" stroke-width="6" d="M' + tip.join(" ") + 'L' + top.join(" ") + 'h88"/>'
            + edgeTicks([150, 200], behind) + '</g>'
            + '<g class="inner-bar" clip-path="url(#edge-gold)"><g class="edge-front"><path fill="#050b13" fill-opacity=".55" d="' + gold + '"/><path fill="url(#blade)" d="' + gold + '"/></g></g>'
            + '<g clip-path="url(#edge-glass)"><g class="edge-front"><path fill="url(#glass)" d="' + blue + '"/><path fill="url(#facets)" d="' + blue + '"/><path id="edge-speed" fill="url(#signal)"/>'
            + '<path opacity=".3" fill="url(#facets)" d="' + blue + '"/>'
            + '<path d="M' + front(g, edge.foot).join(" ") + 'L' + front(g, edge.top).join(" ") + '" stroke="#bcd7eb" stroke-opacity=".55" stroke-width="2"/>'
            + '<path fill="none" stroke="#ecf5ff" stroke-width="6" d="M' + (foot[0] + 50) + ' ' + foot[1] + 'H' + foot[0] + 'L' + front(0, edge.top).join(" ") + '"/></g></g>'
            + '<g class="edge-front">' + edgeTicks([0, 50, 100], front) + '</g>'
            + '<circle class="edge-sign" clip-path="url(#edge-front)" cx="264" cy="528" r="50" fill="url(#edge-sign-shade)"/></g>';
    }

    function create(options) {
        var mount = options.mount;
        mount.innerHTML = '<svg viewBox="0 0 1920 720" width="1920" height="720" aria-hidden="true"><defs>'
            + '<clipPath id="glint-window"><path d="M0 141H1920V654H0Z"/></clipPath>'
            + '<clipPath id="lane-window"><path d="M0 0H780V720H0Z M1140 0H1920V720H1140Z"/></clipPath>'
            + '<clipPath id="alert-window"><path d="M0 0H960V720H0V654H518V188H0Z" clip-rule="evenodd"/></clipPath>'
            + '<linearGradient id="edge-light" x2="0" y2="1"><stop stop-color="var(--glass-gold)" stop-opacity=".55"/><stop offset=".45" stop-color="var(--glass-hot)" stop-opacity=".18"/><stop offset=".85" stop-color="var(--glass-hot)" stop-opacity=".35"/><stop offset="1" stop-color="var(--glass-gold)" stop-opacity=".75"/></linearGradient>'
            + '<linearGradient id="glass-sheen" x1="0" y1=".62" x2="1" y2=".28"><stop offset=".38" stop-color="#fff" stop-opacity="0"/><stop offset=".5" stop-color="#e8f2ff" stop-opacity=".09"/><stop offset=".56" stop-color="#fff" stop-opacity=".02"/><stop offset=".62" stop-color="#fff" stop-opacity=".16"/><stop offset=".645" stop-color="#fff" stop-opacity="0"/></linearGradient>'
            // Square to the seam (317.8,246.8)-(569,639), fading 66 px into the inner sheet.
            + '<linearGradient id="sheet-shadow" gradientUnits="userSpaceOnUse" x1="443.4" y1="442.9" x2="499" y2="407.3">'
            + '<stop stop-color="#000" stop-opacity=".74"/><stop offset=".22" stop-color="#000" stop-opacity=".46"/>'
            + '<stop offset=".55" stop-color="#000" stop-opacity=".17"/><stop offset="1" stop-color="#000" stop-opacity="0"/></linearGradient>'
            + '<radialGradient id="foot-light"><stop stop-color="#fff4c4"/><stop offset="1" stop-color="#ff9a47" stop-opacity="0"/></radialGradient>'
            + '<clipPath id="near-window"><path d="' + nearGlass + '"/></clipPath>'
            // Above the sheets' top line up to the far sheet's outer edge; below it, up to the near sheet's inner edge.
            + '<clipPath id="backing-cut"><path d="M0 0H331.7L431.7 156.2L317.8 246.8L569 639V720H0Z"/></clipPath>'
            + '<clipPath id="far-window"><path d="' + farGlass + '"/></clipPath>'
            + '<clipPath id="blade-window"><path d="' + nearGlass + farGlass + '"/></clipPath>'
            + paints() + '</defs>'  + sill() + lateralTrim()
            + '<g class="single-rail"><g class="native-rail">'
            + '<g class="rail-pane"><path fill="url(#glass)" d="M132 144H252L695 651H575Z"/>'
            + '<path fill="url(#facets)" d="M132 144H252L695 651H575Z"/><path id="single-speed" fill="url(#signal)"/>'
            + '<path opacity=".3" fill="url(#facets)" d="M132 144H252L695 651H575Z"/></g>'
            + '<g class="rail-light"><path fill="url(#blade)" d="M207 144H301L745 651H650Z"/>'
            + '<path d="M207 144L650 651H745" fill="none" stroke="#bcd7eb" stroke-opacity=".55" stroke-width="2"/></g>'
            + '<path class="rail-rim" fill="none" stroke="#ecf5ff" stroke-width="7" d="M625 651H575L132 144H220"/>'
            + spark(9, [575, 651], [132, 144]) + '</g>' + lateralPair() + '</g>' + edgeRail()
            + face(false) + face(true) + '</svg>';
        function gauge(selector, position, minimum) {
            var group = mount.querySelector(selector);
            var live = group.querySelector(".live"), cursor = group.querySelector(".cursor"), level = group.querySelector(".level");
            var previous, percent, zero = position(0);
            return {
                draw: function (value) {
                    if (previous === value) return;
                    previous = value;
                    var t = Math.max(minimum, Math.min(1, position(value)));
                    live.setAttribute("d", value === null ? "" : ribbon(Math.min(t, zero), Math.max(t, zero), 5, 72));
                    live.classList.toggle("charging", t < zero);
                    group.classList.toggle("recovering", t < zero);
                    cursor.setAttribute("d", value === null ? "" : "M" + point(t, -8) + "l82 -4v8Z");
                },
                level: function (value) {
                    if (percent === value) return;
                    percent = value;
                    level.setAttribute("d", levelBand(Math.min(100, Math.max(0, value || 0))));
                }
            };
        }
        var glint = reflection(mount.parentNode);
        // The status hook runs after the controller has applied the mode.
        window.G20Gauges.renderLoad = glint.update;
        var reading = document.getElementById("vector-power");
        var primary = reading.querySelector(".power-value"), secondary = reading.querySelector("small");
        var single = mount.querySelector("#single-speed"), previousSpeed, previousPower;
        var lateralPower = mount.querySelector(".lateral-power-live");
        var lateralSpeed = mount.querySelector("#lateral-speed"), edgeSpeed = mount.querySelector("#edge-speed"), rearSpeed = mount.querySelector("#edge-rear-speed");
        function fillRail(rail, share) {
            var length = Math.max(0, Math.min(100, share));
            rail.setAttribute("stroke-dasharray", length ? length + " 100" : "0 100");
            rail.setAttribute("opacity", length ? "1" : "0");
        }
        var speed = gauge(".velocity", speedPosition, zeroMark);
        var power = gauge(".power", powerPosition, zeroMark);
        // The Lateral and card 0 rails stay mounted out of sight. Draw only the one on show, and catch up
        // when the layout changes, before that frame is painted.
        var root = mount.parentNode, pending = {}, edgeRailNode = mount.querySelector(".edge-rail"), edgeTimer = null;
        function rails() {
            var shown = root.classList, native = shown.contains("card-native"), lateral = shown.contains("lateral");
            var crossed = shown.contains("is-projecting") && (native || lateral);
            // The crossed bars slide only into and out of the map, not on a card change while they are out of sight.
            if (crossed) {
                clearTimeout(edgeTimer);
                edgeTimer = null;
                edgeRailNode.classList.add("is-live");
            } else if (edgeTimer === null && edgeRailNode.classList.contains("is-live")) {
                edgeTimer = setTimeout(function () { edgeTimer = null; edgeRailNode.classList.remove("is-live"); }, 700);
            }
            var kmh = previousSpeed, fraction = Math.max(0, Math.min(1, (kmh || 0) / 200));
            // Horizontal ends stay flush with the rail at 0 and 200 km/h.
            if (native && pending.single) {
                pending.single = false;
                single.setAttribute("d", fraction ? "M582 651l" + (-443 * fraction) + " " +
                    (-507 * fraction) + "h60L642 651Z" : "");
            }
            if ((lateral || native) && pending.lateral) {
                pending.lateral = false;
                lateralSpeed.setAttribute("d", fraction ? panePath(0, fraction, 5, 61) : "");
            }
            if (crossed && pending.edge) {
                pending.edge = false;
                var level = edge.foot - fraction * (edge.foot - edge.top);
                edgeSpeed.setAttribute("d", fraction ? frontPane(5, edge.glass - 4, level) : "");
                rearSpeed.setAttribute("d", rearFill(level));
            }
            if ((lateral || native) && pending.power) {
                pending.power = false;
                fillRail(lateralPower, previousPower || 0);
            }
        }
        var layout = new MutationObserver(rails);
        layout.observe(root, { attributes: true, attributeFilter: ["class"] });
        // The host already coalesces telemetry into one render per frame.
        return {
            set: function (kmh, kw, share) {
                speed.draw(kmh);
                if (previousSpeed !== kmh) {
                    previousSpeed = kmh;
                    pending.single = pending.lateral = pending.edge = true;
                }
                // The car's own share of its scale; volts x amps against fixed ends until that arrives.
                var value = share === null || share === undefined ? percent(kw) : share;
                power.draw(value);
                if (previousPower !== value) {
                    previousPower = value;
                    pending.power = true;
                }
                rails();
                var percentLabel = value === null ? "--" : String(Math.round(value));
                if (primary.textContent !== percentLabel) primary.textContent = percentLabel;
                var label = (kw === null ? "--" : Math.round(kw)) + " kW";
                if (secondary.textContent !== label) {
                    secondary.textContent = label;
                    reading.classList.toggle("regen", kw < 0);
                }
            },
            setLevels: function (fuel, battery) { speed.level(fuel); power.level(battery); },
            cleanup: function () {
                delete window.G20Gauges.renderLoad;
                layout.disconnect();
                clearTimeout(edgeTimer);
                glint.cleanup();
            }
        };
    }
    // Offset the same curve used for the right dial, including its rounded tip.
    function selectorSegment(index, count) {
        var row = 606 - (count - 1 - index) * 35;
        var t = (610 - row) / 466, half = 11 / 466;
        return { x: 1920 - x(t) - 151, y: row, path: rail(t + half, t - half, 151) };
    }
    window.G20Gauges = { selectorSegment: selectorSegment, create: create, percent: percent, appBounds: [0, 0, 1920, 720] };   // the map fills the panel under the dials (owner 2026-12-21)
})();

