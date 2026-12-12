#!/usr/bin/env bash
# Wear OS 4 and 5 Tile refreshes at realistic sync spacing (1.0.0-rc1 G1; production release plan
# section 7). Test scripts only: the app is unchanged. Needs the debug app and its androidTest APK.
# In 0.1.8-dev testing some Wear OS 4/5 emulator runs stopped serving Tile refreshes after many rapid
# updates (seconds apart, the app's process restarted for each). This measures three patterns:
#   A. one process, SYNCS syncs INTERVAL s apart (the phone link delivering into a cached app);
#   B. a fresh process for each sync, INTERVAL s apart (Play services waking the app for each delivery);
#   C. control: the old rapid pattern, a fresh process every 25 s;
#   D. a fresh process that then stays alive (120 s), 3 times, each well away from any other refresh
#      (is it the fresh process, or a refresh shortly before, that delays the first refresh?);
#   E. a fresh process that ends straight after its request, then up to 10 minutes without touching the
#      Tile, twice (is such a refresh lost, or only late?).
# MODES (default ABC) chooses the patterns, e.g. MODES=DE.
# For each sync: was the Tile refreshed (the app answered a Tile request), how long after, and did the
# screen change. Usage: tile-sync-interval.sh OUT PX LABEL [INTERVAL_S] [SYNCS]     Created By Shane BlackbuRn
set -u
OUT=$1; PX=$2; LABEL=$3; INTERVAL=${4:-150}; SYNCS=${5:-6}
mkdir -p "$OUT"
PKG=io.github.shanebl030glitch.rbsbweather.dev
SVC=$PKG/io.github.shanebl030glitch.rbsbweather.tile.WeatherTileService
RUNNER=$PKG.test/androidx.test.runner.AndroidJUnitRunner
note() { echo "SYNCTEST $LABEL | $*"; echo "$*" >> "$OUT/sync-test.txt"; }
: > "$OUT/sync-test.txt"
adb shell svc power stayon true > /dev/null 2>&1
adb shell settings put system screen_off_timeout 1800000 > /dev/null 2>&1
adb logcat -G 16M > /dev/null 2>&1
wake() { adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1; }
requests() { adb logcat -d -s RBSBTile:I 2>/dev/null | grep -c "TILE request"; }
prepare() { adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#prepare -e scenario "$1" "$RUNNER" > "$OUT/prepare.txt" 2>&1; grep -q "OK (1 test)" "$OUT/prepare.txt"; }
changed() {  # fraction of pixels that differ between two screenshots (0..1)
  python3 - "$1" "$2" <<'PY'
import sys
from PIL import Image, ImageChops
a = Image.open(sys.argv[1]).convert("L"); b = Image.open(sys.argv[2]).convert("L")
d = ImageChops.difference(a, b).point(lambda v: 255 if v > 40 else 0)
print(f"{sum(1 for v in d.getdata() if v) / (a.size[0] * a.size[1]):.3f}")
PY
}

adb logcat -c
R=$(adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component "$SVC" 2>&1 | tr -d '\r')
IDX=$(echo "$R" | grep -oE 'Index=\[[0-9]+\]' | grep -oE '[0-9]+' | head -1)
[ -n "$IDX" ] || { note "add-tile FAILED: $R"; exit 1; }
show() { wake; adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index "$IDX" > /dev/null 2>&1; }
N=$(requests); prepare fresh_day; show
for i in $(seq 1 48); do [ "$(requests)" -gt "$N" ] && break; show; sleep 5; done
note "warm-up: first Tile request after about $((i * 5)) s"
sleep 5; show; sleep 3; adb exec-out screencap -p > "$OUT/prev.png"

# Each sync is judged from the log afterwards: the first Tile request the app answered after the sync,
# within WINDOW s. The Tile is NOT shown again during that window (showing it can itself make the
# system ask for the Tile), so only refreshes caused by the sync count. Then it is shown and captured.
WINDOW=60
dnow() { adb shell date +%s | tr -d '\r'; }
first_after() {  # $1 = device time (s): seconds to the first "TILE request" in (t, t+WINDOW], or none
  adb logcat -d -v epoch -s RBSBTile:I | tr -d '\r' | awk -v t="$1" -v w="$WINDOW" '/TILE request/ { s=$1+0; if (s > t && s <= t + w) { printf "%.0f\n", s - t; found=1; exit } } END { if (!found) print "none" }'
}
: > "$OUT/rows.txt"
shot_cmp() { show; sleep 4; adb exec-out screencap -p > "$OUT/cur.png"; C=$(changed "$OUT/prev.png" "$OUT/cur.png"); cp "$OUT/cur.png" "$OUT/$1.png"; mv "$OUT/cur.png" "$OUT/prev.png"; echo "$C"; }
result() {  # mode sync latency change
  echo "$1 $2 $3 $4" >> "$OUT/rows.txt"
  note "$1 sync $2: refreshed $( [ "$3" = none ] && echo "NO (not within ${WINDOW} s)" || echo "after $3 s"), screen changed $4"
}

MODES=${MODES:-ABC}
if [[ $MODES == *A* ]]; then
# --- A: one process, syncs INTERVAL s apart (the sync times come from the app's own log line)
adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#syncSeries \
  -e syncs "$SYNCS" -e intervalS "$INTERVAL" "$RUNNER" > "$OUT/series.txt" 2>&1 &
SER=$!
for k in $(seq 1 "$SYNCS"); do
  for _ in $(seq 1 $((INTERVAL + 90))); do adb logcat -d -s RBSBTileSync:I | grep -q "SYNC $k of" && break; sleep 1; done
  T=$(adb logcat -d -v epoch -s RBSBTileSync:I | tr -d '\r' | grep "SYNC $k of" | tail -1 | awk '{printf "%d", $1}')
  sleep $((WINDOW + 1))
  result A "$k" "$(first_after "${T:-0}")" "$(shot_cmp "A-$k")"
done
wait "$SER"; grep -q "OK (1 test)" "$OUT/series.txt" && note "A: instrumentation finished normally" || { note "A: instrumentation did not finish normally"; tail -15 "$OUT/series.txt"; }
fi

if [[ $MODES == *B* ]]; then
# --- B: a fresh process per sync, INTERVAL s apart (alternating night scenes, so the screen changes)
for k in $(seq 1 "$SYNCS"); do
  T0=$(date +%s); T=$(dnow)
  [ $((k % 2)) = 0 ] && S=clear_night || S=rain_night
  prepare "$S" || note "B sync $k: prepare failed"
  sleep $((WINDOW + 1))
  result B "$k" "$(first_after "$T")" "$(shot_cmp "B-$k")"
  R=$(( INTERVAL - ($(date +%s) - T0) )); [ "$R" -gt 0 ] && sleep "$R"
done
fi

if [[ $MODES == *C* ]]; then
# --- C: control, the rapid pattern (a fresh process every 25 s; window 20 s)
WINDOW=20
for k in $(seq 1 "$SYNCS"); do
  T0=$(date +%s); T=$(dnow)
  [ $((k % 2)) = 0 ] && S=fresh_day || S=warning
  prepare "$S"
  sleep $((WINDOW + 1))
  result C "$k" "$(first_after "$T")" "$(shot_cmp "C-$k")"
  R=$(( 25 - ($(date +%s) - T0) )); [ "$R" -gt 0 ] && sleep "$R"
done
fi

if [[ $MODES == *D* ]]; then
# --- D: a fresh process that stays alive for 120 s after its sync, 3 times, 200 s apart
WINDOW=120
for k in 1 2 3; do
  adb shell am force-stop $PKG; sleep 60                     # nothing refreshed for at least a minute before
  adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#syncSeries \
    -e syncs 1 -e intervalS 0 -e tailS 125 "$RUNNER" > "$OUT/series-D$k.txt" 2>&1
  T=$(adb logcat -d -v epoch -s RBSBTileSync:I | tr -d '\r' | grep "SYNC 1 of" | tail -1 | awk '{printf "%d", $1}')
  result D "$k" "$(first_after "${T:-0}")" "$(shot_cmp "D-$k")"
done
fi

if [[ $MODES == *E* ]]; then
# --- E: a fresh process that ends straight after its request; then up to 600 s, the Tile untouched
WINDOW=600
for k in 1 2; do
  adb shell am force-stop $PKG; sleep 60
  T=$(dnow)
  [ $((k % 2)) = 0 ] && S=clear_night || S=rain_night
  prepare "$S" || note "E sync $k: prepare failed"
  for _ in $(seq 1 120); do [ "$(first_after "$T")" != none ] && break; sleep 5; done
  result E "$k" "$(first_after "$T")" "$(shot_cmp "E-$k")"
done
fi
rm -f "$OUT/prev.png"

python3 - "$OUT/rows.txt" "$LABEL" "$INTERVAL" <<'PY'
import sys, statistics
rows = [l.split() for l in open(sys.argv[1]) if l.strip()]
lab, iv = sys.argv[2], sys.argv[3]
names = {"A": f"one process, {iv} s apart", "B": f"fresh process, {iv} s apart", "C": "control: fresh process, 25 s apart",
         "D": "fresh process kept alive 120 s, nothing refreshed for 60 s before", "E": "fresh process ending at once; watched 600 s, Tile untouched"}
for m in "ABCDE":
    r = [x for x in rows if x[0] == m]
    if not r: continue
    ok = [x for x in r if x[2] != "none"]
    lat = [float(x[2]) for x in ok]
    ch = [x for x in r if float(x[3]) >= 0.01]
    s = f"{len(ok)}/{len(r)} refreshed"
    if lat: s += f", median {statistics.median(lat):.0f} s, longest {max(lat):.0f} s"
    s += f"; screen changed {len(ch)}/{len(r)}"
    print(f"SYNCTEST SUMMARY {lab} | {m} ({names[m]}): {s}")
PY
