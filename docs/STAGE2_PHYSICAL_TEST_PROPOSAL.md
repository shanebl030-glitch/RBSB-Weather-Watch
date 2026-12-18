# Stage 2 proposal: the physical warning-expiry test on Shane's watch

Created By Shane BlackbuRn · 19 Dec 2026 · RBSB-Weather Watch 1.0.0-rc1, test script 1.0.6 (kit `7fd78205…474e`)

> **A PROPOSAL ONLY. Nothing here is authorised.** It needs James's review and Shane's separate, explicit approval before anything on the watch changes. Stage 1 (install and read-only preflight) passed on 19 Dec (G2 report §7.3.11).

## 1. What Stage 2 would do

Run `rbsb-watch-tiletest run` from the reviewed 1.0.6 kit. Nothing is installed again; the installed APKs are already byte-for-byte the kit's.

**The question:** does an expired test warning leave the development Tile within **90 s** of its end, on Shane's Galaxy Watch6 Classic (SM-R950, Android 16)? The script runs:
- **3 long repeats:** the Tile's next scheduled change is 20 minutes later;
- **6 short repeats:** the next change is 60 s later.

It also records, separately, when the amber "Updated" stale-data indicator appears. The 90 s criterion, the repeat counts and the 240-minute cap are the script's reviewed defaults. None is changed, and no override variable is used.

**The result:**
- **MINIMUM ACCEPTANCE SAMPLE MET:** at least 3 valid long repeats, and **no FAIL** in any repeat.
- **NOT OBSERVED** is never a pass.
- **Any FAIL** must be investigated before release.

The result is evidence for G2. It does **not** close G2: that needs separate review and approval. The production-signed APK still needs its own G7/G10b validation.

## 2. How long

- **About 3½–4 hours, never more than 240 minutes** of timing (the script's cap), plus a few minutes of backup and restoration.
- **Long repeats only start just after an hour begins,** so forecast-hour changes stay out of their 25-minute window. Starting at about **hh:45–hh:50** avoids idle time.
- **Proposed:** a time Shane can leave the watch and the PC alone for 4 hours, for example a weekend morning, with the start time agreed in advance.

## 3. What changes on the watch, and how it is put back

**In order:**
1. The script repeats the read-only preflight (the same checks that passed in Stage 1).
2. **The development app is stopped** before the backup. That changes what is running; its data and the settings are untouched.
3. **The backup, on the PC:**
   - the development app's five folders (`files`, `shared_prefs`, `databases`, `no_backup`, `app_dxmaker_cache`), with content, sizes, permissions, owner and security label;
   - the three screen settings (stay awake on the charger, screen timeout, font size).

   Every record is checked as it is written and read back before anything changes. Any failure stops the script with nothing changed.
4. **Test settings applied and read back exactly:** stay awake while charging, a 30-minute screen timeout, font size 1.0. Without these, the screen could sleep mid-repeat.
5. **Test data written only inside the development app's own storage:** the place reads "TEST DATA" and the warning "TEST - not a real warning". The watch app has no notifications or vibration; nothing is sent anywhere; no public alert system is involved.
6. The test package (`.dev.test`) prepares each repeat. The PC captures the screen about every 4 s while the Tile is showing.
7. **At the end, after Ctrl+C, or after an error:**
   - the restoration is **attempted automatically**: the data swapped back and checked file by file, the settings put back and read back;
   - **Ctrl+C is ignored while it runs;**
   - it **cannot be guaranteed:** the watch may be disconnected, for example.

**The exit codes:**

| Exit | Meaning | What to do |
|---|---|---|
| 0 | Restored exactly | Nothing |
| 4 | Complete, but something was kept by Shane's choice | Nothing |
| 1 | Error, and everything restored | Read the message |
| 130 | Stopped with Ctrl+C, and everything restored | Nothing |
| 3 | **Restoration incomplete** (it wins over the others) | **Recovery is needed:** `rbsb-watch-tiletest restore <results folder>`, or the guide's "Manual recovery" |

`lib` is checked again before the backup and after the restoration. It is never followed, copied or removed. Not backed up: the app's `cache` and `code_cache` (Android manages them), the production app (never addressed) and everything else on the watch.

## 4. The Tile: owner confirmation needed

The script needs the **RBSB-Weather (dev)** Tile on screen. James's evidence and Shane's own check show it is already in **position 1**.

**Proposed:** before starting, Shane confirms it is still there, swipes to it, and leaves it showing.
- The script then sees it on screen and **adds nothing**. Its Tile line reads "not added by this script", and nothing needs removing afterwards.
- If the script can't see it, it asks once in the terminal: swipe to it, then press Enter.
- **The script's own add-tile request is a fallback only.** If it is used, the script requests removal at the end and asks Shane to confirm. Unconfirmed, it stays a pending step and the exit is 3.

## 5. Stop criteria

**Shane presses Ctrl+C (the script restores, then stops) if:**
- the watch comes off the charger, shows a low-battery or overheating warning, or restarts;
- an unexpected dialog appears on the watch: an update, a pairing request, a system prompt;
- the PC is about to sleep, lose power or lose its network;
- he needs the watch.

**The script stops itself, restoring first,** on a lost connection or a failed check, with the reason. A lost connection that prevents restoration gives exit 3 and the exact command for later.

**In every stop:** don't retry with other settings, don't touch `lib`, and don't use any test override. Send the output.

**Never:** `kill -9` the script or switch the PC off mid-run. Those are the cases no script can recover from on its own; the records on the PC and "Manual recovery" cover them.

## 6. Before starting (on the day)

- **A clean terminal:** `unset` every `RBSB_` variable. The run must show none set.
- **The PC must not sleep or suspend for 4 hours:** mains power; screen locking is fine; suspend off.
- **The watch on its charger,** near the PC's network, with wireless debugging connected. Check `same_watch` against the recorded serial.
- **The kit:** the same verified `~/rbsb-tiletest-kit-1.0.6` folder. Optionally run `sha256sum -c SHA256SUMS` again; no new unpack is needed.
- **The command,** writing a new log:
  - `bash ./rbsb-watch-tiletest run ~/rbsb-tiletest-kit-1.0.6`, with `RBSB_SERIAL="$ADDR"`;
  - output through `tee` into a new `~/stage2-run-1.0.6.txt`;
  - `exit status: ${PIPESTATUS[0]}` appended.

  The exact block comes with the approval, in the same form as Stage 1's Block E.
- **Don't touch the watch** until the script says Done, unless a stop criterion applies.

## 7. Afterwards

Send in chat (not GitHub):
- `rbsb-tiletest-results.zip` and its `.sha256`;
- `~/stage2-run-1.0.6.txt`.

The `private` folder (the backup) stays on the PC until Shane is satisfied. I post a summary on issue #5, with the serial number, address and paths masked, for James's review. Then we stop again: any G2 decision is separate.

## 8. Known limitations

- **One watch,** one development build, and a minimum sample: not a reliability guarantee.
- **The restoration** is attempted, not guaranteed. A closed terminal can't show output; `results/log.txt` and the records count.
- **The Tile's removal** can't be checked by any command. That's why the script prefers an owner-shown Tile.
- **Going back to 0.1.8-dev** would need an uninstall, which clears the app's data. It isn't part of this stage.

## 9. Not included in this proposal

Any reinstall or uninstall; a change to the APKs, the script, the threshold, the repeat counts or the backup scope; G2 closure or any later gate; signing, tags, merges or publishing; Android or Desktop changes.
