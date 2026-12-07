#!/usr/bin/env bash
# Read-only diagnostics except launching the installed activity; no app data cleared.
set -euo pipefail
pkg=com.dpsmpx.dplauncher
adb get-state
adb shell getprop ro.build.version.release
adb shell getprop ro.product.model
adb shell am start -W -n "$pkg/.HomeActivity"
adb shell dumpsys meminfo "$pkg"
adb shell dumpsys gfxinfo "$pkg"
# Cold start requires explicit force-stop and is not included in this non-destructive smoke.
