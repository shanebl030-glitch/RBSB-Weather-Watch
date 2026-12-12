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
adb logcat -c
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
# framestats keeps only the last ~120 frames, so it's read every second during the scrolling (0.1.6-dev)
( for _ in $(seq 1 24); do adb shell dumpsys gfxinfo $PKG framestats; sleep 1; done | tr -d '\r' > "$OUT/framestats-scroll.txt" ) &
# TRACE=1 (0.1.6-dev Stage 2h): a Perfetto trace of this scrolling, summarised in the log
if [ "${TRACE:-0}" = 1 ]; then
  printf '%s\n' 'buffers { size_kb: 65536 fill_policy: RING_BUFFER }' \
    'data_sources { config { name: "linux.ftrace" ftrace_config { ftrace_events: "sched/sched_switch"' \
    '  atrace_categories: "gfx" atrace_categories: "view" atrace_categories: "input" atrace_categories: "dalvik"' \
    "  atrace_apps: \"$PKG\" buffer_size_kb: 8192 drain_period_ms: 1000 } } }" \
    'data_sources { config { name: "linux.process_stats" process_stats_config { scan_all_processes_on_start: true } } }' \
    'duration_ms: 26000' > "$OUT/trace-config.txt"
  adb shell rm -f /data/misc/perfetto-traces/scroll.pftrace
  ( adb shell perfetto --txt -c - -o /data/misc/perfetto-traces/scroll.pftrace < "$OUT/trace-config.txt" > "$OUT/perfetto.txt" 2>&1 ) &
  TRACEJOB=$!; sleep 2
fi
for _ in $(seq 1 8); do swipe_up; sleep 0.4; done
for _ in $(seq 1 8); do swipe_down; sleep 0.4; done
for _ in $(seq 1 20); do rot -1; done; sleep 0.5
for _ in $(seq 1 20); do rot 1; done
sleep 2; wait
p scroll.cpu "$(cat "$OUT/cpu-scroll.txt")%"
if [ "${TRACE:-0}" = 1 ]; then
  wait "$TRACEJOB" 2>/dev/null
  adb pull /data/misc/perfetto-traces/scroll.pftrace "$OUT/scroll.pftrace" > /dev/null 2>&1 \
    && python3 "$(dirname "$0")/trace-summary.py" "$OUT/scroll.pftrace" "$PKG" "$LABEL" \
    || p trace.error "no trace ($(tail -c 300 "$OUT/perfetto.txt" | tr '\n' ' '))"
fi
gfx scroll
# The app's own main-thread time per frame (0.1.6-dev): from gfxinfo framestats, input handling to
# handing the frame to the RenderThread. This leaves out the emulator's slow software drawing, so it
# shows the work Stage 2c/2d move off the main thread or avoid. Also the bezel glides (debug logs).
adb logcat -d -s RBSBInput:I | tr -d '\r' > "$OUT/input-scroll.log"
python3 - "$OUT" "$LABEL" <<'PY'
import sys, os
out, label = sys.argv[1], sys.argv[2]
frames, hdr = {}, None
for l in open(os.path.join(out, "framestats-scroll.txt")):
    l = l.strip().rstrip(",")
    if l.startswith("Flags,"): hdr = l.split(","); continue
    if l.startswith("---"): continue
    if hdr and l and l[0].isdigit():
        d = dict(zip(hdr, l.split(",")))
        try:
            if int(d["Flags"]) != 0: continue
            ui = (int(d["SyncQueued"]) - int(d["HandleInputStart"])) / 1e6
            if 0 <= ui < 5000: frames[d["IntendedVsync"]] = ui        # each frame once (read every second)
        except (KeyError, ValueError): pass
rows = list(frames.values())
def pct(a, q): a = sorted(a); return a[min(len(a) - 1, int(len(a) * q))] if a else float("nan")
if rows:
    print(f"PERF {label} scroll.ui_thread_ms frames={len(rows)} p50={pct(rows,.5):.1f} p90={pct(rows,.9):.1f} p99={pct(rows,.99):.1f} max={max(rows):.1f} over16={sum(r > 16 for r in rows)} over33={sum(r > 33 for r in rows)}")
else:
    print(f"PERF {label} scroll.ui_thread_ms ?")
import re
g = [l for l in open(os.path.join(out, "input-scroll.log")) if "ROTARY scrolled" in l]
ms = [int(m.group(1)) for m in (re.search(r" ms=(\d+)", l) for l in g) if m]
al = [int(m.group(1)) for m in (re.search(r"afterLastMs=(\d+)", l) for l in g) if m]
if ms: print(f"PERF {label} bezel.glides n={len(ms)} total_ms_p50={pct(ms,.5)} total_ms_max={max(ms)}" + (f" after_last_p50={pct(al,.5)} after_last_max={max(al)}" if al else ""))
PY

