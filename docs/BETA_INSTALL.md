# RBSB-Weather Watch private beta: installing it from Linux Mint with ADB (fallback)

Created By Shane BlackbuRn

> **Since 2 Dec 2026 the private beta comes through Google Play internal testing** (`docs/PLAY_BETA.md`): install and update it from the Play Store, with no ADB. This ADB route is kept only as a fallback for development builds.

This puts the private beta of RBSB-Weather Watch on your Galaxy Watch, from a computer running Linux Mint, over Wi-Fi. It takes about 15 minutes the first time and 1 minute for later updates. Nothing here needs a cable.

## Before you start: what this does and doesn't touch

- **Your phone is not touched.** Nothing is installed on or removed from your phone. RBSB-Weather 0.7.2 on the phone, its settings and your saved places stay exactly as they are. The helper script refuses to talk to any device that isn't a watch.
- **On the watch,** the beta installs as its own app, `io.github.shanebl030glitch.rbsbweather.dev`, shown as **RBSB-Weather**. It doesn't change Samsung's watch face, clock or any other app.
- **It shows sample weather for now.** The beta can't get weather from your phone yet: that needs the phone-side update (RBSB-Weather for Android 0.8.0), which hasn't been built. Until then the beta shows built-in sample weather (Auckland, Wellington, Brisbane, Oslo and Tromsø), always labelled **SAMPLE DATA** on the sky. The temperatures aren't today's weather. The Sun and Moon are worked out on the watch, for each sample's own date and time.
- **It's a development build,** signed with the project's public test key, not your production key. It's for your own testing only.

## What you need

- A **Galaxy Watch6 / Watch6 Classic or newer** (Wear OS 4 or newer).
- Your **Linux Mint** computer (Mint 21 or 22).
- The watch and the computer on the **same Wi-Fi network**.
- Three files, in one folder (for example `~/Downloads/rbsb-watch-beta`):
  - `rbsb-weather-watch_0.1.0-dev_debug.apk`: the beta app;
  - `SHA256SUMS`: its checksum;
  - `install-watch-beta.sh`: the helper script.

## Step 1. Install adb on the computer (once)

adb is Google's tool for talking to Android and Wear OS devices.

1. Open **Terminal** (menu, then type "Terminal").
2. Type this and press Enter (it asks for your password; nothing shows while you type it):

   ```
   sudo apt install adb
   ```

3. Check that it worked:

   ```
   adb version
   ```

   You should see `Android Debug Bridge version 1.0.41` and a `Version` line of 30 or higher (Mint 22 has 34).

## Step 2. Check the files (once per beta)

In Terminal, go to the folder with the three files (change the path if you saved them elsewhere):

```
cd ~/Downloads/rbsb-watch-beta
sha256sum -c SHA256SUMS
```

It must say `rbsb-weather-watch_0.1.0-dev_debug.apk: OK`. If it says FAILED, the file is damaged or isn't the one that was sent: don't install it.

## Step 3. Turn on developer options on the watch (once)

1. On the watch: **Settings → About watch → Software** (on some models **Software information**).
2. Tap **Software version** five times. A message says developer mode is on.
3. Go back to **Settings**. Near the bottom is a new **Developer options** menu. Open it.
4. Turn on **ADB debugging** (tap the tick to confirm).
5. Make sure the watch is on your Wi-Fi: **Settings → Connections → Wi-Fi** (the same network as the computer).
6. Back in **Developer options**, turn on **Wireless debugging**. If the watch asks, choose **Always allow on this network**, then **Allow**.

## Step 4. Connect the computer to the watch

The watch uses two different port numbers: one for pairing (once), and one for connecting (each time).

**Pair (once):**

1. On the watch: **Developer options → Wireless debugging → Pair new device**. The watch shows a **Wi-Fi pairing code** (6 digits) and an **IP address & port**, for example `192.168.1.75:37099`.
2. On the computer, type that address and port:

   ```
   adb pair 192.168.1.75:37099
   ```

3. When it asks `Enter pairing code:`, type the 6 digits from the watch and press Enter. It should say `Successfully paired`.

