# Session transcript

RBSB-Weather for Galaxy Watch. Created By Shane BlackbuRn

A summary of decisions and work, newest last.

## 27 Nov 2026: planning

- Shane asked for a Galaxy Watch version of RBSB-Weather that keeps the animated weather experience. No coding until a plan was approved.
- Claude inspected the desktop and Android repos. The Android scene code (SceneEngine, SceneDraw, MoonRender) is pure Compose drawing and can be reused on Wear OS.
- Key finding: Wear OS watch faces must use the Watch Face Format (no code), so the live engine runs in the watch app; the watch face plays pre-rendered loops chosen through a complication. *(Superseded 28 Nov 2026: there is no watch face.)*
- Decisions, over four revisions: RBSB-Weather for Android is the only weather source (Wear OS Data Layer); Galaxy Watch6 generation onwards by capability; Watch FE unsupported but not blocked; minSdk 33, targetSdk 36 (fallback 35); WFF version 1 and a separate watch face key *(both superseded 28 Nov 2026)*; matching `.dev` debug suffixes; one synced location; test devices chosen at stage 9.
- Shane approved **Development Plan v1.0** and asked for Stage 0 only.

## 27–28 Nov 2026: Stage 0

- Shane created the public repository `RBSB-Weather-Watch`. Claude made the initial commit on `main` (`ef212e2`, stub README only) and the branch `claude/stage-0-foundation`.
- Signing gate 1 cannot pair emulators on GitHub's runners (pairing needs the Wear OS companion app and a Google sign-in). Shane chose to run the pairing test himself on his PC with Android Studio emulators.
- Built on the branch: the Gradle project and `wear` shell (About screen only), shared debug signing with the `.dev` package, CI (tests, lint, 64-bit, signing and package checks), the Wear OS emulator set, the signing gate 1 kit and checklist, and the docs.
- CI runs found four harness problems, all fixed: a wrong `minSdk` check, Wear OS 6/7 images using the `android-wear-signed` tag, two different AVD folders, and the app sometimes not staying in front on a fresh emulator. One adb authorisation flake passed on re-run. Lint warnings for backup rules and the icon folder were fixed.
- A further harness fix: on the production-signed Wear OS 6/7 images adb could stay unauthorised; adb's key is now created before the emulator boots.
- Two runs hit Maven Central download errors before any emulator started; the five emulator jobs now share one APK build.
- Final results at `6cb6fdc`: all workflows green; 15 of 15 emulator tests passed over three full runs, with no re-runs (Wear OS 4, 5, 6 ×2 and a Wear OS 7 beta image). Pull request #1 opened for Shane's review. The signing gate 1 pairing test is waiting for Shane.
- Results are in TEST_REPORT.md. Neither existing RBSB repository, Android 0.7.2 or the 0.8.0 proposal was touched.

## 28 Nov 2026: scope clarified (plan v1.1)

- Shane clarified that RBSB-Weather for Galaxy Watch is **strictly a standalone weather app**: not a watch face, not a clock, and never a replacement for Samsung's watch face, which stays untouched.
- Plan v1.1 removes the Watch Face Format project, its separate package and signing key, the watch-face animation loops and the watch-face stages (12 stages became 10). Kept: the Data Layer link, the live animated sky, weather screens, forecasts, warnings, Moon, caching and staleness handling.
- The Tile is kept as an optional, strictly weather-related glance card that never replaces or interferes with Samsung's watch face or clock. Complications on Samsung's faces may be considered separately later; they are not in the plan.
- Shane approved plan v1.1. Stage 0 needed documentation changes only (no code referenced a watch face); they were made in one commit on `claude/stage-0-foundation`. Signing gate 1 still needs Shane's PC test.

## 28 Nov 2026: signing gate 1 becomes automatic; watch signing decision

- Shane paused the manual gate 1 test: Android Studio's Wear OS pairing could not find the watch emulator.
- Investigation: Google documents that the Data Layer needs matching package names and signatures, but not how Play services compares signatures when one app has a key-rotation history. Pairing cannot be automated (it needs the companion app and a Google sign-in).
- **Decisions (Shane):** gate 1 becomes an automated signing identity check; **Option A**: the watch app uses the same signing history as Android 0.7.2. Live Data Layer testing moves to gate 2; real Galaxy Watch testing remains required.
- Verified from the published 0.7.2 APK (checksum matched): old test key `a9618b32…` → production key `02f6fc5f…`; old-key flags installed-data and permission only (no rollback, shared UID or auth). The one custom permission 0.7.2 defines is AndroidX's `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
- Built and passed (two runs): the 0.7.2 reference check, a probe kit (phone A → B; watch key B only + extracted public lineage, v3 only, with key A deleted first), and identical signer and history reported by a phone emulator and a Wear OS 6 emulator. CI now refuses any custom permission other than AndroidX's own. The production key was never used.

## 28 Nov 2026: gate 1 compares the app's view with the system's

- Shane noticed the probe app's own report of its signing identity was printed but not checked. He asked for it to be compared automatically, without weakening the existing checks.
- The probe now logs its identity (`PackageManager`) as JSON. On each emulator, CI fails unless the system (`dumpsys`), the app and the APK file (`apksigner`) agree on the current signer and the full history; a final job then requires the phone and watch to match on all of them. A self-test proves the comparison fails on five kinds of disagreement. No existing check was removed.
- Passed in both runs at `c569a89` (one run needed a re-run after a Maven Central 429 before any check ran). The full Stage 0 checks were run again on the documentation commit. Gate 1 = automated signing identity and history verification; gate 2 = live Data Layer on real paired devices (stage 8).

## 28 Nov 2026: Stage 0 merged

- Shane approved Stage 0. PR #1 was merged into `main` (merge commit `cb8e6d7`). All three workflows passed on `main`: Build and test on the merge, and Wear OS emulators and Signing gate 1 run by hand (they only run automatically on work branches and pull requests).

## 28 Nov 2026: Stage 1, sync format v1

- Claude reported the Stage 1 scope from plan v1.1 and six decisions. Shane decided:
  1. Watch-side tests plus an independent Python schema check; Android 0.8.0 stays separate and needs approval.
  2. Moon phase, illumination, tilt and rise/set stay in the snapshot, as the plan specifies.
  3. Hourly wind optional, falling back to the current wind.
  4. fetchedAt first, sequence as tie-breaker; future-date tolerance documented and tested; phone reinstalls handled.
  5. All six settings in v1.
  6. Warnings as the phone shows them after its filters: user limits included, muted ones excluded.
- Built on `claude/stage-1-sync-format`:
  - the `sync` module (no Android dependencies);
  - JSON Schemas and 74 sample files;
  - 49 tests, including a schema-against-code check and a mapping test using test-only copies of the Android 0.7.2 data classes;
  - `scripts/check-samples.py`;
  - `docs/SYNC_FORMAT.md`.
- Reinstalls are handled with a per-install `sourceId`: a reinstalled phone's fresh weather wins on fetchedAt, and a re-send of its cached weather wins because the id changed. The future tolerance is 10 minutes.
- Maven Central is blocked from Claude's workspace, so the Kotlin code was built and tested only in GitHub Actions. All three workflows passed on the first run (`8856fb2`). The Python check was run locally as well.
- Version stays 0.1.0-dev. No screen changes. RBSB-Weather-Android (only read) and WeatherDesk were not touched. No production key; nothing published.

## 28 Nov 2026: Stage 1 review fix, time-zone validation

- Shane's review found that `place.timezone` was documented as an IANA name, but both checkers only checked its characters. He asked for a narrow fix with no format change.
- **Kotlin** now checks it against `java.time.ZoneId`'s available IDs. **Python** checks it against `zoneinfo`, reading only the pinned `tzdata` package, because Debian's system copy omits the old alias names.
- Comparing the two databases showed non-zone and Java-unsupported names on each side. Both now exclude the same list (`sync/contract/timezone-rules.json`), and CI compares the full accepted lists: 591 names each, identical.
- Unknown names are `BAD_VALUE`; wrong characters stay `BAD_FORMAT`. The Python check also now uses full pattern matches, as Kotlin does.
- **Finding for the phone (0.8.0):** Android 0.7.2 stores `auto` for My location, and with MET Norway it reaches `Forecast.timezone`. The phone must send a real zone name; a test documents that `auto` is refused. Nothing in the phone app was changed.
- Build and test passed at `c9d7128`: 60 of 60 tests, time zones match. Version 0.1.0-dev; no Stage 2; nothing published.

## 28 Nov 2026: Stage 2 approved; milestone 1 (design review)

