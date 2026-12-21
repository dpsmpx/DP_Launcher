#!/usr/bin/env bash
# Disposable CI emulator only; force-stops this package, never clears user data.
set -euo pipefail
if [[ "${DP_DISPOSABLE_EMULATOR:-}" != "true" ]]; then echo "Explicit disposable emulator flag required" >&2; exit 2; fi
serial="$(adb get-serialno)"
[[ "$serial" == emulator-* ]] || { echo "Refusing non-emulator" >&2; exit 2; }
qemu="$(adb shell getprop ro.kernel.qemu | tr -d '\r')"
if [[ "$qemu" != 1 ]]; then qemu="$(adb shell getprop ro.boot.qemu | tr -d '\r')"; fi
[[ "$qemu" == 1 ]] || { echo "Not a QEMU device" >&2; exit 2; }
pkg=com.dpsmpx.dplauncher
out=app/build/reports/emulator-benchmark
mkdir -p "$out"
# Do not leave a previous successful summary beside an incomplete run.
rm -f "$out"/cpu-foreground_idle.json "$out"/cpu-background_idle.json "$out/summary.txt" "$out/launch.csv" "$out/return.csv" "$out/lifecycle.csv" "$out/startup-phases.txt" "$out/benchmark-complete.txt" "$out"/startup-log-*.txt "$out"/start-*.wall-ns "$out"/return-*.wall-ns "$out"/start-*.stderr.txt "$out"/return-*.stderr.txt "$out"/start-[1-5].txt "$out"/return-[1-5].txt
adb install -r app/build/outputs/apk/debug/app-debug.apk > "$out/install.txt"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell getprop ro.build.version.release > "$out/android-version.txt"
adb shell getprop ro.product.model > "$out/model.txt"
adb shell getprop ro.build.fingerprint > "$out/fingerprint.txt"
adb shell dumpsys package "$pkg" > "$out/package.txt"
sha256sum app/build/outputs/apk/debug/app-debug.apk > "$out/apk-sha256.txt"
printf '%s\n' "$(git rev-parse HEAD)" > "$out/commit.txt"
# Measure the same ADB invocation with a separate monotonic host clock.
# Capture stderr and raw stdout even if am fails; preserve the command exit status.
capture_am(){
    local file="$1" rc=0
    shift
    python3 scripts/summarize-emulator-benchmark.py --capture-command "$file" adb shell am start -W "$@" || rc=$?
    if [[ -f "$file" ]]; then tr -d '\r' < "$file"; fi
    if [[ -s "${file%.txt}.stderr.txt" ]]; then cat "${file%.txt}.stderr.txt" >&2; fi
    return "$rc"
}
# Preserve the independent am timing fields, including inconsistent values.
field(){ awk -v key="$1:" '$1==key {print $2;exit}' "$2"; }
pid_of(){
    local raw
    raw="$(adb shell pidof "$pkg" 2>/dev/null)" || return 0
    # More than one process is ambiguous; never select the first PID silently.
    raw="$(printf '%s' "$raw" | tr -d '\r')"
    [[ "$raw" =~ ^[1-9][0-9]*$ ]] && printf '%s\n' "$raw" || true
}
printf 'run,total_time_ms,ready_pre_draw_ms,wait_time_ms,this_time_ms,status,pid_before,pid_after,ready_records,host_wall_ns\n' > "$out/launch.csv"
: > "$out/startup-phases.txt"
for i in 1 2 3 4 5; do
    adb shell am force-stop "$pkg"
    capture_am "$out/start-$i.txt" -n "$pkg/.HomeActivity"
    wall="$(cat "$out/start-$i.wall-ns")"
    ms="$(field TotalTime "$out/start-$i.txt")"
    wait_ms="$(field WaitTime "$out/start-$i.txt")"
    this_ms="$(field ThisTime "$out/start-$i.txt")"
    status="$(field Status "$out/start-$i.txt")"
    pid="$(pid_of)"
    ready=""
    records=0
    raw="$out/startup-log-$i.txt"
    : > "$raw"
    if [[ "$status" == ok && "$pid" =~ ^[1-9][0-9]*$ ]]; then
        for attempt in 1 2 3 4 5; do
            adb logcat -d --pid="$pid" -s DPLauncherPerf:I '*:S' > "$raw"
            records="$(grep -c 'ready_pre_draw_ms=[0-9]' "$raw" || true)"
            [[ "$records" != 0 ]] && break
            [[ "$(pid_of)" == "$pid" ]] || break
            sleep 1
        done
    fi
    # Re-read the same PID after the existing settle time so the optional
    # hardware frame callback can arrive. Require the original readiness line.
    sleep 2
    if [[ "$records" == 1 && "$(pid_of)" == "$pid" ]]; then
        settled="$out/startup-log-$i-settled.txt"
        adb logcat -d --pid="$pid" -s DPLauncherPerf:I '*:S' > "$settled"
        if [[ "$(grep 'ready_pre_draw_ms=' "$raw")" == "$(grep 'ready_pre_draw_ms=' "$settled" || true)" ]]; then
            mv "$settled" "$raw"
        else
            records=0
        fi
    fi
    after="$(pid_of)"
    if [[ "$status" == ok && -n "$pid" && "$pid" == "$after" && "$records" == 1 ]]; then
        ready="$(sed -n 's/.*ready_pre_draw_ms=\([0-9][0-9]*\).*/\1/p' "$raw")"
        if [[ "$ready" =~ ^[1-9][0-9]*$ ]]; then
            # Keep full per-PID evidence; reject ambiguous readiness rather than take tail.
            grep -E 'startup_storage_ms=|catalog_pack_ms=|category_lookup_ms=|category_label_ms=|startup_update_history_ms=' "$raw" >> "$out/startup-phases.txt" || true
        fi
    fi
    printf '%s,%s,%s,%s,%s,%s,%s,%s,%s,%s\n' "$i" "$ms" "$ready" "$wait_ms" "$this_ms" "$status" "$pid" "$after" "$records" "$wall" >> "$out/launch.csv"
