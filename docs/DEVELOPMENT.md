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
| HOME, жесты, настройки | HomeActivity.kt, PlatformWindow.kt, WindowHitBounds.kt, SystemSettingsDialogs.kt |
| Прокручиваемые сетки | WorkspaceGridAdapter.kt, core/GridSlots.kt, core/WorkspaceGeometry.kt. Стиль WorkspaceGrid применяется только к рабочему столу и открытым папкам |
| Измерение привязки и кадров | androidTest/WorkspaceGridProbe.kt, androidTest/WindowFrameProbe.kt, scripts/grid_bindings.py, [протокол](PERFORMANCE_DEV228.md) |
| Холодный запуск | DesktopRenderTiming.kt, scripts/desktop_render.py, scripts/compare-emulator-apks.py, [методика](PERFORMANCE_DEV226.md) |
| Встроенные значки папок и первый кадр | FolderIconDrawable.kt, FolderArtworkCache.kt, HomeActivity.BadgeIcon, FolderArtworkCacheTest.kt, [методика и лимиты](PERFORMANCE_DEV233.md) |
| Первый кадр HOME и повторные запросы | HomeFrameProbe.kt, CatalogAttempts.kt, scripts/home_frame.py, [методика и ограничения](PERFORMANCE_DEV232.md) |
| Первый кадр загрузки | LoadingPass.kt, LoadingFrame.kt, scripts/loading_frame.py, [протокол и интерпретация](PERFORMANCE_DEV230.md) |
| Обработка каталога при запуске | CatalogStartupTiming.kt, CatalogMetadataProjection.kt, core/ProfileScanPolicy.kt, scripts/catalog_startup.py, [протокол](PERFORMANCE_DEV229.md) |
| Запуск с установленными приложениями | core/CatalogActivityGroups.kt, androidTest/InstalledCatalogScaleTest.kt, scripts/catalog-scale-qa.sh, scripts/catalog_cold_start.py, scripts/emulator_launch.py, [методика](PERFORMANCE_DEV231.md) |
| Каталог и данные | OfflineCategories.kt, OfflineCategoryCache.kt, ProfileCatalog.kt, WorkspaceStore.kt, core/Workspace.kt, core/Inventory.kt |
| Поиск и размещение | EmbeddedSearchSettings.kt, EmbeddedFilterDialogs.kt, SearchSettingsDialogs.kt, core/SearchDialogDraft.kt, LauncherSearchStore.kt, LauncherUsageStore.kt, core/SearchMatcher.kt, core/SearchSources.kt, core/DropPlan.kt, core/WorkspaceGeometry.kt, core/FolderAccess.kt, WorkspaceDialogs.kt, WorkspaceDialogChoices.kt, IconSettingsDialogs.kt, IconDialogChoices.kt |
| Виджеты, иконки, badges | core/DesktopWidgetPlanner.kt, WidgetShelf.kt, WidgetDialogs.kt, WidgetEditChoices.kt, WidgetPlacementDialogs.kt, core/WidgetPlacementDraft.kt, core/WidgetGridPreviewGeometry.kt, WidgetDialogLabels.kt, IconPack.kt, IconOverride.kt, NotificationBadges.kt |
| Копии и восстановление | BackupDialogs.kt, BackupMenuAction.kt, DocumentPickerIntent.kt, core/BackupPreview.kt, AutoBackup.kt, BackupDocuments.kt, SafBackupTarget.kt, RestoreJournal.kt, core/BackupCrypto.kt |
| Обои | WallpaperDialogs.kt, WallpaperScriptDialogs.kt, core/WallpaperScriptDraft.kt, WallpaperMediaDialogs.kt, WallpaperMenuLabels.kt, DpWallpaper.kt, DpWallpaperRenderer.kt, DpWallpaperSettings.kt, WallpaperSignals.kt, DpWallpaperService.kt, MatrixRain.kt, core/WallpaperDsl.kt, core/SceneExpression.kt, core/SceneTextStyle.kt |
| Медиа | GifWallpaper.kt, VideoWallpaper.kt, VideoTranscode.kt, VideoOutputVerifier.kt, VideoConversionSettings.kt, ShortVideoTranscode.kt, ShortVideoSource.kt, AvcBufferEncoder.kt, SequentialVideoFrames.kt, core/SdrI420.kt, core/I420InputWriter.kt, core/SdrYuvRgb.kt, core/Yuv420FrameSampler.kt, WallpaperMediaArchive.kt |
| Обновления | LauncherUpdateController.kt, ReleaseUpdates.kt, PlatformPackage.kt, UpdateProvider.kt, core/UpdatePolicy.kt |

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

