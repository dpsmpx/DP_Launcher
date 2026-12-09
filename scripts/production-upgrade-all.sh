#!/usr/bin/env bash
# One shell invocation: emulator-runner executes individual script lines in separate shells.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || { echo "Disposable emulator required" >&2; exit 2; }
[[ "${DP_RELEASE_SHA:-}" =~ ^[a-f0-9]{40}$ && "${GITHUB_RUN_ID:-}" =~ ^[0-9]+$ ]] || { echo "Missing release provenance" >&2; exit 2; }
previous="${1:?stable directory}"
candidate="${2:?candidate directory}"
extra="${3:?prerelease directory}"
pkg=com.dpsmpx.dplauncher
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
[[ -f "$previous/tag.txt" && -f "$candidate/update.json" ]] || exit 2
if [[ "$(tr -d '\r\n' < "$previous/tag.txt")" != v0.1.1 ]]; then
    [[ -f "$extra/tag.txt" && "$(tr -d '\r\n' < "$extra/tag.txt")" == v0.1.1 ]] || { echo "Missing public prerelease baseline" >&2; exit 2; }
fi
# The underlying probe refuses any pre-existing package. Only uninstall our
# verified test installation after successful first upgrade on this disposable device.
DP_UPGRADE_BASELINE=stable bash "$here/production-upgrade-qa.sh" "$previous" "$candidate"
if [[ "$(tr -d '\r\n' < "$previous/tag.txt")" != v0.1.1 ]]; then
    [[ "$(adb get-serialno)" == emulator-* ]] || exit 2
    adb uninstall "$pkg" | tr -d '\r' | grep -Fx Success
    [[ -z "$(adb shell pm path "$pkg" | tr -d '\r')" ]]
    DP_UPGRADE_BASELINE=prerelease bash "$here/production-upgrade-qa.sh" "$extra" "$candidate"
fi
