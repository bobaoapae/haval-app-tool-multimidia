# Calls and media on the cluster

Read from the car's own APKs and one real call on 2026-12-22. "Not tested" means that case was not seen on the car with the new code.

## Where calls come from

`CarPhoneCallMonitor` binds the car's hands-free service, the one `com.beantechs.btphone` listens to:

- `com.ts.car.bluetooth.service/.phone.BluetoothPhoneService`, exported, no bind permission and no caller check.
- `IBluetoothPhoneManager`: registerCallback 1, unregisterCallback 2, terminateCall 5 (address, index), acceptCall 6, rejectCall 7.
- `IBluetoothPhoneCallback`: onConnectionStateChanged 1, onCurrentCalls 9 (address, typed list of `CallItem`).
- The list comes on every change and about every 2 s during a call. Registering replays nothing; the next list fills in.
- `CallItem` states are the HFP ones: 0 active, 1 held, 2 dialing, 3 alerting, 4 incoming, 5 waiting, 6 held by response, 7 terminated.

It is bound only while VectorGT is subscribed to `app.phone.state`. Mapping (`CarCallTracker`): 4 and 5 are `ringing`; 0, 1, 2, 3 and 6 are `active`, without a duration until answered. The running time starts when the call is seen being answered. If Impulse joins midway it uses the car's creation time, which also counts the ringing. The notification path remains the fallback.

| Case | State, time, direction | Name, number | Hang up | On the car |
|---|---|---|---|---|
| Normal Bluetooth call | yes | number; name if in the synced contacts | yes | works: ringing, name, number, answered, hang-up by long BACK, clearing at the end; running time on card 3 not compared with the phone |
| Call with Android Auto connected | yes, same HFP link | same | yes | works, including hang-up |
| App call | yes | the car got neither in any call observed | yes | state, running time and clearing at the end work; hang-up not tested |
| Call under CarPlay | no: it does not use HFP | no | no | not covered |

The car sends no caller photo with a call. Answering is available (acceptCall) but not used.

Other sources ruled out: `btphone` posts no call notification, `telephony.registry` stays idle, and Telecom's InCallService belongs to the dialer. CarPlay has its own feed (`ICallStateUpdateCallback.onCallStateUpdate`, `endCall` in TsCarPlayService); it would be a separate monitor.

## Media

- Android Auto: Impulse's now-playing monitor is off on purpose, because the patched Android Auto app owns playback control. Its MediaSession carries no title and position 0. `AndroidAutoMediaInfo` takes title, artist, album, cover, status and position from LinkCallback 4, 5 and 6, which `AndroidAutoNavigationMonitor` already receives. Display only: it writes no BottomBarState and sends no command. Metadata is sent on change, so after Impulse restarts mid-song the title appears at the next change.
- Apps with a MediaSession: a media notification used to set "playing" and zero the duration and position. It now reads them from the session, and a paused app no longer replaces one that is playing.
- Bluetooth audio: unchanged, through the `com.android.bluetooth` MediaSession. Not tested.

## Privacy and events

Names, numbers and addresses stay in memory. Durable events carry flags only: `car_call_service`, `car_call` (state, hfp_state, outgoing, app_call, has_name, has_number), `car_call_hangup`, `aa_media`, `aa_media_status`.

## Which card shows the call (car, 2026-12-22)

- The car moves the cluster to card 3 when a call becomes active (HFP 0) and back to the earlier card when it ends, within 0.1 s. Seen from card 0 (two calls) and from card 1 (one call). It does not move while dialing or alerting (HFP 2, 3). Voicemail also counts as active.
- Impulse knows no command to choose the card.
- Android Auto can come to the main screen when an outgoing call starts (seen once, 09:51:20, over the Impulse screen, with a video focus change in the same second). The car's phone app (`com.beantechs.btphone`, `SurfaceController`) calls `showMirrorHmi(MIRROR_PHONE)` when Android Auto is connected, for incoming calls too.
- The car's input service can answer, reject and hang up from the wheel (`BeanBtPhoneManager`), not for app calls. Which buttons, and whether they also change the card, is not tested.
- The car's cluster service follows the call state too (`phoneState`, `callingCardSts`). Its own incoming-call warning was not seen yet.
- On card 1 VectorGT shows its small call display on purpose (`callOverlay()` in `services.js`). Hang-up by long BACK needs card 3; the car opens that card only once the call is active.
- Android Auto media codes 4, 5 and 6: none logged so far, because no music was played with the new code.