## Текущие задачи и история

- [TODO](../TODO.md) — активные оптимизации и отложенные задачи стабилизации.
- [Аудит зависимостей и модульность](OPTIMIZATION.md).
- [Архив истории dev.122–179](history/DEVELOPMENT_DEV122_179.md) и [дорожная карта dev.60–179](history/ROADMAP_DEV60_179.md).
- [ТЗ 0.4.0](ROADMAP_0_4_0.md) — не начинать до стабилизации 0.3.0.

Dev.183 `968ec21`: CI 49112442640 / QA 49112442633 SUCCESS API26/35; compact host probe verified full data. Dev.184: core/CompactCategoryReader.kt reads DPCAT001 with bounded index, zlib, batch and LRU; CI generates a small fixture from the real Python writer for both block sizes. Reader isolated from production, full digest/extraction/metadata adapter and Android comparison remain open. No new dependency. [Optimization](OPTIMIZATION.md).

Dev.185: optional full compact catalog comparison via [compact-catalog-android-qa.sh](../scripts/compact-catalog-android-qa.sh), enabled by `[compact-catalog-qa]` push marker, PR title marker or workflow_dispatch input. Uses exact already-built debug/test APKs and private disposable QA directory, no additional source downloads or Gradle build. Fail on missing per-run token evidence or test failure. Two host exporter regressions validate exact fixture fingerprints and invalid input/output rejection. See [OPTIMIZATION.md](OPTIMIZATION.md).

PR #13 initial CI failed before Android build due to corrupted orchestration shell assertion. Fixed test and added binary transfer/evidence regression with stubbed adb; exact installed APK SHA verification added. dev.184 CI/QA SUCCESS; new PR CI pending.

Dev.185 PR #13 c043018 verified full Android comparison on API26/35; merged ad69204. Dev.186 core/CompactCategoryBlock.kt owns primitive decoded arenas, CompactCategoryReader owns reusable bounded buffers and Inflater lifecycle. Retained cache payload diagnostic excludes process overhead. Existing full benchmark is requested on this revision; production SQLite remains. See OPTIMIZATION.md for exact baselines.

Dev.187: extracted EmbeddedSearchSettings, EmbeddedFilterDialogs and WallpaperDialogs; HomeActivity retains network request ownership, workspace mutations and render policy. New Android preferences tests; no catalog format change while dev.186 comparison runs. Separate PR avoids cancellation of main QA.

Dev.187 merge 6d82367 CI/QA SUCCESS. PR #15 merged c283d47 after full Android comparison. Experimental compact components core/CompactCategoryIndex.kt, CompactCategoryBlock.kt, CompactCategoryReader.kt; index and block payload diagnostics are not whole-process RAM. See COMPACT_CATALOG_EXPERIMENTS.md.

Dev.189: CompactCategoryReader batch uses a bounded LongArray grouping key and snapshotted input; QA records successful decode deltas, first-pass and repeated synthetic workload. Keep existing full Android equivalence gate. See COMPACT_CATALOG_EXPERIMENTS.md.

Dev.190: platform sequential decoder reuses SDR color tables and frame pixels, bounded pure Kotlin YUV crop sampler with JVM parity tests. Android CI adds DEX namespace instruction accounting (not library marginal APK size), no dependency changes. Compact catalog experiment paused after dev.189 full equality; SQLite retained.

