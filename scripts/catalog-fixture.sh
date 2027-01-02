#!/usr/bin/env bash
# Install one controlled launcher package only on disposable CI emulators.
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
    android_jar="$sdk/platforms/android-36/android.jar"
    fixture_source="$(cd "$(dirname "$0")" && pwd)/fixtures/catalog/CatalogControlReceiver.java"
    tmp="$(mktemp -d)"
    trap 'rm -rf "$tmp"' EXIT
    cat > "$tmp/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.dpsmpx.dplauncher.qacatalog" android:versionCode="1" android:versionName="1">
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>
    <application android:testOnly="true" android:hasCode="true" android:label="DP Catalog QA Fixture" android:allowBackup="false">
        <!-- Permission-gated explicit broadcast; the receiver controls its own fixed aliases and test notifications. -->
        <receiver android:name=".CatalogControlReceiver" android:exported="true"
            android:permission="android.permission.DUMP"/>
        <service android:name=".TaskProbeService" android:exported="true"
            android:permission="android.permission.DUMP"/>
        <activity android:name=".FreeformProbeActivity" android:exported="true" android:enabled="false"
            android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation|keyboardHidden|uiMode|density"
            android:launchMode="singleTop" android:resizeableActivity="true"
            android:taskAffinity="com.dpsmpx.dplauncher.qacatalog.freeform">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity>
        <receiver android:name=".FreeformProbeActivity$Control" android:exported="true"
            android:permission="android.permission.DUMP"/>
        <activity android:name=".SplitProbeActivity" android:exported="true"
            android:permission="android.permission.DUMP" android:resizeableActivity="true"
            android:taskAffinity="com.dpsmpx.dplauncher.qacatalog.one"/>
        <activity android:name=".SplitProbeActivity$Second" android:exported="true"
            android:permission="android.permission.DUMP" android:resizeableActivity="true"
            android:taskAffinity="com.dpsmpx.dplauncher.qacatalog.two"/>
        <receiver android:name=".SplitProbeActivity$State" android:exported="true"
            android:permission="android.permission.DUMP"/>
        <activity android:name=".PipProbeActivity" android:exported="true"
            android:permission="android.permission.DUMP" android:launchMode="singleTask"
            android:taskAffinity="com.dpsmpx.dplauncher.qacatalog.pip"
            android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation|keyboardHidden|uiMode"
            android:resizeableActivity="true" android:supportsPictureInPicture="true"/>
        <receiver android:name=".PipProbeActivity$Control" android:exported="true"
            android:permission="android.permission.DUMP"/>
        <activity android:name="android.app.Activity" android:exported="false"/>
        <activity-alias android:name=".Alpha" android:targetActivity="android.app.Activity"
            android:exported="true" android:label="DP Catalog Fixture" android:icon="@android:drawable/ic_menu_add">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity-alias>
        <activity-alias android:name=".Beta" android:targetActivity="android.app.Activity"
            android:exported="true" android:label="DP Catalog Fixture" android:icon="@android:drawable/ic_menu_delete">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity-alias>
        <activity-alias android:name=".Gamma" android:targetActivity="android.app.Activity"
            android:exported="true" android:label="DP Catalog Alternate" android:icon="@android:drawable/ic_menu_info_details">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity-alias>
    </application>
</manifest>
XML
    # Synthetic moving square, 160x90 H.264 Baseline, 90 frames, silent.
    mkdir -p "$tmp/assets"
    base64 -d "${fixture_source%/*}/pip.mp4.b64" > "$tmp/assets/pip.mp4"
    "$tools/aapt2" link -A "$tmp/assets" -0 mp4 -I "$android_jar" --manifest "$tmp/AndroidManifest.xml" \
        --min-sdk-version 26 --target-sdk-version 35 -o "$tmp/raw.apk"
    mkdir -p "$tmp/classes" "$tmp/dex"
    javac -source 8 -target 8 -Xlint:-options -classpath "$android_jar" -d "$tmp/classes" "$fixture_source" "${fixture_source%/*}/TaskProbeService.java" "${fixture_source%/*}/PipProbeActivity.java" "${fixture_source%/*}/SplitProbeActivity.java" "${fixture_source%/*}/FreeformProbeActivity.java"
    "$tools/d8" --min-api 26 --lib "$android_jar" --output "$tmp/dex" \
        "$tmp/classes/com/dpsmpx/dplauncher/qacatalog/"*.class
    zip -q -j "$tmp/raw.apk" "$tmp/dex/classes.dex"
    "$tools/zipalign" -f 4 "$tmp/raw.apk" "$tmp/aligned.apk"
    keytool -genkeypair -keystore "$tmp/fixture.p12" -storetype PKCS12 -storepass onlyfortest \
        -keypass onlyfortest -alias fixture -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Disposable catalog fixture"
    "$tools/apksigner" sign --ks "$tmp/fixture.p12" --ks-pass pass:onlyfortest --ks-key-alias fixture \
        --out "$tmp/fixture.apk" "$tmp/aligned.apk"
    "$tools/apksigner" verify "$tmp/fixture.apk"
    # Keep this separate APK test-only. Its own UID changes the alias instead
    # of relying on shell package-manager mutation semantics across Android versions.
    adb install -t "$tmp/fixture.apk"
    ;;
*) echo "Unknown catalog fixture action" >&2; exit 2;;
esac
