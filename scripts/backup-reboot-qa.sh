#!/usr/bin/env bash
# Real reboot on disposable emulator; no physical device and no app-data clear.
set -euo pipefail
# No individual ADB command may consume the entire matrix job timeout.
adb(){ timeout --kill-after=5s 20s adb "$@"; }
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true ]] || exit 2
serial="$(adb get-serialno)"
[[ "$serial" == emulator-* ]] || exit 2
export ANDROID_SERIAL="$serial"
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$here/qa-adb-reboot.sh"
pkg=com.dpsmpx.dplauncher
out=app/build/reports/emulator-benchmark/backup-reboot
mkdir -p "$out"
result=files/qa-backup-reboot-result.txt
run_phase(){
    local phase="$1" status="" deadline
    adb shell run-as "$pkg" rm -f "$result"
    # The probe finishes in onCreate; am start -W can wait indefinitely on
    # legacy ActivityManager for an activity that never draws a window.
    adb shell am start -n "$pkg/.BackupRebootProbeActivity" --ez dpDisposable true --es dpBackupRebootPhase "$phase" 2>&1 | tr -d '\r' | tee "$out/$phase-start.txt"
    grep -Eq '^Starting:' "$out/$phase-start.txt"
    ! grep -Eiq '(^Error|Exception|Permission Denial)' "$out/$phase-start.txt" || return 1
    deadline=$((SECONDS+45))
    while (( SECONDS < deadline )); do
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
stage=prepare
diagnostics(){
    local rc=$?
    printf 'stage=%s exit=%s serial=%s\n' "$stage" "$rc" "$serial" | tee "$out/exit-status.txt"
    timeout --kill-after=2s 5s adb devices -l > "$out/adb-final.txt" 2>&1 || true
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
stage=reboot
adb reboot
stage=transport-and-boot
sleep 2
qa_wait_for_boot "$serial" "$out/boot-poll.txt" 180
[[ "$(adb get-serialno)" == "$serial" ]]
[[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
stage=registered-job
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell input keyevent 82 || true
# Wait for the system or boot receiver; never open HOME or a probe to repair.
job_deadline=$((SECONDS+60))
while (( SECONDS < job_deadline )); do
    if registered; then break; fi
    sleep 1
done
adb shell dumpsys jobscheduler > "$out/jobs-after.txt"
cat "$out/job-state-latest.txt"
registered
grep -Eq '^[[:space:]]*JOB #[^[:space:]]+/7411:.*com\.dpsmpx\.dplauncher/\.BackupJob' "$out/jobs-after.txt"
cp "$out/job-state-latest.txt" "$out/job-state-after.txt"
stage=verify
run_phase verify
adb shell run-as "$pkg" sh -c "'test ! -e files/qa-backup-reboot.json'"
adb shell run-as "$pkg" rm -f "$result"
stage=complete
echo 'Periodic backup schedule registered after actual emulator reboot; verified without instrumentation, original settings restored' | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
