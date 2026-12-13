#!/usr/bin/env bash
# G2 test A (A49, 13 Dec 2026): how long can an expired warning stay on the Weather Tile? Test scripts
# only; the app and the 90-second acceptance threshold are unchanged.
#
# Each repeat stores weather (as a phone sync does) with an orange warning ending 100 s later and the
# data turning 3 h old GAP s after that. TileDeviceTest refuses unless those are the ONLY two scheduled
# Tile changes in the window, so a change the renderer shows late can only catch up at the next one.
# The Tile is then left alone (never shown again, so nothing asks the app for it) and photographed about
# every 5 s, recording: when the warning disappeared (seconds after its end), when the old-data look
# appeared, whether both first appeared in the same photograph (the "catch-up" signature), how many Tile
# requests the app answered meanwhile (0 = the Tile changed by itself) and whether the Tile stayed on
# screen throughout.
#   long repeats:  GAP = 1200 s (the next scheduled change 20 minutes after the warning ends);
#   short repeats: GAP = 60 s (as tile-check.sh), run in the rest of each hour to count how often the
#                  late change happens.
# Forecast hours start on the hour, so a long repeat needs to start early in an hour; the script waits.
# Usage: tile-linger.sh OUT LABEL [LONG_REPS=4] [BUDGET_MIN=240]       Created By Shane BlackbuRn
set -u
OUT=$1; LABEL=$2; LONG_REPS=${3:-4}; BUDGET_MIN=${4:-240}
mkdir -p "$OUT"
PKG=io.github.shanebl030glitch.rbsbweather.dev
SVC=$PKG/io.github.shanebl030glitch.rbsbweather.tile.WeatherTileService
RUNNER=$PKG.test/androidx.test.runner.AndroidJUnitRunner
WARN_END=100
T_START=$(date +%s)
note() { echo "LINGER $LABEL | $*"; echo "$*" >> "$OUT/linger.txt"; }
: > "$OUT/linger.txt"; : > "$OUT/rows.txt"
adb shell svc power stayon true > /dev/null 2>&1
adb shell settings put system screen_off_timeout 1800000 > /dev/null 2>&1
adb shell settings put system font_scale 1.0 > /dev/null 2>&1
adb logcat -G 16M > /dev/null 2>&1
wake() { adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1; }
requests() { adb logcat -d -s RBSBTile:I 2>/dev/null | grep -c "TILE request"; }
dnow() { adb shell date +%s | tr -d '\r'; }

adb logcat -c
R=$(adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component "$SVC" 2>&1 | tr -d '\r')
IDX=$(echo "$R" | grep -oE 'Index=\[[0-9]+\]' | grep -oE '[0-9]+' | head -1)
[ -n "$IDX" ] || { note "add-tile FAILED: $R"; exit 1; }
show() { wake; adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index "$IDX" > /dev/null 2>&1; }
# Wear OS 6 dropped the Tile from its list during the first full run (run 49056415667, from about an hour
# in): showing it by its index then showed something else. Before each repeat (never during one), the
# Tile is shown and checked, and added again if it isn't there.
ensure_tile() {
  local t; for t in 1 2 3; do
    show; sleep 4; adb exec-out screencap -p > "$OUT/.check.png"
    read -r _ _ V < <(measure "$OUT/.check.png")
    [ "$V" = 1 ] && return 0
    local R; R=$(adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component "$SVC" 2>&1 | tr -d '\r')
    local NEW; NEW=$(echo "$R" | grep -oE 'Index=\[[0-9]+\]' | grep -oE '[0-9]+' | head -1)
    [ -n "$NEW" ] && IDX=$NEW
    note "the Tile was not on screen before a repeat; added again (index ${NEW:-?})"
    sleep 10
  done
  return 1
}

