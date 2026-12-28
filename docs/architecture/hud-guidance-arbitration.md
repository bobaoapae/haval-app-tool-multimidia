# Navigation ownership (Android Auto × CarPlay)

**Rule (owner, 2026-11-12): the first source to share navigation wins.** Whichever projection
starts active turn-by-turn first owns **every navigation output** until it stops (owner,
2026-11-22: "everything", not just the HUD):

- the windshield HUD (display 4096);
- the theme key `app.navigation.directions`;
- the map on the cluster (display 3).

The other source is ignored meanwhile. When the owner stops and the other source is still
guiding, every output switches to the other source's latest guidance at once.

## Where it lives

All in `managers/`, neutral on purpose: sources call in here, never into each other.

| Piece | Role |
|---|---|
| `NavigationSourceArbiter` | The pure first-wins referee (`NavigationSource.ANDROID_AUTO` / `CARPLAY`). |
| `NavigationOwnershipCore` | Pure decisions: who owns, what the HUD gets, what the theme key gets. It wraps Android Auto's existing throttled `AndroidAutoNavigationTelemetry.Publisher`, unchanged. |
| `NavigationOwnership` | Serialises the core, then applies the HUD and the theme key in decision order. Exposes `mayShowMap(source)`, logs `navigation_owner` in cluster-diagnostics, and notifies owner listeners. |

The sources:

| Source | Guidance in | Map controller |
|---|---|---|
| Android Auto | `AndroidAutoClusterController.onNavigationUpdate` → `NavigationOwnership.offer(ANDROID_AUTO, …)` | `AndroidAutoClusterController.wantsOutput()` adds `mayShowMap(ANDROID_AUTO)` |
| CarPlay | `navigation/CarPlayNavigationMonitor` (always on) → `NavigationOwnership.offer(CARPLAY, …)` | `navigation/CarPlayClusterController` (`CarPlayMapDemandPolicy`) uses `mayShowMap(CARPLAY)` |

`AndroidAutoClusterController` never names CarPlay. `AndroidAutoCarPlayRegressionTest` pins this.
With Android Auto alone, the theme payload sequence is identical to before.
`NavigationOwnershipCoreTest` replays the old and new paths side by side.

## Expiry

Each source reports its own end as an inactive update. The arbiter keeps no clocks.

- Android Auto: 60 s of silence (`AndroidAutoNavigationMonitor`), or the session stops (a forced inactive).
- CarPlay: 60 s of silence (same limit), route end, link loss or session stop.

An inactive update from the source that doesn't own navigation is ignored. An inactive update from
the owner goes through the HUD's existing 5 s hide debounce, unless the other source takes over.
Both map controllers keep their map 5 s through a navigation gap (re-routing).

## CarPlay specifics

- CarPlay guidance is text-only for now (street + distance). The HUD draws its TEXT style, and the
  shared theme `tbtCard` hides its maneuver glyph for that shape.
- The CarPlay map needs the CarPlay bridge attached at cold boot ("Mapa no cluster" in the CarPlay
  card, default on) and CarPlay's main screen on D0 (`CarPlayClusterHostPolicy`).
- Theme keys: `app.carplay.session`, `carPlayClusterInDash`, `setCarPlayClusterMapEnabled`. See
  `themes-contract-v1.md`.

## History

The PR #16 port (rafaelcs28 `port/carplay-onto-v9`) routed Android Auto's HUD updates through
`CarPlayExperimentalHud.onAndroidAuto`, with Android Auto always winning, and ran CarPlay's
turn-by-turn and map only during a 5-minute test. The local integration branch
`integration/carplay-v10` replaced that with this owner and the Android Auto-style CarPlay
controllers. PR #14's `PreparedNavigationArbiter` (bobaoapae `codex/carplay-tbt-preparation-v9-20261021`)
is the same idea with sessions and throttling, still unwired.
