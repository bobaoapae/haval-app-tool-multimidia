// Read-only views. The native player and navigation app retain control.
window.VectorContent = (function () {
    "use strict";
    var keys = ["title", "artist", "album", "state", "duration", "position"].map(function (k) { return "app.media." + k; });
    try {
        if (JSON.parse(window.Android.getAvailableKeys()).indexOf("app.media.artwork") >= 0) keys.push("app.media.artwork");
    } catch (ignored) {}
    var track = {}, nav;
    function set(node, value) {
        if (node.textContent !== value) node.textContent = value;
    }
    function card(parent, id, path) {
        var el = document.createElement("section");
        el.className = "vector-content";
        el.setAttribute("data-page", id);
        el.hidden = true;
        el.innerHTML = '<svg viewBox="0 0 64 64" aria-hidden="true"><path fill="currentColor" d="' + path + '"/></svg>' +
            '<small></small><div class="nav-trip"><strong></strong><p></p></div><em></em>';
        parent.appendChild(el);
        return { status: el.children[1], title: el.querySelector("strong"), detail: el.querySelector("p"),
            caption: el.querySelector("em") };
    }
    var active = false, focused = false, editing = false, cursor = 0, settings, root;
    var sessions = Object.create(null), prefs = ["vectorGTNavAuto", "vectorGTNavAlways"];
    var values = prefs.map(function (name) {
        try {
            return (window.Android ? window.Android.getPreference(name, "true") : localStorage.getItem(name)) !== "false";
        } catch (e) { return true; }
    });
    function allowed() { return values[1] || focused; }
    function syncMap() {
        Object.keys(sessions).forEach(function (method) { sessions[method](method, allowed()); });
        if (api.demoMap) api.demoMap(allowed());
    }
    function session(method, connected, call) {
        if (connected) sessions[method] = call;
        else delete sessions[method];
        call(method, connected && allowed());
    }
    function paint() {
        if (settings.hidden !== !editing) settings.hidden = !editing;
        settings.parentNode.classList.toggle("nav-editing", editing);
        root.classList.toggle("nav-summary", focused && active && !editing);
        Array.prototype.forEach.call(settings.children, function (row, i) {
            row.classList.toggle("selected", i === cursor);
            if (i < 2) set(row.lastChild, i ? (values[i] ? "Sempre" : "Só no menu") : (values[i] ? "Sim" : "Não"));
        });
    }
    function focus(next, warning) {
        if (focused === next && !(editing && warning)) return;
        focused = next;
        if (!next || warning) editing = false;
        paint();
        if (!values[1]) syncMap();
    }
    function key(k) {
        if (!editing) {
            if (k === "ENTER_LONG") {   // CarPlay or Android Auto on the main screen, whichever is linked
                try { window.Android.triggerSystemAction("OPEN_PROJECTION"); } catch (e) { /* An older host has no such action. */ }
                return true;
            }
            if (k !== "ENTER") return false;
            editing = true;
            cursor = 0;
        } else if (k === "BACK" || (k === "ENTER" && cursor === 2)) editing = false;
        else if (k === "UP" || k === "DOWN") cursor = (cursor + (k === "UP" ? 2 : 1)) % 3;
        else if (k === "ENTER") {
            values[cursor] = !values[cursor];
            var name = prefs[cursor], value = String(values[cursor]);
            try {
                if (api.demoMap) localStorage.setItem(name, value);
                else window.Android.savePreference(name, value);
            } catch (e) { /* Keep the session preference on older hosts. */ }
            if (cursor === 1) syncMap();
        }
        paint();
        return true;
    }
    function route(data) {
        var was = active;
        active = data.active === true || data.active === "true";
        if (active && !was && values[0] && !editing && api.onStart) api.onStart();
        if (was !== active) paint();
        if (!active) summary("", "", "");
    }
    function summary(distance, time, arrival) {
        set(nav.status, active ? (distance ? "Até o destino" : "Navegação") : "Navegação");
        set(nav.title, active ? distance || "Em rota" : "Sem rota");
        set(nav.detail, active ? time : "");
        nav.title.parentNode.classList.toggle("long-trip", (distance + time).length > 15);
        set(nav.caption, active && arrival ? "Chegada " + arrival : "");
    }
    function cleanup() {
        if (!allowed()) Object.keys(sessions).forEach(function (m) { sessions[m](m, true); });
        sessions = Object.create(null);
        api.onStart = api.demoMap = null;
    }
    function clock(ms) {
        var s = Math.floor(ms / 1000);
        return Math.floor(s / 60) + ":" + ("0" + s % 60).slice(-2);
    }
    function update(key, value) {
        if (keys.indexOf(key) < 0 && key !== "app.media.artwork") return false;
        track[key.slice(10)] = String(value == null ? "" : value).trim();
        return true;
    }
    function mount(parent) {
        nav = card(parent, "navigation", "M32 3L57 59L32 45L7 59ZM32 17V39L46 47Z");
        root = document.getElementById("g20");
        settings = document.createElement("div");
        settings.className = "nav-options";
        settings.innerHTML = "<div>Abrir ao iniciar rota<b></b></div><div>Mostrar mapa<b></b></div><div>Voltar</div>";
        nav.status.parentNode.appendChild(settings);
        paint();
        route({});
    }
    var api = { session: session, focus: focus, key: key, cleanup: cleanup, allowed: allowed, summary: summary,
        hint: function () { return editing ? "OK: selecionar" : "OK: opções · segure: CarPlay/AA"; },
        track: track, clock: clock, mount: mount, keys: keys, route: route, update: update };
    return api;
})();
