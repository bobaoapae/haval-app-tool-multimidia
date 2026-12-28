(function () {
    "use strict";

    // The colour is a theme setting (<stateVariable>g20Color</stateVariable> in theme.xml), changed
    // in Telas or on the theme's own Aparência page. Names must match the <options> there.
    var PREFERENCE = "g20Color";
    var CANONICAL = "app.preferences." + PREFERENCE;
    var SNAKE = "g20_color";
    var PALETTES = [
        { name: "Vermelho Sport", primary: "#e33149", light: "#ff766f", deep: "#7b1424" },
        { name: "Vermelho GT", primary: "#ff2020", light: "#ff6b6b", deep: "#8a0000" },
        { name: "Azul Oceano", primary: "#22b8ff", light: "#7ed9ff", deep: "#0873ad" },
        { name: "Azul Escuro", primary: "#2a67b5", light: "#6aa6e8", deep: "#0d356b" },
        { name: "Verde", primary: "#00c878", light: "#63f0ae", deep: "#00663d" },
        { name: "Âmbar", primary: "#ff9f1c", light: "#ffd166", deep: "#9a4d00" },
        { name: "Roxo", primary: "#9b5cff", light: "#c7a0ff", deep: "#4b218a" }
    ];

    function find(name) {
        var wanted = typeof name === "string" ? name.trim().toLowerCase() : "";
        return PALETTES.filter(function (palette) { return palette.name.toLowerCase() === wanted; })[0] || null;
    }

    function create(options) {
        var root = options.root;
        var saved = null, shown = null;     // they differ only while a colour is being previewed
        var canonicalSeen = false;
        var disposed = false;

        function show(palette) {
            if (disposed || !palette || palette === shown) return;
            shown = palette;
            ["primary", "light", "deep"].forEach(function (tone) { root.style.setProperty("--g20-" + tone, palette[tone]); });
            root.setAttribute("data-color", palette.name);
            if (options.onChange) options.onChange();
        }

        // The setting often arrives again unchanged; that must not end a preview.
        function apply(palette) {
            if (disposed || !palette || palette === saved) return;
            saved = palette;
            show(palette);
        }

        var stored = null;
        try {
            if (window.Android && typeof window.Android.getPreference === "function") {
                stored = find(window.Android.getPreference(PREFERENCE, PALETTES[0].name));
            }
        } catch (error) {}
        apply(stored || PALETTES[0]);

        return {
            keys: [CANONICAL],
            names: PALETTES.map(function (palette) { return palette.name; }),
            palettes: PALETTES,
            current: function () { return saved.name; },
            preview: function (name) { show(find(name)); },
            cancel: function () { show(saved); },
            update: function (key, value, allowAliases) {
                if (key === CANONICAL) canonicalSeen = true;
                else if (canonicalSeen || !(key === "app.preferences." + SNAKE || (allowAliases && (key === PREFERENCE || key === SNAKE)))) return;
                apply(find(value));
            },
            select: function (name) {
                var palette = find(name);
                if (disposed || !palette || palette === saved) return;
                apply(palette);
                try {
                    if (window.Android && typeof window.Android.savePreference === "function") window.Android.savePreference(PREFERENCE, palette.name);
                } catch (error) {}
            },
            cleanup: function () { disposed = true; }
        };
    }

    window.G20Colors = { create: create, PALETTES: PALETTES };
})();
