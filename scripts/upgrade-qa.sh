#!/usr/bin/env bash
# Real debug-signed package upgrade on a disposable emulator only; no release keys.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || exit 2
pkg=com.dpsmpx.dplauncher
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
probe="$pkg.UpgradeProbeTest#signedReplacementPreservesData"
out=app/build/reports/emulator-benchmark/upgrade
mkdir -p "$out"
# Do not include transient APKs in the artifact even if a probe fails.
trap 'rm -f "$out/base.apk" "$out/test.apk" "$out/upgrade.apk"' EXIT
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Android SDK missing}}"
tools="$sdk/build-tools/36.0.0"
apk=app/build/outputs/apk/debug/app-debug.apk
testapk=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
cp "$apk" "$out/base.apk"
cp "$testapk" "$out/test.apk"
badging="$("$tools/aapt" dump badging "$out/base.apk")"
old="$(sed -n "s/^package:.*versionCode='\([^']*\)'.*/\1/p" <<< "$badging")"
[[ "$old" =~ ^[0-9]+$ ]]
new=$((old+1))
# Build with the same debug keystore. The variant-specific property cannot affect release.
bash scripts/gradle-ci.sh run --no-daemon :app:assembleDebug -PdpQaUpgradeVersionCode="$new" > "$out/build-upgrade.txt" 2>&1 || { cat "$out/build-upgrade.txt"; exit 1; }
cp "$apk" "$out/upgrade.apk"
badging="$("$tools/aapt" dump badging "$out/upgrade.apk")"
actual="$(sed -n "s/^package:.*versionCode='\([^']*\)'.*/\1/p" <<< "$badging")"
version="$(sed -n "s/^package:.*versionName='\([^']*\)'.*/\1/p" <<< "$badging")"
[[ "$actual" == "$new" && -n "$version" ]]
"$tools/apksigner" verify --print-certs "$out/base.apk" > "$out/base-signature.txt"
"$tools/apksigner" verify --print-certs "$out/upgrade.apk" > "$out/upgrade-signature.txt"
grep 'certificate SHA-256 digest:' "$out/base-signature.txt" > "$out/base-digest.txt"
grep 'certificate SHA-256 digest:' "$out/upgrade-signature.txt" > "$out/upgrade-digest.txt"
diff -u "$out/base-digest.txt" "$out/upgrade-digest.txt"
digest="$(sha256sum "$out/upgrade.apk" | cut -d' ' -f1)"
size="$(stat -c %s "$out/upgrade.apk")"
adb install -r -t "$out/base.apk" | tee "$out/base-install.txt"
adb install -r -t "$out/test.apk" | tee "$out/test-install.txt"
adb shell am force-stop "$pkg"
adb shell run-as "$pkg" mkdir -p cache/verified-updates
# Stream to app-private storage (no broad storage permission or shared SD-card path).
adb shell -T run-as "$pkg" sh -c "'cat > cache/verified-updates/update-$digest.apk'" < "$out/upgrade.apk"
run_phase(){
    local phase="$1"
    timeout 180s adb shell am instrument -w -r -e class "$probe" -e dpDisposable true -e dpUpgradePhase "$phase" -e dpUpgradeOldCode "$old" -e dpUpgradeNewCode "$new" -e dpUpgradeVersion "$version" -e dpUpgradeDigest "$digest" -e dpUpgradeSize "$size" "$runner" | tr -d '\r' | tee "$out/$phase.txt"
    grep -Fq 'OK (1 test)' "$out/$phase.txt"
}
run_phase prepare
adb shell am force-stop "$pkg"
# -r replaces the installed package without clearing user data. No downgrade flag.
adb install -r -t "$out/upgrade.apk" | tee "$out/upgrade-install.txt"
grep -Fq Success "$out/upgrade-install.txt"
run_phase verify
echo "Debug-signed upgrade $old -> $new passed: verified APK, workspace, settings, active wallpaper layers, wallpaper library, pending backup marker and Android Keystore retained; lost change job repaired" | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
# Do not upload transient APK binaries as QA artifacts.
rm -f "$out/base.apk" "$out/test.apk" "$out/upgrade.apk"
