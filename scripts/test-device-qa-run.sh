#!/usr/bin/env bash
# Run the real orchestration script against isolated command stubs, never adb.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cd "$work"
mkdir -p bin scripts/searxng-lab
cp "$root/scripts/device-qa-run.sh" "$root/scripts/gradle-ci.sh" scripts/
export TRACE="$work/trace"
export PATH="$work/bin:$PATH"
cat > bin/adb <<'EOF'
#!/bin/bash
echo "adb $*" >> "$TRACE"
if [[ "$*" == "shell cmd package resolve-activity "* ]]; then echo "${AVD_HOME:-test.launcher/.Home}"; fi
if [[ "$*" == "shell getprop ro.build.version.sdk" ]]; then echo "${API:-35}"; fi
if [[ "$*" == "shell getprop ro.kernel.qemu" ]]; then echo "${QEMU:-1}"; fi
if [[ "$*" == "shell settings get global enable_freeform_support" ]]; then echo 1; fi
if [[ "$1" == get-serialno ]]; then echo "${SERIAL:-emulator-5554}"; fi
EOF
cat > bin/gradle <<'EOF'
#!/bin/bash
echo "gradle $*" >> "$TRACE"
exit "${GRADLE_RC:-0}"
EOF
chmod +x bin/*
for name in compact-catalog-android-qa catalog-fixture report-ui-scale crash-restore-qa backup-reboot-qa backup-execution-qa emulator-benchmark readme-screenshots catalog-scale-qa upgrade-qa; do
    printf '#!/bin/bash\necho "%s $*" >> "$TRACE"\n[[ "${FAIL_STEP:-}" != "%s" ]]\n' "$name" "$name" > "scripts/$name.sh"
done
cat > scripts/searxng-lab/run.sh <<'EOF'
#!/bin/bash
echo "searxng-lab $*" >> "$TRACE"
[[ "${FAIL_STEP:-}" != searxng-lab ]]
EOF
run(){ DP_DISPOSABLE_EMULATOR=true bash scripts/device-qa-run.sh "$@"; }
: > "$TRACE"
run false false 50
grep -q 'dpCategoryIoTrials=false' "$TRACE"
if grep -q 'PipNavigationTest' "$TRACE"; then exit 1; fi
grep -q 'dpCatalogFixture=true' "$TRACE"
grep -q 'dpFixtureHome=test.launcher/.Home' "$TRACE"
grep -q 'DPWidgetRecovery' "$TRACE"
test -f app/build/reports/emulator-benchmark/widget-recovery.txt
grep -q 'DPNotificationQA' "$TRACE"
grep -q 'DPUsageQA' "$TRACE"
grep -q 'DPRecommendationQA:I' "$TRACE"
grep -q 'DPWindowFrames:I' "$TRACE"
test -f app/build/reports/emulator-benchmark/window-frame-metrics.txt
test -f app/build/reports/emulator-benchmark/recommendation-qa.txt
grep -q 'DPMediaQA' "$TRACE"
test -f app/build/reports/emulator-benchmark/media-qa.txt
test -f app/build/reports/emulator-benchmark/notification-qa.txt
test -f app/build/reports/emulator-benchmark/usage-qa.txt
grep -q '^catalog-fixture setup$' "$TRACE"
grep -q '^catalog-fixture cleanup$' "$TRACE"
[[ "$(grep -n '^catalog-fixture cleanup$' "$TRACE" | cut -d: -f1)" -lt "$(grep -n '^crash-restore-qa ' "$TRACE" | cut -d: -f1)" ]]
grep -q '^backup-execution-qa doze$' "$TRACE"
grep -q '^upgrade-qa ' "$TRACE"
grep -q '^catalog-scale-qa 50$' "$TRACE"
! grep -q 'DPCategoryIO\|^readme-screenshots' "$TRACE"
test ! -e app/build/reports/emulator-benchmark/category-io-trials.txt
: > "$TRACE"
if AVD_HOME=android/.ResolverActivity run false false 50; then exit 1; fi
grep -q '^catalog-fixture cleanup$' "$TRACE"
if grep -q '^gradle' "$TRACE"; then exit 1; fi
: > "$TRACE"
echo 'qa_wait_for_boot(){ echo "wait-boot $1" >> "$TRACE"; }' > scripts/qa-adb-reboot.sh
if API=30 DP_FREEFORM_QA=true run false false 50; then exit 1; fi
if QEMU=0 DP_FREEFORM_QA=true run false false 50; then exit 1; fi
if grep -q 'settings put\|adb reboot' "$TRACE"; then exit 1; fi
DP_FREEFORM_QA=true run false false 50
grep -q 'settings put global enable_freeform_support 1' "$TRACE"
grep -q 'wait-boot emulator-5554' "$TRACE"
grep -q 'Arguments.class=com.dpsmpx.dplauncher.NavigationFreeformTest' "$TRACE"
grep -q '^catalog-fixture cleanup$' "$TRACE"
if grep -q '^backup-\|^upgrade-qa' "$TRACE"; then exit 1; fi
: > "$TRACE"
DP_PIP_ONLY=true run false false 50
grep -q 'Arguments.class=com.dpsmpx.dplauncher.PipNavigationTest,com.dpsmpx.dplauncher.NavigationSplitTest' "$TRACE"
grep -q 'DPPipQA' "$TRACE"
grep -q '^catalog-fixture cleanup$' "$TRACE"
if grep -q '^backup-\|^upgrade-qa' "$TRACE"; then exit 1; fi
: > "$TRACE"
if DP_PIP_ONLY=true GRADLE_RC=1 run false false 50; then exit 1; fi
grep -q '^catalog-fixture cleanup$' "$TRACE"
: > "$TRACE"
run true true 200
grep -q 'dpCategoryIoTrials=true' "$TRACE"
grep -q 'DPCategoryIO' "$TRACE"
grep -q '^readme-screenshots' "$TRACE"
grep -q '^catalog-scale-qa 200$' "$TRACE"
test -f app/build/reports/emulator-benchmark/category-io-trials.txt
: > "$TRACE"
run false false 50
test ! -e app/build/reports/emulator-benchmark/category-io-trials.txt
: > "$TRACE"
echo stale > app/build/reports/emulator-benchmark/recommendation-qa.txt
if GRADLE_RC=1 run false false 50; then exit 1; fi
grep -q 'DPRecommendationQA:I' "$TRACE"
test ! -s app/build/reports/emulator-benchmark/recommendation-qa.txt
grep -q '^report-ui-scale' "$TRACE"
grep -q '^catalog-fixture cleanup$' "$TRACE"
! grep -q '^crash-restore-qa\|^upgrade-qa' "$TRACE"
: > "$TRACE"
if FAIL_STEP=catalog-fixture run false false 50; then exit 1; fi
! grep -q '^gradle\|^catalog-fixture cleanup' "$TRACE"
: > "$TRACE"
if FAIL_STEP=backup-reboot-qa run false false 50; then exit 1; fi
! grep -q '^upgrade-qa' "$TRACE"
: > "$TRACE"
FAIL_STEP=emulator-benchmark run false false 50
grep -q '^upgrade-qa' "$TRACE"
: > "$TRACE"
if SERIAL=physical-device run false false 50; then exit 1; fi
! grep -q '^gradle' "$TRACE"
if run false wrong 50; then exit 1; fi
if run false false 51; then exit 1; fi
: > "$TRACE"
if FAIL_STEP=catalog-scale-qa run false false 50; then exit 1; fi
! grep -q '^upgrade-qa' "$TRACE"
: > "$TRACE"
DP_SEARXNG_ANDROID=true run false false 50
grep -Fxq 'searxng-lab android' "$TRACE"
cleanup_line="$(grep -nFx 'catalog-fixture cleanup' "$TRACE" | cut -d: -f1)"
lab_line="$(grep -nFx 'searxng-lab android' "$TRACE" | cut -d: -f1)"
crash_line="$(grep -nF 'crash-restore-qa ' "$TRACE" | cut -d: -f1)"
[[ "$cleanup_line" -lt "$lab_line" && "$lab_line" -lt "$crash_line" ]]
: > "$TRACE"
DP_SEARXNG_ANDROID=false run false false 50
! grep -Fq 'searxng-lab android' "$TRACE"
: > "$TRACE"
if DP_SEARXNG_ANDROID=true FAIL_STEP=searxng-lab run false false 50; then exit 1; fi
grep -Fxq 'searxng-lab android' "$TRACE"
! grep -q '^crash-restore-qa\|^upgrade-qa' "$TRACE"
: > "$TRACE"
if DP_SEARXNG_ANDROID=true GRADLE_RC=1 run false false 50; then exit 1; fi
! grep -Fq 'searxng-lab android' "$TRACE"
 : > "$TRACE"
DP_COMPACT_CATALOG_QA=true run false false 50
compact_line="$(grep -nFx 'compact-catalog-android-qa ' "$TRACE" | cut -d: -f1)"
cleanup_line="$(grep -nFx 'catalog-fixture cleanup' "$TRACE" | cut -d: -f1)"
[[ -n "$compact_line" && -n "$cleanup_line" && "$compact_line" -lt "$cleanup_line" ]]
: > "$TRACE"
if DP_COMPACT_CATALOG_QA=true FAIL_STEP=compact-catalog-android-qa run false false 50; then exit 1; fi
grep -Fxq 'catalog-fixture cleanup' "$TRACE"
if grep -q '^upgrade-qa' "$TRACE"; then exit 1; fi
: > "$TRACE"
DP_COMPACT_CATALOG_QA=false run false false 50
if grep -q '^compact-catalog-android-qa ' "$TRACE"; then exit 1; fi
echo 'PASS: device QA orchestration, optional paths and failure propagation (stubbed commands)'
