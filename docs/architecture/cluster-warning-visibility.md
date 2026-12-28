# Is a warning card on the cluster right now? (ClusterService messages 141 + 74)

Status: signal found and measured on the car 2026-12-14 18:26; **drives the warning badge since the 18:38 install the
same day** (owner's live test: matched the car's card every time).

## Answer

The cluster host (QNX) tells Android which warning card it is showing. `com.autolink.clusterservice` receives it as
`NotifyWarningInfoMsg` (FDBus service `ClusterMiddleware_HMI`, event 11) and forwards it through the same
`IClusterCallback` that Impulse already registers (`ServiceManager.java`, `callbackMsg`).

| msgId | Payload | Meaning |
|---|---|---|
| **141** | int | 1 = the message carries a real `WarningId`; 0 = it carries `0`/`0xffff`, **or carries no WarningId at all** |
| **74** | int[] | Distinct list of every `WarningId` seen since the service started (65535 = "cleared"). Sent **only when the message carries a WarningId** |
| 108 / 109 | int[] | Door / seat-belt detail for the card |
| 65, 64, 67, 9, 110, 114 | int 0 | Burst sent just before 141 on an explicit clear (`0xffff`) |

`car.ipk_setting.alarm_his_info_list` is only message 74 translated to names by BeanAdapterService. No `car.*` key
carries 141, which is why key searches never found it.

## The rule (do not use 141 alone)

> When **74** arrives, the card state is the value of the **141** received just before it: 1 = card on screen,
> 0 = cluster clean. A 141=0 with no 74 right after it is a partial update (door moved, % progress): ignore it.

141=1 is always true. Only 141=0 is ambiguous. All messages come in order from one service thread.

## Measured (service log, 2026-12-14)

| Time | Event | Messages | Reading |
|---|---|---|---|
| 18:26:28.900 | driver door opens | 141=1, 74 | card |
| 18:26:32.145 | door closes, belt card stays | 141=0, **no 74** | ignored, card stays |
| 18:26:37.654 | 15 ms after BACK (37.639) | burst, 141=0, 74 | clean |
| 18:26:40.698 | door opens again | 141=1, 74 | card |
| 18:26:45.754 | 16 ms after BACK, door still open | burst, 141=0, 74 | clean |
| 18:26:49.504 | door closes | 141=0, no 74 | ignored |
| 18:26:53.260 | fuel-door button | 141=1, 74 adds 120 (= `…_063`) | card |
| 18:26:53.36–54.15 | progress, every 100 ms | nine 141=0, no 74 | ignored |
| 18:26:56.255 | next fuel popup | 141=1, 74 adds 402 | card |
| 18:26:59.258 | popup closes by itself | burst, 141=0, 74 | clean |

The rule gave 5 correct changes and ignored 11 partial updates. The door opening reached us about 40 ms before
Impulse logged its own door-key reaction. The popup closing by itself, which had no known signal before
(`refuel-ready-alert.md`), is covered too. The recording is of messages; what the panel drew was not filmed.

## App start

The service caches the last value of each message and replays the cache after `registerCallback` (and after Impulse
re-registers). In a replay the order means nothing, so the rule above must not run on it:

- cached 141=1 → a card is up.
- cached 141=0 → unknown (may be a partial update). If cached 74 has real ids and no 65535, nothing was ever
  cleared, so a card is up. Otherwise keep the present heuristics until the first live 141+74.

## Limits, to confirm

- **Driving-assist popups** (FCW, lane, etc.) travel in separate fields (`ADASWarningId`/`ADASWarningState`) that
  ClusterService does not forward. 141 does not cover them. The fields exist in the same FDBus message, so a direct
  FDBus client could read them; not tried.
- **Which** card is up is known only the first time an id appears (74 keeps distinct ids). The exact current id
  would also need a direct FDBus client.
- Two queued cards (BACK reveals the second): expected 141=1 + 74 again, or clear then 1. Not recorded.
- Behaviour across a power cycle with the head unit asleep: not recorded.

## How Impulse uses it

- `CarWarningCardTracker` (`projectors/CarWarningCard.kt`) applies the rule and the app-start cases; `ServiceManager`
  feeds it from the callback, around each `registerCallback`, and on service loss.
- `CarWarningCard.badge`: true/false when the car has spoken, null when unknown. `recomputeWarningState` uses it when
  known, otherwise the old key rules (`ClusterWarningPolicy`, refuel timer), which keep running for that fallback and
  for the label (`warningKind`).
- When the car decides, a clear is immediate: no 2 s hold-off, and a BACK the car ignores leaves the badge up.
- Log (cluster-diagnostics): `cluster_car_warning_card` per change; `carCard=` in `cluster_warning_state_changed`.
- **Park it:** `DRIVES_BADGE = false` in `CarWarningCard` goes back to the key rules and keeps the log.

### Live test, 2026-12-14 18:39 (P)

| Case | Result |
|---|---|
| Door, close, BACK | shown until BACK; cleared 15 ms after it |
| Belt card closing by itself | cleared with the car (the old rules held it about 1.6 s longer) |
| Belt vector rose at 18:39:40.26, car's card at 41.74 | badge waited for the card (the old rules would show it 1.5 s early) |
| BACK at 1.1, 2.0, 2.3, 2.8 s | ignored by the car, badge stayed; the press at 3.3 s cleared both |
| Second fuel-door press of the trip | shown and cleared by itself after 6.0 s (before: nothing was shown) |

From the car's message to the theme acknowledging it: 50-180 ms.

The second fuel-door press first read the red WARN, because the alarm list does not change after the first press. Fixed
the same day (18:43 install) with the unlock percentage: see `refuel-ready-alert.md`. Retest 18:46: fuel popup INFO 66 ms
after the car's card, driver's door WARN.

## How to watch it again (nothing installed, resets at reboot)

```
adb shell setprop log.tag.ClusterService V
adb logcat -v time ClusterService:V *:S
adb shell "setprop log.tag.ClusterService ''"
```

Filter out msgId 134 (heartbeat) and `onReply: 53`.

Source: `oatdump --oat-file=/system/app/ClusterService/oat/arm64/ClusterService.odex`, method
`HandleMsgTools.handleMsgInfo(NotifyWarningInfoMsg)`. Names for ids: `ClusterWarningUtils.getImportantNotify` in
BeanAdapterService (51=001, 57=007, 120=063; 402 has no name there).
