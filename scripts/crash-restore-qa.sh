#!/usr/bin/env bash
# Real process interruption, only against the disposable CI debug APK.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || exit 2
pkg=com.dpsmpx.dplauncher
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
probe="$pkg.CrashRestoreProbeTest#interruptedImport"
marker=cache/dp-qa-crash-restore/ready
out=app/build/reports/emulator-benchmark/crash-restore
mkdir -p "$out"
adb install -r -t app/build/outputs/apk/debug/app-debug.apk > "$out/install-app.txt"
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk > "$out/install-test.txt"
worker=""
cleanup(){
    if [[ -n "$worker" ]]; then
        adb shell am force-stop "$pkg" || true
        wait "$worker" || true
    fi
}
trap cleanup EXIT
for stage in before-prefs after-prefs; do
    adb shell am force-stop "$pkg"
    # The fixture path belongs exclusively to this probe, not the user's layout.
    adb shell run-as "$pkg" rm -rf cache/dp-qa-crash-restore
    timeout 180s adb shell am instrument -w -r -e class "$probe" -e dpDisposable true -e dpCrashPhase prepare -e dpCrashStage "$stage" "$runner" > "$out/$stage-prepare.txt" 2>&1 &
    worker=$!
    ready=""
    for attempt in $(seq 1 60); do
        ready="$(adb shell run-as "$pkg" cat "$marker" 2>/dev/null | tr -d '\r' || true)"
        [[ "$ready" =~ ^$stage\ [0-9]+$ ]] && break
        kill -0 "$worker" 2>/dev/null || { cat "$out/$stage-prepare.txt"; exit 1; }
        sleep 1
    done
    [[ "$ready" =~ ^$stage\ [0-9]+$ ]]
    pid="${ready##* }"
    adb shell pidof "$pkg" | tr -d '\r' | grep -qw "$pid"
    adb shell am force-stop "$pkg"
    wait "$worker" || true
    worker=""
    if adb shell pidof "$pkg" | tr -d '\r' | grep -qw "$pid"; then
        echo "Prepare process survived force-stop" >&2
        exit 1
    fi
    timeout 120s adb shell am instrument -w -r -e class "$probe" -e dpDisposable true -e dpCrashPhase verify -e dpCrashStage "$stage" "$runner" | tr -d '\r' | tee "$out/$stage-verify.txt"
    grep -Fq 'OK (1 test)' "$out/$stage-verify.txt"
    adb shell run-as "$pkg" sh -c "'test ! -e $marker'"
    echo "Crash restore $stage passed (terminated PID $pid)" | tee -a "$out/summary.txt"
done
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