Dev.190 f8de11a CI/QA SUCCESS; DEX namespace report confirmed. Dev.191 VideoOutputVerifier is independent of Media3 and shared by both exporters. VideoWallpaperTest logs actual encoder outcomes and verified output; SdrSamplingBenchmarkTest compares reference and optimized 720p sampler with exact pixel parity. Device reports include media-qa.txt. No runtime dependency changes.

Dev.192: Yuv420FrameSampler bounded bulk row access and direct fallback; VideoConversionSettings owns options dialog and preferences, VideoConversion owns export lifecycle. HomeActivity uses settings module. New parity/restore regressions and three-way SDR measurements.

Backup UI follow-up: BackupDialogs renders read-only auto status, copy lists, inventory summary and restore confirmation; BackupPreview calculates counts and bounded missing previews. HomeActivity owns all document I/O, lock checks, SAF tree rechecks, restore journal and workspace commit. Separate PR while dev.192 Device QA runs.

Dev.193 integrates backup UI and I420 modules after both PRs passed CI/QA; restores measured faster two-pass RGB conversion. ShortVideoSource scans real timestamps, AvcBufferEncoder selects/configures codec and queues frames; exporter owns codec/muxer lifecycle. [Media measurements](MEDIA_ENCODING_OPTIMIZATION.md).

Dev.194: HomeActivity delegates media preview/tint/system wallpaper and localized DPW menu labels. Conversion/session, GIF storage and HOME rendering remain with activity. QA_ACCEPTANCE.md is current gate; historical entries moved to docs/history/QA_DEV58_125.md and QA_DEV126_193.md.


Dev.195: widget menu, binding health, provider search/selection and width dialog moved to WidgetDialogs; WidgetDialogLabels handles localized state/placement/duplicate labels. HOME retains permission flows, mutation, provider revalidation and placement checks. Four Android label regressions. Dev.194 exact-SHA CI/QA SUCCESS; dev.195 pending.

Dev.196: separate script editor and library manager presentation; core/WallpaperScriptDraft validates title and source, selects initial/example DSL and retains active-script save semantics. HOME owns capture/activation, image generation, SAF and render policy. Five JVM regressions. Dev.195 Android CI SUCCESS; Device QA 49210709894 SUCCESS. PR CI/QA pending.

Dev.197: BackupMenuAction and BackupDialogs isolate document menu, format/share/day/confirmation presentation; DocumentPickerIntent builds SAF intents. HOME retains request codes, grants, I/O, lock checks and restore journal. Four Android regressions. Dev.195 exact-SHA CI/QA SUCCESS; dev.196 PR #18 gates pending at preparation. No release.

Dev.198: SearchSettingsDialogs handles alias, search engine/order and hidden-result manager presentation; core/SearchDialogDraft.kt holds alias parsing and independent selection snapshot. HOME owns preferences, exclusion mutations and search refresh. Five JVM regressions. PR #18/#19 CI/QA SUCCESS and merged; main merge gates and new PR pending.

Dev.199: WorkspaceDialogs handles name, empty desktop actions, sorting/extraction, appearance, folder modes and panel-size UI; WorkspaceDialogChoices separates typed menu actions and bounded panel options. HOME retains all mutation, orientation and capacity checks. Five Android regressions. Main dev.197 CI SUCCESS, QA in_progress; dev.198 CI SUCCESS, QA in_progress; dev.199 PR pending.

Dev.200: IconSettingsDialogs owns icon and dock presentation; IconDialogChoices owns typed override selection, missing pack projection and bounded dock draft/order. HOME retains profile checks, worker, package resource lookup, preferences and cache invalidation. Five JVM regressions. PR #20/#21 CI/QA SUCCESS and merged; main dev.199 and dev.200 gates pending.

Dev.201: [dev.180/200 measured comparison](PERFORMANCE_DEV180_200.md), scripts/emulator-cpu-window.py captures independent 30-second foreground/background app-process CPU counters on disposable debug QEMU only; PID/starttime and clock rate validated; raw JSON retained, no assumed ticks rate, no energy claim. Six host regressions. Main dev.199 and PR #22 CI/QA SUCCESS; main dev.200 and dev.201 pending.

