// Standalone preview only. Reuse the G20 browser harness, with VectorGT controls.
(function () {
    "use strict";
    function cardKey(event) {
        if (event.key === "ArrowLeft" || event.key === "ArrowRight") {
            if (event.target.matches("input,select,textarea,[contenteditable]")) return;
            event.preventDefault();
            if (event.repeat) return;
            var cards = [0, 1, 3];
            var index = cards.indexOf(Number(document.getElementById("g20").getAttribute("data-card-id")));
            window.onCardChanged(cards[(index + (event.key === "ArrowRight" ? 1 : 2)) % 3]);
        }
        if (event.key === "Home" && !event.repeat) {
            event.preventDefault();
            window.onKeyEvent("HOME");
        }
    }
    window.addEventListener("keydown", cardKey);
    window.addEventListener("g20-cleanup", function () { window.removeEventListener("keydown", cardKey); }, {once:true});
    var panel = document.querySelector(".g20-demo-panel");
    if (!panel) return;
    panel.querySelector('[data-card="3"]').textContent = "Serviços (card 3)";
    var heldClimateKey = null;
    var climateKeys = {Enter: "ENTER", Escape: "BACK"};
    function climateActive() {
        return document.querySelector('#g20[data-card-id="3"]:not(.is-warning,.choosing,.service-info,.service-browsing)');
    }
    function resetClimateKey() {
        if (heldClimateKey) clearTimeout(heldClimateKey.timer);
        heldClimateKey = null;
    }
    function climateDown(event) {
        var key = climateKeys[event.key];
        if (!key || event.shiftKey || !climateActive()) return;
        if (event.target instanceof Element && event.target.closest("button,input,select,textarea,[contenteditable]")) return;
        event.preventDefault();
        event.stopImmediatePropagation();
        if (event.repeat || heldClimateKey) return;
        var press = {key: key, long: false};
        heldClimateKey = press;
        press.timer = setTimeout(function () {
            press.long = true;
            if (climateActive()) window.onKeyEvent(key + "_LONG");
        }, 600);
    }
    function climateUp(event) {
        var press = heldClimateKey;
        if (!press || press.key !== climateKeys[event.key]) return;
        event.preventDefault();
        event.stopImmediatePropagation();
        resetClimateKey();
        if (!press.long && climateActive()) window.onKeyEvent(press.key);
    }
    window.addEventListener("keydown", climateDown, true);
    window.addEventListener("keyup", climateUp, true);
    window.addEventListener("blur", resetClimateKey);
    window.addEventListener("g20-cleanup", function () {
        resetClimateKey();
        window.removeEventListener("keydown", climateDown, true);
        window.removeEventListener("keyup", climateUp, true);
        window.removeEventListener("blur", resetClimateKey);
    }, {once:true});
    // The shared preview simulates the factory blue wallpaper with an opaque rect.
    var stock = document.querySelector('.g20-demo-item rect[fill="url(#g20-demo-blue)"]');
    if (stock) {
        // Transparent OEM foreground only. Local origin is (720,64) on D1.
        stock.ownerSVGElement.innerHTML = `
          <defs>
            <linearGradient id="lanePaint" x2="0" y2="1">
              <stop stop-color="#fff" stop-opacity="0"/><stop offset=".45" stop-color="#e5efff" stop-opacity=".65"/>
              <stop offset="1" stop-color="#fff" stop-opacity=".94"/>
            </linearGradient>
            <linearGradient id="pearl">
              <stop stop-color="#777f89"/><stop offset=".09" stop-color="#fff"/>
              <stop offset=".22" stop-color="#cbd2da"/><stop offset=".38" stop-color="#fff"/>
              <stop offset=".7" stop-color="#f8f8f5"/><stop offset=".91" stop-color="#bcc5ce"/>
              <stop offset="1" stop-color="#fff"/>
            </linearGradient>
            <linearGradient id="rearGlass" x2=".25" y2="1">
              <stop stop-color="#748697"/><stop offset="1" stop-color="#111923"/>
            </linearGradient>
            <radialGradient id="tireShadow"><stop stop-opacity=".95"/><stop offset="1" stop-opacity="0"/></radialGradient>
          </defs>
          <path fill="url(#lanePaint)" d="M222 180L93 600H88L221 180ZM258 180L387 600H392L259 180Z"/>
          <g stroke="#f2f5ff" stroke-width="4" fill="none" stroke-linecap="round">
            <path d="M10 199a24 24 0 0 1 48 0M34 195l-11-14M16 184l4 3M49 184l-4 3M34 175v5"/>
            <circle cx="34" cy="195" r="3"/>
            <circle cx="446" cy="202" r="24"/>
            <path d="M424 198Q446 190 468 198M425 201Q443 202 443 224M467 201Q449 202 449 224" stroke-width="5"/>
          </g>
          <text x="34" y="229" fill="white" font-family="Arial" font-weight="bold" font-size="29" text-anchor="middle">30</text>
          <g transform="translate(240 446)">
            <ellipse cy="116" rx="91" ry="64" fill="url(#tireShadow)"/>
            <path fill="#11161c" d="M-53 40H53V148H32V143H-32V148H-53Z"/>
            <path fill="url(#pearl)" stroke="#929dab" d="M-42 5Q0 -5 42 5L51 22L57 97L55 135Q53 147 0 147Q-53 147 -55 135L-57 97L-51 22Z"/>
            <path fill="url(#rearGlass)" d="M-41 15Q0 6 41 15L37 58H-37ZM-48 28L-42 78L-52 99ZM48 28L42 78L52 99Z"/>
            <path stroke="#fcfcff" stroke-width="4" d="M-41 13L-43 74M41 13L43 74M-49 39L-61 34M49 39L61 34"/>
            <path fill="url(#rearGlass)" d="M-39 77Q0 73 39 77L46 104H-46Z"/>
            <path stroke="#fff" stroke-width="5" d="M-44 76H44"/>
            <path fill="#781522" d="M-54 106L-30 109H30L54 106L51 116H35L29 112H-29L-35 116H-51Z"/>
            <path stroke="#ff5041" stroke-width="3" d="M-51 110L-34 112M34 112L51 110"/>
            <path fill="#485361" d="M-15 121H15V130H-15ZM-52 134Q0 144 52 134L46 143Q0 149 -46 143Z"/>
            <path stroke="#cad2d9" stroke-width="2" d="M-40 140H40"/>
          </g>`;
    }
    // VectorGT uses the native wallpaper behind the OEM card.
    document.querySelectorAll(".g20-demo-ring").forEach(function (ring) { ring.remove(); });
    // Size the sample inside the full-panel layer so the OEM card cutout
    // still uses panel coordinates.
    var map = document.querySelector(".g20-demo-map");
    // Static navigation-only second stream, clipped to the same rectangle as Android.
    map.style.backgroundImage = "none";
    map.style.filter = "none";
    var atlas = document.createElement("div");
    atlas.className = "vector-demo-atlas";
    map.appendChild(atlas);
    var bounds = window.G20Gauges.appBounds;
    atlas.style.cssText = "position:absolute;left:" + bounds[0] + "px;top:" + bounds[1] +
        "px;width:" + bounds[2] + "px;height:" + bounds[3] + "px";
    // Two neighbourhoods and an avenue in perspective. No route cards or phone controls.
    var streets = "";
    [0, 1].forEach(function (side) {
        var sign = side ? 1 : -1;
        for (var i = 1; i < 16; i++) {
            var x = 720 + sign * i * 57;
            streets += "M" + x + " 0l" + (sign * i * 54 - 13) + " 540";
        }
        [24,59,99,146,201,266,345,438,535].forEach(function (y, row) {
            var end = 720 + sign * (row % 3 === 1 ? 72 : 0);
            streets += "M" + end + " " + y + "l" + 900 * sign + " " + (side ? -122 : 82);
        });
    });
    atlas.innerHTML = `<style>
        /* The map is outside the theme's backdrop stacking context. */
        body:has(#g20.has-route) .vector-demo-atlas::after{
            content:"";position:absolute;left:340px;top:-26px;width:760px;height:128px;
            clip-path:polygon(0 0,100% 0,100% 34%,93% 100%,7% 100%,0 34%);
            backdrop-filter:blur(10px)
        }
        body:has(#g20.nav-summary:not(.is-warning)) .vector-demo-atlas::after{left:446px;width:548px;height:100px}
        .vector-demo-atlas{--land:#20282f;--block:#283239;--road:#414c55;--main:#65727c;--park:#1b443c;--water:#153f59;--label:#b9c6cd;--route:#64d9ff;--edge:#13518a}
        .is-day .vector-demo-atlas{--land:#e4e7ed;--block:#d7dde4;--road:#fff;--main:#fffcf7;--park:#b2dfc6;--water:#94cfee;--label:#485966;--route:#1574eb;--edge:#084cb4}
    </style><svg viewBox="0 0 1440 540" width="100%" height="100%">
        <defs>
          <pattern id="blocks" width="59" height="36" patternUnits="userSpaceOnUse" patternTransform="rotate(-8)">
            <path fill="var(--block)" d="M4 3H25V15H4ZM31 3H55V30H42V19H31ZM5 19H35V31H5Z"/>
          </pattern>
          <path id="boulevards" d="M0 395L1200 134Q1280 118 1440 148M180 0L580 540M870 0L1020 330Q1035 365 1090 380L1440 466M0 128L340 64L1440 54M0 485L1440 398"/>
          <path id="guide" d="M720 565V302Q720 285 742 280L925 240Q955 233 935 214L838 122Q817 103 844 95L1020 46L1055 -10"/>
        </defs>
        <rect width="1440" height="540" fill="var(--land)"/>
        <rect width="1440" height="540" fill="url(#blocks)"/>
        <path d="${streets}" stroke="var(--road)" stroke-width="6" fill="none"/>
        <path fill="var(--park)" d="M389 110L569 92L652 248L474 284ZM827 323L953 296L1016 411L864 422ZM1020 83L1250 69L1220 118L1050 176Z"/>
        <path d="M300 -25Q470 76 395 203T270 343Q230 415 325 565" fill="none" stroke="var(--park)" stroke-width="119"/>
        <path d="M300 -25Q470 76 395 203T270 343Q230 415 325 565" fill="none" stroke="var(--water)" stroke-width="71"/>
        <g fill="none" stroke-linejoin="round">
          <use href="#boulevards" stroke="var(--land)" stroke-width="19"/>
          <use href="#boulevards" stroke="var(--main)" stroke-width="13"/>
          <path stroke="var(--main)" stroke-width="18" d="M720 540V0"/>
          <use href="#guide" stroke="var(--edge)" stroke-width="22"/>
          <use href="#guide" stroke="var(--route)" stroke-width="14"/>
          <path stroke="#fff" stroke-width="4" d="M720 338V302Q720 285 742 280L787 270M773 263L787 270L778 282"/>
        </g>
        <g font-family="Arial,sans-serif" font-size="19" fill="var(--label)" text-anchor="middle" stroke="var(--land)" stroke-width="4" paint-order="stroke">
          <text x="540" y="194">Parque das Águas</text>
          <text transform="translate(559 250) rotate(-12)">Av. das Nações</text>
          <text transform="translate(785 165) rotate(25)">Rua Ipê</text>
          <text transform="translate(1070 194) rotate(-12)">Av. Central</text>
          <text transform="translate(578 405) rotate(-4)">Rua dos Cedros</text>
          <text x="917" y="371">Praça do Sol</text>
          <text x="595" y="72" font-size="16" letter-spacing="3">JARDIM SUL</text>
        </g>
        <g transform="translate(720 394)">
          <circle r="52" fill="#288fff" opacity=".22"/>
          <circle r="39" fill="#1374eb" opacity=".42"/>
          <path d="M0 -34L27 25L0 15L-27 25Z" fill="#087aff" stroke="white" stroke-width="5" stroke-linejoin="round"/>
        </g>
    </svg>`;
    // Browser stand-in for the AA renderer's downsampled side glass.
    var frost = document.createElement("div");
    frost.style.cssText = "position:absolute;inset:0;backdrop-filter:blur(6px);opacity:.87;" +
        "mask-image:linear-gradient(90deg,black 285px,transparent 450px,transparent 990px,black 1155px)";
    atlas.appendChild(frost);
    var controls = document.createElement("div");
    controls.innerHTML = "<b>VectorGT</b>";
    panel.insertBefore(controls, panel.querySelector("[data-check=map]").closest("div"));
    var route = panel.querySelector("[data-route]");
    if (route) controls.appendChild(route.closest("label"));
    var select = document.createElement("select");
    select.setAttribute("data-send", "car.drive_setting.drive_mode");
    select.setAttribute("aria-label", "Modo de condução");
    select.innerHTML = '<option value="0">Normal</option><option value="1">Sport</option><option value="2">Eco</option>';
    controls.appendChild(select);
    var params = new URLSearchParams(window.location.search);
    var maxAuto = document.createElement("input");
    maxAuto.type = "checkbox";
    maxAuto.checked = params.get("maxauto") === "1";
    var maxAutoLabel = document.createElement("label");
    maxAutoLabel.append(maxAuto, " MAX AUTO");
    controls.appendChild(maxAutoLabel);
    function previewMaxAuto() {
        window.control("maxauto", maxAuto.checked ? 1 : 0);
    }
    maxAuto.addEventListener("change", previewMaxAuto);
    var sendDemoAction = window.Android.triggerSystemAction;
    window.Android.triggerSystemAction = function (action) {
        if (action === "CANCEL_MAX_AC" && !panel.querySelector('[data-check="mute"]').checked) {
            maxAuto.checked = false;
            previewMaxAuto();
        }
        return sendDemoAction.apply(this, arguments);
    };
    window.addEventListener("g20-cleanup", function () {
        maxAuto.removeEventListener("change", previewMaxAuto);
        window.Android.triggerSystemAction = sendDemoAction;
    }, {once:true});
    previewMaxAuto();
    // Use the installed thresholds unless previewing a fixed palette.
    var alertColor = document.createElement("select");
    alertColor.setAttribute("aria-label", "Cor de consumo alto no Eco");
    var colors = {
        auto: ["Automático"],
        orange: ["Laranja", "#cd640e", "#ff9b26", "#ffda83"],
        yellow: ["Amarelo", "#c09d00", "#ffe123", "#fffbb0"],
        white: ["Branco", "#9baab6", "#edf6ff", "#ffffff"],
        purple: ["Roxo", "#7536c2", "#ad62ff", "#e5beff"],
        red: ["Vermelho", "#a8200a", "#ff3918", "#ff9870"]
    };
    Object.keys(colors).forEach(function (key) {
        alertColor.add(new Option("Eco: " + colors[key][0], key));
    });
    alertColor.value = Object.prototype.hasOwnProperty.call(colors, params.get("ecoColor")) ? params.get("ecoColor") : "auto";
    var palette = document.createElement("style");
    document.head.appendChild(palette);
    function previewColor(event) {
        if (event) event.stopPropagation();
        if (alertColor.value === "auto") {
            palette.textContent = "";
            return;
        }
        var c = colors[alertColor.value];
        palette.textContent = '#g20[data-look="ECO"].high-draw{--glass-mid:' + c[1] +
            ';--glass-hot:' + c[2] + ';--glass-gold:' + c[3] + '}';
    }
    controls.appendChild(alertColor);
    alertColor.addEventListener("input", previewColor);
    previewColor();
    var propulsion = document.createElement("select");
    propulsion.setAttribute("data-send", "car.ev_setting.power_model_config");
    propulsion.setAttribute("aria-label", "Propulsão");
    propulsion.innerHTML = '<option value="0">HEV</option><option value="3">EV</option><option value="1">EVP</option>';
    select.parentNode.appendChild(propulsion);
    if (params.has("ev")) {
        propulsion.value = "3";
        window.onDataChanged("car.ev_setting.power_model_config", 3);
    }
    [["vectorGTClock", "clock", "24h", "12h"], ["vectorGTTemperatures", "temps", "Externa", "Interna e externa"]].forEach(function (entry) {
        var choice = document.createElement("select");
        choice.setAttribute("data-send", "app.preferences." + entry[0]);
        choice.setAttribute("aria-label", entry[1] === "clock" ? "Formato da hora" : "Temperaturas");
        choice.add(new Option(entry[2], entry[2]));
        choice.add(new Option(entry[3], entry[3]));
        choice.selectedIndex = params.get(entry[1]) === (entry[1] === "clock" ? "12" : "both") ? 1 : 0;
        controls.appendChild(choice);
        window.control(entry[0], choice.value);
    });
    var weather = document.createElement("select");
    weather.setAttribute("aria-label", "Tempo simulado");
    weather.setAttribute("data-send", "app.weather.current");
    [["Indisponível", ""], ["Sol", "clear"], ["Noite limpa", "clear_night"], ["Nublado", "cloud"], ["Neblina", "fog"],
        ["Chuva", "rain"], ["Tempestade", "storm"]].forEach(function (sky) { weather.add(new Option("Tempo: " + sky[0], sky[1])); });
    weather.value = params.get("weather") || "";
    if (weather.selectedIndex < 0) weather.value = "";
    controls.appendChild(weather);
    window.onDataChanged("app.weather.current", weather.value);
    var odometer = document.createElement("label");
    odometer.innerHTML = '<input type="checkbox"> Hodômetro';
    var toggle = odometer.firstChild;
    toggle.checked = params.get("odo") !== "0";
    function showOdometer(event) {
        if (event) event.stopPropagation();
        window.control("vectorGTOdometer", toggle.checked);
    }
    select.parentNode.appendChild(odometer);
    toggle.addEventListener("input", showOdometer);
    showOdometer();
    var facets = document.createElement("label");
    facets.innerHTML = '<input type="checkbox"> Animação da potência';
    facets.firstChild.checked = params.get("facets") !== "0";
    function showFacets(event) {
        if (event) event.stopPropagation();
        window.control("vectorGTPowerAnimation", facets.firstChild.checked ? "Ligada" : "Desligada");
    }
    select.parentNode.appendChild(facets);
    facets.firstChild.addEventListener("input", showFacets);
    showFacets();
    var mode = params.get("mode");
    select.value = mode === "eco" ? "2" : mode === "normal" ? "0" : "1";
    window.onDataChanged("car.drive_setting.drive_mode", Number(select.value));
    var profile = panel.querySelector("[data-color]");
    function change() { window.control("vectorGTProfile", profile.value); }
    profile.addEventListener("input", change);
    change();
    window.addEventListener("g20-cleanup", function () {
        alertColor.removeEventListener("input", previewColor);
        palette.remove();
        profile.removeEventListener("input", change);
        toggle.removeEventListener("input", showOdometer);
    }, { once: true });
})();

