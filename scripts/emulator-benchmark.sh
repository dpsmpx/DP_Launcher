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
printf 'run,total_time_ms\n' > "$out/launch.csv"
for i in 1 2 3 4 5; do
    adb shell am force-stop "$pkg"
    adb shell am start -W -n "$pkg/.HomeActivity" | tr -d '\r' | tee "$out/start-$i.txt"
    ms="$(awk '/^TotalTime:/{print $2}' "$out/start-$i.txt")"
    [[ "$ms" =~ ^[0-9]+$ ]] || { echo "No TotalTime measurement" >&2; exit 1; }
    printf '%s,%s\n' "$i" "$ms" >> "$out/launch.csv"
    sleep 2
done
adb shell dumpsys meminfo "$pkg" > "$out/meminfo.txt"
adb shell dumpsys gfxinfo "$pkg" > "$out/gfxinfo.txt"
python3 - "$out" <<'PY'
import csv, pathlib, statistics, sys
d=pathlib.Path(sys.argv[1])
values=[int(r["total_time_ms"]) for r in csv.DictReader((d/"launch.csv").open())]
report=f"Emulator cold activity launch (am start -W TotalTime; n={len(values)}): median {statistics.median(values)} ms, max {max(values)} ms.\nNot first fully usable catalog frame; emulator results are not physical-device acceptance.\n"
(d/"summary.txt").write_text(report)
print(report)
PY
