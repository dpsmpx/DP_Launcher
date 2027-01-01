#!/usr/bin/env bash
# Execute as one script: android-emulator-runner invokes each input line separately.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && $# == 3 ]] || { echo "Disposable emulator, two boolean arguments and scale required" >&2; exit 2; }
trials="$1"; screenshots="$2"; scale="$3"
case "$scale" in 50|200|500|2000) ;; *) exit 2;; esac
for flag in "$trials" "$screenshots"; do
    [[ "$flag" == true || "$flag" == false ]] || { echo "Invalid QA flag" >&2; exit 2; }
done
serial="$(adb get-serialno)"
[[ "$serial" == emulator-* ]] || { echo "Refusing non-emulator" >&2; exit 2; }
out=app/build/reports/emulator-benchmark
mkdir -p "$out"
# Do not reuse stale optional diagnostics.
rm -f "$out/compact-catalog-input.json" "$out/compact-catalog-instrumentation.txt" "$out/compact-catalog-android.txt"
rm -f "$out/media-qa.txt" "$out/recommendation-qa.txt"
rm -f "$out/category-io-trials.txt" "$out/window-frame-metrics.txt" "$out/widget-recovery.txt" "$out/notification-qa.txt" "$out/usage-qa.txt"
capture(){
    adb logcat -d -s DPPipQA:I DPSplitQA:I '*:S' | tee "$out/pip-qa.txt"
    adb logcat -d -s DPNavigationTest:I DPNavigation:W '*:S' || true
    adb logcat -d -s DPWidgetRecovery:I '*:S' | tee "$out/widget-recovery.txt"
    adb logcat -d -s DPNotificationQA:I '*:S' | tee "$out/notification-qa.txt"
    adb logcat -d -s DPUsageQA:I '*:S' | tee "$out/usage-qa.txt"
    adb logcat -d -s DPRecommendationQA:I '*:S' | tee "$out/recommendation-qa.txt"
    adb logcat -d -s DPMediaQA:I '*:S' | tee "$out/media-qa.txt"
    adb logcat -d -s DPWindowFrames:I '*:S' | tee "$out/window-frame-metrics.txt"
    if [[ "$trials" == true ]]; then
        adb logcat -d -s DPCategoryIO:I '*:S' | tee "$out/category-io-trials.txt"
    fi
}
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell input keyevent 82 || true
bash scripts/catalog-fixture.sh setup
trap 'bash scripts/catalog-fixture.sh cleanup || true' EXIT
# Capture the AVD launcher before Gradle installs the second HOME candidate.
home="$(adb shell cmd package resolve-activity --components -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r')"
[[ "$home" =~ ^[a-zA-Z0-9_.]+/[a-zA-Z0-9_.$]+$ && "$home" != android/* ]] || {
    echo 'Disposable emulator needs a default HOME before instrumentation' >&2
    exit 1
}
runner=(
    -Pandroid.testInstrumentationRunnerArguments.dpDisposable=true
    -Pandroid.testInstrumentationRunnerArguments.dpCatalogFixture=true
    "-Pandroid.testInstrumentationRunnerArguments.dpFixtureHome=$home"
    "-Pandroid.testInstrumentationRunnerArguments.dpCategoryIoTrials=$trials"
)
if [[ "${DP_PIP_ONLY:-false}" == true ]]; then
    runner+=(-Pandroid.testInstrumentationRunnerArguments.class=com.dpsmpx.dplauncher.PipNavigationTest,com.dpsmpx.dplauncher.NavigationSplitTest)
fi
bash scripts/gradle-ci.sh run --no-daemon :app:connectedDebugAndroidTest "${runner[@]}" || {
    capture || true
    bash scripts/report-ui-scale.sh || true
    exit 1
}
capture
if [[ "${DP_PIP_ONLY:-false}" == true ]]; then exit 0; fi
bash scripts/report-ui-scale.sh
if [[ "${DP_COMPACT_CATALOG_QA:-false}" == true ]]; then
    bash scripts/compact-catalog-android-qa.sh
fi
bash scripts/catalog-fixture.sh cleanup
trap - EXIT
if [[ "${DP_SEARXNG_ANDROID:-false}" == true ]]; then
    bash scripts/searxng-lab/run.sh android
fi
bash scripts/crash-restore-qa.sh
bash scripts/backup-reboot-qa.sh
bash scripts/backup-execution-qa.sh
bash scripts/backup-execution-qa.sh doze
bash scripts/emulator-benchmark.sh || echo '::warning::Emulator benchmark did not complete'
if [[ "$screenshots" == true ]]; then
    bash scripts/readme-screenshots.sh || echo '::warning::README screenshots not captured'
fi
bash scripts/catalog-scale-qa.sh "$scale"
bash scripts/upgrade-qa.sh