// Use the same preference path as the theme configuration panel.
(function () {
    "use strict";
    var controls = document.querySelector('.g20-demo-panel [aria-label="Modo de condução"]');
    if (!controls) return;
    var menu = document.createElement("select");
    menu.setAttribute("aria-label", "Fundo VectorGT");
    var query = new URLSearchParams(location.search).get("fundo");
    window.G20Colors.WALLPAPERS.forEach(function (name) {
        menu.add(new Option(name, name));
        if (name.toLowerCase() === query) menu.value = name;
    });
    controls.parentNode.appendChild(menu);
    function change(event) {
        if (event) event.stopPropagation();
        window.control("vectorGTWallpaper", menu.value);
    }
    var root = document.getElementById("g20");
    function sync() {
        menu.value = root.getAttribute("data-wall");
        var image = window.G20Colors.backgroundFile(menu.value, root.getAttribute("data-look"));
        image = ideaWall && ideaWall(root.getAttribute("data-look")) || image;
        document.querySelectorAll(".g20-demo-back,.g20-demo-mask").forEach(function (el) {
            el.style.backgroundImage = 'url("' + image + '")';
        });
        controls.parentNode.closest(".g20-demo-panel").querySelector("[data-color]").value = root.getAttribute("data-color");
    }
    // Preview only: four places for the strong red (Sport) and green (Eco), to choose from (2026-12-26).
    var idea = document.createElement("div"), ideaStyle = document.createElement("style"), ideaWall = null;
    idea.innerHTML = "<b>Cores</b>";
    [["", "Atual"], ["1", "1 · Mostradores"], ["2", "2 · Barras"], ["3", "3 · Horizonte"], ["4", "4 · Fundo forte"]]
        .forEach(function (o) {
            var button = document.createElement("button");
            button.type = "button";
            button.style.whiteSpace = "nowrap";
            button.textContent = o[1];
            button.addEventListener("click", function () { paintIdea(o[0]); });
            idea.appendChild(button);
        });
    document.head.appendChild(ideaStyle);
    controls.parentNode.parentNode.insertBefore(idea, controls.parentNode);
    controls.parentNode.style.cssText = "flex-wrap:wrap;row-gap:12px";   // the row was wider than the page
    function paintIdea(n) {
        [].forEach.call(idea.querySelectorAll("button"), function (button, i) {
            button.style.borderColor = button.style.color = i === Number(n) ? "#7fd4ff" : "";
        });
        var folder = "../../../dev/vectorgt-cores/", css = "";
        [["SPORT", "sport", ["#ff2a17", "#ff7a5c", "#a80d04"], ["#240504", "#9c120b", "#ee2a1b", "#ff9d85"]],
         ["ECO", "eco", ["#16dd74", "#93ffbd", "#047a3b"], ["#03231a", "#0a7a45", "#19d873", "#a9ffca"]]].forEach(function (c) {
            var at = '#g20[data-look="' + c[0] + '"][data-look][data-idea="' + n + '"]', strong = c[2], glass = c[3];
            var bars = n === "2" ? glass : ["#0d0f12", "#22262c", "#3a4048", "#87919b"];
            var dial = n === "1" || n === "3" ? strong : ["#c9d3de", "#ffffff", "#5d6875"];
            var wall = { 1: "grafite", 2: "grafite", 3: "pe-" + c[1], 4: "forte-" + c[1] }[n];
            css += at + "," + at + ".high-draw," + at + ".extreme-draw," + at + ".efficient{--glass-shadow:" + bars[0] + ";--glass-mid:" + bars[1] + ";--glass-hot:" + bars[2] +
                ";--glass-gold:" + bars[3] + ";--glass-foot:" + (n === "3" ? strong[0] : bars[3]) + ";--wall-base:#000;--wall-blend:normal;--wall-image:url(" +
                new URL(folder + wall + ".webp", location.href) + ");--g20-primary:" + strong[0] + "!important;--g20-light:" + strong[1] + "!important;--g20-deep:" + strong[2] + "!important}" +
                at + " #glass stop{stop-color:#121519}" + at + " #glass stop:nth-child(even){stop-color:#2b3037}" +
                at + " #backing stop," + at + " #prism stop{stop-color:#171a1f}" + at + " #backing stop:nth-child(3){stop-color:#090a0c}" +
                at + " .track{fill:#0f1114}" + at + " .meter{fill:#191c21}" +
                at + " .side-gauge," + at + " .power .side-gauge{color:" + (dial === strong ? strong[1] : dial[0]) + "}" +
                at + " .level," + at + " .power .level{fill:" + dial[0] + "}" +
                at + " .foot-glint{opacity:" + (n === "2" ? .45 : 0) + "}" + at + " .g20-fade::after{content:none!important}";
        });
        ideaStyle.textContent = n ? css : "";
        root.setAttribute("data-idea", n);
        ideaWall = n ? function (look) {
            var eco = look === "ECO", sport = look === "SPORT";
            return !eco && !sport ? null : folder + (n < 3 ? "grafite" : (n === "3" ? "pe-" : "forte-") + (eco ? "eco" : "sport")) + ".webp";
        } : null;
        sync();
    }
    paintIdea("");
    var observer = new MutationObserver(sync);
    observer.observe(root, { attributes: true, attributeFilter: ["data-wall", "data-color", "data-look"] });
    menu.addEventListener("input", change);
    change();
    sync();
    window.addEventListener("g20-cleanup",function () {
        observer.disconnect();
        menu.removeEventListener("input", change);
        menu.remove();
    },{once:true});
})();

