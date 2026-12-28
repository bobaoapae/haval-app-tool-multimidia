// Keep the shared controller in charge of route, radar, lanes and ownership.
// Only replace known maneuver artwork. Unknown tokens and roundabouts retain
// the runtime's geometry, including the exit number and angle.
(function (shared) {
    "use strict";
    var create = shared.createTbtCard;
    var paths = {
        STRAIGHT: "M34 72V29L14 37L40 3L66 37L46 29V67Z",
        TURN: "M12 72V38L28 22H49L41 6L77 28L41 50L49 34H33L24 43V67Z",
        SLIGHT: "M15 72V43L45 13L30 10L72 4L65 46L59 21L27 49V67Z",
        KEEP: "M19 72V48L35 20L20 22L55 3L59 42L46 25L31 52V67Z",
        SHARP: "M8 72V25L24 9H42L61 28L71 14L73 56L31 54L52 37L36 21H29L20 30V67Z",
        U_TURN: "M9 72V23L25 7H47L63 23V42L78 35L57 70L36 35L51 42V28L42 19H30L21 28V67Z",
        OFF_RAMP: "M18 72V44L40 14L24 12L65 3L64 44L51 20L30 48V67Z"
    };
    function arrow(turn) {
        var key = turn.replace(/_(LEFT|RIGHT)$/, "");
        if (!Object.prototype.hasOwnProperty.call(paths, key)) return "";
        var left = /_LEFT$/.test(turn) || turn === "U_TURN";
        var branch = key === "OFF_RAMP" || key === "KEEP"
            ? '<path fill="#637887" d="M20 46L6 18L14 15L26 36Z"/>' : "";
        return '<svg class="vector-turn" aria-hidden="true" viewBox="0 0 80 80"><g'
            + (left ? ' transform="translate(80 0) scale(-1 1)"' : '') + '>'
            + branch + '<path fill="currentColor" d="' + paths[key] + '"/></g></svg>';
    }
    shared.createTbtCard = function () {
        var card = create(), node = card.element;
        var glyph = node.querySelector(".dashboard-tbt-glyph");
        var maneuver = node.querySelector(".dashboard-tbt-maneuver");
        var remaining = node.querySelector(".dashboard-tbt-remaining");
        var turn = "", artwork = "";
        var icons = {
            dist: "M7 5H15Q21 5 21 11T15 17H9 M7 5a2 2 0 1 1-4 0a2 2 0 1 1 4 0 M9 17a3 3 0 1 1-6 0a3 3 0 1 1 6 0",
            eta: "M12 5a8 8 0 1 1 0 16a8 8 0 1 1 0-16 M9 2h6 M12 2v3 M12 13l4-4 M18 7l2-2",
            arrival: "M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18 M12 7v5l4 2"
        };
        Object.keys(icons).forEach(function (name) {
            node.querySelector(".is-" + name).insertAdjacentHTML("afterbegin",
                '<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="' + icons[name] + '"/></svg>');
        });
        function draw() {
            if (node.style.display === "none") return;
            if (node.classList.contains("is-radar")) {
                // Radar may interrupt text-only directions.
                glyph.style.display = "";
                maneuver.classList.remove("is-text-only");
            } else if (artwork) {
                glyph.innerHTML = artwork;
            }
        }
        return {
            element: node,
            update: function (directions) {
                var next = String(directions && directions.turn || "").trim().toUpperCase();
                if (next !== turn) {
                    turn = next;
                    artwork = arrow(turn);
                }
                card.update(directions);
                var dist = node.querySelector(".is-dist .dashboard-tbt-metric-value");
                var time = node.querySelector(".is-eta .dashboard-tbt-metric-value");
                var arrival = node.querySelector(".is-arrival .dashboard-tbt-metric-value");
                var timed = directions && directions.remaining_s != null && directions.remaining_s !== "";
                node.classList.toggle("no-duration", !timed);
                if (directions && (directions.active === true || directions.active === "true")) {
                    if (Number(directions.remaining_m) < 100000 && dist.textContent.indexOf(".") >= 0) {
                        dist.textContent = dist.textContent.replace(".", ",");
                    }
                    // 27 px, and only as much smaller as a long trip needs: 386 px hold the three icons and 524 px / size characters.
                    var length = (dist.textContent + (timed ? time.textContent : "") + arrival.textContent).length;
                    remaining.style.fontSize = Math.max(20, Math.min(27, Math.floor(524 / Math.max(1, length)))) + "px";
                    window.VectorContent.summary(dist.textContent, timed ? time.textContent : "", arrival.textContent);
                }
                draw();
            },
            setRadar: function (value) {
                card.setRadar(value);
                draw();
            }
        };
    };
})(window.G20Shared);
