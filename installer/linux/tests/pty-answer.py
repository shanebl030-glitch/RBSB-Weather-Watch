#!/usr/bin/env python3
"""Run a command on a real pseudo-terminal and answer it, for the tile-test suite (1.0.7).

Usage: pty-answer.py OUTFILE [--on PATTERN ACTION]... -- command...
ACTION is "send:TEXT" (TEXT with \\n for Enter), "touch:PATH", or "touch+send:PATH:TEXT". Each rule fires once,
in order of appearance in the output. The command's exit status is returned (128+N if killed by signal N).
Created By Shane BlackbuRn
"""
import os, pty, sys, select, time

out = sys.argv[1]; args = sys.argv[2:]; rules = []
while args and args[0] == "--on":
    rules.append([args[1], args[2], False]); args = args[3:]
assert args and args[0] == "--", "missing --"
cmd = args[1:]
pid, fd = pty.fork()
if pid == 0:
    os.execvp(cmd[0], cmd)
buf = b""; log = open(out, "wb")
while True:
    r, _, _ = select.select([fd], [], [], 0.2)
    if r:
        try: data = os.read(fd, 4096)
        except OSError: data = b""
        if not data: break
        buf += data; log.write(data); log.flush()
    text = buf.decode("utf-8", "replace")
    for rule in rules:
        if not rule[2] and rule[0] in text:
            rule[2] = True; kind, _, rest = rule[1].partition(":")
            if kind in ("touch", "touch+send"):
                path = rest.split(":", 1)[0]; open(path, "a").close()
            if kind in ("send", "touch+send"):
                t = rest if kind == "send" else rest.split(":", 1)[1]
                time.sleep(0.3); os.write(fd, t.encode().decode("unicode_escape").encode())
_, st = os.waitpid(pid, 0)
sys.exit(os.WEXITSTATUS(st) if os.WIFEXITED(st) else 128 + os.WTERMSIG(st))
