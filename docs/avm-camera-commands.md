# 360° camera (AVM) commands on this head unit

> **Used by Impulse since 2026-12-12:** `CameraViewSelector` + root helper `CameraViewTool` (package
> `managers`) apply a view only when the wheel button ("Abrir a camera sem interrupções" → pop-up with the
> views; per button `steeringAvmView_b<1|2>_<short|double|long>`) opens the 360° screen. When the car opens it by
> itself, the car's view is kept (owner, 2026-12-13; the general "Vista da câmera 360° ao abrir" setting of
> 2026-12-12 was removed). Never in R; side-by-side is released (soft switch 0) when the screen closes or the car
> goes into R. Events: cluster-diagnostics `camera_view`.
> Since 2026-12-19 R or a closed screen also cancels a request already running: the app creates
> `files/camera-view-cancel` (device-protected storage) and the helper checks it before every write. The single
> repeat (~1.6 s) is also skipped if the view changed by itself. Log: `cancelled`, `canCancel`. Not yet tried on the car.

Last checked 2026-12-11 on the owner's car (H6, head unit `msmnile_gvmq_for_arm64`). Each command
below says whether it was **tested on the car**, only **seen in code**, or **read only**. Nothing in
this note is used by the app yet.

## Background in one paragraph

The camera picture and the 360° screen are drawn by the camera ECU (HAP) and the hypervisor host,
not by Android. Android gets the finished screen as qcarcam input 4 (1760x720, the only input
`qcarcam_query_inputs` lists, re-checked 2026-12-11) and talks to the HAP through vehicle signals.
Another app on this head unit showed (in a video, unreleased) a bottom-bar button that selects one camera view, and a
4-tile mosaic built by switching views every ~200 ms. So a fast view-select path exists; this note
lists the candidates.

## How to reach each layer (root)

| Layer | Access | Notes |
|---|---|---|
| Beantech vehicle control (`sys.*`, `car.*` keys) | `service call com.beantechs.intelligentvehiclecontrol 1 s16 cmd.common.request.set s16 <key> s16 <value>` (set), `... 2 s16 <key>` (get) | Shell uid refused; root works. `get` reads a cache that only fills for subscribed keys. |
| Vehicle HAL properties (CAN signals) | app_process tool through `car_service` → `getCarService("property")` → `ICarProperty.getProperty/setProperty` | Root passes the permission check. Prototype: `AvmView` (scratch, not in repo yet): `state`, `watch <s>`, `sel <0-11,15>`. |
| Property list with current values | `lshal debug android.hardware.automotive.vehicle@2.0::IVehicle/default` | Bosch VHAL; prints every property, access mode and value. `--get/--set` arguments are ignored. |
| Host bridge `tsh.reg` | `/system/bin/tshregserver` + `libtshregservice.so`, `RegService::ExecCmd(int type,int data)`, `SetConfig`, `GetConfig` | Not called yet. Command names below come from its log strings. |
| Camera frames | qcarcam input 4 (`libais_client.so` direct, or `qcarcam_test`) | Impulse's `:camera` service holds it when the cluster camera is on; two clients at once untested. |
| Cluster picture | `screencap -d 4 -p <file>` | Shows Impulse's D3 including its camera rect: usable as evidence without a second qcarcam client. |

## View selection

| Command | Id (dec / hex) | Values | Status |
|---|---|---|---|
| `HUT6_SGL_VIEW_SEL` (single view select) | 557854845 / 0x2140307d | 0..11, 15 (GWM enum) | Read_Write, AVAILABLE, value 0. **Works with the 360° screen open: 1 front, 2 rear, 3/4 sides** (results below). With the screen closed it has no effect. |
| `HAP_FD2_SIGVIEWINDCN` (single view indication, readback) | 557863861 | 0..27, 62, 63 | Read, AVAILABLE, 0 with the screen closed. |
| `HUT6_VIEW_SOFTSWITCHCMD` | 557854773 / 0x21403035 | 0/1 | Write only. **Side-by-side ("vista auxiliar") switch, proven 2026-12-12 15:03:** 1 → readback 20, both side cameras with the car icon between them; 0 → back to the previous view (rear, 10). Held ≥ 3 s at 1; longer hold not tested. |
| `HUT6_AUTOVIEWCHGCMD` (auto view change) | 557854794 / 0x2140304a | 0/1 | Read_Write, value 0. Untested. Status: `HAP_FD2_AUTOVIEWCHGFUNCSTS` = 1. |
| `HAP_FD2_AVM_CURRSTS` | 557854843 / 0x2140307b | 0..3 | Read, 0 with the screen closed. |
| `HAP_FD2_AVM_3DANGSTS` | 557863862 | angle | Read, 180. |
| `sys.avm.view_mode_state`, `sys.avm.preview_mode_state`, `sys.avm.radar_view_mode`, `sys.rvc.view_mode` | Beantech keys | 0..7 | **Tested 2026-11-05 with the screen open: no effect.** |
| `input keyevent` 768–775 (BeanInputService `360_scene.csv` view keys) | Android key codes | | **Tested 2026-12-11 with the screen open: no effect.** |
| `tsh.reg ExecCmd` RVCVIEW, AVMVIEW2_3D | type id unknown | | Seen in code only. The other app's public notes say its `tsh.reg` view commands did not pick the composed view. |

