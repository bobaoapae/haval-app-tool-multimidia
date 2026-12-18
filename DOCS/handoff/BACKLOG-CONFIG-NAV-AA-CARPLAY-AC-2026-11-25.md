# Backlog — ajustes de configuração: navegação, AA/CarPlay e ar-condicionado (2026-11-25)

## Progresso — 2026-11-27

- **Item 1 — feito (não testado no carro).** Opção removida da tela; decisão do owner:
  o auto-start **nunca** move AA/CarPlay para o D3
  (`DisplayAppLauncher.isAutoMoveProjectionToClusterEnabled()` = `false`). Envio
  explícito pela UI continua funcionando. `desiredAndroidAutoDisplayId` /
  `desiredCarPlayDisplayId` não são apagados (o fluxo CarPlay D3 depende deles). "Abrir
  Impulse Drive na projeção do cluster" virou item próprio, no mesmo lugar. A pref
  `AUTO_MOVE_PROJECTION_TO_CLUSTER` ficou como legado e saiu do modo revisão.
- **Item 2 — feito em 2026-11-30 (não testado no carro).** `CLUSTER_SHOW_NAVIGATION` controla
  o curva a curva do tema **e** o mapa no D3. Linha renomeada, agora no topo do card "Exibição do
  cluster" (antes era uma linha separada, abaixo dos cards; o mapeamento abaixo estava errado).
  AA: `AaClusterDemandPolicy`. O tema ainda precisa pedir o mapa; Default, Minimalist e ApexGT
  (fontes v1.0) já pedem quando a sessão começa. Widgets do hub, HUD e radar não mudam. Ponte e
  contrato v1.0 não mudam. A pref mudou de chave
  (`clusterShowNavigation` → `clusterAutoNavigation`, default true): todos começam ligados e o
  valor antigo é ignorado; quem desligar a partir de agora fica desligado.
  CarPlay: não existe na v10. Está na branch local `feature/cluster-nav-toggle-carplay` (worktree
  `haval-carplay-nav-toggle`, a partir de `integration/carplay-v10`, sem commit). "Mapa no cluster"
  do card CarPlay continua necessário, pois é o que arma a ponte no boot. Ao juntar com a v10:
  conflito esperado em `wantsOutput` (manter `AaClusterDemandPolicy` + `mayShowMap`) e em
  `TelasScreen` (ficar com `TbtCardSection` e levá-lo ao card).
- **4b, reforço (2026-11-30):** o reconcile descarta o marcador se o app de A/C estiver ativo,
  então cada start do Impulse volta a desativá-lo.
- **Item 4a — feito.** Decisão: o pedido do viewer é o opt-in. Toggle removido; o
  `ViewerClimateBridgeService` não consulta mais `VIEWER_CLIMATE_HANDOFF` (legado).
  `HvacSuppressionPolicy.leaseHeld(holders)` = qualquer holder. Quem tinha a pref `false`
  com o viewer instalado passa a ter a entrega do A/C ao viewer.
- **Item 4b — feito (não testado no carro).** Pref `HIDE_HVAC_SCREEN`, item "Não mostrar a
  tela do ar-condicionado ao mudar o ar" (Climatização). Vira o holder `user_hide_screen`
  do `HvacPanelSuppressor`, re-derivado da pref a cada reconcile (start do serviço, modo
  revisão entrar/sair). O resume de 300 ms do `ServiceManager` agora checa `isHeld()`
  antes do `pm enable`. Um disable que não pegou (Shizuku fora) limpa o marcador, para o
  próximo reconcile tentar de novo.
- Validação: `assembleDebug` ok; `testDebugUnitTest` 814 testes, 1 falha **pré-existente**
  (`SteeringWheelNativeConfigSourceContractTest`: hash fixado em bytes LF; falha também
  com o `ServiceManager.java` intocado neste checkout Windows CRLF).

