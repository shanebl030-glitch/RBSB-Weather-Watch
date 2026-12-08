#!/usr/bin/env bash
# Every place in the repository that opens the RBSB-Weather watch app must use the launcher's request
# (-a android.intent.action.MAIN -c android.intent.category.LAUNCHER). A plain "am start -n" made the watch add a
# copy of the app on every later tap of its icon (found and reproduced 9 Dec 2026). Created By Shane BlackbuRn
set -u
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
bad=$(grep -rnE 'am start' "$ROOT/installer" "$ROOT/scripts" "$ROOT/.github" 2>/dev/null \
  | grep -v '/tests/' | grep -vE ':[0-9]+:[[:space:]]*#' | grep -v 'ProbeActivity' \
  | grep -v 'android.intent.category.LAUNCHER' | grep -v 'launch_app()' || true)
if [ -n "$bad" ]; then echo "LAUNCH INTENT CHECK: FAILED, plain launches found:"; echo "$bad"; exit 1; fi
n=$(grep -rnE 'am start.*android.intent.category.LAUNCHER' "$ROOT/installer" "$ROOT/scripts" "$ROOT/.github" | grep -vc '/tests/')
echo "LAUNCH INTENT CHECK: PASSED ($n launches, all MAIN/LAUNCHER)"
