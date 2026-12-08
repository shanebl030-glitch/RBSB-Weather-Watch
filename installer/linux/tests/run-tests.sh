#!/usr/bin/env bash
# Scenario tests for rbsb-watch-installer, with a simulated adb, Avahi and windows (tests/fake-*).
# Each scenario sets up a watch (and sometimes a phone), scripts the answers a person would give,
# runs the installer, and checks what it showed and did. Created By Shane BlackbuRn
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
INST="${INSTALLER:-$HERE/../rbsb-watch-installer}"
PASS=0; FAIL=0; FAILED=()
APKNAME="rbsb-weather-watch_0.1.0-dev_debug.apk"
WATCH="192.168.1.50:40001"

setup() {   # fresh state for one scenario
  T=$(mktemp -d); export FA="$T/adb" FZ="$T/zen" HOME="$T/home"
  mkdir -p "$FA/dev" "$FA/state" "$FA/pkgs" "$FZ" "$HOME/Downloads"
  : > "$FZ/answers"; : > "$FZ/shown"; : > "$FA/calls"
  echo "$WATCH" > "$FA/watch_addr"; echo "192.168.1.50:37000" > "$FA/pair_addr"
  echo "watch SM-R950 34" > "$FA/watch_spec"
  head -c 4096 /dev/urandom > "$HOME/Downloads/$APKNAME"
  (cd "$HOME/Downloads" && sha256sum "$APKNAME" > SHA256SUMS)
  export RBSB_ADB="$HERE/fake-adb" RBSB_ZENITY="$HERE/fake-zenity" RBSB_AVAHI="$HERE/fake-avahi"
  export RBSB_MY_IP="192.168.1.20" RBSB_PORT_OPEN="yes" RBSB_INSTALL_TIMEOUT=60
  unset XDG_STATE_HOME XDG_CONFIG_HOME
}
answers() { printf '%s\n' "$@" >> "$FZ/answers"; }
connected_watch() { echo device > "$FA/state/$WATCH"; cp "$FA/watch_spec" "$FA/dev/$WATCH"; touch "$FA/paired"; }
run() { timeout 120 bash "$INST" >"$T/stdout" 2>&1; echo $? > "$T/rc"; }
shown() { grep -q -- "$1" "$FZ/shown"; }
errors_say() { grep -q -- "$1" "$FZ/errors" 2>/dev/null; }
installed() { [ -f "$FA/pkgs/$WATCH/io.github.shanebl030glitch.rbsbweather.dev" ]; }
check() {   # name, then conditions as strings to eval
  local name="$1"; shift; local ok=1 c
  for c in "$@"; do if ! eval "$c"; then ok=0; echo "    not true: $c"; fi; done
  grep -q "fake zenity: no answer left" "$FZ/shown" && { ok=0; echo "    the installer asked more questions than the scenario answers"; }
  [ -s "$FZ/answers" ] && { ok=0; echo "    unused answers: $(tr '\n' ' ' < "$FZ/answers")"; }
  if [ $ok = 1 ]; then PASS=$((PASS+1)); echo "PASS  $name"
  else FAIL=$((FAIL+1)); FAILED+=("$name"); echo "FAIL  $name"; echo "    --- windows shown:"; sed 's/^/      /' "$FZ/shown"; fi
  rm -rf "$T"
}
MENU_INSTALL="0|Install or update RBSB-Weather Watch"; CLOSE="1|"

# 1. First time: type the address, not paired yet -> pairing -> install -> opened
setup
answers "$MENU_INSTALL" "0|$WATCH" "0|37000" "0|123456" "0|" "$CLOSE"
run
check "first install: pair, install, open" "! grep -q 123456 '$HOME/.local/state/rbsb-watch-installer/installer.log'" installed "[ -f '$FA/paired' ]" "grep -q '$WATCH' '$FA/opened'" "shown 'info: Done: RBSB-Weather Watch 0.1.0-dev'" "shown 'Pair this computer'" "[ \$(cat $T/rc) = 0 ]"

# 2. Next time: paired before, the watch is found on the network by itself; update keeps settings
setup; touch "$FA/paired"; echo "192.168.1.50 40001" > "$FA/avahi__adb-tls-connect__tcp"
mkdir -p "$FA/pkgs/$WATCH"; echo "0.0.9-dev" > "$FA/pkgs/$WATCH/io.github.shanebl030glitch.rbsbweather.dev"
answers "$MENU_INSTALL" "0|" "$CLOSE"
run
check "update: found automatically, no address or code typed" installed "shown 'info: Done: RBSB-Weather Watch'" "shown 'question: Connected to Galaxy Watch (SM-R950)'" "grep -q 'asked: Update (now 0.0.9-dev' '$HOME/.local/state/rbsb-watch-installer/installer.log'" "! shown 'Pair this computer'" "! shown 'entry:'" "grep -q 'install -r' '$FA/calls'"

