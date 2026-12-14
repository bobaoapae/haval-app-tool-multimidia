# Refuel-ready INFO ("tanque pronto para abastecer")

Status: implemented 2026-12-04; timing changed 2026-12-05 to follow the unlock percentage.
2026-12-14: works on every press, and seen on the car (Minimalist, owner) on a press after the first of the trip.

## Why

On this PHEV the fuel tank is sealed. Pressing the fuel-door button makes the car release the
pressure, and the stock cluster shows a "ready to refuel" popup for a few seconds. With an Impulse
theme on the cluster that popup was hidden, so the owner could not tell when the door was ready.

Owner decision (2026-12-04): use the existing warning mechanism, so the car's own popup shows
through, but label it as a white **INFO** alternating with **PRESS ⟲**, not the red WARN.

## Signal (measured on the car, 2026-12-04, two presses)

| What | Value |
|---|---|
| Key | `car.ipk_setting.alarm_his_info_list` (the cluster's own warning list; already subscribed in `ServiceManager`) |
| Press 1 | `Msg_IP_Notification_Important_001` → `{…_001, …_063}` |
| Press 2 (after a head-unit restart) | `{…_001, …_007}` → `{…_001, …_007, …_063}` |
| Still listed | 063 was still in the list 15 min after press 1, long after the stock popup was gone. The list reset at the next head-unit start. |

So the list is a history, not "active now". Only `…_063` being **newly added** means the button was
just pressed (owner chose this trigger over polling a raw property). The text of 063 lives in the
cluster firmware, not in any head-unit APK.

Other unnamed vendor VHAL properties that fired in the same seconds (probe method on a user build:
`dumpsys car_service` before/after and diff the "All Events" section):

| Property | What we saw | Use |
|---|---|---|
| `0x214053fc` | Unlock / pressure-release **percentage**: 11 updates 0 → 100, reaching 100 about 1 s after 063 was added; stays `100` while the door is unlocked (~11 min), then `0`. The stock popup shows this % and closes a few seconds after 100 % (owner, 2026-12-05). | Times the INFO (below). |
| `0x214063bd` | Fired ~1.2 s **before** 063 was added (value 0). Probably the button press; **a confirmar**. | Not used. |
| `0x2140547e` | Fired ~1.6 s after (value 0). Meaning **a confirmar**. | Not used. |

The popup opening and closing is now known: `cluster-warning-visibility.md` (2026-12-14).

## Behaviour (host, `InstrumentProjector2` + `RefuelReadyAlert`)

- On every alarm-list change, `RefuelReadyAlert.isNewlyAdded(previous, current)`. The first list
  seen after Impulse starts never triggers; the item match is exact.
- Trigger → `startRefuelInfo()`: `refuelInfoActive = true`, `recomputeWarningState`, then a
  short coroutine (`refuelInfoJob`, Dispatchers.IO) reads `0x214053fc` every 250 ms through
  `VehiclePropertyReader` (a Shizuku binder call, no process fork) **only while the INFO is up**.
- End (`RefuelReadyAlert.decide`): 4.5 s after the % first reads 100 (`AFTER_UNLOCK_MS`; owner's
  ~5 s total with 100 % at ~1 s, plus 500 ms asked 2026-12-08), so a slow release keeps the INFO up longer. If the % is never read,
  5.5 s (`NO_READING_MS`). Never more than 30 s (`MAX_MS`). The end uses `immediate = true`: the car's
  popup is already gone, so the 2 s warning-clear hold-off is not added.
- The % is **not** shown on the label (the car's own popup already shows it).
- `recomputeWarningState`: active = CAN warnings **or** the refuel info. So the native card
  pass-through, app widths and map window behave exactly as for any warning.
- `warningKind` = `"info"` only when the refuel info alone holds the state; any real CAN warning
  keeps `"warn"`. It is updated only while something is active, so the label does not flip during
  the clear hold-off.
- BACK (`dismissWarnings`) with no CAN warning showing closes the info at once (`immediate`), no
  lockout.
- Trace: ClusterPerf `refuel_ready_info` (`show`; `unlocked` + `afterMs`; `hide` + reason
  `REFUEL_UNLOCKED` / `REFUEL_INFO_MAX` / `REFUEL_INFO_NO_READING` / `BACK`).
- Later presses (2026-12-14): the list does not change, so `watchCarCardForRefuel()` reads the % every 100 ms for up to
  2 s after the car shows a card. A % between 1 and 99, or one that went up (`RefuelReadyAlert.isReleasing`), means the
  card is the refuel popup and starts the INFO. The car clearing its card ends it (`CAR_CARD_CLEARED`).
- With the door already unlocked the car only dips the % to 99 for under 0.3 s (one press measured). If a read ever
  misses that dip the label stays the red WARN; the badge itself is not affected.

## Theme side (contract v1.0, additive)

New host-owned value `warningKind` (`"warn"` | `"info"`), pushed with `control()` just before
`warningActive` and included in the page-load snapshot. Themes that do not know it ignore it and
keep the red WARN, so nothing breaks.

- Default 1.4.54 and Minimalist 1.0.16: `.dashboard-warning-label.info` is white with dark text and
  reads `INFO` / `PRESS ⟲` (same 2 s / 3 s cycle). Minimalist's top title reads "Informação"
  instead of "Alerta" while it is an INFO.
- ApexGT and the legacy (noncontract) themes are unchanged: they show the red WARN for it.

## Files

- `app/src/main/java/br/com/redesurftank/havalshisuku/projectors/RefuelReadyAlert.kt`
- `app/src/main/java/br/com/redesurftank/havalshisuku/projectors/InstrumentProjector2.kt`
- `app/src/test/java/br/com/redesurftank/havalshisuku/projectors/RefuelReadyAlertTest.kt`
- `cluster-widgets/source/v1.0/{default,minimalist}/src/core/{state.js,components/dashboardInfo.js}`,
  `src/styles/night.style.css`, `theme.xml`; built `app/src/main/res/raw/app.html`,
  `app/src/main/assets/Default/theme.xml`, `cluster-widgets/Themes/v1.0/minimalist/`.

## To confirm on the car

- First press after a head-unit start, and BACK during the popup.
- Minimalist 1.0.16 must be published to the catalogue branch before the car can download it.

## Future: our own notifications (owner, 2026-12-05)

The owner may later want Impulse's own notifications instead of passing the car's popup through.
What is already known to build them from:

- **Popup shown:** `…_063` newly added to `car.ipk_setting.alarm_his_info_list` (history list; resets
  at head-unit start; a second press in one trip adds nothing). The car's card signal covers every press.
- **Progress:** `0x214053fc` 0..100 — could drive our own progress bar.
- **Door unlocked (lasting):** `0x214053fc` stays `100` for ~11 min, then `0` — could drive a lasting
  "Tampa destravada" indicator. Not built; whether it drops to 0 when the door is closed (rather
  than on a timeout) is **a confirmar**.
- **Button pressed:** `0x214063bd` probably; **a confirmar**.
- **Popup closed:** the car's card signal (`cluster-warning-visibility.md`).
