# Stage 1: install the reviewed test kit and run the read-only preflight

Created By Shane BlackbuRn · 16 Dec 2026, revision 2: 18 Dec 2026, **revision 3: 19 Dec 2026** · RBSB-Weather Watch 1.0.0-rc1, test script **1.0.6** (steps 1–7 below are the historical 1.0.4 record)

> **STAGE 1 PASSED, 19 Dec 2026 10:26 NZDT:** the 1.0.6 read-only preflight ended `PREFLIGHT OK`, exit 0, with the watch's `lib` link verified (G2 report §7.3.11; James 7853808011, 7853891166). Nothing more in this document is to be run. Stage 2 is a separate proposal.

> **Revision 3, 19 Dec (A60):** steps 1–5 are done. Both APKs are installed and checked. The 1.0.4 preflight stopped at the system's `lib` link, and nothing was changed. James has reviewed the delivered 1.0.6 kit (7853445093). **The only step left in Stage 1 is the read-only preflight with the 1.0.6 kit, in the section [Resuming Stage 1: the 1.0.6 read-only preflight](#resuming-stage-1-the-106-read-only-preflight-revision-3).** It is run only after Shane explicitly authorises it. Don't reinstall anything; the installed APKs are the same bytes. **Steps 1–7 below are the historical 1.0.4 record: don't rerun them.**

> **Revision 2 (18 Dec):** your first attempt stopped correctly at step 3. The app on your watch is the accepted **0.1.8-dev+perfcheck** build, which isn't debuggable, so `run-as` can't read its data folder. That is expected, and nothing is wrong. This revision:
> - verifies the installed perfcheck APK's exact bytes instead;
> - records what can't be backed up, and why;
> - installs each APK on its own, checking for real success;
> - re-checks the watch just before the preflight;
> - lists every stop condition.
>
> **Don't continue past step 3 until James has reviewed this revision and you have confirmed you accept the data risk in step 3b.**

**Approved:** Stage 1 only, in issue #5, comment 7763223823 (your "I approval"), with James's safeguards in comment 7762664816.

**This stage does:**
1. Updates the development app on your watch to 1.0.0-rc1.
2. Adds the test package.
3. Runs the script's read-only `check`.

**Stop** at `PREFLIGHT OK`, or at the first thing that goes wrong, and send me the records (step 7). Nothing more is authorised: not the long warning-expiry test, not G2, nothing else.

You need about 20 minutes, your Linux Mint PC, and the watch on its charger, connected over wireless debugging.

---

## What this changes, and how you could go back