// Media fixture and optional local playback exist only in the browser preview.
(function () {
    var query = new URLSearchParams(location.search);
    var panel = document.querySelector(".g20-demo-panel");
    if (!panel) return;
    var tracks = [
        {title: query.get("track") || "Night Drive", artist: query.get("artist") || "Impulse Demo", duration: 243000, position: 125000},
        {title: "Blue Hour", artist: "Impulse Demo", duration: 205000, position: 0},
        {title: "Afterglow", artist: "Impulse Demo", duration: 196000, position: 0}
    ];
    var input = document.createElement("input");
    input.type = "file";
    input.accept = "audio/*";
    input.multiple = true;
    input.setAttribute("aria-label", "Músicas locais");
    var label = document.createElement("label");
    label.append("Mídia local ", input);
    panel.firstElementChild.appendChild(label);
    var audio = new Audio(), url = "", index = 0, files = [], playing = true;
    var last = {}, covers = [];
    function demoCover(trackIndex) {
        if (covers[trackIndex]) return covers[trackIndex];
        var tile = document.createElement("canvas");
        tile.width = tile.height = 96;
        var ctx = tile.getContext("2d");
        var tint = ["#3ea5ff", "#e56d39", "#8e6ef0"][trackIndex % 3];
        var sky = ctx.createLinearGradient(0, 96, 80, 0);
        sky.addColorStop(0, "#0b142a");
        sky.addColorStop(1, tint);
        ctx.fillStyle = sky;
        ctx.fillRect(0, 0, 96, 96);
        ctx.strokeStyle = "#e3efff";
        ctx.globalAlpha = .58;
        for (var i = 0; i < 7; i++) {
            ctx.beginPath();
            ctx.moveTo(0, 40 + i * 8);
            ctx.lineTo(46, 32 + i * 8);
            ctx.lineTo(96, 51 + i * 8);
            ctx.stroke();
        }
        return covers[trackIndex] = tile.toDataURL("image/jpeg", .8).split(",")[1];
    }
    function publish() {
        var track = tracks[index];
        var sample = {
            title: track.title, artist: track.artist, artwork: url ? "" : demoCover(index), state: (url ? !audio.paused : playing) ? "playing" : "paused",
            duration: url ? Math.round((Number.isFinite(audio.duration) ? audio.duration : 0) * 1000) : track.duration,
            position: url ? Math.floor(audio.currentTime) * 1000 : track.position
        };
        Object.keys(sample).forEach(function (key) {
            if (last[key] === sample[key]) return;
            last[key] = sample[key];
            window.onDataChanged("app.media." + key, sample[key]);
        });
    }
    function load(autoplay) {
        if (url) URL.revokeObjectURL(url);
        url = URL.createObjectURL(files[index]);
        audio.src = url;
        publish();
        if (autoplay) audio.play().catch(publish);
    }
    function selectFiles() {
        if (!input.files.length) return;
        files = Array.prototype.slice.call(input.files);
        tracks = files.map(function (file) {
            return {title: file.name.replace(/\.[^.]+$/, ""), artist: "Mídia local"};
        });
        index = 0;
        load(true);
    }
    var events = ["play", "pause", "loadedmetadata", "timeupdate", "ended"];
    events.forEach(function (event) { audio.addEventListener(event, publish); });
    input.addEventListener("change", selectFiles);
    if (query.get("media") === "demo" || query.get("track")) {
        publish();
        if (query.get("card") === "3" && !query.has("call")) {
            ["HOME", "UP", "ENTER"].forEach(window.onKeyEvent);
        }
    }
    window.addEventListener("g20-cleanup", function () {
        input.removeEventListener("change", selectFiles);
        events.forEach(function (event) { audio.removeEventListener(event, publish); });
        audio.pause();
        audio.removeAttribute("src");
        if (url) URL.revokeObjectURL(url);
    }, {once:true});
})();

