# RBSB-Weather Watch private beta: real-watch checklist

Created By Shane BlackbuRn

For the private beta (0.1.0-dev+debug) on Shane's Galaxy Watch6 Classic 43 mm (SM-R950), installed on 4 Dec 2026 with the RBSB-Weather Watch Installer 1.0.0 for Linux Mint. Everything below has passed on five Wear OS emulators (432 to 498 px, Wear OS 4 to 6). **The emulators can't check** a real watch's speed, battery, bezel, screen colours or always-on behaviour, which is what this list is for.

Tick each line, note anything odd, and photograph only what looks wrong. Note the watch's software version (**Settings → About watch → Software information**).

## 1. Installing (done 4 Dec 2026)

The procedure that worked on the SM-R950:
1. Open **RBSB-Weather Watch Installer** from the Menu.
2. Choose **Check the connection to the watch** and follow the windows (pairing code the first time).
3. Choose **Install or update RBSB-Weather Watch**.
4. Confirm; the installer checks the SHA-256, installs and opens the app.

- [x] Installed with the graphical installer, and the app runs on the watch.
- [ ] **RBSB-Weather** is in the watch's app list and opens from there too.
- [ ] Your Samsung watch face is unchanged.
- [ ] **Phone check:** on the Galaxy A22, RBSB-Weather 0.7.3 (Menu → About), its settings and saved places are all as before.
- [ ] Installer **Check the connection** again later: it shows "RBSB-Weather Watch beta: 0.1.0-dev+debug".

## 2. Opening and moving around

- [ ] The app opens on the sky in under about 2 seconds, with **SAMPLE DATA · 1/18** shown.
- [ ] Turning the bezel (or crown) scrolls smoothly through Now, Hourly, Daily, Wind, Warnings, Moon and About. Swiping up works too.
- [ ] Swipe right and the Back key both go back; from the sky they leave the app to your watch face.
- [ ] Tapping a day, a warning, "All 48 hours" and the Moon opens their details.
- [ ] No text is cut off at the round edge, and no text overlaps other text. Sample 18 ("largest") has deliberately long nonsense text to test this: it should shrink or end with "…", not spill out.

## 3. The live sky

- [ ] Tap the sky to step through all 18 samples. Each one says **SAMPLE DATA · n/18**.
- [ ] The animation is smooth: clouds drift, rain falls, snow falls, fog moves, lightning flashes on the thunder sample, stars twinkle at night.
- [ ] **About** shows the sky's speed, for example "Sky: High · 30.0 fps". Note the number for clear-day, rain-night-warnings and thunder-warning. The target is 30 fps; a little lower is fine if it looks smooth.
- [ ] Scroll down from the sky, or let the watch dim: the sky stops moving (this saves battery). Scroll back up and it moves again.
- [ ] Always-on display (if you use it): when the watch dims inside the app, you see a still, dark sky, not a moving one.

## 4. Sun and Moon (the corrected sky)

The samples are from 28 Nov 2026, so the Sun and Moon are those of each sample's date and time, not tonight's sky. Where they should be, on a round screen looking towards the equator:

| Sample (n/18) | Place, local time | Sun | Moon |
|---|---|---|---|
| 1 clear-day, 2 partly-cloudy-day | Auckland, 28 Nov 10:00 | 46° up in the E: **right of centre, halfway up** | below the horizon (not shown) |
| 7 fog | Wellington, 28 Nov 07:00 | 12° up in the ESE: **right, low** | 86% lit, 13° up in the NW: **left, low**. Its lit side faces the Sun (towards the lower right) |
| 4 drizzle | Wellington, 28 Nov 10:00 | 46° up in the ENE: **right, halfway up** | not shown |
| 9 clear-night, 5 rain-night-warnings | Auckland, 28 Nov 23:00 / 22:00 | not shown | not shown (it rises just after) |
| 10 polar-night | Tromsø, 28 Nov 12:00 | below the horizon all day: **no Sun**, a dim twilight sky at noon | 80% lit, 8° up in the NW: **right, low** (looking south, west is on the right) |
| 8 snow-northern | Oslo, 28 Nov 13:00 | 8° up in the SSW: **near the centre, low**, faint through the snow cloud | not shown |
| 6 thunder-warning | Brisbane, 28 Nov 16:00 | 30° up in the W: **left, low-middle** | not shown |

Each sample's clock runs on from when you open it, so the Sun creeps slowly (about one disc-width in 10 minutes).

- [ ] The Sun and Moon are roughly where the table says, for the samples you check.
- [ ] Leave clear-day open for 5 minutes (the watch stays on while you touch it now and then): the Sun moves smoothly to the left and up a little, with no jumps.
- [ ] Every sample has a south-west wind, blowing towards the north-east. So clouds (and rain) drift **to the right** on the Auckland, Wellington and Brisbane samples (looking north, east is on the right). They drift **to the left** on the Oslo snow and Tromsø samples (looking south, east is on the left).

## 5. The Moon

- [ ] **Moon screen** (scroll down): the realistic NASA Moon, with visible craters and maria (not a smooth grey disc), name and "% lit".
- [ ] Tap the Moon picture: full-screen Moon, sharp, with fine crater detail at the edge of the shadow.
- [ ] For the Auckland samples it shows a **waning gibbous Moon (about 85% lit), lit on the right**, as it appears from New Zealand (upside down compared with Northern Hemisphere pictures).
- [ ] It looks the same as the Moon on your phone's RBSB-Weather (texture, colour, sharpness). The phone shows tonight's Moon, so the phase will differ.

## 6. Phone and data messages

The phone side (RBSB-Weather for Android 0.8.0) isn't built yet (Android 0.7.3 has no watch link), so the beta can't get real weather yet. That's expected.

- [ ] **About** shows the phone's status (for example that the phone app needs updating), without an error or crash.
- [ ] Nothing on the phone changes, and no notification about the watch appears on the phone.

## 7. Battery and reliability

- [ ] Note the watch's battery %. Use the app for 10 minutes (mostly the sky). Note the battery % again. A few % is normal for a live animation; much more is worth reporting.
- [ ] Leave the app (Back) and wait an hour without opening it. The battery drop should be what you'd see without the app.
- [ ] Restart the watch (hold the Home and Back keys). The app still opens normally.
- [ ] Opening and closing the app 10 times quickly: no crash or "isn't responding" message.
- [ ] When you've finished installing: installer menu **Turn off Wireless debugging on the watch** (saves battery).

## 8. Removing (only if you want to)

- [ ] Installer menu **Remove RBSB-Weather Watch from the watch** (or on the watch: Settings → Apps → RBSB-Weather → Uninstall) removes it. The watch face and phone are unchanged.

## What to send back

- The watch's software version.
- Any unticked line, with a photo.
- The fps numbers from step 3 and the battery numbers from step 7.

Created By Shane BlackbuRn
