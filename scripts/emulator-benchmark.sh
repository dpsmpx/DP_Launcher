#!/usr/bin/env bash
# Disposable CI emulator only; force-stops this package, never clears user data.
set -euo pipefail
if [[ "${DP_DISPOSABLE_EMULATOR:-}" != "true" ]]; then echo "Explicit disposable emulator flag required" >&2; exit 2; fi
serial="$(adb get-serialno)"
[[ "$serial" == emulator-* ]] || { echo "Refusing non-emulator" >&2; exit 2; }
pkg=com.dpsmpx.dplauncher
out=app/build/reports/emulator-benchmark
mkdir -p "$out"
adb install -r app/build/outputs/apk/debug/app-debug.apk > "$out/install.txt"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell getprop ro.build.version.release > "$out/android-version.txt"
adb shell getprop ro.product.model > "$out/model.txt"
adb shell getprop ro.build.fingerprint > "$out/fingerprint.txt"
adb shell dumpsys package "$pkg" > "$out/package.txt"
sha256sum app/build/outputs/apk/debug/app-debug.apk > "$out/apk-sha256.txt"
printf '%s\n' "$(git rev-parse HEAD)" > "$out/commit.txt"
# Preserve the independent am timing fields, including inconsistent values.
field(){ awk -v key="$1:" '$1==key {print $2;exit}' "$2"; }
pid_of(){ adb shell pidof "$pkg" | tr -d '\r' | awk '{print $1}'; }
printf 'run,total_time_ms,ready_pre_draw_ms,wait_time_ms,this_time_ms,status\n' > "$out/launch.csv"
: > "$out/startup-phases.txt"
for i in 1 2 3 4 5; do
    adb shell am force-stop "$pkg"
    adb shell am start -W -n "$pkg/.HomeActivity" | tr -d '\r' | tee "$out/start-$i.txt"
    ms="$(field TotalTime "$out/start-$i.txt")"
    wait_ms="$(field WaitTime "$out/start-$i.txt")"
    this_ms="$(field ThisTime "$out/start-$i.txt")"
    status="$(field Status "$out/start-$i.txt")"
    pid="$(pid_of)"
    ready=""
    if [[ "$pid" =~ ^[0-9]+$ ]]; then
        for attempt in 1 2 3 4 5; do
            ready="$(adb logcat -d --pid="$pid" -s DPLauncherPerf:I '*:S' | sed -n 's/.*ready_pre_draw_ms=\([0-9][0-9]*\).*/\1/p' | tail -n 1)"
            [[ "$ready" =~ ^[0-9]+$ ]] && break
            sleep 1
        done
    fi
    if [[ "$pid" =~ ^[0-9]+$ && "$ready" =~ ^[0-9]+$ ]]; then
        phase="$(adb logcat -d --pid="$pid" -s DPLauncherPerf:I '*:S' | grep -E 'startup_storage_ms=|catalog_pack_ms=|category_lookup_ms=' | tail -n 3 || true)"
        if [[ -n "$phase" ]]; then printf '%s\n' "$phase" >> "$out/startup-phases.txt"; fi
    fi
    printf '%s,%s,%s,%s,%s,%s\n' "$i" "$ms" "$ready" "$wait_ms" "$this_ms" "$status" >> "$out/launch.csv"
    sleep 2
done
# Measure foreground return separately, retaining the existing process.
# Settings provides a different foreground activity even if DP is default HOME.
adb shell dumpsys gfxinfo "$pkg" reset > "$out/gfx-reset.txt"
printf 'run,total_time_ms,process_retained,status,wait_time_ms,this_time_ms,background_status\n' > "$out/return.csv"
for i in 1 2 3 4 5; do
    before="$(pid_of)"
    adb shell am start -W -a android.settings.SETTINGS > "$out/background-$i.txt"
    sleep 1
    adb shell am start -W -n "$pkg/.HomeActivity" | tr -d '\r' | tee "$out/return-$i.txt"
    after="$(pid_of)"
    ms="$(field TotalTime "$out/return-$i.txt")"
    status="$(field Status "$out/return-$i.txt")"
    wait_ms="$(field WaitTime "$out/return-$i.txt")"
    this_ms="$(field ThisTime "$out/return-$i.txt")"
    background_status="$(field Status "$out/background-$i.txt")"
    retained=false
    if [[ "$before" =~ ^[0-9]+$ && "$before" == "$after" ]]; then retained=true; fi
    printf '%s,%s,%s,%s,%s,%s,%s\n' "$i" "$ms" "$retained" "$status" "$wait_ms" "$this_ms" "$background_status" >> "$out/return.csv"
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
python3 scripts/summarize-emulator-benchmark.py "$out" | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    { echo '### Emulator launch, foreground return and frame diagnostics'; echo; cat "$out/summary.txt"; } >> "$GITHUB_STEP_SUMMARY"
fi
