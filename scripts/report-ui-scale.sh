#!/usr/bin/env bash
# Run while the disposable CI emulator is alive; preserve partial diagnostics on failures.
set -euo pipefail
out=app/build/reports/emulator-benchmark
mkdir -p "$out"
adb logcat -d -s DPLauncherScale:I DPLauncherRealCatalog:I '*:S' > "$out/ui-scale.txt"

if grep -q 'entries=2000 query_samples=' "$out/ui-scale.txt"; then
    matches="$(grep -E 'entries=2000 query_samples=|catalog_scale=(50|200|500|2000) items=|broad_cold_us=[0-9]+ broad_warm_us=[0-9]+|cache_refresh_us=[0-9]+|query_pacing=' "$out/ui-scale.txt")"
    printf '%s\n' "$matches"
    # Preserve grid state even if the earlier search-scale probe passed.
    grep -E 'grid_state|list_state|before_refresh|immediate_refresh|after_refresh' "$out/ui-scale.txt" || true
    {
        echo '### Synthetic Android UI scale (not installed-app catalog, frame latency or physical-device SLA)'
        echo
        echo '~~~text'
        printf '%s\n' "$matches"
        echo '~~~'
    } >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
else
    grep -E 'list_state|grid_state|catalog_scale=|before_refresh|immediate_refresh|after_refresh|cache_refresh_us=' "$out/ui-scale.txt" || true
    echo '::warning::UI scale timing record unavailable; see ui-scale.txt'
fi

real_matches="$(grep -E 'personal_packages=[0-9]+ launchable_activities=[0-9]+' "$out/ui-scale.txt" || true)"
if [[ -n "$real_matches" ]]; then
    printf '%s\n' "$real_matches"
    {
        echo '### Real LauncherApps personal catalog on disposable emulator (not physical-device acceptance)'
        echo
        echo '~~~text'
        printf '%s\n' "$real_matches"
        echo '~~~'
    } >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
else
    echo '::warning::Real LauncherApps catalog record unavailable; see ui-scale.txt'
fi

# Keep transition evidence in job logs even if the final delta assertion fails.
fixture_actions="$(grep -E 'fixture_alias_action=' "$out/ui-scale.txt" || true)"
if [[ -n "$fixture_actions" ]]; then
    printf '%s\n' "$fixture_actions"
fi
fixture_matches="$(grep -E 'fixture_primary_delta=passed disable_ms=[0-9]+ restore_ms=[0-9]+ aliases=(2|3)' "$out/ui-scale.txt" || true)"
if [[ -n "$fixture_matches" ]]; then
    printf '%s\n' "$fixture_matches"
    {
        echo '### Controlled installed APK: alias disable/restore and primary-component delta'
        echo
        echo '~~~text'
        printf '%s\n' "$fixture_matches"
        echo '~~~'
    } >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
else
    echo '::warning::Installed fixture delta record unavailable; see ui-scale.txt'
fi

search_matches="$(grep -E 'fixture_(search_icon|live_search)=passed disable_ms=[0-9]+ restore_ms=[0-9]+' "$out/ui-scale.txt" || true)"
if [[ -n "$search_matches" ]]; then
    printf '%s\n' "$search_matches"
    {
        echo '### Live search adapter transitions (request and polling; not frame latency)'
        echo '~~~text'
        printf '%s\n' "$search_matches"
        echo '~~~'
    } >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
fi
