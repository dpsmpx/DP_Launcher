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
printf 'run,total_time_ms,ready_pre_draw_ms\n' > "$out/launch.csv"
: > "$out/startup-phases.txt"
for i in 1 2 3 4 5; do
    adb shell am force-stop "$pkg"
    adb shell am start -W -n "$pkg/.HomeActivity" | tr -d '\r' | tee "$out/start-$i.txt"
    ms="$(awk '/^TotalTime:/{print $2}' "$out/start-$i.txt")"
    [[ "$ms" =~ ^[0-9]+$ ]] || { echo "No TotalTime measurement" >&2; exit 1; }
    pid="$(adb shell pidof "$pkg" | tr -d '\r' | awk '{print $1}')"
    ready=""
    if [[ "$pid" =~ ^[0-9]+$ ]]; then
        for attempt in 1 2 3 4 5; do
            ready="$(adb logcat -d --pid="$pid" -s DPLauncherPerf:I '*:S' | sed -n 's/.*ready_pre_draw_ms=\([0-9][0-9]*\).*/\1/p' | tail -n 1)"
            [[ "$ready" =~ ^[0-9]+$ ]] && break
            sleep 1
        done
    fi
    if [[ "$pid" =~ ^[0-9]+$ && "$ready" =~ ^[0-9]+$ ]]; then
        phase="$(adb logcat -d --pid="$pid" -s DPLauncherPerf:I '*:S' | grep -E 'startup_storage_ms=|catalog_pack_ms=' | tail -n 2 || true)"
        if [[ -n "$phase" ]]; then printf '%s\n' "$phase" >> "$out/startup-phases.txt"; fi
    fi
    printf '%s,%s,%s\n' "$i" "$ms" "$ready" >> "$out/launch.csv"
    sleep 2
done
# Measure foreground return separately, retaining the existing process.
# Settings provides a different foreground activity even if DP is default HOME.
adb shell dumpsys gfxinfo "$pkg" reset > "$out/gfx-reset.txt"
printf 'run,total_time_ms,process_retained,status\n' > "$out/return.csv"
for i in 1 2 3 4 5; do
    before="$(adb shell pidof "$pkg" | tr -d '\r' | awk '{print $1}')"
    adb shell am start -W -a android.settings.SETTINGS > "$out/background-$i.txt"
    sleep 1
    adb shell am start -W -n "$pkg/.HomeActivity" | tr -d '\r' | tee "$out/return-$i.txt"
    after="$(adb shell pidof "$pkg" | tr -d '\r' | awk '{print $1}')"
    ms="$(awk '/^TotalTime:/{print $2}' "$out/return-$i.txt")"
    status="$(awk '/^Status:/{print $2}' "$out/return-$i.txt")"
    retained=false
    if [[ "$before" =~ ^[0-9]+$ && "$before" == "$after" ]]; then retained=true; fi
    printf '%s,%s,%s,%s\n' "$i" "$ms" "$retained" "$status" >> "$out/return.csv"
    sleep 1
done
adb shell dumpsys meminfo "$pkg" > "$out/meminfo.txt"
adb shell dumpsys gfxinfo "$pkg" > "$out/gfxinfo.txt"
adb shell dumpsys gfxinfo "$pkg" framestats > "$out/framestats.txt"
python3 scripts/summarize-emulator-benchmark.py "$out" | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    { echo '### Emulator launch, foreground return and frame diagnostics'; echo; cat "$out/summary.txt"; } >> "$GITHUB_STEP_SUMMARY"
fi
