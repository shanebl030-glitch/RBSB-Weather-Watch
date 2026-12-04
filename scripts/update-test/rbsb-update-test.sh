#!/usr/bin/env bash
# Phase B feasibility test: copies the update test files onto the watch (into the test app's own
# private folder), and collects the test log afterwards. Uses the connection the RBSB-Weather
# Watch Installer made ("Check the connection to the watch"). Changes nothing else on the watch.
#
#   bash rbsb-update-test.sh            copy the files in ./update-test to the watch
#   bash rbsb-update-test.sh --collect  save the watch's test log to ~/rbsb-update-test-log.txt
#   bash rbsb-update-test.sh --allow    only if the watch has no "install unknown apps" screen:
#                                       allow the test app to install updates (through adb)
#   bash rbsb-update-test.sh --clean    remove the copied test files from the watch
# Environment for CI: RBSB_NOGUI=1 (no windows), RBSB_SERIAL (the device to use).
# Created By Shane BlackbuRn
set -u
PKG=io.github.shanebl030glitch.rbsbweather.dev
HERE="$(cd "$(dirname "$0")" && pwd)"
# The test files: a folder "update-test" next to this script, or (downloaded one by one) the
# update-test_* files in the same folder as this script. Only update-test_* files are ever copied.
if [ -n "${RBSB_KIT:-}" ]; then KIT="$RBSB_KIT"; elif [ -d "$HERE/update-test" ]; then KIT="$HERE/update-test"; else KIT="$HERE"; fi
LOGOUT="${RBSB_LOGOUT:-$HOME/rbsb-update-test-log.txt}"
GUI=0
if [ "${RBSB_NOGUI:-}" != 1 ] && command -v zenity >/dev/null 2>&1 && [ -n "${DISPLAY:-}" ]; then GUI=1; fi

msg()  { echo "$1"; [ $GUI = 1 ] && zenity --info --title="RBSB update test" --width=520 --no-markup --text="$1" 2>/dev/null; return 0; }
fail() { echo "PROBLEM: $1" >&2; [ $GUI = 1 ] && zenity --error --title="RBSB update test" --width=520 --no-markup --text="$1" 2>/dev/null; exit 1; }

command -v adb >/dev/null 2>&1 || fail "adb isn't installed. Install the RBSB-Weather Watch Installer first."

# ---- the watch (never a phone)
W="${RBSB_SERIAL:-}"
if [ -z "$W" ]; then
  for d in $(adb devices | awk 'NR>1 && $2=="device" {print $1}'); do
    case "$(adb -s "$d" shell getprop ro.build.characteristics 2>/dev/null | tr -d '\r')" in *watch*) W="$d"; break ;; esac
  done
fi
[ -n "$W" ] || fail "No watch is connected.

Open the RBSB-Weather Watch Installer, choose 'Check the connection to the watch', click Close when it says Connected, then run this again."
A() { adb -s "$W" "$@"; }
ver=$(A shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | sed -n 's/^ *versionName=//p' | head -1)

case "${1:-}" in
  --collect)
    A shell run-as "$PKG" cat files/update-test-log.txt > "$LOGOUT" 2>/dev/null || fail "Couldn't read the test log from the watch. Has 'RBSB update test' been opened on the watch?"
    { echo "--- collected $(date '+%F %T'); installed now: ${ver:-not installed}"; } >> "$LOGOUT"
    msg "Saved the watch's test log to $LOGOUT (installed now: ${ver:-not installed}). Send this file to Claude."
    exit 0 ;;
  --allow)
    A shell appops set "$PKG" REQUEST_INSTALL_PACKAGES allow || fail "The watch refused the setting."
    ts=$(date '+%F %T')
    A shell "run-as $PKG sh -c 'echo \"$ts PERMISSION granted through adb (rbsb-update-test.sh --allow)\" >> files/update-test-log.txt'" 2>/dev/null
    msg "The test app may now install updates. On the watch, tap 'Look again' in RBSB update test."
    exit 0 ;;
  --clean)
    A shell run-as "$PKG" rm -rf files/updates && msg "Removed the test files from the watch." ; exit 0 ;;
  "") ;;
  *) fail "Unknown option: $1" ;;
esac

# ---- copy the kit
case "$ver" in 0.1.1-dev*) ;; *) fail "The watch has RBSB-Weather Watch ${ver:-(not installed)}, not the update-test build 0.1.1-dev.

Install rbsb-weather-watch_0.1.1-dev-updatetest_debug.apk with the RBSB-Weather Watch Installer first." ;; esac
ls "$KIT"/update-test_*.apk >/dev/null 2>&1 || fail "No update-test_*.apk files next to this script ($KIT). Put them in the same folder as rbsb-update-test.sh."
[ -f "$KIT/KIT-SHA256SUMS" ] || fail "KIT-SHA256SUMS is missing. Download it into the same folder as the test files."
( cd "$KIT" && sha256sum --quiet -c KIT-SHA256SUMS ) || fail "The downloaded test files don't match KIT-SHA256SUMS. Download them again."
A shell run-as "$PKG" true 2>/dev/null || fail "The test app isn't a debug build, so its private folder can't be reached."
A shell rm -rf /data/local/tmp/rbsb-ut; A shell mkdir -p /data/local/tmp/rbsb-ut
n=0
for f in "$KIT"/update-test_*.apk "$KIT"/update-test_*.apk.sha256; do
  [ -f "$f" ] || continue
  echo "copying $(basename "$f")..."; A push "$f" /data/local/tmp/rbsb-ut/ >/dev/null || fail "Copying $(basename "$f") failed. Keep the watch awake and close to the router, and try again."
  n=$((n+1))
done
A shell chmod 644 /data/local/tmp/rbsb-ut/'*'
A shell "run-as $PKG sh -c 'rm -rf files/updates && mkdir -p files/updates && cp /data/local/tmp/rbsb-ut/* files/updates/'" || fail "Couldn't put the files in the test app's folder."
A shell rm -rf /data/local/tmp/rbsb-ut
got=$(A shell run-as "$PKG" ls files/updates | tr -d '\r' | wc -l)
[ "$got" = "$n" ] || fail "Only $got of $n files arrived on the watch."
msg "Copied $n test files to the watch.

Now on the watch: open 'RBSB update test' from the app list (it is part of the test build)."
