#!/usr/bin/env python3
"""Phone-link safeguards (Stage 3, decision D6): reads `aapt2 dump xmltree` of an APK's manifest
and fails if the app requests any permission outside the allowlist, or exports any component
other than the launcher activity, the Data Layer listener (DATA_CHANGED for /rbsb/v1/ only), the
Weather Tile (BIND_TILE_PROVIDER only, 0.1.8-dev) and the ones listed below with their reasons.
1.0.0-rc1 (Shane's G1 safeguard 5): the exported set must also be EXACTLY the expected one - every
expected component present, nothing missing or added - and the launcher activity must be the only
MAIN/LAUNCHER entry.
Usage: check-manifest.py XMLTREE.txt PACKAGE      Created By Shane BlackbuRn
"""
import re
import sys

ANDROID = "http://schemas.android.com/apk/res/android:"


def parse(path):
    """Elements as (depth, tag, attrs, line index) from aapt2's indented xmltree."""
    out = []
    for i, line in enumerate(open(path).read().splitlines()):
        m = re.match(r"(\s*)E: ([\w-]+)", line)
        if m:
            out.append([len(m.group(1)), m.group(2), {}, i])
            continue
        m = re.match(r"\s*A: (\S+?)\(0x[0-9a-f]+\)=(.*)", line)
        if m and out:
            name = m.group(1).replace(ANDROID, "android:")
            val = m.group(2)
            q = re.match(r'"([^"]*)"', val)
            if q:
                val = q.group(1)
            elif "0xffffffff" in val:
                val = "true"
            elif re.search(r"\)0x0+$", val):
                val = "false"
            out[-1][2][name] = val
    return out


def children(els, k):
    d = els[k][0]
    j = k + 1
    while j < len(els) and els[j][0] > d:
        yield els[j]
        j += 1


def EXPECTED_EXPORTED(base):
    """The exact exported set, in every build type (checked as a whole, not just as an allowlist)."""
    return {base + ".MainActivity", base + ".datalayer.RbsbListenerService",
            base + ".tile.WeatherTileService", "androidx.profileinstaller.ProfileInstallReceiver"}


def main(path, pkg):
    els = parse(path)
    allowed_perms = {pkg + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
    perms = [a.get("android:name") for _, t, a, _ in els if t in ("uses-permission", "uses-permission-sdk-23")]
    print(f"{pkg}: requests {perms or 'no permissions'}")
    bad = [p for p in perms if p not in allowed_perms]
    exported = []
    for k, (d, t, a, _) in enumerate(els):
        if t not in ("activity", "activity-alias", "service", "receiver", "provider"):
            continue
        filters = [c for c in children(els, k) if c[1] == "intent-filter"]
        exp = a.get("android:exported")
        is_exp = exp == "true" or (exp is None and filters)
        if not is_exp:
            continue
        name = a.get("android:name", "?")
        name = pkg.removesuffix(".dev") + name if name.startswith(".") else name
        actions, datas, cats = [], [], []
        for c in children(els, k):
            if c[1] == "action": actions.append(c[2].get("android:name"))
            if c[1] == "data": datas.append(c[2])
            if c[1] == "category": cats.append(c[2].get("android:name"))
        exported.append((name, a.get("android:permission"), actions, datas, cats))
        print(f"  exported {t} {name} permission={a.get('android:permission')} actions={actions} categories={cats} data={datas}")
    base = "io.github.shanebl030glitch.rbsbweather"
    ok_components = []
    for name, perm, actions, datas, cats in exported:
        if name == base + ".MainActivity":
            if actions == ["android.intent.action.MAIN"] and cats == ["android.intent.category.LAUNCHER"] and perm is None:
                ok_components.append(name); continue
            bad.append(f"{name}: the launcher activity must take only MAIN/LAUNCHER (got {actions} {cats} permission={perm})")
            continue
        if name == base + ".datalayer.RbsbListenerService":
            good = actions == ["com.google.android.gms.wearable.DATA_CHANGED"] and datas and all(
                dd.get("android:pathPrefix") == "/rbsb/v1/" and dd.get("android:scheme") == "wear" for dd in datas)
            if good:
                ok_components.append(name); continue
            bad.append(f"{name}: listener must take only DATA_CHANGED for wear://*/rbsb/v1/ (got {actions} {datas})")
            continue
        # The Weather Tile (0.1.8-dev, document 40): only the system's tile host can bind it
        # (BIND_TILE_PROVIDER is a system permission), and it answers only tile requests.
        if name == base + ".tile.WeatherTileService":
            if perm == "com.google.android.wearable.permission.BIND_TILE_PROVIDER" and actions == ["androidx.wear.tiles.action.BIND_TILE_PROVIDER"]:
                ok_components.append(name); continue
            bad.append(f"{name}: the Tile must be protected by BIND_TILE_PROVIDER and take only the tile action (got {perm} {actions})")
            continue
        # AndroidX's profile installer: exported, but only the system shell (DUMP) can send to it
        if name == "androidx.profileinstaller.ProfileInstallReceiver" and perm == "android.permission.DUMP":
            ok_components.append(name); continue
        bad.append(f"{name}: exported component not on the list")
    launchers = [n for n, _, acts, _, cats in exported if "android.intent.category.LAUNCHER" in cats]
    if launchers != [base + ".MainActivity"]:
        bad.append(f"launcher entries must be exactly MainActivity (got {launchers})")
    missing = sorted(EXPECTED_EXPORTED(base) - set(ok_components))
    if missing:
        bad.append(f"expected exported components missing: {missing}")
    if bad:
        sys.exit("MANIFEST FAIL: " + "; ".join(str(b) for b in bad))
    print(f"MANIFEST OK: permissions {perms or 'none'}; exported exactly {sorted(ok_components)}")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
