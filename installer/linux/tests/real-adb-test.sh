#!/usr/bin/env bash
# The installer with REAL adb against a booted Wear OS emulator (CI). The answers a person would
# click are scripted (tests/fake-zenity); everything adb does is real: install, update, check,
# remove the real beta APK. Wireless pairing can't be tested on an emulator (real watch only).
# Usage: real-adb-test.sh <beta APK>     Created By Shane BlackbuRn
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"; INST="$HERE/../rbsb-watch-installer"; APK_IN="$1"
PKG=io.github.shanebl030glitch.rbsbweather.dev
HOME=$(mktemp -d); FZ=$(mktemp -d); export HOME FZ; mkdir -p "$HOME/Downloads"
cp "$APK_IN" "$HOME/Downloads/rbsb-weather-watch_0.1.0-dev_debug.apk"
(cd "$HOME/Downloads" && sha256sum rbsb-weather-watch_0.1.0-dev_debug.apk > SHA256SUMS)
export RBSB_ZENITY="$HERE/fake-zenity" RBSB_AVAHI=/bin/false RBSB_INSTALL_TIMEOUT=600
FAIL=0
step() {   # name, answers...
  local name="$1"; shift; : > "$FZ/shown"; : > "$FZ/errors"; printf '%s\n' "$@" > "$FZ/answers"
  timeout 900 bash "$INST" > /dev/null 2>&1
  echo "--- $name: windows shown"; sed 's/^/    /' "$FZ/shown"
  grep -q "no answer left" "$FZ/shown" && bad "$name: asked more questions than scripted"
  [ -s "$FZ/answers" ] && bad "$name: unused scripted answers: $(tr '\n' ' ' < "$FZ/answers")"
  [ -s "$FZ/errors" ] && { echo "    errors:"; sed 's/^/      /' "$FZ/errors"; }
}
ok() { echo "REALADB OK: $1"; }
bad() { echo "REALADB FAIL: $1"; FAIL=1; }
ver() { adb shell dumpsys package $PKG | tr -d '\r' | sed -n 's/^ *versionName=//p' | head -1; }
echo "Wear OS: API $(adb shell getprop ro.build.version.sdk | tr -d '\r'), model $(adb shell getprop ro.product.model | tr -d '\r'), characteristics $(adb shell getprop ro.build.characteristics | tr -d '\r')"
adb uninstall $PKG >/dev/null 2>&1

step "install (fresh)" "0|Install or update RBSB-Weather Watch" "0|" "1|"
v=$(ver); [ -n "$v" ] && ok "installed $v" || bad "not installed"
grep -q "info: Done: RBSB-Weather Watch" "$FZ/shown" && ok "Done window shown" || bad "no Done window"
sleep 4; adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity" | grep -q "$PKG" && ok "the app was opened on the watch" || bad "the app wasn't opened"
# 1.0.2 (9 Dec 2026): after the installer opened the app, three reopenings from the launcher must not add copies.
# The launcher's own request is used (MAIN/LAUNCHER, new task + reset-if-needed, as the watch's app list sends it).
copies() { adb shell dumpsys activity activities | tr -d '\r' | grep -c "Hist  #.*$PKG/.*MainActivity"; }
relaunch() { adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell am start -W -f 0x10200000 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/io.github.shanebl030glitch.rbsbweather.MainActivity" >/dev/null; sleep 3; }
relaunch; relaunch; relaunch
n=$(copies); [ "$n" = 1 ] && ok "1 copy after the installer's launch and 3 launcher reopenings" || bad "$n copies after the installer's launch and 3 launcher reopenings"
# The app's own protection (0.1.6 singleTop): even after the old plain request, reopenings add no copy.
adb shell am force-stop "$PKG"; adb shell am start -W -n "$PKG/io.github.shanebl030glitch.rbsbweather.MainActivity" >/dev/null; sleep 3   # deliberately the old request
relaunch; relaunch; relaunch
n=$(copies); echo "    copies after the old plain request + 3 launcher reopenings: $n (0.1.5 gave 4; 0.1.6 must give 1)"
case "$(ver)" in 0.1.[0-5]-*) ok "old app: recorded $n (no expectation)";; *) [ "$n" = 1 ] && ok "app protection: 1 copy" || bad "app protection: $n copies";; esac

step "update (same file again)" "0|Install or update RBSB-Weather Watch" "0|" "1|"
grep -q "asked: Update (now $v" "$HOME/.local/state/rbsb-watch-installer/installer.log" && ok "update recognised (now $v), settings kept" || bad "update not recognised"
[ "$(ver)" = "$v" ] && ok "still installed after the update" || bad "missing after the update"

step "check" "0|Check the connection to the watch" "1|" "1|"
grep -q "question: Connected to your watch" "$FZ/shown" && ok "check shows the watch" || bad "check failed"

step "check, then Install now" "0|Check the connection to the watch" "0|" "0|" "1|"
[ "$(grep -c "asked: Update (now $v" "$HOME/.local/state/rbsb-watch-installer/installer.log")" -ge 2 ] && [ "$(ver)" = "$v" ] && grep -q "info: Done: RBSB-Weather Watch" "$FZ/shown" && ok "Install now from Check updated the app" || bad "Install now from Check failed"

step "remove" "0|Remove RBSB-Weather Watch from the watch" "0|$PKG" "0|" "1|"
[ -z "$(ver)" ] && ok "removed" || bad "still installed after remove"
grep -q "info: Removed from the watch" "$FZ/shown" && ok "Removed window shown" || bad "no Removed window"

echo "--- the installer's log"; sed 's/^/    /' "$HOME/.local/state/rbsb-watch-installer/installer.log" | tail -40
[ $FAIL = 0 ] && echo "REALADB: ALL PASSED" || echo "REALADB: PROBLEMS FOUND"
exit $FAIL
