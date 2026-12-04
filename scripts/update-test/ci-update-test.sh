#!/usr/bin/env bash
# Phase B feasibility test on a Wear OS emulator (CI), with real adb and Android's real installer.
# Usage: ci-update-test.sh <kit folder>   (the kit built by .github/workflows/update-feasibility.yml)
# Prints UPDATETEST OK/FAIL/FINDING lines; ui dumps and the watch log go to $OUT.
# Created By Shane BlackbuRn
set -u
K="$1"; HERE="$(cd "$(dirname "$0")" && pwd)"; OUT="${OUT:-$PWD/update-test-evidence}"; mkdir -p "$OUT"
PKG=io.github.shanebl030glitch.rbsbweather.dev
ACT="$PKG/io.github.shanebl030glitch.rbsbweather.updatetest.UpdateTestActivity"
FAIL=0
ok()  { echo "UPDATETEST OK: $*"; }
bad() { echo "UPDATETEST FAIL: $*"; FAIL=1; }
finding() { echo "UPDATETEST FINDING: $*"; }
wlog() { adb shell run-as $PKG cat files/update-test-log.txt 2>/dev/null | tr -d '\r'; }
ver() { adb shell dumpsys package $PKG | tr -d '\r' | sed -n 's/^ *versionName=//p' | head -1; }
launch() { adb shell am force-stop $PKG; adb shell am start -n "$ACT" "$@" >/dev/null; sleep 8; }
dump() {   # $1 name -> $OUT/$1.xml
  local _; for _ in 1 2 3 4; do
    adb shell uiautomator dump /sdcard/rbsb-ui.xml >/dev/null 2>&1 && adb pull /sdcard/rbsb-ui.xml "$OUT/$1.xml" >/dev/null 2>&1 && return 0
    sleep 2
  done; return 1
}
tap() {   # $1 dump name, $2 regex for the label or resource id -> taps it (scrolling down up to 3 times); 1 if not found
  local xy n
  for n in 0 1 2 3; do
    dump "$1-$n" || return 1
    if xy=$(python3 "$HERE/uitap.py" "$OUT/$1-$n.xml" "$2"); then
      # shellcheck disable=SC2086
      adb shell input tap $xy; return 0
    fi
    adb shell input swipe 216 330 216 110 300; sleep 2   # scroll: buttons can be below the fold on a round 432 px screen
  done
  return 1
}
our_install() {   # $1 name: taps Install on the app's own confirmation and proves from the watch log it registered
  local before t; before=$(wlog | grep -c "USER tapped Install")
  for t in 1 2 3; do
    tap "$1-try$t" '^Install$' || { echo "  (try $t: no Install button on screen:)"; python3 "$HERE/uitap.py" "$OUT/$1-try$t-0.xml" --list 2>/dev/null | head -8; }
    sleep 3
    [ "$(wlog | grep -c "USER tapped Install")" -gt "$before" ] && return 0
    echo "  (try $t: the tap didn't register; retrying)"; sleep 3
  done
  return 1
}
failed_checks() { wlog | grep "CHECK $1 " | tail -1 | grep -oE "[A-Z_]+=FAIL" | sed 's/=FAIL//' | sort | tr '\n' ' ' | sed 's/ $//'; }

echo "Wear OS: API $(adb shell getprop ro.build.version.sdk | tr -d '\r'), $(adb shell getprop ro.product.model | tr -d '\r')"
adb uninstall $PKG >/dev/null 2>&1

# 1. the test build, opened once: the data marker is made
adb install -r "$K/rbsb-weather-watch_0.1.1-dev-updatetest_debug.apk" | tail -1
[ "$(ver)" = "0.1.1-dev+debug" ] && ok "test build 0.1.1-dev installed" || bad "test build not installed ($(ver))"
launch
M1=$(wlog | sed -n 's/.*LAUNCH 0\.1\.1-dev.* marker=\(M-[0-9a-f]*\).*/\1/p' | head -1)
[ -n "$M1" ] && ok "data marker made: $M1" || bad "no data marker"

# 2. copy all six test files with the same script Shane uses
RBSB_NOGUI=1 RBSB_KIT="$K/update-test-full" bash "$HERE/rbsb-update-test.sh" | tail -1
launch
check_file() {   # file, expected failing checks ("" = offered)
  local got; got=$(failed_checks "$1")
  if [ -z "$2" ]; then wlog | grep "CHECK $1 " | tail -1 | grep -q "INSTALL OFFERED" && ok "$1: all checks pass, install offered" || bad "$1: not offered ($got)"
  else [ "$got" = "$2" ] && wlog | grep "CHECK $1 " | tail -1 | grep -q REFUSED && ok "$1: refused, failed exactly: $got" || bad "$1: expected only $2 to fail, got '$got'"; fi
}
finding "signature read via: $(wlog | grep -o 'signature read via [^]]*' | sort -u | tr '\n' ';')"
check_file update-test_0.1.2-dev_good.apk ""
check_file update-test_0.1.2-dev_bad-checksum.apk CHECKSUM
check_file update-test_0.1.2-dev_no-checksum.apk CHECKSUM
check_file update-test_0.1.2-dev_other-key.apk SIGNING_KEY
check_file update-test_0.1.0-dev_older.apk VERSION
check_file update-test_0.1.2-dev_other-app.apk PACKAGE

