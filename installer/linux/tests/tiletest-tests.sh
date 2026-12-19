#!/usr/bin/env bash
# Tests for rbsb-watch-tiletest with a simulated adb (tests/fake-adb-tiletest). Commands "as the app" run for
# real in a local folder, so the backup checks, staging, swaps and verification are exercised, with failures
# injected: lost connection (before and mid-swap), staging lost, extraction failing, a corrupted or truncated
# backup, a different watch or app, too little space, settings that don't stick, a Tile removal that fails,
# Ctrl+C during the backup and twice during restoration. Also the read-only preflight and its refusals.
# The full run is tested on a Wear OS 6 emulator (.github/workflows/tiletest-selftest.yml).
# Run: bash tests/tiletest-tests.sh       Created By Shane BlackbuRn
HERE=$(cd "$(dirname "$0")" && pwd); TT="$HERE/../rbsb-watch-tiletest"
# A later "restore" asks before replacing data or settings that differ; these tests answer "replace" (r), as after a
# crash, unless a test sets another answer (k, or empty for no answer).
export RBSB_ADB="$HERE/fake-adb-tiletest" RBSB_TILE_SETTLE=0 RBSB_RESTORE_CHOICE=r
PASS=0; FAIL=0
ok() { if eval "$2"; then PASS=$((PASS + 1)); echo "PASS  $1"; else FAIL=$((FAIL + 1)); echo "FAIL  $1"; tail -8 "$T/out" 2>/dev/null; fi; }
setup() {
  T=$(mktemp -d); export FT="$T/ft" RBSB_OUT="$T/res"; mkdir -p "$FT/appdata/files/weather" "$FT/appdata/shared_prefs" "$FT/appdata/no_backup" "$T/apks"
  echo "cached weather" > "$FT/appdata/files/weather/snapshot.bin"; echo "<map/>" > "$FT/appdata/shared_prefs/prefs.xml"
  chmod 600 "$FT/appdata/shared_prefs/prefs.xml"; chmod 771 "$FT/appdata/files"
  printf 'devapk' > "$T/apks/rbsb-weather-watch_1.0.0-rc1_debug.apk"; printf 'testapk' > "$T/apks/rbsb-weather-watch_1.0.0-rc1_tiletest.apk"
  (cd "$T/apks" && sha256sum *.apk > SHA256SUMS)
  echo "$T/apks/rbsb-weather-watch_1.0.0-rc1_debug.apk" > "$FT/apk-dev"; echo "$T/apks/rbsb-weather-watch_1.0.0-rc1_tiletest.apk" > "$FT/apk-test"
  echo SM-R950 > "$FT/model"; echo 1 > "$FT/plugged"; echo 80 > "$FT/level"
  echo 0 > "$FT/settings.stay_on_while_plugged_in"; echo 15000 > "$FT/settings.screen_off_timeout"
  snap > "$T/orig"
}
# the app's data folder as a listing: every folder and file with its permissions and content (leftovers included)
snap() { (cd "$FT/appdata" && find . -mindepth 1 | sort | while read -r p; do if [ -L "$p" ]; then echo "l $(readlink "$p") $p"; elif [ -d "$p" ]; then echo "d $(stat -c %a "$p") $p"; else echo "f $(stat -c %a "$p") $(sha256sum < "$p" | cut -c1-16) $p"; fi; done); }
same_as_orig() { [ "$(snap)" = "$(cat "$T/orig")" ]; }
settings_orig() { [ "$(cat "$FT/settings.stay_on_while_plugged_in")" = 0 ] && [ "$(cat "$FT/settings.screen_off_timeout")" = 15000 ] && [ ! -f "$FT/settings.font_scale" ]; }
nomarkers() { local m; for m in data-changed settings-changed tile-added tile-owner; do [ -e "$RBSB_OUT/private/$m" ] && return 1; done; return 0; }
noviolations() { [ ! -s "$FT/violations" ]; }
# 1.0.7: the tests written before 1.0.7 exercise the add/remove Tile path, which 1.0.7 allows only on a positively
# identified emulator in add mode. Their runs and restores therefore use an emulator identity and RBSB_TILE_MODE=add
# (their preflight-only "check" tests keep the SM-R950). From the 1.0.7 Tile section on, LEGACY_EMU=0: the default
# is the physical watch, in owner mode, and each test sets the emulator explicitly where it means it.
LEGACY_EMU=1
LEGENV=()
legacy() {  # $1 the mode. Sets LEGENV and the fake's identity for a pre-1.0.7 test
  LEGENV=()
  [ "$LEGACY_EMU" = 1 ] && [ "${1:-}" != check ] || return 0
  echo sdk_gwear_x86_64 > "$FT/model"; touch "$FT/emulator"; LEGENV=(RBSB_ANY_MODEL=1 RBSB_TILE_MODE=add)
}
run() { legacy "${1:-}"; env "${LEGENV[@]}" bash "$TT" "$@" < /dev/null > "$T/out" 2>&1; echo $? > "$T/rc"; }
rc() { cat "$T/rc"; }
# A background job in a script starts with Ctrl+C (SIGINT) ignored, and bash can't trap a signal ignored on
# entry, so the run is started with SIGINT back at its default, as it is in a terminal.
bgrun() { legacy "${1:-}"; env "${LEGENV[@]}" python3 -c 'import os, signal, sys; signal.signal(signal.SIGINT, signal.SIG_DFL); os.execvp("bash", ["bash"] + sys.argv[1:])' "$TT" "$@" < /dev/null > "$T/out" 2>&1 & BG=$!; }
waitfor() { local _i; for _i in $(seq 1 150); do grep -q "$1" "$T/out" 2>/dev/null && return 0; sleep 0.2; done; return 1; }
bgdone() { wait "$BG"; echo $? > "$T/rc"; }

# ------------------------------------------------------------------ preflight
setup; run check "$T/apks"
ok "check: preflight OK on a good setup" "[ $(rc) = 0 ] && grep -q 'PREFLIGHT OK. Nothing was changed' '$T/out'"
ok "check: reports the installed APKs are exactly the delivered ones" "grep -q 'exactly the delivered rbsb-weather-watch_1.0.0-rc1_debug.apk' '$T/out' && grep -q 'exactly the delivered rbsb-weather-watch_1.0.0-rc1_tiletest.apk' '$T/out'"
ok "check: reports the app data is safe to back up and the free space" "grep -q 'files, .* KB, safe to back up (backed up: files shared_prefs databases no_backup app_dxmaker_cache; not: cache, code_cache); .* KB free on the watch, .* KB on this PC' '$T/out'"
ok "check: no setting written, no app data changed, no instrumentation, no install" "! grep -qE 'settings put|svc power|tar -xf|rm -rf|mv |mkdir|am instrument|(^| )(install|uninstall|install-multiple)( |$)' '$FT/calls' && same_as_orig"
ok "check: the production package is only looked up, never addressed" "! grep -E 'io.github.shanebl030glitch.rbsbweather( |\$)' '$FT/calls' | grep -vE 'pm path|pm list packages|dumpsys package' | grep -q ."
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
setup; ln -s weather/snapshot.bin "$FT/appdata/files/link"; run check "$T/apks"
ok "refuses app data holding a symbolic link" "[ $(rc) = 1 ] && grep -q 'link or special file' '$T/out'"
setup; echo x > "$FT/appdata/files/bad|name"; run check "$T/apks"
ok "refuses a file name it can't handle safely" "[ $(rc) = 1 ] && grep -q \"can't handle safely\" '$T/out'"
setup; mkdir "$FT/appdata/rbsb_restore_old"; run check "$T/apks"
ok "refuses while folders from an unfinished restore are on the watch" "[ $(rc) = 1 ] && grep -q 'unfinished restore' '$T/out'"
setup; echo 3000 > "$FT/space-kb"; run check "$T/apks"
ok "refuses when the watch hasn't room to restore safely" "[ $(rc) = 1 ] && grep -q 'Not enough free space' '$T/out'"

# ------------------------------------------------------------------ backup refusals: nothing changed
setup; touch "$FT/tar-drop"; run run "$T/apks"
ok "an incomplete backup from the watch is refused, nothing changed" "[ $(rc) = 1 ] && grep -q 'No complete, verified backup' '$T/out' && grep -q 'backup didn.t match the watch' '$T/out' && nomarkers && settings_orig && same_as_orig"
setup; touch "$FT/app-keeps-running"; run run "$T/apks"
ok "an app that keeps running isn't backed up, nothing changed" "[ $(rc) = 1 ] && grep -q 'kept restarting' '$T/out' && nomarkers && settings_orig"
setup; touch "$FT/slow-backup"; bgrun run "$T/apks"; waitfor "== Backup"; sleep 0.5; kill -INT "$BG"; bgdone
ok "Ctrl+C during the backup: exit 130, no markers, nothing changed, nothing to restore" "[ $(rc) = 130 ] && grep -q 'Stopped by you' '$T/out' && nomarkers && settings_orig && same_as_orig && ! grep -q 'Restoring the watch' '$T/out'"

# ------------------------------------------------------------------ complete restoration
setup; touch "$FT/dirty-on-stayon" "$FT/tile-add-ok"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "stopped by an error: everything restored and verified, exit 1" "[ $(rc) = 1 ] && grep -q 'restored and verified (every folder and file' '$T/out' && same_as_orig && settings_orig && nomarkers"
ok "markers were on disk before every change (data, settings, Tile)" "noviolations"
ok "the swap was journalled folder by folder" "grep -q 'swap files done' '$RBSB_OUT/private/journal.log' && grep -q 'swap no_backup done' '$RBSB_OUT/private/journal.log' && grep -q 'commit: EXACT, recovery-pending removed' '$RBSB_OUT/private/journal.log'"
ok "no staging or set-aside folders left on the watch" "! ls -a '$FT/appdata' | grep -q rbsb_restore"
ok "the Tile: removal requested and confirmed, reported as such (never 'verified')" "grep -q 'removal requested (the watch.s answer: result=1); absence confirmed by RBSB_TILE_CONFIRMED' '$T/out'"
run restore "$RBSB_OUT"
ok "restore after a complete restoration: re-checked read-only, exact, exit 0" "[ $(rc) = 0 ] && grep -q 'RESTORED EXACTLY (read-only check)' '$T/out'"

setup; touch "$FT/dirty-on-stayon"; RBSB_TILE_CONFIRMED=1 bgrun run "$T/apks"; waitfor "== The test"; kill -INT "$BG"; bgdone
ok "Ctrl+C during the session: exit 130 with a complete restore" "[ $(rc) = 130 ] && same_as_orig && settings_orig && nomarkers"

