#!/usr/bin/env bash
# The animated sky left alone on the first screen (W3 freeze investigation, 6 Dec 2026).
# Usage: sky-idle.sh APK LABEL OUTDIR [SECONDS]
# With the app's sample weather and nobody touching the watch, measures over SECONDS (default 120):
#  - frames drawn, janky frames, frame-time percentiles and causes (gfxinfo);
#  - the sky's own 10-second windows from logcat (RBSBSky): fps, worst frame work, quality changes;
#  - stalls: frames arriving over 100 ms late (0.1.5-dev and later log these with their context);
#  - average CPU; then the screen is turned off and on again and the sky must animate again.
# Prints "SKY <label> <name> <value>" lines. Emulator graphics are software (SwiftShader): compare
# runs with each other, not with a real watch. Created By Shane BlackbuRn
set -u
APK="$1"; LABEL="$2"; OUT="$3"; SECS="${4:-120}"; mkdir -p "$OUT"
PKG=io.github.shanebl030glitch.rbsbweather.dev
p() { echo "SKY $LABEL $1 $2"; }
adb uninstall $PKG > /dev/null 2>&1
adb install -r "$APK" > /dev/null
adb shell svc power stayon true; adb shell input keyevent KEYCODE_WAKEUP
# SKY_SAMPLE (optional, 0.1.6-dev): open with this sample weather, e.g. rain-night-warnings
EXTRA=(); [ -n "${SKY_SAMPLE:-}" ] && EXTRA=(--es sample "$SKY_SAMPLE")
adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $PKG/io.github.shanebl030glitch.rbsbweather.MainActivity "${EXTRA[@]}" > /dev/null
sleep 20
PID=$(adb shell pidof $PKG | tr -d '\r'); [ -n "$PID" ] || { p error "not running"; exit 1; }
adb logcat -c; adb shell dumpsys gfxinfo $PKG reset > /dev/null
# Wake-ups (0.1.6-dev, Stage 2b evidence): voluntary context switches of every app thread over the
# window, i.e. how often the app's threads went to sleep and were woken. Debug builds (run-as).
ctx() { adb shell run-as $PKG sh -c "'for t in /proc/$PID/task/*; do n=\$(cat \$t/comm 2>/dev/null); v=\$(sed -n \"s/^voluntary_ctxt_switches:[^0-9]*//p\" \$t/status 2>/dev/null); echo \"\${n// /_} \$v\"; done'" 2>/dev/null | tr -d '\r'; }
ctx > "$OUT/ctx-start.txt"
# drawing time per frame (0.1.6-dev Stage 2f): framestats keeps ~120 frames, so it's read every second
( for _ in $(seq 1 "$SECS"); do adb shell dumpsys gfxinfo $PKG framestats; sleep 1; done | tr -d '\r' > "$OUT/framestats.txt" ) &
FSPID=$!
adb shell top -b -d 2 -n $((SECS / 2)) -p "$PID" | tr -d '\r' | awk -v pid="$PID" '$1==pid {s+=$9; n++} END {if (n) printf "%.1f", s/n; else print "?"}' > "$OUT/cpu.txt"
ctx > "$OUT/ctx-end.txt"
kill $FSPID 2>/dev/null; wait $FSPID 2>/dev/null
adb shell dumpsys gfxinfo $PKG | tr -d '\r' > "$OUT/gfx.txt"
adb logcat -d -s RBSBSky:* | tr -d '\r' > "$OUT/sky.log"
adb logcat -d -s RBSBInput:I | tr -d '\r' > "$OUT/input.log"
g() { grep -m1 "$1" "$OUT/gfx.txt" | grep -oE "$2" | tail -1; }
p cpu "$(cat "$OUT/cpu.txt")%"
p frames "$(g 'Total frames rendered' '[0-9]+$')"
p janky "$(grep -m1 'Janky frames:' "$OUT/gfx.txt" | sed -E 's/.*Janky frames: ([0-9]+) \(([0-9.]+)%\).*/\1 (\2%)/')"
p frametime "p50=$(g '50th percentile' '[0-9]+ms') p90=$(g '90th percentile' '[0-9]+ms') p99=$(g '99th percentile' '[0-9]+ms')"
why=""; for k in "Missed Vsync" "Slow UI thread" "Slow bitmap uploads" "Slow issue draw commands" "Frame deadline missed"; do
  why="$why ${k// /_}=$(grep -m1 "Number $k:" "$OUT/gfx.txt" | grep -oE '[0-9]+$')"; done
