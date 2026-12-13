#!/usr/bin/env bash
# No real ADB or emulator: fake probe and ADB in a private temporary directory.
set -euo pipefail
root="$(mktemp -d)"
trap 'rm -rf "$root"' EXIT
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
mkdir -p "$root/bin" "$root/old" "$root/new" "$root/extra" "$root/dev" "$root/dev57" "$root/dev58"
cp "$here/production-upgrade-all.sh" "$root/"
printf 'v0.1.0\n' > "$root/old/tag.txt"
printf 'v0.1.1\n' > "$root/extra/tag.txt"
printf 'v0.1.2-dev.56\n' > "$root/dev/tag.txt"
printf 'v0.1.2-dev.57\n' > "$root/dev57/tag.txt"
printf 'v0.1.2-dev.58\n' > "$root/dev58/tag.txt"
printf '{}\n' > "$root/new/update.json"
cat > "$root/bin/adb" <<'SH'
#!/usr/bin/env bash
case "$*" in
  get-serialno) echo "${MOCK_SERIAL:-emulator-5554}" ;;
  'shell getprop ro.kernel.qemu'|'shell getprop ro.boot.qemu') echo "${MOCK_QEMU:-1}" ;;
  'uninstall com.dpsmpx.dplauncher') echo uninstall >> "$TRACE"; echo Success ;;
  'shell pm path com.dpsmpx.dplauncher') echo check-clean >> "$TRACE" ;;
  *) exit 99 ;;
esac
SH
chmod +x "$root/bin/adb"
cat > "$root/production-upgrade-qa.sh" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
[[ "$DP_DISPOSABLE_EMULATOR" == true && "$DP_RELEASE_SHA" =~ ^[a-f0-9]{40}$ && "$GITHUB_RUN_ID" == 123 ]]
printf '%s:%s\n' "$DP_UPGRADE_BASELINE" "$(basename "$1")" >> "$TRACE"
if [[ "${FAIL_STABLE:-0}" == 1 && "$DP_UPGRADE_BASELINE" == stable ]]; then exit 7; fi
SH
export PATH="$root/bin:$PATH" TRACE="$root/trace" DP_DISPOSABLE_EMULATOR=true GITHUB_RUN_ID=123
export DP_RELEASE_SHA="$(printf '%040d' 0)"
run(){ bash "$root/production-upgrade-all.sh" "$root/old" "$root/new" "$root/extra" "$root/dev" "$root/dev57" "$root/dev58"; }
run
printf 'stable:old\nuninstall\ncheck-clean\nprerelease:extra\nuninstall\ncheck-clean\ndev56:dev\nuninstall\ncheck-clean\ndev57:dev57\nuninstall\ncheck-clean\ndev58:dev58\n' > "$root/expected"
diff -u "$root/expected" "$TRACE"
: > "$TRACE"
if FAIL_STABLE=1 run; then echo 'Expected stable failure' >&2; exit 1; fi
printf 'stable:old\n' > "$root/expected"
diff -u "$root/expected" "$TRACE"
: > "$TRACE"
if DP_DISPOSABLE_EMULATOR=false run; then exit 1; fi
if MOCK_SERIAL=physical-device run; then exit 1; fi
if MOCK_QEMU=0 run; then exit 1; fi
if DP_RELEASE_SHA=invalid run; then exit 1; fi
test ! -s "$TRACE"
rm "$root/extra/tag.txt"
if run; then echo 'Missing prerelease accepted' >&2; exit 1; fi
test ! -s "$TRACE"
printf 'v0.1.1\n' > "$root/old/tag.txt"
rm "$root/dev/tag.txt"
if run; then echo 'Missing dev.56 accepted' >&2; exit 1; fi
test ! -s "$TRACE"
printf 'v0.1.2-dev.56\n' > "$root/dev/tag.txt"
rm "$root/dev57/tag.txt"
if run; then echo 'Missing dev.57 accepted' >&2; exit 1; fi
test ! -s "$TRACE"
printf 'v0.1.2-dev.56\n' > "$root/dev57/tag.txt"
if run; then echo 'Wrong dev.57 identity accepted' >&2; exit 1; fi
test ! -s "$TRACE"
printf 'v0.1.2-dev.57\n' > "$root/dev57/tag.txt"
rm "$root/dev58/tag.txt"
if run; then echo 'Missing dev.58 accepted' >&2; exit 1; fi
test ! -s "$TRACE"
printf 'v0.1.2-dev.57\n' > "$root/dev58/tag.txt"
if run; then echo 'Wrong dev.58 identity accepted' >&2; exit 1; fi
test ! -s "$TRACE"
printf 'v0.1.2-dev.58\n' > "$root/dev58/tag.txt"
run
printf 'stable:old\nuninstall\ncheck-clean\ndev56:dev\nuninstall\ncheck-clean\ndev57:dev57\nuninstall\ncheck-clean\ndev58:dev58\n' > "$root/expected"
diff -u "$root/expected" "$TRACE"
echo 'Production upgrade orchestration tests passed'
