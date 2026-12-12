# RBSB-Weather Watch 0.1.8-dev: the Weather Tile, development and validation report

Created By Shane BlackbuRn · 12 Dec 2026

## 1. Summary

- **What was built:** the Weather Tile, exactly as approved (decisions T1–T6, design document 40, approval A44).
- **Where:** branch `claude/watch-0.1.8`, from the accepted 0.1.7-dev (33c6f8b). The app itself is unchanged.
- **Automated checks** (everything that can be done without your watch), all passed:
  - 290/290 unit tests (25 new);
  - lint (0 errors);
  - all CI APK checks;
  - the real Tile on all **five** Wear OS 4/5/6 emulators: every state, timed self-updates with no new data, repeated taps (one copy of the app), a large font, and the Tile's cost. All five passed in run 48955328482. Wear OS 6 (your watch's version) passed in every run since the fixes; the Wear OS 4 and 5 emulators were inconsistent (§4.2);
  - the app's scrolling and sky compared with 0.1.7-dev: unchanged.
- **Not done yet:** physical testing on your Galaxy Watch6 Classic, which remains mandatory for acceptance.
- **Status:** not merged, not production-signed, not published. Android and Desktop are unchanged.

**What could not be done from here:** the git tag for the 0.1.7-dev rollback point. This session's GitHub access refuses tag creation, both by git push (HTTP 403) and by the API ("write access to this path is not permitted"). §8 has the two commands to run yourself. The rollback point is still fully preserved: branch `claude/watch-0.1.7` is frozen at 33c6f8b, and the APKs and their checksums are archived.

## 2. What was built

| Part | What it does |
|---|---|
| `tile/TileContent.kt` | Plain Kotlin. Turns the stored weather into the Tile's frames, reusing the app's own rules (`WeatherView`, `SkyLinesBuilder`, `Rows`, `Units`, `WeatherCodes`), so the Tile and the app always agree. It builds a **prepared 6-hour timeline**, starting a new frame at each hour, at 3 h / 12 h old, at the end of the forecast, at local midnight, at sunrise and sunset, and when a warning starts or ends |
| `tile/TileLayout.kt` | The approved mock-ups, built from ProtoLayout's basic elements in the app's colours. Each line sits at the mock-up's position as a fraction of the screen width |
| `tile/TileIcons.kt` | The app's own icon drawing (`weatherIcon`, unchanged), frozen into PNG pictures at the watch's density |
| `tile/WeatherTileService.kt` | Answers the system's requests on a background thread. Refreshes hourly as a safety net. Logs requests under `TILE_LOGS` (debug and perfcheck only) |
| Phone link | After new weather or settings are saved, it asks the Tile to refresh (one line in `PhoneLink.inbox`) |
| Manifest | The Tile service, protected by `BIND_TILE_PROVIDER`. A tile-picker preview, which is the real rendered Tile |

**One technical change from the proposal, with the reason:** the timeline covers **6 hours instead of 12**. The Tile already refreshes hourly, so 6 hours leaves a wide margin for a delayed refresh, and it halves the work in each request (§5).

## 3. Found and fixed during validation

1. **A single-frame Tile kept showing the previous weather.** This affected "No weather yet" and "Weather out of date".
   - Cause: an unset end time on a timeline entry is read by the renderer as 0, meaning "already over". The same fault meant a timeline's last frame could never show.
   - Fixed: entries now either have no validity at all, or an open end (`Long.MAX_VALUE`). `TileServiceTest` checks the chain.
