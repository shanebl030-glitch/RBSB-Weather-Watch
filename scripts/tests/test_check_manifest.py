#!/usr/bin/env python3
# Self-test for scripts/check-manifest.py (1.0.0-rc1, Shane's G1 safeguard 5): the exact exported set
# passes; a missing, added or altered component fails. Fixtures follow aapt2's xmltree layout.
# Run: python3 scripts/tests/test_check_manifest.py      Created By Shane BlackbuRn
import os, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
CHECK = os.path.join(HERE, "..", "check-manifest.py")
A = "http://schemas.android.com/apk/res/android:"
PKG = "io.github.shanebl030glitch.rbsbweather"


def attr(depth, name, value, code="0x01010003"):
    v = f'"{value}"' if isinstance(value, str) else ("(type 0x12)0xffffffff" if value else "(type 0x12)0x0")
    return " " * depth + f"A: {A}{name}({code})={v}"


def comp(tag, name, exported, perm=None, actions=(), cats=(), datas=()):
    out = [f"      E: {tag} (line=1)", attr(8, "name", name)]
    if exported is not None: out.append(attr(8, "exported", exported, "0x01010010"))
    if perm: out.append(attr(8, "permission", perm, "0x01010006"))
    if actions or cats or datas:
        out.append("        E: intent-filter (line=1)")
        for a in actions: out += ["          E: action (line=1)", attr(12, "name", a)]
        for c in cats: out += ["          E: category (line=1)", attr(12, "name", c)]
        for d in datas:
            out.append("          E: data (line=1)")
            out += [attr(12, k, v, "0x01010027") for k, v in d.items()]
    return out


def good(**over):
    parts = {
        "main": comp("activity", ".MainActivity", True, actions=["android.intent.action.MAIN"], cats=["android.intent.category.LAUNCHER"]),
        "listener": comp("service", ".datalayer.RbsbListenerService", True, actions=["com.google.android.gms.wearable.DATA_CHANGED"],
                         datas=[{"scheme": "wear", "host": "*", "pathPrefix": "/rbsb/v1/"}]),
        "tile": comp("service", ".tile.WeatherTileService", True, perm="com.google.android.wearable.permission.BIND_TILE_PROVIDER",
                     actions=["androidx.wear.tiles.action.BIND_TILE_PROVIDER"]),
        "profile": comp("receiver", "androidx.profileinstaller.ProfileInstallReceiver", True, perm="android.permission.DUMP",
                        actions=["androidx.profileinstaller.action.INSTALL_PROFILE"]),
        "hidden": comp("activity", "androidx.compose.ui.tooling.PreviewActivity", False),
    }
    parts.update(over)
    lines = ["N: android=http://schemas.android.com/apk/res/android (line=2)", "  E: manifest (line=2)",
             attr(4, "package", PKG), "    E: application (line=10)"]
    for v in parts.values():
        if v: lines += v
    return "\n".join(lines) + "\n"


def run(text):
    with tempfile.NamedTemporaryFile("w", suffix=".txt", delete=False) as f:
        f.write(text); p = f.name
    try:
        r = subprocess.run([sys.executable, CHECK, p, PKG], capture_output=True, text=True)
        return r.returncode, r.stdout + r.stderr
    finally:
        os.unlink(p)


CASES = [
    ("the exact expected set", good(), 0),
    ("the Tile missing", good(tile=None), 1),
    ("the listener missing", good(listener=None), 1),
    ("the launcher activity missing", good(main=None), 1),
    ("an extra exported activity", good(extra=comp("activity", ".Other", True)), 1),
    ("an extra component exported by an intent filter alone", good(extra=comp("receiver", ".Boot", None, actions=["android.intent.action.BOOT_COMPLETED"])), 1),
    ("launcher without the LAUNCHER category", good(main=comp("activity", ".MainActivity", True, actions=["android.intent.action.MAIN"])), 1),
    ("launcher with an extra action", good(main=comp("activity", ".MainActivity", True, actions=["android.intent.action.MAIN", "android.intent.action.VIEW"], cats=["android.intent.category.LAUNCHER"])), 1),
    ("a second launcher entry", good(extra=comp("activity-alias", ".Alias", True, actions=["android.intent.action.MAIN"], cats=["android.intent.category.LAUNCHER"])), 1),
    ("the Tile without its permission", good(tile=comp("service", ".tile.WeatherTileService", True, actions=["androidx.wear.tiles.action.BIND_TILE_PROVIDER"])), 1),
    ("the listener taking every path", good(listener=comp("service", ".datalayer.RbsbListenerService", True, actions=["com.google.android.gms.wearable.DATA_CHANGED"], datas=[{"scheme": "wear", "host": "*"}])), 1),
    ("a requested permission", good().replace("    E: application", f"    E: uses-permission (line=5)\n{attr(6, 'name', 'android.permission.INTERNET')}\n    E: application"), 1),
]

fails = 0
for label, text, want in CASES:
    code, out = run(text)
    ok = (code == 0) == (want == 0)
    fails += not ok
    print(f"{'PASS' if ok else 'FAIL'}  {label}: exit {code}" + ("" if ok else "\n" + out))
print(f"CHECK-MANIFEST TESTS: {len(CASES) - fails}/{len(CASES)} passed")
sys.exit(1 if fails else 0)
