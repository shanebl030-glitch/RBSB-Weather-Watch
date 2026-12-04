# Stage 3 review and merge proposal

RBSB-Weather for Galaxy Watch. Created By Shane BlackbuRn

Prepared 4 Dec 2026 for Shane's review (Phase C of the plan approved that day). **Nothing is merged until Shane approves.** No production signing and no release are part of this.

## What would be merged

Pull request from `claude/watch-installer` into `main` (main is at `aa645df`, the end of Stage 2). It is the private-beta branch `claude/stage-3-beta` plus the Linux Mint installer, so it contains:

| Part | What it is | Where it came from |
|---|---|---|
| Watch weather screens | Sky, Now, Hourly, Daily, Wind, Warnings, Moon, About; bezel/rotary scrolling; round-screen fitting; Back-button fixes for Wear OS 4 and 6 | `claude/stage-3-weather-app` |
| The phone link (receiving side) | Wear OS Data Layer listener for `/rbsb/v1/` only, Inbox, the Stage 1 checks (16 rejection reasons), keep-the-newest rules, phone status, refresh requests with a persisted rate limit, manifest safeguards in CI | `claude/stage-3-weather-app` |
| The Sun and Moon correction | Real positions, round-screen projection and the sample clock fix: the sky code is **identical** to Android 0.7.3 (`SkyPositions.kt`, `SkyProjection.kt`, `Moon.kt`: 0 differing lines; `sky_reference.json` identical) | `claude/stage-3-astro` |
| NASA Moon | The approved realistic Moon textures, unchanged | Stage 2 / 3 |
| Private-beta tooling | Install guide, real-watch checklist, command-line script | `claude/stage-3-beta` |
| Linux Mint installer 1.0.1 | Graphical installer (.deb), connection diagnostic, 24 scenario tests, CI with real adb | `claude/watch-installer` |
| Version | **0.1.3-dev** (code 1000103): the watch now has 0.1.2-dev from the Phase B test, and Android won't install an older version over it | this PR |

**Not included:** the Phase B update test (`claude/update-feasibility`, test only), the parked Play beta branch, and the scratch branches used to reproduce problems. Debug builds still show the built-in sample weather (always labelled SAMPLE DATA) until Android 0.8.0 sends real weather; release builds never contain sample data.

## Evidence

**Automated (GitHub Actions):**
- Build and test: unit tests, Robolectric screen tests, lint, signing-identity checks, manifest safeguards (the release build asks for no permissions beyond the Data Layer's own; only the expected components are exported).
- Five Wear OS emulators (Wear OS 4 to 6, 432 to 498 px, two with rotary input; one now 432 px rotary like the SM-R950): on-device tests, Moon parity with Desktop, the Data Layer receiver, Back/rotary/scroll checks, the round-fit text check, memory. The run on this PR's final commit is listed in the PR.
- Linux installer: shellcheck, 24 scenarios, .deb build and lintian, install with apt, the real windows driven by keyboard, real adb on Wear OS 4 and 6 emulators (install, update, check, Install now, remove).

**On Shane's devices (Linux Mint + Galaxy Watch6 Classic SM-R950):**
- Installer 1.0.0: first install of the beta. PASS.
- Installer 1.0.1: Check the connection, then Install now. PASS (checklist 8.1, 8.2).
- The beta app runs on the watch with sample data. Seen by Shane.
- Phase B (separate branch, for information): the watch can install a verified update of itself with its data kept. PASS; the cancel step wasn't done on the real watch.

## Not yet verified on the real watch

Real-watch checklist sections 2 to 7: screens and bezel, sky smoothness and fps, Sun and Moon positions, the NASA Moon's detail, the phone-status message, battery and restarts. Also 8.3 (turning off Wireless debugging from the installer).

These were all covered on emulators. A real watch adds speed, battery, the bezel and the screen itself.

## Proposal

1. **Merge method:** a merge commit (keeps the reviewed branch history: weather app, sky correction, beta, installer).
2. **When:** after Shane has done checklist sections 2 to 7 (about 30 minutes plus an idle hour). Merging isn't needed to start Android 0.8.0, which is a separate repository, so the phone work can begin now and doesn't wait for the merge.
3. **After merging:** `main` becomes the base for the Watch side of the phone link (Stage 6 testing with Android 0.8.0) and for Stage 4 (always-on display and battery). The next beta built from it is 0.1.3-dev or later.

## Known limitations

- No live weather until Android 0.8.0.
- Wireless pairing depends on the home network: the installer's diagnostic finds where a connection fails.
- Phone-to-watch app updates are not built; Phase B only showed the watch side is possible.
