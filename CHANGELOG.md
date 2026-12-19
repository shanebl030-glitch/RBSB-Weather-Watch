# Changelog

RBSB-Weather for Galaxy Watch. Created By Shane BlackbuRn

Version codes use their own range: 1_000_000 + major × 10_000 + minor × 100 + patch.

## 1.0.0-rc1 (production release hardening; branch `claude/watch-1.0`; G1 approved 13 Dec 2026 (A47); **not tagged, signed, merged or published**; results awaiting Shane's review at G2)

From the accepted 0.1.8-dev app source (6493529). Versions: `1.0.0-rc1`, versionCode 1_009_901. Screens, sky, animations, bezel and touch scrolling, and the Tile are unchanged.

### Release builds only: developer diagnostics off
- The sky's 10-second timing log and `SKY STALL` warnings, the `sky-frame-timing.csv` file and the "Sky: …" line at the end of About now run only when the new `DIAG_LOGS` flag is on. That's debug and perfcheck builds; release has it off.
- The per-notch `ROTARY activity / compose` log lines now follow `INPUT_LOGS`, already off in release. The bezel code path is unchanged.
- The sky's quality controller still measures frames internally in every build. Phone-link status lines stay.
- **App source changes:** 3 files, 23 lines added, 7 removed.

### Checks added
- **CI:**
  - `DIAG_LOGS` true in debug and perfcheck, false in release (dexdump);
  - the release APK's package, versionCode 1009901, versionName `1.0.0-rc1`, not debuggable, not profileable;
  - **exactly** the expected exported components, in every build type: MainActivity (MAIN/LAUNCHER only), the phone listener, the Tile, AndroidX's profile receiver. MainActivity is the only launcher entry (Shane's safeguard 5). The checker has 12 self-tests.
- **On the emulators (`releasecheck.yml`):** the release build itself is checked in-app: settings, files, no sample weather. The checks:
  - its log, About page and Tile taps;
  - it compared against the accepted 0.1.8-dev perfcheck and the rc1 perfcheck in the same session.

  The test-key copy needed to install it exists only inside that job.
- **Unit tests:** 293 (wear 236, sync 57); 3 new: the release-candidate version, diagnostics off, the About line.

### Tools and investigations (no app change)
- **`rbsb-watch-perf` 1.2.1 (reporting only):**
  - garbage collections counted for RBSB-Weather only, with every pause read (microseconds too) and the longest single pause;
  - swapped memory shown;
  - Tile requests summarised.

  On Shane's captures it now reports 92.0 ms (12 Dec) and 14.4 ms (13 Dec), as the test reports had found by hand. Tests: 40/40.
- **Reproducibility (`repro.yml`, `scripts/repro/compare-apks.py`):**
  - the unsigned release APK is byte-identical across clean rebuilds, separate clones and separate runners;
  - production-style signing (rotation plus lineage) is repeatable;
  - perfcheck APKs differed only in AGP's encrypted dependency block. A fix for that is proposed, not applied.
- **Wear OS 4/5 Tile refreshes at realistic sync spacing** (`tile-interval.yml`, `scripts/emulator/tile-sync-interval.sh`): results in `docs/G2_RESULTS_1.0.0-rc1.md`.
- **`tile-check.sh`:** after storing a scenario's weather, the app now stays alive for 45 s, as after a real phone delivery. Before, the test harness ended the app the instant it asked for a refresh. Wear OS 4 and 5 drop a refresh asked for that way (pattern E), so the check failed there for a reason that doesn't occur in real use. Test code only.
- **G2 review (13 Dec 14:30, A48):**
  - Tile run 49046689389 is marked failed only because of its historical comparison: the accepted 0.1.8 APK's warning cleared 96 s after its end, against the unchanged 90 s limit. Every rc1 check in that run passed.
  - The cause is the Wear OS Tile renderer showing the change together with the next scheduled one; the Tile code is identical in both builds. Documented in `docs/G2_RESULTS_1.0.0-rc1.md` §7.1; nothing changed to resolve it.
  - R1 deferred.
- **G2 test A (A49), extended warning-expiry test** (`tile-linger.sh`, `tile-linger.yml`; test code only):
  - **What it tests:** the next scheduled Tile change 20 minutes after the warning ends; the 90 s threshold unchanged.
  - **Results:** in 358 valid repeats on Wear OS 4, 5 and 6, none over 90 s (longest 79 s), and no expired warning lingered until the next change (27 of 27 twenty-minute repeats cleared in 65–79 s). Wear OS applies timed Tile changes about 75–79 s late on the emulators.
  - **Not covered:** Wear OS 6 has no valid 20-minute repeat (the emulator drops the Tile from its list).
  - **Details:** `docs/G2_RESULTS_1.0.0-rc1.md` §7.2.
- **Test B:** a warning-expiry observation on Shane's watch, added to the plan's G7 checklist.
- **`rbsb-watch-tiletest` 1.0.7** (A62, 19 Dec: utility, tests, CI, docs and kit only; not installed or run). Approved by Shane in chat after James's plan review (7854198873). Plan: `docs/superpowers/plans/2026-12-19-tiletest-1.0.7-owner-tile-and-bounded-repeats.md`, built test-first.
  - **The owner's Tile is never added or removed on a watch.** The default **owner** mode:
    - records `OWNER` provenance with a pending owner-check marker;
    - after the backup (when Home has hidden the Tile), asks the owner to swipe to his position-1 Tile, then checks the screen again; if it isn't there, stops and restores;
    - at the end asks whether the Tile is still in position 1, before the final data check (a swipe can wake the app). Only `y` gives `OWNER-CONFIRMED`; `n`, no answer or no terminal leaves exit 3, and `restore` asks again;
    - never sends `add-tile` or `remove-tile`.
  - **The add/remove path is `RBSB_TILE_MODE=add`, for the emulator self-test only.** It is refused unless the device is **positively identified as an emulator** (qemu properties or an emulator board, and not an SM-R95x), and the restore checks that both the recorded and the connected device are an emulator. `RBSB_TILE_CONFIRMED` and the test clock are likewise ignored elsewhere. A 1.0.6 "added" record on a watch never leads to a removal: the owner is asked to confirm the arrangement, and is never told to remove his Tile.
  - **Bounded, checked timing:**
    - every capture must succeed, be a PNG and measure, and every watch time must come from a checked command;
    - each watch time must agree with this PC's monotonic clock to within 5 s, or the repeat is NOT OBSERVED (a clock jump);
    - a failed sample is never evidence. Three failures in a row (or 6 in all) end timing, with the reason;
    - deadlines on the PC's monotonic clock: one per repeat, and one for the session (`RBSB_MAX_MIN`). A repeat is started only if it fits; one crossing the deadline is NOT OBSERVED and ends timing;
    - watch commands on the timing path are bounded at 15 s each, and the test runner at 120 s;
    - the restoration is never timed out;
    - timing can still overrun the deadline by one bounded command (15 s) and one wait (at most 20 s), plus any time taken to answer a prompt to show the Tile (up to 10 minutes). This is stated in the script header and the proposal, so it isn't called a strict cap;
    - the end line `timing ended: <reason>` appears on screen and in `summary.txt`.
  - **Found and fixed during the work:** a failure reason containing commas shifted the columns of `repeats.csv` (caught by a test, before any commit).
  - **Tests:** 27 new simulated tests; a pseudo-terminal driver for the owner's answers; new fake hooks (emulator identity, Home hiding the Tile, every Tile request logged, failing and corrupt captures, clock jumps, disconnection, a hanging runner, the test clock). The 66 earlier tests that exercise the add/remove path now run on an emulator identity in add mode, with their assertions unchanged. The emulator self-test runs 1–3 use add mode, plus a new run 4 in owner mode (no Tile request at all, restored, the owner check pending, then completed).
  - **Unchanged:** the APKs, the 90 s criterion, the 3/6 targets and the acceptance rule, the five-folder scope, the `lib` checks, and the exit codes.
- **Stage 1 passed** (A61, 19 Dec 10:26 NZDT; evidence recorded, nothing changed by Claude on the watch). Shane ran Block E1–E3, approved in 7853666299. The real-watch 1.0.6 preflight ended **`PREFLIGHT OK`, exit 0**, with **the Samsung `lib` link verified**, which proves the J1 label equality on the device. James checked the terminal output (7853808011) and the two E4 files (7853891166). Recorded in the G2 report §7.3.11 and the Stage 1 document's header.
- **Stage 2 proposal** (A61; a proposal only, not authorised): `docs/STAGE2_PHYSICAL_TEST_PROPOSAL.md`. It covers:
  - the run with the reviewed defaults: 3 long and 6 short repeats, the 90 s criterion, the 240-minute cap;
  - about 3½–4 h, starting at hh:45–50;
  - what changes on the watch and how restoration is attempted, with the exit codes;
  - owner confirmation that the dev Tile is in position 1, so the script adds nothing;
  - stop criteria; on-the-day checks (a clean terminal, no PC sleep, `same_watch`, a new log); what to send; limitations; what is excluded.