Dev.202: paired-startup.yml and compare-emulator-apks.py use two pinned existing successful debug artifacts (dev.180/200), one disposable API35 emulator, ABBA installation blocks, unique stable-PID readiness, independent host wall, PSS and installed SHA verification. Seven host regressions. No rebuild for the experiment; standard CI/QA unchanged. Results pending.

Dev.203: actual paired startup and repeated idle CPU evidence recorded. ReleaseUpdates.installedVersion reads lightweight PackageInfo once for code/name; UI history and notes use one fresh pair. Signer verification retains live signing flags. HOME logs numeric main-thread startup tail (history, pin, backup schedule, first resume); no lifecycle work deferred or removed. Paired script reports complete unique phase groups and valid counts, preserves raw records and primary summary. Three host and one Android regression. Main dev.200, PR #23/#24 CI/QA and paired SUCCESS; new gates pending.

Dev.204: CatalogMetadataProjection preserves primary activity order, live labels and checkpoints, lazily reads Android category only for offline misses; startup-only aggregate label/group timings and fallback/failure counts, no per-app clock on routine refresh. Six JVM regressions. Repeat ABBA phase evidence recorded; PSS direction reversed between runs. Dev.203 Android CI/paired SUCCESS, QA pending; new gates pending.

Dev.205: actual dev.204 label/group timings recorded. CatalogLabelTrial (androidTest only) compares serial vs two workers on up to 200 real primary activities, warmed ABBA, exact ordered label parity, wall/thread CPU/PSS, timeout and cleanup. Scale QA requires all four records. Paired workflow now pins successful dev.200/204 APK artifacts instead of repeating historical dev.180/200. Production serial label policy unchanged; no speed claim. Main dev.202 and PR #25/#26 CI/QA/paired SUCCESS; new gates pending.

Dev.206: fix dev.205 androidTest PSS Long callback and stale scale host fixture; retain strict four-label-record gate, add six negative cases and same bounded workload/CPU/PSS validation. Actual dev.200/204 pair SUCCESS; real label trial not executed due to failures. New CI/QA pending.

Dev.207: SearchRowMenu/SearchRowAction and RecommendationDialogs/RecommendationSelection isolate presentation and local selection. HOME retains contact consent/visibility checks on show and action, clipboard sanitization, URL validation, lock, current recommendation confirmation and atomic mutation. Eight JVM regressions; real recommendation UI remains open. Dev.206 CI/QA/paired SUCCESS; merged c84c931. Real warm label trial rejected parallel production path; repeated pair reverses prior speed result.

Dev.208: user-requested bottom-row fix. GridSlots.desktopCount and GridMetrics.count keep exactly viewport capacity while all shortcuts fit; WidgetScrollWindow uses same rule. Actual overflow keeps spare placement row, folders retain count(). Root geometry uses twice rounded 6dp padding; ordinary desktop GridView has no duplicate padding. JVM boundary and real disposable GridView tests cover last slot, dock disabled/enabled, true overflow; physical acceptance pending. PR #28 CI/QA SUCCESS, merged d396e77.

Dev.209: WallpaperScriptDialogs now owns saved-script list, bounded thumbnail adapter dismissal, typed actions, preview/delete prompts, four image slots, live-data selection and notification notice. HOME retains library/generation mutation, lock/busy guards, SAF, consent and rendering. Busy guards also cover script action/confirmation and image removal. Five Android regressions for order, request IDs, active label, keys and localization. Dev.208 build SUCCESS, Device QA pending; integrate sequentially.

Dev.210: WallpaperSettingsDialogs owns procedural/solid/video/GIF menus, preset/palette/numeric pickers and preview. WallpaperAction is the single source for localized action labels and typed dispatch; WallpaperNumberSetting retains original keys/allowed values. HOME retains preference mutation, script capture, media cleanup, SAF, lock and busy guards. Palette/numeric/static now recheck lock before write; media requests recheck busy/lock after selection. Single-choice dialogs dismiss before the callback. Three Android regressions, no new dependencies. PR #29/#30 CI/QA SUCCESS, merged dce271c/15337ee; main checks pending.

