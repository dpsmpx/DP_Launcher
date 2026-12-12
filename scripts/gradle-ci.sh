#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
mode="${1:-}"
shift || true
case "$mode" in
key)
    [[ $# == 0 ]]
    python3 - <<'PY'
import hashlib, pathlib, re
paths = [pathlib.Path(p) for p in ("settings.gradle.kts", "build.gradle.kts", "app/build.gradle.kts", "gradle.properties")]
paths += sorted(p for p in pathlib.Path("gradle").rglob("*") if p.is_file())
digest = hashlib.sha256()
for path in paths:
    data = path.read_bytes()
    if path.as_posix() == "app/build.gradle.kts":
        data = re.sub(rb'(?m)^[ \t]*version(?:Code|Name)[ \t]*=[^\r\n]*\r?\n', b'', data)
    digest.update(path.as_posix().encode() + b'\0' + hashlib.sha256(data).digest())
print(digest.hexdigest())
PY
    ;;
seed)
    [[ $# == 2 ]]
    python3 - "$1" "$2" <<'PY'
import pathlib, shutil, sys
source = pathlib.Path(sys.argv[1]) / "caches" / "modules-2"
target = pathlib.Path(sys.argv[2]) / "modules-2"
if not (source / "files-2.1").is_dir() or not list(source.glob("metadata-*")):
    raise SystemExit("No complete Gradle dependency cache to seed")
if target.exists():
    raise SystemExit("Refusing to overwrite an existing shared cache")
shutil.copytree(source, target, ignore=shutil.ignore_patterns("*.lock", "gc.properties"))
PY
    ;;
run)
    [[ $# -gt 0 ]]
    log="$(mktemp)"
    trap 'rm -f -- "$log"' EXIT
    for attempt in 1 2 3; do
        if gradle --console=plain "$@" 2>&1 | tee "$log"; then
            exit 0
        else
            codes=("${PIPESTATUS[@]}")
        fi
        if (( codes[1] != 0 )); then exit "${codes[1]}"; fi
        rc="${codes[0]}"
        # Never retry tasks, instrumentation, or another repository failure.
        if (( attempt == 3 )) || grep -Eq '^> Task ' "$log" ||
            ! grep -Fq 'A problem occurred configuring root project' "$log" ||
            ! grep -Fq "Could not resolve all artifacts for configuration 'classpath'" "$log" ||
            ! grep -Eq "https://repo\.maven\.apache\.org/maven2/[^']+'.*Received status code 429" "$log"; then
            exit "$rc"
        fi
        delay=30
        if (( attempt == 2 )); then delay=90; fi
        echo "::warning::Maven Central HTTP 429 before task execution; retry $((attempt+1))/3 after ${delay}s"
        sleep "$delay"
    done
    ;;
*) echo 'Usage: gradle-ci.sh key | seed GRADLE_USER_HOME SEED_DIR | run GRADLE_ARGS...' >&2; exit 2;;
esac
