#!/usr/bin/env python3
"""Reads a Perfetto trace from rbsb-watch-perf and prints where the app's time goes while scrolling:
frame lengths, the app's main thread (running, or waiting for a CPU), its biggest trace sections,
garbage collections, CPU frequencies, and SurfaceFlinger's jank reasons.
Usage: analyse-trace.py TRACE PACKAGE  (needs: pip install perfetto). Created By Shane BlackbuRn"""
import sys
from perfetto.trace_processor import TraceProcessor

trace, pkg = sys.argv[1], sys.argv[2]
tp = TraceProcessor(trace=trace)
def q(s):
    try:
        return list(tp.query(s))
    except Exception as e:
        print(f"  (query not available on this trace: {str(e).splitlines()[0][:80]})")
        return []

def section(t): print(f"\n== {t}")

upid = q(f"select upid from process where name like '{pkg}%' order by upid limit 1")
if not upid: print("the app's process isn't in the trace"); sys.exit(0)
upid = upid[0].upid
main = q(f"select utid from thread where upid = {upid} and is_main_thread = 1 limit 1") or q(f"select utid from thread where upid = {upid} and tid = (select pid from process where upid = {upid})")
utid = main[0].utid if main else None

section("Frames (Choreographer#doFrame on the main thread)")
rows = q(f"""select s.dur from slice s join thread_track tt on s.track_id = tt.id
             where tt.utid = {utid} and s.name like 'Choreographer#doFrame%' order by s.ts""")
d = sorted(r.dur / 1e6 for r in rows)
if d:
    p = lambda f: d[min(len(d) - 1, int(f * len(d)))]
    print(f"{len(d)} frames; median {p(.5):.1f} ms, p90 {p(.9):.1f}, p99 {p(.99):.1f}, max {d[-1]:.1f}; over 16.7 ms: {sum(x > 16.7 for x in d)}")

section("Main thread during the trace: running vs waiting for a CPU (Runnable) vs sleeping")
for r in q(f"select state, sum(dur)/1e6 as ms from thread_state where utid = {utid} group by state order by ms desc"):
    print(f"  {r.state:<4} {r.ms:9.1f} ms")

section("Biggest trace sections on the main thread (total time)")
for r in q(f"""select s.name, count(*) as n, sum(s.dur)/1e6 as total, max(s.dur)/1e6 as longest
               from slice s join thread_track tt on s.track_id = tt.id where tt.utid = {utid}
               group by s.name order by total desc limit 25"""):
    print(f"  {r.total:8.1f} ms  x{r.n:<5} longest {r.longest:6.1f}  {r.name[:90]}")

section("RenderThread: biggest sections")
for r in q(f"""select s.name, count(*) as n, sum(s.dur)/1e6 as total, max(s.dur)/1e6 as longest
               from slice s join thread_track tt on s.track_id = tt.id join thread t using(utid)
               where t.upid = {upid} and t.name = 'RenderThread' group by s.name order by total desc limit 12"""):
    print(f"  {r.total:8.1f} ms  x{r.n:<5} longest {r.longest:6.1f}  {r.name[:90]}")

section("Garbage collection in the app")
for r in q(f"""select s.name, count(*) as n, sum(s.dur)/1e6 as total, max(s.dur)/1e6 as longest
               from slice s join thread_track tt on s.track_id = tt.id join thread t using(utid)
               where t.upid = {upid} and (s.name like '%GC%' or s.name like '%garbage%') group by s.name order by total desc limit 8"""):
    print(f"  {r.total:8.1f} ms  x{r.n:<5} longest {r.longest:6.1f}  {r.name[:80]}")

section("CPU frequency (MHz) per CPU: time-weighted average and max")
for r in q("""select t.cpu as cpu, avg(c.value)/1000 as avg_mhz, max(c.value)/1000 as max_mhz from counter c
              join cpu_counter_track t on c.track_id = t.id where t.name = 'cpufreq' group by t.cpu"""):
    print(f"  cpu{r.cpu}: avg {r.avg_mhz:.0f}, max {r.max_mhz:.0f}")

section("SurfaceFlinger frame timeline: the app's frames by jank type")
try:
    for r in q(f"""select jank_type, count(*) as n from actual_frame_timeline_slice where upid = {upid}
                   group by jank_type order by n desc"""):
        print(f"  {r.n:6}  {r.jank_type}")
except Exception as e:
    print(f"  not available ({e.__class__.__name__})")
print("\nCreated By Shane BlackbuRn")