# 3. Wrong pairing code -> clear message, nothing installed, back to the menu
setup; echo wrong > "$FA/pair_result"
answers "$MENU_INSTALL" "0|$WATCH" "0|192.168.1.50:37000" "0|111111" "1|" "$CLOSE"
run
check "wrong pairing code" "! installed" "errors_say 'pairing code didn.t match'"

# 4. Watch on a different network
setup; export RBSB_MY_IP="10.0.0.5"; export RBSB_PORT_OPEN="no"
answers "$MENU_INSTALL" "0|$WATCH" "1|" "$CLOSE"
run
check "different networks" "! installed" "errors_say 'different networks'"

# 5. Nothing answers at the address (wireless debugging off / port changed)
setup; export RBSB_PORT_OPEN="no"
answers "$MENU_INSTALL" "0|$WATCH" "1|" "$CLOSE"
run
check "nothing answers" "! installed" "errors_say 'Nothing answers'" "errors_say 'port number changes'"

# 6. Damaged download: checksum mismatch -> nothing installed, no connection attempted
setup; echo "extra" >> "$HOME/Downloads/$APKNAME"; connected_watch
answers "$MENU_INSTALL" "$CLOSE"
run
check "damaged APK refused" "! installed" "errors_say 'match its checksum'" "! grep -q 'install' '$FA/calls'"

# 7. No SHA256SUMS -> refused
setup; rm "$HOME/Downloads/SHA256SUMS"; connected_watch
answers "$MENU_INSTALL" "$CLOSE"
run
check "no checksum file refused" "! installed" "errors_say 'no checksum'"

# 8. The phone's address typed by mistake -> refused, phone untouched
setup; echo "192.168.1.30:5555" > "$FA/phone_addr"
answers "$MENU_INSTALL" "0|192.168.1.30:5555" "$CLOSE"
run
check "phone address refused" "! installed" "errors_say 'is not a watch'" "! grep -q '^-s 192.168.1.30:5555 install' '$FA/calls'" "! grep -q 'uninstall' '$FA/calls'"

# 9. A phone plugged in by USB and the watch connected: only the watch is used
setup; connected_watch; echo device > "$FA/state/R58N123PHONE"; echo "phone Galaxy-A22 33" > "$FA/dev/R58N123PHONE"
answers "$MENU_INSTALL" "0|" "$CLOSE"
run
check "phone plugged in: watch only" installed "shown 'info: Done: RBSB-Weather Watch'" "! grep -q 'R58N123PHONE install' '$FA/calls'" "! grep -q '^-s R58N123PHONE \(install\|uninstall\|shell am\|shell settings\)' '$FA/calls'"

# 10. Two watches connected -> asked which
setup; connected_watch; echo device > "$FA/state/192.168.1.51:40002"; echo "watch SM-R930 34" > "$FA/dev/192.168.1.51:40002"
answers "$MENU_INSTALL" "0|$WATCH" "0|" "$CLOSE"
run
check "two watches: choose one" installed "shown 'info: Done: RBSB-Weather Watch'" "shown 'More than one watch'" "! grep -q '192.168.1.51:40002 install' '$FA/calls'"

# 11. A copy signed with another key on the watch -> offered remove + install
setup; connected_watch; echo "INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match" > "$FA/install_result"
mkdir -p "$FA/pkgs/$WATCH"; echo "0.1.0-dev" > "$FA/pkgs/$WATCH/io.github.shanebl030glitch.rbsbweather.dev"; echo Success > "$FA/install_result.after_uninstall"
answers "$MENU_INSTALL" "0|" "0|" "$CLOSE"
run
check "different key: remove and reinstall" installed "shown 'info: Done: RBSB-Weather Watch'" "grep -q 'uninstall io.github.shanebl030glitch.rbsbweather.dev' '$FA/calls'" "shown 'signed with a different key'"

# 12. Newer version on the watch
setup; connected_watch; echo "INSTALL_FAILED_VERSION_DOWNGRADE" > "$FA/install_result"
answers "$MENU_INSTALL" "0|" "$CLOSE"
run
check "downgrade refused" "errors_say 'newer version'"

# 13. Watch storage full
setup; connected_watch; echo "INSTALL_FAILED_INSUFFICIENT_STORAGE" > "$FA/install_result"
answers "$MENU_INSTALL" "0|" "$CLOSE"
run
check "storage full" "errors_say 'out of storage'"

# 14. Install hangs (weak Wi-Fi) -> stopped with an explanation
setup; connected_watch; echo sleep > "$FA/install_result"; export RBSB_INSTALL_TIMEOUT=3
answers "$MENU_INSTALL" "0|" "$CLOSE"
run
check "install timeout explained" "! installed" "errors_say 'took too long'"

