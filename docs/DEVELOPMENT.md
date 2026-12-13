# Разработка и выпуск

## Сборка

JDK 17, Gradle 8.13, Android SDK 36 и Build Tools 36.0.0. minSdk 26, targetSdk 36, applicationId com.dpsmpx.dplauncher. Gradle wrapper в текущем дереве отсутствует; используйте установленный Gradle указанной версии.

```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
```

Debug APK: app/build/outputs/apk/debug/app-debug.apk. Для инструментальных тестов используйте чистый эмулятор:
```bash
gradle :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.dpDisposable=true
```
Не запускайте мутационные QA-сценарии на личных данных.

## Карта исходников

| Компонент | Файлы |
|---|---|
| HOME, жесты, настройки | HomeActivity.kt, PlatformWindow.kt, WindowHitBounds.kt |
| Каталог и данные | ProfileCatalog.kt, WorkspaceStore.kt, core/Workspace.kt, core/Inventory.kt |
| Поиск и размещение | core/SearchMatcher.kt, core/SearchSources.kt, core/DropPlan.kt, core/WorkspaceGeometry.kt, core/FolderAccess.kt |
| Виджеты, иконки, badges | WidgetShelf.kt, IconPack.kt, IconOverride.kt, NotificationBadges.kt |
| Копии и восстановление | AutoBackup.kt, BackupDocuments.kt, SafBackupTarget.kt, RestoreJournal.kt, core/BackupCrypto.kt |
| Обои | DpWallpaper.kt, MatrixRain.kt, core/WallpaperDsl.kt, core/SceneExpression.kt, core/SceneTextStyle.kt |
| Медиа | GifWallpaper.kt, VideoWallpaper.kt, VideoTranscode.kt, ShortVideoTranscode.kt, SequentialVideoFrames.kt, WallpaperMediaArchive.kt |
| Обновления | ReleaseUpdates.kt, PlatformPackage.kt, UpdateProvider.kt, core/UpdatePolicy.kt |

Все Kotlin-файлы находятся в app/src/main/java/com/dpsmpx/dplauncher. JVM-тесты — app/src/test; Android-тесты — app/src/androidTest. Media3 1.8.1 используется для локальной видеоконвертации.

## CI и подпись

