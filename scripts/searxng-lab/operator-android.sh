#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Local, explicit acceptance against an operator-authorized server.
set -euo pipefail
[[ $# == 0 && "${DP_DISPOSABLE_EMULATOR:-}" == true && "${DP_SEARXNG_OPERATOR_CONFIRM:-}" == YES ]] || {
    echo 'Disposable emulator and explicit operator consent required' >&2; exit 2;
}
encoded="$(python3 - <<'PY'
import base64, os
from urllib.parse import urlsplit
raw = os.environ.get("DP_SEARXNG_ENDPOINT", "")
try:
    u = urlsplit(raw)
    valid = (0 < len(raw) <= 512 and raw.isascii() and raw == raw.strip()
             and not any(ord(c) < 33 or ord(c) == 127 for c in raw)
             and u.scheme == "https" and u.hostname and u.username is None
             and u.password is None and not u.query and not u.fragment
             and "?" not in raw and "#" not in raw and "%" not in u.path
             and not set(u.path.split("/")) & {".", ".."}
             and (u.port is None or 1 <= u.port <= 65535))
except ValueError:
    valid = False
if not valid:
    raise SystemExit("Invalid operator HTTPS endpoint")
print(base64.urlsafe_b64encode(raw.encode("ascii")).decode("ascii"))
PY
)"
serial="$(adb get-serialno)"
[[ "$serial" =~ ^emulator-[0-9]+$ ]] || { echo 'Refusing non-emulator' >&2; exit 2; }
# The Android test independently validates the endpoint and emulator/user0.
# No install, settings changes, logcat dump, custom CA or shell interpolation of URL.
pkg=com.dpsmpx.dplauncher
out="$(mktemp)"
trap 'rm -f -- "$out"' EXIT
timeout 90s adb -s "$serial" shell am instrument -w -r \
    -e class "$pkg.EmbeddedOperatorSearxngTest#operatorHttpsContract" \
    -e dpDisposable true -e dpOperatorEndpoint "$encoded" \
    "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r' | tee "$out"
grep -Fxq 'OK (1 test)' "$out"
[[ "$(grep -Fxc DP_SEARXNG_OPERATOR_PASS "$out")" == 1 ]]
for id in general-en general-ru page-2; do
    [[ "$(grep -Fc "DP_SEARXNG_OPERATOR_CASE id=$id " "$out")" == 1 ]]
    grep -Eq "^DP_SEARXNG_OPERATOR_CASE id=$id results=([0-9]|10) partial=false$" "$out"
done
grep -Eq '^DP_SEARXNG_OPERATOR_CASE id=general-en results=([1-9]|10) partial=false$' "$out"
