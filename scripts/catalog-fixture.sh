#!/usr/bin/env bash
# Install one controlled, code-free launcher package only on disposable CI emulators.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && $# == 1 ]] || { echo "Disposable emulator and setup/cleanup required" >&2; exit 2; }
[[ "$(adb get-serialno)" == emulator-* ]] || { echo "Refusing non-emulator" >&2; exit 2; }
pkg=com.dpsmpx.dplauncher.qacatalog
case "$1" in
cleanup)
    adb uninstall "$pkg"
    ;;
setup)
    # Never overwrite an existing package, even on an emulator.
    installed="$(adb shell pm list packages "$pkg" | tr -d '\r')"
    if grep -Fxq "package:$pkg" <<< "$installed"; then
        echo "Catalog fixture already installed; refusing replacement" >&2; exit 1
    fi
    sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Android SDK missing}}"
    tools="$sdk/build-tools/36.0.0"
    tmp="$(mktemp -d)"
    trap 'rm -rf "$tmp"' EXIT
    cat > "$tmp/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.dpsmpx.dplauncher.qacatalog" android:versionCode="1" android:versionName="1">
    <application android:testOnly="true" android:hasCode="false" android:label="DP Catalog QA Fixture" android:allowBackup="false">
        <activity android:name="android.app.Activity" android:exported="false"/>
        <activity-alias android:name=".Alpha" android:targetActivity="android.app.Activity"
            android:exported="true" android:label="DP Catalog Alpha">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity-alias>
        <activity-alias android:name=".Beta" android:targetActivity="android.app.Activity"
            android:exported="true" android:label="DP Catalog Beta">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity-alias>
    </application>
</manifest>
XML
    "$tools/aapt2" link -I "$sdk/platforms/android-36/android.jar" --manifest "$tmp/AndroidManifest.xml" \
        --min-sdk-version 26 --target-sdk-version 35 -o "$tmp/raw.apk"
    "$tools/zipalign" -f 4 "$tmp/raw.apk" "$tmp/aligned.apk"
    keytool -genkeypair -keystore "$tmp/fixture.p12" -storetype PKCS12 -storepass onlyfortest \
        -keypass onlyfortest -alias fixture -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Disposable catalog fixture"
    "$tools/apksigner" sign --ks "$tmp/fixture.p12" --ks-pass pass:onlyfortest --ks-key-alias fixture \
        --out "$tmp/fixture.apk" "$tmp/aligned.apk"
    "$tools/apksigner" verify "$tmp/fixture.apk"
    # The package manager permits shell to change individual components only
    # for test-only packages. Do not require root or grant privileged permissions.
    adb install -t "$tmp/fixture.apk"
    ;;
*) echo "Unknown catalog fixture action" >&2; exit 2;;
esac