Dev.211: saved-video presentation moved into WallpaperMediaDialogs.savedVideos/videoSort/confirmVideoDelete. SavedVideoRow and SavedVideoAction preserve identity/order/localization; sort labels are explicit. HOME owns durable selection, journal guard, file operations and conversion, and revalidates lock/busy/lifecycle/file presence on nested callbacks. Thumbnail adapter closes on dismissal. Four Android regressions, no new dependencies. Dev.210 CI/QA SUCCESS; merged b593d50. Physical media and recommendation UI acceptance remain open.

Dev.212: main dev.210 and PR dev.211 Device QA failed on API26 DesktopBottomRowTest (72→78, 66→72 adapter cells across activity launches), API35 passed. Candidate fix: activity-local WorkspaceViewport records actual positive padded root geometry against current estimate; initial and dispatched padding share one policy, HOME ignores transient IME padding while adjustResize is measured. Layout/inset checks are coalesced, stale/destroyed roots ignored, re-render only when measured area differs and no active drag/inline edit. Tests now perform real shortcut drag within same measured viewport with/without dock, verify persisted placement, re-open against actual capacity, verify genuine overflow; three JVM regressions. Root-cause hypothesis requires new API26/35 run; do not merge until verified. No new dependencies.

Dev.213: Workspace.archiveRecommended validates the full selection before one transaction, allocates both orientations through one sparse archive index, rejects hidden/stale/duplicate/locked/full selections; HOME keeps UnusedPolicy.confirmed, panel protection and durable rollback. Six JVM regressions and real disposable settings/dialog integration (cancel, disabled confirm, fresh local usage evidence, locked layout, atomic archive, empty state), marker DP_RECOMMENDATION_UI_PASS. Dev.212 build SUCCESS, Device QA pending; separate stacked PR avoids canceling previous QA. Physical acceptance still open.

Stable v0.1.6 (214) published from `801ec15`: Android CI 49342419411 SUCCESS, Device QA 49342419302 SUCCESS, release 49345341904 signing, API26/35 production upgrade and publish SUCCESS. Public assets: APK 50813191 bytes, SHA256 b88464674952899ca182774e06a8962aee19d5332d36f3297172760331c7e7b2; checksum and update.json present. Physical acceptance remains open.

Dev.215: profile status, language and performance dialogs now use activity-scoped SystemSettingsDialogs and immutable diagnostics. HOME retains profile refresh, language mutation, cache/sample reset and lifecycle checks; existing labels, order and sample semantics preserved. Seven Android regressions, no new dependencies. CI pending.

Dev.215 PR #34 8c34ed0: Android CI 49349400116 / Device QA 49349399848 SUCCESS; merged 61f3855.

Dev.216: typed widget action menu, pending/damaged state presentation, remove/resize/recover dialogs; lifecycle and lock checks, current record/orientation/provider revalidation, exact pending metadata snapshot, prevent stale add choice from cancelling a newer request. Seven JVM regression methods; no new dependencies. CI pending.

Dev.216 PR #35 0335ece: Android CI 49353520867 / Device QA 49353520979 SUCCESS; merged 500e413. Main dev.215 CI 49353207411 / QA 49353207397 SUCCESS.

Dev.217: extract widget grid and position dialogs, pure orientation-specific draft conversion and bounded preview, planner-owned exact anchor enumeration with one baseline and expected-ID set, reject stale records/viewport/workspace/provider tiles at commit. Eight JVM regression methods; no new dependencies. CI pending. No measured speed claim.

Dev.217 PR #36 7230bd3: Android CI 49359802204 / Device QA 49359802083 SUCCESS; merged 71982be. Main dev.216 CI 49359489631 / QA 49359489825 SUCCESS.

Dev.218: size-local square-cell projection, cached axis line coordinates and sorted visible occupied rectangles, one batched grid-line draw, reusable draft RectF, no per-cell objects in onDraw, retained touch and accessibility validation. Eight JVM geometry regression methods; existing Android touch/accessibility tests retained. No bitmap or new dependency. CI pending. No measured CPU, memory or energy claim.
