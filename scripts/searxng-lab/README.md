# SearXNG isolated contract QA

Requires Linux Docker and the official SearXNG container. Run from repository root:

```sh
bash scripts/searxng-lab/run.sh
```

The default image is pinned to the digest observed in run 48955578737 (SearXNG 2026.12.12-01a122555).
For testing another revision use its exact RepoDigest:
`SEARXNG_IMAGE=ghcr.io/searxng/searxng@sha256:... bash scripts/searxng-lab/run.sh`.
The local image is reused by default; set SEARXNG_REFRESH=1 to explicitly pull again.
A unique internal Docker network connects two containers using the same image. No host
ports, external search engines, public instance, real credentials or user queries.
The local fixture feeds a real SearXNG JSON engine. The checker talks to the actual
SearXNG HTTP server from inside its container, not directly to the fixture.
All temporary containers and their anonymous volumes are removed on exit.

Cases: separate HTTP readiness, general POST, default safe search, UTF-8 Russian,
page 2, strict/day, news/month/off, page 5/year, empty results, upstream failure metadata.
HTTP is enabled only on the two internal fixture engines, not globally and not in Android.
See https://docs.searxng.org/admin/settings/settings_engines.html#enable-http. Failures are nonzero;
startup is bounded, redirects rejected, response capped at 256 KiB.
The workflow records image ID, digest, version and actual pass/failure output.
This is a **server contract test**, not Android-to-remote HTTPS acceptance.
Existing Android tests separately exercise actual TLS with a test certificate,
UI and JSON parsing. A real operator-owned HTTPS instance and physical Android
acceptance remain necessary. Do not expose this lab to the Internet.

References: [Docker](https://docs.searxng.org/admin/installation-docker.html),
[JSON engine](https://docs.searxng.org/dev/engines/json_engine.html),
[search API](https://docs.searxng.org/dev/search_api.html).

## Android integration

The API 35 disposable Device QA reinstalls the already built debug/test packages (AGP may uninstall them after instrumentation) and runs `bash scripts/searxng-lab/run.sh android`. After the server contract passes, a host loopback TLS bridge forwards only bounded POST /search to the isolated container IP. A fresh certificate (SAN 127.0.0.1) is trusted only by the instrumented client; default trust rejection is checked separately. adb reverse is removed and the key deleted on exit. The test verifies real production transport/parser, filters, UTF-8, pagination, exclusions, empty and partial results. The actual operator-owned HTTPS service and physical acceptance remain separate. No production trust or release changes.

The standalone contract workflow also runs `python3 scripts/searxng-lab/test_tls_bridge.py` (real loopback TLS and HTTP upstream, no Docker for this test). Android CI runs the orchestration stub regression before Gradle; it is not a substitute for real device QA.

The device matrix restores a shared Gradle dependency seed from successful main CI when available. It retains normal Gradle caches; only root classpath resolution failing with Maven Central HTTP 429 before any task can retry twice. Instrumentation/assertion failures always fail immediately. The Android HTTPS contract additionally checks page 5/year and exclusion of a previously accepted URL without flagging an incomplete response. The operator endpoint is still unverified.

### Isolation of failure scenarios

Device QA 48961109947/API35 passed ordinary Android instrumentation and all server-side contract cases, then failed the bridge's first positive assertion immediately after the deliberate upstream 503. Engine suspension after the negative case is the likely cause; the original bridge response was not retained, so this is not a confirmed internal suspension trace. Standalone `check` still verifies exact failure metadata last. Android mode uses `check-positive` and performs the deliberate failure as its final real HTTPS instrumentation request. The bridge now checks an exact unique fixture row, absence of engine errors and echoed query/filter; no assertion is removed or retry introduced. Self-test covers the two phase orders.

Dev.154 API35 run 48962208539 confirmed `DP_SEARXNG_ANDROID_PASS`. Dev.155 adds an actual launcher Activity gesture and native result adapter acceptance against the same isolated HTTPS server (news/month/strict, page 2, empty, browser fallback and no requests on typing/local refresh). Only the ephemeral trust client is injected; require both `DP_SEARXNG_ANDROID_UI_PASS` and the existing transport marker in one bounded invocation. The deliberate upstream failure remains last. Physical and operator acceptance remain separate.