- **Stage 1 instructions, revision 3** (A60, 19 Dec; documentation only, nothing run). James's delivered-kit review (7853445093) found no blocking issue and asked for a clearly labelled 1.0.6-only Block E.
  - **New section, "Resuming Stage 1":**
    - **E1:** the exact kit digest `7fd78205…474e`, a fresh unpack into a folder that mustn't already exist, and all four file checksums.
    - **E2:** the `same_watch` guard, which refuses an empty address or serial, a watch that doesn't answer, or a different serial.
    - **E3:** the read-only `check`, writing a new `~/stage1-preflight-1.0.6.txt` and refusing to overwrite it. The exit status is recorded, and each result says what to do.
    - **E4:** what to send, privately.
  - **Restoration wording:** it is attempted automatically, not guaranteed; exit 3 means recovery is needed.
  - **The 1.0.4 steps** are kept as a labelled historical record, with the earlier logs under their old names.
  - **Dry run:** E1–E3 were run against the simulated watch with the actual delivered kit, all ending `PREFLIGHT OK`, exit 0. The existing-folder, existing-log, empty-value and wrong-serial guards each stopped as intended.
- **`rbsb-watch-tiletest` 1.0.6** (A60, 19 Dec: utility, tests, CI, docs and kit only; not installed or run). Approved by Shane and relayed by James in 7850693139, scope as in 7850652728 with James's safeguards (7850617516, 7850668775).
  - **Output after Ctrl+C:** the terminal output is saved once at start (descriptors 8 and 9). It is put back first in the stop handler, on exit (after the exit status is kept), in the restoration and in `die`. So a stop that lands while a helper's output is redirected (to `/dev/null` or a capture file) can no longer hide the stop message or the restoration report. Ignoring Ctrl+C during the restoration is unchanged. The two long-lived background children (the logcat stream and the instrumentation run) get 8 and 9 closed. If the terminal itself has gone, nothing can be shown; the log (`log.txt`) and the records on the PC stay the authority.
  - **Required records with their status:**
    - the model, Android version, system build and serial number each come from one command whose adb and watch status are checked, and must be one non-empty line;
    - the development app's versionName and versionCode come from one checked `dumpsys`;
    - the battery state too.
  - **Optional lines say "(not readable)"** when their query fails. Before, a failed production-app query read "not installed", and a failed final `lib` query read "no lib link".
  - **Tests:** 19 new simulated tests (209 in all):
    - Ctrl+C held inside a redirected helper, both `/dev/null` and a capture file: the stop message and the restoration are visible on screen and in the log, exit 130, no capture holds the script's text;
    - the same with the restoration incomplete: exit 3, the marker kept, shown on screen;
    - descriptors closed for background children, and the status kept first on exit;
    - each required command failing while still printing its usual output;
    - the optional queries failing.

    The simulated adb gained `fail-cmd`, `fail-cmd-out` and `hang-on` (only once the test has changed the watch, so the stop handler is in place).
  - **One existing test widened, not weakened:** "the production package is only looked up, never addressed" now also allows the read-only `pm list packages` lookup that replaces `pm path`. It still fails on anything else that names the package.
  - **Negative control:** 14 of the 19 new tests fail against 1.0.5. Among the 5 that pass, the log check confirms that 1.0.5 already wrote the stop and the restoration result to `log.txt` (only the screen lost them). The empty-model test passes because emptiness was already caught.
  - **The APKs are unchanged.**
- **`rbsb-watch-tiletest` 1.0.5** (A59, 18 Dec: utility, tests, CI, docs and kit only; not installed or run). Shane's Stage 1 preflight on the watch stopped correctly: Samsung's Wear OS 6 puts a `lib` entry in the app's data folder, which the Google emulator images never had. The script refused it as unknown data. The watch's time on the clock line was also blank, a quoting fault in 1.0.4 that every emulator run had shown too and the checks had missed.
  - **J1, `lib`:** accepted only when proven to be the system's native-library link:
    - `stat -c "%F|%u|%g"` must be exactly `symbolic link|0|0` (toybox `%C` gives the target's label, so it isn't used);
    - `ls -ldZ` must show the link's own `app_data_file` label, identical to the data folder's (`ls -ldZ .`);
    - `readlink` must point exactly at the single `base.apk` folder + `/lib/` + the folder for the single `primaryCpuAbi`.

    Every value comes from a status-checked command; a dangling link counts as present. The check runs at the preflight, before the backup, in the final top-level check after a restoration, and in the read-only check. `lib` is never followed, listed, copied, swapped or removed, and `save-extra` refuses it. The five-folder scope is unchanged.
  - **J2, the clock:** the watch's epoch and formatted time come from one status-checked command, between two PC readings. The preflight stops above 60 s difference and records a warning above 2 s. The end-of-test clock line is quoted for the watch's shell too. The 90 s warning-expiry criterion is unchanged.
  - **J3, required records:** the model, Android version, system build, the app's version, the battery level and the data size must be readable, or the preflight stops. Optional diagnostic fields say "(not readable)" instead of staying blank.
  - **J4, tests:** 44 new simulated tests, 190 in all:
    - refusals for each failure mode, and the ABI map;
    - a real folder or file named `lib`;
    - a full run and restore with the link;
    - the clock limits, and the required records.

    The simulated adb now behaves like toybox for `lib`. It also behaves like adb for `date`, joining the words for the watch's shell to split again, so 1.0.4's blank clock line is reproduced: 40 of the 44 new tests fail against 1.0.4. The other 4 check things 1.0.4 already did. The emulator self-test now checks both clock lines and the "no lib link" report.
  - **The APKs are unchanged:** debug `950f2a43…025a`, tiletest `c7d4ee36…7a83b`.
  - **Found, reported, not fixed (also in 1.0.4 and earlier):** the emulator self-test's Ctrl+C run (run 2) failed on "no stop message". Everything was restored and verified, and the exit was 130, but nothing after Ctrl+C reached the screen. The cause: when Ctrl+C arrives while a helper function runs with its output redirected (`A … > /dev/null`, or to a capture file), bash runs the handler, and then the whole restoration, inside that redirection. The stop message and the restoration report are lost, though the restoration itself and its records on the PC are unaffected. Reproduced in a 5-line script. The proposed fix is to put the terminal output back first, in the handler and before the restoration (`exec 3>&1 4>&2` at start; `exec 1>&3 2>&4` in both), with a test that lands Ctrl+C inside a redirected call. **Awaiting review before implementing.**