**Connect (each time you install or update):**

1. On the watch, go back to the main **Wireless debugging** screen (not "Pair new device"). It shows the watch's **IP address & port**, for example `192.168.1.75:41209`. This port is different from the pairing port.
2. On the computer:

   ```
   adb connect 192.168.1.75:41209
   ```

   It should say `connected to 192.168.1.75:41209`. If the watch asks to allow debugging, tap **Allow**.
3. Check:

   ```
   adb devices
   ```

   The watch's address should be listed with the word `device`.

## Step 5. Install the beta

In Terminal, in the folder with the files:

```
bash install-watch-beta.sh
```

The script:

1. checks adb and the APK's checksum again;
2. finds the watch (and ignores any phone);
3. installs the beta;
4. checks that it's on the watch;
5. opens it.

It ends with `Done. Your phone and its RBSB-Weather 0.7.2 were not touched.`

If it stops, it says why and what to do (see Troubleshooting below). Nothing is installed unless every check passes.

## Step 6. Turn wireless debugging off again

Wireless debugging uses extra battery and keeps Wi-Fi on. When the install is done:

- watch: **Developer options → Wireless debugging → off**;
- or, to hide the developer menu completely: **Developer options → Turn off developer options**. The beta stays installed either way.

## Using the beta

- Open **RBSB-Weather** from the watch's app list (press the Home key, then swipe up).
- The first screen is the live sky, labelled **SAMPLE DATA · 1/18**. **Tap the sky** to move to the next of the 18 samples. **About** (at the bottom) shows which sample it is.
- Turn the bezel or crown, or swipe up, to scroll through Now, Hourly, Daily, Wind, Warnings, Moon and About.
- Swipe right or press Back to return to your watch face.
- Work through the real-watch checklist in `REAL_WATCH_CHECKLIST.md` and note anything odd, with a photo if you can.

## Updating to a newer beta later

Do Step 2 with the new files, connect (Step 4, "Connect" only, no new pairing), then run `bash install-watch-beta.sh` again. Updates keep the beta's settings.

## Removing the beta

Connect (Step 4, "Connect"), then:

```
bash install-watch-beta.sh --uninstall
```

Or on the watch: **Settings → Apps → RBSB-Weather → Uninstall**. Only the beta is removed. Your phone, its RBSB-Weather 0.7.2 and the watch face aren't affected.

## Troubleshooting

| What you see | What to do |
|---|---|
| `adb: command not found` | Step 1. |
| `failed to connect` or nothing happens with `adb connect` | Check that the watch and computer are on the same Wi-Fi, and that you used the port from the main Wireless debugging screen, not the pairing port. Turn Wireless debugging off and on again; the port changes, so read it again. Then try `adb kill-server` and connect again. |
| `adb devices` shows `unauthorized` | Look at the watch and tap **Allow**. If nothing appears, turn Wireless debugging off and on, and connect again. |
| `Failed: unable to verify TLS` or pairing fails | Pairing codes expire quickly. Open **Pair new device** again for a fresh code and try straight away. |
| The script says `no watch is connected` | Do Step 4 "Connect". After the watch sleeps or restarts, you need to connect again. |
| The script says the checksum doesn't match | The APK is damaged or isn't the one sent. Don't install it; ask for the files again. |
| The script says `signed with a different key` | An older beta with a different key is on the watch. Run `bash install-watch-beta.sh --uninstall`, then install again. |
| Developer options has no **Wireless debugging** | Update the watch's software (Galaxy Wearable app → Watch settings → Watch software update). Wear OS 4 and later have it. |

## The files

- `rbsb-weather-watch_0.1.0-dev_debug.apk`: RBSB-Weather Watch 0.1.0-dev+debug, package `io.github.shanebl030glitch.rbsbweather.dev`, signed with the shared public test key (not a production key).
- `SHA256SUMS`: the APK's SHA-256 checksum, also given in the message the files came with.
- `install-watch-beta.sh`: the helper script, from `scripts/beta/` in the RBSB-Weather-Watch repository. It checks the checksum, only ever talks to a watch, and only installs or removes the beta package.
