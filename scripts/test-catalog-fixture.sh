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
    -A) test -s "$2/pip.mp4"; shift;;
    --manifest) grep -q 'android:supportsPictureInPicture="true"' "$2"; grep -q 'android:hasCode="true"' "$2"; grep -q 'android:name="android.permission.POST_NOTIFICATIONS"' "$2"; grep -q 'android:name=".TaskProbeService"' "$2"; grep -q 'android:name=".CatalogControlReceiver"' "$2"; grep -q 'android:permission="android.permission.DUMP"' "$2"; grep -q 'android:testOnly="true"' "$2"; grep -q 'android:name=".Alpha"' "$2"; grep -q 'android:name=".Beta"' "$2"; test "$(grep -c 'android:label="DP Catalog Fixture" android:icon=' "$2")" = 2; grep -q '@android:drawable/ic_menu_add' "$2"; grep -q '@android:drawable/ic_menu_delete' "$2"; grep -q 'android:name=".Gamma"' "$2"; grep -q 'android:label="DP Catalog Alternate"' "$2"; shift;;
    -o) touch "$2"; shift;;
    esac
    shift
done
SH
cat > "$work/bin/javac" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
echo 'javac' >> "$TRACE"
if [[ "${FAIL_JAVAC:-}" == true ]]; then exit 1; fi
out=""
source=""
while (($#)); do
    case "$1" in
    -d) out="$2"; shift;;
    */CatalogControlReceiver.java) source="$1";;
    esac
    shift
done
test -n "$out"
test -f "$source"
grep -q 'setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)' "$source"
grep -q 'Notification.VISIBILITY_SECRET' "$source"
grep -q 'manager.cancel(7100 + i)' "$source"
mkdir -p "$out/com/dpsmpx/dplauncher/qacatalog"
test -f "${source%/*}/TaskProbeService.java"
test -f "${source%/*}/PipProbeActivity.java"
test -f "${source%/*}/SplitProbeActivity.java"
test -f "${source%/*}/FreeformProbeActivity.java"
touch "$out/com/dpsmpx/dplauncher/qacatalog/CatalogControlReceiver.class"
touch "$out/com/dpsmpx/dplauncher/qacatalog/TaskProbeService.class"
SH
cat > "$ANDROID_SDK_ROOT/build-tools/36.0.0/d8" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
echo 'd8' >> "$TRACE"
out=""
while (($#)); do
    case "$1" in
    --min-api) test "$2" = 26; shift;;
    --output) out="$2"; shift;;
    *.class) test -f "$1";;
    esac
    shift
done
test -n "$out"
touch "$out/classes.dex"
SH
cat > "$work/bin/zip" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
echo 'zip dex' >> "$TRACE"
test "$1" = -q && test "$2" = -j
test -f "$3" && test -f "$4"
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
if FAIL_JAVAC=true run setup; then exit 1; fi
! grep -q 'd8\|adb install' "$TRACE"
: > "$TRACE"
run setup
for stage in 'aapt2' 'javac' 'd8' 'zip dex' 'zipalign' 'keytool' 'apksigner sign' 'apksigner verify' 'adb install '; do
    grep -q "^$stage" "$TRACE"
done
grep -q '^adb install -t ' "$TRACE"
! grep -q '^adb install -r' "$TRACE"
run cleanup
grep -q '^adb uninstall com.dpsmpx.dplauncher.qacatalog$' "$TRACE"
echo 'Catalog fixture guard and setup/cleanup tests passed (stubbed SDK and adb)'