- **Stage 1 instructions, revision 2** (A58, 18 Dec): Shane's first attempt stopped correctly at step 3, because the installed accepted 0.1.8-dev+perfcheck build isn't debuggable (`run-as` refused). Reviewed, the update is compatible: same package and key, higher code, identical manifest (so the Tile's service is unchanged), no storage change between 0.1.8 and rc1, neither build shrunk. Revision 2:
  - verifies the installed APK's bytes against the accepted perfcheck APK (`4c3236ce…`), now the named rollback target;
  - records the data that can't be backed up before the update (non-debuggable, `allowBackup=false`) for Shane's explicit decision;
  - installs each APK separately, requiring `Success` and adb exit status 0;
  - re-checks the serial before the preflight;
  - lists every stop condition;
  - names the reviewed kit digest.

  Documentation only.
- **Stage 1 instructions** (A57, 16 Dec): `docs/STAGE1_INSTALL_AND_PREFLIGHT.md`. These are supervised, serial-bound steps:
  - check the kit;
  - record the state before (app version, the three settings, the data folder, shell v2, no earlier session, the Tile's presence);
  - install both reviewed APKs with `adb -s` and a serial check;
  - check the result;
  - run the read-only `check` with `RBSB_SERIAL`;
  - stop at PREFLIGHT OK.

  They explain the update keeping the app's data, the downgrade to 0.1.8-dev needing an uninstall (the development app's data lost, refilled by phone sync), and the backup's scope. They warn never to set the self-test overrides, and to send records privately. Documentation only; the kit, script and APKs are unchanged.
- **`rbsb-watch-tiletest` 1.0.4** (A56: utility, tests, docs and kit only; not installed or run):
  - **No saved outcome is relied on:** with nothing pending, every later `restore` re-checks the app's five folders and the three settings read-only.
  - **New fault points:** after rename, after a visible append, and at unlink.
  - **The re-arm is checked.**
  - **A positive, durable Tile record** (unknown never counts as "not added"; self-test confirmation kept apart from a person's), with scoped wording ("the five folders and three settings").
  - **`save-extra`:** rejects a leading `-`, uses `./` operands, and prints a removal command bound to the verified watch that checks its serial first.
  - **The guide** uses `adb -s` throughout.
- **`rbsb-watch-tiletest` 1.0.3** (A55: utility, CI, tests and docs only; not installed or run):
  - **The outcome:** each restoration ends EXACT, KEPT (not exact; exit 4) or INCOMPLETE, committed in two phases. A later `restore` trusts only a committed outcome; otherwise it checks the watch read-only (nothing stopped or written on the watch, no Tile claim). Keep choices are durable and reported as not exact.
  - **Settings and listings:** the test settings are read back exactly (stay-awake mask 7) before any timing, and `ls` failures are caught.
  - **New `save-extra` mode:** a verified copy of an unexpected folder before any owner-decided removal; the guide's recovery is now targeted, with clear-data a last resort.
  - **Copies:** every copy from the watch goes over `adb shell -T` with shell v2 required (the watch's own exit status), with no `exec-out` fallback.
  - **Wording:** accurate (no "Nothing is lost").
- **`rbsb-watch-tiletest` 1.0.2, fifth folder** (A54):
  - `app_dxmaker_cache` (the AndroidX test runner's folder, which a test run creates) is backed up, restored and verified like the other four: removed if the test created it, restored exactly if it was there before;
  - a top-level folder that appears during a test outside the scope is reported, never removed, and restoration stays incomplete;
  - 91 simulated tests;
  - the emulator self-test checks provenance, the exact delivered APK hashes, and both cases (absent before, present before).
- **`rbsb-watch-tiletest` 1.0.2: every record and command checked** (A53: utility, CI, tests and docs only; not installed or run):
  - **Records:** every durable record, marker and journal line is checked, and everything stored is read back before the first change. An overall `recovery-pending` record stays until every item succeeds in one pass, so missing markers never count as success; `unmark` is verified.
  - **Commands:** tar and listing statuses are checked; the tar needs its end-of-archive blocks; the listing fails on any part-way error; `pidof` and force-stop status are told apart from failures.
  - **Settings:** originals are read twice, checked and plausible.
  - **Scope:** the backup covers exactly `files`, `shared_prefs`, `databases` and `no_backup`, and the preflight enforces it. PC free space is checked.
  - **The Tile:** a Tile removal is always followed by a data check, with the backup validated first.
  - **A later `restore`** asks replace or keep before changing data or settings that differ.
  - **Tests:** 82 simulated-adb tests, including real disk-full runs on a tmpfs; CI fails on a skipped test.
- **`rbsb-watch-tiletest` 1.0.1: fail-closed backup and restoration** (A52: script, CI, tests and docs only; not installed or run):
  - **Backup validated before any change:**
    - the app stopped;
    - every folder and file listed on the watch (size, SHA-256, permissions, owner, SELinux label);
    - the backup compared with that listing (types, safe relative names only, no links);
    - stored with its checksum;
    - refused if it doesn't match.
  - **Bound to the watch:** recovery acts only on the same watch (found by serial number, since the wireless address changes), system build and development app.
  - **Staged and journalled restore:**
    - checked on the watch first, beside the app's data;
    - swapped in by renames;
    - the replaced folders kept until the result is verified;
    - safe to repeat after a break.
  - **Each item marked on disk before it changes** and unmarked only once verified; settings are read back.
  - **The Tile:** the script never claims it is verified gone; it is removal requested, then user-confirmed or a pending manual step.
  - **Restoration can't be interrupted;** order: Tile, settings, then data.
  - **Exit 3 if incomplete;** adb calls are time-limited and logged.
  - **The preflight now also checks:** unsafe app data; leftovers from an unfinished restore; free space.
  - **CI verifies the delivered kit APKs (R8):** exact bytes, apksigner, one shared test-certificate signer, package and instrumentation target.
  - **Tests:** 50 simulated-adb tests with failure injection. The emulator self-test adds a cut mid-swap, a corrupted backup and repeated restores.
  - **Guide:** exit codes and manual recovery.
- **Physical Tile warning-expiry test kit** (A50: preparation only; not installed or run):
  - **`installer/linux/rbsb-watch-tiletest` 1.0.0:**
    - a read-only preflight: one SM-R95x watch; the installed development app and test package byte-for-byte the delivered APKs; on the charger with at least 30 % battery; the device clock against the PC; screen capture works;
    - a backup of the screen settings and the development app's data;
    - a restore on success, error, Ctrl+C or a closed terminal, verified file by file, and a `restore` command for after a crash;
    - the test warning must be visible before timing;
    - PASS, FAIL or NOT OBSERVED with reasons; stale-indicator results; capture cadence;
    - a ZIP limited to results, Tile captures and the app's Tile log lines.
  - **Tests:** 17 simulated-adb tests (`tests/tiletest-tests.sh`), and a Wear OS 6 emulator self-test (`tiletest-selftest.yml`): a complete run, and a run stopped with Ctrl+C.
  - **The linger scenario** reads "TEST DATA" and "TEST - not a real warning".
  - **CI** builds and checksums the test APK (`*_tiletest.apk`).
  - **Guide:** `docs/PHYSICAL_TILE_TEST_GUIDE.md`.
- **James's review (issue #5, 14 Dec):** the G2 report's test A conclusions are now limited to the valid Wear OS 4/5 long repeats; the Wear OS 6 20-minute case is stated as open. Every outcome is counted with its reason. Absolute wording is removed: "cannot be worse", "the app always shows current warnings". A controlled physical warning-expiry test on Shane's watch is proposed as a release-blocking G7 check (§7.3); not started.
- **The production release plan, version 2** (`docs/PRODUCTION_RELEASE_PLAN_1.0.0.md`): Shane's G1 safeguards 1–8 and D8 (a), with encrypted delivery of the signed files.

## 0.1.8-dev (the Weather Tile; branch `claude/watch-0.1.8`; **accepted by Shane 13 Dec 2026 as the final production development baseline**; not merged)

**Accepted, 13 Dec 2026 10:12 (A46).**
- 0.1.8-dev is the final production development baseline; 0.1.7-dev stays the previous rollback point.
- W3 (sky freezing) closed. The documented bezel exceptions and the +3.2 MB APK accepted. R8 deferred to a future version.
- The P1 battery comparison stays deferred.
- D7 option A agreed in principle.
- The production release plan is in handover document 45, awaiting approval.

**Physical validation, 13 Dec 2026.** Shane: "The Weather Tile looks amazing on my actual watch".
- Updates automatically; hourly rollover in sync; repeated taps open the app correctly.
- Bezel and touch smooth; animations excellent; no freezing; battery experience very positive (not a measurement; P1 stays deferred).
- No visual changes required.
- Capture `20261213-094106-home-bezel.zip` (`a26f1c8e…7a12`):
  - 54.6 glide fps (about 56.6/s presented);
  - 64/64 notches, every one scrolled in full;
  - janky frames 8.67 %;
  - longest frame 95.8 ms; longest GC pause 14.4 ms.
- The 120 px largest frame and the 21 ms median input delay follow from turning about twice as fast as in the 0.1.7 capture. Recorded as exceptions; no change proposed.
- The Tile didn't refresh during the capture, so its cost on the watch isn't measured.
- Details: `docs/TEST_REPORT_0.1.8-dev.md` §9.

Approved by Shane on 12 Dec 2026 (A44): the Weather Tile as designed in handover document 40 (decisions T1–T6), on a separate branch from the accepted 0.1.7-dev (tag `watch-v0.1.7-dev-accepted` proposed for 33c6f8b, the rollback point). Version code 1_000_108. The app itself is unchanged: its screens, sky, animations, bezel and touch scrolling are as accepted in 0.1.7-dev.

### The Tile
- **Content:**
  - the place;
  - the temperature, with the weather icon and condition;
  - today's high and low;
  - the next four whole hours (decision T5);
  - "Updated 19:42" (decision T2).

  Tap anywhere to open the app.
- **Design:** the approved mock-ups, built from ProtoLayout's basic elements in the app's own colours (decision T3). The icons are the app's own drawing, frozen.
- **Older data:**
  - 3–12 h: "Forecast for 15:00" in amber, and the forecast for this hour shown as now;
  - over 12 h: the update time names the day ("Updated Thu 18:20");
  - forecast run out: "Weather out of date", with no temperature;
  - nothing received: "No weather yet".
- **Warnings (decision T4):** an active RED or ORANGE warning, within the phone's minimum level, replaces the hour strip. It disappears at its end time.
- **Updates:**
  - the phone link asks the Tile to refresh whenever new weather or settings are saved;
  - each answer also carries a prepared **6-hour timeline**: a new frame at each hour, at the 3 h / 12 h / forecast-end thresholds, at local midnight, at sunrise and sunset, and at warning start and end. The watch switches between them by itself, without waking the app, and warnings expire on time without another phone sync;
  - a safety-net refresh runs hourly.
- **Large fonts:** above 1.15×, 3 hour columns and no high/low line, so lines never touch. Text shortens with "…", even a single word wider than its box.
- **Cost:** nothing runs between refreshes (no network, alarms or wake locks). Work happens on a background thread, and pictures are drawn only when the watch needs a new set. Debug and perfcheck builds log each request's time and CPU time (`TILE_LOGS`); release builds don't (checked by CI).
- **Manifest:** the Tile service, protected by the system's `BIND_TILE_PROVIDER`. No new permissions (checked by CI).
- **Tile picker preview:** the real rendered Tile (Wear OS 6 emulator, 432 px), for round and square screens.

### Found and fixed during validation
- The renderer read an unset end time as "already over". A single-frame Tile ("No weather yet", "Weather out of date") therefore kept showing the previous weather, and a timeline's last frame could never show. Entries now have no validity, or an open end.
- Proportionally smaller temperature below 216 dp (narrower than any supported watch), so the lines below keep their places.

### Tests
- `TileContentTest` (18): every state; exact age boundaries; °F and the 12-hour clock; missing values; the hour strip; midnight; a place in another time zone; NZ daylight saving starting and ending; warnings, including expiry without a sync; the timeline's continuity.
- `TileServiceTest` (7, Robolectric): end-to-end requests; texts and pictures of each state; the tap action; validity; 3 columns on narrow screens and at large fonts; every state fits at 192–249 dp; every picture decodes at its size.
- On the emulators (`tile.yml`, `scripts/emulator/tile-check.sh`, `TileDeviceTest`): the real Tile, on the 5 Wear OS 4/5/6 emulators: screenshots of every state, timed self-updates, repeated taps, font 1.3×, and cost (debug and perfcheck).

## 0.1.7-dev (bezel scrolling; branch `claude/watch-0.1.7`; **accepted on Shane's watch 12 Dec 2026**; working baseline; not merged)

**Physical acceptance, 12 Dec 2026 (A42).** Shane tested Perfcheck on his Galaxy Watch6 Classic: "Excellent. Working perfectly." No further changes to the bezel behaviour.
- Capture `20261212-195453-home-bezel.zip`:
  - 55.8 frames a second while gliding (0.1.6 debug: 7.7), confirmed as about 55 a second reaching the screen in the trace;
  - 11 px per frame on average (67 before);
  - 80/80 notches;
  - 9 ms from notch to first movement;
  - janky frames 15.83 % (48.36 % before; different build type and test content);
  - no skipped or long frames;
  - one app copy.
- Recorded exceptions:
  - largest frame 70 px against a 60 px target, on 2 of 912 frames, both one missed refresh;
  - one first-screen redraw in 80 notches;
  - worst system-side input delay 418 ms.

  Accepted. No optimisation for numbers.
- Details: `docs/TEST_REPORT_0.1.7-dev.md` §9.

Approved by Shane on 12 Dec 2026 (A39): improvements A–D from the physical bezel analysis (handover 37; development log 38). Version code 1_000_107. Bezel only: nothing in this section changes what the app looks like, the weather, the sync, or touch scrolling (measured before and after). Android and Desktop unchanged. Report: `docs/TEST_REPORT_0.1.7-dev.md`.

**Why.** Shane's Home bezel capture on his Watch6 Classic (0.1.6-dev+debug, 12 Dec 2026): all 48 notches arrived and were scrolled in full, but **while a bezel glide ran the list drew only 7.7 frames a second** (67 px per frame on average). Each notch started and ended its own scroll, and each start and end recomposed the whole first screen (about 110 ms going in, 105 ms coming out); the glide's shape then put most of each notch into the first frame.

### Stage A: one scroll session per turning sequence
- The bezel keeps its scroll open until the list has settled **and** no notch has come for 400 ms (Shane's steady turning: 120–400 ms between notches). A turning sequence starts and ends the scroll once.
- It scrolls with a finger's priority: **a touch takes over at once**, and **a notch during a fling stops the fling and is scrolled in full**. In 0.1.6 the bezel's scroll had a lower priority: a notch during a fling (or a touch during a glide) ended the bezel loop for that screen (found in the code, not reproduced on the watch); now covered by tests.
- The loop moved to `RotarySession.kt` (`RotarySessionTest`, 5 tests).
- Emulator, steady turning: scroll sessions per notch 1.00 → 0.08, first-screen recompositions per notch 2.00 → 0.17.

### Stage B: starting or stopping a scroll no longer redraws the screen
- "Is the list moving" is read only by the sky (inside its own list item) and by the icon clock (`rememberIconClock(running: () -> Boolean)`), never by the first screen or a detail list itself. The sky and the icons still pause while the list moves and carry on from the same moment.
- Emulator: first-screen recompositions per single notch 2.05 → 0.05; during 16 touch swipes 38–39 → 0–1. **Touch scrolling:** main-thread time per frame, frames drawn and janky frames unchanged (three runs).
- `ScrollStartStopTest` (3 tests).

### Stage C: adaptive smoothing
- The glide follows the target like a spring that never bounces or overshoots: each notch **eases in** and is answered on the next frame; notches that follow each other give **one continuous movement**; **turning back** stops the list and reverses at once.
- The smoothing follows the turning speed, measured from **the bezel's own event times** (`RotaryNotch`): 28 ms for a first or single notch; a quarter of the gap between notches, up to 55 ms, while turning steadily.
- Unchanged: 136 px per notch, every notch in full, where the list ends, the ends of the list.
- Shane's own 48 notches replayed (test): biggest single-frame step 81 → 60 px at 60 fps (160 → 102 px at 30 fps); frames standing still inside steady turning 21 % → 5 %.
- Trade-off: after slow steady turning the list carries on a little longer (within 20 px about 185 ms after the last notch; fully settled about 350 ms). One constant (`ROTARY_TAU_MAX_MS`) if Shane wants it quicker.
- `RotaryGlideTest` rewritten (10 tests).

### Stage D: measuring on the optimised build
- `INPUT_LOGS` build flag: the input and frame logs in debug **and perfcheck** builds, never in release (CI reads the flag in each APK).
- New `ROTARY frame` log: every frame of a glide (time since the previous frame, distance, what's left, speed, smoothing).
- `rbsb-watch-perf` 1.2.0: a bezel section in every capture's summary, including **frames per second while gliding** (3 new tests, 30/30).

## 0.1.6-dev (Stages 1–2 complete; branch `claude/watch-0.1.6`, awaiting Shane's review, not merged)

Automated and emulator testing complete: `docs/TEST_REPORT_0.1.6-dev.md`. Not yet tested on the watch.

Approved by Shane on 9 Dec 2026 (A38). Version code 1_000_106. Nothing in this section changes what the app looks like.

### Stage 2a: instrumentation (measuring, no visible change)

- **Named trace sections** so a Perfetto trace shows where time goes:
  - each sky layer (gradient, stars, Sun and Moon, clouds, weather, lightning), the scene's step (`Sky.advance`) and the whole sky draw (`Sky.draw`);
  - each data builder (`Build.hours`, `Build.days` and so on);
  - each first-screen section (`Home.hourly` …) and each forecast row (`Row.hour`, `Row.day`);
  - each bezel glide (`Rotary.glide`) and each glide step (`Rotary.step`), plus the distance still to go.
- **Bezel glide log** (debug builds) now separates the glide's total time from the time it went on after the last bezel event it received, and from the time to the first movement (A38 condition 4). `rbsb-watch-perf` reports both; older logs are still read.
- **Stall log fix:** `SKY STALL` now names the weather being drawn at the time. Before, it could name the weather from when the sky started.
- **Debug logs** for each copy of the screen opened and closed (with the live count), and when the screen clock and the icon clock start and stop.

### Stage 2b: lifecycle (fewer wake-ups, one copy)

- **One copy of the app:** the screen is now `singleTop`. Opening the app while it's in front reuses it instead of stacking another copy. A plain reopening keeps what's shown; debug test options sent with a new request still apply.
- **The 15-second screen clock** runs only while the app is in front, and catches up at once when the app returns.
- **The icon clock** (12 updates a second) runs only while the app is in front **and** animated icons are on screen. Before, it also ran behind the sky and on screens with no icons. The icons look and move as before when visible.
- **Tests:** a new `LifecycleTimersTest` covers both clocks stopping in the background and carrying on without a jump, the debug options on a new request, and `singleTop` in the manifest.

### Stage 2c: screen content built off the main thread

- **`HomeModel`:** everything the first screen shows (the sky's words and conditions, Now, Hourly, Daily, Wind, Warnings, Moon, About) is worked out in one place. It changes at the same moments as before: the sky's words every 30 seconds; the forecast, Sun, Moon and wind each minute; the "Now" title and About lines with the clock.
- **`rememberBackgroundBuild`:**
  - the first picture is built at once, so screens open complete and unchanged;
  - every later update is built on a background thread and handed over whole;
  - an older build never replaces a newer one;
  - parts that haven't changed stay the same objects, so their rows aren't redrawn.
- **The clock no longer recomposes the whole app every 15 seconds.** Screens read the time from their background builders. The first screen redraws only when what it shows changes. The sky's clock is now given as a fixed offset (0 for live weather).
- **Detail screens** (all hours, a day, a warning, the Moon, the full-screen Moon) build their content the same way, each minute as before.
- **Tests:** `HomeModelTest`:
  - for six hours of 15-second ticks on several samples, every part equals what 0.1.5 showed at that tick;
  - unchanged parts stay the same objects;
  - the sky clock offset is correct;
  - an older build never overwrites a newer one;
  - nothing is rebuilt when nothing that matters changed.
- **Debug logs:** `BUILD home` (time and thread) and `COMPOSE home`. `sky-idle.sh` counts both.

### Stage 2d: one list item per row

- **Cause (Stage 0):** each first-screen section (Now, Hourly, Daily …) was one list item, so scrolling into a section built all its rows in one frame on the main thread.
- **Now** every title, row, card and gap is its own list item (`HomeItems.kt`):
  - **stable keys**: hours by their own time, days by date, warnings by id, sections by name;
  - **content types**, so the list builds rows ahead of time between frames and reuses the building blocks of rows that scrolled away.
- Each item draws exactly what its row drew inside its section before. **`HomeItemsPictureTest`** draws 0.1.5's section code and the new items for 7 samples (fresh, 5 hours old, warnings, thunder, largest, minimal, northern snow) on a round 432 px screen and requires **every pixel to match**.
- The Hours screen's rows have stable keys too (`HourRow.at`, the hour's own time, which is never shown).
- The debug `scrollTo` and the warnings chip go to the section's title, as before.
- **Visible difference to review:** the scroll position indicator now counts rows instead of whole sections, so its thumb size and position differ from 0.1.5 below the sky. Nothing in the list itself moves or looks different.
- **Tests:** `HomeItemsTest` checks every sample at five ages: keys unique, sections in order, the rows equal to the model's, icon rows typed for the icon clock.

### Stage 2e: one bezel path on every screen; a glide that keeps up

- **Cause (Stage 0):**
  - the glide moved 34 % of the remaining distance **per frame**, so when frames came late it stretched out in time and fell behind the hand;
  - the scroll was applied after the frame, so the list laid itself out twice;
  - the detail lists used Wear's own fling handler, so the two kinds of screen felt different and the detail lists couldn't be measured;
  - the activity's fallback queue was shared by every open list.
- **`RotaryGlide`:** each frame moves a share of the remaining distance worked out from **the time since the previous frame**. At 60 frames a second that's 34 %, as before, so a smooth watch feels the same; a late frame moves as far as the time that passed.
  - Every click's distance is scrolled in full.
  - At the top or bottom of the list, the rest is dropped and logged separately (`ROTARY boundary`).
  - Turning back takes effect on the next frame.
- **The scroll is applied inside the frame** (`withFrameNanos`).
- **One path on every screen:** the Hours, Day, Warning and Moon lists now use the same bezel handling as the first screen (`rotaryScrollableBehavior = null`).
- **The fallback events** (`RotaryInput`) go only to the list opened last that is still on screen. Clicks between screens wait for the next list instead of being lost.
- **Debug log, four layers:** delivered (`ROTARY window`), received (`ROTARY compose`/`activity`), moved (`ROTARY scrolled`, with total time, time after the last click, and first movement), and dropped at an end (`ROTARY boundary`).
- **Tests:**
  - `RotaryGlideTest`: the same share per frame as 0.1.5 at 60 Hz; 200 random runs of 30 clicks with frame times from 8 to 400 ms, every click scrolled in full; 30 Hz and late frames no slower in time, where 0.1.5 at 30 Hz took twice as long; reversal; ends reported; a 300 ms frame catches up.
  - `RotaryInputTest`: routing to the top list; clicks between screens kept.

### Stage 2f: cheaper sky drawing, same pixels

- **Rain:** each band's drops are drawn in one call instead of one call per drop (about 300 at a time in heavy rain at 432 px), with the same paint, lines and order.
- **The scene's clip** is a plain rectangle when the corners aren't rounded (the watch), instead of a new rounded-rectangle path every frame.
- **The readability shade's brush** is made once per screen size instead of every frame.
- **`SceneDrawParityTest`:** 0.1.5's drawing code, taken unchanged from git, and the new code draw every frame of 300 (1/30 s apart), for 10 weathers at 432, 450 and 498 px. **Every pixel must match.** A control proves a single moved raindrop is detected.
- **Measurement tools (debug builds only):**
  - `skyFrames` launch option: a still sky, the same on every run;
  - `sky-frames.sh`: still pictures of every weather from two builds, compared on a device's real graphics;
  - `sky-idle.sh`: can open a chosen weather and reports main-thread, RenderThread and drawing time per frame.

### Stage 2h: debug and perfcheck builds compared (same source)

- **The perfcheck build** (release code and settings, profileable, the test key) now also carries the sample weather and the test launch options (`BuildConfig.TEST_SAMPLES`), so it can be measured on an emulator, which has no phone. **Release builds still never contain sample weather:** CI now builds perfcheck and checks the sample files are in debug and perfcheck and absent from release.
- **`perf.yml` and `skyidle.yml`** can compare this branch's debug build with its perfcheck build (`compare=perfcheck`).
- **`perf.yml`** can record a Perfetto trace of the scrolling and print a summary (`trace=1`, `trace-summary.py`): main-thread frame times and the app's own named sections.

### Stage 2g: the detail level reacts only to the sky's own load, and changes without a jump

- **Cause (Stage 0):** frames that came late because the watch was busy with something else (building list rows, garbage collection) counted as the sky being too slow, so the detail could drop when the sky wasn't the problem. And every change of level rebuilt the sky from scratch, so the picture visibly jumped.
- **Now** the sky reads each frame's drawing time from Android (RenderThread and GPU). A frame counts as slow only if the sky's own work or its drawing took longer than a 30 fps frame. Frames that were merely late are counted as "external" and leave the level alone. Real overload still lowers the detail, as approved for Stage 2.
- **A level change no longer restarts the sky:**
  - the new cloud layout fades in over the old one (0.8 s, as for a weather change);
  - falling rain and snow keep falling while their number moves to the new count (drops leave at the bottom, or new ones come in from the top);
  - the stars stay until the scene is next rebuilt.

  A still sky (animations off) still changes at once.
- **The sky's frame log** gains two columns: external frames and drawing-time p90. An older log file is kept aside as `.old`.
- **Tests:** a 0.1.5 log file is kept aside, not mixed; late-but-cheap frames don't lower the level; slow drawing does; an hour with a 200 ms stall every 2 s never lowers it; a level change keeps every drop and star where it was, reaches the new count within 2 s, and comes back up from the top; snow too.

Created By Shane BlackbuRn

## Installer 1.0.2 and diagnostic utility 1.1 (Stage 1; branch `claude/watch-0.1.6`, not merged)

Approved by Shane on 9 Dec 2026 (A38).

- **Cause (found and reproduced on Shane's watch, 9 Dec):** the installer opened the app with a plain `am start -n`. Every later tap of the app's icon then added another copy of the app (40 were found; reproduced 1 → 4). The launcher's request (MAIN/LAUNCHER) gave 1 → 1.
- **Installer 1.0.2:** opens the app with the launcher's request. Checksum check, pairing and installing are unchanged.
- **Every script and workflow** that opens the app (beta install script, emulator scripts, `perfdiag.yml`) does the same.
- **New check `tests/launch-intent.sh`** fails if any plain launch comes back. It's proven to catch one.
- **New installer scenario 25.** The real-ADB emulator test now counts the copies after 3 launcher reopenings.
- **`rbsb-watch-perf` 1.1:**
  - launcher request in automatic mode;
  - the screen-awake setting is always restored (normal end, failure, Ctrl+C, hang-up);
  - activity counts before and after (it refuses to measure unless there's exactly 1);
  - full logcat saved; results packaged as a tested ZIP with SHA-256;
  - each mode's instructions match its test (bezel only, hands off, swipes only);
  - new `session` mode: the whole physical validation in one guided run, including the bezel click count;
  - new `battery start|end` routine: refuses on the charger, records the settings that must match between runs, reports the drop and the app's power use.
- **25 utility tests** with a simulated adb (`tests/perf-tests.sh`), including Ctrl+C and failure restoring the setting. The installer's 25 scenarios pass.

Created By Shane BlackbuRn

## 0.1.5-dev: the sky no longer pauses every 10 seconds (W3; branch `claude/watch-anim`, not merged)

Shane's report (6 Dec 2026): the watch sky repeatedly freezes and resumes.

- **Cause found in the code:** at the end of every 10-second measurement window the sky's frame loop waited until that window had been written to `sky-frame-timing.csv`. The write appended a line, then read the whole file back (up to 500 lines), and rewrote it once it was full. Each window therefore stopped the animation for as long as the watch's storage took: a periodic pause, in every weather.
- **Fix:** the window is handed to a low-priority background thread and the frame loop carries straight on. The append no longer reads the file back each time (the line count is kept in memory and re-checked if the file changed). The file still keeps exactly the last 500 windows.
- **Diagnostics (logcat, tag `RBSBSky`):** any frame arriving over 100 ms late is logged as `SKY STALL` with what else was going on (Moon or cloud pictures being made, garbage collections, weather kind, quality level, fades), so any remaining pause on the real watch can be traced to its cause.
- **Unchanged:** frame rate (30 fps; 20 in power saving), quality levels, clouds, rain, snow, stars, Sun, NASA Moon and atmosphere.
- Tests: two new unit tests (the background write; the count staying right when the file is removed or changed elsewhere). New emulator measurement `skyidle.yml` (before, after, before again; Wear OS 6 at 432 and 498 px, Wear OS 4 at 450 px).

Created By Shane BlackbuRn

## Diagnostic 1.0.2: what each bezel click actually moves (branch `claude/watch-perfdiag`, not merged)

Shane's bezel test with 1.0.1 (5 Dec 2026, 14:54): all 45 slow clicks reached the app, one `REL_WHEEL` each, each as a 136 px request, and none were lost on the way in. If the list still moves only on every second click, the loss is inside the app.

- **Debug builds only:** each bezel glide logs what it was asked to move, what the list really moved, its frames and its time (`ROTARY scrolled asked=… moved=… frames=… ms=…`). Release behaviour is unchanged.
- **The bezel summary** now counts the glides that moved the full distance, moved less, or didn't move, and adds asked, moved and glide time to every row of the timeline. Each glide is matched to the click it started from.
- Tested: synthetic folders (half the glides not moving are reported per click); shellcheck. The emulator run is in `perfdiag.yml`.

Created By Shane BlackbuRn

## Diagnostic 1.0.1: bezel timeline, correct frame budget, re-run summaries (branch `claude/watch-perfdiag`, not merged)

After Shane's first real-watch results (5 Dec 2026, 14:20). No app code changed.

- **Bezel timeline.** The raw hardware events are grouped into reports (one packet from the bezel per `SYN_REPORT`) and turns, and each turn is lined up with the app's own events. It shows which event kind arrives on every notch, and which notches never reach the app. The app log now uses the kernel's clock (`logcat -v monotonic`), the same clock as `getevent`, so the times line up exactly. Results from 1.0.0 are lined up by best fit, and the summary says so.
- **Frame budget from the display's refresh rate.** 1.0.0 used the shortest gap between frames, which gave 14.5 ms (69 Hz) on the 60 Hz watch and overstated the "over budget" share. It now reads the display's rate, and falls back to the commonest gap.
- **`summary <folder>`:** re-runs the summary on an earlier results folder without the watch, saved as `summary-1.0.1.txt`.
- **`inputinfo`:** records how Android's input system maps the bezel (sources, scroll axes, rotary settings). It takes a few seconds and needs nothing done on the watch. The bezel test records it too.
- Tested: shellcheck; synthetic folders on both clock formats; the budget on both paths; the emulator workflow runs all modes.

Created By Shane BlackbuRn

## Measuring on the real watch: the scrolling and bezel diagnostic (branch `claude/watch-perfdiag`, not merged)

Shane, 5 Dec 2026 (0.1.4-dev on his SM-R950): the bezel only scrolls on every second notch, and swiping is better than 0.1.3-dev but still slightly choppy. He asked for the actual bottleneck to be measured on the watch, not guessed. No app code changed in this step.

- **`installer/linux/rbsb-watch-perf`** (run from Linux Mint over ADB, using the installer's connection):
  - `bezel`: what each notch produces: the raw hardware events (`getevent`), and what reaches the app and through which path (the debug build logs every bezel event), with the scroll distance;
  - `debug` / `perfcheck` / any label: 20 seconds of scrolling: every frame's timing split into stages (start delay, input, composition, measure and layout, draw, render thread, GPU) and the biggest stage of the over-budget frames; Android's frame summary; a Perfetto system trace; garbage collections and skipped-frame warnings; CPU and memory;
  - `samsung`: Samsung's own Weather app measured the same way, as the target on the same watch.
- **The "perfcheck" build:** the release build's code and settings (not debuggable), profileable, with the test key and the `.dev` package. It measures whether running as a debug build is part of the lag. Never released.
- **`scripts/perf/analyse-trace.py`:** reads a trace: frame lengths, the main thread's running and waiting time, the biggest sections (composition, measure and layout, input, drawing), garbage collection, CPU frequencies, SurfaceFlinger's jank reasons.
- **Checked on a Wear OS 6 emulator** (`.github/workflows/perfdiag.yml`): all of it runs; the perfcheck build installs over the debug build, runs and isn't debuggable. On the emulator every bezel event reached the app through the fallback path, none through the list itself (the list didn't have input focus); the watch's own results decide what that means there.

Created By Shane BlackbuRn

## Smoother scrolling, and sunrise and sunset (branch `claude/watch-perf`, not merged)

From Shane's first tests with live weather on his Galaxy Watch6 Classic (5 Dec 2026): scrolling lagged, and sunrise and sunset weren't on the first screen. The approved design, the NASA Moon and the astronomy are unchanged.

### Performance
- **The animated weather icons share one clock.** Each icon used to run its own loop that asked for every display frame, though it changes only 12 times a second. Hourly and Daily show 13 of them (the "All 48 hours" screen 48), so the watch drew constantly, scrolling or not. Now one clock ticks 12 times a second with nothing in between, and the icons are redrawn without recomposing.
- **The sky and the icons hold still while the list moves** (finger or bezel), and carry on from the same moment when it stops. At rest they look and move as before.
- **The sky has its own layer.** Before, every scroll frame drew the whole sky scene again (clouds, rain, Sun, Moon); now scrolling only moves the finished picture. The icons have their own layers too.
- **The edge fade no longer uses an off-screen buffer.** It faded the list's own pixels, which redrew the whole list into extra memory every frame. It is now the screen's black drawn over the top and bottom edges: the same picture on the black background.
- **The bezel answers at once.** Turns used to queue up as separate 140 ms animations, so fast turning lagged behind the hand. Now each turn adds to one target and the list glides there, starting on the next frame.
- **Measured** before and after on the same Wear OS 6 emulator (432 px, rotating bezel), with the old build measured again afterwards to check the emulator stayed steady (`.github/workflows/perf.yml`, `scripts/emulator/scroll-perf.sh`):
  - **at rest on Hourly/Daily:** 280 frames drawn in 10 seconds and 31% CPU before; **3 frames and 1.9% CPU** after (the old build redrew the screen about 28 times a second for nothing);
  - **memory:** 77 MB before, 72 MB after;
  - **scrolling:** CPU 60% → 53%; janky frames about the same (26% to 30% both). Android's own frame report shows why: about 250 of the roughly 260 slow scrolling frames are slow in "issue draw commands", the emulator's software graphics (SwiftShader); only 15 to 24 are slow on the app's own thread. So the emulator can't show the scrolling gain; Shane's watch, with its real GPU, decides it.

### Added
- **Sunrise and sunset in the Now section** of the first screen (today's, from the forecast's day, so still right with older readings). In polar day or night: "Sun · Up all day" or "Down all day". They are still in the day and Moon screens too.

### Version
- **0.1.4-dev** (code 1000104), so it installs as an update over 0.1.3-dev.

### Documentation
- **7 days of forecast**, not 10: the phone's weather providers give 7 days, and Shane is happy with 7 (5 Dec 2026). The sync format still allows up to 10. Checklist and guides changed to match.

Created By Shane BlackbuRn

## Stage 3 review: version 0.1.3-dev (branch `claude/watch-installer`, not merged)

- Version **0.1.3-dev** (code 1000103). Shane's watch has 0.1.2-dev from the Phase B update test, and Android won't install an older version over a newer one, so the next beta from Stage 3 must be higher. The build check, the version test and the beta file names follow it.
- `docs/STAGE3_REVIEW.md`: what the Stage 3 pull request contains, the evidence, what the real watch hasn't checked yet, and the merge proposal. Nothing is merged until Shane approves.

Created By Shane BlackbuRn

## Linux Mint installer 1.0.1 (branch `claude/watch-installer`, not merged)

Phase A of the plan approved on 4 Dec 2026. Installer 1.0.0 is kept as the known-good fallback (installing its .deb goes back to it; tested).

- **Install connects first.** One confirmation window then says "Connected to Galaxy Watch (SM-R950)", names the file and its folder, shows the checked SHA-256, and offers **Install**, **Cancel** or **Choose another file**. The separate "Install this file?" question is gone (one click fewer). A damaged APK or a missing SHA256SUMS is still refused before anything is installed.
- **Check the connection** ends with **Install now**, which installs straight away over the same connection.
- **Diagnose a connection problem** in the menu: opens `rbsb-watch-diagnose` in a Terminal window. The diagnostic is now in the .deb (`/usr/bin/rbsb-watch-diagnose`, with a man page); the package also depends on `python3` and `iputils-ping` for it.
- "Nothing answers" messages now mention Samsung's **Turn off automatic Wi-Fi** and the diagnostic.
- The log records each confirmation and its answer.
- Tests: 24 scenarios (3 new: Check then Install now, Choose another file, Diagnose). Several existing scenarios had been passing with a leftover scripted click; corrected. The real-window walkthrough was updated and passes. Tested here: 1.0.0 → 1.0.1 upgrade with apt, the scenarios against the installed copy, then going back to 1.0.0.
- **Emulator sizes corrected:** the SM-R950 is 1.3", 432 × 432 px (the 47 mm is 480 × 480). The Wear OS 6 rotary emulator is now 432 px, labelled for the SM-R950; the Wear OS 5 rotary one (480 px) is labelled for the 47 mm. The installer's CI emulators are now 432 px. TEST_REPORT.md has a correction note; its earlier results are unchanged.
- `docs/REAL_WATCH_CHECKLIST.md` rewritten: every check has steps, an expected result and a result column; section 8 tests installer 1.0.1 on the watch.

Created By Shane BlackbuRn

## Linux Mint installer: proven on a real watch, and a connection diagnostic (4 Dec 2026, not merged)

- **First real-watch install succeeded** on Shane's Galaxy Watch6 Classic 43 mm (SM-R950) with installer 1.0.0: **Check the connection to the watch** (following the windows, pairing), then **Install or update RBSB-Weather Watch**. The beta runs on the watch. A free install, without Google Play. Earlier attempts that evening failed with `failed to connect` and `Failed: Unable to start pairing client`.
- Investigation: with Linux Mint 22's adb (34.0.4-debian), `Unable to start pairing client` means adb couldn't open a network connection to the pairing port at all (reproduced: a closed port gives exactly that; an answering port gives a pairing handshake instead). So it was a network/watch-state failure, not an adb or pairing incompatibility. Check and Install use the same connection code, so the success came from the watch's state at that moment (fresh ports, Wi-Fi up), not from the menu order.
- Samsung's Galaxy Watch guide asks for **Developer options → Turn off automatic Wi-Fi**; without it the watch can drop Wi-Fi and Wireless debugging switches itself off. Added to the installer's on-watch steps, INSTALLER_GUIDE.md, BETA_INSTALL.md and the user guide.
- New `installer/linux/rbsb-watch-diagnose` (not yet in the .deb): a terminal diagnostic that tests adb, this computer's network (VPN, interface), mDNS announcements, whether the watch's address is on the same network (route, ping, neighbour table), whether its ports answer (open / refused / timeout), then adb pair and connect, and says where it fails. Saves `~/rbsb-watch-diagnosis.txt` without the pairing code. Tested here for: ports answering, ports refused, a different network and a bad address; a router silently blocking devices could not be recreated here.
- `docs/REAL_WATCH_CHECKLIST.md` updated for the SM-R950 and the graphical installer.

Created By Shane BlackbuRn

## Linux Mint installer 1.0.0 (branch `claude/watch-installer`, not merged)

Approved by Shane on 4 Dec 2026 as step 1 of the Stage 3 completion plan: a free, simple graphical installer, so the Watch can be installed without Google Play and without the command-line problems of the first beta attempt. Nothing in the watch app changed.

- `installer/linux/rbsb-watch-installer`: a windowed installer (zenity) for Linux Mint 22 or newer.
  - Install or update, Check the connection, Remove, Turn off Wireless debugging, Help, Show the log, About ("Created By Shane BlackbuRn").
  - Finds the watch on the Wi-Fi by itself (Avahi), or asks for the port only; pairs with the 6-digit code; refuses anything that isn't a watch, so a phone is never touched.
  - Checks the APK against `SHA256SUMS` before installing; finds the APK in Downloads or Desktop by itself.
  - Plain-English messages for: wrong code, different Wi-Fi networks, watch asleep or Wireless debugging off, damaged APK, missing checksum, a build signed with a different key (offers remove and reinstall), an older version, storage full, an old watch, an old adb, timeouts.
  - Confirms the installed version afterwards, then opens the app on the watch.
  - Keeps a log (`~/.local/state/rbsb-watch-installer/installer.log`); the pairing code is never written to it.
- Packaged as `rbsb-watch-installer_1.0.0_all.deb` with a Menu entry, icon and man page; apt installs adb, zenity and avahi-utils with it. Lintian clean.
- `installer/linux/INSTALLER_GUIDE.md`: the beginner guide, with a troubleshooting table.
- Tests: 21 scenarios against a simulated watch; a keyboard-driven walkthrough of the real windows; a new **Linux installer** CI workflow that also installs, updates, checks and removes the real beta APK with real adb on Wear OS 4 and Wear OS 6 emulators.
- Not yet tested: wireless pairing with a real watch (an emulator can't do it), and the exact Samsung menu names on the Watch6 Classic.

Created By Shane BlackbuRn

## 0.1.0-dev private beta (branch `claude/stage-3-beta`, not merged)

The two Stage 3 branches put together for Shane's private beta, each still reviewable on its own:
- `claude/stage-3-weather-app`: the phone link (Data Layer listener, start-up read, refresh requests);
- `claude/stage-3-astro`: the Sun and Moon where they really are, and the sample-clock fix.

The beta is the development build: package `io.github.shanebl030glitch.rbsbweather.dev`, signed with the shared public test key, version 0.1.0-dev+debug. It installs on the watch only; the phone's RBSB-Weather 0.7.2 is not touched. Until the phone app sends weather (Android 0.8.0), it shows the built-in sample weather, always labelled **SAMPLE DATA**.

Added for the beta:
- `docs/BETA_INSTALL.md`: step-by-step installation from Linux Mint over Wi-Fi (pairing, connecting, installing, updating, removing, troubleshooting).
- `scripts/beta/install-watch-beta.sh`: installs, updates or removes the beta. It checks the APK's SHA-256 checksum, only ever talks to a device that reports itself as a watch (so a connected phone is never touched), and only installs or removes the `.dev` package. Tested on all five emulators with their real adb (check, install, remove, install again), and against a simulated phone, an unauthorised watch, two watches, a wrong checksum and an old adb.
- `docs/REAL_WATCH_CHECKLIST.md`: what to check on a real watch, with where the Sun and Moon should be for each sample.
- CI: on the beta branch the debug APK is also written into the log (with its size and checksum), and the emulators print the checksum of the APK they tested.

Created By Shane BlackbuRn

## 0.1.0-dev (Stage 3: the Sun and Moon correction, on `claude/stage-3-astro`)

Shane found (30 Nov 2026) that the Sun and Moon were astronomically wrong in every RBSB-Weather. The correction was approved on 2 Dec 2026: Android 0.7.3 first, then the Watch, then Desktop 2.5.2. It is on its own branch, stacked on Stage 3, so it can be reviewed apart from the phone link. The version is unchanged.

- **The Sun and Moon at their real positions:**
  - looking towards the equator, with the whole horizon across the round screen;
  - rising on the right in the Southern Hemisphere and on the left in the Northern;
  - with the seasons, and with polar day and night;
  - wrapping smoothly at the edge behind you: the copy at the far side is drawn only while the disc overlaps the seam, fading in (the first round pictures showed a faint glow copy at the far edge for an Auckland sunrise well clear of it).
  - Copied from Android 0.7.3 (`SkyPositions.kt`, `SkyProjection.kt`, the Sun and Moon drawing); the watch fits the projection to the circle.
- **The Moon lit as it really appears,** carried through the round projection. Its phase stays live, with the snapshot as the fallback (D10).
- **The Moon's parallax** (seen from the ground): up to 1° lower than before.
- **Daylight and twilight come from the Sun's real altitude;** cloud and rain drift use the same facing.
- **Fixed: sample skies showed no Sun or Moon.** The scene ran on the real clock, but a sample's sky is for its own moment. The sky now runs on the moment shown. Real phone data was not affected.
- **Tests:**
  - the shared reference (`sky_reference.json`, identical in all three repositories), with placements for the round 450 px screen and Moon turns;
  - the projection, including round-screen checks;
  - the lit side measured from the rendered Moon on the round screen;
  - round pictures of 50 fixed moments (printed in the CI log);
  - the old fixed-arc tests replaced.

## 0.1.0-dev (Stage 3: the weather app, in progress on `claude/stage-3-weather-app`)

Approved 28 Nov 2026 with decisions D1 to D10. The version is unchanged. Not merged.

- **First screen (D1):** one vertical scroll from the animated sky through Now, Hourly (6 hours, then all 48), Daily (tap a day), Wind, Warnings (tap a warning), Moon (tap for the Moon screen, tap again for full screen, D8) and About. Bezel, crown and touch all scroll; swipe right or Back returns.
- **Old data is never shown as current:** freshness states (45 min, 3 h, 12 h, end of forecast, D4), "Forecast for 15:00" and "Last known" labels, the age always shown; readings the forecast lacks are left out. The sky follows the place's real local time and, with old data, this hour's forecast.
- **Moon (D7 to D10):** 1024 px NASA textures; decoded textures released after scaling; phase, illumination and position calculated live with the shared Moon code, the phone's values as cross-check and fallback. Ported from the verification branch with its tests; that branch is not merged.
- **Data core:** a checked, atomically written cache; units and 12/24 h from the phone's settings; times in the place's zone with a label when the watch differs (D3); the refresh rule (once per 10 min, data over 45 min old).
- **Sample data (D2):** debug builds only, labelled SAMPLE DATA; release APKs contain none.
- **Fixed during Stage 3, found by the emulator tests:**
  - the Moon screen would have crashed on Wear OS 4 (an API 34 call);
  - open screens did not update after their first draw;
  - on 432 px the "No update since Sat 10:00" chip wrapped onto two lines and ran into the place name (seen in the milestone screenshots): the chip now stays on one line, names only the day for earlier days, and shrinks its text slightly for the longest 12-hour labels;
  - the round-screen check now also fails on overlapping text, and a failed fit now fails the run (before, it was only printed);
  - the first Back-button press did nothing on Wear OS 4 (the Back button now goes to back handling before the screen's input focus, through the window callback; lint rejected a first fix that used a restricted Activity call, and a second fix inside the Compose screen blanked the screen on Wear OS 6).
- **Tests:** 179 unit and render tests (Moon parity, data age, rows, screen text, cache with every Stage 1 sample); on every emulator, every screen and data state is screenshotted, plus round-screen fit, bezel, touch, back, animation stopping and the on-device Moon test.
- **The phone link** (`datalayer/`, `docs/DATA_LAYER.md`):
  - **Listener:** started by Play services for `/rbsb/v1/` items only, even with the app closed.
  - **Inbox:** every payload checked with the Stage 1 codecs and ordering rules; only reasons logged.
  - **When the app opens:** the start-up read of stored items, the phone's status (on the no-data screens with **Try again**, and in About), and the refresh request (45 minutes, at most once every 10, the limit kept on disk).
  - **Capabilities:** `rbsb_watch` and `rbsb_watch_v1` declared.
  - **CI:** fails on any requested permission or exported component outside a short list.
  - **Tests:** unit tests (`InboxTest`, `RefreshLimiterTest`), plus a Data Layer test on every emulator's real Play services (`DataLayerDeviceTest`).
- **Libraries (D6):** play-services-wearable 20.0.1, Wear Compose navigation; no new permissions; the debug-only test activity is kept unexported.

## 0.1.0-dev (Stage 2: animated sky, merged 28 Nov 2026, PR #3)

The animated sky, from sample data. The version is unchanged. See `docs/SKY.md`.

- **Sky first, About second (decision 7):** the sky is the first screen; swipe sideways to About.
- **The sky:** drawn by the scene code copied from RBSB-Weather for Android v0.7.2 (commit `cdf422d`; each file records its source and the watch's changes). The Android repository is unchanged.
  - Effects: wind-driven clouds, rain and splashes, drizzle, snow, fog, lightning, the Sun's arc, the Moon's phase and tilt, stars, day/night fades.
  - It reads the Stage 1 snapshot. The sync format is unchanged.
- **Moon (decision 1, option C):**
  - phase and illumination from the snapshot;
  - live position and tilt calculated on the watch;
  - rise and set from the snapshot when they span the moment shown.
- **Sample data (decision 2):** the Stage 1 valid samples are bundled at build time and labelled SAMPLE DATA. Tap or turn the bezel/crown to switch. Names are shortened on screens under 230 dp (432 px).
- **Animation:** 30 fps, only while the sky is on screen and the app is in front; it stops in the background and when the watch dims.
- **Quality levels (decision 3):**
  - High, Standard and Light change detail only; every effect stays at every level.
  - The level is chosen from measured frame times: the first 3 s, then every 10 s. Step down above 10% slow frames (over 33 ms or late); step up after 30 s with p90 work under 20 ms. Power-saving mode goes one level lower and caps at 20 fps.
  - The thresholds are adjustable (`QualityConfig`).
- **Frame timing:** each 10-second window is logged (`RBSBSky`) and kept in `sky-frame-timing.csv` (never more than the last 500 windows) for Stage 7. The latest is shown on About.
- **Memory:** one cloud sprite set (a cache of 40; the phone uses 96). 512 px Moon textures, about 147 KB (decision 5); NASA credit on About and in the docs.
- **Review fixes:**
  - The Sun stays bright: the readability shade is drawn under the Sun, Moon and clouds.
  - Rotary sample switching is confirmed on emulators. The test was sending its command in an old form; the app also passes on rotary events no view took.
  - The Moon was confirmed below the horizon in the clear-night sample.
  - The UseKtx lint warnings are gone.
- **Fixed in review:** the frame-timing file could grow to 600 windows between clean-ups although documented as 500; it now never holds more than 500, and the test checks this after every append.
- **Fixed during testing:** the screen opened with a 0.8-second fade from daytime blue (seen on night samples); it now opens directly on the sample's own sky.
- **Tests (decision 6):**
  - 132 unit tests (75 wear, 57 sync). The phone's scene, Moon (PyEphem reference) and safe-drawing tests are ported, plus new quality, frame-timing, Moon-horizon and sample tests.
  - Robolectric 4.18.1 render tests on SDK 36, test-only. Robolectric needs Java 21 for SDK 36, so CI runs the wear unit tests on Java 21; the app is still built for Java 17.
- **Emulator test:** sample label, tap and rotary switching, 10 sample screenshots, About credit, animation running while shown and stopped in the background, frame-timing windows, and three 6-second recordings.

## 0.1.0-dev (Stage 1: sync format v1, merged 28 Nov 2026)

Defines what RBSB-Weather for Android will send the watch. No weather features, no screen changes, and nothing is sent or received yet (watch receiver: Stage 3; phone side: Android 0.8.0, which needs approval).

- New `sync` module: plain Kotlin with **no Android dependencies**, so the phone app can later use an exact copy. The wear app depends on it, but no screen uses it yet.
- Sync format v1: weather snapshot (`/rbsb/v1/snapshot`), settings (`/rbsb/v1/settings`), refresh request (`/rbsb/v1/refresh`), capability names, gzip JSON, size limits. The largest snapshot is about 10 KB compressed (target under 20 KB).
- Snapshot contents as in plan v1.1 section 5, including Moon phase, illumination, tilt and rise/set times. Hourly wind is optional, falling back to the current wind. Warnings are what the phone shows after its own filters: the user's limits are included, muted ones are not.
- Six settings: temperature, wind and rain units, 12/24-hour clock, animations on/off, minimum warning level.
- Strict decoding: every payload is untrusted. A bad one is rejected with a reason, never a crash. The phone-side `encode()` refuses anything the watch would reject.
- Ordering: fetchedAt first, then sequence; a per-install `sourceId` handles phone reinstalls. Snapshots more than 10 minutes in the future are rejected.
- JSON Schemas (`sync/contract`), 77 sample files with expected results (`sync/samples`), `docs/SYNC_FORMAT.md`.
- Tests: 49 new unit tests, including a schema-against-code check (328 rule checks) and a mapping test using test-only copies of the Android 0.7.2 data classes (that repository is unchanged). `scripts/check-samples.py` is an independent Python check of the same samples.
- CI runs the sync tests, regenerates the samples to confirm they are up to date, and runs the Python check.
- Review fix: `place.timezone` must now be a real IANA time zone. Kotlin checks it against `java.time.ZoneId`'s database and the Python check against `zoneinfo` with the `tzdata` package, both with the same exclusion list (`sync/contract/timezone-rules.json`). Unknown names such as `Not/ARealZone` or `auto` are rejected as `BAD_VALUE`; wrong characters stay `BAD_FORMAT`. CI compares the full lists of accepted names from both. The Python check also now uses full matches for patterns, as Kotlin does (a trailing newline is no longer accepted). New: `TimeZoneTest` (7 tests), a 0.7.2 `auto` mapping test, 3 samples and 34 shared time-zone cases. The snapshot format is unchanged.

## 0.1.0-dev (Stage 0, merged 28 Nov 2026)

Project foundation only. No weather features.

- Scope clarified (plan v1.1): a standalone weather app, not a watch face. Documentation updated; watch-face key and references removed. No code changes were needed.

- Gradle project with a `wear` module: package `io.github.shanebl030glitch.rbsbweather`, minSdk 33 (Wear OS 4), targetSdk 36, versionCode 1000100.
- Minimal watch app shell: one About screen with the title, version and "Created By Shane BlackbuRn".
- Development builds signed with the shared public debug key and installed as `...rbsbweather.dev`. Release builds are unsigned.
- CI: unit tests, lint, 64-bit check, signing and package checks, debug APK with SHA256SUMS.
- Wear OS emulator set: Wear OS 4, 5, 6 and the newest available image, at 432 to 498 px, with and without rotary input.
- Signing gate 1 is an **automated signing identity check** (replaces the manual pairing checklist): verifies the published 0.7.2 signing history and flags; signs a throwaway probe for phone (A → B) and watch (key B + extracted public lineage, v3 only); on each of a phone emulator and a Wear OS 6 emulator, fails unless the system (`dumpsys`), the app (`PackageManager`, logged by the probe) and the APK file (`apksigner`) agree on the signer and history, then requires both devices to match. A self-test proves the comparison fails on disagreement.
- Watch signing decision (Option A): same signing history and flags as Android 0.7.2.
- CI: the app may define no custom permission except AndroidX's own.
- Backup and device transfer exclude all app data (the weather cache will come back from the phone).
- Docs: README, SIGNING, SDK levels, signing gate 1 checklist, user guide, transcript, test report with emulator screenshots.
