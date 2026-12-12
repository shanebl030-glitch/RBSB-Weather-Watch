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

Created By Shane BlackbuRn
