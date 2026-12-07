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
    printf '%s,%s,%s\n' "$i" "$ms" "$ready" >> "$out/launch.csv"
    sleep 2
done
adb shell dumpsys meminfo "$pkg" > "$out/meminfo.txt"
adb shell dumpsys gfxinfo "$pkg" > "$out/gfxinfo.txt"
python3 - "$out" <<'PY'
import csv, pathlib, statistics, sys
d=pathlib.Path(sys.argv[1])
rows=list(csv.DictReader((d/"launch.csv").open()))
values=[int(r["total_time_ms"]) for r in rows]
ready=[int(r["ready_pre_draw_ms"]) for r in rows if r["ready_pre_draw_ms"].isdigit()]
report=f"Emulator cold activity launch (am start -W TotalTime; n={len(values)}): median {statistics.median(values)} ms, max {max(values)} ms.\n"
if ready:
    report+=f"Activity creation to first ready desktop pre-draw (n={len(ready)}/{len(rows)}): median {statistics.median(ready)} ms, max {max(ready)} ms.\n"
else:
    report+="No ready desktop pre-draw samples captured.\n"
report+="Pre-draw is not actual frame presentation or process start; emulator results are not physical-device acceptance.\n"
(d/"summary.txt").write_text(report)
print(report)
PY
