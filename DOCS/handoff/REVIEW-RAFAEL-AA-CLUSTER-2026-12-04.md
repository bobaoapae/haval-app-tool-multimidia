## Review: CarPlay route map request (#27) and the AA cluster fixes on `merge/v10-into-dashcam`

Reviewed against netseek v10 at `34b5a8bf` (2026-12-04, late evening).

### #27: CarPlay route asks for the cluster map (924ed010)
Looks good to merge.
- `shouldRequestForRoute` respects any explicit theme answer, and only answers given while CarPlay is linked count. A theme's "no" from before the phone connects no longer blocks the trip's map.
- `themeAnswered` resets with `clusterRequested` when the link drops, so a reconnect asks again after 10 s. That matches the Android Auto route watchdog.
- Not tested on the car yet (CarPlay with a route on a theme that never asks).

### Android Auto cluster fixes on `merge/v10-into-dashcam`
Worth bringing to v10:
- 09983ba1 and a63752ed: request the map for an active route when the theme never asked, plus a watchdog that keeps it up. On 2026-12-04 at 21:39 a route ran 9 minutes before the cluster map appeared (21:48); this would likely have covered it.
- a85e194a: recovery after decoder failures that used to stick.
- 5f404359: a new output after the Android Auto Service restarts.
- fa6cdf78: hand the cluster map back before an Impulse update.
- d6d33b98: CLUSTER queue 16 → 60 frames, 8 → 24 MB.

The bundled AA Service has one source on each side:
- v10 ships md5 `2a057066` (codec-slot fix 8cca7fb8, car-verified: Impulse killed mid-stream, map back in 6 s).
- This branch ships `7f1aabdf` (d606c669, the same slot fix, plus the larger queue).
- Both slot fixes do the same thing. When this lands on v10, keep the branch's Service and its source. It is a superset, apart from v10's extra logging: v10 logs a `stop()` failure with `Log.w`, and a release failure that keeps the slot quarantined with `Log.e`, both in `ClusterIntegration`/`ClusterAvcDecoder`. Worth keeping those two log lines in the rebuilt Service.
- Rebuild once from the merged source, and check with baksmali that only the intended classes changed.

Already settled:
- 05080443 (SurfaceView map path off because of GL 0x502) is undone by the merge e07c6882, which takes the shared fix (1b8bb184 / 7ce3ab84) and turns the SurfaceView path back on. Since that fix, the GPU path has worked on the car for both Android Auto and CarPlay.

Needs proof on the car before v10:
- 43cc2d60: when the boot mount runs late, it restarts an Android Auto process younger than 45 s (`kill`, SIGTERM, not force-stop, which is good).
- Restarting Android Auto mid-uptime has lost the phone credentials before on this car. Our working theory is that vehicle info (model and year) is pushed to Android Auto at runtime, and a fresh process can miss it.
- A process that is 45 s old may already have received that push, so a restart could wipe it.
- Suggested check: force a late mount, then confirm a full phone session (D0 video, D3 map, Assistant) on the restarted instance across a few boots. Fall back to `MOUNT_LATE` (no map that trip) if it ever fails.

New on v10 since your merge, not on this branch yet:
- d693a3c4: when the first D3 projector create fails at cold boot (WebView before user unlock, most boots), the failed instance now cleans itself up. Before, its watchdog logged `webview_watchdog_reload` every 15 s for the whole trip (436 on one drive).
- It does not overlap your `InstrumentProjector2` hunks, so it should merge cleanly.

### Still open (not covered by either side)
- On 2026-12-04 the Android Auto map on the main screen (D0) was lost a few times during a trip. No durable trace records D0 video, and no AA crash or ANR was recorded in dropbox, so it can't be diagnosed yet.
- A D3 map gap at 20:20–20:28 during a route on a clean boot is unexplained.