p causes "${why# }"
# windows: startedAt,seconds,frames,fps,p50,p90,max,slowShare,quality,powerSave,decision,next
grep "SKY FRAME WINDOW" "$OUT/sky.log" | sed 's/.*SKY FRAME WINDOW //' > "$OUT/windows.csv"
p windows "$(wc -l < "$OUT/windows.csv")"
p window_fps "$(awk -F, '{printf "%s ", $4}' "$OUT/windows.csv")"
p window_maxwork_ms "$(awk -F, '{printf "%s ", $7}' "$OUT/windows.csv")"
p quality_changes "$(awk -F, '$11 ~ /step/ {n++} END {print n+0}' "$OUT/windows.csv")"
p stalls "$(grep -c 'SKY STALL' "$OUT/sky.log")"
# main thread, RenderThread and drawing (GPU) time per frame, each frame once
python3 - "$OUT/framestats.txt" "$LABEL" <<'PY'
import sys
f, label = sys.argv[1], sys.argv[2]
fr, hdr = {}, None
for l in open(f):
    l = l.strip().rstrip(",")
    if l.startswith("Flags,"): hdr = l.split(","); continue
    if l.startswith("---") or not hdr or not l or not l[0].isdigit(): continue
    d = dict(zip(hdr, l.split(",")))
    try:
        if int(d["Flags"]) != 0: continue
        ui = (int(d["SyncQueued"]) - int(d["HandleInputStart"])) / 1e6
        rt = (int(d["FrameCompleted"]) - int(d["SyncStart"])) / 1e6
        gpu = (int(d.get("GpuCompleted", 0)) - int(d["IssueDrawCommandsStart"])) / 1e6 if int(d.get("GpuCompleted", 0)) > 0 else None
        fr[d["IntendedVsync"]] = (ui, rt, gpu)
    except (KeyError, ValueError): pass
def pct(a, q): a = sorted(a); return a[min(len(a) - 1, int(len(a) * q))] if a else float("nan")
if not fr: print(f"SKY {label} frame_ms ?"); sys.exit()
for i, name in ((0, "ui_thread_ms"), (1, "render_thread_ms"), (2, "gpu_ms")):
    v = [x[i] for x in fr.values() if x[i] is not None and 0 <= x[i] < 5000]
    if v: print(f"SKY {label} {name} frames={len(v)} p50={pct(v,.5):.1f} p90={pct(v,.9):.1f} p99={pct(v,.99):.1f} max={max(v):.1f}")
PY
# 0.1.6-dev and later (debug): first-screen recompositions and background content builds in the window
p home_recompositions "$(grep -c 'COMPOSE home' "$OUT/input.log")"
p home_builds "$(grep -c 'BUILD home' "$OUT/input.log") (main thread: $(grep 'BUILD home' "$OUT/input.log" | grep -c 'thread=main'))"
# wake-ups per second, all threads, and the five busiest thread names (by name, summed)
python3 - "$OUT" "$SECS" "$LABEL" <<'PY'
import sys, os, collections
out, secs, label = sys.argv[1], float(sys.argv[2]), sys.argv[3]
def rd(n):
    d = collections.Counter()
    try:
        for l in open(os.path.join(out, n)):
            p = l.split()
            if len(p) == 2 and p[1].isdigit(): d[p[0]] += int(p[1])
    except OSError: pass
    return d
a, b = rd("ctx-start.txt"), rd("ctx-end.txt")
if not a or not b: print(f"SKY {label} wakeups_per_s ?"); sys.exit()
diff = {k: b[k] - a.get(k, 0) for k in b}
print(f"SKY {label} wakeups_per_s {sum(max(0, v) for v in diff.values()) / secs:.1f}")
top = sorted(diff.items(), key=lambda kv: -kv[1])[:5]
print(f"SKY {label} wakeups_top " + " ".join(f"{k}={v / secs:.1f}/s" for k, v in top))
PY
grep 'SKY STALL' "$OUT/sky.log" | head -5 | sed 's/.*SKY STALL/  stall:/'
# wake: screen off 8 s, on again; the sky must draw again (new windows with frames)
adb logcat -c; adb shell input keyevent KEYCODE_SLEEP; sleep 8; adb shell input keyevent KEYCODE_WAKEUP; sleep 1
adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $PKG/io.github.shanebl030glitch.rbsbweather.MainActivity > /dev/null; sleep 25
adb logcat -d -s RBSBSky:* | tr -d '\r' | grep "SKY FRAME WINDOW" | sed 's/.*SKY FRAME WINDOW //' > "$OUT/wake.csv"
p wake_windows "$(wc -l < "$OUT/wake.csv")"
p wake_fps "$(awk -F, '{printf "%s ", $4}' "$OUT/wake.csv")"
p pss_kb "$(adb shell dumpsys meminfo $PKG | tr -d '\r' | grep -m1 'TOTAL PSS:' | grep -oE 'TOTAL PSS: *[0-9]+' | grep -oE '[0-9]+')"
