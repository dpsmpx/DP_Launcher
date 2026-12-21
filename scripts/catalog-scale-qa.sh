#!/usr/bin/env bash
# Real, separately installed minimal APKs. No third-party downloads, no release keys.
set -euo pipefail
adb(){ timeout --kill-after=5s 120s adb "$@"; }
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && $# == 1 ]] || { echo "Disposable emulator and count required" >&2; exit 2; }
count="$1"
case "$count" in 50|200|500|2000) ;; *) echo "Unsupported scale" >&2; exit 2;; esac
serial="$(adb get-serialno)"
[[ "$serial" =~ ^emulator-[0-9]+$ ]] || { echo "Refusing non-emulator" >&2; exit 2; }
export ANDROID_SERIAL="$serial"
qemu="$(adb shell getprop ro.kernel.qemu | tr -d '\r')"
if [[ "$qemu" != 1 ]]; then qemu="$(adb shell getprop ro.boot.qemu | tr -d '\r')"; fi
[[ "$qemu" == 1 ]] || { echo "Not a QEMU device" >&2; exit 2; }
[[ "$(adb shell am get-current-user | tr -d '\r')" == 0 ]] || { echo "Primary user required" >&2; exit 2; }
prefix=com.dpsmpx.dplauncher.qascale.
pkg=com.dpsmpx.dplauncher
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
probe="$pkg.InstalledCatalogScaleTest#measureInstalledPackages"
out=app/build/reports/emulator-benchmark/installed-catalog-$count
mkdir -p "$out"
# Refuse even a retained uninstalled package in the reserved namespace.
namespace(){
    adb shell pm list packages -u | tr -d '\r' | awk -v p="package:$prefix" 'index($0,p)==1{print substr($0,9)}' | LC_ALL=C sort
}
existing="$(namespace)"
[[ -z "$existing" ]] || { echo "Reserved scale namespace already occupied" >&2; exit 1; }
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Android SDK missing}}"
tools="$sdk/build-tools/36.0.0"
jar="$sdk/platforms/android-36/android.jar"
tmp="$(mktemp -d)"
run_id="$(basename "$tmp" | tr -cd 'a-zA-Z0-9')"
[[ -n "$run_id" ]]
attempted=()
cleaned=false
cleanup(){
    local failed=0 name present
    # No broad uninstall: only exact names attempted by this invocation.
    if ! present="$(namespace)"; then return 1; fi
    for name in "${attempted[@]}"; do
        if grep -Fxq "$name" <<< "$present"; then
            adb uninstall "$name" >> "$out/cleanup.txt" 2>&1 || failed=1
        fi
    done
    if ! present="$(namespace)"; then failed=1
    elif [[ -n "$present" ]]; then printf '%s\n' "$present" >> "$out/cleanup.txt"; failed=1; fi
    if (( failed == 0 )); then cleaned=true; echo "Verified empty fixture namespace" >> "$out/cleanup.txt"; fi
    return "$failed"
}
on_exit(){
    local rc=$?
    trap - EXIT
    if [[ "$cleaned" != true ]]; then cleanup || { echo "Fixture cleanup failed; see $out/cleanup.txt" >&2; rc=1; }; fi
    rm -rf -- "$tmp"
    exit "$rc"
}
trap on_exit EXIT
: > "$out/cleanup.txt"
: > "$out/install.txt"
: > "$out/expected-packages.txt"
printf '%s\n' "$run_id" > "$out/run-id.txt"
rm -f "$out/cold-start.json" "$out/cold-start.tmp" "$out/summary.txt" "$out/install-summary.txt" "$out/installed-packages.txt" "$out/"*-records.txt
# The instrumentation APK may have been removed by Gradle's previous test runner.
adb install --no-incremental -r -t app/build/outputs/apk/debug/app-debug.apk | tr -d '\r' > "$out/target-install.txt"
adb install --no-incremental -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk | tr -d '\r' > "$out/test-install.txt"
grep -Fxq Success "$out/target-install.txt"
grep -Fxq Success "$out/test-install.txt"
phase(){
    local name="$1" expected="$2" records
    timeout --kill-after=5s 600s adb shell am instrument -w -r -e class "$probe" -e dpDisposable true -e dpCatalogScaleCount "$expected" -e dpCatalogScalePhase "$name" -e dpCatalogScaleRunId "$run_id" "$runner" \
        | tr -d '\r' | tee "$out/$name-instrumentation.txt"
    grep -Fq 'OK (1 test)' "$out/$name-instrumentation.txt"
    adb logcat -d -s DPLauncherCatalogScale:I '*:S' > "$out/$name-logcat.txt"
    records="$(grep -E "run_id=$run_id phase=$name sample=[123] fixture_packages=$expected personal_packages=[0-9]+ launchable_activities=[0-9]+ direct_query_us=[0-9]+ scan_us=[0-9]+ process_pss_kib=[0-9]+ platform_query_us=[0-9]+ grouping_us=[0-9]+ sort_us=[0-9]+ publish_us=[0-9]+ other_us=[0-9]+ alias_packages=[0-9]+ reused_groups=true$" "$out/$name-logcat.txt" || true)"
    printf '%s\n' "$records" > "$out/$name-records.txt"
    for sample in 1 2 3; do
        [[ "$(grep -c "run_id=$run_id phase=$name sample=$sample fixture_packages=$expected " "$out/$name-records.txt" || true)" == 1 ]]
    done
    cat "$out/$name-records.txt"
    if [[ "$name" == installed ]]; then
        grep -E "run_id=$run_id phase=category_lookup fixture_packages=$expected kind=(cold|warm) packages=[0-9]+ matches=[0-9]+ distinct_values=[0-9]+ distinct_objects=[0-9]+ batch_queries=[0-9]+ single_queries=0 elapsed_us=[0-9]+ cpu_valid=(true|false) cpu_us=[0-9]+ java_heap_bytes=[0-9]+ process_pss_kib=[0-9]+" "$out/$name-logcat.txt" > "$out/category-lookup-records.txt"
        [[ "$(wc -l < "$out/category-lookup-records.txt")" == 2 ]]
        for kind in cold warm; do
            [[ "$(grep -c "kind=$kind packages=" "$out/category-lookup-records.txt" || true)" == 1 ]]
        done
        cat "$out/category-lookup-records.txt"
        grep -E "run_id=$run_id phase=label_trial fixture_packages=$expected sample=[1-4] workers=[12] apps=[0-9]+ wall_us=[0-9]+ cpu_valid=(true|false) cpu_us=[0-9]+ process_pss_kib=[0-9]+ exact=true" "$out/$name-logcat.txt" > "$out/label-trial-records.txt"
        [[ "$(wc -l < "$out/label-trial-records.txt")" == 4 ]]
        for sample in 1 2 3 4; do
            workers=1
            if [[ "$sample" == 2 || "$sample" == 3 ]]; then workers=2; fi
            [[ "$(grep -c "sample=$sample workers=$workers " "$out/label-trial-records.txt" || true)" == 1 ]]
        done
        # All passes must describe the same bounded workload. A zero elapsed
        # microsecond value is allowed by integer truncation, not a fake speedup.
        awk '{
            apps=0; pss=0; valid=""; cpu=-1
            for(i=1;i<=NF;i++){
                if($i ~ /^apps=/){split($i,a,"="); apps=a[2]+0}
                if($i ~ /^process_pss_kib=/){split($i,a,"="); pss=a[2]+0}
                if($i ~ /^cpu_valid=/){split($i,a,"="); valid=a[2]}
                if($i ~ /^cpu_us=/){split($i,a,"="); cpu=a[2]+0}
            }
            if(apps<2 || apps>200 || pss<=0 || cpu<0 || (valid=="false" && cpu!=0) || (NR>1 && apps!=previous)) exit 1
            previous=apps
        }' "$out/label-trial-records.txt"
        cat "$out/label-trial-records.txt"
    fi
}
cold_script="$(cd "$(dirname "$0")" && pwd)/catalog_cold_start.py"
badging="$("$tools/aapt" dump badging app/build/outputs/apk/debug/app-debug.apk)"
code="$(sed -n "s/^package: name='com\.dpsmpx\.dplauncher' versionCode='\([0-9]*\)'.*/\1/p" <<< "$badging")"
[[ "$code" =~ ^[1-9][0-9]*$ ]]
cold(){
    python3 "$cold_script" "$out" "$1" "$count" "$code" | tee -a "$out/cold-start.txt"
}
: > "$out/cold-start.txt"
phase baseline 0
cold baseline
keytool -genkeypair -keystore "$tmp/fixture.p12" -storetype PKCS12 -storepass onlyfortest \
    -keypass onlyfortest -alias fixture -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Disposable scale fixture" > "$out/keytool.txt" 2>&1
