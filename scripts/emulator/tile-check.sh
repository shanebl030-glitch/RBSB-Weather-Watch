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

prepare() {
  adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#prepare -e scenario "$1" "$RUNNER" > "$OUT/prepare-$1.txt" 2>&1
  grep -q "OK (1 test)" "$OUT/prepare-$1.txt" || { note "prepare $1: FAILED"; tail -20 "$OUT/prepare-$1.txt"; FAIL=1; return 1; }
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
# Waits (up to 75 s) until the app has answered one more Tile request than BEFORE; prints the seconds
# it took. Wear OS may delay or merge refresh requests, so a screenshot taken without waiting could
# show the previous weather.
wait_request() {
  local before=$1 i
  for i in $(seq 1 75); do
    [ "$(requests)" -gt "$before" ] && { echo "$i"; return 0; }
    [ $((i % 15)) = 0 ] && show
    sleep 1
  done
  echo "none"; return 1
}

if [ "${COST_ONLY:-0}" != 1 ]; then
# --- 1. every state
for s in fresh_day rain_night clear_night stale very_stale long_names warning expired no_data; do
  N=$(requests)
  prepare "$s" || continue
  show
  D=$(wait_request "$N") || { note "screenshot $s: FAILED, the Tile was not refreshed within 75 s"; FAIL=1; continue; }
  sleep 3; shot "tile-$s"
  note "screenshot $s: tile-$s.png (refreshed $D s after the new weather was stored)"
done

# --- 2. changes by itself, with no new data
N=$(requests)
prepare timeline && {
  show; wait_request "$N" > /dev/null || note "timeline: the Tile was not refreshed in time"
  sleep 3; shot tile-timeline-0-warning
  AT=$(adb exec-out run-as $PKG cat files/tile-check/prepared.txt 2>/dev/null | grep -oE "at=[0-9]+" | cut -d= -f2)
  [ -n "$AT" ] || { note "timeline: prepared time not readable"; FAIL=1; AT=0; }
  devnow() { echo $(( $(adb shell date +%s | tr -d '\r') * 1000 )); }
  waituntil() { local t=$1; while [ "$(devnow)" -lt "$t" ]; do sleep 2; done; }
  A=$(requests)
  waituntil $(( AT + 115000 )); wake; sleep 3; shot tile-timeline-1-warning-ended        # the warning ended at +100 s
  waituntil $(( AT + 175000 )); wake; sleep 3; shot tile-timeline-2-older                # 3 h old at +160 s
  B=$(requests)
  note "timeline: Tile requests answered by the app between the first and last screenshot: $((B - A)) (0 = the Tile changed by itself)"
  python3 - "$OUT" "$PX" <<'PY' | tee -a "$OUT/tile-check.txt"
import sys
from PIL import Image
out, px = sys.argv[1], int(sys.argv[2])
def count(name, rgb, y0, y1, tol=40):
    im = Image.open(f"{out}/{name}.png").convert("RGB"); w, h = im.size
    n = 0
    for y in range(int(y0 * h), int(y1 * h)):
        for x in range(0, w, 2):
            p = im.getpixel((x, y))
            if all(abs(p[i] - rgb[i]) <= tol for i in range(3)): n += 1
    return n
orange = (0xF3, 0x9A, 0x2B); amber = (0xE7, 0xA9, 0x3B)
w0 = count("tile-timeline-0-warning", orange, .60, .82); w1 = count("tile-timeline-1-warning-ended", orange, .60, .82)
a1 = count("tile-timeline-1-warning-ended", amber, .84, .92); a2 = count("tile-timeline-2-older", amber, .84, .92)
print(f"timeline pixels: warning pill orange {w0} -> {w1} after its end; amber update line {a1} -> {a2} after 3 h old")
ok = w0 > 500 and w1 < 50 and a1 < 50 and a2 > 30
print("TIMELINE " + ("PASS: the warning expired and the data turned old on time, without a phone sync" if ok else "FAIL"))
PY
  [ "$((B - A))" = 0 ] || note "timeline: note, the app was asked for the Tile meanwhile; the change may not have come from the prepared timeline alone"
}
grep -q "^TIMELINE PASS" "$OUT/tile-check.txt" || FAIL=1

# --- 3. repeated taps: one copy of the app
prepare fresh_day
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
for s in long_names fresh_day; do N=$(requests); prepare "$s"; show; wait_request "$N" > /dev/null; sleep 3; shot "tile-font-1.3-$s"; done
adb shell settings put system font_scale 1.0; sleep 2
note "large font: tile-font-1.3-*.png"
fi   # COST_ONLY

# --- 5. cost
# cold: each "prepare" ends with the app's process stopped, so the Tile's request starts it again
for i in 1 2 3; do
  N=$(requests); prepare fresh_day; show; wait_request "$N" > /dev/null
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
