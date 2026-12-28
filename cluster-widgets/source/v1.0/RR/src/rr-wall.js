(function () {
    "use strict";

    // A wallpaper picked in Telas fills everything below the gauges (owner, 2026-12-22). Display 1 shows it behind the
    // car's own drawings; this page covers the car's dials with .c-sky, so .c-sky has to be the same picture, in the same
    // place. The dark sky above the gauges is then .c-horizon, as over a map. The theme's own picture changes nothing.
    // Display 1 changes at once, so the app's push of these preferences brings the change here too: asked only now and then,
    // the sides followed the middle up to three seconds late (owner, 2026-12-22). The slow question stays as a safety net.
    var ASK_MS = 3000;
    var KEYS = ["enableCustomBackgroundD1", "customBackgroundTypeD1", "customBackgroundValueD1"].map(function (key) { return "app.preferences." + key; });
    var root = document.getElementById("g20"), answer = "", disposed = false;

    function show(values) {
        ["image", "base", "size", "x", "y"].forEach(function (name) {
            if (values && values[name]) root.style.setProperty("--wall-" + name, values[name]);
            else root.style.removeProperty("--wall-" + name);
        });
        root.classList.toggle("has-wall", Boolean(values));
    }

    function ask() {
        var next = "", source = null;
        try {
            if (window.Android && typeof window.Android.getClusterBackdropSource === "function") next = String(window.Android.getClusterBackdropSource() || "");
            source = JSON.parse(next || "{}");
        } catch (error) {}
        if (disposed || next === answer) return;
        answer = next;
        if (source && source.kind === "COLOR" && /^#[0-9a-f]{6}$/i.test(source.color)) {
            // The same vignette as buildSolidBackground in InstrumentProjector.kt.
            var shade = Math.min(100, Math.max(0, Number(source.vignette) || 0)) / 100;
            show({ base: source.color, image: "radial-gradient(1190.4px 446.4px at 50% 50%,transparent 45%,rgba(0,0,0," + shade + "))", size: "1920px 720px", x: "0px", y: "0px" });
        } else if (source && source.kind === "IMAGE" && typeof source.url === "string" && !/\/RR\/car-bg\.png$/i.test(source.url)) {
            var picture = new Image();
            var ready = function () {
                if (disposed || answer !== next || !picture.naturalWidth) return;
                // Display 1 crops from the centre to fill 1920 x 720.
                var scale = Math.max(1920 / picture.naturalWidth, 720 / picture.naturalHeight);
                var width = picture.naturalWidth * scale, height = picture.naturalHeight * scale;
                show({ base: "#000", image: "url(" + JSON.stringify(picture.src) + ")", size: width + "px " + height + "px", x: (1920 - width) / 2 + "px", y: (720 - height) / 2 + "px" });
            };
            picture.onerror = function () { if (!disposed && answer === next) show(null); };
            picture.src = source.url;
            // Decoded first, so the swap itself is one frame.
            if (picture.decode) picture.decode().then(ready, function () {});
            else picture.onload = ready;
        } else show(null);          // the theme's own picture, a web page, or no wallpaper
    }

    function bridge(method) {
        try { if (window.Android && typeof window.Android[method] === "function") window.Android[method](JSON.stringify(KEYS)); } catch (error) {}
    }

    var next = window.onDataChanged;
    window.onDataChanged = function (key, value) {
        if (KEYS.indexOf(key) !== -1) ask();
        else next(key, value);
    };
    var timer = window.setInterval(ask, ASK_MS);
    window.addEventListener("g20-cleanup", function () { disposed = true; window.clearInterval(timer); bridge("unsubscribe"); }, { once: true });
    bridge("subscribe");
    ask();
})();
