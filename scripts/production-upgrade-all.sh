#!/usr/bin/env bash
# One shell invocation: emulator-runner executes individual script lines in separate shells.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || { echo "Disposable emulator required" >&2; exit 2; }
qemu="$(adb shell getprop ro.kernel.qemu | tr -d '\r')"
if [[ "$qemu" != 1 ]]; then qemu="$(adb shell getprop ro.boot.qemu | tr -d '\r')"; fi
[[ "$qemu" == 1 ]] || { echo "Not a QEMU device" >&2; exit 2; }
[[ "${DP_RELEASE_SHA:-}" =~ ^[a-f0-9]{40}$ && "${GITHUB_RUN_ID:-}" =~ ^[0-9]+$ ]] || { echo "Missing release provenance" >&2; exit 2; }
previous="${1:?stable directory}"
candidate="${2:?candidate directory}"
extra="${3:?prerelease directory}"
dev="${4:?published dev.56 baseline directory}"
dev57="${5:?published dev.57 baseline directory}"
dev58="${6:?published dev.58 baseline directory}"
pkg=com.dpsmpx.dplauncher
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
[[ -f "$previous/tag.txt" && -f "$candidate/update.json" ]] || exit 2
stable_tag="$(tr -d '\r\n' < "$previous/tag.txt")"
[[ "$stable_tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || exit 2
if [[ "$stable_tag" != v0.1.1 ]]; then
    [[ -f "$extra/tag.txt" && "$(tr -d '\r\n' < "$extra/tag.txt")" == v0.1.1 ]] || { echo "Missing public prerelease baseline" >&2; exit 2; }
fi
[[ -f "$dev/tag.txt" && "$(tr -d '\r\n' < "$dev/tag.txt")" == v0.1.2-dev.56 ]] || { echo "Missing public dev.56 baseline" >&2; exit 2; }
[[ -f "$dev57/tag.txt" && "$(tr -d '\r\n' < "$dev57/tag.txt")" == v0.1.2-dev.57 ]] || { echo "Missing public dev.57 baseline" >&2; exit 2; }
[[ -f "$dev58/tag.txt" && "$(tr -d '\r\n' < "$dev58/tag.txt")" == v0.1.2-dev.58 ]] || { echo "Missing public dev.58 baseline" >&2; exit 2; }
# The underlying probe refuses any pre-existing package. Only uninstall our
# verified test installation after successful first upgrade on this disposable device.
DP_UPGRADE_BASELINE=stable bash "$here/production-upgrade-qa.sh" "$previous" "$candidate"
clean_device(){
    [[ "$(adb get-serialno)" == emulator-* ]] || exit 2
    local qemu
    qemu="$(adb shell getprop ro.kernel.qemu | tr -d '\r')"
    if [[ "$qemu" != 1 ]]; then qemu="$(adb shell getprop ro.boot.qemu | tr -d '\r')"; fi
    [[ "$qemu" == 1 ]] || exit 2
    adb uninstall "$pkg" | tr -d '\r' | grep -Fx Success
    [[ -z "$(adb shell pm path "$pkg" | tr -d '\r')" ]]
}
if [[ "$stable_tag" != v0.1.1 ]]; then
    clean_device
    DP_UPGRADE_BASELINE=prerelease bash "$here/production-upgrade-qa.sh" "$extra" "$candidate"
fi
clean_device
DP_UPGRADE_BASELINE=dev56 bash "$here/production-upgrade-qa.sh" "$dev" "$candidate"
clean_device
DP_UPGRADE_BASELINE=dev57 bash "$here/production-upgrade-qa.sh" "$dev57" "$candidate"
clean_device
DP_UPGRADE_BASELINE=dev58 bash "$here/production-upgrade-qa.sh" "$dev58" "$candidate"
