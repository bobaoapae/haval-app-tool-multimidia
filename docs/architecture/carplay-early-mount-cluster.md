# CarPlay cluster map via an in-process helper (early-mount redesign)

Status: stage 1 loaded on the car (2026-11-30, no phone); **stage 2 written and verified off-process on
the car, not yet mounted in CarPlay**; stages 3-4 not started. Owner decision: replace the Frida cold
attach for the CarPlay cluster map with a helper that lives in the CarPlay host from process start, the same
shape as the Android Auto cluster patch.

## Why the current bridge cannot deliver the map

- **Timing.** The Frida cold attach must inject, arm and release within the patched service's 10 s
  `onCreate` gate. On loaded boots (load average 13–19) it reached READY on 2 of 7 boots (11-27). The
  OEM libs then load anywhere from 1.5 to 30 s after release, so the lease has to survive that too.
- **Advertisement.** Even when READY, the map failed at the native grant:
  - status 6 (`registrationUnavailable`), left over from a first attempt that was most likely 7
    (`publicationFailedPinned`).
  - The bridge adds its secondary display ("impulse-navigation-v1", type 111) only when Impulse
    grants a Surface, mid-session, after the phone has already read the display list.
  - Rafael's .153 build saw the same: READY plus a Surface grant, but zero frames.
- **A working implementation on this head unit** advertises an *alternate screen* when the session
  is set up, from a helper library that is in the CarPlay host from process start (static study of
  its public APK, nothing copied).

## OEM facts (car libs, `/vendor/app/TsCarPlayService/lib/arm64`, pulled 11-27)

- `libAirPlay_ts.so` exports the alternate-screen advertisement API, but nothing calls it:
  - `AirPlayInfoArrayAddAltScreenDisplay` (0x33d70)
  - `AirPlayInfoArrayAddAltScreenDisplayWithViewAreas` (0x344a8)
  - it also exports `AirPlayReceiverSessionShowUI`, `AirPlayReceiverSessionRequestUI` and
    `AirPlayReceiverSessionForceKeyFrame`.
- `libcarplaystack.so` builds the display list. It calls only the Main variants, both through PLT:
  - `AirPlayInfoArrayAddMainScreenDisplay`: JUMP_SLOT GOT 0x254e8
  - `AirPlayInfoArrayAddMainScreenDisplayWithViewAreas`: JUMP_SLOT GOT 0x254d8
  - It imports `AirPlayReceiverSessionHasFeatureAltScreen`, so the stack already knows the feature.
- `libAirPlay_ts.so` drives screen video through PLT imports that `libcarplaystack.so` implements (the
  `CarPlayScreenStream*` functions behind the `ScreenStream*_f` interface): `ScreenStreamCreate`,
  `ScreenStreamSetAVCC`, `ScreenStreamProcessData` and the rest.

So every hook this design needs is a **GOT slot rewrite** in an already-loaded OEM library. There is
no inline code patching and no Frida.

## Stage 2 findings (car libs, 2026-11-30)

- **The missing piece is `enabledFeatures`, not only the display list.** At SETUP the phone lists its
  features (viewAreas, enhancedSiri, altScreen, uiContext). libAirPlay_ts stores them per connection and
  answers with the receiver property `enabledFeatures`. libcarplaystack's handler
  (`_AirPlayHandleServerCopyProperty`) only ever returns `viewAreas`, so altScreen is negotiated
  (`gSupportsAltScreen`) and never enabled. No earlier attempt, including the Frida bridge, changed it.
- `/info` asks the same handler for `displays`; the OEM builds a new array on every call. The phone also
  posts `altScreenURLs` there (`AirPlayReceiverSessionCopyAltScreenURLs`).
- `AirPlayInfoArrayAddAltScreenDisplay(array*, uuid, fps, wPx, hPx, wMm, hMm, nightMode*, limitedUI*,
  limitedUIMask, initialURL)`. `ShowUI/RequestUI(session, uuid, url, completion, ctx)`,
  `ForceKeyFrame/StopUI(session, uuid, completion, ctx)`.