- [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/workflows/android.yml): JVM, lint, debug APK и Android test APK.
- [Android device QA](https://github.com/dpsmpx/DP_Launcher/actions/workflows/device-qa.yml): API 26 и 35, отдельные эмуляторы, отчёты, benchmark и регрессионные reboot/backup/upgrade probes.
- [Signed Android release](https://github.com/dpsmpx/DP_Launcher/actions/workflows/release.yml): ручной запуск из main; для автоматического подписанного кандидата коммит main с маркером [signed-candidate] должен пройти обе проверки для того же SHA.

Подпись использует существующие Actions secrets KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD. Не публикуйте ключи в репозитории и не создавайте новый ключ для существующего канала обновления. Workflow проверяет APK через apksigner, создаёт dp-launcher.apk, dp-launcher.apk.sha256, update.json и загружает артефакт dp-launcher-signed. Ручная публикация — publish=true с выбором prerelease. Для явного автоматического стабильного выпуска добавьте оба маркера [signed-candidate] и [publish-stable] в коммит main с обычной версией X.Y.Z; публикация требует оба зелёных CI для того же SHA, успешную подпись и проверку контрольной суммы. Dev-версии только prerelease. При обычном коммите автоматической публикации нет. Не путайте артефакт с опубликованным релизом. Не публикуйте до зелёного CI и оценки [QA](../QA_ACCEPTANCE.md).

Скриншоты для README получают на чистом API 35 эмуляторе средствами adb screencap; без имитации интерфейса и без пользовательских данных. Сценарий запускается для явно отмеченного документационного кандидата. Изображения добавляются только после проверки реальных PNG и актуального SHA.

### Производственный upgrade gate

Перед публикацией signed APK выполняются два независимых disposable emulator jobs (API26/35), без доступа к ключам подписи. Предыдущая опубликованная стабильная версия и публичные 0.1.1, dev.56, dev.57, dev.58 скачиваются из Releases, проверяются SHA256, update.json, APK identity и совпадение signing certificates. Кандидат должен иметь больший versionCode; выполняется реальная установка старой сборки и `adb install -r` кандидата, проверка версии и готовности HOME. При отсутствии предыдущей стабильной сборки либо несовместимости gate останавливается; исключение для первого выпуска требует отдельного решения. Проверка не заменяет тест пользовательских данных на production и ручную проверку installer UI. Маркер `[signed-candidate]` создаёт только артефакт и запускает QA, не публикует релиз.

Перед публикацией повторно скачиваются все обязательные baseline; для каждой версии проверяются два `evidence.json` из production upgrade jobs того же workflow run, строго привязанные к SHA исходников, API, хешам APK, размерам и версиям обеих сборок. При изменении baseline или несовпадении доказательства публикация запрещена. Для ручной проверки используйте [PHYSICAL_QA.md](PHYSICAL_QA.md); не переносите результаты между разными SHA APK. Для 0.1.2 (код 59) обязательны 10 production upgrade путей (5 baseline × 2 API). Dev.58 опубликован и проверен ранее; результат стабильного кандидата определяется новым CI. После 0.1.2 активная разработка приостановлена; дальнейший план в [ROADMAP](../ROADMAP.md).

Для автоматического prerelease используйте `[signed-candidate]` и `[publish-prerelease]` в одном коммите main. Не совмещайте с `[publish-stable]`: конфликт останавливает публикацию. Проверки CI, подписи, production upgrade и evidence обязательны и для prerelease. Предварительный выпуск не заменяет latest stable; публикация существующего тега повторно запрещена.

## 0.1.5-dev.122 — installed catalog fixture

Dev.121 actual baseline and both green workflows: docs/benchmarks/DEV121_EMULATOR.md. Device QA now creates a separate code-free APK with two launcher aliases using SDK 36 tools and an ephemeral test key, installs it only on an explicit disposable emulator and removes it after instrumentation (including failure cleanup). The real package scan test requires dpCatalogFixture=true and dpDisposable=true. It disables/re-enables the primary alias, checks live launcher eligibility and the production primary-icon comparison, and records the transition time including shell/polling. No production permission, APK signing key or main release changes. The new CI is pending; this is not physical validation or a full installed-package scale test.

## 0.1.5-dev.123 — test-only fixture correction

dev.122 CI 48804043326 passed; Device QA 48804043318 failed on both API 26 and 35 after the primary alias remained present for 15 seconds. The fixture lacked android:testOnly; AOSP restricts shell component state changes on non-test packages (https://android.googlesource.com/platform/frameworks/base/+/android16-release/services/core/java/com/android/server/pm/PackageManagerService.java). Mark only the ephemeral APK testOnly, use adb install -t, verify the flag and actual PackageManager component state before polling, contrast direct LauncherApps with the complete scan, and restore the original manifest state using pm default-state. Preserve all prior assertions and outer uninstall guard. No elevated permissions or production manifest changes. New device results pending.

## 0.1.5-dev.124 — fixture-owned component change

dev.123 API35 passed with fixture transition 71/47 ms; API26 reported expected disabled (2), actual default (0), empty shell output. The precise legacy shell failure remains unconfirmed. Build a minimal receiver in the separate disposable test-only fixture with javac/d8 and add its DEX before alignment/signing. An explicit ordered broadcast gated by android.permission.DUMP requests disabled/default for the fixed own Alpha alias; reject other action/state, ensure emulator/user0/testOnly and independently verify PackageManager state and acknowledgement. Retain the strict scan, direct query and comparator checks. No receiver or permission in the production APK, no root. Local script tests use stub SDK commands; real compilation/installation and transition verification require new CI.

## 0.1.5 stable candidate (125)

Source dev.124 `1a4f7dc` passed both Android CI and device QA (API26/35); no tests are waived. All branch heads are ancestors. The stable version increments the code and appends bilingual cumulative notes. The explicit automatic publication markers authorize signing and publication only after the new main SHA passes both CI workflows and the production upgrade evidence gate (latest stable 0.1.4, 0.1.1, dev.56/57/58 on each API). Physical acceptance remains separate; no claim of physical results or 1.0 readiness.


## 0.1.6-dev.126 — live installed-package search regression

The published v0.1.5 source passed Android CI, Device QA and signed release. The existing disposable catalog fixture now also exercises an already-open HOME search adapter: change the real primary alias using its own UID, observe Alpha → Beta → Alpha with no explicit refresh or query edit during transitions, check one stable package ID and identical entry placement/state, and restore component state and search mode. Log observed transition times separately from frame metrics. This tests adapter updates, not physical OEM behavior or the installed package scale matrix. New CI pending; no release markers.


## 0.1.6-dev.127 — integration

Merge both dev.126 histories. The new three-alias fixture preserves the verified equal-label icon regression and the changed-label live search regression; only Alpha/Beta can be toggled by the guarded receiver. Both UI timings are separately logged, and report parsing accepts earlier two-alias evidence. Correct the missing bilingual version history; version 127 is a development build only. No local Android execution; new exact-SHA CI pending.


## 0.1.6-dev.128 — installed catalog scale

Device QA accepts installed_catalog_count (50 default, 200/500/2000 opt-in). The host script builds resource-only testOnly APKs with one launchable component, one ephemeral signing key, no external dependencies; refuses an occupied reserved namespace, non-emulator or non-primary user. The probe compares LauncherApps against ProfileCatalog for baseline, installed and recovered states and stores three records per phase under emulator-benchmark/installed-catalog-N. Counts are additional fixtures, total catalog count is measured separately. PSS is instrumented process memory, not production HOME; installation wall time is not scan latency. Larger workloads remain unverified until actual runs. No new release.


## 0.1.6-dev.129 — ADB acknowledgement and run evidence

The API35 dev.128 failure occurred after a successful incremental install with a trailing timing line. The scale harness now uses --no-incremental, requires both exit status and exact Success in the current package's output, rejects failure lines, records package context, and scopes samples by run ID. Host regression uses multiline output, no acknowledgement and nonzero exit despite Success; stale logs cannot count toward the current run. API26 actual results are recorded in docs/benchmarks/DEV128_INSTALLED_CATALOG.md. No production code change beyond version metadata; new exact-SHA CI pending.


## 0.1.6-dev.130 — real UI search scale

After the installed-phase ProfileCatalog probe, the host runs HomeGestureTest#installedCatalogSearchScale in a separate instrumentation invocation. No synthetic apps are added to the workspace. The real search adapter must contain exactly the expected fixture IDs, and the last result must bind with bounded children. Broad/warm/narrow/scroll synchronous request times, wait for layout and PSS are recorded separately under the same run ID. The UI record is mandatory; failures stop QA and invoke fixture cleanup. The push-only commit marker [catalog-scale-200] requests 200 fixtures; manual workflow input takes precedence, normal CI stays at 50. No new release or physical acceptance.


## 0.1.6-dev.131 — search phase profiling

HomeActivity exposes an internal optional synchronous observer for explicit nonblank APPS queries only. Ordinary searches have no phase timing reads or added logs. Device test temporarily attaches it around each setText and always detaches it; verifies exactly one callback, nonnegative timings and phase sum within request time. Matching includes workspace snapshot/index/cache lookup; projection includes local exclusion filtering; publication includes synchronous adapter notification, not async layout/draw. Five settled repeated broad and narrow queries are logged separately with run ID; host demands complete unique samples. Initial UI record remains comparable to dev.130. [catalog-scale-500] selects 500 fixtures for the push; default remains 50. No production optimization claimed until diagnostics identify a bottleneck.


## 0.1.6-dev.132 — folder test stabilization

The API35 dev.131 log only showed failure of the synthetic 50-item folder last-cell assertion. Remove unrelated search/IME transition; reissue selection on a settled correct adapter if layout displaced the request. Original 15 s deadline retained, minimum 500 ms retry interval; target ID, bound label, actual hit-tested visible geometry and bounded views required. Record grid state on pass or failure and surface it even if the preceding search-scale report exists. This is a QA change, not a confirmed production fix. Repeat 500 fixtures; 2000 deferred until both APIs pass. See DEV131 evidence.


## 0.1.6-dev.133 — scan phase measurement

The installed probe now observes one successful personal scope in ProfileCatalog.scan. Platform query duration is measured inside that scan (not inferred by subtracting an independent reference call). Grouping, sort, map publication and residual are separately reported; residual includes state checks, scope setup and other overhead. No clock reads on normal scans; no user package names logged by the observer. Host requires the full timing record for each baseline/installed/recovered sample. [catalog-scale-2000] requests 2000 distinct fixtures and an extended job budget; default 50. No claimed optimization or physical acceptance yet.


## 0.1.6-dev.134 — catalog refresh batching

ProfileCatalog phase evidence at 2000 installed APKs shows platform enumeration dominates. CatalogRefreshBatch is a main-thread pure policy with quiet deadline 120 ms and hard deadline 500 ms. HomeActivity schedules only personal added/changed/available callbacks, preserving immediate dirty and icon invalidation. Direct refresh cancels outstanding delayed work (including lifecycle teardown); critical removals, unavailable and secondary events bypass batch. A stale worker result retains all icon changes and waits for an already scheduled bounded batch instead of launching a redundant scan. No stale result publication or periodic reconciliation changes. Eight deterministic unit tests; standard CI 50 fixtures; real burst count and physical savings remain unmeasured.


## 0.1.6-dev.135 — search end anchor recovery

API35 dev.134 failure was the existing synthetic search end after cache refresh, not a confirmed package-batching failure. Existing onLayout called setSelectionFromTop synchronously, potentially losing the request during layout; actual anchor logs were not printed. New SearchResultList tracks scroll state and idle end observations, posts at most three recovery selections per lost anchor outside layout, cancels on query reset, motion/key navigation and detachment. No retry is added to the acceptance assertion. Test verifies final row and anchor before cache refresh, exact bound row after, new query reset at top and no deferred jump. Reporter emits all diagnostic states in both branches. New CI pending. Actual batching savings still unmeasured.


## 0.1.6-dev.136 — package burst tracing

CatalogRefreshTrace is attached only for an explicitly guarded disposable fixture burst. Main-thread callbacks, eligible and merged scheduling, accepted/discarded outcomes are recorded; actual worker scan starts use an atomic counter on the captured trace. No ordinary logs or user package names. Eight real test-only packages are disabled with pm disable-user --user 0 then restored with pm default-state --user 0; validate PM states, exact open query identities and all target callbacks, require settled catalog before recording. Restore any changed fixture in finally, host removes run-owned APKs even on failure. Two unique event_burst records are mandatory. OS may coalesce callbacks; scans compared to observed callbacks, not the number of shell operations. No A/B or battery claim. Dev.135 both APIs passed; new CI pending.


## 0.1.6-dev.137 — command compatibility and failure evidence

Dev.136 device logs show only first restored package acknowledgement, no shell marker; stack points to finally. UiAutomation.executeShellCommand receives a command, not a shell chain. Use individual fixed pm commands, check exact acknowledgement and state, log run ID and output. Restore all changed fixtures even on error and attach cleanup failure as suppressed to the primary error. Host collects UI logs before failing the instrumentation status check and verifies cleanup in stub failure regression. Real burst records required unchanged. Main remains dev.135 until PR checks pass. No real performance result yet.


## 0.1.6-dev.138 — measured tuning

Dev.137 evidence indicates slower package events on API26 often exceed the 120 ms quiet period. Increase to 240 ms, preserve 500 ms hard cap and immediate security/removal/direct paths. Compare immediate scheduling (test-only reference active solely with trace) with production batching, same fixture transitions, opposite order by API. Reference still respects existing in-flight coalescing; this is not a historical binary comparison. Report raw counts and elapsed time, not battery estimates. All exact catalog checks and cleanup remain. PR #9 merged, new CI pending.


## 0.1.6-dev.139 — catalog epoch

Actual dev.138 paired evidence: API26 16 vs 10 scans, API35 13 vs 3; retain 240 ms quiet. New CatalogScanEpoch provides atomic invalidation and typed Superseded exception. After real query, before/after category lookup and within metadata projection, check epoch; skip usage if stale. Existing worker still counts actual scan, never force-interrupt platform query/category extraction. UI handles expected cancellation separately from failure, merges captured icon changes, respects gestures and batch deadline, rechecks epoch/settings/dirty before publication. Trace metadata starts/completions/early aborts, four epoch unit tests plus trace regression. No new performance claim until CI. Main dev.138 green; new CI pending.


## 0.1.6-dev.140 — serial worker cancellation

Dev.139 evidence confirms metadata cancellation on API35 immediate reference. Before doing icon preparation or platform enumeration, check captured epoch; check between pack loads and at query boundary. Preparation is a Result, so expected stale cancellation and genuine errors use existing completion paths; no interruption of Android calls. The trace counts worker attempts separately from actual scan starts and pre-scan skips. Debug.threadCpuTimeNanos and elapsedRealtimeNanos are called only with the opt-in trace, accumulate worker-only CPU/wall time, and report valid CPU sample count (not main thread, system service, total app, or energy). Exact UI and state checks unchanged. Two additional trace unit tests. New CI pending.


## 0.1.6-dev.141 — streamed category lookup

Dev.140 paired worker-only CPU evidence saved. Replace full distinct list plus batch sublists with a deduplication set and reusable bounded batch, synchronous consumer only. Optional checkpoint propagated from catalog epoch; check between SQLite batches, periodically during duplicate input and between fallback single reads. Cancellation is not swallowed as SQL failure; completed immutable cache entries may be reused, no partial catalog returned. Tests cover ordering, case, duplicates, empty, cancellation before and between batches, long duplicates, cold/warm actual SQLite cancellation and exact cache recovery. CI pending; no battery or RAM measurement inferred.


## 0.1.6-dev.142 — category value sharing

Keep database validation and connection lifetime unchanged. Package cache canonicalizes equal immutable OfflineCategory objects in a bounded LRU (max 64 and <= cache capacity) only for the current cache generation, preserving full translated value and confirmed misses. Clear both maps together; stale reads cannot repopulate either. Installed probe runs cold then warm on actual package IDs plus known F-Droid positive control, checks query counts, independent single SQL parity, reports object identity counts, heap/PSS snapshots and CPU/wall timing outside existing scan samples. Three cache tests and host evidence checks. New CI pending at 500 actual fixtures per API. No new RAM or battery claim.


## 0.1.6-dev.143 — bounded refresh priority and lazy cache results

Dev.142 real 500-fixture results saved. Fix stale completion losing a previously deferred direct request when a new noncritical batch opens: CatalogRefreshBatch owns deferred flag independently of timer, stale completion consumes and restarts immediately if necessary, worker start consumes flag, normal completion handles deferred refresh. Gesture deferral, profile visibility, invalidation and deadline unchanged. Four deterministic tests. Allocate cache hits/pending only as needed, reuse emptyMap for all misses, preserve generation guards and fallback. Two cache tests. One-time 2000 APK Device QA marker; 180 minute cap, default 50 remains. No claimed new RAM savings; CI pending.


## 0.2.0-dev.144 — search provider architecture

SearXNG JSON API documented at https://docs.searxng.org/dev/search_api.html; choose operator-owned HTTPS instance with JSON enabled. No public shared default, API keys, scraping or new dependency. Search policy/session in core, transport uses bounded POST and standard TLS verification, no redirect, no auto retry, response size cap, safe result schemes and native text. Explicit web action (or Enter when selected by existing source priority); no requests while typing, on catalog refresh, Activity restore or background. Cancel Future and clear request identity on query/mode/root/pause; queued cancelled work purged; stale completions ignored. External provider stays available. Device-local contact_search endpoint not included in portable backup. Tests simulated; live SearXNG verification still needed. New CI pending.


## 0.2.0-dev.145 — endpoint probe and cancellation

Use existing bounded web worker and session identity for a user-initiated test with fixed SearXNG query. Entered URL not persisted until OK; editing/dismiss/pause cancels probe. Empty valid JSON confirms response format only. Network diagnostics map HTTP 401/403, redirects, TLS exceptions, socket timeout/deadline, invalid/oversize response and 429 separately, without logging response or query. Native cancel row invalidates request while preserving query. Unit and simulated transport/UI tests; external service acceptance pending. No new dependencies.


## 0.2.0-dev.146 — native result actions and TLS fixture

Use dedicated reusable row layout with separate plain-text title, domain, optional snippet; explicit long press copies link or transactionally creates WebLink in New (duplicate and workspace lock checks). No automatic persistence. Android instrumentation loopback SSLServerSocket with checked-in public test-only EC key/cert; test client custom trust only for positive fixture, standard hostname verification; negative uses default trust and redirect is rejected. Real socket and production HTTP/parsing code, not a live SearXNG upstream. Three new TLS tests plus UI binding regression. New CI pending.


## 0.3.0-dev.160 — carousel presentation and launch eligibility

`3606a06` Android CI 48994854505 and Device QA 48994854488 SUCCESS. All 11 secondary branch heads are ancestors; no open PR. Apply explicit PackageManager enabled overrides to application/activity, verify exported/permission/suspension and package/class identity, reuse the resolved application metadata, fail closed for interrupted or incomplete event reads and self launch. Do not clamp an invalid release index to a different card. Revoke presented selection on replacement, loading, cancellation, invalid coordinates, size/visibility/detachment and mismatched OPEN state. Preserve the requirement of a drawn CAROUSEL frame. JVM policy and Android bitmap regressions. New exact-SHA CI pending; physical HyperOS/TalkBack/Recents and operator HTTPS acceptance remain open. No release.


## 0.3.0-dev.161 — tap forwarding lifecycle isolation

`21d15d5` Android CI 48999027329 and Device QA 48999027313 SUCCESS. All 11 secondary heads unchanged and integrated; no open PR. Window-state subscription only while forwarding requested, usable and gesture capability present; failed subscription disables forwarding. Mode transitions invalidate the captured epoch; capture only at eligible DOWN, keep it across stream teardown, compare all overlay bounds and NOT_TOUCHABLE flags before dispatch, reject out-of-zone coordinates and stale display geometry. Stop screen polling during touch exploration and reuse screen readiness policy. Extend JVM condition matrix and existing disposable real tap/power-cycle test with subscription/availability assertions on enable, disable, sleep, wake and pause. No window contents or new permissions; no release. Exact new CI and physical OEM/TalkBack/secure-lock acceptance pending.


## 0.3.0-dev.162 — work-profile publication guard

`d6e3291` Android CI 49004598780 and Device QA 49004598769 were still running when work began. All 11 secondary heads unchanged, no open PR at start. Revalidate ready/empty secondary profiles after scanning and again on the worker after metadata/usage; require fresh membership, unlocked/nonquiet state and unchanged scope. Remove rejected scope from apps, metadata and uninstall authority; report status and enumeration failure, preserve workspace records and personal scan fast path. Do not query per app for profile revalidation. Before launch verify package and activity enabled, fresh application identity/enabled/suspension and final scope/state. JVM and personal/real fixture regressions updated; no physical work profile created or tested here. New CI pending. No release. Widget integration remains next.


## 0.3.0-dev.163 — widget binding lifecycle

`d6e3291` Android CI 49004598780 and Device QA 49004598769 SUCCESS; PR #11 `5144ef7` Android CI 49005027037 and Device QA 49005027091 SUCCESS on API26/35. All secondary work integrated in the next main update by ancestry, no release markers. Save pending request sequence alongside ID; reject stale restored callbacks without deleting the current transaction, leave explicit cancellation/repair available. Fresh startup retains orphan cancellation. Revalidate exact unique local HOME provider without sorting/label loading; verify successful unbound platform query before consent, legal one-time external stages and current configuration component before configure/complete. Preserve legacy state and existing host ownership checks. JVM stage matrix and durable preference regression added; new CI pending; actual third-party configuration/physical acceptance remains open. Next: widget provider lifecycle and physical QA.


## 0.3.0-dev.164 — widget provider lifecycle

`40555e1` Android CI 49006970227 and Device QA 49006970179 SUCCESS. All 12 secondary heads integrated, no open PR at start. Observe AppWidgetHost provider callbacks and recheck on resume; coalesce on main handler, skip non-root/non-visible/unchanged screens and defer through the existing gesture refresh path while editing. Root layout and comparison baseline share one binding snapshot. Track health and layout metadata (identity, configuration, min/resize/target/max dimensions, resize mode, layout and category). Reject size delivery from stale views if metadata changes. Preserve all durable placements, no rebinding or deletion on provider change. Add JVM revision comparison and real disposable host ID disappearance assertions. New CI pending; third-party physical provider update/configuration and work-profile/TalkBack acceptance remain open. No release. Next: physical QA checklist and accessible recovery flow, not speculative feature expansion.


## 0.3.0-dev.165 — explicit widget binding recovery

`88eb556` Android CI 49068362473 and Device QA 49068362438 SUCCESS. All 12 secondary heads unchanged and integrated; no open PR. Recover only a missing host ID with an exact valid pinned local HOME provider, never a still-owned ID, uncertain ownership, legacy or damaged pin. User confirmation and standard consent/configure flow; persistent replacement ID, same saved order and both orientation geometry, supported at full record count. Atomic completion swaps only the record and provider pin; cancellation leaves original intact, revalidate old ownership and new provider at completion, never delete old ID. Check available geometry before and after consent; show saved provider identity and status in accessible standard dialogs; remove invalid return-to-shelf action. JVM and state tests plus actual host-loss eligibility assertions. Full external consent/configuration recovery and physical TalkBack/OEM QA still open. No release. Next: acceptance matrix and actual UI recovery regression.


## 0.3.0-dev.166 — end-to-end recovery acceptance

`1c404d4` Android CI 49069821102 SUCCESS, Device QA 49069821101 in progress at start. All 12 secondary heads unchanged and integrated; no open PR at start. Extend existing disposable real-widget test: deny recovery eligibility for owned ID, delete fixture ID only, confirm/cancel actual production recovery dialog, reject stale saved-record confirmation, create new real host binding with pre-granted permission, verify provider pin and both orientation geometry/order, no pending metadata, preserved workspace, actual host view and repeated HOME creation. Clean only IDs allocated by the disposable test. No new dependencies, permissions, production signing or release. Real Android consent dialog and external configuration are not covered by the pre-granted debug fixture. Exact new CI pending; do not mark physical checks PASS. Remaining 0.3.0 gates: physical HyperOS navigation/lock/TalkBack, managed profile and third-party configuration/recovery, documented in QA_ACCEPTANCE and PHYSICAL_QA. Next independent software block: 0.9.0 benchmark coverage after verifying dev.166; keep physical acceptance open.


## 0.3.0-dev.167 — benchmark evidence quality (independent 0.9.0 work)

`1c404d4` CI 49069821102 / QA 49069821101 SUCCESS; PR #12 `ea3974c` CI 49070933791 / QA 49070933818 SUCCESS API26/35. Integrate exact tested ancestor in one fast-forward main update. No other branch changes. Prior real fixture scale 50/200/500/2000 already measured (DEV128–133); no claim of current physical energy measurement. Benchmark now requires QEMU; rejects ambiguous/missing PIDs, captures per-launch raw log, accepts one readiness marker with stable PID and successful start, records foreground/background/return PID observations, rejects duplicate or missing lifecycle phases, removes stale completion summary and records completed SHA, preserves widget recovery logcat. Legacy CSVs remain readable. New Python and shell regressions; no extra Gradle dependency/download. New CI pending. Physical gates remain open. Next: collect current benchmark results and compare only compatible workloads; physical battery and OEM acceptance still required.


## 0.3.0-dev.168 — standard short-tap replay

`6ac89cd` dev.167 Android CI 49075779353 / Device QA 49075779291 SUCCESS. All 13 secondary heads integrated, no open PR. Owner confirmed taps through invisible bottom zone work and requested removal of separate switch. Remove toggle and extra dialog, ignore obsolete tapThrough setting (no preference clearing or global enabling), retain main voluntary DP enable and Android accessibility permission, show explanatory RU/EN text and live availability. Automatically subscribe only while usable and capable; retain existing window epoch, slop, long-press/cancel, geometry, timeout, touch exploration, lock and pause guards. Device QA covers legacy false and absent pref, actual one-click replay in both side zones and three bottom positions, cancelled/long gestures and pause/wake; updated pure policy test. No new dependencies/permissions or release. Physical owner observation is limited to the reported bottom-zone behavior, new CI pending. Next: review current benchmark results and remaining physical acceptance.


## 0.3.0-dev.169 — measured baseline and independent timing

`89e706d` CI 49079293259 SUCCESS, QA 49079293258 in progress at start (API26 job SUCCESS). All 13 secondary heads integrated, no open PR at start. Actual dev.167 evidence in [DEV167_EMULATOR.md](docs/benchmarks/DEV167_EMULATOR.md): stable-PID readiness/return 5/5 both APIs, real 50 additional installed APK, widget recovery markers on both, API26 inconsistent TotalTime 79479 ms / WaitTime 501 ms retained, API35 no unflagged gfxinfo samples. Add independent host monotonic command timing with raw stdout/stderr and status; record ns in CSV, report ADB-inclusive elapsed separately, flag disagreement with device TotalTime without filtering it, clear stale raw launch evidence, Python regressions. Historical CSV remains readable. No physical SLA or optimization claim. New CI pending, no dependency or release. Next: review new timing evidence and frame coverage; close physical acceptance before stable release.


## 0.3.0-dev.170 — distinguish draw observation and timing coverage

`d4a1c44` Android CI 49080494279 / Device QA 49080494263 SUCCESS API26/35; all 13 secondary heads integrated, no open PR. Actual [DEV169_EMULATOR.md](docs/benchmarks/DEV169_EMULATOR.md): 5/5 host-clock samples both APIs, API26 anomalous 82204 ms TotalTime vs 512.88 ms host command wall, cache-refresh phase no valid frame samples both APIs, not evidence of jank. Test-only independent decor OnDraw listener counts callbacks without invalidation; endpoint visibility/hardware acceleration, observer identity/liveness, attach transition and cleanup guards; report raw count/stability, classify stable empty observation separately from missing timing after draw; retain original frame metrics coverage and historical compatibility, reject ambiguous draw records, Python regression. No new dependencies, no performance improvement claim or release. New CI pending. Next: close this measurement block after checking evidence, then complete backup/SAF and release-readiness software gates while physical acceptance remains open.


## 0.3.0-dev.171 — SAF completion and retention integrity

`a6d7304` Android CI 49082719403 / Device QA 49082719463 SUCCESS API26/35, all 13 secondary branches integrated, no open PR. Frame diagnostics: cache refresh zero draw callbacks with stable observer on both APIs (130.53/131.52 ms observation); no zero-duration frame or physical SLA claimed. [DEV170_EMULATOR.md](docs/benchmarks/DEV170_EMULATOR.md). Independent 0.9.0 data-safety block: re-list exact final ID/name after full byte readback even with no retention, reject surviving temp aliases, verify new copy and actual deletion after each rotation, stop on changed identity/bytes/cancellation, preserve verified copy on later rotation failure. SAF requires current unique folder and persisted grant before each backend operation, rejects returned foreign authority and parent IDs. Strict UTF-8 for portable backup reads/local copies/private undo text; legitimate replacement character remains valid. Seven provider-neutral fault-injection tests plus Android UTF-8 regression, no format change/new permission/dependency. Real external provider grant/revoke and power-loss acceptance remain physical tasks, no claim of cross-provider atomicity. New CI pending, no release. Next: verify CI, review restore journal and release-readiness gates.


## 0.3.0-dev.172 — first-swipe overlay lifecycle repair

`67ad9c4` Android CI 49085209494 SUCCESS; Device QA 49085209477 FAILURE, API26 job 150988953304 SUCCESS, API35 job 150988953042 single failure NavigationServiceTest post-wake right-edge BACK. Logged downs=0 cancels=0 generation=16->17 action=RECENTS sequence=9->9, probe focused/resumed. Confirms lost input during window generation change, exact triggering callback not recorded. No SAF assertion failure. Address two concrete churn paths: onInterrupt invalidates current gesture and pending replay without removing healthy windows, and identical generation remains during bounded 500 ms asynchronous attach; genuine geometry/security changes still rebuild/remove immediately. Readiness requires laid-out bounds, bounded retry cleanup, rebuild reason diagnostics (no touch coordinates), JVM ownership/attach policy regressions, real system interrupt regression, single first right swipe still mandatory, additionally verify received DOWN. No retries of failed swipe, no relaxed safety gates. New CI pending, no release. RestoreJournal work deferred until navigation green; next examine recovery journal and release-readiness gates.


## 0.3.0-dev.173 — restore journal identity and commit verification

`182d644` CI 49087126400 / QA 49087126353 SUCCESS API26/35, previous first-swipe regression passes; all 13 secondary heads integrated, no open PR. Require expected prepared undo before mutation and unchanged journal before clearing; verify clear actually removed pending; do not apply unexpected substituted undo on rollback. Strict UTF-8 for private workspace and restore journal; reject unsupported import settings before writing recovery snapshot; verify portable preference state and local script identity after commit. Five provider-neutral transaction tests and three Android storage regressions (invalid UTF-8, invalid settings, false commit), preserve existing process-kill QA, portable format unchanged. No new dependencies/permissions or release. New CI pending. Physical power-loss/SAF and release-readiness gates remain open.


## Исследование RuStore (2026-12-13)

[Полный аудит, остаточные задачи, архитектура двух каналов, монетизация и checklist R01–R12](research/RUSTORE_PUBLICATION_AND_MONETIZATION.md). Документационная фиксация без изменений APK, versionCode, CI-конфигурации и зависимостей. Не начинать публикацию или платёжную интеграцию по одному факту наличия исследования; сохранять точный SHA и отдельные доказательства для подписанного RuStore-кандидата.


## 0.3.0-dev.174 — main-roadmap release readiness

`d1a4d04` Android CI 49088615638 / Device QA 49088615577 SUCCESS (API26/35), docs-only `038953b` Android CI 49089696509 SUCCESS (Device QA path filter skips docs). All 13 secondary branches integrated; no open PR. Owner explicitly defers RuStore adaptation until complete main project, no parallel development/flavors or store restrictions. General production upgrade gate: QEMU checks before install/uninstall, exact single installed base.apk path and on-device SHA-256 against source artifacts on both versions, stable single PID and resumed launcher/setup foreground, archived historical process log, clean main log buffer before candidate on disposable emulator, unique candidate pre-draw marker, fail-closed proof cleanup, real shell fault-injection suite wired into ordinary CI, existing baseline/signing/publication gates unchanged. Historical baseline foreground is not full readiness; this does not prove user data migration of production binaries beyond existing checks. New CI pending; no signing or release requested. Next: review remaining functional requirements and physical acceptance; do not begin store adaptation.


## 0.3.0-dev.175 — notification lifecycle and independent consent (U28/U31)

`f9c723f` Android CI 49091356790 / Device QA 49091356765 SUCCESS API26/35, all 13 secondary branches integrated, no open PR. Production upgrade shell fault-injection passed ordinary CI; real production-signed upgrade remains untested for new gate. Main functional block: refresh badges and DPW projections on HOME resume, clear both with absent listener, scope listener publication/cleanup to current instance, reset on new connection, handle preference clear and invalid badge mode, keep opt-ins independent, distinguish unavailable provider snapshot from actual empty list, reject revoked/changed permission before publication, clear on provider/metadata failure. Three JVM regressions and Android no-listener resume regression; real notification grant/revoke and actual external notification contents remain physical acceptance. No new dependency/permission, no RuStore adaptation, no release. Next: review U14/U28 usage statistics and remaining functional acceptance, then signed candidate only when authorized.


## 0.3.0-dev.176 — usage statistics and unused-app recommendations (U14/U28)

`2c4227e` Android CI 49092778707 / Device QA 49092778703 SUCCESS API26/35; all 13 secondary branches integrated, no open PR. Bounded 100000-row usage-event accumulator, all rows count toward limit, no partial success on truncated/malformed/out-of-order foreground events, personal IDs only, consecutive foreground dedup and other-package session separation. Consent epoch captured before worker and checked before publication; local launch count saturates, last observed launch does not regress on clock rollback, invalid persisted stats excluded. Recommendations remain explicit local-observation suggestions, not proof of disuse; invalid/future timestamps are not candidates; locked workspace rejected, positive action disabled until selection, exact selected entries and current eligibility revalidated before all-or-nothing archive, localized failure notice. Seven new JVM tests. Real Usage Access, Android retention limits and physical recommendations remain open. No new dependency/permission, no RuStore adaptation, no release. New CI pending. Next: review remaining functional/physical acceptance and targeted real integration tests.


## 0.3.0-dev.177 — usage ranking regression and consent invalidation

`77c8f45` CI 49094944447 FAILURE (one stale ranking oracle); QA 49094944462 in progress when checked. Keep invalid timestamp exclusion; expand independent ranking oracle and explicit invalid/tie/lazy cases, reject nonpositive system event time, clear retained consent snapshots and epoch on preference changes and observed access loss. New CI pending, no release. Physical Usage Access not verified.


## 0.3.0-dev.178 — Usage Access integration

`cc3f6a6` CI 49096072957 / QA 49096072912 SUCCESS API26/35. Main-thread consent state invalidates old generation on HOME return, preserves unchanged snapshots, rejects late publication. Device test only with disposable and catalog fixture flags plus emulator hardware check; one AppOps setting restored in finally and only the test-only catalog package stopped. Real provider event must be newer than the fixture launch start. No shell AppOps commands in production. New CI pending, no release.


## Следующий этап 0.4.0 — зафиксирован, не начат

После стабилизации 0.3.0 выполнить [R40-01–R40-20](ROADMAP_0_4_0.md). Сначала проверить доступность достоверных системных задач и подтверждаемых действий управления на целевых API; не выдавать UsageStats за полный Recents. Новый вертикальный список, режим закрепления, закрытие задач/процессов, менеджер задач и полный Material 3 входят в один этап. Не начинать их в текущем dev.178, не добавлять зависимости/разрешения заранее и не ослаблять release/QA gates.


## 0.3.0-dev.179 — notification integration

`f93cc15` CI 49097833330 / QA 49097833221 SUCCESS API26/35, docs-only `3a26bc6` CI 49100043032 SUCCESS. Main-thread notification callback coalescing, immediate explicit refresh, cancellation on listener teardown; real notifications from disposable catalog fixture with fixed IDs and DUMP-protected control. Device QA checks independent opt-ins, private and summary exclusions, removal/repost/revocation. Fixture only permission grant, restore in finally; new CI pending. No new production permission/dependency or release. Remain on 0.3.0.