2. **A large font could run things together.** A Tile drawn before a font change could run the hour labels together, and condition and high/low could touch.
   - Text now shortens with "…", even a single word wider than its box (Wear OS 4's older renderer cuts at a word instead).
   - At font sizes above 1.15×, the Tile has 3 hour columns and leaves out the high/low line. Lines never overlap at large sizes.
   - After a font change, the Tile adjusts at its next refresh.
3. **Narrow screens:** below 216 dp, narrower than any supported watch, the temperature is drawn proportionally smaller so the lines below keep their places.
4. **Tile picker preview:** it is now the real rendered Tile, for round and square screens. This came from a lint finding.

## 4. Validation, step by step

### 4.1 Unit tests (CI run 48957982229 on 6493529, and delivery run 48958585161)

**290/290 passed** (wear 233, sync 57). 0.1.7-dev had 265; the 25 new tests are:

- **`TileContentTest`, 18 tests:**
  - **states:** every state, with the exact boundaries (2 h 59 m 59.999 s vs 3 h; 12 h; forecast end);
  - **settings:** °F and the 12-hour clock;
  - **missing data:** missing values one by one;
  - **hour strip:** it starts at the **next** whole hour;
  - **midnight:** the hour strip crosses midnight; the new day's high and low appear exactly at midnight; the update line names the previous day;
  - **another time zone:** a place in New York with the watch in Auckland shows the place's times, as the app does;
  - **daylight saving starts in NZ** (27 Sep 2026: no 02:00): 01:00 → 03:00, one real hour apart;
  - **daylight saving ends in NZ** (5 Apr 2026: 02:00 twice): no repeated label, and the change points are ordered and unique;
  - **warnings:** only RED and ORANGE; the phone's minimum level respected; "+1" for more than one; **a warning appears at its start and disappears at its end within the timeline, with no new sync**;
  - **timeline:** contiguous; each frame equal to the content at its start and just before its end; neighbouring frames merged;
  - **day and night icons:** they switch at sunset.
- **`TileServiceTest`, 7 tests** (Robolectric, end to end):
  - texts and pictures of each state;
  - the tap opens `MainActivity`;
  - the hourly refresh interval;
  - the validity chain;
  - 3 columns at 192 dp and at 1.3× font;
  - **every state at 192, 216, 240 and 249 dp fits the round screen**;
  - every picture decodes at its exact size;
  - the warning replaces the hour strip.
- **All 265 earlier tests unchanged and passing.**

**Lint:** 0 errors, 11 warnings (0.1.7: 10). The new warning only says that a newer `concurrent-futures` (1.3.0) exists; it wasn't changed this late.

**CI APK checks:** samples, `INPUT_LOGS`, **`TILE_LOGS`** (debug true, perfcheck true, release false), signing, package, permissions, and the exported-components check. The only new exported component is the Tile service with `BIND_TILE_PROVIDER`; still no permissions.

### 4.2 The real Tile on the emulators (`tile.yml`; full pass on all five in run 48955328482, c67399e, the same Tile code as delivered)

The checks used the system's own Tile renderer on Wear OS 4 (432 px), Wear OS 5 (480 px, bezel), Wear OS 6 (432 px with a bezel like your SM-R950, and 438 px) and the newest image (498 px). The weather was put in place the way a phone sync does: stored by the same code, then a refresh request. **Result: PASS on all five** in run 48955328482.

**The later runs on 6493529** (only the preview picture changed): 48957982253, 48962503227, and 48959837957 for the delivered APK.
- **Wear OS 6, 432 and 438 px:** passed every time.
- **The Wear OS 4 and 5 emulators sometimes stopped serving Tile refreshes** after the first few updates. With no refresh, those states couldn't be shown; nothing was ever drawn wrongly. Everything they did show was correct, and the taps check passed on them every time.
- **The 498 px image** once missed one refresh within 150 s.

The Tile code is identical across these runs. The cause is how those emulator images' Tile host handles a rapid series of refreshes from a process that the test restarts each time. It's recorded as an open limitation (§7), not as a pass.

| Check | Result |
|---|---|
| Every state (9 scenarios) | Rendered like the approved mock-ups: `TILE_MOCKUP_VS_REAL_432.png` (side by side) and `TILE_ALL_EMULATORS.png`. Only the font differs: Roboto on the emulator, Samsung's font on your watch |
| Refresh after new weather | The Tile was redrawn **2–16 s** after the weather was stored (once 45 s, during a burst of updates). Wear OS delays or merges refreshes; the check waits for the app's answer rather than assuming |
| **Warnings expire with no new sync** | An orange warning set to end 100 s after it was stored disappeared by itself **34–59 s after its end time** on all five. **0 requests to the app** in that period |
| **The data turning 3 h old with no new sync** | The amber "Forecast for…" look appeared by itself **19–35 s after the threshold**. 0 requests to the app |
| **Repeated taps** (6 taps; once leaving the app in between) | The app opened every time; **exactly 1 copy** of its screen afterwards, on all five |
| Font 1.3× | 3 hour columns, no high/low line, nothing overlapping (Wear OS 4, 6 and 498 px). On Wear OS 5 the screenshot caught the Tile while it was reloading after the font change (Wear OS's loading placeholder); the layout itself is the same as on the others |
| Long names | "Palmerston North" fits. "Severe thunderstorm w…" is shortened with an ellipsis (Wear OS 4: cut at a word) |

**The timing of self-updates:** the renderer switched frames up to about a minute after the scheduled time. That's Wear OS's own scheduling, the same for every Tile, and well within the minute-level precision of what the Tile shows.

### 4.3 The delivered perfcheck APK itself

Run 48962503227 (`tile.yml` with `apk_run`) installed the **delivered** perfcheck (`4c3236ce…decb`) on the Watch6 Classic-sized emulator (Wear OS 6, 432 px, bezel) and ran the full Tile check on it. **Result: PASS.**
- all 9 states rendered correctly;
- the warning disappeared 59 s after its end time, and the old-data look appeared 35 s after the threshold, with 0 requests to the app;
- 6 taps → 1 copy of the app;
- cost: **48 ms CPU per Tile request (median, cold), 46 ms warm; 23 ms for the pictures; 32.8 MB PSS** for the app's process when only the Tile has run.

An earlier attempt (48959837957) passed the states, taps and cost. Its timeline step couldn't read the stored time from a non-debuggable build; the script was fixed to use the device clock.

This was done because perfcheck builds of the same commit don't come out byte-identical between CI runs; debug builds do (§7).

### 4.4 The app unchanged (same method as 0.1.7: before / after / before again, debug builds, Wear OS 6 432 px with a bezel)

The "before" APK is byte-identical to the 0.1.7-dev debug APK you accepted (`b2c1eafb…`).

| | 0.1.7 before | 0.1.8 after | 0.1.7 again |
|---|---|---|---|
| Touch: main-thread ms per frame p50 / p90 / p99 (run 48955353258) | 1.1 / 4.8 / 8.0 | 0.8 / 3.8 / 5.8 | 0.9 / 4.1 / 6.7 |
| Touch: janky frames | 25.25 % | 24.82 % | 24.96 % |
| Bezel, steady: glide fps / px per frame / sessions per notch / settle after the last notch | 60.5 / 8 / 0.08 / 350 ms | 60.4 / 8 / 0.08 / 349 ms | 60.1 / 8 / 0.08 / 351 ms |
| Bezel, slow, single notches (run 48952935435) | 62.7 fps, 176 ms | 61.9 fps, 178 ms | 62.3 fps, 178 ms |
| Scrolling: main-thread p90 / p99 | 6.4 / 14.5 | 5.7 / 10.6 | 5.8 / 12.2 |
| Sky left alone (rain-night sample, 120 s, run 48955421854): frames / GPU ms p50 / stalls | 3511 / 32.4 / 0 | 3525 / 32.6 / 0 | 3525 / 32.6 / 0 |
| Crashes | none | none | none |

**Unchanged within the run-to-run noise.** Every bezel notch was delivered and scrolled in full in all three.

**Memory (PSS) varied, and is reported as measured:**

| Measurement | 0.1.7 before / 0.1.8 / 0.1.7 again |
|---|---|
| Scrolling run 1 (48952935435) | 80.9 / **89.7** / 79.6 MB |
| Scrolling run 2 (48955353258) | 86.2 / **85.1** / 86.2 MB |
| Sky idle | 70.4 / **79.4** / 72.1 MB |

What the breakdown in run 2 shows for certain:
- **"Code" is +3.5 MB**: the larger app, see §5;
- the Java heap is the same.

The rest varies from run to run. Your physical capture shows the app's memory (0.1.7: 60 MB), so a 0.1.8 capture would give the real figure.

## 5. The Tile's cost (`TILE_LOGS`, per request)

| Build (emulator) | A Tile request (6-hour timeline, ~15 frames) | Pictures (resources) |
|---|---|---|
| **perfcheck**, Wear OS 6 432 px | median **48–51 ms CPU** (57–70 ms elapsed), cold or warm; the delivered APK 48 ms cold, 46 ms warm | **13–23 ms CPU**; 17–29 KB of pictures |
| debug, five emulators | median 141–276 ms CPU cold, 142–154 ms warm | median 36–45 ms CPU; up to 33 KB |
| Before the 12 h → 6 h change (perfcheck) | ~55–70 ms CPU | — |

- **Memory:** the app's process, started for the Tile alone (no screen opened):
  - **32.8 MB PSS** with the delivered perfcheck;
  - 51–54 MB with debug builds (one Wear OS 5 run measured 23 MB). Wear OS stops it again soon after.
- **How often it runs:**
  - only when the system asks: after a phone sync (about every 15 minutes, when the Tile has been seen), on the hourly safety net, and when the Tile is added;
  - nothing runs in between: no animation, network, alarms or wake locks;
  - hour changes, ageing and warning expiry come from the prepared timeline **without any request** (measured: 0).
- **Estimate (not a measurement):** at ~100 requests a day on the emulator's perfcheck figures, about **5 s of CPU a day**. Your watch's CPU is slower than the emulator's host, so the real figure will be higher. If you send a perfcheck capture, the `RBSBTile` lines in it give the real number.
- **APK size:** perfcheck 20.6 → **23.8 MB** (+3.2 MB); debug 25.4 → **29.2 MB** (+3.7 MB). Almost all of it is the ProtoLayout library, including its protocol-buffer runtime: about 400 k code units, against 8 k for the Tile's own code. The proposal estimated under 1 MB, and **that estimate was wrong**. The release build ships unshrunk (the accepted perfcheck configuration). Shrinking unused library code with R8 is a Stage 3 option, with its own validation and your approval.
- **Battery:** the **P1 comparison remains deferred**. Battery impact is **not measured**, not passed.

## 6. Your requested checks (A44)

| You asked | Evidence | Result |
|---|---|---|
| Warnings expire without another sync | Unit test plus the timed emulator check on 5 images; 0 requests to the app | Verified (automated) |
| Accurate across midnight, time zones and daylight saving | Unit tests: midnight, New York place with an Auckland watch, NZ daylight saving start and end. The emulators ran at real time only; their time zone and clock weren't changed | Verified by unit tests; physical check on the next midnight and next DST change is yours |
| Repeated taps never duplicate the app | 6 taps × 5 emulators, exactly one copy | Verified (automated) |
| App performance unchanged | §4.4 | Verified on the emulator (one exception, memory, reported as measured) |
| Tile CPU, memory and resource costs measured | §5 | Measured on the emulators; the real watch needs your capture |
| Approved visual design preserved | `TILE_MOCKUP_VS_REAL_432.png` | The real Tile matches the mock-ups. The only differences are the emulator's font and illustrative values. No deviations |

## 7. Limits and notes

- **Emulators show behaviour, not your watch's speed, battery or font.** Physical acceptance remains mandatory.
- **Wear OS decides when a Tile is refreshed:**
  - on the emulators, 2–16 s after new weather in the final runs (once 45 s in an earlier run);
  - the first refresh after adding the Tile took 5–185 s;
  - Wear OS 5 once stopped refreshing for over a minute after many updates in quick succession, which normal 15-minute syncs never cause.
- **Perfcheck APKs of the same commit differ byte-for-byte between CI runs.** Debug APKs are identical: the debug APK of commit c67399e came out the same in four separate runs. The cause wasn't investigated further; the likely candidates are build-time files in release-type builds. For that reason the delivered perfcheck APK was itself put through the full Tile check (§4.3).
- **The emulators ran in real time:** midnight, time-zone changes and daylight saving were proven by unit tests, not on a device.
- **Wear OS 4's renderer** shortens over-long text at a word, without "…".
- **Tile refreshes on the Wear OS 4 and 5 emulators were unreliable in some runs** (§4.2). Wear OS 6 behaved consistently. Your watch is on Wear OS 6. Wear OS 4 and 5 watches can't be tested physically here, which matters for the 1.0.0 compatibility statement (Stage 3).

## 8. Delivered files

| File | Size | SHA-256 |
|---|---|---|
| `rbsb-weather-watch_0.1.8-dev_perfcheck.apk` | 23,847,568 | `4c3236cec7de582c2419514eacb52c7e532995f08c74357cfeeb1ebf8405decb` |
| `rbsb-weather-watch_0.1.8-dev_debug.apk` | 29,152,897 | `4627e8b3ec21829b5efe05b2ffa7311a3426c022b1b27ac491ddffab1e5651d5` |

- **Origin:** both from CI run 48958585161 on 6493529, decoded and checked against the log's size and SHA.
- **Identity:** package `io.github.shanebl030glitch.rbsbweather.dev`; version code 1000108; signed with the shared test key (`a9618b32…`), the same as 0.1.7 and 0.1.6; ZIP intact; the Tile service present.
- **Delivered perfcheck check (§4.3):** run 48962503227, **PASS**.

**The rollback tag (to run yourself):** in a clone of RBSB-Weather-Watch on your laptop:

```bash
git fetch origin claude/watch-0.1.7
git tag -a watch-v0.1.7-dev-accepted 33c6f8b -m "RBSB-Weather Watch 0.1.7-dev: accepted rollback point (not a production release)"
git push origin watch-v0.1.7-dev-accepted
```

## 9. Physical validation on Shane's Galaxy Watch6 Classic (13 Dec 2026)

**Summary.**
- **Your test:** 0.1.8-dev Perfcheck on your Galaxy Watch6 Classic, with an extremely positive report and no visual changes needed.
- **The capture:** consistent with it. Gliding runs at about 55 frames a second, as in 0.1.7. Every bezel notch scrolled exactly its full step. There were no long frames, no skipped frames and no visible garbage-collection pauses.
- **The two figures that look worse** (120 px largest frame, 21 ms median input delay) come from **much faster turning** in this capture, not from a change in the app. 0.1.8 didn't change the bezel code.
- **Not measured on the watch:** the Tile's own cost, because the Tile didn't refresh during the 37-second capture.
- **My recommendation:** accept 0.1.8-dev as the production development baseline (§9).

### 1. The capture

| | |
|---|---|
| File | `20261213-094106-home-bezel.zip`, 15 files, ZIP integrity OK |
| SHA-256 | `a26f1c8e52d5811845194910297359b36e86fa78183d20d754c755253af27a12` (matches your value) |
| App | `0.1.8-dev+perfcheck`, not debuggable; SM-R950, Wear OS 6 (API 36), 60 Hz |
| Conditions | Battery 83 %, thermal 0, power saving off, animation scale 1 |
| App copies | 1 before, 1 after |
| Crashes, ANRs, skipped-frame warnings, long-frame (Davey) reports | None |
| Screens used | The first screen only. No taps, no Hourly or Moon (the 0.1.7 capture visited both) |

### 2. The workloads were different, and that matters

| | 0.1.7 capture (12 Dec) | 0.1.8 capture (13 Dec) |
|---|---|---|
| Notches | 80 | 64 |
| Median gap between notches | 231 ms | **111 ms** (about twice as fast) |
| Fast notches (< 120 ms apart) | 11 | **31** |
| Steady (120–400 ms) / single (> 400 ms) | 48 / 16 | 7 / 22 |
| Median scrolling speed (per frame) | 0.49 px/ms | **0.91 px/ms** |
| Fastest scrolling | 2.2 px/ms | **4.0 px/ms** |
| Screens | First screen, Hourly, Moon (two screen changes) | First screen only |
| Moving time | 16.3 s | 8.2 s |

**This capture is mostly quick bursts of 3–7 notches separated by pauses.** The 0.1.7 capture was mostly steady turning. Faster scrolling moves the list further in each frame and brings new rows on screen more often. Any figure measured per frame or per input therefore has to be read against the speed.

### 3. Results, read against the workload

| Measure | 0.1.7 | 0.1.8 | Reading |
|---|---|---|---|
| Glide frames per second (app log) | 55.8 | **54.6** | The same |
| Frames that actually reached the screen during glides (trace) | 55.2 / s | **56.6 / s** | The same. Presentation intervals median 17.6 ms, p90 27.4 ms; 15 % one refresh late in both captures |
| Android janky frames | 15.83 % | **8.67 %** | Better, but **not a controlled comparison**: the 0.1.7 run included two screen changes and a longer, steadier workload |
| Missed vsync / longest whole frame | 22 / 310 ms | **10 / 95.8 ms** | Better. 0.1.7's 310 ms frame was at a screen change; this run had none |
| Garbage collections (app) | 4 + 1 at the end; longest pause 92 ms | **2 + 1 at the end; longest pause 14.4 ms** | Better in this run (§6) |
| App CPU average / peak | 100 % / 242 % | 75 % / 180 % | Lower, but the runs differ in length and content. Indicative only |
| App memory | 60 MB (PSS 62.3) | 46 MB (PSS 47.9) | **Not a real reduction.** In this run Android had moved 8.4 MB of the app into swap (0.3 MB in the 0.1.7 run), which lowers PSS without the app using less. The resident total (RSS) was 90.7 MB against 112.4 MB. Treat memory as unchanged, unproven either way |
| Largest movement in one frame | 70 px | **120 px** | Faster turning (§4) |
| Median bezel-to-app delay | 11 ms | **21 ms** | Notches arriving mid-glide (§5) |
| Worst bezel-to-app delay | 418 ms | **185 ms** | Better |
| Notch to first movement | median 9, max 36 ms | median 11, max 28 ms | The same |
| Sessions per notch | 0.25 | 0.33 | More single notches (22 against 16) |
| First-screen recompositions while scrolling | 1 in 80 notches | **2 in 64** | Both at the start of a burst (09:41:28.4 and 09:41:43.5); invisible, as in 0.1.7 |

### 4. The 120 px frame

- **How many:** 16 of 475 frames moved more than 60 px. **15 of them were frames held for an extra refresh** (33 ms, or 49 ms once), all in fast bursts (τ 28 ms, the quickest spring setting) at 2.1–3.7 px/ms.
- **The 120 px frame** (09:41:58.202) is a 33 ms frame at 2.8 px/ms: two frames' worth of movement shown at once. The list's speed didn't jump.
- **Frames that arrived on time:** the largest was **65.9 px**, the only one over 60. That one came at 4 px/ms, the fastest moment of the capture.
- **Same cause as the accepted 70 px exception.** At that speed one frame is simply further. Reducing it means a slower spring (more lag) or a cheaper sky (visual change), and you have ruled out both. It is the expected behaviour of a list following a fast spin, and you describe it as smooth.
- **Held frames by speed:** the proportion of held frames was the same as 0.1.7 at slow and medium speeds (6 % / 7 % against 6 % / 12 %). Above 1.5 px/ms it was 20 % (0.1.7: 10 %, from only 72 frames at that speed). Fast scrolling brings new rows on screen more often, which makes some frames heavier.

**Result: an exception, recorded and explained. Not a regression, and no change proposed.**

### 5. The median input delay

The delay splits into the system part (Android's input reader to its dispatcher) and the app part (dispatcher to the app):

| | 0.1.7 | 0.1.8 |
|---|---|---|
| System part: median / p90 / max | 10 / 74 / 410 ms | 7 / 100 / 209 ms |
| App part: median / p90 / max | 2 / 13 / 42 ms | 8 / 34 / 140 ms |
| App part for **notches arriving while a glide is drawing** | 54 notches: median 3 ms | **37 notches: median 20 ms** (max 53) |
| App part for notches arriving **at rest** | 26 notches: median −1 ms (log rounding) | 27 notches: median **1 ms** |

- **Mid-glide notches:** a notch that arrives while the app is drawing a glide frame waits for that frame to finish, up to one or two refreshes.
- **At rest:** a notch is handled within about a millisecond, as before.
- **Why it waited longer in this run:** the bursts were faster, so notches more often met a heavy frame.
- **The 140 ms worst case** was a notch at rest at 09:41:52.821, just after an "explicit" garbage collection at 09:41:52.656. An explicit collection is normally triggered by a diagnostic memory read, so this one was probably caused by the measuring tool.
- **What you feel** is the time from turning to the list moving. Notch to first movement stayed at median 11 ms (max 28), and **every notch was answered**.

**Result: explained by the workload; no app change proposed.** Shortening the wait would mean interrupting a frame mid-draw, which risks the smoothness you have accepted.

### 6. Bezel inputs, garbage collection and frame timing

- **Every notch scrolled exactly as expected:**
  - 64 notches from the bezel reached the app (64/64);
  - in the 21 completed sessions, **asked = moved for every one** (136 px per notch);
  - the last 6 notches (816 px) were still gliding when the capture stopped, but the log shows them moved in full (815.9 px; remainder 0);
  - **no notch hit a list end** (no `ROTARY boundary` lines), so there were no intentional drops either;
  - none lost, none doubled.
- **Garbage collection:**
  - two background collections, at 09:41:32.4 and 09:41:44.9, with pauses 3.7 + 10.5 ms and 5.3 + 9.7 ms;
  - one explicit collection at 09:41:52.7 (1.5 + 14.4 ms);
  - **longest pause 14.4 ms** (0.1.7: 92 ms);
  - the tool's "longest 5.5 ms" reads only the first pause of each line, the known tool limitation from 12 Dec.
- **Frame timing:**
  - framestats: GPU median 19.3 ms (0.1.7: 20.3), render thread median 8.4 ms (12.1), whole frame max 95.8 ms (310);
  - the GPU, mostly drawing the animated sky, remains the biggest stage. Frames are pipelined, so they still reach the screen about 56 times a second, as in 0.1.7;
  - gfxinfo's "99th GPU percentile 4950 ms" is again the overflow bucket, not a real frame.

### 7. Tile activity, CPU and memory on the watch

- **No Tile refresh happened during the capture:**
  - no `RBSBTile` log lines;
  - no `rbsb-tile` thread in the trace.

  The capture lasts 37 seconds and the Tile refreshes only after a phone sync or hourly, so this is expected. **The Tile's CPU and memory cost on the watch is therefore not measured.**
- **The emulator figures stand as the only measurement:** the delivered perfcheck took 48 ms of CPU per Tile request and 23 ms for the pictures, with 32.8 MB PSS for a Tile-only process (report §5).
- **What the capture does show:** the Tile didn't affect the app while you were scrolling.
- **To measure it on the watch later (optional):** run `rbsb-watch-perf` while a sync arrives, or I can add a Tile mode to the tool. That would be a tool change, needing your approval.

### 8. W3, battery, and what you observed

**W3 (the sky freezing and resuming):**
- Your observation: no freezing or stuttering, and weather animations remain excellent.
- The capture agrees: no skipped-frame warnings, no Davey reports, longest frame 95.8 ms, longest collection pause 14.4 ms, presentation as steady as in 0.1.7.
- **Recommendation: close W3**, on your observation, with the capture as supporting evidence. I've recorded it as "recommended for closure", so that the closure is your decision.

**Battery (your experience, recorded separately):**
- You report a very positive battery experience with 0.1.8-dev and the Tile.
- That is your experience, not a measurement. **The formal P1 battery comparison remains deferred and is not marked as passed.**

**What you observed, and what was measured independently:**

| Item | Observed by you | Measured independently |
|---|---|---|
| Installed over 0.1.7-dev | Yes | — |
| The Tile looks right | "Looks amazing"; no visual changes required. **Photographs 07:35 and 09:30**: the layout matches the approved design and the emulator renders (place, icon, temperature, condition, high/low, four hours, "Updated") | The emulator renders matched the mock-ups (0.1.8 report) |
| Updates automatically | Yes. Photos: "Updated 07:27" taken at 07:35; "Updated 09:29" taken at 09:30 | Emulators: refresh 2–16 s after new weather |
| Hourly rollover in sync | Yes. Photos: 07:35 shows 08:00–11:00; 09:30 shows 10:00–13:00, the next four whole hours both times | Emulators and unit tests: the timeline changes on the hour with no request |
| Repeated taps open the app correctly | Yes | Emulators: 6 taps → 1 copy. This capture: 1 copy before and after |
| Bezel and touch smooth; animations excellent; no freezing | Yes | This capture (bezel). Touch wasn't captured this time; it was unchanged on the emulator |
| Battery very positive | Yes | **Not measured (P1 deferred)** |

The photographs were taken on your watch at 07:35 and 09:30 (file names `20261213_073518.heic` and `20261213_093002.heic`; SHA-256 `93c3ab1b…` and `e787bda4…`, first 16 hex digits). They are kept in the handover. The data shown is real weather for Waiuku.

### 9. Recommendation

**Accept 0.1.8-dev as the production development baseline.**
- It works as designed on your watch, by your observation and by the photographs.
- The bezel figures match 0.1.7 once the faster workload is allowed for.
- Every input was handled correctly.
- No new long frames, pauses or skipped frames.
- No outstanding defect in the app.

**Exceptions recorded:**
- 120 px on held frames during fast spins (on-time max 65.9 px);
- mid-glide input waits about one frame;
- Tile cost on the watch not measured;
- memory not comparable in this run (swap).

**If you accept it:**
- 0.1.8-dev becomes the baseline;
- 0.1.7-dev stays the previous rollback point;
- the rollback tag still needs pushing by you;
- W3 can be closed on your confirmation.

### 10. Outstanding before production 1.0.0 (nothing here blocks accepting 0.1.8-dev)

| # | Item | Status |
|---|---|---|
| B1 | **The released Android 0.7.3 has no watch link**: a production Android 0.8.x release is needed first | Separate approval (yours) |
| B2 | **Production signing and signing gate 2**: decision D7 (my recommendation: sign in the Android repository's existing protected workflow, no key copy) | Your decision |
| F1 | Development diagnostics still active in release builds: per-notch rotary logs, sky timing log/file/About line | Approved in principle; needs implementation approval |
| F2 | The release build = the accepted perfcheck configuration; versions rc1 1_009_901, 1.0.0 1_010_000 | Approved in principle |
| — | APK is 3.2 MB larger (ProtoLayout). R8 shrinking is possible but changes the build you accepted, so it would need its own validation | Your choice at Stage 3 |
| — | Perfcheck/release APKs are not byte-identical between CI runs (debug are). For a release, the published file is the one signed and checked, but reproducibility should be looked at | Stage 3 investigation |
| — | Tile refreshes were unreliable on the Wear OS 4 and 5 emulators in some runs; Wear OS 6 fine on emulator and watch. The compatibility statement for 1.0.0 must say "physically tested on Wear OS 6" | Documentation |
| — | The Tile's cost on the watch not measured; battery P1 deferred | Documented, not passed |
| — | The rollback tag `watch-v0.1.7-dev-accepted` is not yet pushed (checked: no tags in the repository) | You (commands in the 0.1.8 report §8) |
| — | `rbsb-watch-perf` reads only the first GC pause per line | A tool fix, optional |
| D5 | README screenshots from your watch: these two photos are good candidates, or a screenshot (Home + Back together) gives a clean image | At Stage 3 |
| — | Android and Desktop: untouched throughout | — |

Created By Shane BlackbuRn
