## 2026-12-18 — ApexGT navigation card below its header; two stale CI tests

- `TbtHostCardPolicy`: Topo takes the theme's `<TurnByTurn x/y>` (ApexGT 130, the others 80). Tests: `check-cluster-visibility.mjs` loads `getBarInsets`; `MainScreenGate` fake and assertion in `scripts/virtual-cluster-tests`.
- Validated: `:app:testDebugUnitTest` 1271 tests, 11 failed (the 10 Windows-only CarPlay ones and `SteeringWheelNativeConfigSourceContractTest`, a source hash; the local `ServiceManager.java` has CRLF, and the CI unit tests pass), 1 skipped. On an LF copy with JDK 17: `npm run check` and the virtual cluster suite (6 tests, 15 host cases) pass. Temporary emulator with sample guidance: card top 130 on ApexGT, 80 on Default and Minimalist. Not tried on the car.

## 2026-12-18 — Tank size changes reach an open cluster

- `InstrumentProjector2.kt`: the two tank keys added to the preference listener's list. No theme, bridge or contract change.
- Validated: `ClusterPreferenceListenerTest` fails without the fix and passes with it; `:app:testDebugUnitTest` 1270 tests, 10 failed (the same Windows-only CarPlay ones), 1 skipped; 48 -> 44 L live on a temporary emulator with fake data. Not tried on the car.

## 2026-12-18 — Tank size sent to the themes (`fuelTankLiters`)

- New additive `control()` key, default 60 L; Default 1.4.55, Minimalist 1.0.17 and ApexGT 1.0.22 compute litres from it, like the dashboard card. `fuelVolumeLiters` and the message 113 curve of PR #29 removed. Unrecognised models: 60 L.
- Validated: with the speed fallback below, `:app:testDebugUnitTest` 1268 tests, 10 failed (the same Windows-only CarPlay ones), 1 skipped; `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`); the three theme builds; ApexGT checks; theme checks 10 of 11 (`check-cluster-visibility` fails as on plain v10). Built Default and Minimalist opened in a browser at 60, 55 and an invalid size. Not tried on the car.

## 2026-12-18 — One speed source; "Ajuste de velocidade" removed

- The car's gauge speed (FDBus, PR #30) replaces the 1.07 formula in the cluster, v1.0 themes (through the bridge), HUD arcs, radar and dashboard. The old 1.07 formula stays only as the fallback while FDBus is missing or late. No theme or contract change for speed. Default bundle rebuilt for the fuel litres of PR #29.
- Validated: `:app:testDebugUnitTest` 1264 tests, 10 failed (`CarPlayBootstrapRootTest` and `CarPlaySafetyPublicationGateTest`, which need `/bin/sh`; Windows only), 1 skipped; `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`); Default `npm run build`. Theme checks: `check-cluster-visibility` (`getBarInsets`) and `check-ac-focus-themes` (pinned theme versions) fail the same on plain v10. Not tried on the car.

## 2026-12-18 — Minimalist 1.0.16: Mostrar has two options; guide lines retried sooner

- Mostrar: Neste menu / Sempre only, greyed out unless centred (curves and blind spot removed, `cameraTriggers.js` deleted). Guide lines: `GuideLinesTool` repeats the write, `CameraGuideLines.retryDelayMs` retries a failure after 1 s three times; `camera_guide_lines` logs `tries` and `sinceWantedMs`.
- Validated: `check-minimalist-camera.mjs`, `CameraGuideLinesTest`, `CameraViewTest`, `CompatTranslationLayerTest`, `:app:assembleDebug` (`-x installCarPlayAgentDependencies`), theme `npm run build`. Installed on the car 2026-12-18 (parked); owner tested; no reverse manoeuvre read yet.

## 2026-12-14 — First fuel-door press after a start now raises the INFO

- The alarm list is read at start, so the side camera hides for the car's fuel-door popup. No theme or bridge change.
- Validated: `RefuelReadyAlertTest` OK (`-x installCarPlayAgentDependencies`). Not checked on the car by this session.

## 2026-12-14 — The warning badge follows the car's own card

- ClusterService callback messages 141 + 74 say when the car has a warning card up. They now drive `isWarningActive`; the CAN key rules stay as the fallback while the car's state is unknown. Rule, evidence, limits: `docs/architecture/cluster-warning-visibility.md`.
- The fuel-door popup reads the white INFO on every press, not only the first of a trip: a climbing unlock % right after the car's card marks it (`watchCarCardForRefuel`, `RefuelReadyAlert.isReleasing`).
- Files: `RefuelReadyAlert.kt` + test, `projectors/CarWarningCard.kt` (new, 8 tests), `ServiceManager.java`, `ServiceManagerEventType.java`, `InstrumentProjector2.kt`. No theme or bridge change.
- Validated: `CarWarningCardTrackerTest`, `ClusterWarningPolicyTest`, `RefuelReadyAlertTest` (42/42) and `:app:assembleDebug`. Installed 18:38 and 18:43 in P; the owner saw the badge match the car's card every time, then fuel INFO and door WARN. The log agrees (7 cards).

## 2026-12-14 — Camera guide lines kept in reverse and on the 360° view

- `CameraGuideLines.wanted` now also shows the lines in R and while the cluster camera is `birdseye`/`full`; `ClusterCameraHost` reports the view. No theme or bridge change.
- Validated: `CameraGuideLinesTest` 3/3 and `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`). Installed 17:59 in P; lines seen on the 360° view.

## 2026-12-18 - CarPlay/Waze: nome de rua longo nao encolhe a seta

- Cluster: cartao cresce ate 640 px (era 485) na mesma escala; a altura define o tamanho. HUD: pecas (seta, distancia,
  rua, "em seguida") dimensionadas separadamente; linha longa ajustada ou omitida abaixo de 0.5x.
- Testes: check-host-tbt-card 13/13, CarPlayTurnCardPolicyTest 12, HudPictureTest 7, HudOverlayModelTest 28. Nao instalado.

## 2026-12-15 - CarPlay/Waze: tamanho do cartao no cluster e no HUD

- Dono: cartao do cluster grande demais para o conteudo; HUD pequeno, depois grande. So layout (vaos medidos, nada lido):
  `CarPlayTurnCardPolicy.compact` (cluster) e `stacked` (HUD: seta sobre distancia, "em seguida" embaixo, ate 0.8x).
- Testes: CarPlayTurnCardPolicyTest 11, HudPictureTest 5, HudOverlayModelTest 28 ok; build debug ok. Instalado 00:05,
  visto no carro parado com o Waze. No v10.

## 2026-12-14 - CarPlay: cartao de manobra do Waze ao lado do mapa e no HUD (instalado 18:27, sem teste com iPhone)

- O iPhone aceitou duas telas extras na mesma sessao (carro, 09:55, parado): mapa 1920x720 e cartao de manobra 640x240.
- Helper nativo: `card=1`, um canal por tela (stream, socket, key frame). Recusa do iPhone tira primeiro o cartao.
- HUD: a mesma imagem no lugar da seta/distancia (`HudOverlayController.onPicture`, `picturePlacement`), so sem
  orientacao com dados e sem radar; segue a cor do texto do HUD.
- Decoder: guarda os quadros desde o ultimo key frame (a 1a versao perdia quadro a 40 ms e o cartao ficava vazio).
  Replay da captura real no hardware do carro, processo separado: ok a 5/33/40/200 ms.
