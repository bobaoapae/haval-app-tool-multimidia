(function () {
    "use strict";

    // One line at a time. Card 1: the car's settings, UP/DOWN moves and OK changes. Card 3: the climate, UP/DOWN
    // moves, OK opens the line, UP/DOWN then changes it and BACK (or OK) returns. The lines before and after
    // show small and faint. It stands in for ../G20/src/g20-menu.js: same interface, same commands to the car.
    // The host owns which card is on screen.
    var SETTINGS = [
        { title: "Condução", field: "driveMode", key: "car.drive_setting.drive_mode", values: [0, 2, 1], labels: { 0: "Normal", 1: "Sport", 2: "Eco", 3: "Neve", 4: "Areia", 5: "Lama", 11: "AWD" } },
        { title: "Propulsão", field: "propulsion", key: "car.ev_setting.power_model_config", values: [0, 1, 3], labels: { 0: "HEV", 1: "EVP", 3: "EV" } },
        { title: "Direção", field: "steer", key: "car.drive_setting.steering_wheel_assist_mode", values: [2, 0, 1], labels: { 0: "Normal", 1: "Esportiva", 2: "Conforto" } },
        { title: "Regeneração", field: "regen", key: "car.ev_setting.energy_recovery_level", values: [2, 0, 1], labels: { 0: "Normal", 1: "Alta", 2: "Baixa" } },
        { title: "ESP", field: "esp", key: "car.drive_setting.esp_enable", values: [1, 0], labels: { 0: "Desligado", 1: "Ligado" } },
        { title: "Luz", field: "light" }
    ];
    var CLIMATE = [
        { title: "Temperatura", field: "acTemp", focus: "temp" },
        { title: "Ventilação", field: "acFan", focus: "fan" },
        { title: "Automático", field: "acAuto", key: "car.hvac.auto_enable" },
        { title: "Recirculação", field: "acRecycle", key: "car.hvac.cycle_mode", on: 0 }   // the car: 0 recirculates, 1 takes outside air
    ];
    var ONE_PEDAL_KEY = "car.ev.setting.pedal_control_enable";
    var RESERVE_KEY = "car.ev_setting.power_reserve_config";
    var ANSWER_MS = 2600;

    function create(options) {
        var root = options.root, mount = options.mount, state = options.state, colors = options.colors;
        var disposed = false, frame = null, card = 0, open = false, pending = null, noteTimer = null, lastKeyAt = -Infinity;
        var regenBeforeOnePedal = null;
        var acPreference = window.G20Shared.createAcFocusPreference(function () { return window.Android; });

        mount.innerHTML = '<div class="r-lines"></div><div class="r-lines"></div><p class="r-other is-above"></p><p class="r-other is-below"></p><p class="r-note"></p>';
        var others = mount.querySelectorAll(".r-other"), noteLine = mount.querySelector(".r-note");
        var lists = [SETTINGS, CLIMATE].map(function (items, which) {
            var box = mount.children[which];
            return { box: box, items: items, index: 0, rows: items.map(function (item) {
                var row = document.createElement("div");
                row.className = "r-line";
                row.innerHTML = "<span></span><b></b>";
                row.firstChild.textContent = item.title;
                row.setAttribute("data-field", item.field);
                box.appendChild(row);
                return row;
            }) };
        });
        function restoreFocus() { lists[1].index = acPreference.restore() === "temp" ? 0 : 1; }
        restoreFocus();

        function list() { return lists[card === 3 ? 1 : 0]; }
        function current() { return list().items[list().index]; }
        function put(node, value) { if (node.textContent !== value) node.textContent = value; }
        function degrees(value) { return value <= 16 ? "LO" : value >= 32 ? "HI" : value.toFixed(value % 1 ? 1 : 0).replace(".", ",") + "°"; }

        function label(item) {
            var value = state[item.field];
            if (item.field === "light") return colors.current();
            if (item.field === "acFan" && state.acPower === 0) return "Desligada";
            if (value === null || value === undefined) return "--";
            if (item.field === "regen" && state.onePedal === 1) return "One-Pedal";
            if (item.field === "propulsion" && value === 0 && state.reserve === 2) return state.reserveSoc === null ? "HEV Prior." : "HEV " + Math.round(state.reserveSoc) + "%";
            if (item.field === "acTemp") return degrees(value);
            if (item.labels) return item.labels[value];
            return item.field === "acFan" ? String(value) : value === (item.on === 0 ? 0 : 1) ? "Ligado" : "Desligado";
        }

        // What UP (1) or DOWN (-1) leads to in an open climate line; null at the end of the scale.
        function reach(item, step) {
            var value = state[item.field];
            if (value === null || (item.field === "acFan" && state.acPower === null)) return null;
            var next;
            if (item.field === "acTemp") next = Math.max(16, Math.min(32, Math.round((value + step * 0.5) * 2) / 2));
            else if (item.field === "acFan") {
                value = state.acPower === 0 ? 0 : value;
                next = Math.max(0, Math.min(7, value + step));
            } else next = (step > 0) === (item.on !== 0) ? 1 : 0;
            return next === value ? null : next;
        }
        function reachLabel(item, step) {
            var next = reach(item, step);
            if (next === null) return "";
            if (item.field === "acTemp") return degrees(next);
            if (item.field === "acFan") return next === 0 ? "Desligada" : String(next);
            return next === (item.on === 0 ? 0 : 1) ? "Ligado" : "Desligado";
        }

        // Lines keep their own element, so they slide and scale into place. A line that comes from
        // outside starts on the side it comes from.
        function arrange(view) {
            var count = view.rows.length;
            view.rows.forEach(function (row, index) {
                var at = (index - view.index + count) % count;
                if (at > count / 2) at -= count;
                var place = Math.max(-2, Math.min(2, at));
                if (row.place === place) return;
                if (Math.abs(row.place) === 2 && Math.abs(place) === 1 && row.place !== place * 2) {
                    row.style.transition = "none";
                    row.setAttribute("data-place", place * 2);
                    void row.offsetWidth;
                    row.style.transition = "";
                }
                row.place = place;
                row.setAttribute("data-place", place);
            });
        }

        function render() {
            frame = null;
            if (disposed || card === 0) return;
            var view = list();
            lists.forEach(function (entry) { entry.box.hidden = entry !== view; });
            mount.setAttribute("data-view", card === 3 ? "ac" : "config");
            mount.classList.toggle("is-open", open);
            arrange(view);
            view.items.forEach(function (item, index) {
                var row = view.rows[index];
                put(row.lastChild, label(item));
                row.classList.toggle("is-pending", Boolean(pending && (Object.prototype.hasOwnProperty.call(pending, item.field)
                    || (item.field === "regen" && "onePedal" in pending) || (item.field === "propulsion" && "reserve" in pending) || (item.field === "acFan" && "acPower" in pending))));
            });
            put(others[0], open ? reachLabel(current(), 1) : "");
            put(others[1], open ? reachLabel(current(), -1) : "");
        }

        function schedule() { if (!disposed && card !== 0 && frame === null) frame = window.requestAnimationFrame(render); }

        function clearNote() {
            if (noteTimer !== null) window.clearTimeout(noteTimer);
            noteTimer = null;
            pending = null;
            put(noteLine, "");
        }

        // Only trouble is put into words; a change on its way just dims the value.
        function say(message, expected) {
            clearNote();
            put(noteLine, message);
            pending = expected || null;
            noteTimer = window.setTimeout(function () {
                var unanswered = pending !== null;
                clearNote();
                if (unanswered) say("Sem resposta do carro");
                schedule();
            }, ANSWER_MS);
            schedule();
        }

        // The values on screen always come from the car, never from the key that asked for them.
        function send(writes, expected, action) {
            var bridge = window.Android;
            if (!bridge || typeof bridge.updateCarData !== "function" || (action && typeof bridge.triggerSystemAction !== "function")) { say("Indisponível"); return; }
            say("", expected);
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

        function expect(field, value) { var expected = {}; expected[field] = value; return expected; }

        function change(item, long) {
            if (item.field === "light") {
                if (!long) colors.select(colors.names[(colors.names.indexOf(colors.current()) + 1) % colors.names.length]);
            } else if (item.field === "regen" && state.onePedal === 1) {
                send([[ONE_PEDAL_KEY, 0], [item.key, regenBeforeOnePedal === null ? 0 : regenBeforeOnePedal]], { onePedal: 0 });
            } else if (long && item.field === "regen") {
                if (!known("onePedal", "regen")) return;
                regenBeforeOnePedal = state.regen;
                send([[ONE_PEDAL_KEY, 1]], { onePedal: 1 });
            } else if (long && item.field === "propulsion") {
                if (state.propulsion !== 0 || !known("reserve")) return;
                var reserve = state.reserve === 2 ? 1 : 2;
                send([[RESERVE_KEY, reserve]], { reserve: reserve });
            } else if (!long && known(item.field)) {
                var next = item.values[(item.values.indexOf(state[item.field]) + 1) % item.values.length];
                send([[item.key, next]], expect(item.field, next));
            }
        }

        function adjust(item, step) {
            if (item.field === "acFan" ? !known("acFan", "acPower") : !known(item.field)) return;
            var next = reach(item, step);
            if (next === null) return;
            if (item.field === "acTemp") send([["car.hvac.driver_temperature", next.toFixed(1)]], { acTemp: next });
            else if (item.field === "acFan") {
                var writes = [];
                if (next > 0 && state.acPower === 0) writes.push(["car.hvac.power_mode", 1]);
                if (next === 0) writes.push(["car.hvac.power_mode", 0]);
                writes.push(["car.hvac.fan_speed", next]);
                send(writes, next === 0 ? { acPower: 0 } : { acFan: next });
            } else send([[item.key, next]], expect(item.field, next), item.field === "acAuto" ? "CANCEL_MAX_AC" : undefined);
        }

        function press(key) {
            var view = list(), step = key === "UP" ? -1 : key === "DOWN" ? 1 : 0;
            if (open) {
                if (step) adjust(current(), -step);
                else if (key === "BACK" || key === "ENTER") open = false;
                return;
            }
            if (step) {
                view.index = (view.index + step + view.items.length) % view.items.length;
                if (card === 3 && current().focus) acPreference.save(current().focus);
            } else if (card === 3) {
                if (key === "ENTER") open = true;
            } else if (key === "ENTER" || key === "ENTER_LONG") change(current(), key === "ENTER_LONG");
            else if (key === "BACK") view.index = 0;
        }

        return {
            render: schedule,
            onKeyEvent: function (keyName) {
                // With the car's warning on screen the menu is hidden, so keys belong to the warning.
                if (disposed || card === 0 || options.warning()) return;
                var key = typeof keyName === "string" ? keyName.toUpperCase() : "";
                if (["UP", "DOWN", "ENTER", "BACK", "ENTER_LONG", "BACK_LONG"].indexOf(key) < 0) return;
                var now = Date.now();
                if (now - lastKeyAt < 50) return;
                lastKeyAt = now;
                press(key);
                schedule();
            },
            onCardChanged: function (value) {
                var next = Number(value);
                if (disposed || value === null || value === "" || [0, 1, 3].indexOf(next) < 0) return;
                if (next !== card) { open = false; clearNote(); }
                card = next;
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
            sample: function () {},
            cleanup: function () {
                if (disposed) return;
                disposed = true;
                if (frame !== null) window.cancelAnimationFrame(frame);
                clearNote();
                frame = null;
                mount.hidden = true;
            }
        };
    }

    window.G20Menu = { create: create };
})();
