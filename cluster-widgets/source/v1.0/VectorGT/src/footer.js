// Optional status hook of the shared G20 controller. It schedules render()
// and owns the existing clock, subscriptions and cleanup.
(function () {
    "use strict";
    var preference = "vectorGTOdometer";
    var key = "app.preferences." + preference;
    var facetPreference = "vectorGTPowerAnimation", facetKey = "app.preferences." + facetPreference;

    // Host words of app.weather.current. Anything else keeps the mountains from index.html.
    var weatherKey = "app.weather.current";
    var cloud = '<path d="M8 21A6 6 0 0 1 8 9A8 8 0 0 1 23 11A5 5 0 1 1 24 21Z"/>';
    var skies = {
        clear: '<circle cx="16" cy="16" r="7"/><path d="M16 2V5M16 27V30M2 16H5M27 16H30M6 6L8 8M24 24L26 26M6 26L8 24M24 8L26 6"/>',
        clear_night: '<path d="M26 19A11 11 0 1 1 13 6A9 9 0 0 0 26 19Z"/>',
        cloud: '<g transform="translate(0 3)">' + cloud + '</g>',
        fog: '<path d="M4 9H22M10 15H28M4 21H22M10 27H28"/>',
        rain: cloud + '<path d="M10 25L8 29M17 25L15 29M24 25L22 29"/>',
        storm: cloud + '<path d="M17 21L13 26H18L15 31"/>'
    };

    function footerPreferences(root, state) {
        var ambient = root.querySelector("#vector-ambient"), mountains = ambient.innerHTML, sky = "";
        var clock = root.querySelector("#g20-clock");
        var cabin = root.querySelector("#vector-cabin");
        var inside = root.querySelector("#vector-inside");
        var twelve = false, rawTime = "", formatted = "";
        function formatTime() {
            if (!rawTime) return;
            var hour = Number(rawTime.slice(0, 2));
            if (twelve) clock.setAttribute("data-period", hour < 12 ? "AM" : "PM");
            else clock.removeAttribute("data-period");
            formatted = twelve ? (hour % 12 || 12) + rawTime.slice(2) : rawTime;
            text(clock, formatted);
        }
        // Reuse the controller's minute tick. Ignore our own formatting writes.
        var observer = new MutationObserver(function () {
            var value = clock.textContent;
            if (value === formatted) return;
            rawTime = value;
            formatTime();
        });
        observer.observe(clock, { childList: true });
        window.addEventListener("g20-cleanup", function () { observer.disconnect(); }, { once: true });
        function update(name, value) {
            if (name === weatherKey) {
                var next = Object.prototype.hasOwnProperty.call(skies, value) ? value : "";
                if (next !== sky) ambient.innerHTML = skies[sky = next] || mountains;
                return true;
            }
            name = name.replace(/^app[.]preferences[.]/, "");
            if (name === "vectorGTClock" || name === "vector_gt_clock") {
                twelve = value === "12h";
                formatTime();
            } else if (name === "vectorGTTemperatures" || name === "vector_gt_temperatures") {
                cabin.hidden = value !== "Interna e externa";
                cabin.parentNode.classList.toggle("dual", !cabin.hidden);
            } else return false;
            return true;
        }
        try {
            if (window.Android && window.Android.getPreference) {
                update("vectorGTClock", window.Android.getPreference("vectorGTClock", "24h"));
                update("vectorGTTemperatures", window.Android.getPreference("vectorGTTemperatures", "Externa"));
            }
        } catch (error) {}
        return {
            update: update,
            render: function () {
                if (!cabin.hidden) text(inside, state.insideTemp == null ? "--" :
                    Math.round(state.insideTemp) + (state.tempUnit === 1 ? "°F" : "°C"));
            }
        };
    }

    function enabled(value, fallback) {
        if (value === false || value === "false" || value === 0 || value === "0") return false;
        if (value === true || value === "true" || value === 1 || value === "1") return true;
        return fallback;
    }

    function text(node, value) {
        if (node.textContent !== value) node.textContent = value;
    }

    // Observe the resolved projection flag, not the individual host sessions.
    // No layout reads or frame callbacks. A reversal replaces the one deadline.
    function projectionMotion(root) {
        var previous, timer;
        var reduced = window.matchMedia("(prefers-reduced-motion: reduce)");
        function finish() {
            window.clearTimeout(timer);
            timer = null;
            root.removeAttribute("data-sweep");
            root.classList.remove("sweep-double");
        }
        window.addEventListener("g20-cleanup", function () {
            finish();
            root.classList.add("motion-off");
        }, { once: true });
        return function () {
            var active = root.classList.contains("is-projecting");
            var changed = previous !== undefined && previous !== active;
            previous = active;
            if (!changed && !timer) return;
            if (reduced.matches || root.matches(".card-native,.is-warning") ||
                    document.documentElement.classList.contains("cluster-disabled")) {
                if (timer) finish();
                return;
            }
            if (!changed) return;
            window.clearTimeout(timer);
            root.classList.toggle("sweep-double", active && root.classList.contains("speed-view"));
            root.setAttribute("data-sweep", active ? "open" : "close");
            timer = window.setTimeout(finish, 920);
        };
    }

    function create(options) {
        // The controller retains the instance. Do not advertise G20-only
        // temperature and traction controls to the standalone G20 demo.
        delete window.G20Status;
        var updateMotion = projectionMotion(options.root);
        var footer = footerPreferences(options.root, options.state);
        // InstrumentProjector2 pushes maxauto directly, outside the subscription list.
        var maxAuto = document.createElement("span");
        maxAuto.className = "vector-max-auto";
        var climate = options.root.querySelector('[data-page="ac"]');
        function icon(node, label, path) {
            node.setAttribute("aria-label", label);
            node.innerHTML = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="' + path + '"/></svg>';
        }
        var auto = climate.querySelector('[data-g20="ac-auto"]');
        auto.setAttribute("aria-label", "Auto");
        auto.innerHTML = '<svg viewBox="0 0 32 32" fill="currentColor" aria-hidden="true">' +
            [0,90,180,270].map(function (angle) {
                return '<path transform="rotate(' + angle + ' 16 16)" d="M13 12C9 5 14 1 21 2Q26 3 22 7L18 12Z"/>';
            }).join("") + '<circle cx="16" cy="16" r="3.5"/></svg>';
        auto.insertAdjacentHTML("beforeend", "<small>AUTO</small>");
        var recycle = climate.querySelector('[data-g20="ac-recycle"]');
        recycle.setAttribute("aria-label", "Recircular");
        recycle.textContent = "";
        maxAuto.textContent = "MAX AUTO";
        // Keep the shared controller's seven level nodes and focus handling.
        // The bottom bar's v2 rotor (BottomBarV2Components.kt, FAN_BLADE), without its level ring.
        var fan = climate.querySelector(".g20-fan");
        fan.insertAdjacentHTML("beforeend", '<svg class="fan-rotor" viewBox="-30 -30 60 60" fill="currentColor" aria-hidden="true">' +
            [0, 120, 240].map(function (angle) {
                return '<path transform="rotate(' + angle + ')" d="M0 -4C-9 -8 -11 -20 -2 -26.5C7 -31 13 -22 9 -14.5C7 -10 4 -7 0 -4Z"/>';
            }).join("") + '<circle r="5.4"/></svg>');
        var rotor = fan.lastElementChild, blowing, spin = null;
        // As in the bar: a change spins it for three seconds, faster with the level, and it glides to rest.
        function turnFan(level) {
            if (level === null || level === blowing) return;
            var first = blowing === undefined;
            blowing = level;
            if (spin) spin.cancel();
            spin = null;
            if (first || !level || !rotor.animate || window.matchMedia("(prefers-reduced-motion:reduce)").matches) return;
            var turns = 3000 / Math.max(450, 2600 - Math.min(7, level) * 320);
            var rest = Math.ceil(turns * 3 + .5) / 3;
            spin = rotor.animate([
                { transform: "rotate(0deg)", easing: "linear" },
                { transform: "rotate(" + turns * 360 + "deg)", offset: .81, easing: "cubic-bezier(0,0,.2,1)" },
                { transform: "rotate(" + rest * 360 + "deg)" }
            ], 3700);
        }
        var zero = document.createElement("strong");
        zero.className = "fan-zero";
        zero.textContent = "0";
        climate.querySelector('[data-focus="fan"]').appendChild(zero);
        maxAuto.hidden = true;
        options.root.querySelector(".g20-ac-flags").appendChild(maxAuto);
        var visible = true, hostEnabled = true;
        var dial = options.root.querySelector("#drive-reading");
        var main = dial.querySelector("strong"), unit = dial.querySelector("span");
        var detail = dial.querySelector("small");
        var recovery = options.root.querySelector(".regen-setting"), lastLevel;
        var hint = options.root.querySelector("#ev-hint"), currentHint = "";
        function updateHint(draw) {
            var next = "";
            if (options.state.propulsion === 3 && draw !== null) {
                next = draw < (currentHint === "lift" ? 19.5 : 20) ? "leaf" : "lift";
            }
            if (next === currentHint) return;
            currentHint = next;
            hint.setAttribute("aria-label", next === "lift" ? "Alivie o acelerador" : "Consumo econômico");
            if (next) hint.setAttribute("data-hint", next);
            else hint.removeAttribute("data-hint");
        }
        function showFacets(value) {
            // A list in Telas, so that each choice has its picture; true and false still count.
            var on = value === "Ligada" || (value !== "Desligada" && enabled(value, !options.root.classList.contains("no-facets")));
            options.root.classList.toggle("no-facets", !on);
        }
        // Keep the shared menu's live kW field as the secondary line.
        var metric = options.root.querySelector(".g20-metric-kw");
        var percent = document.createElement("b");
        metric.insertBefore(percent, metric.firstChild);
        try {
            if (window.Android && typeof window.Android.getPreference === "function") {
                visible = enabled(window.Android.getPreference(preference, "true"), true);
                showFacets(window.Android.getPreference(facetPreference, "Ligada"));
            }
        } catch (error) {}
        return {
            keys: [key, facetKey, weatherKey, "app.preferences.vectorGTClock", "app.preferences.vectorGTTemperatures"].concat(window.VectorContent.keys, window.VectorServices.keys),
            route: window.VectorContent.route,
            update: function (name, value) {
                if (footer.update(name, value) || window.VectorServices.update(name, value)) return true;
                if (window.VectorContent.update(name, value)) {
                    window.VectorServices.mediaChanged();
                    return true;
                }
                if (name === "maxauto") maxAuto.hidden = !enabled(value, !maxAuto.hidden);
                else if (name === facetKey || name === facetPreference || name === "app.preferences.vector_gt_power_animation" || name === "vector_gt_power_animation") showFacets(value);
                else if (name === "enableOdometer") hostEnabled = enabled(value, hostEnabled);
                else if (name === key || name === preference || name === "app.preferences.vector_gt_odometer" || name === "vector_gt_odometer") {
                    visible = enabled(value, visible);
                } else return false;
                return true;
            },
            render: function () {
                updateMotion();
                footer.render();
                climate.classList.toggle("max-auto", !maxAuto.hidden);
                turnFan(options.state.acPower === 0 ? 0 : options.state.acFan);
                climate.classList.toggle("ac-off", options.state.acPower === 0 || options.state.acFan === 0);
                var level = options.state.onePedal === 1 ? "pedal" : [2, 3, 1][options.state.regen] || 0;
                if (level !== lastLevel) {
                    recovery.setAttribute("data-level", level);
                    lastLevel = level;
                }
                var kw = options.power(), value = options.powerPercent();
                var label = (value === null ? "--" : Math.round(value)) + "%";
                text(percent, label);
                var mode = options.root.getAttribute("data-drive");
                var speed = options.state.speed, rpm = options.state.rpm;
                // Instantaneous battery draw per distance. Avoid division at
                // manoeuvring speed and separate charging from consumption.
                var consumption = speed >= 10 && kw !== null
                    ? Math.round(Math.max(0, kw) * 1000 / speed) / 10 : null;
                updateHint(mode !== "ECO" || kw < 0 ? null : consumption);
                if (mode === "SPORT") {
                    text(main, value === null ? "--" : String(Math.round(value)));
                    text(unit, "%");
                    text(detail, rpm > 0 ? Math.round(rpm) + " rpm" : "");
                } else if (mode === "ECO") {
                    text(main, consumption === null ? "--" : consumption.toFixed(1).replace(".", ","));
                    text(unit, "kWh/100 km");
                    text(detail, speed > 2 && kw < -3 ? "REGEN  " + Math.round(-kw) + " kW" : "");
                }
                dial.classList.toggle("long-value", main.textContent.length > 4);
                window.G20Gauges.renderLoad(speed, kw, rpm, mode, mode === "ECO" ? consumption : null);
                options.root.classList.toggle("no-odometer", !visible || !hostEnabled || options.state.odometer === null);
            }
        };
    }
    function createSelector(mount, pages) {
        // Top to bottom: the first page sits at the foot, where the chosen name docks.
        var items = pages.map(function (page) { return page.id; }).reverse();
        var labels = Object.create(null);
        pages.forEach(function (page) { labels[page.id] = page.id === "trip" ? "Trip" : page.title; });
        window.VectorContent.mount(mount);
        var list = document.createElement("div");
        list.className = "vector-pager";
        var svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
        svg.setAttribute("viewBox", "0 0 300 450");
        svg.setAttribute("aria-hidden", "true");
        list.appendChild(svg);
        var rows = Object.create(null), bars = Object.create(null), previous;
        items.forEach(function (id, i) {
            var row = document.createElement("div");
            row.className = "vector-choice";
            var segment = window.G20Gauges.selectorSegment(i, items.length);
            var bar = document.createElementNS(svg.namespaceURI, "path");
            if (i === items.length - 1) {
                list.style.setProperty("--last-x", (segment.x - 1550) + "px");
                list.style.setProperty("--last-y", (segment.y - 201) + "px");
            }
            bar.setAttribute("transform", "translate(420 -180) scale(-1 1)");
            bar.setAttribute("d", segment.path);
            svg.appendChild(bar);
            bars[id] = bar;
            row.style.setProperty("--dx", (segment.x - 1550) + "px");
            row.style.setProperty("--dy", (segment.y - 201) + "px");
            var number = document.createElement("b");
            number.textContent = ("0" + (items.length - i)).slice(-2);
            var name = document.createElement("span");
            name.textContent = labels[id];
            row.appendChild(number);
            row.appendChild(name);
            list.appendChild(row);
            rows[id] = row;
        });
        // Keep the destination label separate so the list can fade in place.
        var dock = document.createElement("div");
        dock.className = "vector-docked";
        dock.appendChild(document.createElement("b"));
        dock.appendChild(document.createElement("span"));
        list.appendChild(dock);
        mount.appendChild(list);
        return function (id, title) {
            if (id === "graph") { id = "power"; title = labels.power; }
            if (id !== previous) {
                if (rows[previous]) {
                    rows[previous].removeAttribute("aria-current");
                    bars[previous].removeAttribute("class");
                }
                if (rows[id]) {
                    rows[id].setAttribute("aria-current", "page");
                    bars[id].setAttribute("class", "selected");
                    text(dock.firstChild, rows[id].firstChild.textContent);
                    var start = items.indexOf(id);
                    items.forEach(function (key, i) {
                        // Reverse the docking sequence. Rows above the selection arrive together.
                        var delay = (items.length - 1 - Math.max(i, start)) * 95 + "ms";
                        rows[key].style.setProperty("--reveal", delay);
                        bars[key].style.setProperty("--reveal", delay);
                        bars[key].style.setProperty("--step", Math.max(0, i - start) * 95 + "ms");
                    });
                    list.style.setProperty("--arrival", (items.length - 1 - start) * 95 + 165 + "ms");
                }
                previous = id;
            }
            if (rows[id]) {
                text(rows[id].lastChild, title);
                text(dock.lastChild, title);
            }
        };
    }
    window.G20Status = { create: create, createSelector: createSelector };
})();
