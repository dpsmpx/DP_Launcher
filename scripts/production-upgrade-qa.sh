#!/usr/bin/env bash
# Production APK compatibility gate. Runs only on an isolated CI emulator.
set -euo pipefail
[[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || exit 2
qemu="$(adb shell getprop ro.kernel.qemu | tr -d '\r')"
if [[ "$qemu" != 1 ]]; then qemu="$(adb shell getprop ro.boot.qemu | tr -d '\r')"; fi
[[ "$qemu" == 1 ]] || { echo "Not a QEMU device" >&2; exit 2; }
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
# Do not leave a successful proof beside a failed or incomplete re-run.
rm -f "$out/evidence.json" "$out/summary.txt"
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
# Compare the actual installed base.apk with the artifact, not just versionCode.
# This project distributes one APK, not a split package. Reject ambiguous paths.
verify_installed(){
    local kind="$1" dir="$2" row installed expected digest actual extra
    row="$(adb shell pm path "$pkg" | tr -d '\r')"
    [[ "$row" =~ ^package:/data/app/[A-Za-z0-9._~+=/-]+/base\.apk$ ]] || {
        echo "Unexpected installed APK path ($kind)" >&2; return 1;
    }
    installed="${row#package:}"
    expected="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["sha256"])' "$dir/update.json")"
    adb shell sha256sum "$installed" | tr -d '\r' > "$out/$kind-installed-sha256.txt"
    read -r digest actual extra < "$out/$kind-installed-sha256.txt"
    [[ "$digest" == "$expected" && "$actual" == "$installed" && -z "$extra" ]] || {
        echo "Installed APK digest mismatch ($kind)" >&2; return 1;
    }
    [[ "$(wc -l < "$out/$kind-installed-sha256.txt")" -eq 1 ]]
}
single_pid(){
    local value
    value="$(adb shell pidof "$pkg" | tr -d '\r')" || return 1
    [[ "$value" =~ ^[1-9][0-9]*$ ]] || return 1
    printf '%s\n' "$value"
}
# Foreground evidence for historical releases (some predate the pre-draw marker).
# A first-run SetupActivity is a legitimate foreground screen on a clean install.
wait_foreground(){
    local kind="$1" pid="$2" attempt
    for attempt in {1..15}; do
        [[ "$(single_pid)" == "$pid" ]] || return 1
        adb shell dumpsys activity activities > "$out/$kind-foreground.txt"
        if grep -Eq '(mResumedActivity:|topResumedActivity=).* com\.dpsmpx\.dplauncher/((com\.dpsmpx\.dplauncher)?\.)?(HomeActivity|SetupActivity)([[:space:]}]|$)' "$out/$kind-foreground.txt"; then
            [[ "$(single_pid)" == "$pid" ]]
            return
        fi
        sleep 1
    done
    echo "No resumed launcher activity ($kind)" >&2
    return 1
}
# Never overwrite an existing installation on this emulator; a clean device is required.
[[ -z "$(adb shell pm path "$pkg" | tr -d '\r')" ]]
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb install "$previous/dp-launcher.apk" | tee "$out/previous-install.txt"
grep -Fxq Success "$out/previous-install.txt"
verify_installed previous "$previous"
adb shell am start -W -n "$pkg/.HomeActivity" | tr -d '\r' | tee "$out/previous-start.txt"
grep -Eq '^Status: ok' "$out/previous-start.txt"
adb shell dumpsys package "$pkg" > "$out/previous-package.txt"
grep -Eq "versionCode=$old([[:space:]]|$)" "$out/previous-package.txt"
old_pid="$(single_pid)"
wait_foreground previous "$old_pid"
printf '%s\n' "$old_pid" > "$out/previous-pid.txt"
adb shell am force-stop "$pkg"
# Archive the old process log, then establish a unique log boundary.
# Android 8 logd may refuse buffer clearing. Never depend on a global clear,
# and never accept a readiness marker from before this individual upgrade.
adb logcat -b main -d --pid="$old_pid" -s DPLauncherPerf:I '*:S' > "$out/previous-ready.txt"
fence="dp-upgrade-$(python3 -c 'import secrets; print(secrets.token_hex(16))')"
printf '%s\n' "$fence" > "$out/log-boundary.txt"
adb shell log -p i -t DPReleaseQA "$fence"
adb install -r "$candidate/dp-launcher.apk" | tee "$out/candidate-install.txt"
grep -Fxq Success "$out/candidate-install.txt"
verify_installed candidate "$candidate"
adb shell dumpsys package "$pkg" > "$out/candidate-package.txt"
grep -Eq "versionCode=$new([[:space:]]|$)" "$out/candidate-package.txt"
adb shell am start -W -n "$pkg/.HomeActivity" | tr -d '\r' | tee "$out/candidate-start.txt"
grep -Eq '^Status: ok' "$out/candidate-start.txt"
pid="$(single_pid)"
wait_foreground candidate "$pid"
for i in {1..15}; do
    [[ "$(single_pid)" == "$pid" ]]
    # Retain the fence and startup records in their log-buffer order.
    # Filtering only by PID would be unsafe if the old PID is reused.
    adb logcat -b main -d -v brief -s DPReleaseQA:I DPLauncherPerf:I '*:S' > "$out/candidate-log.txt"
    python3 - "$out/candidate-log.txt" "$fence" "$pid" > "$out/candidate-ready.txt" <<'PY'
import pathlib, re, sys
lines = pathlib.Path(sys.argv[1]).read_text(errors="replace").splitlines()
boundary = re.compile(r"^I/DPReleaseQA\s*\(\s*[0-9]+\s*\):\s*" + re.escape(sys.argv[2]) + r"\s*$")
matches = [i for i, line in enumerate(lines) if boundary.fullmatch(line)]
if len(matches) != 1:
    raise SystemExit("Missing or ambiguous unique production-upgrade log boundary")
candidate = re.compile(r"^I/DPLauncherPerf\s*\(\s*" + re.escape(sys.argv[3]) + r"\s*\):")
for line in lines[matches[0] + 1:]:
    if candidate.match(line):
        print(line)
PY
    if grep -Eq 'ready_pre_draw_ms=[0-9]+([[:space:]]|$)' "$out/candidate-ready.txt"; then break; fi
    sleep 1
done
[[ "$(grep -Ec 'ready_pre_draw_ms=[0-9]+([[:space:]]|$)' "$out/candidate-ready.txt" || true)" == 1 ]]
wait_foreground candidate "$pid"
printf '%s\n' "$pid" > "$out/candidate-pid.txt"
api="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
python3 scripts/release_evidence.py record "$previous" "$candidate" "${DP_RELEASE_SHA:?source SHA required}" "${GITHUB_RUN_ID:?workflow run required}" "$api" "$out/evidence.json"
echo "Production-signed upgrade $old -> $new passed: matching signing certificates, exact installed APK bytes, previous/candidate foreground and unique candidate readiness marker" | tee "$out/summary.txt"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
