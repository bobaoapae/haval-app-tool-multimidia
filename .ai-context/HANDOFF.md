# ApexGT navigation card position; two stale CI tests — 2026-12-18

- Draft PR v10 -> `bobaoapae/preview`: #178. Its images live on the fork branch `pr-assets/v10-preview`; keep that branch.
- Owner approved fixing three points found while preparing it. Branch `fix/v10-apexgt-card-and-ci-tests`, for v10.
- Card: since 2026-12-04 every theme had it at y = 80, over ApexGT's drive mode ("NORMAL"). The default Topo position now uses the theme's `<TurnByTurn x/y>` again (ApexGT 130; Default and Minimalist 80). No theme, bridge or contract change. See `docs/architecture/tbt-host-card.md` §4.1, §11.
- `check-cluster-visibility.mjs`: the Minimalist sandbox also loads `getBarInsets`.
- Virtual cluster regression: new `MainScreenGate` fake, plus a check that each engine state reaches it once.
- On Windows, run these two checks on an LF checkout with JDK 17: with CRLF files `check-ac-focus-themes` fails ("live telemetry subscription"), and JDK 11 stops the Java one.
- Risk: a third-party theme with `owner="host"` and its own `x`/`y` now places the card there (clamped to the safe area).
- Tests: see `CHANGELOG-AI.md`. Next: CI on PR #178; on the car, the card on ApexGT over the map.

# Tank size change did not reach an open cluster — 2026-12-18