done
# Measure foreground return separately, retaining the existing process.
# Settings provides a different foreground activity even if DP is default HOME.
adb shell dumpsys gfxinfo "$pkg" reset > "$out/gfx-reset.txt"
printf 'run,total_time_ms,process_retained,status,wait_time_ms,this_time_ms,background_status,pid_before,pid_background,pid_after,host_wall_ns\n' > "$out/return.csv"
for i in 1 2 3 4 5; do
    before="$(pid_of)"
    adb shell am start -W -a android.settings.SETTINGS > "$out/background-$i.txt"
    sleep 1
    background_pid="$(pid_of)"
    capture_am "$out/return-$i.txt" -n "$pkg/.HomeActivity"
    wall="$(cat "$out/return-$i.wall-ns")"
    after="$(pid_of)"
    ms="$(field TotalTime "$out/return-$i.txt")"
    status="$(field Status "$out/return-$i.txt")"
    wait_ms="$(field WaitTime "$out/return-$i.txt")"
    this_ms="$(field ThisTime "$out/return-$i.txt")"
    background_status="$(field Status "$out/background-$i.txt")"
    retained=false
    if [[ "$before" =~ ^[1-9][0-9]*$ && "$before" == "$background_pid" && "$before" == "$after" ]]; then retained=true; fi
    printf '%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s\n' "$i" "$ms" "$retained" "$status" "$wait_ms" "$this_ms" "$background_status" "$before" "$background_pid" "$after" "$wall" >> "$out/return.csv"
    sleep 1
done
adb shell dumpsys meminfo "$pkg" > "$out/meminfo.txt"
adb shell dumpsys gfxinfo "$pkg" > "$out/gfxinfo.txt"
adb shell dumpsys gfxinfo "$pkg" framestats > "$out/framestats.txt"
# Three lifecycle snapshots with PID evidence. No force-GC or cache clearing.
printf 'phase,pid_before,pid_after,status\n' > "$out/lifecycle.csv"
snapshot(){
    local phase="$1" status="$2" before after
    before="$(pid_of)"
    adb shell dumpsys meminfo "$pkg" > "$out/memory-$phase.txt"
    after="$(pid_of)"
    printf '%s,%s,%s,%s\n' "$phase" "$before" "$after" "$status" >> "$out/lifecycle.csv"
}
snapshot foreground ok
adb shell am start -W -a android.settings.SETTINGS > "$out/lifecycle-background.txt"
sleep 30
snapshot background30 "$(field Status "$out/lifecycle-background.txt")"
adb shell am start -W -n "$pkg/.HomeActivity" > "$out/lifecycle-return.txt"
sleep 2
snapshot returned "$(field Status "$out/lifecycle-return.txt")"
# Separate idle windows after the existing lifecycle memory measurements.
if [[ "$(field Status "$out/lifecycle-return.txt")" == ok ]]; then
    python3 scripts/emulator-cpu-window.py "$out" foreground_idle
fi
adb shell am start -W -a android.settings.SETTINGS > "$out/cpu-background-start.txt"
if [[ "$(field Status "$out/cpu-background-start.txt")" == ok ]]; then
    sleep 2
    python3 scripts/emulator-cpu-window.py "$out" background_idle
fi
adb shell am start -W -n "$pkg/.HomeActivity" > "$out/cpu-foreground-restore.txt"
python3 scripts/summarize-emulator-benchmark.py "$out" | tee "$out/summary.txt"
printf '%s\n' "$(git rev-parse HEAD)" > "$out/benchmark-complete.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    { echo '### Emulator launch, foreground return and frame diagnostics'; echo; cat "$out/summary.txt"; } >> "$GITHUB_STEP_SUMMARY"
fi
