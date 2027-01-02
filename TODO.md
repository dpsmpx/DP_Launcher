# DP Launcher — текущие задачи

## В разработке — 0.4.0

- [x] Составить [матрицу публичных API](docs/PLATFORM_0_4.md) и описать ограничения для обычного HOME.
- [x] В dev.236 добавить отдельный режим нижнего жеста с удержанием, выбором, отменой, закреплением, прокруткой и вызовом обзора Android.
- [x] В dev.237 добавить добровольный доступ root, группировку задач, выбор окна, отдельное подтверждение закрытия и остановки, проверку результата.
- [x] В dev.238 добавить менеджер задач, раздельный учёт процессов и служб, ручное обновление, подтверждение и отмену массового закрытия.
- [ ] Проверить доступ root через реальный менеджер на устройстве, отказ и отзыв, несколько документов, точное переключение и ограничения OEM.
- [ ] Проверить жест на физических устройствах, включая HyperOS, обе ориентации, блокировку, клавиатуру, крупный шрифт и отзыв доступа.
- [x] В dev.239 добавить быстрый жест HOME и тестовую Activity с видео для проверки настоящего PiP и возврата в исходную задачу.
- [x] Добавить проверку доступности системной команды разделения и страницу «Окна» в закреплённом переключателе DP.
- [x] В dev.240 добавить выбор двух задач с root, проверку геометрии, обмен местами и выход с выбором окна.
- [ ] Проверить разделение, управление системным разделителем и выход на физических устройствах с HyperOS и менеджером root.
- [x] В dev.241 добавить запрос свободного окна из ярлыка и истории, управление одной задачей с root с проверкой фактического режима и границ.
- [ ] Проверить свободные окна через меню ярлыка и переключатель на Redmi и Poco, включая переходы с root, системную рамку, закрытие, возврат, неподдерживаемые приложения и обе ориентации.
- [ ] Проверить источники идентификаторов задач и профилей на целевых ОС. Сопоставить результаты HOME и PiP с YouTube на устройствах, где он поддерживает PiP.
- [x] В dev.242 добавить общие компоненты Material 3 для первого запуска, настроек, управления жестами, переключателя и менеджера задач.
- [x] В dev.243 перенести на общую тему строку поиска, результаты, выбор режима, поисковой системы, приоритета и фильтры. Добавить навигацию стрелками.
- [ ] Перенести на [общую тему](docs/MATERIAL_3.md) рабочий стол, каталог, папки, виджеты, обои и редакторы, резервирование, обновления, диалоги и уведомления. Проверить доступность и производительность на устройствах.
- [ ] Выполнить оставшиеся пункты [ТЗ 0.4.0](docs/ROADMAP_0_4_0.md) в пределах подтверждённых возможностей Android.

## Стабилизация 0.3.x

