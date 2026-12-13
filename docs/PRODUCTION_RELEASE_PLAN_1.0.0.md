# RBSB-Weather Watch 1.0.0: production release implementation plan (version 2)

Created By Shane BlackbuRn · version 2, 13 Dec 2026 (version 1: 13 Dec, approved at G1 with conditions)

- **Baseline:** 0.1.8-dev, accepted 13 Dec (A46): app source 6493529. **Previous rollback point:** 0.1.7-dev (33c6f8b).
- **Status:** G1 approved (A47). Steps 1–3 and the Wear OS 4/5 investigation are done; their results are in `docs/G2_RESULTS_1.0.0-rc1.md`. **Nothing past G2 starts without your approval.**
- **Throughout:** visual quality, scrolling and weather animations stay exactly as accepted. Android and Desktop stay unchanged until you authorise each Android step separately.

## 0. What changed in version 2

| Your requirement (A47) | Where it is now |
|---|---|
| D8 (a): you attach the signed files to draft releases; no access token | §1.4. Both repositories are **public**, and anyone signed in to GitHub can download a public repository's workflow artifacts. So the signed files are **encrypted to a certificate only you hold** before they become an artifact: downloadable by anyone, readable only by you. Still no token |
| 1. Unsigned build and tests separate from signing; the build job has no access to signing secrets | §1.1 and §1.2: two build jobs with no environment and no secrets; one signing job in the protected environment |
| 2. The signing job verifies the approved commit and the unsigned APK's digest, and runs no watch build scripts | §1.3: no watch checkout, no Gradle, no watch scripts. The digest must match two independent builds and the digest shown when you approve |
| 3. Physically validate the exact signed v1.0.0 APK before publishing | §6.2, new gate **G10b** |
| 4. Verify Android rollback data and settings compatibility | §2.2 |
| 5. Confirm the exact expected exported components, including the launcher | **Done at G1**: CI now fails unless the exported set is exactly the four expected components, with MAIN/LAUNCHER only on MainActivity (§3.2). The signing job repeats the check |
| 6. Android signing approval gates ordered before any signing run | §11: every signing run lists its prerequisites; none can be approved until they are all met |
| 7. Report unresolved reproducibility differences before requesting release approval | §4: a standing item in the G8 and G10 reports, even if empty |
| 8. Wear OS 4 and 5 claims limited to the evidence | §7: the release-note wording is taken word for word from the evidence table, nothing broader |

## 0.1 The order and the gates

| Step | Work | Repository | Gate |
|---|---|---|---|
| 1–3 | Tool fix; reproducibility investigation; release hardening and rc1 version; Wear OS 4/5 investigation | Watch | G1 ✔ (approved) |
| 4 | Results of steps 1–3 | — | **G2** (you review) |
| 5 | Android 0.8.3 production readiness, including the **rollback compatibility test** (§2.2) and the 0.7.3.1 rollback build | Android | **G3** |
| 6 | `watch-release.yml` in the Android repository: the two-job design in §1 | Android | **G4** |
| 7 | One-time checks you do: the environment protection, the key backup opening, the delivery certificate (§1.4) | — | **G4b** |
| 8 | Tag `v1.0.0-rc1`; the watch signing run for rc1 | Watch tag, Android workflow | **G5** (tag), **G6** (approve the run) |
| 9 | Production phone-to-watch validation with draft builds (§6.1) | Your devices | **G7** |
| 10 | Final 1.0.0 content: docs, screenshots, release notes, reproducibility statement | Watch | **G8** |
| 11 | Merge of the watch release PR | Watch | **G9** |
| 12 | Tag `v1.0.0`; the signing run; draft release with the exact files | Both | **G10** |
| 13 | **Physical validation of the exact signed 1.0.0 APK** from the draft release (§6.2) | Your watch | **G10b** (new) |
| 14 | You publish Android 0.8.3, then the watch | Both | **G11** |

## 1. Production signing workflow (D7 option A; your safeguards 1 and 2)

A new workflow file in the **Android** repository, `.github/workflows/watch-release.yml`, uses its existing protected `release` environment. It is started by hand, from Android `main` only. Android's own `release.yml` and the Android app are untouched.

**Inputs:** the watch tag (e.g. `v1.0.0-rc1`) **and** the full commit SHA you approved.

### 1.1 Job `build` (no environment, no secrets)