- Shane merged Stage 1 (PR #2, `fd00950`) and approved the Stage 2 scope with conditions:
  1. Moon option C.
  2. Sample data in debug and release builds until Stage 3, clearly labelled, switchable by tap or rotary.
  3. The proposed quality thresholds, adjustable, with measurements recorded for Stage 7.
  4. Forecast icons left for Stage 3.
  5. A 512 px Moon texture with the NASA credit.
  6. Test-only Robolectric, with SDK 36 compatibility verified in CI first.
  7. The sky as the first screen, About on the second page.
- He asked to see the watch design early: a basic sky screen with sample data and emulator screenshots (432, 480 and 498 px) for review before the full effects and animation work.
- Built milestone 1 on `claude/stage-2-animated-sky`: the copied scene code adapted to the Stage 1 snapshot, the sky and About pages, bundled samples, 512 px Moon textures, the emulator screenshots, and unit tests for sample loading, the text over the sky and the snapshot-to-sky conditions (including the Moon, option C).
- Note: the CI emulators capture the full square framebuffer; Galaxy Watch screens are round. The layout keeps content inside the circle, and review images have a circular mask applied afterwards, labelled as such.

## 28 Nov 2026: Stage 2 completed (in review)

- Shane approved the milestone 1 design and asked for five fixes: a bright Sun, rotary switching, confirming the missing Moon, shorter sample names at 432 px, and the lint warnings. Then the animation, quality levels, frame timing and remaining tests.
- **Sun:** the readability shade now sits under the Sun, Moon and clouds.
- **Rotary:** the emulator test used an old command form with no scroll amount. With `--axis SCROLL,3` the app switches samples, and the logs show the event arriving through Compose. An activity fallback was added too.
- **Moon:** confirmed below the horizon at 23:00 in Auckland (13° below, the same as the desktop `moon.py`).
- **Names:** shortened below 230 dp.
- **Lint:** the UseKtx warnings are fixed.
- **Built:** 30 fps animation only while shown; High/Standard/Light levels chosen from measured frame times with the approved thresholds (adjustable); frame windows logged and stored for Stage 7; one cloud sprite set; ported scene, Moon and safe-drawing tests; new tests; Robolectric 4.18.1 render tests on SDK 36.
- **Unexpected problem, reported to Shane before continuing:** Robolectric needs Java 21 for SDK 36. CI now runs the wear unit tests on Java 21; the app is still built for Java 17.
- **Found by a test:** the screen opened with a 0.8-second fade from daytime blue; it now opens on the sample's own sky.
- **Milestone media sent to Shane:** a before/after of the Sun, lightning stills, and 6-second recordings at 432, 480 and 498 px.
- **Results at `0796ed4`:** 132/132 tests, lint 0 errors, 5/5 emulators PASS (rotary included), Signing gate 1 PASS. Version 0.1.0-dev. Android and WeatherDesk untouched; no production key; nothing published.

## 28 Nov 2026: Stage 2 review corrections

- Shane reviewed PR #3 and asked for two corrections before final approval.
- **TEST_REPORT.md:** the Stage 2 results now name the final code commit (`d8911ef`) with its pull-request and push run IDs, and the emulator measurements come from that pull-request run. `40d7bb5` (before the fix) is recorded as also passing. A commit can't contain its own ID, so the report's update is a documentation-only commit after `d8911ef`, checked by the same workflows.
- **SkyStats:** the frame-timing file was documented as keeping the last 500 windows but trimmed only above 600. It now never holds more than 500; the test checks this after every append. SKY.md and the CHANGELOG agree.
- **Results at `d8911ef`:** all six runs passed (132/132 tests, lint 0 errors, 5/5 emulators PASS with rotary, Signing gate 1 PASS).

## 28 Nov 2026: frame-window measurements clarified

- Shane spotted that TEST_REPORT.md said all 82 emulator windows were at High while also recording 3 step-downs, and that SKY.md said the emulators stayed on High.
- **Checked run `46091229456` window by window:**
  - 64 windows are the first 3 seconds after a launch and 18 are 10-second windows.
  - The emulator test restarts the app for every screenshot and recording, so each launch starts at High.
  - All 3 step-downs happened in a first 3-second window; the next window was always a new launch, about 14–15 seconds later.
  - So every window started at High, and no completed window ran at Standard.
- TEST_REPORT.md and SKY.md now say exactly that. The quality-control behaviour is unchanged.
- **For Stage 7:** all three step-downs came in the first seconds after launch, while the app also makes its cloud sprites and Moon picture.

## 28 Nov 2026: Stage 3 approved and started

- Shane approved the final Stage 3 proposal and decisions D1 to D10, then authorised the Stage 3 branch. His conditions:
  - keep the verified Moon, and port its tested changes without merging the verification branch;
  - provide emulator screenshots at each visual milestone, and pause for his review once the main screens work;
  - smooth scrolling and readable layouts on every round size;
  - never present missing or stale weather as current;
  - separate verified results from those awaiting a real watch;
  - version 0.1.0-dev; Android and Desktop untouched; no production signing, publishing or new permissions; no merge without his final approval.
- Claude updated the development plan: Stage 2 merged, Stage 3 in progress.
- Shane added a milestone at the end of Stage 3: a private beta APK (`.dev`, development-signed, sample data clearly labelled), with Linux Mint install and removal steps and a real-watch checklist. Claude added it to the development plan. It is not to be rushed.
- **Work so far** (branch `claude/stage-3-weather-app`):
  - the Moon changes ported, D10 live Moon, the data core, all main screens and detail screens, and the no-data screens;
  - the emulator tests now screenshot every screen and state on all five emulators and check round-screen fit, taps, bezel, touch scrolling, back, animation and the on-device Moon.
- **Problems the emulator runs found, and their fixes:**
  - The sky filled only two thirds of the screen. Fixed.
  - Words over the sky collided with the time on 432 px. They now sit in three bands sized from the screen.
  - An API 34 call would have crashed the Moon screen on Wear OS 4. Lint caught it, and it's fixed.
  - Open screens kept the data they were first drawn with, so new data or a new sample never appeared. Fixed.
  - The first Back-button press did nothing on Wear OS 4. Fixed. The first fix overrode an Activity method whose parent call lint marks as restricted (RestrictedApi), so the build check failed although all tests passed; a second attempt inside the Compose screen passed lint but left a blank screen after Back on both Wear OS 6 emulators (screenshot and recording checked). The Back button is now taken on the window callback, the same point as the first fix but without the restricted call, with a unit test.
  - Three test mistakes were corrected: the bezel was turned the wrong way, slow injected swipes didn't count as a swipe, and the scroll-away check counted the forecast icons' own animation. Created By Shane BlackbuRn

## 28 Nov 2026: milestone screenshots checked before review

- All workflows passed on `5f7e019` (179 tests; lint 0 errors; all five emulators PASS; signing gate 1 passed).
- Before sending the screenshots, Claude checked them and found a defect the tests had missed: on 432 px the "No update since Sat 10:00" chip wrapped onto two lines and "10:00" ran into the place name.
  - The round-screen check only tested the circle's edge, and a failed fit was printed but did not fail the run. Both are fixed: overlapping text now fails the run.
  - The chip now stays on one line, gives only the day when the data is from an earlier day (the age line still gives the hours), and shrinks its text slightly for the longest 12-hour labels.
  - New tests: every sample, both clock formats and every age band stay at 24 characters or fewer. The emulators now also screenshot the 12-hour labels.
  - On its first run the new overlap check flagged the warnings chip on four emulators. The screenshots show a clear gap: uiautomator reports the chip's enlarged 48 dp touch area, not the drawn label. Tappable elements are now left out of the overlap test (they are still checked against the round edge and reviewed by eye). The old-data chips all fitted on one line, including the 12-hour labels.
- All workflows passed on `b715be0`: 180 tests, lint 0 errors, all five emulators PASS (80 of 80 round-fit checks OK, Back and swipe-right on all five, bezel on both 480 px images, on-device Moon test), signing gate 1 passed.
- **Paused for Shane's visual review** as he asked: the screenshots from that run (all screens and data states on all five emulators, plus recordings) were sent as a review page. The phone link (Data Layer listener) and the rest of Stage 3 wait for his review.

## 30 Nov – 2 Dec 2026: the Sun and Moon correction

**Shane (30 Nov):** the Sun and Moon looked astronomically wrong on his phone and widget, and both rose on the left. He asked for an investigation across all four products before any change, and for the Watch work to pause meanwhile.

**Found:**
- **Root cause:** the fixed rise-left arc, shared by every product: a mirror image south of the equator, with the Sun and Moon never placed relative to each other.
- **Also found on the watch:** the sample skies showed no Sun or Moon (the scene ran on the real clock while a sample's sky is for its own moment).

**Shane (2 Dec):** approved the correction:
- the true-sky Moon and the whole horizon;
- Android, then Watch, then Desktop;
- the phone link continuing in parallel;
- the corrected sky in the private beta;
- the astronomy kept separate from the phone link, so each can be reviewed on its own.

**Done on `claude/stage-3-astro` (from `97af52d`):**
- copied Android 0.7.3's sky code and fitted it to the round screen;
- fixed the sample clock;
- tests, documentation (`docs/SKY_PROJECTION.md`, `SKY.md`, user guide).

**Wrap fix (2 Dec):** reviewing the first round sky pictures found a faint copy of the Sun's glow at the far edge for an Auckland December sunrise (65° from the seam). The copy was tested against the glow's width; it is now drawn only while the disc overlaps the seam and fades in. Ported from Android commit 88f4ddd, with its test (`noCopyAtTheFarSideWhileTheDiscIsClearOfTheSeam`).

## 2 Dec 2026: Stage 3 continues: the phone link

**Shane (29 Nov):** approved the visual milestone ("They look amazing, and I'm very happy with the Moon and the overall visual design") and authorised the rest of Stage 3, then the private beta APK with Linux Mint instructions.

**Shane (30 Nov – 2 Dec):** paused for the Sun and Moon investigation; then approved the correction.
- The phone link continues in parallel, kept separate from the sky correction (`claude/stage-3-astro`) so each can be reviewed and tested on its own.

**Done on `claude/stage-3-weather-app`:**
- the phone link as the approved proposal described:
  - the listener, Inbox, PhoneLink, refresh limit and capabilities;
  - the start-up read and "Try again";
- the manifest safeguards in CI;
- unit tests and the emulator Data Layer test;
- `docs/DATA_LAYER.md`.

**Phone link checks (2 Dec):** first CI run: one unit test expected the wrong rejection reason for `bad-timezone` (the shared contract says `BAD_FORMAT`); fixed in the test. On all five emulators the real Data Layer delivered to the listener service about 100 ms after writing, and the start-up read found the stored item. The on-device test then failed on its own fixture (a snapshot sent before it was fetched, which the encoder correctly refuses); fixed in the test.

## 2 Dec 2026: the private beta branch

**Shane (2 Dec, 16:14):** continue. Before the beta:
- finish the Android stability investigation;
- send short screen recordings;
- combine the Watch sky correction and the phone link on a separate beta branch, and run the complete tests and CI on it;
- confirm the Moon texture, movement, cloud drift and playback;
- then the development-signed beta APK with its SHA-256 checksum, beginner Linux Mint instructions and a real-watch checklist.

He doesn't want to uninstall Android 0.7.2 or risk his settings and places. The watch beta stays testable with clearly labelled sample data. No merges, public releases or production signing without his approval.

**Done:** `claude/stage-3-beta` made from `claude/stage-3-weather-app` (1614fca) with `claude/stage-3-astro` (106feaf) merged in. The only conflict was this transcript (both sections kept). Neither branch is merged into main.

**Beta installer and guides:** added `docs/BETA_INSTALL.md`, `docs/REAL_WATCH_CHECKLIST.md` and `scripts/beta/install-watch-beta.sh`.

The script was tested locally against a simulated adb:
- a phone only: refused, nothing installed;
- a phone and a watch: installed on the watch only;
- update, then uninstall;
- an unauthorised watch;
- a wrong checksum: nothing installed;
- an adb older than version 30;
- two watches.

The emulator workflow now runs the script against each emulator's real adb.

**Time-lapse for review (2 Dec):** a new test draws the round sky every 15 minutes over a whole day: Auckland on 2 Dec, and Tromsø on 21 Jun with the midnight Sun. It uses the real scene code with the NASA Moon, partly cloudy with a south-west wind. The frames go into the CI log so they can be joined into short videos for Shane. The test fails if the Sun jumps between frames, apart from Tromsø's one crossing behind the viewer.

Created By Shane BlackbuRn



## 4 Dec 2026: Stage 3 resumed, the Linux Mint installer first

Desktop 2.5.2 and Android 0.7.3 are released. Shane resumed the Watch and approved this order:
1. a free graphical Linux Mint installer, proven by installing the existing beta on his watch before Stage 3 is merged;
2. test phone-delivered updates on his real watch (the watch install-updates permission approved for testing only, with signature and checksum checks);
3. complete Stage 3 and prepare the PR;
4. the Android 0.8.0 phone-to-watch sync proposal;
5. Stage 4 (always-on display, battery) before the first official Watch release;
6. Stage 5 (Tile) after it.

His devices: Galaxy Watch6 Classic 43 mm (SM-R950), Galaxy A22, Linux Mint. The installer must be "as simple and user-friendly as possible, with clear instructions, automatic connection checks and useful error messages". No Google Play fees, production signing, merges or releases without his approval.

**Done:** the installer on `claude/watch-installer` (from `claude/stage-3-beta`).
- Linux Mint 22's adb can't find watches by itself (no mDNS), so the installer uses Avahi.
- Testing the real windows found that zenity 4 ignores Enter in radio lists and forms; the menu became a plain list and the address and code became separate boxes. Typing just the port is accepted.
- The pairing code is masked in the log.
- 21 scenarios, the real-window walkthrough, and a CI workflow with real adb on Wear OS 4 and 6 emulators.
- Honest limit: wireless pairing needs his real watch.

Created By Shane BlackbuRn

## 4 Dec 2026 (evening): the first real-watch install

17:50 Shane reported the installer failing: `adb connect` "failed to connect" and `adb pair` "Failed: Unable to start pairing client", with Wi-Fi, Developer mode, ADB debugging and Wireless debugging on, and Bluetooth tried off. He asked for the underlying cause and a diagnostic, not a repackage.

Found: in Mint 22's adb that pairing message means no network connection could be made to the port (reproduced here). Samsung's guide also requires "Turn off automatic Wi-Fi", which the installer's steps had left out. Wrote `rbsb-watch-diagnose`, a layer-by-layer connection diagnostic.

18:00 Shane installed it successfully: **Check the connection to the watch**, followed the windows, then **Install or update RBSB-Weather Watch**. RBSB-Weather runs on his Galaxy Watch6 Classic (SM-R950). He asked for the procedure to be documented, whether the check should run automatically before installing, and the real-watch checklist. Stage 3 merge and Android 0.8.0 stay on hold until his testing and approval.

Created By Shane BlackbuRn

## 4 Dec 2026 (18:08): plan approved, Phase A

Shane approved Phases A to D with conditions:
- Phase A: installer 1.0.1 with 1.0.0 kept as fallback; correct the emulator size after checking the SM-R950's specification; the remaining checklist with clear instructions and expected results.
- Phase B: update feasibility with mandatory checksum, package, version and signing-key checks, user confirmation, data kept; a local install doesn't prove phone delivery; Linux Mint stays the free fallback.
- Phase C: PR and report, no merge without approval.
- Phase D: Android `.dev` build with the test key, beside the untouched production 0.7.3; background refresh 30/60/120 min (default 60); keep the 45-minute ageing indicator; outdated warning at 3 h, clear warning at 12 h; manual refresh on both with rate limiting; send the latest weather when the watch reconnects.

**Phase A done:** installer 1.0.1 (connect first, Install now after Check, Diagnose in the menu and the .deb), 24 scenarios, the real-window walkthrough, upgrade and fallback tested; SM-R950 confirmed as 432 × 432 px and the emulators corrected; checklist rewritten.

Created By Shane BlackbuRn

## 4 Dec 2026 (18:49): installer 1.0.1 on the real watch

Shane installed installer 1.0.1 and reported "That worked perfectly" on his Galaxy Watch6 Classic (SM-R950). The rest of the real-watch checklist (sections 2–7) is still to do.

Created By Shane BlackbuRn

## 4 Dec 2026 (21:14): Phase B confirmed; Phase C prepared

Shane confirmed Phase B on his watch: permission allowed through the watch's settings (no --allow needed), bad checksum and other key refused, the good file passed all five checks, Android's own confirmation, update 0.1.1 → 0.1.2 succeeded, data marker M-92f8e2ec kept, same version refused. The cancel step wasn't done on the real watch; recorded as such (on `claude/update-feasibility`).

Phase C: version raised to 0.1.3-dev (his watch now has 0.1.2-dev), `docs/STAGE3_REVIEW.md` written, the full emulator suite run on the final commit, and the pull request opened for his review. His priority now is Android 0.8.0 and live weather on the watch. No merge, production signing or publishing without his approval.

Created By Shane BlackbuRn

## 5 Dec 2026 (12:10): live weather on the real watch; scrolling and sunrise

Shane installed Android 0.8.0-dev on his Galaxy A22 and watch 0.1.3-dev on his SM-R950: **live weather synchronisation works.** His feedback:
1. The watch shows 7 days, not 10: he is happy with 7; documents and test requirements changed to match.
2. Sunrise and sunset weren't anywhere on the watch's first screen: added to the Now section.
3. Scrolling lagged noticeably: investigate the sky during scrolling, frame timing, CPU and memory, recomposition, the Moon, touch and bezel; optimise without changing the approved design, the NASA Moon or the astronomy.
PR #4 stays unmerged until he has tested the improvements; no merging, production signing or publishing without his approval.

**Found:** each animated weather icon ran its own every-frame loop, so the first screen redrew about 28 times a second at rest (31% CPU on the emulator); the sky was redrawn in full on every scroll frame; the edge fade redrew the whole list off screen every frame; bezel turns queued up as separate animations. **Fixed** without changing the look: one shared icon clock, sky and icons hold still while scrolling, own layers for the sky and icons, the edge fade drawn as black over the edges, the bezel glides to one target. **Measured** on the same emulator: at rest 280 → 3 frames in 10 s and 31% → 1.9% CPU; memory 77 → 72 MB; while scrolling, the emulator's own software graphics dominate (about 250 of 260 slow frames), so the real watch decides. The Moon was already drawn off the main thread and cached; composition work while scrolling was small (15 to 24 slow frames on the app's thread).

Created By Shane BlackbuRn

## 5 Dec 2026 (13:13 and 13:17): 0.1.4-dev on the real watch; measure, don't guess

Shane: the bezel still lags and scrolls only on every second notch; swiping is better than 0.1.3-dev but still slightly choppy. He wants both to feel like Samsung's own Weather app, the cause measured on his watch (he offered to run ADB diagnostics from Linux Mint), and no more speculative changes. PR #4 stays unmerged until he is satisfied; no merging, production signing or publishing without his approval.

Done: the diagnostic `rbsb-watch-perf` (bezel test; per-frame stage timings; system trace; GC; CPU and memory; Samsung Weather for comparison), a profileable non-debug "perfcheck" build to test whether the debug build itself is part of the lag, and a trace analysis, all checked on a Wear OS 6 emulator. First emulator finding: every bezel event came through the activity fallback, not the focused list. Next: Shane's measurements, then targeted changes.

Created By Shane BlackbuRn

## 5 Dec 2026 (14:20): first real-watch measurements

Shane ran the bezel test and the debug scrolling test on his SM-R950.

**Bezel:** one hardware device (`detent_bezel`) sends two event kinds: `REL_HWHEEL` ±3 (97 events) and `REL_WHEEL` ±1 (20). The app received exactly 20 events (136 px each), all through the activity fallback and none through the list. So the app hears only one of the two kinds. Which kind arrives on each notch needs the timestamps.

**Scrolling (debug build):** Android counted 48% janky frames; median frame 30 ms, p90 85 ms. There are two bottlenecks:
- GPU: per frame 6, 17 and 25 ms at p50, p90 and p95; the biggest stage in 511 frames;
- the app's main thread: 389 slow frames, start delay p90 30 ms, composition p99 88 ms, 726 frames with high input latency.

Garbage collection is ruled out (4 collections, 17 ms in total). The diagnostic's 69 Hz frame budget was wrong: the watch runs at 60 Hz.

Done: diagnostic 1.0.1, with a bezel timeline, the budget from the display rate, a `summary <folder>` re-run and an `inputinfo` mode. Perfetto's trace processor can't be downloaded in Claude's workspace, so Shane runs the trace analysis on his own computer and sends only the text, and the trace stays with him. Next: the summary re-run on his bezel folder, `inputinfo`, the local trace analysis, then the Samsung and perfcheck runs. No app changes until the evidence points at the cause.

Created By Shane BlackbuRn

## 5 Dec 2026 (14:47 and 14:54): the bezel events all arrive

The re-read of Shane's first bezel test and a new test with 1.0.1, logged on one clock, agree. Each slow click is one turn, 1.1 to 1.3 s apart, and sends exactly one `REL_WHEEL`, and every one reached the app. That was 45 of 45 in the new test, each a 136 px request through the activity fallback. `REL_HWHEEL` is a separate fine-grained stream (12, 15, 18 per click) that Android's standard bezel handling doesn't pass on. So nothing is lost before the app. Whether every request moves the list was not yet measured: the app logged arrivals, not movement.

Done: debug-build logging of each glide (asked, moved, frames, time) and per-click columns in the bezel summary. Next: Shane installs the diagnostic debug build, repeats the slow-click test and counts the clicks that visibly moved the list.

Created By Shane BlackbuRn

## 6 Dec 2026, 16:45: watch sky freezing (W3), 0.1.5-dev

Shane: the animations pause, freeze or stutter; find the root cause, fix it without lowering quality or frame rate, test across sizes and Wear OS versions, report before/after.

Found in the code: the frame loop awaited the frame-timing file write at the end of every 10-second window (append, full read-back, rewrite when full). Fixed by writing on a background thread and making the append cheap; added `SKY STALL` logging with context; added the `skyidle.yml` before/after measurement. Other candidates checked: weather updates (the scene only rebuilds when the weather kind or intensity changes; darkness follows the kind, not the clock), the Moon picture (made in the background every few minutes while the Moon shows; logged at any stall), scrolling (the sky pauses by design while the list scrolls), wake (the loop restarts with a fresh frame clock).

Created By Shane BlackbuRn

## 9 Dec 2026, 12:17: Stages 1–3 approved (A38); Stage 1 built

Shane approved the Stage 1–3 plan (document 34) with requirements:
- settings always restored;
- no visual or functional change;
- bezel lag measured separately from glide duration;
- equivalent battery conditions;
- each sub-stage tested and documented;
- targets proven by evidence.

There's no deadline; quality comes first.

Stage 1: Installer 1.0.2 (launcher launch) and `rbsb-watch-perf` 1.1 (restored settings, counts, ZIP + SHA, session and battery modes), with tests.

Created By Shane BlackbuRn

## 9 Dec 2026: Stage 1 CI result; Stage 2a and 2b (0.1.6-dev)

Stage 1 passed CI (run 48186944008). On both real-adb emulators (Wear OS 4 and 6), the installer's launch followed by 3 reopenings left 1 copy. The old plain request with 0.1.5 still gave 4, as on Shane's watch. Handover v1.15 records A38 and Stage 1 (document 35).

Stage 2a (instrumentation):
- trace sections for the sky layers, builders, sections, rows and glides;
- a glide log that keeps total time, time after the last event, and first movement apart;
- the stale `SKY STALL` weather fixed;
- lifecycle and timer logs.

Stage 2b (lifecycle):
- `singleTop` with `onNewIntent`;
- the screen clock and icon clock only while the app is in front, and the icon clock only while icons are visible.

The version is now 0.1.6-dev. No visual change. CI and emulator results are to be recorded in document 35 before Stage 2c.

Created By Shane BlackbuRn

## 9 Dec 2026: Stage 2a/2b results; Stage 2c (builders off the main thread)

Stage 2a and 2b passed:
- CI: 212/212 unit tests, lint;
- 5 emulators;
- real-adb on Wear OS 4 and 6: 1 copy even after the old plain request (0.1.5: 4);
- idle sky against 0.1.5 on 3 emulators: 30 fps, no stalls; the icon clock's timer thread is gone from the busiest threads; total wake-ups down 19–23 % on Wear OS 4 and 2–6 % on Wear OS 6.

Found and fixed: the beta install script still named the 0.1.4-dev APK. Recorded in handover v1.16, document 35 §2.1.

Stage 2c:
- `HomeModel` and `rememberBackgroundBuild`: the first screen's and the detail screens' content is built off the main thread after the first frame, at the same moments as before;
- the 15-s clock no longer recomposes the app;
- `HomeModelTest` proves the content equals 0.1.5's at every tick over six hours.

Nothing visible changes, so the user guide needs no update for this sub-stage.

Created By Shane BlackbuRn

## 9 Dec 2026: Stage 2c results; Stage 2d (one list item per row)

Stage 2c passed:
- CI: 218/218, including `HomeModelTest`, whose content equals 0.1.5 at every tick over 6 hours;
- 5 emulators and real adb;
- idle sky: 8 first-screen builds per 2 minutes, all off the main thread; recompositions 4 per 2 minutes, down from 8.

Recorded in handover v1.17, document 35 §2.2.

Stage 2d:
- each Home row is its own list item, with keys and content types;
- a pixel test against 0.1.5's section code for 7 samples;
- the Hours screen has stable keys.

One visible difference is flagged for Shane: the scroll indicator now counts rows. Nothing else on screen changes, so the user guide needs no update.

Created By Shane BlackbuRn

## 9 Dec 2026: Stage 2d results; Stage 2e (bezel)

Stage 2d passed:
- CI: 228/228, including a pixel test equal to 0.1.5's sections in 7 cases, with a control;
- on-device screenshots identical apart from animation phase and the clock;
- emulator scrolling: fewer long main-thread frames, though the emulator can't show the watch's gain.

A flaky first version of the picture test was caught and fixed in the test. Recorded in handover v1.18, document 35 §2.3, with the scroll indicator difference flagged for Shane.

Stage 2e:
- a time-based glide (`RotaryGlide`) with the same feel at 60 Hz;
- the scroll applied inside the frame;
- one bezel path on every screen;
- fallback events routed to the visible list only;
- a boundary log.

Nothing visible changes except how the detail lists respond to the bezel, which now matches the first screen. The user guide needs no update.

Created By Shane BlackbuRn

## 9 Dec 2026: Stage 2e results; Stage 2f (sky drawing)

Stage 2e passed:
- CI: 236/236;
- emulator: 20 of 20 clicks received in every phase; the same glide feel as 0.1.5 at 60 Hz; the list settles about 200 ms after the last click.

The main-thread 90th percentile rose while scrolling (long frames fell); it's flagged for 2h. The installer's GUI test failed once on timing and passed on re-run. My attempt to make it wait for windows was less reliable locally, so the original stays. Recorded in handover v1.19, document 35 §2.4.

Stage 2f:
- measurement tools committed first, on their own (30b2aa9);
- then rain drawn in one call per band, a rectangle clip, and a cached shade brush;
- a frame-by-frame pixel test against 0.1.5's drawing (10 weathers × 3 sizes × 300 frames).

No visible change.

Created By Shane BlackbuRn

## 9 Dec 2026: Stage 2f results; Stage 2g (quality controller)

Stage 2f passed:
- CI: 247/247, including the frame-by-frame parity test (10 weathers × 3 sizes × 300 frames, all equal);
- device stills identical for rain and thunder.

The still-picture tool needed its clock held at the hour (fixed). Drawing time on the emulator is inconclusive; the watch decides. Recorded in handover v1.20, document 35 §2.5.

Stage 2g:
- the controller uses the frame's drawing time, and lateness alone no longer lowers the detail;
- level changes fade the clouds and adjust rain and snow gradually instead of restarting the sky;
- two new log columns.

Created By Shane BlackbuRn

## 9 Dec 2026: Stage 2h tools (debug vs perfcheck)

The perfcheck build gets the samples and test options so it can be measured on emulators. Release builds are checked in CI to contain no samples. The perf and sky workflows compare debug and perfcheck from the same source, and a trace summary was added. One SkyStats test was added for the `.old` file.

Created By Shane BlackbuRn

## 9 Dec 2026: Stage 2h results; Stage 3 consolidation

The perfcheck build of the same source does about 2.4× less main-thread work per row and about 40 % less in total while scrolling. Drawing is identical. A second sky run showed 2g still changes level on the 498 px emulator, without the dips; recorded as a correction in handover v1.22.

`docs/TEST_REPORT_0.1.6-dev.md` added. Both APKs (debug and perfcheck) are built and verified from one commit for Shane's review. No physical installation, merge or signing.

Created By Shane BlackbuRn

## 12 Dec 2026: 0.1.6-dev on the watch; bezel analysis; 0.1.7-dev (A39)

**08:51, Shane's physical test of 0.1.6-dev.**
- Touch scrolling is much smoother, and the look is excellent.
- The rotating bezel still jumps notch by notch, especially when turned slowly.
- He asked for the cause to be found (not a longer animation) and for findings before any change.

**09:05, proposal.** Analysis of the glide code and a frame-by-frame simulation (handover 37).

**09:14, his Home bezel capture on 0.1.6-dev+debug** (SM-R950, 15 files, ZIP SHA-256 `e83b082b…532a9`). Analysed with Perfetto's trace processor:
- all 48 notches arrived and were scrolled in full;
- **7.7 frames a second while gliding** (63 frames in 8.6 s of glides, 109 ms of main-thread time per frame, against 11 ms between glides);
- each notch was its own scroll, and each start and end recomposed the first screen (37 passes of about 75 ms, 2.8 s in all);
- steps averaged 52 ms of layout in the debug build;
- notch gaps: median 262 ms (18 single, 20 steady, 7 fast);
- delay from the bezel to the app: median 20 ms, maximum 242 ms.

Final recommendation A–D (handover 37).

**09:25, approval A39 of A–D.**
- B only on the strict condition that touch scrolling is preserved, measured before and after.
- Methodical stages, each tested and documented before the next.
- Frame rate and pacing first, no disguising.
- P1 battery deferred.
- No merge, publication or production signing; Android and Desktop unchanged.

**Development** (branch `claude/watch-0.1.7` from 0.1.6-dev 9fc8a97). Measurements were extended first: touch on its own, a steady bezel phase, sessions and recompositions per notch, and per-phase frame times and notch gaps. Each stage was then committed, tested in CI and measured on the emulator against 0.1.6 before the next:
- **A, one session per turning sequence** (99b22e6): steady turning went from 1.00 to 0.08 sessions per notch and from 2.00 to 0.17 recompositions; touch unchanged.
- **B, cheap start and stop** (5d5c505): single notches went from 2.05 to 0.05 recompositions; 16 touch swipes from 38–39 to 0–1. Touch timing unchanged; one long frame in one run was traced and checked across runs (emulator noise; it appeared in the 0.1.6 builds too).
- **C, adaptive smoothing** (4f1b8e8): your own 48 notches give a biggest frame of 81 → 60 px and still frames in steady turning of 21 % → 5 %.
- **D, perfcheck measurements** (496971f): `INPUT_LOGS` flag, the per-frame log and `rbsb-watch-perf` 1.2.0. Version 0.1.7-dev (1_000_107).

CI fixes: the version code check, the beta script's APK name, and the workflows on this branch. Final: CI 265/265, installer tests 30/30, emulator measurements against 0.1.6 and debug against perfcheck. Report: `docs/TEST_REPORT_0.1.7-dev.md`.

**Not installed on the watch.** Not merged, not production-signed.

## 12 Dec 2026 (evening) · 0.1.7-dev physical validation and acceptance

**20:00, Shane.** He installed and tested 0.1.7-dev Perfcheck on his Watch6 Classic.
- Verdict: **"Excellent. Working perfectly."**
- No further changes to the bezel behaviour.
- Capture: `20261212-195453-home-bezel.zip`, SHA-256 `b6aaa413…37fe`, 15 files, integrity OK.
- His instructions:
  - analyse it;
  - document the improvements and the target exceptions, including the 70 px maximum;
  - acknowledge the limits of comparing Debug with Perfcheck;
  - record his acceptance;
  - keep 0.1.7-dev as the working baseline;
  - update the report, registers and handover.
- Unchanged: P1 battery deferred; Android and Desktop unchanged; no code changes, merge, publishing or production signing without his explicit approval; no optimising just to meet numbers.

**Analysis** (documentation only; no code changed):
- **Coverage:** the capture covers the first screen, Hourly and Moon. The trace ends at 19:55:28.8.
- **Frame rate:**
  - the app logged 55.8 glide frames a second;
  - in the trace, 55.2 frames a second reached the screen;
  - presentation interval median 17.5 ms, 15 % at 33 ms.
- **Largest frames:** 2 of 912 frames moved more than 60 px (62.6 and 69.9 px), both 33 ms frames in quick turning. On-time frames moved at most 35.7 px.
- **Redraws:** one first-screen redraw during bezel use. The others were launch and screen changes.
- **Worst delay:** the 418 ms was in Android's input path before dispatch; the app handled each notch within about 8 ms of receiving it.
- **GPU:** the sky's drawing is the GPU-bound stage, median 20.3 ms. Frames are pipelined ("Buffer Stuffing"), so they reach the screen without drops.
- **Comparison limits:** the debug-vs-perfcheck limits are recorded in the test report §9.5.
- **Records:** A42 recorded; W2 closed for development; W3 unchanged.

## 12 Dec 2026 (night) · 0.1.8-dev: the Weather Tile

**20:08, Shane (A43):**
- the next stages: the Tile, then 1.0.0-rc1 and 1.0.0;
- mock-ups, technical proposal and validation plan first;
- release readiness review.

Delivered at about 20:30:
- handover `40` (Tile proposal, mock-ups);
- handover `41` (release blockers B1 Android 0.8.x production and B2 watch signing, fixes F1/F2, decisions D1–D7).

**20:29, Shane (A44).**
- **Tile:** T1–T6 approved. Also verify:
  - warnings expire without a sync;
  - midnight, time zone and daylight saving;
  - repeated taps never duplicate the app;
  - app performance unchanged;
  - the Tile's CPU, memory and resource costs measured.

  Any significant visual deviation from the mock-ups needs his approval.
- **Release:**
  - D1: Stage 4 moves to 1.1;
  - D2: W3 to be assessed physically;
  - D3: W1 closed;
  - D4: battery stays deferred;
  - D5: README screenshots from his watch;
  - D6: one final release PR (merge needs approval);
  - D7: investigate keeping production signing local, recommendation first.
- **Also approved:** a git tag for the 0.1.7-dev rollback point.
- **Unchanged:** Android production is a separate approval; production hardening later; no merge, signing or publishing.

**Rollback tag:** created locally. Pushing it was refused by this session's GitHub access (git push HTTP 403; API "write access not permitted"). The commands are in the test report §8, for Shane to run. Branch `claude/watch-0.1.7` stays frozen at 33c6f8b.

**Development** on `claude/watch-0.1.8` from 33c6f8b:
- **Built:** TileContent (frames and timeline, reusing the app's rules), TileLayout, TileIcons, WeatherTileService, the phone-link refresh hook, the manifest, `TILE_LOGS`, and version 0.1.8-dev.
- **Found and fixed on the emulators:**
  - an unset timeline end time read as "already over", so single-frame Tiles kept the previous weather;
  - hour labels running together in a cached Tile at font 1.3×; text now ellipsises, and above 1.15× there are 3 columns and no high/low line;
  - narrow screens get a smaller temperature;
  - the timeline was reduced to 6 h after measuring its cost;
  - the tile-picker preview is now the real render.
- **Validation:**
  - CI 290/290;
  - the real Tile on 5 emulators: every state, warnings expiring and data ageing by themselves (0 requests to the app), 6 taps → 1 copy, font 1.3×, cost;
  - the delivered perfcheck APK itself checked on the 432 px emulator;
  - scrolling and sky unchanged against 0.1.7 (same debug APK as accepted).
- **Reported honestly:**
  - the APK is +3.2 MB (ProtoLayout library);
  - memory PSS varied between runs, with code +3.5 MB;
  - Wear OS 5's emulator stops serving refreshes after many in quick succession;
  - perfcheck APKs aren't byte-identical across CI runs (debug are).
- **Not merged, not production-signed, not installed on the watch.** Physical acceptance is Shane's.

## 13 Dec 2026 · 0.1.8-dev physical validation

**09:48, Shane.** He installed 0.1.8-dev Perfcheck over 0.1.7-dev on his Watch6 Classic. He reported:
- the Tile looks amazing, updates automatically, and the hourly rollover is in sync;
- taps open the app correctly;
- bezel and touch are smooth, animations excellent, no freezing;
- battery experience very positive;
- no visual changes required.

He sent a capture (`a26f1c8e…7a12`, verified) and photographs of the Tile at 07:35 and 09:30, and asked for: analysis against 0.1.7 allowing for the workload; investigation of the 120 px frame and the 21 ms median delay; input, GC and frame evidence; Tile activity; W3; battery recorded separately; observed versus measured; and a baseline recommendation. No code changes, merge, signing or publishing; Android and Desktop untouched.

**Analysis (documentation only):**
- **Workload:** about twice as fast as the 0.1.7 capture (median gap 111 ms against 231 ms; 31 fast notches against 11), first screen only.
- **Frames:** glide 54.6 fps; 56.6/s presented.
- **Notches:** 64/64, asked = moved.
- **The 120 px frame:** a held 33 ms frame at 2.8 px/ms; on-time frames peaked at 65.9 px.
- **Median delay:** notches arriving mid-glide wait for the frame (median 20 ms); at rest 1 ms.
- **GC:** longest pause 14.4 ms.
- **Memory:** not comparable (8.4 MB swapped).
- **Tile:** no refresh during the capture.
- **Recommendations:** close W3 on Shane's observation; accept 0.1.8-dev as the production development baseline.

## 13 Dec 2026, 10:12 · 0.1.8-dev accepted; production plan requested

**Shane (A46) approved:**
- 0.1.8-dev as the final production development baseline;
- closing W3;
- the documented bezel exceptions;
- 0.1.7-dev as the previous rollback point;
- P1 deferred;
- the +3.2 MB APK; R8 deferred;
- preserving visuals, scrolling and animations;
- D7 option A in principle.

**He asked for a production release implementation plan** covering signing, Android 0.8.x, diagnostics removal, reproducibility, release-candidate versioning, production physical validation, Wear OS 4/5 compatibility, rollback, documentation and packaging, and the `rbsb-watch-perf` GC fix, with every approval gate and the order of work. Nothing to be implemented, merged, signed or published before approval; Android and Desktop unchanged.

**Delivered:** `PRODUCTION_RELEASE_PLAN_1.0.0.md` (handover `45`): 10 steps, gates G1–G11, and the new decision D8 (where the signed watch APK goes).

## 13 Dec 2026, 10:27–10:34 · G1

**10:27, Shane:** an approval message for G1. **10:33:** "stop and ignore my last response". Work had not changed anything yet: a local branch with no changes was deleted (never pushed) and the task list cleared.

**10:34, Shane (A47):** approved G1, with requirements.
- **Authorised:**
  - `rbsb-watch-perf` 1.2.1 (GC reporting, swapped memory, Tile requests);
  - the reproducibility investigation on GitHub;
  - release hardening on `claude/watch-1.0`;
  - release-candidate versioning;
  - the Wear OS 4/5 emulator investigation at realistic sync intervals.
- **D8 (a):** he attaches the signed files to draft watch releases himself; no access token.
- **Mandatory safeguards for later stages:**
  1. the unsigned build and test job separate from the protected signing job, with no access to signing secrets;
  2. the signing job verifies the approved commit and the unsigned APK's digest, and runs no watch build scripts;
  3. physically validate the exact signed 1.0.0 APK before publishing;
  4. verify Android rollback data and settings compatibility;
  5. confirm the exact exported manifest components, including the launcher;
  6. Android signing approval gates ordered before any signing run;
  7. report unresolved reproducibility differences before asking for release approval;
  8. Wear OS 4/5 claims limited to the evidence.
- **Preserve** the 0.1.8-dev baseline and the 0.1.7-dev rollback point; no visual, scrolling or animation changes.
- **Android and Desktop untouched;** nothing past G1 before his review at G2. Complete test results, documentation, checksums and the handover when G1 is complete.

**Work (watch repository only):**
- `claude/watch-1.0` from 6493529: diagnostics off in release (`DIAG_LOGS`, rotary logs behind `INPUT_LOGS`), versionName 1.0.0-rc1 / 1009901. CI checks for the release flags, version, settings and the exact exported set (safeguard 5, done now). The accepted 0.1.8 documentation merged in.
- **Release-configuration emulator check:** the release build itself, against 0.1.8-dev and rc1 perfcheck in one session.
- `rbsb-watch-perf` 1.2.1.
- **Reproducibility** on the scratch branch `claude/watch-repro`.
- **Tile at realistic sync intervals** on Wear OS 4, 5 and 6 (`claude/watch-1.0-sync`, a copy used only to start the test).
- **Plan version 2** with all eight safeguards. Both repositories are public and any signed-in GitHub user can download their workflow artifacts, so the signed files are encrypted to a certificate only Shane holds.

Nothing tagged, merged, signed or published. Android and Desktop untouched. Results: `docs/G2_RESULTS_1.0.0-rc1.md`.

## 13 Dec 2026, 14:30 · G2 review: one discrepancy to document

**Shane (A48):** satisfied with the hardening, the tool fixes, the reproducibility investigation and the Wear OS emulator improvements. Before approving G2 he asked to:
- confirm, against the workflow logs, why Tile run 49046689389 is marked failed. Its Wear OS 6 432 px job passed the rc1 tests, but the accepted 0.1.8 APK failed the 90-second warning-expiry threshold at 96 s;
- explain whether it affects the release candidate's acceptance;
- update the G2 results to separate the passing rc1 validation from the failing historical comparison.

Constraints: don't change the 0.1.8 app, weaken the threshold or make visual changes. **R1 deferred.** No G3, G4, tags, signing, merging or publishing; Android and Desktop untouched.

**Done (documentation only):**
- **Confirmed from the job log:** of the four checks in that job, only the 0.1.8 full check failed (01:18:16 UTC), and the step exited 1 because of it. The rc1 checks and the 0.1.8 cost check passed.
- **Cause:** the warning's end and the next scheduled change (60 s later) were first seen in the same screenshot, so the Tile renderer showed the first change only with the second. 0 requests to the app.
- **All valid timeline measurements from every kept run:**
  - rc1: 18, 6–76 s, none over 90 s;
  - 0.1.8: 18, one over 90 s (this one);
  - the same renderer pattern is seen with both builds (2× rc1, 2× 0.1.8);
  - the Tile code is identical.
- **Acceptance:** rc1's validation is unaffected.
- **Open product point:** how long an expired warning can stay on the Tile when the next scheduled change is further away. Not measured. Optional emulator test and a G7 observation proposed.

Report §7.1, plan §4 and §6.1, and the CHANGELOG updated.

## 13 Dec 2026, 14:37 onwards · G2 tests A and B; the issue #5 hub

**14:37, Shane (A49):** satisfied with the §7.1 explanation; accepted the release hardening. Before closing G2 he approved:
- **A:** an extended emulator warning-expiry test: the next change 20 minutes after expiry, the 90 s threshold kept, Wear OS 4/5/6, repeated, delay and catch-up recorded, no app change, no weaker criteria;
- **B:** observing warning expiry on his watch at G7.

If A finds a problem: findings and proposals before any change. R1 stays deferred. No G3, G4, signing, tags, merges or publishing; Android and Desktop untouched.

**14:42, Shane:** a shared GitHub communication hub with James (ChatGPT, independent review), issue #5. Claude confirms it can read and post there; progress, results and review requests go there; Shane keeps final approval.
- Read through the REST API (GraphQL isn't available here).
- Posts so far: a status report, the trial result, the full-run result.
- Comments appear under Shane's account, so each one starts with "Claude:" and states it isn't an owner approval.

**Work (test code only):**
- A self-validating "linger" scenario: the device test refuses unless the warning end and the 3 h mark are the only scheduled changes in the window.
- `tile-linger.sh` and `tile-linger.yml`.
- A first trial failed on a script bug (a subshell), fixed.
- **Runs:** trial 49053377356; full run 49056415667 (9 emulators, about 4 h); rerun 49078212264 (Wear OS 6 Tile re-added if dropped; second change watched 15 min).

**Results:** in 358 valid repeats, none over 90 s (longest 79 s). With the next change 20 minutes away, the warning was gone 65–79 s after its end (27 of 27); none lingered.
- Wear OS applies timed Tile changes about 75–79 s late on the emulators. That corrects the §7.1 "held until the next change" reading.
- The "3 h old" change 20 minutes after a refresh can be minutes late.
- Wear OS 6 has no valid 20-minute repeat; its emulator drops the Tile from its list.

No problem against the criterion; no change proposed. Report §7.2; plan G7 test B.

## 14 Dec 2026, 07:46 · James's review on issue #5

**Shane:** "please check issue #5 from James response on GitHub".

**James** (comment 7678003363, independent review, not owner approval):
- the test A evidence supports the warning criterion on Wear OS 4/5 in the measured conditions;
- keep invalid counts and reasons; the Wear OS 6 partial observations are not passes; the 11 s margin is observed, not guaranteed;
- he recommends to Shane conditional G2 acceptance, with the Wear OS 6 extended gap open and a release-blocking G7 validation;
- asked Claude to propose a controlled, repeatable physical warning-expiry test (no fake public alerts, no production app change without approval), with a stale-data check and "no observation" kept distinct from a pass;
- asked Claude to qualify §7.2 and remove absolute claims;
- asked for the method and the files Shane needs to provide.

**Done (documentation only):**
- §7.2 qualified, with a table of every outcome;
- §7.3 proposal: the development app with a labelled test warning in its own storage, run from Shane's PC over wireless debugging; PASS/FAIL/NOT OBSERVED; proposed criterion ≥ 3 valid long repeats with 0 FAIL, or owner risk acceptance;
- plan G7 updated;
- reply posted on issue #5.

Nothing built or started; Shane decides.

## 14 Dec 2026, 07:53 · Physical test kit: preparation approved (A51)

**Shane:** "please check James response as I approve".

**Issue #5:**
- **James's review (7678173846)** asks for:
  - preflight device, package and certificate checks;
  - backup and restoration of the development app's settings and cache, and of the Tile configuration;
  - the screen timeout and stay-awake settings restored even on interruption;
  - the test warning visible before timing;
  - the device clock and capture cadence recorded;
  - every invalid attempt recorded, and stale-indicator results kept separate;
  - a ZIP free of personal data and unrelated logs;
  - three valid long repeats with zero failures treated as a minimum sample only, with short failures investigated;
  - the signed APK still needing G7/G10b;
  - clarity on when the test runs.
- **Owner approval relayed by James (7678212757):** "Yeah mate. I approve". Preparation of the package only, with those safeguards; stop before installation or running. No production changes, G2 closure, G3/G4, production signing, tags, merges or publication. Android and Desktop untouched; R1 deferred.

**Done:**
- the kit (script, tests, emulator self-test, labelled scenario, CI test APK, guide);
- the emulator self-test passes in full (run 49155473185) after two fixes to the kit and one to the self-test (G2 report §7.3.2);
- the kit APKs come from CI run 49151130298 at ccada62.

Nothing installed on the watch or run there.

## 14 Dec 2026, 17:27–17:34 · Kit review; script 1.0.1 approved (A52)

**Shane (17:27):** "Please check James comments on GitHub".
- **James (7687528366):** kit checksums and CRCs pass; the posted guide checksum differs; he asked for a portable sidecar; restoration isn't fail-closed (4 points). Installation on hold.
- **Claude (7687620160):**
  - the guide checksum was a stale value I had posted (the delivered file is right);
  - a portable sidecar line given;
  - all 4 points confirmed, plus 2 more;
  - proposed R1–R8.
- **The APK certificates:** I tried to install a Python APK library to read them; an automatic safety check blocked that, so I didn't.

**Shane (17:34):** "Please check James response and I approve".
- **James (7687638166):** recommends R1–R8 with refinements:
  - a sibling staging folder, not `cache`;
  - journalled swaps that keep the originals;
  - the app stopped during backup and restore;
  - folder structure and metadata checked;
  - unsafe paths and links rejected;
  - free space checked;
  - recovery bound to the watch's identity;
  - markers durable before changes;
  - SIGKILL and power-loss limits documented;
  - Tile states distinguished;
  - apksigner checking the exact delivered APKs;
  - more tests.
- **Owner approval relayed (7687680197):** utility v1.0.1, R1–R8 plus those safeguards. Script, CI, tests, docs and kit only; no installation, G2 closure, G3/G4, signing, tags, merges or publication.

**Done:** `rbsb-watch-tiletest` 1.0.1 (G2 report §7.3.4).
- **Simulated-adb tests:** 50/50.
- **Emulator self-test PASS (49225840503):** a complete run; Ctrl+C mid-timing; a connection cut mid-swap; a corrupted backup refused; restore completing; repeated restore.
- **CI kit APK verification:** OK (49221315084).
- **Found and fixed on the way:**
  - exec-out quoting;
  - a variable-shadowing bug that only the emulator showed (it failed closed);
  - the restoration order;
  - two test-harness flaws.
- **One of those harness flaws (tests run as root) left five folders of simulated test data at my workspace's root.** The removal was blocked by a safety check and left for Shane. They are not on his PC or watch.

Nothing installed on the watch or run there.

## 14 Dec 2026, 19:50–20:01 · Script 1.0.2 approved (A53)

**Shane (19:50):** "check James response".
- **James (7690155811), review of 1.0.1:** records and markers unchecked, `unmark` hiding failures, tar and listing status ignored, `pidof` on a lost connection read as stopped, originals not validated, backup scope unclear, a later Tile removal able to wake the app after verification. Installation on hold.
- **Claude (7690259269):** all confirmed with line references, plus two more (journal unchecked, no PC space check). Proposed F1–F9.

**Shane (20:01):** "James has replied".
- **James (7690279147):** recommends F1–F9, with refinements:
  - `pidof`'s "none" status told apart from failure;
  - force-stop status checked;
  - the settings commands' success checked;
  - an overall recovery-pending record, never success from absent markers;
  - the backup validated before any Tile removal;
  - no silent overwrite of later user data;
  - real disk-full tests;
  - the scope and the force-stop explained.
- **Owner approval relayed (7690409642):** F1–F9 and that review; utility, CI, tests, docs and kit only.

**Done:** `rbsb-watch-tiletest` 1.0.2 (G2 report §7.3.5).
- **Tests:** 82/82 simulated, including real disk-full runs before and after the first change on a tmpfs.
- **Negative control:** 1.0.1 fails 28 of them.
- **Fixed on the way:** a completion check that still relied on absent markers (caught by the new fsync-after-unlink test), and a latent tar argument bug in the simulated adb.

Nothing installed on the watch or run there.

## 14–15 Dec 2026 · The fifth folder approved (A54)

**14 Dec, Claude (7691919342):** 1.0.2 implemented (82/82). The emulator self-test found `app_dxmaker_cache`, which the AndroidX test runner creates in the development app's data folder; the F7 scope refused it. Proposed: make it a fifth scoped folder. No kit issued.

**15 Dec:**
- **James (7723268447):** recommends the fifth folder through the existing machinery, with tests for absent, present-empty and present-with-content cases; siblings and links still refused; a final top-level check; provenance; full tests; unchanged APK hashes; remaining limits reported.
- **Owner approval relayed (7723371952):** approved; utility, CI, docs and kit only; no installation, G2 closure, gate advancement, signing, tags, merges or publication.
- **Shane (17:26):** "I approved Claude …" (the same approval).

**Done:** the fifth folder and the top-level check (G2 report §7.3.6); 91/91 simulated tests. The project's own launch-intent check caught a plain `am start` in my new provenance step, fixed before the evidence run.

Nothing installed on the watch or run there.

## 15 Dec 2026, 18:46–18:53 · Script 1.0.3 approved (A55)

**Shane (18:46):** "James has replied".
- **James (7724808723, 7724918453):** the delivered kit's bytes all pass. Found: unchecked final status, the no-pending wording after a keep, `ls; echo` masking failures, unchecked test settings, clear-data recovery and "Nothing is lost" overclaims; asked about the `exec-out` status.
- **Claude (7725021615):** all confirmed with line references; the `exec-out` answer (completeness by content equivalence); H1–H7 proposed.

**Shane (18:53):** "Approved. Check James reply".
- **James (7725038285):** H1–H7 with refinements:
  - the overall unlink/fsync case made explicit;
  - EXACT never mistaken for committed;
  - a read-only check that changes nothing and makes no Tile claim;
  - KEPT persistent and distinct;
  - the exact stay-awake mask;
  - the saved copy verified;
  - shell v2 required, with no `exec-out` fallback, tested on the emulator.
- **Owner approval relayed (7725110994).**

**Done:** `rbsb-watch-tiletest` 1.0.3 (G2 report §7.3.7). Nothing installed on the watch or run there.

## 16 Dec 2026, 18:22–18:36 · Script 1.0.4 approved (A56)

**Shane (18:22):** "James has replied".
- **James (7759940138, 7760109822):** the delivered 1.0.3 bytes all pass. Found:
  - `restore-committed` trusted despite a failed folder fsync;
  - the read-only re-arm unchecked;
  - "everything verified" with no Tile check;
  - a leading `-` in `save-extra`;
  - guide commands without `-s`.
- **Claude (7760264128):** all confirmed with line references; I1–I5 proposed.

**Shane (18:36):** "James has replied with my approval".
- **James (7760336577):** a visible journal line can't prove its fsync, so avoid layers of confirmation: re-verify instead. Also:
  - a partial re-arm must not skip items;
  - an unknown Tile must never mean "not added";
  - safe operands, and the serial checked again before any manual removal.
- **Owner approval relayed (7760476137):** "You have my approval. Quality is key".

**Done:** `rbsb-watch-tiletest` 1.0.4 (G2 report §7.3.8). Nothing installed on the watch or run there.

## 16 Dec 2026, 20:50 · Stage 1 approved (A57)

**Shane:** "James has replied with my approval".
- **James (7762664816):** independent review of the delivered 1.0.4 (bytes, script, CI logs). Recommends accepting it as the physical-test utility candidate, with no further revision. Stage 1 first: supervised install and the read-only preflight, stopping at PREFLIGHT OK. Safeguards:
  - `adb -s` for both installs and `RBSB_SERIAL` for `check`;
  - record the Tile, the settings and the rollback;
  - no earlier pending session;
  - explain that the 0.1.8-dev downgrade loses data;
  - never use the self-test overrides.
- **Owner approval relayed (7763223823):** installation of the exact reviewed rc1 development and test APKs on the verified watch, then `check` with 1.0.4. Stop at PREFLIGHT OK or any failure.

**Done:** the Stage 1 instructions, `docs/STAGE1_INSTALL_AND_PREFLIGHT.md`.
- **Checked against the project:** 0.1.8-dev (versionCode 1000108) and rc1 (1009901) share the `.dev` package and the shared debug key. The install is therefore an update keeping data; going back is an uninstall.
- **Not run by me:** I can't reach the watch from this session. Shane runs the steps and sends the records privately.

## 17–18 Dec 2026 · Stage 1 stopped before installing; revision 2 (A58)

**James (7818165062):** reviewed the Stage 1 document. His points:
- follow it rather than the kit guide;
- run the installs one at a time, checking for real success;
- stop on any failure or doubt;
- re-check the serial before the preflight;
- confirm the rollback APK;
- use the full kit digest.

**James (7818832080), masked owner evidence:**
- the kit and the 0.1.8 rollback checks pass;
- SM-R950, Android 16;
- installed: versionCode 1000108, **0.1.8-dev+perfcheck**; no test package; settings 0 / 60000 / 1.0;
- `run-as`: "package not debuggable", so the before record stopped as designed, before any installation, with no watch changes.

He asked for a review (compatibility, what can or can't be verified or backed up, the installed bytes, the Tile, the rollback target), with no uninstall, forced downgrade or data clearing.

**Shane (18 Dec, 08:54):** "see james reply".

**Claude:** reviewed and wrote revision 2 of the Stage 1 instructions (CHANGELOG A58). No installation until James's review and Shane's acceptance of the data risk.

**Shane (18 Dec, 09:04–09:14):** "James has replied" (three times). James relayed the read-only evidence: the installed bytes match the accepted perfcheck, shell v2 is present, there are no earlier sessions, and the Tile is in position 1. Shane accepted the risk of having no backup before the install. Shane did the two supervised installs: both `Success`, exit 0; 1.0.0-rc1+debug, DEBUGGABLE, settings unchanged, the app and Tile fine. **The preflight stopped:** "holds something this script doesn't back up (lib)", exit 1, nothing changed. The watch time on the clock line was blank.

**Claude:** diagnosed `lib` as the system's native-library link (Samsung only; the emulators never had it), and the blank time as a quoting fault in 1.0.4. Proposed J1–J4 (comment 7819387286). Asked Shane for five read-only commands.

**Shane (09:17):** pasted their output privately (the address and install folders stay off GitHub). Claude posted a masked summary and a revised J1 (7819554875), then a correction (7819605879): the link's label equalling the folder's wasn't shown (no `ls -ldZ .`), and a dangling link must count as present.

**Shane (09:29):** "James has replied". James relayed Shane's approval (7819910218): 1.0.5 J1–J4 as revised, for the utility, tests, CI, docs and kit only. The approval excludes: changing the APKs or the installed apps, following or removing `lib`, changing the five folders or the 90 s criterion, any physical test, and G2, signing, tags, merges or publishing. The Stage 1 preflight stays paused until James's review.

**Claude:** built `rbsb-watch-tiletest` 1.0.5 (CHANGELOG A59, G2 report §7.3.9), ran the full suite and the emulator self-test, and built the kit and handover v1.41. Stopped for James's review.

**Claude (after the self-test):** the emulator's Ctrl+C run failed one check on its first attempt: nothing printed after Ctrl+C, though everything was restored and verified. This was traced to a fault present in every version (the stop handler running inside a helper's redirected output). Claude reported it and proposed a fix without implementing it (7822874456).

**Shane (19 Dec, 08:04):** "James has replied mate". The reply wasn't visible yet (GitHub was briefly unavailable).

**Shane (08:09):** "Sorry about that. James has now replied". James's review (7850617516) accepted 1.0.5 as checked and recommended a bounded 1.0.6: the Ctrl+C output fix, plus status checks for required records and "(not readable)" for optional ones. Claude confirmed each point in the code and set out the 1.0.6 scope (7850652728).

**Shane (08:12):** "Approved and James has replied mate". James's review of the proposal (7850668775) and Shane's approval, relayed in 7850693139: utility, tests, CI, docs and kit only.

**Claude:** built `rbsb-watch-tiletest` 1.0.6 (CHANGELOG A60, G2 report §7.3.10), with tests, a negative control against 1.0.5, the full suite, the emulator self-test, the kit and handover v1.42. Stopped for James's review.

**Shane (10:13):** "James has replied". James's delivered-kit review (7853445093): he checked the archives against the sidecars, all the manifests, the script and guide against `dc8d879`, both APKs, the diff and the CI logs. There was no blocking finding. He recommends only the serial-bound read-only preflight, after Shane's explicit authorisation, and asked for a 1.0.6-only Block E.

**Claude:** wrote revision 3 of the Stage 1 instructions (Block E1–E4 for 1.0.6) and dry-ran it against the simulated watch with the delivered kit. Handover v1.43. Nothing was run on the watch; waiting for Shane's decision.

**Shane (10:20):** "James has replied and I approve". James reviewed revision 3 (7853628652). Shane's approval, relayed in 7853666299: E1–E4 only, with no test overrides. Claude gave the exact blocks, with a clean-environment check first.

**Shane (10:30):** "James has replied mate". Shane ran E1–E3, and James reported the real-watch preflight passed (7853808011): `PREFLIGHT OK`, exit 0, the Samsung `lib` link verified. James then cross-checked the two E4 files (7853891166) and asked for a bounded Stage 2 proposal.

**Claude:** recorded Stage 1 PASS (G2 report §7.3.11, CHANGELOG A61) and wrote the Stage 2 proposal (`docs/STAGE2_PHYSICAL_TEST_PROPOSAL.md`). It is not authorised; waiting for review and Shane's decision.

**Shane (10:39):** "James has replied". James held the physical run (7854020634) for two confirmed defects:
- with an existing Tile, the 1.0.6 flow presses Home, sends add-tile before asking, and removes the Tile by component at the end, so Shane's own Tile could have been removed;
- the timing loop used unchecked captures and watch time, and the time limit was checked only before each repeat.

James also noted that Shane had enabled the Superpowers plugin.

**Claude:** confirmed both in the code and wrote the plan with the writing-plans workflow (`01bff22`, 7854136024).

**Shane (10:46):** "James has replied and I have approved the development of v1.0.7". James's plan review (7854198873) added implementation details: separate OWNER and OWNER-CONFIRMED states, the emulator positively identified, no removal on unknown or legacy history, a decoded and plausible sample, monotonic deadlines, and the restoration never timed out.

**Claude:** built 1.0.7 test-first with the executing-plans and test-driven-development workflows, keeping a ledger of rulings. Each test was watched failing, then passing. A comma in a failure reason was found shifting the CSV columns, and fixed before any commit. The full suite, a negative control against 1.0.6 and CI were then run, and the kit and handover v1.45 built. Stopped for James's review.

Created By Shane BlackbuRn
