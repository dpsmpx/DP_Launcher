# Матрица приёмки DP Launcher

## Приёмка 0.3.x

[Стабильная 0.3.1](https://github.com/dpsmpx/DP_Launcher/releases/tag/v0.3.1) опубликована с кодом 235. [Подробности проверки](#проверка-031-235). Предыдущая 0.3.0 сохранена с исходными тегом и вложениями.

### 0.3.0 на Redmi Note 13 и эмуляторах

[Стабильный выпуск 0.3.0](https://github.com/dpsmpx/DP_Launcher/releases/tag/v0.3.0) имеет код 234 и тег на `11dc07e`. Владелец подтвердил установку через встроенное обновление и работу основных функций на [Redmi Note 13](docs/PHYSICAL_QA.md). Рабочие профили, сторонние виджеты и TalkBack не проверялись на этом устройстве. По решению владельца эти три проверки не блокируют приёмку и переход к следующему этапу.

| Проверка 0.3.0 | Результат |
|---|---|
| [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/53039120539) | Сборка и lint прошли. В XML отчёта 18360463705 все 631 тест JVM прошли |
| [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/53039120526) | На API 26 и 35 в основном прогоне по 298 тестов, из них по 8 пропущено. Специализированные запуски учитываются отдельно |
| [Подпись и обновление](https://github.com/dpsmpx/DP_Launcher/actions/runs/53041408925) | APK Signature Scheme v2, пять предыдущих версий на API 26 и 35. Проверены опубликованные APK, контрольная сумма и update.json |
| [SearXNG](docs/EMBEDDED_WEB_SEARCH.md) | API 35 подтвердил HTTPS и интерфейс с реальным изолированным сервером. [Повторная проверка API](https://github.com/dpsmpx/DP_Launcher/actions/runs/53097509119) успешна. Внешний сервер отсутствует |
| Жесты, копии, восстановление, Doze | Владелец подтвердил работу на Redmi Note 13. Расширенные сценарии блокировки, отзыва прав и сбоя питания проверяются отдельно |
| Видео и батарея | Владелец подтвердил работу кодеков и нормальное энергопотребление. HDR и количественные измерения на телефоне остаются открытыми |

В опубликованном APK 0.3.0 ровно 50 884 359 байт. SHA-256 `f3e3c5c58b845d976154d73674ef454a80f4f2f65d406f99b485b3222b453183` совпал с манифестом и отдельной суммой. Проверены целостность архива, наличие справки contour и соответствие встроенной записи истории версии 234.

На том же коммите повторно прошла [проверка с 200 дополнительными APK](https://github.com/dpsmpx/DP_Launcher/actions/runs/53097652164). На API 26 и 35 восстановлен исходный состав каталогов. [Таблица измерений с 50 и 200 приложениями](docs/PERFORMANCE_DEV233.md).

## Проверка 0.3.1 (235)

На коммите `3d7fc20` прошли [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/53098011174) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/53098010868). В отчёте 18384089338 прошёл 631 тест JVM. На каждом из API 26 и 35 основной прогон завершился с 291 успешным тестом и 8 пропусками.

- В отчётах 18384983187 и 18385412193 тест `visibilityDefaultsToConfiguredAndKeepsServerAndFilters` подтвердил выбор видимости по наличию сервера, сохранение адреса и фильтров.
- Тест `explicitEmbeddedPagesRetainRowsOnFailureAndDeduplicate` проверил скрытие и возврат команд в списке результатов и доступность браузерной строки без SearXNG.
- Отдельный сценарий API 35 зарегистрировал `DP_SEARXNG_ANDROID_UI_PASS` и `DP_SEARXNG_ANDROID_PASS` при работе с изолированным сервером.

[Подпись, обновление и публикация](https://github.com/dpsmpx/DP_Launcher/actions/runs/53099544072) прошли. На API 26 и 35 подтверждены все десять установок поверх сборок 53, 56, 57, 58 и 234 с запуском HOME. Тег v0.3.1 указывает на `3d7fc20`. Скачанные из Releases APK, файл SHA-256 и update.json побайтно совпали с артефактом 18385629191.

- Размер APK 0.3.1 равен 50 885 935 байтам. SHA-256 `3b4c78c75b0fb22cfc8f41e21500e60923bd86613474aa4347d0aeeb1c7fc288`.
- Android apksig подтвердил подписи v2 обеих версий с одним сертификатом. SHA-256 сертификата `0c6c974afb2e9697c3c063616d501b2f619efc750734fef45ef3ed2cf5f6966e`.
- Установка 0.3.1 на личном телефоне пока не проверялась. Отчёт владельца выше относится к 0.3.0.

## Предыдущие испытания

### Проверка подписанного APK 0.3.0-dev.232

Кандидат `b811ea4` прошёл [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/50770809616) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/50770809676). [Первый запуск выпуска](https://github.com/dpsmpx/DP_Launcher/actions/runs/50775160598) остановился при обновлении 214 → 232 на обоих API. После установки и запуска HOME в журнале была только граница проверки. Ветка без подробной трассировки выходила до записи `ready_pre_draw_ms`.

В подписанной сборке сохраняем единственное сообщение готовности перед первой отрисовкой рабочего стола. Подробные замеры остаются в debug. Для каждого обновления проверяем ровно одну свежую запись от PID кандидата после уникальной границы журнала, неизменность PID, активное окно и установленные байты APK. На `8cf4a67` [повторное обновление и публикация](https://github.com/dpsmpx/DP_Launcher/actions/runs/50781519450) завершены успешно. Тег и три файла совпали с подписанным кандидатом.

### Первый кадр dev.233

[Итог трёх повторных сравнений](docs/PERFORMANCE_DEV233.md) включает охват кадров, стоимость подготовки значков и память. Ниже сохранены исходные критерии.

- Проверить совпадение пикселей для 41 встроенного символа, смену цвета и размера, работу фильтра и прозрачности, отсутствие в кеше значков приложений. При превышении лимита 512 КиБ или 32 изображений сохранить прямую отрисовку. При нехватке памяти освободить кеш до возобновления Activity.
- На API 26/35 проверить привязку счётчиков значков к первому кадру, геометрию, каталог до установки, с пакетами и после очистки. В [парных сериях](docs/PERFORMANCE_DEV233.md) сверить длительность кадра, подготовку значков и PSS. Сохранить сигнал готовности подписанной версии.
- На физическом устройстве отдельно проверить резкость при изменении размера и плотности, анимацию, уведомления, возврат из приложений и действительный расход памяти.

## Остаточная приёмка по ТЗ

| Требования | Состояние / остаток |
|---|---|
| U01–U05, U10, U19, U40–U42 | Реализованы; реальные каталоги, OEM/IME/TalkBack |
| U06/U08 | Обновление на 0.3.0 через лаунчер подтверждено. Остались отмена, смена канала и неполное сканирование |
| U12–U18, U20–U24, U26–U29, U33–U38 | Реализованы; физические жесты, профили, блокировка, ориентации |
| U25/U30 | Копии, восстановление и Doze подтверждены владельцем. Остались отзыв доступа SAF, перенос и сбой питания |
| U07/U16/U31 | Проверить дополнительные устройства, виджеты, HDR, поворот и измерить энергопотребление |
| Позднее расширение поиска | dev.144: опциональная нативная выдача SearXNG; проверка живого пользовательского сервера остаётся открытой; внешние провайдеры сохранены |

Физические сценарии P01–P23: [PHYSICAL_QA](docs/PHYSICAL_QA.md). Не считать пустые проверки PASS. Исторические результаты: [матрица до dev.58](docs/history/QA_THROUGH_DEV58.md), [ранний архив QA](docs/history/QA_LEDGER.md).


## История испытаний до 0.3.0

На `cb4a2f8` [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/50678621028) API 26/35 прошла с проверкой 5/5 записей каталога и 4/4 сценариев сетки на каждом API. Артефакты 17387039313 и 17388031243. Сборка прошла, при повторном парном сравнении две попытки прерваны на передаче установленного APK. Проверить [обновлённую сверку размера, пути и SHA-256](docs/PERFORMANCE_DEV229.md) в обоих заданиях сравнения до слияния.

На `5bbdc3e` прошли [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/50599063698) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/50599063692). В обоих заданиях получены 5/5 записей готовности с неизменным PID. Захват DPRecommendationQA тогда отсутствовал.

На `7ba446f` в [Device QA 50642957182](https://github.com/dpsmpx/DP_Launcher/actions/runs/50642957182) обе серии содержат успешные DesktopBottomRowTest, NavigationServiceTest, RecommendationUiTest и маркер DP_RECOMMENDATION_UI_PASS. Артефакты 17372928347 и 17373446450 содержат commit.txt и benchmark-complete.txt с SHA слияния.

На `cac49d6` прошли [CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/50648431855) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/50648431877). В архивах API 26/35 подтверждены обе проверки DesktopBottomRowTest, восстановление навигации и DP_RECOMMENDATION_UI_PASS. Для каждого API получено 5 из 5 замеров сетки с CPU.

На `f94d236` прошли [CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/50676654330) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/50676654337). В архивах API 26/35 подтверждены обе темы, четыре сценария сетки, по 24 длительности кадра в каждом направлении, перетаскивание и сохранность данных при пробном обновлении.

На `6b6ce0c` прошли [CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/50682513167) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/50682513154). Подтверждены 608 тестов JVM, на каждом API в основной серии 268 успешных и 8 пропущенных, 5/5 записей каталога и 4/4 сценария сетки. Обновление отладочной установки сохранило данные.

Для `e95b2e1` прошли [CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/50709518369) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/50709518316). В основной серии на каждом API прошло 272 теста, ещё 8 пропущено. В каждом архиве проверены 5/5 обычных запусков и один запуск при тестировании поиска с 50 установленными APK. Подтверждены восстановление состава каталога и пробное обновление. По [двум парным сериям](docs/PERFORMANCE_DEV231.md) зафиксировано замедление. Выигрыш времени всего запуска не подтверждён.

В dev.231 сверены alias_packages, reused_groups, размер и SHA-256 APK, три независимых процесса в каждом этапе с 50 и 200 пакетами. [Результаты и критерии dev.232](docs/PERFORMANCE_DEV232.md). Первая сборка dev.232 показала коррекцию 296×604 → 296×628 во всех запусках на API 26. После изменения на `c83f274` все 17 размеров совпали на каждом API. При повторной проверке учесть раннее присоединение экрана к окну, обе оси сетки, нижний ряд с доком и без него, прокрутку. В новых запусках проверить причины повторов, соответствие vsync, снятие слушателей при смене корня и число доступных замеров каждого этапа. Сопоставить оба порядка и контрольную серию. В неотладочной сборке вручную проверить первый рабочий стол, счётчик готовности и отсутствие подробного журнала. Настоящие управляемые профили, HyperOS после смены обоев, TalkBack и физическая плавность прокрутки остаются открытыми.

### Предыдущие итерации

- Dev.193: точное I420/SDR equality, bulk UV подтверждён повторными измерениями; minute 600 frames / 60 s API26/35. [Медиадоказательства](docs/MEDIA_ENCODING_OPTIMIZATION.md).
- Dev.194: выделение WallpaperMediaDialogs и WallpaperMenuLabels, три Android-регрессии локализации, порядка действий и независимости статусов. Историческая матрица архивирована без потери записей. CI/QA SUCCESS.
- Dev.195: выделены диалоги виджетов и форматирование подписей, четыре Android-регрессии. Android CI SUCCESS; Device QA 49210709894 SUCCESS.
- Dev.196: выделены редактор DPW и меню библиотеки; пять JVM-регрессий. PR CI/QA SUCCESS; merge e7ad95b.
- Dev.197: типизированное меню резервирования, диалоги и SAF Intent; четыре Android-регрессии. PR CI/QA SUCCESS; merge b9542cc.
- Dev.198: диалоги поиска, состояние скрытых результатов и псевдонимы; пять JVM-регрессий. PR CI/QA SUCCESS; merge 9c1d6ce.
- Dev.199: вынесены диалоги рабочего стола и папок, пять Android-регрессий; PR CI/QA SUCCESS; merge c230ff9.
- Dev.200: диалоги значков и док-панели, пять JVM-регрессий; PR CI/QA SUCCESS, merge 179c958.
- Dev.201: сравнение фактических CI-замеров dev.180/200, CPU idle diagnostic и шесть host-регрессий; CI/QA SUCCESS; CPU counters observed на обоих API; merge eaaec55.
- Dev.202: парный API35 ABBA тест ранее собранных APK и семь host-регрессий; CI/QA и paired SUCCESS, 6+6 samples; merge 655c2c4.
- Dev.203: lightweight installed-version projection, phase-aware startup diagnostics, три host и одна Android регрессия; CI/QA/paired SUCCESS; merge b27871d.
- Dev.204: scan-local metadata projection, lazy Android fallback, startup label/group diagnostics, шесть JVM-регрессий; CI/QA/paired SUCCESS; merge 4371878.
- Dev.205: bounded label trial: CI/QA FAIL (type mismatch and stale stub), paired SUCCESS. Dev.206 fixes both, six negative host cases; CI/QA/paired SUCCESS, real trial observed; merge c84c931.
- Dev.207: typed context menu and recommendation selection UI; eight JVM regressions; CI/QA SUCCESS, merge d396e77; real recommendation UI acceptance still open.
- Dev.208: desktop bottom-row no-scroll regression (ordinary/widget grid policy and real GridView with dock on/off); actual overflow preserved; CI/QA SUCCESS; merge dce271c.
- Физические критерии не объявлены PASS. Подписанный кандидат и публикация не запрошены. Открытые задачи: [TODO](TODO.md).

## Будущая приёмка 0.4.0

[R40-01–R40-26](docs/ROADMAP_0_4_0.md): испытания ещё не проводились. Отдельно проверять фактическое закрытие задач, завершение процессов, независимость фоновых служб, ограничения доступа, закрепление/отмену и Material 3. UsageStats и имитация действий не подтверждают критерии. R40-21–26: настоящий свайп HOME с сохранением задачи, фактическое PiP и воспроизведение, реальные freeform и split-screen, возврат/отмена, неподдерживаемые приложения и ограничения backend, физическая MIUI/HyperOS-приёмка; NOT RUN.

## Исторические доказательства

- [Матрица dev.58–125](docs/history/QA_DEV58_125.md).
- [Матрица dev.126–193](docs/history/QA_DEV126_193.md).
- [Оптимизация](docs/OPTIMIZATION.md), [каталог](docs/COMPACT_CATALOG_EXPERIMENTS.md), [медиа](docs/MEDIA_ENCODING_OPTIMIZATION.md).

Архивы сохраняют исходные записи с историческими статусами, включая неудачи и pending на момент записи; ссылки перенесены относительно нового расположения. Они не заменяют текущую приёмку.

## Стабильный промежуточный выпуск 0.1.6 (214)

Владелец разрешил публикацию 14 декабря 2026. PR #32 интегрирован (c7d5e8c); PR #33 dev.213 Android CI 49310281864 SUCCESS, Device QA 49310281918 FAIL на API26/35 (проверка доступности кнопки Archive). Исправлена адресация диалоговых кнопок по framework resource ID; повторный QA обязателен. Публикация только после exact-SHA Android CI, Device QA и production-signed upgrade на API26/35. После создания GitHub Release workflow проверяет публичный тег, статус, набор вложений и скачанные байты. Физические критерии 0.2/0.3 не объявлены PASS; 0.4 не начат. Номер 0.1.6 выбран для промежуточного выпуска без заявления завершённости этапов. Публикация ещё не подтверждена.

Повторная проверка кандидата `b7d3d07`: Android CI [49325645846](https://github.com/dpsmpx/DP_Launcher/actions/runs/49325645846) SUCCESS, Device QA [49325646254](https://github.com/dpsmpx/DP_Launcher/actions/runs/49325646254) FAIL на обеих API. Скачаны полные отчёты (artifacts 16774818380 / 16774584346): одинаковый стек `RecommendationUiTest.kt:117`, `assertTrue(control.performClick())`. Для Switch с OnCheckedChangeListener это некорректный контракт: проверяется реальное изменение isChecked и сохранение workspace.locked, обычные кнопки по-прежнему проверяют обработку click. Сценарии cancel/stale/locked/atomic/empty сохранены. Signed Android release 49327398821: candidate_gate SUCCESS, signed/production_upgrade/publish SKIPPED; релиз 0.1.6 не создан. Повторный запуск с тем же номером версии, без обхода release gate; результат новой проверки ожидается.

Кандидат `592e82d`: Android CI 49327968334 SUCCESS и Device QA 49327968498 SUCCESS. Signed Android release [49331179055](https://github.com/dpsmpx/DP_Launcher/actions/runs/49331179055): signing SUCCESS, production upgrade API35 SUCCESS (125/53/56/57/58 → 214), API26 FAIL после успешных установки и запуска предыдущего APK, до установки нового: `failed to clear the 'main' log`. Publish SKIPPED. Вместо очистки системного журнала используется уникальная случайная граница каждой отдельной проверки и строгая фильтрация последующих строк по точному PID; отсутствие/дублирование границы и старые/чужие/дублированные ready markers не подтверждают запуск. Проверки подписи, точных установленных APK, versionCode, foreground и двух API сохранены. Повторный запуск обязателен, результат не объявлен заранее.

Stable v0.1.6 (214) published from `801ec15`: Android CI 49342419411 SUCCESS, Device QA 49342419302 SUCCESS, release 49345341904 signing, API26/35 production upgrade and publish SUCCESS. Public assets: APK 50813191 bytes, SHA256 b88464674952899ca182774e06a8962aee19d5332d36f3297172760331c7e7b2; checksum and update.json present. Physical acceptance remains open.

Dev.215: system settings presentation split; regression checks pending. Physical tests not claimed.

Dev.215 PR #34 8c34ed0: Android CI 49349400116 / Device QA 49349399848 SUCCESS; merged 61f3855.

Dev.216: typed widget action menu, pending/damaged state presentation, remove/resize/recover dialogs; lifecycle and lock checks, current record/orientation/provider revalidation, exact pending metadata snapshot, prevent stale add choice from cancelling a newer request. Seven JVM regression methods; no new dependencies. CI pending.

Dev.216 PR #35 0335ece: Android CI 49353520867 / Device QA 49353520979 SUCCESS; merged 500e413. Main dev.215 CI 49353207411 / QA 49353207397 SUCCESS.

Dev.217: extract widget grid and position dialogs, pure orientation-specific draft conversion and bounded preview, planner-owned exact anchor enumeration with one baseline and expected-ID set, reject stale records/viewport/workspace/provider tiles at commit. Eight JVM regression methods; no new dependencies. CI pending. No measured speed claim.

Dev.217 PR #36 7230bd3: Android CI 49359802204 / Device QA 49359802083 SUCCESS; merged 71982be. Main dev.216 CI 49359489631 / QA 49359489825 SUCCESS.

Dev.218: size-local square-cell projection, cached axis line coordinates and sorted visible occupied rectangles, one batched grid-line draw, reusable draft RectF, no per-cell objects in onDraw, retained touch and accessibility validation. Eight JVM geometry regression methods; existing Android touch/accessibility tests retained. No bitmap or new dependency. CI pending. No measured CPU, memory or energy claim.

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

Dev.223 follow-up: initial SHA b569665 Android CI 49512597255 SUCCESS; device QA 49512597250 API26 SUCCESS, API35 FAILURE (152430934298): DesktopBottomRowTest first launch wait at line 115, startup/catalog ready frame logged; NavigationServiceTest passed. Report artifact 16865971232. Missing per-predicate diagnostics prevent identifying the exact failed readiness condition. Correct a concrete viewport race (first post before valid layout/insets; same-size relayout may not emit another callback) with four bounded frame retries and focus-triggered check, log exact readiness predicates on failure without weakening the assertion/deadline. Register platform bar observers only for active full DP navigation and enabled preference; no controller/secure-mode query in normal disabled path; close on destroy. New CI pending; do not claim confirmed root cause or HyperOS fix.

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

18 Dec 2026: PR #49 `ef0ccfc` Android CI 49736319777 / Device QA 49736319732 / paired run 49736319805 SUCCESS; main merge `23b4ff9ecae5918a66f2aa2a554aaa768025ab62` Android CI 49745218092 / Device QA 49745218101 SUCCESS (API26/35 jobs 153243099197/153243098689). Confirmed paired artifact 16969599967: 6+6 cold observations, 221→225 readiness +7.44%, host wall −10.24%, PSS +13.77%; drift A first/last ready 1256/466 ms, no causal or physical conclusion. [Evidence and next protocol](docs/PERFORMANCE_DEV221_225.md). New ABBA+BAAB run is NOT RUN yet: 12+12 pooled, 6+6 per cycle, pinned historical APKs, strict device/checksum/series checks, raw incomplete reports and full phase counts. 27 local host tests passed; simulated orchestration is not device evidence. Exact-SHA Android CI/QA/paired results pending; 0.1.7 held; physical QA NOT RUN; 0.4.0 deferred.

PR #50 `d33e94a`: paired 50162304253 SUCCESS (12+12 actual samples, artifact 17167265159; readiness +1.09%, host wall −0.20%, PSS −2.83%; order PSS mixed, physical NOT RUN). Android CI 50162304259 / Device QA 50162304106 FAILURE both APIs at generateCategories (primary Izzy refused connection; mandatory minimum rejected incomplete database). New corrective block preserves all counts/licenses and adds official mirror, pinned JAR signed-entry verification, bounds and cache validation, weekly exact cache and independently checked APK source metadata. 12 offline fixture tests cover failover/availability and genuine signed/modified JAR tests. Live source, Android CI/QA and new head paired run pending; do not merge until green.


20 Dec 2026 — PR #50 `8238809303284eefb5e4b236f2f690acf281f3d7`: paired 50165833339 SUCCESS (artifact 17166614857; readiness +18.62%, host +9.18%, PSS +2.04%, 12+12; overall variability between cycles/runs). Android CI 50165833235 / Device QA 50165833122 both API26/35 FAILURE at generateCategories: primary refused connection; legacy v1 mirror rejected by JDK signer verification. Corrective block migrates to pinned entry.jar → verified size and SHA-256 of index-v2.json; rejects bad signature, mismatched snapshots, incorrect count/timestamp and insufficient classified coverage, stores only complete verified bundles, validates v2 provenance without relaxing license/coverage gates. Local 24 Izzy (real signed JDK fixtures and SQLite integration), 13 category, 7 QA trigger, 27 paired host tests PASS; composite cache action path emission PASS. Exact-SHA live source, Android CI/Device QA/paired pending. Physical acceptance NOT RUN. No release or merge until required checks pass.

20 Dec 2026 — PR #50 merged at a4e2b18. Head 0497bc7 passed Android CI 50593509690 (primary index-v2, 1,375 classified Izzy rows and APK checks), Device QA 50593509680 on API26/35 and paired 50593509704. Artifact 17353245049 recorded dev.221→225 pooled medians across 12+12 samples of 556→679 ms ready, 924.043→1185.493 ms host and 78985→90706 KiB PSS. Main runs 50597223351 / 50597223370 started separately.

The dev.226 comparison protocol used archived debug builds 214 and 225 from successful runs 49342419411 and 49596298109, artifacts 16785721185 and 16907893176, both unexpired at preflight. APK size difference +50332 bytes. Keep all installed digest checks, API35 isolation, ABBA+BAAB and 12+12 observations. The additive adjacent field in schema 2 and DP_PAIRED_STARTUP_ADJACENT marker pair blocks 1–2, 3–4, 5–6 and 7–8. Each difference uses B minus A block medians in ms or KiB. Report AB and BA means, their average and gap (AB minus BA), range and sign counts. Equal weighting cancels a constant linear time trend across equally spaced blocks. Nonlinear drift and carryover can remain. Review alongside original medians, phase counts and raw samples. No automatic release threshold. Local 32 comparison tests and 7 trigger tests passed. New live measurement and physical QA pending.
