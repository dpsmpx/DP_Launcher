#!/usr/bin/env bash
# Test the actual transfer/evidence script with command stubs, never a device.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT
cd "$work"
mkdir -p scripts bin app/build/outputs/apk/debug app/build/outputs/apk/androidTest/debug
cp "$root/scripts/compact-catalog-android-qa.sh" scripts/
touch app/build/outputs/apk/debug/app-debug.apk app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
export TRACE="$work/trace" TOKEN_FILE="$work/token" DEVICE="$work/device" PATH="$work/bin:$PATH"
mkdir "$DEVICE"
cat > scripts/prepare-compact-android-qa.py <<'PY'
import pathlib, sys
p=pathlib.Path(sys.argv[2])
(p/"manifest.json").write_bytes(b"{}")
(p/"blocks-64.bin").write_bytes(bytes(range(256))*2+b"\x00\xff")
(p/"blocks-128.bin").write_bytes(bytes(range(256))*3)
(p/"blocks-512.bin").write_bytes(bytes(range(255,-1,-1))*5)
print("{}")
PY
cat > bin/adb <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
echo "$*" >> "$TRACE"
case "$1" in
get-serialno) echo "${SERIAL:-emulator-5554}";;
install) echo Success;;
shell)
    if [[ "$2" == -T ]]; then
        case "$3" in
          *manifest.json*) name=manifest.json;;
          *blocks-64.bin*) name=blocks-64.bin;;
          *blocks-128.bin*) name=blocks-128.bin;;
          *blocks-512.bin*) name=blocks-512.bin;;
          *) exit 91;;
        esac
        [[ "${FAIL_TRANSFER:-}" != "$name" ]] || exit 92
        cat > "$DEVICE/private/$name"
    elif [[ "$2" == run-as ]]; then
        case "$4" in
        mkdir) mkdir "$DEVICE/private";;
        rm) rm -f "$DEVICE/private/"{manifest.json,blocks-64.bin,blocks-128.bin,blocks-512.bin,source.sqlite};;
        rmdir) rmdir "$DEVICE/private";;
        *) exit 93;;
        esac
    elif [[ "$2" == am && "$3" == instrument ]]; then
        while [[ $# -gt 1 && "$1" != dpCompactToken ]]; do shift; done
        [[ "$1" == dpCompactToken ]]
        printf '%s' "$2" > "$TOKEN_FILE"
        python3 - "$DEVICE/private" <<'PY'
import pathlib,sys
p=pathlib.Path(sys.argv[1])
assert (p/"manifest.json").read_bytes()==b"{}"
assert (p/"blocks-64.bin").read_bytes()==bytes(range(256))*2+b"\x00\xff"
assert (p/"blocks-128.bin").read_bytes()==bytes(range(256))*3
assert (p/"blocks-512.bin").read_bytes()==bytes(range(255,-1,-1))*5
PY
        echo 'OK (1 test)'
        if [[ "${FAIL_INSTRUMENT:-}" == true ]]; then echo 'FAILURES!!!'; fi
        exit "${INSTRUMENT_RC:-0}"
    elif [[ "$2" == am && "$3" == force-stop ]]; then :
    else exit 94
    fi;;
logcat)
    token="$(cat "$TOKEN_FILE")"
    if [[ "${STALE_TOKEN:-}" == true ]]; then token=00000000000000000000000000000000; fi
    echo "DP_COMPACT_ANDROID_PASS token=$token api=26 rows=3456994"
    ;;
*) exit 95;;
esac
EOF
chmod +x bin/adb
run(){ DP_DISPOSABLE_EMULATOR=true bash scripts/compact-catalog-android-qa.sh; }
: > "$TRACE"
run
test ! -e "$DEVICE/private"
grep -Fq 'DP_COMPACT_ANDROID_PASS' app/build/reports/emulator-benchmark/compact-catalog-android.txt
grep -Fq 'shell -T run-as' "$TRACE"
: > "$TRACE"
if SERIAL=physical-device run; then exit 1; fi
if grep -q '^install' "$TRACE"; then exit 1; fi
mkdir "$DEVICE/private"
printf keep > "$DEVICE/private/unrelated"
if run; then exit 1; fi
[[ "$(cat "$DEVICE/private/unrelated")" == keep ]]
rm "$DEVICE/private/unrelated"
rmdir "$DEVICE/private"
: > "$TRACE"
for failed_file in blocks-64.bin blocks-128.bin blocks-512.bin; do
    : > "$TRACE"
    if FAIL_TRANSFER="$failed_file" run; then exit 1; fi
    test ! -e "$DEVICE/private"
    if grep -q 'am instrument' "$TRACE"; then exit 1; fi
done
for mode in stale failure exitcode; do
    case "$mode" in
    stale) if STALE_TOKEN=true run; then exit 1; fi;;
    failure) if FAIL_INSTRUMENT=true run; then exit 1; fi;;
    exitcode) if INSTRUMENT_RC=1 run; then exit 1; fi;;
    esac
    test ! -e "$DEVICE/private"
done
echo 'PASS compact catalog transfer, exact binary input, failure cleanup and run-scoped evidence (stubbed adb)'
