# Physical Tile warning-expiry test: guide

Created By Shane BlackbuRn · 14 Dec 2026, revised for script 1.0.1 (A52) · kit for the test in the G2 report §7.3, prepared under A51 (preparation only: Shane's approval relayed in issue #5, comment 7678212757). Script 1.0.1 makes backup and restoration fail-closed (A52, comment 7687680197); 1.0.2 checks every record and command it relies on (A53, comment 7690409642), and backs up a fifth folder that the test itself creates (A54, comment 7723371952); 1.0.3 commits each restoration's outcome in two steps, reports a kept choice as not exact, checks the test settings before timing, and gets the watch's own status for every copy (A55, comment 7725110994); 1.0.4 never relies on a saved outcome (a later `restore` always checks the watch again), keeps a positive record of the Tile, and binds every manual command to the verified watch (A56, comment 7760476137); 1.0.5 accepts the system's `lib` link on Samsung watches only when proven, and records the watch's clock properly (A59, comment 7819910218); 1.0.6 always shows what happened after Ctrl+C, and says "(not readable)" rather than guessing (A60, comment 7850693139); 1.0.7 never adds or removes a Tile on your watch, and bounds and checks every step of the timing (A62, approved by Shane on 19 Dec after James's review 7854198873).

**Nothing in this kit has been installed or run on your watch.** Installing and running it each need your go-ahead.

## What it tests

Whether an expired weather warning leaves the Weather Tile within 90 seconds on **your** Galaxy Watch6 Classic, when the Tile's next scheduled change is 20 minutes later (and, in shorter repeats, 60 seconds later). The emulator tests (G2 report §7.2) couldn't answer this for Wear OS 6.

**Every repeat also records the stale-data indicator:** when the amber "Updated" line appears after the test data turns 3 hours old. That result is reported separately.

## Safety

- **Development app only:** `io.github.shanebl030glitch.rbsbweather.dev`, the rc1 debug build. The script never addresses the production app.
- **The test warning lives only inside the development app's own storage** on your watch:
  - the place reads **"TEST DATA"** and the warning **"TEST - not a real warning"**;
  - nothing is sent anywhere, and no public alert system is involved;
  - the watch app has no notifications or vibration, so the test warning shows only on the development app's screens and its Tile.
- **Before the backup, the script stops the development app.** That changes what is running, not its data or your settings.
- **Backed up first; every record is checked as it is written and read back before anything changes.** If anything can't be recorded on your PC (a full disk, say), the script stops with nothing changed on the watch.
  - **Your screen settings** (stay awake on the charger, screen timeout, font size): each is read twice and must make sense.
  - **The development app's data:**
    - exactly five folders of its data folder: `files` (its weather and settings), `shared_prefs`, `databases`, `no_backup`, and `app_dxmaker_cache`;
    - `app_dxmaker_cache` isn't the app's data. Android's test runner, inside the test APK, creates it whenever the test package runs. Backing it up means the restore removes it again if the test created it, or puts it back exactly if it was already there;
    - `lib`, on Samsung watches, isn't the app's data either. The system creates it: a root-owned link to the installed app's native-library folder. The script accepts it only after proving exactly that (type, owner, its own label, and where it points), and never follows, copies or removes it. Anything else named `lib` stops the script;
    - every folder and file, with size, content, permissions, owner and security label;
    - if the backup doesn't match what is on the watch, the script stops and nothing is changed.
  - **This is not a whole-app backup.** The app's `cache` and `code_cache` (which Android manages and may clear itself) and any other storage are not included. The preflight refuses to start if the app's data folder holds anything else.
  - **If a new folder appears in the app's data folder during the test,** outside those five and the caches, the script leaves it alone and doesn't count restoration as complete (exit 3). This isn't expected; the folder would come from the app or Android, not from the test. See "Manual recovery".
- **Restored at the end, also if you stop it with Ctrl+C or close the terminal, and checked:**
  - **the app's data:**
    - the backup is checked again before use;
    - a copy is put on the watch beside the app's data and checked there;
    - it is swapped in by renaming folders, so the data being replaced is kept until the result is checked;
    - the result is checked file by file: content, size, permissions, owner and security label.
  - **the screen settings:** each one is read back.
  - **Ctrl+C is ignored while restoring,** so it can't be cut off half-way.