### Result 2026-12-11 18:20, 360° screen open (opened with the wheel button), car in P

**`HUT6_SGL_VIEW_SEL` switches the view.** Cluster screenshots after each write, 3 s apart
(scratch `avsweep2`):

| Written | Readback `SIGVIEWINDCN` | Picture |
|---|---|---|
| (before) | 10 | rear with guide lines |
| 1 | 9 | **front** with guide lines |
| 2 | 10 | **rear** with guide lines |
| 3 | 11 | **side camera** (one flank) |
| 4 | 12 | **other side camera** |
| 5–11 | stayed 12 | **ignored** (readback unchanged). The cluster was black here only because Impulse was being reinstalled by another session (`app_start` 18:21:11, APK built 18:16). |
| 15 | 12 | ignored; same side camera as 4 |
| 0 | 12 | ignored; screen left open |

So, with the 360° screen open: **1 = front, 2 = rear, 3 and 4 = the two side cameras** (which
side is which not yet checked). The readback `HAP_FD2_SIGVIEWINDCN` becomes 9/10/11/12 and the
car rewrites `SEL` to the readback value after an accepted write. Each switch was visible within the
3 s step; how fast it can go (the 200 ms mosaic) is not measured. Values 5–11 may belong to other
layouts (3D, split view) and were not retried from those layouts.

### Remote test 2026-12-12 14:07 (owner out of the car, car on, P, doors closed)

- **The shell user cannot write it:** `SecurityException: requires android.car.permission.CAR_VENDOR_EXTENSION`
  (signature|privileged; Impulse does not hold it). Reads are refused too. An Impulse feature must
  go through root (telnet), or through an OEM service that holds the permission.
- **The screen would not open:** neither `sys.avm.preview_control_action=1` nor Impulse's own
  `OPEN_AVM_ONCE` (triggered through the theme bridge `triggerSystemAction('TRIGGER_AVM_CAMERA')`)
  brought `sys.avm.preview_status` to 1 within 30 s. `car.basic.door_lock_status` was 3. Guess, not
  proven: the car refuses with nobody inside or the car locked. On 2026-12-11 the same wheel
  shortcut opened it with the driver inside.
- Impulse closes any 360° screen it did not open itself while stopped when `disableAvmCarStopped` is
  on (`ServiceManager.java` ~2823), so a direct open from outside gets closed again. Any future shortcut
  should go through `OPEN_AVM_ONCE` (it sets `delayNextAVM`).

### Repeat 2026-12-12 14:27 (owner in the car, screen opened by the owner)

Same result: 1 front (readback 9), 3 side (11), 4 other side (12), 2 rear (10), cluster screenshots
match. The readback showed the new view about 0.3 s after each write (the next tool call), so a
~200 ms cycle looks plausible but the exact time is not measured. Closing with
`sys.avm.preview_control_action=0` worked (status 0, readback 0). So the earlier failure was the car
refusing to open with the owner away, not the command.

### "Vista auxiliar" (both sides at once), 2026-12-12 14:31

- Pressing it on the OEM screen sets the readback to **20** (and `SEL` reads 20) for about 1 s, then the
  car falls back to 10 (rear) by itself; the owner has to keep pressing. A full VHAL snapshot before and
  after showed no other property change (the "after" snapshot was taken after the fallback).
- Writing `SEL=20` from Android (once, or 6 times in 2 s) does **not** give the side-by-side view: the
  car shows single side view 12 instead. So the OEM screen reaches view 20 by another path (probably its
  own touch handling on the host side), or needs a sequence not found yet.

### Automatic run 2026-12-12 15:03 (owner in the car, screen opened once with the wheel shortcut)

