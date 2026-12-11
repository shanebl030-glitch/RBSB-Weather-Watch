#!/usr/bin/env python3
# Summary of a Perfetto trace of the watch app while scrolling (0.1.6-dev Stage 2h), printed as
# "PERF <label> trace.<name> ..." lines: the app's main-thread frames (Choreographer#doFrame) and the
# app's own named sections (Home.*, Row.*, Build.*, Sky.*, Rotary.*) and Compose's, by total time.
# Usage: trace-summary.py TRACE PACKAGE LABEL. Needs `pip install perfetto`. Created By Shane BlackbuRn
import sys
import os
from perfetto.trace_processor import TraceProcessor, TraceProcessorConfig
trace, pkg, label = sys.argv[1:4]
# TP_BIN: a trace_processor_shell already on disk (otherwise the package downloads one)
tp = TraceProcessor(trace=trace, config=TraceProcessorConfig(bin_path=os.environ["TP_BIN"])) if os.environ.get("TP_BIN") else TraceProcessor(trace=trace)
def q(sql): return list(tp.query(sql))
main = q(f"""select utid from thread join process using(upid) where process.name like '{pkg}%' and thread.is_main_thread = 1""")
if not main:
    main = q(f"""select utid from thread join process using(upid) where process.name like '{pkg}%' and thread.tid = process.pid""")
if not main: print(f"PERF {label} trace.error no main thread for {pkg}"); sys.exit()
utid = main[0].utid
frames = [r.dur / 1e6 for r in q(f"""select s.dur from slice s join thread_track t on s.track_id = t.id
    where t.utid = {utid} and s.name like 'Choreographer#doFrame%' and s.depth = 0""")]
def pct(a, p): a = sorted(a); return a[min(len(a) - 1, int(len(a) * p))] if a else float('nan')
if frames:
    print(f"PERF {label} trace.main_frames n={len(frames)} p50={pct(frames,.5):.1f} p90={pct(frames,.9):.1f} p99={pct(frames,.99):.1f} "
          f"max={max(frames):.1f} over16={sum(f > 16 for f in frames)} over33={sum(f > 33 for f in frames)} total={sum(frames):.0f}ms")
rows = q(f"""select s.name as name, count(*) as n, sum(s.dur) as total, max(s.dur) as mx from slice s join thread_track t on s.track_id = t.id
    where t.utid = {utid} and (s.name glob 'Home.*' or s.name glob 'Row.*' or s.name glob 'Build.*' or s.name glob 'Sky.*' or s.name glob 'Rotary.*'
      or s.name glob 'Compose:*' or s.name glob '*measure*' or s.name glob 'traversal' or s.name glob 'Record View#draw()' or s.name glob 'GC*')
    group by s.name order by total desc limit 14""")
for r in rows:
    print(f"PERF {label} trace.slice name={r.name!r} n={r.n} total={r.total/1e6:.0f}ms max={r.mx/1e6:.1f}ms")
bg = q(f"""select count(*) as n, sum(s.dur) as total from slice s join thread_track t on s.track_id = t.id join thread using(utid)
    join process using(upid) where process.name like '{pkg}%' and t.utid != {utid} and s.name glob 'Build.*'""")
if bg and bg[0].n: print(f"PERF {label} trace.builds_off_main n={bg[0].n} total={bg[0].total/1e6:.0f}ms")
# 0.1.7-dev: the three longest main-thread frames, with what took the time inside each (sections over
# 2 ms, three levels down) and when they happened (seconds into the trace)
t0 = q("select min(ts) as t from slice")[0].t
worst = q(f"""select s.id, s.ts, s.dur from slice s join thread_track t on s.track_id = t.id
    where t.utid = {utid} and s.name like 'Choreographer#doFrame%' and s.depth = 0 order by s.dur desc limit 3""")
for w in worst:
    parts = q(f"""select d.name, d.depth, d.dur from descendant_slice({w.id}) d where d.dur > 2e6 and d.depth <= 4 order by d.ts""")
    inner = "; ".join(f"{'.' * (p.depth)}{p.name[:40]} {p.dur/1e6:.0f}" for p in parts[:14])
    print(f"PERF {label} trace.long_frame at={(w.ts - t0)/1e9:.1f}s ms={w.dur/1e6:.0f} :: {inner}")
