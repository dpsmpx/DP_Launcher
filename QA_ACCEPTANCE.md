# Матрица приёмки DP Launcher

Дата обновления: 13 декабря 2026. Последний опубликованный стабильный APK — 0.1.5 (125); рабочий кандидат — 0.3.0-dev.184 (CI ожидается); dev.183 Android CI и Device QA SUCCESS. Исторические результаты относятся только к своим SHA. Не переносить PASS между APK.

## Подтверждённые результаты dev.58

- Исходники e99e67b: [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48282558772), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48282558797) — SUCCESS на API26/35.
- [Подпись и production upgrade](https://github.com/dpsmpx/DP_Launcher/actions/runs/48283989366): 0.1.0, 0.1.1, dev.56, dev.57 → dev.58 на обеих API, 8/8. Реальная замена APK, сертификаты и готовность HOME.
- [Публикация](https://github.com/dpsmpx/DP_Launcher/actions/runs/48285543998) — SUCCESS, [dev.58](https://github.com/dpsmpx/DP_Launcher/releases/tag/v0.1.2-dev.58).
- Владелец: ручная установка успешна, папки быстрее, видео без мигания, видео+DPW нормально. Встроенное обновление не удалось; причина не подтверждена. Не считать проверенными прочие сценарии.

## Gate стабильной 0.1.2

| Область | Критерий | Статус нового кандидата |
|---|---|---|
| JVM/lint/build | Все тесты и сборки | Ожидается |
| Android QA | API26/35, включая жесты, крупные папки, crash/backup/reboot/Doze/debug upgrade | Ожидается |
| Обновления | Offline regression: неполный scan, каналы, конфликт code, ошибки и отмена | Ожидается |
| Поисковики | Пять HTTPS-шаблонов, UTF-8, ограничение запроса, default Google, прямые URL, сохранение выбора | Ожидается |
| Production signing | Тот же ключ, точные SHA-256, APK identity | Ожидается |
| Production update | 0.1.0, 0.1.1, dev.56/57/58 → 0.1.2, API26/35 (10 путей) | Ожидается |
| Публикация | Повторная сверка доказательств, stable latest, без перезаписи тегов | Ожидается |

## Остаточная приёмка по ТЗ

| Требования | Состояние / остаток |
|---|---|
| U01–U05, U10, U19, U40–U42 | Реализованы; реальные каталоги, OEM/IME/TalkBack |
| U06/U08 | Реализованы, dev.58 production прошёл; встроенный сетевой check и installer UI требуют проверки |
| U12–U18, U20–U24, U26–U29, U33–U38 | Реализованы; физические жесты, профили, блокировка, ориентации |
| U25/U30 | Реализованы; реальные SAF grant/revoke, естественный Doze, перенос и сбой питания |
| U07/U16/U31 | Реализованы; сторонние providers, медиакодеки, батарея, поворот |
| Позднее расширение поиска | dev.144: опциональная нативная выдача SearXNG; CI и живой сервер ещё требуют проверки; внешние провайдеры сохранены |

Физические сценарии P01–P23: [PHYSICAL_QA](docs/PHYSICAL_QA.md). Не считать пустые проверки PASS. Исторические результаты: [матрица до dev.58](docs/history/QA_THROUGH_DEV58.md), [ранний архив QA](docs/history/QA_LEDGER.md).

## 0.1.3 (60) — новый gate

0.1.2 опубликован; Android CI 48291297089 и Device QA 48291297079 SUCCESS. Новый BottomGesture тестирует диагональ, удержание без движения, независимые зоны/пороги, карусель/подтверждение/отмену и некорректный ввод. Device QA должен подтвердить реальное действие Home/Recents и визуальный переход при неподвижном пальце без действия до UP. Production baseline latest stable 0.1.2, 0.1.1 и dev.56/57/58 на API26/35 (10 путей). Результаты нового кандидата ожидаются; физическая карусель/HyperOS не проверены.

## 0.1.4 (61)

0.1.3 опубликован: Android CI 48470005248, Device QA 48470005224 SUCCESS. Новый Android regression: старые narrow width prefs, фактическое full-width окно, скрытие полоски без пересоздания/изменения координат, Home с 4% и 96% ширины, Recents с 96%, подсказки при скрытой полоске до отпускания. Результаты кандидата ожидаются. Android system insets и физический HyperOS отдельно.

## 0.1.5-dev.62

0.1.4 опубликован, обе проверки API26/35 прошли (48473393871/48473393888). Новые тесты: подтверждение на разных высотах после диагонального выбора, смена направления, непрерывная дробная позиция, ограничение числа карточек, отсутствие мёртвого хода и фиксация выбора при вертикальном движении. Android rendering probe проверяет полупрозрачность, изменение пикселей между индексами, идентификатор отрисованной карточки и отказ авторизовать непоказанное приложение. CI PR ожидается, физический FPS/HyperOS и end-to-end карусель не проверены.

## 0.1.5-dev.63 — Back

Dev.62: Android CI 48477314172 и Device QA 48477314167 SUCCESS. Новый SHA: ожидаются проверки. JVM: оба края, вертикальное движение до/после порога, первый квалифицирующий UP, гистерезис, повторное взведение, отмена. Device QA: реальные свайпы после закрытия IME, уход вверх/вниз и возврат к каждому краю, подсказка сохраняется до отмены, foreground не меняется при отмене, принятый Back закрывает probe. Физическая приёмка отдельно.

## 0.1.5-dev.64

Dev.63 CI/Device QA SUCCESS (48480215146/48480215200). Новые проверки: default DP, fallback, простой режим без удержания, независимые края, отсутствие окон отключённых краёв, реальный Recents по короткому свайпу, скрытие/восстановление папки через поисковое меню, сохранение исключений и отсутствие номера телефона в ключе. Результаты нового SHA ожидаются; физическая приёмка отдельно.

## 0.1.5-dev.65

Dev.64 Android CI SUCCESS (48482063434); Device QA 48482063448 на момент начала разработки выполняется. Новый JVM suite: распознавание известных префиксов и сохранение URL, все шесть порядков, ожидание контактов и политика отказов. Android: ввод apps/ и FOLDERS/ в существующем сценарии поиска папки, очистка префикса, сохранение режима, восстановление query, backup roundtrip/отказ неверного значения. CI нового SHA ещё не подтверждён.

## 0.1.5-dev.66

Предыдущий dev.65 Android CI 48483077739 и Device QA 48483077757 SUCCESS, dev.64 также зелёный. Новый пакет: JVM тест разделительных пробелов; Android тесты Undo через реальную кнопку, очистки и повторного ввода, большого шрифта, фильтрации и пакетного восстановления исключений. Полный CI нового SHA ещё не подтверждён; проверка физического устройства остаётся открытой.

## 0.1.5-dev.67 — нажатия под жестовыми зонами

Предыдущий dev.66 CI/Device QA SUCCESS (48484923982/48484923976). JVM: короткое касание, slop, выход и возврат, длительное касание, отмена, неверные координаты/время. Device QA: реальная кнопка под каждой из трёх зон, ровно одно нажатие, отсутствие глобального действия, отсутствие передачи отменённого свайпа/долгого нажатия, возврат к штатным жестам. Тесты внесены, результаты нового SHA ожидаются. Не считать тест эмулятора гарантией HyperOS или защищённых приложений.

## 0.1.5-dev.68

Dev.67 CI SUCCESS (48487737764), Device QA FAILURE (48487737684). Исправлена проверка capability; передача короткого касания дополнительно ожидает применения оконных флагов, добавлена диагностика без координат. Новый suite: фильтр диапазона changelog, EN/RU, некорректная и отсутствующая история, ссылки только на валидный тег, locale на API26 и контроль полноты ресурсов, фиктивная генерация метаданных (не подписывает APK). Ручная смена языка Android 13+, реальные сетевые обновления, защищённые приложения и HyperOS требуют физической приёмки. Новые проверки ожидаются.

## 0.1.5-dev.69

Dev.68 Android CI 48489382595 и Device QA 48489382604 SUCCESS. Новый suite: история в asset APK, исключение будущих записей, отказ неверной версии, наблюдаемая база при первом запуске/обновлении/повторе/откате, граница усечения, локализованные ресурсы в конфигурациях RU/EN, проверка форматов и точного versionName/code, генерация release body. CI нового SHA ещё не подтверждён; нативная смена языка через системные настройки и реальные сетевые обновления требуют физической приёмки.

## 0.1.5-dev.70

Dev.69 CI SUCCESS, Device QA API26 SUCCESS / API35 FAILURE (48492905549); известный внешний ANR Pixel Launcher перехватил фокус. Для popup причинность не подтверждена. Тесты не ослабляют assertions по выбору режима/Hide/Undo/Enter или фокусу, а используют UiAutomation interactive windows и одно восстановление строго известного системного диалога на disposable emulator; журналируют recovery. JVM тест диапазонов и списка сбрасываемых ключей. Новый CI ещё не подтверждён. Физическая приёмка открыта.

## 0.1.5-dev.71

Dev.70 Android CI 48495610070 и Device QA 48495610107 SUCCESS. Новые JVM проверки одиночного/перекрёстного потока, завершения в разном порядке, мультитача, повторного DOWN, reset/устаревшего окна и всех сочетаний профилей. Инструментальные тесты прежних реальных жестов сохранены. Новые проверки ещё не завершены; реальный мультитач на физическом устройстве требует ручной приёмки.

## 0.1.5-dev.72

Dev.71 Android CI 48497285633 и Device QA 48497285641 SUCCESS. Новые JVM проверки порядка временных меток, дубликатов, диапазона, совпадений, геометрии и отрисовки; Android bitmap проверяет короткое горизонтальное окно и сброс показанного пакета при замене списка. Старые device-тесты сохранены. Физические замеры нагрузки, отзыв Usage access во время жеста и полный end-to-end карусели ещё требуют приёмки. CI нового SHA ожидается.

## 0.1.5-dev.73

Dev.72 Android CI 48500632330 и Device QA 48500632728 SUCCESS. JVM: все 64 комбинации входных признаков модели доступности, переходы исследование/блокировка/восстановление/пауза. Device QA: реальные оверлеи и статусы при подключении, активности, отсутствии зон и выключении экрана. Новый CI ожидается. Эти тесты не заменяют реальный TalkBack: включить сенсорное исследование во время работы DP, проверить снятие трёх зон и отсутствие передачи, отключить исследование и проверить восстановление; повторить с выключенным переключателем и заблокированным экраном.

## 0.1.5-dev.74

Dev.73 Android CI 48502401679 и Device QA 48502401637 SUCCESS. Новые JVM тесты неполного сканирования, слияния кеша, временной недоступности, 16 комбинаций допуска запуска и счётчиков профилей. Device QA проверяет личный профиль через реальный LauncherApps, совпадение идентичности и доступность компонента. Не создаёт рабочий профиль и не меняет политики администратора. Физическая проверка managed profile: тихий режим, блокировка, снятие ограничения, отключение opt-in, разные экземпляры одного пакета, восстановление позиций. Новый CI ожидается.

## 0.1.5-dev.75

Dev.74 Android CI 48504267173 FAILURE (ошибка компиляции ::start), Device QA 48504266753 FAILURE. Исправление и пакет виджетов: JVM тесты поиска EN/RU, нескольких токенов, исходных индексов, несовпадения ID; device fixture проверяет существующий и отсутствующий провайдер и уникальность компонентных ключей. Реальный сторонний виджет, внешний bind/configure и компактный picker требуют ручной проверки. Новый CI ожидается.

## 0.1.5-dev.76

Dev.75 Android CI 48505237465 и Device QA 48505237462 SUCCESS. JVM: принадлежность ID и недоступность хоста/провайдера, некорректная геометрия, преобразование dp, повторная отправка при ошибке и дедупликация успешной отправки. Device QA: реальная привязка QA провайдера, состояние READY и положительные системные размеры; API31+ дополнительно проверяет OPTION_APPWIDGET_SIZES. Не доказывает совместимость всех сторонних RemoteViews и responsive вариантов. Новый CI ожидается.

## 0.1.5-dev.78

Dev.77 Android CI 48514531726 и Device QA 48514532246 SUCCESS. JVM: все 16384 выделенных requestCode, отсутствие пересечений и переполнения. Android: сохранение пары при повторном открытии state, отказ прежнему этапу и прежней попытке даже при одинаковом widget ID, legacy pending, повреждение метаданных и исчерпание диапазона. Это не end-to-end проверка сторонней configure activity. Новый CI ожидается.

## 0.1.5-dev.79

Dev.78 Android CI 48517021222 и Device QA 48517021628 SUCCESS. JVM: все комбинации screen signal / interactive / unlocked / display ON, все комбинации допуска наблюдения, пробуждение до разблокировки. Device QA: прежние IME/rotation/Back/lock tests сохранены; дополнительно проверяется сохранение разрешённой навигации и отсутствие replay после сна, второй цикл сна с явной паузой, отсутствие автоматического включения и явное восстановление. Не изменять реальные credentials. Новый CI ожидается.

## 0.1.5-dev.80

Dev.79 Android CI SUCCESS; Device QA ещё выполняется при подготовке. JVM: равенство эталонной выдаче для 50/200/500/2000 записей, всех режимов и extended flags, нормализованные ключи, отрицательные результаты, LRU, лимиты ссылок/длины, отказ кешировать произвольные фильтры, неизменность результатов и независимость снимков. Синтетический benchmark сообщает cold и warm p95 без host-dependent порога. Не считать его измерением физического каталога или энергопотребления. Новый CI ожидается.

## 0.1.5-dev.81

Dev.79 и dev.80 CI/Device QA SUCCESS. JVM: delta добавления/удаления/смены primary, независимость профилей с одинаковым package, неизменность и слияние 50/200/500/2000 записей. Android: реальное повторное перечисление личного каталога и сравнение delta с прямым вычислением. Новая диагностика кеша не является замером скорости, PSS или батареи. Новый CI ожидается.

## 0.1.5-dev.82

Dev.81 CI/Device QA SUCCESS. JVM: 50/200/500/2000 записей, rename/add-two, неизменность позиций обеих ориентаций, история удалений, алфавитный порядок новых элементов, атомарный отказ при конфликте ID, проверка raw preference и invalidation, максимум перекрывающихся счётчиков usage. Логи DP_RECONCILE_SCALE без host-dependent threshold; UI диагностика reconcile и no-op. Новый CI ожидается. Реальные cold/warm и батарея отдельно.

## Интеграционная проверка dev.91

Android CI 48589497222 SUCCESS: Python generator/folder-symbol tests, bilingual resources, JVM tests, lint, debug APK и AndroidTest APK, проверка ZIP/DEFLATE и целостности каталога. Device QA 48589497196 SUCCESS на API26/35; предыдущий popup FAIL dev.90 не воспроизвёлся. PR #2: пять исходных регрессий ReleaseDiscoveryTest сохранены дословно, добавлена проверка двуязычной истории. PR #4/#5/#6 входят в историю кандидата. Для нового merge SHA требуется повторить полный набор; подпись и production upgrade не заявлены. Физическая приёмка открыта.

Исторические данные PR #2 (41e5b4d): согласно исходной записи ветки, dev.57 79e4406 прошёл Android CI 48254455531, Device QA 48254455333, signed 48255590746; 110 reported tests per API, шесть production upgrade путей с 0.1.0/0.1.1/dev.56 на API26/35. Артефакт 16259973887 относится к историческому кандидату, не к dev.91.

## dev.92
Предыдущий интеграционный CI зелёный. Новые проверки: unknown не вставляется даже при пересечении источников, archive fills gaps, rollback счётчиков, нулевой unknown в распакованной SQLite, режим folders/ отсутствует и старый режим fallback full/, папки исключены даже из raw matcher и archive-visible projection, одинаковые имена папки/ярлыка, реальный popup/исключение/undo/recreation/IME GO (внешний intent перехвачен тестом), 2000 ярлыков в реальной сетке и виртуализированной выдаче, RU/EN. Новый результат не подтверждён.

## dev.93
Dev.92 Android CI и Device QA зелёные. Новые проверки: LRU hit/miss/eviction/clear и exception retry, восстановление невалидного файла идентичного размера, повторное открытие без распаковки, сохранение предыдущего файла при неверном SHA и постороннего файла, отсутствие временных остатков, проверка фактического APK (SHA, DEFLATE, version, classified count, metadata, FK). Физические замеры cold/warm и энергопотребление отдельно. Новый результат не подтверждён.

## dev.94
Dev.93 CI/Device QA SUCCESS. Новые тесты: потоковый headerless неизвестный первый ряд, missing/multiple archive CSV, атомарный rollback при недостаточной полноте partition, duplicate input, stable same-source priority, bounded normalization cache и schema unknown CHECK, duplicate TSV columns. APK контроль dev.93 сохранён, добавлена проверка per-part metadata и итоговой атрибуции. Новый CI не подтверждён. Синтетическая/сборочная оптимизация не является физическим benchmark.

## dev.95
Dev.94 Android CI 48619297105 / Device QA 48619297178 SUCCESS (API26/35). Новые Android регрессии: 262 уникальных ключа и повторяющиеся ID, три cold batch SQL-запроса, zero warm queries, сравнение с одиночным поиском, точный case, empty result, cache failure/retry, eviction, generation invalidation, reject duplicate/oversize batch. Существующие проверки извлечения/целостности сохранены. Измерения времени и числа запросов на реальных устройствах остаются открытыми.

## dev.96
Dev.95 Android CI 48621644650 / Device QA 48621644692 SUCCESS. New JVM regressions: 2000 leaves at MAX_DEPTH with reverse ancestor ordering; over-depth, cycle, missing parent, non-folder parent rejection without replacing snapshot; duplicate slot rejection in both orientations; archive sentinel unchanged; lazy geometry reservation invocation on additions only, preserved orientation allocation. Existing validation and category regroup tests retained. New CI pending.

## dev.97
Dev.96 CI/Device QA SUCCESS. New one-level policy supersedes earlier nested-folder acceptance. Test direct create/move/merge/place/cross-parent SWAP rejection, root rearrangement, folder deletion, flat compact rows, profile visibility, archived content, both orientation slots, valid legacy graph migration (2000 leaves), malformed/cycle/over-depth refusal and atomic persistence/idempotence. Existing archived descendants must remain hidden; obsolete quickDescendants setting ignored. Physical UI and old backup migration on devices remain to be checked by CI/manual acceptance.

## dev.97 — повторный CI
bbc8eac: Android CI 48637805416 FAILURE (SearchModeTest.kt:71, 1 из 286); Device QA 48637805448 SUCCESS. Flat fixture заменяет запрещённую вложенную папку прямым archive entry; отдельная legacy fixture проверяет строгий отказ обычного restore, migration, FULL/APPS/WEB/SHORTCUTS/CONTACTS, профильную видимость и повторное скрытие. Новые reinstall regressions: коллизия только одной ориентации, мигрировавшая removal history, заполненный архив (rollback), отключённое восстановление, сброс legacy metadata. Критерии не ослаблены; результаты нового CI не подтверждены.

## dev.98 — экономия производных коллекций
Dev.97 Android CI 48643257549 / Device QA 48643257526 SUCCESS. JVM tests: immutable scroll snapshots, unchanged search and other folder projections, invalid/no-op anchor rejection, LRU weight eviction and full oversized results, memory-pressure release without data loss, raw profile visibility, root-only showNew invalidation, first-open marker and targeted refresh. Новые CI/физические результаты не подтверждены.

## dev.99 — invalidation and lazy capacity
Dev.98 Android CI 48648316761 / Device QA 48648316657 SUCCESS. JVM tests: bounded scoped invalidation, event merging/retry, personal/secondary isolation, selected and individual pack dependencies (including missing packs), full reset fallback, lazy capacity on existing/new categories, locked layout and root reinstall. No new performance or CI results yet.

## dev.100 — bounded storage and batched scroll
Dev.99 Android CI 48651709998 / Device QA 48651710066 SUCCESS. New tests: exact private file read, recovery, limits, fragmented streams, corruption and EOF checks, manifest identity and retry/bounds, folder anchor batch persistence once, no-op/invalid anchors, rollback and independent orientations. CI and physical performance measurements pending.

## dev.101 — search ranking and preference snapshots
Dev.100 Android CI 48655362610 / Device QA 48655363096 SUCCESS. New tests: stable bounded ranking vs full sort at 50/200/500/2000 entries, limits/duplicates/Unicode, lazy exclusion keys and immutable snapshot, external preference edits, no-op exclusions and corrupt values. New CI pending; no device performance claim.

## dev.102 — wallpaper text layout reuse
Dev.101 checks still running at iteration start. New Android tests: identical pixels on repeated frames, changed data/size/locale, mutable inputs, private data excluded from cache and absent data clears pixels. JVM bounded config identity. New CI pending; no battery or FPS claim.

## dev.103 — Matrix and video graphics work
Dev.102 Android CI 48662527754 / Device QA 48662527747 SUCCESS. New regressions: exact formula and arrays across consecutive/reversed/large ticks, intensity changes and max 4096 cells; per-update write counts; exhaustive previous video lifecycle policy parity; crop reset and identical-geometry no-op. No measured physical performance gain yet; new CI pending.

## dev.104 — hit bounds and gesture work
Dev.103 Android CI 48721105821 / Device QA 48721105834 SUCCESS. New Android regressions compare single-pass bounds with original geometry under nested clipping, scroll, translation, visibility, invalid/zero-size views and reused scratch. Existing home gesture, widget and folder tests retained. New CI pending; no physical latency claim.

## dev.105 — bottom gesture intent independent of carousel
Dev.104 Android CI SUCCESS, Device QA initially running. Tests cover large sideways displacement, short lateral preview, stationary timer, both directions, near/far heights, upward reversal, downward-only confirmation, disabled carousel, separate zones and cancellation. Existing accessibility service and presented-card checks retained. Physical QA pending.

## dev.106 — desktop allocation reductions
Dev.105 Android CI 48724592660 / Device QA 48724592668 SUCCESS. New regressions: dock parity on 500 entries, capacity/duplicates/archive, badge label reuse, widget records cache/external edits/corrupt and legacy values, folder highlight drawable reuse and recovery. No physical RAM or frame measurements. New CI pending.

## dev.107 — background sampling and early gates
Dev.106 Android CI 48727056241 / Device QA 48727056258 SUCCESS. New tests: public sample TTL, failed read retry/clear/clock reversal, source group partition, immediate clock/battery consent removal, typed dirty token. Existing navigation, backup and wallpaper integration checks retained. Physical battery measurements pending.

## dev.108 — notification projection and catalog guard
Dev.107 Android CI 48730614146 / Device QA 48730614174 SUCCESS. New tests: notification projection parity and consent isolation, safeText previous formula parity and surrogate boundaries, asymmetric root reservation fallback. Existing tests retained. New CI pending.

## dev.109 — graphics resource lifecycle
Dev.108 Android CI 48742312216 / Device QA 48742312138 SUCCESS. New renderer test checks release, mode switches, zero intensity, solid and pixel-identical deterministic rebuilding. Existing widget reuse/host tests retained; additional detached pool regression. No physical RAM claim. New CI pending.

## dev.110 — measured emulator baseline
Dev.109 code 7f85564: CI 48747281133 SUCCESS, QA 48747281135 API35 FAIL (post-QS/wake Back probe not destroyed); API26 SUCCESS. Docs-only descendant 5ede673 reran CI 48751196455 and QA 48751196432 SUCCESS on both APIs. Failure not reproduced; root cause remains unconfirmed. Keep destruction assertion and add focus/IME/geometry precondition, accepted BACK and diagnostics of touch ownership, generation and probe state.
See docs/benchmarks/DEV109_EMULATOR.md for actual log evidence. New benchmark fields and lifecycle tests pending CI. No physical SLA or power claim.

## dev.111 — cold metadata phases
Dev.110 CI and both device APIs success. New tests: digest all byte values, locale/canonical group reuse and fallback, extraction flag on repair/reopen, parser rejects incomplete diagnostics. See docs/benchmarks/DEV110_EMULATOR.md for measured previous version. New CI pending.

## dev.112 — extraction I/O safety and observability
Dev.111 CI and both device APIs success. New exact copy tests cover partial reads, boundary/overlength, wrong SHA-256, zero progress, interruption, output failure; device fixture checks orphan cleanup, unrelated files and extraction-only phase values. New parser regression. Previous actual measurements: docs/benchmarks/DEV111_EMULATOR.md. CI pending.

## dev.113 — I/O tuning evidence
Dev.112 CI and both device APIs success. New exact buffer bounds/read counts, space and interruption tests; disposable real-asset trials and strict parser; production buffer unchanged pending results. Prior logs: docs/benchmarks/DEV112_EMULATOR.md. Physical power, OEM, and valid API35 frames remain unverified. New CI pending.

## dev.114 — I/O decision and input history
Dev.113 both device APIs and Android CI success. Buffer measurements: docs/benchmarks/DEV113_EMULATOR.md. Keep 128 KiB; repeat full I/O trials only on explicit workflow dispatch. Mandatory data checks unchanged. New tests cover ordered batched coordinates, stationary hold reset, reversal and real diagonal Home/Recents. Previously drawn-card safety remains; no physical validation or stage completion asserted. New CI pending.

## dev.115 — QA orchestration regression and frame evidence
Dev.114 Android CI success; both device instrumentation tasks BUILD SUCCESSFUL, then workflow shell syntax failure (`expecting fi`), remaining checks not executed. dev.115 invokes one complete external shell script; mandatory upgrade, restore, backup and doze steps preserved. Stub regression and FrameMetrics diagnostics pending CI. No fabricated zero-frame result or physical SLA. New CI pending.

## dev.116 — search parity and frame baseline
Dev.115 full CI and Device QA SUCCESS. Actual separate window metrics available for API26/35; API35 gfxinfo flagged five rows, no unflagged data. New search Unicode/overlap/reference tests and immutable exclusion snapshot tests. See docs/benchmarks/DEV115_EMULATOR.md. New CI pending; physical acceptance remains open.

## dev.117 — separate UI frame phases
Dev.116 both CI success. See docs/benchmarks/DEV116_EMULATOR.md. Seven frame phases, separate UI dispatches and coverage parser regression. Mandatory assertions unchanged; frame sample counts descriptive only. Pending new CI; actual LauncherApps catalog refresh and physical QA remain open.

## dev.118 — search result projection
Dev.117 full CI success. Six of seven frame phases observed on each API; no cache-refresh callback is not zero latency. Prior evidence docs/benchmarks/DEV117_EMULATOR.md. New projection contract tests: complete virtual list, bounds, structural equality/hash, anchors and source order across group splits. Drawable permission and invalidation preserved. New CI pending.

## dev.119 — anchor regression
Dev.118 API35 failed exact end-row retention after cache refresh; API26 and JVM CI passed. Preserve original assertion and add no-op refresh anchor retention and diagnostics. Pending CI; no claim of confirmed fix or physical performance.

## 0.1.5-dev.120 — синтетическая матрица сетки папок 50/200/500/2000

Dev.120 commit d53b9af: Android CI 48796862917 SUCCESS; Device QA 48796863113 SUCCESS на API26 и API35. Все четыре synthetic WEB folder sizes прошли проверку adapter coverage, bounded attached views и последней привязанной реальной записи. Фактические synchronous request timings, PSS и Window FrameMetrics: docs/benchmarks/DEV120_EMULATOR.md. PSS process-wide/cumulative: четыре папки (2 750 entries) сосуществуют; это не изолированная per-size память. Request timings не являются presentation latency; малые Window FrameMetrics samples не дают физического jank SLA. Реальный APK catalog и физические устройства не проверены.

## 0.1.5-dev.121 — фактический личный LauncherApps catalog

Device QA добавляет прямое системное перечисление LauncherApps и сравнение с ProfileCatalog: пакеты, launchable activities, прямой query, первый/повторный scan, PSS, состояние и authoritative scope. Без искусственной подмены package manager и без host-dependent performance thresholds. Parser/report должны сохранять полные числовые поля и явно отделять реальный эмуляторный каталог от синтетических папок. CI и Device QA нового SHA ожидаются; физическая/OEM приёмка остаётся отдельной.

## 0.1.5-dev.122 — смена реального компонента

Dev.121 Device QA на API26/35 и Android CI SUCCESS. Измерения: docs/benchmarks/DEV121_EMULATOR.md. Новая проверка на отдельном disposable APK с двумя launcher aliases: отключение и восстановление основного alias, неизменный package ID, проверка ProfileCatalog и того же comparator, который используют UI/catalog icon invalidation. Измеряемое время включает shell и polling, а не только scan или кадр. APK входит в число видимых пакетов на новом baseline, явно отмечается в отчёте. Установка тестового APK и новый CI ещё не подтверждены. Физические/OEM и реальные большие каталоги остаются открытыми.

## 0.1.5-dev.123 — исправление компонента тестового APK

Dev.122 Android CI SUCCESS; Device QA API26/35 FAILURE: installedFixturePrimaryComponentChangesAndRecovers ожидал Beta, но сканирование продолжало возвращать Alpha и Beta. Причина shell transition не была видна из старого лога; тестовый APK не был помечен testOnly, несмотря на AOSP ограничение shell. В dev.123 проверяем флаг testOnly, фактическое состояние PackageManager до опроса, прямой LauncherApps и полное сканирование, live launchability, неизменность package ID, смену/возврат первичного компонента, exact default-state restoration. Лог фиксирует команду и state, ошибки cleanup не скрывают исходную ошибку. Новый CI ожидается; без физических claim.

## 0.1.5-dev.124 — переходы собственного компонента fixture

dev.123 Android CI SUCCESS, Device QA API35 SUCCESS (реально наблюдаемые disable 71 ms / restore 47 ms), API26 FAILURE (PM state remained 0, stdout empty). Новый тестовый APK меняет только собственный Alpha из receiver, защищённого DUMP, через app-UID API. Проверяем emulator, primary user, testOnly, rejection, ordered result, фактический PM state, прямой LauncherApps и scan, launchability, unchanged package identity и icon comparator, restoration; не ослабляем критерии PASS. Новые device результаты ожидаются; физические 50/200/500/2000 APK не проверены.

## 0.1.5 (125) — gate стабильного выпуска

Проверенный исходный dev.124 `1a4f7dc`: [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48812248269) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48812248108) SUCCESS на API26/35. Все ветки входят в историю этого SHA. Для кандидата 125:

| Проверка | Статус |
|---|---|
| Android CI: RU/EN, release metadata, категории, JVM, lint, сборка | Ожидается новый SHA |
| Device QA: API26/35, миграция, резервирование, жесты, каталог | Ожидается новый SHA |
| Production APK: существующий сертификат, identity, SHA-256 | Ожидается |
| Production upgrade: 0.1.4, 0.1.1, dev.56/57/58 × API26/35 | Ожидается 10/10 |
| Повторная проверка evidence и публикация stable latest | Ожидается |
| Физическая приёмка OEM, реальные каталоги, батарея, SAF/Doze и installer UI | Не завершена; отдельная приёмка, не PASS |

Никаких исключений или ослабления автоматических gate. Результаты dev.124 не являются результатами 125. Выпуск 0.x разрешён владельцем; полная приёмка 1.0 остаётся открытой.

### 0.1.5 (125) — повторный release gate после сбоя ADB

Коммит `afba205`: [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48824869579) SUCCESS; [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48824869318) API35 SUCCESS, API26 FAILURE. После реальной перезагрузки в backup-reboot probe ADB вернул `device`, но 25 последовательных опросов не получили `sys.boot_completed` (stage transport-and-boot, таймаут 180 секунд). Прежняя реализация скрывала код ошибки shell и восстанавливала только offline transport. Исправлена обработка двух последовательных неуспешных shell probes: сохраняем exit code и вывод, переподключаем только данный emulator serial, требуем успешный getprop со значением 1. Таймаут и все проверки реальной перезагрузки/JobScheduler сохранены. Локальный stub regression прошёл, включая ложный вывод 1 при ненулевом exit, нормальный boot-in-progress, offline recovery и timeout. Точная причина сбоя внутри ADB/эмулятора не доказана; новый CI и production signing/upgrade ещё не подтверждены. APK versionCode остаётся 125; запуск stable publication повторяется после обоих зелёных CI.

## 0.1.6-dev.126

0.1.5 `32e3f6a` CI/Device QA SUCCESS (48828806628/48828806636), production upgrade и публикация SUCCESS (48830811314); владелец подтвердил успешную установку без утверждения всех физических сценариев. Новая JVM матрица проверяет scoped/full/no-op invalidation APP/PINNED/WEB/FOLDER; отдельный disposable fixture проверяет реальные изменения и восстановление видимой иконки поиска при равных логических строках, неизменном запросе и отсутствии ручного rescan. CI нового SHA ожидается; без публикации.


## 0.1.6-dev.127 — объединённая регрессия

Main dev.126 Android CI failed on version metadata, Device QA passed; PR #8 both passed. Test-only Alpha/Beta/Gamma fixture exercises same-label icon-only and different-label transitions in a single open search without manual scan; verifies entry identity/state, query, pixels and exact restoration. Fixture records accept historical 2 and current 3 aliases. New CI pending.


## 0.1.6-dev.128 — installed package scale

Dev.127 both CI green. New disposable APK scale probe records baseline, exact added distinct package set and recovered zero fixtures; direct and production scan parity, personal authoritative scope, three timing/PSS samples per phase. Regular QA defaults to 50 extra APKs; 200/500/2000 selectable. No physical acceptance, no timing threshold. New CI pending.


## 0.1.6-dev.129 — installed scale harness repair

API26 dev.128 completed 50 distinct installed APKs and recovery. API35 baseline passed; first incremental install reported Success followed by completion timing, causing the shell tail check to fail. Preserve exact catalog assertions and require both command exit and a per-command Success line. Run-scoped evidence avoids accepting stale records; non-incremental mode standardizes installation path. Host regressions explicitly exercise these cases. No claim of API35 full scale pass; new CI pending.


## 0.1.6-dev.130 — installed search scale

Dev.129 both CI green; real 50-APK evidence on API26/35. Separate HOME/APPS search probe checks all fixture IDs, exact count, repeated broad query, bounded attached views, bound last result and narrow label identity, saves/recovers original workspace and mode. Host requires one run-scoped UI record before fixture cleanup. New commit opts into 200 extra APKs on both APIs; normal pushes remain 50. No presentation-latency or physical-device claim.


## 0.1.6-dev.131 — repeated search phase diagnostics

Dev.130 both CI passed with 200 distinct APKs on API26/35; exact result and cleanup verified. New five broad + five narrow settled query repetitions; phase observer only when explicitly attached by the device test, no logged query text. Match, local row projection, synchronous adapter publish and layout wait are distinct diagnostics; no frame presentation or physical claim. Host checks all ten run-scoped sample identities. This commit opts into 500 fixtures. New CI pending.


## 0.1.6-dev.132 — folder-grid acceptance repair

API26 dev.131 500 distinct installed APKs and ten UI phase samples success. API35 failed synthetic folder last item before installed scale. Test now opens HOME directly, validates exact adapter identity at last slot, bounds selection reissue by existing deadline and 500 ms interval, checks actual visible hit geometry and logs layout/touch/adapter state. No timeout extension or removed assertions. Root cause of displacement not proven; repeat same workload. New CI pending.


## 0.1.6-dev.133 — maximum installed scale

Dev.132 both CI green; 500 APKs and ten UI phase samples on API26/35, all four synthetic grid sizes pass. New optional successful-scope diagnostic records query/group/sort/publish and residual within the same scan, verifies nonnegative values and enclosing duration, requires complete run-scoped host records. No production timer reads without observer, existing safety semantics unchanged. Push marker requests 2000, with 180-minute job limit. New CI pending.


## 0.1.6-dev.134 — bounded package event batching

Dev.133 maximum installed scale passed both APIs with 2000 controlled APKs. New scheduler only delays personal added/changed/available refresh by 120 ms quiet window, hard bound 500 ms from first event; icon invalidation/dirty state immediate. Removal, unavailability, secondary profile and direct requests use original immediate path. Direct refresh cancels queued batch; stale results preserve invalidations and cannot publish. Eight policy unit regressions cover single, burst, continuous, direct cancellation, late callback, custom bounds, idempotent clear, invalid bounds. Existing real fixture callback UI checks retained. No actual scan-count or power saving measured yet; new CI pending.


## 0.1.6-dev.135 — end anchor regression

Dev.134 Android CI passed; API26 device suite passed including 50 fixtures; API35 failed the existing 2000-shortcut cache refresh anchor assertion before installed scale. Live icon/label and folder-grid checks passed. SearchResultList now observes end on idle scroll, defers bounded recovery outside layout, cancels queued work on query/user motion/detach and logs detailed state. Existing post-refresh assertion unchanged, new precondition and reset checks added. Reporter surfaces before/immediate/after refresh even on partial failure. Exact trigger unproven; new CI pending.


## 0.1.6-dev.136 — live package burst acceptance

Dev.135 both CI success; exact final visible shortcut remained bound after memory pressure on both APIs. Installed scale test now disables/restores eight fixed test-only packages while the same broad APPS query stays open. Guards, initial/default PM state, shell acknowledgement, exact reduced/restored sets, all target callbacks, idle catalog, actual scan accounting, two run-scoped records, and finally restoration required. Host cleanup remains unchanged. This measures real state callbacks, not APK install/reinstall or energy. No arbitrary performance threshold; report actual results. New CI pending.


## 0.1.6-dev.137 — package command repair

PR dev.136 build success, Device QA both failed in cleanup acknowledgement; real baseline/installed enumeration passed, no successful real burst. UiAutomation command chain replaced by one pm command per target, exact output and state checks preserved. Restoration attempts every changed fixture, retains primary failure, no namespace expansion. Always collect UI logcat even on failed command or assertion; fake SDK regression asserts failure and cleanup. Trace tests validate unique targets, snapshots, cross-thread actual scan counting. No relaxed catalog/settled assertions; new CI pending.


## 0.1.6-dev.138 — paired package burst comparison

Dev.137 PR #9 passed both APIs, merged. Real records 6/7 scans API26 and 1/2 API35 for eight disable/restore callbacks per phase. New quiet window 240 ms, same 500 ms hard cap; regression covers 180 ms cadence. Guarded in-memory test reference bypasses batching only with attached trace; no user setting. Execute both modes on same packages, reversed order across API matrix; require exact IDs, PM states, target callback set, settled catalog, actual scan accounting and zero merged reference requests. Host requires four mode/kind records. No A/B energy or latency SLA, new CI pending.


## 0.1.6-dev.139 — obsolete worker cancellation

Dev.138 both CI passed with same-run immediate/batched comparison; fewer scans on both APIs, but API35 longer total elapsed. Atomic epoch captured by worker and invalidated on real catalog dirty events. Safe checkpoints skip obsolete metadata and usage, typed cancellation follows existing stale-result path, retains icon invalidations and scheduling. Main-thread guard still authoritative; actual platform failures remain failures. No interruption of extraction or in-flight platform query. Host requires metadata_started/completed and early_aborted in each of four records; asserts bounds and published/discarded accounting. New unit tests and CI pending. No measured CPU or battery result yet.


## 0.1.6-dev.140 — pre-scan cancellation and worker timing

Dev.139 both CI success; four actual early aborts before metadata on API35 immediate reference. New epoch checks before/within icon preparation and before platform query; prepared Result follows existing UI completion path even if stale or fails. Actual attempts, scan calls, pre-scan skips, CPU sample count and worker CPU/wall duration measured only with attached trace. Successful fixture requires exact attempts/outcome/scan accounting; unavailable CPU clock is not counted as a valid zero sample. All four run-scoped records mandatory. No claimed CPU reduction or physical power evidence. New CI pending.


## 0.1.6-dev.141 — category batch cancellation

Dev.140 both CI success; actual worker CPU and two pre-scan skips documented. DistinctCatalogBatches keeps one deduplication set and one 128-entry batch, checks cancellation before/after batches and during duplicate iteration. OfflineCategories checks interruption/epoch outside database catch, including fallback queries. Completed immutable cache results stay valid; unvisited entries must query. Six pure batching tests, two real SQLite cancellation/warm-cache regressions. Existing exact installed catalog and live burst checks remain. No claimed new memory or CPU reduction before CI.


## 0.1.6-dev.142 — category pool and cold/warm probe

Dev.141 both CI success. Cache shares immutable category objects by complete localized value in bounded pool, clears pool with generation, rejects stale publication. Three regressions for identity, distinct translations, bounds and stale read/failure. Installed scale measures cold/warm classification after enumeration; real package IDs plus positive control, exact independent single-query parity, no fixture matches, exact cold batch count and warm zero SQL within 2048 entries. Two unique records mandatory; heap/PSS are process snapshots, no forced GC or isolated allocations. One-time 500 fixture marker, normal 50. New CI pending.


## 0.1.6-dev.143 — deferred refresh and category allocation

Dev.142 both CI passed at 500 fixtures, cold/warm exact category parity and zero warm SQL; recorded object counts. New deferred refresh state in CatalogRefreshBatch: an immediate request pending while worker runs outranks newer batch window at stale completion; timer cancellation independent, next worker consumes deferred request once. Four unit tests. Category cache lazily allocates hit/pending maps; all confirmed misses return shared empty result, mixed positives retained; two cache regressions. Same existing exact checks at 2000 fixtures (one-time marker); no measured memory reduction or new device result yet.


## 0.2.0-dev.144 — native web results

Dev.143 both CI success. New opt-in SearXNG endpoint, HTTPS only, no redirect, no credentials or arbitrary result schemes, bounded POST/response/result count, no auto retries or send on typing/restore. Native row action/status/results and browser fallback in web/full with existing order; result clicks explicit, query/mode/pause cancellation and stale token rejection, no persistent results. Six policy/session tests, three simulated transport/parser tests and native UI test (injected provider, no real network). Live server, privacy/terms of configured upstream engines, physical device acceptance remain open. New CI pending.


## 0.2.0-dev.145 — web connection diagnostics

Dev.144 both CI passed API26/35. Explicit fixed-query probe in endpoint dialog, no auto save, input/dismiss/pause cancellation and identity guard; valid empty JSON is successful connection but not evidence of upstream results. Native cancel action, retry/browser fallback, distinct HTTP/TLS/timeout/invalid response states. Three new tests plus native UI cancellation and forbidden-state regression with fake provider. Live server not configured; no external network claim. New CI pending.


## 0.2.0-dev.146 — web result actions and TLS integration

Dev.145 both CI passed API26/35. Native row has distinct title/domain/snippet, tested actual adapter binding and recycling. Explicit long-press copy/save actions use validated URL and existing transactional shortcut rules. Three actual loopback HTTPS tests verify POST bytes, JSON results, default trust rejection and redirect refusal; only the positive fixture client trusts the test certificate, no global trust or hostname override. Test-only public key material, no external traffic. Real remote SearXNG and manual result actions remain unverified. New CI pending.

## SearXNG Android QA — dependency rate limit

`45b0105`: Android CI and contract QA SUCCESS; Device QA API26 SUCCESS, API35 failed configuring root classpath (Maven Central HTTP 429) before task execution, not a proven application/test defect. Shared dependency seed is created only after successful main CI and excludes mutable locks; device jobs use read-only seed when present. New stub tests cover fingerprint change/unchanged version, seed validation and no retry on failed tasks, wrong host, non-429 or persistent refusal; new CI pending. Real HTTPS lab adds exact page5/year, default moderate and nonpartial duplicate tests plus emulator/user0 guard. No real external instance or physical device acceptance claim.

## 0.2.0-dev.154

`2029991`: Android CI 48961109930 and SearXNG contract QA 48961109937 SUCCESS. Cache seed saved; Gradle helper regression PASS (stubbed commands). Device QA 48961109947 was running at iteration start; first device run did not restore seed because producer had not yet saved it. New session tests cover partial empty and duplicate-only retry, page 5/cancel/stale token, clean empty retry and prior partial warning; UI checks localized page warning, previous rows, exact [1,2,2,3,3] request sequence and no automatic retry. Optional operator probe uses normal production transport and TLS, explicitly supplied endpoint, fixed queries, result counts only, nonzero on transport failure/partial/empty primary result, and dedicated marker. Default emulator tests do not contact external servers; actual operator endpoint not exercised. New CI pending.

### dev.154 — реальный SearXNG: порядок фаз

API35 run 48961109947 дошёл до HTTPS bridge после зелёной обычной instrumentation и standalone contract; assertion positive URL failed after deliberate 503. Разделение позитивных фаз и финального failure case предотвращает влияние ожидаемого отказа на следующие positive probes. Все реальные Android positive/negative assertions и standalone failure metadata сохранены, добавлены phase-order self-test и усиленная диагностика моста. Новая проверка не заменяет фактический прогон Docker/Android и операторский сервер; CI ожидается.

## 0.2.0-dev.155

`203ac355` PR #10 passed Android CI 48962208550 and Device QA 48962208539 on both APIs. API35 real `PASS HTTPS bridge positive contract`, `DP_SEARXNG_ANDROID_PASS`, `PASS Android HTTPS to real isolated SearXNG`. All three jobs enabled shared Gradle cache. New batch tests correction promotion and next-page identity/retry/cancel, localized numbered row, real Activity through isolated HTTPS with three explicit client calls, exact native data, local refresh no network and empty browser fallback. Test-only client uses ephemeral trust; ordinary production trust rejection remains checked. Requires both markers in one bounded run; no new result claimed before CI. Physical device and external operator server not tested.

## 0.2.0-dev.156

`8db899b` dev.155: Android CI 48966667891, Device QA 48966667856 both APIs, SearXNG contract 48966667853 SUCCESS; API35 log confirms both Android HTTPS and native UI markers, shared read-only Gradle cache enabled. New contact search tests cover exact cap/one-row lookahead, empty/partial/null provider, exclusion, cancellation/closure, projection and actual contacts/ Activity on a disposable emulator with existing provider fixture. No new tests executed locally in this iteration; CI pending. Physical and operator HTTPS acceptance remain open.

## 0.2.0-dev.157

`f1a64fb`: Android CI 48971279338 and Device QA 48971279349 API26/35 SUCCESS; shared Gradle cache enabled and both real SearXNG markers present. New tests: distinct overflow including invalid/excluded/duplicate rows, bounded stable prefixes 30/60/90/100, separate scan/display states, cursor closure, real provider with 35 synthetic phone numbers and UI expansion/reset. Clipboard uses an explicit long-press action and sensitive flag, not tested against a physical device; no actual call or external query is made by the new tests. New CI pending; no locally executed Android build.

Dev.157 `60982a9` CI 48973342551 / Device QA 48973342522 SUCCESS. Dev.158 adds live action guards and short-query source order regressions; new CI pending.

Dev.158 `131331f` CI 48975620051 / Device QA 48975620072 SUCCESS. Dev.159 Recents launch identity and timestamp regressions pending CI; OEM physical checks open.


## 0.3.0 — текущие критерии приёмки (dev.166)

| Область | Автоматическое свидетельство | Остаток |
|---|---|---|
| Back/Home/Recents, IME, power cycle, пауза | dev.161 `d6e3291` CI 49004598780 / QA 49004598769 SUCCESS; API26/35 | Физический HyperOS, защищённый keyguard, TalkBack, штатный fallback |
| Рабочие профили | dev.162 `5144ef7` CI 49005027037 / QA 49005027091 SUCCESS; personal scan и policy regressions | Реальный managed profile, quiet/unlock/removal, запуск и отсутствие утечек |
| Виджеты, обновление provider metadata | dev.164 `88eb556` CI 49068362473 / QA 49068362438 SUCCESS | Сторонний provider, внешний configure, обновление пакета |
| Потеря привязки и восстановление | dev.165 `1c404d4` CI 49069821102 SUCCESS; QA 49069821101 in progress at start; dev.166 новый сквозной тест ожидает CI | Согласие и отказ в системном bind UI, конфигурация стороннего виджета, обе ориентации |
| Доступность | Автоматические editor/key navigation regressions в Device QA | Реальный TalkBack, крупный шрифт, фокус и озвучивание диалогов |
| Выпуск | Не запрошен, не выполняется | Физическая приёмка и отдельный согласованный production gate |

Debug fixture с заранее выданным bind permission не подтверждает системное окно согласия, стороннюю конфигурацию или OEM. Маркер `DP_WIDGET_RECOVERY_PASS` ожидается только после выполнения нового сценария, не является результатом сам по себе. Независимые задачи 0.9.0 можно выполнять без объявления 0.3.0 полностью принятым.


Dev.165 and dev.166 Android CI / Device QA SUCCESS (49069821102/49069821101, 49070933791/49070933818; API26/35). Physical results unchanged. dev.167 strengthens emulator timing evidence and records widget recovery logcat; new CI pending. Existing 2000 installed minimal APK tests are historical, not physical measurements.


Dev.167 `6ac89cd` CI 49075779353 / QA 49075779291 SUCCESS. Owner confirms bottom-zone short taps work; no exact APK/device evidence supplied. dev.168 removes separate toggle, adds automatic eligible replay and regression tests; new CI pending, remaining physical gates unchanged.


Dev.169: [measured dev.167 evidence](docs/benchmarks/DEV167_EMULATOR.md), exact SHA `6ac89cd` and API26/35 logs. The inconsistent device timer is retained; new host-clock measurement is diagnostic only. dev.168 Android CI SUCCESS, Device QA pending at start. No physical gate marked PASS from emulator evidence.


Dev.169 `d4a1c44` CI 49080494279 / QA 49080494263 SUCCESS on both APIs. [Measured host-clock baseline](docs/benchmarks/DEV169_EMULATOR.md). dev.170 adds independent draw observation, no physical result claimed. New CI pending.


Dev.170 `a6d7304` CI 49082719403 / QA 49082719463 SUCCESS. Both cache-refresh intervals had stable draw observer and zero draw callbacks; measured evidence in [DEV170_EMULATOR.md](docs/benchmarks/DEV170_EMULATOR.md). dev.171 strengthens SAF transaction verification and malformed UTF-8 rejection; new CI pending, no physical result claimed.


Dev.171 Android CI 49085209494 SUCCESS; Device QA 49085209477 API26 SUCCESS / API35 FAILURE (single post-wake right-edge BACK: no DOWN, generation 16→17). dev.172 repairs healthy-window churn, maintains strict single-swipe assertion and adds real interruption regression. Exact callback cause not established in old logs; new CI pending. Physical gates remain open.


Dev.172 `182d644` Android CI 49087126400 / Device QA 49087126353 SUCCESS on both APIs, including first post-wake swipe. dev.173 adds undo identity/clear and committed settings verification; tests pending, no physical result claimed.


Dev.173 `d1a4d04` CI 49088615638 / QA 49088615577 SUCCESS; docs-only `038953b` CI 49089696509 SUCCESS. dev.174 adds installed APK digest and foreground/PID verification to the common production upgrade gate, fault-injection coverage, and records the owner's explicit deferral of RuStore. New CI pending. No new signed candidate or physical PASS claimed.


Dev.174 `f9c723f` CI 49091356790 / QA 49091356765 SUCCESS API26/35. dev.175 notification lifecycle and consent regressions pending; no physical P14/P19 PASS or production-signed upgrade claim.


Dev.175 `2c4227e` CI 49092778707 / QA 49092778703 SUCCESS API26/35. Dev.176 bounded usage and stale recommendation regression tests pending; no claim of physical Usage Access acceptance.


Dev.176 `77c8f45` CI 49094944447 FAILURE (one stale ranking oracle); QA 49094944462 in progress when checked. Dev.177 retains invalid timestamp rejection and strengthens independent full-sort/invalid input/stable tie tests; invalidates usage state on observed permission or consent loss. New CI pending; no physical acceptance claim.


Dev.177 `cc3f6a6` CI 49096072957 / QA 49096072912 SUCCESS API26/35. Dev.178 adds six consent state JVM cases and a disposable real UsageStatsManager/AppOps fixture integration (deny/grant/fresh foreground event/personal IDs/revoke/restore). New CI pending. No physical acceptance or recommendation UI PASS inferred.


## Будущая приёмка 0.4.0 (после стабилизации 0.3.0)

Критерии R40-01–R40-20 и сценарии перечислены в [ТЗ 0.4.0](docs/ROADMAP_0_4_0.md). Все новые проверки пока NOT RUN; не переносить результаты текущей карусели на новый интерфейс. Отдельно проверять фактическое закрытие задач, завершение процессов, независимость фоновых служб, ограничения доступа, закрепление/отмену и Material 3 всего приложения. Полноценная проверка не заменяется приблизительным списком UsageStats или имитацией управления.


Dev.178 `f93cc15` CI 49097833330 / QA 49097833221 SUCCESS API26/35; docs-only `3a26bc6` CI 49100043032 SUCCESS. Dev.179 real fixture notification grant/independent consent/secret and summary filtering/removal/repost/revoke and cleanup regression pending. Archive DPNotificationQA and DPUsageQA markers; physical acceptance remains open. No changes to future 0.4.0 criteria.


Dev.180 optimization: separate local preference stores and DPW classes with unchanged schema/render bodies; added real SharedPreferences regressions. All existing tests remain required. Dev.179 CI 49105478597 SUCCESS, QA 49105478646 API26 FAILURE (notification listener access not granted); API35 in progress at recheck. Fix legacy API26 test grant/revoke with secure settings and restore original listener list. Existing assertions retained; new result pending. No performance or physical acceptance claim; pending work in [TODO](TODO.md).

Dev.180 `7f6fea4` CI 49106341498 / QA 49106341510 SUCCESS API26/35; both jobs confirmed DP_NOTIFICATION_FIXTURE_PASS and DP_USAGE_ACCESS_FIXTURE_PASS. Dev.181 update UI controller extraction and APK/dependency diagnostics pending. Physical installer, real user update and signed production upgrade remain separate gates.

Dev.181 `2935e78` CI 49108761801 / QA 49108761514 SUCCESS API26/35; APK composition and offline runtime graph verified. Dev.182 pure widget placement and catalog cache separation plus lossless host SQLite page probe pending. Existing Android QA remains required; no physical or candidate performance claim.

Dev.182 `afca6c5` CI 49110872075 / QA 49110872136 SUCCESS API26/35. Page experiment equivalent, 4 KiB retained. Dev.183 lossless indexed block prototype and BackupDialogs extraction pending; no Android reader or format migration, existing tests remain required.

Dev.183 `968ec21` CI 49112442640 / QA 49112442633 SUCCESS API26/35; full host compact equivalence verified. Dev.184 independent Kotlin DPCAT001 reader with JVM cross-language fixture and bounds/cancellation checks pending. Production SQLite stays unchanged; no Android runtime or size claim.

Dev.185 full Android compact comparison: exact installed APK source SHA, two candidate SHA, full rows and auxiliary metadata, representative single/batch equivalence and diagnostics. Gate marker DP_COMPACT_ANDROID_PASS with matching run token required on each API; no claim before successful jobs. Production catalog stays SQLite.

Dev.184 b7b1e45 CI 49114608784 / QA 49114608787 SUCCESS. Initial dev.185 PR #13 14cb3e93 CI 49115412507 / QA 49115412499 FAILURE before Android tests (shell assertion corruption). Corrected assertions; additional stub transfer/evidence regression, installed APK SHA, token-scoped samples and explicit failure rejection. Full Android compact evidence still pending.

Dev.185 PR #13 c043018 CI 49117862651 / QA 49117862675 SUCCESS, actual DP_COMPACT_ANDROID_PASS API26/35, full row and metadata equality. Batch compact slower; production SQLite unchanged. Dev.186 primitive decoded blocks, reusable inflater/buffers and five JVM regressions pending exact-SHA CI and full Android evidence. No physical acceptance inferred.

Dev.186 b7532b9 Android CI 49120008727 SUCCESS; Device QA 49120008794 in progress at start of dev.187. Dev.187 extracts search preferences/filter dialogs and wallpaper name/help/preview UI, four real SharedPreferences/localized label instrumentation cases pending. Existing filter draft/reset/cancel and wallpaper QA still required. No physical or performance claim.

Dev.187 merge 6d82367 CI 49122702525 / QA 49122702508 SUCCESS. PR #15 d2064d6 CI 49122657586 / QA 49122657547 SUCCESS, full 64/128/512 rows and metadata on both APIs. Dev.188 binary index tests and repeated full comparison pending; physical QA and production migration remain open.

Dev.188 379d35d CI 49125574563 / QA 49125574653 SUCCESS, exact full comparison API26/35. Dev.189 four additional JVM batch regressions and first/hot workload diagnostics pending; prior full equality remains mandatory. No physical acceptance inferred.

Dev.189 a585bde CI 49130927495 / QA 49130927580 SUCCESS, complete 64/128/512 comparison API26/35. Dev.190 five SDR conversion/sampler JVM tests and three DEX host tests pending exact-SHA CI. Physical codec/HDR/quality/performance parity remains open; Media3 not removed.

Dev.190 f8de11a CI 49134385136 / QA 49134385240 SUCCESS API26/35. Dev.191 adds platform verifier regression and same-process SDR sampling benchmark, actual export outcome/timing and media-qa.txt. Exact-SHA results pending; no physical or cross-codec parity inferred.

Dev.191 5445bc6 CI 49139078312 / QA 49139078358 SUCCESS; both actual Media3 trim attempts failed, validated platform fallback and minute export; exact SDR parity without consistent CPU gain. Dev.192 bulk/direct/reference sampling and settings restore regressions pending CI. No physical acceptance inferred.

Dev.192 6160c82 Android CI 49141210015 SUCCESS; Device QA 49141210039 was in progress at start of independent backup UI PR. New backup projections and four JVM regressions, original restore/SAF checks retained; exact-SHA checks pending. Physical SAF and restore acceptance remain open.

Dev.192 6160c82 CI 49141210015 / QA 49141210039 SUCCESS. PR #16 114b79b CI 49142514035 / QA 49142514040 SUCCESS; PR #17 d1e0640 CI 49143606906 / QA 49143606882 SUCCESS, DP_I420_PREP_PASS both APIs. Dev.193 restores faster RGB conversion, preserves bulk writes, adds three platform source/encoder regressions. Combined exact-SHA CI pending. Physical acceptance remains open.
