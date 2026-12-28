# Plan: boot-time BACK detection and Shizuku process leak (2026-12-02)

Status: section 1 step 1 (discovery trace) is on the car since 2026-12-03 13:07 (v10 3adf87ef), cold-boot test pending; section 2 step 1 (persistent shell) implemented 2026-12-03, not yet on the car; the rest is plan only. Evidence: `.ai-context/HANDOFF.md`, update 2026-12-02 20:05.

## 1. Warnings dismissed before Impulse is live

### Facts (measured)
- `BeanInputService` (OEM) logs every steering key at W level, e.g.
  `BeanAdapterManager, onDataChanged: s=sys.other.keyevent_notify, s1={2006,1}` (2006 = METER_BACK; 1 = down, 0 = up).
- The logcat `main` buffer holds only ~2-3 min on this car, but Impulse starts 11-16 s after power-on, so
  everything since boot is still there when Impulse starts.
- Impulse keeps dismissals across an app restart in the same boot (`ClusterWarningPolicy.dismissalsToRestore`,
  pref `clusterWarningDismissedCards`). The gap is only presses made before Impulse's key listener registers.
- `ClusterWarningPolicy.DISMISS_LOCKOUT_MS = 2970` mirrors the car's own cooldown: the car ignores BACK for
  ~2.97 s after a warning appears.

### Not known yet (A confirmar)
- Whether any OEM process logs the warning **onset** (`car.basic.seat_belt_warning`, `tirepress_warning`,
  `car.ipk_light.*`, `car.ipk_setting.alarm_his_info_list`) before Impulse starts. Seen so far: only H6Viewer's
  initial reads (it starts after Impulse) and an AutoLinkAdapter error for `car.ipk_info.warning_tts_notify`.
  Without an onset timestamp the 2.97 s rule cannot be applied safely.

