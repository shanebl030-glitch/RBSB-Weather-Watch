# RBSB-Weather Watch Installer for Linux Mint

Created By Shane BlackbuRn

A window-by-window tool that puts RBSB-Weather Watch on your Galaxy Watch over Wi-Fi. There are no
terminal commands. It's free, and it doesn't use Google Play.

It's made for Linux Mint 22 or newer and a Galaxy Watch6 or newer, with the watch and the computer
on the same Wi-Fi network.

## 1. Install the installer (once)

1. Download `rbsb-watch-installer_1.0.2_all.deb`. (Version 1.0.1 is kept as a known-good fallback: double-click its .deb to go back to it.)
2. Double-click it, then click **Install Package**, and type your Linux password if asked.
   - This also installs the three tools it needs from Linux Mint's own software sources: `adb`,
     `zenity` and `avahi-utils`.
3. It's now in the menu: **Menu → Accessories → RBSB-Weather Watch Installer**. You can also
   search the menu for "RBSB".

To remove it later: Menu → Software Manager → search "rbsb-watch-installer" → Remove.

## 2. Get the watch app

Download the watch app's two files into the same folder, for example **Downloads**:

- `rbsb-weather-watch_….apk`, the app;
- `SHA256SUMS`, its checksum.

The installer only installs the app if the two match. That's how it knows the download is complete
and is the file you were sent.

## 3. Turn on Wireless debugging on the watch (once)

1. **Wi-Fi:** Settings → Connections → Wi-Fi. Turn it **On** (not Auto) and join the same network
   as your computer. Use your home network, not a guest network.
2. **Developer mode:** Settings → About watch → Software information. Tap **Software version**
   several times, until "Developer mode turned on" appears.
3. **Wireless debugging:** Settings → Developer options. Turn on **ADB debugging** and
   **Turn off automatic Wi-Fi** (Samsung's guide asks for this: without it the watch drops Wi-Fi
   and Wireless debugging switches itself off), then **Wireless debugging**. Tap
   **Always allow on this network** if the watch asks.

If the installer can't connect, run the connection diagnostic (section 6 below).

## 4. Install

The recommended way, proven on a Galaxy Watch6 Classic (SM-R950):

1. Open **RBSB-Weather Watch Installer**, choose **Check the connection to the watch**, and click
   **Continue**.
2. **Address:** the watch's Wireless debugging screen shows **IP address & Port**, for example
   `192.168.1.50:41235`. Type it and press Enter. (Often it finds the watch by itself.)
3. **First time only, pairing:**
   1. On the watch, tap **Pair new device**. It shows a 6-digit code and another port.
   2. Type that **port** (or the whole address) and press Enter.
   3. Type the **6-digit code** and press Enter.
4. The window says **Connected to your watch: Galaxy Watch (SM-R950)**. Click **Install now**.
5. **Install:** the next window shows the watch, the file found in Downloads and its checked
   SHA-256. Click **Install** (or **Choose another file**). It takes about a minute, then the app
   opens on the watch.

**Install or update RBSB-Weather Watch** in the menu does the same in one go: it connects first,
then shows the same Install window.

**When you're done:** choose **Turn off Wireless debugging on the watch**. It saves battery.

**Next time,** for example for an update: turn on Wireless debugging on the watch and open the
installer. It usually finds the watch by itself, with no address or code needed. Updates keep the
watch app's settings.

### Proven on a real watch (4 Dec 2026)

First installed on a Galaxy Watch6 Classic 43 mm (SM-R950) with installer 1.0.0: **Check the connection to the watch** (pairing), then **Install or update RBSB-Weather Watch**. Pairing is remembered afterwards.

## 5. If something goes wrong

The installer explains each problem and what to do. The usual ones:

| The installer says | What to do |
|---|---|
| Nothing answers at … | Wireless debugging has switched off, or its port changed. Turn it on again and use the new IP address and port. |
| … on different networks | Put the watch and the computer on the same Wi-Fi network, not a guest network. |
| The pairing code didn't match | Open **Pair new device** again and use the new code. Each code works only once. |
| The install took too long | Bring the watch close to the router, keep its screen awake, and try again. |
| … doesn't match its checksum | The download is incomplete or damaged. Download the APK again. |
| … is not a watch | You typed the phone's address. Use the address shown on the watch. |

Every step is written to a log on your computer: choose **Show the log** in the menu. If you need
help, send it to Claude. It contains no passwords, and nothing is uploaded anywhere.

## 6. If it can't connect: the connection diagnostic

In the installer's menu choose **Diagnose a connection problem** (it opens in a Terminal window), or run `rbsb-watch-diagnose` in a Terminal. It tests each step in turn: adb on this computer, this computer's network, whether the watch announces itself, whether the watch's address is on the same network, whether its ports answer, then adb itself. It ends with **WHERE IT FAILS** and what to do, and saves the report to `~/rbsb-watch-diagnosis.txt` (without the pairing code). It changes nothing.

## Safety

- **Checked files only:** an APK is installed only if its SHA-256 matches the SHA256SUMS sent with
  it.
- **The watch only:** only devices that report themselves as a watch are used. Your phone is never
  touched, even when it's plugged in.
- **RBSB-Weather Watch only:** it only installs or removes RBSB-Weather Watch, never anything else.

## Version 1.0.2 (9 Dec 2026)

- After installing, the installer opens RBSB-Weather Watch **the same way the watch's app list does**. Version 1.0.1 opened it with a plain request, and from then on every tap of the app's icon added another copy of the app on the watch (up to 40 were found). Those copies ran in the background, made the sky freeze and took bezel turns. Nothing else changed: checksum check, pairing and installing work exactly as before.
- If an older installer was used before, clear the extra copies once: `adb shell am force-stop io.github.shanebl030glitch.rbsbweather.dev`, then open the app from the watch's app list.

## Diagnostic utility `rbsb-watch-perf` 1.2 (12 Dec 2026)

- **A bezel section in every capture's summary** (with Watch 0.1.7-dev debug or perfcheck builds): the notches the bezel made and how many reached the app, the gaps between notches (single, steady, fast), the delay from the bezel to the app, scroll sessions and screen redraws per notch, **frames per second while the list glides**, the average distance per frame, the time from a notch to the first movement, and frame-by-frame times and distances. Everything else is unchanged from 1.1.

## Diagnostic utility `rbsb-watch-perf` 1.1 (9 Dec 2026)

- **Never opens the app with the plain request**: in automatic mode it uses the launcher's request; otherwise it asks you to open the app from the watch's app list.
- **Keeps the screen awake during a capture and always puts your original setting back**: at the end, when something fails, and when you stop it with Ctrl+C.
- **Counts the app's copies** before and after each capture (it stops if there isn't exactly one), saves the full log, and packages the results as a tested ZIP with its SHA-256.
- **`bash rbsb-watch-perf session`**: the guided validation session. It checks the copies after Home, Back and lock/unlock reopenings, runs the bezel click count (you type how many clicks you made), the main-screen and Hourly bezel captures, a touch-scrolling capture and the sky left alone, asks for your impressions, and packages everything as one ZIP. About 25 minutes.
- **`bash rbsb-watch-perf battery start`, then `battery end`**: the battery comparison routine. It refuses to start on the charger, resets Android's battery statistics, records the settings that must match between runs (brightness, screen timeout, Wi-Fi, Bluetooth, power saving, always-on display) and reports the drop and the app's power use. A changed setting is reported as making the comparison less reliable.

Created By Shane BlackbuRn