- libAirPlay_ts already runs one screen thread per stream and passes type and uuid to
  `ScreenStreamStart`. Every call reaches the OEM through `libcarplay_proxy_ts` and the table
  **`gVideoCallback`** (7 pointers, exported, writable .data of libcarplaystack). ProcessData's
  completion is always NULL.
- The OEM finalize calls the global `CarPlayScreenDeInit`, so a second stream must never reach the OEM
  callbacks: it would tear down the main picture.

## Components

1. **Native helper** `libimpulse_cp_cluster.so`. Inert unless
   `/data/local/tmp/impulse-carplay-cluster.enable` exists (it also holds the config). Two pointer swaps,
   after verifying that every target is the expected OEM symbol; otherwise CarPlay stays stock:
   - **Advertise.** libcarplaystack's GLOB_DAT slot of `_AirPlayHandleServerCopyProperty` (RELRO:
     mprotect, store, restore). The wrapper calls the OEM handler, appends the alternate display to
     `displays`, and adds `altScreen` to `enabledFeatures` (see the first run below).
   - **Capture.** The `gVideoCallback` entries. Type 111 streams stay in the helper; type 110 is
     forwarded. The OEM initialize is deferred from Create to Start, where the type is known.
   - **Control.** ShowUI with a map URL when the phone does not start the stream by itself; later
     ForceKeyFrame and night mode.
2. **Loader shim** `libcarplay_jni.so`: takes the OEM library's name in the mounted folder and depends on
   the unmodified OEM library, renamed `libcarplay_jni_oem.so`. ART's JNI lookups go through the shim's
   handle, which searches dependencies. It loads the helper from its constructor; a missing helper is
   ignored.
3. **Mount**: only TsCarPlayService's `lib/arm64` folder (stock copies + shim + renamed OEM + helper).
   - **No APK change**: no smali patch, no Regra 30 pin, no signature or mtime risk.
   - Stage 1's mounted APK was undone 3 min later: Android recreated Impulse's ForegroundService, whose
     CarPlayPatchManager auto-mount put b61f0e4d back and reloaded the host (11-30 19:22:53). The library
     folder survived, and with the shim the helper survives that reload too.
   - Early mount later, from `App.attachBaseContext` like `aa-cluster-mount-early.sh`.
4. **Impulse receiver** (stage 3). A local socket server receives AVCC and NAL units. A MediaCodec decoder
   renders them into the D3 slot (the CarPlay clean-map slot in `InstrumentProjector2`, same eligibility
   policy as today), mirroring `AaClusterVideoHost` for Android Auto. NavigationOwnership still decides
   the owner (first source wins). CarPlay and AA code stay isolated.
5. **Retire** the Frida cold-attach path for the map once this streams. CarPlayBridgeBootstrap then stays
   off; it remains in the tree until removal is agreed with Rafael and mumu.

## Staged plan (car validation at each step)

1. Helper skeleton plus loader. It logs that it loaded and which GOT slots it found, with no
   rewrites. Check that CarPlay works normally: UI, audio, HVAC/camera patches.
2. Advertise the alternate screen; log the phone's response, alt-stream Create/Start and AVCC. Needs
   an iPhone session.
3. Forward frames to Impulse; decode on D3; ShowUI and keyframe requests; ownership and eligibility.
4. Early mount (stage 2), then retire the bridge for the map.

## Stage 2 first run with an iPhone (car, 2026-11-30 20:06-20:14, parked): refused, fixed, not retested

Mounted through the shim: host healthy, hooks installed, APK untouched (b61f0e4d). With the phone, the
session looped every ~2.6 s: `enabledFeatures` (phone does **not** offer altScreen, `phone_alt=0`), then
`displays` with the alternate display added anyway (`always=1`), then the phone dropped. Removed with
`mount_test.sh off`.

