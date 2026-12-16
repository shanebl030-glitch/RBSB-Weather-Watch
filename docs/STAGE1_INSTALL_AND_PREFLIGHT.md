# Stage 1: install the reviewed test kit and run the read-only preflight

Created By Shane BlackbuRn · 16 Dec 2026 · RBSB-Weather Watch 1.0.0-rc1, test script 1.0.4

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
- **The development app** (`RBSB-Weather (dev)`, package `io.github.shanebl030glitch.rbsbweather.dev`) is updated from 0.1.8-dev to 1.0.0-rc1.
  - It is the same app and signing key, so this is an ordinary update: **its data stays** (cached weather, settings), and so does its Tile if you have it.
- **The test package** (`…rbsbweather.dev.test`) is added. It does nothing on its own; the script uses it during the later test.

**It doesn't change:**
- the production app (it isn't on the watch), your watch face or your other Tiles;
- your screen settings. The `check` itself changes nothing on the watch.

**Going back to 0.1.8-dev later:**
- **It is a downgrade.** The supported way is to uninstall the development app and reinstall 0.1.8-dev.
- **What uninstalling deletes:** the development app's data on the watch. Its weather and synced settings come back with the next phone sync; anything set only on the watch goes back to defaults.
- A forced downgrade that keeps the data isn't tested, and older code may misread newer data, so it isn't recommended.
- **The test script's backup doesn't cover this.** It only protects what the later test changes: the app's five data folders and three screen settings. It isn't a backup of the whole app as it is now.
- **What you'll need to go back:** the accepted 0.1.8-dev APK (from its earlier delivery and the handover). The 0.1.7-dev rollback point stays as it is.

**Never set these on your watch:** `RBSB_ANY_MODEL`, `RBSB_TILE_CONFIRMED`, `RBSB_RESTORE_CHOICE`, `RBSB_TEST_FAULT`. They exist only for the emulator self-test and the automatic tests. The commands below don't use them.

---

## Step 1: check the kit you downloaded

Put the kit and its `.sha256` file in your Downloads folder, then in a terminal:

```
cd ~/Downloads
sha256sum -c rbsb-tiletest-kit_1.0.0-rc1_script-1.0.4.zip.sha256
```

It must say `OK`. Then unpack it into a **new, empty** folder and check every file:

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

Copy this whole block into the terminal. It only reads, and saves everything to `~/stage1-before.txt`:

```
{
echo "== before install  $(date)"; adb version | head -1
echo "model: $(adb -s "$ADDR" shell getprop ro.product.model)"
echo "serial: $(adb -s "$ADDR" shell getprop ro.serialno)"
echo "system: $(adb -s "$ADDR" shell getprop ro.build.fingerprint)"
echo "-- development app:"; adb -s "$ADDR" shell dumpsys package io.github.shanebl030glitch.rbsbweather.dev | grep -E "versionCode|versionName|DEBUGGABLE" || echo "not installed"
echo "-- test package:"; adb -s "$ADDR" shell pm path io.github.shanebl030glitch.rbsbweather.dev.test || echo "not installed"
for k in "global stay_on_while_plugged_in" "system screen_off_timeout" "system font_scale"; do echo "setting $k = $(adb -s "$ADDR" shell settings get $k)"; done
echo "-- the development app's data folder:"; adb -s "$ADDR" shell run-as io.github.shanebl030glitch.rbsbweather.dev ls -a
echo "-- shell protocol v2:"; adb -s "$ADDR" features | tr ',' '\n' | grep -x shell_v2 || echo "MISSING"
echo "-- earlier test sessions on this PC:"; ls -d ~/rbsb-tiletest-2* 2>/dev/null || echo "none"
} 2>&1 | tee ~/stage1-before.txt
```

**Then on the watch:** swipe through your Tiles and note whether the **RBSB-Weather (dev)** Tile is there, and in which position. **Keep it**; nothing in this stage removes it. Add one line to the record (your own answer):

```
echo "Tile: RBSB-Weather (dev) is there, position 2   (or: not there)" | tee -a ~/stage1-before.txt
```

**Stop and send me the record before installing if:**
- the development app isn't 0.1.8-dev (`versionCode=1000108`);
- the data folder listing shows anything named `rbsb_restore_…`;
- `shell_v2` is MISSING;
- any `~/rbsb-tiletest-2…` folder exists. A test session has never been run, so there shouldn't be one.

## Step 4: install the two APKs, each bound to your watch

Each command checks the watch's serial number first and installs nothing if it differs:

```
cd ~/rbsb-tiletest-kit-1.0.4
[ "$(adb -s "$ADDR" shell getprop ro.serialno | tr -d '\r')" = "$SERIAL" ] && adb -s "$ADDR" install -r rbsb-weather-watch_1.0.0-rc1_debug.apk 2>&1 | tee ~/stage1-install.txt
[ "$(adb -s "$ADDR" shell getprop ro.serialno | tr -d '\r')" = "$SERIAL" ] && adb -s "$ADDR" install -r rbsb-weather-watch_1.0.0-rc1_tiletest.apk 2>&1 | tee -a ~/stage1-install.txt
```

- Each must end with `Success`.
- **If one says `INSTALL_FAILED_UPDATE_INCOMPATIBLE`** (a different signing key) **or `INSTALL_FAILED_VERSION_DOWNGRADE`:** stop. Don't uninstall anything; send me the message.
- **If nothing happens at all:** the serial number didn't match. Go back to step 2.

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

**Expected:**
- `versionCode=1009901` and `versionName=1.0.0-rc1+debug`, `DEBUGGABLE`;
- the test package's path;
- **the three settings exactly as before.**

**On the watch:**
1. Open **RBSB-Weather (dev)** from the app list.
2. Check the sky appears, and that About shows 1.0.0-rc1 (with `+debug`).
3. Check the Tile is still where it was.
4. Add a line:

```
echo "Watch: app opens, About says 1.0.0-rc1+debug, Tile still there (or what you saw)" | tee -a ~/stage1-after-install.txt
```

## Step 6: the read-only preflight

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

**Go back to 0.1.8-dev:** uninstall the development app, then install the accepted 0.1.8-dev APK, the same way as in step 4. As explained at the top, uninstalling deletes the development app's data on the watch (it refills from the phone), and its Tile has to be added again.

Do this only if you decide to; nothing in Stage 1 requires it.
