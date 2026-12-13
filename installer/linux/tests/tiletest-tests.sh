#!/usr/bin/env bash
# Tests for rbsb-watch-tiletest with a simulated adb (tests/fake-adb-tiletest): preflight refusals,
# "check" changes nothing, "restore" puts back the screen settings and the development app's data
# (verified file by file), and nothing is done to the production app.
# The full run is tested on a Wear OS 6 emulator (.github/workflows/tiletest-selftest.yml).
# Run: bash tests/tiletest-tests.sh       Created By Shane BlackbuRn
HERE=$(cd "$(dirname "$0")" && pwd); TT="$HERE/../rbsb-watch-tiletest"
export RBSB_ADB="$HERE/fake-adb-tiletest"
PASS=0; FAIL=0
ok() { if eval "$2"; then PASS=$((PASS + 1)); echo "PASS  $1"; else FAIL=$((FAIL + 1)); echo "FAIL  $1"; tail -5 "$T/out" 2>/dev/null; fi; }
setup() {
  T=$(mktemp -d); export FT="$T/ft" RBSB_OUT="$T/res"; mkdir -p "$FT/appdata/files/weather" "$FT/appdata/shared_prefs" "$T/apks"
  echo "cached weather" > "$FT/appdata/files/weather/snapshot.bin"; echo "<map/>" > "$FT/appdata/shared_prefs/prefs.xml"
  printf 'devapk' > "$T/apks/rbsb-weather-watch_1.0.0-rc1_debug.apk"; printf 'testapk' > "$T/apks/rbsb-weather-watch_1.0.0-rc1_tiletest.apk"
  (cd "$T/apks" && sha256sum *.apk > SHA256SUMS)
  echo "$T/apks/rbsb-weather-watch_1.0.0-rc1_debug.apk" > "$FT/apk-dev"; echo "$T/apks/rbsb-weather-watch_1.0.0-rc1_tiletest.apk" > "$FT/apk-test"
  echo SM-R950 > "$FT/model"; echo 1 > "$FT/plugged"; echo 80 > "$FT/level"
  echo 0 > "$FT/settings.stay_on_while_plugged_in"; echo 15000 > "$FT/settings.screen_off_timeout"
}
run() { bash "$TT" "$@" < /dev/null > "$T/out" 2>&1; echo $? > "$T/rc"; }
rc() { cat "$T/rc"; }

setup; run check "$T/apks"
ok "check: preflight OK on a good setup" "[ $(rc) = 0 ] && grep -q 'PREFLIGHT OK. Nothing was changed' '$T/out'"
ok "check: reports the installed APKs are exactly the delivered ones" "grep -q 'exactly the delivered rbsb-weather-watch_1.0.0-rc1_debug.apk' '$T/out' && grep -q 'exactly the delivered rbsb-weather-watch_1.0.0-rc1_tiletest.apk' '$T/out'"
ok "check: no setting written, no app data touched, no instrumentation, no install" "! grep -qE 'settings put|svc power|run-as .* tar -xf|rm -rf|am instrument|(^| )(install|uninstall|install-multiple)( |$)' '$FT/calls'"
ok "check: the production package is only looked up, never addressed" "! grep -E 'io.github.shanebl030glitch.rbsbweather( |\$)' '$FT/calls' | grep -vE 'pm path|dumpsys package' | grep -q ."
ok "check: records the clock and the watch" "grep -q 'clock: watch' '$T/out' && grep -q 'watch: SM-R950, Android 16' '$T/out'"

setup; echo SM-R910 > "$FT/model"; run check "$T/apks"
ok "refuses another watch model" "[ $(rc) = 1 ] && grep -q \"isn't a Galaxy Watch6 Classic\" '$T/out'"
setup; echo SM-R910 > "$FT/model"; RBSB_ANY_MODEL=1 run check "$T/apks"
ok "RBSB_ANY_MODEL=1 allows it (emulator self-test)" "[ $(rc) = 0 ]"
setup; printf 'other' > "$T/other.apk"; echo "$T/other.apk" > "$FT/apk-dev"; run check "$T/apks"
ok "refuses when the installed development app isn't the delivered APK" "[ $(rc) = 1 ] && grep -q 'is not the delivered' '$T/out'"
setup; : > "$FT/apk-test"; run check "$T/apks"
ok "refuses when the test package isn't installed" "[ $(rc) = 1 ] && grep -q \"test package isn't installed\" '$T/out'"
setup; printf 'tampered' > "$T/apks/rbsb-weather-watch_1.0.0-rc1_debug.apk"; run check "$T/apks"
ok "refuses APKs that don't match SHA256SUMS" "[ $(rc) = 1 ] && grep -q \"don't match SHA256SUMS\" '$T/out'"
setup; touch "$FT/notdebuggable"; run check "$T/apks"
ok "refuses a development app that isn't the debug build" "[ $(rc) = 1 ] && grep -q \"isn't the debug build\" '$T/out'"
setup; echo 0 > "$FT/plugged"; run check "$T/apks"
ok "refuses when the watch isn't on its charger" "[ $(rc) = 1 ] && grep -q 'Put the watch on its charger' '$T/out'"
setup; echo 20 > "$FT/level"; run check "$T/apks"
ok "refuses below 30 % battery" "[ $(rc) = 1 ] && grep -q 'Battery below 30' '$T/out'"
setup; touch "$FT/prod"; run check "$T/apks"
ok "notes an installed production app and says it isn't addressed" "[ $(rc) = 0 ] && grep -q 'production app: installed (versionName=0.7.3); this test never addresses it' '$T/out'"

# restore: a run stopped hard leaves its saved state; "restore" puts everything back and verifies the data
setup; R="$T/res"; mkdir -p "$R/private" "$R/results"
(cd "$FT/appdata" && tar -cf "$R/private/devapp-backup.tar" files shared_prefs)
printf "STAY='0'\nTIMEOUT='15000'\nFONT='null'\n" > "$R/private/originals"; touch "$R/private/data-changed"
echo 7 > "$FT/settings.stay_on_while_plugged_in"; echo 1800000 > "$FT/settings.screen_off_timeout"; echo 1.0 > "$FT/settings.font_scale"
rm -rf "$FT/appdata"; mkdir -p "$FT/appdata/files/tile-check"; echo "TEST DATA" > "$FT/appdata/files/tile-check/prepared.txt"
run restore "$R"
ok "restore: screen settings back (stay awake 0, timeout 15000, font setting removed)" "[ $(rc) = 0 ] && [ \$(cat '$FT/settings.stay_on_while_plugged_in') = 0 ] && [ \$(cat '$FT/settings.screen_off_timeout') = 15000 ] && [ ! -f '$FT/settings.font_scale' ]"
ok "restore: the app's data is exactly the backup again (test data gone)" "[ \"\$(cat '$FT/appdata/files/weather/snapshot.bin')\" = 'cached weather' ] && [ ! -e '$FT/appdata/files/tile-check' ] && grep -q 'restored and verified' '$T/out'"
ok "restore: says the production app was not touched" "grep -q 'production app was not touched' '$T/out'"

echo; echo "TILETEST TESTS: $PASS passed, $FAIL failed"
[ "$FAIL" = 0 ]
