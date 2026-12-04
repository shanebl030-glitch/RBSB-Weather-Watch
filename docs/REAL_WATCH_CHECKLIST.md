# RBSB-Weather Watch private beta: real-watch checklist

Created By Shane BlackbuRn

For the private beta (0.1.0-dev+debug) on Shane's **Galaxy Watch6 Classic 43 mm (SM-R950, 1.3", 432 × 432 px, rotating bezel)**. Installed on 4 Dec 2026 with the RBSB-Weather Watch Installer for Linux Mint.

The emulators already passed everything they can check (five Wear OS emulators, Wear OS 4 to 6). This list covers what only the real watch can show: speed, battery, the bezel, the screen, and behaviour over time.

**How to use it:** do the steps, compare with **Expected**, and tick **Pass** or write what you saw. Photograph only something that looks wrong. About 30 minutes, plus one idle hour for battery (sections 1 to 7); section 8 is a quick timing check. The beta shows **sample weather** until Android 0.8.0; that is expected.

Before starting: write down the watch's software version (**Settings → About watch → Software information → Software version**) and its battery %.

## 1. Installation (done)

| # | Check | Expected | Result |
|---|---|---|---|
| 1.1 | Installed with the graphical installer: Check the connection, then Install or update | The app runs on the watch | **Pass (4 Dec)** |
| 1.2 | Open the watch's app list (press Home) | **RBSB-Weather** is listed and opens from there | |
| 1.3 | Look at your watch face | Unchanged | |
| 1.4 | On the Galaxy A22, open RBSB-Weather → Menu → About, then your saved places and a widget | Still 0.7.3, settings, places and widgets as before | |

## 2. Opening and moving around

| # | Steps | Expected | Result |
|---|---|---|---|
| 2.1 | Open RBSB-Weather from the app list | The sky appears within about 2 seconds, with **SAMPLE DATA · 1/18** | |
| 2.2 | Turn the **bezel** slowly both ways | Scrolls smoothly through Now, Hourly, Daily, Wind, Warnings, Moon and About, and back | |
| 2.3 | Swipe up and down on the screen | Same screens as 2.2 | |
| 2.4 | Tap a day in Daily, a warning, "All 48 hours", and the Moon | Each opens its details; swipe right (or Back) returns | |
| 2.5 | From the sky, swipe right or press Back | Leaves the app to your watch face | |
| 2.6 | Look at every screen's edges. Tap the sky until **18/18 (largest)**, then scroll through | No text cut off by the round edge, nothing overlapping; the deliberately long text on sample 18 shrinks or ends with "…" | |

## 3. The live sky

| # | Steps | Expected | Result |
|---|---|---|---|
| 3.1 | On the sky, tap repeatedly through all 18 samples | Each shows **SAMPLE DATA · n/18**; clouds drift, rain and snow fall, fog moves, lightning on the thunder sample, stars twinkle at night | |
| 3.2 | Open sample 1 (clear-day), wait 10 s, scroll to **About** | A line like "Sky: High · 30.0 fps". Write the number: ____ | |
| 3.3 | Repeat 3.2 for rain-night-warnings (5) and thunder-warning (6) | About 30 fps; a little lower is fine if it looks smooth. Write: ____ / ____ | |
| 3.4 | Scroll down from the sky, then back up | The sky stops moving when off screen, and moves again when back | |
| 3.5 | Let the watch dim inside the app (always-on display, if you use it) | A still, dark sky, not a moving one | |

## 4. Sun and Moon (the corrected sky)

The samples are dated 28 Nov 2026, so the Sun and Moon are for each sample's date and time, not tonight. Positions are on the round screen looking towards the equator:

| Sample (n/18) | Place, local time | Sun | Moon |
|---|---|---|---|
| 1 clear-day, 2 partly-cloudy-day | Auckland, 28 Nov 10:00 | 46° up in the E: **right of centre, halfway up** | below the horizon (not shown) |
| 7 fog | Wellington, 28 Nov 07:00 | 12° up in the ESE: **right, low** | 86% lit, 13° up in the NW: **left, low**. Its lit side faces the Sun (towards the lower right) |
| 4 drizzle | Wellington, 28 Nov 10:00 | 46° up in the ENE: **right, halfway up** | not shown |
| 9 clear-night, 5 rain-night-warnings | Auckland, 28 Nov 23:00 / 22:00 | not shown | not shown (it rises just after) |
| 10 polar-night | Tromsø, 28 Nov 12:00 | below the horizon all day: **no Sun**, a dim twilight sky at noon | 80% lit, 8° up in the NW: **right, low** (looking south, west is on the right) |
| 8 snow-northern | Oslo, 28 Nov 13:00 | 8° up in the SSW: **near the centre, low**, faint through the snow cloud | not shown |
| 6 thunder-warning | Brisbane, 28 Nov 16:00 | 30° up in the W: **left, low-middle** | not shown |

| # | Steps | Expected | Result |
|---|---|---|---|
| 4.1 | Check 3 or 4 samples from the table (tap the sky to step through) | Sun and Moon roughly where the table says | |
| 4.2 | Leave clear-day (1) open for 5 minutes, touching the screen now and then | The Sun moves smoothly left and slightly up, with no jumps | |
| 4.3 | Watch the clouds on an Auckland sample, then on Oslo snow (8) | South-west wind: clouds drift **right** on Auckland, Wellington and Brisbane samples, **left** on Oslo and Tromsø | |

## 5. The NASA Moon

| # | Steps | Expected | Result |
|---|---|---|---|
| 5.1 | Scroll to the **Moon** screen | The realistic NASA Moon with craters and maria (not a smooth grey disc), its phase name and "% lit" | |
| 5.2 | Tap the Moon picture | Full-screen Moon, sharp, with fine detail along the shadow edge | |
| 5.3 | With an Auckland sample | A waning gibbous Moon, about 85% lit, **lit on the right** (as seen from New Zealand) | |
| 5.4 | Compare with the Moon in the phone app | Same texture, colour and sharpness (the phone shows tonight's phase, so the phase differs) | |

## 6. Phone status (no live weather until Android 0.8.0)

| # | Steps | Expected | Result |
|---|---|---|---|
| 6.1 | Scroll to **About** | Shows the phone's status (for example that the phone app needs updating); no error or crash | |
| 6.2 | Look at the phone after using the watch app | Nothing changed; no notification about the watch | |

## 7. Battery and reliability

| # | Steps | Expected | Result |
|---|---|---|---|
| 7.1 | Note battery %, use the app for 10 minutes (mostly the sky), note it again | A few % is normal for a live animation. Write: ____ % → ____ % | |
| 7.2 | Leave the app (Back), don't open it for an hour | The same drop as an hour without the app. Write: ____ % → ____ % | |
| 7.3 | Restart the watch (hold Home and Back, Restart), then open the app | Opens normally | |
| 7.4 | Open and close the app 10 times quickly | No crash and no "isn't responding" | |
| 7.5 | Bluetooth back on, phone nearby; open the app | Opens normally; About shows the phone status | |

## 8. The installer, a second time (quick)

| # | Steps | Expected | Result |
|---|---|---|---|
| 8.1 | Install installer 1.0.1 (double-click the .deb). On the watch turn Wireless debugging on, then in the installer: **Check the connection to the watch** | "Connected to your watch: Galaxy Watch (SM-R950)" and "beta: 0.1.0-dev+debug", with **Install now** | **Pass (4 Dec, Shane)** |
| 8.2 | Click **Install now**, then **Install** | "Update (now 0.1.0-dev+debug; its settings are kept)", then Done; the app opens | **Pass (4 Dec, Shane)** |
| 8.3 | Installer → **Turn off Wireless debugging on the watch** | Confirmed off; Developer options shows Wireless debugging off | |

## What to send back

- The software version, the fps numbers (3.2, 3.3) and the battery numbers (7.1, 7.2).
- Any check that didn't pass, with a photo if it's visual.
