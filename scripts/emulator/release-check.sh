#!/usr/bin/env bash
# Release-configuration check on one emulator (1.0.0-rc1, production release plan section 3).
# Usage: release-check.sh APP_APK TEST_APK PACKAGE LABEL OUTDIR
# Runs one fixed sequence on a build and prints "RC <label> <name> <value>" lines, so the release build
# can be compared with the accepted 0.1.8-dev perfcheck and the 1.0.0-rc1 perfcheck on the same emulator:
#   1. weather put in the app's store (TileDeviceTest#prepare fresh_day), then a cold launch;
#   2. 30 s of the live sky, 16 touch swipes, 40 bezel steps (if the emulator has a bezel): frames and jank;
#   3. the About page at the end of the list: is there a "Sky:" line (UI Automator reads the screen);
#   4. the log: the app's diagnostic lines by tag, and crashes;
#   5. the Tile: added, screenshot, 3 taps (one copy of the app);
#   6. ReleaseCheckDeviceTest inside the app: build settings and the files the app wrote.
# Created By Shane BlackbuRn
set -u
APP="$1"; TEST="$2"; PKG="$3"; LABEL="$4"; OUT="$5"; mkdir -p "$OUT"
RUNNER=$PKG.test/androidx.test.runner.AndroidJUnitRunner
SVC=$PKG/io.github.shanebl030glitch.rbsbweather.tile.WeatherTileService
p() { echo "RC $LABEL $1 $2"; }
W=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | cut -dx -f1); W=${W:-432}
swipe_up()   { adb shell input swipe $((W/2)) $((W*3/4)) $((W/2)) $((W/5)) 120; }
swipe_down() { adb shell input swipe $((W/2)) $((W/5)) $((W/2)) $((W*3/4)) 120; }
rot() { adb shell input rotaryencoder scroll --axis SCROLL,"$1" > /dev/null 2>&1 || adb shell input rotaryencoder scroll "$1" > /dev/null 2>&1; }
gfx() {  # janky %, frames and percentiles since the last reset
  adb shell dumpsys gfxinfo "$PKG" | tr -d '\r' > "$OUT/gfx-$1.txt"
  python3 - "$OUT/gfx-$1.txt" "$LABEL" "$1" <<'PY'
import re, sys
t = open(sys.argv[1]).read(); lab, ph = sys.argv[2], sys.argv[3]
def g(rx):
    m = re.search(rx, t); return m.group(1) if m else "?"
print(f"RC {lab} {ph}.frames {g(r'Total frames rendered: (\d+)')}")
print(f"RC {lab} {ph}.janky {g(r'Janky frames: \d+ \(([\d.]+)%\)')}%")
print(f"RC {lab} {ph}.p50/p90/p99 {g(r'50th percentile: (\d+)ms')}/{g(r'90th percentile: (\d+)ms')}/{g(r'99th percentile: (\d+)ms')} ms")
PY
}

adb uninstall "$PKG" > /dev/null 2>&1; adb uninstall "$PKG.test" > /dev/null 2>&1
adb install -r -t "$APP" > /dev/null && adb install -r -t "$TEST" > /dev/null || { p install FAILED; exit 1; }
p apk "$(basename "$APP") $(sha256sum "$APP" | cut -d' ' -f1)"
adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#prepare -e scenario fresh_day "$RUNNER" > "$OUT/prepare.txt" 2>&1
grep -q "OK (1 test)" "$OUT/prepare.txt" && p weather stored || { p weather "NOT STORED"; tail -20 "$OUT/prepare.txt"; }

