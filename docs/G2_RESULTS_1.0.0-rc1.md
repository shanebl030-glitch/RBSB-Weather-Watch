# G2 results: 1.0.0-rc1 release hardening and the G1 investigations

Created By Shane BlackbuRn · 13 Dec 2026, revised 13 Dec 14:30 (A48: run 49046689389 explained in §7.1; R1 deferred), 13 Dec evening (A49: test A results in §7.2) and 14 Dec (James's review on issue #5: claims qualified, every outcome counted, physical test proposed in §7.3; A51: test package prepared, §7.3.1–7.3.3; A52: script 1.0.1, fail-closed restoration, §7.3.4; A53: script 1.0.2, every record and command checked, §7.3.5; A54: fifth folder `app_dxmaker_cache`, §7.3.6; A55: script 1.0.3, §7.3.7; A56: script 1.0.4, §7.3.8) · **for your review at G2**. Nothing has been tagged, merged, signed or published. Android and Desktop are untouched.

**Branch:** `claude/watch-1.0`, from the accepted 0.1.8-dev source (6493529), with the accepted 0.1.8 documentation merged in.
- **App source change:** 3 files, 23 lines added and 7 removed, plus `build.gradle.kts` for the version and the new flag.
- **Everything else:** tests, scripts, workflows and documents.

## 1. Summary

| Workstream | Result |
|---|---|
| **Release hardening + rc1 version** | Done. **The release build has every developer diagnostic off, proven three ways:** dexdump in CI, a test inside the installed release app, and its log and About page on two emulators. Unit tests 293/293. **No regression against 0.1.8** in touch, bezel, sky idle, launch, memory, Tile cost, Tile taps or crashes (§3, §7) |
| **Exact exported components (your safeguard 5)** | Done now rather than later: CI fails unless the exported set is exactly the expected four, with MainActivity the only launcher (§2.3) |
| **`rbsb-watch-perf` 1.2.1** | Done. 40/40 tests. It also fixes a second bug found on the way: 1.2.0 counted other apps' garbage collections as RBSB-Weather's (§4) |
| **Reproducibility** | **The unsigned release APK is byte-identical** across clean rebuilds, separate clones and separate runners (6 of 6 builds of rc1: `25b25fc2…445b`). Signing is repeatable. The perfcheck difference is fully explained: an encrypted block AGP adds for Google Play, **not present in production releases**. R1 **deferred** by you (A48): not needed for production 1.0.0 (§5) |
| **Wear OS 4/5 Tile** | **The earlier refresh gaps came from the test method, not the app:** the harness ended the app the instant it asked for a refresh, and Wear OS 4/5 drop such a request. **With the app left running, as after a real phone delivery, Wear OS 4 and 5 refreshed the Tile within about 1 s of every sync tested (8 of 8 each)** (§6) |
| **Plan version 2** | Your eight safeguards and D8 (a), with the signed files encrypted to a certificate only you hold (`docs/PRODUCTION_RELEASE_PLAN_1.0.0.md`) |
| **Test A: warning expiry with the next change 20 min later** (A49) | **No lingering, and nothing over 90 s.** Wear OS 4 and 5: 27 valid 20-minute repeats, warning gone **65–79 s** after its end. 331 valid 60-second repeats on Wear OS 4, 5 and 6, longest 79 s. The Tile display applies timed changes consistently about 75–79 s late, so the margin to 90 s is about 11 s on the emulators. Wear OS 6: the test could not keep the Tile on screen long enough for a valid 20-minute repeat (§7.2) |
| **Run 49046689389, marked "failed"** | **Every rc1 check in it passed.** The only failure is the historical comparison on the accepted 0.1.8 APK: warning expiry 96 s against the unchanged 90 s limit. The cause is the Wear OS Tile renderer showing the change late, together with the next scheduled one. Identical Tile code; rc1 0 of 18 over 90 s, 0.1.8 1 of 18 (§7.1) |

**Decisions for you at G2:**
- accept these results;
- note §6.4: the Wear OS 4/5 release-note wording, to be used later;
- test A done (§7.2); test B (when a warning leaves the Tile on your watch) is in the G7 checklist.

## 2. Release hardening and 1.0.0-rc1

### 2.1 What changed

**Release builds only.** Debug and perfcheck keep everything.

| | Release 0.1.8 | Release 1.0.0-rc1 |
|---|---|---|
| Sky timing log (10 s) and `SKY STALL` warnings | On | **Off** (`DIAG_LOGS`) |
| `sky-frame-timing.csv` | Written every 10 s | **Never written** |
| "Sky: …" line at the end of About | Shown | **Not shown** |
| Per-notch `ROTARY activity / compose` lines | On | **Off** (`INPUT_LOGS`) |
| Bezel code path, sky, animations, screens, Tile | — | **Unchanged** |
| Phone-link status lines (no weather or places) | On | On (operational) |

**Version:** `1.0.0-rc1`, versionCode 1_009_901. That's above every `.dev` build and below 1.0.0 (1_010_000).

### 2.2 Unit tests and CI

**Build and test** (runs 49030047356, 49031888569, 49034184423, and the final commit; see §7):
- **293/293** (wear 236, sync 57). Three new tests:
  - diagnostics off: no timing file, no About reading, no log;
  - the About line is listed only with diagnostics on, and nothing else on the page changes;
  - the release-candidate version, and diagnostics on in the test build.
- **Release APK checks:**

  | Check | Result |
  |---|---|
  | `DIAG_LOGS` | debug true, perfcheck true, **release false** |
  | `INPUT_LOGS`, `TILE_LOGS` | **release false** (unchanged checks) |
  | Sample weather | none in release |
  | Package and version | `io.github.shanebl030glitch.rbsbweather`, 1009901, `1.0.0-rc1` |
  | Debuggable / profileable | neither |
  | Signed | no (only the protected workflow will sign it) |
  | 64-bit, permissions, lint | pass, as before |

### 2.3 Exported components, exactly (your safeguard 5)

`scripts/check-manifest.py` now requires the exported set to be **exactly**:

| Component | Allowed to receive |
|---|---|
| `…MainActivity` | MAIN with category LAUNCHER only; no permission. **The only launcher entry** |
| `…datalayer.RbsbListenerService` | DATA_CHANGED for `wear://*/rbsb/v1/` only |
| `…tile.WeatherTileService` | the Tile action only, protected by `BIND_TILE_PROVIDER` |
| `androidx.profileinstaller.ProfileInstallReceiver` | only the system shell (`DUMP`) |

- **Any component missing or extra fails the build,** in debug, perfcheck and release.
- **The checker's own tests:** 12/12. They cover a missing Tile, listener or launcher; an extra exported activity; a component exported only by its intent filter; a launcher without its category or with an extra action; a second launcher; the Tile without its permission; the listener taking every path; any requested permission.
- **Result on rc1:** "MANIFEST OK: exported exactly [the four]", in all three build types.

### 2.4 The release build itself, on the emulators

**How it was tested:** the release build was signed with the public test key **inside the CI job only**, so it could be installed. That copy is never uploaded, printed or kept. CI confirms its code is identical with and without the option that lets the on-device tests target it. In one session per emulator, five passes ran:
1. 0.1.8 perfcheck;
2. rc1 perfcheck;
3. rc1 release;
4. 0.1.8 perfcheck again;
5. rc1 release again.

Each pass ran the same sequence:
- weather stored as a phone sync stores it, then a cold launch;
- 30 s of sky;
- 16 touch swipes, and 40 bezel steps where the emulator has a bezel;
- About read to its end;
- the Tile added, shown and tapped 3 times;
- a test inside the app.

**Final run 49034184449: RELEASE CHECK PASS on both emulators, both release passes.**

| Check, release build (Wear OS 6 432 px rotary / Wear OS 4 432 px) | Result |
|---|---|
| Weather stored and shown | ✔ / ✔ |
| Crashes | 0 / 0 |
| Sky diagnostic log lines (`RBSBSky`, `SKY FRAME WINDOW`) | 0 / 0 (0.1.8 perfcheck: 4–10 lines) |
| Input/rotary log lines | 0 / 0 (0.1.8 perfcheck: 347–356 on Wear OS 6) |
| Tile log lines | 0 / 0 |
| "Sky:" line on About | none / none (perfcheck builds: 1) |
| About shows "Version 1.0.0-rc1" and "Created By Shane BlackbuRn" | ✔ / ✔ |
| Tile: 3 taps → copies of the app | 1 / 1 |
| In the installed app: package, version, `DEBUG`, `DIAG_LOGS`, `INPUT_LOGS`, `TILE_LOGS`, `TEST_SAMPLES` read at run time | production package, 1.0.0-rc1, 1009901, all false |
| Its private files after the whole sequence | weather store and system profile files only; **no `sky-frame-timing.csv`** |
| No sample weather in the APK | ✔ |

## 3. Regression against the accepted 0.1.8-dev

### 3.1 Scrolling, bezel and touch (Wear OS 6, 432 px rotary)

Debug against debug; `perf.yml` run 49032035496. Order: 0.1.8, then rc1, then 0.1.8 again.

| | 0.1.8 | **rc1** | 0.1.8 again |
|---|---|---|---|
| Bezel, first screen, slow / steady / fast: asked = moved | 2560 = 2560 / 3072 = 3072 / 2560 = 2560 px | **same** | same |
| Bezel glide rate, first screen (slow / steady / fast) | 61.6 / 60.2 / 60.4 fps | **62.3 / 60.2 / 60.2** | 61.4 / 60.3 / 60.2 |
| Bezel, Hours screen, asked = moved, glide rate | all equal; 56.3 / 60.3 / 60.1 fps | **all equal; 56.3 / 60.2 / 60.5** | all equal; 56.0 / 60.1 / 60.0 |
| Touch swipes, janky frames | 24.19 % | **24.26 %** | 24.26 % |
| Mixed scroll, janky frames | 37.56 % | **39.17 %** | 37.61 % |
| Memory (PSS) after the test | 80.0 MB | **80.6 MB** | 84.6 MB |
| Crashes | none | **none** | none |

**Reading:** identical within the emulator's noise. The mixed-scroll figure differs by 1.6 points, against 0.05 points between the two 0.1.8 runs. Its frame-time percentiles were no worse (p50 18 ms against 24 and 21 ms; p99 81 ms against 121 and 85 ms).

### 3.2 Idle sky (Wear OS 4 450 px and Wear OS 6 432 px)

Debug against debug; `skyidle.yml` run 49032037677, 2 minutes each.

| | 0.1.8 | **rc1** | 0.1.8 again |
|---|---|---|---|
| Sky frame rate, every 10-second window | 30.0 fps (one window 29.8) | **30.0 fps (one 29.8)** | 30.0 fps |
| CPU, Wear OS 4 / Wear OS 6 | 22.0 % / 21.8 % | **23.1 % / 22.0 %** | 22.8 % / 22.6 % |
| Quality changes / stalls | 0 / 0 | **0 / 0** | 0 / 0 |
| Main-thread time per frame, p99 | 1.0 / 1.6 ms | **1.0 / 1.5 ms** | 0.9 / 1.7 ms |
| Memory (PSS), Wear OS 4 / Wear OS 6 | 73.1 / 76.5 MB | **77.9 / 83.6 MB** | 72.7 / 75.9 MB |

### 3.3 Release build against 0.1.8 perfcheck (from §2.4)

**Wear OS 6, 432 px rotary**, final run 49034184449:

| | 0.1.8 | rc1 perfcheck | **rc1 release** | 0.1.8 again | **rc1 release again** |
|---|---|---|---|---|---|
| Cold launch | 1612 ms | 1606 ms | **1472 ms** | 1478 ms | **1412 ms** |
| Touch jank | 17.6 % | 17.1 % | **15.5 %** | 16.5 % | **15.0 %** |
| Bezel jank | 22.8 % | 22.1 % | **24.1 %** | 21.9 % | **22.5 %** |
| Memory (PSS) | 55.3 MB | 56.1 MB | **61.3 MB** | 57.8 MB | **59.1 MB** |

**Memory, honestly:** across the three sessions on this emulator, 0.1.8 perfcheck measured 52.3–57.8 MB (mean 55.0) and the release build 53.4–61.3 MB (mean 57.7). Debug-against-debug runs show the same pattern:
- **Scrolling:** no difference (§3.1).
- **Idle sky:** rc1 4.8–7.1 MB higher (§3.2).

The release build does strictly less work than 0.1.8, so no code change accounts for this. It is within the spread seen between runs: two runs of the same 0.1.8 build differed by up to 4.6 MB (§3.1), and two sessions on this emulator by up to 5.5 MB.

**The final validation run on the finished commit settles it** (run 49040014279, Wear OS 6). It records where the memory is (PSS):

| | Total | Java heap | Native heap | **Code** | System |
|---|---|---|---|---|---|
| 0.1.8 perfcheck | 56.5 MB | 9.4 | 11.0 | **23.0** | 8.1 |
| rc1 perfcheck | 52.5 MB | 9.5 | 7.0 | **23.0** | 7.9 |
| **rc1 release** | **55.5 MB** | 8.9 | 10.9 | **22.9** | 7.6 |
| 0.1.8 perfcheck again | 56.8 MB | 9.1 | 11.0 | **22.9** | 8.5 |
| **rc1 release again** | **57.0 MB** | 9.6 | 11.0 | **22.9** | 8.4 |

- **The release build measures the same as 0.1.8** in this session.
- **The app's code takes the same memory in every build.**
- **The earlier differences** sit in the native heap and system pages, which move by several MB from pass to pass on the emulator: in this one session the native heap ranged from 7.0 to 11.0 MB across the five passes.
- **Conclusion:** no memory difference between 0.1.8 and rc1.

On your watch the rc1 test (G7) will give the real figure. Your 0.1.8 capture measured 46 MB, with 8 MB swapped out.

**Wear OS 4 emulator:** touch jank varies between 28 % and 82 % for the same 0.1.8 build in different sessions; the release build measured 32–54 %. An early single reading of 81 % for the release build did not recur in four later passes. That emulator's touch figures can't separate builds.

### 3.4 Functional emulator suite, the Tile check, the installer

- **Wear OS emulators** (`emulator.yml`): all six jobs passed on rc1 (runs 49030047376, 49031888547, 49034184489, and the final commit).
- **Linux installer suite:** 25/25 scenarios; launch-intent check passed (12 launches, all MAIN/LAUNCHER); `rbsb-watch-perf` 40/40.
- **Weather Tile check** (`tile.yml`, rc1, run 49035296543):
  - **Wear OS 6 432 px rotary and 438 px:** PASS in full. Every state's screenshot. The warning expired by itself (58–59 s after its time) and the data turned "old" by itself (34–35 s), with 0 requests to the app. 6 taps gave 1 copy of the app.
  - **Wear OS 4, Wear OS 5, newest image:** the screenshot step failed. The cause is the test method, shown in §6, not the app.

    The check has been fixed: after storing weather, the app stays alive for 45 s, as after a real phone delivery. **With the fix, all five emulators pass in full** (run 49040032421 on the final commit, §7). Every state was refreshed 1–2 s after its weather was stored, Wear OS 4 and 5 included.

## 4. `rbsb-watch-perf` 1.2.1 (tool only)

**SHA-256** `64593d360197cbea32d0523a20fa33f0631e5e072c921edbea8d2349f4175d67`, version line `1.2.1`.

| | 1.2.0 | 1.2.1 |
|---|---|---|
| Whose garbage collections | **every app on the watch** (Samsung Health, the watch face, Wear services…) | RBSB-Weather only; others listed separately |
| Pauses read per line | the first only; a value in microseconds was missed entirely | every pause, in µs, ms or s |
| Longest pause | of the first values | the longest single pause |
| Memory | PSS only | PSS **plus swapped-out memory**, with a warning when it is large |
| Tile | — | Tile and picture requests, time and CPU |

**On your captures:**

| | 1.2.0 said | 1.2.1 says | The test reports had found by hand |
|---|---|---|---|
| 12 Dec (0.1.7) | 10 collections, longest 33.5 ms | **5** collections (5 others listed apart), longest **92.0 ms** | 92 ms |
| 13 Dec (0.1.8) | 4 collections, longest 5.5 ms | **3** collections (1 other), longest **14.4 ms**; memory 46 MB **with 8.2 MB swapped out** | 14.4 ms |

**Tests:** 40/40 (30 existing, 10 new built from your two captures' real log lines, plus a Tile and a threadtime case), locally and in CI. **The installer `.deb` is unchanged:** the script is delivered standalone.

## 5. Build reproducibility

### 5.1 Method

`repro.yml` on the scratch branch `claude/watch-repro`; nothing delivered. Each run builds release, perfcheck and debug three times:
- twice in one checkout, with a clean build and a minute apart between them;
- once in a separate clone at a different path.

It compares the results entry by entry, including the signing block.

### 5.2 Results

| Run | Commit | Release (unsigned) | Perfcheck | Debug |
|---|---|---|---|---|
| 49029224462 | 0.1.8 source | identical on rebuild | **differs** | identical |
| 49030204142 | 0.1.8 source | identical | differs: **only** the `0x504b4453` signing-block entry (AGP's encrypted *dependency information*); every file inside identical | identical |
| 49030234937 | 0.1.8 + candidate R1 (not committed) | identical | **identical** | identical |
| 49031275143 and 49031281589, two runners | rc1 (4396d09) | **6 of 6 identical: `25b25fc2df1947d9a847b1965b9a90323f80ecfe5db879557350ee6e36ba445b`** | (differs, as above) | 6 of 6 identical |

- **Signing repeatability** (run 49030204142): the unsigned release signed twice the production way gave **byte-identical** files. That's `apksigner rotate` (test key → a throwaway RSA key standing in for yours, the same capability flags), then `sign --lineage --rotation-min-sdk-version 28`.
- **The only commit-specific content:** AGP's version-control record (`META-INF/version-control-info.textproto`), which holds the source commit. The same commit gives the same record.
- **One test-method artifact:** the first runs used a git *worktree* for the third build, which hides the commit from that record. The later runs use a real clone, and agree.

### 5.3 What this means, and R1

- **Production releases are reproducible:**
  - the unsigned APK is identical wherever it is built;
  - apksigner's RSA signing is deterministic;
  - apksigner does not add the dependency block.

  So anyone can rebuild a tagged commit and compare it with the release's unsigned digest. The plan's two independent build jobs rely on this (plan §1.2).
- **The perfcheck differences you saw** came only from that encrypted block. AGP re-encrypts it with fresh randomness every time it signs a release-type build itself.
- **R1: deferred by you (A48, 13 Dec 14:30); not applied, not needed for production 1.0.0.** It would add `dependenciesInfo { includeInApk = false; includeInBundle = false }`.
  - It makes perfcheck builds reproducible too (tested on the scratch branch only).
  - The block is read only by Google Play, which this app doesn't use, so there is no effect on the app.
  - It is a build change, so it would be re-validated like any other.
  - Not needed for the release, and not applied.
- **Unresolved differences** (your safeguard 7): **none**.

## 6. Wear OS 4 and 5: Tile refreshes at realistic sync intervals

### 6.1 Method

`tile-interval.yml`, test scripts only. Runs 49031532385 (patterns A–C) and 49035267764 (D–E), on Wear OS 4 (API 33, 432 px), Wear OS 5 (API 34, 480 px rotary) and Wear OS 6 (API 36, 432 px rotary, as a control).
- **Each "sync"** stores newer weather exactly as the phone link does, and asks the Tile to refresh as the phone link does.
- **Judged from the log:** the first Tile request the app answers after the sync. The Tile is **not** shown again during the window, because showing it can itself make the system ask.

### 6.2 Results

| Pattern | Wear OS 4 | Wear OS 5 | Wear OS 6 |
|---|---|---|---|
| **A.** One running app, syncs 2½ min apart: syncs 2–6 | **5/5 within 1 s** | **5/5 within 1 s** | **5/5 within 1 s** |
| **A.** Sync 1 (shortly after the warm-up refresh) | not within 60 s | not within 60 s | 6 s |
| **D.** Fresh start, app stays alive, nothing refreshed for 60 s before | **3/3 within 1 s** | **3/3 within 1 s** | 3/3 within 1 s |
| **B.** Fresh start, app ended straight after its request, 2½ min apart | 1/6 within 60 s | 0/6 | 3/6 (27 s) |
| **E.** As B, then 10 minutes watched, Tile untouched | **0/2: lost** | **0/2: lost** | 2/2, late (27 s, 67 s) |
| **C.** Old rapid pattern: as B, 25 s apart | 0/6 within 20 s | 0/6 | 0/6 |

### 6.3 What it shows

- **A refresh asked for by a running app arrives within about a second on Wear OS 4 and 5,** as on Wear OS 6: 8 of 8 each, counting A syncs 2–6 and D.
- **A refresh asked for by an app that ends at that same instant is dropped by Wear OS 4 and 5;** Wear OS 6 delivers it late. The test harness (`am instrument`) ends the app exactly like that after storing the weather. **That is what caused the gaps** in the 0.1.8 Tile checks on those versions, and in this rc1's first Tile run.
- **In real use** the phone link delivers weather to a listener service, and Android then leaves the app cached; it doesn't end it at that instant. That is pattern A or D.
- **A's sync 1** was not served on Wear OS 4 and 5 within 60 s of a refresh shortly before. Real syncs are 15 minutes apart.
- **Not shown by any of this:**
  - a physical Wear OS 4 or 5 watch;
  - what happens if Android closes the app within a second of a delivery (possible under memory pressure);
  - whether the Tile's hourly refresh then catches up on Wear OS 4/5, which was not measured beyond 10 minutes.

### 6.4 Release-note wording, held to this evidence (your safeguard 8)

> *Physically tested on Wear OS 6 (Galaxy Watch6 Classic, SM-R950). Emulator-tested on Wear OS 4 and 5: there the Tile refreshed within about a second of each phone sync in every test with the app running in the background. If the watch closes the app at the very moment new weather arrives, Wear OS 4 and 5 may not refresh the Tile until a later sync; opening the app shows the most recent weather the watch has received.*

There is no claim of support or compatibility beyond this, and nothing about watches not tested.

## 7. The final commit's validation

App source unchanged since `a496ce2`. The later commits are test workflows and documents only. Final head `893a071` before the documentation commit.

| Check | Run(s) | Result |
|---|---|---|
| Build and test | 49040014248 (a496ce2), 49046679719 (893a071) | **293/293**; DIAG/INPUT/TILE logs off in release; release settings OK; exported components exactly the four, in all build types; checker 12/12 |
| Linux installer | 49040014210 | 25/25 scenarios; launch intent passed; `rbsb-watch-perf` 40/40 |
| Wear OS emulators (functional, 5 images) | 49040014253, 49046679722 | all passed |
| Release build on the emulators | 49040014279, 49046679733 | **RELEASE CHECK PASS**, both emulators, both release passes each; memory as 0.1.8 (§3.3) |
| Weather Tile check, **rc1** | 49040032421 (all five emulators); 49046689389 (rc1 on all five again) | **rc1 PASS on all five, in both runs**: every state refreshed in 1–2 s; timeline by itself within 90 s; taps one copy; large font |
| Weather Tile check, **historical comparison: the accepted 0.1.8 APK** (`4c3236ce…`) | 49046689389, Wear OS 6 432 px job only | **FAIL**: warning expiry 96 s against the 90 s limit. **This alone marks the run "failed"** (§7.1) |
| Tile cost, **same job, same emulator** (432 px rotary), perfcheck builds | 49046689389 | below |

**The Tile's cost, like for like:**

| | 0.1.8-dev (the APK you have, `4c3236ce…`) | **1.0.0-rc1** |
|---|---|---|
| CPU per Tile request, cold / warm | 40.7 / 44.6 ms | **37.1 / 38.2 ms** |
| Time per Tile request, cold / warm | 56.3 / 52.7 ms | **48.9 / 46.2 ms** |
| CPU per picture request | 15.4 ms | **11.1 ms** |
| App memory after a cold Tile request, no screen opened | 33.0 MB | **33.1 MB** |

- **Same or slightly lower.** The Tile code is unchanged; the small differences are run noise.
- **Run-to-run spread:** across separate runs, the same rc1 perfcheck measured 37–66 ms of CPU per request, so only same-job figures are comparable.
### 7.1 Why run 49046689389 is marked "failed"

**Confirmed against the workflow log** (job "Wear OS 6 (API 36) 432px rotary", step "Boot, install, launch, screenshot"). The job runs four checks in sequence. A check that fails sets the step's exit status, and the step exits non-zero at the end (`##[error]Process completed with exit code 1`, 01:20:11 UTC):

| # | Check, in order | Build | Result (log time, UTC) |
|---|---|---|---|
| 1 | Full Tile check | **rc1** debug | **PASS** (00:59:32). Timeline: warning gone 27 s after its end, old data 29 s after 3 h |
| 2 | Tile cost | **rc1** perfcheck | **PASS** (01:01:57) |
| 3 | Full Tile check | **0.1.8-dev, the accepted APK you have** (`4c3236ce…`) | **FAIL** (01:18:16). Timeline: warning gone **96 s** after its end (limit 90 s); old data 36 s after 3 h; 0 requests to the app; taps PASS; screenshots all refreshed |
| 4 | Tile cost | 0.1.8-dev, the same APK | **PASS** (01:20:11) |

- **The other four jobs** (Wear OS 4, Wear OS 5, Wear OS 6 438 px, newest image) ran rc1 only, and all passed.
- **The one failure in the run** is check 3, the historical comparison on the accepted 0.1.8 APK. Every rc1 check in the run passed.
- **Nothing was changed to resolve it:** not the 0.1.8 app, not the 90 s threshold, not any visual.

**What happened in check 3.** The test stores weather with an orange warning ending 100 s later, and data that turns 3 h old 160 s later (60 s after the warning ends). It takes a screenshot about every 7 s: a 5 s sleep plus the capture.

1. The warning's disappearance and the old-data look were **first seen in the same screenshot**. 96 − 36 = 60 s, exactly the gap between the two scheduled changes. The script records both in one pass of its loop.
2. **On that run, the watch's Tile renderer did not show the warning's end at its own time.** It showed it together with the next scheduled change, 60 s later, which itself came 36 s late. The renderer is part of Wear OS, not the app.
3. **The app was not involved:** 0 Tile requests were answered meanwhile. The content shown was correct as soon as it changed.
4. **Two smaller effects lengthen the figure slightly**, and only in this check:
   - a non-debuggable build hides its "prepared at" file, so the start time is the device clock read just before storing (whole seconds), a little early;
   - the 7 s screenshot spacing.

**The same renderer behaviour occurs with rc1.** All valid timeline measurements, from every Tile run kept on GitHub:

| | Valid measurements | Warning gone after its end | Over 90 s | "Same screenshot as the next change" (warning − old = 60 s) |
|---|---|---|---|---|
| **rc1** (debug), runs 49035296543, 49040032421, 49043428252, 49046689389 | 18 | 6–76 s | **0** | 2 (76 s and 76 s, run 49040032421: Wear OS 4, Wear OS 6 432 px) |
| **0.1.8** (debug), runs 48955328482, 48957982253, 48959837957, 48962503227 | 16 | 15–73 s | 0 | 1 (73 s, Wear OS 5) |
| **0.1.8, the delivered APK**, runs 48962503227, 49046689389 | 2 | 59 s, **96 s** | **1** | 1 (96 s) |

- **Not counted as valid:** six earlier readings where the old test method never got the timeline Tile shown first. The log says "timeline: the Tile was not refreshed in time" (runs 48957982253, 48962503227 and 49035296543 on Wear OS 4/5); one of them read 92 s. Also one reading from a since-fixed clock bug (run 48959837957).
- **The Tile code is identical** in 0.1.8 and rc1: `git diff 6493529..HEAD` of the Tile, data, phone-link, manifest and resource sources is empty. That makes a difference caused by the build unlikely. It isn't a guarantee: runtime behaviour also depends on Wear OS and the device.
- **rc1 has simply not hit 90 s in 18 tries;** 0.1.8 hit it once in 18.

**Does it affect the release candidate's acceptance?**
- **Against rc1's own validation: no.**
  - Every rc1 check passed against the unchanged 90 s threshold, in every valid run.
  - The failing check is a historical comparison on a different build.
  - The Tile source is identical in both builds, so a build-caused difference is unlikely; runtime behaviour is still measured, not assumed.
- **As a product question, one honest open point** (it applies equally to the accepted 0.1.8):
  - On the emulators, the Tile renderer sometimes shows a timed change only when the **next** scheduled change arrives. In our test that next change was 60 s later. In real use the next one may be later: the next hour boundary, sunrise or sunset, the data turning 3 h old. Or the Tile is replaced at the next phone sync, about 15 minutes apart; that last point is inferred from the design, not measured.
  - **So an expired warning might stay on the Tile for longer than in the test.** How much longer is not measured. The app's own screens work from its stored weather and the current time, not from the Tile's timeline; that wasn't part of these tests.
- **Proposed then, approved by you (A49):** (a) the emulator test, done and reported in §7.2; (b) the G7 observation on your watch, now in the plan's G7 checklist.
- **The "same photo" reading above is corrected by §7.2.** The display doesn't hold a change until the next one. It applies timed changes about 75–79 s late. With only 60 s between two changes, both are due by then, so they appear together.

### 7.2 Test A: extended warning-expiry test (A49)

**What you approved:**
- the next scheduled Tile change 20 minutes after the warning expires;
- the 90 s threshold kept;
- Wear OS 4, 5 and 6, repeated enough to investigate the intermittent behaviour;
- the actual expiry delay recorded, and whether the Tile catches up at the next change;
- no app change and no weaker criteria.

**Method** (`scripts/emulator/tile-linger.sh`, `.github/workflows/tile-linger.yml`; test code only):
- **Each repeat** stores weather as a phone sync does. An orange warning ends 100 s later, and the data turns 3 h old *gap* seconds after that.
- **The device test refuses to run** unless those are the **only two scheduled Tile changes** in the window. It computes the Tile's real timeline to check this, so an hour boundary, for example, can never contaminate a reading. Forecast hours start on the hour, so each 20-minute repeat starts just after an hour begins.
- **The Tile is then left untouched** and photographed about every 5 s. Each photo records whether the warning pill is there, whether the "Updated" line is amber (3 h old), and whether the Tile is on screen at all.
- **A repeat counts as valid only if** the Tile was on screen in every photo and the app answered **0** Tile requests. With 0 requests, every change came from the timeline already on the watch.
- **Gaps:** **long** = 1200 s (the next change 20 minutes later); **short** = 60 s, repeated in the rest of each hour.

**Runs:**
- [49053377356](https://github.com/shanebl030-glitch/RBSB-Weather-Watch/actions/runs/49053377356): trial, short repeats, 9 emulators.
- [49056415667](https://github.com/shanebl030-glitch/RBSB-Weather-Watch/actions/runs/49056415667): full run, 9 emulators, about 4 h each.
- [49078212264](https://github.com/shanebl030-glitch/RBSB-Weather-Watch/actions/runs/49078212264): rerun on Wear OS 6 ×3, Wear OS 4 ×1 and Wear OS 5 ×1, with the Tile re-added if dropped and the second change watched for 15 minutes.
- A first trial, run 49052457829, failed on a bug in my script, fixed in `d7e64f4`.

**Results:** all valid repeats, all runs. "Warning gone" is the time after the warning's end until the first photo without it.

| | Long repeats (next change 20 min later) | Short repeats (next change 60 s later) |
|---|---|---|
| **Wear OS 4** | **12 valid**: warning gone **75–79 s** (median 78); over 90 s: **0**; lingered until the next change: **0** | **129 valid**: 12–79 s (median 76); over 90 s: **0** |
| **Wear OS 5** | **15 valid**: warning gone **65–79 s** (median 78); over 90 s: **0**; lingered until the next change: **0** | **164 valid**: 4–79 s (median 75); over 90 s: **0** |
| **Wear OS 6** | **0 valid**: Wear OS 6 dropped the Tile partway through every 20-minute repeat. In 3 repeats the warning was gone 75–77 s after its end while the Tile was still on screen, **not counted** under the test's own rule | **38 valid**: 27–79 s (median 75); over 90 s: **0** |

**What the results show:**
1. **In the 27 valid 20-minute repeats, all on Wear OS 4 and 5 emulators, no expired warning stayed until the next scheduled change:** it was gone 65–79 s after its end every time. For those versions under these conditions, the answer to §7.1's question is no. **For Wear OS 6 the question remains open:** no valid 20-minute repeat.
2. **0 of 358 valid repeats went over 90 s;** the longest was 79 s. This is what was observed, not a guarantee.
3. **The Tile display applies timed changes consistently about 75–79 s late.** On every emulator, after its first few repeats, the delay settled at 75–79 s. The first 2–4 repeats on each emulator were 4–56 s.
   - This display is part of Wear OS, not the app: 0 requests to the app, the same delay whatever the gap, the same on Wear OS 4 and 5.
   - It explains the "same photo" signature of §7.1. With only 60 s between changes, both are due when the display catches up.
   - **On the emulators, the observed margin to the 90 s threshold is about 11 s.** It is observed, not guaranteed, and a real watch may differ.
4. **The second change (data 3 h old, amber "Updated") in the long repeats** was 8–138 s late when it was seen. In the first full run, which watched only 5 minutes, it had not appeared in 15 of 24 repeats. In the rerun (Wear OS 5, watched 15 minutes) it appeared 8, 137 and 137 s late.
   - So a timed change 20 minutes after the last refresh can take longer to appear: at least 5 minutes in some cases; how much longer is not known.
   - This is outside the warning criterion. The "Updated HH:mm" text shows the time the stored weather was fetched; it is the amber colour that comes late.

**Every outcome, valid or not** (James's review: excluding a repeat because the Tile left the screen doesn't make the Tile reliable). "Attempts" counts every try the script logged. A repeat that could not start was retried, so one stuck emulator logs many attempts.

| | Long: valid | Long: not valid, reason | Short: valid | Short: not valid, reason |
|---|---|---|---|---|
| **Wear OS 4** | 12 | 35 attempts: the Tile didn't take the stored weather (rerun, one emulator) | 129 | 46 attempts: as long (rerun) |
| **Wear OS 5** | 15 | none | 164 | none |
| **Wear OS 6** | **0** | 15 repeats: the Tile left the screen during the repeat. 245 attempts: the Tile could not be put on screen (rerun, all 3 emulators, after the first repeat) | 38 | 34 repeats: the Tile left the screen. 1: the app answered a Tile request. 374 attempts: the Tile could not be put on screen (rerun) |

**Limitations, plainly:**
- **Wear OS 6, which your watch runs, has no valid 20-minute repeat.** The emulator kept dropping the Tile from its list after some time, and re-adding it didn't work. Its 38 valid short repeats and the earlier Tile checks show the same 75–79 s pattern.
- **In the rerun's Wear OS 4 job, most repeats were invalid** because the Tile didn't take the stored weather. The likely cause is the extra "show" step added just before storing: Wear OS 4/5 drop a refresh asked for soon after another (§6). The first full run's 12 valid Wear OS 4 repeats are unaffected.
- **These are emulators.** Test B on your watch at G7 is the real-world check.

**Does this identify a problem?**
- **No failure was observed against the criterion in the valid repeats** (Wear OS 4 and 5 for the 20-minute case). **The Wear OS 6 20-minute case is open,** and the emulators show that Wear OS 6 doesn't reliably keep the Tile in place over long runs.
- **Two observations, for your information. No change is proposed, and none was made:**
  - **(i) the margin is about 11 s** on the emulators;
  - **(ii) the "3 h old" change can be minutes late.**
- **The Tile source is identical in 0.1.8 and rc1,** so neither observation is new in rc1. That is a statement about the source, not a guarantee about runtime behaviour.
- **If a physical test shows a warning staying past 90 s,** possible remedies exist, for example asking for a Tile refresh at the warning's end. I would propose them to you before changing anything.

### 7.3 A controlled physical warning-expiry test on your watch (package prepared 14 Dec, A51; not installed or run)

**Why:** James recommends a release-blocking G7 check that does not wait for a real warning to happen. A naturally occurring warning (test B) may never come before release, and **no observation is not a pass**.

**The method (proposal; needs your approval):**

| | |
|---|---|
| **Which app** | **The development app only** (`…rbsbweather.dev`, rc1 debug build, test key). Your production app, if installed, is untouched. The Tile code is the same source as the release; the development build also logs each Tile request, which the test needs to show the Tile changed by itself |
| **The test warning** | **Stored only inside the development app's own private storage** on your watch, by the on-device test (the same `linger` scenario as test A). Labelled **"TEST - not a real warning"**. Nothing is sent anywhere, and no public alert system is involved. The app posts no notifications and doesn't vibrate (checked in the source), so it shows only on the development app's screens and Tile |
| **How it runs** | From your Linux PC over wireless debugging, as with `rbsb-watch-perf`, with the watch on its charger (screen kept on while charging). A new script runs the same repeats as test A against your watch. Each photo is a screen capture over adb, and the same colour checks are applied. You add the "RBSB-Weather (dev)" Tile once and leave it showing, in case Samsung's Tile list doesn't accept the debug "add Tile" command |
| **Repeats** | 3 long repeats (the next change 20 minutes after the warning) and 6 short (60 s). About 3½–4 hours (the script stops at 4); the script waits for windows clear of forecast-hour changes |
| **Stale-data indicator** | In every repeat: when the amber "Updated" appears after the data turns 3 h old, watched for 15 minutes. Reported separately |
| **Outcomes** | **PASS:** valid repeat, warning gone ≤ 90 s after its end. **FAIL:** valid, over 90 s, or never gone. **NOT OBSERVED:** not valid (Tile left the screen, the app answered a request, the window not clear), counted with its reason. **NOT OBSERVED is never a pass.** |
| **Proposed release-blocking criterion** (your decision) | At least **3 valid long repeats on your watch, 0 FAIL**. Stale indicator: reported with its delays, no criterion unless you set one. If fewer than 3 valid long repeats are achieved, it is not a pass: either another session, or your explicit written risk acceptance before release |
| **Afterwards** | The script puts the development app's own data back exactly as it was before the test, checked file by file, and the screen settings too, also on Ctrl+C or a closed terminal (James's safeguard) |

**Limitations to accept knowingly:**
- **It tests the development build, not the signed production APK.** The production app has no way to receive test weather without an app change, and none is proposed. The final signed APK is checked at G10b (§6.2 of the plan) without a warning test, unless a real warning happens.
- **Samsung's Tile system may behave differently from the emulator's:** it may drop the Tile as Wear OS 6 did, or ignore the debug commands. Then repeats are NOT OBSERVED, and that is reported, not counted as passes.

**What I would build if you approve** (test code and a script only):
- the label change in the test scenario;
- a PC script, `rbsb-watch-tiletest`;
- the rc1 debug development APK and its test APK, with SHA-256;
- an install, run and clean-up guide.

**Installing on your watch needs your confirmation,** as always.

**Files you need to provide:**
- **Now:** none.
- **After the session:** the results folder the script makes, as a zip. It holds Tile screen captures showing the test data, the script's log and the app's Tile log lines; no personal data.
- **Optionally:** a note of anything you saw on the watch.

#### 7.3.1 The prepared package (A51: preparation only)

**Superseded in part:** the backup and restore rows below describe 1.0.0. James's review found they weren't fail-closed; 1.0.1 replaces them (§7.3.4).

Shane approved preparing the package only ("Yeah mate. I approve", relayed in issue #5, comment 7678212757). The package includes James's safeguards (comment 7678173846). Nothing has been installed on the watch or run there.

| James's safeguard | How the kit meets it |
|---|---|
| Preflight device, package and certificate checks | Read-only `check`: exactly one SM-R95x watch; the installed development app and its test package are byte-for-byte the delivered APKs (pulled and compared by SHA-256), so the test-key certificate is the delivered one; the development app is debuggable; the production app is noted, never addressed; on the charger with at least 30 % battery; screen capture works |
| Backup and restore of the development app's settings, data and Tile | Before anything changes: the screen settings and the development app's whole private data. At the end, or on Ctrl+C or a closed terminal: the data restored and checked file by file; the settings put back; a Tile the script added removed. `restore RESULTS_FOLDER` repeats this after a crash |
| Screen timeout and stay-awake restored even on interruption | The same restore, by an exit trap; tested by a Ctrl+C sent while a repeat was being timed (emulator self-test) |
| The test warning visible before timing begins | A repeat is timed only once a capture shows the amber warning on the Tile; otherwise it is NOT STARTED, with the reason |
| The device clock and capture cadence | `device.txt`: the watch clock against the PC, automatic time and time zone. Each repeat records its capture interval (median and longest) |
| Every invalid attempt recorded; stale-indicator results kept separate | `repeats.csv`: every attempt with its outcome and reason. The stale indicator has its own column and summary line |
| No personal data or unrelated logs in the ZIP | Only `summary.txt`, `repeats.csv`, `device.txt`, the Tile captures (taken only while the Tile is showing) and the app's own Tile log lines. Checked by an allowlist when the ZIP is built, and in the self-test |
| 3 valid long and 0 FAIL is a minimum, not a guarantee; short failures investigated | The summary says so, and lists every FAIL, long or short |
| The signed production APK still needs G7/G10b | Stated in the summary and the guide |

**Checks done:**
- 17 simulated-adb tests (`installer/linux/tests/tiletest-tests.sh`), in CI on every push;
- shellcheck clean;
- the emulator self-test (`tiletest-selftest.yml`, Wear OS 6 432 px), §7.3.2.

**Proven only on the emulator:**
- Samsung's Tile commands and screen capture on the Watch6 Classic;
- the clock-difference check over wireless debugging.

#### 7.3.2 Self-test history

| Run | Result |
|---|---|
| 49150291985 | Run 1 (complete, short): every check passed. Run 2 (Ctrl+C): the script stopped before timing, because the Tile it had removed at the end of run 1 couldn't be put back on screen. Fixed by retrying the Tile for 20 s, and by always restoring the app's data once it is backed up |
| 49154264460 | Ctrl+C sent while a repeat was being timed: exit 130, "Stopped by you", settings restored, and the script's own check found every data file identical to its backup. The self-test's own comparison failed on `files/profileInstalled`, which AndroidX writes when the app first starts. It was written between the self-test's snapshot and the script's backup, so the self-test snapshot was in the wrong place, not the script. The snapshot is now taken after the Tile has started the app |
| [49155473185](https://github.com/shanebl030-glitch/RBSB-Weather-Watch/actions/runs/49155473185) | **SELFTEST RESULT PASS.** Run 1: short repeats PASS; settings restored; app data identical (3 files); the ZIP holds only the allowed files. Run 2: Ctrl+C sent while a repeat was being timed; exit 130; "Stopped by you"; settings restored; app data identical (4 files) |

#### 7.3.4 Script 1.0.1: fail-closed backup and restoration (A52)

**Why:** James's review of the delivered kit (issue #5, 7687528366) found that 1.0.0's restoration:
- suppressed adb failures;
- marked itself restored before checking the settings and Tile;
- deleted the Tile marker whatever happened;
- exited 0 from `restore` regardless.

I confirmed all four and found two more:
- a second Ctrl+C abandoned restoration half-way;
- the backup was never validated, and the restore deleted before checking anything.

Shane approved fixes R1–R8 with James's extra safeguards (7687680197). Scope: the script, CI, tests, documentation and kit only.

| Item | What 1.0.1 does | Evidence |
|---|---|---|
| R1 Backup validated before any change | App stopped; listing on the watch (folders, files, size, SHA-256, permissions, owner, SELinux label); the tar compared with it (types, safe relative names, no links or special files); stored with its checksum; 3 attempts, then a stop with nothing changed | Simulated: incomplete tar refused; links, unsafe names, running app refused. Emulator: 3/4 files backed up and checked |
| R2 Preconditions and identity | Connected; same serial number (the watch is found by it, since wireless addresses change), model, system build, app version, and in `restore` the installed APK's checksum | Simulated: other watch (by discovery and when named), other app build, offline: all refused, nothing changed |
| R3 Staged, journalled swap (James: a sibling staging folder, not `cache`) | Space checked; the backup re-checked; extracted to `rbsb_restore_staging` beside the app's folders and verified there; then each folder swapped by renames, with the current one moved to `rbsb_restore_old` (never deleted or overwritten) until the result is verified; every step journalled; safe to repeat | Simulated: cut after the first swap, staging lost, extraction failing, too little space; then `restore` completes. **Emulator: connection cut mid-swap → exit 3, replaced folder kept; `restore` → identical; repeated → nothing to do** |
| R4 Per-item durable markers | `data-changed`, `settings-changed` and `tile-added`, each fsync'd before its change, removed only once verified. Settings read back against their originals. The Tile is never "verified absent" (no command can tell): removal requested, then user-confirmed or a manual step pending; a failed broadcast doesn't block a confirmed absence | Simulated: the simulated adb logs any change made before its marker (none); settings that don't stick → exit 3, then fixed; Tile pending → exit 3, then confirmed |
| R5 Restoration can't be interrupted | Signals ignored while restoring; order Tile, settings, then data (removing a Tile can wake the app) | Simulated: Ctrl+C twice during restoration; Ctrl+C mid-timing. Emulator: Ctrl+C mid-timing |
| R6 Exit codes | 0 done; 1 error; 130 stopped; **3 incomplete** (wins); `restore` 0 only when all verified | Every path tested |
| R7 Errors recorded | Every adb call while backing up or restoring is time-limited (60 s) and logged to `private/restore.log` (never in the ZIP) | |
| R8 Kit APKs verified in CI | Rebuilt bytes equal the delivered files (the debug and test builds are reproducible: the same two hashes in every CI run since `ac67454`); apksigner verifies both; one signer each, the test certificate, the same signer; package, version and instrumentation target | CI 49221315084: **KIT APK VERIFY OK** |

**Found during development and fixed:**
1. **`adb exec-out` doesn't parse quotes.** The first backup command was a quoted shell command, which arrived as garbage on the emulator. The backup is now a plain-word `run-as … tar` call, and the simulated adb rejects quoted exec-out commands.
2. **Found by the emulator self-test:**
   - **What went wrong:** after Ctrl+C during a timed repeat, restoration ran inside the repeat's function, and the repeat's local variable `OLD` (empty) shadowed the set-aside folder name. The swap tried `mv files /files`; Android refused it, so the swap failed closed.
   - **Fix:** the folder names are now read-only, with names nothing else uses, and the swap stops if its folder can't be made.
   - **Why the simulated tests had missed it:** they run as root in my workspace, so the same command succeeded there and moved simulated data out of the test folder, to five folders at my workspace's root (simulated data only).
   - **Regression test:** the simulated adb now refuses any absolute path, and a new test (Ctrl+C mid-timing) fails on the old script and passes on the fixed one.
3. **Restoration order.** Removing the Tile after the data were verified let the app create an empty `shared_prefs` afterwards (the emulator's independent metadata check caught it). The Tile now goes first.
4. **Test harness:** background jobs in a script start with Ctrl+C ignored, so the first Ctrl+C tests weren't exercising anything. The tests now start runs with Ctrl+C at its default, and a mutation check confirmed the "Ctrl+C twice" test fails without the protection.

**Results at `c00d703`:**
- **Simulated adb:** TILETEST 50/50 (CI Linux installer 49225840454; PERF 40/40; SCENARIOS 25/25).
- **Emulator self-test (Wear OS 6, 432 px), run 49225840503: PASS.**
  - **Run 1:** exit 0; restoration complete; data and independent metadata (permissions, owner, label) identical; no folders left; ZIP allowlist.
  - **Run 2:** Ctrl+C mid-timing; exit 130; the same checks.
  - **Run 3:**
    - the connection was cut after the first swap: exit 3, with the replaced folder kept;
    - `restore` refused a corrupted backup and changed nothing;
    - `restore` then completed: identical, settings back, no folders left;
    - `restore` repeated: nothing to do.

**Limits, stated plainly:**
- **What restoration can't survive:** no script survives SIGKILL, a power cut or a PC crash in the middle of a step. The fsync'd markers and the journal let `restore` carry on afterwards; the guide's "Manual recovery" section covers the rest.
- **Not verified:** file times (tar restores them, but they aren't compared).
- **Data is verified at the moment of restoration;** the app may write normally afterwards.
- **The Tile's removal can't be verified by any command;** it is user-confirmed or left as a pending manual step.
- **Still to be seen on your watch:** Samsung's behaviour for `run-as`, toybox, file labels and Tile commands. Wear OS 6 on the emulator behaved as above.

#### 7.3.5 Script 1.0.2: every record and command checked (A53)

**Why:** James's review of the delivered 1.0.1 (7690155811). I confirmed each point against the code:
- the durable records and markers were not checked as they were written. A full disk or failed fsync could let changes go ahead without recovery records, and a truncated stored backup would have got a checksum of itself;
- `unmark` hid an `rm` failure;
- the tar and listing exit statuses were ignored;
- the listing printed its end marker even after a part-way failure;
- `quiesce` read an empty `pidof` answer from a lost connection as "stopped";
- the original settings weren't validated (an empty read would have been restored as "delete");
- a pending Tile removal in a later `restore` could wake the app after the data were verified.

**Approved:** F1–F9 plus James's refinements (7690279147), relayed in 7690409642.

| Item | 1.0.2 | Tests (simulated adb unless stated) |
|---|---|---|
| F1 Records checked | Every `durable_write`, `mark` and `journal` call is checked. A failure before the first change stops the script with nothing changed. A marker failure blocks its change, and the Tile isn't added without its marker. Everything stored is read back before the first change. PC free space is checked | Injected write failure at each record (journal, identity, originals, backup tar, listing, checksum, recovery-pending, data, settings and Tile markers). **Real disk full on a 64 MB tmpfs, before and after the first change; recovery once space was freed** |
| F2 Completion and `unmark` | `unmark` succeeds only if the file is gone and the folder fsync succeeded. An overall `recovery-pending` record is written before the first change and removed only after every item succeeded in one pass. **Missing markers alone never count as success:** `recovery-pending` alone triggers a full re-verification | A folder fsync failing after an unlink → exit 3; `restore` then re-verifies everything with no item markers left → exit 0 |
| F3 Tar | adb status must be 0; the end-of-archive blocks must be present; the content must match the listing | Non-zero status with a complete-looking tar; a tar missing its end-of-archive blocks: both refused |
| F4 Listing | The end marker is printed only if no `find`/`stat`/`sha256sum` failed; the adb status is checked | A plausible listing with one file failing part-way: refused |
| F5 Stopping the app | Force-stop needs both its adb and command status. `pidof`'s "none found" status (1) is told apart from a failure; a transport failure is "couldn't confirm", never "stopped" | `pidof` transport failure; force-stop failure: both refused, nothing changed |
| F6 Original settings | Each is read twice, with the command's status checked and the value plausible; "null" (not set) is a legitimate original, restored by deleting. At restore, settings already matching aren't rewritten, and any that do differ are read back after writing | Unreadable, implausible and inconsistent reads: refused. Settings commands failing at restore → exit 3, then fixed |
| F7 Scope | Exactly `files`, `shared_prefs`, `databases` and `no_backup`; **not a whole-app backup** (`cache` and `code_cache` excluded; no device-protected or external storage). The app's source keeps its own data in `files/` only. The preflight refuses anything else in the data folder. The guide states that stopping the app before the backup changes its running state | An extra `app_webview` folder: refused |
| F8 Tile removal | The backup is checked before any action on the watch, the Tile removal included. Before every removal, the data marker is set again; after it, a 10 s settle, the app stopped, and the data checked. **A later `restore` never replaces data or settings that differ without asking** (replace r / keep k; no answer → nothing replaced, exit 3) | Removal wakes the app in a later `restore`: replace → identical; keep → kept and recorded; no answer → nothing replaced, exit 3. A bad backup → refused before any removal |
| F9 Tests | 82 simulated-adb tests (32 new), including the real disk-full pair. CI fails if any is skipped | **Negative control: the 1.0.1 script fails 28 of the 82,** including both real disk-full tests. Some injected-fault tests fail on 1.0.1 partly because it has no fault hook; the disk-full and behavioural cases are the direct comparison |

**Also found and fixed:**
- **The completion check:** completion briefly relied on "no markers left", the exact gap James named. The fsync-after-unlink test caught it, and completion now needs every item to have succeeded in the pass.
- **A latent bug in the simulated adb:** it passed a stray `-` to tar, which exited 2 but produced a usable archive. 1.0.1 had silently accepted that; the new status check exposed it.

**Limits (unchanged, plus):**
- the device-side exit status of `adb exec-out` isn't reliably passed back, so the tar status check covers transport and timeouts; truncation is covered by the end-of-archive and listing checks;
- an `rm` failure as root couldn't be simulated in my workspace; the fsync-after-unlink case covers `unmark` failing.

**Results at `ca89200`:**
- **Simulated adb:** TILETEST **82/82**, both real disk-full tests included (Linux installer CI 49237046833, as a non-root runner via `sudo` tmpfs; no skips). Build and test 49237046831: success.
- **Emulator self-test 49237046855: FAILED, on a finding.** All three runs stopped at the preflight: "The development app's data folder holds something this script doesn't back up (`app_dxmaker_cache`)". The refusal itself behaved as designed (fail-closed): settings and data identical, nothing changed.
- **What it is:**
  - **Where it comes from:** the delivered test APK contains the AndroidX test runner's `specifyDexMakerCacheProperty`, which sets `dexmaker.dexcache` to `getDir("dxmaker_cache")` in the **target** app's data folder. Android names that folder `app_dxmaker_cache`. It is created by our own test tooling on every instrumentation run; it isn't the app's data. This project uses no Mockito or dexmaker, so it stays empty.
  - **What it breaks:** as approved, F7 refuses to run on any watch where the test package has run. On a fresh watch, the first repeat creates the folder after the backup, so the restore would leave it behind.
- **Proposed fix (needs approval; it changes F7's approved scope):** add `app_dxmaker_cache` as a fifth folder in the backup scope, restored and verified like the others.
  - **If it didn't exist before:** the swap sets the test's copy aside and deletes it after verification.
  - **If it did:** it is restored exactly.
  - **Also:** the preflight accepts it, and the guide names it.
- **Kit:** no 1.0.2 kit is issued until this is decided. **Decided: A54, §7.3.6.**

#### 7.3.6 The fifth folder, `app_dxmaker_cache` (A54)

**Approved:** Shane approved making `app_dxmaker_cache` the fifth verified backup folder, with the safeguards and tests in James's review 7723268447 (relayed in 7723371952).

**What it is:**
- the delivered test APK contains the AndroidX test runner's `specifyDexMakerCacheProperty`, which sets `dexmaker.dexcache` to `getDir("dxmaker_cache")` in the target app's data folder;
- Android names that folder `app_dxmaker_cache`. It isn't the app's data;
- **on the Wear OS 6 emulator (self-test 49465713839):**
  - after install, the app's data folder holds `cache`, `code_cache`;
  - after the app itself has run, also `files`;
  - after one AndroidJUnitRunner run, also `app_dxmaker_cache`: `771`, the app's own uid and gid, `u:object_r:app_data_file`, empty (1 entry: itself).
  
  **Confirmed: the test runner creates it, not the app.**

**What changed:**
- **Scope:** `RB_SCOPE` is now five folders. The existing verified path handles it, with no special deletion path: listed and backed up when present; staged, swapped and verified at restore. If the test created it, the swap sets it aside and it is deleted only after the verification; if it existed before, it is restored exactly.
- **Preflight:** it accepts exactly this name; siblings (`app_dxmaker_cache2`), links and any other folder are still refused.
- **Final check, new:** after the five folders are verified, the app's data folder is listed again. Any top-level entry outside the five and `cache`/`code_cache` that appeared during the test is **left untouched and reported, and restoration stays incomplete** (exit 3). The guide gives the recovery: clear the app's data, then `restore` (answer `r`), or remove the folder by hand.

**Tests:**
- **Simulated adb, 91/91** (9 new). The simulated adb now creates the folder on every instrumentation run, as the runner does. The new cases:
  - **absent before:** created mid-run, removed on restore (Ctrl+C mid-timing);
  - **present and empty before:** the test's added file removed; the folder restored exactly (700);
  - **present with content before:** content, checksums and permissions preserved;
  - **refused:** an unexpected sibling, and the folder as a symbolic link;
  - **a folder appearing during the test:** left untouched, exit 3; `restore` still exit 3 while it remains; removed by hand → exit 0; app data cleared → exit 0 after answering `r`.
- **Emulator self-test (Wear OS 6):** provenance; the kit APKs equal the delivered checksums; run 1 starts with the folder removed (absent before); run 3 starts with it freshly made by a real runner call (present before). **Run 49465713839 (`65c9aa6`): PASS.**
  - **Run 1** (absent before): exit 0; the journal shows `swap app_dxmaker_cache (in backup: 0) done`; it is absent after; data, settings and independent metadata identical; nothing pending.
  - **Run 2:** Ctrl+C mid-timing; exit 130; everything identical.
  - **Run 3** (present before):
    - the connection was cut after the first swap: exit 3, with the replaced folder kept;
    - a corrupted backup was refused, with nothing changed;
    - `restore` → exit 0, with `swap app_dxmaker_cache (in backup: 1) done`; the folder restored exactly (independent metadata compared);
    - `restore` repeated: nothing to do.
- **Other CI at `65c9aa6`:**
  - Linux installer 49469094884: TILETEST 91/91 (the real disk-full pair included, no skips), PERF 40/40, SCENARIOS 25/25, launch-intent check passed;
  - Build and test 49465713814: success;
  - Wear OS emulators 49465714021: success;
  - Release configuration check 49465713809: success.
- **Caught by the project's own launch-intent check:** a plain `am start` in my new provenance step, fixed before this evidence run (the earlier run was cancelled).

**Exact APK hashes, unchanged:** `950f2a43…025a` (development app) and `c7d4ee36…a83b` (test APK). Both are byte-identical to `installer/linux/kit/APK-SHA256SUMS`:
- the self-test rebuilt them and checked them against it (`sha256sum -c` OK) before installing;
- Build and test 49465713814: **KIT APK VERIFY OK** (exact bytes, apksigner, one shared test-certificate signer).

**Remaining recovery limits (as James asked):**
1. **The overall `recovery-pending` record:**
   - **The case:** its unlink succeeds but the folder fsync after it fails.
   - **What the run reports:** exit 3.
   - **What a later `restore` does:** if the unlink reached the disk, it finds nothing pending and exits 0 without re-verifying. The items *were* verified in the pass that removed it, so only the completeness claim of that one run is affected. If the unlink didn't reach the disk (a crash), the record is back, and `restore` re-verifies everything.
2. **A "keep" answer in a later `restore`:**
   - deliberately leaves the data or settings as they are, so the watch then differs from the backup;
   - it is recorded in the journal and the status, and the backup stays on the PC;
   - but the script won't offer a replace for that item again (its marker is cleared).
3. **A folder that appears during the test outside the scope:** never removed by the script; it needs the manual step (exit 3 until then).
4. **Unchanged:**
   - SIGKILL, power loss or a host crash mid-step (the markers and journal allow `restore`; manual recovery otherwise);
   - mtimes not compared;
   - the data verified at the moment of restoration;
   - the Tile's absence user-confirmed only;
   - the device-side status of `exec-out` not reliably passed back;
   - Samsung's behaviour still to be seen on the watch.

#### 7.3.7 Script 1.0.3: committed outcomes, honest status, checked settings and copies (A55)

**Why:** James reviewed the delivered 1.0.2 files (7724808723, 7724918453). Confirmed in the script:
- **Final status:** unchecked (L547, L553), and a journal failure after the completion decision changed nothing.
- **Wording:** the no-pending message claimed exact restoration even after a keep (L571); "Nothing is lost" overclaimed.
- **`ls -a; echo RBSB_OK`** (L443, L618): it could mask a failed listing.
- **The test settings:** applied without status or read-back (L690–692).
- **The guide:** clear-data was the default recovery.
- **His question:** how completeness is shown without the remote tar status.

**Approved:** H1–H7 plus James's refinements (7725038285), relayed in 7725110994. Script, CI, tests, docs and kit only.

| Item | 1.0.3 | Tests (simulated unless stated) |
|---|---|---|
| H1 Outcome, two-phase | Each pass decides **EXACT**, **KEPT** (verified except items you chose to keep, named; **not exact**) or **INCOMPLETE**.<ul><li>**Phase 1:** `restore-status.txt` with `STATE=PRE-COMMIT` (checked), a journal line (checked), then `recovery-pending` removed (checked). If that removal's folder fsync fails, it is written again.</li><li>**Phase 2, the last step:** `restore-committed` (checked).</li></ul>A recorded outcome is trusted later **only** from `restore-committed` with nothing pending | Status write failing; commit journal failing; the removal not reaching the disk (written again → full pass later); removal not on disk **and** not re-writable (later: PRE-COMMIT not trusted → read-only check); final commit write failing (later read-only check, clean and with a difference) |
| H2 Honest reporting and read-only check | No-pending: **EXACT** committed → exit 0; **KEPT** committed → "NOT EXACT … kept: …", **exit 4**. Otherwise a **read-only check**:<ul><li>no app stopped, nothing written, stopped or removed on the watch;</li><li>identity and the backup checked first;</li><li>data listing and top-level checked; settings read; the Tile *not* claimed (it reports the journal's last Tile entry);</li><li>unreliable or unreachable → incomplete (exit 3);</li><li>a difference → nothing changed on the watch, `restore` re-armed on the PC, exit 3.</li></ul>Keep choices are durable (`kept-data`, `kept-settings`), persist across interrupted recovery, and are never asked again | The read-only calls asserted (no force-stop, put, delete, mv, rm, tar -xf, mkdir or Tile broadcast); keep then an interrupted commit → the next restore honours the keep without asking, KEPT, exit 4; later "NOT EXACT" wording |
| H3 Listings | `ls -a && echo RBSB_OK`, and `.` must be listed (L443, L618) | `ls` failing at the preflight; `ls` failing at the final check → NOT VERIFIED, exit 3, then fixed |
| H4 Test settings | Applied with status checked, then read back **exactly**: stay-awake **mask 7** (AC, USB, wireless), timeout 1800000, font 1.0. Otherwise a stop **before any timing**, and everything restored. `svc power` is no longer used | Values that don't read back; the command failing: both stopped before timing, nothing changed. Restore-time put failures tested separately |
| H5 Recovery | The guide's recovery for an unexpected folder:<ol><li>inspect it;</li><li>**`save-extra RESULTS NAME`**: a verified copy with the watch's own status, compared file by file with a watch listing, safe names only, stored with its SHA-256, nothing changed on the watch;</li><li>the owner's own decision to remove **only that folder**;</li><li>`restore`.</li></ol>Clear-data is a last resort, with an explicit warning | `save-extra`: the copy verified and the watch unchanged; scope names, unsafe names and missing folders refused; non-zero remote status refused with nothing saved; after removal of only that folder → EXACT |
| H6 Wording | "Nothing is lost" replaced: the backup of the five folders and three settings stays on the PC, replaced data is kept on the watch until verified, and **anything outside the five folders was not backed up** | |
| H7 Remote status | Every copy from the watch comes over **`adb shell -T`**: no PTY (binary-safe), and shell protocol v2 (stdout apart from stderr, the remote exit status passed back). **The preflight refuses a connection without `shell_v2`; there is no `exec-out` fallback** (the simulated adb logs any `exec-out` tar as a violation). The end-of-archive and listing checks are kept | No `shell_v2` → refused before any change; a complete-looking tar with remote status 1 → refused. **Emulator 49479846211:**
  - `shell_v2` present;
  - `shell -T` bytes identical to `exec-out`, status 0;
  - a remote tar with a missing path → status 1 with a complete-looking 8-member archive;
  - **the script refused it** (three attempts, "remote status 1"), with nothing changed on the watch. |

**Remaining limits:**
1. **No claim of crash-proof recovery:** SIGKILL, power loss or a host crash mid-step can leave a pass unfinished. The two-phase records and the read-only check make a later `restore` either finish or check, never trust an uncommitted outcome.
2. **If both the removal of `recovery-pending` and its re-write fail:** that run is exit 3, and a later `restore` does a read-only check, not a full pass. A difference it finds re-arms `restore`.
3. **A keep is final for that item:** the script won't offer a replace again, though the backup stays on the PC.
4. **An unexpected folder needs the owner's manual removal** (after `save-extra`).
5. **Unchanged:**
   - mtimes not compared;
   - data verified at the moment of restoration;
   - the Tile's absence user-confirmed only;
   - Samsung's behaviour still to be seen on the watch.

**Results at `c6ceb5c`:**
- **Simulated adb:** **120/120** (28 new; the real disk-full pair included). Linux installer CI 49479846376: TILETEST 120/120, PERF 40/40, SCENARIOS 25/25, launch-intent check passed, no skips.
- **Emulator self-test 49479846211: PASS:**
  - the H7 checks above;
  - provenance;
  - the kit APKs equal the delivered checksums;
  - the test settings read back exactly on the real device ("stay awake 7, screen timeout 1800000, font size 1.0") in every run;
  - **run 1:** `RESTORATION COMPLETE AND EXACT`; journal `commit: EXACT, phase 1 recorded` and `commit: EXACT, recovery-pending removed`; `restore-committed` OUTCOME=EXACT; `app_dxmaker_cache` removed;
  - **run 2:** Ctrl+C mid-timing, EXACT;
  - **run 3:** a cut mid-swap → exit 3; a corrupted backup refused; `restore` → EXACT committed; `app_dxmaker_cache` restored exactly; repeated → nothing to do.
- **Build and test 49479846234: success,** KIT APK VERIFY OK. **Wear OS emulators 49479846233: success.**
- **Release configuration 49479846269:** failed on a Maven Central download (`kotlinx-coroutines-play-services` couldn't be fetched); rerun: **success** (Wear OS 4 and Wear OS 6).
- **APKs unchanged:** `950f2a43…025a` and `c7d4ee36…a83b`.

#### 7.3.8 Script 1.0.4: no trusted records, a positive Tile record, bound commands (A56)

**Why:** James reviewed the delivered 1.0.3 files (7760109822). Confirmed:
- **L142:** `os.replace` before the folder fsync. A failed dirsync left `restore-committed` visible, and `committed_outcome` (L609) trusted it.
- **The fault hook** only covered pre-fsync failures.
- **L657–659:** the re-arm chain's status was ignored.
- **L661–664 and L617:** "everything verified" without any Tile verification.
- **L694:** a leading `-` was allowed in `save-extra`.
- **The guide's adb commands** didn't select the watch.

**Approved:** I1–I5 (7760264128) with James's safeguards (7760336577), relayed in 7760476137 ("You have my approval. Quality is key").

| Item | 1.0.4 | Tests (simulated) |
|---|---|---|
| I1 No trusted records | James: a visible journal line can't prove its own fsync, and layers of confirmation only move the problem. So 1.0.4 **trusts no record as proof of an outcome:**<ul><li>with nothing pending, every later `restore` **re-checks the scoped state read-only** and reports what it finds;</li><li>the last recorded outcome is shown as information only.</li></ul>The two-phase records remain for the run itself: any failure → exit 3, `recovery-pending` kept or written again. **New fault points:**<ul><li>`dirsync-after-rename` (the file already visible);</li><li>`fsync-after-append` (the bytes already visible), with an `@commit` scope for the commit's own journal lines;</li><li>`unlink` (the best-effort removal failing).</li></ul>The journal's first append now fsyncs the folder | `restore-committed` visible after a failed dirsync, also with its removal failing → the next run still re-checks; the commit journal line visible after a failed fsync → the next run does a full pass; `restore-status.txt` and `recovery-pending` visible after a failed dirsync; the watch unreachable later → exit 3, no claim |
| I2 Re-arm checked | Each re-arm record is checked. All written → "run restore again"; any failed → "couldn't be recorded on this PC; free space and run restore again — it will check again". **`recovery-pending` alone makes `restore` re-check the data and the settings** (item markers aren't needed). A Tile that isn't positively known is armed in the same pass | The re-arm failing → honest message, then fixed; a partial re-arm (pending only) → `restore` puts back the data *and* the settings; the Tile marker failing → the Tile still asked about again |
| I3 Tile record | A **durable, positive record** (`tile-state`):<ul><li>`NOT-ADDED`, written first, before any other record or change;</li><li>`ADD-REQUESTED`, with the marker, before the add;</li><li>`CONFIRMED-USER` or `CONFIRMED-SELFTEST`, written before the marker is cleared.</li></ul>**Missing, unreadable or anything else = UNKNOWN, never "not added".** Only `NOT-ADDED` or `CONFIRMED-*` allow EXACT or KEPT. The wording is scoped: "RESTORED EXACTLY (full restoration / read-only check): the development app's data (the five backed-up folders) and the three screen settings …", plus a separate Tile line. KEPT is preserved and keeps its own wording | UNKNOWN → exit 3 and re-armed, nothing changed; ADD-REQUESTED without a marker → not done; self-test confirmation labelled "not a person"; **a person's `y` at a real terminal** (via `script`) → `CONFIRMED-USER`; a Tile already showing → "not added by this script" |
| I4 Operands | `save-extra` names may not start with `-`; `find` and `tar` get `./NAME` | `-delete`, `--x`, `-`: refused, with nothing about them sent to the watch; the copy is still verified with `./` operands |
| I5 Bound commands | `save-extra` prints the removal command with `-s <verified address>`, **checking `ro.serialno` immediately before `rm -r ./NAME`** (nothing removed if it differs); the script never deletes. The guide uses `adb -s <address>` throughout and shows how to confirm the address against `private/identity` | The printed command contains the address, the serial check and `./` |

**Also found and fixed:** the Tile's "not added" record was first written after the markers. A run stopped at the data marker then left the Tile history unknown, and a later `restore` asked about a Tile that was never added. It is now written first.

**Remaining limits:**
1. **A later `restore` needs the watch connected to report success** (it always re-checks). Offline → exit 3, with the recorded outcome as information only.
2. **No claim of crash-proof recovery:** SIGKILL, power loss or a host crash mid-step can leave a pass unfinished. Records may be visible without being durable; none is relied on.
3. **A keep is final for that item;** an unexpected folder needs the owner's removal after `save-extra`.
4. **The Tile:** no command can verify it; only a person's (or, in the self-test, the environment's) confirmation counts.
5. **Unchanged:**
   - mtimes not compared;
   - data verified at the moment of checking;
   - Samsung's behaviour still to be seen on the watch.

**Results (script and guide at `a4ecc40`; CI configuration at `f7c597e`):**
- **Simulated adb: 146/146** (26 new), including a person's real-terminal `y` (via `script`) and the real disk-full pair. **Negative control: the 1.0.3 script fails 33 of the 146.**
- **Linux installer 49738003736 (`f7c597e`): success,** every job and step: TILETEST 146/146 (no skips), PERF 40/40, SCENARIOS 25/25, launch-intent check passed, the real-window installer test, and real adb on Wear OS 4 and Wear OS 6.
  - **The first run (49734419432, `a4ecc40`) was cancelled** by the checks job's 20-minute limit during its later real-window step, after TILETEST 146/146 had passed. That isn't counted as a pass; the limit is now 40 minutes.
- **Emulator self-test 49734419305 (`a4ecc40`): PASS:**
  - every earlier check (provenance, the exact kit APKs, H7 on the real image, the five folders, the cut and corrupted-backup cases);
  - **1.0.4:** "RESTORED EXACTLY (full restoration): the development app's data (the five backed-up folders) and the three screen settings …", with a separate Tile line, "absence confirmed by RBSB_TILE_CONFIRMED=1 (emulator self-test only, not a person)";
  - **the repeated `restore` re-checks read-only** ("is information only"; independent metadata unchanged) → exact.
- **Build and test 49734419311:** success, **KIT APK VERIFY OK**.
- **Wear OS emulators 49734419287:** success.
- **Release configuration 49734419280:** success.
- **APKs unchanged:** `950f2a43…025a` and `c7d4ee36…a83b`.

#### 7.3.9 Script 1.0.5: the watch's `lib` link, the clock, required records (A59)

Shane's Stage 1 preflight (18 Dec), after the supervised install of the two reviewed APKs, stopped as designed: "The development app's data folder holds something this script doesn't back up (lib)". Nothing was changed. On the watch, `lib` is a symbolic link owned by root, which the system creates, pointing to the installed package's native-library folder (`/data/app/~~…/…dev-…/lib/arm`, primary ABI armeabi-v7a). The rc1 APK carries one small native library (`libandroidx.graphics.path.so`) for four ABIs. The Google Wear OS emulator images never created the link, so no earlier run met it.

1.0.5 (approved by Shane, relayed in comment 7819910218) accepts `lib` only when every one of these holds, each from a command whose status is checked:

| Check | Required |
|---|---|
| `stat -c "%F\|%u\|%g" lib` | exactly `symbolic link\|0\|0` |
| `ls -ldZ lib` (doesn't follow) | mode `l…`, owner and group `root`, an `app_data_file` label identical to `ls -ldZ .` |
| `readlink lib` (one level) | exactly the folder of the single `package:…/base.apk` line + `/lib/` + `arm`, `arm64`, `x86` or `x86_64` for the single `primaryCpuAbi` |

Anything else stops with the reason: a real folder or file named `lib`, another owner or label, another target, a missing, `null`, unknown or repeated ABI, several package paths, or a failing command. A dangling link counts as present. Toybox's `stat %C` reports the target's label for a link, so it is not used. The check runs:
- at the preflight;
- again just before the backup;
- in the final top-level check after a restoration;
- in the read-only check of a later `restore`.

`lib` is never followed, listed, copied, swapped or removed. The backup's five folders are unchanged.

The clock: 1.0.4 sent `date '+%Y-%m-%d %H:%M:%S %Z'` through adb, which joins words, so the watch's shell split the format and the watch time was blank in every run (the epoch comparison was right). 1.0.5 reads the epoch and the formatted time in one checked command between two PC readings. It stops above 60 s difference and warns above 2 s (allowing for the query's own time). The end-of-test line is fixed the same way. The 90 s warning-expiry limit is unchanged. Required records (model, Android version, build, the app's version, battery, data size) now stop the preflight when unreadable.

**Evidence:** see the A59 entry in the CHANGELOG and comment on issue #5.

**Found during the 1.0.5 emulator self-test (in every earlier version too; reported, not fixed):** Ctrl+C that lands while a helper runs with redirected output sends the stop message and the restoration report into that redirection (`/dev/null` or a capture file). The restoration itself is unaffected: data, settings and metadata were verified identical, and the exit was 130. The person just doesn't see the report. The proposed fix puts the terminal output back before the handler and the restoration print anything, with a deterministic test. It awaits review.
**Not yet shown:** that the watch's link label equals the data folder's label; `ls -ldZ .` wasn't captured. The next on-watch preflight shows it, and stops if not.

#### 7.3.10 Script 1.0.6: output after Ctrl+C, required and optional records (A60)

1.0.5's emulator self-test (first attempt) showed a fault present in every earlier version: a stop landing while a helper's output was redirected sent the stop message and the restoration report into that redirection. The restoration was still complete and verified; the person just couldn't see it. 1.0.6 (approved by Shane, relayed in 7850693139) saves the terminal output at start and puts it back first in the stop handler, on exit (after the exit status is kept), in the restoration and in `die`. Background children don't inherit the saved descriptors.

Required records (model, Android version, build, serial, the app's versionName and versionCode, battery) now need a successful command as well as a non-empty value. Optional lines (the production app, its version, the final `lib` line) say "(not readable)" instead of guessing.

Unchanged: the APKs, the 90 s criterion, the five folders and the installed apps. If the terminal itself has closed, nothing can be shown; the log and the records on the PC remain the authority. The evidence is in the CHANGELOG A60 entry and on issue #5.

#### 7.3.11 Stage 1 passed: the 1.0.6 read-only preflight on the real watch (19 Dec)

Shane ran revision 3's Block E1–E3 (approved, relayed in 7853666299):
- in a clean terminal (no test overrides);
- with a freshly unpacked, digest-checked 1.0.6 kit;
- on the same watch, checked against the privately recorded serial immediately before.

**Result, 19 Dec 2026 10:26 NZDT:**
- SM-R950, Android 16; shell protocol v2;
- both installed APKs byte-identical to the kit; 1.0.0-rc1+debug (versionCode 1009901); production app not installed;
- on the charger at 100 %; automatic time on; clock difference −1 s (Pacific/Auckland); screen capture works;
- **`lib: the system's native-library link, verified (never followed or touched)`**: the real Samsung link passed every J1 check, including the link's own label equalling the data folder's label;
- scoped data: 10 files, 53 KB; 5,395,552 KB free on the watch, 447,293,660 KB on the PC;
- **`PREFLIGHT OK. Nothing was changed on the watch.`**, exit status 0.

James checked the pasted terminal output (7853808011), then cross-checked the two E4 files directly (7853891166): identical apart from the appended exit status. No private folder was received or published, and the earlier 1.0.4 records are kept.

**Stage 1 is complete.** The physical warning-expiry test itself (Stage 2) has not run. It is proposed in `docs/STAGE2_PHYSICAL_TEST_PROPOSAL.md`, which isn't authorised.

#### 7.3.12 Script 1.0.7: the owner's Tile, and bounded timing (A62)

James's review of the Stage 2 proposal (7854020634) found two defects in 1.0.6 before any physical run, and both were confirmed in the code.
- **The Tile:** `quiesce` presses Home, then `ensure_tile` sends an add-tile request before asking the person, and the restoration removes the Tile by component. Shane's own position-1 Tile could have been removed.
- **Timing:** unchecked captures and watch time could leave the timing loop running without end, and the time limit was checked only before each repeat.

1.0.7, built test-first from the reviewed plan and approved by Shane:
- **Owner mode by default:** no add or remove request ever. The owner shows his Tile after the backup and confirms afterwards that it is still in position 1.
- **Emulator only:** add mode, the self-test confirmation and the test clock all need a positively identified emulator.
- **Every timing sample is checked:** the capture is decoded and the watch time checked against the PC's monotonic clock. A failed or implausible sample is never evidence, and the repeat is NOT OBSERVED.
- **Monotonic deadlines** end timing and enter the normal restoration, which is never timed out.

The 90 s criterion, the targets, the acceptance rule and the scope are unchanged. The evidence is in the CHANGELOG A62 entry and on issue #5.

#### 7.3.3 When the test runs: before G2 closes, or at G7

**My recommendation: run it before you formally close G2.** Its result then goes into G2 and stays a release-blocking G7 item:
- G2 closes with evidence from the one platform the emulators could not cover: Wear OS 6, the version on your watch, had 0 valid long repeats in test A;
- a problem then reaches G3/G4 before the signing work is built on top of it;
- it is repeated at G7 only if the Tile or timeline code changes in between;
- the signed production APK is still checked at G7/G10b either way; the development-build test does not replace that.

**The alternative:** close G2 now with Wear OS 6 recorded as open, and run the test as a mandatory G7 condition. This is quicker to G2, but a problem would be found after G3/G4.

**Your decision.** Both are within what you approved. Installing and running need your separate confirmation.

## 8. Still outstanding (not part of G1)

- **Your one-time checks (G4b):**
  - the `release` environment has you as required reviewer and allows only `main`;
  - the offline key backup opens and shows `02f6fc5f…`;
  - the delivery certificate is created (plan §1.4).
- **Your tag `watch-v0.1.7-dev-accepted`** on 33c6f8b is still not on GitHub. This session can't create tags. Commands are in `docs/TEST_REPORT_0.1.8-dev.md` §8.
- **Android work** (G3, G4) is untouched until you authorise it. That includes the rollback compatibility test (plan §2.2).
- **R1:** deferred (A48).

Created By Shane BlackbuRn