**It changes:**
- **The development app** (`RBSB-Weather (dev)`, package `io.github.shanebl030glitch.rbsbweather.dev`) is updated from **0.1.8-dev+perfcheck** (the build you accepted, `4c3236ce…decb`) to the 1.0.0-rc1 debug build.
  - **It is an ordinary in-place update:** same package, same shared debug signing key, higher version code (1000108 → 1009901). **Its data stays**, and so does its Tile.
  - **The two builds read the same files:** only three source files differ (diagnostic logging and a display flag), with no storage change. The app's manifest is identical, so the Tile's service is the same one. Neither build is shrunk or obfuscated.
  - **The one difference that matters here:** rc1 debug is *debuggable* (the test needs that, to back up and restore the app's data), and perfcheck isn't.
- **The test package** (`…rbsbweather.dev.test`) is added. It does nothing on its own; the script uses it during the later test.

**It doesn't change:**
- the production app (it isn't on the watch), your watch face or your other Tiles;
- your screen settings. The `check` itself changes nothing on the watch.

**Going back later:** the rollback target is the exact build on your watch now, **`rbsb-weather-watch_0.1.8-dev_perfcheck.apk`** (SHA-256 `4c3236cec7de582c2419514eacb52c7e532995f08c74357cfeeb1ebf8405decb`), not the 0.1.8-dev debug variant.
- **It is a downgrade.** The supported way is to uninstall the development app and reinstall 0.1.8-dev.
- **What uninstalling deletes:** the development app's data on the watch. Its weather and synced settings come back with the next phone sync; anything set only on the watch goes back to defaults.
- A forced downgrade that keeps the data isn't tested, and older code may misread newer data, so it isn't recommended.
- **The test script's backup doesn't cover this.** It only protects what the later test changes: the app's five data folders and three screen settings. It isn't a backup of the whole app as it is now.
- **What you'll need to go back:** the accepted perfcheck APK above (you have it locally). The 0.1.7-dev rollback point stays as it is. **Nothing in Stage 1 uninstalls, downgrades or clears anything.**

**Never set these on your watch:** `RBSB_ANY_MODEL`, `RBSB_TILE_CONFIRMED`, `RBSB_RESTORE_CHOICE`, `RBSB_TEST_FAULT`. They exist only for the emulator self-test and the automatic tests. The commands below don't use them.

---

## Resuming Stage 1: the 1.0.6 read-only preflight (revision 3)

**Only after Shane explicitly authorises this step.** It reads, and changes nothing: no install, no stopping the app, no backup or restore, no settings, and no timing. Your earlier records (`stage1-before.txt`, `stage1-install.txt`, `stage1-after-install.txt`, `stage1-preflight.txt`) stay as they are; this step writes new files with `-1.0.6` in their names.

### E1: check the 1.0.6 kit, and unpack it fresh

Put `rbsb-tiletest-kit_1.0.0-rc1_script-1.0.6.zip` and its `.sha256` file in your Downloads folder, then:

```
cd ~/Downloads
cat rbsb-tiletest-kit_1.0.0-rc1_script-1.0.6.zip.sha256
sha256sum -c rbsb-tiletest-kit_1.0.0-rc1_script-1.0.6.zip.sha256
```

1. The `cat` line must show exactly `7fd7820558295def5e92952e63cb576da8b0e16958655323ac3c475cf316474e`.
2. The check must say `OK`.

Then unpack it into a folder that doesn't exist yet. `mkdir` without `-p` fails if it does exist; if it fails, stop and tell me:

```
mkdir ~/rbsb-tiletest-kit-1.0.6 && cd ~/rbsb-tiletest-kit-1.0.6 && unzip ~/Downloads/rbsb-tiletest-kit_1.0.0-rc1_script-1.0.6.zip && sha256sum -c SHA256SUMS && cat SHA256SUMS
```

All four must say `OK`, and `SHA256SUMS` must list exactly these values:

```
28eb5a81f97650625604ee4741a07abd70a50dfbba1b829b0b9d77b869ec23db  PHYSICAL_TILE_TEST_GUIDE.md
ef3bd94d878c2f8a13a052d9a4b071bf65b4592baf3e234eb2945480c25ccd78  rbsb-watch-tiletest
950f2a4335c7b6413aacc76d14f3c2d007cc9b124a4f7e134c6d7618900d025a  rbsb-weather-watch_1.0.0-rc1_debug.apk
c7d4ee369ee281eec364ee39e21f917cf723a0353d5ffe268ad0ddbd22a7a83b  rbsb-weather-watch_1.0.0-rc1_tiletest.apk
```

**Anything else:** stop.

### E2: connect, and name the watch

1. Put the watch on its charger.
2. In the RBSB-Weather Watch Installer, choose **Check the connection to the watch**.
3. Then run `adb devices` and set your own values: the watch's current address, and the serial number you recorded at the start of Stage 1.

```
adb devices
ADDR=the-address-shown
SERIAL=your-recorded-serial-number
```

Then check it is the same watch:

```
same_watch() {
  [ -n "$ADDR" ] && [ -n "$SERIAL" ] || { echo "STOP: ADDR or SERIAL is empty"; return 1; }
  s=$(adb -s "$ADDR" shell getprop ro.serialno) || { echo "STOP: the watch didn't answer"; return 1; }
  [ "$(printf '%s' "$s" | tr -d '\r')" = "$SERIAL" ] || { echo "STOP: not the same watch"; return 1; }
  echo "same watch"
}
same_watch
```

**Only continue on `same watch`.**

### E3: the preflight (read-only)

```
cd ~/rbsb-tiletest-kit-1.0.6
[ -e ~/stage1-preflight-1.0.6.txt ] && echo "STOP: ~/stage1-preflight-1.0.6.txt already exists, tell me" || {
  same_watch && {
    RBSB_SERIAL="$ADDR" bash ./rbsb-watch-tiletest check ~/rbsb-tiletest-kit-1.0.6 2>&1 | tee ~/stage1-preflight-1.0.6.txt
    echo "exit status: ${PIPESTATUS[0]}" | tee -a ~/stage1-preflight-1.0.6.txt
  }
}
```

**The result:**
- **Exit status `0`:** it ends with `PREFLIGHT OK. Nothing was changed on the watch.`, after a `lib:` line that says "the system's native-library link, verified".
- **Exit status `1`:** it ends with `STOPPED: …`. Nothing was changed. **Don't retry, change settings, or touch `lib`** (don't follow, open or remove it). Send me the output.
  - The most likely stop is `lib (… label … differs from the app data folder's …)`. Nobody has yet shown, on a real watch, that the link's label equals the folder's; this run is what shows it.
- **Exit status `130` (Ctrl+C) or `2` (usage):** nothing was changed. Send me the output.

**Stop after this step, whatever the result.** The long warning-expiry test is Stage 2 and needs your separate approval.

A note for later stages, not this one. When a test that changes the watch is stopped (Ctrl+C, an error, a lost connection), the script **attempts** the restoration automatically, but it can't be guaranteed: the watch may be disconnected, for example. Exit `3` means the restoration is incomplete and recovery is needed: run `rbsb-watch-tiletest restore <results folder>`, or follow the guide's "Manual recovery". If the terminal was closed, the results folder's `log.txt` and its records are what count.

### E4: what to send me

- **Send in the chat:**
  - `~/stage1-preflight-1.0.6.txt`;
  - `results/log.txt` from the new `~/rbsb-tiletest-<date-time>` folder this run created. **Not** its `private` folder.
- **Not on GitHub:** these contain your watch's serial number and network address. I'll post a summary to issue #5 with the serial number, address and install folders masked.

---

## Historical record: Stage 1 with script 1.0.4 (done; don't rerun)

## Step 1: check the kit you downloaded

Put the kit and its `.sha256` file in your Downloads folder, then in a terminal:

```
cd ~/Downloads
sha256sum -c rbsb-tiletest-kit_1.0.0-rc1_script-1.0.4.zip.sha256
```

It must say `OK`, and the value in that `.sha256` file must be the reviewed kit's digest, `95e5a4c0067bda21330eb1de2232d6caef4f85606dfb3b65848d6dac045bc2a0`:

```
cat rbsb-tiletest-kit_1.0.0-rc1_script-1.0.4.zip.sha256
```

Then unpack it into a **new, empty** folder and check every file:

```
mkdir ~/rbsb-tiletest-kit-1.0.4
cd ~/rbsb-tiletest-kit-1.0.4
unzip ~/Downloads/rbsb-tiletest-kit_1.0.0-rc1_script-1.0.4.zip
sha256sum -c SHA256SUMS
```

All four lines must say `OK`. The expected values:
- development APK `950f2a43…025a`;
- test APK `c7d4ee36…a83b`;
- script `5db40738…7bd7`;
- guide `dcf9388d…bff`.

**Anything else:** stop.

## Step 2: connect, and find your watch's address

1. Put the watch on its charger.
2. In the RBSB-Weather Watch Installer, choose **Check the connection to the watch**.
3. Then in the terminal:

```
adb devices
```

Note the watch's line, for example `192.168.1.50:5555   device`, and set it (use your own address):

```
ADDR=192.168.1.50:5555
adb -s "$ADDR" shell getprop ro.product.model
adb -s "$ADDR" shell getprop ro.serialno
```

- The model must be `SM-R950`.
- Write down the serial number, then set it too (your own value):

```
SERIAL=your-serial-number
```

**Every command from here names the watch with `-s "$ADDR"`.** If the connection drops, the address changes: run `adb devices` again, set `ADDR` again, and check `ro.serialno` still matches `SERIAL`.

## Step 3: record how things are now (read-only)

Copy this whole block into the terminal. It only reads, and saves everything to `~/stage1-before.txt`. Set `PERFAPK` to where your accepted perfcheck APK is.

The block also copies the installed app's APK file from the watch to compare its bytes. That works without debugging, and changes nothing on the watch.

```
PERFAPK=~/path/to/rbsb-weather-watch_0.1.8-dev_perfcheck.apk
{
echo "== before install  $(date)"; adb version | head -1
echo "model: $(adb -s "$ADDR" shell getprop ro.product.model)"
echo "serial: $(adb -s "$ADDR" shell getprop ro.serialno)"
echo "system: $(adb -s "$ADDR" shell getprop ro.build.fingerprint)"
echo "-- development app:"; adb -s "$ADDR" shell dumpsys package io.github.shanebl030glitch.rbsbweather.dev | grep -E "versionCode|versionName|DEBUGGABLE" || echo "not installed"
echo "-- installed APK compared with the accepted perfcheck APK:"
P=$(adb -s "$ADDR" shell pm path io.github.shanebl030glitch.rbsbweather.dev | tr -d '\r' | sed -n 's/^package://p' | grep base.apk)
adb -s "$ADDR" pull "$P" /tmp/installed-dev.apk > /dev/null && echo "pulled: status $?"
echo "installed: $(sha256sum < /tmp/installed-dev.apk | cut -d' ' -f1)"
echo "accepted:  $(sha256sum < "$PERFAPK" | cut -d' ' -f1)"
echo "expected:  4c3236cec7de582c2419514eacb52c7e532995f08c74357cfeeb1ebf8405decb"
rm -f /tmp/installed-dev.apk
echo "-- test package:"; adb -s "$ADDR" shell pm path io.github.shanebl030glitch.rbsbweather.dev.test || echo "not installed"
for k in "global stay_on_while_plugged_in" "system screen_off_timeout" "system font_scale"; do echo "setting $k = $(adb -s "$ADDR" shell settings get $k)"; done
echo "-- shell protocol v2:"; adb -s "$ADDR" features | tr ',' '\n' | grep -x shell_v2 || echo "MISSING"
echo "-- earlier test sessions on this PC:"; ls -d ~/rbsb-tiletest-2* 2>/dev/null || echo "none"
} 2>&1 | tee ~/stage1-before.txt
```

(The first version also listed the app's data folder with `run-as`. On this perfcheck build that isn't possible; see step 3b.)

**Then on the watch:** swipe through your Tiles and note whether the **RBSB-Weather (dev)** Tile is there, and in which position. **Keep it.** Add one line (your own answer):

```
echo "Tile: RBSB-Weather (dev) is there, position 2   (or: not there)" | tee -a ~/stage1-before.txt
```

**Stop here (install nothing) and send me the record if any of these is true:**
- any command above printed an error, or the record is unclear;
- the model isn't `SM-R950`, or the serial differs from step 2;
- the app isn't `versionCode=1000108` with `versionName=0.1.8-dev+perfcheck`;
- **the three checksums `installed`, `accepted` and `expected` aren't all the same;**
- the test package is already installed;
- `shell_v2` is MISSING;
- any `~/rbsb-tiletest-2…` folder exists;
- you aren't sure where the Tile is.

## Step 3b: the data that can't be backed up first (your decision)

**What can't be done:**
- The perfcheck build isn't debuggable, and the app doesn't allow Android backups (`allowBackup="false"`).
- So **its current data on the watch can't be listed, copied or backed up before the update**: not by `run-as`, not by `adb backup`, not by this script.
- (The test's own backup comes later, once the debuggable rc1 build is installed.)

**What that data is:** the cached weather and its refresh record (in the app's `weather` folder), plus the app's own small files (sky timing statistics, AndroidX's install record). The app keeps no other data of yours.

**Why the risk is small:**
- An app update is all-or-nothing: either it succeeds and the data stays where it is, or it fails and the old app stays.
- The rc1 build reads that data with the same code.

**The worst case:** something unexpected makes the update unusable for that data. The weather and the synced settings come back with the next phone sync, and the statistics are rebuilt.

**Before step 4:** confirm (to me, or to James on issue #5) that you accept this. Then add:

```
echo "Accepted: the perfcheck build's data can't be backed up before the update" | tee -a ~/stage1-before.txt
```

## Step 4: install the two APKs, one at a time

**Run each block on its own, and read its result before starting the next.** A line copied into a log isn't proof that adb succeeded, so each block prints adb's own exit status.

**First the development app.** The serial number is checked immediately before:

```
cd ~/rbsb-tiletest-kit-1.0.4
if [ "$(adb -s "$ADDR" shell getprop ro.serialno | tr -d '\r')" = "$SERIAL" ]; then
  adb -s "$ADDR" install -r rbsb-weather-watch_1.0.0-rc1_debug.apk > /tmp/i1.txt 2>&1; echo "adb exit status: $?" >> /tmp/i1.txt
else echo "SERIAL MISMATCH - nothing installed" > /tmp/i1.txt; fi
cat /tmp/i1.txt | tee ~/stage1-install.txt
```

- **Continue only if** the output contains `Success` **and** `adb exit status: 0`.
- **Anything else** (`INSTALL_FAILED_…`, any other status, a serial mismatch): **stop.** Don't retry, don't uninstall; send me the output.

**Then the test package**, only after that:

```
if [ "$(adb -s "$ADDR" shell getprop ro.serialno | tr -d '\r')" = "$SERIAL" ]; then
  adb -s "$ADDR" install -r rbsb-weather-watch_1.0.0-rc1_tiletest.apk > /tmp/i2.txt 2>&1; echo "adb exit status: $?" >> /tmp/i2.txt
else echo "SERIAL MISMATCH - nothing installed" > /tmp/i2.txt; fi
cat /tmp/i2.txt | tee -a ~/stage1-install.txt
```

The same rule: `Success` **and** status 0, or stop.

## Step 5: check the result

```
{
echo "== after install  $(date)"
adb -s "$ADDR" shell dumpsys package io.github.shanebl030glitch.rbsbweather.dev | grep -E "versionCode|versionName|DEBUGGABLE"
adb -s "$ADDR" shell pm path io.github.shanebl030glitch.rbsbweather.dev.test
for k in "global stay_on_while_plugged_in" "system screen_off_timeout" "system font_scale"; do echo "setting $k = $(adb -s "$ADDR" shell settings get $k)"; done
adb -s "$ADDR" shell run-as io.github.shanebl030glitch.rbsbweather.dev ls -a
} 2>&1 | tee ~/stage1-after-install.txt
```

**Stop if** any of these isn't as expected, a setting changed, or the Tile has gone.

**Expected:**
- `versionCode=1009901` and `versionName=1.0.0-rc1+debug`, `DEBUGGABLE` (new: the perfcheck build wasn't);
- the test package's path;
- **the three settings exactly as before** (yours were 0 / 60000 / 1.0);
- **the app's data folder can now be listed:** expect `files` and the system caches. Its contents carried over from perfcheck.

**On the watch:**
1. Open **RBSB-Weather (dev)** from the app list.
2. Check the sky appears, and that About shows 1.0.0-rc1 (with `+debug`).
3. Check the Tile is still where it was.
4. Add a line:

```
echo "Watch: app opens, About says 1.0.0-rc1+debug, Tile still there (or what you saw)" | tee -a ~/stage1-after-install.txt
```

## Step 6: the read-only preflight

First check, once more, that it's the same watch:

```
[ "$(adb -s "$ADDR" shell getprop ro.serialno | tr -d '\r')" = "$SERIAL" ] && echo "same watch" || echo "STOP: not the same watch"
```

Only if it says `same watch`:

```
cd ~/rbsb-tiletest-kit-1.0.4
RBSB_SERIAL="$ADDR" bash ./rbsb-watch-tiletest check ~/rbsb-tiletest-kit-1.0.4 2>&1 | tee ~/stage1-preflight.txt
echo "exit status: ${PIPESTATUS[0]}" | tee -a ~/stage1-preflight.txt
```

**What it checks:**
- the kit's checksums, and that the installed apps are byte-for-byte these APKs;
- shell protocol v2, the watch model, that the app is a debug build;
- that the watch is on the charger with at least 30 % battery;
- the clock, screen capture, the app's data folder (only the five expected folders and the system caches, nothing unsafe, no leftovers from a restore);
- free space on the watch and on this PC.

**It must end with `PREFLIGHT OK. Nothing was changed on the watch.` and `exit status: 0`.**

- **If it stops with `STOPPED: …`:** don't change anything and don't retry with other settings. Send me the output.
- **Either way, stop here.** The long test is Stage 2 and needs your separate approval.

## Step 7: what to send me

Send these four files from your home folder: `stage1-before.txt`, `stage1-install.txt`, `stage1-after-install.txt` and `stage1-preflight.txt`. The preflight also leaves a folder `~/rbsb-tiletest-<date>`; send its `results/log.txt` too, but **not** its `private` folder.

**Privacy:** these records contain your watch's serial number and network address. **Send them to me here in the chat, not on GitHub.** I'll post a summary to issue #5 with the serial number and address masked, for James's review.

---

## If you need to undo Stage 1

**Remove the test package** (harmless; it holds no data of yours):

```
[ "$(adb -s "$ADDR" shell getprop ro.serialno | tr -d '\r')" = "$SERIAL" ] && adb -s "$ADDR" uninstall io.github.shanebl030glitch.rbsbweather.dev.test
```

**Go back to 0.1.8-dev+perfcheck** (`4c3236ce…decb`, the build you have now): that is a downgrade. It means uninstalling the development app and installing that APK, which deletes the development app's data on the watch (it refills from the phone), and its Tile has to be added again. **Not part of Stage 1, and not recommended without a separate decision.**

Do this only if you decide to; nothing in Stage 1 requires it.
