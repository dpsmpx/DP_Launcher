#!/usr/bin/env bash
set -euo pipefail
script="$(cd "$(dirname "$0")" && pwd)/operator-android.sh"
work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/bin"
export PATH="$work/bin:$PATH" TRACE="$work/trace"
cat > "$work/bin/adb" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
echo "$*" >> "$TRACE"
if [[ "$1" == get-serialno ]]; then echo "${SERIAL:-emulator-5554}"; exit; fi
[[ "$1" == -s && "$2" == emulator-5554 && "$3" == shell && "$4" == am && "$5" == instrument ]]
[[ "$*" == *"EmbeddedOperatorSearxngTest#operatorHttpsContract"* ]]
[[ "$*" == *"dpOperatorEndpoint aHR0cHM6Ly9leGFtcGxlLnRlc3Qvc2VhcmNo"* ]]
case "${MODE:-ok}" in
zero-first) echo 'DP_SEARXNG_OPERATOR_CASE id=general-en results=0 partial=false';;
overlimit) echo 'DP_SEARXNG_OPERATOR_CASE id=general-en results=11 partial=false';;
partial) echo 'DP_SEARXNG_OPERATOR_CASE id=general-en results=1 partial=true';;
*) echo 'DP_SEARXNG_OPERATOR_CASE id=general-en results=1 partial=false';;
esac
if [[ "${MODE:-ok}" == duplicate-case ]]; then echo 'DP_SEARXNG_OPERATOR_CASE id=general-en results=1 partial=false'; fi
echo 'DP_SEARXNG_OPERATOR_CASE id=general-ru results=0 partial=false'
if [[ "${MODE:-ok}" != missing-case ]]; then echo 'DP_SEARXNG_OPERATOR_CASE id=page-2 results=0 partial=false'; fi
if [[ "${MODE:-ok}" != missing-marker ]]; then echo DP_SEARXNG_OPERATOR_PASS; fi
if [[ "${MODE:-ok}" == duplicate-marker ]]; then echo DP_SEARXNG_OPERATOR_PASS; fi
if [[ "${MODE:-ok}" == failure ]]; then echo 'FAILURES!!!'; exit 1; fi
echo 'OK (1 test)'
SH
chmod +x "$work/bin/adb"
export DP_DISPOSABLE_EMULATOR=true DP_SEARXNG_OPERATOR_CONFIRM=YES
export DP_SEARXNG_ENDPOINT=https://example.test/search
: > "$TRACE"
if DP_SEARXNG_OPERATOR_CONFIRM=NO bash "$script"; then exit 1; fi
if DP_DISPOSABLE_EMULATOR=false bash "$script"; then exit 1; fi
for bad in '' 'http://example.test' 'https://u:p@example.test' 'https://example.test/?q=x' 'https://example.test/#x' 'https://example.test/a/../b' 'https://example.test/%2e' 'https://example.test:99999'; do
    if DP_SEARXNG_ENDPOINT="$bad" bash "$script"; then exit 1; fi
done
test ! -s "$TRACE"
if SERIAL=physical-device bash "$script"; then exit 1; fi
[[ "$(cat "$TRACE")" == get-serialno ]]
for MODE in missing-case missing-marker failure zero-first overlimit partial duplicate-case duplicate-marker; do
    : > "$TRACE"
    if MODE="$MODE" bash "$script"; then exit 1; fi
    [[ "$(wc -l < "$TRACE")" == 2 ]]
done
: > "$TRACE"
bash "$script"
[[ "$(wc -l < "$TRACE")" == 2 ]]
! grep -q 'https://example.test' "$TRACE"
echo 'PASS operator acceptance guards and required evidence (stubbed adb; no network)'
