#!/usr/bin/env bash
# The Weather Tile on a Wear OS emulator, with the system's own Tile renderer (0.1.8-dev, document
# 40 section 4.2). Needs the debug app and its androidTest APK installed.
#  1. screenshots of every state (TileScenarios), each put in place the way a phone sync would;
#  2. the Tile changing by itself with no new data: an orange warning ending (40 s) and the data
#     turning 3 h old (75 s), with the number of Tile requests the app answered meanwhile;
#  3. repeated taps on the Tile: the app opens and exactly one copy of its screen exists;
#  4. a large font (1.3x): screenshot; 3 hour columns;
#  5. cost: the time, CPU time and picture bytes of each Tile request (TILE_LOGS), cold and warm,
#     and the app's memory when only the Tile has run.
# Usage: tile-check.sh OUT_DIR SCREEN_PX [LABEL]   (COST_ONLY=1: step 5 only, e.g. for the perfcheck build)               Created By Shane BlackbuRn
set -u
OUT=${1:-tile-out}; PX=${2:-432}; LABEL=${3:-}
mkdir -p "$OUT"
PKG=io.github.shanebl030glitch.rbsbweather.dev
SVC=$PKG/io.github.shanebl030glitch.rbsbweather.tile.WeatherTileService
RUNNER=$PKG.test/androidx.test.runner.AndroidJUnitRunner
FAIL=0
note() { echo "TILE CHECK $*"; echo "$*" >> "$OUT/tile-check.txt"; }
: > "$OUT/tile-check.txt"
note "emulator: $LABEL ${PX}px"

adb shell svc power stayon true > /dev/null 2>&1
adb shell settings put system screen_off_timeout 1800000 > /dev/null 2>&1
adb shell settings put system font_scale 1.0 > /dev/null 2>&1
wake() { adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1; }
adb logcat -G 16M > /dev/null 2>&1                    # keep the Tile's log lines for the whole run

# Stores a scenario's weather the way a phone sync does. 1.0.0-rc1 (G1 Wear OS 4/5 investigation): the
# app's process stays alive for STAY seconds afterwards (default 45), as after a real phone delivery,
# when the app is left cached. Before, the test harness ended the process the instant the app had asked
# for a Tile refresh, and Wear OS 4 and 5 drop a request made that way (G2 report, pattern E), so the
# screenshots there failed for a reason that doesn't occur in real use. STAY=0 keeps the old behaviour
# (the cold-start cost measurement needs the process stopped).
PREP_PID=""
prepare() {
  [ -n "$PREP_PID" ] && wait "$PREP_PID" 2>/dev/null; PREP_PID=""
  local before; before=$(adb logcat -d -s RBSBTileSync:I 2>/dev/null | grep -c "PREPARED $1 ")
  if [ "${STAY:-45}" = 0 ]; then
    adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#prepare -e scenario "$1" "$RUNNER" > "$OUT/prepare-$1.txt" 2>&1
    grep -q "OK (1 test)" "$OUT/prepare-$1.txt" || { note "prepare $1: FAILED"; tail -20 "$OUT/prepare-$1.txt"; FAIL=1; return 1; }
    return 0
  fi
  adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#prepare -e scenario "$1" \
    -e stayS "${STAY:-45}" "$RUNNER" > "$OUT/prepare-$1.txt" 2>&1 &
  PREP_PID=$!
  local i; for i in $(seq 1 60); do
    [ "$(adb logcat -d -s RBSBTileSync:I 2>/dev/null | grep -c "PREPARED $1 ")" -gt "$before" ] && return 0
    sleep 1
  done
  note "prepare $1: FAILED (no PREPARED line within 60 s)"; tail -20 "$OUT/prepare-$1.txt"; FAIL=1; return 1
}