- The order is proved: SETUP (`enabledFeatures`) first, then `/info` (`displays`). A display listed without
  the feature in the same session makes the phone drop and retry forever.
- A working implementation answers `enabledFeatures = [altScreen, viewAreas]` whatever the phone offered, and
  lists the display with view areas and a real UUID (static facts). Not yet proven for this phone.
- Fix: feature first, display only in that session (and within 10 s), UUID-format id, and a **ladder of four
  variants** (1920x720 with/without view areas, 1280x720 with/without). A variant is refused when no main
  screen starts after the display was listed, or after two sessions shorter than 15 s; after the last one
  nothing is advertised, so CarPlay is stock without a restart. It also logs the phone's `features` and
  `altScreenURLs` (read-only hook of libAirPlay_ts's plist parser slot).

## Stage 2 result (car, 2026-11-30 20:28, parked): the iPhone streams a clean map

Variant 0 (altScreen+viewAreas enabled, 1920x720 with one full view area, UUID id, initialURL
maps:/car/instrumentcluster/map) was accepted at once. The phone lists
features [uiContext, viewAreas, cornerMasks, focusTransfer] (no altScreen) and altScreenURLs map,
instructioncard and instrumentcluster. It opened stream 111 by itself, before 110, without ShowUI: H.264
High, 1920x720, up to 60 fps while moving and 6-20 fps / 150-1000 kbps parked. The recording decodes to
Apple Maps without any card. Main CarPlay worked on D0, TBT on the cluster. One session ended after 39 s
for an unknown reason and the next one kept streaming for 8+ minutes.

## Stage 3 (on the car 2026-11-30: the map draws on display 3)

Helper stage=3 forwards config and frames (`CarPlayClusterStreamProtocol`) over the abstract socket
`impulse_cp_cluster`, served by `CarPlayClusterVideoHost` (peer uid 1000 only); 'K' asks for a key frame.
`CarPlayClusterDecoder` draws into a TextureView above the native masks, window = Android Auto's. The
setting is its own pref (`carPlayClusterMap`, default on), no longer the Frida bridge's. Forwarding was
tested off-process on the car (mock stack): config, key-frame gating, stuck reader (193 ms once, then the
link is dropped), reconnect, stop. Not yet done: the mount at boot (stage 4).

First install (20:41): no picture. The phone repeats its avcC with every key frame, each one restarted the
decoder, and each restart asked for another key frame (about 10 per second). Fixed on both ends: only a
different setup is forwarded and restarts the decoder. Second install (20:51): live at 21:03:58, 3.3 s after
the session, with the TBT card and the theme over it; main CarPlay normal. The avcC level changes with load
(0x2a, 0x29, 0x28), each a decoder restart. Seen again with Waze on 12-20: 43 setups in a 14-minute trip, the map blank for
~1 s 29 times, in chains of 2-4 (each new decoder asks for a key frame, the next one came with another level).
Since 12-21 the decoder starts at level 0x2a or higher (`Config.decoderSps`), and a setup that differs only in the
SPS level, up to that, keeps it running (`Config.keepsDecoderOf`); any other change still restarts it. The
`carplay_cluster_video kind=config` event records `action` (start/restart/keep/same/invalid), profile,
constraints, level, SPS/PPS sizes and a hash, so a restart shows what changed. Not checked: driving, card changes, native card window, warnings,
handover with Android Auto, long sessions.

## Stage 2 verification so far (2026-11-30, on the car, separate process, not in CarPlay)

The helper against the real OEM libraries and a mock stack, 0 failures: displays 1->2 with the right
fields, the variant ladder and its shut-off, three alternate streams through the real CoreUtils and proxy
without touching the OEM, main stream forwarded exactly once, capture is valid Annex B. The shim: JNI
symbols resolve in the OEM library; flag off, helper missing and invalid config all leave stock pointers.
`scripts/carplay-cluster-helper/mount_test.sh on|off|status` is the manual mount with rollback.
Not yet done: CarPlay with a phone on this helper.

## Stage 1 result (car, 2026-11-30 19:20, parked, no phone)

Manual mount of the loader-patched service (sha256 93604ba6..., b61f0e4d + loader) and of a staged
lib/arm64 (12 stock libs + helper), stock mtime 1719888200 kept, stock APK sha256 03cc69d1... checked
first; `kill -TERM` of com.ts.carplay (6610 -> 29996), then the SystemUI/AppList refresh.

- Helper loaded (uid 1000). Both advertisement slots and HasFeatureAltScreen in libcarplaystack
  resolve to libAirPlay_ts at the offsets read offline.
- libAirPlay_ts stream slots: ScreenStreamCreate -> libCoreUtils_ts; Start, Stop, SetAVCC,
  ProcessData, SetWidthHeight -> libcarplay_proxy_ts. ScreenStreamFinalize is not imported.
- The four alternate-screen APIs resolve with dlsym. No crash, no tombstone, no Frida in the process.
- Every slot is inside GNU_RELRO and the libs are BIND_NOW: stage 2 must mprotect the page
  read-write, store the pointer, and restore read-only.
- **Never tested with a phone**: the host with the helper lived 19:20-19:22. The CarPlay session with TBT at
  ~19:28 ran on b61f0e4d without it (an earlier note wrongly counted it as validation).

## Latent issue found on the way: the current mount does not keep the stock mtime

CarPlayPatchManager bind-mounts TsCarPlayApp/Service APKs dated 2026-11-22 over files dated 2024-07-01.
If system_server restarts while mounted, PMS rescans and may reject the debug-signed APK of a shared
system uid ("Signature mismatch"), removing CarPlay until a reboot (documented by the working
implementation; not reproduced here). The integration step must `touch -r` the stock file first.

## Risks and open points

- Which alt-screen geometry, fps and features the phone accepts (`a confirmar`); start from the
  working implementation's constraints: fps 30/60, URL size limit, physical size required.
- Whether the alt display changes the main screen behaviour (a confirmar).
- The helper runs inside a system-uid process: crashes take CarPlay down. Keep it small, never throw
  across the C ABI, and keep everything behind the flag.
- Rebuilding the service APK needs apktool, which is not on this PC (Rafael's pinned 3.0.2 jar), or a
  small dex-level edit like the gate16 experiment.
- Regression contract (docs/carplay-cluster-regression-contract.md, Regra 30) pins the service MD5:
  every new APK needs the contract, `verify_regression_lock.py` and the bridge `SERVICE_MD5` updated.

## Stage 4 (written 2026-12-01, not on the car yet): the mount at boot

No early mount is needed. CarPlayPatchManager replaces the CarPlay host once per boot for its own patch;
`CarPlayClusterHelperManager` mounts the library folder right before that, so the new host loads the helper.
The libraries ship in `assets/carplay_cluster` (built by `scripts/carplay-cluster-helper/build.sh`, checked
against the sources by a unit test). `carplay-cluster-mount.sh` mounts only when the five OEM libraries have
the known sha256, and never restarts a process. Crash guard: three hosts in a row that die within 20 s with the
helper leave it off until the next boot. It is skipped while the Frida bridge is on (default now off).

Layout: the D3 map gets Android Auto's dark side fades and a safe area between them (520 px sides, 62 px
top and bottom). The main screen (D0) declares a safe area above Impulse's bottom bar (60 px) when the bar
setting is on: the phone keeps icons and cards above it; video size and touch do not change. The main safe
area is variant 0 of the ladder; variant 1 is the same without it. The phone's answer to it is not known yet.

### Stage 4 result (car, 2026-12-01)

Installed 19:23, rebooted 19:29: mounted at app start + 9 s, one host reload, helper in the new host, start
counter cleared. iPhone connected 19:40: variant 0 accepted at once, map live 5.3 s after the session, fades
and safe area as Android Auto's. Main screen: the phone keeps its UI above the safe line and draws black
below it, and switches its UI from 3x to 2x (smaller text). The CarPlay app's view on D0 is 1920x700 for a
1920x720 video (SurfaceFlinger), so the 60 px bar is 41 video lines; with 60 the picture ended at y=641.

## Stage 5: early mount at Impulse start (2026-12-06, de7eda1b)

Stage 4's "no early mount is needed" assumed Impulse started after the CarPlay host. Since d016fd5d Impulse
starts at system ready (~9 s, `EarlyStartListenerService`), before the CarPlay processes (~14–15 s), so
`CarPlayEarlyMount` now binds the staged APKs and this helper first, from a background thread after the
Android Auto mount (`assets/carplay_early/carplay-early-mount.sh`, root over local telnet).

- Only what `ensureMounted` verified for this Impulse build: it records a plan (lastUpdateTime + helper
  directory + version) after the staged APKs matched the bundled ones and were mounted. No plan, a stale
  plan, auto-mount off, or patches removed: the boot takes the stage 4 path.
- `CP_LATE` (a CarPlay process already up): nothing is touched. `CP_RACE` (one started while binding):
  `ensureMounted` reloads the host as before. `CP_EARLY`: `ensureMounted` finds everything mounted
  (`CPCL_ALREADY`), so there is no host reload and no SystemUI/AppList refresh (Regra 43).
- Traces: `carplay_early_mount` (result, start/end ms) in cluster-diagnostics; root log
  `/data/local/tmp/carplay-early.log`.

Car: cold boot 11:29 — `CP_EARLY CPCL_MOUNTED` at 11.46 s, CarPlay processes 13.84/14.93 s, helper in the
first host, APK MD5s = contract pins, NavigationBar present. Owner's restart 13:53 with iPhone — CP_EARLY at
13.6 s, original hosts kept for the whole drive, D3 map live 7 s after the session (13:54:27, 359 frames) and
again after an AA↔CarPlay switch.

## Map for apps without route guidance (2026-12-12, proven with Waze)

The D3 map needed route guidance (`navigating`). Waze has sent none on our car (see "Waze turn data" below): with an active route on D0 (car 12-12 19:21)
the only callback was state 0, "no route", while the phone kept sending the type 111 stream at ~28 fps.

`CarPlayNavigationMonitor` now also registers an `ICarPlayServiceCallback` on the same OEM service
(`addCarPlayServiceCallback`, transaction 1; `onAppStatesChanged(appState, entity, speechMode)` is callback 4)
and reads app state 1, navigation: entity 1 = the phone, 0 = nobody, 2 = the car. `CarPlayMapDemandPolicy`
opens the map on guidance **or** that state, with every other gate unchanged. HUD, TBT card, theme key and
`NavigationOwnership` still follow guidance only: there is no street or arrow to show.

- The OEM service reports changes only, nothing on registering; it resets the state when the session ends. If
  Impulse starts in the middle of a trip, the map of such an app waits for the next change (restart the route).
- Trace: `carplay_phone_navigating` (active, reason, guidance) in cluster-diagnostics.
- Car, 12-12 19:38, in P: new Waze route, `carplay_phone_navigating active=true guidance=false` at 19:38:17.255,
  map live at 19:38:18.079 (0.8 s). The stream is Waze's own map (its route line and next-street label), on D3
  and in Impulse Home's map widget.
- End of the Waze route, 19:43:45: state back to entity 0, map closed at 19:43:50 (the 5 s debounce).
- Still to confirm: that the map closes when an Apple/Google Maps route ends.
- Full layout, tried by hand 12-12 19:52: with `url=maps:/car/instrumentcluster` the stream also carries Waze's own
  turn card (arrow + distance), as a picture only. Not built; the owner does not want picture reading for now.
  Retried 12-15 00:13-00:17 (parked, same Waze route, recorded): no turn pill on the full-layout map, neither with
  the separate card display on (7 s) nor off (77 s). The card stream (`instructioncard`) carries only the picture:
  SPS, PPS, IDR and P slices, no SEI; arrow, distance, "em seguida" and next arrow, nothing else.

## Waze turn data: open investigation (2026-12-12/13)

A photo from another owner (iPhone, route said to be in Waze, Impulse disabled) shows an arrow, distance and street
on the factory cluster. With Impulse enabled again the arrows were gone. Our car has received no Waze turn data.

OEM code read: `TsCarPlayService` asks the iPhone for guidance (iAP2 0x5200) only when its **first** guidance listener
registers, and stops when the **last** one leaves. `NavigationProxy` (OEM app) registers on app state 1 / entity 1, at
route start. Impulse registered at connect, so the OEM request at route start did nothing, and Impulse's own
stop/start did nothing while the OEM app was registered.

`CarPlayGuidanceRequest` now follows the OEM timing: register when an app starts navigating, leave when it stops.
A fresh connection registers for 3 s first, because the service does not report a trip that is already running.
Trace: `carplay_guidance_trace kind=request action=REGISTER|UNREGISTER`.

Car results, all in P unless noted:

| Test | Result |
|---|---|
| 1. 12-12, Waze, request at route start (20:17:19), cluster display on | nothing in over a minute |
| 2. 12-12, Waze, `advertise=0`, new iPhone session (20:20:33) | nothing by 20:21:29, with a turn shown on D0 |
| 3. 12-13, Waze, normal Impulse (19:27:57) | nothing in over two minutes |
| 4. 12-13, Waze, **factory CarPlay files** (bind mounts off, no helper), new route (19:35:25) | nothing in almost two minutes |
| 5. 12-13, Google Maps, factory files, nothing navigating before (19:40:28) | route data 0.03 s after the request |
| 6. 12-13, Google Maps, normal Impulse, nothing navigating before (19:43:39) | route data at once; at 19:48:39 full data (left, 1800 m, road name), `carplay_navigation active=true` |
| 7. 12-14, Waze, **Modo Concessionaria** (head unit restarted, no CarPlay mounts), new route (09:32:19) | nothing in 27 s; no arrows on the factory cluster, with "left 10 m" shown on D0 |

So requesting at route start works (5, 6), and Waze on this iPhone sends no guidance with or without Impulse's
CarPlay files (3, 4, 7). In tests 4 and 7 Impulse itself was still running and registered as a guidance listener
(`CarPlayNavigationMonitor` is started ungated, in that mode too).

While parked, Maps sends manoeuvre 11 (start of route) without distance or road; the card and HUD stay off until a
real turn arrives. That is normal.

Still open: Waze while driving; Impulse not running at all; iOS and Waze versions on both phones; whether the other
owner's route really was in Waze (Waze and Google Maps can both have a route running at the same time, and then the
Maps turns arrive while Waze is on screen).