| Step | Result |
|---|---|
| `VIEW_SOFTSWITCHCMD=1` | **view 20, side-by-side** (screenshot A1_soft1) |
| `VIEW_SOFTSWITCHCMD=0` | back to rear 10 |
| `AUTOVIEWCHGCMD=1` | status `AUTOVIEWCHGFUNCSTS` dropped to 0, came back to 1 by itself within ~2 s |
| `SEL=20` (auto view on or off) | single side view 12, never 20 |
| `SEL` 3→4→20 and 4→3→20, 150 ms apart | 3 and 4 switch in ≤150 ms; 20 again lands on a single side view |
| `sys.avm.view_mode_state` 8..24 (host command 7) | no effect, stayed rear |

So the OEM "vista auxiliar" button is the soft-switch signal held at 1 (the OEM screen sends it only while
the finger is down, which is why it falls back after release).

**Opening the screen from Android:** `sys.avm.preview_control_action=1` opens it (seen 15:01:38), but Impulse
closes it 0.2 s later while stopped when `disableAvmCarStopped` is on. The theme bridge action
`TRIGGER_AVM_CAMERA` does nothing: `ThemeBridgeImpl` passes `OPEN_AVM_ONCE.name` ("OPEN_AVM_ONCE") but
`SteeringWheelCustomActionType.fromKey` matches the key "open_avm_once" (Impulse bug, not fixed).

### Side-by-side with the screen closed, 2026-12-12 20:16 (car in P)