- Bug (from PR #29, kept in #32): `prefsListener` in `InstrumentProjector2.kt` handled the two tank keys inside a block whose key list did not include them. A new size (manual, or a model recognised late) only showed after the theme reloaded.
- Fix: both keys added to the list. New `ClusterPreferenceListenerTest` checks that every key handled in the block is listed. Branch `fix/v10-tank-size-live-update`, for v10.
- Seen on a temporary emulator (patched `simulator` build, fake car and FDBus data): Default 48 -> 44 L live; ApexGT and Minimalist 44 L at 55; speed 100 on the fallback, 97 from FDBus, 100 again when it goes; key alert on display 0 only, nothing in the three themes.
- Not tried on the car. The project's own `simulator` build cannot show the cluster: it never sends the EV/drive mode values (`NumberFormatException` in `MainMenu`).
- Owner: the key alert (PR #31) stays as it is, on display 0 only; legacy themes are no longer used (PRs #29-#32 did not change them).
- Owner: keep the manual tank size setting (PR #29) for now. Automatic detection has no 61 L (HEV2 MY26), and no confirmed code for the HEV2 Flex (55 L).
- For the owner to try: AVD `Impulse_v10_teste` (patched simulator build, fixed fake data).
- Tests: see `CHANGELOG-AI.md`.

# Tank size sent to the themes (`fuelTankLiters`) — 2026-12-18

- Owner: the themes get a tank size variable set by the backend, default 60 L, 55 L where it applies.
- App: `control('fuelTankLiters', …)` in the page-load snapshot and when the model or the manual value changes. An unrecognised model is now 60 L (was 55); known codes keep their size in `FuelTankPolicy`.
- Themes: litres = `fuelPercent` × `fuelTankLiters`, the same sum as the dashboard card. Default 1.4.55, Minimalist 1.0.17 (info screen), ApexGT 1.0.22. ApexGT's build also picked up the shared text-only turn card fix that was already in v10.
- Removed: PR #29's `fuelVolumeLiters` and the HEV2 curve from ClusterService message 113 (`clusterFuel113`). Trade-off: the HEV2 no longer uses those measured points, so cluster and dashboard agree but follow the percentage.
- Contract: additive `control()` key, no version change. Older themes keep 55 L until updated; Minimalist and ApexGT reach cars only from `bobaoapae/preview`.
- Files: `FuelTankPolicy.kt` + test, `FuelTankSettings.kt`, `InstrumentProjector2.kt`, `ServiceManager.java`, `ClusterMsgData.java`, `BottomBarUI.kt`, `DashboardCardLayout.kt` + test, the three themes, `THEME_GUIDE.md`, `themes-contract-v1.md`, version pins in `check-ac-focus-themes.mjs` and `check-package.mjs`.
- Tests: see `CHANGELOG-AI.md`. Next, on the car: same litres on cluster and dashboard in the three themes; change the manual value with the cluster open.

# One speed source; "Ajuste de velocidade" removed — 2026-12-18

- PRs #29, #30 and #31 are merged into v10 on GitHub (23063d555). Branch `feature/v10-single-speed-source` is this change and the tank size one on top. Not installed.
- Owner: the new FDBus speed replaces the old formula everywhere, in the backend, and the adjustment setting goes away.
- `VehicleSpeed` feeds the cluster, themes, HUD arcs, radar (diagnostics path too) and the dashboard card. Moving/parked checks and trip distance still use the SDK speed.
- v1.0 themes keep their formula; the bridge sends `ClusterSpeedPolicy.themeInput`. See `docs/architecture/themes-contract-v1.md`. The theme edit from PR #30 (`selectedVehicleSpeed`) was dropped.
- `SpeedSelection` cross-check: the allowed gap now grows 3 % with speed. With the owner's HUD reading (100 at a real 94) the original limits dropped a healthy signal.
- Tests: see `CHANGELOG-AI.md`. `check-cluster-visibility` already fails on v10 (`getBarInsets`, stale test) and will turn the preview PR red.
- Fallback (PR author, via the owner): FDBus can take a while to deliver in rare cases, so the old 1.07 formula (`ClusterSpeedPolicy.displayed`, without the adjustment) covers a missing or late signal. It replaces PR #30's `raw * 1.03 + 1.8` estimate, in the cross-check too.
- Risk: on PR #30's HEV2 the fallback may read up to about 2 km/h over the gauge near 100.
- Next, on the car: compare cluster, HUD and dashboard at 60/100/120; start without FDBus; a radar over the limit; the three v1.0 themes.

# Minimalist camera: Mostrar reduced to two options; guide lines retry — 2026-12-18

- Owner: the side camera sometimes stayed up without "Sempre"; keep it simple. Minimalist 1.0.16: Mostrar = Neste menu (default) / Sempre; the whole row is greyed out and skipped when the camera is not centred (Sempre is centred-only; OK did nothing on the right, owner 2026-12-18). Em curvas / Ponto cego / Ambos removed with `cameraTriggers.js`; a saved old value falls back to Neste menu. Bridge and contract unchanged (the turn light / steering keys stay in the app for other themes).
- Guide lines late in R: see `docs/architecture/camera-vision.md` (2026-12-18). The write tool repeats the write; failed writes retry after 1 s x3; log gains `tries` / `sinceWantedMs`.
- Tests: `check-minimalist-camera.mjs`, `CameraGuideLinesTest`, `CameraViewTest`, `CompatTranslationLayerTest`, `:app:assembleDebug` OK. Theme built to `Themes/v1.0/minimalist`. Installed on the car 2026-12-18 (app 09:31, theme 09:42, in P); the owner tested it and asked for the push.
- Next: read `camera_guide_lines` `sinceWantedMs` after real reverse manoeuvres (not yet read: nothing driven in R since the install).

# Side camera stayed up during the fuel-door popup — 2026-12-14

- Cause: `alarm_his_info_list` is only pushed on a change, so the first 063 after an app start was taken as the baseline and raised no INFO (car, 18:26:53).
- Fix: `seedAlarmListForRefuel()` in `InstrumentProjector2.kt` reads the list before the car changes it.
- Tests: `RefuelReadyAlertTest` OK in a clean copy (HEAD + this edit). Not tried on the car by this session.
- Next: check on the car after a head-unit restart (063 stays in the list until then). The warning-visibility session is putting the edit in its own car build.

# Warning badge follows the car's own card — 2026-12-14

- On the car since 18:43 (P): same code as df492bbb (CarPlay turn card and `seedAlarmListForRefuel` included) + this change. Committed on v10.
- Files: `projectors/CarWarningCard.kt` + test (new), `RefuelReadyAlert.kt` + test, `ServiceManager.java`, `ServiceManagerEventType.java`, `InstrumentProjector2.kt` (event, recompute, clear re-check, `carCard` log field, `watchCarCardForRefuel`). Doc: `docs/architecture/cluster-warning-visibility.md`.
- Park: `DRIVES_BADGE = false` in `CarWarningCard.kt`. Revert: drop the files/hunks above.
- Commands: `oatdump` of two OEM services (read-only), `setprop log.tag.ClusterService V` (reset), focused unit tests 42/42 (full suite not run), `:app:assembleDebug -x installCarPlayAgentDependencies`.
- Not tested: two separate cards queued, driving, power-on with cards already up, head unit asleep and back. Driving-assist popups are not in this signal (they never raised the badge).
- Fuel door: INFO on every press. Weak spot: pressed while already unlocked, the % only dips to 99 for <0.3 s; a missed read would show WARN.

# Camera guide lines in reverse and 360° — 2026-12-14

- Owner request: keep the path lines in R and on the 360° view; hidden only on "Principal" out of R.
- Files: `CameraGuideLines.kt`, `ClusterCameraHost.kt`, `CameraGuideLinesTest.kt`, `docs/architecture/camera-vision.md`. Theme unchanged.
- Risk: the switch takes 1–2 s, so lines appear a moment after changing view or gear. Hub widgets showing 360° are not covered.
- Installed 2026-12-14 17:59 (P), worktree build of 5838feef + these files only (no CarPlay WIP). Seen on the car: lines back on the 360° view. Next: check Principal (hidden), Ambas (shown) and R.
- Validation: `CameraGuideLinesTest` 3/3 and `:app:assembleDebug` OK (`-x installCarPlayAgentDependencies`); 360° seen on the car.

# Modo Concessionária and HUD — 2026-12-14

- HUD overlay and radar alert stayed on in the mode; fixed (files: `StealthModeManager.kt`, `ServiceManager.java`, `HudOverlayController.kt`). Not installed.
- Risk: at each boot in the mode the whole off-list is written again (same values as on enter; the exit snapshot is untouched).
- Next: install, then on the car enter the mode with a HUD style and radar on, confirm the HUD is factory-only, exit and confirm both come back.
- Commands: `gradlew :app:testDebugUnitTest :app:assembleDebug -x installCarPlayAgentDependencies` (11 test failures, none from this change by location).

# 360° camera view on open — 2026-12-12 (v10 dfa562c9) + 2026-12-13 button-only change (v10, installed)

- 2026-12-13 owner: when the car opens the camera by itself it must keep the car's own view, so the general setting is REMOVED (code, UI, `AVM_DEFAULT_VIEW`). Only a wheel-button open with a view chosen for that button changes it; theme `TRIGGER_AVM_CAMERA` (button 0) keeps the car's view. Built in a throwaway worktree `../haval-cv-build` (HEAD + only this change, so the Minimalist session's uncommitted `showSides` hunks stay out): `CameraViewTest` 7/7, `assembleDebug` OK. Installed on the car 2026-12-13 13:18:22 (after the Minimalist session's hold test). Car prefs: `avmDefaultView=sides` left in haval_prefs, now unread (remove with the edit + `kill -9` trick if wanted), `steeringAvmView_b1_short=sides` with button 1 short = `open_avm_once` (set by the owner through the new pop-up, so the UI works).
- Worktree build trap: a fresh worktree needs `local.properties` and `scripts/carplay-native-analysis/agent/node_modules` copied from the main checkout, or `generateCarPlayBridgeAssetsDebug` fails.

- (2026-12-12, superseded) What: general setting "Vista da câmera 360° ao abrir" (Segurança; pref `avmDefaultView`) + per-wheel-button view for "Abrir a camera sem interrupções" (picking that action pops up the view list; prefs `steeringAvmView_b<1|2>_<short|double|long>`; "Padrão" = use the general setting). Never in R; side-by-side released (soft switch 0) on close or R.
- Files: `models/CameraView.kt`, `managers/CameraViewSelector.kt`, `managers/CameraViewTool.java` (root, app_process via telnet), hooks in `ServiceManager.java` (data-change gear + preview_status, OPEN_AVM_ONCE), `SharedPreferencesKeys.kt` (AVM_DEFAULT_VIEW), `BasicSettingsScreen.kt` (selector + dialog + 6 `avmViewPrefKey`s), `ThemeBridgeImpl.kt` (TRIGGER_AVM_CAMERA bug fix: `.key`, button 0), test `CameraViewTest.kt`.
- Validated: `:app:testDebugUnitTest --tests CameraViewTest` 7/7, `:app:assembleDebug` OK; installed 19:55 on the car. On car (stopped, P): theme TRIGGER_AVM_CAMERA now opens the camera; with `avmDefaultView=sides` the open applied side-by-side 1.3 s after open (readback 20, event `camera_view ok=true`); close → `soft 0` released; helper direct: side-by-side→front 9, right 12, sides 20, `sel 9` refused.
- Not validated: the Settings UI and pop-up on the car screen; a real wheel press with a per-button view; reverse gear path; which side 3/4 really is (labels "esquerda"/"direita" inferred). The installed build predates the `reason` label fix (compiled only).
- Car state left: `avmDefaultView=sides` set by hand in haval_prefs (owner's requested behaviour; change in Settings).
- Trap: editing haval_prefs.xml by hand — Impulse respawns seconds after `am force-stop` and writes its old in-memory map back. Edit, then `kill -9` the pid in the same command.

# Camera view control investigation — 2026-12-11

- Owner reports an unreleased AutoPanel feature: 4-camera mosaic (views switched ~200 ms apart, each tile labelled with its age) + a bar button for one view. Method unknown; lead = `tsh.reg` ExecCmd. See project memory `project-avm-view-control`.

- Question: can Android choose the 360° camera view? **Yes (proven 2026-12-11 18:20, car in P):** write VHAL `HUT6_SGL_VIEW_SEL` (557854845 / 0x2140307d) while the 360° screen is open: 1 = front, 2 = rear, 3/4 = the two sides; readback `HAP_FD2_SIGVIEWINDCN` becomes 9/10/11/12. Values 5–11, 15 and 0 were ignored in that layout. With the screen closed it does nothing. Write path: root `app_process` tool → `car_service` `ICarProperty.setProperty` (scratch prototype `AvmView`, not in the repo).
- **Side-by-side view (2026-12-12):** `HUT6_VIEW_SOFTSWITCHCMD` (557854773) = 1 shows both side cameras (readback 20); 0 goes back. `SEL=20` and `sys.avm.view_mode_state` 8–24 do not work.
- Impulse bug found, not fixed: theme bridge `TRIGGER_AVM_CAMERA` passes `OPEN_AVM_ONCE.name` but `SteeringWheelCustomActionType.fromKey` wants `open_avm_once`, so it does nothing. A direct IVC open is closed by Impulse in 0.2 s while stopped when `disableAvmCarStopped` is on.
- Full command inventory (view, open/close, display, touch frame, host `ExecCmd` numbers, do-not-call list): `docs/avm-camera-commands.md`.
- Not done: which side is 3 vs 4; switching speed (the 200 ms mosaic); values 5–11 from other layouts; touch frame `HUT32_*` untested; nothing wired into Impulse. No code changed.
- Earlier dead ends: `sys.avm.view_mode_state`, `preview_mode_state`, `radar_view_mode`, `sys.rvc.view_mode` 0..7 (2026-11-05) and `input keyevent` 768-775 (2026-12-11) do nothing. `HUT17_AVMSWTREQ` is probably an amplifier-frame audio signal.
- Trap: the cluster went black during the sweep because another session reinstalled Impulse at 18:21 (`app_start` in cluster-diagnostics), not because of the camera.

# Theme study handoff — 2026-10-12

## 2026-12-14 - Cartao de manobra do Waze (CarPlay) no cluster

Estado: codigo pronto (cluster e HUD), no v10; **instalado no carro 2026-12-14 18:27** (e258bffa + esta mudanca):
helper novo montado com `card=1`, socket `impulse_cp_card` aberto, HUD e projetores no ar, sem crash. Duas telas extras provadas no carro com o helper novo
montado a mao de manha; arquivos de teste removidos.
Recepcao, decoder e desenho do HUD provados no carro com a captura, sem iPhone.
Proximos passos (com o iPhone): rota no Waze, ver `carplay_turn_card` no log; sair e voltar ao
CarPlay; Google Maps deve manter o card normal; conferir o HUD no vidro; depois dirigir.
Riscos: iPhone recusar a segunda tela (cai para so o mapa); iPhone nao responder ao pedido de key frame.
Detalhes: docs/architecture/carplay-early-mount-cluster.md e tbt-host-card.md secao 13.
2026-12-14 23:43: teste com iPhone ok (Waze). 12-15 00:05 instalado e no v10 (copia limpa C:/wt-tc3 = 761ac903 +
mudanca de avisos de outra sessao + esta): card do cluster fechado em volta do conteudo (`compact`), HUD com seta sobre
distancia e "em seguida" embaixo (`stacked`, ate 0.8x). Visto no carro parado. Falta: dirigir; quadros de transicao do
telefone (587x167, 420x145) aparecem por ~0.3 s ao abrir.
12-15 00:10-00:17: gravacoes do cartao e do mapa completo (Waze, parado): cartao so tem imagem (sem SEI/dados);
mapa completo sem a pilula de manobra, com e sem a tela do cartao. Helper restaurado (url mapa, card=1, sem gravacao).
12-18 (dono: nome de rua longo deixa tudo pequeno; sem carro): cluster ate 640 px de largura na mesma escala (era 485);
HUD com pecas dimensionadas separadamente (seta/distancia fixas, linha longa ajustada ou omitida abaixo de 0.5x).
Testes ok; NAO instalado nem visto no carro. Ainda nao sabemos onde o Waze poe o nome da rua dirigindo.
Proximo no carro: rua longa no Waze; opcional testar tela do cartao mais larga (960x240) para o Waze nao encolher.

## Scope

Draft PR to `preview`, based on `681bf61f052f746ccd792d5186d88a9e20a28cfc`. Add Starlight revision 10 as a development-only study and explicit contract-fixture laboratory. Obsidian is being handled in a separate PR by the owner's existing workflow and is excluded from this Starlight change.

## Files and boundaries

- `cluster-widgets/dev/studies/Starlight/`: frozen visual modules/fonts/licenses, synthetic preview, read-only fixture adapter/renderer, tests and source provenance
- `cluster-widgets/index.html`: development-study links, outside the theme picker
- `.github/workflows/starlight-study.yml`: PR-only tests, read-only repository permission
- No `theme.xml`, OTA package, APK, host bridge, certificate, permission, projection policy or warning-policy changes
- PR152 and the AA integration remain independent

## Validation and remaining work

Local Node/Canvas suite and exact-preview Theme Lab checks are run against the combined tree; PR CI is the final browser/Android verification source. The local sandbox cannot launch Chromium or share its loopback server with the managed browser. A repeatable Playwright suite is included for CI. Do not describe browser checks as passed until the exact PR head's job succeeds.

The opaque ADAS overlap is an accepted visual choice. Native warning visibility remains unresolved: the exact-preview host does not enable native-card pass-through on `warningActive`, its managed-app width reduction does not clear opaque WebView pixels, and Default contains warning-aware right-side handling absent from this study. BSD and other assistance notifications do not all map to `warningActive`. READY/TSR/ESP foreground priority is documented but the physical diagnostic matrix remains unfilled. See the study README and composition report; do not infer vehicle safety from synthetic tests.

Next steps: establish native-alert composition; decide the bounded real-host port, including lifecycle/calibration/projection and explicit controls, before creating any installable artifact.

## Native steering preservation — 2026-10-25

Isolated change against preview `2d4e32e6`: preserve each live OEM selection when
short tap is native DEFAULT, including custom double/long combinations. Persist the
live choice before capture, guard observed races, and confirm system writes. Both
button settings show nonexclusive-action warnings. Stealth and tap dispatch/timing
remain unchanged; no bootstrap, UID, firewall, theme or migration changes.

Focused production-policy/source-contract JUnit suite: 33 tests passed with Java 11.
Resource XML and whitespace checks passed. On the isolated preview-based tree,
`:app:testDebugUnitTest :app:assembleDebug` passed with 596 tests (73 suites), no
failures/errors/skips; debug assembly used an external unsigned init script, with no
key generation. No isolated-commit hardware or visual UI validation claimed.
Settings has no atomic compare-and-set; double/long OEM overlap remains documented.

## PR #165 — revisão de durabilidade do backup

ServiceManager não considera mais getString igual como confirmação de disco.
Todo saveBackup precisa de commit() true antes de a política gravar 99.
Alterados somente o adaptador, dois testes existentes e documentação da correção.
Os testes mantêm cache e disco distintos, falham após atualizar cache e exercitam
segunda reconciliação, retry bem-sucedido e reinício com backups antigos/ausentes.

Validação atual: javac via módulo jdk.compiler (Java 21, source/target 11) e JUnit
4.13.2 executaram 37 testes das três classes SteeringWheelNativeConfig: cinco
falhas antes da correção, zero depois. git diff --check passou. A execução de
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon parou no download
da distribuição Gradle 9.3.1 (Network is unreachable), antes dos testes/build.
Os 596 testes históricos acima não foram reexecutados para esta revisão.
Não houve teste na central nem instalação; CI Android do novo head continua necessário.
# Global AC focus handoff — 2026-10-25

## Local review scope

Based on preview `2d4e32e6be039d6e741c5f764bf72ab34b92ede4`, branch `review/ac-focus`.
Bridge1.0.2 adds only global UI-focus read/save over the existing preference; v1.0
contract, generic scoped preferences and HVAC handlers stay compatible. Default1.4.44,
Minimalist1.0.4 and ApexGT1.0.16 use the API; older theme requirements remain supported.
Do not add a compatibility polyfill that falsely promises global persistence.

Changed groups: bridge/helper/tests; shared helper/browser mock; three-theme source,
versions and generated assets; Theme Lab checks; API/system docs. No bootstrap/Telnet,
firewall, steering integration, UID, signing or migration files belong to this change.

## Validation

Executed on this worktree using existing approved pinned dependencies:
- `npm run build --prefix cluster-widgets/source/v1.0/default`: PASS.
- `npm run build --prefix cluster-widgets/source/v1.0/minimalist`: PASS.
- `npm run build --prefix cluster-widgets/source/v1.0/ApexGT`: PASS.
- `npm run check --prefix cluster-widgets`: PASS (includes six helper/Default tests
  and ten global-focus scenarios, including actual arrow-before-late-mock interaction).
- `npm run check --prefix cluster-widgets/source/v1.0/ApexGT`: PASS (actual-menu AC
  focus, runtime, display/motion/speed/projection and package checks).
- Generated package byte-parity and `git diff --check`: PASS.

On this isolated preview-based tree, `:app:testDebugUnitTest :app:assembleDebug`
passed with 570 tests (71 suites), no failures/errors/skips, including the added
native Sport compatibility contract. Debug assembly used an external unsigned init
script; no key generation. No visual browser or isolated-commit hardware result is claimed.

## Distribution and next review

Default is embedded via APK raw HTML + manifest; Minimalist and ApexGT remain separate
OTA theme files and are NOT installed by an APK-only update. No ThemeManager or install
mechanism changed. Source plus generated artifacts must be reviewed together.

No push, PR, issue or release-branch mutation performed. Open PR162 overlaps shared
runtime/Default/Minimalist files; check merge interactions before any later publication,
without importing its unrelated changes. Parked head-unit checks still need both focus
values across updated themes/restart, first-arrow targets and unchanged long-key behavior.

### Native Sport compatibility evidence

SportRed/SportRedLite packages and native AcControlScreen are unchanged. The new
bridge persists the same LAST_CLUSTER_AC_CONFIG enum names already read/written by
the native screen; a focused source-contract/enum test checks this compatibility.
`sh cluster-widgets/Themes/validate_sport_themes.sh` passes for both immutable
0.16.44 packages. Starlight remains a development-only study, not an OTA consumer.

## PR166 follow-up — 2026-10-25

The telemetry handler still contained a legacy reset after the initial focus
restoration. This follow-up removes that reset and covers the actual seed and
subscription callback paths before the first arrow, not only the visual component.
Minimalist source/OTA version is now 1.0.5; contract v1.0 and bridge 1.0.2 are unchanged.

Changed: Minimalist main.js, source/OTA theme.xml, generated OTA app.html,
check-ac-focus-themes.mjs and these handoff/changelog notes. Default/ApexGT packages,
Android source and CI workflows are unchanged.

Validation: new regression demonstrably failed before fix, then all 46 focus
scenarios passed; aggregate npm check and normal Minimalist npm build passed;
source/dist/OTA parity verified. Host Python suite passed 6 tests including 15
inner Java lifecycle cases. Android test/build was attempted but Gradle download
failed with Network is unreachable, so those tasks did not execute. No physical
vehicle or rendered-browser test was performed for this follow-up.

Next: publish this scoped update to the existing PR166 after parent QA, then
verify the exact remote SHA and upstream CI. CI execution may require maintainer
approval. No standalone installer/APK or change to the installed vehicle is part
of this follow-up.

## Navigation chevron distance - 2026-11-10 (draft PR)

Base: public preview 16a5bef612171ed144f73e0dba7bf786e91c32ce. Narrow model fix:
keep AA guideMeters for non-AR styles without an override; reject stale distance;
preserve AR distance interpolation, explicit overrides and roundabout handling.
The reported symptom is an upright still arrow near turns in Navigation / large
arrow mode; this source-level defect has not been confirmed on physical hardware.

Changed: HudOverlayModel.kt, HudArArrowTest.kt and these handoff/changelog notes.
Three new tests cover the real no-override Navigation path; existing AR/roundabout
tests are retained. No renderer, geometry, thresholds, bridge, theme or CI changes.

Validation performed: historical Git source comparison, manual call-path and diff
review, git diff --check. Tests and compilation were deliberately NOT run; the head
commit contains [skip ci] to avoid triggering PR compilation. No vehicle access.
Commands used: git log/show/diff, source reads, branch/commit/push and draft PR API.

Next: maintainer review, then authorized CI/unit/build validation on the exact PR
head and separate physical HUD acceptance. Do not infer passing tests or installed
behavior from this static review. The PR must remain a draft until validation.

## Validação na preview oficial — 10/11/2026

Autorizada execução de testes e compilação sobre a árvore pública da preview mais
esta correção. Este novo commit não contém [skip ci], para acionar o workflow de
regressões do PR168. O código e os testes do HUD permanecem idênticos ao commit
7c565f2a. Nenhum workflow de release ou assinatura será disparado; sem veículo.

Resultados desta execução ainda pendentes. Usar somente o SHA e os relatórios da
CI desta árvore ao atualizar a validação pública. PR continua como rascunho.
Comandos: git diff/check/commit/push; consulta de runs/jobs da CI pelo GitHub.

## CarPlay test integration — 2026-11-12 (local branch `integration/carplay-v10`, not pushed)

Worktree `C:\Users\vanes\StudioProjects\haval-carplay-test`. Contents:

1. v10 `c93373e9` merged with rafaelcs28 `port/carplay-onto-v9` (netseek PR #16).
2. Rafael's two fixes from the `.149` diag line.
3. HUD referee change: the first source to share navigation wins (`docs/architecture/hud-guidance-arbitration.md`).

Files touched by the referee change:
- `hud/HudGuidanceArbiter.kt` (new)
- `hud/HudOverlayController.kt`
- `managers/AndroidAutoClusterController.kt` (v10 content plus `isNavigationActive()`)
- `navigation/CarPlayExperimentalHud.kt`
- `navigation/CarPlayHudPolicy.kt`
- tests: `HudGuidanceArbiterTest`, `CarPlayHudPolicyTest`, `AndroidAutoCarPlayRegressionTest`

Risks:
- PR #16 says the CarPlay preflight fails at boot on `.149`. The cause is still open (rafaelcs28 PR #5).
- CarPlay HUD text skips its earlier wait for confirmed-inactive AA. It is now shown whenever CarPlay is the first source guiding.
- The HUD owner switch was not exercised on the car. A trace is logged as `hud_guidance_owner` in cluster-diagnostics.

Next:
1. Build the debug APK (CMake, npm and python3 asset generation).
2. Install it on the car.
3. Test AA-only, CarPlay-only and the handover.
4. Propose the referee to Rafael on PR #16.

Commands run: `:app:testDebugUnitTest` (see CHANGELOG-AI), Python guard tests.

## CarPlay via the Android Auto approach — 2026-11-24 (local `integration/carplay-v10`, not pushed)

State on the car (192.168.33.x via HAVAL_SEEK):
- Debug build of 1f0c9930+ installed 11-22 18:36. Themes Minimalist 1.0.11 and ApexGT 1.0.20 were pushed into files/themes. Default 1.4.51 is only in the next APK.
- **The CarPlay bridge pref is OFF on the car** (carplayBridgeAutomaticEnabled=false), set by hand. See the blocker below.

Blocker found on the car (cold boot 11-22 18:38):
- com.ts.carplay maps its AirPlay libs at process start (pid start ~11.8 s; libs loaded by the bridge's first decision at 22 s), so it is never "cold" for the bridge.
- The paired iPhone keeps a DCM record, so quiescence is false (DCM_RECORD_NOT_RETAINED) and the bridge waits forever (CARPLAY_NOT_KNOWN_INACTIVE).
- Meanwhile CarPlayPatchManager defers its boot reload to the bridge (automatic_bootstrap_owner), so CarPlay runs that boot without the v14 HVAC/camera patches. With the code default true, this would happen every boot.
- Fix direction (not implemented): let the bridge piggyback the patch manager's existing boot restart. Arm the cold gate (opt-in nonce), then restart under the patch manager's current conditions, so the new CarPlay process waits at the gate and the bridge attaches cold. Or fall back to the normal reload when the bridge has not started an attempt within N s. Until then, the code default should be false.

Next:
1. Decide the default and the boot fix (above).
2. Test with a SIM iPhone: carplay_session, carplay_navigation, navigation_owner CARPLAY, HUD TEXT, theme TBT text, carplay_cluster_map_wanted.
3. Proposed follow-up: theme-agnostic TBT, so Telas can enable it and set size, position and style.

### Update 2026-11-24 18:30 — bridge boot handoff

- 4b48ceaa (installed 07:40): an idle automatic bridge no longer defers the boot patch reload. It arms `persist.haval.carplay.experimental_cold_hook` first (`prepareForPatchReload`).
- Car start at 18:11 proved it: the gate was armed, the patch reload ran (patches loaded; host 3902→7259), and the restarted host was **cold**. The bridge chose COLD_ATTACH, but it saw the host only at +5.5 s, and the attempt failed with "Conservative cold startup window expired" (proof deadline = start + 9 s). That failure opened the circuit for this revision.
- 71eafe40 (built, NOT installed; it includes the HUD session's 60d8dd6f): a 200 ms boost tick after arming, the md5 re-check skipped when already verified this boot, and durable `carplay_bridge_step` timings.
- To test: when parked, install + AOT + `pm grant ... ACCESS_FINE_LOCATION`. Then reset the circuit with `am broadcast -a br.com.redesurftank.havalshisuku.CONFIGURE_CARPLAY_BRIDGE -n br.com.redesurftank.havalshisuku/.broadcastReceivers.CarPlayBridgeBootstrapReceiver --ez extra_enabled true --ez extra_retry true`. The next car start is the test; read `carplay_bridge_*` events. The HUD session holds the car until "car released".

### Update 2026-11-25 08:45 — cold attach passes the gate

- Boots 11-24 19:13 (f463f903) and 11-25 07:43 still failed on time. Each cold/clear observation (visibility probe `am stack list` over telnet) costs ~0.8–1.9 s at boot, and the cold lease TTL is 2.5 s. Failures: "Fresh projection quiescence unavailable" (lease lapsed before launch's check) and "Injector launch deadline expired".
- 424b6561: COLD_ATTACH drops the serial proof after host_found; launch()'s own pre-launch observation renews the lease. A daemon renewer repeats the refreshColdAttachProof check in parallel (renews only on exact cold/clear, revokes on a visible projection or another host). The release waits for a lease ≤ 1 s old. recoverAttempt keeps the same-key lease, and publishSafety drops stale snapshots (both from marcelofp a4eccf1f).
- Car boot 08:03 (424b6561): **the gate released at +5.79 s** (attempt +0.84, launched +2.6, cold_renewed +3.4 with probe 780 ms, resident_armed +5.06, lease 913 ms). The native install then failed with "Automatic eligibility lost before native preparation" (cold-state.json phase=failed, unpinned, hooks reverted). The OEM libs loaded after the lease lapsed.
- a8edc807: the renewer keeps renewing after the release while the host is still cold (no OEM libs, so no session can exist) and stops at the first warm sample (`host_warm` step, with lease_age_ms). Post-release renewals claim only the sample's start.
- Also merged for one car build (asked by the AVM/stream-hub and HUD sessions): feature/impulse-stream-hub (97365f5c) + 18a07fc4 (730254b1), the regression-test wording fix 59f7c5f9, and HUD 820e3634 (7c13fba7). AA cluster kill switch for the hub's GPU tee: haval_prefs aa_cluster_gpu_tee=false, then restart Impulse.
- Installed 7c13fba7 at 08:41 (speed 0 confirmed), circuit reset, reboot 08:42. Read `carplay_bridge_*` events on the next boot (diagnostics log under /sdcard/Android/data/br.com.redesurftank.havalshisuku/files/cluster-diagnostics/, ordered by elapsedMs). Native state is in /data/local/tmp/impulse-carplay/runtime/<boot>-<pid>-<start>/cold-state.json (root).
- Tests: :app:testDebugUnitTest 1017, only the 11 known Windows-only failures. Python guards: 57 tests, the same 16 POSIX-only failures. Nothing pushed.

### Update 2026-11-25 18:52 — supervisor runs; slow boots miss the proof deadline

- Boot 08:42 (7c13fba7): the supervisor never ran (empty supervisor log, no injector log), and one read-only receipt read hung 5 s (CommandTimeout, beginSeen=false). c4674402: launch() keeps the root console open until the supervisor's injector log exists (checked on the car's shell). This closes the hang-up race: there is no job control, so closing the console SIGHUPs a child that has not reached setsid yet. The receipt read is bounded to 2 s, and a timeout counts as Pending.
- Boot 08:54 (old build, the install had silently failed): the bridge-mapping probe said "unknown" at +19 s, so the patch reload was deferred (bridge_state_unknown) and CarPlay ran without the v14 patches all boot. 7bd9c828: re-probe every 500 ms for up to 8 s off the main thread. The event now carries `probe=`.
- Boot 18:22 (7bd9c828, the first boot of it): patches loaded, and the supervisor and injector ran (receipts, injector armed, exit 0). The attempt failed with "Cold startup deadline expired" at +9.0 s. On this loaded boot, launch took 2.0 s (the probe took 2.1 s), the injector 3.3 s (exit at +7.68 s), and the resident proof had 1.3 s left. CarPlay then started normally after the OEM gate's own 10 s timeout (native install failed closed, unpinned).
- 234cce02 (built, NOT installed): when the lease is ≤ 1.5 s old, launch() skips the visibility probe and re-reads only the host; requireFreshSafety still needs an eligible packet. It saves ~1–1.5 s.
- If loaded boots still miss: the remaining lever is the 10 s hold inside the patched TsCarPlayService (Rafael's cold-gate smali, md5 pinned as SERVICE_MD5). Changing it means a new patched APK and pins, so it is a decision for Marcel.
- The TBT session has merged feature/tbt-host-card onto this tip as tbt-on-carplay-v10 (e20c0f0e), in its own worktree. It is not merged here.

## Theme-agnostic turn-by-turn card — 2026-11-24/25 (local `feature/tbt-host-card`, from `integration/carplay-v10`, not pushed)

Owner request 2026-11-22: TBT independent of the theme, the theme can override it, and Telas controls it (on/off, size, position, style, frosted glass). Design note agreed with the owner: `docs/architecture/tbt-host-card.md`. Owner decisions are in §9: dark translucent default on every theme with no blur; the themes' "Exibir Card de Navegação" retired; native map blur documented only; Sport left out.

What changed:
- Host injects the shared card (`assets/tbt/hostTbtCard.js`, generated by `cluster-widgets/source/v1.0/shared/tbt/build-host-card.mjs` from `shared/tbt` + `hostTbtCard.js/.css`). This happens only into themes whose `theme.xml` has `<TurnByTurn owner="host"/>`. An older theme (no element) keeps its own card (`TbtHostCardPolicy.loadedThemeSpec`, tested).
- Kotlin:
  - `models/ThemeTurnByTurn.kt`, `projectors/TbtHostCardPolicy.kt` (owner, placement, safe area, JSON) and `projectors/TbtHostCard.kt` (inject, feed, configure, sample).
  - `InstrumentProjector2` hooks: page start/finish, `handleDataChanged`, `prefsListener`, the debug-HTML flag.
  - `ThemeManager` parses `<TurnByTurn>`.
  - Bridge 1.0.3: `getTurnByTurnHost()`.
  - Six `CLUSTER_TBT_*` prefs.
  - `ui/components/TbtCardSection.kt` replaces the "Navegação do Android Auto no painel" row in Telas; same `CLUSTER_SHOW_NAVIGATION` key.
- Themes: Default 1.4.52 (APK), Minimalist 1.0.12 and ApexGT 1.0.21 (OTA, built into `Themes/v1.0/`, not published). They declare `owner="host"`, mount their own card only on an older host (`shared/tbt/tbtOwner.js`), and stop subscribing to the directions and radar keys when the host draws the card.

Validation (Windows, JBR 21):
- `:app:testDebugUnitTest`: 1029 tests, 11 failed (the same Windows-only 10 CarPlay `/bin/sh` + 1 steering CRLF hash), 1 skipped. New `TbtHostCardPolicyTest` (17/17 after the old-theme cases). `:app:assembleDebug -x installCarPlayAgentDependencies` builds; the APK carries `assets/tbt/hostTbtCard.js`.
- `cluster-widgets npm run check` passes, including the new `dev/check-host-tbt-card.mjs` (10 cases). The stale version pins in `check-ac-focus-themes.mjs` (still 1.4.49/1.0.9/1.0.18 on the base) were updated.
- ApexGT `npm run check` passes. Default, Minimalist and ApexGT build.
- Headless Chrome 157 on the built packages: each theme mounts no card of its own when the host answers `host`, and the injected card renders at y=80 (ApexGT 130) with glass and no `backdrop-filter`. "Do tema" brings back Minimalist's opaque fill.

Not verified: anything on the car. Look over the Android Auto/CarPlay map, Chromium 91 behaviour, the cost on the head unit (protocol in §6 of the note), and the Telas UI on device.

Risks:
- Stacking: owner chose "Always on top" (2026-11-25): z-index 2147483000, above every theme layer, so it can cover a theme popup while guidance shows.
- Minimalist/ApexGT need publishing to the catalog branch before cars get them. Until then cars keep the theme-drawn card (fine).

Next:
1. Car session: install, check the default look on all three themes plus "Mostrar no cluster", then run the style cost protocol.
2. Publish Minimalist 1.0.12 / ApexGT 1.0.21.
3. Native map blur experiment only after `glass` is measured.

### Update 2026-11-25 19:10 — CarPlay bridge READY at boot (first time on this car)

- Installed 1f86bc46 at 19:02:53 = integration/carplay-v10 (234cce02) + merge of tbt-on-carplay-v10 (TBT host card). Pushed Minimalist 1.0.12 and ApexGT 1.0.21 into files/themes (md5 match). Deleted 4 stale bridge revisions in /data/local/tmp/impulse-carplay/versions (≈235 MB; /data 782 MB → 1.1 GB free). Rebooted at 19:04.
- Boot 19:04: patches loaded. COLD_ATTACH at +0.79 s, launched +3.12, resident_armed +7.33, **gate released +8.05 s** (lease 32 ms), host_warm +9.59 (lease 1.57 s). Native `installed-pinned`, 9 replacements, pinned. Clean-map endpoint `armed`. **carplay_bridge_ready pid=5907 at +50 s.** The host maps both the OEM libs and libcarplay_video_bridge.so.
- Wart: the first Java-endpoint wait failed at +31.6 s ("Resident proof deadline expired: Resident receipt read timed out", the 2 s receipt bound timing out repeatedly on a loaded boot). The next tick's recovery reached READY anyway. Worth a look: a longer bound for the java role, or count the stall, not fail.
- TBT: `cluster_tbt_host_card action=inject` (glass, 0.62, x=960 y=80) on Minimalist; the cluster renders live (screenshot 19:10). Not yet seen with navigation or the Telas "Mostrar no cluster por 15 s" test.
- Next: a CarPlay session with a SIM iPhone, to see whether the READY bridge gets video (Rafael's display-type-111 hypothesis). The HUD and AVM sessions are holding off the car until "car released".

### Update 2026-11-27 07:05 — CarPlay UI regression: client refresh fixed, UI still unconfirmed

- 11-25 19:07: an iPhone linked (car Settings showed it connected, link active), but no CarPlay UI and no dock/bottom-bar icon. Cause found: the boot patch reload replaces the CarPlay host, and the SystemUI/AppList refresh was skipped while a bridge attempt was in flight. The bridge's cold attach never refreshes (refreshClientsOnce is for its own warm restart only). Every boot with the bridge armed was left with stale clients.
- ebf251ad: after our own host reload, refresh once the new host is warm. 11-25 19:29 showed a loaded boot keeping the host cold for >15 s, so the fail-closed check skipped it again. c91ef990: wait up to 45 s, then refresh anyway, on its own thread. Installed 11-25 19:40 after freeing /data (5 stale revisions in files/carplay-bridge plus 1 in versions). The installer refuses below ~1 GB free ("Requested internal only, but not enough space"), and every build stages a new 58 MB revision in both places.
- 11-27 06:31 boot (c91ef990): the refresh ran (`carplay_client_refresh_after_reload host=host-warm waitedMs=27220`, SystemUI refreshed, AppList not running so it refreshes on launch). The bridge missed on a slow boot ("Cold startup deadline expired"; hooks reverted). CarPlay sessions were active 06:44–06:45 and again from 06:48, but `am stack list` showed no CarPlay task at 07:02. Whether the UI actually showed is NOT confirmed.
- If the UI still fails with the hooks reverted, the remaining differences from v10 are the cold-gate TsCarPlayService (b61f0e4d vs v10's f0269fc6) and the gate hold itself. A/B next: bridge pref off (no gate) for one start.

### Update 2026-11-27 07:20 — CarPlay UI back; guidance pipe confirmed; TBT pending a route

- The user confirmed the CarPlay UI worked on the 11-27 06:31 boot (c91ef990 client refresh). TBT and map were missing: no CarPlay guidance event; the bridge missed its window (slow boot).
- Binder codes verified against /vendor/framework/TsCarPlayAdapter.jar: ICarPlayService.startRouteGuidanceUpdates=7, stop=8, getLinkStatus=29, IRouteGuidanceUpdateCallback.onRouteGuidanceUpdate=1. The OEM app's NavigationProxy calls startRouteGuidanceUpdates only when mIsCarPlayConnect is set and the iPhone's navigation app state is active.
- ec5e85be (installed 07:15:21, includes the stream hub's aed3574b as c19e4390): `carplay_guidance_trace` records the callback outcomes (sample state, maneuver, units, hasDistance, hasRoad, active; dropped_uid, unreadable, unexpected_code, resubscribe_refused). It is bounded to 40 traces per binding and never records road names.
- First trace right after the install, iPhone in a CarPlay session (parked): state 0 → 3 (loading) → 5 (rerouting), maneuver -1/0, no distance, no road, so active=false. The pipe works (uid, parcel, codes). What arrives during a real route is still unknown: TBT shows only for state 1 (ROUTE_SET) with a road, a distance and a known unit.
- Next: after a drive with a route, grep carplay_guidance_trace, carplay_navigation and navigation_owner in cluster-events-YYYYMMDD.log.

### Update 2026-11-27 08:20 — CarPlay TBT on the cluster works; HUD needs work

- Installed 68a1c47c at 08:16:40 (car parked). Commits since ec5e85be:
  - f5f0ad97: stop+start of the guidance stream on CarPlay link-up and after 60 s of silence. The stream died across a reconnect.
  - 3c65e47b: route state 6 (proceed to route) with a complete maneuver counts as guidance.
  - 68a1c47c: iAP2 maneuver→AA turn tokens (CarPlayManeuvers), distance/remaining meters (unambiguous numbers only), remaining seconds. Shared card text-only hides only the glyph. Host card asset rebuilt. The session-up restart is skipped when guidance is live (it blinked ownership).
  - Also picked: a2866f29 (hub detach fix, ad87f4a2).
- Verified on the car with an Apple Maps route: trace `state=6 maneuver=11 turn=DEPART remainingM=450 timeLeftRaw=180` (seconds confirmed against "3 min"), navigation_owner CARPLAY, carplay_cluster_map_wanted=true. Cluster host card shows the arrow, Rua L, 5 m, 450 m, 3 min, 08:20.
- Open:
  1. HUD (display 4096, `screencap -d 5`) shows a checkered flag "0.5 km / 2 m" and a route ribbon, but no turn arrow or street for CarPlay DEPART. HudOverlayModel.tbtFor/hudIcon need a look for CarPlay tokens (DEPART at small distances).
  2. The cluster map needs the bridge READY at boot; it keeps missing on slow boots.
  3. The grey/garbled CarPlay video on reopen (no keyframe) is not investigated.
  4. cluster-widgets check-ac-focus-themes fails on the unchanged tree too.

### Update 2026-11-27 20:45 — frosted card; bridge READY again with b952f162

- ec5e0f9b: host TBT card default opacity 70 % (was 62 %) plus a static frost grain and sheen (no live backdrop-filter; doc §6.1). Installed 20:25; the inject shows opacity 0.70.
- Boot 20:09: resident armed at +8.86 s, then the release root command timed out. Boot 20:26: no attempt, because the 20:25 circuit reset was silently deferred (the bridge was still mapped in the host after the 20:09 attempt). Boot 20:29: the gate released at +8.9 s, but the OEM libs loaded only at +36.8 s and the lease (~1.4 s visual samples) was 3.6 s old, so the install lost eligibility.
- b952f162: after release only every third renewer sample runs the visibility probe (host-only samples renew while the last probe was clear). carplay_bridge_reset_deferred is now durable. Installed 20:39:55. The circuit was cleared by deleting cpBridgeCircuitRevision/Identity from haval_prefs.xml with Impulse force-stopped, because a reset is refused while the bridge is mapped.
- Boot 20:40: gate released at +6.7 s (lease 396 ms), libs loaded at +33.8 s, **carplay_bridge_ready at 20:42:53**. Native installed-pinned (9), endpoint armed, SystemUI and AppList refreshed.
- Next: a CarPlay session with a route, to see whether the cluster map gets frames (Rafael's display-type-111 hypothesis). The HUD for CarPlay tokens is still open. The AVM session is waiting for a ~15 min car slot (MAPA 3D, Impulse Home only).

### Update 2026-11-27 20:58 — CarPlay map reaches the native grant

- f1e0915d: the CarPlay map's safetyUiClear now uses the shown-warning condition (active and not dismissed), like the AA map window. syncAaClusterMapWindow re-checks CarPlay eligibility. Before, the persistent belt/TPMS warning kept it at SAFETY_UI_ACTIVE.
- With the bridge READY plus an Apple Maps route: eligibility ALLOWED → clean_map_request → endpoint accepted → GRANT_FAILED. 70d7ddca records the grant error: the second attempt (20:53) got `IllegalStateException: Native runtime activation failed: 6`, which is HookInstallResult.registrationUnavailable (activeApiOwner still set).
- live_surface_activation.cpp keeps the owner only for installed(8), alreadyInstalled(9) and publicationFailedPinned(7), and Java accepts only 8, so the first attempt (20:50, error not recorded) most likely returned 7. That fits Rafael's hypothesis: the secondary display (type 111, "impulse-navigation-v1") cannot be published into a CarPlay session that started without it. Unconfirmed. After that, grants fail with 6 until the CarPlay host restarts.
- Next: reboot, then connect CarPlay with a route. The first grant now logs carplay_clean_map_grant_error. If it is 7, the fix is to request or advertise the cluster display once the bridge is READY and before the iPhone session starts (the AA pattern), not when navigation begins.
- Also open: HUD for CarPlay tokens (DEPART shows a flag, no street).

### Update 2026-11-27 21:22 — bridge timing at boot: 2 of 7 READY; the 10 s gate is the limit

Boots tonight, with the fix each one led to:

| Boot | Result | Fix |
|---|---|---|
| 20:29 | libs at +36.8 s, lease lapsed | b952f162: fast post-release renewal |
| 20:40 | **READY** | |
| 20:57 | first post-release sample was the slow one | fcce3686: first sample host-only |
| 21:02 | release timed out; the fresh-lease wait ate the budget | 7f23b997 |
| 21:08 | lease lapsed; telnet samples take seconds at load 15 | a2a601e9: Shizuku host check |
| 21:14 | 34 renewals, but inline full probes left a gap | 6fe46339: watcher thread |
| 21:19 | load 18.7: a challenge root command timed out before resident_armed, at +9.1 s | |

The remaining limit is the patched TsCarPlayService's 10 s onCreate hold (Rafael's smali, md5 pinned). Injection takes 3–5 s on a loaded boot, and the OEM libs load anywhere from 1.5 to 30 s after release.

Options (owner's call):
- (a) a longer hold (≤ ~15–18 s, below the 20 s service-start timeout) in a re-patched service APK;
- (b) defer the patch-manager reload (and so the cold attempt) until boot load settles, at the cost of an unpatched CarPlay early in each drive;
- (c) keep the current code (READY on some boots).

The map grant after READY is also unproven: status 6 seen, 7 suspected (see 20:58).

### Update 2026-11-27 21:35 — how a working CarPlay cluster implementation does it

Static study of an existing working CarPlay-cluster implementation on this head unit (public release APK, read offline only; none of its code or binaries are copied here):

- **Early bind mount before com.ts.carplay forks.** Its root helper runs at ~11.4 s, CarPlay forks at ~13 s. The mount covers a patched TsCarPlayService.apk plus the stock lib/arm64 dir with one extra native helper library, and an empty oat dir; the dalvik-cache entry is cleared. The mounted APK carries the stock file's mtime (otherwise a PMS rescan fails "Signature mismatch for shared user" and wipes CarPlay), and the stock APK sha256 is checked before mounting.
- **Loading.** The patched service adds a tiny loader dex that calls loadLibrary on the helper at process start. The helper's constructor reads a hook mask from a /data/local/tmp flag file (an empty mask once broke every session).
- **Display advertisement.** The helper hooks the AirPlay info-array builder (AirPlayInfoArrayAdd{Main,Alt}ScreenDisplay[WithViewAreas]) and advertises an alternate display at session setup (size, mm, fps 30/60). The phone then streams that display separately; the helper forwards it to the app and can ShowUI/ForceKeyFrame/ViewAreaUpdate.
- **Consequence for our bridge.** Our secondary display ("impulse-navigation-v1", type 111) is only added at Surface-grant time, mid-session, after the phone has read the display list. That matches the native grant failure (6 after a pinned 7) and Rafael's .153 zero frames. The Frida cold attach also races a 10 s gate that loaded boots miss (2/7 READY tonight).
- 16 s gate APK built and verified but **not** embedded or installed: TsCarPlayService gate const 0x2710→0x3e80 at dex 0x270f86 in ImpulseColdStartGate.awaitController, re-signed with the debug key; in the scratchpad (gate16). It would only raise the READY rate; the advertisement problem remains.
- Decision pending (owner): (a) re-architect to the early-mount + advertise-at-setup design, or (b) keep the Frida bridge and make it advertise display 111 from READY, which still needs READY before the phone connects.

### Update 2026-11-30 19:25 - CarPlay helper stage 1 on the car; hotspot sharing fixed

- Stage 1 (docs/architecture/carplay-early-mount-cluster.md) mounted by hand and validated without a phone: helper loaded in com.ts.carplay (pid 29996), all import slots found, nothing rewritten, no crash. Sources: scripts/carplay-cluster-helper/impulse_cp_cluster.c (fcc7b2d1), scripts/carplay-patches/patch_cluster_helper_loader.py. Undone by a reboot. NOT embedded in Impulse. The Frida bridge pref is OFF on the car (since 11-27), its gate property is empty.
- Open on stage 1: the owner checks CarPlay with an iPhone on this host. Then stage 2 (advertise the alternate screen; mprotect the RELRO page).
- scripts/Share-Internet-And-Connect.ps1 (a85585cc here; same edit uncommitted in the main checkout, where the owner runs it): the car had a 155-byte stub of share_internet.sh, the Telnet presence check matched its own echo, dnsmasq had no forwarders (Android chose the dead vlan13 upstream). Now md5-checked, DNS DNATed to 8.8.8.8, success only from the car's own line. The car's uplink to the `seek` phone hotspot (2.4 GHz ch 1) is itself intermittent.
- Still open: HUD for CarPlay turns (DEPART), D0 projection size above the bottom bar (owner, 11-27), grey CarPlay video on reopen, CarPlayPatchManager mount without stock mtime, gate16 APK parked in the scratchpad.

## CarPlay cluster helper stage 2 — 2026-11-30 (integration/carplay-v10, local)

- Files: `scripts/carplay-cluster-helper/impulse_cp_cluster.c` (stage 2), `impulse_cp_shim.c` (loader in
  place of libcarplay_jni.so, no APK change), `mount_test.sh`, `docs/architecture/carplay-early-mount-cluster.md`.
- Finding: the OEM stack never lists `altScreen` in `enabledFeatures`, so the phone ignores any second
  display. The helper adds it plus the display, and keeps type-111 streams away from the OEM decoder.
- Correction: stage 1 was never validated with a phone. CarPlayPatchManager put b61f0e4d back at 19:22:53
  (ForegroundService recreated) and restarted the host without the helper.
- Validation: off-process smoke on the car (real OEM libs, mock stack, shim), 0 failures. Not mounted in
  CarPlay: the car was in gear. Next: parked, `mount_test.sh on`, connect an iPhone with a route, read
  `status.log` and `alt.h264` (root).
- Risk: the helper runs in the system-uid CarPlay host. `mount_test.sh` rolls back if the host is unhealthy;
  a reboot undoes the mount.
- Noticed, not investigated: today's log has 400 `webview_watchdog_reload` events, all card 3 / screen
  aircon, one every ~15 s since 18:11 (11-28 had 7 on card 3).

### Update 20:25

First run with an iPhone (20:06-20:14): the session looped, because the display was listed without the
feature; the phone did not offer altScreen. Helper removed, CarPlay stock. The fix (feature first, variant
ladder, automatic shut-off, request log) passes the off-process tests on the car (0 failures) and is not
mounted. No iPhone session has started since the removal. Next: owner's OK, `mount_test.sh on`, connect.

### Update 20:40

The iPhone accepted the display and streams a clean 1920x720 map (stage 2 proven). Stage 3 (forward,
decode, draw on D3) is written: `CarPlayClusterVideoHost/Decoder/StreamProtocol`, helper stage=3. Build ok;
1042 unit tests, 11 known Windows-only failures; off-process helper tests 0 real failures. Not installed.
Next: install Impulse + helper stage 3 (parked), then the mount at boot (stage 4).

### Update 21:05: the CarPlay map draws on the cluster

Installed 20:51 (parked): Impulse with CarPlayClusterVideoHost + helper stage 3 by manual mount (a reboot
removes it). Live 21:03:58 with an iPhone and Apple Maps. Fixed: avcC/key-frame restart loop. In the tree but
not on the car: a main-screen restart inside a healthy session no longer counts as a short session. Unit
tests 1043, the 11 known Windows-only failures. Next: stage 4 (mount at boot), drive test, AA handover.

## CarPlay cluster helper stage 4, map layout, D0 safe area — 2026-12-01 (integration/carplay-v10, local)

- Files: CarPlayClusterHelperManager, assets/carplay_cluster (2 libs, script, SHA256SUMS), build.sh, helper
  (safe areas, crash guard), CarPlayPatchManager hooks, CarPlayClusterVideoHost fades, bridge default off.
- Validation: assembleDebug; 1046 unit tests, the 11 known Windows-only failures; Python guards 57/16
  POSIX-only (same as before). NOT on the car: helper off-process tests, boot mount, fades, D0 safe area.
- The car rebooted after 2026-11-30 21:10 (IP .155), so the manual mount is gone. The AVM session asked for
  ~15 min of car time; only the owner frees the car.

### Update 2026-12-01 19:25

Off-process helper tests on the car: 0 real failures (main safe area, map safe area, ladder, crash guard). Installed
19:23 (parked): Impulse mounted the helper itself (CPCL_MOUNTED), replaced the idle host once, hooks installed, the
start counter cleared after 20 s. Pending: a head-unit reboot (boot mount), an iPhone session (fades, safe areas, D0).

### Update 2026-12-01 19:55

Boot mount proven (reboot 19:29). Map live with AA fades and safe area; main safe area accepted. Fixed in the
tree, not installed: inset 41 instead of 60 (view 700 for 720 lines); the live config on the car was set to 41.
Open: owner's choice on the smaller 2x CarPlay UI, drive test, AA handover, card changes.

### Update 2026-12-01 19:55 (second)

Owner report: CarPlay grey/partial on D0 after coming back to it, and the dock shows the phone-link icon while
CarPlay is in the background. Written, not installed: the helper asks for a main-screen key frame after each
CarPlayScreenInit (300/1000/2500 ms), and the dock follows CarPlayNavigationMonitor's session. Not checked in
the car: the hook on libCarPlayAPI (run the jni smoke before installing), and whether the key frame cures it.

### Update 2026-12-01 20:05

Installed 19:55 (5c751c39): hook on CarPlayScreenInit active in CarPlay (jni smoke passed). Three reopens on D0
asked for key frames (rc=0); the one captured (19:58) was clean, and the picture ends at y=660 (inset 41). Not
exhaustive. Found: the update reload dropped a connected iPhone; fixed in cbf46949, not installed. Cherry-picked
the AVM session's 4a1c7c58 (hub MAPA widget from CarPlay): reviewed, unit tests only, never on a car.

### Update 2026-12-01 20:12

Installed 20:08:50 (1eb35b30 tree: cbf46949 + hub map 643875bd). CarPlay host kept (pid 19263, session active), D3
map live 10 s after Impulse restarted, dock shows CarPlay with Home in front, map also on card 1 graphs. Hub map
stream published as available (-> 1). Not checked: a MAPA widget on screen (-> 2), driving, AA handover.

### Update 2026-12-02 13:20 (read-only checks)

- MAPA widget with CarPlay: not testable today, the phone session is Android Auto (widget shows the OSM map).
- TBT host card "frost": by design (ec5e0f9b, tbt-host-card.md 6.1) a static noise texture plus tint; a CSS
  backdrop blur never reaches the native map layers under the WebView. A real frost over the map needs a native
  blurred copy of the map under the card (proposal, not built).
- system_server OutOfMemoryError in rikka.shizuku.Jj.run: 6 crashes, all in the boot of 12-01 05:30 (first
  +2.5 h, then about every 75 min). None in later boots, none of which ran that long. Impulse runs about 155
  Shizuku commands per minute (ShizukuCmdStats: am stack list, dumpsys activity/audio). Lead, not proven: a
  per-command leak in Shizuku's server-side stream reader. Heap over 5 min (15-24 MB) shows GC noise, no trend.

### Update 2026-12-02 13:45

Native frost under the TBT card over the AA/CarPlay map: `ClusterCardFrost` (+ frostSource() in both map
hosts, projector wiring), design in tbt-host-card.md §10. Build ok, 1049 unit tests with the 11 known failures.
Not installed; the car's session today is Android Auto, which exercises the transform path.
## Backlog de configurações (nav / AA / CarPlay / A/C) — 25/11/2026

Só documentação; nenhum código alterado. Notas do owner para tocar depois, com o
mapeamento de código em `docs/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md`:
remover "Mover navegação para o cluster ao iniciar"; renomear/reposicionar
"Navegação do Android Auto no painel" (não é só texto: hoje só gateia o curva a
curva do tema); inventário de outras opções AA/CarPlay; remover o toggle "A/C pelo
Haval H6 3D" mantendo API; nova opção para manter o app de A/C do carro desativado.
Riscos: 4a muda o contrato da API do viewer; 4b perde a aba de A/C da nav-bar.
Comandos: só leitura (grep/sed). Testes: nenhum (não aplicável).

## Configurações nav/AA/A-C — implementação parcial — 27/11/2026

Itens 1, 4a e 4b do backlog implementados (detalhes e decisões no topo de
`docs/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md`). Item 2 aguarda decisão.
Arquivos: DisplayAppLauncher.kt, HvacPanelSuppressor.kt, HvacSuppressionPolicy.kt (+teste),
ServiceManager.java (guard do resume), StealthModeManager.kt, SharedPreferencesKeys.kt,
ViewerClimateBridgeService.kt, BasicSettingsScreen.kt.
Riscos: auto-start de AA/CarPlay passa a abrir no D0; viewer ganha a entrega do A/C sem
toggle; com 4b ligado a aba de A/C da nav-bar não abre. Sem teste no carro.
Comandos: gradlew :app:assembleDebug, :app:testDebugUnitTest (814, 1 falha pré-existente
de hash CRLF em SteeringWheelNativeConfigSourceContractTest). Nada commitado.

## Item 2 do backlog — 30/11/2026

CLUSTER_SHOW_NAVIGATION controla curva a curva e mapa no D3. v10: AaClusterDemandPolicy (+teste),
AndroidAutoClusterController, TelasScreen, SharedPreferencesKeys, ThemeBridgeImpl (comentário),
HvacPanelSuppressor (reconcile). CarPlay: worktree haval-carplay-nav-toggle. Nada commitado; sem
carro nem validação visual. v10: assembleDebug ok; 817 testes, 1 falha pré-existente (CRLF).
Próximo: instalar e testar no carro; juntar a parte CarPlay quando integration/carplay-v10 entrar.

## Barra inferior v2 "Grande" (90 px) e timeout de popups — 01/12/2026

Pref `bottomBarSize` (normal/large, padrão normal), só v2; em Configurações e no painel ⇅ da barra,
aplicada ao vivo. Altura e overscan em `utils/BottomBarGeometry.kt`: valores salvos seguem relativos à
barra de 60; a Grande soma 30 uma vez (depois do 3x de apps restaurados). Barra oculta mantém a faixa
de toque de 40. Tamanhos do layout em `V2Metrics`/`largeV2Metrics`; tile do app 72→56 conforme a quantidade.
Popups de ventilação/A-C, modos e HUDs de temperatura/volume fecham após 5 s sem toque (`PopupIdleTimeout`);
os HUDs continuam saindo 1 s após soltar.
Arquivos: BottomBarService, BottomBarUI, BottomBarV2Components, BottomBarState, SharedPreferencesKeys,
BasicSettingsScreen, DisplayAppLauncher, StealthModeManager, BottomBarBootReceiver + testes.
Riscos / conferir no carro: AA D0 em 1920x630 (toques, achatamento 12,5%), CarPlay D0 (30 px a mais sob a
barra), Impulse Home, YouTube, ocultar/mostrar a barra; app com override redimensionado pelo Impulse pode
guardar a faixa extra ao ocultar (comportamento que já existia com o overscan salvo).
Comandos: :app:assembleDebug, :app:testDebugUnitTest (825, 1 falha pré-existente CRLF),
BottomBarRenderTest no emulador (5 ok). Sem teste no carro.

### Update 2026-12-02 14:20: merged into v10 and pushed

origin feature/new-screen-enhancements-v10 = 5c889981 (fast-forward from 9bd2a061): local v10 up to e119ed2d plus
this branch. Conflicts: v10's single cluster navigation switch (new key) kept, host TBT settings kept; AA map
= v10 demand policy && navigation owner; stream hub keeps the CarPlay source; GlFanout camera BGR + CarPlay
branch. 1061 unit tests with the 11 known failures; CarPlay guards unchanged by the merge (127 run, same
failures before and after). The car runs the 13:47 build (frost) without 481247c5/e119ed2d/the bar option.
Frost on the car (13:48, CarPlay day map): soft blur under the card confirmed by screenshot; cost not
separable from gfxinfo (31% janky frames over 40 s for the whole app, no baseline).
Main checkout's local v10 is behind origin: fast-forward it when no session is editing there.

### Update 2026-12-02 18:55

Installed the merged v10 build (code of 5c889981) at 18:52:25, parked. The boot of 18:02 mounted the helper
by itself (CPCL_MOUNTED, one host reload); the install found it in place (CPCL_ALREADY) and kept the host.
No crash. Not checked: an iPhone session on this build, the camera at full rate/resolution.

## Cluster navigation switch: single switch and CarPlay gate (v10) — 2026-12-02

- Files: navigation/CarPlayClusterController.kt, ui/components/TbtCardSection.kt, ui/screens/TelasScreen.kt and docs/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md.
- Behaviour: CLUSTER_SHOW_NAVIGATION (default ON, new key) now gates the AA map, the CarPlay map and the TBT card. The only switch for it is in Telas "Exibição do cluster".
- Commands: `gradlew :app:assembleDebug :app:testDebugUnitTest -x installCarPlayAgentDependencies --continue`. The build passed. Tests: 1061 ran, with the same 14 failures as the baseline.
- Risks: not validated on the car. Turning the switch off while CarPlay is streaming should detach the map through reconcile("setting").
- Next: install on the car and check AA and CarPlay with the switch on and off. Delete the superseded branch and worktree feature/cluster-nav-toggle-carplay once the owner OKs it.

### Update 2026-12-02 20:05 (read-only investigation: steering keys, WARN dismiss, Shizuku OOM)

- Steering volume + BACK dead after installs: ROOT CAUSE PROVEN. `com.beantechs.inputservice` writes its per-scene key
  maps (`key_default_scene`, ...) into its own cache dir (ACache) only in `InputServiceApplication.onCreate`, and
  re-reads them on every key (`InputController.injectKeyEvent`). `/data` is 92% full (905 MB free; `/data/local/tmp`
  holds 2 GB of old APKs/traces), so `adb install` makes installd trim app caches: at 18:51 it emptied the cache of
  inputservice and ~12 other apps. From then on every key is received (logcat `BeanInputService ... s1={2006,1}`,
  2006 = METER_BACK) but maps to nothing: no volume, no BACK to Impulse (no `cluster_input_key` after the 13:47 and
  18:52 installs). The 19:56 WARN report is this. Recovery: reboot (or restart the inputservice process).
- Shizuku server OOM (`rikka.shizuku.Jj.run`): MECHANISM PROVEN IN CODE, not measured. Shizuku 13.6.0 r1086
  RemoteProcessHolder (`Fl`) links a DeathRecipient to the client's long-lived IShizukuApplication binder on every
  `newProcess` and never unlinks, so each command's holder + java.lang.Process stays reachable until Impulse dies.
  ~160 cmds/min (am stack list, dumpsys activity/audio); heap growth limit 96 MB; Jj.run is only where the 8 KB
  transfer buffer allocation fails. Fix belongs in Impulse: stop forking per command (binder calls via
  ShizukuBinderWrapper for the pollers, one persistent shell or a UserService for the rest).
- No code changed. Commands: adb/telnet reads, kill -3 of inputservice (stack dump only), apktool of the OEM
  inputservice and Shizuku APKs in the scratchpad.

### Update 2026-12-02 20:17: /data cleanup and reboot (owner approved)

Deleted from /data/local/tmp only the stale test APKs (impulse-*, viewer-*, havalh6*, h6-introfix), sys.trace,
sched.trace, v2all.log, abtest.log.1. Kept frida binaries, osm.tar, impulse_ce.tar, aa_patches, carplay_patches,
tailscale, themes, scripts. /data 92% -> 77% (2.4 GB free). Rebooted 20:10:25; inputservice ACache rebuilt
(18 key-map files at 20:10). After the reboot the car is on the home LAN at 192.168.1.69 (the PC left the
SoftAP). Steering keys not yet pressed/checked on this boot.

### Update 2026-12-02 20:20: bottom bar Grande at 80 px, wider normal gaps, "Configurações" shortcut

- Grande (v2 large) is now 80 px, not 90. The owner chose it from emulator renders at 70/75/80/90
  (BottomBarRenderTest#renderCandidateHeights). The large sizes still come from the 90 px design;
  largeV2Metrics blends each size between it and the normal bar by height. Fonts round to whole sp, because
  half sizes made Michroma's "ENVIAR" read "ENMAR". Overscan follows automatically: +20 px for Grande, AA at 1920x640.
- Normal v2 dock gap is 12 dp (was 10). 14 would push out the dynamic slot with 7 pinned apps (new unit test).
- In the apps popup, the "Ajustes" shortcut is now "Configurações" with the GWM logo.
- Files: utils/BottomBarGeometry.kt, models/BottomBarState.kt, ui/components/BottomBarV2Components.kt,
  ui/components/BottomBarUI.kt, BottomBarGeometryTest, BottomBarV2LayoutBudgetTest, androidTest BottomBarRenderTest.
- Commands: `gradlew :app:testDebugUnitTest -x installCarPlayAgentDependencies` (bar suites all pass;
  CarPlayBootstrapRootTest, CarPlaySafetyPublicationGateTest and SteeringWheelNativeConfigSourceContractTest fail
  the same without this change: /bin/sh and CRLF on Windows), `gradlew :app:assembleDebug` passed, and
  BottomBarRenderTest ran 6/6 on emulator hudtest.
- Build note: on Windows `installCarPlayAgentDependencies` cannot start `npm` (Gradle Exec needs npm.cmd), so builds
  need `-x installCarPlayAgentDependencies` while node_modules exists. Not fixed.
- Risks: not checked on the car (AA at 640, CarPlay D0, hide/show). Popups keep their normal size above the taller bar.
- Next: install on the car, check Grande + normal with 7 apps, and check AA above the bar.

### Update 2026-12-02 19:40: Impulse CPU with the CarPlay map (measured, not fixed)

Build 13ada156 installed 19:26. 30 s sample, CarPlay map live on D3, Impulse Home in front with camera + map
widgets: Impulse 26.7 s of CPU in 29.8 s (about 89% of one core). Per thread: impulse-streams 18.6% (GL fan-out for
the widgets), RenderThread 16%, main 10%, Chrome_InProcGpu 9.6% (theme WebView), Adreno driver threads 8.9%,
impulse-cam-reader 5.2%, hwuiTask1 3.8%, CarPlayClusterLink 2%. The app's windows drew 16 frames/s.
Lead: each map frame on the D3 TextureView redraws the projector window (RenderThread + WebView functor);
the frost's getBitmap at 5 Hz also goes through RenderThread. Not yet separated by an A/B.

### Update 2026-12-02 20:02: first A/B with the perf switches (87090b39 installed 19:56)

25 s per run, CarPlay map live, % of one core (Impulse total / RenderThread / adreno / surfaceflinger):
all on 21.6/5.9/1.5/6.3; frost off 20.9/5.1/0.8/6.7; widgets off 26.6; map off 14.9/0.9/0.1/27.4;
all off 26.2; all on again 53.3 (streams 14.2, adreno 5.9). Not controlled: YouTube was in front for the first
runs and Impulse Home's widgets appeared during the last ones (streams 0 -> 14%), so only frost (~1%) and the map
view (~6-7% in RenderThread + driver) are separable. surfaceflinger jumps from ~6% to ~27% at the third run for an
unknown reason (screen change on D0?). Rerun with Impulse Home in front for the whole series.

### Update 2026-12-02 20:08: A/B rerun with Impulse Home in front (camera + map widgets)

% of one core (total / streams / RenderThread / adreno): all on 54.5/13.6/6.8/5.8; frost off 44.0/11.8/3.9/4.8;
widgets off 39.3/7.4/5.1/1.5; map off 32.9/10.7/1.5/3.2 (YouTube was in front for this run); all off 30.0/6.3/1.4/0.2;
all on again 33.7/5.3/6.3/2.5. Same settings gave 54.5 and 33.7: the widgets' load varies a lot, so only the
direction is reliable. Reading: widget drawing ~6-8% in impulse-streams plus ~4% driver (texture uploads stay when
switched off, ~6%); the CarPlay map's window redraws ~5% RenderThread plus driver; frost 1-3% (its getBitmap goes
through RenderThread). Base without the three ~30%. surfaceflinger ~30% system-wide throughout.

### Update 2026-12-02 20:35: SurfaceView build installed, NOT verified

ea1c777a installed 20:30:46 (car rebooted ~20:10, IP .151; helper mounted at boot). No CarPlay session after the
install (carplay_session stopped), so the new map path, the frost source and the CPU saving are all unchecked;
the A/B run at 20:33 had no map and is not comparable (theme WebView GPU 20-34%, cause unknown). Next: with
CarPlay guiding, check surf_d3 screenshot, logcat CarPlayClusterGl errors, then rerun impulse-ab.sh. Not pushed.

### Update 2026-12-03 07:25: SurfaceView map VERIFIED on the car, CPU A/B

ea1c777a (installed 2026-12-02 20:30) with CarPlay guiding: map live on D3 at 07:20:47 ("map window=0,0,1920,720"),
SurfaceFlinger lists the new SurfaceView, no CarPlayClusterGl errors, screenshot shows fades, theme on top and the
frosted card. A/B 25 s per run (`smoke/ab.rt`), YouTube/Home in front, no widgets active, % of one core
(Impulse total / RenderThread): all on 18.2/2.0; frost off 13.2/0.9; widgets off 18.1; map off 12.8/0.7;
all off 13.1; all on again 19.3/2.6. RenderThread with the map fell from ~5.9 (TextureView) to ~2.0. The map itself
now costs little; most of the remaining ~5% is the frost (readback + ImageView invalidate at 5 Hz).
All debug.impulse.* switches set back to 1. Pushed to origin v10 after merging edad9788.
Next (optional): cheaper frost (lower rate, or capture only when the map frame changed); same SurfaceView path for AA.
### Update 2026-12-02 20:35: plan written (no code)
`docs/handoff/PLAN-BOOT-BACK-AND-SHIZUKU-2026-12-02.md`: pre-start BACK detection (needs one cold-boot trace to find
a warning-onset source first), Shizuku persistent-shell transport then binder reads for the 3 hot pollers, and an
inputservice cache watchdog. Measured on the new boot: 159 Shizuku cmds/min, ~100% from 3 DisplayAppLauncher helpers.

### Update 2026-12-03 07:20 — warn delay report (boot 06:32)
- inputservice ACache intact (files rewritten 07:15), /data cleanup holds → not the cache-trim failure.
- cluster-events-20261203: tirepress card 06:32:23 → first BACK reaching Impulse 06:35:22, cleared at once; belt card 07:00:13 → first BACK 07:00:44, cleared at once. No warning/BACK events 07:07–07:14.
- logcat had rolled (starts 07:13:51), so we cannot see whether earlier BACK presses reached the OEM inputservice. Next step: durable key trace (plan doc step 1) or pull logcat within 2 min of a repro.
- Side finding: `webview_watchdog_reload card=3 screen=aircon` every ~15 s all boot (162 since 06:32) — the theme heartbeat stalls on the aircon screen. Not investigated.

### Update 2026-12-03 — boot key trace (plan section 1, step 1) implemented
- New `app/src/main/java/.../diagnostics/BootPrestartTrace.kt` + `app/src/test/.../diagnostics/BootPrestartTraceTest.kt`.
- `ServiceManager.java`: new `onInputListenerRegistered(mode)` after both registrations → durable `input_listener_registered` + `BootPrestartTrace.captureOnceAsync`. Only change in that file.
- One Shizuku command per boot (`sh -c "logcat -d -b all -v epoch | grep -iE …"`), only if uptime < 5 min. No behaviour change.
- Build: `:app:assembleDebug -x installCarPlayAgentDependencies` OK in the shared checkout (the npm Exec task cannot start `npm` from Gradle on this Windows box: pre-existing). Unit tests could not compile in the shared checkout because a parallel session's in-progress UI work leaves `DriveModeBadgeTest`/`FanDragStepTest` unresolved; a clean-worktree test run then failed with "disk full" on the PC (C: 3.9 GB free), worktree removed. BootPrestartTraceTest has NOT run yet.
- Not committed, not installed on the car. Car test (owner): cold boot with a visible warning, press BACK before Impulse is up and again 3+ s later; then pull cluster-events and grep `boot_prestart|input_listener_registered`.

### Update 2026-12-03 07:40: Grande 75 px, adaptive dock gap, swipe DOWN closes an app, bigger app icons (installed)

- Grande (v2 large) is now 75 px (BottomBarGeometry.LARGE_HEIGHT_DP; it blends from the 90 px design).
  AA above it should be 1920x645.
- The standard v2 dock gap adapts (normalV2Metrics): 22 dp with few apps, narrowing to 12 dp with a full
  dock (7 apps + projection), always leaving room for the dynamic slot. The large bar keeps its own gap.
- App glyphs are 4 dp bigger (appTile - 10) inside unchanged tiles, so the dock width does not change.
- Closing an app is now a swipe DOWN on its tile (dockSwipeDownToClose), so a swipe up that starts on a tile
  reaches the bar's swipe-up action. Swiping down elsewhere on the bar still hides it.
- Built in a separate worktree (../haval-bar-build, HEAD + only these hunks), because Config Reorg had
  uncommitted work in the same files. Committed with git apply --cached; that work was left unstaged.
- Commands: `gradlew :app:testDebugUnitTest --tests "*BottomBar*" :app:assembleDebug -x installCarPlayAgentDependencies`
  passed. Installed on the car 07:39 (push + pm install -r -t), then `cmd package compile -m speed -f`.
  The car screenshot shows the bar up. Gestures and Grande are not yet tried by hand.
- Disk: C: hit 0 MB free mid-build. Stopping the hudtest emulator freed ~3.8 GB; 2.5 GB free after the build.
- Correction 07:45: the 07:39 install was cut from edad9788 and lacked ea1c777a (CarPlay SurfaceView). Merged
  origin v10 (6cda29d4) and reinstalled from it at 07:45:34 + compile -m speed.
- Next: owner tries swipe-down close, the gap, and Grande 75 on the car.

## Service on the main screen: swipe-up buttons and the cluster projection service — 2026-12-03

- Files: models/BottomBarState.kt (SwipeUpAction only), models/SharedPreferencesKeys.kt, services/BottomBarService.kt, ui/components/BottomBarUI.kt (performSwipeUpAction only), ui/components/ServiceChoiceButtons.kt (new), managers/ClusterServiceStartLatch.kt (new), managers/AndroidAutoClusterController.kt, navigation/CarPlayClusterController.kt, ui/screens/BasicSettingsScreen.kt and ui/screens/TelasScreen.kt. Test: models/ServiceChoiceTest.kt.
- Behaviour: the swipe-up options are now selector buttons, with Impulse Home first while it is installed. "Iniciar serviço na projeção no cluster" is in Telas, below the AA/CarPlay switch, and uses the same options (CLUSTER_PROJECTION_START_ACTION/_PACKAGE). It fires when the app is moved to D3, and once per trip when the AA/CarPlay cluster map starts.
- Commands: built in an isolated worktree that had only these hunks, with `gradlew :app:assembleDebug :app:testDebugUnitTest -x installCarPlayAgentDependencies --continue`. The build passed. 1067 tests ran with the same 14 pre-existing failures.
- Risks: not tested on the car. The chosen app can cover AA/CarPlay on the main screen when the map starts. An older build reads "impulse_home" as Impulse Drive. The main checkout is shared with other sessions, so stage hunks only. The C: drive ran out of space during one build.
- Next: on the car, test swipe up with Impulse Home installed and uninstalled, and the service start for AA and CarPlay on a trip.

### Update 2026-12-03 07:55: CarPlay card frost drawn by the GL renderer (5a883220, merged as 01767cae)

- Change: with CarPlay's map, ClusterCardFrost no longer reads a 240x90 copy back and redraws its ImageView at 5 Hz.
  It hands the card rectangle to CarPlayClusterRenderer.setFrost (Source.drawFrost); the renderer draws each new
  frame small into its texture and, inside the card's rounded rectangle, shows a 9-tap blur of it in the same
  pass. Android Auto (TextureView) keeps the ImageView path. Files: projectors/CarPlayClusterRenderer.kt,
  ClusterCardFrost.kt, CarPlayClusterVideoHost.kt.
- Commands: `gradlew :app:assembleDebug :app:testDebugUnitTest -x installCarPlayAgentDependencies --continue`:
  build passed; 1063 tests, the same 14 Windows failures (CarPlayBootstrapRootTest, CarPlayResidentProofTest,
  CarPlaySafetyPublicationGateTest, SteeringWheelNativeConfigSourceContractTest).
- Car: installed 07:52:10 (parked check in the script), merged with the bar session's 6cda29d4/5dc3ffcc so its
  bar changes stay. Map live 07:52:24. Frost proven by screenshots with debug.impulse.frost 0/1: the difference
  follows the map's edges and stops at the card's rounded border.
- A/B (Impulse's own app in front on D0, so the base is high: ~43%): total all_on 46.3 / widgets_off 43.3 /
  map_off 43.8 / all_off 43.2 / all_on_again 49.3; RenderThread 9.9 / 8.9 / 10.4 / 10.2 / 11.3. The frost and the
  map no longer show in RenderThread (before: frost off took RenderThread 2.0 -> 0.9 and total -5). The frost_off
  run (72%, streams 9.4) had widgets streaming and is not comparable. surfaceflinger ~17% with the map vs ~10%
  without: composing the map surface, outside Impulse.
- Risks: blur look differs slightly from the CPU box blur (not compared side by side by the owner).

### Update 2026-12-03 07:55 — install of the boot trace was overwritten
- 07:48 installed this checkout's APK (built 07:28, contains BootPrestartTrace). Verified on the car: `input_listener_registered mode=explicit` at 07:48:26.
- 07:52 the CarPlay session installed `haval-carplay-test` (integration/carplay-v10 @01767cae, APK 187402504 B, built 07:49) over it. That APK has NO boot trace (`grep -c boot_prestart_trace base.apk` = 0): my 3 files are still uncommitted here, and the other session committed its own work on v10 (489fc88e, e42f5342), which was merged into integration.
- Installed build is `status=speed`; inputservice ACache intact; /data 83%.
- To get the trace onto the car it has to be committed on v10 and merged into integration/carplay-v10 (the car build source), then built and installed from there.

### Update 2026-12-03 — one branch for all sessions (owner's decision)
- All sessions work in the main checkout on `feature/new-screen-enhancements-v10`; `integration/carplay-v10` (haval-carplay-test) and `bar-work` (haval-bar-build) are retired. Backups: `backup/v10-local-20261203`, `backup/integration-carplay-v10-20261203`, `backup/bar-work-20261203`.
- origin v10 = `35d5c014`: origin 6628165c + CarPlay frost (3683e308, c3f59c3d) + boot trace (35d5c014). The local duplicate e42f5342 (same code as 6628165c) was dropped. App code identical to the integration tip.
- Tests (run in haval-carplay-test, same app code): 1072, 14 failed = the known Windows-only CarPlayBootstrapRoot/ResidentProof/SafetyPublicationGate/SteeringWheelNativeConfigSourceContract; BootPrestartTraceTest 4/4.
- Main checkout: test compile fails on DriveModeBadgeTest/FanDragStepTest "Unresolved reference" although the built classes contain the functions. Not resolved; try deleting app/build/kotlin.
- The car still runs the 07:52 CarPlay build (no boot trace). Next: build v10 and install, then the owner's cold-boot test with a warning showing.
- Rules sent to the CarPlay and bar sessions: add only own files, small commits, `git pull --rebase` before push, build/install from v10.

### Update 2026-12-03 13:07: car runs v10 531112e9 (CarPlay session)

Installed the main checkout's debug APK (v10 531112e9: bar + settings + GPU card frost + boot trace) at ~13:05 via
`adb install -r -t` after the script read gear 3 / speed 0, then `cmd package compile -m speed -f`. Impulse
started 13:05:58; CarPlay session active 13:06:02, cluster map live 13:06:05; the D3 capture shows the map with
the frosted card. Helper mounted (CPCL_ALREADY), starts=0. Boot trace, bar and settings not checked by this session.


### Update 2026-12-03 13:10: Grande 70 px with the side groups moved in, narrower standard gap, WARN label alternates

- Grande (v2 large) is 70 px. Temperature and seat move inwards by up to 40 dp (largeSideInwardDp), taking only
  the room the current dock leaves. With 4 apps that is the full 40; a full dock gets little or none, so the move
  never costs a tile size or the dynamic slot. The dock computes it and publishes BottomBarState.largeSideInwardDp;
  the side groups glide to it (250 ms). Fan and volume sit halfway between centred and against the dock
  (fanVolumeTowardDock 0.5). Large-bar dock gap unchanged, as the owner asked.
- The standard v2 dock gap is now 12-16 dp (22 was too wide on the car).
- Minimalist 1.0.13: while a warning is up, the WARN label alternates 2 s "WARN" / 3 s "PRESS" + a back arrow
  (own inline SVG, not the Flaticon art). One setTimeout chain, stopped when the warning clears and in cleanup.
- Checks: bar unit tests pass (15 layout, 4 geometry); BottomBarRenderTest 6/6 on the emulator; Minimalist built
  (node --check ok). In the browser, window.control('warningActive', true) showed WARN at 0 s, PRESS at 2 s,
  WARN at 5 s, PRESS at 7.5 s; turning it off hides the label and clears the timer.
- Gotcha: a built theme served from a folder that also holds its theme.xml and images stayed blank in a
  plain browser; served alone it works. A preview artifact, not a theme bug.
- Minimalist 1.0.13 still needs publishing to the bobaoapae/preview catalog (netseek cannot push there).

### Update 2026-12-03 — Shizuku persistent shell (plan section 2, step 1)
- New `utils/ShizukuPersistentShell.kt` + `utils/ShizukuPersistentShellTest.kt` (11 tests); hook in `ShizukuUtils.runCommandAndGetOutputImpl`; `PerfSwitches.shizukuShell()` (debug kill switch `debug.impulse.shizuku_shell 0`). Details in the plan doc.
- Tests: full suite in the main checkout, 1084, 14 failed = the known Windows-only four classes. The main checkout's "Unresolved reference" test-compile error went away after deleting `app/build/kotlin`.
- Not on the car yet. Car checks: ShizukuCmdStats rate unchanged, `shizuku_shell_*` events in cluster-diagnostics (expect 2 starts per Impulse start), shizuku_server heap flat over 2+ h, kill shizuku_server mid-run → shells respawn (events show stopped/started), and AA/CarPlay top-app detection still correct.
- Boot trace: on the car since 13:07 (bar session installed v10 3adf87ef). Owner's cold-boot test still pending.


### Update 2026-12-03 13:35: WARN / PRESS label in every theme (bar session)

Commit f47edc0a, pushed to v10. Every theme with the red WARN label now alternates 2 s "WARN" with 3 s "PRESS" + a back-arrow icon, as Minimalist 1.0.13 does. It is one setTimeout chain, stopped when `warningActive` clears and in cleanup.
- **v1.0 Default 1.4.53:** bundled in the APK, so `res/raw/app.html` and `assets/Default/theme.xml` changed.
- **Legacy themes:** Basic 1.0.9, BasicLight 1.0.9 and Default 1.1.7, rebuilt from `source/noncontract/*` and copied by hand into `Themes/Basic/index.html`, `Themes/BasicLight/app_light.html` and `Themes/Default/{app,index}.html`. The noncontract `inline.js` copy to `source/app/...` always fails (stale path); that is harmless.
- **Skipped:** SportRed/SportRedLite have no source and are SHA-pinned by `validate_sport_themes.sh`; ApexGT has no WARN label.

Validation:
- `node --check` passes on every built module.
- In the browser, all four themes show WARN at 0.5 s, PRESS at 2.5 s and WARN at 5.5 s, and turning the warning off hides the label and clears `show-press`.
- BasicLight never runs its inline module in a plain browser (neither the HEAD build nor the new one), so it was tested by re-importing the module. Not a regression.

Not done:
- **No new APK is on the car.** The working tree holds another session's uncommitted projector refactor (ClusterMapRenderer rename), so no APK was built from it. The car's active Minimalist is already 1.0.13 with WARN / PRESS.
- **Catalog:** Minimalist 1.0.13 and the legacy themes still need publishing to the bobaoapae/preview catalog.
- **Correction:** the 13:07 block above says "car runs v10 531112e9"; the bar install at 13:07 was 3adf87ef.

### Update 2026-12-03 13:45: legacy themes reverted (bar session)

The owner said the non-contract themes don't need WARN / PRESS. deed9688 restores Basic, BasicLight and the legacy Default (sources and `Themes/`) to their state before f47edc0a; v1.0 Default 1.4.53 keeps it. ApexGT (v1.0, 1.0.21) has no warning label at all: it never subscribes to `warningActive`, so adding one would be a new feature, not a port.

### Update 2026-12-03 13:50 — first boot trace (reboot 13:43 by the CarPlay session, no BACK test)
- `boot_prestart_trace lines=7 firstLineElapsedMs=17186`, captured 1.1 s after `input_listener_registered` (uptime 18.6 s); shells started at 13:44:07.
- Lines: OEM `Its_IntelligentVehicleControlService` (IVC, pid 2521) logs at W `onDataChanged==> key: <car key>, value: <v>` and `onDataChanged send_package: <subscriber>, key ...` — here engine_oil_low_pressure_warning / oil_low_warning = 0 at 17.2 s, i.e. as Impulse subscribed. IVC is a candidate onset source; still unknown whether it logs warning changes before any app subscribes. No keyevent lines (nobody pressed keys).
- Still needed: owner's cold boot with a warning showing + BACK before Impulse.
- Shizuku shell: car rebooted 13:43 (and CarPlay session installed v10 8095b9ca + its uncommitted AA-map change at 13:37), so the server heap reset; memory loop restarted 13:46 (/data/local/tmp/shzloop.sh, 12 samples × 10 min, log shzmem.log). Before the fix: 23-24 MB post-GC after 21 min of Impulse uptime; after: 2.7 MB at 13:31, 3.5 MB at 13:45.


### Update 2026-12-03 14:00: Telas theme list fixes + Minimalist traction styles (bar session)

Commit f87cfae7, pushed to v10.

Telas:
- **Config dialog:** cards are keyed by theme, so an open config dialog no longer jumps to another theme when the downloadable catalog loads.
- **Settings list:** an installed theme now uses its own settings list, not the catalog copy's (which could be a different version).
- **Order:** the selected theme always leads the row.

Minimalist 1.0.14:
- **New setting:** `traction_icon_style` (Nenhum / Carro / Texto / 4x4) replaces `show_traction_icon`.
  - Texto shows FWD, RWD or AWD while driving, and REG while only recovering energy.
  - 4x4 shows only while both axles drive.
  - A stored "off" maps to Nenhum.
- **Fix:** `hide-traction-icon` was never cleared once set.

Contract extension, documented in THEME_GUIDE:
- **Tag:** optional `<optionImages>` on a combo. The dialog draws picture buttons, and animated WebP plays via ImageDecoder.
- **Older apps:** they ignore the tag.
- **Previews:** made by `scripts/make-traction-previews.py`, copied into `Themes/` by inline.js.

Validation:
- `assembleDebug` and the `*Theme*` unit tests pass.
- In the dev preview, every style switches, and the labels read AWD (with 4x4 on), FWD, RWD, REG, then blank.
- 1.0.14 is pushed to the car's theme folder.

Not done:
- **APK not installed:** the working tree still holds another session's uncommitted projector refactor, so the picture buttons and Telas fixes are not on the car.
- **Not seen on the car:** on the current APK the setting shows as text pills.

### Update 2026-12-03 13:55: Android Auto's cluster map in its own SurfaceView, GPU card frost (CarPlay session)

- Change: CarPlayClusterRenderer is now the neutral projectors/ClusterMapRenderer (thread name and a source
  rectangle as parameters; CarPlay passes "CarPlayClusterGl" and the panel, so it draws as before). In tee mode
  AaClusterVideoHost shows the map in a SurfaceView the size of mapBounds(): the GPU tee draws into a renderer's
  input (fanout.addLocalMapOutput), the shader does the left/right fades, the native-card edge fade, the 175 px
  shift + crop (streamRect) and the card frost. Without the tee, or if GL fails, the old TextureView path runs
  unchanged. No map fades (a transparent SurfaceView shows the car's cluster). debug.impulse.map/frost work for AA.
- Commands: `gradlew :app:assembleDebug :app:testDebugUnitTest -x installCarPlayAgentDependencies --continue`:
  build passed, 1084 tests, the same 14 Windows failures. The car APK was built in a clean worktree (v10
  8095b9ca + these files) so other sessions' uncommitted theme edits stayed off the car.
- Car: installed 13:37:33 (parked check), parked reboot 13:43:43. CarPlay map + frost still work after the
  rename (live 13:37:43). AA: log `CLUSTER map view=surface`; Android phone guiding at 13:49, D3 capture shows
  the map centred on the vehicle, left fade and the fade into the native card. Frost: with debug.impulse.frost
  1 vs 0 the edge energy in the card margins drops (8.98 -> 6.84) while the map below the card is unchanged.
- A/B (Impulse Home in front, its widgets streaming in the first four runs, so totals are noisy):
  RenderThread all_on 1.3 / frost_off 1.1 / map_off 1.1 / all_off 1.3: the AA map and frost no longer cost
  RenderThread. No AA TextureView baseline was measured (CarPlay's was ~5 % RenderThread).
- Risks: the AA map now appears/disappears without the 300 ms fade; not checked while driving or across a card
  change mid-route; non-tee mode untouched and untested here.

## Bar config popup and bar tweaks — 2026-12-03

- Files: ui/components/BottomBarConfigDialog.kt (new), ui/screens/BasicSettingsScreen.kt (the bar card's inline options moved into the popup), res/drawable-nodpi/bar_preview_*.webp (the real bar, cropped), androidTest ui/BottomBarConfigRenderTest.kt, ui/components/BottomBarV2Components.kt and BottomBarUI.kt (swipe up to close again, Normal gap -2dp, Grande temp +2sp and seat glyph x1.15), test BottomBarV2LayoutBudgetTest.
- Commands: built in throwaway worktrees with assembleDebug and assembleDebugAndroidTest. Full unit run: 1084 tests, only the 4 known failing classes, after the gap test was updated. Renders were made on the hudtest emulator (BottomBarConfigRenderTest, BottomBarRenderTest#render7Apps), and the emulator was stopped afterwards.
- Risks: not tested on the car. A swipe up that starts on a dock tile closes the app again instead of running the bar's swipe-up action. When the bar's look changes, regenerate the popup's bar pictures with BottomBarConfigRenderTest#renderRealBarsForPreviews.
- Next: owner checks on the car. The owner's message had an empty item 3, so ask what it was.

### Update 2026-12-04 00:40 — why BACK reaches the warning code late (investigation, no code)
- Path: inputservice binder thread → ServiceManager logs `cluster_input_key` → `dispatchServiceManagerEvent` → InstrumentProjector2 `eventListener` → `ensureUi` = post to the app MAIN looper → `cluster_input_key_projector` → `dismissWarnings()` (which reads System.currentTimeMillis() there, so lockout age and the next card's topSince are measured at handling time, not press time).
- Delay key→projector, 12-02..12-04, 39 pairs: median 3 ms; slow ones all BACK, all 2–6 min after a boot: 6310/4258 ms (18:52:31/33, main thread frozen: watchdog check itself ran 1.5 s+ late, missedHeartbeatMs=21520), 1540 ms (20:25:12, during a 1.37 s warning theme push), 541 ms (23:41:05, nothing logged), 270 ms (12-02 13:01).
- `webview_watchdog_reload` (725×/day on 12-03, every 15 s while the theme is visible) is NOT a reload: v1.0 Default/Minimalist never call `Android.heartbeat()` (only ApexGT does), and no `cluster_webview_loading reason=WATCHDOG_RELOAD` ever follows, i.e. `webView` is null where it fires. Log noise only; useful as a main-thread stall hint when missedHeartbeatMs > ~20000.
- Each BACK is handled by two projector instances (screen=main_menu and screen=unknown), each with its own warning state and lockout; at 20:25:13 one ignored and the other dismissed the same press. To review.
- Suspects for the main-thread stalls, unproven: WebView GPU alloc freezes (known), Shizuku commands run ON the main thread (ShizukuCmdStats `[MAIN]`: am stack list ~11/min, dumpsys activity, HvacPanelSuppressor pm/am) — with the new 2-shell pool a main-thread call can now queue behind two background commands (risk introduced by 8095b9ca; heavier at boot).
- Proposed next: (1) durable main-looper slow-message monitor (message >200 ms → target/callback + sampled main-thread stack); (2) shell pool: main thread never waits for a shell (tryLock only, else one-shot newProcess) + durable event when any caller waits >100 ms; (3) then the press-time fix for dismissWarnings.

### Update 2026-12-04: Minimalist 1.0.15, regen and RPM picture styles (bar session)

- `show_regen_icon` and `show_rpm_icon` (booleans) are replaced by picture combos, like `traction_icon_style`:
  - `regen_icon_style` (`regenIconStyle`): Nenhum, Estático (default, the old look), Dinâmico. Dinâmico pulses the REGEN label and the lit bars white → #3ee08a → white (1.4 s) while `powerState === 'regen'`. dashboardInfo.js toggles `.regenerating` on the indicator; the keyframes only apply under `.regen-style-dynamic`.
  - `rpm_icon_style` (`rpmIconStyle`): Nenhum, Dinâmico (default, the existing ring).
  - A stored `showRegenIcon` / `showRpmIcon` of false becomes Nenhum (`migrateLegacyIconSwitches`), unless a style was already chosen.
- Previews: `scripts/make-traction-previews.py` now also draws regen-{none,static,dynamic}.webp and rpm-{none,dynamic}.webp; the traction files came out byte-identical.
- Validated: `npm run build`; in the dev preview, classes and display for every style, `.regenerating` follows powerState, the animation runs only for Dinâmico + regen, and its colours at 0/350/700/1050 ms.
- Not done: not on the car, and not published to the bobaoapae/preview catalog (same as 1.0.14). The app picture buttons need f87cfae7 or newer; older apps show text pills.

### Update 2026-12-04 — main-thread stall monitor + shell no-wait rule
- New `diagnostics/MainThreadStallMonitor.kt`, started first thing in `App.onCreate`: a daemon thread pings the main
  looper every 100 ms; a ping pending >= 200 ms samples the main stack every 150 ms (max 8). Durable event
  `main_thread_stall` (stallMs, uptimeMs, startedAgoMs, samples, stack0..2 = "xN frames innermost first"), max 1/s.
- `ShizukuPersistentShell.run`: the main thread only takes a free shell; if both are busy it returns null (one-shot
  `newProcess` fallback). Events (max 1 per 5 s, with counts): `shizuku_shell_main_fallback`, and
  `shizuku_shell_wait` when any caller waited >= 100 ms for a shell (waitMs, onMain, command head).
- Tests: MainThreadStallMonitorTest (3), ShizukuPersistentShellTest +3 (acquire); build + those suites green.
- Read on the car: `grep -E "main_thread_stall|shizuku_shell_(wait|main_fallback)" cluster-events-YYYYMMDD.log`.
- Risk: monitor costs one tiny main-thread message per 100 ms; samples take `Thread.getStackTrace` only during a stall.

### Update 2026-12-04 07:15 — first on-car readings (26deb79e installed 07:13, speed-compiled)
- Monitor works. Startup stalls 07:13: 3.44 s in `ServiceManager.startClusterHeartbeat` (synchronized; main thread
  blocked on the ServiceManager monitor from `onServiceConnected`:955), 2.59 s `ProjectorManager.ensureProjectors`,
  1.85 s first WebView draw; later 221 ms = main thread itself running `am stack list`
  (`BottomBarService.isAndroidAutoMediaSessionReadyForDashboard` -> `DisplayAppLauncher.getStackList`), 646 ms a11y binder.
- Morning boot 06:32 (owner: "dismissed but another warning behind"): Impulse had 2 cards (door + tirepress) and the
  car's list had 2 (`Msg_IP_..._001`, `_007`), so the card behind is expected. 4 BACKs: 06:32:58.4 and 06:33:00.1
  ignored (door card re-appeared at 58.7 after the door toggled, lockout restarted), 06:33:01.98 cleared door,
  06:33:06.68 cleared tirepress. The DISMISS theme push took 1207 ms and the next BACK waited 1.23 s.
- Next: find who holds the ServiceManager monitor at startup; move main-thread shell calls off the main thread.

### Update 2026-12-04 07:35 — who holds the main thread at startup (investigation, no code)
Data: cold boot 07:20 (uptime 12-74 s) + app restart 07:13, all from `main_thread_stall`.
- **ServiceManager lock.** `ServiceManager.initializeServices` is `synchronized` and runs for seconds. `ForegroundService`
  starts it from two places: `backgroundHandler.post(shizukuBinderReceived)` (background) and
  `Shizuku.addBinderReceivedListenerSticky(this::shizukuBinderReceived)` with NO handler = main looper. At cold boot the
  binder arrives late, the sticky listener wins, so initializeServices runs ON MAIN (stall 2.6 s at uptime 21 s: one-shot
  shell read + queryBinder + dispatchAllData broadcasts). At 07:13 it ran on the background thread and main blocked 3.4 s in
  `onServiceConnected` -> `startClusterHeartbeat` (also `synchronized`) waiting for it.
  Also: `removeBinderReceivedListener(this::shizukuBinderReceived)` builds a new method ref, so it never removes anything (pre-existing).
  Fix proposed: sticky listener with `backgroundHandler` (API 13.1.5 has the overload, checked with javap), one listener field;
  `onServiceConnected` posts `startClusterHeartbeat` to ServiceManager's background handler.
- **Shell commands on main (steady state, likely BACK lag source).** `DisplayAppLauncher` `am stack list` / `dumpsys activity`
  / `dumpsys audio` called on main from: accessibility `onAppWindowChanged` (2.56 s at 55 s), `InstrumentProjector2.updateVirtualClusterVisibility`
  inside the ensureUi event listener (1.7 s at 30 s), `BottomBarService.isAndroidAutoMediaSessionReadyForDashboard` (Main coroutine,
  220-520 ms, repeats), `InstrumentProjector.onCreate`. Fix needs a cached/background stack snapshot — touches CarPlay/AA paths, separate.
- Others: 5.0 s WebView init blocked in `ConnectivityManager.getActiveNetwork` binder (28.7 s), 4.0 s BottomBar compose at 17.9 s,
  1.0 s `updateNativeMaskViews` decoding the background bitmap on page finish; D3 projector needed RETRY_1 (28 s).

## Fix: blank AA/CarPlay map on D3 after cb5b4259 — 2026-12-04
- Cause: `ClusterMapRenderer.drawQuad` set the `uSmall` sampler only while the frost was on, so `samplerExternalOES`
  and `sampler2D` both sat on unit 0 and every draw failed with GL_INVALID_OPERATION (0x502). Blank D3 map whenever
  the card was opaque. The 13:49 check missed it because that card was translucent.
- Fix: `uSmall` always points at unit 1 (texture 0 bound when there is no frost); GL draw errors are reported (max 3).
- Safety net in `AaClusterVideoHost`: 3 s after the surface turns on, if the renderer drew no frames while the tee
  is fresh, fall back to the TextureView path (`fallback reason=no_renderer_frames`).
- Durable trace (cluster-diagnostics): `aa_cluster_map` (view, surface, check, renderer_error, renderer_failed,
  fallback) and `aa_cluster_map_local` (added, add_failed, lost, first_frame) from `GlFanout`.
- Car 2026-12-04 07:24 (main-checkout build 00:59, which contains these files), cold boot, AA guiding, opaque card:
  `check rendererFrames=84 teeAgeMs=18`, no 0x502, map visible on D3 (screencap -d 4).
- Not checked: CarPlay map on D3 after the fix (same renderer); Impulse Home launch on projection; the D3
  `setAppDefaultDimensions` 280,0 1360x720 -> 0,0 1920x720 switch when the map goes live (theme behaviour, unchanged here).
- Files: projectors/ClusterMapRenderer.kt, projectors/AaClusterVideoHost.kt, streams/GlFanout.kt.
- Build: clean worktree `assembleDebug testDebugUnitTest -x installCarPlayAgentDependencies`: APK OK; 1127 tests,
  14 known Windows failures (CarPlayBootstrapRoot/ResidentProof/SafetyPublicationGate, SteeringWheelNativeConfigSourceContract).

### Update 2026-12-04: Grande bar — override pinned right, 6 apps at 55dp, 5 s popups (bar session)

- Grande (large v2) bar:
  - The override (SwapVert) button no longer drifts left with the inward shift. Its trailing space is fixed at the unshifted mirror of the Enviar/Trazer strip, and the shift goes into `overrideGap`, so the right temperature and seat mirror the left ones.
  - The dock holds one app fewer (6 + projection, or 7), via `LARGE_DOCK_APP_REDUCTION`. Tiles are capped at 55dp (`LARGE_APP_TILE_CAP_AT_90_DP` = 65 at the 90dp reference) and the gap is the blend + 1dp (11.5dp at 70dp). A full dock is 787dp (was 802). Apps past the limit stay in Telas but are not docked.
- Popup timeouts: tapping temperature or volume used to close the swipe HUD after 1 s, and the fan's AC menu after 5 s. They now all use `POPUP_IDLE_TIMEOUT_MS` (5 s), and so do the classic bar's vertical sliders (was 3 s). The 1 s close after a swipe/drag is unchanged.
- Validated: `BottomBar*` unit tests in a clean export (104 tests, 0 failures, including the new `largeBar_overrideStaysAtTheRightEdgeWhileTemperaturesMoveInward`).
- Not tested on the car.

### Update 2026-12-04 07:45 — startup off-main fix (c00c58cf, pushed; NOT on the car yet)
- `ForegroundService`: sticky Shizuku binder listener registered with `backgroundHandler`, one `binderReceivedListener`
  field used for add and all 4 removes (old fresh method refs never removed anything).
- `ServiceManager.onServiceConnected`: posts `startClusterHeartbeat()` to `backgroundHandler` (checked: initializeServices
  never waits on that handler, so no deadlock).
- Build green; no unit tests exist for these classes. Install failed 3x at 07:38-07:45 (adb write failures, a pushed file vanished
  from /data/local/tmp) while the CarPlay and Config Reorg sessions were active on the car; retry later.
- Verify after a cold boot: no `main_thread_stall` with `ServiceManager.initializeServices` / `startClusterHeartbeat` in stack0;
  `input_listener_registered` still logs and the cluster heartbeat still starts.


## Bar setting round 2 and Telas TBT title — 2026-12-04

- Files: ui/components/BottomBarConfigDialog.kt, CommonComponents.kt (SettingItem.headerAction), SettingsRedesign.kt (header action, alwaysShowCustomContent), ServiceChoiceButtons.kt, TbtCardSection.kt, ui/screens/BasicSettingsScreen.kt, models/BottomBarState.kt, services/BottomBarService.kt (version default only), test ServiceChoiceTest, androidTest BottomBarConfigRenderTest, renders in DOCS/handoff/bar-renders/ui/.
- Moderna is now the default for installs with no stored bar version. Lista de apps Haval is hidden as a swipe-up/cluster-service option unless it is already the stored choice.
- Commands: assembleDebug + assembleDebugAndroidTest + testDebugUnitTest --tests *ServiceChoiceTest* (isolated worktree, -x installCarPlayAgentDependencies, because npm ci fails offline; node_modules copied from the main checkout); emulator hudtest renders.
- Risks: not tested on the car. Animated previews use infinite transitions, but only while the popup is open.
- Next: the bottom-bar session hoists the dialog for its "Configurar barra" link. Details in DOCS/handoff/BACKLOG-CONFIG-NAV-AA-CARPLAY-AC-2026-11-25.md.

### Update 2026-12-04 12:40 — BACK on a revealed card: car does NOT restart its cooldown (evidence, no code)
- Boot 12:31: Impulse cards seat belt (top) + tirepress; car list 001+007. BACK 12:31:25.9 (handled +0.44 s, main busy in
  getStackList) dismissed belt; BACK 12:31:27.5 ignored by Impulse (tirepress top 1.51 s < 2970) but the car cleared its
  second popup -> owner saw car clear, Impulse WARN left. Same shape as 2026-12-03 23:41. Only 2 BACKs reached Impulse
  (listener at 19.1 s; prestart trace saw no key lines).
- Root: `ClusterWarningPolicy.dismissLockoutOnsetMs` = max(keyOnset, cardTopSince), added in d1908502 (Sep 16, no measurement)
  for "door closes by itself, buried belt revealed". Proposed (awaiting owner OK): revealed-by-BACK -> key onset only;
  revealed by the top card clearing itself -> keep re-arm; measure against the press time (cluster_input_key) not handling time.
- Install of c00c58cf: still not on the car. Retry at ~12:35 failed (`device offline`, car likely switched off). Reboot cleared
  the vmdl tmp dirs; /data/local/tmp/impulse.apk (176 MB, 07:44, owner unknown) still there.

### Update 2026-12-04 12:45 — door tests 12:37-12:38: dismissed belt card re-armed by the door (evidence, no code)
- c00c58cf IS on the car: install landed 12:39:14 (adb printed "device offline" at the end); speed-compile started ~12:44.
- 3 door-open rounds (12:37:50, 12:38:02, 12:38:21). Each time the door card rose, `ClusterWarningPolicy.cardsToRearm`
  re-armed the already-dismissed belt card (`car.basic.seat_belt_warning={1,0,0,0,0}` standing since boot), so Impulse
  showed door + belt (cardsShowing=2). Owner: the car showed ONLY the door warning. Result: extra BACKs for the belt
  (54.43 ignored by the revealed-card lockout, 57.32 accepted), and in round 3 closing the door left the belt card and WARN
  up (12:38:28 door telemetry pushed active=true) until BACK at 12:38:34.
- Door lockout itself matched: presses at 1.29 s and 2.64 s ignored, 3.63 s accepted (car needed 3 presses too).
- Conflict: cardsToRearm cites 2026-09-13 (belt card back after door open/close). Today contradicts it for a belt vector
  standing since boot with the car parked. A confirmar with the owner which case the car re-queues; candidate fix = add the
  belt card to `cardsTheCarDoesNotRequeue` (like tyre, 2026-10-19), or re-arm only cards whose lamp is lit.
- Owner parked the BACK timing fix ("keep this in mind"); evidence for it is in the 12:40 note.

### Update 2026-12-04 12:50 — owner test: door + belt are ONE card on the car
- Owner: door and belt show in the same car card; one BACK dismisses both; closing the door leaves a belt-only alert;
  with belt dismissed, opening the door shows door+belt again in one badge and one BACK clears both.
- Impulse has them as two cards (`warningCardGroups` has belt and tyre/oil groups, door alone), hence the extra BACKs.
  Log 12:42:20-12:43:54 shows the two-card stacking (cardsShowing=2, door over belt).
- Proposed fix (awaiting OK): add `car.ipk_light.door_warning` to the belt group (card id stays `car.basic.seat_belt_warning`,
  min of the set, so saved prefs keep working; card ids never reach the theme); and when the door key rises 0->active while
  that card is dismissed, re-open the card (only the door key: the belt lamp blinks ~1 Hz and must not reopen it).
  This supersedes the "belt re-armed by door" candidate in the 12:45 note (re-show is right, a separate card is not).

### Update 2026-12-04 13:05 — door + belt one card (implemented)
- `ClusterWarningPolicy.warningCardGroups`: `car.ipk_light.door_warning` joined the belt group (card id stays
  `car.basic.seat_belt_warning`). New `reopensDismissedCard(key, prev, new)`: only the door going inactive->active.
- `InstrumentProjector2` telemetry handler: reads the previous value before `trackWarningOnset`; a door opening while the card
  is dismissed un-dismisses it, persists, logs durable `cluster_warning_card_reopened` (warningCard, key, value), and runs
  `cardsToRearm` as for a newly rising card.
- Tests: ClusterWarningPolicyTest 18/18 (new doorAndBeltAreOneCard, onlyADoorOpeningReopensTheDismissedCard; the re-arm
  tests use the oil card as the preempting card now). Build green.
- Car checks: belt+door showing -> one BACK (>= 2.97 s from door opening) clears both; close door -> belt-only card stays;
  belt dismissed + door opens -> card back (one `cluster_warning_card_reopened`), one BACK clears it; door closes while
  dismissed -> nothing comes back.
- Behaviour change to watch: a door opening over a STANDING (not dismissed) belt card no longer re-arms other dismissed cards
  (it is no longer a "new card"); only a reopen or a newly standing card does.

### Update 2026-12-04 — bottom bar icons, override popup link, overscan label (bottom-bar session)
- Files: BottomBarUI.kt, BottomBarV2Components.kt, ic_phone_link.xml, MainActivity.kt, ui/navigation/PendingSettingsRequest.kt (new),
  BasicSettingsScreen.kt (hoist only), BottomBarV2LayoutBudgetTest.kt.
- Bigger dock icons (apps 32, drive-mode 34, home 28 dp; phone-link drawable scale 1.12). Drive-mode button now uses Material
  `Icons.Filled.Tune` (owner pick F) instead of the hand-drawn wheel; mode badge unchanged.
- Override button 40 dp further right on both bar sizes (OVERRIDE_RIGHT_SHIFT_DP); passenger temp/seat do not move.
- Override popup: version/size pickers replaced by "Configurar barra", which opens Configurações with
  EXTRA_OPEN_BOTTOM_BAR_CONFIG; BasicSettingsTab seeds `showBottomBarConfig` from PendingSettingsRequest (one-shot).
  BottomBarConfigDialog + swipe-up AppPickerDialog moved out of the LazyColumn row to the tab's top level.
- Overscan: all apply paths already add (barHeight - 60); only the popup label showed the stored value. It now reads
  e.g. "Overscan: 20 dp (+10 da barra = 30 dp)" on Grande.
- Commands: clean export in C:SERSANESHB, `:APP:TESTDEBUGUNITTEST --TESTS "*BOTTOMBAR*"` (106/106) + `:APP:ASSEMBLEDEBUG` OK. COMMIT 6E1C36E8.
- Risks: dialog opens over whatever part of the settings list is visible (not scrolled to the bar row). Not tested on the car.
- Next: install on the car (ask first: restarts Impulse; only while the AA map is off), check the link opens the dialog,
  then recheck D3 insets + Impulse Home launch on projection (CarPlay session request).

## AA cluster map recovers after an Impulse restart (patched AA Service) — 2026-12-04
- Cause (reproduced 07:39, Impulse killed while streaming): the dead host Surface made the CLUSTER codec error
  (queueBuffer -32); `ClusterAvcDecoder.close` saw `stop()` throw although `release()` completed, so the Service
  quarantined its single decoder slot until process restart. The new Impulse request then failed
  ("Previous CLUSTER codec has not released its slot", queue capacity exceeded) and the map stayed off until reboot.
- Fix: a `stop()` failure is logged and ignored once `release()` returned and the callback thread stopped; release or
  thread failures still quarantine, now with a Log.e. Files: `scripts/aa-patches/integration/src/.../ClusterAvcDecoder.java`,
  `ClusterIntegration.java`; bundled Service `app/src/main/assets/aa_patches/AndroidAutoService.apk` md5 `2a057066`.
- Build: `build_unsigned.py --enable-handoff --package-trust-only` with Android Studio JBR 21 through a `java.cmd`
  wrapper adding `-Dline.separator="\n"`, output in a SHORT path (`C:\pr152lf\svc1204\out`); signed v1+v3 with
  `bin/debug.keystore` alias `debug`. baksmali diff vs `05fd3775`: only the two changed classes differ.
- Car 2026-12-04: installed 12:39 (staged automatically, "New Service staged=true"), reboot 12:44, MOUNT_EARLY all 12 s.
  First session after boot had no video on D0 or D3 (phone link half-connected, "projection USB disconnected");
  reconnecting the phone fixed D0 and D3. Kill test 13:00:52: new Impulse, CLUSTER LIVE at 13:00:58, no reboot.
- Tests: aa-patches Python suite 170 OK (1 skipped). App unit tests: 12 failures = known Windows ones plus
  `BottomBarUIProjectionConfigTest` (bottom-bar code, not this change).
- Not covered: the black first session after boot is unexplained (not seen to repeat); CarPlay not affected (separate path).

## Durable trace of Android Auto's D0 link and video focus — 2026-12-05
- Why: on the 2026-12-04 trip the AA map on D0 was lost a few times, with no durable record (logcat rolls in minutes, no
  AA crash or ANR in dropbox).
- What (15d4687b): the LinkCallback `AndroidAutoNavigationMonitor` already registers also carries code 1
  `onStatusChanged(device, status, error)`, 2 `onRequestVideoFocus`, 14 `notifyWifiConnectErrorMessage` and
  15 `onVideoFocusStatusChanged`; they were dropped. Now each change goes to cluster-diagnostics: `aa_link_status`
  (status/error by name from the vendor enum ordinals, e.g. SHOW_VIDEO, DEACTIVATED, VIDEO_DATA_TIMEOUT, plus the
  device's mCurrentMode/mStatus), `aa_video_focus`, `aa_video_focus_request`, `aa_nav_focus`, `aa_wifi_error`.
  Repeats are skipped. Registration and binder death/disconnect log `aa_link_callback`.
- Parsing: the device parcelable holds USB/Bluetooth parcelables, so only its first two ints are read; status and error
  are the parcel's last two ints. New file `services/AndroidAutoLinkTrace.kt`, test `AndroidAutoLinkTraceTest`.
- Car 00:13 (clean build of 7d476abf + this change, speed-compiled): `aa_link_callback state=registered`. No phone was
  connected, so the link events are NOT yet seen on the car. First check on the next drive:
  `grep -E 'event=aa_(link|video|nav_focus|wifi)' cluster-events-YYYYMMDD.log`. Video-focus values are logged raw
  (meaning to be learned from the first sessions).
- Tests: unit tests 1154, failures only the known Windows classes; assembleDebug OK.

## Failed D3 create no longer leaves a watchdog running all trip — 2026-12-04
- Cause: on most cold boots the first `InstrumentProjector2` create throws inside `onCreate` (WebView not ready before
  user unlock: `AndroidRuntimeException: InvocationTargetException`) and `RETRY_1` succeeds. The failed instance had
  already posted its watchdog and clock and registered listeners; Android never calls `onStop` for a dialog that was
  never shown, so it logged `webview_watchdog_reload` every 15 s for the whole trip (436 on the 21:38 boot, 81/277 on
  earlier ones) and refreshed projection state every 5 s from off-screen.
- Fix (d693a3c4): `onCreate` body moved to `setUpProjector()`, `onStop` body to `releaseProjectorResources()`. A throw in
  setup runs the cleanup, logs `projector_create_cleanup` (cluster-diagnostics) and rethrows, so ProjectorManager's
  retry is unchanged. Normal `onStop` behaviour unchanged.
- Car 23:48 cold boot (clean build of c85bae60 + this change, speed-compiled): INITIALIZE failed, `projector_create_cleanup`
  logged, `RETRY_1` built D3 6 s later, Minimalist live, zero watchdog reloads afterwards.
- Tests: assembleDebug OK; unit tests 1152, 11 failures all in the known Windows classes (CarPlayBootstrapRoot,
  CarPlaySafetyPublicationGate, SteeringWheelNativeConfigSourceContract).
- Not covered: the D0 AA map losses on the trip are still undiagnosed (no durable D0 trace); the 20:20–20:28 D3 map gap
  in a clean boot is unexplained. Rafael's dashcam-branch review (keep route watchdog, drop the 0x502 SurfaceView
  workaround, his slot fix duplicates 8cca7fb8, late-mount AA kill needs on-car proof) is not posted anywhere.

## Telas cluster rows and TBT Personalizar — 2026-12-04

- Files: ui/screens/TelasScreen.kt (three rows, Personalizar, old TBT section removed), ui/components/TbtCardSection.kt (TbtCardCustomizeDialog + TbtLivePreview), models/SharedPreferencesKeys.kt (two titles), androidTest ui/TbtCustomizeRenderTest.kt, renders telas_*.png.
- Risk: a second WebView in the app process while the popup is open (the cluster WebViews share the process). Static page, no timers, destroyed on close.
- Next: check on the car that the preview matches the cluster card and that Personalizar's changes move the real card.

### Update 2026-12-04 13:05 — door+belt fix installed over HAVAL_SEEK
- Installed 13:04:06 over HAVAL_SEEK (192.168.33.101; push 33 s at 5.3 MB/s, then `pm install -r -t`, speed-compiled).
  The APK was the shared checkout's latest `app-debug.apk` (built after af18920b; may include other sessions' WIP).
- Cleanup before it: deleted unclaimed /data/local/tmp/impulse.apk (176 MB, owner OK) and abandoned 5 stalled 177 MB
  install sessions of mine (`pm install-abandon`); /data 94% -> 87% (1.3 GB free).
- Owner rules saved in memory and sent to all live sessions: prefer HAVAL_SEEK for installs; never switch the PC Wi-Fi away
  from HAVAL_SEEK; `adb kill-server` after Wi-Fi changes; push + pm install instead of streamed installs.

### Update 2026-12-04 18:20 — boot 18:15: 2 BACKs cleared the car, WARN stayed (3rd case of the parked lockout bug)
- Car showed tyre then belt; Impulse had belt on top, tyre behind (order differs from the car).
- BACK 18:15:25.062 (handled +0.63 s; main busy: GPU draw 538 ms + BottomBar `getStackList` 1012 ms) cleared belt; tyre
  revealed at 25.737. BACK 18:15:28.019 (handled +0.39 s) ignored: tyre "top" 2.675 s < 2970. The car accepted it. Even
  measured from the press, the gap to the previous press is 2.957 s, so only "revealed-by-BACK -> time from the warning's own
  onset" (tyre onset 15.9 s old) would have matched. Press-time alone would not.

## Default menu focus restore — 2026-12-04

Files: `cluster-widgets/source/v1.0/default/src/core/main.js` (boot focus alignment),
`cluster-widgets/source/v1.0/default/tests/menuFocusRestore.test.mjs` (new),
`app/src/main/res/raw/app.html` (Default build output).

Commands: `node --test tests/acFocus.test.mjs tests/menuFocusRestore.test.mjs` (9 pass);
`npm run build` in `cluster-widgets/source/v1.0/default`; dev preview check of reload with a
saved focus. No bridge/contract change: uses existing `getPreference`/`savePreference` and the
`focus_manifest_menu` key that `useFocusCycle` already wrote.

Risk: low. With no saved value the start item is still `option_7`. Not yet validated on the
car (needs APK build + install). Out of scope: active card restore (dropped by owner),
sub-screen restore, ApexGT menu indices (in memory only).

Next steps: build/install the APK and confirm on the car that the menu comes back on the
last focused item after a reboot.

## TBT card apart from the theme — 2026-12-04

Owner: remove "Padrão do tema", configure the default card apart from the theme, and add "allow
theme to override the card with their own (default true)". Lands with the Telas revamp (the
Personalizar popup, renamed rows, Unidade de consumo).

Files: `projectors/TbtHostCardPolicy.kt` (Position.THEME removed; placement theme-independent;
`resolveOwner(..., hostReplacesThemeCard)`, `themeCardReplaced`), `projectors/TbtHostCard.kt`,
`models/SharedPreferencesKeys.kt` (`CLUSTER_TBT_HOST_REPLACES_THEME_CARD`, stored inverted),
`bridge/IBridgeContext.kt` + `bridge/ThemeBridgeImpl.kt` (directions read as inactive for a theme
whose card is replaced), `projectors/InstrumentProjector2.kt` (owner/flag wiring, theme reload on
the new key), `ui/components/TbtCardSection.kt` (popup: new switch, no "Padrão do tema", controls
editable for any theme), `ui/screens/TelasScreen.kt`, `TbtHostCardPolicyTest.kt`,
`docs/architecture/tbt-host-card.md` §11.

Commands: `gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest --tests
'*TbtHostCardPolicyTest' --tests '*ServiceChoiceTest' -x installCarPlayAgentDependencies` in a
throwaway worktree with only these hunks (passed); emulator hudtest at 1920x720 +
`TbtCustomizeRenderTest` (DOCS/handoff/bar-renders/ui/telas_2_tbt_customize.png).

Risks: ApexGT's card moves from y=130 to 80 (the theme no longer places it). With the switch off,
an older theme's other uses of the directions go quiet too. Not tested on the car.

Next steps: install, then on the car check the card position on all three themes, and the switch
off on a theme that draws its own card (e.g. an older Minimalist).

### Update 2026-12-04 18:40 — BACK on a revealed card times from the warning's onset (91ba4278)

Owner approved the parked fix after the 18:15 boot (tyre then belt; two BACKs cleared both on the
car, Impulse kept WARN up). Changes:
- `ClusterWarningPolicy.dismissLockoutOnsetMs(..., revealedByDismiss)`: a card that reached the top
  because BACK closed the card above uses its key's own onset (the car does not restart the
  2.97 s cooldown); a card revealed because the one above cleared by itself keeps max(onset, became-top).
- `warningAgeAtPressMs`: the lockout is judged at the press time, carried by
  `DISMISS_WARNING` from `ServiceManager` (`System.currentTimeMillis()` at the key callback);
  press times in the future or >30 s old are ignored. Theme-initiated `dismissWarnings()` passes null.
- `InstrumentProjector2`: `topRevealedByDismiss` set in `refreshWarningCardTopAnchor`; logs
  `warning_card_became_top revealedByDismiss=`, `dismiss_warning[_ignored] revealedByDismiss= pressLagMs=`.

Validation: `:app:assembleDebug :app:testDebugUnitTest --tests '*ClusterWarning*'` passed (2 new
tests). Clean build of 91ba4278 in a throwaway worktree (AA Service md5 2a057066), installed over
HAVAL_SEEK (gateway was 192.168.33.132 this time, not .101) at 18:39:20 with push + `pm install`,
speed-compiled; staged AA Service md5 2a057066; Minimalist loaded.

Risk: if the car does restart the cooldown in some case we haven't seen, Impulse now hides a card the
car still shows (the opposite error). Next: on the next multi-warning boot, check
`dismiss_warning revealedByDismiss=true` lines against what the car showed, and `pressLagMs`.

## Refuel-ready INFO — 2026-12-04

Owner: the stock "ready to refuel" popup was hidden under Impulse themes. The fuel-door button
adds `Msg_IP_Notification_Important_063` to `car.ipk_setting.alarm_his_info_list` (a history list;
063 stays until the head unit restarts). Owner chose: trigger on 063 newly added, raise the normal
warning state so the car's popup shows, label it white INFO / PRESS instead of red WARN.

Files: `projectors/RefuelReadyAlert.kt` (new), `projectors/InstrumentProjector2.kt` (refuel info
state, recompute, `warningKind` push/snapshot, BACK), `test/.../RefuelReadyAlertTest.kt` (new),
Default 1.4.54 + Minimalist 1.0.16 sources and builds, `docs/architecture/refuel-ready-alert.md`,
`themes-contract-v1.md` (new additive key `warningKind`).

Commands: on the car, read-only `dumpsys car_service` diffs and `logcat -d`; builds in a throwaway
worktree with only these hunks (`-x installCarPlayAgentDependencies` after manual `npm ci`);
`npm run build` in both themes. Tests: refuel 5/5, warning policy 18/18; full suite has 14
failures unrelated to this change (Windows `sh`, `ServiceManager` hash).

Risks: another session is editing the warning-card BACK lockout in the same file
(InstrumentProjector2); hunks are disjoint but review both together. 8 s INFO duration and the
pass-through showing the refuel popup are unverified on the car. Second press in one trip shows
nothing.

Installed on the car 2026-12-04 18:41 (HAVAL_SEEK, push + `pm install -r -t`, AOT `speed`): APK
built from v10 `91ba4278` + these changes only. Minimalist `app.html` 1.0.16 copied into
`files/themes/minimalist/` (car `theme.xml` left at 1.0.15; backup `app.html.bak-1.0.15`). The running
cluster page still holds the old Minimalist until it reloads (next head-unit start or a theme switch).

Next steps: press the fuel-door button, confirm popup + white INFO + BACK; publish Minimalist 1.0.16 to
the catalogue branch; commit these hunks to v10 when the owner says so.

## TBT card customization parked — 2026-12-04

Owner, after the car test: the Personalizar choices barely changed the card. 45ca4ab7 removes the
Telas button and pins `TbtHostCardSettings.read` to the defaults (Topo, 100 %, glass 70 % with
the frost grain and the native frost over the maps; themes keep their own card). Stored values
are ignored, not deleted. The popup, `readCustomized` and the §11 owner logic stay for the
rework. TODO: docs/architecture/tbt-host-card.md §12.

Validation: worktree build (assembleDebug) + TbtHostCardPolicyTest (18/18) at de155f51 + these
files. Not installed on the car yet.

### Update 2026-12-04 23:35 — main-thread task reads never wait on a shell (1fbef0aa)

Why: the stall monitor (2026-12-03/04) put 80 of 215 main-thread stalls >= 200 ms on
`DisplayAppLauncher` shell reads: `am stack list` (`getStackList`), the `dumpsys activity
activities` fallback of `getTopPackageOnDisplay`, and `dumpsys audio`
(`hasActiveAndroidAutoAudioPlaybackForMedia`). Main-thread callers: `BottomBarService.
isAndroidAutoMediaSessionReadyForDashboard` (USB monitor coroutine, now-playing callback),
`InstrumentProjector2` (`isCarPlayInDash`, `isProjectionMirrorInDash`, `updateVirtualClusterVisibility`,
watchdog) and the accessibility `onAppWindowChanged` guard reads. BACK was handled 0.4–2.5 s late behind them.

Change: on the main thread these three reads return the last snapshot (`lastKnownStackList`, kept
across `invalidateStackListCache`; `lastKnownActivitiesTopDump`; the cached audio evidence) and queue
one deduplicated refresh on a daemon `task-snapshot-refresh` thread. Only a process that never read
the list blocks once. Background readers and all mutations unchanged. When a refresh changes the
stack list or the activities dump, `DisplayAppLauncher.addTaskSnapshotListener` listeners run on main;
`InstrumentProjector2` re-runs `updateVirtualClusterVisibility(reason="TASK_SNAPSHOT_CHANGED",
forceNativeMaskRefresh=true)` (CarPlay contract rule 23: projection classes follow the real D3).

Validation: `:app:assembleDebug :app:testDebugUnitTest --tests '*DisplayAppLauncher*' --tests
'*ClusterWarning*'` — 143 tests pass (new `DisplayAppLauncherTaskSnapshotTest`, 4). Clean worktree
build of 1fbef0aa (AA Service md5 2a057066) installed 23:32:16 over the home LAN (PC was on MILENET;
HAVAL_SEEK in range but not switched to), speed-compiled. On the car: both projectors created,
Minimalist loaded, AA `setClusterMapEnabled enabled=true session=active`; 7 main-thread stalls in the
first minute, none in `DisplayAppLauncher` (render/compose only). Not yet seen: AA/CarPlay map on D3
after this build (AA was not navigating), a projection moving 0↔3.

Risks: for up to one refresh (~200 ms) plus the main-thread hop, main-thread decisions can use the
previous task list (e.g. right after a move to D3); the listener corrects visibility/mask once the
refresh lands, the 5 s watchdog remains the backstop. BottomBar AA readiness can be one refresh late.
Next: on the car, CarPlay and AA 0→3→0 moves (mask hole, `theme-mirror-cluster` classes), and BACK
lag (`dismiss_warning pressLagMs=`) on the next multi-warning boot.

### Update 2026-12-05 10:40 — belt held on the door+belt card after the door closes (07ebaab8)

Owner on the car, 09:27–09:28: startup BACKs closed belt then tyre correctly (second press 2.84 s
after the reveal, accepted thanks to 91ba4278; `pressLagMs` 1–4). Then: belt standing → open door →
one card; close door → the car keeps the card showing the belt until BACK. Impulse hid it on door
close (`active=false reason=TELEMETRY:car.ipk_light.door_warning+holdoff`, belt vector `{1,0,0,0,0}`
lamp-gated, only the door was holding the card).

Change: `ClusterWarningPolicy.doorHoldsBeltOnCard` (door 0→active while the belt vector is active)
sets `beltHeldByDoorCard` in IP2; `lampLitOrBeltHeld` makes the belt lamp count as lit while held.
Released on BACK of the belt card, belt vector inactive, or `clearAcknowledgements` (POWER_ON).
Durable log: `warning_belt_hold held= reason=`.

Validation: `--tests '*ClusterWarning*'` 21 pass (new `doorOpeningHoldsTheBeltOnTheCardAfterTheDoorCloses`).
My LAN push failed (86/176 MB at ~50 KB/s); the car's 10:30:18 install (another session, HAVAL_SEEK,
gateway 192.168.33.77) already contains 07ebaab8 (checked `doorHoldsBeltOnCard` in the installed dex).

Open: at 09:28:13 BACK 1.06 s after the door reopened the card was ignored by Impulse (lockout from
the door's onset); unknown whether the car accepted it. Next: owner repeats belt+door open/close/BACK
and checks `warning_belt_hold` lines.

## 2026-12-05 — Refuel INFO timed by the unlock percentage

The refuel INFO (de155f51) no longer uses a fixed 8 s. `InstrumentProjector2.startRefuelInfo` now
reads vendor property `0x214053fc` (unlock %, 0..100) every 250 ms while the INFO is up, and
`RefuelReadyAlert.decide` ends it 4 s after the % first reads 100 (5 s if unreadable, 30 s cap),
with no clear hold-off. BACK still closes it at once. The % is not shown on the label (owner).
Signals for future own notifications (popup, %, lasting unlock, probable button press) are in
`docs/architecture/refuel-ready-alert.md` § Future.

Files: `projectors/RefuelReadyAlert.kt`, `projectors/InstrumentProjector2.kt`,
`RefuelReadyAlertTest.kt`, `docs/architecture/refuel-ready-alert.md`.
Risk: one extra Shizuku binder read every 250 ms for ~5 s per press only. Not yet seen on the car;
next fuel stop: check `refuel_ready_info` lines (`unlocked afterMs`, `hide REFUEL_UNLOCKED`) in
cluster-diagnostics against when the car's popup closes.

### Update 2026-12-06 — map card-edge fade no longer shows the car's gauges (ea87d6ad, bottom-bar session)
- Cause: the AA/CarPlay map SurfaceView cuts through the window (masks included); with the native card/warning up its last 154 px fade to transparent, so the car's own range/battery gauge showed through (owner photo 2026-12-04).
- Fix: `projectors/MapInsetFade.kt`, a view just above the SurfaceView in both hosts, redraws the native masks in the band (0 -> full over the first 30%). Rows without a mask still dissolve into the car's card.
- Validation: clean export, `*ClusterMap*`/`*AaCluster*`/`*CarPlayCluster*` 25/25, assembleDebug OK. NOT installed on the car yet, and not seen with a warning up.
- Risk: the view draws the mask container via View.draw(); if the masks change while the band is up it redraws only on the next window/look change.

### Update 2026-12-06 11:00 — D3 global mask built off main, task snapshots warmed (9a9deaf1)

Stall monitor, boot window 10–20 s after start (2026-12-04/05): global mask composite (decode + scale
+ Kotlin per-pixel luminance loop, 1920×720) on main at `onPageFinished` and on D1-ready, 0.4–1.4 s
each; first main-thread shell read still blocking once (~2.2 s); WebView `getActiveNetwork` 4.6–7.5 s
(Chromium, not changed); bottom-bar first compose 2.2–2.6 s at +3 s (not changed); GPU
`nSyncAndDrawFrame` waits mostly mid-drive, up to 35 s (known hab issue, not changed).

Changes: `projectors/ClusterMaskComposer.kt` (new: daemon `cluster-mask-build` thread; bundled
`d3_mask.png` — verified opaque — converted once per process with a ColorMatrix filter). IP2:
`obtainGlobalMaskBase` never builds on the caller's thread; `requestGlobalMaskBuild` /
`onGlobalMaskBuilt` (generation counter, superseded builds dropped); `prewarmGlobalMask` at
projector creation and on D1 background change; while a build is pending the mask on screen stays
(no per-mask fallback flash). Owner rule (2026-12-06): the mask must not appear after the theme —
measured window projector→page-finished 1.2–8 s, so the composite should be ready first;
`native_mask_built themeWaitedMs=` shows any wait (expected 0). The pre-existing D1-wallpaper hold
can still show the theme before the mask (by design, e.g. 2026-12-05 09:27). `DisplayAppLauncher.
warmTaskSnapshots` from `ForegroundService.shizukuBinderReceived`. `MainThreadStallMonitor.
formatStack` keeps the caller of ShizukuUtils/ShizukuPersistentShell.

Validation: in a throwaway worktree (HEAD + only these hunks; the main checkout's unit tests don't
compile because of another session's untracked Robolectric `MapInsetFadeTest`): `:app:assembleDebug`
+ `--tests '*MainThreadStall*' '*DisplayAppLauncher*' '*ClusterWarning*'` — 150 pass. Not installed:
another session installed at 10:48:39 on network PAULO (car 192.168.0.101). Next: install, then check
`native_mask_built` (buildMs, themeWaitedMs=0) and that no `convertLuminanceToAlpha` /
first-read shell stalls remain at boot; mask looks identical.

## AA map boot race: Impulse starts at system ready — 2026-12-06

Field: on 2026-12-05 the 11:23 trip had no AA D3 map. The root mount log (`/data/local/tmp/aa-cluster-early.log`,
read via telnet) showed `MOUNT_LATE 21`: that boot ran ~5 s slow (OEM IVC trace at 26.9 s vs ~22 s), Impulse
reached the mount at 21 s, Android Auto was already up, so it stayed stock all trip. 16 such boot-time
MOUNT_LATE lines in the log (~7% of boots). Not the theme, the card, or MainScreenGate.

Boot timeline (12-06, `/proc/<pid>/stat` start times): system_server 6.0 s, OEM persistent apps
8.5–10.9 s, idle until boot animation exit (13.4 s), Impulse 13.6 s (first of the boot broadcast, receiver
priority 999), AA 16.2 s (bound by a system component, no receiver to beat). telnetd is up at 2.7 s.

Change (d016fd5d):
- `services/EarlyStartListenerService.kt`: no-op directBootAware notification listener; NMS binds it at
  system ready, starting the process ~9 s. Enabled automatically by `ServiceManager` via Shizuku
  (`early_start_listener_enabled`); fresh installs start early from the second boot.
- `App`: early start (sys.boot_completed != 1) runs only the mount; the rest of start-up (`runStartup`)
  waits for BootReceiver (LOCKED_BOOT_COMPLETED) or a 500 ms `sys.boot_completed` watcher. Normal starts
  unchanged.
- Two old bugs that always failed the attach-time mount (the background retry did the work ~0.4 s
  later): StrictMode NetworkOnMainThreadException on the loopback telnet (now `permitNetwork` for that
  call only), and `TelnetClientWrapper.executeCommand` returning at telnetd's login prompt (new
  `executeUntilMarker`, exact-line marker typed as `A""A_...`; the echo wraps on this shell). Script:
  `trap '' HUP`, uptime with 0.01 s.
- `aa_early_mount` event (result, processStartMs, attachStart/EndMs, startupMs, reason).
- `StartupAppManager.onBootCompleted` waits ≤10 s while the mount retry is still running.

Validation: assembleDebug + unit tests (known 3 Windows failures only). Car, cold boot 11:08: Impulse
8.96 s, `MOUNT_EARLY all 10.33`, `aa_early_mount result=1` (attach 9.52–10.35 s, no retry), AA 13.85 s;
start-up at 11.5 s on the boot broadcast; CarPlay reload + SystemUI refresh unchanged and OK. Not yet
checked: a phone session's D3 map on this boot.

Also committed 78dfc5c0 (MainScreenGate: AA/CarPlay D3 maps close on engine_state main screen off).
On the car since 12-05 11:20; gate events fire, but no screen-off yet with a map live.

Next (owner decision): CarPlay early mount. Impulse now starts before the CarPlay processes (~14–15 s),
so binding the CarPlay patch + cluster helper at attach would remove the boot host reload and the
SystemUI overlay refresh (Regra 43). Needs an iPhone session test per the CarPlay contract.
Risk: if NMS ever stops binding the listener early, behaviour falls back to the old 13.6 s start.

### Update 2026-12-06 14:15 — local copy of internet (IMAGE_URL) wallpapers (b40b7af8)

Question from the owner: is a wallpaper picked from the internet (Web tab / Wallhaven) kept locally?
Before: only in Coil's default disk cache — CE `cacheDir/image_cache` (absent before user unlock,
which comes ~15.5 s, after the app starts at 14.7–23 s), trimmable by the system, and subject to the
server's freshness headers (Wallhaven: `max-age=2592000` with a large `Age`). Offline + stale → D1
black and D3 masks held by `ClusterBackgroundSync`.

Change: `ClusterBackgroundSync.enqueueRemote` success writes the decoded bitmap once (daemon thread
`wallpaper-mirror`, tmp + rename; JPEG 95, PNG if alpha) to device-protected
`files/wallpaper-cache/<sha256(url)[0..40]>.img`; newest 3 copies kept (`mirrorsToPrune`, current never
deleted). `resolveStillBackground` IMAGE_URL: memory → local copy (`FromFile`, no network) → Coil.
`InstrumentProjector.loadRemoteImage` paints the `FromFile` copy via `loadFileBackground`. What the user
selects and the prefs are unchanged; the first start after install still downloads once, then copies.

Validation: throwaway worktree (HEAD 736353d4 + these 3 files): `:app:assembleDebug` +
`--tests '*ClusterBackgroundSync*' '*ClusterWarningPolicy*' '*MainThreadStallMonitor*'` pass
(ClusterBackgroundSyncTest 10/10, 3 new). Not installed (owner: wait for the other session). Car
currently uses PRESET, so to see it: pick an internet wallpaper, check
`/data/user_de/0/br.com.redesurftank.havalshisuku/files/wallpaper-cache/`, then cold start offline.

## CarPlay early mount + self-compile window — 2026-12-06

- `CarPlayEarlyMount` + `assets/carplay_early/carplay-early-mount.sh`: at Impulse start (main process, background thread after the AA mount) binds the staged CarPlay APKs + cluster helper before the CarPlay processes start. Only with a plan recorded by `ensureMounted` for this build (lastUpdateTime stamp); CP_LATE/CP_RACE fall back to the old reload. Event `carplay_early_mount`; root log `/data/local/tmp/carplay-early.log`.
- Car cold boot 11:29: AA MOUNT_EARLY 10.30 (AA 15.29), `CP_EARLY CPCL_MOUNTED` 11.46 (CarPlay 13.84/14.93), helper ALREADY, no host reload, no SystemUI refresh, helper mapped in host, APK MD5s = contract pins, NavigationBar present, no CarPlay crash. NOT yet tested with an iPhone session (icons, D0/D3 video, D3 map) — required by the CarPlay contract.
- Self-compile no longer uses `-f`: a reboot during the forced recompile (60–100 s after an install) left no compiled code; boot 11:19 attach ran 7 s late and both mounts were LATE (likely also 12-05 11:23).

### Update 2026-12-06 14:28 — map fades into the insets in its shader (00673ac5), on the car
- The ea87d6ad overlay drew the insets over the map (owner saw their edges). Now ClusterMapRenderer draws the band's captured insets under the map (unit 2).
- Installed 14:25:56 (push + pm install), self_compile 14:27:36. D3 screenshot 14:28 with WARN up and CarPlay live: map fades smoothly into the bottom inset, no edge over the map, no car gauge visible.
- Still visible by design: the Minimalist bottom-right inset is slightly lighter than black where no map is.

### Update 2026-12-06 14:35 — BACK presses before the warnings were read are applied (e472f3e9)

Owner report, boot 13:53: car on, both cards (belt `{1,0,0,0,0}` + TPMS `{0,0,1,0}`) closed with BACK,
then Impulse showed WARN. cluster-events-20261206: BeanInputService `keyevent_notify` at 19.24/19.38 s
(press 1, before `input_listener_registered` 20.08 s) and 20.45/20.60 s (press 2, `cluster_input_key
BACK` 20.62 s, dispatched with no D3 projector: first create failed 22.4 s `InvocationTargetException`,
RETRY_1 at 28.5 s); warnings first read 28.37 s (`warning_state_changed` THEME_LOAD, 2 cards,
dismissed=false); page finished 31.5 s.

Change: `ServiceManager` keeps BACK press times (uptime < 3 min, max 10) until claimed;
DISMISS_WARNING carries `keptForProjector`. IP2 `replayBootPressesIfDue` (from syncInitialWarnings,
recomputeWarningState, and kept presses) waits for the belt key's value, claims once, closes one card per
press top first (`ClusterWarningPolicy.bootPressDismissals`, presses ≤ 60 s old), logs
`warning_boot_presses_replayed` (pressAgesMs, cardsShowing, closed, alarmList). Risk: a warning that
started between the press and the first read would be closed too (60 s bound). Card order at first read
is not known (all onsets equal), so with fewer presses than cards the wrong one may close.
`BootPrestartTrace` keeps the ≤2 same-pid lines within 20 ms after a `keyevent_notify` line (the key code
is on them) — diagnostic only; press 1 above would still be lost until we act on that.

Validation: worktree hmask (HEAD 00673ac5 + these 6 files): assembleDebug + ClusterWarningPolicyTest 23,
BootPrestartTraceTest 5, ClusterBackgroundSyncTest 10 pass. Not installed (owner: not yet). On the car,
check the next boot for `warning_boot_presses_replayed` and the `boot_prestart_trace_line` after each
keyevent_notify.

## AA map stops mid-route / never goes LIVE: retry the request — 2026-12-07 (8f43d9cf, d700bee0)

Owner report 12-07: the AA map on D3 stopped mid-trip several times (also minutes before 18:30 today),
and once never came up. cluster-events 12-05..07:
- Boot race is NOT the cause: every boot since d016fd5d logged `aa_early_mount result=1` and
  `carplay_early_mount CP_EARLY_CPCL_MOUNTED`.
- Drops: `aa_cluster_map kind=surface live=false shown=true` at 12-05 13:57:03 (4 s after live),
  14:01:15, 16:44:43; 12-06 18:16:55 (0.8 s after live), 22:25:19; 12-07 18:04:20 (40 s after live).
  Each time AA still owned navigation (`navigation_owner` unchanged), the main screen was on, no theme
  request / setting / secondary-app change was logged. The map stayed off until navigation re-took
  ownership (12-06 22:07:57, 12-05 22:13:06) — i.e. a fresh setOutput brings it back. Pre-existing
  (12-05 is before the early mount). Likely the Service leaving LIVE (state/reason went only to
  logcat). The stall watchdog only runs while live, so it never fired.
- Never LIVE: 12-06 18:20:03–18:23:19 AA owned navigation for 3 min, the request never reached LIVE
  (normally ~2 s after AA takes ownership).

Change (AndroidAutoClusterController + AaClusterStallPolicy, AA only):
- LIVE → not LIVE by the Service while the map is still wanted (`kind=drop`), a stall restart
  (`kind=stall`), or a request not LIVE 10 s after delivery (`kind=start`) re-requests the stream
  (setOutput(null), reconcile after 1.5 s — same as the stall restart), first after 5 s (drop) / 10 s
  (start), then 10/20/40 s and once a minute while still wanted. Stops when the route ends, the
  session stops, the screen goes off or the map is live. Our own resets clear surfaceAttached first,
  so they never read as a drop. Never restarts AA itself.
- Durable events: `aa_cluster_state` (Service state + reason on each change; on a drop also
  settingOn/requested/session/navigating/secondaryApp/mainScreenOff/owner/surfaceValid),
  `aa_cluster_drop_restart` (kind, attempt, state, dropAgeMs), `aa_cluster_drop_resumed`.

Validation: build worktree C:/pr152lf/pwr: AaClusterStallPolicyTest 5, AaClusterDemandPolicyTest 4,
AaClusterCommandReceiverTest 2, DisplayAppLauncherAndroidAutoClusterGuardTest 49 pass; assembleDebug OK
(needs `npm ci` in scripts/carplay-native-analysis/agent by hand + `-x installCarPlayAgentDependencies`:
Gradle Exec cannot start `npm` on Windows). Not yet on the car. On the car: after a drop, look for
`aa_cluster_state` (which state/reason the Service sent) then `aa_cluster_drop_restart` /
`aa_cluster_drop_resumed`. If a drop keeps recurring, the reason field says what to fix in the Service.
Also seen, not addressed: `projector_create_failed displayId=3 INITIALIZE` on every boot, RETRY_1 works.

## qcarcam direct-client probe — 2026-12-07

Probe only, app untouched. A root NDK program opens qcarcam input 4 via `libais_client.so`
directly (ION or AHardwareBuffer dmabuf fds) and gets a steady 30.0 fps at ~0.7 % of a core, vs
~22 % for today's qcarcam_test+dump+convert chain at cap 30. Report and integration plan:
`docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md`; code in `scripts/experimental/qcarcam-direct-probe/`.
Open: EGLImage sampling of RGB_888 gralloc (untested), two clients on input 4 (untested),
standalone qcarcam_test bench number untrustworthy (see report).
Follow-up same day: EGLImage sampling of the R8G8B8 AHardwareBuffer works (EXTERNAL_OES and 2D,
pixel-exact, 30 fps, ~2 % CPU); the AIS client loads and streams from an isolated classloader
namespace via the `sphal` linker namespace (plain dlopen refused) → helper can be a JNI lib inside
Impulse's root `:camera` service; SIGKILL mid-stream then reopen is clean. Recommendation in the report.

## In-Impulse direct camera path — 2026-12-07

Implemented the qcarcam direct client inside Impulse (new module `camera-native/`, AIDL `openDirect`/`directBuffers`,
`CameraFeedService`, `CameraSource`, `GlFanout`). Direct path first, silent fallback to qcarcam_test.
Harness on the car (no install): 30.2 fps, 2/303 drops, correct image. **Not yet tested as an installed app.**
Risks: two-process HardwareBuffer hand-off and service lifecycle untested; firmware-specific ABI (fingerprint
+ fallback guard it). Kill switch: `/data/local/tmp/impulse-cam/no-direct`. Build needed
`-x installCarPlayAgentDependencies -x generateCarPlayBridgeAssetsDebug` (npm not runnable from Gradle here).
Unit tests: 1172 run, 11 fail, all pre-existing/environmental (`/bin/sh` on Windows; steering pinned hash).
Details: `docs/handoff/QCARCAM-DIRECT-PROBE-2026-12-07.md` § Implementation.
Next: install on the car (coordinate with the CarPlay session), check `camera_stream mode=direct` in
cluster-diagnostics, reverse/AVM/recorder, CPU vs. the old chain.
2026-12-08: installed (CarPlay session, 07:03) and confirmed live (`camera_stream mode=direct`). A/B with the kill switch,
same view: all camera-related CPU 44.0% → 14.1% of a core. Resolution is fixed by the host: input 4 offers only 1760x720@30.

## Câmera menu in Minimalist — 2026-12-08

Uncommitted in the main checkout on `feature/new-screen-enhancements-v10`.

Files: `bridge/{IBridgeContext,ThemeBridgeImpl,CompatTranslationLayer}.kt` (+ its test),
`projectors/{ClusterCameraHost,InstrumentProjector2}.kt`,
`streams/{GlFanout,ImpulseStreams,ImpulseHubService}.kt`,
`cluster-widgets/source/v1.0/minimalist/` (`components/camera/`, `mainMenu.js`, `main.js`,
`state.js`, `night.style.css`, `theme.xml`), `Themes/v1.0/minimalist/{app.html,theme.xml}`,
`cluster-widgets/{package.json,dev/check-minimalist-camera.mjs}`, THEME_GUIDE and architecture docs.

Risks, all to confirm on the car:
- Surface order on D3 (camera above the AA/CarPlay map, under the WebView).
- Stopping and re-requesting the phone map when "Sobrepor mapa" changes (1.2 s debounce).
- CPU with the camera on the cluster and a map or app running.
- "Principal" is whatever view the car's AVM has selected (rear by default).
- A regular app sent to the cluster would have the camera drawn over it.

Next steps: install the debug APK and Minimalist 1.0.17 (renumbered 1.0.10 at commit) on the car (a stale
`/data/local/tmp/app.html` overrides the theme in debug builds); publish the theme OTA only
after that check.

### Follow-up, same day

Centro = full XML app area; Ambas added (`ClusterCameraHost` accepts `full`). Note that Minimalist
overrides the XML area for apps at runtime (`updateAppDimensions`, e.g. x=400 y=0 1120×720 with the
default mask); the camera follows the XML, as asked. To check on the car: 360° centred is enlarged
2.7× and shows only the middle 30% of its height; graph labels over a pinned camera may be faint.

### Centred camera area, final

The centred camera follows the map, not the XML rect (this supersedes the note above): theme bar
insets, and x=1498 on card 0. Not mirrored: the manual `aaClusterMapCustomBounds` preference, which
no screen in the app writes. With a bar set to "Só com/sem Projeção" the camera follows the bars as
drawn, since the camera does not count as a projection.

## 2026-12-08 — Refuel INFO closes 500 ms later

Owner request: `AFTER_UNLOCK_MS` 4000 → 4500 and the no-reading fallback 5000 → 5500. BACK still
closes at once. `RefuelReadyAlertTest` 10/10; not installed or seen on the car.

### Installed on the car — 2026-12-08 08:16

Debug APK from v10 `4c2976f6` + the uncommitted camera changes; Minimalist 1.0.17 copied into
`files/themes/minimalist` (previous `app.html` / `theme.xml` kept as `*.bak-pre-camera`; the car had
1.0.15). AOT-compiled. Impulse process restarted once so the theme reloaded.

Seen on the car: Câmera item present, 360° on the right live in under a second, Principal centred
at 1920×720 with the side options, no crash or camera error logged, steering keys working. One CPU
sample with the camera on: Impulse 89% of one core (no baseline). The owner was testing live; map
interplay, warnings, the car's card and Ambas are not yet confirmed.

### Version at commit

The owner asked for the preview branch version + 0.0.1: `bobaoapae/preview` ships Minimalist 1.0.9,
so this is 1.0.10 (it replaces the local 1.0.16/1.0.17 numbering). The car's copy still says 1.0.17
and will not be offered 1.0.10 as an update; copy the files over when installing.

### Second round, same day (after commit `f9db2c8d`)

Uncommitted: `ClusterCameraHost.kt`, `GlFanout.kt`, `InstrumentProjector2.kt`,
`AaClusterVideoHost.kt` (`NATIVE_CARD_LEFT` now internal), the Minimalist camera files and
`night.style.css`, the check script, built theme and docs.

To confirm on the car (none of it run there):
- warning over a centred camera: crop at x=1498, fade into the native masks, no seam;
- the camera surface is now translucent (needed for that fade): check the picture looks as before;
- right camera over a running AA/CarPlay map (layer order is from code reading only);
- readability of the speed and menu with the new side bars; "Ambas" keeps a shorter left fade so
  the top view stays visible.

### Posição Centro → Direita did nothing on the car — 2026-12-09 (fixed, theme only)

Cause: `handleSteeringWheelKey` runs twice per wheel key (`window.onKeyEvent` plus
`bridge.subscribeKeys`); its 50 ms debounce drops the copy only if the first run ends in time. The new
side-shade canvases made that run take longer on the car, so the copy toggled the position straight
back (car log: side rect, then the centred rect 76–250 ms later, on every ENTER). Fix in
`minimalist/src/core/main.js`: the debounce window also starts when handling ends (`finally`);
`cameraScreen.js` keeps drawn shade masks in a Map. Reproduced in the simulator with a 150 ms
`toDataURL` and each key sent twice; after the fix each ENTER toggles once. Built theme md5
`0b67083edc9c32351243326cdcc6abf0` copied to the car (previous kept `app.html.bak-camera-r5`), Impulse
restarted once. Not yet confirmed by the owner pressing the keys. Risk: none outside Minimalist key
handling (debounce is only longer by the handling time).

### Camera tweaks from the owner — 2026-12-09 (theme only, on the car, not committed)

- No "Iniciando câmera…" text: the picture appears when the host reports `live` ("Câmera indisponível" stays).
- "Câmera oculta pelo mapa" fades after 4 s (once per appearance).
- New option "Direções" (after "Sobrepor mapa", enabled only for Centro + Sobrepor mapa = Sim): `ocultar`
  (default) hides the host's TBT card while the camera covers the map (`html.camera-tbt-off` hides
  `#impulse-tbt-host` and the theme's own `.dashboard-tbt-strip`), `compacto` shows a one-line TBT at the top
  (`camera/compactTbt.js`, theme-drawn, subscribes to `app.navigation.directions` only when first wanted),
  `padrao` leaves the card alone. No bridge, contract or Kotlin change.
- Map no longer stops when merely selecting "Câmera" with Sobrepor mapa = Sim: `blocksMap` is true only
  while the camera is pinned (Sempre visível = Sim). The slow return of the map came from that stop
  (AA/CarPlay slot restart). Unpinning still restarts the map; blocking nothing at all would be a one-line change.
- Theme md5 `be12467905e61407097451eeb3be0507` on the car (backup `app.html.bak-camera-r6`). Simulator-tested
  (host card stand-in, notice timer, option cycling, `dev/check-minimalist-camera.mjs`). Not yet seen on the car.

### Second round installed on the car — 2026-12-08 09:11

Debug APK (v10 `f9db2c8d` + the uncommitted second round) via `adb push` + `pm install -r -t`;
Minimalist 1.0.10 copied into `files/themes/minimalist` (previous files kept as `*.bak-camera-r1`).

Seen on the car: camera live in direct mode, centred "Principal" with the side bars (one screenshot);
the owner switched card 0 <-> 1 with the wheel and the camera went 1498 px + fade <-> 1920 px each
time (logs only, no picture of the faded edge); LEFT/RIGHT keys still delivered after the install.

Not checked: warning crop, right camera over a map, popup position, "Ambas". The car went out of
reach about 09:13 (PC back on the home Wi-Fi).
- `cmd package compile -m speed -f` answered Success but dumpsys still said `quicken`: recheck and
  recompile on the next connection (boot-time AA mount is sensitive to slow starts).
- With "Sobrepor mapa = Sim" the AA cluster stream was still `streaming=true` (no map shown on D3 and
  no theme `setAaClusterMapEnabled` call seen in logcat). Who asked for it: A confirmar.

## 2026-12-08 — Overscan reverted while the car is off

- Files: `services/BottomBarService.kt`, `broadcastReceivers/BottomBarBootReceiver.kt`. Not committed.
- Car check: power off, confirm `wm overscan` is 0 and `bottom_bar_overscan_power screenOn=false` is in cluster-diagnostics; power on, no inset before the bar, bar overscan back after.
- Risks: engine_state 10 (ACC) and 14 count as screen off, so apps run under the bar there. If the head unit loses power without an off event, or Shizuku is down then, the saved overscan stays.
- Installed on the car 2026-12-08 21:33 (debug, includes the uncommitted camera changes), AOT compiled. Bar service running, D0 overscan (0,0,0,10) with the screen on. Power cycle not yet checked.

### Camera sizing, 2026-12-08 evening (uncommitted; app on the car, theme not)

Replaces the "match width, crop top and bottom" rule for the centred camera (owner). The theme asks
for the picture's own rectangle: centred 360° 700x720, Principal 1056x720, Ambas 1756x720; right
1360..1920 x 95..660. `ClusterCameraHost` treats a centred rectangle as full screen.
To confirm on the car: the warning / card-0 fade in this new form (`GlFanout.setEdgeFade`).
Shared checkout note: `BottomBarService.kt` / `BottomBarBootReceiver.kt` had another session's edits;
leave them out of camera commits and camera APKs.

At 21:33 another session installed a build of this checkout, which already holds these app changes
(installed APK md5 = the checkout's 21:32 APK). The Minimalist theme on the car is still the 09:11
one: with that pair the centred camera has a hard edge on card 0 and is hidden during warnings,
until the new theme is copied. Unit tests not rerun after this round.

~21:42: new theme copied to the car (md5 e617bd26..., 1.0.10; backups `*.bak-camera-r2`), Impulse
restarted; camera live, owner testing with the wheel.

### Soft edges for the side camera, 2026-12-08 night (uncommitted, not on the car)

Owner: on Direita, no black filling around the camera; the picture itself dissolves on the curve of
the theme's side mask. `ClusterCameraHost` + `GlFanout.setFade` (was `setEdgeFade`): a non-centred
rectangle gets a left fade (45 % of its width) and 48 px top/bottom, to transparent; the native
masks under it are drawn back. Theme: ramp, black above/below and the CSS fades are gone for
Direita; Centro unchanged. Needs app **and** theme together (new theme on the old app = hard edges).
To confirm on the car: the look over wallpaper and over a running map.
Note for car screenshots: `screencap -d 4` has no wallpaper (transparent comes out black) and its
PNG is opaque, so it cannot be overlaid on `-d 1`.

21:55 app (md5 7f950b69...) and theme installed. Owner on the car: the right-hand black fade was
missing (the theme had switched `.mask-panel.right` off). 22:00 theme-only fix (md5 9ec3a431...,
backup `app.html.bak-camera-r4`): the right panel stays, thinned by a canvas-made CSS mask exactly
where the app lets the picture through (`SIDE_FADE_*` in cameraLogic.js must match
`ClusterCameraHost`; the check script asserts it). "OK para config" now hides after 5 s.
After the restart the camera was live. Owner confirmed on the car: the right side looks right.
Still to see: the warning / card-0 fade over the full-screen camera, and the side camera over a
running map. Rounds two to four are committed together on v10 (the "uncommitted" notes above are
how they stood at the time).

## Camera detection + night enhancement probe — 2026-12-08 (probe only)

Report: `DOCS/handoff/CAMERA-DETECTION-PROBE-2026-12-08.md`; code `scripts/experimental/camera-detection-probe/`
(force-added; the folder is gitignored). No app code changed, nothing installed.

- Real-time detection works with **YOLOv8n 320 on the TFLite GPU delegate**: 16–17 ms per frame,
  ~18–20 % of one core at 10 Hz. Cars found reliably; a partly hidden person ~10 m away scored 0.30–0.39.
- Not usable: NNAPI (no vendor driver), YOLO11n on the GPU (wrong output, TFLite 2.16.1), anything at 416 on the GPU
  (hangs in `hab_msg_dequeue` after 3–16 frames), Mirage for live boxes (1.1–1.9 s per frame; fine as a scene describer).
- Night: a tone-curve LUT (0.2 ms build, per-pixel step in the shader) is as good as Zero-DCE++ (22 ms CNN at 87x60) on these frames.
- Night frames are cluster screenshots (`screencap -d 4`), not raw qcarcam frames: Impulse's camera stream was open all evening.
- Risks: Ultralytics weights are AGPL-3.0 (A confirmar); the 416 hang may affect other GPU clients (A confirmar);
  GPU contention with the WebView cluster not measured.
- Next: people/animals behind the car (day and night) with the camera free; GL readback → detector → shader overlay
  prototype in GlFanout per the report's recommendation.
- Car state: `/data/local/tmp/detp/` (~140 MB of probe binaries, models and frames); `/data/local/tmp/det/` deleted.
- Commands: `tfl_detect` / `benchmark_model` / `mirage_probe` / `zdce_bench` on stored frames; `qcarcam_probe -n 3 -d`
  only at 07:51 with the camera idle. No Gradle build, no unit tests (no app code touched).

### Update 2026-12-09 17:50 — boot BACK replay: no press reached the head unit (06ad73cd)

Owner: after power-on, BACK took a long time to clear WARN again. Car (home LAN 192.168.1.69) runs the
12-08 21:55 camera build; its pulled base.apk contains `warning_boot_presses_replayed`,
`wallpaper-cache`, `cluster-mask-build`. Boot 17:28 (cluster-events-20261209): Impulse 13.9 s,
`aa_early_mount result=1`, `carplay_early_mount CP_EARLY`, input listener 18.6 s, boot prestart trace
(18.7–20 s) has NO `keyevent_notify`, warnings read 29.1 s (belt + TPMS), page finished 32.3 s; first
`cluster_input_key BACK` at 17:35:14 (closed belt), 17:35:16 (closed TPMS, WARN off). So the owner's
early presses (likely < ~18 s) never reached the head unit; the cluster gets the wheel keys directly.
No HU signal of the car closing a card is known (alarm list unchanged) — a confirmar.

Change: the replay now logs once per boot even with no presses (`presses`, `uptimeMs`,
`claimedEarlier`). Validation: hmask worktree (origin 7bd40d3d + this file): assembleDebug +
ClusterWarningPolicyTest 23 pass. Not installed.

## 2026-12-09 — Camera vision options (enhancer + detector)

- **Done, pushed to v10:** the two options and their implementation; design in `docs/architecture/camera-vision.md`; numbers and images in `DOCS/handoff/CAMERA-DETECTION-PROBE-2026-12-08.md` (addendum).
- **Files:**
  - `streams/GlFanout.kt` (effects programs, `visionTick`, labels);
  - new `streams/CameraVisionSettings.kt`, `CameraToneCurves.kt`, `CameraDetections.kt`, `CameraDetector.kt`;
  - `SharedPreferencesKeys` (2 keys), `BasicSettingsScreen` (2 toggles);
  - `app/build.gradle.kts` (TFLite deps, arm64-only TFLite libs, `noCompress tflite`);
  - `assets/camera_detect/` and `assets/licenses/camera-detect/NOTICE`;
  - `CameraVisionMathTest`;
  - harness `scripts/experimental/camera-detection-probe/harness/`.
- **Not done:** install and a look with the live camera, day and night (Impulse not installed by this session, per the CarPlay session's rule).
- **Risks:**
  - GPU contention with the WebView cluster and the projections (the app-freeze history in libgsl/hab);
  - GPU memory held while the detector option is on;
  - a run over 2 s parks the detector until the next process start (durable event `camera_detect kind=stalled`);
  - night tuning was only checked on cluster screenshots.
- **Next:**
  - install, turn both options on, and watch reverse at night;
  - check `cluster-diagnostics` `camera_detect` (ready/stats);
  - tune the `CameraToneCurves` constants if the look is too strong.
- **Car state:** `/data/local/tmp/fxh/` (harness dex) and `/data/local/tmp/detp/` (probe files, GPU cache). The 189 MB harness APK copy was deleted.

## 2026-12-10 — Camera vision v2 (detector tuning + options moved to Minimalist)

Installed on the car 09:37 (parked): debug APK from a clean worktree (HEAD + this change only, CarPlay assets copied in, same
file list as the usual build) and Minimalist 1.0.11 copied into `files/themes/minimalist` (old files `*.bak-camera-r7`). Theme
reloaded and logged `setClusterCameraVision enhance=true detect=false` (its defaults: the keys are new), so **detection is off
until the owner turns on Câmera > Avançado > Detecção de objetos**. Direct camera path confirmed this morning
(`camera_stream mode=direct state=live`, 08:36/08:46/09:06).

Changes:
- Missed car: the detector's 320 input aliased (one bilinear tap for a 3.3× shrink). Owner's frame: SUV 0.32 → 0.44 with
  four taps (`GlFanout.camDet`). Threshold 0.30 for every class (was 0.40 for vehicles).
- Outline: mask 160 × 160 from the interpolated logit (`CameraDetections.paintMask`, `EDGE_LOGIT`, `BOX_PAD`, `MASK_KEEP`),
  box easing (`BOX_EASE`), shader line where the mask crosses 0.5 (`FX_BODY`).
- Options: bridge 1.0.5 `setClusterCameraVision` → `CameraVisionSettings.set`; removed from `BasicSettingsScreen`. Minimalist
  menu restructured (`cameraLogic.js` pages, `cameraScreen.js` popup + `handleBack`, `main.js` BACK hook, CSS
  `.camera-advanced`). The "OK para config" hint was never hidden at start (visible when centred on the car): fixed.

Validation: unit tests 9/9, camera rules check ok, dev preview key flow, harness on the car (`suv.raw` made from the owner's
08:49 cluster screenshot; old overlays are baked into it, the new SUV outline is the thin one). Harness CPU with detect only:
45 % of one core for the harness process (same as before).

Risks / next:
- Threshold 0.30 for vehicles may add false "carro" hits; the 2-of-3 tracker should keep one-offs off. Watch on the car.
- `MASK_KEEP` 0.4 lags the outline ~0.1 s behind a moving object.
- Live check needed: turn detection on, reverse near parked cars, screenshot `screencap -d 4`.
- Publishing Minimalist 1.0.11 to the catalog is not done (bobaoapae/preview).

Commands: `./gradlew :app:testDebugUnitTest --tests "*CameraVisionMathTest*"`, `node cluster-widgets/dev/check-minimalist-camera.mjs`,
`npm run build` (Minimalist), worktree `assembleDebug -x installCarPlayAgentDependencies -x generateCarPlayBridgeAssetsDebug`,
harness `FxMain … suv.raw … detect`, push + `pm install -r -t`.

### Update 10:06 — effects on the cluster only, loading chip (installed)

Recordings (impulse-home's recorder is a hub subscriber) had the enhancement and detection burnt in; now only the cluster's own
picture gets them (`Output.effects` = not owned). Post-processing for recordings is a possible future feature in impulse-home's
player, not started. While the model loads, the cluster picture shows a pulsing "Detecção iniciando" chip. Harness: `FX_SUB=1`
adds a subscriber output (`<out>.sub.rgba`), checked plain. Installed 10:06 while parked (owner was in the Avançado popup);
detection still off on the car (theme default) until the owner turns it on.

### Update 13:43 — loading chip moved

Owner: the chip at the top right was mostly hidden. It is now centred at the bottom of the rear picture, 96 px (of 720) up so it
clears Minimalist's bottom bar, or above a side picture's soft edge. Harness-checked on the car, installed 13:43 while parked.
Owner dropped recording post-processing (no follow-up).

## CarPlay guidance without a maneuver distance — 2026-12-11 (399153ec)

Owner question: can CarPlay with Google Maps / Waze give arrows and the D3 map? A report from another
car (not measured on ours: this car has no CarPlay route since 12-07, only `carplay_session stopped`
and silent-stream restarts) said Apple Maps sends state + road + maneuver + distance; Google Maps sent
road + maneuver with no distance; Waze sent only state 0 (no route).

Code before: `CarPlayHudPolicy.textDirections` needed a guiding state AND road AND distance AND a known
unit, else inactive → no arrows and no cluster map (`CarPlayMapDemandPolicy` needs `navigating`).

Change: guiding state (ROUTE_SET / PROCEED_TO_ROUTE) + road = active. No distance or an unknown unit →
`distance=""`, `distanceM=null` (never guessed); the mapped turn/exit still go out; unmapped maneuver
stays text-only. Road still required; other states unchanged. HUD already handles an arrow with no
distance (AA does it too); theme contract unchanged (same fields, empty distance).

Validation: CarPlayHudPolicyTest 25 (new: roadAndManeuverWithoutDistance…, missingRoadFailsClosed;
updated proceedToRoute), CarPlayGuidanceTest 18, CarPlayGuidanceReaderTest 5, CarPlayMapDemandPolicyTest 6,
HudOverlayModelTest 28 pass; assembleDebug OK (build worktree C:/pr152lf/pwr). Not on the car.
Open: needs an iPhone route with Google Maps — check `carplay_guidance_trace kind=sample`
(hasDistance=false hasRoad=true active=true) and whether `carplay_cluster_video` follows (the phone
only sends cluster video if the app supports the CarPlay cluster display: A confirmar). Waze: nothing
to do on our side if it really sends no route; an always-on map while CarPlay is linked would only
help if Waze sends cluster video (A confirmar).

## 2026-12-11 — Overscan fix missing from the car build

- Inset before the bar at boot: the APK on the car (installed 2026-12-10 13:43) has neither `startOverscanPowerMonitoring` nor `bottom_bar_overscan_power`, and still writes overscan in the boot receiver. The fix is uncommitted, so a build made outside the main checkout drops it.
- Next: commit `BottomBarService.kt` + `BottomBarBootReceiver.kt`, install, test a power cycle.

## 2026-12-11 — Minimalist camera "Mostrar"
Files: minimalist `camera/{cameraLogic,cameraScreen,cameraTriggers(new),compactTbt}.js`, `core/{main,state}.js`, `styles/night.style.css`,
shared `car/carConstants.js`, `runtime/clusterRuntime.js`, `bridge/ThemeBridgeImpl.kt`, `dev/check-minimalist-camera.mjs`,
THEME_GUIDE, themes-contract-v1, built `Themes/v1.0/minimalist/app.html`. Theme version left at 1.0.11.
Commands: check script, `npm run build`, preview `minimalist-theme-dev`.
Risks / not verified:
- Turn-light and hazard values only seen at rest ("0") on the car; the 60/40 deg and 3 s thresholds are guesses to tune while driving.
- The camera may take a moment to start when called (it stays warm only 5 s after release): measure for the blind spot.
- Centro with "Sobrepor mapa = Não" and a map running: a called camera stays hidden by the map (existing rule).
Installed 2026-12-11 10:38 (parked): worktree build of d957a848 + the `ThemeBridgeImpl.kt` lines, theme copied (backup
`app.html.bak-camera-r8`). On the car the four keys are listed and readable (0/0/0/-11) and the saved "Sempre visível = Sim" shows
as "Sempre". Not yet tried: any triggered mode on the car (owner's setting left at Sempre).

### Update 2026-12-11 — detection parked, night de-bloom

- Owner: detection unreliable at speed, so parked: `CameraVisionSettings.DETECTION_ENABLED = false` (theme value ignored; Minimalist's row still shows but does nothing; another session was editing Minimalist camera files, so the row was left).
- Night enhancer de-bloom: `CameraVeil.kt` (dark-channel veil at 160x64), curves built after it, tile equalisation off, target 0.30, light unsharp. Day unchanged (scaled by darkness).
- Tuned on owner recordings 2026-12-09 19:43-20:08 (USB stick, /mnt/media_rw/1878-31DF/Android/data/com.havalh6.viewer/files/recordings, root via telnet to read). Before/after: DOCS/handoff/camera-night-debloom-before-after.jpg.
- Validation: CameraVisionMathTest 10/10; harness on the car with the new APK on 3 night frames (old vs new shader); installed 2026-12-11 10:59 parked (P), no crash, theme sent enhance=true detect=false. Not yet seen live at night.
- Risk: noise grows inside big lamp glows (gain cap 2.9x). Next: try SCI (tiny low-light model) offline on the same frames.

## Max AC na partida a frio — 2026-12-11

Arquivo: `app/src/main/java/br/com/redesurftank/havalshisuku/managers/ServiceManager.java`
(`scheduleMaxAcStartupCheck`, `traceMaxAc`, `enableMaxAcOn(String trigger)`). O Max AC não
rodava nunca na partida a frio porque só ouvia a transição de `driving_ready`, que acontece
antes do app subir. Agora há uma leitura ao vivo 20 s após o init, como a cortina já fazia.

Comandos: `gradlew :app:assembleDebug -x installCarPlayAgentDependencies` (ok); push +
`pm install -r -t` + `cmd package compile -m speed -f` no carro (192.168.1.69). O APK incluiu
alterações locais não commitadas de outras sessões (bottom bar, câmera Minimalist etc.).

Verificado no carro: o check roda e decide (`max_ac_skip below_threshold`, 25 °C < 35 °C).
Não verificado: a ativação de fato (precisa cabine ≥ limite) e o tempo de 20 s contra o HVAC
aceitar comandos tão cedo. Risco: se o app reiniciar com o carro ligado e a cabine quente, o
Max AC liga de novo (intencional). Próximo passo: num dia quente, conferir `max_ac_activate`
em `cluster-diagnostics`; o dono pode baixar o limite (padrão 35 °C, não configurado).

### Update 2026-12-11 17:31 — SCI on the camera

- Owner chose SCI after the offline compare (DOCS/handoff/camera-night-sci-compare.jpg). New `streams/CameraSci.kt` (weights + GLSL, MIT notice inside), `GlFanout.updateSci()` (conv1 pass per frame, flipV=true) and fxBody (conv2/conv3, luma gain mixed by `CameraVeil.night`). Veil now scaled by `night()` (0.32→0.24 mean) instead of darkness().
- Validation: CameraVisionMathTest 11/11; harness on car matches prototype after fixing an upside-down f1 texture; frame rate/CPU unchanged in harness; installed 17:31 parked, live day picture OK. Not seen live at night yet.
- Risk: extra GPU work per frame (one camera-sized pass + 25 fetches/pixel), unmeasured as GPU time.

## 2026-12-11 — Camera card-edge fade, OEM gauge showing through
Files: `projectors/ClusterCameraHost.kt` (`masksChanged`, `refreshInsets`, `logInsets`), `projectors/InstrumentProjector2.kt` (`updateNativeMaskViews` now wraps `applyNativeMaskViews` and calls `ClusterCameraHost.masksChanged()`).
Cause (inferred from the order of events in cluster-diagnostics): with a warning already up at theme load, the camera is placed ~0.4 s after `PAGE_STARTED`, before the native masks are visible, so the insets copy under the card-edge fade came out empty and the car's gauge showed through. The camera now copies the insets again when the masks change (150 ms debounce).
On the car: the first build (17:29) was reported as "still shows"; the 18:03 build (same fix + ac9708ba + `logInsets`) was reported fine. cluster-diagnostics 18:06: `cluster_camera kind=insets masks=true shown=true size=144x720 bottomOpaquePct=100` with a warning up. Why the 17:29 report differed is not known (A confirmar).
Risk: one inset copy + GL upload per mask update while the camera is up; `logInsets` samples ~3000 pixels per copy (log line only). AA and CarPlay maps copy their insets the same way and never re-copy on mask changes: same weakness possible, left alone (kept isolated).

## 2026-12-12 — Camera denoise + sharpening (day and night), mild day contrast

- Files: `streams/GlFanout.kt`, `streams/CameraVeil.kt`, `CameraVisionMathTest.kt`, `docs/architecture/camera-vision.md`, `DOCS/handoff/camera-clean-sharpen-*.jpg`.
- Commands: worktree build `:app:testDebugUnitTest --tests '*CameraVisionMathTest*' :app:assembleDebug -x installCarPlayAgentDependencies -x generateCarPlayBridgeAssetsDebug` (12/12, OK); installed on the car in P.
- Risks: GPU now ≈ 22–25 ms per night frame (of 33): watch for dropped camera frames on the cluster; the "Melhoria noturna" switch now also drives the daytime filter.
- Next: check live at night and on a dull day; owner should clean the rear lens (smudge low right).

## 2026-12-12 — Camera sharpening "forte" default

- File: `streams/GlFanout.kt` (constants + 8-tap local contrast in `CLEAN_FN`); docs `camera-vision.md`.
- Risk: crunchier grain/halo on very high-contrast edges (guide lines). Revert = constants back to 2.0 / 0.06 / 0.05 and drop LOCAL_CONTRAST.
- Next: owner to judge live at night.

## 2026-12-12 — Camera guide lines auto hide/show

- Files: `streams/CameraGuideLines.kt`, `streams/GuideLinesTool.java`, `streams/ImpulseStreams.kt`, `app/proguard-rules.pro`, test, `camera-vision.md`.
- Risk: lines reappear ~1 s after the car's camera screen opens (root telnet + app_process). If Impulse dies while hidden, the lines stay hidden until the next camera-screen open (that write shows them).
- Revert/off: pref `camera_hide_guide_lines` = false.

## 2026-12-12 — CarPlay map for Waze (installed 19:35, works) + D0 black recovered

- **Measured on the car:** Waze with an active route sent only guidance state 0 (19:21); Google/Apple Maps guidance and the D3 map worked (18:46-18:57).
- **Change:** see `docs/architecture/carplay-early-mount-cluster.md`, "Map for apps without route guidance". Files: `navigation/CarPlayNavigationAppState.kt` (new), `CarPlayNavigationMonitor.kt`, `CarPlayMapDemandPolicy.kt`, `CarPlayClusterController.kt`, two tests.
- **Car, 19:38, in P:** a new Waze route opened the D3 map in 0.8 s, with Waze's own map (screenshot + `carplay_phone_navigating`).
- **Next:** end a Maps route and check that the map closes (Waze: closed at 19:43:50).
- **Risk:** if CarPlay keeps the navigation state on after a Maps route ends, the map would stay open longer than before.
- **D0 black (cause unknown):** the OEM decoder was stuck; recovery steps in the same document. If it returns, capture logcat before restarting anything.

## 2026-12-12 — Waze turn data over CarPlay: open, continue 12-13

- **Goal (owner):** Waze turns as data for the HUD and the turn card. No picture reading for now.
- **Change:** guidance is requested at route start, like the OEM app: `navigation/CarPlayGuidanceRequest.kt` (new, 4 tests), `CarPlayNavigationMonitor.kt`. Background, test table and next steps: `docs/architecture/carplay-early-mount-cluster.md`, "Waze turn data".
- **On the car since 20:15:** this change plus the camera-view work. Waze still sent nothing, with the cluster display on and off.
- **RISK, check first:** Google/Apple Maps guidance was NOT tested with this change. Start a Maps route and look for `carplay_guidance_trace kind=sample state=1`. If it is missing, revert this commit.
- **Car state:** cluster display back on (`advertise=1`, CarPlay restarted 20:22), test files removed. Not checked after that: iPhone reconnected, map on D3.
- Checks: CarPlay, NavigationOwnership and AA cluster unit tests, `:app:assembleDebug` (`-x installCarPlayAgentDependencies`).

## 2026-12-12 — Night shadow floor

- File: `streams/GlFanout.kt` (one line in the SCI branch); docs + `DOCS/handoff/camera-night-shadow-floor.jpg`.
- Note: Impulse restarted twice at 19:49 before this install (not this session); another session's build may have been replaced.

## Max AC: limite, saída manual e rótulos — 2026-12-13

Arquivos: `managers/MaxAcPolicy.kt` (regras + teste), `ServiceManager.java`, `InstrumentProjector2.kt`,
`BottomBarUI.kt`, `BottomBarV2Components.kt`, `mainAcControl.js` (Minimalist), `themes-contract-v1.md`.
Instalado no carro em 2026-12-13 ~18:40 (APK + Minimalist); não commitado. O build do Minimalist
inclui as mudanças de câmera não commitadas da outra sessão (1.0.13).

Não verificado no carro: ativação com 34 °C, saída ao mexer no ventilador/temperatura e os rótulos
com o Max AC ligado (cabine abaixo do limite). Conferir `max_ac_end reason=user_change` em
`cluster-diagnostics`. Risco: mudança vinda do próprio carro até 4 s após uma escrita automática é
ignorada. Conhecido: se o Impulse reiniciar com o Max AC ligado e a cabine já abaixo do limite, o A/C
fica em 7/16 °C sem Max AC ativo (visto em 12/12 13:42).

## 2026-12-12 — Minimalist camera: shorter side fades on "Principal" (1.0.13)
- Owner: the side fades hide part of the principal view. Only that view changes: CSS fade left 22% → 10%, right 22% → 16% (menus on the right need it); 360 and "Ambas" unchanged; the right stays 0 with the car's card/warning.
- Files: minimalist `night.style.css`, `cameraScreen.js` (class `principal`), `theme.xml`, built `Themes/v1.0/minimalist`.
- Checks: `check-minimalist-camera.mjs` ok, computed fades checked in the simulator, `npm run build`. NOT installed, not seen on the car, not committed.
- Also checked: AA and CarPlay maps copy the card-edge insets only when the map window/card changes, never when the masks change (same weakness as the camera had; not observed). Not changed.

## 2026-12-12 — Side-by-side in the cluster camera: centre strip removed
- Owner asked: a side-by-side choice in the theme camera, restored after the car's 360° screen closes; strip with buttons removed.
- Measured (car in P, 20:16): the soft switch does nothing with the 360° screen closed, so a theme option is NOT added. Open test: does the picture keep side-by-side if the screen closes without `soft 0`?
- Done: while `CameraViewSelector` holds side-by-side, `GlFanout` draws only the two flanks (452 of 1056 columns each), joined in the middle; cleared at once on screen close and on R. Files: `streams/GlFanout.kt`, `managers/CameraViewSelector.kt`.
- Limit: if another view is tapped on the car's own screen while side-by-side is held, the cluster picture still has its centre removed until the screen closes (not tested).
- Checks: assembleDebug, `CameraViewTest`, `CameraVisionMathTest` pass. NOT installed, the crop not seen on the car, not committed.
- 2026-12-13 ~13:20: theme 1.0.13 (shorter fades) copied to the car (previous: `app.html.bak-camera-r9`). The app part (strip removal) is NOT installed yet: waiting for the camera-view session's install; build from a clean worktree, the main checkout holds other sessions' unfinished A/C and bottom-bar edits.
- 2026-12-13 18:33 (car in P): app installed = a407e388 + my `CameraViewSelector`/`GlFanout` hunks (clean worktree). App restarted, theme loaded, no crash. Strip removal not yet seen on the car.
- Hold test 2026-12-13 13:16 (owner, wheel button): side-by-side does NOT stay after the screen closes (single view 2 s and 15 s later; the app's `soft 0` ran at close, a close without it was not tried). So no theme option.
- Seen during the test: parking guide lines appeared on the cluster camera and `camera_guide_lines ok=false` was logged (value=1 not confirmed). Not investigated.

## 2026-12-14 — Camera "Lateral" tried and removed; side cameras findings

- Built a "Lateral" choice cut from the 360° top view (Minimalist 1.0.14, bridge 1.0.6); the owner wanted the
  car's real side camera instead, so it was removed before committing. Theme is 1.0.15; bridge stays 1.0.5.
- The real side camera (`SEL` 3/4) shows only while the car's 360° screen is open and does not survive closing
  (`docs/avm-camera-commands.md`). Open question for later, with the owner: open the screen on a blind spot
  (covers the centre display; behaviour at road speed untested).
- Committed with this: the shorter fades and the side-by-side strip removal. The strip removal also applies to
  hub subscribers' copies of the picture while side-by-side is on (not gated on `effects`).
- Validation: camera checks, `npm run build`, `:app:assembleDebug`, `CameraViewTest`, `CameraVisionMathTest`,
  `CompatTranslationLayerTest` (stale 1.0.5 expectation fixed). Strip removal not yet seen on the car.
