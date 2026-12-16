# Модульность и зависимости DP Launcher

Базовая версия: dev.179 `ee53f49`. Измерения ниже относятся к исходному тексту (не APK, RAM или времени исполнения). Оптимизация не должна отключать существующие функции и ослаблять QA.

## Прямые зависимости app/build.gradle.kts

| Компонент | Назначение | Решение |
|---|---|---|
| androidx.media3:media3-transformer:1.8.1 | Основной локальный видеоконвертер, аппаратная обработка, клиппинг, кодирование | Оставить: собственный ShortVideoTranscode/SequentialVideoFrames уже есть, но fallback имеет ограничения SDR/размеров и не доказывает эквивалентность |
| androidx.media3:media3-effect:1.8.1 | Presentation и FrameDropEffect реально используются | Оставить явную зависимость: прямое использование API; полагаться на случайную транзитивность не считать оптимизацией |
| junit:junit:4.13.2 | JVM-тесты | Оставить; не входит в production runtime |
| androidx.test:runner:1.6.2, androidx.test.ext:junit:1.2.1 | Android instrumentation | Оставить; только androidTest |
| Android Gradle Plugin и Kotlin | Сборка/компилятор, Kotlin runtime | Не заменять инфраструктуру без обоснованного выигрыша |

SearXNG — опциональный внешний пользовательский HTTPS endpoint, не обязательная APK-библиотека. Офлайн-каталог — данные; не удалять источники категорий ради уменьшения файла. Проверить лицензии транзитивных зависимостей и данных перед изменением состава. Не вводить дополнительные зависимости для рефакторинга.

Перед удалением Media3: получить Gradle dependency graph releaseRuntimeClasspath, размер APK и вклад DEX/ресурсов, проверить platform-only преобразование на API26/35 и физически (H.264/HEVC вход, SDR/HDR, поворот, переменный FPS, crop/fit, клипы до минуты, отсутствие аудио, отмена, повреждённые файлы, аппаратный/программный codec, память и энергия). Не заменять качественную реализацию неполным fallback. Сохранить кэш Gradle, не делать отдельную сетевую сборку на каждое изменение.

## Модульность — первый пакет dev.180

- HomeActivity: 5226 строк до рефакторинга; выделены LauncherUsageStore и LauncherSearchStore с неизменёнными preference keys, JSON и локальной логикой кеширования. Consent и системные данные остаются отдельно.
- DpWallpaper.kt: 442 строки до разделения; настройки, Canvas renderer, signals, View, системный сервис теперь в отдельных файлах. Тела классов перенесены без изменения.
- Документы ROADMAP (~110 КБ) и DEVELOPMENT (~44 КБ): активное руководство отдельно от истории. Архивы сохраняют подробные записи и источники.
- Новые instrumentation-тесты создают только отдельный временный SharedPreferences, проверяют восстановление JSON, clock rollback, saturation, историю и псевдонимы. Полный Android CI и Device QA остаются обязательными. Отдельно исправлен отказ тестовой выдачи Notification Listener на API26; используется только одноразовый стенд, исходный список listeners восстанавливается.

Следующий пакет: выделение контроллеров из HomeActivity по границам ответственности и зависимостей, измерение эффектов на сопоставимом APK. Измеренный выигрыш пока не заявляется.

## Измеренная базовая линия и dev.181

