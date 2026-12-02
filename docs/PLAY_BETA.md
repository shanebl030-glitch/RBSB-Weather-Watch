# RBSB-Weather Watch: the private Google Play beta

Created By Shane BlackbuRn

Approved by Shane on 2 Dec 2026. The watch beta goes out through **Google Play internal testing**: installed and updated from the Play Store like any other Galaxy Watch app, private to the testers on Shane's list, with no ADB or third-party installers.

## The decisions

| | Decision |
|---|---|
| Account | Shane's own **personal** Google Play developer account (US$25 once, identity verification) |
| Track | **Internal testing**, on the **Wear OS only** track; testers by email (up to 100); no public listing |
| Package | `io.github.shanebl030glitch.rbsbweather.dev`, the same as development builds. It is its own Play app, completely separate from RBSB-Weather for Android 0.7.2 (`…rbsbweather`, distributed on GitHub). Nothing about 0.7.2 changes. |
| Signing | **Google-generated app signing key** (Play App Signing) for what testers receive. Shane's **upload key** (made by him, kept by him) signs only the bundle he uploads. **The production key is not used**, and the build refuses it. |
| Build | The new `beta` build type: the release code, **not debuggable**, version `0.1.0-dev+beta`, version code 1,100,000,000 + minutes since 1 Jan 2026 (always higher than the last) |
| Sample data | Built-in **sample weather, always labelled SAMPLE DATA**, in the beta and development builds only (decision D2, amended 2 Dec 2026). **Never in release builds:** CI checks the release APK contains no sample files. |
| Uploads | **By hand** in Play Console for now. Automatic upload can come later, with Shane's approval. |

Google's requirements checked on 2 Dec 2026:
- Wear OS apps must target API 35 or higher; the beta targets 36.
- Wear OS apps must be 64-bit; CI checks this.
- Bundles must not be debuggable; CI checks this.
- Personal accounts need 12 testers for 14 days only before a **public** release, not for internal testing.
- Personal accounts must verify an Android phone with the Play Console app before publishing.

## Phone link: keeping the beta phone and watch compatible

The Wear OS Data Layer only connects the same app on both devices: **the same package name and the same signing certificate**. So the future phone beta (RBSB-Weather for Android 0.8.0 development build) must:

1. use the package `io.github.shanebl030glitch.rbsbweather.dev` (the matching `.dev` package, an approved default since 28 Nov 2026);
2. be distributed through **the same Play app** as this watch beta (its phone internal-testing track), so Google signs both with **the same app signing key**;
3. like this watch beta, never use the production key.

A phone `.dev` build signed with the public test key (from CI) can't talk to the Play-installed watch beta, and vice versa: the certificates differ. That's by design. Installing a phone beta from Play still leaves RBSB-Weather 0.7.2 untouched, because the packages are different.

Checked by CI: the beta's package is exactly `io.github.shanebl030glitch.rbsbweather.dev` (`scripts/check-beta.py`).

## Making a beta bundle (each time)

1. Claude finishes and tests a beta version on a development branch. All the usual tests run: unit tests, lint, the five emulators, which now also run the beta build itself, and signing gate 1.
2. Claude pushes a tag named `watch-play-beta-<number>` and tells Shane.
3. GitHub asks Shane to **approve** the "Google Play beta bundle" run (the `play-beta` environment). The run:
   - signs the bundle with his upload key;
   - stops if the key is the public test key or the production key;
   - runs the unit tests and checks the bundle.
4. Shane downloads `rbsb-weather-watch_0.1.0-beta_<code>.aab` from the run (Artifacts) and uploads it in Play Console (internal testing, Wear OS track).
5. His watch updates by itself from Play, usually within minutes to a few hours.

Nothing is uploaded or published by the workflow itself.

## Shane's one-time setup (Claude guides each step)

