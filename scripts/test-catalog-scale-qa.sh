#!/usr/bin/env bash
# Host regression with fake SDK/adb. No real device or APK measurements.
set -euo pipefail
script="$(cd "$(dirname "$0")" && pwd)/catalog-scale-qa.sh"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cd "$work"
export TRACE="$work/trace" STATE="$work/state" LOG="$work/log"
export ANDROID_SDK_ROOT="$work/sdk" PATH="$work/bin:$PATH"
mkdir -p bin "$ANDROID_SDK_ROOT/build-tools/36.0.0" "$ANDROID_SDK_ROOT/platforms/android-36"
: > "$TRACE"; : > "$STATE"; : > "$LOG"
cat > bin/adb <<'SH'
#!/usr/bin/env bash
set -euo pipefail
echo "adb $*" >> "$TRACE"
case "$1" in
get-serialno) echo "${SERIAL:-emulator-5554}";;
shell)
    case "$2" in
    getprop) echo "${QEMU:-1}";;
    pm) [[ "${FAIL_LIST:-}" != true ]] || exit 1; sed 's/^/package:/' "$STATE";;
    am)
        if [[ "$3" == get-current-user ]]; then echo "${USER_ID:-0}"; exit; fi
        phase=""; count=""; run_id=""
        while (($#)); do
            case "$1" in
            dpCatalogScalePhase) phase="$2"; shift;;
            dpCatalogScaleCount) count="$2"; shift;;
            dpCatalogScaleRunId) run_id="$2"; shift;;
            esac
            shift
        done
        [[ "$(wc -l < "$STATE" | tr -d ' ')" == "$count" ]]
        [[ -n "$run_id" ]]
        if [[ "$phase" == ui ]]; then
            if [[ "${FAIL_UI:-}" == true ]]; then
                echo "run_id=$run_id phase=event_command kind=disable-user package=com.dpsmpx.dplauncher.qascale.p0001 output=partial" >> "$LOG"
                echo 'FAILURES!!!'
                exit 1
            fi
            loading="run_id=$run_id phase=loading fixture_packages=$count ready_ms=140 loading_frame_v1 state=allowed reused=1 worker_offset_ms=42 pre_offset_ms=38 dispatch_ms=2 main_cpu_us=2000 pre_to_entry_cpu_us=50 dispatch_process_cpu_ms=1"
            if [[ "${MISSING_FRAME:-}" != true ]]; then echo "$loading" >> "$LOG"; fi
            if [[ "${DOUBLE_FRAME:-}" == true ]]; then echo "$loading" >> "$LOG"; fi
            echo "run_id=$run_id phase=ui fixture_packages=$count broad_request_us=12 broad_ready_wait_ms=34 warm_request_us=5 scroll_request_us=6 narrow_request_us=7 attached=8 last_bound=true process_pss_kib=1000" >> "$LOG"
            for kind in broad narrow; do
                for i in 1 2 3 4 5; do
                    echo "run_id=$run_id phase=ui_sample fixture_packages=$count kind=$kind sample=$i request_us=12 match_us=3 projection_us=2 publish_us=4 ready_wait_ms=5" >> "$LOG"
                done
            done
            for mode in immediate batched; do
                for kind in disable restore; do
                    if [[ "$mode" == immediate ]]; then merged=0; scans=8; else merged=7; scans=1; fi
                    echo "run_id=$run_id phase=event_burst fixture_packages=$count mode=$mode kind=$kind changed_packages=8 callbacks=8 eligible=8 merged=$merged scans=$scans published=$scans discarded=0 metadata_started=$scans metadata_completed=$scans early_aborted=0 attempts=$scans pre_scan_skipped=0 cpu_samples=$scans worker_cpu_us=1000 worker_wall_us=2000 elapsed_ms=120" >> "$LOG"
                done
            done
        else
        for i in 1 2 3; do echo "run_id=$run_id phase=$phase sample=$i fixture_packages=$count personal_packages=99 launchable_activities=100 direct_query_us=10 scan_us=20 process_pss_kib=1000 platform_query_us=12 grouping_us=3 sort_us=1 publish_us=1 other_us=3 alias_packages=1 reused_groups=true" >> "$LOG"; done
        if [[ "$phase" == installed ]]; then
            for kind in cold warm; do
                if [[ "$kind" == cold ]]; then queries=1; else queries=0; fi
                echo "run_id=$run_id phase=category_lookup fixture_packages=$count kind=$kind packages=99 matches=3 distinct_values=2 distinct_objects=2 batch_queries=$queries single_queries=0 elapsed_us=100 cpu_valid=true cpu_us=50 java_heap_bytes=1024 process_pss_kib=1000" >> "$LOG"
            done
            for i in 1 2 3 4; do
                workers=1
                if [[ "$i" == 2 || "$i" == 3 ]]; then workers=2; fi
                if [[ "${MISSING_LABEL_SAMPLE:-}" == "$i" ]]; then continue; fi
                if [[ "${WRONG_LABEL_WORKER:-}" == "$i" ]]; then workers=$((3-workers)); fi
                apps=99; valid=true; cpu=50; pss=1000
                if [[ "${WRONG_LABEL_COUNT:-}" == "$i" ]]; then apps=98; fi
                if [[ "${INVALID_LABEL_CPU:-}" == "$i" ]]; then valid=false; fi
                if [[ "${INVALID_LABEL_PSS:-}" == "$i" ]]; then pss=0; fi
                echo "run_id=$run_id phase=label_trial fixture_packages=$count sample=$i workers=$workers apps=$apps wall_us=100 cpu_valid=$valid cpu_us=$cpu process_pss_kib=$pss exact=true" >> "$LOG"
                if [[ "${DUPLICATE_LABEL_SAMPLE:-}" == "$i" ]]; then record="$(tail -n 1 "$LOG")"; printf '%s\n' "$record" >> "$LOG"; fi
            done
        fi
        fi
        echo 'OK (1 test)'
        ;;
    esac;;
