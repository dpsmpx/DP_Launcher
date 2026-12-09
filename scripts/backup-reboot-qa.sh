#!/usr/bin/env bash
# Real reboot on disposable emulator; no physical device and no app-data clear.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || exit 2
pkg=com.dpsmpx.dplauncher
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
probe="$pkg.BackupRebootProbeTest#persistedPeriodicJob"
out=app/build/reports/emulator-benchmark/backup-reboot
mkdir -p "$out"
run_phase(){
    timeout 120s adb shell am instrument -w -r -e class "$probe" -e dpDisposable true -e dpBackupRebootPhase "$1" "$runner" | tr -d '\r' | tee "$out/$1.txt"
    grep -Fq 'OK (1 test)' "$out/$1.txt"
}
run_phase prepare
adb shell dumpsys jobscheduler > "$out/jobs-before.txt"
# Wait for the rebooted guest, not just for ADB's transport.
adb reboot
timeout 180s adb wait-for-device
for attempt in $(seq 1 180); do
    [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]] && break
    sleep 1
done
[[ "$(adb get-serialno)" == emulator-* ]]
[[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell input keyevent 82 || true
adb shell dumpsys jobscheduler > "$out/jobs-after.txt"
run_phase verify
echo 'Persisted periodic backup job survived actual emulator reboot; original settings restored' | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
