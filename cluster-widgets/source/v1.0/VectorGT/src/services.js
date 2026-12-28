// VectorGT-only adapter. Keep card selection and climate writes with the host and G20.
window.VectorServices = (function () {
    "use strict";
    var createMenu = window.G20Menu.create;
    var keys = ["state", "caller_name", "caller_number", "call_duration"].map(function (k) {
        return "app.phone." + k;
    });
    var optional = ["app.phone.caller_photo", "app.phone.can_hangup"];
    try {
        var available = JSON.parse(window.Android.getAvailableKeys());
        keys = keys.concat(optional.filter(function (key) { return available.indexOf(key) >= 0; }));
    } catch (ignored) {}
    var phone = {}, services = { keys: keys, hangupKey: "BACK_LONG" };
    window.G20Menu.create = function (options) {
        var lastTemperature;
        options.renderClimateTemperature = function (node, value) {
            if (value === lastTemperature) return;
            lastTemperature = value;
            if (!Number.isFinite(value) || value <= 16 || value >= 32) {
                node.textContent = !Number.isFinite(value) ? "--" : value <= 16 ? "LO" : "HI";
                return;
            }
            var parts = value.toFixed(1).split(".");
            var fraction = document.createElement("span");
            fraction.className = "vector-temperature-fraction";
            fraction.textContent = parts[1];
            node.textContent = parts[0] + ",";
            var scale = document.createElement("span");
            scale.className = "vector-temperature-unit";
            scale.textContent = "°C";   // the set point is always 16-32 Celsius
            node.append(fraction, scale);
        };
        var menu = createMenu(options), root = options.root;
        var panel = root.querySelector("#vector-services"), detail = panel.firstElementChild;
        var rows = panel.lastElementChild.children;
        var avatar = detail.querySelector(".caller-avatar"), photo = avatar.querySelector("img");
        var progress = detail.querySelector(".media-progress");
        var cover = detail.querySelector(".media-cover"), artwork = cover.querySelector("img");
        var lastArtwork = "", lastPhoto = "";
        artwork.onload = function () { artwork.hidden = !lastArtwork; };
        artwork.onerror = function () { artwork.hidden = true; };

        function showArtwork(value) {
            if (value === lastArtwork) return;
            lastArtwork = value;
            artwork.hidden = true;
            if (value.length <= 21848 && /^[/]9j[/][A-Za-z0-9+/]+=*$/.test(value)) {
                artwork.src = "data:image/jpeg;base64," + value;
            } else artwork.removeAttribute("src");
        }
        photo.onload = function () { photo.hidden = !lastPhoto; };
        photo.onerror = function () { photo.hidden = true; };
        function showPhoto() {
            var call = inCall();
            avatar.hidden = visibleService() !== 2 || (!enabled && !call);
            var next = !avatar.hidden && call ? phone.caller_photo || "" : "";
            if (next === lastPhoto) return;
            lastPhoto = next;
            photo.hidden = true;
            if (next && next.length <= 21848 && /^[/]9j[/][A-Za-z0-9+/]+=*$/.test(next)) {
                photo.src = "data:image/jpeg;base64," + next;
            } else photo.removeAttribute("src");
        }
        var memory = window.VectorMemory, names = ["ac", "media", "phone"];
        var current = names.indexOf(memory.read("vectorGTService", names)), enabled = false, editing = false, timer;
        var resume = null;
        var controlsFocused = true;
        function choose() {
            controlsFocused = true;
            finish(current);
        }
        function inCall() { return phone.state === "ringing" || phone.state === "active"; }
        function callOverlay() { return !enabled && inCall(); }
        // The car has no dialling state: a call without a duration has not been answered yet.
        function dialling() { return phone.state === "active" && !phone.call_duration; }
        function visibleService() { return callOverlay() ? 2 : enabled ? current : 0; }

        function line(index, value) {
            var node = detail.children[index];
            if (node.textContent !== value) node.textContent = value;
        }
        function canHangUp() {
            return enabled && current === 2 && !editing && !options.warning() &&
                !root.classList.contains("choosing") &&
                phone.state === "active" && phone.can_hangup === "true" && detail.offsetWidth > 0;
        }
        services.canHangUp = function (key) { return key === services.hangupKey && canHangUp(); };
        function renderDetail() {
            var shown = visibleService();
            var track = window.VectorContent.track, clock = window.VectorContent.clock;
            var duration = Number(track.duration);
            var timed = shown === 1 && track.title && Number.isFinite(duration) && duration > 0;
            progress.hidden = !timed;
            cover.hidden = shown !== 1;
            showArtwork(shown === 1 && track.title ? track.artwork || "" : "");
            detail.classList.toggle("hangup", shown === 2 && canHangUp());
            if (!shown) return;
            if (shown === 1) {
                var position = timed ? Math.min(duration, Math.max(0, Number(track.position) || 0)) : 0;
                if (timed) progress.firstElementChild.style.transform = "scaleX(" + position / duration + ")";
                line(0, track.state === "playing" ? "Reproduzindo" : track.state === "paused" ? "Em pausa" : "Mídia");
                line(1, track.title || "Sem faixa");
                line(2, track.title ? track.artist || track.album || "" : "");
                line(3, timed ? clock(position) + " / " + clock(duration) : "");
            } else {
                line(0, !inCall() ? "Telefone" : phone.state === "ringing" ? "Chamada recebida" : dialling() ? "Chamando..." : "Em chamada");
                line(1, inCall() ? phone.caller_name || phone.caller_number || "Sem identificação" : phone.state === "idle" ? "Sem chamada" : "Sem dados da MMI");
                line(2, inCall() && phone.caller_name ? phone.caller_number || "" : "");
                line(3, phone.state === "active" && phone.call_duration && isFinite(phone.call_duration) ?
                    clock(Number(phone.call_duration) * 1000) : "");
            }
            detail.classList.toggle("bare", !detail.children[2].textContent && !detail.children[3].textContent);
        }
        function paint() {
            var overlay = callOverlay(), shown = visibleService();
            panel.hidden = !enabled && !overlay;
            panel.classList.toggle("expanded", enabled && editing);
            root.classList.toggle("service-browsing", enabled && editing);
            root.classList.toggle("ac-unfocused", enabled && current === 0 && !controlsFocused);
            // Inside the climate controls the arrows belong to the focused value and Back leaves them.
            panel.classList.toggle("in-controls", enabled && current === 0 && controlsFocused);
            root.classList.toggle("service-info", shown !== 0 && !overlay);
            root.classList.toggle("service-call-overlay", overlay);
            detail.hidden = shown === 0;
            detail.classList.toggle("telephone", shown === 2);
            detail.classList.toggle("media", shown === 1);
            showPhoto();
            for (var i = 0; i < rows.length; i++) {
                rows[i].classList.toggle("selected", i === current);
            }
            renderDetail();
        }
        function finish(select) {
            clearTimeout(timer);
            current = select;
            editing = false;
            paint();
        }
        function browse(step) {
            if (step) {
                current = (current + step + rows.length) % rows.length;
                resume = null;
                memory.write("vectorGTService", names[current]);
            }
            editing = true;
            clearTimeout(timer);
            timer = setTimeout(function () { if (options.warning()) finish(current); else choose(); }, 2000);
            paint();
        }
        function takeCall() {
            if (resume === null) resume = current;
            finish(2);
        }
        services.mediaChanged = function () { if (current === 1) renderDetail(); };
        services.update = function (name, value) {
            if (keys.indexOf(name) < 0 && optional.indexOf(name) < 0) return false;
            var was = inCall();
            phone[name.slice(10)] = String(value == null ? "" : value).trim();
            if (!was && inCall()) {
                if (root.classList.contains("choosing")) menu.layoutKey("BACK");
                if (enabled) takeCall();
            }
            if (was && !inCall()) {
                phone = { state: phone.state };
                // Clear the previous caller even when the panel is off screen.
                if (current === 2) {
                    line(1, "");
                    line(2, "");
                    line(3, "");
                }
                if (resume !== null) finish(resume);
                resume = null;
            }
            if (was !== inCall()) paint();
            else if (visibleService() === 2) {
                showPhoto();
                renderDetail();
            }
            return true;
        };
        var sample = menu.sample;
        menu.sample = function () {
            sample();
            options.colors.syncHostWall();
        };
        var cardChanged = menu.onCardChanged, keyEvent = menu.onKeyEvent, cleanup = menu.cleanup;
        menu.onCardChanged = function (id) {
            cardChanged(id);
            var next = root.getAttribute("data-card-id") === "3";
            if (next === enabled) { paint(); return; }
            enabled = next;
            if (enabled && inCall()) takeCall();
            else {
                finish(resume === null ? current : resume);
                resume = null;
            }
        };
        menu.onKeyEvent = function (key) {
            if (!enabled || options.warning()) return keyEvent(key);
            var k = String(key).toUpperCase();
            if (root.classList.contains("choosing") && menu.layoutKey(k)) return;
            if (!editing && current === 0 && !root.classList.contains("choosing") && (k === "ENTER_LONG" || k === "BACK_LONG")) {
                keyEvent(key);
                return;
            }
            var hasControls = current === 0;
            if (!editing && hasControls) {
                if (k === "BACK" && controlsFocused) {
                    controlsFocused = false;
                    paint();
                    return;
                }
                if (!controlsFocused) {
                    if (k === "UP" || k === "DOWN") {
                        browse(k === "UP" ? 1 : -1);
                        return;
                    }
                    if (k === "ENTER") {
                        controlsFocused = true;
                        paint();
                        return;
                    }
                    if (["ENTER_LONG", "BACK_LONG", "UP_LONG", "DOWN_LONG"].indexOf(k) >= 0) return;
                }
            }
            if (!editing && k === "BACK" && menu.layoutKey(k)) return;
            if (services.demoHangup && services.canHangUp(k)) {
                services.demoHangup();
            } else if (k === "BACK" || k === "HOME") {
                if (editing) finish(current); else browse(0);
            } else if (editing || current !== 0) {
                if (k === "UP" || k === "DOWN") browse(k === "UP" ? 1 : -1);
                else if (k === "ENTER") {
                    if (editing) choose(); else browse(0);
                }
            } else keyEvent(key);
        };
        // The key symbols beside the page name leave five seconds after it settles; any key brings them back.
        var hintTimer = null;
        function showKeys() {
            clearTimeout(hintTimer);
            root.classList.remove("keys-idle");
            var moving = editing || root.querySelector("#g20-menu.is-paging");
            hintTimer = setTimeout(function () { root.classList.add("keys-idle"); }, moving ? 7000 : 5000);
        }
        ["onKeyEvent", "onCardChanged"].forEach(function (name) {
            var handle = menu[name];
            menu[name] = function (value) {
                handle(value);
                showKeys();
            };
        });
        menu.cleanup = function () {
            clearTimeout(timer);
            clearTimeout(hintTimer);
            root.classList.remove("keys-idle");
            enabled = false;
            root.classList.remove("service-browsing", "ac-unfocused", "service-info", "service-call-overlay");
            phone = {};
            showPhoto();
            panel.hidden = true;
            cleanup();
        };
        return menu;
    };
    return services;
})();