start=$SECONDS
for ((i=1;i<=count;i++)); do
    printf -v suffix 'p%04d' "$i"
    name="$prefix$suffix"
    cat > "$tmp/AndroidManifest.xml" <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$name" android:versionCode="1">
    <application android:hasCode="false" android:testOnly="true" android:allowBackup="false" android:label="DP Scale $suffix">
        <activity android:name="android.app.Activity" android:exported="true" android:label="DP Scale $suffix">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity>
    </application>
</manifest>
XML
    "$tools/aapt2" link -I "$jar" --manifest "$tmp/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 -o "$tmp/raw.apk"
    "$tools/zipalign" -f 4 "$tmp/raw.apk" "$tmp/aligned.apk"
    "$tools/apksigner" sign --ks "$tmp/fixture.p12" --ks-pass pass:onlyfortest --ks-key-alias fixture --out "$tmp/fixture.apk" "$tmp/aligned.apk"
    "$tools/apksigner" verify "$tmp/fixture.apk"
    attempted+=("$name")
    printf '%s\n' "$name" >> "$out/expected-packages.txt"
    # No -r: replacement of an existing package is not permitted.
    # ADB can print a completion timing after Success, particularly on API35.
    # Check only this invocation's output AND its exit status; never reuse an
    # earlier successful line. Disable incremental installs for comparable runs.
    printf 'package=%s\n' "$name" | tee -a "$out/install.txt"
    if ! adb install --no-incremental -t "$tmp/fixture.apk" 2>&1 | tr -d '\r' | tee "$tmp/install-result.txt" | tee -a "$out/install.txt"; then
        echo "ADB install command failed: $name" >&2
        exit 1
    fi
    if ! grep -Fxq Success "$tmp/install-result.txt" || grep -Eq '(^Failure|^adb: failed)' "$tmp/install-result.txt"; then
        echo "ADB did not confirm successful installation: $name" >&2
        exit 1
    fi
    rm -f "$tmp/raw.apk" "$tmp/aligned.apk" "$tmp/fixture.apk" "$tmp/fixture.apk.idsig"