### Steps
1. **Discovery (small).** At Impulse startup, once Shizuku is up, run one `logcat -d -b all -v epoch` and keep
   only lines from boot to now that match keys/warnings (`keyevent_notify`, `2006`, `seat_belt`, `tirepress`,
   `ipk_light`, `alarm_his`, `Msg_IP`, `warning`). Write them to cluster-diagnostics as `boot_prestart_trace`.
   Also log `input_listener_registered` durably (today it is only `Log.w`).
   Car test by the owner: cold boot with a visible warning (belt unbuckled, door open), press BACK once
   before Impulse is up, and once more 3+ s later.
   *Implemented 2026-12-03:* `diagnostics/BootPrestartTrace.kt`, called from `ServiceManager.onInputListenerRegistered`
   (both the explicit and the wildcard registration). Events: `input_listener_registered` (mode, uptimeMs),
   `boot_prestart_trace` (summary: lines, rawChars, bootEpochMs) and one `boot_prestart_trace_line` per match
   (`lineElapsedMs` is on the same clock as each event's `elapsedMs`; `text` = level + tag + message, sanitized).
   Runs once per process and only if uptime is under 5 min; Impulse's own pid is dropped; capped at 400 lines.
   Read it with: `grep -E "boot_prestart|input_listener_registered" cluster-events-YYYYMMDD.log`.
2. **Decide the onset source** from that trace: an OEM log line, or the warning's own data callback replay.
   If none exists, stop: no pre-start dismissal (safety warnings; better a repeated card than a hidden one).
3. **Detector (pure policy + tests).** Input: warning onsets and BACK downs (monotonic ms) before
   `input_listener_registered`. A BACK counts only if it is ≥ 2970 ms after the onset of the card on top at that
   moment. Each counted BACK clears the top card in native order; a card whose onset follows the last press is
   never cleared. Output feeds the same dismissed-cards set as `dismissalsToRestore`, with the same
   key-values-must-match rule.
4. **Wiring.** Run once per boot (not on app restart: the existing restore covers that), before the first
   `THEME_LOAD` warning push. Event `cluster_warning_prestart_dismissed` with the evidence.
5. **Validation.** JUnit for the policy (lockout edge, order, multiple presses, menu BACK with no warning);
   car tests: the step-1 boot plus a boot with no press (card must show).

Risk: BACK also closes menus; only presses while a warning is on top count, which needs the onset.

## 2. Shizuku server leak

### Facts (measured)
- Every `newProcess` leaves a never-unlinked DeathRecipient on Impulse's client binder in shizuku_server
  (13.6.0 r1086, class `Fl`), so each command stays in the 96 MB server heap until Impulse dies.
- 118 call sites, but ~100% of the traffic is three helpers in `DisplayAppLauncher` (2026-12-02 20:26,
  159/min): `getStackList` (`am stack list`, ~105/min), `topPackageFromActivitiesDumpFallback`
  (`dumpsys activity activities`, 29/min), `hasActiveAndroidAutoAudioPlaybackForMedia` (`dumpsys audio`, 20/min).
- `ShizukuBinderWrapper` and HiddenApiBypass are already used in the app.

### Steps
1. **Persistent shell transport (medium: ShizukuUtils, ~250 lines + tests; no call-site changes).**
   `runCommandAndGetOutput` sends the command to one long-lived Shizuku `sh` (one holder for its whole life):
   each command is framed as `{ cmd ; } 2>&1; echo "<nonce> $?"` and read up to the nonce line. One command at
   a time (a lock; a second shell for slow commands if needed), per-command timeout -> kill and respawn the shell,
   respawn on binder death, fall back to `newProcess` if the shell can't start. Exit code semantics
   (grep "no match") stay the same. `runCommandOnBackground`, `runCommandAndWaitForString` and
   `CarPlayBootstrapRoot` keep `newProcess` (long-lived or streaming, rare).
   Effect: holders go from ~160/min to ~1 per shell restart, so the leak is gone; still 3 forks per `am` call.
   *Implemented 2026-12-03, not yet run on the car:* `utils/ShizukuPersistentShell.kt` (ShellFraming = eligibility,
   quoting, framing; PersistentShell = one shell; ShizukuPersistentShell = 2 shells, 20 s timeout, 30 s spawn backoff,
   switches itself off after 40 spawns) and a hook at the top of `ShizukuUtils.runCommandAndGetOutputImpl`. Only
   read-only queries use it (heads `am stack list`, `dumpsys`, `getprop`, `pidof`, `settings get`, `cat`, `ls`, `ps`,
   `wm size|density`; `sh -c` scripts must be one pipeline into grep/head/tail/sed/awk/cut/wc/sort/uniq/tr, optional
   `|| true`, only `2>&1`/`2>/dev/null`); everything else keeps `newProcess`. Stdout only, trimmed, as before; stderr goes
   to a shared tail logged on a non-zero exit. Debug kill switch: `adb shell setprop debug.impulse.shizuku_shell 0`.
   Durable events: `shizuku_shell_started|stopped|spawn_failed|disabled|output_truncated`.
2. **Binder reads for the hot pollers (medium, optional, after 1 has run on the car).** `getStackList` from
   `IActivityManager.getAllStackInfos()` through `ShizukuBinderWrapper`, joined with `StackInfo.toString()`
   (what `am stack list` prints on Android 9), so the existing parsers and tests stay. A confirmar on the car:
   identical text. Then check whether the `dumpsys activity` fallback is still needed, and replace
   `dumpsys audio` with `getActivePlaybackConfigurations()` if the OEM `USAGE_AAUTO_MEDIA` usage is
   readable that way (A confirmar). Effect: no forks for ~150 of 160 commands/min (less CPU).
3. **Validation.** JUnit for framing/timeout/respawn with a fake process; on the car: ShizukuCmdStats rate
   unchanged, shizuku_server post-GC heap flat over 2+ h, and kill shizuku_server mid-run (shell must respawn).

## 3. Related, small: steering keys watchdog
Impulse (Shizuku is root here) checks `/data/user/0/com.beantechs.inputservice/cache/ACache` after each
install-like event / every few minutes; if it is empty, restart the input service process so it rebuilds its key
maps. Impact to confirm first: AA, CarPlay, voice and mediacenter all bind that service.