# 2a. touch on its own (0.1.7-dev, A39: touch scrolling must not regress): 8 swipes up and 8 down
# from the top, with framestats read every second; the app's main-thread time per frame, frames
# drawn, janky frames, and how often the first screen was recomposed (debug and perfcheck logs).
for _ in 1 2 3; do swipe_down; done; sleep 3
adb logcat -c; adb shell dumpsys gfxinfo $PKG reset > /dev/null
( for _ in $(seq 1 14); do adb shell dumpsys gfxinfo $PKG framestats; sleep 1; done | tr -d '\r' > "$OUT/framestats-touch.txt" ) &
for _ in $(seq 1 8); do swipe_up; sleep 0.4; done
for _ in $(seq 1 8); do swipe_down; sleep 0.4; done
sleep 2; wait
gfx touch
adb logcat -d -s RBSBInput:I | tr -d '\r' > "$OUT/input-touch.log"
python3 - "$OUT" "$LABEL" <<'PY'
import sys, os
out, label = sys.argv[1], sys.argv[2]
frames, hdr = {}, None
for l in open(os.path.join(out, "framestats-touch.txt")):
    l = l.strip().rstrip(",")
    if l.startswith("Flags,"): hdr = l.split(","); continue
    if hdr and l and l[0].isdigit():
        d = dict(zip(hdr, l.split(",")))
        try:
            if int(d["Flags"]) != 0: continue
            ui = (int(d["SyncQueued"]) - int(d["HandleInputStart"])) / 1e6
            if 0 <= ui < 5000: frames[d["IntendedVsync"]] = ui
        except (KeyError, ValueError): pass
rows = list(frames.values())
def pct(a, q): a = sorted(a); return a[min(len(a) - 1, int(len(a) * q))] if a else float("nan")
comp = sum("COMPOSE home" in l for l in open(os.path.join(out, "input-touch.log")))
# 0.1.7-dev: the three slowest frames of the touch phase, by stage (ms), and when (s from the first)
full, hdr = {}, None
for l in open(os.path.join(out, "framestats-touch.txt")):
    l = l.strip().rstrip(",")
    if l.startswith("Flags,"): hdr = l.split(","); continue
    if hdr and l and l[0].isdigit():
        d = dict(zip(hdr, l.split(",")))
        try:
            if int(d["Flags"]) == 0: full[d["IntendedVsync"]] = {k: int(v) for k, v in d.items() if v.lstrip("-").isdigit()}
        except (KeyError, ValueError): pass
if full:
    t0 = min(int(k) for k in full)
    def st(r, a, b): return (r[b] - r[a]) / 1e6 if r.get(a, 0) > 0 and r.get(b, 0) > 0 else -1
    worst = sorted(full.values(), key=lambda r: st(r, "HandleInputStart", "SyncQueued"), reverse=True)[:3]
    for r in worst:
        print(f"PERF {label} touch.slow_frame at={(r['IntendedVsync'] - t0) / 1e9:.1f}s ui={st(r,'HandleInputStart','SyncQueued'):.1f} "
              f"start_delay={st(r,'IntendedVsync','HandleInputStart'):.1f} input={st(r,'HandleInputStart','AnimationStart'):.1f} "
              f"animation={st(r,'AnimationStart','PerformTraversalsStart'):.1f} layout={st(r,'PerformTraversalsStart','DrawStart'):.1f} draw={st(r,'DrawStart','SyncQueued'):.1f}")
print(f"PERF {label} touch.ui_thread_ms frames={len(rows)} p50={pct(rows,.5):.1f} p90={pct(rows,.9):.1f} p99={pct(rows,.99):.1f} max={max(rows) if rows else float('nan'):.1f} over16={sum(r > 16 for r in rows)} over33={sum(r > 33 for r in rows)} home_recompositions={comp}")
PY

