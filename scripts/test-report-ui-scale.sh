#!/usr/bin/env bash
# Verify reporting using a fake adb, with stdout/stderr redirected to regular files.
set -euo pipefail
script="$(cd "$(dirname "$0")" && pwd)/report-ui-scale.sh"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/bin"
cat > "$tmp/bin/adb" <<'SH'
#!/usr/bin/env bash
printf '%s\n' "${FAKE_ADB_OUTPUT:-}"
SH
chmod +x "$tmp/bin/adb"
export PATH="$tmp/bin:$PATH"
export GITHUB_STEP_SUMMARY="$tmp/summary"
cd "$tmp"
export FAKE_ADB_OUTPUT='DPLauncherScale: entries=2000 query_samples=40 query_p95_us=1000'
bash "$script" > stdout 2> stderr
grep -q 'query_p95_us=1000' stdout
grep -q 'query_p95_us=1000' "$GITHUB_STEP_SUMMARY"
grep -q 'query_p95_us=1000' app/build/reports/emulator-benchmark/ui-scale.txt
test ! -s stderr
export FAKE_ADB_OUTPUT='DPLauncherScale: list_state first=0'
bash "$script" > stdout 2> stderr
grep -q 'timing record unavailable' stdout
grep -q 'list_state first=0' app/build/reports/emulator-benchmark/ui-scale.txt
echo 'UI scale report tests passed'
