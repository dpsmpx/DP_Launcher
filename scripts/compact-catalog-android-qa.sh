#!/usr/bin/env bash
# Full catalog comparison: never invoke on a real device or a non-debug APK.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && $# == 0 ]] || exit 2
[[ "$(adb get-serialno)" == emulator-* ]] || exit 2
pkg=com.dpsmpx.dplauncher
apk=app/build/outputs/apk/debug/app-debug.apk
testapk=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
test -f "$apk"
test -f "$testapk"
out=app/build/reports/emulator-benchmark
mkdir -p "$out"
rm -f "$out/compact-catalog-android.txt" "$out/compact-catalog-instrumentation.txt" "$out/compact-catalog-input.json"
work="$(mktemp -d)"
private=cache/dp-compact-qa
private_owned=false
cleanup(){
    if [[ "$private_owned" == true ]]; then
        adb shell run-as "$pkg" rm -f "$private/manifest.json" "$private/blocks-64.bin" "$private/blocks-128.bin" "$private/blocks-512.bin" "$private/source.sqlite" || true
        adb shell run-as "$pkg" rmdir "$private" || true
    fi
    rm -rf -- "$work"
}
trap cleanup EXIT
python3 scripts/prepare-compact-android-qa.py "$apk" "$work" | tee "$out/compact-catalog-input.json"
# Reinstall the exact already-built artifacts, no Gradle rebuild, no app data clear.
adb install -r -t "$apk"
adb install -r -t "$testapk"
adb shell am force-stop "$pkg"
# Reject a stale directory rather than touching any prior contents.
adb shell run-as "$pkg" mkdir "$private"
private_owned=true
for name in manifest.json blocks-64.bin blocks-128.bin blocks-512.bin; do
    # Binary stdin, no PTY and no cross-UID reads from shell-owned storage.
    adb shell -T "run-as $pkg sh -c 'cat > $private/$name'" < "$work/$name"
done
token="$(python3 -c 'import secrets; print(secrets.token_hex(16))')"
set +e
adb shell am instrument -w -r -e class com.dpsmpx.dplauncher.CompactCatalogAndroidTest -e dpDisposable true -e dpCompactCatalog true -e dpCompactToken "$token" "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee "$out/compact-catalog-instrumentation.txt"
codes=("${PIPESTATUS[@]}")
set -e
adb logcat -d -s DPCompactQA:I '*:S' | tee "$out/compact-catalog-android.txt"
[[ "${codes[0]}" == 0 && "${codes[1]}" == 0 ]]
grep -Eq '^[[:space:]]*OK \(1 test\)[[:space:]]*$' "$out/compact-catalog-instrumentation.txt"
if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED' "$out/compact-catalog-instrumentation.txt"; then exit 1; fi
grep -Fq "DP_COMPACT_ANDROID_PASS token=$token" "$out/compact-catalog-android.txt"
