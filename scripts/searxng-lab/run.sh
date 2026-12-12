#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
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
cleanup() {
    local rc=$?
    if (( rc != 0 )); then
        docker logs "$server" 2>&1 | tail -n 100 || true
        docker logs "$upstream" 2>&1 | tail -n 40 || true
    fi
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
docker exec "$server" "$python" /tmp/dp-lab.py check
