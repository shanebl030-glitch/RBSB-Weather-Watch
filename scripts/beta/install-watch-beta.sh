#!/usr/bin/env bash
# RBSB-Weather Watch private beta: install, update or remove it on a Galaxy Watch from Linux.
#
#   ./install-watch-beta.sh                 install or update (keeps the beta's settings)
#   ./install-watch-beta.sh --uninstall     remove the beta from the watch
#   ./install-watch-beta.sh --check         only check the APK file and the connection
#
# Run it from the folder holding the APK and SHA256SUMS. The watch must already be paired and
# connected with adb over Wi-Fi (see BETA_INSTALL.md). Safety:
#   - the APK's SHA-256 checksum must match SHA256SUMS, or nothing is installed;
#   - it only ever talks to a device that reports itself as a watch, never to a phone, so your
#     phone and its RBSB-Weather 0.7.2 can't be touched, even if the phone is plugged in;
#   - it only installs or removes io.github.shanebl030glitch.rbsbweather.dev (the beta), never
#     anything else.
#
# Created By Shane BlackbuRn

set -u
APK_NAME="rbsb-weather-watch_0.1.6-dev_debug.apk"
PKG="io.github.shanebl030glitch.rbsbweather.dev"
ACTIVITY="$PKG/io.github.shanebl030glitch.rbsbweather.MainActivity"
ADB="${ADB:-adb}"
MODE="install"
case "${1:-}" in
  --uninstall) MODE="uninstall" ;;
  --check) MODE="check" ;;
  "") ;;
  -h|--help) sed -n '2,16p' "$0"; exit 0 ;;
  *) echo "Unknown option: $1 (use --uninstall, --check or nothing)"; exit 2 ;;
esac

say() { printf '%s\n' "$*"; }
stop() { say ""; say "STOPPED: $*"; exit 1; }

cd "$(dirname "$0")" || exit 1

# 1. adb
command -v "$ADB" >/dev/null 2>&1 || stop "adb is not installed. Run:  sudo apt install adb"
ver=$("$ADB" version 2>/dev/null | sed -n 's/^Version \([0-9]*\).*/\1/p' | head -1)
if [ -n "$ver" ] && [ "$ver" -lt 30 ] 2>/dev/null; then
  stop "this adb (version $ver) is too old for Wi-Fi pairing; version 30 or newer is needed."
fi
say "adb: OK (${ver:-version unknown})"

# 2. the APK and its checksum
if [ "$MODE" != "uninstall" ]; then
  [ -f "$APK_NAME" ] || stop "$APK_NAME is not in this folder ($(pwd))."
  [ -f SHA256SUMS ] || stop "SHA256SUMS is not in this folder."
  want=$(grep " \*\?$APK_NAME\$" SHA256SUMS | awk '{print $1}' | head -1)
  [ -n "$want" ] || stop "SHA256SUMS has no line for $APK_NAME."
  got=$(sha256sum "$APK_NAME" | awk '{print $1}')
  [ "$got" = "$want" ] || stop "the APK's checksum doesn't match SHA256SUMS. The file may be damaged or not the one sent. Nothing was installed.
  expected $want
  got      $got"
  say "APK checksum: OK ($got)"
fi

# 3. find the watch (only devices that say they are a watch)
watches=()
others=()
while read -r serial state; do
  [ -n "$serial" ] || continue
  if [ "$state" != "device" ]; then
    say "Note: $serial is '$state' (not ready). If it says 'unauthorized', allow debugging on the watch."
    continue
  fi
  chars=$("$ADB" -s "$serial" shell getprop ro.build.characteristics 2>/dev/null | tr -d '\r')
  case "$chars" in
    *watch*) watches+=("$serial") ;;
    *) others+=("$serial") ;;
  esac
done < <("$ADB" devices 2>/dev/null | tail -n +2 | awk 'NF>=2 {print $1, $2}')

for o in "${others[@]}"; do say "Ignoring $o: it is not a watch (phones are never touched)."; done
if [ "${#watches[@]}" -eq 0 ]; then
  stop "no watch is connected. On the watch: Settings > Developer options > Wireless debugging,
then on this computer:  adb connect <IP address>:<port>   (BETA_INSTALL.md, step 4)."
fi
if [ "${#watches[@]}" -gt 1 ]; then
  stop "more than one watch is connected (${watches[*]}). Disconnect the others with:  adb disconnect <address>"
fi
W="${watches[0]}"
model=$("$ADB" -s "$W" shell getprop ro.product.model 2>/dev/null | tr -d '\r')
sdk=$("$ADB" -s "$W" shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r')
say "Watch: $W ($model, Android API ${sdk:-?})"
if [ -n "$sdk" ] && [ "$sdk" -lt 33 ] 2>/dev/null; then
  stop "this watch runs Wear OS older than 4 (API $sdk). RBSB-Weather Watch needs Wear OS 4 or newer (Galaxy Watch6 and later)."
fi

installed_version() {
  "$ADB" -s "$W" shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | sed -n 's/^ *versionName=//p' | head -1
}

if [ "$MODE" = "check" ]; then
  v=$(installed_version)
  say "Beta on the watch now: ${v:-not installed}"
  say "Everything checks out. Run without --check to install."
  exit 0
fi

if [ "$MODE" = "uninstall" ]; then
  v=$(installed_version)
  [ -n "$v" ] || { say "The beta isn't installed on this watch. Nothing to do."; exit 0; }
  say "Removing the beta ($PKG, $v) from the watch..."
  out=$("$ADB" -s "$W" uninstall "$PKG" 2>&1)
  say "$out"
  case "$out" in *Success*) say "Done: the beta is removed. Nothing else on the watch or phone was changed."; exit 0 ;; esac
  stop "the watch didn't confirm the removal."
fi

# 4. install or update
before=$(installed_version)
if [ -n "$before" ]; then
  say "Updating the beta on the watch (now $before; its settings are kept)..."
else
  say "Installing the beta on the watch (this can take a minute over Wi-Fi)..."
fi
out=$("$ADB" -s "$W" install -r "$APK_NAME" 2>&1)
say "$out"
case "$out" in
  *Success*) ;;
  *INSTALL_FAILED_UPDATE_INCOMPATIBLE*)
    stop "the watch has a beta signed with a different key. Remove it first with:  ./install-watch-beta.sh --uninstall" ;;
  *) stop "the watch didn't accept the APK (see the message above)." ;;
esac
after=$(installed_version)
[ -n "$after" ] || stop "the install said Success, but the beta can't be found on the watch."
say "Installed: RBSB-Weather Watch $after"
"$ADB" -s "$W" shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$ACTIVITY" >/dev/null 2>&1 && say "Opened it on the watch." \
  || say "Open it from the watch's app list: 'RBSB-Weather'."
say ""
say "Done. Your phone and its RBSB-Weather 0.7.2 were not touched."
exit 0