# Stores the linger scenario; the app stays alive 45 s afterwards, as after a real phone delivery.
# Sets AT to the stored time (ms), or to "notclear" / "failed"; PREP_PID to the background run. (Not
# called in $( ): a subshell would lose both.)
prepare_linger() {  # $1 = gap seconds
  local before; before=$(adb logcat -d -s RBSBTileSync:I 2>/dev/null | grep -c "PREPARED linger \|WINDOW NOT CLEAR")
  adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#prepare -e scenario linger \
    -e warnEndS "$WARN_END" -e gapS "$1" -e stayS 45 "$RUNNER" > "$OUT/prepare-last.txt" 2>&1 &
  PREP_PID=$!
  local i; for i in $(seq 1 60); do
    if [ "$(adb logcat -d -s RBSBTileSync:I 2>/dev/null | grep -c "PREPARED linger \|WINDOW NOT CLEAR")" -gt "$before" ]; then
      local last; last=$(adb logcat -d -s RBSBTileSync:I | tr -d '\r' | grep "PREPARED linger \|WINDOW NOT CLEAR" | tail -1)
      case "$last" in *"WINDOW NOT CLEAR"*) wait "$PREP_PID" 2>/dev/null; AT=notclear; return;; esac
      AT=$(echo "$last" | grep -oE "at=[0-9]+" | cut -d= -f2); return
    fi
    sleep 1
  done
  AT=failed
}

# Fractions of the Tile's own colours: orange warning pill (rows 60-82 %), amber "Updated" line (84-92 %),
# and the dark hour card or the warning pill (rows 60-82 %: the Tile is on screen).
measure() {
  python3 - "$1" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("RGB"); w, h = im.size
px = im.load()
def count(rgb, y0, y1, tol):
    n = 0
    for y in range(int(y0 * h), int(y1 * h), 2):
        for x in range(0, w, 2):
            p = px[x, y]
            if abs(p[0] - rgb[0]) <= tol and abs(p[1] - rgb[1]) <= tol and abs(p[2] - rgb[2]) <= tol: n += 1
    return n
o = count((0xF3, 0x9A, 0x2B), .60, .82, 40); m = count((0xE7, 0xA9, 0x3B), .84, .92, 40); c = count((0x1B, 0x1F, 0x27), .60, .82, 10)
print(o, m, 1 if (o >= 20 or c >= 200) else 0)
PY
}

one_rep() {  # $1 = kind (long/short), $2 = gap seconds, $3 = repeat number
  local kind=$1 gap=$2 k=$3
  # long repeats watch the second change for up to 15 minutes (the first full run saw it more than 5 minutes late)
  local AFTER=300; [ "$kind" = long ] && AFTER=900
  ensure_tile || { note "$kind $k: the Tile could not be put on screen; skipped"; return 1; }
  local N; N=$(requests)
  AT=""; PREP_PID=""; prepare_linger "$gap"
  case "$AT" in notclear) note "$kind $k: window not clear (another scheduled change); skipped"; return 2;; failed|"") note "$kind $k: prepare failed"; return 1;; esac
  show
  local i; for i in $(seq 1 120); do [ "$(requests)" -gt "$N" ] && break; sleep 1; done
  if [ "$(requests)" -le "$N" ]; then note "$kind $k: the Tile was not refreshed with the scenario (invalid)"; wait "$PREP_PID" 2>/dev/null; return 1; fi
  sleep 3; adb exec-out screencap -p > "$OUT/$kind-$k-0.png"
  local R0; R0=$(requests)
  local W_END=$(( AT / 1000 + WARN_END )) OLD_AT=$(( AT / 1000 + WARN_END + gap ))
  local GONE="" OLD="" HID=0 POLLS=0 T
  while :; do
    adb exec-out screencap -p > "$OUT/.poll.png"; T=$(dnow); POLLS=$((POLLS + 1))
    read -r O M V < <(measure "$OUT/.poll.png")
    [ "$V" = 1 ] || HID=$((HID + 1))
    if [ -z "$GONE" ] && [ "$V" = 1 ] && [ "$O" -lt 20 ]; then GONE=$T; cp "$OUT/.poll.png" "$OUT/$kind-$k-1-warning-gone.png"; fi
    if [ -n "$GONE" ] && [ -z "$OLD" ] && [ "$M" -gt 15 ]; then OLD=$T; cp "$OUT/.poll.png" "$OUT/$kind-$k-2-old.png"; break; fi
    [ "$T" -gt $(( OLD_AT + AFTER )) ] && break
    wake; sleep 4
  done
  wait "$PREP_PID" 2>/dev/null
  local REQ=$(( $(requests) - R0 ))
  local WD=${GONE:+$(( GONE - W_END ))}; local OD=${OLD:+$(( OLD - OLD_AT ))}
  local SAME=no; [ -n "$GONE" ] && [ "$GONE" = "$OLD" ] && SAME=yes
  local RES=PASS; { [ -z "$WD" ] || [ "$WD" -gt 90 ] || [ "$WD" -lt -10 ]; } && RES=FAIL
  local VALID=yes; { [ "$HID" -gt 0 ] || [ "$REQ" -gt 0 ]; } && VALID="no (Tile off screen in $HID of $POLLS photos, $REQ requests)"
  echo "$kind $k $gap ${WD:-none} ${OD:-none} $SAME $REQ $HID $RES" >> "$OUT/rows.txt"
  note "$kind $k (next change $gap s after the warning): warning gone ${WD:-never} s after its end; old data ${OD:-never} s after its time; same photo: $SAME; requests meanwhile: $REQ; valid: $VALID; 90 s: $RES"
  rm -f "$OUT/.poll.png"
}