# 1. cold launch
adb shell am force-stop "$PKG"; adb logcat -c; adb logcat -b crash -c
L=$(adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/io.github.shanebl030glitch.rbsbweather.MainActivity" | tr -d '\r')
p launch.ms "$(echo "$L" | grep -oE 'TotalTime: [0-9]+' | grep -oE '[0-9]+')"
sleep 5; adb shell dumpsys gfxinfo "$PKG" reset > /dev/null
# 2. sky, touch, bezel
sleep 30; gfx sky; adb exec-out screencap -p > "$OUT/sky.png"
adb shell dumpsys gfxinfo "$PKG" reset > /dev/null
for _ in $(seq 1 8); do swipe_up; sleep 0.4; done; for _ in $(seq 1 8); do swipe_down; sleep 0.4; done; sleep 1; gfx touch
if adb shell getprop ro.kernel.qemu > /dev/null && adb shell input rotaryencoder scroll --axis SCROLL,1 > /dev/null 2>&1; then
  sleep 2; for _ in 1 2 3; do swipe_down; done; sleep 2
  adb shell dumpsys gfxinfo "$PKG" reset > /dev/null
  for _ in $(seq 1 20); do rot 1; sleep 0.12; done; for _ in $(seq 1 20); do rot -1; sleep 0.12; done; sleep 1.5; gfx bezel
else p bezel "n/a (no rotary input on this emulator)"; fi
# 3. About: to the end of the list, wait past one 10-second sky window, read the screen
for _ in $(seq 1 30); do swipe_up; sleep 0.25; done; sleep 12
adb exec-out screencap -p > "$OUT/about.png"
dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$1" > /dev/null 2>&1; }
dump "$OUT/about-ui.xml"
# the version and credit lines sit higher up About than its last screen: step back up a little at a
# time (up to 5 short swipes), reading the screen each time, until the version line has been seen
for k in 2 3 4 5 6; do
  grep -q 'text="Version ' "$OUT"/about-ui*.xml 2>/dev/null && break
  adb shell input swipe $((W/2)) $((W*2/5)) $((W/2)) $((W*3/5)) 250; sleep 2; dump "$OUT/about-ui-$k.xml"
done
adb exec-out screencap -p > "$OUT/about-2.png"
if [ -s "$OUT/about-ui.xml" ]; then
  cat "$OUT"/about-ui*.xml 2>/dev/null > "$OUT/about-all.xml"
  p about.texts "$(grep -oE 'text="[^"]+"' "$OUT/about-all.xml" | sort -u | sed 's/text=//' | tr '\n' ' ' | cut -c1-400)"
  p about.version "$(grep -oE 'text="Version [^"]*"' "$OUT/about-all.xml" | head -1)"
  p about.credit "$(grep -c 'Created By Shane BlackbuRn' "$OUT/about-all.xml")"
  p about.sky-line "$(grep -oE 'text="Sky: [^"]{0,40}' "$OUT/about-ui.xml" | head -1 | sed 's/text=//')"
  p about.sky-lines "$(grep -c 'text="Sky: ' "$OUT/about-all.xml")"
else p about.ui "(UI Automator gave no dump)"; fi
adb shell dumpsys meminfo "$PKG" | tr -d '\r' > "$OUT/meminfo.txt"
p memory.pss-kb "$(grep -m1 -E 'TOTAL PSS:|TOTAL:' "$OUT/meminfo.txt" | grep -oE '[0-9]+' | head -1)"
# where the memory is (App Summary, PSS in KB): Java heap, native heap, code, graphics, other, system
p memory.summary "$(sed -n '/App Summary/,/TOTAL/p' "$OUT/meminfo.txt" | grep -E 'Java Heap|Native Heap|Code|Stack|Graphics|Private Other|System' | sed -E 's/ +/ /g; s/^ //' | awk -F: '{split($2,a," "); printf "%s %s; ", $1, a[1]}')"
# 4. the log
adb logcat -d -v brief | tr -d '\r' > "$OUT/logcat.txt"
for tag in RBSBSky RBSBInput RBSBTile RBSBLink; do p log.$tag "$(grep -cE "/$tag *\(" "$OUT/logcat.txt")"; done   # brief format pads short tags
p log.rotary "$(grep -c 'ROTARY' "$OUT/logcat.txt")"
p log.sky-window "$(grep -c 'SKY FRAME WINDOW' "$OUT/logcat.txt")"
adb logcat -b crash -d | tr -d '\r' > "$OUT/crash.txt"
p crashes "$(grep -c "Process: $PKG" "$OUT/crash.txt")"
# 5. the Tile (the release build writes no Tile log, so it is judged by screenshot and taps)
R=$(adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component "$SVC" 2>&1 | tr -d '\r')
IDX=$(echo "$R" | grep -oE 'Index=\[[0-9]+\]' | grep -oE '[0-9]+' | head -1)
p tile.added "$([ -n "$IDX" ] && echo "yes, index $IDX" || echo "NO ($(echo "$R" | tail -1))")"
show() { adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1; adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index "${IDX:-0}" > /dev/null 2>&1; }
show; sleep 30; show; sleep 10; adb exec-out screencap -p > "$OUT/tile.png"
adb shell am force-stop "$PKG"
for i in 1 2 3; do show; sleep 4; adb shell input tap $((W/2)) $((W/2)); sleep 4; [ "$i" = 1 ] && adb exec-out screencap -p > "$OUT/after-tap.png"; done
p tile.taps-copies "$(adb shell dumpsys activity activities 2>/dev/null | tr -d '\r' | grep -c "Hist  #.*$PKG/.*MainActivity")"
adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation remove-tile --ecn component "$SVC" > /dev/null 2>&1
# 6. inside the app
adb logcat -c
adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.release.ReleaseCheckDeviceTest "$RUNNER" > "$OUT/releasecheck.txt" 2>&1
p device-test "$(grep -q 'OK (1 test)' "$OUT/releasecheck.txt" && echo PASS || echo FAIL)"
p device-report "$(adb logcat -d -s RBSBReleaseCheck:I | tr -d '\r' | grep -oE 'RELEASECHECK.*' | head -1)"
grep -q 'OK (1 test)' "$OUT/releasecheck.txt" || grep -E "AssertionError|Error|expected" "$OUT/releasecheck.txt" | head -5