setup; touch "$FT/dirty-on-stayon" "$FT/tile-visible"; RBSB_LONG=0 RBSB_SHORT=1 RBSB_TILE_CONFIRMED=1 bgrun run "$T/apks"
for _i in $(seq 1 150); do [ -f "$RBSB_OUT/results/captures/short-1-0-warning-showing.png" ] && break; sleep 0.2; done
sleep 1; kill -INT "$BG"; bgdone
ok "Ctrl+C while a repeat is being timed (restoration inside the repeat): exit 130, everything restored" "[ -f '$RBSB_OUT/results/captures/short-1-0-warning-showing.png' ] && [ $(rc) = 130 ] && same_as_orig && settings_orig && nomarkers && noviolations && ! ls -a '$FT/appdata' | grep -q rbsb_restore"

# ------------------------------------------------------------------ the Tile
setup; touch "$FT/dirty-on-stayon"; run run "$T/apks"
ok "Tile add requested but not confirmed gone: exit 3, marker kept, data and settings still verified" "[ $(rc) = 3 ] && grep -q 'MANUAL STEP PENDING' '$T/out' && [ -f '$RBSB_OUT/private/tile-added' ] && same_as_orig && settings_orig && grep -q 'RESTORATION INCOMPLETE' '$T/out'"
touch "$FT/tile-remove-fails"; RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"
ok "a failed removal broadcast doesn't block it once confirmed gone: exit 0" "[ $(rc) = 0 ] && grep -q 'result=0); absence confirmed' '$T/out' && nomarkers"

# ------------------------------------------------------------------ lost connection mid-swap, then restore
setup; touch "$FT/dirty-on-stayon"; echo 1 > "$FT/offline-after-swaps"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "connection lost after the first swap: exit 3, data marker kept (settings, restored before the data, verified)" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/data-changed' ] && [ ! -f '$RBSB_OUT/private/settings-changed' ] && settings_orig && noviolations"
ok "  the replaced folder is kept on the watch, never deleted" "[ -d '$FT/appdata/rbsb_restore_old/files' ] && grep -q 'swap files done' '$RBSB_OUT/private/journal.log' && ! grep -q 'swap shared_prefs done' '$RBSB_OUT/private/journal.log'"
run restore "$RBSB_OUT"
ok "  restore while still disconnected: exit 3, nothing changed" "[ $(rc) = 3 ] && grep -q \"isn't connected\" '$T/out'"
rm -f "$FT/offline" "$FT/offline-after-swaps"; RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"
ok "  reconnected, restore: exit 0, data identical, settings back, no leftovers" "[ $(rc) = 0 ] && same_as_orig && settings_orig && nomarkers && grep -q 'RESTORED EXACTLY (full restoration)' '$T/out'"
run restore "$RBSB_OUT"
ok "  restore repeated: re-checked read-only, exact, exit 0" "[ $(rc) = 0 ] && grep -q 'RESTORED EXACTLY (read-only check)' '$T/out'"

# ------------------------------------------------------------------ staging lost, extraction failing
setup; touch "$FT/dirty-on-stayon" "$FT/evict-staging"; snap > "$T/expect-dirty"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "staging lost before the swap: exit 3, the app's live data not moved" "[ $(rc) = 3 ] && grep -q 'swap stopped at .files.' '$T/out' && [ -f '$FT/appdata/files/tile-check/prepared.txt' ]"
RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"
ok "  restore re-stages from the PC backup: exit 0, identical" "[ $(rc) = 0 ] && same_as_orig && nomarkers"
setup; touch "$FT/dirty-on-stayon" "$FT/fail-extract"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "copying the backup to the watch fails: exit 3, the app's data not touched" "[ $(rc) = 3 ] && grep -q 'copying the backup to the watch failed' '$T/out' && [ -f '$FT/appdata/files/tile-check/prepared.txt' ] && ! ls '$FT/appdata/rbsb_restore_old' >/dev/null 2>&1"

# ------------------------------------------------------------------ the backup itself checked before use
D="$T/res"; cp -a "$D" "$T/bad1"; cp -a "$D" "$T/bad2"
python3 -c "import sys; p=sys.argv[1]; b=bytearray(open(p,'rb').read()); b[700]^=1; open(p,'wb').write(b)" "$T/bad1/private/devapp-backup.tar"
snap > "$T/before"; RBSB_OUT="$T/bad1" RBSB_TILE_CONFIRMED=1 run restore "$T/bad1"
ok "a corrupted backup is refused: exit 3, nothing on the watch changed" "[ $(rc) = 3 ] && grep -q 'fails its checksum' '$T/out' && [ \"\$(snap)\" = \"\$(cat '$T/before')\" ]"
head -c 1536 "$T/bad2/private/devapp-backup.tar" > "$T/t" && mv "$T/t" "$T/bad2/private/devapp-backup.tar" && sha256sum < "$T/bad2/private/devapp-backup.tar" | cut -d' ' -f1 > "$T/bad2/private/backup.sha256"
RBSB_OUT="$T/bad2" RBSB_TILE_CONFIRMED=1 run restore "$T/bad2"
ok "a truncated backup with a matching checksum is still refused (content check)" "[ $(rc) = 3 ] && grep -q 'the backup fails its check' '$T/out' && [ \"\$(snap)\" = \"\$(cat '$T/before')\" ]"
echo 3000 > "$FT/space-kb"; rm -f "$FT/fail-extract"; RBSB_TILE_CONFIRMED=1 run restore "$D"
ok "too little space at restore: exit 3, nothing changed" "[ $(rc) = 3 ] && grep -q 'not enough free space' '$T/out' && [ \"\$(snap)\" = \"\$(cat '$T/before')\" ]"
rm -f "$FT/space-kb"
echo OTHERWATCH > "$FT/serialno"; RBSB_TILE_CONFIRMED=1 run restore "$D"
ok "another watch: not found by its serial number, exit 3, nothing changed" "[ $(rc) = 3 ] && grep -q \"isn't connected (serial number R95ABC123)\" '$T/out' && [ \"\$(snap)\" = \"\$(cat '$T/before')\" ]"
RBSB_SERIAL=192.168.1.50:5555 RBSB_TILE_CONFIRMED=1 run restore "$D"
ok "another watch named explicitly: identity refused, exit 3, nothing changed" "[ $(rc) = 3 ] && grep -q 'not the same watch' '$T/out' && [ \"\$(snap)\" = \"\$(cat '$T/before')\" ]"
rm -f "$FT/serialno"; printf 'otherbuild' > "$T/ob.apk"; echo "$T/ob.apk" > "$FT/apk-dev"; RBSB_TILE_CONFIRMED=1 run restore "$D"
ok "a different development app build installed: refused, exit 3, nothing changed" "[ $(rc) = 3 ] && grep -q \"isn't the one the backup was made with\" '$T/out' && [ \"\$(snap)\" = \"\$(cat '$T/before')\" ]"
echo "$T/apks/rbsb-weather-watch_1.0.0-rc1_debug.apk" > "$FT/apk-dev"; RBSB_TILE_CONFIRMED=1 run restore "$D"
ok "  the right watch and app again: restore completes, exit 0" "[ $(rc) = 0 ] && same_as_orig && settings_orig"

# ------------------------------------------------------------------ settings, and Ctrl+C during restoration
setup; touch "$FT/dirty-on-stayon" "$FT/fail-settings"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(H4) test settings that don't read back: stopped before any timing, everything as before, exit 1" "[ $(rc) = 1 ] && grep -q \"test settings couldn't be applied on the watch\" '$T/out' && ! grep -q '== The test' '$T/out' && same_as_orig && settings_orig && nomarkers"
setup; touch "$FT/dirty-on-stayon" "$FT/restore-put-error"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "settings that can't be put back: exit 3, settings marker kept, data still verified" "[ $(rc) = 3 ] && grep -q 'screen settings: NOT VERIFIED' '$T/out' && [ -f '$RBSB_OUT/private/settings-changed' ] && same_as_orig"
rm -f "$FT/restore-put-error"; run restore "$RBSB_OUT"
ok "  fixed, restore: settings verified, exit 0" "[ $(rc) = 0 ] && settings_orig && nomarkers"
setup; touch "$FT/dirty-on-stayon" "$FT/slow-swap"; RBSB_TILE_CONFIRMED=1 bgrun run "$T/apks"; waitfor "Restoring the watch"; sleep 0.5
kill -INT "$BG"; sleep 0.5; kill -INT "$BG"; bgdone
ok "Ctrl+C twice during restoration: ignored, the restore completes" "noviolations && grep -c 'Stopped by you' '$T/out' | grep -qx 0 && [ $(rc) = 1 ] && same_as_orig && settings_orig && nomarkers && grep -q 'commit: EXACT, recovery-pending removed' '$RBSB_OUT/private/journal.log'"

# ------------------------------------------------------------------ 1.0.2: records checked before every change
nochange() { settings_orig && same_as_orig && ! grep -q 'stay_on_while_plugged_in 7' "$FT/calls" && [ ! -e "$RBSB_OUT/private/recovery-pending" ] && nomarkers; }
for F in write:journal.log write:identity write:originals write:devapp-backup.tar write:backup.listing write:backup.sha256 write:recovery-pending; do
  setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=$F RBSB_TILE_CONFIRMED=1 run run "$T/apks"
  ok "a failing write before any change ($F): exit 1, nothing changed on the watch" "[ $(rc) = 1 ] && nochange && ! grep -q 'Restoring the watch' '$T/out'"
done
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=write:settings-changed RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "the settings marker can't be written: no change made, the rest verified, exit 1" "[ $(rc) = 1 ] && settings_orig && same_as_orig && ! grep -q 'stay_on_while_plugged_in 7' '$FT/calls' && nomarkers && [ ! -e '$RBSB_OUT/private/recovery-pending' ]"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=write:data-changed RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "the data marker can't be written (and still can't at restore): no change made, data untouched, exit 3" "[ $(rc) = 3 ] && settings_orig && same_as_orig && ! grep -q 'stay_on_while_plugged_in 7' '$FT/calls' && [ -f '$RBSB_OUT/private/recovery-pending' ] && ! ls '$RBSB_OUT/private' | grep -q '\.tmp$'"
run restore "$RBSB_OUT"
ok "  the fault gone, restore: verified, exit 0, nothing pending" "[ $(rc) = 0 ] && same_as_orig && settings_orig && [ ! -e '$RBSB_OUT/private/recovery-pending' ]"
setup; RBSB_TEST_FAULT=write:tile-added RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "the Tile marker can't be written: the Tile is never added, everything restored, exit 1" "[ $(rc) = 1 ] && ! grep -q 'operation add-tile' '$FT/calls' && grep -q \"Tile wasn't added\" '$T/out' && settings_orig && same_as_orig && nomarkers"

