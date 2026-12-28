// Demo only: g20-demo.js speaks of G20's colour setting. Never packaged.
(function () {
    "use strict";
    var control = window.control;
    window.control = function (key, value) { control(key === "g20Color" ? "rrLight" : key, value); };
    // The theme options without a button here: ?rrNotch=Ligado&rrRouteSpeed=Mostrar&rrDial=Hexágono
    var query = new URLSearchParams(window.location.search);
    window.addEventListener("load", function () {
        ["rrNotch", "rrRouteSpeed", "rrDial"].forEach(function (name) {
            if (query.has(name)) window.onDataChanged("app.preferences." + name, query.get(name));
        });
    });
})();