Status original: **anotado, não implementado.** Notas do owner para tocar depois. Os
locais de código abaixo foram mapeados nesta sessão (branch
`feature/new-screen-enhancements-v10`); nada foi alterado em código.
Itens marcados "A confirmar" são decisões em aberto, não fatos.

Antes de mexer em qualquer item que toque CarPlay: ler
`docs/carplay-cluster-regression-contract.md`. Manter AA e CarPlay isolados.

---

## 1. Remover "Mover navegação para o cluster ao iniciar" (grupo "Outros")

Pedido: com as novas implementações de AA e CarPlay no cluster, a opção não faz
mais sentido e pode ser removida.

Onde está hoje:

- UI: `BasicSettingsScreen.kt:2780` — `SettingItem` sem `group`, por isso cai no
  balde "Outros" (`SettingsRedesign.kt:111-119`).
- Pref: `AUTO_MOVE_PROJECTION_TO_CLUSTER` (`SharedPreferencesKeys.kt:530`).
- Leitura: `DisplayAppLauncher.isAutoMoveProjectionToClusterEnabled()` (default
  **true**) → `resolveAutoLaunchConfig()`, aplicado só no auto-launch de startup
  (`InstrumentProjector2.triggerAutoLaunch`), e só quando AA/CarPlay é o app
  inicial do cluster na tela Telas.
- Modo revisão: `StealthModeManager.kt:135` salva/restaura a pref.

Cuidados ao remover:

- O sub-switch **"Abrir Impulse Drive na projeção do cluster"**
  (`CLUSTER_PROJECTION_OPENS_DASHBOARD`, lido em `BottomBarService.kt:275` e
  `StealthModeManager.kt:130`) mora no `customContent` desse mesmo item
  (`alwaysShowCustomContent = true`). Precisa de um novo lugar ou ser removido
  junto. A confirmar.
- Que comportamento fica fixo sem a opção: o default atual é `true` (manda AA/CarPlay
  para o D3 no auto-start). A confirmar se fica `true`, `false`, ou se a própria
  escolha "AA/CarPlay como app inicial do cluster" em Telas também deve sair.
- Desligar hoje apaga `desiredAndroidAutoDisplayId` / `desiredCarPlayDisplayId`.
  Definir a migração para quem já tem a pref gravada.

## 2. Renomear "Navegação do Android Auto no painel"

Pedido: renomear para **"Iniciar projeção AA ou CarPlay no cluster
automaticamente ao iniciar um trajeto"** e colocá-la no card de "Exibição do
cluster", acima dele.

Onde está hoje:

- UI: `TelasScreen.kt:1301-1340`, já dentro do card "Exibição do cluster"
  (`TelasScreen.kt:1128`), depois das opções de consumo/Sport.
- Pref: `CLUSTER_SHOW_NAVIGATION` (`SharedPreferencesKeys.kt:445`, default true).
- Leitura: `AndroidAutoClusterController.navigationShownOnTheme()` e
  `ThemeBridgeImpl.kt:558`.

**Atenção: não é só troca de texto.** Hoje o switch controla apenas se o tema
recebe o JSON de direções do AA (o card curva a curva). Desligado, o tema vê
"sem navegação"; o HUD e o radar não mudam. Ele não inicia nem para projeção
nenhuma diretamente. O nome novo promete duas coisas que o código atual não faz
de forma explícita:

- iniciar a projeção/mapa no cluster ao começar um trajeto. Verificar se o mapa
  do AA no D3 já sobe hoje por efeito indireto (o tema Minimalist pede o mapa
  quando há navegação; o Default nunca pede). Se for o caso, o switch já tem esse
  efeito, mas só para AA e só em temas que pedem o mapa;
- cobrir CarPlay. Verificar se o curva a curva do CarPlay passa por
  `CLUSTER_SHOW_NAVIGATION`; no mapeamento desta sessão, só o caminho do AA lê a pref.