# --- add the Tile and find its index
adb logcat -c
R=$(adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component "$SVC" 2>&1 | tr -d '\r')
echo "$R" > "$OUT/add-tile.txt"
IDX=$(echo "$R" | grep -oE 'Index=\[[0-9]+\]' | grep -oE '[0-9]+' | head -1)
if [ -z "$IDX" ]; then note "add-tile: FAILED ($R)"; exit 1; fi
note "add-tile: OK, index $IDX"
show() { wake; adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index "$IDX" > /dev/null 2>&1; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
requests() { adb logcat -d -s RBSBTile:I 2>/dev/null | grep -c "TILE request"; }
# Waits (up to 150 s) until the app has answered one more Tile request than BEFORE; prints the seconds
# it took. Wear OS may delay or merge refresh requests, so a screenshot taken without waiting could
# show the previous weather.
wait_request() {
  local before=$1 i
  for i in $(seq 1 150); do
    [ "$(requests)" -gt "$before" ] && { echo "$i"; return 0; }
    [ $((i % 15)) = 0 ] && show
    sleep 1
  done
  echo "none"; return 1
}

if [ "${COST_ONLY:-0}" != 1 ]; then
# Warm-up: the first time, the watch's Tile host can take minutes to start answering (seen on
# Wear OS 4); wait up to 4 minutes for the first request before measuring anything.
N=$(requests); prepare fresh_day; show
for i in $(seq 1 48); do [ "$(requests)" -gt "$N" ] && break; show; sleep 5; done
note "warm-up: first Tile request after about $((i * 5)) s"

# --- 1. every state
for s in fresh_day rain_night clear_night stale very_stale long_names warning expired no_data; do
  N=$(requests)
  prepare "$s" || continue
  show
  D=$(wait_request "$N") || { note "screenshot $s: FAILED, the Tile was not refreshed within 150 s"; FAIL=1; continue; }
  sleep 3; shot "tile-$s"
  note "screenshot $s: tile-$s.png (refreshed $D s after the new weather was stored)"
  sleep 25          # Wear OS 5 stops serving refreshes for a while after many in quick succession
done

# --- 2. changes by itself, with no new data: the screen is captured every 5 s (the Tile is not
# shown again, so nothing asks the app for it) and the moments it changes are timed.
N=$(requests)
BEFORE_MS=$(( $(adb shell date +%s | tr -d '\r') * 1000 ))           # no later than the prepared time
prepare timeline && {
  show; wait_request "$N" > /dev/null || note "timeline: the Tile was not refreshed in time"
  sleep 3; shot tile-timeline-0-warning
  AT=$(adb exec-out run-as $PKG cat files/tile-check/prepared.txt 2>/dev/null | grep -oE "at=[0-9]+" | cut -d= -f2)
  # A perfcheck build isn't debuggable, so its files can't be read: then the device's time taken just
  # before "prepare" stands in (at most a few seconds early, which only makes the delays look longer).
  [ -n "$AT" ] || { AT=$BEFORE_MS; note "timeline: prepared time taken from the device clock before storing"; }
  A=$(requests)
  GONE=""; OLD=""
  for i in $(seq 1 80); do
    adb exec-out screencap -p > "$OUT/.poll.png"
    T=$(( $(adb shell date +%s | tr -d '\r') * 1000 ))
    R=$(python3 - "$OUT/.poll.png" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("RGB"); w, h = im.size
def count(rgb, y0, y1, tol=40):
    n = 0
    for y in range(int(y0 * h), int(y1 * h), 2):
        for x in range(0, w, 2):
            p = im.getpixel((x, y))
            if all(abs(p[i] - rgb[i]) <= tol for i in range(3)): n += 1
    return n
print(count((0xF3, 0x9A, 0x2B), .60, .82), count((0xE7, 0xA9, 0x3B), .84, .92))
PY
)
    O=${R% *}; M=${R#* }
    if [ -z "$GONE" ] && [ "$O" -lt 20 ]; then GONE=$T; cp "$OUT/.poll.png" "$OUT/tile-timeline-1-warning-ended.png"; fi
    if [ -n "$GONE" ] && [ -z "$OLD" ] && [ "$M" -gt 15 ]; then OLD=$T; cp "$OUT/.poll.png" "$OUT/tile-timeline-2-older.png"; break; fi
    wake; sleep 5
  done
  rm -f "$OUT/.poll.png"
  B=$(requests)
  W_END=$(( AT + 100000 )); OLD_AT=$(( AT + 160000 ))
  [ -n "$GONE" ] && note "timeline: the warning disappeared $(( (GONE - W_END) / 1000 )) s after its end time" || note "timeline: the warning never disappeared"
  [ -n "$OLD" ] && note "timeline: the Tile showed old data $(( (OLD - OLD_AT) / 1000 )) s after the data turned 3 h old" || note "timeline: the old-data look never appeared"
  note "timeline: Tile requests answered by the app meanwhile: $((B - A)) (0 = the Tile changed by itself)"
  if [ -n "$GONE" ] && [ -n "$OLD" ] && [ "$GONE" -ge "$W_END" ] && [ "$OLD" -ge "$OLD_AT" ] && [ $((GONE - W_END)) -le 90000 ] && [ $((OLD - OLD_AT)) -le 90000 ] && [ "$((B - A))" = 0 ]; then
    note "TIMELINE PASS: the warning expired and the data turned old by themselves, within 90 s of their times, with no phone sync and no request to the app"
  else
    note "TIMELINE FAIL"
  fi
}
grep -q "^TIMELINE PASS" "$OUT/tile-check.txt" || FAIL=1

# --- 3. repeated taps: one copy of the app
prepare fresh_day; [ -n "$PREP_PID" ] && wait "$PREP_PID" 2>/dev/null; PREP_PID=""
adb shell am force-stop $PKG
copies() { adb shell dumpsys activity activities 2>/dev/null | tr -d '\r' | grep -c "Hist  #.*$PKG/.*MainActivity"; }
for i in 1 2 3 4 5 6; do
  show; sleep 4
  adb shell input tap $((PX / 2)) $((PX / 2))
  sleep 4
  [ "$i" = 1 ] && shot tile-tap-opened-app
  TOP=$(adb shell dumpsys activity activities 2>/dev/null | tr -d '\r' | grep -m1 "topResumedActivity\|mResumedActivity" )
  echo "tap $i: copies $(copies); $TOP" >> "$OUT/taps.txt"
  [ "$i" = 3 ] && { adb shell input keyevent KEYCODE_BACK; sleep 2; }      # leave the app once in between
done
C=$(copies)
OPENED=$(grep -c "rbsbweather.dev/.*MainActivity" "$OUT/taps.txt")
note "taps: 6 taps, the app was in front after $OPENED of them; copies of its screen now: $C"
if [ "$C" = 1 ] && [ "$OPENED" -ge 5 ]; then note "TAPS PASS"; else note "TAPS FAIL"; FAIL=1; fi

# --- 4. large font
adb shell settings put system font_scale 1.3; sleep 2
for s in long_names fresh_day; do N=$(requests); prepare "$s"; show; wait_request "$N" > /dev/null; sleep 8; shot "tile-font-1.3-$s"; done
adb shell settings put system font_scale 1.0; sleep 2
note "large font: tile-font-1.3-*.png"
fi   # COST_ONLY

# --- 5. cost
# cold: each "prepare" ends with the app's process stopped, so the Tile's request starts it again
[ -n "$PREP_PID" ] && wait "$PREP_PID" 2>/dev/null; PREP_PID=""
for i in 1 2 3; do
  N=$(requests); STAY=0 prepare fresh_day; show; wait_request "$N" > /dev/null
  [ "$i" = 1 ] && { sleep 2; adb shell dumpsys meminfo $PKG > "$OUT/meminfo-tile-only.txt" 2>&1; }
done
# warm: a refresh while the process is already running
for i in 1 2 3; do
  adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#requestAgain "$RUNNER" > "$OUT/request-again-$i.txt" 2>&1 &
  sleep 3; show; wait $!
done
PSS=$(grep -m1 -E "TOTAL PSS:|^ *TOTAL " "$OUT/meminfo-tile-only.txt" | grep -oE "[0-9]+" | head -1)
adb logcat -d -s RBSBTile:I > "$OUT/tile-log.txt"
grep -E "TILE (request|resources)" "$OUT/tile-log.txt" | sed 's/^.*TILE/TILE/' | tee "$OUT/tile-cost.txt" | sed 's/^/TILE COST /'
python3 - "$OUT/tile-cost.txt" "${PSS:-0}" <<'PY' | tee -a "$OUT/tile-check.txt"
import re, sys
lines = open(sys.argv[1]).read().splitlines(); pss = int(sys.argv[2])
def rows(kind):
    out = []
    for l in lines:
        if not l.startswith(f"TILE {kind}"): continue
        g = {k: float(v) for k, v in re.findall(r"(ms|cpuMs|procUpMs|bytes)=([0-9.]+)", l)}
        out.append(g)
    return out
def med(v): return sorted(v)[len(v) // 2] if v else float("nan")
for kind in ("request", "resources"):
    r = rows(kind)
    cold = [x for x in r if x.get("procUpMs", 1e9) < 4000]; warm = [x for x in r if x.get("procUpMs", 0) >= 4000]
    for name, g in (("cold (process just started)", cold), ("warm", warm)):
        if g:
            print(f"COST {kind} {name}: n={len(g)} time median {med([x['ms'] for x in g]):.1f} ms (max {max(x['ms'] for x in g):.1f}); "
                  f"CPU median {med([x['cpuMs'] for x in g]):.1f} ms (max {max(x['cpuMs'] for x in g):.1f})")
b = [x["bytes"] for x in rows("resources") if "bytes" in x]
if b: print(f"COST pictures: at most {int(max(b))} bytes per resources answer")
print(f"COST memory: app process {round(pss / 1024, 1) if pss else '?'} MB PSS after a cold Tile request (no screen opened)")
PY

echo "TILE CHECK RESULT: $([ "$FAIL" = 0 ] && echo PASS || echo FAIL)"
exit $FAIL