// Browser-only call samples. The vehicle remains responsible for card changes.
(function () {
    var panel = document.querySelector(".g20-demo-panel");
    if (!panel) return;
    var picker = document.createElement("select");
    picker.setAttribute("aria-label", "Chamada simulada");
    var samplePhoto = "", request = 0;
    var file = document.createElement("input");
    file.type = "file";
    file.accept = "image/jpeg,image/png,image/webp";
    file.setAttribute("aria-label", "Foto da chamada");
    file.style.width = "180px";
    function selectPhoto(event) {
        if (event) event.stopPropagation();
        var id = ++request, source = file.files[0];
        samplePhoto = "";
        if (!source) return preview();
        var url = URL.createObjectURL(source), image = new Image();
        image.onload = image.onerror = function () {
            URL.revokeObjectURL(url);
            if (request !== id) return;
            if (image.naturalWidth) {
                var canvas = document.createElement("canvas");
                canvas.width = canvas.height = 96;
                var size = Math.min(image.naturalWidth, image.naturalHeight);
                canvas.getContext("2d").drawImage(image, (image.naturalWidth-size)/2,
                    (image.naturalHeight-size)/2, size, size, 0, 0, 96, 96);
                samplePhoto = canvas.toDataURL("image/jpeg", .8).split(",")[1];
                if (picker.value === "idle") picker.value = "active";
            }
            preview();
        };
        image.src = url;
    }
    picker.add(new Option("Sem chamada", "idle"));
    picker.add(new Option("Recebendo chamada", "ringing"));
    picker.add(new Option("Chamando", "dialling"));
    picker.add(new Option("Em chamada", "active"));
    function preview(event) {
        if (event) event.stopPropagation();
        var state = picker.value;
        window.onDataChanged("app.phone.caller_name", state === "idle" ? "" : "Ana Costa");
        window.onDataChanged("app.phone.caller_number", state === "idle" ? "" : "+55 11 90000-0000");
        window.onDataChanged("app.phone.call_duration", state === "active" ? "83" : "");
        window.onDataChanged("app.phone.caller_photo", state === "idle" ? "" : samplePhoto);
        window.onDataChanged("app.phone.can_hangup", state === "active" || state === "dialling");
        window.onDataChanged("app.phone.state", state === "dialling" ? "active" : state);
    }
    window.VectorServices.demoHangup = function () { picker.value = "idle"; preview(); };
    panel.firstElementChild.appendChild(picker);
    panel.firstElementChild.appendChild(document.createTextNode(" Foto "));
    panel.firstElementChild.appendChild(file);
    file.addEventListener("input", selectPhoto);
    picker.addEventListener("input", preview);
    var state = new URLSearchParams(location.search).get("call");
    if (state === "ringing" || state === "dialling" || state === "active") picker.value = state;
    preview();
    window.addEventListener("g20-cleanup", function () {
        delete window.VectorServices.demoHangup;
        request++;
        file.removeEventListener("input", selectPhoto);
        picker.removeEventListener("input", preview);
    }, {once:true});
})();