- App: `CarPlayTurnCard` + `CarPlayTurnCardPolicy`; so quando o app de navegacao nao manda dados (Waze). Desenho no card
  do host (`setPicture`), abaixo de radar e de orientacao com dados.
- Validacao: build debug ok em copia limpa (HEAD e258bffa + esta mudanca); 1226 testes, 11 falhas ja conhecidas no
  Windows (CarPlayBootstrapRootTest, CarPlaySafetyPublicationGateTest, SteeringWheelNativeConfigSourceContractTest); `check-host-tbt-card.mjs` 12/12.
  Render do card sobre a captura real do D3. App instalado no carro 18:27; falta o teste com o iPhone.

## 2026-12-14 — Modo Concessionária now turns off the HUD and the radar alert

- Bug: the mode kept `hudPreset` (a string) and `radarEnabled` (no `ENABLE_` prefix), so the HUD overlay and radar stayed on.
- Fix (`StealthModeManager`): both are switched off on enter and applied live; restored on exit; re-applied at boot for a car already in the mode (`enforceOffState`, called from `ServiceManager` before HUD/radar start). `HudOverlayController.setConfig` now also stops the map feed when nothing is wanted.
- Validated: `assembleDebug` OK (`-x installCarPlayAgentDependencies`); unit tests 1215 run, 11 failed (CarPlay shell tests needing `/bin/sh`, 1 source-hash test on a `ServiceManager` slice not edited). Not installed on the car.

## 2026-12-12 — Camera night: shadows never darker than the camera

- `GlFanout` fxBody: SCI gain floored at 1 for dark pixels (smoothstep 0.25–0.5). Owner found the night picture too dark.
- Validated: camera tests 14/14, assembleDebug OK; car GPU harness on 4 frames from tonight's drive: 25th percentile back to camera level; installed 19:50 in P, no crash.

## 2026-12-12 — CarPlay: guidance requested at route start, like the OEM app

- `CarPlayGuidanceRequest` (new), `CarPlayNavigationMonitor`: register when the phone starts navigating, leave when it stops; 3 s probe on connect. Experiment for Waze turn data.
- Validated: unit tests (CarPlay, NavigationOwnership, AA cluster), `:app:assembleDebug` OK; installed 20:15 in P. Waze still sends no turns, with and without the cluster display.
- Not verified: Google/Apple Maps guidance with this change.

## 2026-12-12 — CarPlay: cluster map for apps that send no route guidance (Waze)

- `CarPlayNavigationAppState` (new), `CarPlayNavigationMonitor` (OEM `onAppStatesChanged`), `CarPlayMapDemandPolicy`/`CarPlayClusterController`: the D3 map opens on guidance or on CarPlay's own navigation state. HUD, TBT card, themes, bridge and Android Auto unchanged.
- Validated: 156 unit tests (CarPlay, NavigationOwnership, AA cluster), `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`). Not installed; not verified: that Waze sets the state, whose map the stream shows.

## 2026-12-12 — Camera guide lines hidden while Impulse streams the camera

- New `streams/CameraGuideLines.kt`, `streams/GuideLinesTool.java` (root app_process helper), hook in `ImpulseStreams`, proguard keep, `CameraGuideLinesTest` (2 tests).
- Validated: camera tests 14/14, assembleDebug OK; installed 19:04 in P; on the car: hide while streaming, show when the 360° screen opened (0.8 s), hide when it closed.
- Not verified: real reverse; release build.

## 2026-12-12 — Camera sharpening level "forte" as default

- `GlFanout`: SHARPEN 3.5, overshoot 0.10, LOCAL_CONTRAST 0.4 (8 extra taps). Owner's pick over "muito forte". Docs: `docs/architecture/camera-vision.md`.
- Validated: CameraVisionMathTest 12/12, assembleDebug OK; car GPU harness render matches the prototype, picture ~15–16 ms; installed 14:16 in P, no Impulse crash, live picture crisper.
- Known: thin dark edge beside the camera's yellow guide line at night. Not yet seen live at night.

## 2026-12-12 — Camera: denoise + sharpening day/night, mild day contrast

- `GlFanout` (`CLEAN_FN`, `uGamma`), `CameraVeil` (day veil, `dayGamma`), `CameraVisionMathTest` (12 tests). Docs: `docs/architecture/camera-vision.md`.
- Validated: `:app:testDebugUnitTest --tests '*CameraVisionMathTest*'` 12/12, `:app:assembleDebug` OK; car GPU harness on 2 night + 2 day frames; GPU time measured (night ≈ 22–25 ms of 33). Installed 2026-12-12 13:41 in P, no Impulse crash.
- Not verified: live at night or on a dull day.

## 2026-12-12 — 360° camera view on open (setting + wheel-button view)

- New `CameraView` (models), `CameraViewSelector` + root helper `CameraViewTool` (managers): when `sys.avm.preview_status` → 1, apply the wheel button's view or the general setting (`avmDefaultView`); front/rear/left/right via `HUT6_SGL_VIEW_SEL`, side-by-side via `HUT6_VIEW_SOFTSWITCHCMD`=1. Not in R; side-by-side released on close / R.
- Settings: "Vista da câmera 360° ao abrir" (Segurança); picking "Abrir a camera sem interrupções" for a wheel button pops up the view choice.
- Fix: theme bridge `TRIGGER_AVM_CAMERA` passed the enum name, so it never opened the camera; now passes the key (button 0 = general view).
- Tests: `CameraViewTest`. Car validation: see HANDOFF.
- 2026-12-13 (owner): general setting removed (`AVM_DEFAULT_VIEW` / `avmDefaultView`). Only a wheel-button open changes the view; when the car opens the camera by itself (R, radar, OEM button, theme `TRIGGER_AVM_CAMERA`) its own view stays. `CameraView.resolve(buttonView, gear)`; `CameraViewTest` 7 tests updated.

## 2026-12-12 — 360° camera view select (investigation, no code)

- Added `docs/avm-camera-commands.md`: every camera command found, with access path and test status.
- Car test 2026-12-11, in P: VHAL `HUT6_SGL_VIEW_SEL` 1/2/3/4 switches the open 360° screen to front/rear/side/side (cluster screenshots + `HAP_FD2_SIGVIEWINDCN` readback 9–12). Closed screen: no effect. Key codes 768–775: no effect.
- Not tested: side mapping, switch speed, touch frame. No app build or install by this task.

# Engineering changes — 2026-10-12

- Added Starlight development study from aligned-numeral revision 10
- Kept approved effects/menu typography; added explicit state renderer seam without changing the demo path
- Added mock-only canonical telemetry adapter, host guards and teardown
- Kept development pages out of contract/OTA catalogs; no native or installed-theme edits
- Added geometry/contract/boundary/browser checks and PR-only CI
- Obsidian is handled separately and excluded from this change

Baseline has no tracked `.ai-context` directory or `.agents/skills` packages. Existing AGENTS, theme/bridge/WebView architecture and exact repository code were consulted. These handoff files establish only this task's technical record.

## 2026-10-25 — Native steering preservation

- Added native-selection policy and durable backup/readback adapter for both buttons.
- Limit normal capture to custom short taps; preserve stealth and existing dispatch.
- Added warning UI documenting nonexclusive native/custom double and long actions.
- Added 33 focused tests and `docs/steering-native-preservation.md`; focused tests pass.
- Android integration and on-device UI/behavior validation remain separate checks.

