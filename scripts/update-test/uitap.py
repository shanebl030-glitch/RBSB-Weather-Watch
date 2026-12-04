#!/usr/bin/env python3
"""Find a node in a uiautomator dump by its text, content-desc or resource-id (case-insensitive full match of a
regular expression) and print the centre "x y" of it; exit 1 if none. --list prints every labelled
node (evidence for the report). Created By Shane BlackbuRn"""
import re
import sys
import xml.etree.ElementTree as ET


def nodes(path):
    for n in ET.parse(path).iter("node"):
        b = re.findall(r"\d+", n.get("bounds", ""))
        if len(b) == 4:
            yield n, [int(v) for v in b]


def main():
    path, pattern = sys.argv[1], sys.argv[2]
    if pattern == "--list":
        for n, b in nodes(path):
            t, d, r = n.get("text", ""), n.get("content-desc", ""), n.get("resource-id", "")
            if t or d or n.get("clickable") == "true":
                print(f"  [{n.get('package','')}] text={t!r} desc={d!r} id={r!r} clickable={n.get('clickable')} bounds={b}")
        return 0
    rx = re.compile(pattern, re.I)
    for n, b in nodes(path):
        for label in (n.get("text", ""), n.get("content-desc", ""), n.get("resource-id", "")):
            if label and rx.fullmatch(label.strip()):
                print(f"  (tapping {label!r} at {b})", file=sys.stderr)
                print((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
                return 0
    return 1


if __name__ == "__main__":
    sys.exit(main())