- **Fail-closed:**
  - anything that can't be put back and checked is listed;
  - its record stays on your PC, together with an overall "recovery pending" record that goes only when everything has been verified in one go;
  - the script ends with **exit code 3** and the command to finish it later.

  The restore only ever acts on the same watch, system build and development app the backup came from, and it checks the backup again before doing anything on the watch.
- **A later `restore` always checks the watch again.** With nothing pending, it doesn't rely on what was saved last time (a saved record can't prove it reached the disk). It checks the app's five folders and the three screen settings again, read-only (nothing on the watch is stopped, written or removed), and reports what it finds. The last saved outcome is shown as information only.
- **What "restored exactly" covers:** the development app's data in the five folders, and the three screen settings. The Tile can't be checked by any command, so it gets its own line:
  - on your watch (1.0.7): "your own Tile … you confirmed it is still in position 1 (date)", or "NOT yet confirmed still in place", which never counts as done;
  - "not added by this script";
  - "you confirmed it gone (date)" (only where the script added it: the emulator self-test, or a 1.0.6 record);
  - "confirmed by the emulator self-test" (never shown as a person's confirmation);
  - "not confirmed", or "unknown" if its record can't be read. These two never count as done, and `restore` asks again.
- **A later `restore` asks before replacing anything.** In a later session, if the app's data or your screen settings differ from the backup, it lists what differs and asks whether to **replace** them with the backup (`r`) or **keep** them (`k`). The difference may be the test's data, or ordinary use since then (a phone sync, say). Without an answer, nothing is replaced.
- **The development Tile (1.0.7): on your watch the script never adds or removes a Tile.** It uses your own RBSB-Weather (dev) Tile, where it already is (position 1):
  - before the backup the script presses Home, so after the backup it asks you to swipe to your Tile and press Enter (it waits up to 10 minutes);
  - if your Tile still isn't on screen, it stops and restores everything; it never adds one;
  - at the end it asks whether your Tile is still in position 1. Answering `y` completes it. `n`, no answer or no terminal leaves a pending manual step (exit 3), and `restore` asks again later;
  - that question comes before the final check of the app's data, because a swipe can wake the app.

  No command can check the Tiles carousel, so your answer is the record. Adding and removing a Tile is left to the emulator self-test (`RBSB_TILE_MODE=add`), which the script refuses on anything not identified as an emulator. An older (1.0.6) record that says a Tile was added never leads to a removal on your watch: the script asks you to check that the arrangement is as it was.
- **The results ZIP holds only:**
  - the results and log;
  - the Tile captures (test data);
  - the app's Tile log lines.

  It holds no other logs, no captures taken while the Tile wasn't on screen, and no app data. The backup stays in the `private` folder on your PC.

## What you need

- Your Linux PC with the RBSB-Weather Watch Installer (it provides adb).
- `python3-pil`: `sudo apt install python3-pil`.
- The watch on its charger, with wireless debugging connected, as for `rbsb-watch-perf`.
- About **3½–4 hours of timing, plus the backup and the restoration** (not a hard total). The timing deadline is 240 minutes on your PC's own clock: no repeat starts unless it can finish in time, and a repeat that meets the deadline ends there. Long repeats can only start just after an hour begins, because forecast-hour changes must stay out of their 25-minute window.
- **Stay within reach.** The script asks you two things (to show your Tile, and afterwards whether it is still in position 1), and you may need to stop it (see Step 3). It is not a leave-unattended test.

## The files

| File | What |
|---|---|
| `rbsb-weather-watch_1.0.0-rc1_debug.apk` | The rc1 development app (`.dev`, test key, debug) |
| `rbsb-weather-watch_1.0.0-rc1_tiletest.apk` | Its on-device test package (`.dev.test`) |
| `rbsb-watch-tiletest` | The PC script, 1.0.7 |
| `PHYSICAL_TILE_TEST_GUIDE.md` | This guide |
| `SHA256SUMS` | Checksums of all of the above |

**Keep the two APKs and `SHA256SUMS` together in one folder.** The script checks them and checks that the installed apps are byte-for-byte these files.

## Steps

**0. Check the files:** in the kit folder, run `sha256sum -c SHA256SUMS`.

**1. Install, only when you decide to.** This replaces your current development app (0.1.8-dev) with rc1, **keeping its data**: same package and key, and a higher version.

```
adb install -r rbsb-weather-watch_1.0.0-rc1_debug.apk
adb install -r -t rbsb-weather-watch_1.0.0-rc1_tiletest.apk
```

Your production app is not affected.

**2. Preflight.** This changes nothing on the watch:

```
bash rbsb-watch-tiletest check .
```

It must end with `PREFLIGHT OK`. It refuses, with the reason, if:
- the watch isn't an SM-R95x;
- the installed apps aren't exactly these APKs;
- the watch isn't on its charger;
- the battery is below 30 %;
- the development app's data holds a link or a file name the script can't handle safely;
- folders from an unfinished restore are still on the watch;
- the watch hasn't room for a safe restore.

**3. The test:**

```
bash rbsb-watch-tiletest run .
```

- After the backup it asks you to swipe to your **RBSB-Weather (dev)** Tile (position 1) and press Enter.
- Leave the watch on the charger, showing the Tile. Don't touch it until the script asks or says Done.
- **If a capture, the watch's clock or the connection keeps failing,** the script stops timing by itself, says why, and restores. Every repeat it couldn't watch properly is NOT OBSERVED, never a pass or a fail.
- **You can stop it at any time with Ctrl+C.** The restoration is then attempted automatically; it isn't guaranteed (the watch may be disconnected, for example). At the end it asks whether your Tile is still in position 1: look at the watch and answer `y` or `n`.
- **The exit status:**
  - 0: the scoped restoration is exact. That isn't a test pass; the result is in `summary.txt`.
  - 4: complete, but something was kept by your choice (not exact).
  - 1: stopped by an error, and restored.
  - 130: stopped with Ctrl+C, and restored.
  - 3: incomplete. Recovery is needed before any retry: run `restore`, or see "Manual recovery".

**4. Afterwards:** send `rbsb-tiletest-results.zip` and `rbsb-tiletest-results.zip.sha256` from the results folder (`~/rbsb-tiletest-<date>`). **The `private` folder stays on your PC;** you can delete it once you're happy.

**5. Going back to 0.1.8-dev,** if you want: Android doesn't install an older version over a newer one. That means uninstalling the development app, which clears its cache, and installing 0.1.8-dev again. The next phone sync refills it.

## Manual recovery (only if `restore` can't be used)

No script survives everything. A forced kill (`kill -9`), a power cut, or the PC failing in the middle of a step can leave restoration unfinished. `restore` normally picks it up from its records. **If your PC's disk is full,** free some space first. **If the results folder on your PC is lost,** or `restore` refuses because the watch, its system or the development app changed, put things back by hand:

1. **Screen settings:** the originals are in `private/originals` in the results folder. Without it:
   - Settings → Display → Screen timeout: your usual value;
   - turn "stay awake while charging" off in Developer options;
   - Settings → Display → Font size.
2. **The development Tile:** touch and hold it, then remove it.
3. **The development app's data, if `restore` refused:** connect the watch the backup came from, with the same system and development app, then run `restore` again. It only acts on that watch.
4. **Folders left from an interrupted restore** (`rbsb_restore_staging`, `rbsb_restore_old`, beside the app's data): `restore` removes them once the data are verified. The preflight refuses to start a new test while they exist.
5. **A folder that appeared during the test,** outside the backup (the script names it, and `restore` keeps ending with exit 3). The script never removes it. Deal with only that folder:
   **First, the watch's address:** `adb devices` lists it (for example `192.168.1.50:5555`). Check it is the watch the test ran on: `adb -s <address> shell getprop ro.serialno` must print the serial number in `private/identity` in the results folder (`ID_SERIALNO`). Every command below names the watch with `-s <address>`. The address changes after a reconnect, so check it again each time.
   1. **Look at it:** `adb -s <address> shell run-as io.github.shanebl030glitch.rbsbweather.dev ls -laR ./<folder>`.
   2. **Save a verified copy to your PC first:** `bash rbsb-watch-tiletest save-extra ~/rbsb-tiletest-<date> <folder>`. It refuses unsafe names (including any starting with `-`) and anything the backup handles. It finds the watch by its serial number. It copies with the watch's own exit status checked, compares every file with a listing taken on the watch, and stores the copy with its SHA-256 in the results folder's `private` folder. Nothing on the watch is changed.
   3. **Decide yourself** whether it should go. If so, remove **only that folder**, with the command `save-extra` printed. It checks the watch's serial number immediately before removing, and removes nothing if it differs:
      `[ "$(adb -s <address> shell getprop ro.serialno | tr -d '\r')" = "<serial>" ] && adb -s <address> shell run-as io.github.shanebl030glitch.rbsbweather.dev rm -r ./<folder>`

      The script never removes it itself.
   4. Run `restore` again.
6. **Last resort only,** if none of the above can be done: clear the development app's data (Settings → Apps → RBSB-Weather (dev) → Storage → Clear data).
   - **Warning:** this deletes everything in the app's data, including its caches and anything outside the five backed-up folders, unexpected data included. Save first (step 5.2).
   - Afterwards `restore` puts the five folders back if you answer `r`.

**Your production app is never involved,** in a test or in a recovery.

## Reading the result

| Outcome | Meaning |
|---|---|
| **PASS** | Valid repeat; the warning left the Tile within 90 s of its end |
| **FAIL** | Valid repeat; over 90 s, or never left |
| **NOT OBSERVED** | Not valid, with its reason (the Tile left the screen, the app was asked for the Tile meanwhile, the warning wasn't showing before timing, …). **Never counted as a pass** |

**Proposed minimum acceptance sample** (your decision): at least **3 valid long repeats, and 0 FAIL in any repeat**.
- This is a minimum sample, not a reliability guarantee.
- Any FAIL, long or short, is investigated before release.
- This tests the development build. The signed production APK still has its own G7 and G10b validation.

## How it ends (exit codes)

| Code | Meaning |
|---|---|
| 0 | Finished: the app's five data folders and your three screen settings are verified **exactly** as before (by a full restoration, or by a later read-only check); the Tile line says what is known about the Tile |
| **4** | Finished, but **not an exact restoration:** in a later `restore` you chose to keep the app's data or your screen settings as they were. The output names what was kept, and a later `restore` keeps saying so |
| 1 | Stopped by an error (the message says which); anything changed was restored and checked |
| 130 | Stopped by you; everything restored and checked |
| **3** | **Restoration incomplete** (also if your PC's disk filled up, or you didn't answer a replace/keep question). The last lines list what is still to put back. **The backup of the five folders and the three screen settings stays on your PC; on the watch, data replaced by the restore is kept in `rbsb_restore_old` until verified. Anything outside those five folders was not backed up.** Finish it with `bash rbsb-watch-tiletest restore ~/rbsb-tiletest-<date>`. That is safe to run as often as needed, and ends with 0 (or 4, if you kept something) once everything is checked |

## If something goes wrong

- **"STOPPED: …" before the test starts:** the message says what to fix. Nothing on the watch was changed.
- **Ctrl+C or a closed terminal:** everything is restored automatically. After Ctrl+C the stop message and the restoration result always appear on screen (1.0.6). If the terminal itself was closed, nothing can be shown there: the log (`results/log.txt`) and the records on the PC are what count, so read the last lines of the log, or run `restore`, which checks the watch again.
- **Exit code 3, the PC crashed, or the connection dropped:**
  - reconnect the watch (the installer's "Check the connection to the watch");
  - then run `bash rbsb-watch-tiletest restore ~/rbsb-tiletest-<date>`;
  - it finds the watch by its serial number, because the wireless-debugging address changes after a reconnect;
  - it won't act on a different watch, system build or development app.
- **The Tile keeps leaving the screen** (repeats NOT OBSERVED): that is a result in itself. Report it; it is not a failure of the app, but it isn't a pass either.

Created By Shane BlackbuRn