**Turn card without turn data (proven by hand 12-14 09:44, parked; not built):** with
`url=maps:/car/instrumentcluster/instructioncard` the phone streams only Waze's turn card: white arrow and distance
("U-turn, 50 m") on plain black, no map, 1920x720, live 0.3 s after the stream started. In the D3 capture the card was
about x 580-760, y 330-390. Guidance callbacks stayed silent as before. The map page was put back at 09:45 and checked
at 09:46 (Waze map live on D3). It is a picture: no arrow/distance/street values for the themes.

### Map and turn card together (2026-12-14: both streams proven on the car; live iPhone test passed 12-14 23:43, sizes adjusted 12-15)

The iPhone accepts **two** alternate displays in one session (car 09:55, parked): 1920x720 `instrumentcluster/map` and
640x240 `instrumentcluster/instructioncard` (98x37 mm). Both streams (type 111, told apart by uuid) opened by
themselves before the main screen. The card's stream sent 12 frames (2 KB) and then nothing until it changes; the map
was unaffected. With 960x360 in the same mm the phone drew the card at the same pixel size (arrow ~55 px), so a bigger
display gives no sharper card.

- Helper (`impulse_cp_cluster.c`): `card=1` lists the second display; stream, socket (`impulse_cp_card`), key frames and
  capture are per display (`struct channel`). If the phone refuses the session, the card is dropped first and the map's
  variant is tried again; a bad card config never costs the map.