# warm-up
N=$(requests)
adb shell am instrument -w -r -e class io.github.shanebl030glitch.rbsbweather.tile.TileDeviceTest#prepare -e scenario fresh_day "$RUNNER" > /dev/null 2>&1
show; for i in $(seq 1 48); do [ "$(requests)" -gt "$N" ] && break; show; sleep 5; done
note "warm-up: first Tile request after about $((i * 5)) s"

LONG_DONE=0; SHORT_DONE=0
LONG_NEED=$(( WARN_END + 1200 + 900 + 150 ))      # seconds of the hour a long repeat needs, start to finish
SHORT_NEED=$(( WARN_END + 60 + 300 + 150 ))
while [ $(( ($(date +%s) - T_START) / 60 )) -lt "$BUDGET_MIN" ]; do
  INHOUR=$(( $(dnow) % 3600 ))
  if [ "$LONG_DONE" -lt "$LONG_REPS" ] && [ $(( INHOUR + LONG_NEED )) -lt 3540 ] && [ "$INHOUR" -ge 30 ]; then
    one_rep long 1200 $((LONG_DONE + 1)); rc=$?
    [ $rc = 0 ] && LONG_DONE=$((LONG_DONE + 1))
    [ $rc = 2 ] && sleep 60
  elif [ $(( INHOUR + SHORT_NEED )) -lt 3540 ] && [ "$INHOUR" -ge 30 ]; then
    one_rep short 60 $((SHORT_DONE + 1)); rc=$?
    [ $rc = 0 ] && SHORT_DONE=$((SHORT_DONE + 1))
    [ $rc = 2 ] && sleep 30
  else
    sleep 20      # wait for room in the hour
  fi
  [ "$LONG_DONE" -ge "$LONG_REPS" ] && [ "$SHORT_DONE" -ge 40 ] && break
done

python3 - "$OUT/rows.txt" "$LABEL" <<'PY'
import sys
rows = [l.split() for l in open(sys.argv[1]) if l.strip()]
lab = sys.argv[2]
for kind, gap in (("long", "1200"), ("short", "60")):
    r = [x for x in rows if x[0] == kind]
    valid = [x for x in r if x[6] == "0" and x[7] == "0"]
    wd = [int(x[3]) for x in valid if x[3] != "none"]
    never = sum(1 for x in valid if x[3] == "none")
    same = sum(1 for x in valid if x[5] == "yes")
    over = sum(1 for x in valid if x[8] == "FAIL")
    s = f"{len(valid)} valid of {len(r)}"
    if wd: s += f"; warning gone after its end: median {sorted(wd)[len(wd)//2]} s, longest {max(wd)} s; all: {sorted(wd)}"
    s += f"; never gone {never}; caught up only at the next change (same photo) {same}; over 90 s {over}"
    print(f"LINGER SUMMARY {lab} | {kind} (next change {gap} s after the warning): {s}")
PY
