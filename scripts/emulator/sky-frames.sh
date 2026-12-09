#!/usr/bin/env bash
# Still pictures of the sky for comparing two builds on a device (0.1.6-dev Stage 2f).
# Usage: sky-frames.sh APK LABEL OUTDIR [FRAMES]
# For each sample weather, the debug build opens with that sample and holds the sky still after
# FRAMES steps of 1/30 s (DebugOptions.skyFrames, clock held at the shown minute), so the same
# build gives the same picture every time and two builds can be compared pixel by pixel on the
# device's real graphics (GPU drawing, unlike the unit tests). Prints each screenshot into the log
# (SCREENSHOT-BEGIN <label>-<sample>.png ... SCREENSHOT-END). Created By Shane BlackbuRn
set -u
APK="$1"; LABEL="$2"; OUT="$3"; FRAMES="${4:-90}"; mkdir -p "$OUT"
PKG=io.github.shanebl030glitch.rbsbweather.dev
ACT=io.github.shanebl030glitch.rbsbweather.MainActivity
adb uninstall $PKG > /dev/null 2>&1
adb install -r "$APK" > /dev/null
adb shell svc power stayon true; adb shell input keyevent KEYCODE_WAKEUP
for s in rain-night-warnings thunder-warning drizzle snow-northern fog clear-night clear-day partly-cloudy-day overcast; do
  adb shell am force-stop $PKG
  adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/$ACT" --es sample "$s" --ei skyFrames "$FRAMES" > /dev/null
  sleep 14                                    # cloud pictures and the Moon are made in the background
  adb exec-out screencap -p > "$OUT/$LABEL-$s.png"
  echo "SCREENSHOT-BEGIN $LABEL-$s.png $(stat -c %s "$OUT/$LABEL-$s.png")"
  base64 -w 4000 "$OUT/$LABEL-$s.png"
  echo "SCREENSHOT-END"
done