# ------------------------------------------------------------------ 1.0.2: the backup, listing, stop and settings checks
setup; touch "$FT/tar-exit-nonzero"; run run "$T/apks"
ok "a complete-looking tar with a non-zero adb status is refused, nothing changed" "[ $(rc) = 1 ] && grep -q 'copying the app.s data from the watch failed (remote status 1' '$T/out' && nochange"
setup; touch "$FT/tar-no-eof"; run run "$T/apks"
ok "a tar without its end-of-archive blocks is refused, nothing changed" "[ $(rc) = 1 ] && grep -q 'no end-of-archive marker' '$T/out' && nochange"
setup; touch "$FT/list-partial"; run check "$T/apks"
ok "a listing that failed part-way but looks plausible is refused" "[ $(rc) = 1 ] && grep -q \"data can't be backed up safely: reading the app's data on the watch failed\" '$T/out'"
setup; touch "$FT/pidof-transport-fail"; run run "$T/apks"
ok "pidof losing the connection doesn't count as 'stopped': refused, nothing changed" "[ $(rc) = 1 ] && grep -q \"couldn't confirm the development app had stopped\" '$T/out' && nochange"
setup; touch "$FT/force-stop-fails"; run run "$T/apks"
ok "a failing force-stop is refused, nothing changed" "[ $(rc) = 1 ] && grep -q 'stopping the development app failed' '$T/out' && nochange"
setup; touch "$FT/settings-get-fail"; run run "$T/apks"
ok "an original setting that can't be read: refused, nothing changed" "[ $(rc) = 1 ] && grep -q \"couldn't be read reliably\" '$T/out' && nochange"
setup; touch "$FT/settings-implausible"; run run "$T/apks"
ok "an implausible original setting: refused, nothing changed" "[ $(rc) = 1 ] && grep -q \"couldn't be read reliably from the watch (got 'abc')\" '$T/out' && nochange"
setup; touch "$FT/settings-flaky"; run run "$T/apks"
ok "an original setting that reads differently twice: refused, nothing changed" "[ $(rc) = 1 ] && grep -q 'read differently twice' '$T/out' && nochange"
setup; mkdir "$FT/appdata/app_webview"; run check "$T/apks"
ok "a folder outside the backup's scope in the app's data: refused" "[ $(rc) = 1 ] && grep -q \"holds something this script doesn't back up (app_webview\" '$T/out'"
setup; touch "$FT/dirty-on-stayon" "$FT/settings-put-error"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(H4) the test settings command failing: stopped before timing, nothing changed, exit 1" "[ $(rc) = 1 ] && grep -q \"test settings couldn't be applied\" '$T/out' && same_as_orig && settings_orig && nomarkers"
setup; touch "$FT/dirty-on-stayon" "$FT/restore-put-error"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "settings commands failing at restore: exit 3, settings marker kept" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/settings-changed' ] && same_as_orig"
rm -f "$FT/restore-put-error"; run restore "$RBSB_OUT"
ok "  fixed, restore: exit 0, settings back" "[ $(rc) = 0 ] && settings_orig && nomarkers && [ ! -e '$RBSB_OUT/private/recovery-pending' ]"

# ------------------------------------------------------------------ 1.0.2: recovery-pending, never success from absent markers
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=fsync-dir-after-unlink:settings-changed RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "folder fsync failing after a marker's unlink: exit 3, recovery-pending kept" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/recovery-pending' ] && grep -q \"record couldn't be cleared\" '$T/out'"
run restore "$RBSB_OUT"
ok "  restore re-verifies everything though no item marker is left: exit 0, then nothing pending" "[ $(rc) = 0 ] && grep -q 'settings: verified' '$RBSB_OUT/private/journal.log' && grep -q 'data: identical to the backup' '$RBSB_OUT/private/journal.log' && [ ! -e '$RBSB_OUT/private/recovery-pending' ] && same_as_orig && settings_orig"

# ------------------------------------------------------------------ 1.0.2: a pending Tile removal on a later restore
tilepending() { setup; touch "$FT/dirty-on-stayon" "$FT/tile-add-ok"; run run "$T/apks"; [ "$(rc)" = 3 ] && [ -f "$RBSB_OUT/private/tile-added" ] && [ ! -f "$RBSB_OUT/private/data-changed" ]; }
tilepending; ok "Tile pending, data already verified and its marker cleared" "true"
touch "$FT/tile-remove-wakes-app"; RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"
ok "  later restore: removal wakes the app; the data checked again and restored (you chose replace): exit 0" "[ $(rc) = 0 ] && same_as_orig && grep -q 'tile: data marked for checking before the removal' '$RBSB_OUT/private/journal.log' && grep -q 'you chose to replace' '$RBSB_OUT/private/journal.log'"
tilepending; touch "$FT/tile-remove-wakes-app"; RBSB_RESTORE_CHOICE=k RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"
ok "  the same, you choose keep: the app's new file stays, recorded, exit 4 (complete but not exact)" "[ $(rc) = 4 ] && [ -f '$RBSB_OUT/private/kept-data' ] && grep -q 'COMPLETE, BUT NOT EXACT (full restoration)' '$T/out' && [ -f '$FT/appdata/shared_prefs/woke.xml' ] && grep -q 'kept as it is by your choice' '$RBSB_OUT/private/journal.log' && grep -q 'KEPT as it is' '$T/out'"
tilepending; touch "$FT/tile-remove-wakes-app"; RBSB_RESTORE_CHOICE='' RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"
ok "  the same, no answer: nothing replaced, exit 3, data marker kept" "[ $(rc) = 3 ] && [ -f '$FT/appdata/shared_prefs/woke.xml' ] && [ -f '$RBSB_OUT/private/data-changed' ] && grep -q \"didn't choose\" '$T/out'"
tilepending; python3 -c "import sys; p=sys.argv[1]; b=bytearray(open(p,'rb').read()); b[700]^=1; open(p,'wb').write(b)" "$RBSB_OUT/private/devapp-backup.tar"
N=$(grep -c 'operation remove-tile' "$FT/calls"); RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"
ok "  a later restore with a bad backup: refused before any Tile removal, exit 3" "[ $(rc) = 3 ] && [ \$(grep -c 'operation remove-tile' '$FT/calls') = $N ] && grep -q 'fails its checksum' '$T/out'"

# ------------------------------------------------------------------ 1.0.2: a real full disk on this PC (small tmpfs)
mount_small() {  # the results folder on a 64 MB tmpfs; 1 = can't mount here (reported as SKIP, never as PASS)
  mkdir -p "$RBSB_OUT"
  if [ "$(id -u)" = 0 ]; then mount -t tmpfs -o size=64m tmpfs "$RBSB_OUT"
  elif sudo -n true 2>/dev/null; then sudo -n mount -t tmpfs -o "size=64m,uid=$(id -u),gid=$(id -g)" tmpfs "$RBSB_OUT"
  else return 1; fi
}
unmount_small() { if [ "$(id -u)" = 0 ]; then umount "$RBSB_OUT"; else sudo -n umount "$RBSB_OUT"; fi; }
setup; if mount_small; then
  echo "settings get global stay_on_while_plugged_in" > "$FT/fill-pc-disk-on"; touch "$FT/dirty-on-stayon"
  RBSB_TILE_CONFIRMED=1 run run "$T/apks"
  ok "disk full before the first change (originals can't be stored): exit 1, nothing changed" "[ $(rc) = 1 ] && [ -f '$FT/disk-filled' ] && grep -q \"original screen settings couldn't be recorded\" '$T/out' && nochange"
  cp "$T/out" "$T/out-k1"; unmount_small
else echo "SKIP  disk full before the first change (no tmpfs mount possible here)"; fi
setup; if mount_small; then
  echo "stay_on_while_plugged_in 7" > "$FT/fill-pc-disk-on"; touch "$FT/dirty-on-stayon"
  RBSB_TILE_CONFIRMED=1 run run "$T/apks"
  ok "disk full after the first change: the next record fails, exit 3, recovery-pending kept" "[ $(rc) = 3 ] && [ -f '$FT/disk-filled' ] && [ -f '$RBSB_OUT/private/recovery-pending' ] && grep -q 'RESTORATION INCOMPLETE' '$T/out'"
  rm -f "$RBSB_OUT/filler"; run restore "$RBSB_OUT"
  ok "  space freed, restore: exit 0, data and settings as before, nothing pending" "[ $(rc) = 0 ] && same_as_orig && settings_orig && nomarkers && [ ! -e '$RBSB_OUT/private/recovery-pending' ]"
  unmount_small
else echo "SKIP  disk full after the first change (no tmpfs mount possible here)"; fi