- [x] Опубликовать [0.3.0 (234)](https://github.com/dpsmpx/DP_Launcher/releases/tag/v0.3.0), проверить подпись, путь обновления, контрольную сумму, манифест и комплект файлов.
- [x] Зафиксировать [отчёт владельца Redmi Note 13](docs/PHYSICAL_QA.md) о встроенном обновлении и работе основных функций. Рабочие профили, сторонние виджеты и TalkBack не требуются для перехода к следующему этапу.
- [x] Проверить [изолированный SearXNG](docs/EMBEDDED_WEB_SEARCH.md) и клиент Android. Для версии 0.3.1 добавить выбор видимости в командной строке и сохранить настроенные серверы при обновлении.
- [x] Выпустить [стабильную 0.3.1 (235)](https://github.com/dpsmpx/DP_Launcher/releases/tag/v0.3.1) и проверить обновление 234 → 235 на Android 8.0 и 15. [Подтверждение](QA_ACCEPTANCE.md).
- [ ] При наличии подходящего стенда проверить HDR, реальные показатели памяти и батареи, дополнительные устройства и [оставшиеся сценарии](QA_ACCEPTANCE.md). Отдельно проверить внешний SearXNG, если появится разрешённый сервер.

Исторические записи ниже отражают состояние на момент разработки.

## Проверки dev.233

- [x] Сверить [путь публикации](https://github.com/dpsmpx/DP_Launcher/actions/runs/50781519450), обновление на двух API, тег, APK, контрольную сумму и update.json. Закрепить отладочный APK 232 отдельно от подписанного.
- [x] Сопоставить парные серии 231 → 232 и прогоны с каталогом из 50 и 200 пакетов. Проверить первую сетку, повторы сканирования, долю отправки команд и динамику памяти.
- [x] Подготовить совместную отрисовку слоёв встроенного значка папки в фактическом размере. Ограничить память и число записей. Сохранить прямую отрисовку при нехватке памяти, для дочерних приложений, фильтров и прозрачности.
- [x] Добавить проверку пикселей всех 41 символов, ключей, двух лимитов, поведения при нехватке памяти и совместимости журналов. Связать стоимость подготовки с первым кадром по ready_ms и vsync.
- [x] Сверить исходный каталог и очистку после установки [200 APK на API 26 и 35](https://github.com/dpsmpx/DP_Launcher/actions/runs/53097652164) на коммите 0.3.0.
- [x] Сверить [контроль 214 → 232 и три серии 232 → 233](docs/PERFORMANCE_DEV233.md), Android CI и Device QA на API 26/35. Сравнить подготовку значков, метрики первого кадра и память.
- [ ] Изолировать прирост Private Other в debug, проверить влияние наблюдателя окна и повторить оценку на физическом устройстве.

## Завершено в dev.232

- [x] Сверить main после PR #57, контроль 214 → 230, сравнение 230 → 231 и его повтор. Проверить [36 холодных запусков с изменением каталога](docs/PERFORMANCE_DEV232.md) и восстановление исходного состава на обоих API.
- [x] Разделить время до первого сканирования, повторные попытки, их причины и момент начала построения HOME. Проверять баланс попыток в QA установленного каталога.
- [x] Отследить начало рисования, сопоставить точный vsync окна, длительность кадра, стадии рендеринга и момент обратного вызова. Оставить метрики отладочными, исключать чужие кадры и устаревшие корни.
- [x] Добавить проверку знака разности относительно завершения кадра, независимой полноты и прежних журналов. Закрепить отладочную сборку dev.231 из main.
- [x] Проверить первую сборку `8314ba8` и повтор на тех же APK. Найдена повторная отрисовка на API 26. Для первой сетки использовать измеренный контейнер загрузки при неизменной разметке. Сохранить проверку отступов и исходное измерение при последующей смене корня.
- [x] Сверить размеры и наличие корректировок на `c83f274`. На API 26 коррекции исчезли в 17 из 17 запусков. На двух API подтверждено 28 кадров. Отдельно разобрать раннее присоединение экрана и закрепить тестом.
- [x] Повторно проверить геометрию, раннее присоединение, PSS и долю отправки команд рендеринга на актуальном коммите.
- [x] Проверить Android CI, Device QA API 26/35, контроль 214 → 231 и парные серии 231 → 232. Сверить записи рисования, доставки, попыток и окна в обычных и расширенных запусках. При расхождении порядков повторить только сравнение с теми же APK.
- [x] Выбрать оптимизацию по подтверждённому вкладу повторного сканирования, подготовки окна, рисования или ожидания рендеринга. Физические профили, HyperOS и неотладочный APK проверять отдельно.

## Завершено в dev.231

- [x] Сверить [PR #56](https://github.com/dpsmpx/DP_Launcher/pull/56), контроль 214 → 229, оба сравнения 229 → 230 и журналы Device QA с 50 пакетами. [Результаты и методика](docs/PERFORMANCE_DEV231.md).
- [x] Убрать повторное копирование первой таблицы профиля. Выделять массив и сортировать только для пакетов с несколькими ярлыками. Сохранить проверки профилей до и после чтения.
- [x] Проверить порядок ярлыков, стабильность сортировки, смену основного компонента, изоляцию снимков и каталоги до 4096 пакетов. Сопоставлять число пакетов с несколькими ярлыками с LauncherApps на эмуляторе.
- [x] Оставить детальные замеры первого кадра и CPU каждого названия в отладочной сборке. Сохранить повторное использование контейнера и время готовности HOME без этих замеров.
- [x] Выделить общий код холодного запуска и проверки APK. В Device QA сравнивать три запуска до установки, с дополнительными пакетами и после очистки. Отдельно сохранять прогрев и запуск внутри теста поиска.
- [x] Отклонять неполную серию, подмену APK, изменение состава или числа приложений, пользователя и PID. Сохранять материалы частичных запусков. Проверить очистку при сбоях.
- [x] Для main `a5e51c3` прошли Android CI 50744224344 и Device QA 50744224269. Проверены обе серии 230 → 231 и 50/200 пакетов. Порядки запуска дали разные направления. Разделение времени первого кадра перенесено в dev.232.

## Проверки dev.230

- [x] Сверить main после PR #55, исходные журналы и [два сравнения dev.228 → dev.229](docs/PERFORMANCE_DEV230.md). Передача результата на главный поток преобладала в 20 из 24 запусков.
- [x] Проверить пропуск промежуточного кадра на `91b2888`. В двух сериях время команды запуска выросло более чем на 50%. Отказаться от отмены кадра, сохранить исходные результаты.
- [x] Повторно использовать контейнер, если он ещё содержит только исходную надпись загрузки. Проверить смену экрана, корня и содержимого. Не регистрировать повторно обработчики отступов и размеров.
- [x] Отделить первый pre-draw от готовности HOME и обратного вызова после отправки кадра. Измерить CPU главного потока и процесса, проверить временной порядок по журналам и раздельную полноту метрик.
- [x] Сохранять показания при открытии HOME с дополнительными установленными APK. Закрепить dev.229 из main, поддержать старые журналы.
- [x] Для `e95b2e1` прошли Android CI 50709518369, Device QA 50709518316 и контроль 50709518314. Сравнение повторено на тех же APK. Время готовности выросло в обоих порядках двух серий. PR #56 слит в `9ee3f93`.
- [x] Сверить логи запуска HOME с [50](https://github.com/dpsmpx/DP_Launcher/actions/runs/50709518316) и [200](https://github.com/dpsmpx/DP_Launcher/actions/runs/50711963725) добавленными APK. В инструментальном тесте dev.230 готовность составила 255 и 412 мс на API 26, 416 и 516 мс на API 35. Одиночные открытия из PR и main `9ee3f93` не позволяют оценить стоимость дополнительных пакетов. Парные серии учитываются отдельно.

## Завершено в dev.229

- [x] Сверить main после PR #54, архивы API 26/35 и [две серии 227 → 228](docs/PERFORMANCE_DEV229.md). CPU сетки снизился, общая медиана готовности ухудшилась в обеих сериях.
- [x] Исключить лишнее копирование завершённого снимка каталога, списка метаданных и множества наблюдаемых приложений. Сохранить проверки профилей и доступности.
- [x] Совместить проверку актуальности названий и проверку идентификаторов. Проверить неизменный каталог, переименование, дубликаты и недопустимые идентификаторы.
- [x] Разделить ожидание исполнителя, передачу на UI и обработку результата. Измерить CPU чтения названий и согласования, отдельно учесть время до pre-draw без повторного использования устаревшего окна.
- [x] Добавить проверку сумм интервалов, независимую полноту счётчиков и сравнение по порядкам. Закрепить APK dev.228 из main.
- [x] Сверить первую сборку `cb4a2f8`, оба эмулятора, контроль 214 → 228 и первую серию 228 → 229. Новые поля 12/12 и по 5/5 на каждом API. При повторе дважды прервалось чтение APK по ADB. [Данные и ограничение](docs/PERFORMANCE_DEV229.md).
- [x] Перенести проверку байтов установленного APK на эмулятор, сравнить размер и SHA-256 с эталоном сборки. Разделить причины сбоя и ошибки очистки, перепроверять принадлежность перед удалением, сохранить неполные серии.
- [x] На `2b53169` проверены два порядка и повтор на тех же APK. На `6b6ce0c` прошли Android CI и Device QA API 26/35. [Результаты PR #55](https://github.com/dpsmpx/DP_Launcher/pull/55).
- [x] Разобраны интервалы передачи, чтения имён и согласования. Измерения на расширенном каталоге перешли в dev.230, физические профили остаются открытыми.

## Завершено в dev.228

- [x] Сверить main после PR #53, оба отчёта эмуляторов и [две серии 226 → 227](docs/PERFORMANCE_DEV228.md). Конструктор GridView занял основную долю CPU сетки в 24 из 24 запусков.
- [x] Применить настройки полосы прокрутки и выделения при создании сетки рабочего стола и открытых папок. Добавить проверку фокуса, отступов и параметров доступности в обеих темах.
- [x] В тестах измерить вызовы адаптера при повторной разметке рабочего стола и папки, добавить прокрутку вперёд и назад по кадрам с проверкой подписей и позиций.
- [x] Разделить время привязки и длительность кадров окна в отчёте. Исключить неоднозначные записи и ложные нули, сохранить проверку неполных серий.
- [x] Закрепить отладочный APK dev.227 из main для сравнения с текущей сборкой и контролем 214 → 227.
- [x] PR #54 слит в `f94d236`, Android CI 50676654330 и Device QA 50676654337 прошли. На API 26/35 подтверждены все четыре интервала, по 24 длительности кадра в обе стороны и сохранность после пробного обновления. Выбран следующий участок работы с каталогом.

## Завершено в dev.227

- [x] Сверить PR #52, проверки main `7ba446f` и [оба замера 225 → 226](docs/PERFORMANCE_DEV226.md). Устойчивое ускорение запуска не подтверждено.
- [x] Вынести привязку ячеек рабочего стола и открытых папок в WorkspaceGridAdapter. Переиспользовать подходящие размеры и читать настройки отступов один раз на сетку.
- [x] Проверить в тестах смену типа ячейки, сброс выделения и описания, высоту последнего ряда и выход за видимую область.
- [x] Разделить создание GridView, настройку, установку адаптера и подключение в контейнер. Сохранить общий формат dev.226 и исключать некорректные показания CPU.
- [x] Добавить сравнение полных рядов в каждом порядке и по всем запускам. Перевести контрольный APK на dev.226 из main.
- [x] PR #53 слит в `cac49d6`. Прошли Android CI 50648431855 и Device QA 50648431877. Подтверждены 596 тестов JVM, на API 26/35 по 266 успешных и 8 пропущенных. Повтор выполнен с теми же APK. Данные в [журнале измерений](docs/PERFORMANCE_DEV228.md).

## Завершено в dev.226

- [x] Сверены PR #50 и #51, обе проверки main после слияния и [результаты холодного запуска](docs/PERFORMANCE_DEV226.md).
- [x] Убрать повторное измерение окна, лишнее планирование виджетов и сортировку обычных значков при расчёте панелей. Сохранить резервирование скрытых ячеек.
- [x] Отложить чтение настроек скрытия панели до готовности жестов DP. Добавить проверку отключения и возврата активной службы в одном окне.
- [x] Разделить время первого построения рабочего стола на пять этапов, измерить CPU потока UI и сохранять результаты отдельно для каждого типа сетки.
- [x] Добавить сравнение текущего APK из Android CI с контрольным dev.225 по запросу в заголовке PR. Проверять идентичность установленных APK и полноту рядов.
- [x] Main `7ba446f` прошёл Android CI 50642957305 и Device QA 50642957182. Подтверждены оба маркера рекомендаций и повторное сравнение с теми же APK.

## Активно: оптимизация и модульность

- [x] Инвентаризировать прямые Gradle-зависимости и определить критерии замены — [OPTIMIZATION.md](docs/OPTIMIZATION.md).
- [x] Выделить локальную статистику и наблюдения из HomeActivity.
- [x] Выделить историю поиска и псевдонимы из HomeActivity.
- [x] Разделить DPW на настройки, renderer, сигналы, View и системный сервис.
- [x] Добавить регрессии хранилищ на реальных SharedPreferences (dev.180 CI/QA SUCCESS).
- [x] Сократить активные документы, сохранив подробные исторические записи в архиве.
- [x] Исправить выдачу тестового доступа к уведомлениям на API26 (dev.180 API26/35 SUCCESS).
- [x] Проверить exact-SHA dev.180: Android CI 49106341498 / Device QA 49106341510 SUCCESS, оба маркера уведомлений и Usage Access подтверждены на API26/35.
- [x] Выделить контроллер обновлений и жизненного цикла установки из HomeActivity.
- [x] Добавить отчёт состава APK и офлайн-граф releaseRuntimeClasspath в Android CI (dev.181 CI SUCCESS).
- [x] Dev.181 exact-SHA: Android CI 49108761801 / Device QA 49108761514 SUCCESS; состав APK и офлайн runtime graph подтверждены.
- [x] Выделить чистый планировщик виджетов и панелей папок, отдельно вынести кеш категорий.
- [x] Добавить проверку альтернативных SQLite page sizes на полном APK с доказательством равенства всех таблиц; dev.182 CI SUCCESS.
- [x] Dev.182 Android CI 49110872075 / Device QA 49110872136 SUCCESS (API26/35); 4 KiB остаётся лучшим по DEFLATE 6.
- [x] Реализовать экспериментальный блочный словарь и сверку всех строк, добавить CI-отчёт; dev.183 CI SUCCESS.
- [x] Выделить BackupDialogs; очищать поля пароля при закрытии диалога.
- [x] Dev.183 Android CI 49112442640 / Device QA 49112442633 SUCCESS API26/35; все 3 456 994 строки и вспомогательные таблицы сохранены в DPCAT001.
- [x] Реализовать независимый Kotlin-reader: bounded index/zlib, lookup, группировка batch, LRU, cancellation, metadata, traversal, cross-language tests; dev.184 CI/QA SUCCESS.
- [x] Dev.184 `b7b1e45`: Android CI 49114608784 / Device QA 49114608787 SUCCESS API26/35.
- [x] PR #13 `14cb3e93` CI 49115412507 / QA 49115412499 FAILURE: shell-тест orchestration повреждён подстановкой; исправлены точные grep и assertions, бинарный stdin transport, installed APK SHA, дополнительные ADB stub tests; повторный CI SUCCESS.
- [x] Добавить полный Android QA SQLite vs DPCAT001 128/512: точные APK и SHA, все строки и metadata, single/batch, elapsed/thread CPU/PSS, отдельный disposable-run, уникальный токен и отчёты; два host exporter tests (dev.185 подтверждено).
- [x] PR #13 `c043018`: Android CI 49117862651 / Device QA 49117862675 SUCCESS; реальные DP_COMPACT_ANDROID_PASS API26/35, все строки и metadata; слит merge ad69204.
- [x] Dev.186: primitive arena/offsets/packed IDs, reusable bounded inflate buffers and Inflater, проверка регрессий, cache payload diagnostics.
- [x] Dev.186 b7532b9 Android CI 49120008727 / Device QA 49120008794 SUCCESS, результаты [сверены](docs/COMPACT_CATALOG_EXPERIMENTS.md).
- [x] Dev.187: EmbeddedSearchSettings, EmbeddedFilterDialogs, WallpaperDialogs; сохранены ключи prefs, draft/reset/commit, сетевой lifecycle в Activity; четыре теста SharedPreferences и labels.
- [x] Dev.187 PR #14 и merge 6d82367: CI 49122702525 / QA 49122702508 SUCCESS.
- [x] PR #15 d2064d6 CI 49122657586 / QA 49122657547 SUCCESS, полная сверка 64/128/512; merge c283d47.
- [x] Dev.188: выделить компактный индекс, primitive offsets, валидация и byte-to-byte boundary, четыре JVM-теста, index payload report.
- [x] Dev.188 379d35d CI 49125574563 / QA 49125574653 SUCCESS; все три размера проверены, open/index payload и batch зафиксированы в [COMPACT_CATALOG_EXPERIMENTS](docs/COMPACT_CATALOG_EXPERIMENTS.md).
- [x] Dev.189: primitive batch sort, snapshot keys, decode counter, четыре регрессии, first-pass и synthetic hot workload на exact-APK QA.
- [x] Dev.189 a585bde CI 49130927495 / QA 49130927580 SUCCESS, full 64/128/512 equality, scattered/first/hot evidence documented. SQLite retained; compact research paused.
- [x] Dev.190: SDR color tables, bounded YUV crop sampler, reuse sequential pixel buffer, five JVM regressions; namespace DEX diagnostics and three host tests.
- [x] Dev.190 f8de11a CI 49134385136 / QA 49134385240 SUCCESS; DEX report verified, namespace metrics documented.
- [x] Dev.191: separate platform output verifier, migrate primary and fallback callers; add verifier regression, real export timing/status for trim/fit/minute and same-process 720p SDR comparison, capture device report.
- [x] Dev.191 5445bc6 CI 49139078312 / QA 49139078358 SUCCESS. Actual SDR exact pixels; no consistent CPU gain; Media3 trim errors both emulators, platform trim/fit/minute verified. Results documented.
- [x] Dev.192: bounded row bulk reads, chroma row reuse, exceptional stride fallback; three sampler regressions and 3-way benchmark. Extract VideoConversionSettings from exporter, typed preference restore and three regressions.
- [x] Dev.192 6160c82 CI 49141210015 / QA 49141210039 SUCCESS; bulk YUV improves same-process wall/CPU on both APIs, exact pixels. Media3 retained.
- [x] Independent backup UI PR: read-only BackupPreview projections, bounded missing-item preview, extract auto status/local and SAF copy dialogs/restore confirmation, retain original restore journal and I/O in HomeActivity; four JVM regressions.
- [x] PR #16 114b79b CI 49142514035 / QA 49142514040 SUCCESS, merge 8e4f1f2.
- [x] PR #17 d1e0640 CI 49143606906 / QA 49143606882 SUCCESS, merge 98bcc02; exact I420/UV bytes. Bulk UV faster; fused RGB conversion slower. [Evidence](docs/MEDIA_ENCODING_OPTIMIZATION.md).
- [x] Dev.193: restore two-pass RGB conversion in SdrI420, keep fused variant test-only, extract ShortVideoSource and AvcBufferEncoder, three Android regressions, update module map and version.
- [x] Dev.193 06412d5 CI 49147610154 / QA 49147610063 SUCCESS, actual repeated exact SDR/I420 parity and bulk UV benefit; fused ranking varies, keep two-pass. [Evidence](docs/MEDIA_ENCODING_OPTIMIZATION.md).
- [x] Dev.194: extract WallpaperMediaDialogs (video tint/system/preview, GIF preview), WallpaperMenuLabels; three Android RU/EN/order/status tests; separate current QA gate from historical evidence and update module map.
- [x] Dev.194 0abba5e: Android CI 49155962537 / Device QA 49155962536 SUCCESS; all 18 existing dev branches are ancestors of main, no open PR.
- [x] Dev.195: extract widget list, health report, provider picker/filter, width dialog and localized label projections; keep lock checks, provider revalidation and placement/binding mutations in HOME. Four Android label regressions.
- [x] Dev.195 148a099: Android CI 49210709839 / Device QA 49210709894 SUCCESS; no new branches/PR at start of dev.196.
- [x] Dev.196: separate DPW editor and library manager UI, extract draft validation/defaults/examples/activation policy, preserve script/image/archive persistence and render policy in HOME; five JVM regression tests.
- [x] Dev.196 PR #18 f00ba56: Android CI 49211955169 / Device QA 49211955185 SUCCESS; merged e7ad95b.
- [x] Dev.197: typed backup menu, inventory format/share/confirmation/day dialogs and SAF intent construction; preserve request codes, permission handling, lock checks, journal and I/O ownership; four Android regressions.
- [x] Dev.197 PR #19 250ee6f: Android CI 49212936969 / Device QA 49212937013 SUCCESS; merged b9542cc; main Android CI 49217416768 SUCCESS; Device QA 49217416885 SUCCESS.
- [x] Dev.198: extract search alias editor, source order/engine choices, hidden-result manager, category mapping, alias parsing and filter-independent selection; five JVM regressions. Keep preference mutations and search refresh in HOME.
- [x] Dev.198 PR #20 5ae4b69: Android CI 49217600752 / Device QA 49217600798 SUCCESS; merged 9c1d6ce.
- [x] Dev.199: isolate desktop/folder name and action menus, sorting/extraction confirmations, folder appearance, icon/color/symbol choices, modes and panel-size dialog; typed optional actions and bounded panel sizes, five Android regressions. HOME retains workspace transactions, geometry revalidation and render.
- [x] Dev.199 PR #21 cbd4f50: Android CI 49218898653 / Device QA 49218898684 SUCCESS; merged c230ff9; main 49220634615 / 49220634599 SUCCESS.
- [x] Dev.200: extract app/global icon pack selection, override mode, bounded search, drawable choice/preview, dock selection and order policy; five JVM regressions. HOME retains worker, profile checks, writes and cache invalidation.
- [x] Dev.200 PR #22 874202e: Android CI 49220832411 / Device QA 49220832421 SUCCESS; merged 179c958; main 49225374076 / 49225374072 pending.
- [x] Dev.201: extract real dev.180/dev.200 APK, startup, PSS and frame evidence from successful CI logs; [comparison](docs/PERFORMANCE_DEV180_200.md); add independent app-process CPU idle windows with PID/starttime, clock-rate and host interval validation, raw JSON, six host regressions.
- [x] Dev.201 PR #23 7df6a0e: Android CI 49225727938 / Device QA 49225727919 SUCCESS; merged eaaec55; main dev.200 CI 49225374076 / QA 49225374072 SUCCESS. Actual CPU reports verified on both APIs.
- [x] Dev.202: paired API35 startup workflow uses existing pinned dev.180/200 successful APK artifacts, ABBA order, new disposable installations, verified installed hashes, one prime plus three cold launches per block, raw readiness/wall/PSS and seven host regressions. No Gradle rebuild for experiment.
- [x] Dev.202 PR #24 a6de839: Android CI 49227396219 / Device QA 49227396190 / paired API35 49227396312 SUCCESS, observed 6+6 cold samples. Merged 655c2c4; main CI 49232583803 / QA 49232583791 pending.
- [x] Dev.203: record paired and repeated CPU evidence; lightweight one-call installed-version projection for history/notes, keep live signer verification; main startup tail timings, phase-aware ABBA report with counts and raw evidence; three host and one Android regression.
- [x] Dev.203 PR #25 46ab17b: Android CI 49232966907 / Device QA 49232966961 / paired 49232966927 SUCCESS; merged b27871d. Main dev.202 CI 49232583803 / QA 49232583791 SUCCESS.
- [x] Dev.204: isolate fresh catalog metadata projection, skip unnecessary Android category reads when SQLite matched, keep primary label and profile/locale isolation, add startup-only label/group timing and fallback/failure counts; six JVM regressions. Record repeat ABBA phase evidence.
- [x] Dev.204 PR #26 58d9e09: Android CI 49234680293 / Device QA 49234680281 / paired 49234680434 SUCCESS; merged 4371878. Main CI 49237977463 / QA 49237977421 pending. Label retrieval median API26/35 62/111 ms, category grouping rounds down to 0 ms.
- [x] Dev.205: bounded real installed-package label trial (1 vs 2 workers, warmup, ABBA, exact ordered labels, wall/thread CPU/PSS, timeout, complete marker validation); replace repeated historical pair with pinned dev.200/204 actual APKs, no experimental rebuild.
- [x] Dev.205 d5c013e: paired 49238278206 SUCCESS, dev.200/204 ready 424/345.5 ms, metadata 50.5/33.5 ms; Android CI 49238278258 FAIL (PSS Long/Int mismatch) and Device QA 49238278295 FAIL (host stub lacked mandatory label trial records). No real label trial executed. Main dev.204 CI 49237977463 SUCCESS, QA 49237977421 pending at preparation.
- [x] Dev.206: correct PSS type without narrowing, update host fixture for actual label-trial schema, add six negative host cases (missing, duplicate, order, mismatched workload, invalid CPU, invalid PSS), validate bounded identical workload and positive PSS. Record actual paired evidence.
- [x] Dev.206 7e7632a: Android CI 49239853760 / Device QA 49239853519 / paired 49239853538 SUCCESS; merged c84c931. Main dev.204 CI/QA SUCCESS. Real label trial on API26/35: two workers slower in both warmed runs; retain serial. Paired dev.200/204 result reversed from previous run, no general speed claim.
- [x] Dev.207: extract typed search-result context menu and recommendation selection UI, preserve HOME contact checks, URL/lock guards, stale selection revalidation and atomic writes; eight JVM regressions.
- [x] Dev.207 PR #28 72a773e: Android CI 49242410867 / Device QA 49242410928 SUCCESS; merged d396e77. Main dev.206 CI 49242205048 / QA 49242205182 SUCCESS.
- [x] Dev.208: user-requested desktop bottom-row fix: no spare row if shortcuts/widgets fit viewport; true overflow and folder scrolling preserved, exact root padding geometry, JVM boundary tests and disposable real grid test with dock off/on.
- [x] Dev.208 PR #29 ab7aecc: Android CI 49246742939 / Device QA 49246742975 SUCCESS; merged dce271c. Main dev.207 CI 49246517827 / QA 49246517828 SUCCESS. Physical bottom-row behavior unverified.
- [x] Dev.209: extract saved-script list/actions/preview/delete dialogs, image slots and typed import/remove, live-data sources and notification notice; retain HOME lock/busy guards, storage, SAF, generations, notification consent and rendering; five Android regressions.
- [x] Dev.209 PR #30 cce9832: Android CI 49248751814 / Device QA 49248751737 SUCCESS; merged 15337ee. Main dev.209 CI 49282254647 / QA 49282254629 pending.
- [x] Dev.210: typed procedural/solid/video/GIF actions and numeric setting keys/choices; move settings dialogs and pickers into activity-scoped presentation, keep writes in HOME, recheck lock/busy for writes and SAF; three Android regressions for order, localization and numeric policy.
- [x] Dev.210 PR #31 9761366: Android CI 49282684896 / Device QA 49282684728 SUCCESS; merged b593d50. Main dev.209 CI 49282254647 / QA 49282254629 SUCCESS; main dev.210 CI 49285381294 / QA 49285381212 pending.
- [x] Dev.211: extract saved-video list, typed actions, sorting and delete confirmation; immutable row snapshots, bounded thumbnail dismissal, recheck lock/busy/lifecycle/file presence before action and nested callbacks, retain journal and durable selection protection, four Android regressions.
- [x] Исправлено в dev.212, см. ниже. Dev.210 main b593d50 CI 49285381294 SUCCESS / Device QA 49285381212 FAIL (API26 DesktopBottomRowTest expected 72, got 78; API35 SUCCESS). Dev.211 PR #32 473c62d CI 49285627548 SUCCESS / Device QA 49285627598 FAIL (API26 same test expected 66, got 72; API35 SUCCESS).
- [x] Dev.212: reconcile estimated workspace geometry with measured padded root, share inset padding, avoid transient IME padding on HOME, coalesce stale-root checks, retain genuine overflow and placements; three JVM regressions and real shortcut drag in one measured window, reopened actual geometry and overflow checks.
- [x] Dev.212 bb3c4d2: Android CI 49307356450 / Device QA 49307356512 SUCCESS; merged. Physical acceptance remains open.
- [x] Dev.213: atomic recommendation archive with one validated transaction and one sparse slot index (both orientations), reject stale/hidden/duplicate/locked/full selections, keep HOME persistence rollback and stale confirmation checks. Six JVM regressions and disposable real settings/multi-choice test covering select/deselect, cancel, stale usage, lock, commit and empty state.
- [x] Dev.212 PR #32 CI/QA SUCCESS; merged c7d5e8c. Dev.213 integrated in stable 0.1.6 after fixes and exact-SHA CI/QA SUCCESS. Physical acceptance remains open.
- [x] Завершить масштабную декомпозицию HomeActivity по решению владельца; дальнейшее разделение только для конкретной функции, дефекта или измеримого выигрыша.
- [ ] Проанализировать измеренный граф: Media3 10 модулей, Guava, AndroidX, Kotlin; измерить отдельный вклад Media3 в APK, сравнить платформенный fallback с основным путём на реальных кодеках/размерах/качестве/времени.
- [ ] Отложено до нового доказанного выигрыша: интеграция Kotlin compact reader с verified extraction/metadata/fallback. Full equivalence confirmed, scattered batch still slower than SQLite; production migration not approved.
- [ ] Сравнить производительность, CPU/RAM, кадры, старт, размер APK на сопоставимом стенде; проверить отсутствие деградации.
- [ ] Сократить повторяющиеся записи QA и пользовательских документов без удаления доказательств, проверить ссылки и обновить карту модулей.

## История стабилизации 0.3.0

- [x] Исправление выдачи Notification Listener на API26: dev.180 `7f6fea4`, оба CI SUCCESS, логи jobs 151055740648 и 151055740874 содержат DP_NOTIFICATION_FIXTURE_PASS и DP_USAGE_ACCESS_FIXTURE_PASS; dev.179 исторический FAIL сохранён в истории. Физическая приёмка отдельно.
- [x] На API 26 и 35 в 50642957182 подтверждены RecommendationUiTest и DP_RECOMMENDATION_UI_PASS, включая отмену, устаревшие кандидаты, блокировку и атомарность.
- [x] Сверить [текущую матрицу](QA_ACCEPTANCE.md) и [физические проверки](docs/PHYSICAL_QA.md) с отчётом по 0.3.0.

- [x] Stable v0.1.6 (214) published from `801ec15`: Android CI 49342419411 SUCCESS, Device QA 49342419302 SUCCESS, release 49345341904 signing, API26/35 production upgrade and publish SUCCESS. Public assets: APK 50813191 bytes, SHA256 b88464674952899ca182774e06a8962aee19d5332d36f3297172760331c7e7b2; checksum and update.json present. Physical acceptance remains open.
- Публикация 0.3.1 согласована отдельно. Следующие релизы требуют отдельного решения.

## Следующие этапы

- 0.4.0 — [R40-01–R40-20](docs/ROADMAP_0_4_0.md): новый Recents, управление задачами, менеджер задач, Material 3.
- 0.9.0, 1.0.0 — [ROADMAP](ROADMAP.md). RuStore — после основной дорожной карты.

## Dev.215

- [x] Extract three system settings dialogs, immutable performance/cache/category projections, localized profile and sample formatting, bounded language choice, lifecycle guards, seven Android regression methods. CI pending.

- [x] Dev.215 PR #34 8c34ed0: Android CI 49349400116 / Device QA 49349399848 SUCCESS; merged 61f3855.

## Dev.216

- [x] Dev.216: typed widget action menu, pending/damaged state presentation, remove/resize/recover dialogs; lifecycle and lock checks, current record/orientation/provider revalidation, exact pending metadata snapshot, prevent stale add choice from cancelling a newer request. Seven JVM regression methods; no new dependencies. CI pending.

- [x] Dev.216 PR #35 0335ece: Android CI 49353520867 / Device QA 49353520979 SUCCESS; merged 500e413. Main dev.215 CI 49353207411 / QA 49353207397 SUCCESS.

## Dev.217

- [x] Dev.217: extract widget grid and position dialogs, pure orientation-specific draft conversion and bounded preview, planner-owned exact anchor enumeration with one baseline and expected-ID set, reject stale records/viewport/workspace/provider tiles at commit. Eight JVM regression methods; no new dependencies. CI pending. No measured speed claim.

- [x] Dev.217 PR #36 7230bd3: Android CI 49359802204 / Device QA 49359802083 SUCCESS; merged 71982be. Main dev.216 CI 49359489631 / QA 49359489825 SUCCESS.

## Dev.218

- [x] Dev.218: size-local square-cell projection, cached axis line coordinates and sorted visible occupied rectangles, one batched grid-line draw, reusable draft RectF, no per-cell objects in onDraw, retained touch and accessibility validation. Eight JVM geometry regression methods; existing Android touch/accessibility tests retained. No bitmap or new dependency. CI pending. No measured CPU, memory or energy claim.

- [x] Dev.218 PR #37 `7d2864f`: Android CI 49375641395 / Device QA 49375641362 SUCCESS; merge `7f947a0`, main Android CI 49410373102 / Device QA 49410373039 SUCCESS, API26/35.

## Dev.219

- [x] Dev.219: reusable drawing/hit rectangles, allocation-free edge selection with stable tie order, no redundant validation/redraw on unchanged draft, cumulative fractional scrolling, no zero-pixel callbacks, live horizontal origin, cancel on missing/changed grid and clear gesture state, four Android regression methods. No new dependencies; exact-SHA CI pending, no measured performance claim or physical acceptance.

- [x] Dev.219 PR #38 `e2db843`: Android CI 49458277920 / Device QA 49458277975 SUCCESS; merge `c7f6162`, main Android CI 49464320698 / Device QA 49464320714 SUCCESS API26/35.

## Dev.220

- [x] Dev.220: extract shared InlineEditorChrome (typed labels, status, apply enablement, toolbar positioning, margins, cancel/secondary callbacks); share session-local InlineEditorGeometry with reusable origin/clip scratch and unchanged snapshot reuse, reject detached/changed surface, keep all validation, persistence, focus restoration and refresh ownership in HOME. Four Android regression methods; no new dependencies. Exact-SHA CI pending; no measured CPU/RAM or physical acceptance claim.

- [x] Dev.220 PR #39 `f9f7cc7`: Android CI 49475076529 / Device QA 49475076542 SUCCESS; merge `d28ca7c`, main Android CI 49480620419 / Device QA 49480620422 SUCCESS API26/35.

## Dev.221

- [x] Dev.221: replace six independent editor fields with one InlineEditorSession; single active layer, original-root accessibility/focus snapshot, scroll-owner identity, idempotent close with invalidation before detach, guarded cancel/apply/remove confirmation/folder collapse callbacks, teardown on destroy, stale posted scroll guard. HOME retains workspace validation, storage and refresh. Four Android regression methods. No new dependencies, exact-SHA CI pending; no physical acceptance or measured speed claim.

- [x] Dev.221 PR #40 `27af5e9`: Android CI 49488583670 / Device QA 49488583713 SUCCESS; merge `85c683c`, main Android CI 49491689373 / Device QA 49491689319 SUCCESS API26/35.

## Dev.222

- [x] Dev.222: one synchronous occupied-slot and visible-tail projection per anchor enumeration, skip already occupied anchors, reuse candidate tile list and lazily compute baseline panel protection, no persistent workspace cache; direct rectangle membership/reservation loops, one ID set per layout comparison, early grid area limit, retain ordered IDs and full provider/hidden-slot/panel checks. Six JVM regression methods (exhaustive anchor equivalence, fresh state, input immutability, rectangle parity, limits and ID order). No new dependencies; exact-SHA CI pending, no measured speed or physical acceptance claim.

- [x] Dev.222 PR #41 `3cb6845`: Android CI 49502295678 / Device QA 49502295682 SUCCESS; merge `764cdb3`, main Android CI 49506655145 / Device QA 49506655253 SUCCESS API26/35.

## Dev.223

- [x] Dev.223 (owner-reported system gesture strip returning after system wallpaper changes): bounded recovery of unexpectedly detached gesture overlays, wallpaper/HOME lifecycle recovery, read-only reported navigation mode, activity-scoped navigation bar hide/reassert only with full active DP profile and known gestural mode, restore on pause/focus loss/incomplete profile/buttons/multi-window, preserve transient native swipe, RU/EN diagnostics and independent decoration control. Four JVM regressions and disposable emulator real overlay loss / actual API35 insets scenarios. No global setting writes, new permissions or dependencies. Exact-SHA CI pending; HyperOS physical reproduction and global bar behavior remain unverified.
- [ ] Physical acceptance: change static/system/live wallpaper, return HOME, open another app, lock/unlock and pause DP; report whether Android bar or DP handle returns and whether system mode changes. Do not mark OEM fix PASS on emulator evidence alone.

Dev.223 follow-up: initial SHA b569665 Android CI 49512597255 SUCCESS; device QA 49512597250 API26 SUCCESS, API35 FAILURE (152430934298): DesktopBottomRowTest first launch wait at line 115, startup/catalog ready frame logged; NavigationServiceTest passed. Report artifact 16865971232. Missing per-predicate diagnostics prevent identifying the exact failed readiness condition. Correct a concrete viewport race (first post before valid layout/insets; same-size relayout may not emit another callback) with four bounded frame retries and focus-triggered check, log exact readiness predicates on failure without weakening the assertion/deadline. Register platform bar observers only for active full DP navigation and enabled preference; no controller/secure-mode query in normal disabled path; close on destroy. New CI pending; do not claim confirmed root cause or HyperOS fix.

Main dev.223 `b198c997200d08e38580accef2820ff34f807b8b`: Android CI 49525641248 / Device QA 49525641321 SUCCESS, emulator jobs API26 and API35 SUCCESS. PR #42 merged; physical HyperOS acceptance remains open.

## Dev.224

- [x] Dev.224: isolate LocalSearchIndex, unify prepared index and its keys in one snapshot, preserve identity/equality fast paths, adopt equal replacement projection identity, publish only after successful preparation, retain alias/extended invalidation, mode filters and bounded query cache, keep existing memory-pressure thresholds and other cache clearing in HOME. Nine JVM regression methods; no new dependencies. Exact-SHA CI pending; no measured performance or physical acceptance claim.


Main dev.224 `3939107876971301fca62f1453b0c4a4b0f5dec4`: Android CI 49558567537 SUCCESS; Device QA 49558567420 API26 SUCCESS, API35 FAILURE (job 152591678821). DesktopBottomRowTest reports focus=false; catalog, measured viewport, grid layout and child readiness are all true. Exact window owner unknown; no evidence of a search-index regression. PR #43 head c9c7ab1 had both API jobs SUCCESS.

Dev.224 QA follow-up: wait for actual singleTask HOME destruction before relaunch; retain strict real window focus, geometry and drag assertions and original 15-second grid deadline. Reuse existing disposable-emulator-only recovery of specifically identified external Pixel Launcher ANR (not observed in this failure; no general dialog dismissal); record window focus owner if failure persists; restore fixture even on teardown failure. No production code, dependency or workflow changes. Exact-SHA CI pending, root cause of focus loss not yet verified.

Owner-requested next functional block (Dev.225, after green integration): ordinary open-folder translucent background and subtle outline by default, per-folder appearance via empty-cell long press, compact slots preserving order, global content position default bottom 50% with alternatives; keep desktop folder-widget panels unaffected. Persist settings with backup compatibility and regression tests. Stop broad decomposition; extract modules only for concrete feature, defect or demonstrated resource improvement.


## План 0.4.0 — системные жесты и окна

- [ ] R40-21–26: исследовать и реализовать системный HOME-свайп, настоящий PiP, плавающие окна MIUI/HyperOS и разделение экрана в пределах подтверждённых возможностей Android. См. [подробное ТЗ](docs/ROADMAP_0_4_0.md#4a-системный-жест-home-pip-и-многооконность-добавлено-владельцем-15-декабря-2026). Настройка открытых папок реализована в dev.225.


Main dev.224 `c2490d0af4325d0a9be47a6d1694e6858a4bf7b0`: Android CI 49578001497 / Device QA 49578001481 SUCCESS (API26/35), PR #44 integrated. Prior focus failure did not recur; exact external focus owner remains unverified.

Dev.225: opened-folder style with backward-compatible workspace field, default translucent fill/subtle outline, RGB/opacity/outline/reset dialog via empty long press, compact active-orientation visible children in stable slot order reserving unavailable profile slots, global bottom/center/top half/full position with cramped-window fallback, backup compatibility, lock/stale folder checks, RU/EN, unchanged desktop folder-panel rendering. Seven JVM and three Android test methods; exact-SHA CI pending. No new dependencies, no physical acceptance claim. Integrate approved 0.4.0 documentation branch without separate build.


Dev.225 PR #45 head `0db59f23e095acaad6efddf639676ad549ff052d`: Android CI 49587875151 / Device QA 49587875258 SUCCESS. Merge `cfe3c653b58b290c992f802f5862d9217d76ca98`: Android CI 49596298109 / Device QA 49596297932 SUCCESS API26/35. Physical acceptance pending.

0.1.7 preparation / Dev.225 stabilization: compare already built exact debug APKs from stable 0.1.6 (214) and main dev.225 on a single API35 emulator with ABBA order, six cold samples per version, pinned successful CI runs, artifact and APK digests, installed APK verification, raw readiness/PSS and percentage deltas. Three host regressions for input integrity and delta validation; three JVM regressions for hidden-profile slots, idempotency and landscape compaction; two Android regressions for malformed style and portable position validation before settings mutation. Reject invalid folder position in direct backup application. Exact-SHA checks and paired run pending. Do not equate emulator performance to physical energy, graphics or user acceptance. No dependencies, no release authorization or publish marker. Version remains dev.225 until signed candidate is separately prepared.


15 Dec 2026: PR #46 integrated at `2b58ccd1072b5fbc6c9b9b7c7581d97f827b0188`; Android CI 49607876022 and Device QA 49607876031 API26/35 SUCCESS. Paired run 49601975070, raw artifact 16911076030: 214→225 readiness 501→639.5 ms (+27.64%), host wall 895.43→1447.81 ms (+61.69%), PSS 96788.5→107825 KiB (+11.40%). Catalog 370.5→435.5 ms, storage 30.5→51.5 ms, render 30→45.5 ms. Six samples each; no causal attribution or physical claim. Hold 0.1.7. Next experiment pins existing dev.221 midpoint APK (CI 49491689373, artifact 16857025013, 56015652 bytes, SHA256 d964473079b72f1158b73086d847c5919c24a2deb351cae9cc4ce3749b37c644) against 214 on same host, reports per-block medians to expose drift, adds regression test. No production changes or new dependencies. Exact-SHA and midpoint results pending; next isolate narrower range based on observations.

15 Dec 2026 — PR #47 `adb19e551df1dc626a63ea4eef7d3261a03dea23`: Android CI 49616952323, Device QA 49616952389 (API26/35), paired comparison 49616952346 SUCCESS; merge `e75305209efbb505eaac23d12f243e515e4bc82f`, main Android CI 49625831984 SUCCESS. Main Device QA NOT RUN: push path allowlist omitted both paired benchmark scripts changed in the PR; not a device failure. Align PR and main push paths (including all existing script coverage, release and paired workflow changes), add a stdlib host regression in both workflows. Exact-SHA checks for the correction pending. No APK/dependency/release change; existing cache and emulator matrix retained. Paired 214→221 API35 evidence (artifact 16915443801, six samples each): readiness 649→684 ms (+5.39%), host wall 1224.69→1275.04 ms (+4.11%), PSS 86834.5→88800 KiB (+2.26%), category label 97.5→222 ms, category projection 104→226 ms. ABBA block readiness A893/B760/B551/A475 ms shows substantial drift; no causal claim. After gate recovery, compare pinned 221→225 on the same host and inspect label path; do not introduce speculative persistent caches or parallelism. Hold 0.1.7; physical acceptance NOT RUN.

PR #48 initial `35ec0cb`: Android CI 49641474896 and Device QA 49641474846 FAIL before Android build/instrumentation, in new host regression. Root cause: splitting at the permissions header removed the newline after the final push path; the regex silently dropped scripts/** from push. Parse complete event blocks with splitlines and full-match each path, retain equality/required coverage/duplicate checks, add final-line and unsupported-syntax regressions. No workflow coverage reduction. New exact-SHA checks pending.

16 Dec 2026: PR #48 integrated at `c8b9fb22a9fa58668d92a343909b1d6d6589fdb3`; main Android CI 49694171937 and Device QA 49694171947 (API26/35 jobs) SUCCESS. Next paired experiment uses existing dev.221 and dev.225 debug APKs (runs 49491689373/49596298109, artifacts 16857025013/16907893176, both unexpired); exact APK sizes 56015652/56046816, difference +31164 bytes. Preserve ABBA, installed digest and disposable guard; add phase deltas only for complete six-sample groups, null percentage for zero baseline, two host regression methods. No production changes, no new dependencies, no historical APK rebuild in paired workflow. Results pending; hold 0.1.7 and physical acceptance NOT RUN.

## 18 Dec 2026 — controlled startup repeat (dev.225, no release)

- [x] PR #49 `ef0ccfc`: Android CI 49736319777 / Device QA 49736319732 / paired run 49736319805 SUCCESS; merged `23b4ff9ecae5918a66f2aa2a554aaa768025ab62`, main CI 49745218092 / QA 49745218101 (API26/35) SUCCESS. No open PR, all 51 non-main branches 0 ahead at inspection.
- [x] Record actual dev.221→225 paired result in [PERFORMANCE_DEV221_225](docs/PERFORMANCE_DEV221_225.md): ready 726→780 ms (+7.44%), PSS 82075.5→93376.5 KiB (+13.77%), host wall 1534.90→1377.66 ms (−10.24%); A first/last block ready 1256/466 ms, strong drift. Label retrieval 102.5→91 ms; no evidence here of a label-specific slowdown.
- [x] Extend same-emulator experiment: exact historical inputs, ABBA+BAAB, 12 cold samples per version, per-cycle six-sample metrics and phase completeness, pooled twelve-sample results, block indexes/order/schema 2, descriptive directional agreement, API35 guard, retain raw and partial evidence, cleanup and original APK/QA protections. 27 host tests passed locally (11 new).
- [x] Verify new exact-SHA Android CI, Device QA API26/35 and actual eight-block paired run; record artifact and per-cycle/pooled evidence. No APK/dependency/version change, no release marker.
- [x] Decide next diagnostic/optimization from observed order-specific outcomes (repeat on independent host or narrow to dev.223 midpoint if warranted). Hold 0.1.7; physical QA open; do not start 0.4.0.

18 Dec 2026 — PR #50 `d33e94a`: paired run 50162304253 SUCCESS, actual artifact 17167265159; pooled ready 368.5→372.5 ms (+1.09%), host wall 603.135→601.954 ms (−0.20%), PSS 82128→79803 KiB (−2.83%); PSS −3513/+4035 KiB in ABBA/BAAB; previous increase not reproduced. [Full evidence](docs/PERFORMANCE_DEV221_225.md). Android CI 50162304259 and Device QA 50162304106 both API jobs FAILED at generateCategories due to IzzyOnDroid connection refusal and mandatory coverage rejection (not an Android product-test failure); fixture failure lines are expected negative host-test cases, not the terminal error.

- [x] Add official Izzy index mirror, pinned signed JSON entry validation (JDK only for FOSS build), rejection of duplicate/unsigned/tampered/wrong-key index, compressed/decompressed size guards, unique classified minimum before atomic cache publication, validated cache first, preserve invalid old input until valid replacement, fail closed when no authentic input, exact selected URL/SHA/signer/rejection report, independent APK provenance and FOSS minima, exact weekly CI cache shared by Android/QA/release builds, symmetric trigger-path coverage. Preserve Google Play/F-Droid/Izzy mandatory gates and all licenses. 12 new host/JDK fixture tests.
- [x] Verify follow-up `8238809`: paired 50165833339 SUCCESS (artifact 17166614857; ready +18.62%, wall +9.18%, PSS +2.04%, 12+12); Android CI 50165833235 and Device QA 50165833122 both APIs FAIL at generateCategories. Primary connection refused; v1 mirror JAR had no valid signer under JDK security policy. [Evidence](docs/PERFORMANCE_DEV221_225.md).
- [x] Replace Izzy v1 with pinned modern signed v2 entry; validate exact index path, signed SHA-256/size/count/timestamp; reject duplicate JSON keys, insufficient classified IDs and mismatched pairs; only retain category facts and repository identity; atomic validated snapshot bundle, bounded rollover refresh, verified cache first, no legacy cache reuse, strict paired provenance in SQLite/APK/report. Required count/license gates unchanged. 24 Izzy + 13 category + 7 trigger + 27 paired host tests PASS; cache action shell verified.
- [x] PR #50 integrated at a4e2b186ca3a1d0dc2fdb7b3200e4e59cde5e259. Head 0497bc7 passed Android CI 50593509690, Device QA 50593509680 (26/35), paired 50593509704. Primary Izzy v2 supplied 1,375 classified IDs. Mirror failover covered offline.
- [x] Prepare balanced 214→225 comparison, verify both historical run and archive identities, report adjacent block differences and order sensitivity alongside raw samples and existing pooled medians. Local 32 paired and 7 trigger tests passed.
- [x] Check main 50597223351 / 50597223370 and new PR CI, both emulator jobs and actual paired artifact. Compare order-specific deltas and phase coverage against 49601975070 before selecting any optimization. Keep 0.1.7 held and 0.4.0 deferred. Physical acceptance pending.
