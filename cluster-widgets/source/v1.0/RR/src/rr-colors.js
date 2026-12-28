(function () {
    "use strict";

    // The light of the theme. None is green: green means recovered energy. Names must match <options> in theme.xml.
    var PREFERENCE = "rrLight", CANONICAL = "app.preferences." + PREFERENCE;
    // The other options of the theme (theme.xml): each puts a class on the page while it has the value named here.
    var SWITCHES = [
        { name: "rrNotch", on: "ligado", off: "Desligado", css: "has-notch" },
        { name: "rrRouteSpeed", on: "mostrar", off: "Ocultar", css: "keeps-speed" },
        { name: "rrDial", on: "hexágono", off: "Redondo", css: "is-hexagon" }
    ];
    var PALETTES = [
        { name: "Luar", primary: "#8097bd", light: "#e9eef7", deep: "#5b84cc" },
        { name: "Champanhe", primary: "#d9a55c", light: "#ffe9c4", deep: "#c07f2e" },
        { name: "Aurora", primary: "#9179dc", light: "#ece4ff", deep: "#6d52d6" },
        { name: "Rubi", primary: "#e0455a", light: "#ffd3d6", deep: "#c2243f" }
    ];

    function find(name) {
        var wanted = String(name === null || name === undefined ? "" : name).trim().toLowerCase();
        return PALETTES.filter(function (palette) { return palette.name.toLowerCase() === wanted; })[0] || null;
    }

    window.G20Colors = {
        PALETTES: PALETTES,
        create: function (options) {
            var root = options.root, saved = null, shown = null;
            function show(palette) {
                if (!palette || palette === shown) return;
                shown = palette;
                root.style.setProperty("--c-primary", palette.primary);
                root.style.setProperty("--c-light", palette.light);
                root.style.setProperty("--c-deep", palette.deep);      // the nebula and the depth of the glass
                if (options.onChange) options.onChange();
            }
            // The setting often arrives again unchanged; that must not end a preview.
            function apply(palette) {
                if (!palette || palette === saved) return;
                saved = palette;
                show(palette);
            }
            function flip(item, value) { root.classList.toggle(item.css, String(value).trim().toLowerCase() === item.on); }
            SWITCHES.forEach(function (item) {
                try { flip(item, window.Android && window.Android.getPreference(item.name, item.off)); } catch (error) {}
            });
            var stored = null;
            try { stored = window.Android && find(window.Android.getPreference(PREFERENCE, PALETTES[0].name)); } catch (error) {}
            apply(stored || PALETTES[0]);
            return {
                keys: [CANONICAL].concat(SWITCHES.map(function (item) { return "app.preferences." + item.name; })),
                palettes: PALETTES,
                names: PALETTES.map(function (palette) { return palette.name; }),
                current: function () { return saved.name; },
                preview: function (name) { show(find(name)); },
                cancel: function () { show(saved); },
                update: function (key, value) {
                    SWITCHES.forEach(function (item) { if (key === item.name || key === "app.preferences." + item.name) flip(item, value); });
                    if (key === CANONICAL || key === PREFERENCE) apply(find(value));
                },
                select: function (name) {
                    var palette = find(name);
                    if (!palette || palette === saved) return;
                    apply(palette);
                    try { if (window.Android) window.Android.savePreference(PREFERENCE, palette.name); } catch (error) {}
                },
                cleanup: function () {}
            };
        }
    };
})();
