(function () {
    "use strict";

    // The colour is a theme setting (<stateVariable>vectorGTProfile</stateVariable> in theme.xml), changed
    // in Telas or on the theme's Configurações menu. Names must match the <options> there.
    var PREFERENCE = "vectorGTProfile";
    var CANONICAL = "app.preferences." + PREFERENCE;
    var SNAKE = "vectorGT_profile";
    var WALLPAPERS = ["Gradiente", "Prisma", "Fluxo", "Matriz", "Dark Diamonds"];
    var WALL_KEY = "vectorGTWallpaper";
    // Colour of the two glass sheets in Normal (owner 2026-12-21; Sport and Eco keep red and olive). Names must
    // match the <options> of vector_gt_sheets in theme.xml and the [data-sheets] rules in vector.css.
    var SHEET_KEY = "vectorGTSheets";
    var SHEETS = ["Dourado", "Azul gelo", "Bronze", "Azul M", "Platina", "Grafite e ciano", "Cinza escuro", "Personalizada"];
    // The colour behind Personalizada, picked in Telas; its other tones are made from it.
    var CUSTOM_KEY = "vectorGTCustomSheet";
    var CUSTOM_DEFAULT = "#FF7A2F";
    // Animation on the sheets, see STYLES in rails.js and [data-bars] in vector.css. Same names as in theme.xml.
    var BAR_KEY = "vectorGTBars";
    var BARS = ["Reflexos", "Listras", "Brilho", "Pirâmides"];
    // Whether the bars beside the scales are hidden, in every colour and mode, and how many of them the speed page shows
    // (owner 2026-12-23). The first is a true/false setting; INNER are its names on the theme's menu and in [data-inner].
    // SPEED_BARS has the names in theme.xml and the [data-speed-bars] rules in vector.css.
    var INNER_KEY = "vectorGTHideInnerBars";
    var INNER = ["Visíveis", "Ocultas"];
    var SPEED_BARS_KEY = "vectorGTSpeedBars";
    var SPEED_BARS = ["2 barras", "1 barra"];
    var PALETTES = [
        { name: "Adaptativo", look: "", primary: "#298cff", light: "#7deaff", deep: "#123788" },
        { name: "Azul Polar", look: "AZUL", primary: "#008dff", light: "#83faff", deep: "#0038a6" },
        { name: "Vermelho Sport", look: "SPORT", primary: "#ff2a17", light: "#ff7a5c", deep: "#a80d04" },
        { name: "Violeta", look: "VIOLETA", primary: "#9b5cff", light: "#c7a0ff", deep: "#4b218a" }
    ];

    // The look every colour follows (data-look in vector.css). Only Adaptativo follows the driving mode; the other
    // colours stay the same in every mode (owner 2026-12-22).
    function lookOf(palette, mode) {
        return palette.look || (mode === "SPORT" || mode === "ECO" ? mode : "NORMAL");
    }
    function backgroundFile(name, look) {
        // What Gradiente is in Sport and Eco, for every mode.
        if (name === "Dark Diamonds") {
            if (look !== "SPORT" && look !== "ECO") return "dark-diamonds.webp";
            name = WALLPAPERS[0];
        }
        if (look === "SPORT" || look === "ECO" || look === "VIOLETA") return look.toLowerCase() + "-" + name.toLowerCase() + ".webp";
        return name === WALLPAPERS[0] ? "car-bg.png" : name.toLowerCase() + ".webp";
    }

    // The five tones of the glass from one colour, in the proportions of the ready-made ones. A very light colour is
    // brought down to the brightness of Platina: white text sits on the bars.
    function tonesOf(hex) {
        var hot = [1, 3, 5].map(function (at) { return parseInt(hex.substr(at, 2), 16); });
        var light = (.299 * hot[0] + .587 * hot[1] + .114 * hot[2]) / 255;
        if (light > .67) hot = hot.map(function (part) { return part * .67 / light; });
        function tone(change) {
            return "#" + hot.map(function (part) { return ("0" + Math.round(change(part)).toString(16)).slice(-2); }).join("");
        }
        var full = tone(function (part) { return part; });
        return {
            shadow: tone(function (part) { return part * .25; }),
            mid: tone(function (part) { return part * .6; }),
            hot: full,
            gold: tone(function (part) { return part + (255 - part) * .6; }),
            foot: full
        };
    }

    function find(name) {
        var wanted = typeof name === "string" ? name.trim().toLowerCase() : "";
        return PALETTES.filter(function (palette) { return palette.name.toLowerCase() === wanted; })[0] || null;
    }

    function create(options) {
        var root = options.root;
        var current = null;
        var canonicalSeen = false;
        var disposed = false;

        function paint(palette) {
            if (disposed || !palette) return;
            ["primary", "light", "deep"].forEach(function (tone) { root.style.setProperty("--g20-" + tone, palette[tone]); });
            root.setAttribute("data-color", palette.name);
            shown = palette;
            syncLook();
        }
        var shown;
        function syncLook(look) {
            look = look || lookOf(shown, root.getAttribute("data-drive"));
            if (root.getAttribute("data-look") !== look) root.setAttribute("data-look", look);
        }

        function apply(palette) {
            if (disposed || !palette || palette === current) return;
            current = palette;
            paint(palette);
            if (wallpaper) syncBackground(false);
            if (options.onChange) options.onChange();
        }

        var wallpaper, nativeFile;
        function syncBackground(selected) {
            var mode = root.getAttribute("data-drive");
            // setThemeBackground enables D1. Passive changes must respect an
            // inactive host and must never commit the menu preview.
            if (!selected && (!mode || !root.classList.contains("has-background"))) {
                nativeFile = null;
                return;
            }
            var file = backgroundFile(wallpaper, lookOf(current, mode));   // the saved colour, never a preview
            if (file === nativeFile) return;
            try {
                if (window.Android && typeof window.Android.setThemeBackground === "function") {
                    window.Android.setThemeBackground(file);
                    nativeFile = file;
                }
            } catch (error) {}
        }
        var backdrop = new MutationObserver(function (changes) {
            if (changes.some(function (change) { return change.attributeName === "data-drive"; })) syncLook();
            syncBackground(false);
        });
        backdrop.observe(root, { attributes: true, attributeFilter: ["data-drive", "class"] });
        function setWallpaper(name) {
            if (disposed || WALLPAPERS.indexOf(name) < 0 || name === wallpaper) return;
            var initial = wallpaper === undefined;
            wallpaper = name;
            root.setAttribute("data-wall", name);
            syncBackground(!initial);
            if (options.onChange) options.onChange();
        }
        // Wallpaper picked in Telas (owner 2026-12-22). Display 1 shows it, but this page covers the car's dials with
        // its own copy of the wallpaper, so that copy has to be the same picture. The three
        // settings behind it are announced as they are saved (HOST_WALL_KEYS), so both copies change together; services.js
        // also asks on the theme's 2 s heartbeat (the host caches the answer).
        var hostWall = "";
        var HOST_WALL_KEYS = ["enableCustomBackgroundD1", "customBackgroundTypeD1", "customBackgroundValueD1"].map(function (name) { return "app.preferences." + name; });
        function wallStyle(values) {
            ["image", "base", "blend", "size", "x", "y"].forEach(function (name) {
                if (values && values[name]) root.style.setProperty("--wall-" + name, values[name]);
                else root.style.removeProperty("--wall-" + name);
            });
            root.toggleAttribute("data-host-wall", Boolean(values));
        }
        function syncHostWall() {
            var answer = "";
            if (disposed) return;
            try {
                if (window.Android && typeof window.Android.getClusterBackdropSource === "function") answer = String(window.Android.getClusterBackdropSource() || "");
            } catch (error) {}
            if (answer === hostWall) return;
            hostWall = answer;
            var source;
            try { source = JSON.parse(answer); } catch (error) {}
            if (source && source.kind === "COLOR" && /^#[0-9a-f]{6}$/i.test(source.color)) {
                // Same vignette as buildSolidBackground in InstrumentProjector.kt.
                var shade = Math.min(100, Math.max(0, Number(source.vignette) || 0)) / 100;
                wallStyle({ base: source.color, blend: "normal",
                    image: "radial-gradient(1190.4px 446.4px at 50% 50%,transparent 45%,rgba(0,0,0," + shade + "))" });
            } else if (source && source.kind === "IMAGE" && typeof source.url === "string" && !/\/VectorGT\/[^/]+$/i.test(source.url)) {
                var picture = new Image();
                picture.onload = function () {
                    if (disposed || answer !== hostWall) return;
                    // Display 1 crops from the centre to fill 1920x720.
                    var scale = Math.max(1920 / picture.naturalWidth, 720 / picture.naturalHeight);
                    var width = picture.naturalWidth * scale, height = picture.naturalHeight * scale;
                    wallStyle({ image: "url(" + JSON.stringify(picture.src) + ")", base: "#000", blend: "normal",
                        size: width + "px " + height + "px", x: (1920 - width) / 2 + "px", y: (720 - height) / 2 + "px" });
                };
                picture.onerror = function () { if (!disposed && answer === hostWall) wallStyle(null); };
                picture.src = source.url;
            } else wallStyle(null);   // the theme's own files, a web page, or no wallpaper
        }
        var saved = null, savedWall, savedSheets, savedBars, savedInner, savedSpeedBars, savedCustom;
        var sheets, bars, inner, speedBars;
        function setCustom(value) {
            if (disposed || !/^#[0-9a-f]{6}$/i.test(value)) return;
            var tones = tonesOf(value);
            for (var name in tones) root.style.setProperty("--custom-" + name, tones[name]);
            root.setAttribute("data-custom", value);   // rails.js redraws the light in the new colour
        }
        function setHidden(value) { setInner(INNER[String(value) === "true" ? 1 : 0]); }
        function setInner(name) {
            if (disposed || INNER.indexOf(name) < 0) return;
            inner = name;
            root.setAttribute("data-inner", name);
            if (options.onChange) options.onChange();
        }
        function setSpeedBars(name) {
            if (disposed || SPEED_BARS.indexOf(name) < 0) return;
            speedBars = name;
            root.setAttribute("data-speed-bars", name);
            if (options.onChange) options.onChange();
        }
        function setBars(name) {
            if (disposed || BARS.indexOf(name) < 0) return;
            bars = name;
            root.setAttribute("data-bars", name);
            if (options.onChange) options.onChange();
        }
        function setSheets(name) {
            if (disposed || SHEETS.indexOf(name) < 0) return;
            sheets = name;
            root.setAttribute("data-sheets", name);
            if (options.onChange) options.onChange();
        }
        // One line of Configurações: moving previews the value on the sheets, only OK saves it.
        function choice(names, attribute, preference, current, set, stored) {
            return {
                names: names,
                current: current,
                preview: function (name) { if (!disposed && names.indexOf(name) >= 0) root.setAttribute(attribute, name); },
                cancel: function () { if (!disposed) root.setAttribute(attribute, current()); },
                select: function (name) {
                    if (disposed || names.indexOf(name) < 0) return;
                    var changed = name !== current();
                    set(name);
                    if (!changed) return;
                    try {
                        if (window.Android && typeof window.Android.savePreference === "function") window.Android.savePreference(preference, stored ? stored(name) : name);
                    } catch (error) {}
                }
            };
        }

        try {
            if (window.Android && typeof window.Android.getPreference === "function") {
                savedWall = window.Android.getPreference(WALL_KEY, WALLPAPERS[0]);
                savedSheets = window.Android.getPreference(SHEET_KEY, SHEETS[0]);
                savedBars = window.Android.getPreference(BAR_KEY, BARS[0]);
                savedInner = window.Android.getPreference(INNER_KEY, "false");
                savedCustom = window.Android.getPreference(CUSTOM_KEY, CUSTOM_DEFAULT);
                savedSpeedBars = window.Android.getPreference(SPEED_BARS_KEY, SPEED_BARS[0]);
                saved = find(window.Android.getPreference(PREFERENCE, PALETTES[0].name));
            }
        } catch (error) {}
        apply(saved || PALETTES[0]);
        setWallpaper(WALLPAPERS.indexOf(savedWall) >= 0 ? savedWall : WALLPAPERS[0]);
        setSheets(SHEETS.indexOf(savedSheets) >= 0 ? savedSheets : SHEETS[0]);
        setBars(BARS.indexOf(savedBars) >= 0 ? savedBars : BARS[0]);
        setCustom(CUSTOM_DEFAULT);
        setCustom(savedCustom);
        setHidden(savedInner);
        setSpeedBars(SPEED_BARS.indexOf(savedSpeedBars) >= 0 ? savedSpeedBars : SPEED_BARS[0]);

        syncHostWall();

        var sheetChoice = choice(SHEETS, "data-sheets", SHEET_KEY, function () { return sheets; }, setSheets);
        // The colour setting owns the bars too, except with Adaptativo in Normal. The preview shows them there.
        ["preview", "cancel", "select"].forEach(function (action) {
            var run = sheetChoice[action];
            sheetChoice[action] = function (name) {
                run(name);
                if (!disposed) syncLook(action === "preview" ? "NORMAL" : undefined);
            };
        });
        sheetChoice.label = function () { return current.look ? "Segue a cor" : sheets; };
        sheetChoice.note = function () {
            return inner !== INNER[0] ? "Barras internas ocultas" : current.look ? "Vale na cor Adaptativo" : root.getAttribute("data-drive") === "NORMAL" ? "" : "Vale no modo Normal";
        };
        var barChoice = choice(BARS, "data-bars", BAR_KEY, function () { return bars; }, setBars);
        // Row of each setting in option-chips.webp.
        sheetChoice.art = 2;
        barChoice.art = 3;
        var innerChoice = choice(INNER, "data-inner", INNER_KEY, function () { return inner; }, setInner,
            function (name) { return String(name === INNER[1]); });
        var speedBarChoice = choice(SPEED_BARS, "data-speed-bars", SPEED_BARS_KEY, function () { return speedBars; }, setSpeedBars);
        innerChoice.art = 4;
        speedBarChoice.art = 5;
        // With the bars hidden their other settings do nothing: the list dims and skips them.
        [sheetChoice, barChoice, speedBarChoice].forEach(function (entry) { entry.off = function () { return inner !== INNER[0]; }; });
        return {
            keys: [CANONICAL, "app.preferences." + WALL_KEY, "app.preferences." + SHEET_KEY, "app.preferences." + BAR_KEY,
                "app.preferences." + INNER_KEY, "app.preferences." + CUSTOM_KEY, "app.preferences." + SPEED_BARS_KEY].concat(HOST_WALL_KEYS),
            syncHostWall: syncHostWall,
            sheets: sheetChoice,
            bars: barChoice,
            inner: innerChoice,
            speedBars: speedBarChoice,
            art: 0,
            wallpapers: {
                art: 1,
                names: WALLPAPERS,
                current: function () { return wallpaper; },
                // Keep previews in the WebView. Only a commit may change the host background.
                preview: function (name) { if (!disposed && WALLPAPERS.indexOf(name) >= 0) root.setAttribute("data-wall", name); },
                cancel: function () { if (!disposed) root.setAttribute("data-wall", wallpaper); },
                select: function (name) {
                    if (disposed || name === wallpaper || WALLPAPERS.indexOf(name) < 0) return;
                    setWallpaper(name);
                    try {
                        if (window.Android && typeof window.Android.savePreference === "function") window.Android.savePreference(WALL_KEY, name);
                    } catch (error) {}
                }
            },
            names: PALETTES.map(function (palette) { return palette.name; }),
            palettes: PALETTES,
            current: function () { return current.name; },
            preview: function (name) { paint(find(name)); },
            cancel: function () { paint(current); },
            update: function (key, value, allowAliases) {
                if (HOST_WALL_KEYS.indexOf(key) >= 0) return syncHostWall();
                if (key === "app.preferences." + WALL_KEY || key === "app.preferences.vector_gt_wallpaper" ||
                    (allowAliases && (key === WALL_KEY || key === "vector_gt_wallpaper"))) return setWallpaper(value);
                if (key === "app.preferences." + SHEET_KEY || key === "app.preferences.vector_gt_sheets" ||
                    (allowAliases && (key === SHEET_KEY || key === "vector_gt_sheets"))) return setSheets(value);
                if (key === "app.preferences." + BAR_KEY || key === "app.preferences.vector_gt_bars" ||
                    (allowAliases && (key === BAR_KEY || key === "vector_gt_bars"))) return setBars(value);
                if (key === "app.preferences." + INNER_KEY || key === "app.preferences.vector_gt_hide_inner_bars" ||
                    (allowAliases && (key === INNER_KEY || key === "vector_gt_hide_inner_bars"))) return setHidden(value);
                if (key === "app.preferences." + CUSTOM_KEY || key === "app.preferences.vector_gt_custom_sheet" ||
                    (allowAliases && (key === CUSTOM_KEY || key === "vector_gt_custom_sheet"))) return setCustom(value);
                if (key === "app.preferences." + SPEED_BARS_KEY || key === "app.preferences.vector_gt_speed_bars" ||
                    (allowAliases && (key === SPEED_BARS_KEY || key === "vector_gt_speed_bars"))) return setSpeedBars(value);
                if (key === CANONICAL) canonicalSeen = true;
                else if (canonicalSeen || !(key === "app.preferences." + SNAKE || (allowAliases && (key === PREFERENCE || key === SNAKE)))) return;
                apply(find(value));
            },
            select: function (name) {
                var palette = find(name);
                if (disposed || !palette || palette === current) return;
                apply(palette);
                try {
                    if (window.Android && typeof window.Android.savePreference === "function") window.Android.savePreference(PREFERENCE, palette.name);
                } catch (error) {}
            },
            cleanup: function () { disposed = true; backdrop.disconnect(); }
        };
    }

    window.G20Colors = { create: create, backgroundFile: backgroundFile, lookOf: lookOf, PALETTES: PALETTES, WALLPAPERS: WALLPAPERS, SHEETS: SHEETS, BARS: BARS, INNER: INNER, SPEED_BARS: SPEED_BARS };
})();
