// What the driver last chose on the panel, kept across restarts (owner 2026-12-23). Only choices made with the keys are
// saved, not pages the theme opens itself (a call, a new route). Each save rewrites the app's settings file, so quick
// paging writes once, a moment after the last key.
window.VectorMemory = (function () {
    "use strict";
    var saved = {}, waiting = {}, timer = null;
    function flush() {
        clearTimeout(timer);
        timer = null;
        var names = Object.keys(waiting);
        names.forEach(function (name) {
            try { window.Android.savePreference(name, waiting[name]); } catch (ignored) {}
        });
        waiting = {};
    }
    return {
        // The saved value when it is one of `allowed`, else the first of them.
        read: function (name, allowed) {
            var value = "";
            try { value = String(window.Android.getPreference(name, allowed[0])); } catch (ignored) {}
            return saved[name] = allowed.indexOf(value) >= 0 ? value : allowed[0];
        },
        write: function (name, value) {
            if (saved[name] === value) return;
            saved[name] = waiting[name] = value;
            clearTimeout(timer);
            timer = setTimeout(flush, 800);
        },
        flush: flush
    };
})();

// Local views only. Card 0 and climate remain owned by the vehicle.
window.VectorPicker = function (root) {
    "use strict";
    var panel = root.querySelector("#vector-picker"), entries = panel.querySelectorAll("strong");
    var memory = window.VectorMemory;
    var choosing = false, previewLateral = false, lateral = memory.read("vectorGTLayout", ["Normal", "Lateral"]) === "Lateral", page;
    var mapCentered = memory.read("vectorGTMapSpeed", ["side", "center"]) === "center";
    var speedMode = Number(memory.read("vectorGTSpeedMode", ["1", "0", "2"])), hint = root.querySelector("#speed-hint"), hintTimer;
    function hideHint() {
        clearTimeout(hintTimer);
        if (!hint.hidden) hint.hidden = true;
    }
    function close() {
        choosing = false;
        panel.hidden = true;
        root.classList.remove("choosing");
    }
    function render(current, warning) {
        page = current;
        if (choosing && warning) close();
        var custom = !!current && current !== "ac" && !root.classList.contains("card-native");
        var mapSpeed = current === "speed" && root.classList.contains("is-projecting") &&
            !root.classList.contains("card-native") && !warning && !choosing;
        root.classList.toggle("map-speed-center", mapSpeed && mapCentered);
        var speed = custom && current === "speed" && !mapSpeed && !root.classList.contains("is-projecting");
        if (mapSpeed) {
            if (!root.classList.contains("map-speed")) {
                hideHint();
                hint.textContent = "OK: alternar modo";
                hint.hidden = false;
                hintTimer = setTimeout(hideHint, 5000);
            }
        } else if (!speed || warning || choosing) hideHint();
        else if (!root.classList.contains("speed-view")) {
            hint.textContent = "Pressione OK para alternar os modos";
            hint.hidden = false;
            hintTimer = setTimeout(hideHint, 5000);
        }
        root.classList.toggle("map-speed", mapSpeed);
        root.classList.toggle("speed-view", speed);
        root.classList.toggle("speed-clear", speed && speedMode === 1);
        root.classList.toggle("speed-left", speed && speedMode === 2);
        var effectiveLateral = choosing ? previewLateral : lateral;
        root.classList.toggle("lateral", (custom || current === "ac") && effectiveLateral);
        root.classList.toggle("layout-lateral", effectiveLateral);
    }
    function show(candidate) {
        choosing = true;
        previewLateral = candidate;
        panel.hidden = false;
        root.classList.add("choosing");
        entries.forEach(function (node, i) {
            node.classList.toggle("active", Boolean(i) === previewLateral);
        });
        render(page, false);
    }
    function key(name) {
        if (name === "ENTER" && root.classList.contains("map-speed")) {
            root.classList.remove("map-speed");
            mapCentered = !mapCentered;
            memory.write("vectorGTMapSpeed", mapCentered ? "center" : "side");
            render(page, false);
            return true;
        }
        if (!choosing && name === "ENTER" && page === "speed" && root.classList.contains("speed-view")) {
            hideHint();
            speedMode = (speedMode + 1) % 3;
            memory.write("vectorGTSpeedMode", String(speedMode));
            render(page, false);
            return true;
        }
        if (!choosing) {
            if (name !== "HOME" && name !== "BACK") return false;
            show(lateral);
        } else if (name === "UP" || name === "DOWN") {
            show(!previewLateral);
        } else if (name === "ENTER" || name === "BACK" || name === "HOME") {
            if (name === "ENTER") {
                lateral = previewLateral;
                memory.write("vectorGTLayout", lateral ? "Lateral" : "Normal");
            }
            close();
            render(page, false);
        }
        return true;
    }
    function reset() {
        close();
        hideHint();
        root.classList.remove("speed-view", "speed-clear", "speed-left", "lateral", "map-speed", "map-speed-center");
        root.classList.toggle("layout-lateral", lateral);
    }
    return { render: render, key: key, close: reset };
};
