#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Only a disposable CI emulator. Never clear a user's actual launcher.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 || "$(adb shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]]
pkg=com.dpsmpx.dplauncher
out=app/build/reports/readme-screenshots
mkdir -p "$out"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell pm clear "$pkg"
adb shell am start -W -n "$pkg/.HomeActivity"
wait_ui() {
  local needle="$1"
  for ((i=0;i<15;i++)); do
    adb shell rm -f /sdcard/dp-readme-window.xml
    adb shell uiautomator dump /sdcard/dp-readme-window.xml >/dev/null 2>&1 || true
    if adb shell cat /sdcard/dp-readme-window.xml 2>/dev/null | grep -F "$needle" >/dev/null; then return 0; fi
    sleep 1
  done
  echo "Expected UI not found: $needle" >&2
  return 1
}
wait_ui 'content-desc="Empty cell"'
adb exec-out screencap -p > "$out/home.png"
# Rightward gesture starts well inside the display, avoiding system edge navigation.
read -r w h < <(adb shell wm size | tr -d '\r' | tail -n 1 | sed -E 's/.* ([0-9]+)x([0-9]+)/\1 \2/')
adb shell input swipe "$((w/4))" "$((h/2))" "$((w*3/4))" "$((h/2))" 350
wait_ui 'Workspace and gestures'
adb exec-out screencap -p > "$out/settings.png"
python3 - "$out" <<'PY'
import pathlib, struct, sys
p=pathlib.Path(sys.argv[1])
for name in ("home.png","settings.png"):
    data=(p/name).read_bytes()
    assert data.startswith(b"\x89PNG\r\n\x1a\n") and len(data)>4096
    w,h=struct.unpack(">II",data[16:24])
    assert w>100 and h>100
assert (p/"home.png").read_bytes() != (p/"settings.png").read_bytes()
PY
adb shell rm -f /sdcard/dp-readme-window.xml
