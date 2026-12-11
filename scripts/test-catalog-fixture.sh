#!/usr/bin/env bash
# Exercise guard, setup/sign/verify/install and cleanup paths without an emulator.
set -euo pipefail
script="$(cd "$(dirname "$0")" && pwd)/catalog-fixture.sh"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
export TRACE="$work/trace"
export ANDROID_SDK_ROOT="$work/sdk"
export PATH="$work/bin:$PATH"
mkdir -p "$work/bin" "$ANDROID_SDK_ROOT/build-tools/36.0.0" "$ANDROID_SDK_ROOT/platforms/android-36"
cat > "$work/bin/adb" <<'SH'
#!/usr/bin/env bash
echo "adb $*" >> "$TRACE"
case "$1" in
get-serialno) echo "${SERIAL:-emulator-5554}";;
shell) printf '%s\n' "${INSTALLED:-}";;
install) test "$2" = -t && test -f "$3";;
uninstall) test "$2" = com.dpsmpx.dplauncher.qacatalog;;
esac
SH
cat > "$work/bin/keytool" <<'SH'
#!/usr/bin/env bash
echo "keytool" >> "$TRACE"
while (($#)); do
    if [[ "$1" == -keystore ]]; then touch "$2"; exit; fi
    shift
done
exit 1
SH
cat > "$ANDROID_SDK_ROOT/build-tools/36.0.0/aapt2" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
echo 'aapt2' >> "$TRACE"
while (($#)); do
    case "$1" in
    --manifest) grep -q 'android:testOnly="true"' "$2"; grep -q 'android:name=".Alpha"' "$2"; grep -q 'android:name=".Beta"' "$2"; shift;;
    -o) touch "$2"; shift;;
    esac
    shift
done
SH
cat > "$ANDROID_SDK_ROOT/build-tools/36.0.0/zipalign" <<'SH'
#!/usr/bin/env bash
echo 'zipalign' >> "$TRACE"
cp "$3" "$4"
SH
cat > "$ANDROID_SDK_ROOT/build-tools/36.0.0/apksigner" <<'SH'
#!/usr/bin/env bash
echo "apksigner $1" >> "$TRACE"
if [[ "$1" == verify ]]; then test -f "$2"; exit; fi
while (($#)); do
    if [[ "$1" == --out ]]; then touch "$2"; exit; fi
    shift
done
exit 1
SH
chmod +x "$work/bin/"* "$ANDROID_SDK_ROOT/build-tools/36.0.0/"*
run(){ DP_DISPOSABLE_EMULATOR=true bash "$script" "$@"; }
: > "$TRACE"
if DP_DISPOSABLE_EMULATOR=false bash "$script" setup; then exit 1; fi
test ! -s "$TRACE"
if SERIAL=physical-device run setup; then exit 1; fi
! grep -q 'aapt2\|adb install' "$TRACE"
: > "$TRACE"
if INSTALLED=package:com.dpsmpx.dplauncher.qacatalog run setup; then exit 1; fi
! grep -q 'aapt2\|adb install\|adb uninstall' "$TRACE"
: > "$TRACE"
run setup
for stage in 'aapt2' 'zipalign' 'keytool' 'apksigner sign' 'apksigner verify' 'adb install '; do
    grep -q "^$stage" "$TRACE"
done
grep -q '^adb install -t ' "$TRACE"
! grep -q '^adb install -r' "$TRACE"
run cleanup
grep -q '^adb uninstall com.dpsmpx.dplauncher.qacatalog$' "$TRACE"
echo 'Catalog fixture guard and setup/cleanup tests passed (stubbed SDK and adb)'
