# Phase B: can the watch install a verified update of itself?

RBSB-Weather for Galaxy Watch. Created By Shane BlackbuRn

Approved by Shane on 4 Dec 2026 for **testing only**: the install-updates permission is allowed in this test, with proper checksum and signature verification. Everything here is on the branch `claude/update-feasibility`, in **debug builds only**. It is never merged into Stage 3 and never released.

## What this test answers

1. Can RBSB-Weather Watch, on a real Galaxy Watch6 Classic, hand an update of itself to Android's installer?
2. Does Wear OS have an "install unknown apps" screen for allowing that, or does it have to be allowed through adb?
3. Does Android show its own confirmation, and does cancelling it leave the app unchanged?
4. Is the app's data kept through the update?

**What it does not answer:** whether the phone can deliver the file over Bluetooth / the Data Layer. Here the file is copied from Linux Mint. Phone delivery is tested separately, after Android 0.8.0 exists. Linux Mint stays the free install and update method whatever the result.

## The checks before anything is installed (all mandatory)

| Check | Refused when |
|---|---|
| File size | empty, or over 80 MB |
| SHA-256 checksum | no checksum file, a malformed one, or a mismatch |
| Same app | a different package name, or not a readable app |
| Newer version | the same or an older version |
| Same signing key | a different, extra or unreadable signing certificate |

Every check is always shown. **Install** is offered only when all five pass. The checks run again on the exact bytes just before installing, and the bytes written to Android's installer are hashed again. Android then shows its own confirmation (required on Wear OS 4 and later), and refuses a different key a second time.

## The test files

| File | Expected |
|---|---|
| `update-test_0.1.2-dev_good.apk` | all checks pass; Install offered |
| `update-test_0.1.2-dev_bad-checksum.apk` | refused: checksum |
| `update-test_0.1.2-dev_other-key.apk` | refused: signing key (re-signed with a throwaway key) |
| `update-test_0.1.2-dev_no-checksum.apk` (CI only) | refused: checksum |
| `update-test_0.1.0-dev_older.apk` (CI only) | refused: version |
| `update-test_0.1.2-dev_other-app.apk` (CI only) | refused: package |

## On your watch (about 20 minutes)

You need the RBSB-Weather Watch Installer 1.0.1, and these 10 files **all in your Downloads folder** (no subfolder needed):
- `rbsb-weather-watch_0.1.1-dev-updatetest_debug.apk` and its `.sha256` (it doesn't replace your existing SHA256SUMS);
- `rbsb-update-test.sh`;
- `update-test_0.1.2-dev_good.apk`, `update-test_0.1.2-dev_bad-checksum.apk`, `update-test_0.1.2-dev_other-key.apk`, each with its `.sha256`;
- `KIT-SHA256SUMS`.

The script copies only the `update-test_*` files to the watch.

1. **Install the test build.** Installer → **Check the connection to the watch** → **Install now**. If it lists several files, choose `rbsb-weather-watch_0.1.1-dev-updatetest_debug.apk`.
   - Expected: "Update (now 0.1.0-dev+debug; its settings are kept)", then Done. RBSB-Weather opens and looks exactly as before.
2. **Open "RBSB update test"** from the watch's app list (a second icon, only in this test build).
   - Expected: "Installed: 0.1.1-dev+debug" and a **Data marker** like `M-1a2b3c4d`. **Write the marker down.**
3. **Copy the test files.** Open a Terminal and run: `bash ~/Downloads/rbsb-update-test.sh` (about 2 minutes over Wi-Fi; keep the watch awake)
   - Expected: "Copied 6 test files to the watch" (3 apps and their checksums).
4. On the watch, in RBSB update test, tap **Look again** and scroll.
   - Expected: the **good** file has five green ✓ and an **Install 0.1.2-dev+debug** button; **bad-checksum** shows ✗ checksum; **other-key** shows ✗ signing key; neither has an Install button.
5. **Allow installing updates:** tap **Allow installing updates**.
   - If a settings screen opens: turn on **Allow from this source**, go back, tap **Look again**.
   - If it says the watch has no such screen: in the Terminal run `bash ~/Downloads/rbsb-update-test.sh --allow`, then tap **Look again**.
   - Expected: "Installing updates: allowed". **Note which way it worked.**
6. **Cancel once:** tap **Install 0.1.2-dev+debug**, then **Install** on the next screen. Android shows its own confirmation: tap **Cancel** (or ✗).
   - Expected: "Cancelled: nothing was changed"; still 0.1.1-dev.
7. **Install:** tap **Install 0.1.2-dev+debug**, **Install**, then accept Android's confirmation.
   - Expected: the test screen closes (the app is being replaced). Wait 30 seconds.
8. **Check the data was kept:** open **RBSB update test** again.
   - Expected: "Installed: 0.1.2-dev+debug" and **the same Data marker** as in step 2. The good file now shows ✗ newer version (no reinstalling the same version).
9. Open **RBSB-Weather**: it should look and work as before.
10. **Collect the log:** `bash ~/Downloads/rbsb-update-test.sh --collect` saves `rbsb-update-test-log.txt` in your home folder. Send it to Claude. Then `bash ~/Downloads/rbsb-update-test.sh --clean` removes the test files from the watch, and the installer's **Turn off Wireless debugging** finishes.

**Afterwards** the watch has 0.1.2-dev (the beta plus the test screen). The next beta will be numbered 0.1.3-dev or later, so it installs as a normal update.

## Results

Emulators (Wear OS 4 and 6, Android's real installer): **all passed**; the files for the watch come from run 47284894653, which passed on both. Details in TEST_REPORT.md ("Phase B: update feasibility"). Real watch (SM-R950, Wear OS 6, 4 Dec 2026): **passed**: permission allowed on the watch's own screen, every file judged correctly, update installed with Android's confirmation, data kept. The cancel step wasn't done on the real watch.