A confirmar:

- se o card curva a curva do tema continua amarrado a esse switch ou ganha um
  controle próprio;
- "acima deste": um card próprio acima de "Exibição do cluster", ou a primeira
  linha dentro dele.

## 3. Outras opções de navegação / AA / CarPlay para revisar

Inventário levantado nesta sessão (para o owner decidir; nenhuma mudança feita):

| Opção (tela) | Pref / local | Observação |
|---|---|---|
| Navegação do Android Auto no painel (Telas) | `CLUSTER_SHOW_NAVIGATION` | Item 2 |
| Mover navegação para o cluster ao iniciar (Básico › Outros) | `AUTO_MOVE_PROJECTION_TO_CLUSTER` | Item 1 |
| Abrir Impulse Drive na projeção do cluster (dentro do item 1) | `CLUSTER_PROJECTION_OPENS_DASHBOARD` | Precisa de destino se o item 1 sair |
| **Deslocar Android Auto no cluster** (Básico) | `ENABLE_AA_CLUSTER_OFFSET`, `AA_CLUSTER_LEFT_OFFSET` — `BasicSettingsScreen.kt:3758` | Desloca a projeção AA inteira no D3. Forte candidata a sair junto com o item 1 |
| Retângulo do mapa AA no D3 | `AA_CLUSTER_MAP_CUSTOM_BOUNDS` | Só pref, sem UI |
| App inicial do cluster = AA/CarPlay (Telas › StartupAppsDialog) | `StartupAppsDialog.kt:93` | Avaliar junto com o item 1 |
| Avisos "AA experimental" / "CarPlay não testado" (Telas) | `TelasScreen.kt:4210-4290` | Textos antigos (ex.: "AA não redimensiona, apenas recorta"); provavelmente desatualizados |
| Android Auto Patch + "Montar o Service do mapa do cluster ao ligar" (Instalar Apps) | `AA_PATCH_AUTO_MOUNT` (off por padrão), `AA_CLUSTER_SERVICE_AUTO_MOUNT` | Descrição genérica; revisar textos/defaults |
| Apple CarPlay Patch (Instalar Apps) | `CARPLAY_PATCH_AUTO_MOUNT` | Idem |
| Atalho de projeção no Dock | `BOTTOM_BAR_SHOW_PROJECTION_SHORTCUT` | Ok, só confirmar se continua útil |
| Desativar navegador GPS nativo (Neusoft) | `DISABLE_NATIVE_NAVIGATION` | Aparece em `PerformanceScreen.kt:80` **e** em `ImpulseHomeSetupDialog.kt:209` |
| Bloquear dados móveis no AA/CarPlay (Básico) | `MOBILE_DATA_BLOCK_ON_PROJECTION` | Não é de navegação; manter |
| HUD › Mostrar navegação e afins | `HUD_NAV_*` | Independente do cluster; manter |

## 4. Ar-condicionado

### 4a. Remover da UI "Ar-condicionado pelo Haval H6 3D"

Pedido: remover a opção, mantendo a possibilidade de configurar via API pelo
Impulse Home.

- UI: `BasicSettingsScreen.kt:1020-1050` (grupo Climatização; só aparece quando o
  viewer declara `API_CLIMATE_HANDOFF`).
- Pref: `VIEWER_CLIMATE_HANDOFF`, gravada por `HvacPanelSuppressor.setFeatureEnabled()`.
- **Bloqueio:** a API hoje recusa a licença quando a pref está desligada
  (`ViewerClimateBridgeService.kt:165`;
  `HvacSuppressionPolicy.leaseHeld(holders, isFeatureEnabled())` em
  `HvacPanelSuppressor.kt:119,158`). Sem o toggle na UI, ninguém liga a pref. É
  preciso um caminho de API para o viewer/Impulse Home ligar e desligar (ex.: uma
  mensagem nova no bridge), ou tratar o pedido do viewer como opt-in. Isso muda o
  contrato da API do Impulse, então a retrocompatibilidade com viewers atuais
  precisa ser validada antes. A confirmar.
