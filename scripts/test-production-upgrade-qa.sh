#!/usr/bin/env bash
# Exercise the real upgrade shell gate with fake device/tools; no APK signing or device mutation.
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="$(mktemp -d)"
trap 'rm -rf "$root"' EXIT
cd "$root"
mkdir -p bin sdk/build-tools/36.0.0 scripts old new
cp "$here/production-upgrade-qa.sh" "$here/release_evidence.py" scripts/
python3 - <<'PY'
import hashlib,json,pathlib
for folder,tag,code in (("old","v0.1.5",125),("new","v0.3.0-dev.174",174)):
    d=pathlib.Path(folder); payload=folder.encode(); digest=hashlib.sha256(payload).hexdigest()
    (d/"dp-launcher.apk").write_bytes(payload)
    (d/"dp-launcher.apk.sha256").write_text(digest+"  dp-launcher.apk\n")
    (d/"update.json").write_text(json.dumps(dict(schema=1,package="com.dpsmpx.dplauncher",
        apk="dp-launcher.apk",versionCode=code,versionName=tag[1:],tag=tag,size=len(payload),sha256=digest)))
    (d/"tag.txt").write_text(tag+"\n")
PY
cat > sdk/build-tools/36.0.0/aapt <<'SH'
#!/usr/bin/env bash
if [[ "$3" == old/* ]]; then code=125; version=0.1.5; else code=174; version=0.3.0-dev.174; fi
printf "package: name='com.dpsmpx.dplauncher' versionCode='%s' versionName='%s'\n" "$code" "$version"
SH
cat > sdk/build-tools/36.0.0/apksigner <<'SH'
#!/usr/bin/env bash
echo 'Signer #1 certificate SHA-256 digest: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa'
SH
cat > bin/sleep <<'SH'
#!/usr/bin/env bash
exit 0
SH
cat > bin/adb <<'SH'
#!/usr/bin/env bash
set -euo pipefail
pkg=com.dpsmpx.dplauncher
path=/data/app/~~mock/com.dpsmpx.dplauncher-abc/base.apk
state="$(cat state 2>/dev/null || true)"
case "$*" in
  get-serialno) echo emulator-5554 ;;
  'shell getprop ro.kernel.qemu'|'shell getprop ro.boot.qemu') echo "${MOCK_QEMU:-1}" ;;
  "shell pm path $pkg")
    if [[ -n "$state" ]]; then
      printf 'package:%s\n' "$path"
      if [[ "${FAIL_MODE:-}" == paths ]]; then echo "package:/data/app/split.apk"; fi
    fi ;;
  "shell sha256sum $path")
    hash="$(sha256sum "$state/dp-launcher.apk" | cut -d' ' -f1)"
    if [[ "${FAIL_MODE:-}" == digest-$state ]]; then hash="$(printf '%064d' 0)"; fi
    printf '%s  %s\n' "$hash" "$path" ;;
  'shell input keyevent KEYCODE_WAKEUP'|'shell wm dismiss-keyguard') ;;
  'install old/dp-launcher.apk') echo old > state; echo Success ;;
  'install -r new/dp-launcher.apk') echo new > state; echo Success ;;
  "shell am start -W -n $pkg/.HomeActivity") echo 4242 > pid; echo 'Status: ok' ;;
  "shell dumpsys package $pkg")
    if [[ "$state" == old ]]; then echo ' versionCode=125 minSdk=26'; else echo ' versionCode=174 minSdk=26'; fi ;;
  "shell pidof $pkg")
    if [[ "${FAIL_MODE:-}" == multipid ]]; then echo '4242 4243'; else cat pid; fi ;;
  'shell dumpsys activity activities')
    if [[ "${FAIL_MODE:-}" == foreground ]]; then
      echo 'mResumedActivity: ActivityRecord{a u0 another.app/.HomeActivity t1}'
    elif [[ "$state" == old ]]; then
      echo 'mResumedActivity: ActivityRecord{a u0 com.dpsmpx.dplauncher/.SetupActivity t1}'
    else
      echo 'topResumedActivity=ActivityRecord{b u0 com.dpsmpx.dplauncher/.HomeActivity t2}'
    fi ;;
  "shell am force-stop $pkg") rm -f pid ;;
  'logcat -b main -c') echo "failed to clear the 'main' log" >&2; exit 1 ;;
  'shell log -p i -t DPReleaseQA dp-upgrade-'*) printf '%s\n' "$7" > fence ;;
  'logcat -b main -d --pid=4242 -s DPLauncherPerf:I *:S') echo 'historical startup' ;;
  'logcat -b main -d -v brief -s DPReleaseQA:I DPLauncherPerf:I *:S')
    test -s fence
    # Deliberately reuse the old PID and include a stale readiness record.
    echo 'I/DPLauncherPerf( 4242): ready_pre_draw_ms=999'
    if [[ "${FAIL_MODE:-}" != missing-fence ]]; then
      printf 'I/DPReleaseQA( 777): %s\n' "$(cat fence)"
    fi
    if [[ "${FAIL_MODE:-}" == duplicate-fence ]]; then
      printf 'I/DPReleaseQA( 777): %s\n' "$(cat fence)"
    fi
    case "${FAIL_MODE:-}" in
      missing|old-only) echo 'I/DPLauncherPerf( 4242): not ready' ;;
      wrong-pid) echo 'I/DPLauncherPerf( 4243): ready_pre_draw_ms=12' ;;
      duplicate) printf 'I/DPLauncherPerf( 4242): ready_pre_draw_ms=12\nI/DPLauncherPerf( 4242): ready_pre_draw_ms=13\n' ;;
      *) echo 'I/DPLauncherPerf( 4242): ready_pre_draw_ms=12' ;;
    esac ;;
  'shell getprop ro.build.version.sdk') echo 26 ;;
  *) echo "Unexpected fake adb invocation: $*" >&2; exit 99 ;;
esac
SH
chmod +x bin/* sdk/build-tools/36.0.0/*
export PATH="$root/bin:$PATH" ANDROID_SDK_ROOT="$root/sdk" DP_DISPOSABLE_EMULATOR=true
export DP_RELEASE_SHA="$(printf '%040d' 0)" GITHUB_RUN_ID=123
out=app/build/reports/production-upgrade
run(){ bash scripts/production-upgrade-qa.sh old new; }
run
test -s "$out/evidence.json"
test -s "$out/previous-installed-sha256.txt"
test -s "$out/candidate-installed-sha256.txt"
test -s fence
! grep -q 'ready_pre_draw_ms=999' "$out/candidate-ready.txt"
for mode in paths digest-old digest-new multipid foreground missing duplicate old-only wrong-pid missing-fence duplicate-fence; do
    rm -f state pid fence
    if FAIL_MODE="$mode" run; then echo "Fault accepted: $mode" >&2; exit 1; fi
    test ! -e "$out/evidence.json"
    test ! -e "$out/summary.txt"
done
rm -f state pid fence
if MOCK_QEMU=0 run; then echo 'Non-QEMU accepted' >&2; exit 1; fi
test ! -e state
echo 'Production upgrade probe fault-injection tests passed'