- **Permissions:** `contents: read` only. No `environment:` key, so GitHub gives this job no access to the signing secrets.
- **Steps:**
  - checks out RBSB-Weather-Watch at the tag;
  - **stops unless the tag resolves to exactly the approved SHA**;
  - runs the full unit tests and lint, and builds the unsigned release APK;
  - runs the pre-signing checks, all of which must pass:
    - production package `io.github.shanebl030glitch.rbsbweather`;
    - `versionName` equals the tag, and `versionCode` matches §5;
    - not debuggable, not profileable;
    - no sample weather;
    - `TEST_SAMPLES`, `INPUT_LOGS`, `TILE_LOGS` and `DIAG_LOGS` all false (dexdump);
    - no permissions other than the AndroidX receiver permission;
    - **exactly** the four expected exported components, with the launcher activity the only MAIN/LAUNCHER entry (`scripts/check-manifest.py`, safeguard 5).
- **Output:**
  - the unsigned APK as a short-lived artifact (1 day). It is unsigned, so it cannot be installed;
  - its SHA-256 and the source SHA as job outputs, also written to the run summary.

### 1.2 Job `rebuild` (no environment, no secrets; a separate runner)

- Builds the same commit again, independently, and outputs its SHA-256.
- G1 showed the unsigned release build is **byte-identical** across clean builds and separate clones (§4), so any difference here means something changed between the builds. The run then stops before signing.

### 1.3 Job `sign` (protected `release` environment; needs `build` and `rebuild`)

- **Waits for your approval** (required reviewer). The approval page shows the run; its summary already shows the source SHA, the unsigned APK's SHA-256 from both builds, and the test totals. **You approve only if the source SHA is the one you approved.**
- **Runs no watch code at all:** no checkout of the watch repository, no Gradle, no watch scripts. Every step is written in the workflow file itself, which you review at G4, and uses only the runner's own tools (`openssl`, `keytool`, the Android SDK's `apksigner` 36.0.0).
- **Steps:**
  1. Downloads the unsigned APK from this run, and **stops unless its SHA-256 equals both build jobs' digests**.
  2. Repeats the package, version, debuggable and exported-component checks with `aapt2`. That's the SDK's tool, not watch code.
  3. **Key handling:** decodes the key to `$RUNNER_TEMP` with `umask 077`, and deletes it on every exit path (`trap`). Passwords go through environment variables only, never on a command line or in a log.
  4. Signs with exactly Android's commands and flags:
     - `apksigner rotate` (test key → release key; installed-data and permission on; rollback, shared-uid and auth off);
     - then `apksigner sign --lineage --rotation-min-sdk-version 28`.
  5. **Post-signing checks:**
     - `apksigner verify` with v3 present;
     - certificate equal to `RBSB_RELEASE_CERT_SHA256`;
     - not the test key;
     - the lineage, flag by flag, equal to Android 0.8.3's.

     Any difference stops the run, and no file is kept.
  6. **Delivery** (§1.4): encrypts the signed APK, `SHA256SUMS` and the signing report to your delivery certificate, then uploads only the encrypted file (1 day). The summary shows the signed APK's SHA-256, so you can confirm it after decrypting.
- **General safeguards:**
  - third-party actions (only `actions/upload-artifact` and `download-artifact`) pinned by commit SHA;
  - no pull-request or push triggers;
  - logs never contain APK bytes. The development habit of printing test-key APKs into logs is never used here.

### 1.4 Delivery under D8 (a): no token, and nothing publicly readable

- **The issue:** both repositories are public, and any signed-in GitHub user can download a public repository's workflow artifacts. A plain signed APK artifact would be downloadable before you publish it.
- **The solution:** the signing job encrypts the files to a certificate **you** create once. The private half never touches GitHub.
  - **One-time setup** on your PC (step 7, G4b):

    ```
    openssl req -x509 -newkey rsa:4096 -nodes -days 3650 -subj "/CN=RBSB release delivery" \
      -keyout rbsb-release-delivery.key -out rbsb-release-delivery.crt
    ```

    - Keep `rbsb-release-delivery.key` offline, next to your signing-key backup.
    - Paste the **public** `rbsb-release-delivery.crt` into the release environment as a *variable*, `RBSB_DELIVERY_CERT`. It isn't a secret: anyone may see it, and it grants nothing.
  - **The job:** `openssl cms -encrypt -binary -aes256 -outform DER`, using that certificate.
  - **You, for each release:**
    1. download the artifact;
    2. decrypt:

       ```
       openssl cms -decrypt -binary -inform DER -in rbsb-weather-watch_1.0.0-rc1.p7m -inkey rbsb-release-delivery.key -out bundle.zip
       ```

    3. unzip, and run `sha256sum -c SHA256SUMS`;
    4. compare with the run summary;
    5. attach the files to the **draft** release. Draft releases are visible only to people with write access.

    You may delete the run's artifact straight away; otherwise it expires after a day.
