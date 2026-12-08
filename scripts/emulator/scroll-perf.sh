#!/usr/bin/env bash
# Scrolling performance of the first screen on a watch emulator (performance work, 5 Dec 2026).
# Usage: scroll-perf.sh APK LABEL OUTDIR
# Measures, with the app's built-in sample weather:
#  - idle: frames drawn and CPU in 10 s resting on Hourly/Daily (animated icons on screen);
#  - scrolling: 16 fast swipes and 40 bezel steps: frames, janky frames, frame-time percentiles, CPU;
#  - memory (PSS) at the end.
# Prints "PERF <label> <name> <value>" lines. Emulator graphics are software (SwiftShader), so the
# numbers are slower than a real watch: compare runs with each other, not with the watch.
# Created By Shane BlackbuRn
set -u
APK="$1"; LABEL="$2"; OUT="$3"; mkdir -p "$OUT"
PKG=io.github.shanebl030glitch.rbsbweather.dev
W=$(adb shell wm size | tr -d '\r' | grep -oE '[0-9]+x[0-9]+' | tail -1 | cut -dx -f1); W=${W:-432}
p() { echo "PERF $LABEL $1 $2"; }
adb uninstall $PKG > /dev/null 2>&1
adb install -r "$APK" > /dev/null
adb shell settings put global window_animation_scale 1; adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $PKG/io.github.shanebl030glitch.rbsbweather.MainActivity > /dev/null
sleep 15
PID=$(adb shell pidof $PKG | tr -d '\r')
[ -n "$PID" ] || { p error "not running"; exit 1; }
swipe_up()   { adb shell input swipe $((W/2)) $((W*3/4)) $((W/2)) $((W/5)) 120; }
swipe_down() { adb shell input swipe $((W/2)) $((W/5)) $((W/2)) $((W*3/4)) 120; }
rot() { adb shell input rotaryencoder scroll --axis SCROLL,"$1" > /dev/null 2>&1 || adb shell input rotaryencoder scroll "$1" > /dev/null 2>&1; }
cpu() {   # average %CPU of the app over N one-second samples
  adb shell top -b -d 1 -n "$1" -p "$PID" | tr -d '\r' | awk -v pid="$PID" '$1==pid {s+=$9; n++} END {if (n) printf "%.1f", s/n; else print "?"}'
}
gfx() {   # key lines of gfxinfo since the last reset
  adb shell dumpsys gfxinfo $PKG | tr -d '\r' > "$OUT/gfx-$1.txt"
  local total jank p50 p90 p95 p99
  total=$(grep -m1 "Total frames rendered" "$OUT/gfx-$1.txt" | grep -oE '[0-9]+$')
  jank=$(grep -m1 "Janky frames:" "$OUT/gfx-$1.txt" | sed -E 's/.*Janky frames: ([0-9]+) \(([0-9.]+)%\).*/\1 (\2%)/')
  p50=$(grep -m1 "50th percentile" "$OUT/gfx-$1.txt" | grep -oE '[0-9]+ms'); p90=$(grep -m1 "90th percentile" "$OUT/gfx-$1.txt" | grep -oE '[0-9]+ms')
  p95=$(grep -m1 "95th percentile" "$OUT/gfx-$1.txt" | grep -oE '[0-9]+ms'); p99=$(grep -m1 "99th percentile" "$OUT/gfx-$1.txt" | grep -oE '[0-9]+ms')
  p "$1.frames" "${total:-?}"; p "$1.janky" "${jank:-?}"; p "$1.frametime" "p50=${p50:-?} p90=${p90:-?} p95=${p95:-?} p99=${p99:-?}"
  # where the slow frames come from: the app's own work (UI thread: composition, layout) or drawing
  local why=""
  for k in "Missed Vsync" "High input latency" "Slow UI thread" "Slow bitmap uploads" "Slow issue draw commands" "Frame deadline missed"; do
    why="$why ${k// /_}=$(grep -m1 "Number $k:" "$OUT/gfx-$1.txt" | grep -oE '[0-9]+$')"
  done
  p "$1.causes" "${why# }"
  p "$1.gpu" "$(grep -m1 -E '^ *GPU (50th|HISTOGRAM)|50th gpu percentile' "$OUT/gfx-$1.txt" | sed 's/^ *//' | cut -c1-60)"
}

# 1. idle on Hourly/Daily (the sky is off screen, the icons are showing)
swipe_up; sleep 1; swipe_up; sleep 3
adb shell dumpsys gfxinfo $PKG reset > /dev/null
p idle.cpu "$(cpu 10)%"
gfx idle

# 2. scrolling: back to the top, then swipes and bezel steps
for _ in 1 2 3; do swipe_down; done; sleep 3
adb shell dumpsys gfxinfo $PKG reset > /dev/null
( adb shell top -b -d 1 -n 20 -p "$PID" | tr -d '\r' | awk -v pid="$PID" '$1==pid {s+=$9; n++} END {if (n) printf "%.1f", s/n}' > "$OUT/cpu-scroll.txt" ) &
for _ in $(seq 1 8); do swipe_up; sleep 0.4; done
for _ in $(seq 1 8); do swipe_down; sleep 0.4; done
for _ in $(seq 1 20); do rot -1; done; sleep 0.5
for _ in $(seq 1 20); do rot 1; done
sleep 2; wait
p scroll.cpu "$(cat "$OUT/cpu-scroll.txt")%"
gfx scroll

# 3. memory
p memory.pss "$(adb shell dumpsys meminfo $PKG | tr -d '\r' | grep -m1 -E '^ *TOTAL' | awk '{print $2}') KB"
adb shell pidof $PKG > /dev/null && p crash none || p crash "the app stopped"
