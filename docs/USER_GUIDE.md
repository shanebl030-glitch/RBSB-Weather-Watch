# RBSB-Weather for Galaxy Watch: user guide

Created By Shane BlackbuRn

**Version 0.1.8-dev (development build, in progress).** A development build. The weather screens work, but until RBSB-Weather for Android 0.8.0 sends real weather, development builds show built-in sample weather, always labelled **SAMPLE DATA**.

RBSB-Weather for Galaxy Watch is a **weather app, not a watch face**. It never replaces or changes Samsung's watch face or clock.

## Getting around

- **One scroll from the sky down:** the app opens on the live animated sky. Turn the bezel or crown, or swipe up, to scroll down through Now, Hourly, Daily, Wind, Warnings, Moon and About.
- **The bezel (0.1.7-dev):** each notch moves the list the same distance as before, but now as a smooth glide that starts gently. Turning steadily gives one continuous movement rather than a step per notch, and the list follows faster or slower turning. Turning back reverses straight away. A finger on the screen takes over at once, and turning the bezel during a swipe's fling stops the fling and carries on from there. The sky and the animated icons pause while the list moves, as before, and carry on when it stops.
- **Details:** tap a day, a warning, "All 48 hours" or the Moon. Tap the Moon picture on the Moon screen to see it full screen.
- **Back:** swipe right or press the watch's Back button. From the sky, this leaves the app and returns to your normal Samsung watch face.
- **Warnings chip:** when warnings are active, a coloured chip on the sky shows how many; tap it to go to them.

## The sky

The place, temperature and conditions over the live animated sky, with today's high and low and how old the weather is.

- **The data's age is always shown** ("Updated 12 min ago").
- **Old weather is never shown as current:**
  - 45 minutes to 3 hours old: only the age line changes.
  - 3 to 12 hours old: an **Old data** chip, and "now" comes from the forecast for this hour ("Forecast for 15:00"). Readings the forecast doesn't include (humidity, pressure) are left out rather than shown out of date.
  - Over 12 hours old: **No update since …**, with the temperature dimmed. The forecast is still used.
  - These chips show the time of the last update if it was today, or just the day if it was earlier (the age line below gives the hours).
  - Past the end of the forecast: **No current data**, with the last known conditions labelled as such.
- **The Sun and Moon are where they really are** in the place's sky, as if you were looking towards the equator: north from New Zealand and the rest of the Southern Hemisphere, south from the Northern Hemisphere.
  - The whole horizon fits across the round screen. The direction you're facing is in the middle, and the direction behind you is at the round edge.
  - From the Southern Hemisphere they rise on the right (east) and set on the left (west); from the Northern Hemisphere, the reverse.
  - Their height, and where they rise and set, change with the seasons. If one goes behind you, it slides off one edge and comes back in at the other.
  - The Moon is lit on the side it really is lit in that sky, even after sunset.
  - Clouds and rain drift with the wind the same way round: east is on the right in the Southern Hemisphere and on the left in the Northern.
  - Details: `docs/SKY_PROJECTION.md`.
