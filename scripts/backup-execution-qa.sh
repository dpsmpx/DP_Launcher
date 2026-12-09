#!/usr/bin/env bash
# Real JobScheduler -> production JobService -> verified local file, debug APK only.
set -euo pipefail
adb(){ timeout --kill-after=5s 20s adb "$@"; }
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || exit 2
pkg=com.dpsmpx.dplauncher
out=app/build/reports/emulator-benchmark/backup-execution
mkdir -p "$out"
result=files/qa-backup-reboot-result.txt
run_phase(){
    local phase="$1" status="" deadline
    adb shell run-as "$pkg" rm -f "$result"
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
diagnostics(){
    adb shell dumpsys jobscheduler > "$out/jobs-final.txt" 2>&1 || true
    adb logcat -d -s DPBackup:I JobScheduler:W '*:S' > "$out/job-log.txt" 2>&1 || true
}
trap diagnostics EXIT
run_phase execute-prepare
adb shell dumpsys jobscheduler > "$out/jobs-before.txt"
grep -Eq '^[[:space:]]*JOB #[^[:space:]]+/7412:.*com\.dpsmpx\.dplauncher/\.BackupJob' "$out/jobs-before.txt"
# Force delivery through Android, bypassing normal latency/Doze constraints.
# This is an execution test, NOT proof of autonomous Doze timing.
adb shell cmd jobscheduler run -f -u 0 "$pkg" 7412 2>&1 | tr -d '\r' | tee "$out/run.txt"
grep -Eiq 'Running job' "$out/run.txt"
deadline=$((SECONDS+75))
finished=false
while (( SECONDS < deadline )); do
    state="$(adb shell run-as "$pkg" cat shared_prefs/auto_backup.xml 2>/dev/null | tr -d '\r' || true)"
    if grep -Eq 'name="lastSuccess" value="[1-9][0-9]*"' <<< "$state" && ! grep -q 'name="pendingChangeToken"' <<< "$state"; then
        finished=true
        break
    fi
    sleep 1
done
[[ "$finished" == true ]]
run_phase execute-verify
adb shell run-as "$pkg" sh -c "'test ! -e files/qa-backup-execution.json'"
adb shell run-as "$pkg" rm -f "$result"
echo 'Actual change-triggered JobService execution passed: verified backup content, dirty marker cleared, fixture restored' | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
