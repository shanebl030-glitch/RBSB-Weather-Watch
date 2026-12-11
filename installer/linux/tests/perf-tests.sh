#!/usr/bin/env bash
# Tests for rbsb-watch-perf 1.2 with a simulated adb (tests/fake-adb-perf). Created By Shane BlackbuRn
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"; PERF="$HERE/../rbsb-watch-perf"
PASS=0; FAIL=0
setup() { T=$(mktemp -d); export FA="$T/fa" HOME="$T/home"; mkdir -p "$FA" "$T/bin" "$HOME"; ln -s "$HERE/fake-adb-perf" "$T/bin/adb"
  export PATH="$T/bin:$PATH"; echo 0 > "$FA/stay"; echo 1 > "$FA/acts"; : > "$FA/calls"; export RBSB_AUTO=1 RBSB_SECS=3; unset RBSB_SESSION; }
ok() { if eval "$2"; then PASS=$((PASS+1)); echo "PASS  $1"; else FAIL=$((FAIL+1)); echo "FAIL  $1"; echo "    not true: $2"; fi; }

# 1. a normal capture: launcher launch only, setting restored, counts, ZIP + SHA-256 valid
setup; RBSB_OUT="$T/out/idle-test" bash "$PERF" idle-test > "$T/log" 2>&1; rc=$?
ok "capture completes" "[ $rc = 0 ]"
ok "opens with MAIN/LAUNCHER" "grep -q 'am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n' '$FA/launches'"
ok "never a plain am start -n" "! grep -E 'am start( -W)? -n' '$FA/calls'"
ok "screen setting restored to 0" "[ \"\$(cat '$FA/stay')\" = 0 ]"
ok "original and restored recorded" "grep -q 'original=0' '$T/out/idle-test/stay-awake.txt' && grep -q 'restored=0' '$T/out/idle-test/stay-awake.txt'"
ok "activities before and after recorded" "grep -q 'before=1' '$T/out/idle-test/activities.txt' && grep -q 'after=1' '$T/out/idle-test/activities.txt'"
ok "full logcat saved" "[ -s '$T/out/idle-test/full-logcat.txt' ]"
ok "ZIP and SHA-256 valid" "(cd '$T/out' && sha256sum -c idle-test.zip.sha256 >/dev/null) && python3 -c \"import zipfile,sys; sys.exit(zipfile.ZipFile('$T/out/idle-test.zip').testzip() is not None)\""
rm -rf "$T"

# 2. interrupted with Ctrl+C mid-capture: setting restored
setup; export RBSB_SECS=20; ( RBSB_OUT="$T/out/int" bash "$PERF" idle-int > "$T/log" 2>&1 ) & P=$!
for _ in $(seq 1 50); do [ "$(cat "$FA/stay")" = 15 ] && break; sleep 0.2; done
sleep 1; pkill -INT -P $P -f rbsb-watch-perf 2>/dev/null; kill -INT $P 2>/dev/null; pkill -INT -f "rbsb-watch-perf idle-int" 2>/dev/null; wait $P 2>/dev/null
for _ in $(seq 1 25); do [ "$(cat "$FA/stay")" = 0 ] && break; sleep 0.2; done
ok "Ctrl+C: screen setting restored" "[ \"\$(cat '$FA/stay')\" = 0 ]"
rm -rf "$T"

# 3. a failure (app not running): setting still restored, non-zero exit
setup; touch "$FA/nopid"; RBSB_OUT="$T/out/fail" bash "$PERF" idle-fail > "$T/log" 2>&1; rc=$?
ok "failure exits non-zero" "[ $rc != 0 ]"
ok "failure: screen setting restored" "[ \"\$(cat '$FA/stay')\" = 0 ]"
rm -rf "$T"

# 4. a non-1 activity count in manual mode stops before recording, setting restored
setup; unset RBSB_AUTO; echo 4 > "$FA/acts"; printf '\n' | RBSB_OUT="$T/out/many" bash "$PERF" idle-many > "$T/log" 2>&1; rc=$?
ok "4 copies: refuses to measure" "[ $rc != 0 ] && grep -q 'Expected exactly 1' '$T/log'"
ok "4 copies: setting restored" "[ \"\$(cat '$FA/stay')\" = 0 ]"
rm -rf "$T"

# 5. battery routine: refuses on the charger; start/end produce a summary and a valid ZIP
setup; echo 1 > "$FA/plugged"; bash "$PERF" battery start > "$T/log" 2>&1; rc=$?
ok "battery: refuses on the charger" "[ $rc != 0 ] && grep -q 'charger' '$T/log'"
echo 0 > "$FA/plugged"; echo 90 > "$FA/level"; bash "$PERF" battery start > "$T/log" 2>&1
ok "battery: reset and start recorded" "grep -q 'batterystats --reset' '$FA/calls' && ls '$HOME'/rbsb-watch-perf/*-battery/start.txt >/dev/null"
echo 84 > "$FA/level"; bash "$PERF" battery end > "$T/log2" 2>&1
ok "battery: summary with drop and app line" "grep -q 'drop 6 points' '$T/log2' && grep -q 'UID u0a5' '$T/log2'"
ok "battery: ZIP + SHA-256" "ls '$HOME'/rbsb-watch-perf/*-battery.zip.sha256 >/dev/null"
rm -rf "$T"

