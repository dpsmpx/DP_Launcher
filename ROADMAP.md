# План развития DP Launcher

**Стабильная ветка 0.3.x.** [Версия 0.3.0](https://github.com/dpsmpx/DP_Launcher/releases/tag/v0.3.0) вышла с кодом 234. В [стабильной 0.3.1](https://github.com/dpsmpx/DP_Launcher/releases/tag/v0.3.1) (235) появился переключатель видимости SearXNG в командной строке. [Последний стабильный APK](https://github.com/dpsmpx/DP_Launcher/releases/latest) · [Протокол приёмки](QA_ACCEPTANCE.md).

## Что реализовано

Единый HOME, каталог и одноуровневые папки, жесты, фиксированная/прокручиваемая сетка, локальный поиск и контакты, ярлыки, док, виджеты, темы/значки, DPW 1/GIF/видео, библиотека медиа, резервирование/перенос данных, встроенные обновления и опциональная системная навигация. См. [руководство](docs/USER_GUIDE.md).

На Redmi Note 13 владелец установил 0.3.0 через встроенное обновление и подтвердил работу жестов, резервного копирования, восстановления, Doze и видеокодеков. Энергопотребление по его оценке нормальное. Рабочие профили, сторонние виджеты и TalkBack остаются в программе испытаний, но по решению владельца не блокируют приёмку 0.3.0 и переход к следующему этапу. HDR не проверен.

## Утверждённый план до 1.0

| Этап | Задачи | Условие завершения |
|---|---|---|
| 0.1.2, код 59 | Интегрировать исправления PR #2, ограниченный повтор сетевого запроса, выбор поисковой системы, обновление документации; выпуск без prerelease | Android CI, Device QA и production upgrades с пяти публичных версий на API26/35; публикация точного подписанного APK |
| 0.2.0 | Расширение веб-, контактного и командного поиска; встроенная выдача только после выбора разрешённого API и оценки приватности/лимитов | Проверка источников, UI, отказов, отсутствия фоновой отправки запросов |
| 0.3.x | Системная интеграция, жесты, профили, виджеты, доступность, скриптовые обои и настройка поиска | [Проверки на API 26/35 и отчёт владельца](QA_ACCEPTANCE.md). Расширенная матрица устройств сохраняется для дальнейших испытаний. |
| 0.4.0 | Новое окно открытых задач вместо карусели, интерактивное закрытие/завершение приложений, менеджер задач, системный свайп HOME/PiP, плавающие окна и split-screen, весь UI Material 3. [Требования R40-01–R40-26](docs/ROADMAP_0_4_0.md) | Подтверждённые возможности Android, реальные операции, доступность, сохранность данных и регрессии |
| 0.9.0 | Финальная стабилизация: реальные каталоги 50/200/500/2000 приложений, холодный/тёплый старт, кадры, память, батарея, SAF/Doze/перенос данных | Измерения по ТЗ, устранение блокирующих дефектов, регрессии |
| 1.0.0 | Первый полноценный стабильный выпуск | Полная согласованная приёмка, подписанное обновление, документация и отсутствие известных блокеров |

Номера будущих выпусков служат ориентирами. RuStore остаётся отдельным этапом после 1.0.

## В разработке — 0.4.0

В dev.240 добавлен [выбор пары открытых задач](docs/NAVIGATION.md#две-открытые-задачи-с-root) на совместимых устройствах с root. В dev.241 добавлены [плавающие окна](docs/NAVIGATION.md#плавающие-окна). В dev.242 начат [переход на Material 3](docs/MATERIAL_3.md). В dev.243 перенесены строка поиска, результаты и выбор источников, добавлена навигация стрелками. Остаются остальные экраны и проверка на физических устройствах.

В dev.239 добавлены [быстрый свайп домой](docs/NAVIGATION.md#быстрый-свайп-домой) и проверка системного PiP с отдельным видеоплеером. Проверка на HyperOS остаётся в плане.

В dev.238 появился [менеджер задач](docs/NAVIGATION.md#менеджер-задач) с ручным обновлением и закрытием доступных окон после подтверждения.

В dev.237 добавлено [опциональное управление задачами с root](docs/PLATFORM_0_4.md#режим-root). Стандартный режим не запрашивает root.

В dev.236 подготовлены [матрица возможностей Android](docs/PLATFORM_0_4.md) и [прототип нижнего жеста](docs/NAVIGATION.md#переключатель-dp). Системный обзор показывает задачи, DP отдельно предлагает ярлыки из истории запусков. До проверки на устройствах новый режим включается вручную.

Решение владельца от 13 декабря 2026: заменить карусель полным вертикальным списком открытых задач (одна строка на приложение, последние снизу), предусмотреть HOME снизу, прокрутку, зоны отмены и закрепления окна. В закреплённом режиме — два разных действия закрытия/завершения, закрытие всех задач без принудительной остановки фоновых процессов, отдельный менеджер задач. Весь интерфейс перевести на Material 3. Дополнение владельца 15 декабря 2026: настоящий системный переход HOME свайпом снизу вверх с PiP, плавающие миниокна как в MIUI и разделение экрана; приоритет штатных возможностей, собственная оркестрация DP только при подтверждённой поддержке, честные ограничения. [Подробное ТЗ, ограничения платформы и приёмка](docs/ROADMAP_0_4_0.md). Реализация 0.4.0 в выпуски 0.3.x не входит.

## Отложенный этап: RuStore

Решение владельца от 13 декабря 2026: сначала полностью выполнить общий план проекта до 1.0, включая функциональность и приёмку. Только затем отдельным этапом подготовить адаптацию для RuStore. До этого не вводить ограничения магазина, не создавать отдельные flavor/ветку для RuStore, не разрабатывать два канала параллельно, не удалять встроенные обновления и разрешения ради магазина. [Исследование RuStore и перечень R01–R12](docs/research/RUSTORE_PUBLICATION_AND_MONETIZATION.md) сохраняются как отложенная справка. Цена, Pro-модель, applicationId и публикация не утверждены. Текущий приоритет — полная основная версия и общие критерии готовности.

## Дальнейшие проверки

- Расширить проверки системной навигации, клавиатуры и блокировки на разных прошивках. Проверить профили, сторонние виджеты и доступность по [физической матрице](docs/PHYSICAL_QA.md).
- Проверить отмену обновления, переключение каналов, отзыв доступа к папке копий и восстановление после сбоя питания.
- Измерить запуск, память и энергию на телефонах, включая воспроизведение видео и HDR. [Замеры на эмуляторах](docs/PERFORMANCE_DEV233.md) приведены отдельно.
- Проверить внешнюю выдачу SearXNG при наличии разрешённого сервера. Это дополнительный режим. Обычный поиск через браузер работает без него.

[Матрица приёмки](QA_ACCEPTANCE.md) · [Физические проверки](docs/PHYSICAL_QA.md) · [Исходное ТЗ](RESEARCH_AND_REQUIREMENTS.md) · [История инкрементов до dev.58](docs/history/ROADMAP_THROUGH_DEV58.md).

## История оптимизации до выпуска 0.3.0

Ниже приведены решения и результаты на момент каждой итерации. Актуальные задачи собраны в [TODO.md](TODO.md).

Dev.185 PR #13 `c043018`: Android CI 49117862651 / Device QA 49117862675 SUCCESS API26/35; полная сверка 3 456 994 строк и metadata обоих вариантов, PR слит ad69204. Batch 512 запросов, медиана API26 SQLite 15.8 ms / DPCAT128 74.5 ms / DPCAT512 242.8 ms; API35 5.5 / 95.8 / 306.0 ms. Рабочая SQLite сохранена. Dev.186: компактные ASCII arena/offsets/packed IDs, повторное использование bounded inflate buffers, пять дополнительных JVM-регрессий, диагностика payload cache, полный повтор измерений. [Аудит](docs/OPTIMIZATION.md). Новый CI ожидается.

## История

- [Записи dev.60–179](docs/history/ROADMAP_DEV60_179.md) — все перенесённые записи, решения владельца и ссылки на фактические CI.
- [Ранняя история до dev.58](docs/history/ROADMAP_THROUGH_DEV58.md).
- [История разработки dev.122–179](docs/history/DEVELOPMENT_DEV122_179.md).

Dev.187 (отдельный PR, пока QA dev.186 выполняется): настройки и диалоги фильтров встроенного поиска, UI имени/справки/предпросмотра обоев отделены от HomeActivity. Рабочий SQLite и компактный reader не меняются до результатов dev.186. Android CI dev.186 SUCCESS, Device QA ожидается. Четыре Android-теста настроек. [TODO](TODO.md).

Dev.187 merge 6d82367 CI/QA SUCCESS; PR #15 d2064d6 CI 49122657586 / QA 49122657547 SUCCESS, merge c283d47. Dev.188: primitive binary index, no retained per-block keys/descriptors, byte-to-byte boundary validation, index payload diagnostics. Full comparison pending. [Измерения](docs/COMPACT_CATALOG_EXPERIMENTS.md). Production SQLite unchanged.

Dev.188 379d35d Android CI 49125574563 / Device QA 49125574653 SUCCESS. DPCAT64 index payload 2674554 bytes; open 23.774/54.301 ms API26/35, batch 8.606/11.320 ms vs SQLite 4.613/5.837. Dev.189 reduces batch grouping allocation and adds first-pass/hot workload plus decode diagnostics. [Measurements](docs/COMPACT_CATALOG_EXPERIMENTS.md). No production catalog change; new CI pending.

Dev.189 a585bde CI 49130927495 / QA 49130927580 SUCCESS. Compact research paused: full equality, DPCAT64 scattered batch 7.002/9.679 ms versus SQLite 4.510/5.423 ms; hot synthetic 0.817/0.931 ms. Dev.190 optimizes platform SDR decoding (lookup tables, crop sampler, reusable pixels) and adds actual DEX namespace instruction accounting. Production Media3 and SQLite retained; new CI pending.

Dev.190 f8de11a Android CI 49134385136 / Device QA 49134385240 SUCCESS; debug DEX Media3 1102244 instruction bytes (not removable size). Dev.191 separates platform output verifier, adds same-process 720p pixel parity and timed real video QA with independent backend status. Device evidence pending; no dependency removal.

Dev.191 5445bc6 Android CI 49139078312 / Device QA 49139078358 SUCCESS. Real Media3 trim errors on both emulators, platform trim/fit/minute validated; SDR exact but no consistent CPU gain. Dev.192 bounded bulk row reads and chroma reuse, three-way parity benchmark, separated VideoConversionSettings and typed restore. New exact-SHA CI pending; no dependency removal.

Independent backup UI PR while dev.192 QA runs: BackupPreview read-only summaries, BackupDialogs copy and confirmation UI. Restore lifecycle, SAF and journal remain in HomeActivity. Four JVM regressions, no version bump pending integration. [TODO](TODO.md).

Dev.192 exact-SHA CI/QA SUCCESS. PR #16 backup UI and #17 I420 preparation both exact-SHA green, merged 8e4f1f2 / 98bcc02; no overlapping files. Dev.193 retains measured bulk YUV/UV transfer, restores faster two-pass RGB conversion, extracts ShortVideoSource and AvcBufferEncoder. [Measured evidence](docs/MEDIA_ENCODING_OPTIMIZATION.md). Combined exact-SHA CI pending.

Dev.193 06412d5 CI 49147610154 / QA 49147610063 SUCCESS; exact SDR/I420 comparison both APIs; bulk UV retained. Dev.194 separates wallpaper media dialogs and localized menu labels, preserves activation checks, restructures QA documentation into active gate and history. New CI pending.

Stable v0.1.6 (214) published from `801ec15`: Android CI 49342419411 SUCCESS, Device QA 49342419302 SUCCESS, release 49345341904 signing, API26/35 production upgrade and publish SUCCESS. Public assets: APK 50813191 bytes, SHA256 b88464674952899ca182774e06a8962aee19d5332d36f3297172760331c7e7b2; checksum and update.json present. Physical acceptance remains open.

Dev.215 resumes the approved 0.3.0 optimization stage; no new release, no 0.4.0 or RuStore changes.

Dev.218 PR #37 `7d2864f`: Android CI 49375641395 / Device QA 49375641362 SUCCESS; merge `7f947a0`, main Android CI 49410373102 / Device QA 49410373039 SUCCESS, API26/35.

Dev.219: reusable drawing/hit rectangles, allocation-free edge selection with stable tie order, no redundant validation/redraw on unchanged draft, cumulative fractional scrolling, no zero-pixel callbacks, live horizontal origin, cancel on missing/changed grid and clear gesture state, four Android regression methods. No new dependencies; exact-SHA CI pending, no measured performance claim or physical acceptance.

Dev.219 PR #38 `e2db843`: Android CI 49458277920 / Device QA 49458277975 SUCCESS; merge `c7f6162`, main Android CI 49464320698 / Device QA 49464320714 SUCCESS API26/35.

Dev.220: extract shared InlineEditorChrome (typed labels, status, apply enablement, toolbar positioning, margins, cancel/secondary callbacks); share session-local InlineEditorGeometry with reusable origin/clip scratch and unchanged snapshot reuse, reject detached/changed surface, keep all validation, persistence, focus restoration and refresh ownership in HOME. Four Android regression methods; no new dependencies. Exact-SHA CI pending; no measured CPU/RAM or physical acceptance claim.

Dev.220 PR #39 `f9f7cc7`: Android CI 49475076529 / Device QA 49475076542 SUCCESS; merge `d28ca7c`, main Android CI 49480620419 / Device QA 49480620422 SUCCESS API26/35.

Dev.221: replace six independent editor fields with one InlineEditorSession; single active layer, original-root accessibility/focus snapshot, scroll-owner identity, idempotent close with invalidation before detach, guarded cancel/apply/remove confirmation/folder collapse callbacks, teardown on destroy, stale posted scroll guard. HOME retains workspace validation, storage and refresh. Four Android regression methods. No new dependencies, exact-SHA CI pending; no physical acceptance or measured speed claim.

Dev.221 PR #40 `27af5e9`: Android CI 49488583670 / Device QA 49488583713 SUCCESS; merge `85c683c`, main Android CI 49491689373 / Device QA 49491689319 SUCCESS API26/35.

Dev.222: one synchronous occupied-slot and visible-tail projection per anchor enumeration, skip already occupied anchors, reuse candidate tile list and lazily compute baseline panel protection, no persistent workspace cache; direct rectangle membership/reservation loops, one ID set per layout comparison, early grid area limit, retain ordered IDs and full provider/hidden-slot/panel checks. Six JVM regression methods (exhaustive anchor equivalence, fresh state, input immutability, rectangle parity, limits and ID order). No new dependencies; exact-SHA CI pending, no measured speed or physical acceptance claim.

Dev.222 PR #41 `3cb6845`: Android CI 49502295678 / Device QA 49502295682 SUCCESS; merge `764cdb3`, main Android CI 49506655145 / Device QA 49506655253 SUCCESS API26/35.

Dev.223 (owner-reported system gesture strip returning after system wallpaper changes): bounded recovery of unexpectedly detached gesture overlays, wallpaper/HOME lifecycle recovery, read-only reported navigation mode, activity-scoped navigation bar hide/reassert only with full active DP profile and known gestural mode, restore on pause/focus loss/incomplete profile/buttons/multi-window, preserve transient native swipe, RU/EN diagnostics and independent decoration control. Four JVM regressions and disposable emulator real overlay loss / actual API35 insets scenarios. No global setting writes, new permissions or dependencies. Exact-SHA CI pending; HyperOS physical reproduction and global bar behavior remain unverified.

Main dev.223 `b198c997200d08e38580accef2820ff34f807b8b`: Android CI 49525641248 / Device QA 49525641321 SUCCESS, emulator jobs API26 and API35 SUCCESS. PR #42 merged; physical HyperOS acceptance remains open.

Dev.224: isolate LocalSearchIndex, unify prepared index and its keys in one snapshot, preserve identity/equality fast paths, adopt equal replacement projection identity, publish only after successful preparation, retain alias/extended invalidation, mode filters and bounded query cache, keep existing memory-pressure thresholds and other cache clearing in HOME. Nine JVM regression methods; no new dependencies. Exact-SHA CI pending; no measured performance or physical acceptance claim.


Main dev.224 `3939107876971301fca62f1453b0c4a4b0f5dec4`: Android CI 49558567537 SUCCESS; Device QA 49558567420 API26 SUCCESS, API35 FAILURE (job 152591678821). DesktopBottomRowTest reports focus=false; catalog, measured viewport, grid layout and child readiness are all true. Exact window owner unknown; no evidence of a search-index regression. PR #43 head c9c7ab1 had both API jobs SUCCESS.

Dev.224 QA follow-up: wait for actual singleTask HOME destruction before relaunch; retain strict real window focus, geometry and drag assertions and original 15-second grid deadline. Reuse existing disposable-emulator-only recovery of specifically identified external Pixel Launcher ANR (not observed in this failure; no general dialog dismissal); record window focus owner if failure persists; restore fixture even on teardown failure. No production code, dependency or workflow changes. Exact-SHA CI pending, root cause of focus loss not yet verified.

Owner-requested next functional block (Dev.225, after green integration): ordinary open-folder translucent background and subtle outline by default, per-folder appearance via empty-cell long press, compact slots preserving order, global content position default bottom 50% with alternatives; keep desktop folder-widget panels unaffected. Persist settings with backup compatibility and regression tests. Stop broad decomposition; extract modules only for concrete feature, defect or demonstrated resource improvement.


Main dev.224 `c2490d0af4325d0a9be47a6d1694e6858a4bf7b0`: Android CI 49578001497 / Device QA 49578001481 SUCCESS (API26/35), PR #44 integrated. Prior focus failure did not recur; exact external focus owner remains unverified.

Dev.225: opened-folder style with backward-compatible workspace field, default translucent fill/subtle outline, RGB/opacity/outline/reset dialog via empty long press, compact active-orientation visible children in stable slot order reserving unavailable profile slots, global bottom/center/top half/full position with cramped-window fallback, backup compatibility, lock/stale folder checks, RU/EN, unchanged desktop folder-panel rendering. Seven JVM and three Android test methods; exact-SHA CI pending. No new dependencies, no physical acceptance claim. Integrate approved 0.4.0 documentation branch without separate build.


Dev.225 PR #45 head `0db59f23e095acaad6efddf639676ad549ff052d`: Android CI 49587875151 / Device QA 49587875258 SUCCESS. Merge `cfe3c653b58b290c992f802f5862d9217d76ca98`: Android CI 49596298109 / Device QA 49596297932 SUCCESS API26/35. Physical acceptance pending.

0.1.7 preparation / Dev.225 stabilization: compare already built exact debug APKs from stable 0.1.6 (214) and main dev.225 on a single API35 emulator with ABBA order, six cold samples per version, pinned successful CI runs, artifact and APK digests, installed APK verification, raw readiness/PSS and percentage deltas. Three host regressions for input integrity and delta validation; three JVM regressions for hidden-profile slots, idempotency and landscape compaction; two Android regressions for malformed style and portable position validation before settings mutation. Reject invalid folder position in direct backup application. Exact-SHA checks and paired run pending. Do not equate emulator performance to physical energy, graphics or user acceptance. No dependencies, no release authorization or publish marker. Version remains dev.225 until signed candidate is separately prepared.


15 Dec 2026: PR #46 integrated at `2b58ccd1072b5fbc6c9b9b7c7581d97f827b0188`; Android CI 49607876022 and Device QA 49607876031 API26/35 SUCCESS. Paired run 49601975070, raw artifact 16911076030: 214→225 readiness 501→639.5 ms (+27.64%), host wall 895.43→1447.81 ms (+61.69%), PSS 96788.5→107825 KiB (+11.40%). Catalog 370.5→435.5 ms, storage 30.5→51.5 ms, render 30→45.5 ms. Six samples each; no causal attribution or physical claim. Hold 0.1.7. Next experiment pins existing dev.221 midpoint APK (CI 49491689373, artifact 16857025013, 56015652 bytes, SHA256 d964473079b72f1158b73086d847c5919c24a2deb351cae9cc4ce3749b37c644) against 214 on same host, reports per-block medians to expose drift, adds regression test. No production changes or new dependencies. Exact-SHA and midpoint results pending; next isolate narrower range based on observations.

15 Dec 2026 — PR #47 `adb19e551df1dc626a63ea4eef7d3261a03dea23`: Android CI 49616952323, Device QA 49616952389 (API26/35), paired comparison 49616952346 SUCCESS; merge `e75305209efbb505eaac23d12f243e515e4bc82f`, main Android CI 49625831984 SUCCESS. Main Device QA NOT RUN: push path allowlist omitted both paired benchmark scripts changed in the PR; not a device failure. Align PR and main push paths (including all existing script coverage, release and paired workflow changes), add a stdlib host regression in both workflows. Exact-SHA checks for the correction pending. No APK/dependency/release change; existing cache and emulator matrix retained. Paired 214→221 API35 evidence (artifact 16915443801, six samples each): readiness 649→684 ms (+5.39%), host wall 1224.69→1275.04 ms (+4.11%), PSS 86834.5→88800 KiB (+2.26%), category label 97.5→222 ms, category projection 104→226 ms. ABBA block readiness A893/B760/B551/A475 ms shows substantial drift; no causal claim. After gate recovery, compare pinned 221→225 on the same host and inspect label path; do not introduce speculative persistent caches or parallelism. Hold 0.1.7; physical acceptance NOT RUN.

PR #48 initial `35ec0cb`: Android CI 49641474896 and Device QA 49641474846 FAIL before Android build/instrumentation, in new host regression. Root cause: splitting at the permissions header removed the newline after the final push path; the regex silently dropped scripts/** from push. Parse complete event blocks with splitlines and full-match each path, retain equality/required coverage/duplicate checks, add final-line and unsupported-syntax regressions. No workflow coverage reduction. New exact-SHA checks pending.

16 Dec 2026: PR #48 integrated at `c8b9fb22a9fa58668d92a343909b1d6d6589fdb3`; main Android CI 49694171937 and Device QA 49694171947 (API26/35 jobs) SUCCESS. Next paired experiment uses existing dev.221 and dev.225 debug APKs (runs 49491689373/49596298109, artifacts 16857025013/16907893176, both unexpired); exact APK sizes 56015652/56046816, difference +31164 bytes. Preserve ABBA, installed digest and disposable guard; add phase deltas only for complete six-sample groups, null percentage for zero baseline, two host regression methods. No production changes, no new dependencies, no historical APK rebuild in paired workflow. Results pending; hold 0.1.7 and physical acceptance NOT RUN.
