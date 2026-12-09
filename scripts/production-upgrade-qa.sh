#!/usr/bin/env bash
# Production APK compatibility gate. Runs only on an isolated CI emulator.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || exit 2
previous="${1:?previous release directory}"
candidate="${2:?candidate directory}"
pkg=com.dpsmpx.dplauncher
out=app/build/reports/production-upgrade
case "${DP_UPGRADE_BASELINE:-stable}" in
    stable) ;;
    prerelease) out="$out/prerelease" ;;
    dev56) out="$out/dev56" ;;
    dev57) out="$out/dev57" ;;
    dev58) out="$out/dev58" ;;
    *) echo "Unsupported baseline" >&2; exit 2 ;;
esac
mkdir -p "$out"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?SDK missing}}"
tools="$sdk/build-tools/36.0.0"
for kind in previous candidate; do
    dir="${!kind}"
    # Verify the exact named asset; do not execute arbitrary checksum filenames.
    python3 - "$dir" <<'PY'
import hashlib, json, pathlib, re, sys
d=pathlib.Path(sys.argv[1])
apk=d/"dp-launcher.apk"
meta=json.loads((d/"update.json").read_text())
digest=hashlib.sha256(apk.read_bytes()).hexdigest()
assert re.fullmatch(r"[a-f0-9]{64}  dp-launcher\.apk\n?", (d/"dp-launcher.apk.sha256").read_text())
assert (d/"dp-launcher.apk.sha256").read_text().split()[0]==digest
assert meta["schema"]==1 and meta["package"]=="com.dpsmpx.dplauncher"
assert meta["apk"]==apk.name and meta["size"]==apk.stat().st_size and meta["sha256"]==digest
assert type(meta["versionCode"]) is int and 0<meta["versionCode"]<=2147483647
assert meta["tag"]=="v"+meta["versionName"]
if (d/"tag.txt").exists(): assert (d/"tag.txt").read_text().strip()==meta["tag"]
PY
    "$tools/aapt" dump badging "$dir/dp-launcher.apk" > "$out/$kind-badging.txt"
    "$tools/apksigner" verify --verbose --print-certs "$dir/dp-launcher.apk" > "$out/$kind-signature.txt"
    grep -E '^Signer #[0-9]+ certificate SHA-256 digest:' "$out/$kind-signature.txt" | sed 's/^.*digest: //' | sort > "$out/$kind-digest.txt"
    test -s "$out/$kind-digest.txt"
    python3 - "$dir/update.json" "$out/$kind-badging.txt" <<'PY'
import json,pathlib,re,sys
m=json.loads(pathlib.Path(sys.argv[1]).read_text())
line=next(x for x in pathlib.Path(sys.argv[2]).read_text().splitlines() if x.startswith("package:"))
match=re.search(r"name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'",line)
assert match and (match[1],int(match[2]),match[3])==(m["package"],m["versionCode"],m["versionName"])
PY
done
diff -u "$out/previous-digest.txt" "$out/candidate-digest.txt"
old="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["versionCode"])' "$previous/update.json")"
new="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["versionCode"])' "$candidate/update.json")"
(( new > old ))
# Never overwrite an existing installation on this emulator; a clean device is required.
[[ -z "$(adb shell pm path "$pkg" | tr -d '\r')" ]]
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb install "$previous/dp-launcher.apk" | tee "$out/previous-install.txt"
grep -Fxq Success "$out/previous-install.txt"
adb shell am start -W -n "$pkg/.HomeActivity" | tr -d '\r' | tee "$out/previous-start.txt"
grep -Eq '^Status: ok' "$out/previous-start.txt"
adb shell dumpsys package "$pkg" > "$out/previous-package.txt"
grep -Eq "versionCode=$old([[:space:]]|$)" "$out/previous-package.txt"
adb shell am force-stop "$pkg"
adb install -r "$candidate/dp-launcher.apk" | tee "$out/candidate-install.txt"
grep -Fxq Success "$out/candidate-install.txt"
adb shell dumpsys package "$pkg" > "$out/candidate-package.txt"
grep -Eq "versionCode=$new([[:space:]]|$)" "$out/candidate-package.txt"
adb shell am start -W -n "$pkg/.HomeActivity" | tr -d '\r' | tee "$out/candidate-start.txt"
grep -Eq '^Status: ok' "$out/candidate-start.txt"
pid="$(adb shell pidof "$pkg" | tr -d '\r' | awk '{print $1}')"
[[ "$pid" =~ ^[0-9]+$ ]]
for i in {1..15}; do
    adb logcat -d --pid="$pid" -s DPLauncherPerf:I '*:S' > "$out/candidate-ready.txt"
    if grep -Eq 'ready_pre_draw_ms=[0-9]+' "$out/candidate-ready.txt"; then break; fi
    sleep 1
done
grep -Eq 'ready_pre_draw_ms=[0-9]+' "$out/candidate-ready.txt"
[[ "$(adb shell pidof "$pkg" | tr -d '\r' | awk '{print $1}')" == "$pid" ]]
api="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
python3 scripts/release_evidence.py record "$previous" "$candidate" "${DP_RELEASE_SHA:?source SHA required}" "${GITHUB_RUN_ID:?workflow run required}" "$api" "$out/evidence.json"
echo "Production-signed upgrade $old -> $new passed: matching signing certificates, real package replacement and ready HOME" | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