# 6. the guided session with scripted answers: every step runs, counts recorded, one ZIP, setting restored
setup; export RBSB_SESSION_SECS=2
printf '%s\n' "" "" "" "" "" "" "10" "" "" "10" "" "" "10" "" "" "10" "" "" "20" "" "" "" "smooth" "smooth" "same" "same" \
  | RBSB_OUT="$T/out/session" bash "$PERF" session > "$T/log" 2>&1; rc=$?
ok "session completes" "[ $rc = 0 ]"
ok "session: 5 activity checks, all 1" "[ \$(grep -c ': 1\$' '$T/out/session/activities.txt') = 5 ]"
ok "session: all captures present" "for c in home-bezel hourly-bezel touch-scroll idle-sky; do [ -f '$T/out/session/'\$c/summary.txt ] || exit 1; done"
ok "session: bezel count table" "grep -q 'slow-down' '$T/out/session/bezel-count.txt'"
ok "session: impressions saved" "grep -q 'bezel slow: smooth' '$T/out/session/impressions.txt'"
ok "session: one ZIP + SHA-256" "(cd '$T/out' && sha256sum -c session.zip.sha256 >/dev/null)"
ok "session: screen setting restored" "[ \"\$(cat '$FA/stay')\" = 0 ]"
ok "session: never a plain am start -n" "! grep -E 'am start( -W)? -n' '$FA/calls'"
rm -rf "$T"

# 7. re-analysis of a bezel capture: old (0.1.5) and new (0.1.6, with firstMs/afterLastMs) glide lines both read
T=$(mktemp -d); mkdir -p "$T/b"
printf '[  100.000000] /dev/input/event2: EV_REL REL_WHEEL 00000001\n[  100.000000] /dev/input/event2: EV_SYN SYN_REPORT 00000000\n' > "$T/b/raw-input.txt"
printf '%s\n' "  100.010 I RBSBInput: ROTARY window action=8 scroll=-1.0" \
  "  100.020 I RBSBInput: ROTARY compose 136.0 px" \
  "  100.400 I RBSBInput: ROTARY scrolled asked=136.0 moved=136.0 frames=10 ms=380" \
  "  101.400 I RBSBInput: ROTARY scrolled asked=272.0 moved=272.0 frames=12 ms=420 events=2 firstMs=16 afterLastMs=300" > "$T/b/app-input.txt"
bash "$PERF" summary "$T/b" > "$T/log" 2>&1; rc=$?
ok "summary: reads old and new glide lines" "[ $rc = 0 ] && grep -q 'list movements (glides): 2' '$T/log'"
ok "summary: after-last-event time reported apart from glide time" "grep -q 'after the last event of a glide: 300 ms' '$T/log' && grep -q 'first movement after a glide.s first event: 16 ms' '$T/log'"
rm -rf "$T"

# 8. (1.2) a home-bezel capture of 0.1.7: the bezel section from the full log (notches, gaps, delay,
# sessions and recompositions per notch, frames per second while gliding, frame by frame)
T=$(mktemp -d); mkdir -p "$T/c"
echo "label=home-bezel" > "$T/c/device.txt"
printf '%s\n' \
  "12-12 09:00:00.000   619   833 D InputReader: Rotary scroll(1): 1.0 (x-1.00), a=-1.000, (5:15.0) when=1000.000000" \
  "12-12 09:00:00.020 29960 29960 I RBSBInput: ROTARY window action=8 scroll=-1.0" \
  "12-12 09:00:00.262   619   833 D InputReader: Rotary scroll(1): 1.0 (x-1.00), a=-1.000, (5:15.0) when=1000.262000" \
  "12-12 09:00:00.300 29960 29960 I RBSBInput: ROTARY window action=8 scroll=-1.0" \
  "12-12 09:00:00.310 29960 29960 I RBSBInput: ROTARY frame dt=16.7 moved=16.4 rem=120 v=1.21 tau=28" \
  "12-12 09:00:00.326 29960 29960 I RBSBInput: ROTARY frame dt=16.7 moved=29.0 rem=91 v=1.30 tau=28" \
  "12-12 09:00:00.900 29960 29960 I RBSBInput: ROTARY scrolled asked=272.0 moved=272.0 frames=30 ms=500 events=2 firstMs=16 afterLastMs=300 span=600 held=400 tau=55 gap=262" \
  > "$T/c/full-logcat.txt"
bash "$PERF" summary "$T/c" > "$T/log" 2>&1; rc=$?
ok "summary 1.2: bezel notches and gaps" "[ $rc = 0 ] && grep -q 'notches: 2 from the bezel, 2 reached the app' '$T/log' && grep -q 'median 262 ms' '$T/log'"
ok "summary 1.2: frames per second while gliding and sessions per notch" "grep -q 'FRAMES PER SECOND WHILE GLIDING: 60.0' '$T/log' && grep -q '0.50 per notch' '$T/log'"
ok "summary 1.2: frame by frame" "grep -q 'frame by frame (2 frames)' '$T/log'"
rm -rf "$T"

echo; echo "PERF TESTS: $PASS passed, $FAIL failed"; [ $FAIL = 0 ]