- Isolated Android validation: 596 tests passed; unsigned debug assembly passed. No signing or deployment.

## 2026-10-25 — PR #165: confirmação durável do backup

- Removido o atalho por igualdade no cache do adaptador em ServiceManager.
- A captura exige commit síncrono bem-sucedido mesmo depois de uma falha que alterou a memória.
- FakeStore agora separa cache e disco; regressões cobrem repetição, recuperação e reinício com backup antigo/ausente nos dois botões.
- Atualizado o contrato de fonte para rejeitar o atalho defeituoso.
- Red/green local: 37 testes JUnit, 5 falhas antes e zero após a correção. Java 21 com source/target 11; não é compilação contra a API Java 11.
- Build/testes Android agregados não executados: wrapper falhou ao baixar Gradle 9.3.1 com Network is unreachable. Nenhuma alteração de APK instalado, central ou workflow CI.
## 2026-10-25 — Global cluster AC focus (local review branch)

- Added bridge1.0.2 focus read/save methods over the existing global preference;
  invalid reads fall back without writes and existing scoped preferences stay unchanged.
- Default1.4.44, Minimalist1.0.4 and ApexGT1.0.16 restore before first rendering,
  persist explicit selection, and preserve focus across off/unknown telemetry.
- Late development mock rehydration is one-shot, cleaned up, and cannot replace the
  selection after any valid AC input (including UP/DOWN).
- Rebuilt all three themes through their existing build scripts; Default APK output
  and separate Minimalist/ApexGT OTA packages match their generated source outputs.
- PASS: all three npm builds, cluster-widgets npm check, ApexGT npm check,
  generated package parity, git diff --check. Android validation coordinated separately.
- No bootstrap, firewall, steering integration, UID, signing, migration or deployment changes.

- Isolated Android validation: 570 tests passed; unsigned debug assembly passed. No signing or deployment.

## 2026-10-25 — PR166 follow-up: preserve focus through HVAC snapshots

- Removed the remaining Minimalist telemetry reset of focusArea on HVAC_POWER=0.
  Power telemetry changes power state only, not the restored or explicit selection.
- Added 36 regression scenarios to the existing 10: both saved values, initial
  cache seeding and live subscription callbacks, numeric/string off/on power,
  first UP/DOWN routing, and repeated off/unknown updates after explicit selection.
- Red-before-green: the new test failed on the original code with
  `seed power=0 must preserve temp`; all 46 scenarios pass after the fix.
- Bumped Minimalist to 1.0.5 and regenerated its HTML/manifest via the normal build.
- PASS: npm ci (locked dependencies), Minimalist build, aggregate npm check,
  package byte parity, host lifecycle regression (6 Python tests; 15 inner JVM cases),
  and git diff --check. No other theme, Android production code, bridge or CI change.
- Android assemble/unit tasks were attempted but the Gradle wrapper download was
  blocked by unavailable network (SocketException: Network is unreachable). No
  Android build/unit result or new vehicle/browser validation is claimed.

## 2026-11-10 - Navigation chevron distance (draft PR)

On preview 16a5bef612171ed144f73e0dba7bf786e91c32ce, frameFor replaced
Navigation's guideMeters with the AR-only arMeters (null without an override).
Consequently the always-visible chevron used Float.MAX_VALUE and stayed upright
near turns, while near-only chevrons disappeared. The existing both-layout test
provided an AR override and did not exercise the controller's Navigation path.

- Preserve reported guide distance for HERO/COMPACT/FAR when valid; retain explicit
  overrides, AR interpolation and roundabout exit handling.
- Add three regression tests without an AR override: both turn sides/always modes,
  distance thresholds, compact/far styles, hidden/stopped/disabled/stale cases.
- Static inspection and git diff --check only. Tests, Gradle tasks and APK builds
  were not executed at the requester's direction. No workflow, renderer, layout,
  bridge, theme or vehicle changes. The commit uses [skip ci] intentionally.
- Historical source trace: introduced in 4cc5798898e0862c03e5559bce64ebf7c3a664ef
  (2026-10-20), first merged to preview by PR162 / 2e45dfaa (2026-11-04).

## 10/11/2026 — validação da correção HUD na preview

- Autorizada execução da CI do PR168 sobre a árvore pública da preview.
- Novo commit documental sem [skip ci]; implementação e regressões mantidas.
- Resultados pendentes, sem assinatura, release, integração ou acesso ao veículo.

## 2026-11-12 — HUD guidance: first source to share navigation wins (local integration/carplay-v10)

