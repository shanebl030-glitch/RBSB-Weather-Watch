#!/usr/bin/env bash
# The private Google Play beta build on a Wear OS emulator: installs it, checks it is NOT
# debuggable and is the +beta version, opens it with no phone data, and checks it shows the
# labelled sample weather (SAMPLE DATA · 1/18), steps to the next sample with a tap, and doesn't
# crash. Screenshots: beta-sky.png, beta-sky-2.png. Prints "BETA BUILD ON EMULATOR: PASS|FAIL".
#
#   beta-smoke.sh BETA.apk OUT_DIR
#
# Created By Shane BlackbuRn

set -u
APK="$1"; OUT="$2"; mkdir -p "$OUT"
PKG=io.github.shanebl030glitch.rbsbweather.dev
FAIL=0
bad() { echo "BETA FAIL: $*"; FAIL=1; }
ok() { echo "BETA OK: $*"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml > "$OUT/beta-ui.xml" 2>/dev/null; }

[ -f "$APK" ] || { echo "BETA BUILD ON EMULATOR: FAIL (no beta APK)"; exit 1; }
echo "== the private Google Play beta build"
adb logcat -c 2>/dev/null
out=$(adb install -r "$APK" 2>&1); echo "$out" | tail -1
case "$out" in *Success*) ok "installed" ;; *) bad "install: $out" ;; esac

info=$(adb shell dumpsys package "$PKG" | tr -d '\r')
ver=$(echo "$info" | sed -n 's/^ *versionName=//p' | head -1)
code=$(echo "$info" | sed -n 's/^ *versionCode=\([0-9]*\).*/\1/p' | head -1)
flags=$(echo "$info" | grep -m1 -E "^ *flags=\[" )
echo "version $ver ($code); $flags"
case "$ver" in *+beta) ok "version $ver" ;; *) bad "version name '$ver' is not a +beta build" ;; esac
[ "${code:-0}" -ge 1100000000 ] && ok "beta version code $code" || bad "version code $code is not in the beta range"
echo "$flags" | grep -q DEBUGGABLE && bad "the beta build is debuggable" || ok "not debuggable"

# no phone data (as on Shane's watch until the phone beta exists): clear what the earlier tests stored
adb shell pm clear "$PKG" > /dev/null 2>&1
adb shell am start -n "$PKG/io.github.shanebl030glitch.rbsbweather.MainActivity" > /dev/null 2>&1
sleep 12
adb shell pidof "$PKG" > /dev/null && ok "running after 12 s" || bad "not running after 12 s"
dump
if grep -q "SAMPLE DATA" "$OUT/beta-ui.xml"; then ok "shows the labelled sample weather"; else bad "no SAMPLE DATA label on screen"; fi
grep -q "1/18" "$OUT/beta-ui.xml" && ok "sample 1 of 18" || bad "sample counter 1/18 not shown"
adb exec-out screencap -p > "$OUT/beta-sky.png"

# a tap on the sky moves to the next sample (as the checklist tells Shane)
size=$(adb shell wm size | tr -d '\r' | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -1)
set -- $size
adb shell input tap $(( $1 / 2 )) $(( $2 / 2 )); sleep 4
dump
grep -q "2/18" "$OUT/beta-ui.xml" && ok "a tap moves to sample 2 of 18" || bad "a tap did not move to the next sample"
adb exec-out screencap -p > "$OUT/beta-sky-2.png"

crash=$(adb logcat -d -b crash 2>/dev/null | grep -c "$PKG")
[ "${crash:-0}" = 0 ] && ok "no crash" || { bad "crash logged"; adb logcat -d -b crash | tail -30; }
adb logcat -d 2>/dev/null | grep -q "ANR in $PKG" && bad "ANR logged" || ok "no ANR"

[ $FAIL = 0 ] && echo "BETA BUILD ON EMULATOR: PASS" || echo "BETA BUILD ON EMULATOR: FAIL"
exit $FAIL
