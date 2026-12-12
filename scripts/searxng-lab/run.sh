#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
mode="${1:-contract}"
[[ $# -le 1 && ( "$mode" == contract || "$mode" == android ) ]] || exit 2
if [[ "$mode" == android ]]; then
    [[ "${DP_DISPOSABLE_EMULATOR:-}" == true && "$(adb get-serialno)" == emulator-* ]] || exit 2
fi
root="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$(dirname "$0")"
image="${SEARXNG_IMAGE:-ghcr.io/searxng/searxng@sha256:90a1434f9681b174675c183054238a37c55da9dac86bd4b0cec14045093eac4b}"
case "$image" in
    ghcr.io/searxng/searxng:*|ghcr.io/searxng/searxng@sha256:*|docker.io/searxng/searxng:*|docker.io/searxng/searxng@sha256:*) ;;
    *) echo "Use an official SearXNG image with a tag or digest" >&2; exit 2 ;;
esac
# Cache the locally present image unless explicitly refreshed. Pin by digest for reproduction.
if [[ "${SEARXNG_REFRESH:-0}" == 1 ]] || ! docker image inspect "$image" >/dev/null 2>&1; then
    docker pull "$image"
fi
image_id="$(docker image inspect --format '{{.Id}}' "$image")"
echo "SearXNG image: $image_id"
docker image inspect --format 'RepoDigests: {{json .RepoDigests}} | Version: {{index .Config.Labels "org.opencontainers.image.version"}}' "$image_id"
suffix="dp-searxng-$$-$RANDOM"
net="$suffix-net"
upstream="$suffix-upstream"
server="$suffix-server"
work=""
bridge_pid=""
reverse_port=""
cleanup() {
    local rc=$?
    if (( rc != 0 )); then
        docker logs "$server" 2>&1 | tail -n 100 || true
        docker logs "$upstream" 2>&1 | tail -n 40 || true
    fi
    if [[ -n "$reverse_port" ]]; then adb reverse --remove "tcp:$reverse_port" >/dev/null 2>&1 || true; fi
    if [[ -n "$bridge_pid" ]]; then kill "$bridge_pid" 2>/dev/null || true; wait "$bridge_pid" 2>/dev/null || true; fi
    if [[ -n "$work" ]]; then rm -rf -- "$work"; fi
    docker rm -fv "$server" "$upstream" >/dev/null 2>&1 || true
    docker network rm "$net" >/dev/null 2>&1 || true
}
trap cleanup EXIT
# No exposed ports or external route. Use the same image for the Python fixture.
docker network create --internal "$net" >/dev/null
python=/usr/local/searxng/.venv/bin/python
docker run -d --name "$upstream" --network "$net" --network-alias dp-upstream \
    --entrypoint "$python" --mount "type=bind,src=$PWD/lab.py,dst=/tmp/dp-lab.py,readonly" \
    "$image_id" /tmp/dp-lab.py serve >/dev/null
docker run -d --name "$server" --network "$net" \
    -e GRANIAN_HOST=0.0.0.0 -e GRANIAN_PORT=8080 -e FORCE_OWNERSHIP=false \
    --mount "type=bind,src=$PWD/settings.yml,dst=/etc/searxng/settings.yml,readonly" \
    --mount "type=bind,src=$PWD/lab.py,dst=/tmp/dp-lab.py,readonly" \
    "$image_id" >/dev/null
if [[ "$mode" == android ]]; then
    # The full standalone contract deliberately sends upstream HTTP 503 last.
    # SearXNG can suspend that engine, so defer the same negative scenario to
    # the final Android test request instead of poisoning the positive probes.
    docker exec "$server" "$python" /tmp/dp-lab.py check-positive
else
    docker exec "$server" "$python" /tmp/dp-lab.py check
fi

if [[ "$mode" == android ]]; then
    out="$root/app/build/reports/emulator-benchmark/searxng-android"
    mkdir -p "$out"
    rm -f "$out/summary.txt" "$out/instrumentation.txt" "$out/bridge.log"
    work="$(mktemp -d)"
    # Fresh short-lived key. No private key or trust modification in the APK/device.
    openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes \
        -days 2 -subj /CN=localhost -addext 'subjectAltName=IP:127.0.0.1,DNS:localhost' \
        -keyout "$work/key.pem" -out "$work/cert.pem" > "$work/openssl.log" 2>&1
    upstream_ip="$(docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$server")"
    python3 tls_bridge.py --upstream "$upstream_ip" --cert "$work/cert.pem" \
        --key "$work/key.pem" --port-file "$work/port" > "$out/bridge.log" 2>&1 &
    bridge_pid=$!
    for _ in {1..100}; do
        [[ -s "$work/port" ]] && break
        kill -0 "$bridge_pid"
        sleep 0.1
    done
    host_port="$(cat "$work/port")"
    [[ "$host_port" =~ ^[0-9]+$ ]]
    # Confirm the bridge reaches the real server before involving Android.
    curl --noproxy '*' --silent --show-error --fail --max-time 8 --cacert "$work/cert.pem" \
        --data 'q=dp+launcher+fixture&format=json&categories=general&language=en&safesearch=1' \
        "https://127.0.0.1:$host_port/search" > "$work/bridge.json"
    python3 - "$work/bridge.json" <<'PY'
import json, sys
from lab import hit
with open(sys.argv[1], encoding="utf-8") as source:
    root = json.load(source)
row = hit(root, "general", 1)
assert "filter=moderate" in row["content"], "Unexpected bridge filter"
assert "query=dp launcher fixture" in row["content"], "Unexpected bridge query"
print("PASS HTTPS bridge positive contract", flush=True)
PY
    device_port=18765
    adb reverse --no-rebind "tcp:$device_port" "tcp:$host_port"
    reverse_port="$device_port"
    cert="$(openssl x509 -in "$work/cert.pem" -outform DER | base64 -w0)"
    pkg=com.dpsmpx.dplauncher
    # AGP may uninstall packages after connectedDebugAndroidTest.
    # Reinstall its existing artifacts; do not rebuild or clear app data.
    apk="$root/app/build/outputs/apk/debug/app-debug.apk"
    testapk="$root/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
    test -s "$apk" && test -s "$testapk" || { echo "QA APKs missing" >&2; exit 1; }
    adb install -r -t "$apk" | tr -d '\r' | tee "$out/install-app.txt"
    grep -Fxq Success "$out/install-app.txt"
    adb install -r -t "$testapk" | tr -d '\r' | tee "$out/install-test.txt"
    grep -Fxq Success "$out/install-test.txt"
    timeout 150s adb shell am instrument -w -r \
        -e class "$pkg.EmbeddedRealSearxngTest" -e dpDisposable true \
        -e dpSearxngPort "$device_port" -e dpSearxngCert "$cert" \
        "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r' | tee "$out/instrumentation.txt"
    grep -Fq 'OK (1 test)' "$out/instrumentation.txt"
    grep -Fxq 'DP_SEARXNG_ANDROID_UI_PASS' "$out/instrumentation.txt"
    grep -Fxq 'DP_SEARXNG_ANDROID_PASS' "$out/instrumentation.txt"
    echo 'PASS Android HTTPS and native UI to real isolated SearXNG' | tee "$out/summary.txt"
    if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat "$out/summary.txt" >> "$GITHUB_STEP_SUMMARY"; fi
fi