# 2b. bezel clicks on their own (0.1.6-dev, A38 condition 4): 10 slow clicks each way, 1.2 s apart,
# then 10 fast clicks each way; per click the glide's total time and the time after the last click
# (debug logs). Delivered (window) and received (compose/activity) are counted too. Then the same on
# the Hours screen (0.1.6 handles the bezel there with the same glide; 0.1.5 used Wear's handler,
# which logs no glides).
bezel_phase() {   # name, then the shell commands that turn the bezel
  local name="$1"; shift
  adb logcat -c; adb shell dumpsys gfxinfo $PKG reset > /dev/null; rm -f "$OUT/stop-$name"
  # 0.1.7-dev: the app's main-thread time per frame during the phase (framestats every second)
  ( while [ ! -f "$OUT/stop-$name" ]; do adb shell dumpsys gfxinfo $PKG framestats; sleep 1; done | tr -d '\r' > "$OUT/framestats-$name.txt" ) &
  local FS=$!
  "$@"; sleep 2; touch "$OUT/stop-$name"; wait $FS 2>/dev/null
  adb logcat -d -v epoch -s RBSBInput:I | tr -d '\r' > "$OUT/input-$name.log"
  python3 - "$OUT/input-$name.log" "$LABEL" "$name" "$OUT/framestats-$name.txt" <<'PY'
import sys, re
f, label, name, fsf = sys.argv[1:5]
L = open(f).read().splitlines()
frames, hdr = {}, None
for l in open(fsf):
    l = l.strip().rstrip(",")
    if l.startswith("Flags,"): hdr = l.split(","); continue
    if hdr and l and l[0].isdigit():
        d = dict(zip(hdr, l.split(",")))
        try:
            if int(d["Flags"]) != 0: continue
            ui = (int(d["SyncQueued"]) - int(d["HandleInputStart"])) / 1e6
            if 0 <= ui < 5000: frames[d["IntendedVsync"]] = ui
        except (KeyError, ValueError): pass
ui = list(frames.values())
wt = [float(l.split()[0]) for l in L if "ROTARY window" in l and re.match(r"^\s*\d+\.\d+", l)]
gaps = [(b - a) * 1000 for a, b in zip(wt, wt[1:])]
win = sum("ROTARY window" in l for l in L); rec = sum(("ROTARY compose" in l) or ("ROTARY activity" in l) for l in L)
g = [l for l in L if "ROTARY scrolled" in l]
num = lambda k: [float(m.group(1)) for m in (re.search(k + r"=(-?[0-9.E]+)", l) for l in g) if m]
ms, al, asked, moved = num(" ms"), num("afterLastMs"), num("asked"), num("moved")
bd = sum("ROTARY boundary" in l for l in L)
fr = num("frames")
# 0.1.7-dev: frames drawn per second while the list glides (0.1.6 logs: frames over the whole glide;
# 0.1.7 logs the moving time as ms and any hold after it separately), the distance per frame, and how
# many scroll sessions and first-screen recompositions each notch caused.
fps = (sum(fr) / (sum(ms) / 1000)) if ms and sum(ms) > 0 else float("nan")
pxf = (sum(abs(x) for x in moved) / sum(fr)) if fr and sum(fr) > 0 else float("nan")
comp = sum("COMPOSE home" in l for l in L) + sum("COMPOSE list" in l for l in L)
steps = [abs(float(m.group(1))) for m in (re.search(r"ROTARY frame .*moved=(-?[0-9.E]+)", l) for l in L) if m]
def pct(a, q): a = sorted(a); return a[min(len(a) - 1, int(len(a) * q))] if a else float("nan")
print(f"PERF {label} bezel.{name} delivered={win} received={rec} glides={len(g)} asked={sum(abs(x) for x in asked):.0f}px moved={sum(abs(x) for x in moved):.0f}px boundary={bd}"
      + (f" total_ms_p50={pct(ms,.5):.0f} total_ms_max={max(ms):.0f}" if ms else "")
      + (f" after_last_p50={pct(al,.5):.0f} after_last_p95={pct(al,.95):.0f} after_last_max={max(al):.0f}" if al else "")
      + f" glide_fps={fps:.1f} px_per_frame={pxf:.0f} sessions_per_notch={len(g) / max(rec, 1):.2f} recompositions_per_notch={comp / max(rec, 1):.2f}"
      + (f" frame_px_p95={pct(steps,.95):.0f} frame_px_max={max(steps):.0f}" if steps else "")
      + (f" notch_gap_ms_p50={pct(gaps,.5):.0f}" if gaps else "")
      + (f" ui_ms_p50={pct(ui,.5):.1f} ui_ms_p90={pct(ui,.9):.1f} ui_ms_max={max(ui):.1f} ui_over16={sum(x > 16 for x in ui)}" if ui else ""))
PY
}
slow() { for _ in $(seq 1 10); do rot "$1"; sleep 1.2; done; }
steady() { for _ in $(seq 1 12); do rot "$1"; sleep 0.25; done; }   # about Shane's steady turning (0.1.7-dev; gaps measured below)
fast() { for _ in $(seq 1 10); do rot "$1"; sleep 0.08; done; }
for _ in 1 2 3; do swipe_down; done; sleep 2
bezel_phase home-slow eval 'slow -1; slow 1'
bezel_phase home-steady eval 'steady -1; sleep 1.5; steady 1'
bezel_phase home-fast eval 'fast -1; sleep 1.5; fast 1'
adb logcat -c
adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $PKG/io.github.shanebl030glitch.rbsbweather.MainActivity --es route hours > /dev/null; sleep 6
p bezel.hours-screen "$(adb logcat -d -s RBSBInput:I | grep -c 'SCREEN hours') (times the Hours screen was opened; 0 means the Hours phases ran on another screen)"
bezel_phase hours-slow eval 'slow -1; slow 1'
bezel_phase hours-steady eval 'steady -1; sleep 1.5; steady 1'
bezel_phase hours-fast eval 'fast -1; sleep 1.5; fast 1'

# 3. memory
MI=$(adb shell dumpsys meminfo $PKG | tr -d '\r')
p memory.pss "$(echo "$MI" | grep -m1 -E '^ *TOTAL' | awk '{print $2}') KB"
# 0.1.8-dev: where the memory is (the App Summary: Java heap, native heap, code, graphics...), to
# explain a difference between builds rather than guess
p memory.summary "$(echo "$MI" | sed -n '/App Summary/,/TOTAL/p' | grep -E 'Java Heap|Native Heap|Code|Stack|Graphics|Private Other|System' | sed -E 's/ +/ /g; s/^ //' | tr '\n' ';')"
adb shell pidof $PKG > /dev/null && p crash none || p crash "the app stopped"