- Quem já tem a pref `true` deve continuar funcionando.

### 4b. Nova opção: "Não mostrar a tela do ar-condicionado ao mudar o ar"

Comportamento pedido: com a opção ligada, o Impulse desativa o app de A/C do carro
(`com.beantechs.hvac`) sempre que inicia e o mantém desativado. Uma mudança pelo
volante não pode reabilitá-lo.

Por que hoje ele "desabilita e logo reabilita": `ServiceManager.updateData`
(`ServiceManager.java:2393-2507`) suspende o app em todo comando HVAC
(`pm disable-user` + `am force-stop`) e agenda um `pm enable` 300 ms depois
(`HVAC_RESUME_DELAY_MS`). Esse caminho já pula a suspensão e a retomada quando
`HvacPanelSuppressor.isHeld()` é verdadeiro.

Caminho natural (A confirmar):

- a nova pref vira um holder do `HvacPanelSuppressor` (ex.: `"user"`), adquirido
  no start do serviço e no reconcile. Isso reaproveita o marcador
  `HVAC_SUPPRESSED_BY_APP`, o reconcile no start e no `BOOT_COMPLETED`, e o guard
  `isHeld()` do `updateData`;
- `HvacSuppressionPolicy.leaseHeld` hoje exige `VIEWER_CLIMATE_HANDOFF`. É preciso
  separar "feature do viewer" de "supressão pedida pelo usuário";
- desligar a opção devolve o app na hora, com `pm enable` confirmado, como o
  toggle do viewer já faz;
- modo revisão: `StealthModeManager` hoje não toca no A/C. Incluir a nova pref e
  garantir que o carro vá para a revisão com o app de A/C ativo.

Custo conhecido (medido no carro em 2026-09-22, ver o KDoc de
`HvacPanelSuppressor`): com o app desativado, os botões físicos e o knob continuam
funcionando e `car.hvac.panel_display_notify` continua disparando, mas **a aba de
A/C da barra lateral (nav-bar) para de abrir a tela**. A descrição da opção
precisa dizer isso.

---

## Validação esperada quando implementar

- `./gradlew :app:testDebugUnitTest` (incluindo testes de `HvacSuppressionPolicy`) e
  `./gradlew :app:assembleDebug`.
- No carro: boot frio com a opção 4b ligada; mudar a temperatura pelo volante e
  confirmar que o app de A/C continua desativado; desligar a opção e confirmar a
  volta; entrar e sair do modo revisão; viewer com e sem licença (4a).
- Item 2: trajeto no AA com Minimalist e com Default; CarPlay separado.

## Follow-up on v10 — 2026-12-02

- CarPlay's cluster map now also requires the Telas switch: `settingOn = isMapEnabled() && AndroidAutoClusterController.navigationShownOnTheme()`. The Telas switch calls `CarPlayClusterController.settingChanged()`.
- There is now one switch, in "Exibição do cluster". The TbtCardSection header switch (a duplicate from the CarPlay merge) is gone. The card follows the pref through a SharedPreferences listener, so its layout controls enable and disable with the switch.
- Validation: `:app:assembleDebug` passed. `:app:testDebugUnitTest` ran 1061 tests with 14 failures, all pre-existing (CarPlayBootstrapRoot, CarPlayResidentProof, CarPlaySafetyPublicationGate, SteeringWheelNativeConfigSourceContract). Not tested on the car.
- feature/cluster-nav-toggle-carplay and its worktree haval-carplay-nav-toggle are superseded by v10.

## Service on the main screen — 2026-12-03

