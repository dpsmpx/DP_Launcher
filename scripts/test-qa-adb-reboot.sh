#!/usr/bin/env bash
set -euo pipefail
root="$(mktemp -d)"
trap 'rm -rf "$root"' EXIT
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$here/qa-adb-reboot.sh"
mkdir -p "$root/bin"
export QA_COUNTER="$root/count" QA_TRACE="$root/trace" QA_MODE=offline
printf '0\n' > "$QA_COUNTER"
cat > "$root/bin/adb" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
[[ "$1" == -s && "$2" == emulator-5554 ]] || exit 99
shift 2
case "$*" in
    get-state)
        n=$(cat "$QA_COUNTER"); n=$((n+1)); echo "$n" > "$QA_COUNTER"
        if [[ "$QA_MODE" == offline ]] && (( n<=5 )); then echo 'error: device offline' >&2; exit 1; fi
        echo device ;;
    reconnect) echo reconnect >> "$QA_TRACE" ;;
    'shell getprop sys.boot_completed')
        case "$QA_MODE" in
            offline) if (( $(cat "$QA_COUNTER") >= 8 )); then echo 1; else echo 0; fi ;;
            stale-shell) if [[ -s "$QA_TRACE" ]]; then echo 1; else echo 1; echo 'shell timed out' >&2; exit 124; fi ;;
            booting) if (( $(cat "$QA_COUNTER") >= 4 )); then echo 1; else echo 0; fi ;;
            *) exit 99 ;;
        esac ;;
    *) exit 99 ;;
esac
SH
chmod +x "$root/bin/adb"
export PATH="$root/bin:$PATH"
sleep(){ :; }
qa_wait_for_boot emulator-5554 "$root/boot.log" 30
grep -Fxq reconnect "$QA_TRACE"
grep -Eq 'attempt=8 rc=0 state=device boot=1' "$root/boot.log"
grep -Eq 'attempt=6 rc=0 state=device boot=0' "$root/boot.log"
# A device can appear online while shell probes fail. No false PASS even if a
# failed shell emits "1"; only a successful probe after reconnect may pass.
export QA_MODE=stale-shell
printf '0\n' > "$QA_COUNTER"; : > "$QA_TRACE"
qa_wait_for_boot emulator-5554 "$root/stale.log" 30
grep -Eq 'attempt=1 rc=0 state=device boot=.* boot_rc=124' "$root/stale.log"
grep -Fxq 'reconnect attempt=2 shell_failures=2' "$root/stale.log"
grep -Eq 'attempt=3 rc=0 state=device boot=1 boot_rc=0' "$root/stale.log"
[[ "$(wc -l < "$QA_TRACE")" == 1 ]]
# Successful boot-in-progress probes must not trigger transport resets.
export QA_MODE=booting
printf '0\n' > "$QA_COUNTER"; : > "$QA_TRACE"
qa_wait_for_boot emulator-5554 "$root/booting.log" 30
[[ ! -s "$QA_TRACE" ]]
grep -Eq 'attempt=4 rc=0 state=device boot=1 boot_rc=0' "$root/booting.log"
if qa_wait_for_boot physical-device "$root/bad.log" 30; then exit 1; fi
if qa_wait_for_boot emulator-5554 "$root/timeout.log" 0; then exit 1; fi
grep -q 'Timed out waiting' "$root/timeout.log"
echo 'Reboot transport recovery tests passed'