- Branch = v10 c93373e9 + rafaelcs28 `port/carplay-onto-v9` (netseek PR #16) + Rafael's fixes e93ce5b5 (loader preflight recovery) and fa3df9f3 (TF_ACCEPT_FDS surface grant guard, hand-ported).
- PR #16 routed Android Auto's HUD updates through `CarPlayExperimentalHud.onAndroidAuto`, with AA always winning. Replaced by the neutral `hud/HudGuidanceArbiter`: the first source to share guidance owns the HUD until it stops, then hands over to a source still guiding.
- `AndroidAutoClusterController` is back to its v10 content, plus a read-only `isNavigationActive()` (the CarPlay map gate keeps its old inputs). `CarPlayHudPolicy` no longer rules on AA for the HUD. The map gate (`isAndroidAutoKnownInactive`) is unchanged.
- Tests: new `HudGuidanceArbiterTest` (9). `CarPlayHudPolicyTest`: AA-priority cases moved to the arbiter, and map-gate cases now assert the gate. `AndroidAutoCarPlayRegressionTest` section 2 pins direct AA→HUD (source contract + arbiter).
- Validation (Windows, JBR 21): `:app:testDebugUnitTest` 999 tests, 988 passed, 1 skipped, 11 failed. All 11 also fail on the pre-change baseline and are Windows-only: 10 CarPlay tests need `/bin/sh`, and 1 steering source-hash test is hit by the CRLF checkout (the LF blob matches the pin). Python guards `test_carplay_aa_observer_guards` 3/3 and the new preflight-recovery guard pass (with an `os.geteuid` stub and PYTHONUTF8=1).
- Not done: APK build (NDK auto-installed; CMake/npm/Frida asset generation not run yet), and no on-car test.

## 2026-11-22..24 — CarPlay the Android Auto way (local integration/carplay-v10)

- d279a95e: embedded the cold-gate TsCarPlayService (md5 b61f0e4d…) that PR #16 had omitted. The bridge's service check now passes on the car.
- da34a720: managers/NavigationOwnership. The first source to share navigation owns the HUD, app.navigation.directions and the D3 map. With AA alone the theme sequence is unchanged (NavigationOwnershipCoreTest replays old vs new).
- 4ee7924f: CarPlayNavigationMonitor, always on, mirrors AndroidAutoNavigationMonitor. It sends guidance to the owner and publishes app.carplay.session from the OEM GET_LINK_STATUS.
- 1f0c9930: CarPlayClusterController + CarPlayMapDemandPolicy (AA rules: setting, theme request, session, navigation, owner, 5 s debounce). Persistent demand in CarPlayCleanMapCoordinator; carPlayClusterInDash in the projector; "Mapa no cluster" in the CarPlay card (code default true).
- cbc416d8 / fc7fe0bd: themes Default 1.4.51, Minimalist 1.0.11 and ApexGT 1.0.20. They request the CarPlay map and treat carPlayClusterInDash like aaClusterInDash. The shared tbtCard hides the glyph for text-only guidance and draws slight/sharp/keep/off-ramp turns at the HUD angles.
- Validation: :app:testDebugUnitTest 1014 tests, all pass except the same 11 Windows-only failures. ApexGT npm run check passes. On the car: install + AOT, cold boot healthy, MOUNT_EARLY all 11/12. AA navigation on 11-24 06:35–06:48 went through NavigationOwnership (navigation_owner AA→NONE). Minimalist 1.0.11 had no console errors and no watchdog reloads.
- Not verified: the CarPlay map and HUD text with a real iPhone route (the test iPhone has no SIM, so it can't navigate over wireless CarPlay), and whether the AA map was on D3 on 11-24 (no durable trace).

## 2026-11-24/25 — Theme-agnostic turn-by-turn card (local feature/tbt-host-card)

- Design note `docs/architecture/tbt-host-card.md`, agreed with the owner. Injecting the shared JS card was chosen over a native layer.
- Finding: only ApexGT really blurs behind the card today. Parcel's minifier keeps only `-webkit-backdrop-filter` in Default/Minimalist, and Chromium ignores it. Desktop proxy (`cluster-widgets/dev/bench-tbt-glass.mjs`): blur ≈ 4–6× the compositor CPU of a tinted card.
- Host card on themes declaring `<TurnByTurn owner="host"/>`, with bridge 1.0.3 `getTurnByTurnHost()`. Telas "Card de navegação no cluster": position presets/custom, 70–130 %, styles glass/solid/theme/glass_blur, fill opacity, 15 s sample. Old themes keep their own card.
- Themes: Default 1.4.52, Minimalist 1.0.12, ApexGT 1.0.21. "Exibir Card de Navegação" retired (owner).
- Validation: `:app:testDebugUnitTest` 1029 tests, only the 11 known Windows-only failures; cluster-widgets and ApexGT `npm run check` pass; three theme builds; headless-Chrome check of the injected card on the built packages. No car test.

## 2026-11-30 — CarPlay cluster helper stage 2 (local, not mounted in CarPlay)

- Helper announces the alternate display and altScreen, and observes its stream; loader shim instead of an
  APK patch; manual mount script with rollback. Off-process tests on the car: 0 failures. No Impulse build
  change, no Gradle run (native and docs only).
## 2026-11-25 — Backlog de configurações nav/AA/CarPlay/A-C (só documentação)

- Criado `docs/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md` com as 4 notas do owner e os locais de código.
- Nenhum código, build ou teste alterado/executado.

## 2026-11-27 — Itens 1, 4a, 4b do backlog de configurações

- Removido "Mover navegação para o cluster ao iniciar"; auto-start nunca move AA/CarPlay para o D3.
- Removido toggle "A/C pelo Haval H6 3D"; pedido do viewer pela API é o opt-in.
- Nova opção HIDE_HVAC_SCREEN (holder do HvacPanelSuppressor); resume do ServiceManager respeita isHeld().
- Validação: assembleDebug ok; 814 testes, 1 falha pré-existente (hash LF vs checkout CRLF). Sem teste no carro.

## 2026-11-30 — Toggle único de navegação no cluster

- Mapa AA no D3 e curva a curva seguem CLUSTER_SHOW_NAVIGATION; linha movida para o card "Exibição do cluster".
- Parte CarPlay em branch separada. v10: 817 testes, 1 falha pré-existente (CRLF). Sem teste no carro.

## 2026-12-01 — Barra v2 Grande e timeout de popups

- Opção de tamanho da barra v2 (60/90 px) com overscan derivado; popups fecham após 5 s sem toque.
- Validação: assembleDebug ok; 825 testes, 1 falha pré-existente (CRLF); 5 testes no emulador com renders. Sem carro.

## 2026-12-02 — Bottom bar Grande 80 px, normal gap 12 dp, "Configurações" shortcut

- Grande is now 80 px; the large metrics scale by height from the 90 px design, with fonts rounded to whole sp.
- Normal v2 dock gap 10 -> 12 dp. The apps popup's "Ajustes" is renamed "Configurações", with the GWM logo.
- Validation: bar unit suites pass; assembleDebug passes; BottomBarRenderTest 6/6 on the emulator. Not tested on the car.

## 2026-12-03 — Bottom bar: Grande 75 px, adaptive gap, swipe down closes, bigger icons

- Grande 75 px; standard dock gap 12-22 dp depending on room; app glyphs +4 dp; swipe DOWN on a tile closes the app.
- Validation: bar unit tests pass, assembleDebug passes, installed on the car (07:39). Gestures not yet tried by hand.

## 2026-12-03 — Bottom bar Grande 70 px with side groups moved in; Minimalist 1.0.13 WARN/PRESS label

- Grande 70 px; temp/seat move inwards by up to 40 dp when the dock leaves room; fan/volume nearer the dock.
- Standard dock gap 12-16 dp. Minimalist WARN label alternates 2 s WARN / 3 s PRESS + back arrow.
- Validation: bar unit tests, emulator renders, the theme label timing checked in a browser.

## 2026-12-03 — WARN / PRESS label in Default and legacy themes

- Ported the Minimalist 1.0.13 WARN/PRESS alternation to v1.0 Default (1.4.53) and the legacy Basic (1.0.9), BasicLight (1.0.9) and Default (1.1.7) themes.
- Validation: `npm run build` for each theme, `node --check` on each built module, browser timing check in all four (WARN at 0.5 s, PRESS at 2.5 s, WARN at 5.5 s, off clears it).
- No APK build or install: another session's uncommitted changes are in the working tree.

- 2026-12-03 13:45: reverted the legacy non-contract theme changes (deed9688), as the owner asked; only v1.0 Default and Minimalist carry WARN / PRESS.

## 2026-12-03 — Telas theme list + Minimalist traction styles

- Telas: theme cards keyed by theme (config dialog no longer switches theme when the catalog loads); installed themes keep their own settings; selected theme first.
- Minimalist 1.0.14: traction_icon_style Nenhum/Carro/Texto/4x4 with animated picture buttons (new optional theme.xml `<optionImages>`).
- Validation: assembleDebug, `*Theme*` unit tests, dev-preview style/label checks. APK not installed (another session's uncommitted work in the tree).

## 2026-12-04: Minimalist 1.0.15, regen and RPM indicator styles
- regen_icon_style (Nenhum / Estático / Dinâmico, green pulse while regenerating) and rpm_icon_style (Nenhum / Dinâmico) with animated picture buttons; the old on/off switches migrate to Nenhum.
- Validation: npm run build in cluster-widgets/source/v1.0/minimalist; checked in the Vite dev preview (state classes, animation only during regen, pulse colours). Not tested on the car.

## 2026-12-04: D3 cluster map blank with an opaque card (GL 0x502) fixed
- ClusterMapRenderer always binds the frost sampler to its own texture unit; draw errors are reported.
- AaClusterVideoHost falls back to the TextureView path if the GPU renderer draws nothing for 3 s; durable `aa_cluster_map` / `aa_cluster_map_local` events.
- Validation: assembleDebug + unit tests (14 known Windows failures); on the car, AA guiding with an opaque card, 84 frames in 3 s and the map on D3. CarPlay not retested.

## 2026-12-04 — Grande bottom bar layout + 5 s popup timeout
- Override button pinned at the right edge, right temp/seat mirror the left; Grande docks 6 apps (+projection) at 55dp tiles, gap +1dp; tap popups (temp/volume/fan, classic sliders) close after 5 s.
- Validation: `:app:testDebugUnitTest --tests '*BottomBar*'` in a clean export, 104/104. Not on the car.

## 2026-12-04 — Bottom bar: bigger icons, tune drive-mode icon, override popup links to bar config
- Apps/phone/drive-mode/home icons larger; drive-mode uses Material Tune; override 40 dp further right; popup "Configurar barra" opens the bar config dialog (hoisted out of the settings LazyColumn); overscan label shows the applied value on Grande.
- Validation: see the test line in HANDOFF (clean export, `*BottomBar*` tests + assembleDebug). Not on the car.

## 2026-12-04: AA cluster map comes back after Impulse restarts mid-stream
- Patched AA Service frees its CLUSTER decoder slot when the codec was released even though stop() failed on the dead host Surface; bundled Service md5 2a057066.
- Validation: aa-patches Python tests 170 OK; on the car Impulse was killed while the map streamed and the map was live again 6 s later without a reboot.

## 2026-12-04 — Default: foco do menu restaurado após reboot

- Bug: `useFocusCycle` restaurava `focus_manifest_menu`, mas o alinhamento de boot em `default/src/core/main.js` lia só o default estático `option_7`, sobrescrevia e regravava o foco. O menu sempre voltava em Gráficos.
- Correção: o boot lê `bridge.getPreference('focus_manifest_menu')`; se for um id válido do manifest, vira `focusedMenuItem` e índice do controller; senão mantém `option_7`.
- Novo teste `default/tests/menuFocusRestore.test.mjs` (3 casos) executa o bloco real do main.js. `node --test` nos dois arquivos de teste do Default: 9/9 passam.
- `npm run build` do Default: atualizou `app/src/main/res/raw/app.html`.
- Dev preview (porta 1235): com `pref_focus_manifest_menu=option_2` e reload, menu volta focado em "Modo EV", sem erros de console.
- Não validado: build do APK, instalação e teste na central. Card ativo continua sem persistência (sem comando HU→carro conhecido; ideia descartada pelo dono).

## 2026-12-04 — TBT card apart from the theme + Telas revamp

- Telas rows renamed and aligned; TBT controls moved into a "Personalizar" popup with a live card preview.
- "Padrão do tema" removed; card placement no longer comes from the theme (ApexGT 130 → 80).
- New "Permitir que o tema use o próprio card" (default on, pref stored inverted).
- Validation: assembleDebug, assembleDebugAndroidTest, TbtHostCardPolicyTest and ServiceChoiceTest passed in an isolated worktree; emulator render checked. Not tested on the car.

## 2026-12-04 — Tanque pronto para abastecer como INFO no mecanismo de aviso

- Medido no carro (2 vezes): o botão da tampa adiciona `Msg_IP_Notification_Important_063` em `car.ipk_setting.alarm_his_info_list`; a lista é histórico (063 fica até reiniciar a central), então só a entrada nova dispara.
- Decisão do dono: usar o mecanismo de aviso (o popup do próprio carro aparece), mas com etiqueta branca INFO alternando com PRESS ⟲. O primeiro rascunho (popup desenhado pelo host) foi descartado antes de qualquer commit.
- Host: `RefuelReadyAlert.kt` + `InstrumentProjector2` (`refuelInfoActive` por 8 s ou até BACK, entra em `recomputeWarningState`; novo valor `warningKind` empurrado antes de `warningActive` e no snapshot). Aditivo ao contrato v1.0.
- Temas: Default 1.4.54 e Minimalist 1.0.16 com `.dashboard-warning-label.info` (branco) e texto INFO; título do Minimalist vira "Informação". `npm run build` dos dois ok.
- Testes (worktree descartável, HEAD f5fb318a + só esta mudança): `RefuelReadyAlertTest` 5/5, `ClusterWarningPolicyTest` 18/18. Suite completa: 1145 testes, 14 falhas fora desta mudança (13 precisam de `sh`, ausente no Windows; 1 hash de `ServiceManager.java`). `assembleDebug` ok com `-x installCarPlayAgentDependencies` após `npm ci` manual.
- Preview Default (1235) e Minimalist (1234) a 1920×720: INFO branco ↔ PRESS, volta a WARN vermelho com `warningKind='warn'`; sem erros de console.
- Instalado no carro 18:41 (APK de v10 91ba4278 + esta mudança; `app.html` do Minimalist 1.0.16 copiado para `files/themes/minimalist/`). Não validado ainda com o botão da tampa. Minimalist 1.0.16 ainda não publicado no catálogo.
- Doc: `docs/architecture/refuel-ready-alert.md`, `themes-contract-v1.md`.

## 2026-12-04 — Failed D3 projector create cleans up after itself

- `InstrumentProjector2`: a throw in `onCreate` (WebView before unlock) now runs the `onStop` cleanup and logs `projector_create_cleanup` before rethrowing; the orphan's watchdog no longer reloads every 15 s all trip.
- Validation: assembleDebug OK; unit tests 1152 with only the known Windows failures; car cold boot 23:48 showed the cleanup event, RETRY_1 success and zero watchdog reloads.

## 2026-12-05 — Durable D0 Android Auto link/video-focus trace

- `AndroidAutoNavigationMonitor` + new `AndroidAutoLinkTrace`: LinkCallback codes 1/2/3/14/15 go to cluster-diagnostics on change (`aa_link_status`, `aa_video_focus`, `aa_video_focus_request`, `aa_nav_focus`, `aa_wifi_error`, `aa_link_callback`).
- Validation: assembleDebug OK; unit tests with only the known Windows failures (new `AndroidAutoLinkTraceTest` 2/2); installed on the car 00:13, callback registered; link events not yet seen (no phone connected).

## 2026-12-05 — Refuel INFO ends 4 s after the unlock % reaches 100

- `RefuelReadyAlert`: `UNLOCK_PERCENT_PROPERTY_ID = 0x214053fc`, `parsePercent`, `decide` (4 s after 100 %, 5 s with no reading, 30 s cap); `INFO_MS` removed.
- `InstrumentProjector2`: `refuelInfoJob` polls the % only while the INFO is up; ends with `immediate = true`; cancelled on BACK and teardown.
- Docs: `refuel-ready-alert.md` updated with the % signal and a "future own notifications" section.

## 2026-12-11 — CarPlay: route guidance without a maneuver distance

- `CarPlayHudPolicy.textDirections`: a guiding state with a road is a route even with no distance (or an unknown unit); published with an empty distance, never a guessed one. Aims at Google Maps over CarPlay (reported to send road + maneuver only). Arrows and the D3 map request now follow such a route.
- Validated: CarPlay guidance/map/HUD unit tests (82) + assembleDebug. Not tested with Google Maps on an iPhone.

## 2026-12-07 — AA map: retry a dropped or never-live D3 stream

- AndroidAutoClusterController re-requests the CLUSTER stream when the Service leaves LIVE mid-route, when a stall restart does not come back, or when a request is not LIVE 10 s after delivery; 5 s/10 s first, backing off to once a minute while the map is still wanted (AaClusterStallPolicy.dropRetryDelayMs).
- Durable `aa_cluster_state` (Service state + reason, demand inputs on a drop), `aa_cluster_drop_restart`, `aa_cluster_drop_resumed`.
- Field cause: map stops 12-05..07 with AA still guiding and owning navigation; 12-06 18:20 never went live. Not the boot race.
- Validated: AA cluster unit tests (60) + assembleDebug in a build worktree. Not yet tested on the car.

## 2026-12-06 — Map card-edge fade shows the insets, not the car gauges
- MapInsetFade redraws the native masks over the AA/CarPlay map fade band (ea87d6ad). Tests 25/25 + assembleDebug in a clean export; not on the car yet.

## 2026-12-06 — Impulse starts at system ready (AA map boot race)
- New `EarlyStartListenerService` (directBootAware no-op listener, auto-enabled via Shizuku); `App` defers start-up to the boot broadcast on an early start; `BootReceiver` runs it.
- Fixed the attach-time mount (StrictMode on the loopback socket; telnet read stopping at the login prompt → `executeUntilMarker`); script ignores SIGHUP; `aa_early_mount` event; startup apps wait for the mount retry.
- Validation: assembleDebug + unit tests (known 3 failures only); car cold boot: Impulse 8.96 s, MOUNT_EARLY 10.33 s (result=1), AA 13.85 s (d016fd5d).
- Committed MainScreenGate (78dfc5c0): close on a live map not yet observed on the car.

## 2026-12-06 — CarPlay early mount; self-compile without -f
- `CarPlayEarlyMount` + `carplay-early-mount.sh`: CarPlay patches + cluster helper bound at Impulse start, before the CarPlay processes; plan recorded by `ensureMounted`; CP_LATE/CP_RACE keep the reload path (de7eda1b).
- Post-install self-compile no longer forces (`-f`): a reboot during it left no compiled code and delayed Impulse 7 s (boot 11:19, both mounts LATE).
- Validation: unit tests (known 3 failures only); car boots 11:29 and owner's 13:53 with iPhone: CP_EARLY, no host reload, CarPlay and AA D3 maps live, no CarPlay restart.

## 2026-12-07 — qcarcam direct-client probe (no app change)

- Added `scripts/experimental/qcarcam-direct-probe/` (probe C source, bench script, README) and `docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md`.
- Validated on the car (root telnet): ION and AHardwareBuffer buffers, 30.0 fps, 3 interleaved bench rounds; frames verified as images. No Gradle build (no app code touched).
- Follow-up: added `gl_sample.c` (EGLImage test) and `nstest/` (namespace test); both run on the car, results in the report. Still no app code changed.

## 2026-12-07 — In-Impulse direct camera path

- Added `camera-native/` module (JNI `libimpulsecam.so` + `AisCamera`); AIDL `openDirect()`/`directBuffers()`.
- `CameraFeedService` serves direct mode; `CameraSource` prefers it with durable-logged fallback; `GlFanout` samples EGLImage buffers.
- Fixed ack-ordering bug found on the car (15 → 30 fps).
- Validation: `:app:assembleDebug` OK (CarPlay npm tasks skipped); `:app:testDebugUnitTest` 1172 run, 11 failed, all unrelated (Windows `/bin/sh`, steering pinned hash); on-car harness 30.2 fps, correct image. Installed-app test not done.
- 2026-12-08 on-car validation of the installed app: direct mode live; A/B 44.0% → 14.1% total CPU; fixed a durable-log key collision (cbd4445a, not yet installed).

## 2026-12-08 — Câmera menu in Minimalist (bridge 1.0.4)

- Added `setClusterCamera` and `ClusterCameraHost`: car camera on a Surface under the theme WebView
  on D3, fed by the existing `CameraSource` → `GlFanout` path. `GlFanout` accepts surfaces it does
  not own; the camera is now shared by the stream hub and the cluster.
- Minimalist 1.0.10 (numbered 1.0.17 while uncommitted): new menu item "Câmera" (360°/Principal, Direita/Centro, Sobrepor mapa,
  Sempre visível, Voltar). Bridge contract stays v1.0; the item is hidden on older apps.
- Passed: `dev/check-minimalist-camera.mjs`, `:app:assembleDebug`, theme build, browser simulator
  (right, centred, config menu, map on/off) with a stand-in picture.
- `:app:testDebugUnitTest`: 1172 run, 14 failed, 1 skipped. Failures are in `CarPlayBootstrapRootTest`,
  `CarPlaySafetyPublicationGateTest`, `CarPlayResidentProofTest` (IOException starting a host process
  on Windows) and `SteeringWheelNativeConfigSourceContractTest` (source hash); none of those sources
  were changed. Gradle was run with `-x installCarPlayAgentDependencies` (`npm` does not start from
  Gradle on Windows; `node_modules` already present).
- `cluster-widgets` `npm run check` stops at `check-ac-focus-themes.mjs` (outdated version pins and
  CRLF checkout). Its scenarios pass with both normalised.
- Not tested on the car. Not installed, committed or published.

## 2026-12-08 — Câmera menu follow-up (owner requests)

- Centro now fills theme.xml `AppDefaultPosition` (1920×596): width matched, top and bottom cropped.
- Centro keeps the options visible on the right (OK moves focus into them); the "OK para config"
  popup remains only with the camera on the right.
- Added "Ambas" (360° + Principal side by side, host variant `full`).
- Passed: `dev/check-minimalist-camera.mjs` (now compares the centred rect with theme.xml),
  `:app:assembleDebug`, theme build, browser simulator with a stand-in picture. Unit tests not rerun.
  Not tested on the car.

## 2026-12-08 — Centred camera follows the map area (owner request)

- Replaces the XML `AppDefaultPosition` rect: full width between the theme's bars (1920×720 with the
  default settings), stopping at x=1498 on the car's own card, with a fade to black at that edge.
- Theme only. Passed: `dev/check-minimalist-camera.mjs` (keeps 1498 in step with
  `AaClusterVideoHost`), theme build, browser simulator (bars hidden, bars shown, car card).
  Not tested on the car.

## 2026-12-09 — Camera position could not leave Centro on the car

- Wheel keys reach `handleSteeringWheelKey` twice; the 50 ms debounce stopped covering the copy once
  the right-hand shade made the first call slow, so ENTER toggled the position twice. Debounce now also
  restarts at the end of the handler; shade masks cached per rect.
- Theme only (Minimalist main.js, cameraScreen.js). Passed: simulator with slow mask + doubled keys,
  `dev/check-minimalist-camera.mjs`, theme build. On the car: theme copied (md5 0b67083e…), Impulse
  restarted; the owner has not confirmed the keys yet.

## 2026-12-09 — Camera: no loading text, timed notice, "Direções", map kept running

- Minimalist: loading text removed; "oculta pelo mapa" fades after 4 s; option "Direções" (ocultar /
  compacto / padrão) for Centro + Sobrepor mapa; the map is stopped only while the camera is pinned.
- Theme only (no bridge/contract/Kotlin change). Passed: `dev/check-minimalist-camera.mjs`, theme build,
  simulator. On the car (md5 be124679…), not yet confirmed by the owner.

## 2026-12-08 — Refuel INFO closes 500 ms later

Owner request: `AFTER_UNLOCK_MS` 4000 → 4500 and the no-reading fallback 5000 → 5500. BACK still
closes at once. `RefuelReadyAlertTest` 10/10; not installed or seen on the car.

## 2026-12-08 — Camera menu installed on the car

- `pm install -r -t` of the debug APK, Minimalist 1.0.17 copied over 1.0.15, `compile -m speed`.
- On-car checks: right 360° and centred Principal screenshots from display 3; `cluster_camera` /
  `camera_stream mode=direct state=live` events; no crash entries.

## 2026-12-08 — Camera menu, second round (owner requests)

- Minimalist (still 1.0.10): centred camera gets black side bars and deeper fades; the options use the
  Ajustes slot and classes (plain menu when centred, popup box when on the right); "Sobrepor mapa"
  applies only to Centro, the right camera always shows and never stops the map.
- A warning no longer removes the centred camera: the app ends it at x=1498 and fades it out over the
  native masks like the map (`ClusterCameraHost.setCarArea`, `GlFanout.setEdgeFade`, camera surface
  now translucent).
- Passed: `dev/check-minimalist-camera.mjs`, theme build, `:app:assembleDebug`, browser simulator.
  `:app:testDebugUnitTest`: 1172 run, the same 14 Windows failures as before, 1 skipped.
  Not committed, not installed on the car.

## 2026-12-08 09:11 — Camera second round installed on the car

- APK + Minimalist 1.0.10. Camera live; full-screen crop/fade follows card 0 in the logs; wheel keys ok.
  Warning, right-over-map and popup not checked on the car. Dexopt left at `quicken` (see HANDOFF).

## 2026-12-08 evening — Camera sizing (owner, after seeing it on the car)

- Full screen was cropped too much at the top: the centred picture is now whole, at the full height of
  the map area, in the middle, with black sides it fades into. Right position: narrower column
  (560 px) with black above and below. "Ambas" is offered only for Centro.
- App: the full-screen picture is recognised by being centred; beside the car's card / a warning it
  fades out between x=1344 and 1498 without being resized.
- Passed: `dev/check-minimalist-camera.mjs`, theme build, browser simulator. APK built in a temporary
  copy (another session had unfinished edits in the checkout). Theme not copied to the car; the app
  changes reached it through another session's 21:33 install.
- ~21:42: theme copied to the car (md5 match), camera live.

## 2026-12-08 night — Soft edges for the side camera (owner request)

- Direita: nothing black painted around the picture; the app fades it to transparent on its left
  (the theme mask's curve) and 48 px at top and bottom. Centro unchanged.
- Passed: `dev/check-minimalist-camera.mjs`, theme build, simulator DOM check of both positions, the
  new shader compiled and sampled in WebGL, `:app:assembleDebug` (APK md5 7f950b69...). Unit tests:
  1172 run, 14 failed (the CarPlay / steering-wheel ones that already fail on Windows), 1 skipped.
  Not installed on the car (installed 21:55, below).
- 21:55 app and theme installed. 22:00 theme fix after the owner looked: the theme's right-hand black
  fade is back, with the picture coming out of it; "OK para config" hides 5 s after arriving.
  Checked in the simulator (stand-in picture, hint timing) and `dev/check-minimalist-camera.mjs`;
  on the car the camera is live. Warning fade over the full-screen camera still not seen.

## 2026-12-08 — Camera detection + night enhancement probe (probe only)

- Added `scripts/experimental/camera-detection-probe/` (TFLite detector runner, Mirage runner, Zero-DCE++/LUT bench,
  PyTorch-free Zero-DCE++ loader, render helpers) and `DOCS/handoff/CAMERA-DETECTION-PROBE-2026-12-08.md` with images.
- Measured on the car with real frames: YOLOv8n/YOLO11n at 320/416 on GPU/CPU/NNAPI, EfficientDet-Lite0, Mirage,
  LUT vs Zero-DCE++. Validation = these on-car runs plus PC cross-checks (TFLite output vs PyTorch; C vs numpy Zero-DCE++).
- No app code, no install, no Gradle build or unit tests (nothing in the app changed).

## 2026-12-09 — Camera: night enhancer + people/animal/vehicle highlight (options, off by default)

- New options in Configurações → Segurança: `cameraEnhance` and `cameraDetect` (`CameraVisionSettings`). Both off by default; off, GlFanout draws as before.
- Enhancer (`CameraToneCurves` + GlFanout effects shader): per-tile curves (gamma by darkness, local equalisation, soft knee against bloom, black point), ~3 Hz from a 160 × 64 readback, smoothed.
- Detector (`CameraDetector`, `CameraDetections`): YOLOv8n-seg 320 fp16 on the TFLite 2.16.1 GPU delegate, ≤10 Hz, tracker 2-of-3 + 350 ms hold. Mask tint + brighten + outline, label chips "pessoa 82%". Rear pane only. Model in the APK (6.9 MB, AGPL-3.0 notice); APK +11.7 MB.
- Validation: `:app:assembleDebug` and `CameraVisionMathTest` (9 tests) passed. On the car via the off-app harness (stored frames, no install, no camera): GPU = CPU output; 1800 runs at 10 Hz with no hang; +25 % of one core with both options on; model load 2.0–2.4 s with the GPU cache (14.6 s cold); day frame unchanged. **Not installed; not seen with the live camera.**

## 2026-12-10 — Camera vision v2: SUV found, thin outline, options in Minimalist

- Owner on the car: a dark SUV not highlighted; border too thick and noisy; wants the options in the theme only.
- Detector input shrunk with 4 bilinear taps per pixel (`camDet` programs): on the owner's frame one tap scored the SUV 0.32, four taps 0.44. Score cut-off 0.30 for every class (vehicles were 0.40).
- Mask 160 × 160: the instance logit interpolated between the 80 × 80 protos, 0.5 on the edge; 40 % of the last mask kept; boxes eased 0.6 per run; box crop padded 3 input px. Shader: thin outline where the mask crosses 0.5, fade carried in rgb.
- Bridge 1.0.5 `setClusterCameraVision(enhance, detect)` (additive); the two switches leave Configurações. Minimalist 1.0.11: Câmera / Posição / Sempre visível / Avançado; Avançado popup = Sobrepor mapa, Direções, Melhoria noturna (Sim), Detecção de objetos (Não), Voltar; BACK leaves the popup first. "OK para config" no longer sticks when centred.
- Validation: `CameraVisionMathTest` 9/9; `dev/check-minimalist-camera.mjs` ok; Minimalist dev preview (keys driven); harness on the car with the new APK: SUV now "carro 40%" with the thin outline (`DOCS/handoff/camera-detection-probe/app-detect-v2-suv.png`). Installed 09:37 (clean worktree build) + theme 1.0.11; theme sent enhance=true detect=false. Not yet seen live with detection on.

## 2026-12-10 — Camera effects on the cluster only; detection loading chip

- Owner: recordings must keep the raw camera (effects, if ever, as post-processing); show that detection is loading.
- `GlFanout`: enhancement, mask and labels only on outputs Impulse does not own (the cluster's `ClusterCameraHost` surface); hub subscribers (impulse-home widgets, recorder) get the plain camera; nothing computed while only subscribers watch. "Detecção iniciando" chip (pulsing, top right of the rear picture) while the model loads (`CameraDetector.ready` / `failed`).
- Validation: harness on the car with `FX_SUB=1`: cluster output has chip at 1 s and the outline at 8 s, subscriber output identical in both runs and plain. Installed 10:06 (clean worktree build), no crash; not yet seen live.

- 2026-12-10 13:43: detection loading chip moved to the bottom centre of the picture, above the theme bottom bar (was hidden at the top right). Harness-checked, installed.

## 2026-12-08 — Overscan reverted while the car is off

- `BottomBarService`: all its `wm overscan` writes go through `writeOverscan`; 0 while `car.basic.engine_state` means main screen off, restored when it is on. Durable event `bottom_bar_overscan_power`.
- `BottomBarBootReceiver`: no longer writes overscan at boot; the service does it once the bar is up.
- Validation: `:app:assembleDebug` passed. `:app:testDebugUnitTest`: 1172 run, 11 failed (CarPlayBootstrapRoot / CarPlaySafetyPublicationGate: no `/bin/sh` on Windows and shell transport; SteeringWheelNativeConfigSourceContract: hash mismatch), none in the changed code. Not installed or tested on the car. Gradle run with `-x installCarPlayAgentDependencies`.

## 2026-12-11 — Minimalist camera "Mostrar"; "Turn-by-turn" label
- "Sempre visível" -> "Mostrar": Neste menu (default) / Em curvas / Ponto cego / Ambos / Sempre (Centro only). A saved "Sempre visível = Sim" becomes "Sempre". "Direções" renamed "Turn-by-turn".
- Em curvas: turn light (ignored with hazards) or wheel >= 60 deg (off below 40). Ponto cego: `bsdLeft`/`bsdRight`. Both stay 3 s after the cause ends. A called side camera hides the screen in the right slot.
- App: four read-only keys added to `ThemeBridgeImpl.getAvailableKeys()` (turn lights, hazard, steering angle); contract doc and THEME_GUIDE updated.
- Validation: `node cluster-widgets/dev/check-minimalist-camera.mjs` ok; browser simulator (doubled keys, fake car values) ok; `npm run build` ok.

- 2026-12-11: camera detection parked (DETECTION_ENABLED=false); night enhancer de-bloom (CameraVeil, curves EQ off, target 0.30, unsharp). Tests 10/10, harness on car, installed 10:59.

## 2026-12-11 — Max AC na partida a frio

- Causa: o Max AC só era avaliado na transição de `driving_ready` para ligado; o app sobe (~13 s) com o carro já pronto, então a transição nunca chegava (cluster-diagnostics de 09–11/12: toda partida a cortina dispara por `driving_ready_poll`).
- `ServiceManager.scheduleMaxAcStartupCheck()`: leitura ao vivo de `driving_ready` 20 s após o init; se ligado, avalia o Max AC (uma vez por processo). O evento continua avaliando; `!isMaxAcActive` evita duplicar.
- `inside_temp` nulo/não numérico agora reentra no mesmo retry (5×1 s) em vez de sair calado.
- Traces duráveis: `max_ac_startup_check`, `max_ac_activate`, `max_ac_skip` (reason `below_threshold` / `already_active` / `temp_unavailable`).
- Validação: `:app:assembleDebug` ok; instalado no carro (push + `pm install -r -t`, compile speed). No carro: `max_ac_startup_check ready=true` e `max_ac_skip insideTemp=25.0 reason=below_threshold threshold=35.0`. Ativação real não exercitada (cabine abaixo do limite). Testes unitários não rodados.
- Cortina do teto 11/12 10:12: não é bug — janela de fechar 09:00–18:00 ativa, abrir usa o padrão 18:00–09:00.

- 2026-12-11 17:31: SCI (CVPR 2022, MIT) on the night camera after the de-bloom, luma gain, night-gated; tests 11/11, harness on car, installed.

- 2026-12-11 18:01: Minimalist 1.0.12: "Detecção de objetos" row removed, always sends detect=false; check script ok; on the car (theme files + reinstall of the same APK to reload), theme sent enhance=true detect=false.

## 2026-12-11 — Camera card-edge fade: car's gauge showed through with a warning up
- Cause (from the cluster-diagnostics order of events, not seen on the OEM layer): with a warning already active at theme load, `cluster_camera card_edge faded=true` comes ~0.4 s after `PAGE_STARTED`, before the native masks are visible (they wait for `onPageFinished`), so `MapInsetFade.capture` returned null and the faded band stayed transparent.
- Fix: `ClusterCameraHost.masksChanged()` (150 ms debounce) copies the insets again; called from `InstrumentProjector2.updateNativeMaskViews()`. AA/CarPlay maps untouched (same weakness possible, not reproduced).
- Validation: assembleDebug OK; installed 17:29 and 18:03 (with `logInsets`). Owner: fine on the 18:03 build; cluster-diagnostics with a warning up shows the insets copy 144x720, bottom strip 100% opaque. Not seen on the OEM layer by me (screencap does not show it).

## 2026-12-13 — Max AC: limite, saída manual e rótulos

- Limite: a tela mostrava 34 °C (padrão dela) sem valor salvo e o serviço usava 35. Agora os dois usam 34 (`MaxAcPolicy.DEFAULT_START_TEMP`). Em 13/12 13:05:52 o sensor do carro deu 35,0 na partida.
- Mudar ventilador/temperatura (barra, tema, volante, Impulse Home ou botões do carro), desligar o A/C ou ligar o AUTO encerra o Max AC, mantém o que foi escolhido e restaura o resto. Antes só algumas telas cancelavam, e o ajuste automático desfazia a mudança (log de 13/12: 7→5 às 13:06, de volta a 6 às 13:08).
- Snapshot de outra viagem é descartado (13/12 restaurou 23,5 no lugar de 24,5). Temperaturas automáticas em passos de 0,5.
- Estado visível: `maxauto` também nos snapshots do tema; pill MAX depois de RECYCLE (Minimalist); MAX à esquerda do ventilador na barra v2; MAX AUTO ON no menu A/C; chave `app.impulse.max_ac_active` para o Impulse Home (aditiva).
- Traces: `max_ac_end` (reason/source/key/value) e `max_ac_temp`.
- Validação: `MaxAcPolicyTest` 10/10; suíte completa: 15 falhas fora desta mudança (14 por `/bin/sh` ou CRLF no Windows, 1 `CompatTranslationLayerTest` com a bridge 1.0.5); renders no emulador (`renderMaxAc`) e tema no simulador. `check-ac-focus-themes.mjs` falha em "live telemetry subscription" (não investigado).

## 2026-12-12 — Minimalist 1.0.13: shorter side fades on the principal camera
- "Principal" centred: fade 10% left / 16% right (was 22/22). Other views unchanged. Not installed on the car.

## 2026-12-12 — Cluster camera: side-by-side without the centre strip
- Flanks only while side-by-side is held (app). Not installed. Soft switch confirmed to do nothing with the 360° screen closed.

## 2026-12-14 — Minimalist 1.0.15: shorter "Principal" fades, side-by-side without the strip

Committed set: the two 2026-12-12 entries above. A "Lateral" choice cut from the 360° view was built and
removed at the owner's request (they want the car's real side camera, which needs the 360° screen open).
