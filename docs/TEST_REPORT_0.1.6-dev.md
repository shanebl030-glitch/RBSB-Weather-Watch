# RBSB-Weather Watch 0.1.6-dev: test report (automated and emulator)

Created By Shane BlackbuRn · 9 Dec 2026 · branch `claude/watch-0.1.6` · approval A38

**Status:** every automated and emulator check below has passed.

**Not tested on Shane's watch.** W2 (bezel) and W3 (sky pauses) stay open until Shane's physical validation and acceptance (P1). Nothing has been merged, production-signed or published. Android 0.8.3-dev is unchanged.

The full per-stage log with run numbers is in handover document 35.

## What 0.1.6-dev changes

| Stage | Change | Visible? |
|---|---|---|
| 1 | Installer 1.0.2 opens the app like the watch's app list. `rbsb-watch-perf` 1.1 always restores settings and adds the guided session and battery routine | No |
| 2a | Trace sections, a glide log (total time apart from the time after the last click), a stall-log fix | No |
| 2b | One copy of the app (`singleTop`); the clocks run only when needed | No |
| 2c | Screen content built off the main thread; the 15-s clock no longer recomposes the app | No (content identical by test) |
| 2d | One list item per row on the first screen | **The scroll indicator now counts rows** (visible only while scrolling) |
| 2e | Time-based bezel glide (same feel at 60 Hz); one bezel path on every screen | The detail lists' bezel now behaves like the first screen's |
| 2f | Rain drawn in one call per band; rectangle clip; cached shade brush | No (pixel-identical by test) |
| 2g | Detail level reacts only to the sky's own load; level changes without restarting the sky | Fewer visible sky "jumps" |
| 2h | The perfcheck build can be measured (samples in debug and perfcheck only) | No |

## Evidence summary

- **Unit tests:** 253/253 (wear 196, sync 57), lint, and APK and signing checks. The new tests:
  - lifecycle clocks;
  - content identical to 0.1.5 at every 15-s tick over 6 hours;
  - pixel-identical first-screen rows (7 cases, with a control);
  - sky drawing identical to 0.1.5 frame by frame (10 weathers × 3 sizes × 300 frames, with a control);
  - bezel glide (no click lost under any frame timing);
  - routing of rotary events;
  - quality controller;
  - SkyStats file versioning.
- **Copies of the app:**
  - on Wear OS 4 and 6 emulators, 1 copy after the installer's launch and 3 reopenings;
  - 1 copy even after the old plain request (0.1.5: 4).
- **Emulators (5 sizes, Wear OS 4–6):** every smoke test, the Moon and Data Layer device tests, and the beta installer passed.
- **Bezel (emulator, 60 Hz):**
  - 20/20 clicks received and scrolled in full in every phase;
  - about 195 ms per slow click, as in 0.1.5;
  - about 200 ms from the last click to rest.
- **Scrolling (emulator):**
  - fewer long main-thread frames than 0.1.5;
  - the perfcheck build uses about 40 % less main-thread time while scrolling than the debug build of the same source.
- **Idle sky:**
  - the icon timer's wake-ups are gone;
  - content builds are off the main thread;
  - no stalls;
  - on the 498 px emulator, level changes no longer dip the sky to about 21 fps.
- **Device still pictures (GPU):** identical between builds for rain, thunder, overcast, fog and clear night. Daylight scenes can't be compared by this tool, so the frame-by-frame unit test is the authority.

## Known limitations and open items

1. **The scroll indicator** counts rows, not whole sections, so its thumb differs from 0.1.5 while scrolling. For Shane's decision.
2. **The main thread's 90th percentile while scrolling** rose a little on the emulator after 2d/2e, while long frames fell. Only the watch can show how this feels.
3. **Rain at night at 30 fps on the watch:** unconfirmed. Stage 0 measured drawing at about 34 ms per frame. If it's still over budget, the quality controller (approved behaviour) may lower the detail, now without restarting the sky. No other reduction has been made.
4. **The bezel glide and click logs** exist only in the debug build. The perfcheck build is the one to judge smoothness.
5. **The installer's GUI walk-through test** failed once on timing in CI and passed on re-run.

## Physical sessions (only when Shane confirms)

- **P0:** a battery baseline on 0.1.5-dev (`rbsb-watch-perf battery start|end`).
- **P1:** 0.1.6-dev. The perfcheck build for feel and battery; the debug build for `rbsb-watch-perf session` (copies, clicks, glides, traces).