install)
    [[ "$2" == --no-incremental ]]; shift
    if [[ "$2" == -r ]]; then echo Success; exit; fi
    [[ "$2" == -t ]]
    name="$(cat "$3")"
    if [[ "${FAIL_PACKAGE:-}" == "$name" ]]; then echo 'Failure [INSTALL_FAILED_TEST]'; exit 1; fi
    if [[ "${NO_SUCCESS_PACKAGE:-}" == "$name" ]]; then echo 'Install command complete in 94 ms'; exit 0; fi
    if [[ "${FALSE_SUCCESS_PACKAGE:-}" == "$name" ]]; then echo Success; exit 1; fi
    echo "$name" >> "$STATE"
    echo Success
    echo 'Install command complete in 94 ms';;
uninstall)
    grep -Fxq "$2" "$STATE"
    grep -Fxv "$2" "$STATE" > "$STATE.tmp" || true
    mv "$STATE.tmp" "$STATE"
    echo Success;;
logcat) cat "$LOG";;
esac
SH
# The collector and real launch parsing are tested separately in Python.
cat > bin/python3 <<'SH'
#!/usr/bin/env bash
set -euo pipefail
[[ "$1" == */catalog_cold_start.py && -f "$1" && "$4" == 50 && "$5" == 230 ]]
[[ "$ANDROID_SERIAL" == emulator-5554 ]]
expected=0
if [[ "$3" == installed ]]; then expected=50; test -s "$2/ui-records.txt"; fi
[[ "$(wc -l < "$STATE" | tr -d ' ')" == "$expected" ]]
test -s "$2/$3-records.txt"
echo "cold $3" >> "$TRACE"
if [[ "${FAIL_COLD:-}" == "$3" ]]; then exit 1; fi
echo "test $3"
SH
cat > "$ANDROID_SDK_ROOT/build-tools/36.0.0/aapt" <<'SH'
#!/usr/bin/env bash
[[ "$1" == dump && "$2" == badging ]] || exit 1
echo "package: name='com.dpsmpx.dplauncher' versionCode='230' versionName='test'"
SH
cat > bin/keytool <<'SH'
#!/usr/bin/env bash
while (($#)); do if [[ "$1" == -keystore ]]; then touch "$2"; exit; fi; shift; done
exit 1
SH
cat > "$ANDROID_SDK_ROOT/build-tools/36.0.0/aapt2" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
manifest=""; out=""
while (($#)); do
    case "$1" in --manifest) manifest="$2"; shift;; -o) out="$2"; shift;; esac
    shift
done
grep -q 'android:testOnly="true"' "$manifest"
grep -q 'android:hasCode="false"' "$manifest"
grep -q 'android.intent.category.LAUNCHER' "$manifest"
sed -n 's/.*package="\([^"]*\)".*/\1/p' "$manifest" > "$out"
SH
cat > "$ANDROID_SDK_ROOT/build-tools/36.0.0/zipalign" <<'SH'
#!/usr/bin/env bash
cp "$3" "$4"
SH
cat > "$ANDROID_SDK_ROOT/build-tools/36.0.0/apksigner" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
if [[ "$1" == verify ]]; then test -s "$2"; exit; fi
out=""
while (($#)); do
    if [[ "$1" == --out ]]; then out="$2"; shift; else input="$1"; fi
    shift
done
cp "$input" "$out"
SH
chmod +x bin/* "$ANDROID_SDK_ROOT/build-tools/36.0.0/"*
run(){ DP_DISPOSABLE_EMULATOR=true bash "$script" "$@"; }
if DP_DISPOSABLE_EMULATOR=false bash "$script" 50; then exit 1; fi
if run 51; then exit 1; fi
if SERIAL=physical run 50; then exit 1; fi
if QEMU=0 run 50; then exit 1; fi
if USER_ID=10 run 50; then exit 1; fi
if FAIL_LIST=true run 50; then exit 1; fi
! grep -q '^adb install' "$TRACE"
echo com.dpsmpx.dplauncher.qascale.p9999 > "$STATE"
if run 50; then exit 1; fi
grep -Fxq com.dpsmpx.dplauncher.qascale.p9999 "$STATE"
! grep -q '^adb uninstall' "$TRACE"
: > "$STATE"; : > "$LOG"
if FAIL_PACKAGE=com.dpsmpx.dplauncher.qascale.p0003 run 50; then exit 1; fi
test ! -s "$STATE"
# A previous package's Success cannot hide a missing acknowledgement or a nonzero exit.
: > "$LOG"
if NO_SUCCESS_PACKAGE=com.dpsmpx.dplauncher.qascale.p0003 run 50; then exit 1; fi
test ! -s "$STATE"
: > "$LOG"
if FALSE_SUCCESS_PACKAGE=com.dpsmpx.dplauncher.qascale.p0003 run 50; then exit 1; fi
test ! -s "$STATE"
# The label experiment is mandatory: reject incomplete, duplicated and wrong-order evidence.
for failure in MISSING_LABEL_SAMPLE DUPLICATE_LABEL_SAMPLE WRONG_LABEL_WORKER WRONG_LABEL_COUNT INVALID_LABEL_CPU INVALID_LABEL_PSS; do
    : > "$LOG"
    if env "$failure=2" DP_DISPOSABLE_EMULATOR=true bash "$script" 50; then exit 1; fi
    test ! -s "$STATE"
    test ! -e app/build/reports/emulator-benchmark/installed-catalog-50/summary.txt
done
# A failing UI test still keeps per-run command diagnostics and cleans APKs.
for failure in MISSING_FRAME DOUBLE_FRAME; do
    if env "$failure=true" DP_DISPOSABLE_EMULATOR=true bash "$script" 50; then exit 1; fi
    test ! -s "$STATE"
    test ! -e app/build/reports/emulator-benchmark/installed-catalog-50/summary.txt
done
if FAIL_UI=true run 50; then exit 1; fi
test ! -s "$STATE"
failed_out=app/build/reports/emulator-benchmark/installed-catalog-50
grep -q 'phase=event_command.*output=partial' "$failed_out/ui-logcat.txt"
grep -q 'FAILURES!!!' "$failed_out/ui-instrumentation.txt"
test ! -e "$failed_out/summary.txt"
# A cold-measurement failure still removes installed fixtures and never
# reuses a previous complete report.
echo stale > "$failed_out/cold-start.json"
if FAIL_COLD=installed run 50; then exit 1; fi
test ! -s "$STATE"
test ! -e "$failed_out/summary.txt"
test ! -e "$failed_out/cold-start.json"
# Keep stale records to verify per-run isolation.
: > "$TRACE"
run 50
test ! -s "$STATE"
[[ "$(grep '^cold ' "$TRACE" | paste -sd,)" == 'cold baseline,cold installed,cold recovered' ]]
[[ "$(grep -c '^adb install --no-incremental -t ' "$TRACE")" == 50 ]]
[[ "$(grep -c '^adb uninstall ' "$TRACE")" == 50 ]]
out=app/build/reports/emulator-benchmark/installed-catalog-50
for phase in baseline installed recovered; do [[ "$(wc -l < "$out/$phase-records.txt")" == 3 ]]; done
grep -q 'fixture_packages=50' "$out/installed-records.txt"
[[ "$(wc -l < "$out/category-lookup-records.txt")" == 2 ]]
for kind in cold warm; do [[ "$(grep -c "kind=$kind packages=" "$out/category-lookup-records.txt")" == 1 ]]; done
[[ "$(wc -l < "$out/label-trial-records.txt")" == 4 ]]
for sample in 1 2 3 4; do
    workers=1
    if [[ "$sample" == 2 || "$sample" == 3 ]]; then workers=2; fi
    [[ "$(grep -c "sample=$sample workers=$workers " "$out/label-trial-records.txt")" == 1 ]]
done
[[ "$(wc -l < "$out/ui-records.txt")" == 1 ]]
grep -q 'phase=ui fixture_packages=50' "$out/ui-records.txt"
[[ "$(wc -l < "$out/loading-records.txt")" == 1 ]]
grep -q 'phase=loading fixture_packages=50 ready_ms=140 loading_frame_v1 state=allowed' "$out/loading-records.txt"
[[ "$(wc -l < "$out/ui-sample-records.txt")" == 10 ]]
for kind in broad narrow; do [[ "$(grep -c "kind=$kind " "$out/ui-sample-records.txt")" == 5 ]]; done
[[ "$(wc -l < "$out/event-burst-records.txt")" == 4 ]]
for mode in immediate batched; do
    for kind in disable restore; do [[ "$(grep -c "mode=$mode kind=$kind changed_packages=8 " "$out/event-burst-records.txt")" == 1 ]]; done
done
grep -q 'Install command complete in 94 ms' "$out/install.txt"
grep -q 'Verified empty fixture namespace' "$out/cleanup.txt"
echo 'PASS: scale guards, ADB multiline acknowledgement, failure cleanup, exact package set and run-scoped samples (stubbed SDK/adb)'
