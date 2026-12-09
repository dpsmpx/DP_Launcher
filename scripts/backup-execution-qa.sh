#!/usr/bin/env bash
# Real JobScheduler -> production JobService -> verified local file, debug APK only.
set -euo pipefail
adb(){ timeout --kill-after=5s 20s adb "$@"; }
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || exit 2
pkg=com.dpsmpx.dplauncher
mode="${1:-forced}"
case "$mode" in forced|doze) ;; *) exit 2 ;; esac
out=app/build/reports/emulator-benchmark/backup-execution
if [[ "$mode" == doze ]]; then out="$out/doze"; fi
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
idle_modified=false
exit_idle(){
    adb shell dumpsys deviceidle unforce > "$out/unforce.txt"
    adb shell dumpsys battery reset > "$out/battery-reset.txt"
    adb shell input keyevent KEYCODE_WAKEUP
    adb shell wm dismiss-keyguard || true
    adb shell input keyevent 82 || true
    idle_modified=false
}
diagnostics(){
    local code=$?
    adb shell dumpsys jobscheduler > "$out/jobs-final.txt" 2>&1 || true
    adb shell dumpsys deviceidle > "$out/deviceidle-final.txt" 2>&1 || true
    adb logcat -d -s DPBackup:I JobScheduler:W '*:S' > "$out/job-log.txt" 2>&1 || true
    if [[ "$idle_modified" == true ]]; then
        exit_idle || { echo "Failed to reset emulator idle/battery state" >&2; return 1; }
    fi
    return "$code"
}
trap diagnostics EXIT
run_phase execute-prepare
adb shell dumpsys jobscheduler > "$out/jobs-before.txt"
grep -Eq '^[[:space:]]*JOB #[^[:space:]]+/7412:.*com\.dpsmpx\.dplauncher/\.BackupJob' "$out/jobs-before.txt"
read_state(){ adb shell run-as "$pkg" cat shared_prefs/auto_backup.xml 2>/dev/null | tr -d '\r'; }
if [[ "$mode" == forced ]]; then
    # Force delivery through Android, bypassing normal latency/Doze constraints.
    adb shell cmd jobscheduler run -f -u 0 "$pkg" 7412 2>&1 | tr -d '\r' | tee "$out/run.txt"
    grep -Eiq 'Running job' "$out/run.txt"
else
    # Do not force or expedite the job in this mode. Force only the disposable
    # emulator's idle state, then allow its own scheduler to deliver the job.
    idle_modified=true
    adb shell dumpsys battery unplug > "$out/battery-unplug.txt"
    adb shell input keyevent KEYCODE_SLEEP
    adb shell dumpsys deviceidle force-idle | tr -d '\r' | tee "$out/force-idle.txt"
    [[ "$(adb shell dumpsys deviceidle get deep | tr -d '\r')" == IDLE ]]
    # CHANGE has a 60-second minimum latency. Hold deep idle beyond it.
    idle_deadline=$((SECONDS+70))
    while (( SECONDS < idle_deadline )); do
        [[ "$(adb shell dumpsys deviceidle get deep | tr -d '\r')" == IDLE ]]
        state="$(read_state)"
        grep -q 'name="pendingChangeToken"' <<< "$state"
        ! grep -Eq 'name="lastSuccess"|name="lastError"' <<< "$state"
        sleep 5
    done
    [[ "$(adb shell dumpsys deviceidle get deep | tr -d '\r')" == IDLE ]]
    state="$(read_state)"
    grep -q 'name="pendingChangeToken"' <<< "$state"
    ! grep -Eq 'name="lastSuccess"|name="lastError"' <<< "$state"
    adb shell dumpsys jobscheduler > "$out/jobs-in-doze.txt"
    grep -Eq '^[[:space:]]*JOB #[^[:space:]]+/7412:.*com\.dpsmpx\.dplauncher/\.BackupJob' "$out/jobs-in-doze.txt"
    echo 'Change remained pending in deep idle beyond minimum latency' | tee "$out/idle-summary.txt"
    exit_idle
    # No activity or scheduling call until the actual backup succeeds.
fi
deadline=$((SECONDS+180))
finished=false
while (( SECONDS < deadline )); do
    state="$(read_state || true)"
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
if [[ "$mode" == forced ]]; then
    echo 'Actual change-triggered JobService execution passed: verified backup content, dirty marker cleared, fixture restored' | tee "$out/summary.txt"
else
    echo 'Autonomous change-triggered backup after forced deep idle exit passed: no forced job execution, verified backup content, dirty marker cleared, fixture restored' | tee "$out/summary.txt"
fi
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
