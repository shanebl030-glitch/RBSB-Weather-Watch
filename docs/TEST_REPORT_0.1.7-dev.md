# RBSB-Weather Watch 0.1.7-dev: development and validation report

Created By Shane BlackbuRn · 12 Dec 2026 · branch `claude/watch-0.1.7` · approval A39

**Status:** improvements A–D are built, and every automated and emulator check below has passed.

**Not yet tested on Shane's Galaxy Watch6 Classic.** Your test on the watch is the final acceptance. Nothing has been merged, production-signed or published. Android and Desktop are unchanged. The P1 battery comparison is still deferred.

## 1. Why 0.1.7

Your Home bezel capture on 0.1.6-dev+debug (12 Dec 2026 09:08) showed the input was fine but the drawing wasn't. All 48 notches arrived and were scrolled in full. While a bezel glide ran, though, the list drew only 7.7 frames a second, 67 px per frame on average.

Three causes, in order of size:
1. **Every notch started and ended its own scroll.** Each start and end recomposed the whole first screen and every visible row, about 110 ms going in and 105 ms coming out (37 such passes, 2.8 s in a 24-s capture).
2. **The scroll steps themselves were heavy in the debug build**, about 52 ms on average.
3. **The glide's shape** put most of each notch into its first frame.

The full analysis is in handover document 37.

## 2. What changed (bezel only)

| Stage | Change | Visible? |
|---|---|---|
| A | One scroll session per turning sequence. The session stays open until the list has settled **and** no notch has come for 400 ms. It scrolls with a finger's priority: a touch takes over at once, and a notch during a fling stops the fling and is scrolled in full | The bezel only |
| B | Only the sky (in its own list item) and the icon clock read "is the list moving"; the first screen and the detail lists don't. They no longer recompose when a scroll starts or stops | No. The sky and icons pause and carry on exactly as before |
| C | Adaptive smoothing, a spring that never bounces or overshoots. Each notch eases in and is answered on the next frame; a turning sequence is one continuous movement; turning back reverses at once. The smoothing is 28 ms for a single notch and a quarter of the gap (up to 55 ms) while turning steadily, from the bezel's own event times | The bezel only |
| D | The input and frame logs in perfcheck builds too (never in release; CI checks each APK). A per-frame glide log. `rbsb-watch-perf` 1.2.0 reports frames per second while gliding | No |

**Unchanged:**
- 136 px per notch, every notch in full, and exactly where the list ends up;
- the ends of the list;
- touch drag and fling;
- visuals, layout, animations, weather data and sync;
- the Android and Desktop apps.

## 3. Automated tests

All runs are on `claude/watch-0.1.7`.

