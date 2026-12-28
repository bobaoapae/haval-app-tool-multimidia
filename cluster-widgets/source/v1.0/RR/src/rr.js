(function () {
    "use strict";

    // What RR adds to the shared runtime (../G20/src/g20.js, which owns data, projection and warnings):
    // the P R N D line, and the orb that makes room for the turn-by-turn. Over a map alone it stays in the middle.
    var root = document.getElementById("g20");
    var gear = document.getElementById("g20-gear"), letters = document.querySelectorAll("#c-gears b");
    var layout = "";

    function sync() {
        Array.prototype.forEach.call(letters, function (letter) { letter.classList.toggle("is-on", letter.textContent === gear.textContent); });
        var list = root.classList;
        var docked = list.contains("has-route");
        if (list.contains("is-docked") !== docked) list.toggle("is-docked", docked);
        var next = [docked, list.contains("card-native"), list.contains("is-warning"), list.contains("is-hexagon"), root.style.getPropertyValue("--c-deep")].join();    // a new colour or dial is painted too
        if (next === layout) return;
        layout = next;
        window.G20Gauges.current.layout();
    }

    var observer = new MutationObserver(sync);
    observer.observe(root, { attributes: true, attributeFilter: ["class", "style"] });
    observer.observe(gear, { childList: true, characterData: true, subtree: true });
    window.addEventListener("g20-cleanup", function () { observer.disconnect(); }, { once: true });
    sync();
})();