# 3. the "install unknown apps" permission: is there a screen for it on Wear OS?
r=$(adb shell cmd package resolve-activity --brief -a android.settings.MANAGE_UNKNOWN_APP_SOURCES -d "package:$PKG" 2>/dev/null | tr -d '\r' | tail -1)
finding "install-unknown-apps settings screen on this image: ${r:-none}"
finding "permission before granting: $(adb shell appops get $PKG REQUEST_INSTALL_PACKAGES | tr -d '\r')"

# 4. without the permission: refused before Android's installer is involved
launch --es rbsb.select update-test_0.1.2-dev_good.apk
our_install confirm-no-permission || bad "our Install button didn't respond"
sleep 4
wlog | grep -q "INSTALL blocked: 'install unknown apps' not allowed" && ok "without permission: blocked, nothing installed" || bad "without permission: not blocked"
[ "$(ver)" = "0.1.1-dev+debug" ] && ok "still 0.1.1-dev" || bad "version changed to $(ver)"

# 5. permission granted (as rbsb-update-test.sh --allow would); then CANCEL Android's confirmation
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
launch --es rbsb.select update-test_0.1.2-dev_good.apk
our_install confirm-1 || bad "our Install button didn't respond (2)"
sleep 6
dump system-confirm-1; echo "Android's confirmation screen:"; python3 "$HERE/uitap.py" "$OUT/system-confirm-1.xml" --list
adb shell input swipe 216 330 216 110 300; sleep 2; dump system-confirm-1-scrolled; echo "...after scrolling down:"; python3 "$HERE/uitap.py" "$OUT/system-confirm-1-scrolled.xml" --list
adb shell input swipe 216 110 216 330 300; sleep 2
wlog | grep -q "RESULT waiting for the user's confirmation" && ok "Android asked the user to confirm" || bad "Android didn't ask for confirmation"
if tap system-confirm-1b '(cancel|no|don.t install|not now|.*:id/(button2|cancel.*|negative.*))'; then
  sleep 6
  wlog | grep -q "RESULT CANCELLED" && ok "cancelled by the user: nothing installed" || bad "cancel not reported"
  [ "$(ver)" = "0.1.1-dev+debug" ] && ok "still 0.1.1-dev after cancelling" || bad "changed after cancel: $(ver)"
else bad "no Cancel button found on Android's confirmation screen"; adb shell input keyevent KEYCODE_BACK; sleep 3; fi

# 6. accept: the update installs and the data is kept
adb logcat -c
launch --es rbsb.select update-test_0.1.2-dev_good.apk
our_install confirm-2 || bad "our Install button didn't respond (3)"
sleep 6
if tap system-confirm-2 '(install|update|ok|confirm|yes|.*:id/(button1|ok.*|install.*|positive.*|confirm.*))'; then
  for n in $(seq 1 12); do
    [ "$(ver)" = "0.1.2-dev+debug" ] && break
    sleep 5; dump after-accept-$n >/dev/null 2>&1
    echo "  after accepting, ${n}x5 s: top=$(adb shell dumpsys activity activities | tr -d '\r' | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -oE '[a-z0-9.]+/[A-Za-z0-9.$]+' | head -1)"
    python3 "$HERE/uitap.py" "$OUT/after-accept-$n.xml" --list 2>/dev/null | head -5
  done
  echo "--- Android's installer log (logcat)"
  adb logcat -d | grep -iE "PackageInstaller|PackageManager|InstallInstalling|InstallStart|rbsbweather|installd" | tail -60 | sed 's/^/    /' 
  [ "$(ver)" = "0.1.2-dev+debug" ] && ok "updated to 0.1.2-dev through Android's installer" || bad "not updated ($(ver))"
else bad "no Install/Update button found on Android's confirmation screen"; python3 "$HERE/uitap.py" "$OUT/system-confirm-2-0.xml" --list 2>/dev/null | head -10; fi
launch
M2=$(wlog | sed -n 's/.*LAUNCH 0\.1\.2-dev.* marker=\(M-[0-9a-f]*\).*/\1/p' | head -1)
[ -n "$M2" ] && [ "$M2" = "$M1" ] && ok "data kept: marker $M2 survived the update" || bad "data marker changed or missing ($M1 -> ${M2:-none})"
wlog | grep -q "LAUNCH 0.1.1-dev" && ok "the earlier test log survived the update too" || bad "the earlier log was lost"
check_file update-test_0.1.2-dev_good.apk VERSION   # the same file again is now refused (no reinstalling the same version)

wlog > "$OUT/watch-update-test-log.txt"
echo "--- the watch's test log"; sed 's/^/    /' "$OUT/watch-update-test-log.txt"
[ $FAIL = 0 ] && echo "UPDATETEST: ALL PASSED" || echo "UPDATETEST: PROBLEMS FOUND"
exit $FAIL