# ------------------------------------------------------------------ 1.0.2 (A54): app_dxmaker_cache, the fifth scoped folder
setup; touch "$FT/dirty-on-stayon" "$FT/tile-visible"; RBSB_LONG=0 RBSB_SHORT=1 RBSB_TILE_CONFIRMED=1 bgrun run "$T/apks"
for _i in $(seq 1 150); do [ -f "$RBSB_OUT/results/captures/short-1-0-warning-showing.png" ] && break; sleep 0.2; done
[ -d "$FT/appdata/app_dxmaker_cache" ] && echo yes > "$T/created-mid-run"; sleep 1; kill -INT "$BG"; bgdone
ok "app_dxmaker_cache absent before, created mid-run by the test runner, removed on restore: exit 130" "[ -f '$T/created-mid-run' ] && [ $(rc) = 130 ] && [ ! -e '$FT/appdata/app_dxmaker_cache' ] && same_as_orig && settings_orig && nomarkers && [ ! -e '$RBSB_OUT/private/recovery-pending' ]"
setup; mkdir "$FT/appdata/app_dxmaker_cache"; chmod 700 "$FT/appdata/app_dxmaker_cache"; snap > "$T/orig"; touch "$FT/dirty-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "app_dxmaker_cache present and empty before: the file the test added removed, the folder restored exactly (700)" "[ $(rc) = 1 ] && [ -d '$FT/appdata/app_dxmaker_cache' ] && [ -z \"\$(ls -A '$FT/appdata/app_dxmaker_cache')\" ] && same_as_orig && nomarkers"
setup; mkdir "$FT/appdata/app_dxmaker_cache"; echo "earlier runner state" > "$FT/appdata/app_dxmaker_cache/earlier.dex"; chmod 600 "$FT/appdata/app_dxmaker_cache/earlier.dex"; chmod 711 "$FT/appdata/app_dxmaker_cache"
snap > "$T/orig"; touch "$FT/dirty-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "app_dxmaker_cache present with content before: content, permissions and checksums preserved; the test's file removed" "[ $(rc) = 1 ] && same_as_orig && [ ! -e '$FT/appdata/app_dxmaker_cache/added-during-test.dex' ] && [ \"\$(stat -c %a '$FT/appdata/app_dxmaker_cache/earlier.dex')\" = 600 ] && nomarkers"
setup; mkdir "$FT/appdata/app_dxmaker_cache2"; run check "$T/apks"
ok "an unexpected sibling (app_dxmaker_cache2) is still refused" "[ $(rc) = 1 ] && grep -q \"doesn't back up (app_dxmaker_cache2\" '$T/out'"
setup; ln -s files "$FT/appdata/app_dxmaker_cache"; run check "$T/apks"
ok "app_dxmaker_cache as a symbolic link is refused" "[ $(rc) = 1 ] && grep -q 'link or special file, which this script won.t back up: app_dxmaker_cache' '$T/out'"
setup; touch "$FT/dirty-on-stayon" "$FT/create-unexpected-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "a folder outside the scope appearing during the test: left untouched, reported, exit 3" "[ $(rc) = 3 ] && [ -d '$FT/appdata/app_webview' ] && grep -q 'now also holds app_webview' '$T/out' && grep -q 'unexpected top-level entries: app_webview' '$RBSB_OUT/private/journal.log' && [ -f '$RBSB_OUT/private/data-changed' ] && settings_orig"
run restore "$RBSB_OUT"
ok "  restore while it is still there: still exit 3, still untouched" "[ $(rc) = 3 ] && [ -d '$FT/appdata/app_webview' ]"
rmdir "$FT/appdata/app_webview"; run restore "$RBSB_OUT"
ok "  removed by hand (the guide's manual step), restore: verified, exit 0" "[ $(rc) = 0 ] && same_as_orig && nomarkers && [ ! -e '$RBSB_OUT/private/recovery-pending' ]"
setup; touch "$FT/dirty-on-stayon" "$FT/create-unexpected-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
find "$FT/appdata" -mindepth 1 -delete; run restore "$RBSB_OUT"
ok "  the guide's other route: app data cleared, restore (answer r): the five folders restored, exit 0" "[ $(rc) = 0 ] && same_as_orig && nomarkers && grep -q 'you chose to replace' '$RBSB_OUT/private/journal.log'"

# ------------------------------------------------------------------ 1.0.3 (A55): the outcome, committed in two phases
readonly_calls() { ! sed -n "$1,\$p" "$FT/calls" | grep -qE 'force-stop|settings put|settings delete|tar -xf|mv |rm -rf|mkdir|operation remove-tile|operation add-tile'; }
committed() { [ "$(sed -n 's/^OUTCOME=//p' "$RBSB_OUT/private/restore-committed" 2>/dev/null)" = "$1" ]; }
setup; touch "$FT/dirty-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "a complete run commits EXACT: status recorded, recovery-pending gone, restore-committed last" "[ $(rc) = 1 ] && committed EXACT && [ ! -e '$RBSB_OUT/private/recovery-pending' ] && grep -q 'STATE=PRE-COMMIT' '$RBSB_OUT/private/restore-status.txt' && grep -q 'RESTORED EXACTLY (full restoration)' '$T/out'"
run restore "$RBSB_OUT"
ok "  later: the recorded outcome is information only; re-checked read-only, exact, exit 0" "[ $(rc) = 0 ] && grep -q 'RESTORED EXACTLY (read-only check)' '$T/out' && grep -q 'is information only' '$T/out'"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=write:restore-status.txt RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "the outcome record can't be written: INCOMPLETE, exit 3, recovery-pending kept" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/recovery-pending' ] && [ ! -e '$RBSB_OUT/private/restore-committed' ] && grep -q 'RESTORATION INCOMPLETE' '$T/out'"
run restore "$RBSB_OUT"
ok "  later restore: a full pass, committed EXACT, exit 0" "[ $(rc) = 0 ] && committed EXACT && same_as_orig && settings_orig"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=journal-commit RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "the commit journal failing: INCOMPLETE, exit 3, recovery-pending kept" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/recovery-pending' ] && [ ! -e '$RBSB_OUT/private/restore-committed' ]"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=fsync-dir-after-unlink:recovery-pending RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "recovery-pending's removal not reaching the disk: written again, exit 3" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/recovery-pending' ] && [ ! -e '$RBSB_OUT/private/restore-committed' ]"
run restore "$RBSB_OUT"
ok "  later restore: a full pass, committed EXACT, exit 0" "[ $(rc) = 0 ] && committed EXACT"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=fsync-dir-after-unlink:recovery-pending,remark-pending RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "removal not on disk and can't be written again: exit 3, no pending, no committed outcome" "[ $(rc) = 3 ] && [ ! -e '$RBSB_OUT/private/recovery-pending' ] && [ ! -e '$RBSB_OUT/private/restore-committed' ] && grep -q 'STATE=PRE-COMMIT' '$RBSB_OUT/private/restore-status.txt'"
N=$(( $(wc -l < "$FT/calls") + 1 )); run restore "$RBSB_OUT"
ok "  later: the PRE-COMMIT record isn't trusted; read-only check, exact, committed, exit 0" "[ $(rc) = 0 ] && grep -q 'read-only (nothing is stopped' '$T/out' && grep -q 'identical to the backup' '$T/out' && committed EXACT && readonly_calls $N"
ok "  the read-only check makes no claim about the Tile" "grep -q 'the development Tile: no command can check it' '$T/out'"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=write:restore-committed RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "the final commit write failing: exit 3, no committed outcome" "[ $(rc) = 3 ] && [ ! -e '$RBSB_OUT/private/restore-committed' ] && [ ! -e '$RBSB_OUT/private/recovery-pending' ]"
echo "changed after the test" > "$FT/appdata/files/weather/snapshot.bin"
N=$(( $(wc -l < "$FT/calls") + 1 )); run restore "$RBSB_OUT"
ok "  later read-only check finds a difference: nothing changed on the watch, exit 3, restore re-armed" "[ $(rc) = 3 ] && grep -q 'DIFFERS from the backup' '$T/out' && readonly_calls $N && [ -f '$RBSB_OUT/private/recovery-pending' ]"
run restore "$RBSB_OUT"
ok "  restore again (answer r): put back, committed EXACT, exit 0" "[ $(rc) = 0 ] && same_as_orig && committed EXACT"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=write:restore-committed RBSB_TILE_CONFIRMED=1 run run "$T/apks"; touch "$FT/offline"; run restore "$RBSB_OUT"
ok "  a read-only check with the watch unreachable: exit 3, nothing claimed" "[ $(rc) = 3 ] && grep -q \"isn't connected\" '$T/out' && ! grep -q 'EXACT' '$T/out'"

# ------------------------------------------------------------------ 1.0.3: KEPT, distinct and persistent
tilepending; touch "$FT/tile-remove-wakes-app"; RBSB_RESTORE_CHOICE=k RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"; run restore "$RBSB_OUT"
ok "after a keep, a later restore re-checks and says NOT EXACT, naming what was kept, exit 4" "[ $(rc) = 4 ] && grep -q 'COMPLETE, BUT NOT EXACT (read-only check)' '$T/out' && grep -q \"the development app's data\" '$T/out'"
setup; touch "$FT/dirty-on-stayon" "$FT/fail-extract"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"; rm -f "$FT/fail-extract"
RBSB_TEST_FAULT=journal-commit RBSB_RESTORE_CHOICE=k run restore "$RBSB_OUT"
ok "keep chosen, then the commit interrupted: exit 3, the keep recorded durably" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/kept-data' ] && [ -f '$RBSB_OUT/private/recovery-pending' ]"
RBSB_RESTORE_CHOICE='' run restore "$RBSB_OUT"
ok "  the next restore honours the keep without asking again: KEPT, exit 4" "[ $(rc) = 4 ] && grep -q 'by your earlier choice' '$T/out' && committed KEPT && ! grep -q \"didn't choose\" '$T/out'"

# ------------------------------------------------------------------ 1.0.3: ls, shell v2
setup; echo 1 > "$FT/ls-fail-from"; run check "$T/apks"
ok "(H3) ls failing at the preflight: refused" "[ $(rc) = 1 ] && grep -q \"data folder couldn't be read reliably\" '$T/out'"
setup; touch "$FT/dirty-on-stayon"; echo 2 > "$FT/ls-fail-from"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(H3) ls failing at the final check: NOT VERIFIED, exit 3" "[ $(rc) = 3 ] && grep -q \"couldn't be listed reliably\" '$T/out' && [ -f '$RBSB_OUT/private/data-changed' ]"
rm -f "$FT/ls-fail-from"; run restore "$RBSB_OUT"
ok "  fixed, restore: committed EXACT, exit 0" "[ $(rc) = 0 ] && committed EXACT"
setup; touch "$FT/no-shell-v2"; run run "$T/apks"
ok "(H7) no shell protocol v2: refused before any change (no exec-out fallback)" "[ $(rc) = 1 ] && grep -q \"doesn't support shell protocol v2\" '$T/out' && nochange && ! grep -q 'exec-out run-as' '$FT/calls'"

# ------------------------------------------------------------------ 1.0.3: save-extra (verified copy before any consented removal)
setup; touch "$FT/dirty-on-stayon" "$FT/create-unexpected-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
echo "something" > "$FT/appdata/app_webview/data.bin"; chmod 600 "$FT/appdata/app_webview/data.bin"
N=$(( $(wc -l < "$FT/calls") + 1 )); run save-extra "$RBSB_OUT" app_webview
ok "save-extra: a verified copy on the PC, nothing changed on the watch, exit 0" "[ $(rc) = 0 ] && grep -q 'SAVED' '$T/out' && tar -tf '$RBSB_OUT/private/extra-app_webview.tar' | grep -q 'app_webview/data.bin' && [ \"\$(sha256sum < '$RBSB_OUT/private/extra-app_webview.tar' | cut -d' ' -f1)\" = \"\$(cat '$RBSB_OUT/private/extra-app_webview.sha256')\" ] && readonly_calls $N && [ -f '$FT/appdata/app_webview/data.bin' ]"
run save-extra "$RBSB_OUT" files
ok "save-extra refuses a folder the backup handles" "[ $(rc) = 1 ] && grep -q 'part of what the backup or the restore handles' '$T/out'"
run save-extra "$RBSB_OUT" '../x'
ok "save-extra refuses an unsafe name" "[ $(rc) = 1 ] && grep -q 'Not a folder name this script can handle safely' '$T/out'"
run save-extra "$RBSB_OUT" app_nothere
ok "save-extra refuses a folder that isn't there" "[ $(rc) = 1 ] && grep -q \"isn't in the development app's data folder\" '$T/out'"
touch "$FT/tar-exit-nonzero"; rm -f "$RBSB_OUT/private/extra-app_webview.tar"; run save-extra "$RBSB_OUT" app_webview
ok "save-extra: a complete-looking copy with a non-zero remote status is refused, nothing saved" "[ $(rc) = 1 ] && grep -q 'remote status 1' '$T/out' && [ ! -e '$RBSB_OUT/private/extra-app_webview.tar' ]"
rm -f "$FT/tar-exit-nonzero"; rm -r "$FT/appdata/app_webview"; run restore "$RBSB_OUT"
ok "  after the owner's removal of only that folder: restore, committed EXACT, exit 0" "[ $(rc) = 0 ] && same_as_orig && committed EXACT"

# ------------------------------------------------------------------ 1.0.4 (A56) I1: no record is trusted; failures after the bytes are visible
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=dirsync-after-rename:restore-committed RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(I1) restore-committed visible but its folder fsync failed: exit 3" "[ $(rc) = 3 ] && grep -q 'RESTORATION INCOMPLETE' '$T/out'"
N=$(( $(wc -l < "$FT/calls") + 1 )); run restore "$RBSB_OUT"
ok "  next invocation: no trust, re-checked read-only, exact, exit 0" "[ $(rc) = 0 ] && grep -q 'is information only' '$T/out' && grep -q 'RESTORED EXACTLY (read-only check)' '$T/out' && readonly_calls $N"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=dirsync-after-rename:restore-committed,unlink:restore-committed RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(I1) the same, and its best-effort removal failing too: the record stays visible, exit 3" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/restore-committed' ]"
N=$(( $(wc -l < "$FT/calls") + 1 )); run restore "$RBSB_OUT"
ok "  next invocation: the visible record is still not trusted; re-checked read-only, exit 0" "[ $(rc) = 0 ] && grep -q 'is information only' '$T/out' && grep -q 'RESTORED EXACTLY (read-only check)' '$T/out' && readonly_calls $N"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=fsync-after-append:journal.log@commit RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(I1) the commit's journal line visible but its fsync failing: exit 3, recovery-pending kept" "[ $(rc) = 3 ] && grep -q 'commit: EXACT (full restoration), phase 1 recorded' '$RBSB_OUT/private/journal.log' && [ -f '$RBSB_OUT/private/recovery-pending' ]"
run restore "$RBSB_OUT"
ok "  next invocation: the visible line proves nothing; a full pass, exact, exit 0" "[ $(rc) = 0 ] && grep -q 'RESTORED EXACTLY (full restoration)' '$T/out' && same_as_orig && settings_orig"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=dirsync-after-rename:restore-status.txt RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(I1) the outcome record visible but its folder fsync failing: exit 3, recovery-pending kept" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/recovery-pending' ]"
run restore "$RBSB_OUT"
ok "  next invocation: a full pass, exact, exit 0" "[ $(rc) = 0 ] && grep -q 'RESTORED EXACTLY (full restoration)' '$T/out'"
setup; touch "$FT/dirty-on-stayon"; RBSB_TEST_FAULT=dirsync-after-rename:recovery-pending RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(I1) recovery-pending visible but not durable before the first change: stopped, nothing changed; the visible record made the run's own exit do a harmless full pass" "[ $(rc) = 1 ] && grep -q \"recovery record couldn't be written\" '$T/out' && settings_orig && same_as_orig && ! grep -q 'stay_on_while_plugged_in 7' '$FT/calls' && grep -q 'RESTORED EXACTLY (full restoration)' '$T/out'"
run restore "$RBSB_OUT"
ok "  later restore: re-checked read-only, exact, exit 0" "[ $(rc) = 0 ] && grep -q 'RESTORED EXACTLY (read-only check)' '$T/out'"
setup; touch "$FT/dirty-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"; touch "$FT/offline"; run restore "$RBSB_OUT"
ok "(I1) the watch unreachable later: exit 3, the recorded outcome shown as information only" "[ $(rc) = 3 ] && grep -q \"isn't connected\" '$T/out' && ! grep -q 'RESTORED EXACTLY' '$T/out'"

# ------------------------------------------------------------------ I2: the read-only re-arm is checked; no item can be skipped
setup; touch "$FT/dirty-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
echo "changed after" > "$FT/appdata/files/weather/snapshot.bin"; echo 30000 > "$FT/settings.screen_off_timeout"
RBSB_TEST_FAULT=write:recovery-pending run restore "$RBSB_OUT"
ok "(I2) the re-arm can't be written: honest message, exit 3, nothing changed on the watch" "[ $(rc) = 3 ] && grep -q \"couldn't be recorded on this PC\" '$T/out' && ! grep -q 'Run restore again: it deals with it' '$T/out' && [ ! -e '$RBSB_OUT/private/recovery-pending' ]"
run restore "$RBSB_OUT"
ok "  fixed: the next read-only check records it (recovery-pending only, no item markers)" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/recovery-pending' ] && [ ! -e '$RBSB_OUT/private/data-changed' ] && [ ! -e '$RBSB_OUT/private/settings-changed' ]"
run restore "$RBSB_OUT"
ok "  restore (answer r): data AND settings both put back without item markers, exact, exit 0" "[ $(rc) = 0 ] && same_as_orig && settings_orig && grep -q 'RESTORED EXACTLY (full restoration)' '$T/out'"
setup; touch "$FT/dirty-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"; rm -f "$RBSB_OUT/private/tile-state"
RBSB_TEST_FAULT=write:tile-owner run restore "$RBSB_OUT"
ok "(I2) partial re-arm (recovery-pending written, the Tile marker not; 1.0.7: the re-arm marker is tile-owner): honest message, exit 3" "[ $(rc) = 3 ] && [ -f '$RBSB_OUT/private/recovery-pending' ] && [ ! -e '$RBSB_OUT/private/tile-owner' ] && grep -q \"couldn't be recorded on this PC\" '$T/out'"
N=$(( $(wc -l < "$FT/calls") + 1 )); RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"
ok "  restore: the missing Tile marker can't skip the Tile; asked again, confirmed, exact, exit 0 (1.0.7: an unknown history is never a removal)" "[ $(rc) = 0 ] && ! sed -n \"$N,\\\$p\" '$FT/calls' | grep -q 'operation remove-tile' && grep -q '^OWNER-CONFIRMED' '$RBSB_OUT/private/tile-state' && grep -q 'RESTORED EXACTLY (full restoration)' '$T/out'"

# ------------------------------------------------------------------ I3: the Tile's history, positively recorded
setup; touch "$FT/dirty-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"; rm -f "$RBSB_OUT/private/tile-state"
N=$(( $(wc -l < "$FT/calls") + 1 )); run restore "$RBSB_OUT"
ok "(I3) a missing Tile history is UNKNOWN, never 'not added': exit 3, restore re-armed (1.0.7: tile-owner), nothing changed" "[ $(rc) = 3 ] && grep -q 'UNKNOWN' '$T/out' && [ -f '$RBSB_OUT/private/tile-owner' ] && readonly_calls $N && ! grep -q 'RESTORED EXACTLY' '$T/out'"
tilepending; rm -f "$RBSB_OUT/private/tile-added" "$RBSB_OUT/private/recovery-pending"
run restore "$RBSB_OUT"
ok "(I3) 'add requested' with its marker gone: not confirmed, never counted as done, exit 3 (re-armed with tile-owner)" "[ $(rc) = 3 ] && grep -q 'NOT confirmed gone' '$T/out' && [ -f '$RBSB_OUT/private/tile-owner' ]"
setup; touch "$FT/dirty-on-stayon" "$FT/tile-add-ok"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(I3) self-test confirmation is labelled as such, never as a person's" "grep -q 'emulator self-test only, not a person' '$T/out' && grep -q '^CONFIRMED-SELFTEST' '$RBSB_OUT/private/tile-state'"
if command -v script > /dev/null; then
  tilepending; legacy restore; printf 'y\n' | script -qec "bash '$TT' restore '$RBSB_OUT'" /dev/null > "$T/out" 2>&1; echo $? > "$T/rc"
  ok "(I3) a person's confirmation (answered y at the terminal) is recorded as theirs: exact, exit 0" "[ $(rc) = 0 ] && grep -q '^CONFIRMED-USER' '$RBSB_OUT/private/tile-state' && grep -q 'you confirmed it gone' '$T/out'"
else echo "SKIP  a person's Tile confirmation at a terminal (no 'script' command here)"; fi
setup; touch "$FT/dirty-on-stayon" "$FT/tile-visible"; RBSB_LONG=0 RBSB_SHORT=1 RBSB_TILE_CONFIRMED=1 bgrun run "$T/apks"
for _i in $(seq 1 150); do [ -f "$RBSB_OUT/results/captures/short-1-0-warning-showing.png" ] && break; sleep 0.2; done; sleep 1; kill -INT "$BG"; bgdone
ok "(I3) a Tile that was already showing (not added by the script): 'not added by this script'" "[ $(rc) = 130 ] && grep -q 'not added by this script' '$T/out' && grep -q '^NOT-ADDED' '$RBSB_OUT/private/tile-state'"

# ------------------------------------------------------------------ I4/I5: save-extra operands and the serial-bound command
setup; touch "$FT/dirty-on-stayon" "$FT/create-unexpected-on-stayon"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
for BAD in -delete --x -; do
  N=$(( $(wc -l < "$FT/calls") + 1 )); run save-extra "$RBSB_OUT" "$BAD"
  ok "(I4) save-extra refuses '$BAD': nothing run as the app on the watch" "[ $(rc) = 1 ] && grep -q 'Not a folder name this script can handle safely' '$T/out' && ! sed -n \"$N,\\\$p\" '$FT/calls' | grep -q 'run-as'"
done
echo "x" > "$FT/appdata/app_webview/f.bin"; run save-extra "$RBSB_OUT" app_webview
ok "(I4) the copy uses ./ operands and is still verified" "[ $(rc) = 0 ] && grep -q 'tar -cf - ./app_webview' '$FT/calls' && tar -tf '$RBSB_OUT/private/extra-app_webview.tar' | grep -q 'app_webview/f.bin'"
ok "(I5) the printed removal command is bound to the verified watch and checks its serial first" "grep -qF 'adb -s 192.168.1.50:5555 shell getprop ro.serialno' '$T/out' && grep -qF '= \"R95ABC123\" ] && adb -s 192.168.1.50:5555 shell run-as io.github.shanebl030glitch.rbsbweather.dev rm -r ./app_webview' '$T/out'"

# ------------------------------------------------------------------ 1.0.5 J1: the system's "lib" link in the app's data folder
DEVPKG=io.github.shanebl030glitch.rbsbweather.dev
goodlib() { ln -s "/data/app/~~x/$DEVPKG-1/lib/${1:-arm}" "$FT/appdata/lib"; }
setup; run check "$T/apks"
ok "(J1) no lib (as on the emulator): still fine, reported" "[ $(rc) = 0 ] && grep -q '  no lib link' '$T/out'"
ok "(J2) the preflight's clock line holds the watch's time (never blank)" "grep -qE 'clock: watch 20[0-9]{2}-[0-9]{2}-[0-9]{2} [0-9:]{8} [A-Z]+, PC ' '$T/out'"
setup; goodlib; run check "$T/apks"
ok "(J1) the system's link (dangling here, so present by -L) proven and accepted" "[ $(rc) = 0 ] && grep -q 'lib: the system.s native-library link, verified' '$T/out' && grep -q 'PREFLIGHT OK' '$T/out'"
ok "(J1) its type and owner come from stat %F|%u|%g; %C (the target's label in toybox) is never asked for lib" "grep -qF 'stat -c \"%F|%u|%g\" lib' '$FT/calls' && ! grep -E 'stat[^;]*%C[^;]* lib' '$FT/calls' | grep -q . && grep -qF 'ls -ldZ lib' '$FT/calls' && grep -qF 'ls -ldZ .' '$FT/calls' && grep -qF 'readlink lib' '$FT/calls'"
ok "(J1) lib is never listed, read, copied or followed" "! grep -E 'tar|sha256sum|find|cat|cp |rm |mv ' '$FT/calls' | grep -qE '(^|[ /.])lib([ /;]|\$)' && noviolations"
refuses() {  # $1 description, $2 expected reason (fixed string)
  ok "(J1) refuses lib: $1" "[ $(rc) = 1 ] && grep -qF \"holds something this script doesn't back up (lib (\" '$T/out' && grep -qF \"$2\" '$T/out' && { [ -L '$FT/appdata/lib' ] || [ -e '$FT/appdata/lib' ]; }"
}
setup; ln -s "/data/app/~~x/$DEVPKG-9/lib/arm" "$FT/appdata/lib"; run check "$T/apks"; refuses "a dangling link to another package folder" "points somewhere other than this package"
setup; goodlib arm64; run check "$T/apks"; refuses "a link to the wrong ABI folder" "points somewhere other than this package"
setup; ln -s "/data/app/~~x/$DEVPKG-1/lib/arm/" "$FT/appdata/lib"; run check "$T/apks"; refuses "a target with a trailing slash (not exact)" "points somewhere other"
setup; ln -s "../../data/app/~~x/$DEVPKG-1/lib/arm" "$FT/appdata/lib"; run check "$T/apks"; refuses "a relative target" "points somewhere other"
setup; goodlib; echo none > "$FT/abi"; run check "$T/apks"; refuses "no primaryCpuAbi" "not exactly one primaryCpuAbi"
setup; goodlib; echo multi > "$FT/abi"; run check "$T/apks"; refuses "two primaryCpuAbi lines" "not exactly one primaryCpuAbi"
setup; goodlib; echo null > "$FT/abi"; run check "$T/apks"; refuses "primaryCpuAbi=null" "unknown or missing primaryCpuAbi (null)"
setup; goodlib; echo mips > "$FT/abi"; run check "$T/apks"; refuses "an unknown ABI" "unknown or missing primaryCpuAbi (mips)"
setup; goodlib x86_64; echo x86_64 > "$FT/abi"; run check "$T/apks"
ok "(J1) the ABI map: x86_64 -> x86_64 accepted" "[ $(rc) = 0 ] && grep -q 'native-library link, verified' '$T/out'"
setup; goodlib arm64; echo arm64-v8a > "$FT/abi"; run check "$T/apks"
ok "(J1) the ABI map: arm64-v8a -> arm64 accepted" "[ $(rc) = 0 ]"
setup; goodlib; touch "$FT/pm-multi"; run check "$T/apks"; refuses "two base.apk paths" "not exactly one base.apk path"
setup; goodlib; echo 1000 > "$FT/lib-uid"; run check "$T/apks"; refuses "owner uid not 0" "isn't a root-owned symbolic link (symbolic link|1000|0)"
setup; goodlib; echo 1000 > "$FT/lib-gid"; run check "$T/apks"; refuses "group gid not 0" "isn't a root-owned symbolic link (symbolic link|0|1000)"
setup; goodlib; echo system > "$FT/lib-owner"; run check "$T/apks"; refuses "ls shows another owner" "own listing isn't a root-owned link"
setup; goodlib; echo u:object_r:apk_data_file:s0 > "$FT/lib-label"; run check "$T/apks"; refuses "the target's label instead of an app data label" "own label isn't an app data label"
setup; goodlib; echo u:object_r:app_data_file:s0:c5,c256,c512,c768 > "$FT/lib-label"; run check "$T/apks"; refuses "a label with other categories than the folder's" "differs from the app data folder"
setup; goodlib; echo u:object_r:app_data_file:s0:c1,c2 > "$FT/dot-label"; run check "$T/apks"; refuses "a folder label that differs" "differs from the app data folder"
setup; goodlib; touch "$FT/lib-stat-fails"; run check "$T/apks"; refuses "stat failing" "type and owner couldn't be read"
setup; goodlib; touch "$FT/lib-ls-fails"; run check "$T/apks"; refuses "ls -ldZ failing" "own label couldn't be read"
setup; goodlib; touch "$FT/readlink-fails"; run check "$T/apks"; refuses "readlink failing" "target couldn't be read"
setup; mkdir "$FT/appdata/lib"; echo sentinel > "$FT/appdata/lib/s"; run check "$T/apks"; refuses "a real folder named lib" "isn't a root-owned symbolic link (directory|"
ok "(J1) ... its contents were never read" "[ \"\$(cat '$FT/appdata/lib/s')\" = sentinel ] && ! grep -q 'lib/s' '$FT/calls'"
setup; echo x > "$FT/appdata/lib"; run check "$T/apks"; refuses "a file named lib" "isn't a root-owned symbolic link (regular file|"
setup; goodlib; snap > "$T/orig"; touch "$FT/dirty-on-stayon" "$FT/tile-add-ok"; RBSB_TILE_CONFIRMED=1 run run "$T/apks"
ok "(J1) a full run with the link: stopped by an error, everything restored and verified, exit 1" "[ $(rc) = 1 ] && grep -q 'restored and verified (every folder and file' '$T/out' && same_as_orig && settings_orig && nomarkers && noviolations"
ok "(J1) the link is untouched (same target) and not in the backup" "[ \"\$(readlink '$FT/appdata/lib')\" = '/data/app/~~x/$DEVPKG-1/lib/arm' ] && ! tar -tf '$RBSB_OUT/private/devapp-backup.tar' | grep -qE '(^|/)lib(/|\$)'"
ok "(J1) checked before the backup and in the final top-level check" "[ \$(grep -cF 'readlink lib' '$FT/calls') -ge 3 ]"
run restore "$RBSB_OUT"
ok "(J1) a later restore re-checks read-only with the link: exact, exit 0" "[ $(rc) = 0 ] && grep -q 'RESTORED EXACTLY (read-only check)' '$T/out'"
rm "$FT/appdata/lib"; ln -s "/data/app/~~x/$DEVPKG-7/lib/arm" "$FT/appdata/lib"; run restore "$RBSB_OUT"
ok "(J1) ... and with the link no longer proven: not exact (lib named with its reason)" "[ $(rc) != 0 ] && grep -qF 'lib (' '$T/out' && ! grep -q 'RESTORED EXACTLY' '$T/out'"
run save-extra "$RBSB_OUT" lib
ok "(J1) save-extra refuses lib" "[ $(rc) = 1 ] && grep -q 'save-extra is only f' '$T/out'"

# ------------------------------------------------------------------ 1.0.5 J2/J3: the clock and the required records
setup; echo 1 > "$FT/watch-skew"; run check "$T/apks"
ok "(J2) 1 s difference: no warning" "[ $(rc) = 0 ] && grep -q 'difference 1 s (query' '$T/out' && ! grep -q 'WARNING: more than 2 s' '$T/out'"
setup; echo 30 > "$FT/watch-skew"; run check "$T/apks"
ok "(J2) 30 s difference: allowed, recorded as a warning" "[ $(rc) = 0 ] && grep -q 'difference 30 s (WARNING: more than 2 s)' '$T/out'"
setup; echo 90 > "$FT/watch-skew"; run check "$T/apks"
ok "(J2) 90 s ahead: stops (more than 60 s), nothing changed" "[ $(rc) = 1 ] && grep -q 'differs from this PC.s by 90 s (more than 60 s)' '$T/out'"
setup; echo -90 > "$FT/watch-skew"; run check "$T/apks"
ok "(J2) 90 s behind: stops" "[ $(rc) = 1 ] && grep -q 'by -90 s (more than 60 s)' '$T/out'"
setup; touch "$FT/watch-epoch-bad"; run check "$T/apks"
ok "(J2) a non-numeric watch epoch: stops" "[ $(rc) = 1 ] && grep -q \"clock answer isn't valid\" '$T/out'"
setup; touch "$FT/watch-fmt-empty"; run check "$T/apks"
ok "(J2) an empty formatted watch time: stops" "[ $(rc) = 1 ] && grep -qE \"clock (answer isn't valid|couldn't be read)\" '$T/out'"
setup; touch "$FT/watch-date-fails"; run check "$T/apks"
ok "(J2) the watch's date failing: stops" "[ $(rc) = 1 ] && grep -q \"clock couldn't be read\" '$T/out'"
ok "(J2) the 90 s warning-expiry limit is unchanged" "grep -qF '[ \"\$WD\" -gt 90 ]; then OUTC=FAIL' '$TT'"
setup; touch "$FT/no-fingerprint"; run check "$T/apks"
ok "(J3) the system build not readable: stops" "[ $(rc) = 1 ] && grep -q \"model, Android version or system build couldn't be read\" '$T/out'"
setup; touch "$FT/no-battery-level"; run check "$T/apks"
ok "(J3) the battery level not readable: stops (was '?')" "[ $(rc) = 1 ] && grep -q \"battery level couldn't be read\" '$T/out'"

# ------------------------------------------------------------------ 1.0.6: output after Ctrl+C inside a redirected helper
# The fake holds the chosen command for 4 s (creating "hanging"); Ctrl+C is sent while the script runs it with its
# output redirected. Before 1.0.6 the stop message and the restoration report went into that redirection.
hangint() { for _i in $(seq 1 200); do [ -f "$FT/hanging" ] && break; sleep 0.1; done; sleep 0.5; kill -INT "$BG"; bgdone; }
setup; touch "$FT/dirty-on-stayon"; echo "input keyevent KEYCODE_WAKEUP" > "$FT/hang-on"; RBSB_TILE_CONFIRMED=1 bgrun run "$T/apks"; hangint
ok "(1.0.6) Ctrl+C inside a helper sent to /dev/null: the stop message and the restoration are visible, exit 130" "[ -f '$FT/hanging' ] && [ $(rc) = 130 ] && grep -q 'Stopped by you' '$T/out' && grep -q 'Restoring the watch' '$T/out' && grep -q 'restored and verified (every folder and file' '$T/out' && same_as_orig && settings_orig && nomarkers && noviolations"
ok "(1.0.6) ... and the log on this PC holds the same" "grep -q 'Stopped by you' '$RBSB_OUT/results/log.txt' && grep -q 'restored and verified (every folder and file' '$RBSB_OUT/results/log.txt'"
setup; touch "$FT/dirty-on-stayon" "$FT/tile-visible"; echo "exec-out screencap -p" > "$FT/hang-on"; RBSB_LONG=0 RBSB_SHORT=1 RBSB_TILE_CONFIRMED=1 bgrun run "$T/apks"; hangint
ok "(1.0.6) Ctrl+C inside a capture written to a file: visible stop and restoration, exit 130" "[ -f '$FT/hanging' ] && [ $(rc) = 130 ] && grep -q 'Stopped by you' '$T/out' && grep -q 'restored and verified (every folder and file' '$T/out' && same_as_orig && settings_orig && nomarkers && noviolations"
ok "(1.0.6) ... no capture holds the script's text" "! grep -rlE 'Stopped by you|Restoring the watch|RESTOR' '$RBSB_OUT' --include='*.png' | grep -q ."
setup; touch "$FT/dirty-on-stayon" "$FT/restore-put-error"; echo "input keyevent KEYCODE_WAKEUP" > "$FT/hang-on"; RBSB_TILE_CONFIRMED=1 bgrun run "$T/apks"; hangint
ok "(1.0.6) the same with the settings not restorable: incomplete, exit 3, marker kept, shown on screen and in the log" "[ -f '$FT/hanging' ] && [ $(rc) = 3 ] && grep -q 'Stopped by you' '$T/out' && grep -q 'RESTORATION INCOMPLETE' '$T/out' && grep -q 'RESTORATION INCOMPLETE' '$RBSB_OUT/results/log.txt' && [ -f '$RBSB_OUT/private/settings-changed' ] && [ -f '$RBSB_OUT/private/recovery-pending' ] && same_as_orig"
ok "(1.0.6) the saved output isn't held open by long-lived background children" "grep -qF '2>/dev/null 8>&- 9>&- &' '$TT' && grep -qF '2>&1 8>&- 9>&- &' '$TT' && [ \$(grep -cE '[^&]&\$' '$TT') = 2 ]"
ok "(1.0.6) on exit the status is kept before anything else runs" "grep -A1 '^on_exit() {' '$TT' | grep -q 'local rc=\\\$?'"

# ------------------------------------------------------------------ 1.0.6: required and optional records with their status
setup; echo "getprop ro.product.model" > "$FT/fail-cmd-out"; run check "$T/apks"
ok "(1.0.6) model printed but its command failed: stops" "[ $(rc) = 1 ] && grep -q \"model, Android version or system build couldn't be read\" '$T/out'"
setup; echo "getprop ro.build.version.release" > "$FT/fail-cmd-out"; run check "$T/apks"
ok "(1.0.6) Android version's command failed: stops" "[ $(rc) = 1 ] && grep -q \"couldn't be read\" '$T/out'"
setup; echo "getprop ro.build.fingerprint" > "$FT/fail-cmd-out"; run check "$T/apks"
ok "(1.0.6) system build's command failed: stops" "[ $(rc) = 1 ] && grep -q \"system build couldn't be read\" '$T/out'"
setup; echo "getprop ro.serialno" > "$FT/fail-cmd-out"; run check "$T/apks"
ok "(1.0.6) serial number's command failed: stops" "[ $(rc) = 1 ] && grep -q \"didn't report its serial number\" '$T/out'"
setup; : > "$FT/model"; run check "$T/apks"
ok "(1.0.6) an empty model (status 0): stops" "[ $(rc) = 1 ] && grep -q \"couldn't be read\" '$T/out'"
setup; echo "dumpsys package io.github.shanebl030glitch.rbsbweather.dev" > "$FT/fail-cmd-out"; run check "$T/apks"
ok "(1.0.6) the development app's details printed but the command failed: stops" "[ $(rc) = 1 ] && grep -q \"development app's details couldn't be read\" '$T/out'"
setup; echo "dumpsys battery" > "$FT/fail-cmd-out"; run check "$T/apks"
ok "(1.0.6) battery state's command failed: stops" "[ $(rc) = 1 ] && grep -q \"battery state couldn't be read\" '$T/out'"
setup; run check "$T/apks"
ok "(1.0.6) the development app's version name and code both shown" "[ $(rc) = 0 ] && grep -q 'development app: versionName=1.0.0-rc1+debug (versionCode=1009901)' '$T/out' && grep -q 'production app: not installed' '$T/out'"
setup; touch "$FT/prod"; run check "$T/apks"
ok "(1.0.6) production app installed: reported with its version" "[ $(rc) = 0 ] && grep -q 'production app: installed (versionName=0.7.3)' '$T/out'"
setup; echo "pm list packages io.github.shanebl030glitch.rbsbweather" > "$FT/fail-cmd"; run check "$T/apks"
ok "(1.0.6) the production-app query failing: '(not readable)', never 'not installed'; the preflight still OK" "[ $(rc) = 0 ] && grep -q 'production app: (not readable)' '$T/out' && ! grep -q 'production app: not installed' '$T/out'"
setup; touch "$FT/prod"; echo "dumpsys package io.github.shanebl030glitch.rbsbweather" > "$FT/fail-cmd"; run check "$T/apks"
ok "(1.0.6) the production app's version unreadable: said so" "[ $(rc) = 0 ] && grep -q 'production app: installed ((version not readable))' '$T/out'"
setup; echo "if [ -L lib ]; then echo yes; else echo no; fi; echo RBSB_OK" > "$FT/fail-cmd"; run check "$T/apks"
ok "(1.0.6) the final lib query failing: 'lib: (not readable)', never 'no lib link'" "grep -q '  lib: (not readable)' '$T/out' && ! grep -q 'no lib link' '$T/out'"

# ------------------------------------------------------------------ 1.0.7 Tile: the owner's Tile, never added or removed on a watch
LEGACY_EMU=0
emu() { echo sdk_gwear_x86_64 > "$FT/model"; touch "$FT/emulator"; }
PTY="$HERE/pty-answer.py"
# prun OUT RULES... : the script on a real terminal (stdin a tty), answered by rules; exit status into $T/rc
prun() { python3 "$PTY" "$T/out" "$@"; echo $? > "$T/rc"; }
ownerok() { [ ! -s "$FT/tile-requests" ] && [ "$(head -1 "$RBSB_OUT/private/tile-state" | cut -d' ' -f1)" = "${1:-OWNER-CONFIRMED}" ]; }
setup; touch "$FT/tile-visible" "$FT/tile-home-hides" "$FT/dirty-on-stayon"
RBSB_LONG=0 RBSB_SHORT=0 prun --on "ACTION:" "touch+send:$FT/tile-visible:\n" --on "QUESTION:" "send:y\n" -- bash "$TT" run "$T/apks"
ok "(1.0.7) owner mode: no add-tile or remove-tile request ever; owner confirmed; exit 0" "[ $(rc) = 0 ] && ownerok && same_as_orig && settings_orig && nomarkers && noviolations && grep -q 'your Tile: you confirmed it is still in position 1' '$T/out'"
ok "(1.0.7) Home hides the Tile: the owner is asked after the backup, not before" "awk '/== Backup/{b=NR} /ACTION:/{a=NR} END{exit !(b && a && a>b)}' '$T/out'"
setup; touch "$FT/tile-visible" "$FT/tile-home-hides" "$FT/dirty-on-stayon"
RBSB_LONG=0 RBSB_SHORT=0 prun --on "ACTION:" "send:\n" --on "QUESTION:" "send:y\n" -- bash "$TT" run "$T/apks"
ok "(1.0.7) Enter pressed without the Tile showing: stops, restored, nothing added, exit 1" "[ $(rc) = 1 ] && grep -q \"Your Tile isn't on screen\" '$T/out' && ownerok && same_as_orig && settings_orig && nomarkers"
setup; touch "$FT/tile-home-hides" "$FT/dirty-on-stayon"; RBSB_LONG=0 RBSB_SHORT=0 run run "$T/apks"
ok "(1.0.7) no terminal, no Tile: stops before timing, data and settings restored, owner check pending: exit 3" "[ $(rc) = 3 ] && ownerok OWNER && same_as_orig && settings_orig && [ -f '$RBSB_OUT/private/tile-owner' ] && grep -q 'MANUAL STEP PENDING: check your' '$T/out'"
prun --on "QUESTION:" "send:y\n" -- bash "$TT" restore "$RBSB_OUT"
ok "(1.0.7) ... a later restore asks the owner; y completes it: exit 0" "[ $(rc) = 0 ] && ownerok && nomarkers"
setup; touch "$FT/tile-visible" "$FT/tile-home-hides" "$FT/dirty-on-stayon"
RBSB_LONG=0 RBSB_SHORT=0 prun --on "ACTION:" "touch+send:$FT/tile-visible:\n" --on "QUESTION:" "send:n\n" -- bash "$TT" run "$T/apks"
ok "(1.0.7) end check answered n: exit 3, manual step pending, no removal" "[ $(rc) = 3 ] && ownerok OWNER && [ -f '$RBSB_OUT/private/tile-owner' ] && same_as_orig && settings_orig"
setup; touch "$FT/tile-visible" "$FT/tile-home-hides" "$FT/dirty-on-stayon"
RBSB_LONG=0 RBSB_SHORT=0 prun --on "ACTION:" "touch+send:$FT/tile-visible:\n" --on "QUESTION:" "send:\x03" --on "QUESTION:" "send:n\n" -- bash "$TT" run "$T/apks"
ok "(1.0.7) Ctrl+C at the end question doesn't cancel the restoration: data restored, check pending, exit 3" "[ $(rc) = 3 ] && same_as_orig && settings_orig && ownerok OWNER && ! grep -q 'Stopped by you' '$T/out'"
setup; touch "$FT/tile-visible" "$FT/tile-home-hides" "$FT/dirty-on-stayon"
RBSB_LONG=0 RBSB_SHORT=0 prun --on "ACTION:" "send:\x03" --on "QUESTION:" "send:y\n" -- bash "$TT" run "$T/apks"
ok "(1.0.7) Ctrl+C at the first prompt enters the restoration as usual: exit 130, restored, owner confirmed" "[ $(rc) = 130 ] && grep -q 'Stopped by you' '$T/out' && same_as_orig && settings_orig && ownerok && nomarkers"
setup; touch "$FT/tile-visible" "$FT/dirty-on-stayon"; echo 2 > "$FT/tile-hide-after"; RBSB_LONG=0 RBSB_SHORT=1 run run "$T/apks"
ok "(1.0.7) the Tile leaves the screen before a repeat, no terminal: timing ends, restored, nothing added, exit 3 (owner check)" "[ $(rc) = 3 ] && grep -q \"timing ended: your Tile isn't on screen\" '$T/out' && ownerok OWNER && same_as_orig && settings_orig"
setup; RBSB_TILE_MODE=add run run "$T/apks"
ok "(1.0.7) add mode is refused on an SM-R950 before anything changes" "[ $(rc) = 1 ] && grep -q 'add mode is only for the emulator self-test' '$T/out' && [ ! -e '$RBSB_OUT/private/devapp-backup.tar' ] && [ ! -s '$FT/tile-requests' ]"
setup; echo "Pixel Watch 3" > "$FT/model"; RBSB_ANY_MODEL=1 RBSB_TILE_MODE=add run run "$T/apks"
ok "(1.0.7) add mode is refused on a device not positively identified as an emulator" "[ $(rc) = 1 ] && grep -q 'add mode is only for the emulator self-test' '$T/out' && [ ! -s '$FT/tile-requests' ]"
setup; touch "$FT/dirty-on-stayon"; RBSB_TILE_CONFIRMED=1 RBSB_LONG=0 RBSB_SHORT=0 run run "$T/apks"
ok "(1.0.7) RBSB_TILE_CONFIRMED is ignored on a watch: the owner check stays pending, exit 3" "[ $(rc) = 3 ] && ownerok OWNER"
printf 'ADD-REQUESTED 2026-12-18 09:00:00\n' > "$RBSB_OUT/private/tile-state"; printf 'add requested\n' > "$RBSB_OUT/private/tile-added"; run restore "$RBSB_OUT"
ok "(1.0.7) a legacy ADD-REQUESTED record on a watch: restore never sends remove-tile, never says to remove the Tile, exit 3" "[ $(rc) = 3 ] && [ ! -s '$FT/tile-requests' ] && grep -q 'position 1' '$T/out' && ! grep -qi 'remove it' '$T/out'"
prun --on "QUESTION:" "send:y\n" -- bash "$TT" restore "$RBSB_OUT"
ok "(1.0.7) ... the owner's y settles it, still without any removal request: exit 0" "[ $(rc) = 0 ] && ownerok && nomarkers"
setup; emu; touch "$FT/tile-add-ok" "$FT/dirty-on-stayon"; RBSB_ANY_MODEL=1 RBSB_TILE_MODE=add RBSB_TILE_CONFIRMED=1 RBSB_LONG=0 RBSB_SHORT=0 run run "$T/apks"
ok "(1.0.7) the emulator self-test path (identified emulator, add mode) keeps the 1.0.6 add and remove (the fake never shows the added Tile: exit 1, restored)" "[ $(rc) = 1 ] && [ \"\$(grep -c add-tile '$FT/tile-requests')\" = 1 ] && [ \"\$(grep -c remove-tile '$FT/tile-requests')\" = 1 ] && same_as_orig && nomarkers"

# ------------------------------------------------------------------ 1.0.7 bounded: checked samples, deadlines, the restoration never timed out
# On an identified emulator (owner mode, the Tile showing, RBSB_TILE_CONFIRMED for the end check); captures: 1 preflight,
# 2 the first Tile check, 3 the repeat's Tile check, 4 the warning showing, 5 onwards the timing loop.
trun() { RBSB_ANY_MODEL=1 RBSB_TILE_CONFIRMED=1 RBSB_LONG=0 timeout 1200 bash "$TT" "$@" < /dev/null > "$T/out" 2>&1; echo $? > "$T/rc"; }
row1() { sed -n 2p "$RBSB_OUT/results/repeats.csv" | cut -d, -f4,5; }
cols13() { [ "$(sed -n 2p "$RBSB_OUT/results/repeats.csv" | awk -F, '{print NF}')" = 13 ]; }
emusetup() { setup; emu; touch "$FT/tile-visible" "$FT/dirty-on-stayon"; }
emusetup; echo 5 > "$FT/screencap-fail-from"; RBSB_SHORT=1 trun run "$T/apks"
ok "(1.0.7) captures failing mid-repeat: NOT OBSERVED (capture failure), timing stops, restored, exit 0" "[ $(rc) = 0 ] && row1 | grep -qx 'NOT OBSERVED,capture/clock/connection failure ([0-9]*)' && cols13 && grep -q 'timing ended: captures, the watch.s clock or the connection kept failing' '$T/out' && same_as_orig && settings_orig && nomarkers"
ok "(1.0.7) ... a failed sample is never PASS or FAIL evidence; the summary counts it NOT OBSERVED with its reason" "! row1 | grep -qE '^(PASS|FAIL),' && grep -q 'short: 0 PASS, 0 FAIL, 1 NOT OBSERVED' '$RBSB_OUT/results/summary.txt' && grep -q 'not observed: capture/clock/connection failure' '$RBSB_OUT/results/summary.txt' && grep -q '^Timing ended: captures' '$RBSB_OUT/results/summary.txt'"
emusetup; echo 5 > "$FT/screencap-corrupt-from"; RBSB_SHORT=1 trun run "$T/apks"
ok "(1.0.7) corrupt captures (not a PNG) mid-repeat: NOT OBSERVED, never PASS or FAIL, restored" "[ $(rc) = 0 ] && row1 | grep -qx 'NOT OBSERVED,capture/clock/connection failure ([0-9]*)' && cols13 && same_as_orig && nomarkers"
emusetup; echo 5 > "$FT/screencap-corrupt-from"; echo 4 > "$FT/screencap-fail-from"; RBSB_SHORT=1 trun run "$T/apks"
ok "(1.0.7) the warning-showing capture failing: NOT OBSERVED before timing, never a stale earlier capture" "row1 | grep -q '^NOT OBSERVED,' && [ ! -e '$RBSB_OUT/results/captures/short-1-0-warning-showing.png' ]"
jumptest() {  # $1 seconds; the session is ended through the test clock once the first row exists
  emusetup; echo "6 $1" > "$FT/watch-jump"; echo 0 > "$T/mono"
  ( RBSB_ANY_MODEL=1 RBSB_TILE_CONFIRMED=1 RBSB_LONG=0 RBSB_SHORT=2 RBSB_TEST_MONO_FILE="$T/mono" timeout 1200 bash "$TT" run "$T/apks" < /dev/null > "$T/out" 2>&1; echo $? > "$T/rc" ) &
  local p=$! _i; for _i in $(seq 1 600); do [ "$(wc -l < "$RBSB_OUT/results/repeats.csv" 2>/dev/null || echo 0)" -ge 2 ] && break; sleep 1; done
  echo 100000 > "$T/mono"; wait $p
}
jumptest 120
ok "(1.0.7) the watch's clock jumps forward 120 s mid-repeat: NOT OBSERVED (clock jump), never PASS or FAIL" "row1 | grep -q '^NOT OBSERVED,the watch.s clock jumped' && [ $(rc) = 0 ] && same_as_orig && nomarkers"
jumptest -120
ok "(1.0.7) the watch's clock steps back 120 s mid-repeat: NOT OBSERVED (clock jump), never PASS or FAIL" "row1 | grep -q '^NOT OBSERVED,the watch.s clock jumped' && [ $(rc) = 0 ] && same_as_orig && nomarkers"
emusetup; echo 5 > "$FT/disconnect-after-caps"; RBSB_SHORT=1 trun run "$T/apks"
ok "(1.0.7) the connection lost mid-repeat: timing stops, the restoration can't reach the watch: exit 3, markers kept" "[ $(rc) = 3 ] && grep -q 'timing ended: captures, the watch.s clock or the connection kept failing' '$T/out' && [ -f '$RBSB_OUT/private/data-changed' ] && [ -f '$RBSB_OUT/private/recovery-pending' ]"
rm -f "$FT/offline" "$FT/disconnect-after-caps"; RBSB_TILE_CONFIRMED=1 run restore "$RBSB_OUT"
ok "(1.0.7) ... reconnected, restore completes: exit 0" "[ $(rc) = 0 ] && same_as_orig && settings_orig && nomarkers"
emusetup; echo 0 > "$T/mono"
( RBSB_ANY_MODEL=1 RBSB_TILE_CONFIRMED=1 RBSB_LONG=0 RBSB_SHORT=1 RBSB_MAX_MIN=30 RBSB_TEST_MONO_FILE="$T/mono" timeout 1200 bash "$TT" run "$T/apks" < /dev/null > "$T/out" 2>&1; echo $? > "$T/rc" ) & P=$!
for _i in $(seq 1 600); do [ -f "$RBSB_OUT/results/captures/short-1-0-warning-showing.png" ] && break; sleep 0.5; done; sleep 2; echo 3600 > "$T/mono"; wait $P
ok "(1.0.7) the session deadline crossed inside an admitted repeat: NOT OBSERVED (session time limit), timing ends, restored, exit 0" "[ $(rc) = 0 ] && row1 | grep -q '^NOT OBSERVED,session time limit reached' && grep -q 'timing ended: the session time limit was reached' '$T/out' && same_as_orig && settings_orig && nomarkers"
emusetup; RBSB_SHORT=1 RBSB_MAX_MIN=15 trun run "$T/apks"
ok "(1.0.7) a repeat that can't finish in the time left isn't started: no row, timing ends, restored" "[ $(rc) = 0 ] && [ \"\$(wc -l < '$RBSB_OUT/results/repeats.csv')\" = 1 ] && grep -q 'timing ended: no repeat fits in the time left' '$T/out' && same_as_orig && nomarkers"
emusetup; touch "$FT/prep-hang"; echo 0 > "$T/mono"
( RBSB_ANY_MODEL=1 RBSB_TILE_CONFIRMED=1 RBSB_LONG=0 RBSB_SHORT=1 RBSB_TEST_MONO_FILE="$T/mono" timeout 1200 bash "$TT" run "$T/apks" < /dev/null > "$T/out" 2>&1; echo $? > "$T/rc" ) & P=$!
for _i in $(seq 1 600); do [ -f "$RBSB_OUT/results/captures/short-1-0-warning-showing.png" ] && break; sleep 0.5; done; sleep 2; echo 100000 > "$T/mono"; wait $P
ok "(1.0.7) a test runner that never finishes is stopped after its bound; the run ends and restores" "[ $(rc) = 0 ] && grep -q \"the test runner didn't finish in time and was stopped\" '$T/out' && same_as_orig && nomarkers"
setup; echo 0 > "$T/mono"; RBSB_TEST_MONO_FILE="$T/mono" run run "$T/apks"
ok "(1.0.7) the test clock is ignored on a watch (not an emulator)" "grep -q 'RBSB_TEST_MONO_FILE ignored: not an emulator' '$T/out'"

echo; echo "TILETEST TESTS: $PASS passed, $FAIL failed"
[ "$FAIL" = 0 ]
