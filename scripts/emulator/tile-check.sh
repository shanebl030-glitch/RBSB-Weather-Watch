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

if [ "${COST_ONLY:-0}" != 1 ]; then
# --- 1. every state
for s in fresh_day rain_night clear_night stale very_stale long_names warning expired no_data; do
  prepare "$s" || continue
  show; sleep 6; shot "tile-$s"
  note "screenshot $s: tile-$s.png"
done

# --- 2. changes by itself, with no new data
prepare timeline && {
  show; sleep 5; shot tile-timeline-0-warning
  A=$(requests)
  sleep 45; wake; shot tile-timeline-1-warning-ended
  sleep 35; wake; shot tile-timeline-2-older
  B=$(requests)
  note "timeline: Tile requests answered by the app during the 80 s: $((B - A)) (0 = the Tile changed by itself)"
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
prepare long_names; show; sleep 6; shot tile-font-1.3-long_names
prepare fresh_day; show; sleep 6; shot tile-font-1.3-fresh_day
adb shell settings put system font_scale 1.0; sleep 2
note "large font: tile-font-1.3-*.png"
fi   # COST_ONLY

# --- 5. cost
adb shell am force-stop $PKG; sleep 2; adb logcat -c
prepare fresh_day
adb shell am force-stop $PKG; sleep 2; adb logcat -c
show; sleep 8                                                     # cold: the app's process starts for the Tile
adb shell dumpsys meminfo $PKG > "$OUT/meminfo-tile-only.txt" 2>&1
PSS=$(grep -m1 -E "TOTAL PSS:|TOTAL:" "$OUT/meminfo-tile-only.txt" | grep -oE "[0-9]+" | head -1)
for i in 1 2 3 4 5; do adb shell input keyevent KEYCODE_BACK; sleep 1; show; sleep 3; done   # warm: shown again
prepare fresh_day; sleep 4                                        # new data while the Tile is shown
adb logcat -d -s RBSBTile:I | tee "$OUT/tile-log.txt" | grep -E "TILE (request|resources)" | sed 's/^.*TILE/TILE/' | tee "$OUT/tile-cost.txt" | sed 's/^/TILE COST /'
python3 - "$OUT/tile-cost.txt" "${PSS:-0}" <<'PY' | tee -a "$OUT/tile-check.txt"
import re, sys
lines = open(sys.argv[1]).read().splitlines(); pss = int(sys.argv[2])
def vals(kind, key):
    return [float(m.group(1)) for l in lines if l.startswith(f"TILE {kind}") for m in [re.search(rf"{key}=([0-9.]+)", l)] if m]
for kind in ("request", "resources"):
    ms, cpu = vals(kind, "ms"), vals(kind, "cpuMs")
    if ms:
        print(f"COST {kind}: n={len(ms)} first(cold)={ms[0]:.1f} ms, median={sorted(ms)[len(ms)//2]:.1f} ms, max={max(ms):.1f} ms; "
              f"CPU first={cpu[0]:.1f} ms, median={sorted(cpu)[len(cpu)//2]:.1f} ms")
b = vals("resources", "bytes")
if b: print(f"COST pictures: {int(max(b))} bytes at most per resources answer")
print(f"COST memory: app process {pss // 1024 if pss else '?'} MB PSS with only the Tile having run")
PY

echo "TILE CHECK RESULT: $([ "$FAIL" = 0 ] && echo PASS || echo FAIL)"
exit $FAIL
