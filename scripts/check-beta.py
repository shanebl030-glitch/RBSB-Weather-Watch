#!/usr/bin/env python3
"""Checks the private Google Play beta build and the sample-data rule (decision D2, amended
2 Dec 2026) on built files.

    check-beta.py --aapt AAPT2 --debug DEBUG.apk --beta BETA.apk --release RELEASE.apk [--bundle BETA.aab --bundletool BUNDLETOOL.jar]

- beta APK: package io.github.shanebl030glitch.rbsbweather.dev (the same as the matching phone beta
  will use, for the Data Layer), NOT debuggable (Google Play refuses debuggable uploads), version
  code in the beta range (1,100,000,000 and up), target SDK 36, and the 18 labelled sample files;
- debug APK: the sample files (development builds);
- release APK: package ...rbsbweather and NO sample files at all;
- beta bundle (.aab, when given): the same package, not debuggable, the sample files.

Exits non-zero on any failure. Created By Shane BlackbuRn
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
import zipfile

DEV_PACKAGE = "io.github.shanebl030glitch.rbsbweather.dev"
RELEASE_PACKAGE = "io.github.shanebl030glitch.rbsbweather"
BETA_CODE_MIN = 1_100_000_000
SAMPLES = 18

failed = []


def check(ok: bool, message: str) -> None:
    print(("OK   " if ok else "FAIL ") + message)
    if not ok:
        failed.append(message)


def samples_in(path: str, prefix: str) -> list[str]:
    with zipfile.ZipFile(path) as z:
        return [n for n in z.namelist() if re.fullmatch(re.escape(prefix) + r"samples/[^/]+\.json", n)]


def badging(aapt: str, apk: str) -> str:
    return subprocess.run([aapt, "dump", "badging", apk], capture_output=True, text=True, check=True).stdout


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--aapt", required=True)
    ap.add_argument("--debug", required=True)
    ap.add_argument("--beta", required=True)
    ap.add_argument("--release", required=True)
    ap.add_argument("--bundle")
    ap.add_argument("--bundletool")
    a = ap.parse_args()

    b = badging(a.aapt, a.beta)
    m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", b)
    check(m is not None and m.group(1) == DEV_PACKAGE, f"beta APK package is {DEV_PACKAGE}" + (f" (got {m.group(1)})" if m else ""))
    code = int(m.group(2)) if m else 0
    check(code >= BETA_CODE_MIN, f"beta APK version code {code} is in the beta range (>= {BETA_CODE_MIN:,})")
    check(m is not None and m.group(3).endswith("+beta"), f"beta APK version name ends with +beta ({m.group(3) if m else '?'})")
    check("application-debuggable" not in b, "beta APK is not debuggable")
    check("targetSdkVersion:'36'" in b, "beta APK targets SDK 36 (Google Play needs 35 or higher for Wear OS)")
    check("uses-feature: name='android.hardware.type.watch'" in b, "beta APK is a Wear OS app (android.hardware.type.watch)")
    n = samples_in(a.beta, "assets/")
    check(len(n) == SAMPLES, f"beta APK has the {SAMPLES} labelled sample files (got {len(n)})")

    d = samples_in(a.debug, "assets/")
    check(len(d) == SAMPLES, f"debug APK has the {SAMPLES} sample files (got {len(d)})")

    r = badging(a.aapt, a.release)
    check(f"package: name='{RELEASE_PACKAGE}'" in r, f"release APK package is {RELEASE_PACKAGE}")
    with zipfile.ZipFile(a.release) as z:
        any_samples = [x for x in z.namelist() if "samples/" in x]
    check(not any_samples, f"release APK has NO sample data (found {len(any_samples)} files)")

    if a.bundle:
        s = samples_in(a.bundle, "base/assets/")
        check(len(s) == SAMPLES, f"beta bundle has the {SAMPLES} sample files (got {len(s)})")
        if a.bundletool:
            def dump(xpath: str) -> str:
                out = subprocess.run(["java", "-jar", a.bundletool, "dump", "manifest", "--bundle", a.bundle,
                                      "--xpath", xpath], capture_output=True, text=True)
                return out.stdout.strip()
            check(dump("/manifest/@package") == DEV_PACKAGE, f"beta bundle package is {DEV_PACKAGE}")
            dbg = dump("/manifest/application/@android:debuggable")
            check(dbg in ("", "false"), f"beta bundle is not debuggable (debuggable='{dbg}')")
            code_b = dump("/manifest/@android:versionCode")
            check(code_b.isdigit() and int(code_b) >= BETA_CODE_MIN, f"beta bundle version code {code_b} is in the beta range")

    print()
    if failed:
        print(f"BETA CHECKS: {len(failed)} FAILED")
        return 1
    print("BETA CHECKS: all passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