- **What this protects:**
  - before publishing, nobody else can obtain a signed build;
  - nothing in GitHub can decrypt the files;
  - there is no long-lived access credential. The certificate's private half is a file you hold, like the key backup.
- **What it doesn't change:** the unsigned APK artifact from the build job is downloadable while it exists (1 day). It can't be installed, and its content becomes public at release anyway.

## 2. Android 0.8.x production release requirements (separate authorisation, G3)

### 2.1 Requirements (unchanged from version 1)

- **Decisions to settle first:** O1/O10 (approve 0.8.1-dev and 0.8.3-dev), O6 (0.8.1 stability non-passes) and O11 (the tablet audit's location-timing non-pass).
- **The release process:** the full stability suite and Android audit on the 0.8.3 branch, then `docs/RELEASE_NOTES_0.8.3.md` and `docs/AUDIT_REPORT_0.8.3.md`. Then CHANGELOG and README, including the watch link and its privacy statement. Then you approve the merge, and the release workflow builds a **draft** signed 0.8.3.
- **Order:** Android 0.8.3 is published before watch 1.0.0, or on the same day.

### 2.2 Rollback data and settings compatibility (your safeguard 4)

**Why it matters:** a rollback build (0.7.3.1) is 0.7.3's code reading data that 0.8.3 wrote. If 0.8.x changed a storage format (a database schema version, preference types, file layout), the older code could crash or lose settings after a rollback.

1. **Code inspection, reported item by item:** every stored item in 0.8.3 compared with 0.7.3:
   - database schema versions;
   - DataStore and SharedPreferences keys and their types;
   - files in app storage;
   - alarms, including the exact-alarm change from 0.8.2;
   - widgets;
   - the watch-link settings.

   For each: **added** (0.7.3 ignores it: safe), **changed** (risk) or **removed**.
2. **Automated test on the emulators**, in the Android repository's CI:
   - install 0.7.3 and set it up: a saved place, °F, 12-hour time, a warning level, a widget;
   - update to 0.8.3 and use the new settings;
   - install 0.7.3.1.

   It must show, on Android 13–16, that the app starts with no crash, keeps every place and setting, the widget still works, and weather refreshes. Then the same test forwards again, 0.7.3.1 → 0.8.3.
3. **Physical:** the same sequence on your A22, as part of G7, with your data backed up first.
4. **If any item is "changed":** the rollback build needs a small downgrade-safe path, which is a code change in Android. I bring it to you for approval before G3 completes. No signing run happens until this passes.

## 3. Development diagnostics out of production builds (F1): done at G1

### 3.1 The change

**Release builds only;** debug and perfcheck keep everything. The app source differs from the accepted 0.1.8 in three files (23 lines added, 7 removed):

| Diagnostic | Release, 0.1.8 | Release, 1.0.0-rc1 |
|---|---|---|
| Sky timing log every 10 s and `SKY STALL` warnings | On | **Off** (`DIAG_LOGS`) |
| `sky-frame-timing.csv` written every 10 s | On | **Off** (no file writes) |
| The "Sky: …" line at the end of About | On | **Removed** |
| Per-notch `ROTARY activity / compose` log lines | On | **Off** (`INPUT_LOGS`; the bezel code path is unchanged) |
| Phone-link status lines (no weather or places) | On | Kept (operational) |

The sky's quality controller still measures frame times internally in every build. Only the writing out stops.

### 3.2 The checks in CI, on every build

- `DIAG_LOGS`, `INPUT_LOGS`, `TILE_LOGS` and `TEST_SAMPLES`: true in debug and perfcheck, **false in release**, read from each APK with dexdump.
- **Release settings:** production package, versionCode 1009901, `1.0.0-rc1`, not debuggable, not profileable.
- **Exported components exactly as expected** in debug, perfcheck and release:
  - `MainActivity` (MAIN/LAUNCHER only, no permission);
  - the phone listener (DATA_CHANGED for `wear://*/rbsb/v1/` only);
  - the Tile (BIND_TILE_PROVIDER only);
  - AndroidX's profile receiver (DUMP only).

  No other component is exported, and MainActivity is the only launcher entry. The checker has its own 12 tests.
- **On the emulators**, the release build itself (§G2 results): no diagnostic log lines, no timing file, no "Sky:" line, no crash.

## 4. Build reproducibility (your safeguard 7)

**Results at G1** (details in the G2 report):
- **The unsigned release APK is byte-identical** across clean rebuilds and across separate clones on separate runners. Its only commit-specific content is AGP's version-control record (the source commit), which is the same for the same commit.
- **Signing is repeatable:** the production signing method (rotation plus lineage, RSA), applied twice to the same unsigned APK with a throwaway key, gives byte-identical files.
- **Why the perfcheck builds differed:** every file inside them is identical. The one varying part is AGP's *dependency information* block, which it encrypts for Google Play inside the signature block of every release-type build it signs itself. It's re-encrypted with fresh randomness each time. Debug builds don't have it; the unsigned release doesn't have it; apksigner doesn't add it. So **production releases are not affected**.
- **R1: deferred by you (A48, 13 Dec 14:30).** Not needed for production 1.0.0; not implemented. For the record:
  - add `dependenciesInfo { includeInApk = false; includeInBundle = false }`. Tested on the scratch branch only, it makes perfcheck byte-identical too;
  - effect on users: none. The block is only read by Google Play, which isn't used;
  - it also stops the APK carrying an encrypted list of libraries meant only for Google.

**Standing rule:** every report that asks for a release approval (G8, G10) has a "reproducibility" item. It lists any difference not explained, or states "none". If one appears, the signing run is not requested until you have decided on it.

## 5. Release candidate versioning: done at G1

`1.0.0-rc1` = 1_009_901 (in the build now); `1.0.0-rc2` = 1_009_902 (only if needed); `1.0.0` = 1_010_000. Tags are created by you, on the commit I name; release candidates are draft or pre-releases only.

## 6. Physical validation

### 6.1 Production phone-to-watch validation of the release candidate (G7)

Unchanged from version 1:
- Android 0.8.3 draft installed over your 0.7.3;
- watch rc1 beside `.dev`;
- the checklist: pairing, 15-minute updates with the phone locked, the Tile, the app's feel and screens, settings from the phone, update and rollback rehearsal.

Added: the **Android rollback** step of §2.2 on your A22. **Test B (approved, A49):** if a weather warning occurs, note the time it ends and when it leaves the Tile; no observation is not a pass. On the emulators it left 65–79 s after its end (G2 report §7.2). **Proposed, awaiting your decision:** a controlled, repeatable warning-expiry test on your watch with the development app, as a release-blocking G7 check (G2 report §7.3).

### 6.2 The exact signed 1.0.0 APK, before publishing (your safeguard 3, gate G10b)

After the 1.0.0 signing run, before G11:
1. You decrypt the files and attach them to the **draft** watch release (§1.4).
2. You download `rbsb-weather-watch_1.0.0.apk` **from the draft release**, the file the public will get, and check its SHA-256 against the run summary and `SHA256SUMS`.
3. You install **that file** with Watch Installer 1.0.2, as an update over rc1 (or rc2), keeping its data. Same package and same key, so it's an ordinary update.
4. **A short checklist** (about 30 minutes plus an overnight sync check if you want):
   - About shows **1.0.0** and the credit;
   - the phone link works with production Android 0.8.3;
   - the Tile updates after a sync and opens one copy of the app;
   - bezel, touch, sky and animations are as accepted;
   - no crash in the installer's diagnose tool.
5. **You accept, or not.** Only then is G11 (publishing) asked for. If anything fails, the release stays a draft, and a fix comes as rc2 or 1.0.1 through the full pipeline.

## 7. Wear OS 4 and 5 compatibility (your safeguard 8)

- **Evidence** (G1, `tile-interval.yml` and the G2 report): Tile refreshes on the Wear OS 4, 5 and 6 emulators, measured three ways:
  - syncs 2½ minutes apart in one running app;
  - a fresh app process for each sync;
  - the old rapid pattern.
- **Rule for the release notes:** each sentence about Wear OS 4 or 5 must name its evidence, and no claim goes beyond it.
  - "**Physically tested** on Wear OS 6 (Galaxy Watch6 Classic, SM-R950)": the only physical claim.
  - "**Emulator-tested** on Wear OS 4 and 5": names the emulators, not watches.
  - The Tile sentence is taken from the G2 evidence table as measured, including any refresh that came late or not at all. No word like "supported", "compatible" or "works on all Galaxy Watch models" appears, because nothing tested shows that.
- **minSdk stays 33.**

## 8. Rollback procedures

As version 1, plus:
- **Android:** the 0.7.3.1 rollback build is prepared and its **data and settings compatibility is tested before anything is published** (§2.2).
- **Watch:** removing the production app loses only cached weather. The `.dev` app is always independent.
- **Development rollback points:** 0.1.8-dev (accepted baseline) and 0.1.7-dev (tag `watch-v0.1.7-dev-accepted`, still to be pushed by you; this session cannot create tags).

## 9. Final documentation, screenshots and packaging

As version 1. The release notes add:
- the reproducibility statement (§4);
- the exact Wear OS wording (§7);
- the certificate digest, lineage and SHA-256 of the published file;
- for the validation record (§6.2), the confirmation that this exact file was installed and checked on your watch.

## 10. `rbsb-watch-perf` 1.2.1: done at G1

- **The fixes, all reporting only:**
  - the app's own garbage collections only, with every pause read, including microseconds;
  - the longest single pause;
  - swapped memory shown;
  - Tile requests summarised.
- **Tests:** 40/40.
- **Delivered** as the standalone script, with its SHA-256. The installer `.deb` and the app are unchanged.
- **The tool's own output now agrees with the written record:** 92.0 ms in the 0.1.7-dev capture and 14.4 ms in the 0.1.8-dev capture. The test reports had already found both by hand; the tool's 1.2.0 summaries said 33.5 ms and 5.5 ms.

## 11. Approval gates and the prerequisites of every signing run (your safeguard 6)

| Gate | You approve | Prerequisites (all must be met first) |
|---|---|---|
| **G2** | The G1 results | — |
| **G3** | Android: O1/O6/O10/O11; the 0.8.3 release documents; the **rollback compatibility result** (§2.2); the merge to Android `main`; the 0.7.3.1 rollback build content | G2 |
| **G4** | Android: merging `watch-release.yml` (the §1 design) | G2 |
| **G4b** | Your confirmations: required reviewer and `main`-only on `release`; the key backup opens (`keytool -list -v` shows `02f6fc5f…`); `RBSB_DELIVERY_CERT` set | G4 |
| **Signing run: Android 0.8.3 draft** (Android's own `release.yml`) | Approving the protected run | G3 **and** G4b |
| **Signing run: Android 0.7.3.1 rollback build** (`rollback.yml`, kept as a draft) | Approving the protected run | G3 **and** G4b |
| **G5** | Tag `v1.0.0-rc1` on the commit I name | G2, G4 |
| **G6, signing run: watch rc1** | Approving the protected run, after checking the source SHA on the approval page | G4b **and** G5 **and** the Android 0.8.3 draft exists (needed to test rc1) |
| **G7** | Your physical acceptance of the production pair, including the Android rollback step | G6 |
| **G8** | The final 1.0.0 content, including the reproducibility item | G7 |
| **G9** | Merging the watch release PR | G8 |
| **G10, signing run: watch 1.0.0** | Tag `v1.0.0`; approving the protected run | G9 and G4b |
| **G10b** | Your physical acceptance of the **exact signed 1.0.0 file** from the draft release | G10 |
| **G11** | Publishing Android 0.8.3, then watch 1.0.0 | G10b, and the 0.7.3.1 rollback build ready as a draft |

**No signing run of any kind,** Android or watch, can be approved before G3 or G4 (as the row says) **and** G4b. The environment's required-reviewer setting enforces your approval of every run; this table orders them.

**Not in this plan, deliberately:** R8 shrinking (deferred); the always-on sky (1.1); the P1 battery comparison (deferred, documented as not measured); any visual or scrolling change.

Created By Shane BlackbuRn