- `CarPlayTurnCard`: own link and decoder (no Surface; newest frame only, at most 5 per second), runs only while
  `CarPlayTurnCardPolicy` wants it: session, phone navigating, CarPlay owns navigation, and **no guidance data**
  (`CarPlayNavigationMonitor.guidanceSeen`) after 2 s. Google/Apple Maps keep the normal card.
- Frames since the last key frame are kept (`frames`) and the decoder reads them at its own pace. The first version
  dropped a frame when the decoder was not ready within 30 ms: at 40 ms between frames the card stayed blank (replay,
  12-14 18:00). It asks for a key frame only when it has none, or after 300 frames without one.
- Layout only, nothing read: the phone spreads the card over 640 px (arrow and distance on top; "em seguida" and the
  next arrow ~400 px apart below). The cluster gets `CarPlayTurnCardPolicy.compact` (holes of 48+ px closed to 32, line
  gap at most 16); the HUD gets `stacked` (arrow over distance, then the second line with its hole closed to 12).
  Owner 12-14/15: full-width card too big for its content; HUD too small (~17 px), then too big at 1.17x.
- The HUD picture (`HudOverlayController.onPicture`) goes where the arrow and distance go, clear of the arcs,
  multiplied by the HUD text colour. Each piece (arrow, distance, a street under it, the "em seguida" line) is sized
  on its own (`HudOverlayModel.picturePieces`): the arrow sets the size (at most 0.8x and 128 px wide), the others get
  that size when they fit, else less, and are left out below 0.5x or when the column is full. So a long street name
  never shrinks the arrow and distance (owner 12-18). Cluster card: up to 640 px wide at the same scale. Guidance data, a
  radar alert, the HUD's navigation switch and the Original layout hide it. "Show the turn from X m" cannot apply: the
  distance is inside the picture.