- "Ao deslizar a barra para cima" now uses horizontal selector buttons (ServiceChoiceButtons). Impulse Home comes first while `com.havalh6.viewer` is installed. Old "specific app + com.havalh6.viewer" choices, which the Impulse Home setup dialog writes, show as Impulse Home. If Impulse Home is chosen but not installed, the swipe opens Impulse Drive.
- "Abrir Impulse Drive na projeção do cluster" is now "Iniciar serviço na projeção no cluster". It moved to Telas, below the AA/CarPlay switch. Its on/off is still CLUSTER_PROJECTION_OPENS_DASHBOARD, so existing values and stealth mode still apply. The service comes from CLUSTER_PROJECTION_START_ACTION/_PACKAGE (default Impulse Drive) and uses the same options as the swipe.
- Trigger (owner: "Both"): the AA/CarPlay app moved to D3, as before, and the AA/CarPlay cluster map starting, once per trip and source (ClusterServiceStartLatch, released when that source's navigation or session ends).
- Validation: built in an isolated worktree with only these hunks. `:app:assembleDebug` passed. 1067 tests ran with the same 14 pre-existing failures, and ServiceChoiceTest passed. Not tested on the car.
- Downgrade note: an older build reads "impulse_home" as Impulse Drive.

## Bar config popup — 2026-12-03

- Configurações > "Habilitar barra inferior de rápido acesso": while the bar is on, the card shows the current bar and a "Configurar barra" button. The inline options (auto-hide, left pane, version, size, swipe up) moved into BottomBarConfigDialog. The prefs and BottomBarState writes are the same as before, and every change applies at once.
- The previews are the real bar: res/drawable-nodpi/bar_preview_{classic,modern,modern_large}.webp (about 30 KB in total) are BottomBarContent cropped to the bar. To regenerate them on the hudtest emulator, run androidTest `BottomBarConfigRenderTest#renderRealBarsForPreviews` (wm size 1920x720, density 160), then copy `files/hud-renders/bar_preview_*.webp`. Do this whenever the bar's look changes. The size cards read their heights from BottomBarGeometry.
- Renders: docs/handoff/bar-renders/ui/bar_config_*.png.
- Validation: built in an isolated worktree. assembleDebug and assembleDebugAndroidTest passed. 1084 unit tests ran; the 14 failures all come from the 4 known classes. Not tested on the car.

## Bar tweaks — 2026-12-03 (owner)

- Closing an app from the dock is a swipe UP on its tile again, which reverts that part of 489fc88e. Known trade-off: a swipe up that starts on a tile closes the app instead of running the bar's swipe-up action.
- Normal size: the dock gap is 2dp smaller at every dock length (NORMAL_DOCK_GAP_TRIM_DP), so 14/12, and 10 for a full dock. V2Metrics.NORMAL keeps 12, because Grande blends from it.
- Grande: the temperature is 2sp bigger (LARGE_TEMP_FONT_BOOST_SP) and the seat ventilation glyph 15% bigger (LARGE_SEAT_ICON_SCALE), in the same slots, so the layout and the side groups' inward shift don't change.
- Renders: docs/handoff/bar-renders/ui/bar_tweaks_before_after.png. The popup's bar_preview_*.webp were recaptured after the change.

## Bar setting round 2 and Telas TBT title — 2026-12-04 (owner)

- Configurações bar row: the bar picture always shows (BottomBarPreview, dimmed while the bar is off). While the bar is on, a "Configurar" button sits between the title and the switch (BottomBarConfigureButton, through the new SettingItem.headerAction). SettingsRow now honours alwaysShowCustomContent, so the expanded area stays visible with the switch off. No other item sets that flag.
- Moderna (v2) is the default when BOTTOM_BAR_VERSION is unset: BarVersion.fromKey, BottomBarState, BottomBarService and BasicSettingsScreen. A stored "old" stays Clássica. Moderna comes first in the popup.
- Popup Comportamento: the previews are animated (one graphicsLayer translation each, looping only while the dialog is open), and every description is one line (maxLines 1).
- Swipe up / cluster service: "Lista de apps Haval" is no longer offered. "App específico" became "Escolher app", and its button shows the picked app's name. A stored app_launcher still works and keeps its button until changed (SwipeUpAction.options).
- Telas: TbtCardSection has its "Card de navegação no cluster" title back (lost in fb36b8c3 along with the duplicate switch). It now says what the card is, and asks the user to turn on the cluster navigation switch when it is off.
- Renders: DOCS/handoff/bar-renders/ui/bar_config_{1_summary,2_dialog_modern,3_dialog_classic}.png. The dialog renders pause the test clock, because the looping previews never idle.
- Validation: built in an isolated worktree with only these hunks. assembleDebug, assembleDebugAndroidTest and ServiceChoiceTest passed, and the emulator renders were checked. Not tested on the car: the car was mid-trip, and another session was installing.
- Follow-up (bottom-bar session): it will hoist BottomBarConfigDialog and the swipe-up AppPickerDialog to BasicSettingsTab's top level, and open them from PendingSettingsRequest.consumeBottomBarConfig().

## Telas cluster rows and TBT Personalizar — 2026-12-04 (owner)

- The three rows on the right of "Background do Cluster" now spread over that card's height (SpaceBetween):
  - "Mostrar mapa no cluster durante navegação" (was "Iniciar projeção AA ou CarPlay no cluster automaticamente..."; CLUSTER_SHOW_NAVIGATION, same key). The description says it shows the AA/CarPlay map with turn-by-turn. While it is on, a "Personalizar" button sits before the switch.
  - "Iniciar aplicativo na projeção no cluster" (was "Iniciar serviço..."; same keys).
  - "Unidade de consumo" (was "Exibição do cluster" with a second label above the buttons): title and description on the left, Litros/Porcentagem on the right.
- Personalizar opens TbtCardCustomizeDialog: the former inline TbtCardSection (position, size, style, opacity, "Mostrar no cluster por 15 s"), with a live preview. The preview is a WebView that loads an illustrative SVG map (no tiles) at 1920x720 and injects assets/tbt/hostTbtCard.js, the script the cluster uses. Each change is one configure() call, so the card looks as it will on the cluster. The WebView exists only while the popup is open (destroyed on dispose). Gotcha: the map must be position:absolute, or the card container lays out below the 720 px page and stays invisible.
- The inline card section below the cards is gone; TbtCardSection is replaced by the dialog.
- Renders: DOCS/handoff/bar-renders/ui/telas_1_rows.png, telas_2_tbt_customize.png (androidTest TbtCustomizeRenderTest).
- Validation: isolated worktree, assembleDebug + assembleDebugAndroidTest passed, emulator renders checked. Not tested on the car.
- Follow-up the same day (owner): "Padrão do tema" is removed (Topo is the default, a stored "theme" reads as Topo), and the card is configured apart from the theme. ApexGT's card moves from y=130 to 80, like the others. New switch in the popup, "Permitir que o tema use o próprio card" (on by default; pref CLUSTER_TBT_HOST_REPLACES_THEME_CARD, stored inverted). Off: the Impulse card is injected into themes that draw their own, and those themes read the directions as inactive, so they hide theirs. The controls are editable whatever the active theme. Contract and bridge are unchanged. Details: docs/architecture/tbt-host-card.md §11.

## TODO — TBT card customization parked (2026-12-04, owner)

- On the car the Personalizar choices (size, style, etc.) barely changed the card. The button is removed. The card is pinned to the defaults: Topo, 100 %, dark glass 70 % with the frost grain, the native frost over the maps, and themes keep their own card. Stored values are ignored, not deleted.
- To do later: find out why the values didn't reach or show on the car, rework the popup, and bring the button back. Code is kept (TbtCardCustomizeDialog, TbtHostCardSettings.readCustomized). See docs/architecture/tbt-host-card.md §12.
