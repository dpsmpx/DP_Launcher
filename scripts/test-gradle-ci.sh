#!/usr/bin/env bash
set -euo pipefail
script="$(cd "$(dirname "$0")" && pwd)/gradle-ci.sh"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cd "$work"
mkdir -p app gradle bin
printf 'root\n' > build.gradle.kts
printf 'settings\n' > settings.gradle.kts
printf 'properties\n' > gradle.properties
printf 'versionCode = 153\nversionName = "0.2.0-dev.153"\nimplementation("a:b:1")\n' > app/build.gradle.kts
key="$(bash "$script" key)"
[[ "$key" =~ ^[0-9a-f]{64}$ ]]
sed -i 's/153/154/g' app/build.gradle.kts
[[ "$(bash "$script" key)" == "$key" ]]
sed -i 's/a:b:1/a:b:2/' app/build.gradle.kts
[[ "$(bash "$script" key)" != "$key" ]]
printf 'new version catalog\n' > gradle/libs.versions.toml
key2="$(bash "$script" key)"
printf 'changed\n' >> gradle/libs.versions.toml
[[ "$(bash "$script" key)" != "$key2" ]]
mkdir -p gh/caches/modules-2/{files-2.1,metadata-2.107}
touch gh/caches/modules-2/{modules-2.lock,gc.properties}
printf 'jar\n' > gh/caches/modules-2/files-2.1/test.jar
printf 'metadata\n' > gh/caches/modules-2/metadata-2.107/index
bash "$script" seed gh shared
cmp gh/caches/modules-2/files-2.1/test.jar shared/modules-2/files-2.1/test.jar
cmp gh/caches/modules-2/metadata-2.107/index shared/modules-2/metadata-2.107/index
test ! -e shared/modules-2/modules-2.lock
test ! -e shared/modules-2/gc.properties
if bash "$script" seed gh shared; then exit 1; fi
if bash "$script" seed absent missing; then exit 1; fi
export TRACE="$work/trace" PATH="$work/bin:$PATH"
cat > bin/gradle <<'SH'
#!/usr/bin/env bash
echo "gradle $*" >> "$TRACE"
n=$(grep -c '^gradle ' "$TRACE")
case "$MODE" in
success) exit 0;;
retry) if (( n >= 2 )); then exit 0; fi;;
persistent) ;;
task) echo '> Task :app:testDebugUnitTest FAILED';;
other) echo 'A problem occurred configuring root project'; exit 7;;
wrong-host|forbidden) ;;
*) exit 99;;
esac
echo "A problem occurred configuring root project 'DP Launcher'."
echo "> Could not resolve all artifacts for configuration 'classpath'."
host=repo.maven.apache.org
code=429
if [[ "$MODE" == wrong-host ]]; then host=example.test; fi
if [[ "$MODE" == forbidden ]]; then code=403; fi
echo "Could not GET 'https://$host/maven2/a.jar'. Received status code $code from server"
exit 7
SH
cat > bin/sleep <<'SH'
#!/usr/bin/env bash
echo "sleep $*" >> "$TRACE"
SH
chmod +x bin/*
export MODE
run(){ bash "$script" run --no-daemon :app:connectedDebugAndroidTest; }
for MODE in success retry persistent task other wrong-host forbidden; do
    : > "$TRACE"
    rc=0; run || rc=$?
    case "$MODE" in
    success) [[ "$rc" == 0 && "$(grep -c '^gradle ' "$TRACE")" == 1 ]];;
    retry) [[ "$rc" == 0 && "$(grep -c '^gradle ' "$TRACE")" == 2 ]]; grep -Fxq 'sleep 30' "$TRACE";;
    persistent) [[ "$rc" == 7 && "$(grep -c '^gradle ' "$TRACE")" == 3 ]]; grep -Fxq 'sleep 30' "$TRACE"; grep -Fxq 'sleep 90' "$TRACE";;
    *) [[ "$rc" == 7 && "$(grep -c '^gradle ' "$TRACE")" == 1 ]]; ! grep -q '^sleep ' "$TRACE";;
    esac
done
echo 'PASS: dependency key, cache seed, bounded pre-task 429 recovery, fail-closed tasks (stubbed Gradle)'
