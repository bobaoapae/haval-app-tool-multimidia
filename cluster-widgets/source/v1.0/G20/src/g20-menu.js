(function () {
    "use strict";

    // The right dial is the menu. Card 1 is a ring of pages (UP/DOWN), each one with at most one
    // level below it (ENTER opens, BACK returns). Card 3 is the climate page. The host owns
    // which card is on screen; this file never asks for another one.
    var LABELS = {
        driveMode: { 0: "Normal", 1: "Sport", 2: "Eco", 3: "Neve", 4: "Areia", 5: "Lama", 11: "AWD" },
        propulsion: { 0: "HEV", 1: "EVP", 3: "EV" },
        steer: { 0: "Normal", 1: "Esportiva", 2: "Conforto" },
        regen: { 0: "Normal", 1: "Alta", 2: "Baixa" },
        esp: { 0: "Desligado", 1: "Ligado" }
    };
    var PAGES = [
        { id: "power", title: "Potência" },
        { id: "trip", title: "Viagem" },
        { id: "tires", title: "Pneus" },
        { id: "vehicle", title: "Veículo", list: true },
        { id: "look", title: "Aparência", list: true }
    ];
    var SETTINGS = [
        { title: "Condução", field: "driveMode", key: "car.drive_setting.drive_mode", values: [0, 2, 1] },
        { title: "Propulsão", field: "propulsion", key: "car.ev_setting.power_model_config", values: [0, 1, 3] },
        { title: "Direção", field: "steer", key: "car.drive_setting.steering_wheel_assist_mode", values: [2, 0, 1] },
        { title: "Regeneração", field: "regen", key: "car.ev_setting.energy_recovery_level", values: [2, 0, 1] },
        { title: "ESP", field: "esp", key: "car.drive_setting.esp_enable", values: [1, 0] }
    ];
    var ONE_PEDAL_KEY = "car.ev.setting.pedal_control_enable";
    var RESERVE_KEY = "car.ev_setting.power_reserve_config";
    var LIST_ROWS = 5, MAP_ROWS = 7;    // MAP_ROWS: the compact list VectorGT shows beside the map
    var MENU_LEFT = 1346, CONTENT_TOP = 258;    // #g20-menu and its sections in g20.css
    var ROW_HEIGHT = 58, ROW_STEP = 63;
    var PARKED = 3;             // car.basic.gear_status
    var HISTORY = 30;           // one sample per heartbeat (2 s): the last minute
    var ANSWER_MS = 2600;
    var PAGER_MS = 2600, PAGER_STEP = 48;     // how long the page names stay, and their spacing in g20.css

    function create(options) {
        var root = options.root, mount = options.mount, state = options.state, colors = options.colors;
        // VectorGT shares this menu with its own dial and colours: appearance previews live inside its settings.
        var curve = window.G20Geometry && window.G20Geometry.menuItem;
        // Only themes with a transparent centre can expose the factory lane view.
        var surroundings = mount.getAttribute("data-oem-view");
        var pages = surroundings ? [{ id: "oem", title: surroundings }].concat(PAGES) : PAGES;
        if (mount.getAttribute("data-hide-tires") === "true") {
            pages = pages.filter(function (page) { return page.id !== "tires"; });
        }
        var speedView = mount.getAttribute("data-speed-view");
        if (speedView) pages.unshift({ id: "speed", title: speedView });
        var settings = SETTINGS, choices = null;
        if (colors.wallpapers) {
            pages = pages.filter(function (p) { return p.id !== "look"; }).map(function (p) {
                return p.id === "vehicle" ? { id: "vehicle", title: "Configurações", list: true } : p;
            });
            pages.splice(pages.findIndex(function (p) { return p.id === "trip"; }), 0,
                { id: "navigation", title: "Navegação" });
            if (mount.getAttribute("data-hide-media") !== "true") {
                pages.splice(pages.length - 1, 0, { id: "media", title: "Mídia" });
            }
            // First of its part: it decides whether the settings of the inner bars apply.
            settings = SETTINGS.concat(colors.inner ? [{ title: "Internas", field: "inner", choices: colors.inner }] : [], [
                { title: "Cor", field: "color", choices: colors },
                { title: "Fundo", field: "wallpaper", choices: colors.wallpapers }
            ]);
            // The glass sheets' own colour and animation; `group` opens a new part of the list.
            if (colors.sheets) settings.push({ title: "Barras", field: "sheets", choices: colors.sheets });
            if (colors.speedBars) settings.push({ title: "Velocidade", field: "speedBars", choices: colors.speedBars });
            if (colors.bars) settings.push({ title: "Animação", field: "bars", choices: colors.bars });
            settings[SETTINGS.length].group = "Visual";
        }
        var previews = !colors.wallpapers && typeof colors.preview === "function";
        var disposed = false, frame = null;
        var card = 0, pageIndex = 0, open = false;
        var settingIndex = 0, colorIndex = 0, graph = "power", trip = "A", clearPower = false;
        // VectorGT opens on the page the driver left (src/picker.js there).
        var memory = window.VectorMemory;
        if (memory) {
            var pageIds = pages.map(function (page) { return page.id; });
            pageIndex = pageIds.indexOf(memory.read("vectorGTPage", pageIds));
            trip = memory.read("vectorGTTrip", ["A", "B"]);
            clearPower = memory.read("vectorGTPowerBackground", ["Visível", "Oculto"]) === "Oculto";
        }
        var pending = null, note = "", noteTimer = null, pagerTimer = null;
        var picker = speedView && window.VectorPicker(root);
        var lastKeyAt = -Infinity;
        var regenBeforeOnePedal = null;
        var signedGraph = options.root.dataset.theme === "VectorGT";
        var secondaryGraph = signedGraph ? "consumption" : "speed";
        var history = { power: [], speed: [], consumption: [] };
        // VectorGT: lowest and highest power of each history step, from every reading and not only the sampled one.
        var powerPeaks = [], stepPeak = null;
        var speeds = [];                    // km/h beside each power sample: average consumption is energy over distance
        // The same figures since the car started, kept as running totals.
        var journey = null, journeyTime = null;
        function newJourney() { journey = { power: null, consumption: null, energy: 0, distance: 0, count: 0 }; }
        newJourney();
        var acPreference = window.G20Shared.createAcFocusPreference(function () { return window.Android; });
        var acFocus = acPreference.restore();
        var acTouched = false;

        // The same rows show the names of any choice, so there must be enough for the longest list.
        var lookRows = colors.palettes.slice();
        settings.forEach(function (item) {
            while (item.choices && lookRows.length < item.choices.names.length) lookRows.push({ name: "", primary: "transparent" });
        });

        // The band below the power reading: small facets that light up from the centre as the power grows. Only lit
        // facets are drawn, so a low power leaves the panel clean (owner 2026-12-23). They are shared among ten sheets.
        // Six stay where they are and light up in turn, so a light keeps running outwards. The other four fade away one at a
        // time and come back with facets in other places, picked at random among the empty ones. A sheet is redrawn only
        // while it is out of sight; otherwise just the opacity of the sheets moves.
        var FACET_LEVELS = 28, FACET_WAVES = 6, FACET_SHEETS = 10, FACET_TONES = [.5, .74, 1];
        var facetSpots = [], facetSheets = [];
        function facetPaths(spots) {
            var levels = [];
            for (var n = 0; n < FACET_LEVELS; n++) levels.push(["", "", ""]);
            spots.forEach(function (spot) { levels[spot.level][spot.tone] += spot.d; });
            return levels;
        }
        // Takes this sheet's share of the empty places; what it held before is empty again.
        function scatter(sheet, chance) {
            (facetSheets[sheet] || []).forEach(function (spot) { spot.taken = false; });
            return facetSheets[sheet] = facetSpots.filter(function (spot) {
                return !spot.taken && chance() < .24 * spot.dense && (spot.taken = true);
            });
        }
        function powerFacets() {
            var seed = 11, side = 9, tall = 7.8, half = 320, rows = 4, ends = 70;
            function chance() { seed = seed * 16807 % 2147483647; return seed / 2147483647; }
            for (var sheet = 0; sheet < FACET_WAVES; sheet++) facetSheets.push([]);
            for (var row = 0; row < rows; row++) for (var i = -ends; i <= ends; i++) {
                var x = half + i * side / 2, y = 14.4 + row * tall, up = (i + row) % 2 === 0, off = Math.abs(row - (rows - 1) / 2);
                // Ragged towards the ends: the outer rows thin out by chance, so a high power breaks up instead of filling a bar.
                var out = Math.abs(i) / ends, along = out + out * (off - .5) * (.04 + .2 * chance());
                if (along > 1.02) continue;
                var top = y + (up ? 1 : .35), foot = y + tall - (up ? .35 : 1), reach = side / 2 - .65;
                var level = Math.round(along * (FACET_LEVELS - 3) + (chance() - .5) * (3 + 8 * out));
                var spot = {
                    d: up ? "M" + x + " " + top + "L" + (x + reach) + " " + foot + "H" + (x - reach) + "Z"
                        : "M" + x + " " + foot + "L" + (x + reach) + " " + top + "H" + (x - reach) + "Z",
                    level: Math.max(0, Math.min(FACET_LEVELS - 1, level)),
                    tone: Math.min(2, Math.floor(chance() * 2 + (up ? 1 : 0))),
                    dense: 1 - .6 * Math.pow(out, 1.4),      // more gaps the wider it gets
                    taken: false
                };
                facetSpots.push(spot);
                if (chance() > .36 * spot.dense) continue;
                spot.taken = true;
                facetSheets[Math.floor(Math.abs(i) / 3.5 + off * .4 + chance() * .8) % FACET_WAVES].push(spot);
            }
            for (sheet = FACET_WAVES; sheet < FACET_SHEETS; sheet++) scatter(sheet, chance);
            return '<div class="power-facets" aria-hidden="true">' + facetSheets.map(function (spots) {
                return '<svg viewBox="0 0 640 60" aria-hidden="true">' + facetPaths(spots).map(function (tones) {
                    return "<g>" + tones.map(function (d, tone) { return '<path fill-opacity="' + FACET_TONES[tone] + '" d="' + d + '"/>'; }).join("") + "</g>";
                }).join("") + '</svg>';
            }).join("") + '</div>';
        }

        mount.innerHTML = [
            '<header class="g20-menu-head"><h2 data-g20="title"></h2><div class="g20-dots" data-g20="dots">', pages.map(function () { return "<i></i>"; }).join(""), '</div></header>',
            '<section data-page="power"><div class="g20-metric g20-metric-rpm"><strong data-g20="rpm">--</strong><span>rpm<small>x1000</small></span></div>',
            '<div class="g20-metric g20-metric-kw">' + (curve ? '<strong data-g20="percent">--</strong><span>%</span>' : '<strong data-g20="kw">--</strong><span>kW</span>') + '</div>' + (signedGraph ? powerFacets() : "") + '</section>',
            '<section data-page="graph"><div class="g20-metric g20-metric-graph"><strong data-g20="graph-value">--</strong><span data-g20="graph-unit">kW</span></div><div class="g20-graph" data-g20="graph">',
            (signedGraph
                ? '<svg viewBox="0 0 300 120" preserveAspectRatio="none" aria-hidden="true"><defs><linearGradient id="vector-graph-signal" x2="0" y2="1" gradientUnits="userSpaceOnUse" gradientTransform="scale(1 120)"><stop offset=".5" stop-color="#f1f8ff"/><stop offset=".5" stop-color="#36ef77"/></linearGradient></defs><path class="graph-axis"/><path class="graph-stem"/><path class="graph-trace"/><path class="graph-peak graph-peak-high"/><path class="graph-peak graph-peak-low"/></svg>'
                : new Array(HISTORY + 1).join("<i></i>")), '</div><div class="g20-graph-foot"><span>60 s</span><span data-g20="graph-range"></span></div>' + (signedGraph
                ? '<div class="g20-graph-foot graph-extremes"><span>Mín <b data-g20="graph-low">--</b></span><span>Máx <b data-g20="graph-high">--</b></span></div>' : '') + '</section>',
            signedGraph ? '<div class="graph-stats"><b><svg viewBox="0 0 32 32" aria-hidden="true">'
                + '<path class="route" d="M7 27H20.5A4.6 4.6 0 0 0 20.5 17.8H12A4.6 4.6 0 0 1 12 8.6H12.5"/><circle cx="6" cy="27" r="4"/>'
                + '<path class="pin" fill-rule="evenodd" d="M23 1.5A7 7 0 0 0 16 8.5C16 13 20 16.4 23 21C26 16.4 30 13 30 8.5A7 7 0 0 0 23 1.5ZM23 5.7A2.8 2.8 0 1 1 22.99 5.7Z"/></svg>Trip</b>'
                + [["high", "MAX"], ["low", "MIN"], ["mean", "AVG"]].map(function (stat) {
                    return '<span>' + stat[1] + '<i data-g20="journey-' + stat[0] + '">--</i><small>kW</small></span>';
                }).join("") + '</div>' : "",
            '<section data-page="trip"><div class="g20-metric g20-metric-trip"><strong data-g20="trip-distance">--</strong><span>km</span></div><dl>',
            '<div class="g20-trip-row g20-cut"><i class="g20-edge"></i><dt>Tempo</dt><dd data-g20="trip-time">--</dd></div><div class="g20-trip-row g20-cut"><i class="g20-edge"></i><dt>Média</dt><dd data-g20="trip-speed">--</dd></div><div class="g20-trip-row g20-cut"><i class="g20-edge"></i><dt>Consumo</dt><dd data-g20="trip-consumption">--</dd></div>',
            signedGraph ? '<div class="g20-trip-row g20-cut"><i class="g20-edge"></i><dt>Elétrico</dt><dd><span data-g20="trip-energy">--</span><small>kWh/100</small></dd></div>' : "",
            '</dl></section>',
            '<section data-page="tires"><div class="g20-tires">',
            ["FL", "FR", "RL", "RR"].map(function (id) { return '<div class="g20-tire g20-tire-' + id + '"><strong data-g20="tire-' + id + '">--</strong></div>'; }).join(""),
            curve ? '<i class="g20-car-top"></i><svg class="g20-leads" width="268" height="272" viewBox="0 0 268 272" aria-hidden="true"><path d="M0 88H58L75 74M268 88H210L193 74M0 246H58L75 232M268 246H210L193 232"/></svg>' : '<svg class="g20-car" viewBox="0 0 80 150" aria-hidden="true"><path d="M22 8Q40 0 58 8Q68 14 69 32L70 112Q70 136 60 142Q40 149 20 142Q10 136 10 112L11 32Q12 14 22 8Z"/><path d="M19 46Q40 37 61 46L56 62Q40 57 24 62ZM24 112Q40 117 56 112L60 126Q40 133 20 126Z"/></svg>', '</div><p class="g20-unit">psi</p></section>',
            '<section data-page="vehicle" class="g20-list">', settings.map(function (item) { return (item.group ? '<div class="g20-group">' + item.group + '</div>' : "") + '<div class="g20-row g20-cut"><i class="g20-edge"></i><span>' + item.title + '</span>' + (item.choices && item.choices.art !== undefined ? '<i class="g20-chip" data-g20="chip-' + item.field + '"></i>' : "") + '<b data-g20="set-' + item.field + '">--</b></div>'; }).join(""), '</section>',
            '<section data-page="look" class="g20-list">', lookRows.map(function (palette) { return '<div class="g20-row g20-cut"><i class="g20-edge"></i><i class="g20-swatch" style="background:' + palette.primary + '"></i><span>' + palette.name + '</span><b></b></div>'; }).join(""), '</section>',
            '<section data-page="ac"><div class="g20-ac g20-cut" data-focus="temp"><i class="g20-edge"></i><span>Temperatura</span><strong data-g20="ac-temp">--</strong><div class="g20-rail"><i data-g20="ac-rail"></i></div></div>',
            '<div class="g20-ac g20-cut" data-focus="fan"><i class="g20-edge"></i><span>Ventilação</span><strong data-g20="ac-fan">--</strong><div class="g20-fan" data-g20="ac-bars">', new Array(8).join("<i></i>"), '</div></div>',
            '<div class="g20-ac-flags"><b data-g20="ac-auto">Auto</b><b data-g20="ac-recycle">Recircular</b></div></section>',
            '<footer data-g20="hint"></footer>',
            // G20: a line runs out from under the title, bends down and ends in three bars, one per page
            // name: the one before, the current one and the next. The outer two names only slide in.
            curve ? '<div class="g20-pager" aria-hidden="true"><svg width="200" height="130" viewBox="-20 0 200 130"><path pathLength="1" d="M172 42H54Q46 42 40 48L-9 97Q-16 104-16 113V123"/></svg><i></i><i></i><i></i><div data-g20="names">' + new Array(6).join("<span></span>") + '</div></div>'
                : ""
        ].join("");
        var selector = !curve && window.G20Status && window.G20Status.createSelector
            ? window.G20Status.createSelector(mount, pages) : null;

        var navigation = window.VectorContent;
        if (navigation) navigation.onStart = function () {
            if (disposed || card !== 1 || open || options.warning() || root.classList.contains("choosing")) return;
            pageIndex = pages.findIndex(function (p) { return p.id === "navigation"; });
            hidePager();
            schedule();
        };
        var el = Object.create(null);
        Array.prototype.forEach.call(mount.querySelectorAll("[data-g20]"), function (node) { el[node.getAttribute("data-g20")] = node; });
        var sections = Array.prototype.slice.call(mount.querySelectorAll("[data-page]"));
        var acBlocks = Array.prototype.slice.call(mount.querySelectorAll("[data-focus]"));
        var dots = Array.prototype.slice.call(el.dots.children);
        var bars = Array.prototype.slice.call(el.graph.children);
        var fanBars = Array.prototype.slice.call(el["ac-bars"].children);
        function rowsOf(id) { return Array.prototype.slice.call(mount.querySelectorAll('[data-page="' + id + '"] .g20-row')); }
        var groups = mount.querySelectorAll(".g20-group");
        var rows = { vehicle: rowsOf("vehicle"), look: rowsOf("look") };

        // Cuts an item to the curve of the dial. `top` is measured from the top of its page.
        // `start` lines the labels of a list up; without it the text follows the curve too.
        function follow(node, top, height, textHalf, start) {
            if (!curve) return;
            var item = curve(CONTENT_TOP + top, height, textHalf);
            node.style.marginLeft = (item.left - MENU_LEFT).toFixed(1) + "px";
            node.style.width = item.width.toFixed(1) + "px";
            node.style.paddingLeft = (start ? start - item.left : item.padLeft + 14).toFixed(1) + "px";
            node.style.paddingRight = (item.padRight + 16).toFixed(1) + "px";
            if (!node.classList.contains("g20-cut")) return;
            node.style.clipPath = item.shape;
            node.querySelector(".g20-edge").style.clipPath = item.edge;
        }
        // The first x that is clear of the curve in every row of a list.
        function labelStart(top, step, count, height) {
            if (!curve) return 0;
            var start = 0;
            for (var i = 0; i < count; i++) {
                var item = curve(CONTENT_TOP + top + step * i, height, 12);
                start = Math.max(start, item.left + item.padLeft + 8);
            }
            return start;
        }
        var listStart = labelStart(0, ROW_STEP, 5, ROW_HEIGHT), tripStart = labelStart(130, 54, 3, 54);
        mount.classList.toggle("is-curved", Boolean(curve));
        acBlocks.forEach(function (block, index) { follow(block, 132 * index, 122, 48); });
        follow(mount.querySelector(".g20-ac-flags"), 264, 46, 20);
        Array.prototype.forEach.call(mount.querySelectorAll(".g20-trip-row"), function (row, index) { follow(row, 130 + 54 * index, 54, 12, tripStart); });

        // Shown when the page changes; `step` is the way the names travel.
        function showPager(step) {
            if (curve) Array.prototype.forEach.call(el.names.children, function (name, index) {
                name.textContent = pages[(pageIndex + index - 2 + pages.length) % pages.length].title;
            });
            if (curve && pagerTimer !== null && step) {
                el.names.style.transition = "none";
                el.names.style.transform = "translateY(" + step * PAGER_STEP + "px)";
                void el.names.offsetWidth;
                el.names.style.transition = "";
                el.names.style.transform = "";
            }
            window.clearTimeout(pagerTimer);
            pagerTimer = window.setTimeout(hidePager, PAGER_MS);
            mount.classList.add("is-paging");
        }

        function hidePager() {
            if (pagerTimer !== null) window.clearTimeout(pagerTimer);
            pagerTimer = null;
            mount.classList.remove("is-paging");
        }

        function text(id, value) {
            var next = String(value);
            if (el[id].textContent !== next) el[id].textContent = next;
        }

        function number(value, decimals) {
            if (value === null || !Number.isFinite(value)) return "--";
            var fixed = value.toFixed(decimals || 0);
            return (Number(fixed) === 0 ? (0).toFixed(decimals || 0) : fixed).replace(".", ",");
        }

        function view() {
            if (card === 3) return "ac";
            if (choices) return "look";
            var id = pages[pageIndex].id;
            return id === "power" && open ? "graph" : id;
        }

        function settingLabel(item) {
            var value = state[item.field];
            if (item.field === "regen" && state.onePedal === 1) return "One-Pedal";
            if (item.field === "propulsion" && value === 0 && state.reserve === 2) return state.reserveSoc === null ? "HEV Prior." : "HEV " + number(state.reserveSoc) + "%";
            return value === null ? "--" : LABELS[item.field][value];
        }

        // A setting that does nothing with the others as they are, see `off` in VectorGT's profiles.js.
        function isOff(item) { return Boolean(item.choices && item.choices.off && item.choices.off()); }

        function renderList(id, focus, label) {
            var list = rows[id];
            var visibleRows = signedGraph && id === "vehicle" && root.classList.contains("is-projecting")
                ? MAP_ROWS : LIST_ROWS;
            // The rows of a choice are shared: only as many as it has names count.
            var count = id === "look" && choices ? choices.names.length : list.length;
            var start = Math.max(0, Math.min(count - visibleRows, focus - 2));
            list.forEach(function (row, index) {
                var slot = index - start;
                row.hidden = slot < 0 || slot >= visibleRows || index >= count;
                // Labels with a value beside them line up; the colours follow the curve themselves.
                if (!row.hidden && row.slot !== slot) { row.slot = slot; follow(row, ROW_STEP * slot, ROW_HEIGHT, 12, id === "look" ? 0 : listStart); }
                row.classList.toggle("is-focused", open && index === focus);
                // Beside the map the values follow the descending edge of the gauge.
                if (visibleRows === MAP_ROWS) row.style.setProperty("--settings-offset", 12 * Math.min(slot, MAP_ROWS - 1 - slot) + "px");
                label(row, index);
            });
            // A part's name goes with its first row, unless that row already leads the list.
            Array.prototype.forEach.call(id === "vehicle" ? groups : [], function (group) {
                var first = list.indexOf(group.nextElementSibling);
                group.hidden = first <= start || first >= start + visibleRows;
            });
        }

        function consumption(power) {
            // The measured speed, as in VectorGT's Eco reading: the shown one carries the dial's calibration.
            var speed = state.speed;
            return speed >= 10 && Number.isFinite(power) ? Math.max(0, power) * 100 / speed : null;
        }

        function widen(peak, value) {
            if (!Number.isFinite(value)) return peak;
            return peak ? { low: Math.min(peak.low, value), high: Math.max(peak.high, value) } : { low: value, high: value };
        }

        // Extremes of the visible minute, each with the step it belongs to. Consumption keeps to its samples:
        // a short spike at walking pace would flatten the whole curve.
        function extremes(samples) {
            var found = null;
            samples.forEach(function (sample, i) {
                var peak = graph === "power" ? powerPeaks[i] : widen(null, sample);
                if (!peak) return;
                if (!found) found = { low: peak.low, lowAt: i, high: peak.high, highAt: i };
                if (peak.low <= found.low) { found.low = peak.low; found.lowAt = i; }
                if (peak.high >= found.high) { found.high = peak.high; found.highAt = i; }
            });
            return found;
        }

        // kWh/100 km over a stretch, regeneration included. Too short a stretch says nothing.
        function meanConsumption(energy, distance) {
            var km = distance * 2 / 3600;
            return km < .1 ? null : energy * 100 / distance;
        }

        // Beside the graph: the drive since the car started.
        function renderStats() {
            var power = graph === "power", decimals = power ? 0 : 1;
            var total = power ? widen(journey.power, stepPeak && stepPeak.high) : journey.consumption;
            if (power && stepPeak) total = widen(total, stepPeak.low);
            var mean = power ? (journey.count ? journey.energy / journey.count : null) : meanConsumption(journey.energy, journey.distance);
            [["high", total && total.high], ["low", total && total.low], ["mean", mean]].forEach(function (stat) {
                text("journey-" + stat[0], Number.isFinite(stat[1]) ? number(stat[1], Math.abs(stat[1]) < 100 ? decimals : 0) : "--");
            });
        }

        function sampleJourney(peak) {
            // The car's own drive time starts over with each journey.
            if (state.tripATime !== null) {
                if (journeyTime !== null && state.tripATime < journeyTime) newJourney();
                journeyTime = state.tripATime;
            }
            var power = options.measuredPower(), speed = state.speed;
            speeds.push(speed);
            if (speeds.length > HISTORY) speeds.shift();
            // Parked, the readings may stand still with the car off: they are not part of the drive.
            if (state.gear === PARKED || !Number.isFinite(power) || !Number.isFinite(speed)) return;
            if (peak) journey.power = widen(widen(journey.power, peak.low), peak.high);
            journey.consumption = widen(journey.consumption, consumption(power));
            journey.energy += power;
            journey.distance += speed;
            journey.count++;
        }

        function renderVectorGraph() {
            var power = graph === "power";
            var value = power ? options.power() : consumption(options.power());
            var samples = history[graph];
            var floor = power ? 100 : 30;
            var peak = extremes(samples);
            renderStats();
            var scale = Math.ceil(Math.max(floor, Math.abs(value || 0), peak ? Math.abs(peak.low) : 0, peak ? Math.abs(peak.high) : 0,
                ...samples.filter(Number.isFinite).map(Math.abs)) / 10) * 10;
            var baseline = power ? 60 : 116;
            text("graph-value", value === null ? "--" : number(value, power ? 0 : 1));
            text("graph-unit", power ? "kW" : "kWh/100 km");
            text("graph-range", power ? "±" + scale + " kW" : "0–" + scale + " kWh/100 km");
            el.graph.querySelector(".graph-axis").setAttribute("d", "M0 " + baseline + "H300");
            // The legend fades on its own; a new value here starts it again.
            if (mount.getAttribute("data-graph") !== graph) mount.setAttribute("data-graph", graph);
            function xAt(i) { return ((HISTORY - samples.length + i) * 300 / (HISTORY - 1)).toFixed(1); }
            function yAt(sample) { return (baseline - sample / scale * (power ? 55 : 110)).toFixed(1); }
            var previous = false;
            var path = samples.map(function (sample, i) {
                if (!Number.isFinite(sample)) { previous = false; return ""; }
                var command = previous ? "L" : "M";
                previous = true;
                return command + xAt(i) + " " + yAt(sample);
            }).join("");
            var trace = el.graph.querySelector(".graph-trace");
            trace.setAttribute("d", path);
            trace.classList.toggle("consumption-trace", !power);
            // A steady minute has no peaks to point at.
            var marked = peak && number(peak.low, power ? 0 : 1) !== number(peak.high, power ? 0 : 1);
            var stems = "";
            ["low", "high"].forEach(function (end) {
                text("graph-" + end, peak ? number(peak[end], power ? 0 : 1) : "--");
                var at = marked ? peak[end + "At"] : 0;
                var spot = marked ? "M" + xAt(at) + " " + yAt(peak[end]) : "";
                el.graph.querySelector(".graph-peak-" + end).setAttribute("d", spot && spot + "h.01");
                // Between two samples the peak lies off the curve: tie it to its step.
                if (spot && Number.isFinite(samples[at])) stems += spot + "V" + yAt(samples[at]);
            });
            el.graph.querySelector(".graph-stem").setAttribute("d", stems);
        }

        function renderGraph() {
            if (signedGraph) { renderVectorGraph(); return; }
            var speed = graph === "speed";
            var value = speed ? options.speed() : options.power();
            text("graph-value", number(value));
            text("graph-unit", speed ? "km/h" : "kW");
            text("graph-range", speed ? "0 a 180 km/h" : "±100 kW");
            var samples = history[graph];
            bars.forEach(function (bar, index) {
                var sample = samples[index - (HISTORY - samples.length)];
                var known = sample !== undefined && sample !== null;
                var ratio = known ? Math.max(0.02, Math.min(1, Math.abs(sample) / (speed ? 180 : 100))) : 0;
                var transform = "scaleY(" + ratio.toFixed(3) + ")";
                if (bar.style.transform !== transform) bar.style.transform = transform;
                bar.classList.toggle("is-regen", !speed && known && sample < 0);
            });
        }

        function renderTrip() {
            var prefix = "trip" + trip;
            var minutes = state[prefix + "Time"], consumption = state[prefix + "Consumption"], speed = state[prefix + "Speed"];
            var total = minutes === null ? null : Math.round(minutes);
            text("trip-distance", number(state[prefix + "Distance"], 1));
            text("trip-time", total === null ? "--" : Math.floor(total / 60) + "h" + String(total % 60).padStart(2, "0"));
            text("trip-speed", speed === null ? "--" : number(speed) + " km/h");
            // The car sends L/100 km; zero has no km/L equivalent.
            text("trip-consumption", consumption === null || consumption === 0 ? "--" : number(100 / consumption, 1) + " km/L");
            var energy = state[prefix + "Energy"];
            if (signedGraph) text("trip-energy", energy === null ? "--" : number(energy, 1));
        }

        function renderAc() {
            var temp = state.acTemp;
            if (options.renderClimateTemperature) options.renderClimateTemperature(el["ac-temp"], temp);
            else text("ac-temp", temp === null ? "--" : temp <= 16 ? "LO" : temp >= 32 ? "HI" : number(temp, temp % 1 ? 1 : 0) + "°");
            text("ac-fan", state.acPower === 0 ? "OFF" : number(state.acFan));
            var rail = "scaleX(" + (temp === null ? 0 : (temp - 16) / 16).toFixed(3) + ")";
            if (el["ac-rail"].style.transform !== rail) el["ac-rail"].style.transform = rail;
            fanBars.forEach(function (bar, index) { bar.classList.toggle("is-on", state.acPower === 1 && state.acFan !== null && index < state.acFan); });
            acBlocks.forEach(function (block) { block.classList.toggle("is-focused", block.getAttribute("data-focus") === acFocus); });
            el["ac-auto"].classList.toggle("is-on", state.acAuto === 1);
            el["ac-recycle"].classList.toggle("is-on", state.acRecycle === 0);   // the car: 0 recirculates, 1 is outside air
        }

        function tripTitle(which) {
            if (selector) return which === "A" ? "Trip" : "Trip B";
            return "Viagem " + which;
        }

        // The theme's sheet of option pictures: one row per setting, cells of `width` by 0.4 `width`.
        function picture(node, source, index, width) {
            var place = -index * width + "px " + -source.art * width * .4 + "px";
            if (node.dataset.place === place) return;
            node.dataset.place = place;
            node.style.background = "";
            node.style.backgroundPosition = place;
        }

        // Only the facets between the last level and this one change.
        var facetGroups = signedGraph ? mount.querySelectorAll(".power-facets g") : [], facetLevel = 0;
        function lightFacets(level) {
            function set(index, lit) {
                for (var at = index; at < facetGroups.length; at += FACET_LEVELS) {
                    if (lit) facetGroups[at].setAttribute("class", "is-lit"); else facetGroups[at].removeAttribute("class");
                }
            }
            while (facetLevel < level) set(facetLevel++, true);
            while (facetLevel > level) set(--facetLevel, false);
        }

        // The light passes faster with more power: 1.2 s a turn at rest, .55 s at full. Changing the rate keeps each
        // sheet where it is; a new duration would make it jump. The page's animations start over each time it is shown.
        // They are kept from that start, because asking for them again would force a style pass on every change.
        var facetPace = 1, facetWaves = [], facetBand = signedGraph ? mount.querySelector(".power-facets") : null;
        function paceFacets(pace) {
            if (pace === facetPace) return;
            facetPace = pace;
            facetWaves.forEach(function (wave) { wave.updatePlaybackRate(pace); });
        }
        if (facetBand && facetBand.getAnimations) facetBand.addEventListener("animationstart", function (event) {
            if (event.target !== facetBand.lastElementChild) return;
            facetWaves = facetBand.getAnimations({ subtree: true });
            facetWaves.forEach(function (wave) { wave.updatePlaybackRate(facetPace); });
        });

        // A turn of facet-drift ends out of sight: the moment to move those facets.
        if (facetBand) facetBand.addEventListener("animationiteration", function (event) {
            if (event.animationName !== "facet-drift") return;
            var sheet = Array.prototype.indexOf.call(facetBand.children, event.target);
            facetPaths(scatter(sheet, Math.random)).forEach(function (tones, level) {
                var paths = facetGroups[sheet * FACET_LEVELS + level].children;
                tones.forEach(function (d, tone) { if (paths[tone].getAttribute("d") !== d) paths[tone].setAttribute("d", d); });
            });
        });

        function hint(current) {
            if (note) return note;
            if (choices && choices.note && choices.note()) return choices.note();
            if (choices) return "OK: confirmar · ↩: cancelar";
            if (current === "ac") {
                return signedGraph ? "" : "Segure OK: Auto · ↩: Recircular";
            }
            if (current === "power") return "OK: gráfico" + (signedGraph && !root.classList.contains("is-projecting") ? " · segurar alterna o fundo" : "");
            if (current === "graph") return "↑↓: " + (graph === "power" ? (signedGraph ? "consumo" : "velocidade") : "potência") + " · ↩";
            if (current === "trip") return "OK: " + (trip === "A" ? tripTitle("B") : tripTitle("A") + " · segure: zerar");
            if (current === "navigation" && navigation) return navigation.hint();
            if (current === "navigation" || current === "media" || current === "speed" || current === "tires" || current === "oem") return "";
            if (!open) return "OK: " + (current === "look" ? "escolher cor" : "ajustar");
            if (current === "vehicle") {
                var field = settings[settingIndex].field;
                if (field === "regen") return state.onePedal === 1 ? "OK: sair do One-Pedal" : "Segure OK: One-Pedal";
                if (field === "propulsion" && state.propulsion === 0 && state.reserve !== null) return "Segure OK: " + (state.reserve === 2 ? "Inteligente" : "Prioritário");
            }
            return current === "look" && previews ? "OK: escolher · ↩: cancelar" : "OK: aplicar · ↩: voltar";
        }

        function render() {
            frame = null;
            if (disposed || card === 0) return;
            if (choices && options.warning()) finishChoices(false);
            var current = view();
            if (navigation) navigation.focus(card === 1 && current === "navigation", options.warning());
            if (picker) picker.render(current, options.warning());
            if (surroundings) root.classList.toggle("oem-view", current === "oem");
            if (signedGraph) root.classList.toggle("power-clear", clearPower && (current === "power" || current === "graph"));
            // Writing the same value again still makes the browser recompute the element's styles.
            if (mount.getAttribute("data-view") !== current) mount.setAttribute("data-view", current);
            sections.forEach(function (section) {
                var away = section.getAttribute("data-page") !== current;
                if (section.hidden !== away) section.hidden = away;
            });
            text("title", current === "ac" ? "Clima" : current === "trip" ? tripTitle(trip) : current === "graph" ? (graph === "speed" ? "Velocidade" : graph === "consumption" ? "Consumo" : "Potência") : pages[pageIndex].title);
            if (selector) selector(choices ? "vehicle" : current, choices ? settings[settingIndex].title : el.title.textContent, root.classList.contains("is-projecting"));
            if (el.dots.hidden !== (card === 3)) el.dots.hidden = card === 3;
            dots.forEach(function (dot, index) { dot.classList.toggle("is-on", index === pageIndex); });
            mount.classList.toggle("is-open", open);
            mount.classList.toggle("has-pages", card === 1 && !open);
            if (current === "power") {
                var power = options.power();
                text("rpm", state.rpm === null ? "--" : number(state.rpm / 1000, 1));
                // G20 counts in percent here and keeps the kW in the dial's band.
                if (curve) text("percent", number(options.powerPercent())); else text("kw", number(power));
                var signed = curve ? options.powerPercent() : power;
                mount.classList.toggle("is-regen", signed !== null && Math.round(signed) < 0);
                mount.classList.toggle("is-engine-off", !(state.rpm > 0));
                if (signedGraph) {
                    // The same share as the dial. The curve keeps town driving visible.
                    var load = Math.min(1, Math.abs(options.powerPercent() || 0) / 100);
                    // The middle stays alive at 0 % too, as long as the car reports its power.
                    lightFacets(power === null ? 0 : Math.max(5, Math.ceil(Math.pow(load, .7) * FACET_LEVELS)));
                    paceFacets(1 + Math.round(load * 10) * .12);
                }
            }
            if (current === "graph") renderGraph();
            if (current === "trip") renderTrip();
            if (current === "tires") ["FL", "FR", "RL", "RR"].forEach(function (id) {
                var value = state["tire" + id];
                text("tire-" + id, value === null || value <= 0 ? "--" : number(value / 6.89476));
            });
            if (current === "vehicle") renderList("vehicle", settingIndex, function (row, index) {
                var item = settings[index];
                var off = isOff(item);
                row.classList.toggle("is-off", off);
                text("set-" + item.field, off ? "Ocultas" : item.choices ? (item.choices.label || item.choices.current)() : settingLabel(item));
                var chip = el["chip-" + item.field];
                if (chip) {
                    chip.hidden = off || Boolean(item.choices.label) && item.choices.label() !== item.choices.current();
                    picture(chip, item.choices, item.choices.names.indexOf(item.choices.current()), 50);
                }
                row.classList.toggle("is-pending", Boolean(pending && Object.prototype.hasOwnProperty.call(pending, item.field)));
            });
            if (current === "look") {
                var source = choices || colors;
                renderList("look", curve && !open ? colors.names.indexOf(colors.current()) : colorIndex, function (row, index) {
                    if (choices) {
                        var label = row.querySelector("span");
                        var name = source.names[index] || "";
                        if (label.textContent !== name) label.textContent = name;
                        var swatch = row.querySelector(".g20-swatch");
                        if (choices.art !== undefined) picture(swatch, choices, index, 100);
                        else swatch.style.background = (colors.palettes[index] || {}).primary || "transparent";
                    }
                    row.classList.toggle("is-active", source.names[index] === source.current());
                });
            }
            if (current === "ac") renderAc();
            var nextHint = hint(current);
            if (signedGraph) {
                var hintContext = current + "|" + open + "|" + nextHint;
                if (el.hint.dataset.context !== hintContext) {
                    el.hint.dataset.context = hintContext;
                    el.hint.classList.remove("vector-command-hint");
                    if (nextHint && !note) {
                        void el.hint.offsetWidth;
                        el.hint.classList.add("vector-command-hint");
                    }
                }
            }
            text("hint", nextHint);
            el.hint.classList.toggle("is-note", Boolean(note));
        }

        function schedule() {
            if (!disposed && card !== 0 && frame === null) frame = window.requestAnimationFrame(render);
        }

        function clearNote() {
            if (noteTimer !== null) window.clearTimeout(noteTimer);
            noteTimer = null;
            note = "";
            pending = null;
        }

        function say(message, expected) {
            clearNote();
            note = message;
            pending = expected || null;
            noteTimer = window.setTimeout(function () {
                var unanswered = pending !== null;
                clearNote();
                if (unanswered) say("Sem resposta do carro"); else schedule();
            }, ANSWER_MS);
            schedule();
        }

        // The values on screen always come from the car. A write only marks the row as pending
        // until the telemetry confirms it.
        function send(writes, expected, action) {
            var bridge = window.Android;
            if (!bridge || (writes.length && typeof bridge.updateCarData !== "function") || (action && typeof bridge.triggerSystemAction !== "function")) {
                say("Indisponível");
                return;
            }
            say("Enviando…", expected);
            try {
                // CANCEL_MAX_AC restores the previous climate state, so it goes before AUTO.
                if (action) bridge.triggerSystemAction(action);
                writes.forEach(function (write) { bridge.updateCarData(write[0], String(write[1])); });
            } catch (error) { say("Indisponível"); }
        }

        function known() {
            var missing = Array.prototype.some.call(arguments, function (field) { return state[field] === null; });
            if (missing) say("Aguardando dados");
            return !missing;
        }

        function settingKey(long) {
            var item = settings[settingIndex];
            if (item.field === "regen" && state.onePedal === 1) {
                var restore = regenBeforeOnePedal === null ? 0 : regenBeforeOnePedal;
                send([[ONE_PEDAL_KEY, 0], [item.key, restore]], { onePedal: 0 });
                return;
            }
            if (long) {
                if (item.field === "regen" && known("onePedal", "regen")) {
                    regenBeforeOnePedal = state.regen;
                    send([[ONE_PEDAL_KEY, 1]], { onePedal: 1 });
                } else if (item.field === "propulsion" && state.propulsion === 0 && known("reserve")) {
                    var reserve = state.reserve === 2 ? 1 : 2;
                    send([[RESERVE_KEY, reserve]], { reserve: reserve });
                }
                return;
            }
            if (!known(item.field)) return;
            var next = item.values[(item.values.indexOf(state[item.field]) + 1) % item.values.length];
            var expected = {};
            expected[item.field] = next;
            send([[item.key, next]], expected);
        }

        function finishChoices(commit) {
            if (!choices) return;
            var source = choices;
            choices = null;
            if (commit) source.select(source.names[colorIndex]);
            else source.cancel();
        }

        function mainKey(key) {
            var page = pages[pageIndex].id;
            var step = key === "UP" ? -1 : key === "DOWN" ? 1 : 0;
            if (choices) {
                if (step) {
                    colorIndex = (colorIndex + step + choices.names.length) % choices.names.length;
                    choices.preview(choices.names[colorIndex]);
                } else if (key === "ENTER" || key === "BACK") finishChoices(key === "ENTER");
                return;
            }
            if (key === "BACK") {
                if (!open) pageIndex = 0;
                else if (page === "look" && previews) colors.cancel();
                open = false;
                return;
            }
            // VectorGT's list climbs from the first page at the foot, so up is the next one.
            if (step && !open) { pageIndex = (pageIndex + (signedGraph ? -step : step) + pages.length) % pages.length; return; }
            if (page === "power") {
                if (step) graph = graph === "power" ? secondaryGraph : "power";
                else if (key === "ENTER") { open = !open; graph = "power"; }
                // Without our background in the centre the car's own drawing shows; display 1 keeps the wallpaper.
                else if (key === "ENTER_LONG" && signedGraph && !root.classList.contains("is-projecting")) clearPower = !clearPower;
            } else if (page === "trip") {
                if (key === "ENTER") trip = trip === "A" ? "B" : "A";
                else if (key === "ENTER_LONG" && trip === "B") send([], { tripBDistance: 0 }, "RESET_DRIVE_INFO");
            } else if (page === "vehicle") {
                if (!open) { if (key === "ENTER") open = true; }
                else if (step) {
                    do { settingIndex = (settingIndex + step + settings.length) % settings.length; } while (isOff(settings[settingIndex]));
                } else if (isOff(settings[settingIndex])) return;
                else if (settings[settingIndex].choices) {
                    if (key === "ENTER") {
                        choices = settings[settingIndex].choices;
                        colorIndex = choices.names.indexOf(choices.current());
                    }
                } else if (key === "ENTER" || key === "ENTER_LONG") settingKey(key === "ENTER_LONG");
            } else if (page === "look") {
                if (!open) { if (key === "ENTER") { open = true; colorIndex = colors.names.indexOf(colors.current()); } }
                else if (step) {
                    // Moving shows the colour at once; only ENTER keeps it.
                    colorIndex = (colorIndex + step + colors.names.length) % colors.names.length;
                    if (previews) colors.preview(colors.names[colorIndex]);
                } else if (key === "ENTER") { colors.select(colors.names[colorIndex]); open = !previews; }
            }
        }

        function acKey(key) {
            acTouched = true;
            if (key === "ENTER") {
                acFocus = acFocus === "fan" ? "temp" : "fan";
                acPreference.save(acFocus);
            } else if (key === "ENTER_LONG") {
                if (!known("acAuto")) return;
                var auto = state.acAuto === 1 ? 0 : 1;
                send([["car.hvac.auto_enable", auto]], { acAuto: auto }, "CANCEL_MAX_AC");
            } else if (key === "BACK_LONG") {
                if (!known("acRecycle")) return;
                var recycle = state.acRecycle === 1 ? 0 : 1;
                send([["car.hvac.cycle_mode", recycle]], { acRecycle: recycle });
            } else if (key === "UP" || key === "DOWN") {
                var step = key === "UP" ? 1 : -1;
                if (acFocus === "temp") {
                    if (!known("acTemp")) return;
                    var temp = Math.max(16, Math.min(32, Math.round((state.acTemp + step * 0.5) * 2) / 2));
                    if (temp !== state.acTemp) send([["car.hvac.driver_temperature", temp.toFixed(1)]], { acTemp: temp });
                    return;
                }
                if (!known("acFan", "acPower")) return;
                var fan = state.acPower === 0 ? 0 : state.acFan;
                var next = Math.max(0, Math.min(7, fan + step));
                if (next === fan) return;
                var writes = [];
                if (next > 0 && state.acPower === 0) writes.push(["car.hvac.power_mode", 1]);
                if (next === 0) writes.push(["car.hvac.power_mode", 0]);
                writes.push(["car.hvac.fan_speed", next]);
                send(writes, next === 0 ? { acPower: 0 } : { acFan: next });
            }
            // BACK does nothing here: this is the root of card 3, and BACK also closes warnings.
        }

        // Theme Lab installs its bridge after the theme has started.
        function restoreLateFocus() {
            var bridge = window.Android;
            if (disposed || acTouched || !bridge || bridge.__themeLabMock !== "G20") return;
            acFocus = acPreference.restore();
            schedule();
        }
        window.addEventListener("cluster-ac-focus-bridge-ready", restoreLateFocus);

        return {
            // Called with true from inside the dials' own frame: VectorGT draws both together, not one frame apart.
            render: function (inFrame) {
                if (signedGraph) stepPeak = widen(stepPeak, options.measuredPower());
                if (!signedGraph || inFrame !== true || disposed) { schedule(); return; }
                if (frame !== null) window.cancelAnimationFrame(frame);
                render();
            },
            navigation: navigation,
            layoutKey: function (key) {
                if (disposed || !picker || options.warning() || !picker.key(key)) return false;
                hidePager();
                schedule();
                return true;
            },
            onKeyEvent: function (keyName) {
                // With the car's warning on screen the menu is hidden, so keys belong to the warning.
                if (disposed || card === 0 || options.warning()) return;
                var key = typeof keyName === "string" ? keyName.toUpperCase() : "";
                if (navigation && card === 1 && view() === "navigation" && !root.classList.contains("choosing") && navigation.key(key)) {
                    hidePager();
                    schedule();
                    return;
                }
                if (picker && card === 1 && !open && picker.key(key)) {
                    hidePager();
                    return;
                }
                if (["UP", "DOWN", "ENTER", "BACK", "ENTER_LONG", "BACK_LONG"].indexOf(key) < 0) return;
                var now = Date.now();
                if (now - lastKeyAt < 50) return;
                lastKeyAt = now;
                var before = pageIndex;
                if (card === 3) acKey(key); else mainKey(key);
                if (memory && card === 1) {
                    if (pageIndex !== before) memory.write("vectorGTPage", pages[pageIndex].id);
                    memory.write("vectorGTTrip", trip);
                    memory.write("vectorGTPowerBackground", clearPower ? "Oculto" : "Visível");
                }
                if (pageIndex !== before) showPager(key === "UP" ? -1 : key === "DOWN" ? 1 : 0); else hidePager();
                schedule();
            },
            onCardChanged: function (value) {
                var next = Number(value);
                if (disposed || value === null || value === "" || [0, 1, 3].indexOf(next) < 0) return;
                if (picker && next !== card) picker.close();
                if (next !== card) { finishChoices(false); open = false; if (previews) colors.cancel(); clearNote(); hidePager(); }
                card = next;
                if (navigation && card !== 1) navigation.focus(false, false);
                if (surroundings && card !== 1) root.classList.remove("oem-view");
                mount.hidden = card === 0;
                root.classList.toggle("card-native", card === 0);
                root.setAttribute("data-card-id", String(card));
                schedule();
            },
            // Called for every accepted reading; a pending write ends when its value arrives.
            confirm: function (field, value) {
                if (!pending || pending[field] !== value) return;
                delete pending[field];
                if (!Object.keys(pending).length) { clearNote(); schedule(); }
            },
            sample: function () {
                if (signedGraph) {
                    var peak = widen(stepPeak, options.measuredPower());
                    powerPeaks.push(peak);
                    sampleJourney(peak);
                    if (powerPeaks.length > HISTORY) powerPeaks.shift();
                    stepPeak = null;
                }
                [["power", options.measuredPower()], [secondaryGraph, signedGraph ? consumption(options.measuredPower()) : options.speed()]].forEach(function (entry) {
                    history[entry[0]].push(entry[1]);
                    if (history[entry[0]].length > HISTORY) history[entry[0]].shift();
                });
                if (card === 1 && view() === "graph") schedule();
            },
            cleanup: function () {
                if (disposed) return;
                finishChoices(false);
                if (memory) memory.flush();
                if (navigation) navigation.cleanup();
                disposed = true;
                if (picker) picker.close();
                if (frame !== null) window.cancelAnimationFrame(frame);
                clearNote();
                hidePager();
                frame = null;
                window.removeEventListener("cluster-ac-focus-bridge-ready", restoreLateFocus);
                mount.hidden = true;
            }
        };
    }

    window.G20Menu = { create: create, PAGES: PAGES, SETTINGS: SETTINGS };
})();
