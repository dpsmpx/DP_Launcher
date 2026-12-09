#!/usr/bin/env bash
set -euo pipefail
root="$(mktemp -d)"
trap 'rm -rf "$root"' EXIT
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$here/qa-adb-reboot.sh"
mkdir -p "$root/bin"
export QA_COUNTER="$root/count" QA_TRACE="$root/trace"
printf '0\n' > "$QA_COUNTER"
cat > "$root/bin/adb" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
[[ "$1" == -s && "$2" == emulator-5554 ]] || exit 99
shift 2
case "$*" in
    get-state)
        n=$(cat "$QA_COUNTER"); n=$((n+1)); echo "$n" > "$QA_COUNTER"
        if (( n<=5 )); then echo 'error: device offline' >&2; exit 1; fi
        echo device ;;
    reconnect) echo reconnect >> "$QA_TRACE" ;;
    'shell getprop sys.boot_completed')
        if (( $(cat "$QA_COUNTER") >= 8 )); then echo 1; else echo 0; fi ;;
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
if qa_wait_for_boot physical-device "$root/bad.log" 30; then exit 1; fi
if qa_wait_for_boot emulator-5554 "$root/timeout.log" 0; then exit 1; fi
grep -q 'Timed out waiting' "$root/timeout.log"
echo 'Reboot transport recovery tests passed'