Источник: Android CI dev.179 [49105478597](https://github.com/dpsmpx/DP_Launcher/actions/runs/49105478597), dev.180 [49106341498](https://github.com/dpsmpx/DP_Launcher/actions/runs/49106341498), точные SHA ee53f49 и 7f6fea4.

| Debug APK | Полный размер, байт | SQLite в ZIP, байт | Остальное, байт |
|---|---:|---:|---:|
| dev.179 | 55 910 552 | 50 160 192 | 5 750 360 |
| dev.180 | 55 912 312 | 50 160 192 | 5 752 120 |

Обе версии: 3 456 994 классифицированных пакета, исходная SQLite 123 985 920 байт. Изменение APK +1 760 байт; 89.7% размера dev.180 составляет база. Остаток не является размером Media3: туда входят собственный код, Kotlin, ресурсы, прочие библиотеки и ZIP/signing overhead. Основной резерв размера — компактность базы без потери покрытия и скорости; текущий формат не изменён. Не утверждать прирост RAM/CPU по APK.

Dev.181: HomeActivity 5171 → 5037 строк (счётчик с конечной пустой строкой); извлечён LauncherUpdateController, отдельное владение worker и pendingInstall, прежние настройки и проверки подписи, существующий resume gate. Добавлены два Python-теста реального ZIP-учёта, отчёт APK по категориям с SHA-256, офлайн-граф releaseRuntimeClasspath после обычной сборки (повторные загрузки не требуются при полном кеше). В отчётах не приписывать DEX конкретной библиотеке. Новый CI ожидается. Следующий шаг — компактная база/измерение, дальнейшая декомпозиция виджетов и документов.

## dev.181 — фактический состав APK и граф зависимостей

Android CI [49108761801](https://github.com/dpsmpx/DP_Launcher/actions/runs/49108761801), job 151063424112; SHA 2935e78. Debug APK 55 913 996 байт (SHA256 3c246aac44c2ab0e4ffe83ef79365d8589b4c94cc35a0c9d47de25b06bd98719), категория 50 160 192, DEX 5 130 655 (4 файла), ресурсы 466 619, прочие assets 117 837, прочие записи 15 220, ZIP/signing overhead 23 473. Нативных библиотек в отчёте нет. Относительно dev.180 +1 684 байта. Офлайн releaseRuntimeClasspath успешно разрешён: Kotlin stdlib 2.2.21; Media3 1.8.1 (transformer, effect, common, container, database, datasource, decoder, exoplayer, extractor, muxer — десять модулей); Guava 33.3.1-android, AndroidX core/collection/lifecycle/concurrent/exifinterface и annotations. Это транзитивные зависимости Media3, не безопасные кандидаты для произвольных exclude. DEX не разбит по библиотекам; точный вклад Media3 остаётся неизвестным. Проверка лицензий перед заменой остаётся открытой. Device QA API26/35 [49108761514](https://github.com/dpsmpx/DP_Launcher/actions/runs/49108761514) SUCCESS.

## dev.182 — эксперимент компактности и модульность

DesktopWidgetPlanner — чистый Kotlin без View/Context, планирование полки, закреплённых виджетов и панелей папок, сохранение прежних привязок и правил редактирования. OfflineCategoryCache перенесён отдельным файлом без изменения алгоритмов. HomeActivity 5037 → 4996 строк (с конечной пустой строкой). Пять JVM тестов.

Проверка SQLite page size выполняется на каталоге из точно собранного APK, после штатного check-category-apk.py. Без повторной загрузки источников: VACUUM INTO в отдельном временном каталоге, 8192 и 16384 байта. Сравнение SQL schema, каждой строки всех пяти таблиц (apps, categories, sources, fine_classes, metadata), integrity_check, foreign_key_check, версии схемы, обязательной записи и использования PK. Сравниваются одинаковые выборки hit/miss и три тёплых хостовых прохода, raw bytes и raw DEFLATE level 6; значение DEFLATE не равно фактическому размеру APK, а host timings не равны Android. Исходная база не меняется, кандидаты не входят в APK. JSON-отчёт содержит SHA, page size, количество равных строк, размеры, время VACUUM и запросов. Три теста на реальных временных SQLite/ZIP. После CI выбрать только доказанный вариант и затем проверить Android IO/CPU/RAM на API26/35 и физически; при малом эффекте исследовать блочное префиксное кодирование. Новый CI ожидается, выигрыш ещё не измерен.

## dev.182 — результаты измерения SQLite

[Android CI 49110872075](https://github.com/dpsmpx/DP_Launcher/actions/runs/49110872075), job 151070083301, commit afca6c5; [Device QA 49110872136](https://github.com/dpsmpx/DP_Launcher/actions/runs/49110872136) API26/35 SUCCESS. APK 55 915 064 байта, SQLite в ZIP 50 160 192. Хост SQLite 3.46.1.

| Page size | Raw bytes | DEFLATE 6 bytes | Median warm 512 queries, ns |
|---|---:|---:|---:|
| 4096 | 123985920 | 46244576 | 5244067 |
| 8192 | 123543552 | 46330179 | 5164813 |
| 16384 | 123387904 | 46435239 | 5343585 |

Обе альтернативы полностью эквивалентны (3 456 994 apps, 51 categories, 4 991 fine_classes, 17 metadata, 8 sources). Изменение размера страниц не даёт существенного выигрыша и увеличивает сопоставимый сжатый размер; остаёмся на 4096. Времена хостовые, не Android.

## dev.183 — блочный словарь и backup UI

Экспериментальный DPCAT001: отсортированные ASCII package IDs, префикс/суффикс, category_id/source_id (проверяемый диапазон 1–255), независимые zlib-блоки по 128/512 строк, индекс первых ключей и смещений; двоичный поиск блока, ограниченная распаковка. Остальные таблицы и schema/user_version сохранены в JSON-секции. На полном каталоге из APK проверяются SHA исходника, все строки apps и все вспомогательные таблицы, включая fine classes и provenance; совпадение точных запросов и пропусков. Измеряются размеры полного файла, внешняя DEFLATE 6 оценка, время построения и тёплых 512 запросов; без новой загрузки источников. Четыре Python-теста, включая повреждение/обрезание, неверную категорию при том же количестве строк, регистр, пропуски и границы, SHA. Формат пока только хостовый прототип; не заявлять Android производительность, поддержку будущих ID >255 или возможность прямого чтения из APK без отдельной реализации. Рабочая SQLite и все текущие проверки сохранены. Отчёт category-compact-probe.json в CI.

BackupDialogs.kt отделяет ввод пароля и chooser отправки backup от HomeActivity. Пароль сравнивается как CharSequence без временного String, поля очищаются при закрытии, дальнейшая обработка CharArray и crypto неизменна. HomeActivity 4996 → 4977 строк. Физическая приёмка отдельно. Новые результаты ожидаются.

## dev.183 — фактические результаты DPCAT001

[Android CI 49112442640](https://github.com/dpsmpx/DP_Launcher/actions/runs/49112442640), job 151075120078, SHA 968ec21; [Device QA 49112442633](https://github.com/dpsmpx/DP_Launcher/actions/runs/49112442633) SUCCESS API26/35. APK 55 916 144 байта, SQLite в ZIP 50 160 192. Все 3 456 994 apps и вспомогательные таблицы проверены.

| Format | Raw bytes | DEFLATE 6 bytes | Median warm 512 queries, ns |
|---|---:|---:|---:|
| SQLite 4096 | 123985920 | 46244576 | 5418247 |
| DPCAT001 128 | 37980858 | 37187703 | 41439860 |
| DPCAT001 512 | 35120208 | 34808165 | 146066944 |

128 — 27 008 блоков, 512 — 6 752. Сжатие существенно, но текущая Python реализация медленнее SQLite; 128 — первый кандидат для Kotlin, поддержка обоих форматов для сравнения. Размер DEFLATE — оценка, а не новый APK.

## dev.184 — независимый Kotlin-reader

CompactCategoryReader использует RandomAccessFile, строгие little-endian заголовок и индекс, проверку смещений/порядка/размеров, независимую bounded zlib-распаковку с проверкой EOF и отсутствия хвоста, бинарный поиск case-sensitive ASCII ключей, byte category/source, группировку batch до 128 по блокам и LRU (default 4, max 8; можно отключить). Ошибки/отмена не превращаются в miss, последовательная проверка не загрязняет LRU, metadata читается строгим UTF-8 и ограничена 8 MiB. Восемь JVM-тестов, включая реальные файлы обоих размеров от Python writer через CI, повреждения, границы, close и cancellation. Независимая Python struct/zlib fixture позволяет тестировать локально без генерации каталога. Не используется в production, не поставляется дополнительный asset. Перед подключением: доверенная проверка SHA/size, JSON schema и IDs, атомарное извлечение и lifecycle, сравнение всех Kotlin результатов с SQLite полного каталога на эмуляторах API26/35, RAM/CPU/IO/latency и fallback. Точный Android выигрыш пока не измерен. Новый CI ожидается.

## dev.185 — полный Android comparison gate

Dev.184 CI 49114608784 / QA 49114608787 выполнялись при начале итерации. Экспериментальная двоичная фикстура независимо распакована в локальном Python: 128+3 строки, корректные блоки; это не выполнение JVM-тестов.

`prepare-compact-android-qa.py` строит два DPCAT001 из SQLite именно собранного APK, проверяет SHA, все строки и metadata, формирует manifest с SHA/размерами APK и кандидатов. `compact-catalog-android-qa.sh` выполняется только на одноразовом эмуляторе, устанавливает существующие debug/test APK без пересборки, передаёт кандидаты через shell/run-as в отдельную приватную папку, очищает только собственные временные файлы. Отказ при уже существующей QA-папке; проверяется выход instrumentation и маркер DP_COMPACT_ANDROID_PASS с уникальным токеном запуска, чтобы исключить старые логи. Интеграционный тест на Android API26/35 проверяет SHA обоих кандидатов, источник из APK, все строки SQLite через keyset pagination 4096, вспомогательные таблицы и schema; сравнивает 256 hit + 256 miss для single и batch 128, три тёплых замера. Измеряется elapsedRealtimeNanos, текущий thread CPU (ms) и снимок PSS всего процесса (KiB, не изолированное потребление reader). Проверка полноценной холодной загрузки, батареи и физического устройства отдельно. Отчёты compact-catalog-input.json, compact-catalog-instrumentation.txt, compact-catalog-android.txt входят в Device QA artifact. Существующая QA не ослаблена, дополнительные измерения opt-in (commit/PR title marker или workflow_dispatch input), штатный SQLite и пользовательские данные не меняются. Результаты пока не подтверждены.

Добавлены два регрессионных теста экспортёра для настоящего маленького SQLite/APK, включая проверку обоих SHA и запрет повторного заполнения/неверного SHA. Dev.185 отправляется отдельной веткой/PR, чтобы не отменять выполняющиеся CI dev.184 в main.

## dev.185 — исправление CI PR #13

Dev.184 `b7b1e45` CI 49114608784 / QA 49114608787 SUCCESS API26/35. Первые runs PR #13 `14cb3e93`: CI 49115412507 / QA 49115412499 FAILURE на предварительном shell orchestration тесте (jobs 151084463786, 151084463666, 151084463891). Испорчена строка grep подстановкой JS replacement `$'`, Bash пытался исполнить TRACE (Permission denied). Android сравнение не запускалось. Исправлены строки и проверка порядка, отказов и optional paths. Дополнительно прямой binary stdin через adb shell -T run-as вместо cross-UID /data/local/tmp, проверяется точный установленный APK SHA, уникальный token каждого измерения, явные ошибки instrumentation, очистка устаревших reports. Новый stubbed ADB тест проверяет точные бинарные данные, физический guard, чужой каталог, частичный transfer, старый marker, ошибки runner/exit и cleanup. Эти тесты не являются измерением Android. Повторный CI ожидается, PR не сливать до зелёных результатов и полного сравнения.

## dev.185 — подтверждённое сравнение на Android

PR #13 `c043018`: [Android CI 49117862651](https://github.com/dpsmpx/DP_Launcher/actions/runs/49117862651) и [Device QA 49117862675](https://github.com/dpsmpx/DP_Launcher/actions/runs/49117862675) SUCCESS. Реальные DPCompactQA logcat, jobs API26 151092171330 / API35 151092171523; токены de3f9fea914a8eb9524023d15220065d / f87bec816d7471f7ac6eeb3a00115731, источник SHA e099dcfea6da4774035022dcbda17285001f4f080695ba7798fcb74b688f85fb. SHA установленного APK, оба файла, полное соответствие 3 456 994 apps и всех metadata подтверждены на обоих API. PR слит ad69204.

| Format | API26 single ms | API26 batch ms | API35 single ms | API35 batch ms |
|---|---:|---:|---:|---:|
| SQLite | 98.947 | 15.804 | 16.663 | 5.500 |
| DPCAT128 | 70.568 | 74.518 | 98.983 | 95.846 |
| DPCAT512 | 241.422 | 242.813 | 350.318 | 305.963 |

512 hit/miss queries, median 3 warm runs. Batch thread CPU medians API26 SQLite/128/512: 15/70/229 ms; API35: 6/90/288 ms. Open time API26 SQLite/128/512: 0.447/101.018/8.312 ms; API35 5.815/79.675/11.756 ms. SQLite copy+SHA+fsync 1206.996/812.720 ms; compact verify only (already copied) is not equivalent to copy time. PSS process snapshots include baseline app, SQLite and transient allocations; no isolated reader RAM or physical battery claim. Batch is the important current catalog path; keep production SQLite and prioritize 128 for speed, retain 512 comparison. No performance threshold weakened.

## dev.186 — primitive decoded block and bounded reusable inflate

CompactCategoryBlock stores one exact-length ASCII arena, IntArray offsets and ShortArray category/source (unsigned packed IDs), binary search compares bytes with input characters, Value created only on hit; sequential validation materializes one Row at a time. Decoder validates ASCII, prefix/suffix, sorted order and block boundaries including non-maximal prefixes, checks cancellation. No per-row String/Row/Value allocations in lookup decoding. Reader owns reusable compressed/raw buffers and one resettable Inflater, caps reads/inflate at validated block sizes, resets even on error, closes native inflater and releases buffers. Cached arenas independent from scratch; LRU unchanged. Diagnostic payload bytes excludes object headers/index/scratch/PSS. Four block unit tests plus one reader regression, all existing tests retained. Re-run full Android comparison same 512 queries, record cache payload. No format/asset/dependency change; optimization not yet measured. Next: if batch remains slow, evaluate smaller blocks or indexed uncompressed/front-coded variants with same full equality and no regression, or keep SQLite and optimize packaging independently.

## dev.187 — независимая модульность, пока выполняется QA dev.186

Dev.186 b7532b9 Android CI 49120008727 SUCCESS, Device QA 49120008794 ещё выполнялся при начале итерации. Не переносить результаты CI между SHA. EmbeddedSearchSettings сохраняет contact_search keys и enums, read-through SharedPreferences (один snapshot трёх параметров вместо трёх копий map), локализованные labels; malformed endpoint type теперь безопасно отключает встроенный поиск. EmbeddedFilterDialogs владеет только draft/select/reset/commit/setup UI и получает существующие фабрики текста/dp; сетевой probe/worker/cancel/lifecycle остаётся в HomeActivity. WallpaperDialogs владеет вводом имени библиотеки, справкой/copy и preview layout, сохраняет callback проверки lock, существующие ресурсы, порядок video/tint/script; политика сохранения и render остаются в Activity. HomeActivity 4977 → 4865 строк (с конечной пустой строкой). Четыре Android-теста на отдельных SharedPreferences: malformed types/defaults, existing keys and endpoint, filter-only edit, labels. Ссылка исторического ROADMAP_THROUGH_DEV58.md проверена: файл существует. Изменения не влияют на формат SQLite/DPCAT001. Новые CI/QA ожидаются; отдельная ветка сохраняет текущие измерения main.

Dev.187 main CI/QA SUCCESS; PR #15 verified full 64/128/512 experiment. Dev.188 binary index removes retained per-block objects and avoids boundary string allocations. Exact baselines, validation and pending results: [COMPACT_CATALOG_EXPERIMENTS.md](COMPACT_CATALOG_EXPERIMENTS.md).

Dev.188 exact-SHA CI/QA SUCCESS; binary index results in COMPACT_CATALOG_EXPERIMENTS.md. Dev.189 replaces batch TreeMap/group lists with bounded primitive sort, preserves ordering and cancellation, adds first-pass and hot workload diagnostics. No change to production SQLite. Next decide whether to park compact research and proceed to Media3 and UI modularity.

## dev.190 — platform SDR frame sampling and DEX evidence

Dev.189 a585bde exact-SHA Android CI/QA SUCCESS; [compact research results](COMPACT_CATALOG_EXPERIMENTS.md). Retain SQLite; experiment paused. SequentialVideoFrames previously calculated YUV coefficients and horizontal scaled coordinates for every pixel, allocated an IntArray per frame. SdrYuvRgb precomputes the same double operations for five 256-element tables, retains original subtraction order and rounding; reused per active color standard/range. Yuv420FrameSampler preserves nearest-neighbor crop mapping, absolute plane positions, chroma subsampling and per-row cancellation; validates sampled maximum indices before reading, supports padded/interleaved buffers and odd dimensions. SequentialVideoFrames reuses bounded output pixels (Bitmap.createBitmap copies), clears on close, preserves rotation and codec ownership. Five JVM tests compare original converter on edge grid and seeded samples, cropped/padded/strided planes, odd dimensions, overflow/truncation and cancellation. No HDR or codec capability expansion; Media3 unchanged. No actual conversion speed gain claimed yet.

New scripts/dex-attribution.py reads the built debug APK DEX class definitions, encoded method lists and instruction code units, groups by namespace (Media3, launcher, AndroidX, Kotlin, Guava namespace, other). Counts method-associated instruction bytes, not exclusive library size, compressed bytes, marginal removal savings or heap. DEX strings, data tables, resources, shared code and dependencies are not assigned to a specific library. Actual APK SHA and multidex list reported. Three structural host tests; CI uploads dex-attribution.json alongside composition and runtime graph. No extra Gradle resolution or Maven download. Next: verify report and actual Android conversion benchmarks, including primary vs fallback; retain Media3 until parity established.

## dev.190 — подтверждённый DEX и QA

Commit f8de11a; Android CI 49134385136 (job 151144670333), Device QA 49134385240 (API26 job 151144670374 / API35 job 151144670621) SUCCESS. Exact debug APK 55934664 bytes, SHA 703cc00f90f7bb312384ca27b9b622656330b58a9a896e91cae446507682e335; four DEX files.

| Namespace | Classes | Defined methods | Code methods | Instruction bytes |
|---|---:|---:|---:|---:|
| Media3 | 2954 | 18964 | 17807 | 1102244 |
| Launcher | 1376 | 8254 | 8248 | 617188 |
| Kotlin | 1050 | 10413 | 10143 | 564564 |
| Guava namespace | 2137 | 16096 | 15249 | 502416 |
| AndroidX other | 1005 | 6254 | 5898 | 278516 |
| Other | 49 | 95 | 70 | 2250 |

Media3 ~35.9% of 3067178 method-associated instruction bytes. This is neither compressed size nor the amount saved if removed. Dev.190 full emulator QA passed, but no video throughput measurement on that revision; no physical equivalence claim.

## dev.191 — separate validation and instrumented measurements

Move exact existing VideoTranscode.verify implementation into platform-only VideoOutputVerifier, both VideoConversion paths and existing tests use it directly. No change to size/rotation/audio/duration/sample validation. Add regression: genuine AVC fixture accepted, wrong geometry, odd dimensions and damaged container rejected. Existing actual output quality, source preservation, minute conversion and sequential B-frame checks retained. Instrument existing exports: primary Media3 completion/error/timeout distinct from platform retry, native fit and minute export; wall time, process CPU delta, output bytes, PSS snapshot, separate verified sample/duration record. Exported means encoder returned, not verified or equivalent. Primary timeout still fails existing test. Real end-to-end trials have different profiles and are not directly speed-comparable if primary falls back. Add same-process synthetic 1280x720 SDR comparison: original conversion formula vs current sampler, direct padded Y/UV buffers, identical 921600 pixels checked after warm-up and each of three alternating timed passes; wall/thread CPU measurements exclude equality checking. No timing threshold or claims of gain before CI. Device logcat report media-qa.txt, stale report removed at start; orchestration test covers capture. No physical battery data; Media3 and SQLite retained.

## dev.191 — подтверждённые медиаизмерения

Commit 5445bc6, Android CI 49139078312 / Device QA 49139078358 SUCCESS. Actual DPMediaQA logcat API26 job 151159550055, API35 job 151159549812. 921600 exact pixels after warmup and three passes on both. Median wall/thread CPU (ms): API26 reference 211.554/205, optimized 213.970/209; API35 reference 264.367/248, optimized 255.987/253. No consistent CPU gain; different wall/CPU medians are not paired samples.

| Actual export | API26 wall ms / process CPU ms | API35 wall ms / process CPU ms |
|---|---:|---:|
| Media3 trim | 25034.338 / 707 (error, 0 bytes) | 25026.064 / 710 (error, 0 bytes) |
| Platform trim retry | 138.288 / 68 | 195.711 / 42 |
| Platform fit | 129.236 / 52 | 146.053 / 19 |
| Platform minute | 3114.939 / 2920 | 2098.110 / 1820 |

Trim verified 2 frames/200000 us API26, 3/300000 us API35; minute 600 frames/60000000 us both, 64x64 synthetic red AVC sync samples. Fit output separately verified. Actual export bytes trim 3540/3557, minute 13368/16889, fit 3500/3517. Media3 failure is not a successful speed benchmark. PSS whole-process snapshot, process CPU excludes system codec process CPU; neither battery nor physical device parity. Retain Media3 for broader supported input and output profiles.

## dev.192 — bulk YUV row sampling and media settings modularity

Yuv420FrameSampler uses a private duplicate per plane, reads only the contiguous span between first and last sampled columns into a bounded byte array (max 16384 per plane), reuses the loaded chroma row when output rows share it. Original absolute-read fallback for exceptional strides; no codec buffer position changes, no frame-size copy of source planes; validation precedes reads and cancellation remains per output row. Three JVM regressions cover direct/read-only sliced buffers, oversized stride fallback, repeated chroma rows and different plane strides. Same-process benchmark now compares reference formula, direct sampler and bulk sampler (three alternating order passes with exact parity). Direct mode now shares row-access wrapper; not exactly the old dev.191 binary. No new measured speed claim yet.

VideoConversionSettings extracts chooser and saved settings from VideoConversion, retains preference keys, screen sizing and SAF rotation contract; reads one typed snapshot, clamps invalid indices and falls back on malformed types. HomeActivity calls new settings module. Three JVM regressions cover defaults, corrupted types, clamping, explicit dimensions and invalid geometry. Existing media export behavior and UI resources retained. New CI pending.

## Backup UI follow-up (independent PR)

Dev.192 6160c82 Android CI 49141210015 SUCCESS; Device QA 49141210039 still running when this change started. Independent PR preserves those measurements. Extract presentation of auto-backup status, local/SAF copy selectors, inventory summary and restore confirmation into existing BackupDialogs. New pure BackupPreview counts absent apps/folders in one pass, retains only first 100 missing inventory items in original order, still counts all missing items, excludes secondary profiles from personal inventory as before. No changes to backup file formats, crypto, journal, permissions, scheduling, SAF reads, lock checks, current-tree checks, source selection or workspace commit. HomeActivity 4865 → 4823 lines (includes terminal empty line). Four JVM tests cover profiles, complete counts with bounded preview, empty/all installed, restore counts. Exact-SHA tests pending. No version bump until integration; no release.

Dev.192 CI/QA SUCCESS. PR #16 and #17 CI/QA SUCCESS, merged 8e4f1f2 / 98bcc02. [Media evidence](MEDIA_ENCODING_OPTIMIZATION.md): bulk UV 4.87x/7.64x faster, fused RGB slower; dev.193 restores two-pass conversion and keeps faster bulk writes. Source timeline and AVC buffer encoder extracted. Combined CI pending; Media3 remains for broader profiles.

Dev.193 exact-SHA CI/QA SUCCESS; [repeat measurements](MEDIA_ENCODING_OPTIMIZATION.md), bulk UV retained, fused ranking inconsistent. Dev.194 separates WallpaperMediaDialogs (video tint, system handoff, real preview, GIF preview) and WallpaperMenuLabels (19 ordered localized entries and enum labels). HomeActivity 4823 → 4708 lines. Existing video activation journal guard, rollback, old GIF cleanup order, playback gating, lock checks and GIF save callback preserved. Three Android tests verify RU/EN menu mapping, order and flags. QA matrix split into current gate and two historical archives; all historical text preserved with relocated links. No production performance claim or dependency change; exact-SHA CI pending.

## Dev.194–200: границы UI

Последовательно выделены UI медиаобоев, виджетов, DPW, резервных копий/SAF, поиска, рабочего стола и значков/дока. Dev.194–199 PR/исходные CI и Device QA подтверждены; dev.200 CI/QA SUCCESS (PR #22). В dev.200 HomeActivity: 4497 → 4467 строк (с конечной пустой строкой). Это показатель декомпозиции исходников, не ускорения работы; новые зависимости не добавлены. Замеры APK/CPU/RAM на сопоставимом стенде остаются открытыми.

Dev.201: [фактическое сравнение dev.180/200](PERFORMANCE_DEV180_200.md). APK +58 140 bytes; API35 startup slower in independent run, API26 mixed, no controlled causal conclusion. Added separate process CPU windows; actual new evidence pending. Keep existing lifecycle and startup gates.

Dev.202: separate same-host API35 ABBA startup experiment reuses historical CI artifacts instead of rebuilding. Each block primes fresh workspace/catalog then measures three process-cold launches. Installed hash, exact version, PID, readiness and PSS checked; independent wall and raw am retained. Only fresh disposable QEMU; no physical or battery conclusion. [Protocol](PERFORMANCE_DEV180_200.md).

Dev.203: [paired evidence](PERFORMANCE_DEV180_200.md) — ready median +28.44%, host am wall -0.93%, PSS -15.97% in single controlled API35 ABBA. Repeated idle CPU observed on both APIs. Remove redundant startup package metadata lookup and certificate request for display-only version; signing verification untouched. Add numeric main-thread timing and phase reports; measured benefit not yet established. No new dependencies.

Dev.204: [repeat ABBA evidence](PERFORMANCE_DEV180_200.md): ready +17.71%, PSS +14.76% (opposite prior -15.97%), metadata projection 135→178.5 ms. UI queue 123.5→8 ms; no causal conclusion. Extract fresh metadata projection, lazy platform category for offline misses, separate opt-in label/group timings. No persistent label cache or dependency change. Candidate gain not yet measured.

Dev.205: label retrieval dominates measured projection (62/111 ms vs grouping <1 ms median at report resolution). Test-only two-worker trial and dev.200/204 paired experiment; keep serial production path until evidence supports change. [Evidence and protocol](PERFORMANCE_DEV180_200.md). No dependencies added.

Dev.206: [actual dev.200/204 paired result](PERFORMANCE_DEV180_200.md): ready 424→345.5 ms (-18.51%), metadata 50.5→33.5 ms, PSS +1.36%. Single run; no general causal claim. Fix dev.205 compile and host stub failures before evaluating two-worker label trial. Production unchanged.

Dev.207: [real dev.206 experiment](PERFORMANCE_DEV180_200.md): two workers slower on API26 and API35; retain serial. Repeated dev.200/204 ABBA reverses ready/metadata gain; do not claim reproducible improvement. Continue modularity and stabilization rather than speculative concurrency/caching.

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


### Dev.224: local search index ownership

`core/LocalSearchIndex.kt` owns the prepared index and its workspace/alias/extended-search identity. HomeActivity still owns preferences, authoritative workspace and memory-pressure policy. Nine JVM regressions cover normalized queries, equal projections, rename/removal, aliases, transliteration, release, mode isolation and failed preparation. No measured latency or memory claim.


### Парное сравнение 0.1.6 / dev.225 (подготовка 0.1.7)

| APK debug | CI run | Artifact ID | APK bytes | APK SHA-256 |
|---|---:|---:|---:|---|
| 0.1.6 (214), `801ec155b593e8e50045eff16ce85ddce7eeee69` | 49342419411 | 16785721185 | 55996484 | `9456b8d49a780b87108ce82653be8ee8a01cfdba68a6e534731b65a4d9379f46` |
| dev.225, `cfe3c653b58b290c992f802f5862d9217d76ca98` | 49596298109 | 16907893176 | 56046816 | `62d47796c02a7f5c600e57719bcc916c54e814675a5d481f8215e2f4bc0ed539` |

Размеры и SHA получены из логов Android CI: +50 332 байта (+0,090%) у debug APK. Это не сравнение подписанных release APK. Новый парный запуск использует исходные артефакты без Gradle-сборки; проверяет SHA CI, digest архива, размер/хеш APK и установленные байты, собирает 6+6 cold startup/PSS samples на одной API35 VM. Результаты времени и памяти пока не получены. CPU/GPU, батарея и физические кадры этим экспериментом не измеряются.


15 Dec 2026: PR #46 integrated at `2b58ccd1072b5fbc6c9b9b7c7581d97f827b0188`; Android CI 49607876022 and Device QA 49607876031 API26/35 SUCCESS. Paired run 49601975070, raw artifact 16911076030: 214→225 readiness 501→639.5 ms (+27.64%), host wall 895.43→1447.81 ms (+61.69%), PSS 96788.5→107825 KiB (+11.40%). Catalog 370.5→435.5 ms, storage 30.5→51.5 ms, render 30→45.5 ms. Six samples each; no causal attribution or physical claim. Hold 0.1.7. Next experiment pins existing dev.221 midpoint APK (CI 49491689373, artifact 16857025013, 56015652 bytes, SHA256 d964473079b72f1158b73086d847c5919c24a2deb351cae9cc4ce3749b37c644) against 214 on same host, reports per-block medians to expose drift, adds regression test. No production changes or new dependencies. Exact-SHA and midpoint results pending; next isolate narrower range based on observations.

15 Dec 2026 — PR #47 `adb19e551df1dc626a63ea4eef7d3261a03dea23`: Android CI 49616952323, Device QA 49616952389 (API26/35), paired comparison 49616952346 SUCCESS; merge `e75305209efbb505eaac23d12f243e515e4bc82f`, main Android CI 49625831984 SUCCESS. Main Device QA NOT RUN: push path allowlist omitted both paired benchmark scripts changed in the PR; not a device failure. Align PR and main push paths (including all existing script coverage, release and paired workflow changes), add a stdlib host regression in both workflows. Exact-SHA checks for the correction pending. No APK/dependency/release change; existing cache and emulator matrix retained. Paired 214→221 API35 evidence (artifact 16915443801, six samples each): readiness 649→684 ms (+5.39%), host wall 1224.69→1275.04 ms (+4.11%), PSS 86834.5→88800 KiB (+2.26%), category label 97.5→222 ms, category projection 104→226 ms. ABBA block readiness A893/B760/B551/A475 ms shows substantial drift; no causal claim. After gate recovery, compare pinned 221→225 on the same host and inspect label path; do not introduce speculative persistent caches or parallelism. Hold 0.1.7; physical acceptance NOT RUN.

16 Dec 2026: PR #48 integrated at `c8b9fb22a9fa58668d92a343909b1d6d6589fdb3`; main Android CI 49694171937 and Device QA 49694171947 (API26/35 jobs) SUCCESS. Next paired experiment uses existing dev.221 and dev.225 debug APKs (runs 49491689373/49596298109, artifacts 16857025013/16907893176, both unexpired); exact APK sizes 56015652/56046816, difference +31164 bytes. Preserve ABBA, installed digest and disposable guard; add phase deltas only for complete six-sample groups, null percentage for zero baseline, two host regression methods. No production changes, no new dependencies, no historical APK rebuild in paired workflow. Results pending; hold 0.1.7 and physical acceptance NOT RUN.
