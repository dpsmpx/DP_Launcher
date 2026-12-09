#!/usr/bin/env bash
# Real reboot on disposable emulator; no physical device and no app-data clear.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || exit 2
pkg=com.dpsmpx.dplauncher
out=app/build/reports/emulator-benchmark/backup-reboot
mkdir -p "$out"
result=files/qa-backup-reboot-result.txt
run_phase(){
    local phase="$1" status=""
    adb shell run-as "$pkg" rm -f "$result"
    adb shell am start -W -n "$pkg/.BackupRebootProbeActivity" --ez dpDisposable true --es dpBackupRebootPhase "$phase" | tr -d '\r' | tee "$out/$phase-start.txt"
    grep -Eq '^Status: ok' "$out/$phase-start.txt"
    for attempt in $(seq 1 30); do
        status="$(adb shell run-as "$pkg" cat "$result" 2>/dev/null | tr -d '\r' || true)"
        [[ "$status" == "$phase OK" || "$status" == "$phase FAIL" ]] && break
        sleep 1
    done
    printf '%s\n' "$status" | tee "$out/$phase.txt"
    [[ "$status" == "$phase OK" ]]
}
registered(){
    local state rc=0
    state="$(adb shell cmd jobscheduler get-job-state -u 0 "$pkg" 7411 2>&1 | tr -d '\r')" || rc=$?
    printf '%s\n' "$state" > "$out/job-state-latest.txt"
    [[ "$rc" == 0 && -n "$state" ]] && ! grep -Eiq 'unknown|not found|no such|error|exception|no-component|user-stopped' <<< "$state" &&
        grep -Eiq 'waiting|ready|pending|active|backing-up' <<< "$state"
}
diagnostics(){
    adb shell dumpsys jobscheduler > "$out/jobs-final.txt" 2>&1 || true
    adb shell dumpsys package "$pkg" > "$out/package-final.txt" 2>&1 || true
    adb logcat -d -s DPBackup:I JobScheduler:W '*:S' > "$out/boot-log.txt" 2>&1 || true
}
trap diagnostics EXIT
run_phase prepare
# JobStore writes asynchronously. Leave the normal application process alone
# and allow the job store to commit before requesting a clean reboot.
sleep 15
registered
cp "$out/job-state-latest.txt" "$out/job-state-before.txt"
adb shell dumpsys jobscheduler > "$out/jobs-before.txt"
grep -Eq '^[[:space:]]*JOB #[^[:space:]]+/7411:.*com\.dpsmpx\.dplauncher/\.BackupJob' "$out/jobs-before.txt"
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
# Wait for the system or boot receiver; never open HOME or a probe to repair.
for attempt in $(seq 1 60); do
    if registered; then break; fi
    sleep 1
done
adb shell dumpsys jobscheduler > "$out/jobs-after.txt"
cat "$out/job-state-latest.txt"
registered
grep -Eq '^[[:space:]]*JOB #[^[:space:]]+/7411:.*com\.dpsmpx\.dplauncher/\.BackupJob' "$out/jobs-after.txt"
cp "$out/job-state-latest.txt" "$out/job-state-after.txt"
run_phase verify
adb shell run-as "$pkg" sh -c "'test ! -e files/qa-backup-reboot.json'"
adb shell run-as "$pkg" rm -f "$result"
echo 'Periodic backup schedule registered after actual emulator reboot; verified without instrumentation, original settings restored' | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
