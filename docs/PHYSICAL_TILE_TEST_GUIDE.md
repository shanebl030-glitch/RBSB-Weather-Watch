# Physical Tile warning-expiry test: guide

Created By Shane BlackbuRn · 14 Dec 2026 · kit for the test proposed in the G2 report §7.3, prepared under A51 (preparation only: Shane's approval relayed in issue #5, comment 7678212757).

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
- **Backed up first and restored at the end, even if you stop it with Ctrl+C or close the terminal:**
  - your screen settings (stay awake on the charger, screen timeout, font size);
  - the development app's data (weather cache, settings).

  The restore is checked file by file. If the PC itself crashes, `rbsb-watch-tiletest restore <results folder>` does it later.
- **If the script adds the development Tile itself, it removes it at the end.** If you add it by hand, remove it by hand afterwards if you wish. The script doesn't touch your other Tiles.
- **The results ZIP holds only:**
  - the results and log;
  - the Tile captures (test data);
  - the app's Tile log lines.

  It holds no other logs, no captures taken while the Tile wasn't on screen, and no app data. The backup stays in the `private` folder on your PC.

## What you need

- Your Linux PC with the RBSB-Weather Watch Installer (it provides adb).
- `python3-pil`: `sudo apt install python3-pil`.
- The watch on its charger, with wireless debugging connected, as for `rbsb-watch-perf`.
- About **3½–4 hours**. Long repeats can only start just after an hour begins, because forecast-hour changes must stay out of their 25-minute window.

## The files

| File | What |
|---|---|
| `rbsb-weather-watch_1.0.0-rc1_debug.apk` | The rc1 development app (`.dev`, test key, debug) |
| `rbsb-weather-watch_1.0.0-rc1_tiletest.apk` | Its on-device test package (`.dev.test`) |
| `rbsb-watch-tiletest` | The PC script, 1.0.0 |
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
- the battery is below 30 %.

**3. The test:**

```
bash rbsb-watch-tiletest run .
```

- If it asks, swipe to the **RBSB-Weather (dev)** Tile and press Enter. Add the Tile from the watch's Tiles editor first if it isn't there.
- Leave the watch on the charger, showing the Tile. Don't touch it until the script says Done.
- **You can stop it at any time with Ctrl+C;** it restores everything first.

**4. Afterwards:** send `rbsb-tiletest-results.zip` and `rbsb-tiletest-results.zip.sha256` from the results folder (`~/rbsb-tiletest-<date>`). **The `private` folder stays on your PC;** you can delete it once you're happy.

**5. Going back to 0.1.8-dev,** if you want: Android doesn't install an older version over a newer one. That means uninstalling the development app, which clears its cache, and installing 0.1.8-dev again. The next phone sync refills it.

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

## If something goes wrong

- **"STOPPED: …":** the message says what to fix. Nothing past the backup is changed until the preflight passes.
- **Ctrl+C or a closed terminal:** everything is restored automatically. Check the last lines of the log.
- **The PC crashed or lost the connection mid-test:** reconnect, then run `bash rbsb-watch-tiletest restore ~/rbsb-tiletest-<date>`.
- **The Tile keeps leaving the screen** (repeats NOT OBSERVED): that is a result in itself. Report it; it is not a failure of the app, but it isn't a pass either.

Created By Shane BlackbuRn
