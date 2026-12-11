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
export FAKE_ADB_OUTPUT='DPLauncherScale: entries=2000 query_samples=40 query_p95_us=1000
DPLauncherScale: catalog_scale=50 items=50 adapter_count=60 attached=48 open_folder_us=123 scroll_request_us=456 process_pss_kib=42000 last_bound=true
DPLauncherScale: grid_state size=50 count=60 first=0 last=10 correctAdapter=true requests=2
DPLauncherScale: before_refresh first=1989 last=1999 pinned=true
DPLauncherScale: immediate_refresh first=1989 last=1999 pinned=true
DPLauncherScale: after_refresh first=1989 last=1999 pinned=true
DPLauncherRealCatalog: personal_packages=12 launchable_activities=19 direct_query_us=123 first_scan_us=456 repeat_scan_us=111 process_pss_kib=42000 personal_state=READY authoritative=true
DPLauncherRealCatalog: fixture_primary_delta=passed disable_ms=103 restore_ms=121 aliases=3
DPLauncherRealCatalog: fixture_search_icon=passed disable_ms=103 restore_ms=121
DPLauncherRealCatalog: fixture_live_search=passed disable_ms=110 restore_ms=120'
bash "$script" > stdout 2> stderr
grep -q 'query_p95_us=1000' stdout
grep -q 'query_p95_us=1000' "$GITHUB_STEP_SUMMARY"
grep -q 'catalog_scale=50' stdout
grep -q 'grid_state size=50' stdout
for phase in before_refresh immediate_refresh after_refresh; do grep -q "$phase" stdout; done
grep -q 'catalog_scale=50' "$GITHUB_STEP_SUMMARY"
grep -q 'personal_packages=12' stdout
grep -q 'personal_packages=12' "$GITHUB_STEP_SUMMARY"
grep -q 'fixture_primary_delta=passed' "$GITHUB_STEP_SUMMARY"
grep -q 'fixture_search_icon=passed' "$GITHUB_STEP_SUMMARY"
grep -q 'fixture_live_search=passed' "$GITHUB_STEP_SUMMARY"
grep -q 'query_p95_us=1000' app/build/reports/emulator-benchmark/ui-scale.txt
test ! -s stderr
export FAKE_ADB_OUTPUT='DPLauncherScale: list_state first=0
DPLauncherScale: before_refresh first=1989 last=1999 pinned=true
DPLauncherScale: immediate_refresh first=0 last=10 pinned=true
DPLauncherScale: after_refresh first=0 last=10 pinned=true
DPLauncherRealCatalog: fixture_alias_action=disable state=0 shell_output='
bash "$script" > stdout 2> stderr
grep -q 'timing record unavailable' stdout
for phase in before_refresh immediate_refresh after_refresh; do grep -q "$phase" stdout; done
grep -q 'list_state first=0' app/build/reports/emulator-benchmark/ui-scale.txt
grep -q 'fixture_alias_action=disable state=0' stdout
grep -q 'Installed fixture delta record unavailable' stdout
echo 'UI scale report tests passed'