`VIEW_SOFTSWITCHCMD=1` with the 360° screen closed does **not** give side-by-side: readback stayed 0 and the
qcarcam picture stayed on the same single view (cluster screenshot through Impulse's camera). `=0` afterwards,
no change.

Hold test 2026-12-13 13:16 (owner opened and closed the screen with the wheel button, side-by-side view): 2 s and
15 s after closing, the picture was back on the single view. The app sent `=0` at close as usual, so a close
without that write was not tested.

`SEL=3` and `SEL=4` with the screen closed, 2026-12-13 19:26 (car in P): the picture did not change either. The
360° top view (the left 700 px of the picture) is there with the screen closed and shows the ground on both sides.

`SEL=3` with the screen open, then closed, 2026-12-14 09:24 (car in P; opened from the theme action `TRIGGER_AVM_CAMERA`, which now works): while open the cluster showed the real side camera; 1 s and 20 s after `sys.avm.preview_control_action=0` it was back on the rear view. The side view does not survive closing.

### Can the view change without the 360° screen? 2026-12-14 (car in P, stopped)

Question: is there a signal that tells the camera unit "the screen is open", so a view could be picked with nothing
shown? All 1602 VHAL properties were read closed, right after `sys.avm.preview_control_action=1`, and closed again
(Impulse closed the screen after ~0.3 s: `disableAvmCarStopped`).

- What changed is the camera unit's and the parking sensors' own state (`AVM_CURRSTS` 0→1, `SIGVIEWINDCN` 0→10, `SEL` 0→10,
  `PASWORKCMD`, `FPAS_*`) and the guide lines Impulse writes. **No head-unit request changed**, so the open request does not
  pass through a property Android can see; it goes host → camera unit.
- `HUT26_AVM_DISPSTS` (557886294) has the right name, but exists only in some of CarService's signal tables and **this car's VHAL
  does not list it**: it cannot be read or written.
- `HUT17_AVMSWTREQ` (557854265, Read_Write) stayed at 1. Its reply is `AMP2_AVMSTRESP`, so it is the amplifier's. Not written.

So no known way from Android. Not tested: `SEL=1` (front) kept after closing; side (3) and side-by-side were not.

## Host AVM command numbers (`IAVMService.ExecCmd(type, value)`), from BeanAdapterService code

Read 2026-12-12 from the car's own odex with `oatdump --oat-file=/system/app/BeanAdapterService/oat/arm64/BeanAdapterService.odex`
(the vdex holds compact dex, which the PC tools here can't read). `com.autolink.adapter.rvc.RvcAvmWrapper` sends each AVM function
to `com.beantechs.adapterservice.server.AVMService` (bound service, action `com.autolink.adapter.service.avm.service`), which calls
`tianshuang.reg.JRegClient.ExecCmd` → `tsh.reg` → host. Getters send value -1. Host events come back through
`JRegClientListener.OnEvent(id, value)` (`RvcAvmWrapper$3`) and update the `sys.avm.*` keys.

| type | Function (Beantech key) | Note |
|---|---|---|
| 3 | open/close 360° screen (`sys.avm.preview_control_action`), get = preview status | works |
| 6 | RVC view mode (`sys.rvc.view_mode`) | |
| **7** | **view switching (`sys.avm.view_mode_state`)** — code comment: "AVM视角切换 … 走天双 FDbus" | no getter; host event never fired since boot (key empty 2026-12-12). Values 0–7 had no effect in 2026-11. Higher values untested. |
| 8 | vehicle transparency | |
| 9 / 10 | moving-object detection enable / state | |
| 11 | RVC device support (get) | |
| 13 | "smart view" (`sys.avm.preview_mode_state`) | |
| 14 | radar view mode | |
| 15 | clean-car mode | |
| 16 | parking-assist mode enable | |
| 18 | AVM/RVC version (get) | |
| 25 | language | |
| 26 | auto park setting | |
| 40 / 41 | car-move-forward mode / memory parking | |
| 10022 / 10024 / 10026 | auto preview enable / day-night theme / units | |
| **4, 5, 30, 10001–10004** | **road calibration, factory reset (two), auto-park actions — never send** | |

## Touch on the 360° screen (CAN touch frame HUT32)

The head unit forwards touches to the HAP: `HUT32_SCRNOPSTS` (557863541, press state),
`HUT32_XLVL` (557863542, 0–1960, 0x7fe/0x7ff invalid) and `HUT32_YLVL` (557863543, 0–720).
All three are write-only and were UNAVAILABLE (never written) on 2026-12-11. **Not tested.** Risk: the same
frame carries parking-assist requests (`PRKGCTRLMODREQ`, `CONTNPRKGREQ`, `PRKSTRAIGHT*`,
`P2P_PRKGDIRSWTREQ`), so a wrong tap or frame could reach a parking function. Test only parked,
with the screen open, at coordinates of known view buttons.

## Open/close and display commands

| Command | Values | Status |
|---|---|---|
| `sys.avm.preview_control_action` (Beantech) / `IDvr.setAVM(n)` (voice adapter) | 1 open, 0 close | **Works** (Impulse `OPEN_AVM_ONCE`). Impulse closes a view opened elsewhere while stopped when "desativar câmera parado" is on. |
| `sys.avm.preview_status` | 0/1 | Read: 1 while the 360° screen is open. |
| `HUT6_AUTOAVMSWSET_CMD` | 0/1 | Read_Write, 1. The automatic-open setting. Untested. |
| `HUT6_CARMDLDISPCMD`, `HUT6_CARMDLTRSPRCYSWTCMD`, `HUT6_MDLCOLRCHGCMD` | 0/1 | Car model display, transparency, colour. Seen in code only. |
| `HUT6_GUID_OVL_DISPLAY_CMD`, `HUT6_RADAR_DISPCMD` | 0/1 | Guide-line overlay and radar display. Seen in code only. |
| `HUT6_MODCHGREQ` | 0/1 | Moving-object detection. Seen in code only. |
| `HUT30_BACKREQ_AVM` | | Write only, UNAVAILABLE. Seen in code only. |
| `HUT17_AVMSWTREQ` | | Read_Write, 1. Sits in the amplifier frame with media-volume requests (likely audio); the other app's notes say it does not wake the HAP without the screen. Untested. |
| `HUT17_FPASCHANSWTREQ`, `HUT17_RPASCHANSWTREQ` | | Parking-sensor channel requests (amplifier frame). Seen in code only. |

## `tsh.reg` ExecCmd command names (log strings of `libtshregservice.so`)

OPEN AVM, TSH_CALING ROAD, TSH_FAC_CALING, RVCVIEW, AVMVIEW2_3D, AVMCARTRABF (car transparency),
MODSW, MODWARMSTAT, SUPPORT360, AVMSYSCONIST, AVMAUTO, AVMRADAR, AVMWASHCAR, HAPRAERASSIST,
HAPGOFORWARD, VERSION, LANGUAGESETTING, HAP_APA_SWITCH, AVM_RESET_SETTINGS, EXPLOREWAY, MEMORYPARK,
CUSTOMSIGNAL. `SetConfig/GetConfig` carry MEB, FPAS, AVMExpection, SWD, AutoTurn, HideSpeed,
CanResetData, CanLaneCali. Events it reports: AVM state, RVC view angle, open AVM, button event,
right-assist position and distance.

**Do not call** the calibration and reset commands (TSH_CALING ROAD, TSH_FAC_CALING,
AVM_RESET_SETTINGS, `HUT6_SWTOFIELDCALRSTCMD`, `HUT6_LANECALACTVTCMD`) or anything parking
(HAP_APA_SWITCH, MEMORYPARK, EXPLOREWAY, HUT32 parking requests).

## Related

- `docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md`: the qcarcam client.
- `docs/avm-camera-cluster-deep-research.md`, `docs/avm-hypervisor-architecture-notes.md`: earlier research.
