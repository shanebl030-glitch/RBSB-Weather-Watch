#!/usr/bin/env bash
# Verifies the physical Tile test kit's two APKs (R8, A52), as built by CI in OUT_DIR:
#   - their bytes are exactly the delivered ones (installer/linux/kit/APK-SHA256SUMS). The debug and test
#     builds are reproducible, so this proves the delivered files themselves;
#   - apksigner verifies both, with exactly one signer each, the expected test certificate, and the same
#     signer for both;
#   - the development app is ...rbsbweather.dev 1.0.0-rc1 (1009901), debuggable; the test package is
#     ...rbsbweather.dev.test and instruments ...rbsbweather.dev only.
# Usage: verify-kit-apks.sh OUT_DIR APKSIGNER AAPT2        Created By Shane BlackbuRn
set -u
OUT=$1; AS=$2; AAPT=$3
HERE=$(cd "$(dirname "$0")" && pwd)
TEST_CERT=a9618b324c0ed08d0850953843fe7d6ea4aef6353ccaaffc3e6e53ad4a36e87c
DEV=io.github.shanebl030glitch.rbsbweather.dev
fail() { echo "KIT APK VERIFY FAILED: $*"; exit 1; }
norm() { tr -d ': ' | tr 'A-F' 'a-f'; }
CERTS=""
while read -r WANT NAME; do
  F="$OUT/$NAME"; [ -f "$F" ] || fail "$NAME not built"
  GOT=$(sha256sum < "$F" | cut -d' ' -f1)
  [ "$GOT" = "$WANT" ] || fail "$NAME is $GOT, not the delivered $WANT (rebuild the kit if wear/ changed)"
  echo "$NAME: exactly the delivered file ($GOT)"
  "$AS" verify -v --print-certs "$F" > "$OUT/$NAME.verify.txt" 2>&1 || { cat "$OUT/$NAME.verify.txt"; fail "apksigner rejects $NAME"; }
  grep -qx "Verifies" "$OUT/$NAME.verify.txt" || fail "$NAME: apksigner didn't report 'Verifies'"
  grep -qE "^Verified using v(2|3) scheme \(APK Signature Scheme v(2|3)\): true" "$OUT/$NAME.verify.txt" || fail "$NAME: no v2/v3 signature"
  grep -qx "Number of signers: 1" "$OUT/$NAME.verify.txt" || fail "$NAME: not exactly one signer"
  C=$(grep -m1 "certificate SHA-256 digest" "$OUT/$NAME.verify.txt" | awk '{print $NF}' | norm)
  [ "$C" = "$TEST_CERT" ] || fail "$NAME: signed with $C, not the test certificate"
  echo "$NAME: verified by apksigner; one signer; test certificate $C"
  CERTS="$CERTS $C"
done < "$HERE/APK-SHA256SUMS"
[ "$(echo "$CERTS" | tr ' ' '\n' | grep -c .)" = 2 ] && [ "$(echo "$CERTS" | tr ' ' '\n' | grep . | sort -u | wc -l)" = 1 ] || fail "the two APKs don't share one signer"
B=$("$AAPT" dump badging "$OUT/rbsb-weather-watch_1.0.0-rc1_debug.apk")
echo "$B" | head -1
echo "$B" | head -1 | grep -qE "^package: name='$DEV' versionCode='1009901' versionName='1\.0\.0-rc1(\+debug)?'" || fail "the development app's package or version is wrong"
echo "$B" | grep -q "application-debuggable" || fail "the development app isn't debuggable (the backup needs run-as)"
T=$("$AAPT" dump badging "$OUT/rbsb-weather-watch_1.0.0-rc1_tiletest.apk" | head -1)
echo "$T" | grep -q "package: name='$DEV.test'" || fail "the test package's name is wrong: $T"
X=$("$AAPT" dump xmltree --file AndroidManifest.xml "$OUT/rbsb-weather-watch_1.0.0-rc1_tiletest.apk")
TP=$(echo "$X" | grep -A6 "E: instrumentation" | grep -oE 'targetPackage\(0x[0-9a-f]+\)="[^"]+"' | cut -d'"' -f2 | sort -u)
[ "$TP" = "$DEV" ] || fail "the test package instruments '$TP', not only $DEV"
echo "development app: $DEV 1.0.0-rc1+debug (1009901), debuggable; test package: $DEV.test, instruments $DEV only"
echo "KIT APK VERIFY OK: both delivered APKs exact, verified, one shared test-certificate signer"