# 15. Old watch (Wear OS 3)
setup; echo "watch SM-R870 30" > "$FA/watch_spec"; connected_watch
answers "$MENU_INSTALL" "$CLOSE"
run
check "old watch refused" "! installed" "errors_say 'Wear OS 4 or newer'"

# 16. Remove the beta
setup; connected_watch; mkdir -p "$FA/pkgs/$WATCH"; echo "0.1.0-dev" > "$FA/pkgs/$WATCH/io.github.shanebl030glitch.rbsbweather.dev"
answers "0|Remove RBSB-Weather Watch from the watch" "0|io.github.shanebl030glitch.rbsbweather.dev" "0|" "$CLOSE"
run
check "remove the beta" "! installed" "shown 'info: Removed from the watch'"

# 17. Turn off wireless debugging
setup; connected_watch
answers "0|Turn off Wireless debugging on the watch" "0|" "$CLOSE"
run
check "turn off wireless debugging" "[ \"\$(cat '$FA/wifi_debug' 2>/dev/null)\" = off ]" "shown 'info: Wireless debugging is off'"

# 18. Check the connection
setup; connected_watch
answers "0|Check the connection to the watch" "1|" "$CLOSE"
run
check "check connection" "shown 'question: Connected to your watch: Galaxy Watch (SM-R950)'" "! installed"

# 19. adb too old (Linux Mint 21)
setup; echo 29.0.6 > "$FA/version"
answers "$MENU_INSTALL" "$CLOSE"
run
check "old adb explained" "errors_say 'too old'" "! installed"

# 20. Address typed wrongly
setup
answers "$MENU_INSTALL" "0|192.168.1.50" "1|" "$CLOSE"
run
check "badly typed address" "errors_say 'isn.t an address with a port'" "! installed"

# 21. Several APKs in Downloads -> choose
setup; cp "$HOME/Downloads/$APKNAME" "$HOME/Downloads/rbsb-weather-watch_0.0.9-dev_debug.apk"
(cd "$HOME/Downloads" && sha256sum rbsb-weather-watch_*.apk > SHA256SUMS); connected_watch
answers "$MENU_INSTALL" "0|1" "0|" "$CLOSE"
run
check "several APKs: choose one" installed "shown 'info: Done: RBSB-Weather Watch'" "shown 'Several RBSB-Weather Watch files'" "grep -q 'install -r .*0.1.0-dev_debug.apk' '$FA/calls'"

# 22. Check the connection, then "Install now" straight from its window (no second connection)
setup; connected_watch
answers "0|Check the connection to the watch" "0|" "0|" "$CLOSE"
run
check "check, then install now" installed "shown 'question: Connected to your watch'" "shown 'info: Done: RBSB-Weather Watch'" "[ \$(grep -c '^connect' '$FA/calls') = 0 ]"

# 23. "Choose another file" in the confirmation window -> file chooser -> install that file
setup; connected_watch; mkdir -p "$HOME/Other/sub/apk"; cp "$HOME/Downloads/$APKNAME" "$HOME/Downloads/SHA256SUMS" "$HOME/Other/sub/apk/"
answers "$MENU_INSTALL" "1|Choose another file" "0|$HOME/Other/sub/apk/$APKNAME" "0|" "$CLOSE"
run
check "choose another file" installed "shown 'file-selection:'" "grep -q 'install -r .*Other/sub/apk/$APKNAME' '$FA/calls'"

# 24. Diagnose a connection problem -> the diagnostic opens in a Terminal window
setup; printf '#!/bin/sh\necho "$@" > "%s/terminal"\n' "$T" > "$T/fake-terminal"; chmod +x "$T/fake-terminal"
export RBSB_TERMINAL="$T/fake-terminal"
answers "0|Diagnose a connection problem" "$CLOSE"
run; sleep 1
check "diagnose opens in a terminal" "grep -q 'rbsb-watch-diagnose' '$T/terminal'" "shown 'info: The connection diagnostic has opened'"
unset RBSB_TERMINAL

# 25. 1.0.2: after installing, the app is opened the way the watch's launcher opens it (MAIN/LAUNCHER), never with
#     a plain "am start -n" (that made the watch add a copy of the app on every later tap of its icon, 9 Dec 2026)
setup; connected_watch
answers "$MENU_INSTALL" "0|" "$CLOSE"
run
check "opens like the launcher" installed "grep -q 'shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n io.github.shanebl030glitch.rbsbweather.dev/io.github.shanebl030glitch.rbsbweather.MainActivity' '$FA/calls'" "! grep -qE 'shell am start (-W )?-n' '$FA/calls'"

echo
echo "SCENARIOS: $PASS passed, $FAIL failed"
[ $FAIL = 0 ] || { printf '  failed: %s\n' "${FAILED[@]}"; exit 1; }
