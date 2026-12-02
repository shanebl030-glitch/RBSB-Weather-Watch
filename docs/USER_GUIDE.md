# RBSB-Weather for Galaxy Watch: user guide

Created By Shane BlackbuRn

**Version 0.1.0-dev (Stage 3, in progress).** A development build. The weather screens work, but until RBSB-Weather for Android 0.8.0 sends real weather, development builds show built-in sample weather, always labelled **SAMPLE DATA**.

RBSB-Weather for Galaxy Watch is a **weather app, not a watch face**. It never replaces or changes Samsung's watch face or clock.

## Getting around

- **One scroll from the sky down:** the app opens on the live animated sky. Turn the bezel or crown, or swipe up, to scroll down through Now, Hourly, Daily, Wind, Warnings, Moon and About.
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
- **Saving battery:** the sky moves only while you can see it. It stops when you scroll down, leave the app or the watch dims.
- **Detail adjusts by itself:** if the watch can't keep up, the sky uses less detail (fewer drops, simpler clouds) rather than dropping any effect.

## The Moon

The Moon is the same NASA lunar imagery as RBSB-Weather Desktop and Android, lit for its real phase and turned as it looks from your place. Its phase and position are calculated on the watch for the moment shown, with the same calculation as Desktop and Android (seen from the ground, with the Moon's parallax), so it stays right even when the weather data is old.

## Your phone

- The watch gets its weather from RBSB-Weather on your phone (version 0.8.0 or newer), over the normal phone-watch connection. Nothing else is needed on the watch.
- When you open the app with no weather, or weather more than 45 minutes old, it asks the phone for fresh weather (at most once every 10 minutes, to save battery).
- If the weather hasn't arrived, the screen says why: waiting for your phone, the phone app needs updating, or the phone isn't connected. Tap **Try again** to check again.
- About shows whether the phone is connected.

## Times

Times are shown in the place's own time. When your watch is set to a different time zone, a short label is added (for example "14:05 NZDT", or "UTC+13" where the watch has no short name for the zone).

## Sample data (development and private beta builds only)

- With no phone data yet, development builds and the private Google Play beta show the Stage 1 samples, labelled **SAMPLE DATA · 1/18** on the sky.
- Tap the sky to move to the next sample. About shows which sample it is.
- Release builds never contain or show sample weather.

## About

About shows the version, the place, the weather provider and when the weather was fetched, the phone's status (once the phone link is ready), "Created By Shane BlackbuRn", the NASA credit for the Moon imagery, and the sky's latest performance (for example "Sky: High · 30.0 fps"), which helps when testing on a real watch.

## Supported watches (planned)

Galaxy Watch6 / Watch6 Classic and every newer Galaxy Watch generation, decided by Wear OS capabilities rather than model numbers. Galaxy Watch FE is unsupported but not blocked.

## Installing the private beta (Google Play)

The private beta installs from Google Play like any other watch app, for the testers on Shane's list.

1. On your phone, open the tester invitation link and tap **Accept invite** (once).
2. Install **RBSB-Weather Watch (beta)** from the Play Store on the watch, or from the phone's Play Store under "Install on more devices".
3. Updates come automatically from Google Play.

It's a separate app (`…rbsbweather.dev`): RBSB-Weather on your phone is not touched. Set-up and details: `docs/PLAY_BETA.md`.

## Installing a development build with ADB (developers; the fallback)

Development builds are only for testing. They install as a separate app (`...rbsbweather.dev`) on the watch only, and never touch the phone or a future release.

- Step-by-step instructions for Linux Mint: `docs/BETA_INSTALL.md`. The helper script `scripts/beta/install-watch-beta.sh` checks the checksum, only ever talks to a watch, and only installs or removes the beta.
- What to check on a real watch: `docs/REAL_WATCH_CHECKLIST.md`.

In short:
1. On the watch: **Settings → About watch → Software**, tap **Software version** five times.
2. **Settings → Developer options**: turn on **ADB debugging** and **Wireless debugging**.
3. On your computer: `adb pair <ip>:<pairing port>` (from **Pair new device**), then `adb connect <ip>:<port>` (from the main Wireless debugging screen).
4. `bash install-watch-beta.sh` in the folder with the APK and `SHA256SUMS`.

To remove it: `bash install-watch-beta.sh --uninstall`.
