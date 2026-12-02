# RBSB-Weather Watch: privacy policy

Created By Shane BlackbuRn · Last updated 2 December 2026 · Applies to RBSB-Weather for Galaxy Watch (Wear OS), including the private beta (package `io.github.shanebl030glitch.rbsbweather.dev`)

RBSB-Weather Watch is a weather app for your watch, made by Shane BlackbuRn as a personal project. This policy describes exactly what the app does with data. It is kept with the app's source code, and changes whenever the app's handling of data changes.

## In short

- The watch app **collects no personal data**, has **no account, no advertising, no analytics and no tracking**, and **doesn't connect to the internet** itself. It doesn't even request the internet permission.
- It shows weather that **your own phone** sends to it (from RBSB-Weather for Android), and keeps the most recent copy **on the watch**.
- Nothing is sent to the developer.

## What the app uses, and where it goes

| Data | Where it comes from | Where it's kept | Who else gets it |
|---|---|---|---|
| The weather, forecast and official warnings for the place selected on your phone, with that place's name, region, country, time zone and its map coordinates | RBSB-Weather on **your own paired phone**, over Google's Wearable Data Layer (Google Play services) | In the app's private storage **on your watch** | No one. The developer never receives it. |
| Six display settings (units, clock format and similar) | Your phone, the same way | On your watch | No one |
| The time of the last refresh request, and the sky animation's frame rate (for "About" and testing) | The watch itself | On your watch | No one |
| A request for fresh weather (no content: just "please send the weather") | The watch, when you open the app and the weather is old | Sent to RBSB-Weather on your own phone | No one |

**Before the phone side is ready** (the current private beta), the app shows built-in **sample weather**, always labelled SAMPLE DATA. The samples are bundled in the app and involve no data about you.

## How the phone and watch talk

The phone and watch exchange data through **Google's Wearable Data Layer**, part of Google Play services on both devices. Google designed it so that only the same app, signed with the same key, can read this data on your paired devices. Depending on the connection, Google Play services carries it over Bluetooth, Wi-Fi or Google's own sync service between your devices. That handling is Google's, under [Google's privacy policy](https://policies.google.com/privacy). The app itself doesn't send this data anywhere else.

## What the app doesn't do

- No location access on the watch: the app has no location permission. The place comes from your phone's choice.
- No internet access on the watch: the app has no internet permission.
- No account, sign-in, advertising, analytics, crash-reporting service or third-party tracking code.
- No backup: the app's data is excluded from Android backups (`allowBackup="false"`).

## Google Play

If you install the app through Google Play, Google may collect information about the installation and the app's stability (for example crash and "not responding" reports, if you allowed sharing of usage and diagnostics on your device). This is covered by Google's privacy policy, not handled by the app.

## Keeping or deleting your data

Everything the app stores is on your watch. To delete it, open **Settings → Apps → RBSB-Weather → Storage → Clear data** on the watch, or uninstall the app. Nothing is kept anywhere else.

## Children

The app isn't directed at children and collects no data from anyone.

## Changes and contact

If the app's handling of data changes, this policy is updated first, with a new date at the top. In particular, the phone app, RBSB-Weather for Android, has its own data handling (it fetches weather for your selected places and, if you turn it on, your location). That will be described here before a phone beta is distributed through the same Google Play listing.

Questions: the contact email shown on the app's Google Play listing, or an issue at https://github.com/shanebl030-glitch/RBSB-Weather-Watch.