- The picture is trimmed to what is drawn, black becomes transparent, and goes as an inline PNG (~3.5 KB) to the host
  card (`setPicture`, tbt-host-card.md section 13) when it really changed. Nothing is read from the picture.
- Trace: `carplay_turn_card` (config, decoder_start, picture, shown, hidden, decoder_failed).

Proven on the car without the iPhone (12-14 18:00-18:25): the captured 640x240 stream, sent through the real socket to
this code in a separate process (app_process, uid 1000, hardware decoder), at 5, 33, 40 and 200 ms between frames: the
last picture came out 13-150 ms after its frame, with one key frame request, and was drawn by the HUD renderer.

Not verified: the installed app with a live iPhone (demand policy, both screens at once); whether the phone answers a
key frame request for a card that does not change; while driving, with lanes or a street name; a main screen restart
(leaving and reopening CarPlay); other iPhones; the card on the real HUD glass.

In "Modo Concessionaria" on 12-14, Google Maps also showed nothing on the factory cluster while parked; it had sent
only manoeuvre 11 without distance (09:34:13), so this says nothing about a moving car.

## D0 black with a live session: the OEM decoder stuck (car 12-12, cause unknown)

`com.ts.carplay` logged `AMediaCodec_dequeueInputBuffer invalid bufidx-1` without stopping, the CarPlay
SurfaceView had a 1x1 buffer and `media.codec` used ~100% CPU. Reopening CarPlay seven times and a new
session did not help (the OEM library reuses the codec). Recovery used: root `kill -TERM` of `com.ts.carplay`,
then of `com.ts.carplay.app` (it kept the dead binder, `DeadObjectException`), then reconnect the iPhone by
hand. SystemUI and AppList were not touched. A few of those log lines after an attach are normal.