- **Saving battery:** the sky moves only while you can see it. It stops when you scroll down, leave the app or the watch dims. From 0.1.6-dev, the screen's clock and the small animated forecast icons also rest while the app is in the background, and the icons move only while they're on screen. They look and move exactly as before when you can see them.
- **Opening the app again** (from the app list, while it's already open) returns to the same screen. It never opens a second copy (0.1.6-dev).
- **Detail adjusts by itself:** if the watch can't keep up, the sky uses less detail (fewer drops, simpler clouds) rather than dropping any effect.

## The Weather Tile (0.1.8-dev)

A weather glance in your watch's Tiles: swipe left from the watch face to reach your Tiles.

- **Adding it:**
  - press and hold a Tile, scroll to the end and tap **+**, then choose **RBSB-Weather**;
  - or use the Tiles page of the Galaxy Wearable app on your phone.
- **What it shows:**
  - the place;
  - the temperature, with the weather icon and condition;
  - today's high and low;
  - the next four hours;
  - when the weather was last updated ("Updated 19:42").
- **Tap anywhere** on it to open the app. It never opens a second copy.
- **Same weather as the app:** it uses the weather your phone already sent, with the app's own rules and wording. It never goes online and needs no API keys.
- **When it updates:**
  - **new weather from your phone:** the Tile asks to refresh at once. Wear OS sometimes waits a little before refreshing it;
  - **the hour strip:** moves on by itself on the hour;
  - **the data getting old:** the Tile shows it on time (3 hours, 12 hours, end of forecast), without the app having to run.
- **Old weather is labelled, as in the app:**
  - **3 to 12 hours old:** "Forecast for 15:00" in amber above the temperature (the forecast for this hour is shown as now), and the update time in amber;
  - **over 12 hours old:** as above, and the update time names the day ("Updated Thu 18:20");
  - **past the end of the forecast:** "Weather out of date", with the time of the last update and no temperature;
  - **nothing received yet:** "No weather yet. Open RBSB-Weather on your phone".
- **Warnings:** an active **red** or **orange** warning, at or above the minimum level set on your phone, replaces the hour strip with a pill in the warning's colour, e.g. "ORANGE WARNING · Heavy rain · until 23:00". It disappears at its end time, even without a new phone sync. Yellow and lower warnings stay in the app.
- **Large text:** with the watch's font size above 1.15×, the hour strip has three hours and the high/low line is left out, so nothing overlaps. After you change the font size, the Tile adjusts at its next refresh (at the latest within the hour).
- **Battery:** the Tile does nothing between refreshes: no animation, no network, no alarms.

## The Moon

The Moon is the same NASA lunar imagery as RBSB-Weather Desktop and Android, lit for its real phase and turned as it looks from your place. Its phase and position are calculated on the watch for the moment shown, with the same calculation as Desktop and Android (seen from the ground, with the Moon's parallax), so it stays right even when the weather data is old.

## Your phone

- The watch gets its weather from RBSB-Weather on your phone (version 0.8.0 or newer), over the normal phone-watch connection. Nothing else is needed on the watch.
- When you open the app with no weather, or weather more than 45 minutes old, it asks the phone for fresh weather (at most once every 10 minutes, to save battery).
- If the weather hasn't arrived, the screen says why: waiting for your phone, the phone app needs updating, or the phone isn't connected. Tap **Try again** to check again.
- About shows whether the phone is connected.

## Times

Times are shown in the place's own time. When your watch is set to a different time zone, a short label is added (for example "14:05 NZDT", or "UTC+13" where the watch has no short name for the zone).

## Sample data (development builds only)

- With no phone data yet, development builds show the Stage 1 samples, labelled **SAMPLE DATA · 1/18** on the sky.
- Tap the sky to move to the next sample. About shows which sample it is.
- Release builds never contain or show sample weather.

## About

About shows the version, the place, the weather provider and when the weather was fetched, the phone's status (once the phone link is ready), "Created By Shane BlackbuRn", and the NASA credit for the Moon imagery. Development builds (debug and perfcheck) also show the sky's latest performance at the end (for example "Sky: High · 30.0 fps"), which helps when testing on a real watch; the released app doesn't (from 1.0.0-rc1).

## Supported watches (planned)

Galaxy Watch6 / Watch6 Classic and every newer Galaxy Watch generation, decided by Wear OS capabilities rather than model numbers. Galaxy Watch FE is unsupported but not blocked.

## Installing a development build

Development builds are only for testing. They install as a separate app (`...rbsbweather.dev`) on the watch only, and never touch the phone or a future release.

**The easy way (recommended): the RBSB-Weather Watch Installer for Linux Mint.** A free program with windows and buttons, no typing of commands. It finds the watch on your Wi-Fi, pairs with it, checks the APK's checksum, installs or updates the app, opens it on the watch, and explains any problem in plain English. Install `rbsb-watch-installer_1.0.2_all.deb` (1.0.2 opens the app on the watch the same way the watch's app list does) (double-click it), then open **RBSB-Weather Watch Installer** from the Menu, choose **Check the connection to the watch**, then **Install now**. Full guide: `installer/linux/INSTALLER_GUIDE.md`.

On the watch, once only: **Settings → About watch → Software information**, tap **Software version** several times; then **Settings → Developer options**: turn on **ADB debugging**, **Turn off automatic Wi-Fi** and **Wireless debugging**. If it can't connect, the installer's **Diagnose a connection problem** finds where the connection fails. The installer shows these steps too, and tells you when to tap **Pair new device**.

The installer can also check the connection, remove the app, and turn Wireless debugging off again when you've finished.

- The older command-line way still works: `docs/BETA_INSTALL.md` and `scripts/beta/install-watch-beta.sh`.
- What to check on a real watch: `docs/REAL_WATCH_CHECKLIST.md`.