| Run | Commit | Result |
|---|---|---|
| Stage A CI `48869368048` | 99b22e6 | 258/258 (wear 201, sync 57), including **`RotarySessionTest` 5/5**; lint 0 errors |
| Stage B CI `48873959762` | 5d5c505 | 261/261, including **`ScrollStartStopTest` 3/3**; `LifecycleTimersTest` 4/4 (the clock's Boolean form unchanged) |
| Stage C CI `48879549278` | 4f1b8e8 | 265/265, including **`RotaryGlideTest` 10/10** (rewritten), `RotarySessionTest` 5/5, `ScrollStartStopTest` 3/3, `RotaryInputTest` 2/2 |
| Stage D CI `48884727707` | 29ee4f2 | 265/265; lint 0 errors; samples check OK; **`INPUT_LOGS`: debug true, perfcheck true, release false (check OK)**; signing, 64-bit and package checks passed (version code 1000107). Run `48883734136` on 496971f had passed all tests but failed CI's version-code check, which still expected 0.1.6. That was fixed in 29ee4f2 |
| Linux installer `48884727567` | 29ee4f2 | `rbsb-watch-perf` tests **30/30** (3 new for the bezel section); installer scenarios 25/25 ×3; shellcheck clean |
| Delivery build CI `48887557254` | ed0188f | The two delivered APKs, built from one commit (§8) |

**What the new tests prove:**

**`RotarySessionTest`** (Robolectric):
- 6 notches 262 ms apart are **one** session, and the list starts scrolling once;
- single notches 1.1 s apart get one session each;
- a swipe during the hold takes over, and the bezel works again afterwards;
- a notch during a fling stops the fling and is scrolled in full (not lost);
- the top of the list ends the session at once.

**`ScrollStartStopTest`:**
- over 3 bezel sessions and a swipe, the screen is recomposed **0** times;
- for comparison, the 0.1.6 pattern recomposed at least 8 times;
- the icon clock pauses while the list moves and carries on afterwards.

**`RotaryGlideTest`:**
- **A single notch at 60 fps:** it moves on the first frame (16 px), but the first frame isn't the biggest (eases in); no frame moves more than 30 px; half the notch is done within 3 frames; it settles in about 183 ms. At 30 fps no frame moves more than 50 px.
- **No loss:** 200 random runs with frame times of 8–400 ms and gaps of 30–1,100 ms; moved = asked, within 0.5 px.
- **No overshoot:** 100 random one-way runs.
- **Steady turning at 262 ms** is continuous: at most 2 % of frames still. 0.1.6's glide stood still in more.
- **The smoothing follows the speed:** 28 / 50 / under 40 / 28 / 55 ms in the expected cases.
- **Turning back:** the list stops at once and goes up on the next frame.
- **Late frames:** a 300 ms frame catches up.
- **Ends of the list** are reported.
- **Your own 48 notches**, replayed:
  - the list ends exactly where the notches took it;
  - the biggest frame is 60 px at 60 fps and 102 px at 30 fps (0.1.6: 81 and 160);
  - still frames inside steady turning: 4.8 % at 60 fps and 3.4 % at 30 fps (0.1.6 at 60 fps: 21 %).

## 4. Emulator measurements

All on Wear OS 6, 432 px with a rotating bezel, like the SM-R950, using `scripts/emulator/scroll-perf.sh`. Each run measures **before, after, then before again**, to show the emulator stayed steady.

The emulator is an x86 PC with software graphics. It runs the app's frames far faster than the watch, so frames per second while gliding is about 60 in every build there. What it **can** show reliably:
- how many scroll sessions and screen recompositions each notch causes (the watch's main cost);
- the main-thread time per frame;
- the distance per frame;
- touch scrolling before and after.

### Stage by stage, against 0.1.6 (before = 9fc8a97)

| Phase (notch gap) | Measure | 0.1.6 | A | A+B | A+B+C (final) |
|---|---|---|---|---|---|
| Home, steady (~285 ms) | scroll sessions per notch | 1.00 | **0.08** | 0.08 | 0.08 |
| | first-screen recompositions per notch | 2.00 | 0.17 | **0.00** | 0.00 |
| | main-thread ms per frame, p90 | 4.8–7.4 (6 runs) | 3.7 | 3.3–5.0 | 4.5 |
| | distance per frame (px) | 11 | 11 | 11 | **8** (p95 15, max 27) |
| Home, single (~1.2 s) | recompositions per notch | 2.05 | 2.05 | **0.05** | 0.05 |
| | time to settle per notch | 194 ms | 195 ms | 199 ms | **179 ms** |
| Home, fast (~118 ms) | recompositions per notch | 0.20–0.25 | 0.20 | 0.05 | 0.05 |
| Hours screen, steady | sessions per notch | 1.00 | 0.08 | 0.08 | 0.08 |

Runs: 0.1.6 baseline `48869019430`; A `48871452166`; B `48873957954` and `48876850217` (with trace); C `48880596019` (trace); final `48884736679` (trace).

Every phase of every run delivered every notch (delivered = received), moved = asked, hit no boundary and had no crash.

### Touch scrolling before and after (your condition for B)

16 swipes from the top of the first screen, three before/after runs on the final build.

| Run | Build | Main-thread ms p50 / p90 / p99 / max | Frames drawn | Janky (emulator software drawing) | First-screen recompositions |
|---|---|---|---|---|---|
| B `48876850217` | 0.1.6 | 1.2 / 4.8 / 7.5 / 9.9 | 663 | — | 38 |
| | **0.1.7 (A+B)** | 1.2 / 4.9 / 8.0 / 9.6 | 664 | — | **0** |
| C `48880596019` | 0.1.6 | 2.1 / 7.4 / 12.8 / 97.4 | 672 | — | 37 |
| | **0.1.7 (A+B+C)** | 2.1 / 8.0 / 11.7 / 17.9 | 669 | — | **0** |
| Final `48884736679` | 0.1.6 | 1.8 / 6.9 / 10.1 / 12.3 | 701 | 24.96 % | 38 |
| | **0.1.7** | 1.6 / 6.8 / 9.9 / 11.9 | 702 | 24.79 % | **0** |

**Result:** no regression.
- Main-thread time, frames drawn and janky frames are the same in every run.
- The first screen is no longer recomposed when a swipe starts and ends.
- The slowest touch frames in every build were 8–11 ms, all in the composition stage.
- A single long frame turned up in some runs: 89 ms in a 0.1.7 run, and 97 ms and 80 ms in 0.1.6 runs. It didn't repeat in either build, so it's emulator noise.

### Mixed scroll phase and trace

- The mixed scroll phase (swipes followed by quick bezel turns) is unchanged or better in the final run:
  - main-thread time p90 9.4 ms (0.1.6: 9.5 and 9.9) and p99 18.2 ms (20.7 and 21.1);
  - frames over 16 ms: 16 (22 and 23).
- **Trace, main-thread frames:**
  - total time 5,806 ms (0.1.6: 7,220 and 5,832);
  - p90 9.3 ms (14.1 and 8.9);
  - frames over 16 ms: 29 (68 and 30).
- The longest traced frames in every build were the first swipe of the phase and the render thread waiting for the emulator's software GPU.

### Debug against perfcheck, same 0.1.7 source (Stage D, run `48884740838`)

| Measure | 0.1.7 debug | 0.1.7 perfcheck |
|---|---|---|
| Bezel logs present | yes | **yes** (new: 0.1.6 perfcheck had none) |
| Touch, main-thread ms p50 / p90 / p99 | 2.0 / 7.4 / 11.3 | **0.9 / 4.2 / 7.1** |
| Mixed scroll, main-thread ms p90 / p99, frames over 16 ms | 10.6 / 21.4, 30 | **5.8 / 9.8, 1** |
| Bezel steady, main-thread ms p90 | 5.1 | **3.2** |
| Trace: main-thread total | 7,856 ms | **4,957 ms** |
| Memory (PSS) | 79.5 MB | 55.8 MB |

Both builds glide the same way: 7 px per frame, p95 15 px. The optimised build does about half the main-thread work.

One measurement quirk: the Hours-screen check reads "0 times opened" for perfcheck because that screen log is debug-only. The phases themselves ran as normal.

## 5. Shane's notch timings: simulation

Your 48 notches replayed frame by frame (the `RotaryGlideTest` case):

| Model | 60 fps: biggest frame / p95 / still in steady turning | 30 fps: biggest / p95 / still |
|---|---|---|
| 0.1.6 | 81 px / 46 px / 21 % | 160 px / 77 px / 16 % |
| **0.1.7** | **60 px / 29 px / 5 %** | **102 px / 48 px / 3 %** |

**Trade-off of the adaptive smoothing, from simulation:**
- After slow, steady turning (262 ms gaps), the list comes within 20 px of its end about 185 ms after your last notch and is fully settled at about 350 ms. The emulator measured 349–352 ms to fully settled.
- For a single notch it's quicker than 0.1.6: 179–183 ms against 194 ms.
- The cap is one constant, `RotaryGlide.ROTARY_TAU_MAX_MS` = 55. At 45 the list would be within 20 px at about 151 ms, with 7.5 % still frames in your sequence. At 40: about 135 ms and 7.9 %.

## 6. Not tested here (needs your watch)

- **The real frame rate while gliding on the Watch6 Classic.** On 0.1.6 debug it was 7.7 fps.
  - A removes the per-notch scroll starts and ends while turning, and B removes the redraw at the start and end of each single notch.
  - The heavy part of each step that remains (layout, measured in the debug build) is expected to be smaller in perfcheck, which did about half the main-thread work on the emulator. How much smaller can only be measured on the watch.
- **How the smoothing feels:** slow, steady and fast turning, and reversals.
- **The Hourly screen and the other detail lists** on the watch.
- **Touch scrolling on the watch:** it should be unchanged.

**Development targets (agreed as goals, not acceptance):**
- frames per second while gliding at least 3× higher in debug, aiming for 30 or more in perfcheck;
- 0 recompositions per notch in steady turning;
- no frame moving more than about 60 px;
- 0 notches lost;
- touch no worse.

## 7. Known limitations

- **After slow steady turning the list glides on a little longer** (§5). It's tunable with one constant.
- **During the 400 ms after a bezel turn the bezel's scroll stays open.** A programmatic scroll started in that window doesn't run: tapping the sky's warnings chip within 0.4 s of turning the bezel does nothing, and a second tap works. Touch and the bezel themselves always work.
- **The emulator can't show the watch's frame rate** (§4). The watch decides.
- **The perfcheck build now writes the input logs**, about one short line per frame while gliding. The release build never does (checked in CI).
- **Found by reading the code, not reproduced on the watch:** in 0.1.6 the bezel's scroll had a lower priority than a finger. A notch during a fling, or a touch during a glide, could end that screen's bezel handling until the screen was reopened. In 0.1.7 the bezel and touch have the same priority, and `RotarySessionTest` covers both cases.

## 8. Delivered files

Both APKs come from CI run `48887557254` on commit ed0188f. The app source is identical to the measured commits 29ee4f2 and 496971f; only CI and script files changed after those.

| File | Size | SHA-256 | Notes |
|---|---|---|---|
| `rbsb-weather-watch_0.1.7-dev_perfcheck.apk` | 20,600,623 | `b007fdd2b65210007fbe1624fd191752111b6a2c409db14a70240fb4611f73fb` | Release code and settings, test key, version code 1000107, `0.1.7-dev+perfcheck`, with the input logs. Compared with the perfcheck APK measured in run `48884740838`, only one entry differs: `META-INF/version-control-info.textproto`, the commit the build was made from (29ee4f2 there, ed0188f here). All other 207 entries are identical |
| `rbsb-weather-watch_0.1.7-dev_debug.apk` | 25,412,896 | `b2c1eafbe8d72aac02033328b03ef1965c38b449bea118b47d1807abd185b9c0` | Debug, test key, version code 1000107, `0.1.7-dev+debug`. **Byte-identical** to the debug APK measured in run `48884736679` and to the APK the five emulators tested |
| `rbsb-watch-perf` 1.2.0 | | `3811a466c50d96c3c174ee0fae43f67d1fb7582c787bf6b5ff7611deba26f3e0` | The diagnostic utility with the bezel section |

Both APKs: package `io.github.shanebl030glitch.rbsbweather.dev`, signed with the shared test key (certificate SHA-256 `a9618b32…e87c`, the same as 0.1.5 and 0.1.6), ZIP integrity OK, and the sample weather present (development builds).

**Wear OS emulators, run `48887485849` on ed0188f, all 5 passed:**
- Wear OS 4, 432 px;
- Wear OS 5, 480 px with a bezel;
- Wear OS 6, 432 px with a bezel, like the SM-R950;
- Wear OS 6, 438 px;
- the newest image, 498 px.

On every one: screens, Back, sample tap, the on-device Moon and Data Layer tests, and the beta installer, with APK SHA-256 `b2c1eafb…b9c0`. The earlier run `48884727556` had passed every app check but failed the beta-installer step, which still looked for the 0.1.6 file name. That was fixed in ed0188f.

Created By Shane BlackbuRn