done
printf 'fixture_packages=%s install_wall_seconds=%s\n' "$count" "$((SECONDS-start))" | tee "$out/install-summary.txt"
namespace > "$out/installed-packages.txt"
diff -u "$out/expected-packages.txt" "$out/installed-packages.txt"
phase installed "$count"
# UI test uses the real installed catalog before cleanup, not injected entries.
ui_probe="$pkg.HomeGestureTest#installedCatalogSearchScale"
ui_rc=0
timeout --kill-after=5s 600s adb shell am instrument -w -r -e class "$ui_probe" -e dpDisposable true -e dpCatalogScaleCount "$count" -e dpCatalogScalePhase ui -e dpCatalogScaleRunId "$run_id" "$runner" \
    | tr -d '\r' | tee "$out/ui-instrumentation.txt" || ui_rc=$?
# Always retain real per-run logs, even if instrumentation fails before the
# final record. A failed command or test still fails the workflow.
adb logcat -d -s DPLauncherCatalogScale:I '*:S' > "$out/ui-logcat.txt"
grep -F "run_id=$run_id phase=event_command " "$out/ui-logcat.txt" || true
if (( ui_rc != 0 )) || ! grep -Fq 'OK (1 test)' "$out/ui-instrumentation.txt"; then
    grep -F "run_id=$run_id " "$out/ui-logcat.txt" || true
    exit 1
