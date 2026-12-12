#!/usr/bin/env python3
# Build reproducibility investigation (G1, 13 Dec 2026): compares two APKs entry by entry and
# explains each difference. Investigation only: it changes nothing and ships nothing.
# Usage: compare-apks.py A.apk B.apk [--tools BUILD_TOOLS_DIR]
# Prints one "REPRO" line per finding and a final "REPRO RESULT identical|different" line.
# Created By Shane BlackbuRn
import argparse, hashlib, os, subprocess, sys, tempfile, zipfile, difflib


def sha(b):
    return hashlib.sha256(b).hexdigest()


def entries(path):
    with zipfile.ZipFile(path) as z:
        out = {}
        for i, info in enumerate(z.infolist()):
            data = z.read(info.filename)
            out[info.filename] = dict(order=i, size=len(data), sha=sha(data), crc=info.CRC,
                                      date=info.date_time, method=info.compress_type,
                                      extra=info.extra.hex(), data=data)
        return out


def tool_diff(tool_cmd, a_bytes, b_bytes, suffix, limit=30):
    """Writes both entries to temp files, runs a dump tool on each, returns the first differing lines."""
    with tempfile.TemporaryDirectory() as d:
        pa, pb = os.path.join(d, "a" + suffix), os.path.join(d, "b" + suffix)
        open(pa, "wb").write(a_bytes); open(pb, "wb").write(b_bytes)
        try:
            da = subprocess.run(tool_cmd + [pa], capture_output=True, text=True, timeout=300).stdout.splitlines()
            db = subprocess.run(tool_cmd + [pb], capture_output=True, text=True, timeout=300).stdout.splitlines()
        except Exception as e:  # tool missing: report it, keep going
            return [f"(dump tool unavailable: {e})"]
    diff = [l for l in difflib.unified_diff(da, db, lineterm="", n=0) if not l.startswith(("---", "+++", "@@"))]
    return diff[:limit] + ([f"... {len(diff) - limit} more differing lines"] if len(diff) > limit else []) if diff \
        else ["(dumps identical: the difference is in bytes the dump does not show, e.g. order or padding)"]


def first_byte_diff(a, b):
    n = min(len(a), len(b))
    for i in range(n):
        if a[i] != b[i]:
            return i
    return n if len(a) != len(b) else -1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("a"); ap.add_argument("b")
    ap.add_argument("--tools", default=os.environ.get("BUILD_TOOLS", ""))
    args = ap.parse_args()
    A, B = entries(args.a), entries(args.b)
    ra, rb = open(args.a, "rb").read(), open(args.b, "rb").read()
    print(f"REPRO files {os.path.basename(args.a)} {sha(ra)[:16]} {len(ra)}  vs  {os.path.basename(args.b)} {sha(rb)[:16]} {len(rb)}")
    if ra == rb:
        print("REPRO RESULT identical (byte for byte)")
        return 0
    only_a, only_b = sorted(set(A) - set(B)), sorted(set(B) - set(A))
    for n in only_a: print(f"REPRO only-in-A {n}")
    for n in only_b: print(f"REPRO only-in-B {n}")
    content, meta = [], []
    for n in sorted(set(A) & set(B)):
        x, y = A[n], B[n]
        if x["sha"] != y["sha"]:
            content.append(n)
        else:
            m = [k for k in ("order", "date", "method", "extra") if x[k] != y[k]]
            if m: meta.append((n, m))
    for n, m in meta:
        print(f"REPRO metadata-only {n}: {', '.join(m)}")
    dexdump = os.path.join(args.tools, "dexdump") if args.tools else "dexdump"
    aapt2 = os.path.join(args.tools, "aapt2") if args.tools else "aapt2"
    for n in content:
        x, y = A[n], B[n]
        off = first_byte_diff(x["data"], y["data"])
        print(f"REPRO content {n}: size {x['size']} vs {y['size']}, first difference at byte {off}")
        if n.endswith(".dex"):
            lines = tool_diff([dexdump, "-d"], x["data"], y["data"], ".dex")
        elif n == "resources.arsc":
            lines = tool_diff([aapt2, "dump", "resources"], ra, rb, ".apk")  # aapt2 reads the whole APK
        elif n.endswith((".prof", ".profm")):
            lines = [f"A bytes {off}..: {x['data'][off:off+24].hex()}", f"B bytes {off}..: {y['data'][off:off+24].hex()}"]
        elif n.endswith((".textproto", ".properties", ".version", ".txt", ".xml")) and b"\0" not in x["data"][:200]:
            lines = [l for l in difflib.unified_diff(x["data"].decode(errors="replace").splitlines(),
                                                     y["data"].decode(errors="replace").splitlines(), lineterm="", n=0)
                     if not l.startswith(("---", "+++", "@@"))][:20]
        else:
            lines = [f"A bytes {off}..: {x['data'][off:off+24].hex()}", f"B bytes {off}..: {y['data'][off:off+24].hex()}"]
        for l in lines:
            print(f"REPRO   | {l}")
    signing = [n for n in content if n.startswith("META-INF/")]
    print(f"REPRO summary: {len(content)} entries differ in content ({len(signing)} of them META-INF), "
          f"{len(meta)} differ only in ZIP metadata, {len(only_a) + len(only_b)} present in one only")
    print("REPRO RESULT different")
    return 1


if __name__ == "__main__":
    sys.exit(main())