1. **Developer account:** sign up at play.google.com/console with the Google account his watch uses. Personal account; pay US$25; verify identity, email and phone; verify an Android phone with the Play Console app.
2. **Create the app** in Play Console:
   - Name: "RBSB-Weather Watch (beta)", app, free.
   - Add Wear OS as a form factor (Test and release → Advanced settings → Form factors), and choose a dedicated Wear OS release track.
3. **Upload key:**
   - On his Linux Mint computer, run `bash scripts/beta/make-upload-key.sh` (after `sudo apt install openjdk-17-jre-headless`) and back the key up.
   - In GitHub (RBSB-Weather-Watch → Settings → Environments), create `play-beta` with himself as the required reviewer.
   - Add three secrets:
     - `RBSB_UPLOAD_KEYSTORE_B64`: the contents of the `.base64` file;
     - `RBSB_UPLOAD_STORE_PASSWORD`: the password;
     - `RBSB_UPLOAD_KEY_ALIAS`: `rbsb-watch-upload`.
   - Delete the `.base64` file.
4. **Testers:** internal testing → Testers → add a list with his own email address.
5. **First upload:** internal testing (Wear OS) → Create new release → choose **Google-generated key** (Play App Signing) → upload the `.aab` → release name `0.1.0-beta (<code>)` → release notes → Save → Review → **Start rollout to internal testing**.
6. **App content and listing:**
   - The minimum Play asks for: privacy policy URL, Data safety, content rating, target audience, ads, short and full description, icon and Wear OS screenshots.
   - Texts and answers are below. The icon and screenshots are in `docs/play/`.
   - Play allows internal testing before everything is complete; anything still missing is shown on the dashboard.
7. **Install:**
   - On the phone, open the **opt-in link** from internal testing → Testers, and tap **Accept invite**.
   - Then open the Play Store **on the watch** and search, or follow the link on the phone's Play Store and choose the watch under "Install on more devices".
   - It takes a few minutes to a few hours the first time.

## Texts and answers for Play Console

**App name:** RBSB-Weather Watch (beta)

**Short description (80 max):** Private beta of the RBSB-Weather animated weather app for Wear OS watches.

**Full description:**
> RBSB-Weather Watch is the Wear OS (Galaxy Watch) version of RBSB-Weather: a live animated sky with the Sun and Moon where they really are, the realistic NASA Moon, clouds, rain, snow, fog and lightning, plus the hourly and daily forecast, wind, official warnings and Moon details.
>
> This is a private beta for invited testers. Until the matching phone beta is available, the watch shows built-in sample weather, always labelled SAMPLE DATA. Weather will come from RBSB-Weather for Android on your phone; the watch app itself has no internet or location access.
>
> Wear OS 4 or newer (Galaxy Watch6 and later). Created By Shane BlackbuRn.

The description mentions "Wear OS", which Play requires for Wear OS apps.

**Privacy policy URL:** `https://github.com/shanebl030-glitch/RBSB-Weather-Watch/blob/claude/stage-3-play-beta/docs/PRIVACY.md`. Once Shane approves merging, change it to the copy on `main`.

**Data safety (Shane's declaration; based on `docs/PRIVACY.md`):**
- Does the app collect or share any of the required user data types? **No.** The watch app sends nothing off the watch except a content-free "please send the weather" request to the user's own phone, through Google's Wearable Data Layer. It has no internet or location permission.
- Is data encrypted in transit? Not applicable (no collection). Can users request deletion? Not applicable; all data stays on the watch and is removed by clearing the app's storage or uninstalling.

These answers must be reviewed when the phone beta joins the same Play app: the phone app fetches weather for selected places and, if turned on, uses location.

**Ads:** No ads. **Content rating:** questionnaire, category "Utility / Productivity / Communication / Other". The app has no user-generated content, sharing, purchases or location sharing. **Target audience:** 18 and over (a private test).

## Not changed

- Android 0.7.2 and its release process.
- The production key and the protected release workflow.
- Signing gate 1.
- The sync format.
- The approved watch design, the NASA Moon textures and the Sun and Moon correction.
- The test suites, which every build still runs. The beta build is added to them.