fi
grep -E "run_id=$run_id phase=ui fixture_packages=$count broad_request_us=[0-9]+ broad_ready_wait_ms=[0-9]+ warm_request_us=[0-9]+ scroll_request_us=[0-9]+ narrow_request_us=[0-9]+ attached=[0-9]+ last_bound=true process_pss_kib=[0-9]+" "$out/ui-logcat.txt" > "$out/ui-records.txt"
[[ "$(wc -l < "$out/ui-records.txt")" == 1 ]]
cat "$out/ui-records.txt"
# This is the first HOME in the installed-catalog UI test, not a paired cold launch.
grep -F "run_id=$run_id phase=loading " "$out/ui-logcat.txt" > "$out/loading-records.txt"
[[ "$(wc -l < "$out/loading-records.txt")" == 1 ]]
grep -Eq "phase=loading fixture_packages=$count ready_ms=[1-9][0-9]* loading_frame_v1 state=(allowed|unseen) reused=[01] worker_offset_ms=[0-9]+ pre_offset_ms=(-1|[0-9]+) dispatch_ms=[0-9]+ main_cpu_us=(-1|[0-9]+) pre_to_entry_cpu_us=(-1|[0-9]+) dispatch_process_cpu_ms=(-1|[0-9]+)$" "$out/loading-records.txt"
cat "$out/loading-records.txt"
# Require exactly one record per repetition and kind; no stale samples or omissions.
grep -E "run_id=$run_id phase=ui_sample fixture_packages=$count kind=(broad|narrow) sample=[1-5] request_us=[0-9]+ match_us=[0-9]+ projection_us=[0-9]+ publish_us=[0-9]+ ready_wait_ms=[0-9]+" "$out/ui-logcat.txt" > "$out/ui-sample-records.txt"
[[ "$(wc -l < "$out/ui-sample-records.txt")" == 10 ]]
for kind in broad narrow; do
    for sample in 1 2 3 4 5; do
        [[ "$(grep -c "kind=$kind sample=$sample " "$out/ui-sample-records.txt" || true)" == 1 ]]
    done
done
cat "$out/ui-sample-records.txt"
# Both real package-state phases are required, not inferred from UI samples.
grep -E "run_id=$run_id phase=event_burst fixture_packages=$count mode=(immediate|batched) kind=(disable|restore) changed_packages=8 callbacks=[0-9]+ eligible=[0-9]+ merged=[0-9]+ scans=[0-9]+ published=[0-9]+ discarded=[0-9]+ metadata_started=[0-9]+ metadata_completed=[0-9]+ early_aborted=[0-9]+ attempts=[0-9]+ pre_scan_skipped=[0-9]+ cpu_samples=[0-9]+ worker_cpu_us=[0-9]+ worker_wall_us=[0-9]+ elapsed_ms=[0-9]+" "$out/ui-logcat.txt" > "$out/event-burst-records.txt"
[[ "$(wc -l < "$out/event-burst-records.txt")" == 4 ]]
for mode in immediate batched; do
    for kind in disable restore; do
        [[ "$(grep -c "mode=$mode kind=$kind changed_packages=8 " "$out/event-burst-records.txt" || true)" == 1 ]]
    done
done
cat "$out/event-burst-records.txt"
# Preserve the independent first HOME inside the UI test. Only now let
# ordinary launches reconcile the installed packages in this workspace.
cold installed
cleanup
phase recovered 0
cold recovered
echo "Installed catalog fixture: $count distinct APKs, exact enumeration and cleanup verified." | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    { echo "### Installed catalog: $count controlled APKs (emulator, not physical-device acceptance)"; echo '~~~text'; cat "$out/"*-records.txt; cat "$out/install-summary.txt" "$out/cold-start.txt"; echo '~~~'; } >> "$GITHUB_STEP_SUMMARY"
fi
