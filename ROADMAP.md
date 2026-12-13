# План развития DP Launcher

**Состояние на 13 декабря 2026:** стабильный 0.1.5 (125) опубликован, владелец подтвердил успешную установку. Начат этап системной интеграции 0.3.0; dev.178 прошёл Android CI и Device QA; dev.179 готовится к CI. Физическая приёмка 0.2.0 остаётся открытой. Без нового выпуска.

## Что реализовано

Единый HOME, каталог и одноуровневые папки, жесты, фиксированная/прокручиваемая сетка, локальный поиск и контакты, ярлыки, док, виджеты, темы/значки, DPW 1/GIF/видео, библиотека медиа, резервирование/перенос данных, встроенные обновления и опциональная системная навигация. См. [руководство](docs/USER_GUIDE.md).

Ручная проверка владельцем dev.58: папки открываются быстрее, видео не мигает, композиция видео+DPW работает нормально. Встроенное обновление с предыдущей версии не удалось; ручная установка успешна, причина сетевого сбоя не установлена. Эти наблюдения не являются полной физической приёмкой.

## Утверждённый план до 1.0

| Этап | Задачи | Условие завершения |
|---|---|---|
| 0.1.2, код 59 | Интегрировать исправления PR #2, ограниченный повтор сетевого запроса, выбор поисковой системы, обновление документации; выпуск без prerelease | Android CI, Device QA и production upgrades с пяти публичных версий на API26/35; публикация точного подписанного APK |
| 0.2.0 | Расширение веб-, контактного и командного поиска; встроенная выдача только после выбора разрешённого API и оценки приватности/лимитов | Проверка источников, UI, отказов, отсутствия фоновой отправки запросов |
| 0.3.0 | Системная интеграция: OEM/HyperOS, Recents, IME, lock screen, рабочие профили, сторонние виджеты, TalkBack | Реальные сценарии на поддерживаемых устройствах, доступность и безопасный выход к системной навигации |
| 0.4.0 | Новое окно открытых задач вместо карусели, интерактивное закрытие/завершение приложений, менеджер задач, весь UI Material 3. [Требования R40-01–R40-20](docs/ROADMAP_0_4_0.md) | После стабилизации 0.3.0; подтверждённые возможности Android, реальные операции, доступность, сохранность данных и регрессии |
| 0.9.0 | Финальная стабилизация: реальные каталоги 50/200/500/2000 приложений, холодный/тёплый старт, кадры, память, батарея, SAF/Doze/перенос данных | Измерения по ТЗ, устранение блокирующих дефектов, регрессии |
| 1.0.0 | Первый полноценный стабильный выпуск | Полная согласованная приёмка, подписанное обновление, документация и отсутствие известных блокеров |

Ранее предложенная dev.59 объединена со стабильным 0.1.2 по решению владельца; следующий код должен быть больше 59. Номера дальнейших выпусков — ориентиры, не обещанные сроки. Не расширять ТЗ несогласованными предложениями.

## Следующий этап: 0.4.0 (отложен до стабилизации 0.3.0)

Решение владельца от 13 декабря 2026: заменить карусель полным вертикальным списком открытых задач (одна строка на приложение, последние снизу), предусмотреть HOME снизу, прокрутку, зоны отмены и закрепления окна. В закреплённом режиме — два разных действия закрытия/завершения, закрытие всех задач без принудительной остановки фоновых процессов, отдельный менеджер задач. Весь интерфейс перевести на Material 3. [Подробное ТЗ, ограничения платформы и приёмка](docs/ROADMAP_0_4_0.md). Не начинать работы 0.4.0 и не менять текущую карусель ради них до стабилизации 0.3.0.

## Отложенный этап: RuStore

Решение владельца от 13 декабря 2026: сначала полностью выполнить общий план проекта до 1.0, включая функциональность и приёмку. Только затем отдельным этапом подготовить адаптацию для RuStore. До этого не вводить ограничения магазина, не создавать отдельные flavor/ветку для RuStore, не разрабатывать два канала параллельно, не удалять встроенные обновления и разрешения ради магазина. [Исследование RuStore и перечень R01–R12](docs/research/RUSTORE_PUBLICATION_AND_MONETIZATION.md) сохраняются как отложенная справка. Цена, Pro-модель, applicationId и публикация не утверждены. Текущий приоритет — полная основная версия и общие критерии готовности.

## Открытые проверки

- Встроенное обновление через реальный интернет/системный установщик, отмена, каналы, диагностика неполного сканирования.
- Физические жесты, профили, сторонние виджеты, TalkBack, звонок, SAF и автобэкапы при естественном Doze.
- Замеры производительности на реальных каталогах и медиа; dev.58 подтвердил субъективное улучшение, количественных данных нет.
- Встроенная выдача через пользовательский HTTPS SearXNG реализована; dev.155 подтвердил реальную изолированную HTTPS-связь и интерфейс на эмуляторе API35. Операторский сервер и физическая приёмка остаются открытыми. Остальные поисковики открываются во внешнем браузере.

[Матрица приёмки](QA_ACCEPTANCE.md) · [Физические проверки](docs/PHYSICAL_QA.md) · [Исходное ТЗ](RESEARCH_AND_REQUIREMENTS.md) · [История инкрементов до dev.58](docs/history/ROADMAP_THROUGH_DEV58.md).

## 0.1.3 — исправление по обратной связи владельца

Стабильный 0.1.2 опубликован. Владелец сообщил: Back работает хорошо, Home и Recents нестабильны. Переработка: таймер удержания, независимые зоны/пороги, визуальные подсказки, опциональная карусель недавно использованных приложений без снимков задач. Код 60, стабильный выпуск после CI, подписи и production upgrade; физическая приёмка отдельно. После выпуска проект возвращается на паузу.

## 0.1.4 — уточнение владельца

0.1.3 опубликован, CI и Device QA зелёные. Нижние действия по всей доступной ширине независимо от декоративной полоски и визуальных подсказок. Старые значения ширины игнорируются, высота и пороги сохраняются. Стабильный код 61 после CI/подписи/production upgrade. После выпуска проект на паузе.

## Активная разработка: 0.1.5-dev.62

По указанию владельца разработка возобновлена, без нового релиза. 0.1.4 опубликован, CI 48473393871 и Device QA 48473393888 SUCCESS. Следующий блок — относительный выбор/подтверждение карусели, полупрозрачные модели окон, непрерывная прокрутка, проверка реально отрисованной карточки. Продолжить физическую приёмку и расширение навигации. Публикация только по отдельному указанию.

### 0.1.5-dev.63 — уточнение Back

Dev.62: Android CI 48477314172 и Device QA 48477314167 SUCCESS. По обратной связи владельца Back теперь зависит только от горизонтальной дистанции; после взведения отменяется при возврате до половины порога. Подсказка использует состояние самого распознавателя. Продолжаем этап системной интеграции: регрессии реальных свайпов, IME и отмены, далее физическая проверка HyperOS и карусели. Без публикации.

### 0.1.5-dev.64 — поиск и персонализация управления

Dev.63 Android CI 48480215146 и Device QA 48480215200 SUCCESS. По запросу владельца: локальные исключения поисковой выдачи с восстановлением, единый визуальный экран навигации, независимые действия краёв и простые нижние режимы. Продолжение системной интеграции и поискового этапа; Back dev.63 сохранён. Публикация не запускается.

### 0.1.5-dev.65 — командный поиск и приоритет источников

Dev.64 Android CI 48482063434 SUCCESS; Device QA 48482063448 ещё выполняется на момент начала разработки. Реализованы ввод известных командных префиксов с клавиатуры, шесть порядков full/ для локальных/контактных/веб-результатов, согласованная сортировка и Enter с учётом асинхронных контактов, перенос настройки в резервной копии. Встроенный веб API остаётся отдельной задачей после выбора поставщика. Публикация не запускается.

### 0.1.5-dev.66 — пакет UX поиска и управления исключениями

Dev.64 и dev.65 Android CI / Device QA SUCCESS (48482063434/48482063448, 48483077739/48483077757). Следующий пакет: очистка поля, отмена скрытия, поиск по исключениям, фильтр типа, множественный выбор и групповое восстановление, счётчики, быстрый выбор порядка и веб-провайдера, отключение записи истории, подтверждение очистки, обработка пробелов после команды, безопасная позиция курсора при выборе истории, отмена отложенного Enter при открытии меню. Один коммит и один CI-цикл на пакет. Без релиза.

### 0.1.5-dev.67 — устранение перехвата простых нажатий

Dev.66 Android CI 48484923982 и Device QA 48484923976 SUCCESS. По обратной связи владельца: все три touchable overlay перехватывают DOWN. Добавлены экспериментальная добровольная передача коротких нажатий, временный NOT_TOUCHABLE всех зон, ограничитель slop/time, отмена при смене состояния окна/геометрии/экрана, защита от повторной передачи, watchdog, меньшие размеры зон, тесты. Продолжение системной интеграции; физическая приёмка и новый CI ещё не подтверждены. Один пакет, без публикации.

### 0.1.5-dev.68 — двуязычные обновления и локализация

Dev.67 Android CI 48487737764 SUCCESS; Device QA 48487737684 FAILURE (устаревшее ожидание capability, на API35 не подтверждён короткий tap под левым краем). Исправлены декларация/тест и добавлены ожидание публикации input-window flags и диагностика; результат нового SHA не подтверждён. По запросу владельца: накопительный RU/EN changelog с текущего versionCode, безопасная совместимость старых манифестов, ссылка на changelog, язык системы и явный выбор, проверка паритета ресурсов и release metadata, JVM/Android тесты. Один пакет CI, без релиза.

### 0.1.5-dev.69 — надёжность истории обновлений

Dev.68 Android CI 48489382595 и Device QA 48489382604 SUCCESS, в том числе исправление теста передачи коротких касаний. Следующий пакет: офлайн-история установленной версии, наблюдаемая база предыдущей версии, повторный запуск/откат, диалог со ссылкой без закрытия, описание перед установкой, ограничение истории и явная граница, двуязычные GitHub Release notes, контроль versionCode/versionName и форматов перевода, тесты. Физические проверки HyperOS/сетевого установщика остаются открытыми. Без публикации.

### 0.1.5-dev.70 — системная интеграция и диагностика

Dev.69 Android CI 48492905559 SUCCESS; Device QA 48492905549 FAILURE: API26 SUCCESS, API35 popup/focus. В журнале внешний ANR Pixel Launcher. Пакет: видимые текущие размеры/пороги, сводка макета, сброс геометрии, статус tap replay, единые диапазоны, актуализация зависимых параметров, проверка ограничений, более устойчивое получение реальных окон тестами и ограниченное восстановление внешнего ANR. Новый CI ожидается. Физическая приёмка отдельно. Без публикации.

### 0.1.5-dev.71 — изоляция касаний и системная диагностика

Dev.70 Android CI 48495610070 и Device QA 48495610107 SUCCESS. Пакет системной интеграции: единый владелец жеста, отмена перекрёстных касаний и мультитача, защита от устаревших окон/асинхронных ответов, контекстные секции настроек, фактические размеры, Usage access и результат системного действия, локализация и регрессии. Новый CI ожидается; физическая приёмка отдельно. Без публикации.

### 0.1.5-dev.72 — карусель и нагрузка

Dev.71 Android CI 48497285633 и Device QA 48497285641 SUCCESS. Системная интеграция: отложенная загрузка карусели, один запрос на жест, лимит событий и отмена, корректное ранжирование, проверка permission/launch intent, компактная геометрия, порядок отрисовки и защита от устаревшего выбора. JVM/bitmap регрессии. Физические замеры и реальная приёмка карусели остаются открыты. Новый CI ожидается. Без публикации.

### 0.1.5-dev.73 — доступность и безопасная системная пауза

Dev.72 Android CI 48500632330 и Device QA 48500632728 SUCCESS. Следующий пакет этапа 0.3.0: системная пауза всех зон при touch exploration, отмена ожидающих действий, восстановление только при безопасных условиях, сохранение выбора, регистрация/очистка слушателя, общая модель доступности, статусы настроек и Quick Settings, RU/EN и тесты. Реальное TalkBack/HyperOS устройство требует физической приёмки. Новый CI ожидается. Без публикации.

### 0.1.5-dev.74 — рабочие профили и каталог

Dev.73 Android CI 48502401679 и Device QA 48502401637 SUCCESS. Следующий пакет этапа 0.3.0: диагностика состояний профилей, ручное пересканирование, отказоустойчивость личного каталога, скрытие вторичных данных при отказе, фильтрация временно недоступных пакетов, проверка профиля/компонента перед запуском, восстановление каталога, сохранение поиска, RU/EN и тесты. Физические рабочие профили/HyperOS и TalkBack требуют отдельной приёмки. Новый CI ожидается. Без публикации.

### 0.1.5-dev.75 — сторонние виджеты и исправление сборки

Dev.74 Android CI 48504267173 FAILURE: HomeActivity.kt:3815 incompatible ::start after signature change; Device QA 48504266753 FAILURE. Исправлен вызов, добавлена проверка явного компонента. Пакет совместимости виджетов: поиск, счётчик, уникальная идентичность, адаптивная высота, повторная проверка провайдера, принадлежность ID хосту, категория HOME, защита от устаревших результатов, RU/EN и тесты. Новый CI ожидается. Физические сторонние виджеты и рабочие профили требуют приёмки. Без публикации.

### 0.1.5-dev.76 — состояние и жизненный цикл виджетов

Dev.75 Android CI 48505237465 и Device QA 48505237462 SUCCESS. Пакет совместимости: проверка активного ID, групповой снимок состояний, сохранение недоступных привязок, диагностика хоста/ID/провайдера, ручная повторная проверка, восстановление слушателя, responsive size API31+, fallback, фильтрация геометрии, дедупликация, RU/EN и тесты. Физические сторонние виджеты требуют приёмки. Новый CI ожидается. Без публикации.

### 0.1.5-dev.77 — идентичность и безопасное обновление виджетов

Dev.76 Android CI 48511903685 и Device QA 48511903333 SUCCESS. Пакет системной интеграции: атомарная фиксация компонента новых привязок, сохранение pin при изменении геометрии, разделение старых и повреждённых записей, отказ от отображения другого провайдера, RU/EN статус, безопасная отмена/удаление при несовпадении, отсутствие удаления при ошибке системного запроса, изоляция экземпляров host view, повторная проверка перед отправкой размеров, JVM/Android регрессии. Старые привязки без pin сохраняют прежнее поведение; автоматическая перепривязка не выполняется. Новый CI ожидается. Физическая приёмка отдельно. Без публикации.

### 0.1.5-dev.78 — изоляция результатов системной привязки виджетов

Dev.77 Android CI 48514531726 и Device QA 48514532246 SUCCESS (API26/35). Пакет: уникальная пара requestCode на попытку привязки, атомарное сохранение счётчика, восстановление после пересоздания, изоляция этапов bind/configure, отказ запоздалому результату, контроль malformed ID, защита от переполнения, обработка старых и повреждённых записей, безопасное чтение pending ID, JVM/Android регрессии. Без публикации; новый CI ожидается. Физические сторонние виджеты и реальные системные окна требуют приёмки.

### 0.1.5-dev.79 — безопасные переходы экрана, IME и Activity

Dev.78 Android CI 48517021222 и Device QA 48517021628 SUCCESS (API26/35). Этап 0.3.0: проверка power/keyguard/default display, отказ при неопределённом состоянии и Doze, ограниченное наблюдение только активной пользовательской сессии, повторное восстановление после поздней разблокировки, изоляция старой службы и callbacks, отмена жеста и повторной передачи tap при смещении окна, отмена отложенного Enter при onPause, RU/EN описание и тесты. Без релиза; новый CI ожидается. Реальные OEM, secure keyguard, IME и TalkBack требуют физической приёмки.

### 0.1.5-dev.80 — ограниченный кеш локального поиска

Dev.79 Android CI 48519360188 SUCCESS, Device QA 48519360203 выполняется на момент начала работ. Начало этапа 0.9.0 без закрытия физической системной приёмки. Кеш нормализованного запроса и режима внутри неизменяемого индекса; LRU 8 запросов, максимум 4096 ссылок, длина ключа до 256, включая отрицательные результаты, без произвольных фильтров/контактов/сетевых ответов. Изоляция снимков, дедупликация нормализованных алиасов, защита от изменения списка, многопоточная публикация, эталонное ранжирование и cold/warm измерения 50/200/500/2000. Не ограничивает полноту выдачи. Реальные каталоги/память/батарея отдельно. Без публикации.

### 0.1.5-dev.81 — сканирование каталога и выборочная инвалидация значков

Dev.79 и dev.80 Android CI / Device QA SUCCESS (48519360188/48519360203 и 48520754940/48520754894, API26/35). Этап 0.9.0: одно перечисление профилей на scan, проверка quiet/lock после системного запроса, один проход группировки с отказом чужому user, слияние в один map и список, delta по ID и основному компоненту, выборочное удаление значков при обычном scan, обновление UI при смене компонента, сохранение личного кеша при скрытии вторичного профиля, полный сброс при forced/resource changes сохранён. Локальная диагностика hit/miss и delta со сбросом замеров, RU/EN, JVM и Android проверки. Физические замеры, рабочий профиль и холодный/тёплый старт остаются открыты. Без публикации.

### 0.1.5-dev.82 — частичное согласование каталога и повторное использование статистики

Dev.81 Android CI 48526791139 и Device QA 48526791068 SUCCESS (API26/35). Этап 0.9.0: сортировка только новых приложений (первый запуск сохраняет полный порядок), одно вычисление normalized label на элемент, удаление через iterator, отсутствие индекса слотов при rename/remove-only, сохранение истории удалений при неизменности, сохранение стабильного снимка system usage, кеш объединённой статистики и observed JSON с проверкой raw, повторное использование локального снимка после записи, один проход сбора observed IDs, release при memory pressure, отдельные замеры reconcile/no-op, RU/EN, регрессии 50/200/500/2000 и атомарного отказа. Новый CI ожидается. Не считать синтетические измерения физическим benchmark. Без публикации.

## Новый утверждённый блок: папки, мастер первого запуска, визуальные папки

[Требования и последовательность приёмки](docs/FOLDER_SETUP_WIDGETS.md). Приоритет: исправить dev.84, затем иконки, мастер, общая геометрия и редактор; расширять базу по проходам. Без публикации.

### dev.86 — обязательное сжатие базы
Dev.85 Android CI 48556102603 и Device QA 48556102595 SUCCESS. По уточнению владельца: база в APK только в сжатом виде, потоковая проверенная распаковка, повторное использование по SHA-256, проверка ZIP/DEFLATE и целостности на CI. Следующий функциональный блок — мастер первого запуска, затем модель визуальных папок и редактор согласно docs/FOLDER_SETUP_WIDGETS.md. Без релиза.

### dev.87 — мастер первого запуска
Dev.86 Android CI 48558621150 и Device QA 48558621061 SUCCESS. Первый проход мастера, добровольные разрешения, автоматическая категоризация как настройка, RU/EN, регрессии. Далее общая геометрия визуальных папок, сериализация и рендеринг. Без релиза.

### dev.88 — модель визуальных папок
Dev.87 Device QA 48567041225 SUCCESS; Android CI 48567041374 FAILURE (Lint GestureBackNavigation в SetupActivity). Исправление API 26–32 fallback, общая прямоугольная геометрия, состояние папки для двух ориентаций, проверка коллизий, scroll anchor, сериализация/бэкап, четыре грани в чистой модели, JVM/Android тесты. Рендеринг визуальных папок и интерактивный редактор — следующие проходы. Без релиза.

### dev.89 — визуальные папки на рабочем столе
Dev.88 Android CI 48570547466 / Device QA 48570547459 SUCCESS. Рендеринг фиксированной/виртуализированной сетки, список с переиспользованием строк, заголовок, подсветка, сохранение прокрутки, выбор размера, коллизии и тесты. Далее интерактивный четырёхгранный редактор и крестик. Без публикации.

### dev.90 — единый интерактивный редактор
Dev.89 Android CI 48576346049 / Device QA 48576346170 SUCCESS. Четыре грани, угловой grip, перемещение, общий черновик, длительное нажатие, крестик справа, сворачивание папки и подтверждаемое удаление системного виджета, проверки коллизий, тесты. Далее расширение каталога и оптимизация; физическая приёмка остаётся открытой. Без релиза.

### dev.91 — архив F-Droid и устойчивость импорта
Dev.90 Android CI 48585919210 SUCCESS; Device QA 48585918385 FAILURE на API26 (реальный popup folders/, активное окно android), API35 SUCCESS. Тест теперь открывает popup только при фактическом фокусе и готовом anchor, после известного внешнего ANR ожидает возврата фокуса; критерий реального выбора сохранён. Причина появления системного окна не подтверждена. Каталог: архив F-Droid как дополнительный источник с низшим приоритетом известных категорий, атомарный rollback малых индексов, устойчивость к повреждённым метаданным, строгие GitHub identity, уменьшение удерживаемых метаданных активных индексов, отчёт и тесты. Архив опционален, существующие обязательные пороги и проверка APK сохранены. Новый CI ожидается, физическая приёмка отдельно. Без публикации.

## Интеграционный контроль dev.91 — 10 декабря 2026

Dev.91 `e3443da`: Android CI [48589497222](https://github.com/dpsmpx/DP_Launcher/actions/runs/48589497222) и Device QA [48589497196](https://github.com/dpsmpx/DP_Launcher/actions/runs/48589497196) SUCCESS, API26/35. База: 4 236 736 уникальных пакетов (3 456 988 с категорией, 779 748 без неё), 5 542 принятые строки F-Droid archive, SQLite 153 329 664 байт, debug APK 67 077 608 байт. APK артефакт 16426474795. Это автоматизированная проверка, не физическая приёмка.

Снимок всех 9 веток: main e5ee5d7, backup f08838a, carousel c5033ae (PR #4), command 57859d1 (PR #5), folder a4bec43, performance e412c68 (PR #6), widget e517706 — все предки e3443da. Единственный расходящийся коммит — update 41e5b4d (PR #2), общий предок 79e4406. Его пять исходных тестов сохранены без изменений, актуальные ReleaseUpdates и HomeActivity содержат изоляцию ошибок метаданных, fail-closed при конфликтующем versionCode, фильтр канала, неполное сканирование и отмену; поверх них реализованы retry и двуязычная история. При интеграции сохраняется более новая реализация и восстанавливается историческая запись QA; исходный коммит включён вторым родителем без отката файлов. Ветка PR #7 — единый кандидат; main и релизы не изменяются. Повторный CI для интеграционного SHA обязателен до последующих изменений. Физические OEM/SAF/TalkBack/installer, лицензии входных наборов и фактические показатели устройств остаются открытыми.

### dev.92 — компактная база и поисковая выдача
Интеграционный SHA 7cd3ddb Android CI 48595715867 / Device QA 48595715644 SUCCESS. По указанию владельца: исключить неклассифицированные строки до SQL insertion, не скачивать ID-only набор, сохранить контроль полноты входов и F-Droid, проверить нулевой unknown в APK/Android, убрать folders/ из команды и локальной выдачи, мигрировать сохранённый режим, исключить устаревшие folder exclusions/aliases, один кешируемый search projection, сохранить поиск вложенных приложений и ярлыков, обновить масштабные и UI тесты. CI нового SHA ожидается; физическая приёмка и встроенный веб API остаются открытыми. Без релиза.

### dev.93 — повторное сканирование и восстановление базы
Dev.92 Android CI 48599776167 / Device QA 48599776220 SUCCESS (API26/35), 3 456 988 classified, SQLite 123 981 824 bytes, APK 55 716 524 bytes. Все SHA остальных веток неизменны относительно интеграционного снимка; PR #7 остаётся общей веткой. Этап 0.9.0: общий LRU 2048 на идентичность файла, отрицательные результаты, отказ кешировать ошибки, ограничение и очистка по memory pressure, отсутствие SQL под cache lock, сброс при замене, проверка schema/mandatory lookup, восстановление повреждённого файла того же размера, проверка временной базы до rename, безопасная очистка только файлов с известным именованием, отмена извлечения, исключение ненужной Android fallback категоризации, проверка фактической SQLite внутри APK, регрессии. CI нового SHA ожидается. Дополнительные внешние источники требуют подтверждения категорий, лицензии и package identity. Без релиза.

### dev.94 — полнота и производительность сборочного каталога
Dev.93 Android CI 48615979953 / Device QA 48615980115 SUCCESS; 3 456 988 classified, SQLite 123 981 824 bytes, APK 55 719 348 bytes. Ветки и PR без новых наработок. Реализованы bounded normalization cache, проверка длины и типа, стабильная локальная сортировка SQL batches, потоковый tar, обработка неизвестной категории первой строки, запрет нескольких/отсутствующих CSV, duplicate header/TSV, атомарные per-part пороги и metadata, SQL CHECK unknown, отчёт итоговой атрибуции и invalid IDs, регрессии. Пороги по отдельным частям основаны на измеренном снимке dev.92 (799999/800000/712945 строк), aggregate gate сохранён. Источники и лицензии не менялись. Следующий этап: дополнительный подтверждённый каталог, оптимизация холодного запуска/физические измерения. Новый CI ожидается, без релиза.

### dev.95 — ускорение поиска категорий на устройстве
Dev.94 Android CI 48619297105 SUCCESS (13 тестов генератора, 3 456 988 classified, APK 55 719 980 bytes); Device QA 48619297178 SUCCESS (API26/35), подтверждено перед push. Ветки без новых изменений. Один дедуплицированный набор пакетов, IN batches <=128 bind-параметров, единый поиск между профилями, bounded LRU positives/negatives, отсутствие SQL на полностью тёплом кеше, индивидуальный fallback при ошибке batch, защита поколения кеша при очистке, отмена, skip extraction на empty scan, метрики lookup ms и реальных SQL-запросов, RU/EN, регрессии cold/warm и case sensitivity. Новая сборка и измерения ожидаются. Внешние источники требуют подтверждения, без релиза.

### dev.96 — оптимизация согласования структуры рабочего стола
Dev.95 Android CI 48621644650 / Device QA 48621644692 SUCCESS. Все 9 веток и 5 PR без новых наработок. Реализованы: memoized depth с прежним MAX_DEPTH и отказом при циклах, отсутствующих/не-folder parents; общий sparse per-parent allocator для валидации, reconcile, regroup; оба ориентационных cursor, сброс при release; ранний reject duplicate IDs/non-app collision; исключение временного списка panel validation; ленивый расчёт widget/panel reservations при добавлениях, сохранение статических резервов; regression tests deep 2000, depth boundary, duplicate slots, no-op/rename/remove provider, 2 orientations, atomic rollback. Без ослабления проверок и без релиза. Физические замеры остаются открытыми.

### dev.97 — одноуровневые папки (новое требование владельца)
Dev.96 Android CI 48629076224 / Device QA 48629076193 SUCCESS. Ветки и PR без новых наработок. Папки только на ROOT; запрет создания, merge, move, place и cross-parent SWAP, UI/drag preview и плоские цели. Старый schema 1 валидируется до миграции: вложенные папки получают свободные слоты ROOT в обеих ориентациях, ID/имя/содержимое сохранены; для старых вложенных папок архива сохраняются имена пустых папок, содержимое и removal history переносятся в ARCHIVE, чтобы скрытые элементы не раскрывались. Устаревшие ссылки на значки/якоря очищаются, перенесённые панели свёрнуты; фиксированная сетка использует существующий overflow fallback. Миграция атомарно сохраняется при load и действует на импорт backup; отказ при исходном повреждении, циклах, переполнении. Компактный режим остаётся как одноуровневый; настройка quickDescendants удалена. Поиск/архив/индикаторы/список без рекурсии. Регрессии обновлены под новую политику, тесты legacy 2000 и archive. Без релиза, CI ожидается.

### dev.97 — исправление CI и сохранение архива при переустановке
SHA bbc8eac: Android CI 48637805416 FAILURE (285/286 JVM tests passed, SearchModeTest still creates a nested archive folder); Device QA 48637805448 SUCCESS. Исправлен fixture под flat restore, добавлен отдельный legacy migration search regression по всем режимам и видимости профиля. При включённом restoreReinstalled архивные приложения остаются в архиве даже при конфликте старого слота, свободные координаты подбираются независимо; переполнение вызывает атомарный отказ. Успешный flat restore очищает устаревшие признаки миграции. Обновлены требования classified-only, RU/EN и QA. Без смены versionCode, без релиза; новый CI ожидается.

### dev.98 — локальные изменения представления и лимиты кешей
Dev.97 d42f804: Android CI 48643257549 SUCCESS, Device QA 48643257526 SUCCESS (API26/35). Все девять веток и пять открытых PR проверены; новых невлитых изменений нет. Этап 0.9.0: сохранение scroll anchor и отметка первого запуска меняют только соответствующий Entry после локальных проверок; search/highlight сохраняются при scroll, соседние child/row projections сохраняются при обоих изменениях; visibility invalidation разделена для raw/visible; showNew затрагивает только видимый ROOT; LRU 64/8 ключей с независимым бюджетом 4096 ссылок (compact rows дополнительно учитывают сами строки); большие результаты не обрезаются и не кешируются; освобождение производных снимков при memory pressure; тесты 2000/4100, stale anchors, visibility и immutable snapshots. Без измеренного ускорения на устройствах; CI ожидается, без релиза.

### dev.99 — выборочная инвалидация ресурсов и ленивая геометрия
Dev.98 9ef77ad: Android CI 48648316761 SUCCESS, Device QA 48648316657 SUCCESS. Все 9 веток и 5 открытых PR проверены; новых невлитых изменений нет. Этап 0.9.0: пакетные callbacks передают scoped IDs; немедленная и повторная после принятия scan инвалидация; объединение событий при отмене/повторе scan; bounded 256 IDs с fallback full; отдельная проверка зависимостей global/individual icon packs, сохранение незатронутых состояний, pinned cache сбрасывается при изменении personal; полный сброс при неопределённом scope, ошибке, явных настройках/ресурсах сохранён; независимый delta компонентов. Root capacity вычисляется лениво только для нового root placement/reinstall; no-op, rename, removal и добавления в существующие папки не требуют замера. JVM regressions; физические замеры и CI нового SHA ожидаются. Без релиза.

### dev.100 — сокращение дисковых операций и временных буферов
Dev.99 6c296b1 Android CI 48651709998 / Device QA 48651710066 SUCCESS. Все 9 веток и 5 открытых PR проверены; новых невлитых изменений нет. Этап 0.9.0: exact-size AtomicFile read после recovery, проверка длины и EOF, потоковое побайтовое подтверждение записи без второй полной копии, fsync/AtomicFile сохранены; early workspace count limits; группировка scroll anchors при flush (пауза/render/mutation), один persist и backup marker на изменённую группу, откат при отказе, invalid/no-op anchors не требуют записи; обычный idle save сохранён. Bounded manifest 64 KiB, успешный parse cache по identity AssetManager со слабой ссылкой, retry ошибок, SQLite schema/mandatory lookup, repair/hash и cleanup без ослабления. JVM/Android regression coverage; CI нового SHA и физические замеры ожидаются. Без релиза.

### dev.101 — ограниченное ранжирование и кеши настроек
Dev.100 cf23af1 Android CI 48655362610 / Device QA 48655363096 SUCCESS. Все 9 веток и 5 PR проверены; новых невлитых изменений нет. Этап 0.9.0: stable bounded heap для alphabetical/recent/frequent top 30; нормализация и lookup статистики по одному разу на кандидат; сохранение tie order, фильтров и полного nonempty search; raw preference snapshots для aliases/history/local stats/hidden results, очистка при memory pressure без ранней инициализации SearchHidden; пропуск no-op history/exclusion writes, отказ overlong key, immutable snapshots, external changes; skip digest/key allocation для типов без exclusions, immutable snapshot при background contacts; нормализация hidden list один раз; очистка устаревшего merged usage cache. JVM/Android regression coverage; CI и физические замеры ожидаются. Без релиза.

### dev.102 — текстовая разметка обоев и сокращение аллокаций
Dev.101 fdabf78: Android CI 48661846275 / Device QA 48661846270 ещё выполнялись при начале итерации. Все 9 веток и 5 PR проверены; новых невлитых изменений нет. Этап 0.9.0: reuse public text layout per field (<=8), cached formatted strings/metrics/ellipsis/positions, geometry and locale key, copied source lines, clear on missing/conditional data, scene switch, GIF/solid and suspension; no notification text/count or notification-conditioned field caching; reuse valid WallpaperConfig, shared template regex/format validation sets, empty data snapshot reuse. JVM and Android pixel/cache regressions. No physical CPU/battery measurements; CI pending. No release.

### dev.103 — инкрементальный Matrix и video lifecycle
Dev.102 b50ae8e Android CI 48662527754 / Device QA 48662527747 SUCCESS. Все 9 веток и 5 PR проверены; новых невлитых изменений нет. Этап 0.9.0: Matrix remembers previous heads and trail/background epochs; skip unchanged columns, restrict updates to old/new trail union when background unchanged, preserve original hash/Int overflow and exact colors, intensity-only update skips glyph writes; reuse design metrics and avoid repeated Paint color setters; counters for per-update glyph/color writes. Video: single settings/source read per refresh, pure homeAction (PLAY/RETAIN_PAUSED/RELEASE) preserving former behavior and live eligibility checks at decoder callbacks; cached crop geometry and reused Matrix with reset on stop. 8 s decoder retention unchanged, no extra bitmap or new dependency. 4 JVM regressions; CI and physical CPU/GPU/battery measurements pending. No release.

### dev.104 — рабочий стол и hit testing
Dev.103 c5d9c78 Android CI 48721105821 / Device QA 48721105834 SUCCESS. Все 9 веток и 5 PR проверены; новых невлитых изменений нет. Этап 0.9.0: WindowHitBounds single parent walk with local clipping (O(depth)), caller-owned scratch for gesture hit tests, shared adapter-slot resolution for desktop/quick grid, bounds and invalid positions checked; one viewport check per edge scroll, skip non-scrollable limits, retain folder-panel precedence; reusable hover runnable with existing 60 ms delay, no redundant hint assignment, recycle cancel event in finally; quick invalid targets not highlighted; one pass slot map + last slot and one orientation read. Android regressions compare previous bounds formula at nested clipped/translated/scrolled views, edge/zero/detached cases. No changed gesture thresholds, no release, physical measurements and CI pending.

### dev.105 — уточнение DP Gestures по обратной связи владельца
Dev.104 Android CI 48722932027 SUCCESS; Device QA 48722932019 выполнялся при начале. Разделены визуальный carousel и releasePhase; Home/Recents не зависят от горизонтального смещения, stationary hold resets on motion >14 dp; carousel preview after configured lift and lateral >=2 dp, continuous scrolling; only distinct downward stroke >=24 dp arms OPEN, upward reversal >=28 dp or new deliberate lateral stroke clears OPEN; normal release remains Home/Recents. No navigation before UP, presented-card safety, permissions, zones and simple modes preserved. RU/EN hints and four added JVM regressions. CI and physical OEM QA pending. No release.

### dev.106 — dock, badge, folder and widget rendering
Dev.105 c243b70 Android CI 48724592660 / Device QA 48724592668 SUCCESS. Все 9 веток и 5 PR проверены; новых невлитых изменений нет. Этап 0.9.0: manual dock direct lookup and early capacity bound; ranked dock streams candidates; skip unused dock stats/IDs; raw preference cache for dock IDs/mode and badge mode, memory-pressure clear; bounded badge strings; avoid identical accessibility description assignments; folder silhouette path built once, panel highlight drawable reused while valid; widget record decoding snapshot caches valid and invalid raw with immutable records, legacy remains live, strict type/identity/ownership checks unchanged; provider label normalized once per sort. JVM and Android regression coverage, physical benchmarks and new CI pending. No release.

### dev.107 — background/system query reductions
Dev.106 fff6004 Android CI 48727056241 / Device QA 48727056258 SUCCESS. Все 9 веток и 5 PR проверены; новых невлитых изменений нет. Этап 0.9.0: independent public battery/alarm sampling (15 s TTL, retry failed reads, clear on signals/lifecycle/consent, expired alarm not retained); source-group checks shared with receiver, no preference reads for empty/irrelevant source; consent participates in data cache key; private permission/keyguard checked every read (short circuit after denial). SystemUsage skips empty/cancelled requests and discards results on interruption/revocation; skip permission query on empty usage snapshot; backup token direct typed read preserves malformed behavior; navigation guards short circuit without altering polling cadence or gesture thresholds. Four new tests; no physical battery measurements; CI pending. No release.

### dev.108 — notification and catalog reductions
Dev.107 f4adbc6 Android CI 48730614146 / Device QA 48730614174 SUCCESS. Все 9 веток и 5 PR проверены; новых невлитых изменений нет. Single-pass badge counts + visible notification count and bounded top 8 stable ranking, no title read for excluded items, local per-refresh label memo, short-circuit sanitized prefix with same UTF-16 boundary, coalesced UI badge refresh, dedup category packages before lookup, empty usage result skips permission query, scan cancellation, cached own package name, fix portrait+landscape root capacity guard. Tests for projection order/count/consent, bounded text and asymmetric root occupancy. Physical benchmarks and CI pending. No release.

### dev.109 — graphics and desktop memory lifecycle
Dev.108 bcec5c6 Android CI 48742312216 / Device QA 48742312138 SUCCESS. Все 9 веток и 5 PR проверены; новых невлитых изменений нет. Этап 0.9.0: release Matrix geometry and buffers on non-Matrix/zero intensity/suspension; keep fixed font design metrics; discard inactive preset/scene gradients, skip creation behind Matrix and video overlay; release public text layouts and font map on suspension/GIF/solid; reset shader and cache keys, deterministic lazy rebuild; discard only detached scroll-grid pool on trim/detach/destroy, remove empty pool queues, retain active widgets/scroll; renderer parity regression and existing widget QA. Video idle retention unchanged; physical memory/latency measurements and CI pending. No release.

### dev.110 — benchmark evidence and stress matrix
Dev.109 code 7f85564: CI 48747281133 SUCCESS, QA 48747281135 API35 FAIL (post-QS/wake Back probe not destroyed); API26 SUCCESS. Docs-only descendant 5ede673 reran CI 48751196455 and QA 48751196432 SUCCESS on both APIs. Failure not reproduced; root cause remains unconfirmed. Keep destruction assertion and add focus/IME/geometry precondition, accepted BACK and diagnostics of touch ownership, generation and probe state.
All 9 branches, 5 PRs checked; no unmerged work. Add APK digest/fingerprint/commit, raw am fields and explicit anomaly flags without outlier filtering; validate status and retained PID; 30s background and return PSS snapshots; tests for missing/restarted samples and 50/200/500/2000 catalog recovery across projection clears. No application behavior change beyond version metadata. Physical QA and energy blocked; CI pending. No release.

### dev.111 — catalog metadata and extraction instrumentation
Dev.110 1f704bc Android CI 48753915159 / Device QA 48753915160 SUCCESS. All 9 branches, 5 open PRs checked, no unmerged work. Actual emulator baseline in docs/benchmarks/DEV110_EMULATOR.md. Reuse per-scan canonical category pairs/localized resources, exact offline labels, platform fallback parity and profile-specific app labels; avoid duplicate package dedup, avoid materialized batch chunks, replace per-byte digest formatting, single-pass stale-file cleanup, stop cancelled metadata projection; split database open/validate/extract, lookup, projection diagnostics and report separate extracted/warm results. Preserve SHA-256 and both schema checks, fsync and atomic replacement. Three new tests plus extraction flag assertions. Physical power/performance pending; no release.

### dev.112 — verified category extraction and I/O phases
Dev.111 e091934 Android CI 48758283576 / Device QA 48758283375 SUCCESS. All 9 branches, 5 open PRs checked, no unmerged work. Actual measurements in docs/benchmarks/DEV111_EMULATOR.md: extraction 817/1750 ms once per API; already extracted median open 4.5/5.5 ms. Keep compressed APK and full catalog. Bounded exact streaming (128 KiB), reject trailing bytes, short/zero reads and digest mismatch before fsync, cancellation before sync/validation/publication, explicit streaming asset mode, reclaim only recognized uncommitted category temporaries under existing process lock, retain last good committed database on extraction failure and unrelated files, separate copy/hash/write, fsync, candidate validation and publish/reopen timings. JVM and Android fault regression and parser coverage. No measured acceleration yet; no release.

### dev.113 — bounded I/O tuning and evidence
Dev.112 1f40756 Android CI 48761207540 / Device QA 48761207510 SUCCESS. All 9 branches and 5 PRs checked, no unmerged work. Actual measurements in docs/benchmarks/DEV112_EMULATOR.md: copy/hash/write 683/1919 ms, fsync 112/67 ms, validation 1/9 ms. 3,456,994 classified packages, 123,985,920 bytes, compressed 50,160,193 bytes, APK 55,769,592 bytes. Advisory space preflight after orphan cleanup, cancellation before candidate creation; no committed data deletion for space. Production buffer remains 128 KiB; bound configurable internal copy buffer, count read operations and thread CPU, test 32/128/512 KiB on exact bundled asset in two counter-ordered rounds (disposable instrumentation only, one temporary file at a time, no cache flush), retain raw logs and reject incomplete/mixed series; tests for bounds/read counts, space and interruption. This adds about six full temporary writes per disposable QA; remove routine trial after evaluating evidence. Do not equate emulator CPU with physical energy. Physical acceptance and frame diagnostics remain open, no release.

### dev.114 — I/O decision and batched gesture regression
Dev.113 53f8c8a Android CI 48763928913 / Device QA 48763929058 SUCCESS. All 9 branches, 5 PRs checked, no unmerged work. Actual six samples/API in docs/benchmarks/DEV113_EMULATOR.md; retain 128 KiB production buffer (lowest observed copy wall and thread CPU medians on both APIs, n=2 per size, no statistical/physical claim). Extra six verified writes per API now opt-in via Device QA workflow_dispatch category_io_trials; regular extraction/copy/schema tests unchanged. Address system integration: replay ordered historical motion samples in MOVE/UP for tap, side and bottom recognizers; bottom uses dispatch uptime to avoid reversing periodic hold clock, render only final state; request carousel cards if final state already OPEN, preserve presented-card/session/permission/ownership gates; diagonal real Home/Recents device checks and batched JVM sequence regressions. Remaining: real HyperOS, battery, API35 frame evidence and physical catalog sizes. No release.

### dev.115 — repair Device QA orchestration and frame observability
Dev.114 2c9f398 Android CI 48766415661 SUCCESS; Device QA 48766415605 FAILURE on both APIs AFTER successful connectedDebugAndroidTest (no observed failed instrumentation tests; optional I/O and special probes skipped). Cause: emulator-runner executes each input line separately; multiline if failed with unexpected EOF expecting fi, so post-instrumentation QA not run. Preserve mandatory steps and existing optional diagnostic warnings in standalone strict bash runner, validate explicit emulator and flags, capture failure diagnostics, stubbed orchestration tests for both options, required-step failure, optional benchmark failure, and physical-device rejection. New bounded Android Window FrameMetrics observer for actual video/Matrix and existing synthetic 2000-entry UI workload; record dropped/invalid/overflow/first-draw counts and drain status, keep separate from gfxinfo, retain reasons for missing gfxinfo rows; parser tests. All 9 branches, 5 PRs checked, no unmerged work. No new physical results, no release.

### dev.116 — search allocation reduction and frame evidence
Dev.115 dca791f Android CI 48769269222 / Device QA 48769269228 SUCCESS, including full orchestration. All 9 branches, 5 PRs checked, no unmerged work. Actual FrameMetrics now available on both APIs, see docs/benchmarks/DEV115_EMULATOR.md. Catalog 2000 retained frame medians 42.95/27.98 ms, n=6/8; max 612.30/467.72 ms, synthetic mixed workload, not attributable to a single search call. Optimize primitive rank scores, pre-sized one-pass index and result lists, lazy per-term transliteration, no duplicate unchanged-term scoring for identical query, no per-char strings, no keyboard builder for unmapped input, immutable exclusion snapshots keyed to current preference identity, no intermediate filter list and single-source result projection reuse. Preserve complete result sets and rank bands, Unicode normalization, source ordering, cached-query limits, privacy and contact cancellation. Reference parity regressions and Android snapshot identity/invalidation tests. No physical speed or power claim. No release.

### dev.117 — paced catalog frame diagnostics
Dev.116 aa6f62b Android CI 48778316362 / Device QA 48778316368 SUCCESS. All 9 branches, 5 PRs checked, no unmerged work. Actual dev.116 baseline docs/benchmarks/DEV116_EMULATOR.md; broad cold 48.078/47.753 ms, mixed frame max 375.07/950.14 ms. Split catalog observations into broad cold/warm, result-list jump, trim-memory + search refresh, paced exact-query updates, folder opening, folder-grid jump; separate UI dispatches for all 40 queries with 120ms settle outside measured synchronous call; preserve exact ranking and virtualization and end-anchor assertions. Record observation interval, missing/duplicate/undrained/partial phases; never interpret absent frames as zero latency. The cache refresh scenario is not an actual new LauncherApps catalog scan. New paced workload is not directly comparable to old batched frame max. No production change except version metadata; no physical acceptance or release.

### dev.118 — on-demand search row projection and view binding
Dev.117 e33f931 Android CI 48780710439 / Device QA 48780710380 SUCCESS. All 9 branches, 5 PRs checked, no unmerged work. Actual seven-phase evidence in docs/benchmarks/DEV117_EMULATOR.md: six phases observed/API, cache refresh no frame callbacks, paced query 79 frames/API, broad warm max 51.41/122.39 ms. Local search row projection over owned immutable entries, lazy per-access App rows, direct entry equality and anchor lookup, source-group concatenation without materialization, fast first-local selection; preserve cross-list structural equality/hash and search order. Avoid redundant icon background/alpha/accessibility/description/scale/padding assignments and equal label writes; never skip actual drawable retrieval or permission checks. Tests cover 2000 rows, equality, mixed group boundaries, anchor/index and empty histories, full ranking existing device QA. Include cache refresh/pacing logs in UI scale report. Physical metrics and actual catalog rescan remain open; no release.

### dev.119 — search end anchor regression
Dev.118 Android CI 48784183714 SUCCESS; Device QA 48784183909 API26 SUCCESS, API35 FAILURE (largeShortcutSearchAndFolderGridRemainVirtualized: Background refresh preserves the final visible search row). Last row was reached before refresh; final state detail unavailable in captured log. Equal-result early return can bypass explicit end retention during pending IME traversal; retain observed end without unnecessary notify/layout. Root cause not conclusively reproduced; preserve strict original test and add state diagnostics and dedicated regression. All other branches integrated, no new work. No release.

### dev.120 — матрица масштабирования сетки папок 50/200/500/2000

Dev.119 Android CI 48792542730 / Device QA 48792542744 SUCCESS; dev.120 commit d53b9af Android CI 48796862917 / Device QA 48796863113 SUCCESS на API26/35. См. фактический отчёт: docs/benchmarks/DEV120_EMULATOR.md. Проверены adapter coverage, bounded attached views, последняя реальная ячейка, synchronous open/scroll request timings, PSS и отдельные Window FrameMetrics. Все четыре размера прошли. Синтетические WEB-ссылки не являются установленными APK. Все четыре папки (2 750 записей) одновременно загружены: PSS process-wide и накопительный, не per-size memory. Request timings не равны presentation latency; Window FrameMetrics — отдельная малая выборка. Физические 50/200/500/2000 APK, OEM/HyperOS и энергопотребление остаются открытыми.

### dev.121 — реальный LauncherApps baseline

Расширяем Device QA измерением фактического личного каталога эмулятора: число видимых пакетов и launchable activities, отдельное время прямого LauncherApps query, первого и повторного ProfileCatalog scan, process PSS и authoritative state. Результат сравнивается с прямым системным перечислением; порогов производительности нет. Отчёт и parser различают этот реальный каталог эмулятора и синтетическую матрицу папок. Это не подмена физических/OEM тестов и не имитация 50/200/500/2000 установленных APK. Новый CI ожидается; без публикации.

### dev.122 — реальный APK и смена компонента каталога

Dev.121 a0080bb: Android CI 48801253696 / Device QA 48801253714 SUCCESS на API26/35. Фактический baseline: [DEV121_EMULATOR.md](docs/benchmarks/DEV121_EMULATOR.md), 23/18 пакетов и 24/19 launcher activities. Все 9 веток проверены; их история входит в активную ветку. Этап 0.9.0: отдельный минимальный APK с двумя launcher aliases, создание и подпись только временным тестовым ключом, строго disposable emulator, запрет перезаписи существующей установки и удаление в QA runner. Фактические системные disable/enable основного alias, повторное сканирование и проверка live launchability, идентичности пакета и production primary-icon comparator; отчёт о смене/восстановлении, явная отметка тестового APK в baseline. Это не доказательство обработки package callback в UI или реальные 50/200/500/2000 APK. Новые CI и физическая приёмка ожидаются, без релиза.

### dev.123 — исправление реального APK fixture и диагностика переходов

Dev.122 db7d162 Android CI 48804043326 SUCCESS; Device QA 48804043318 FAILURE на API26 и API35: единственный failing test installedFixturePrimaryComponentChangesAndRecovers, после pm disable опрос 15 секунд всё ещё видел Alpha и Beta. Вывод shell не был доступен в исходном assertion; вероятная причина подтверждается ограничением PackageManagerService для shell на изменение компонентов не-test-only пакетов (AOSP android16-release, аналогичный guard на прежних версиях). Новый отдельный fixture android:testOnly=true, adb install -t, проверка FLAG_TEST_ONLY и фактического component enabled state, немедленный fail с выводом команды, прямой LauncherApps query дополнительно к полной выборке, восстановление исходного default-state и сохранение исходной ошибки при сбое cleanup. Stub regression проверяет manifest и -t. Строгие assertions и emulator guard не ослаблены; production manifest, permissions и signing неизменны. Все 9 веток и 5 открытых PR проверены; дополнительных невлитых изменений нет. Dev.123 CI ожидается; физические 50/200/500/2000 APK, OEM/HyperOS и батарея остаются открытыми. Без релиза.

### dev.124 — совместимость QA fixture API26/35 без shell mutation

Dev.123 6032f71 Android CI 48808399862 SUCCESS; Device QA 48808399986 API35 SUCCESS (disable 71 ms, restore 47 ms, 19 пакетов / 21 activity с fixture), API26 FAILURE (одиночный installedFixturePrimaryComponentChangesAndRecovers, pm disable stdout пустой, expected state 2 actual 0; baseline 24/26). Флаг testOnly присутствовал; конкретная причина старого shell отказа не доказана. Заменяем код-free APK на ephemeral testOnly APK с минимальным receiver и собственным UID, меняющим только свой фиксированный Alpha через штатный PackageManager.setComponentEnabledSetting. Явный ordered broadcast, permission DUMP на receiver, проверка emulator/user0/testOnly, whitelist состояний disabled/default, проверка отказа неправильных action/state, acknowledgement и независимого PM state, прямого/полного LauncherApps, identity/icon delta; отсутствие root и сохранение cleanup. Изолированная сборка javac/d8/zip/zipalign/sign/verify; guard и fail-fast host tests, логи переходов даже при отсутствии PASS. Никаких изменений production manifest или разрешений. Все 9 веток/5 PR синхронизированы; no release. Новый CI и физическая приёмка ожидаются, далее реальная матрица приложений и UI package callbacks.

## 0.1.5 — подготовка стабильного выпуска (125)

По явному указанию владельца объединяется проверенная линия dev.62–124. Все 9 веток проверены сравнением ancestry: `1a4f7dc` содержит `main` и все остальные heads, включая 5 открытых PR, без дополнительных невлитых коммитов. Dev.124: [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48812248269) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48812248108) SUCCESS (API26/35). Сохраняются существующий ключ и все gate, версия 125 и двуязычные release notes. Новый SHA требует собственного Android CI, Device QA и production upgrade 0.1.4/0.1.1/dev.56–58 на обеих API. Не считать выпуск завершённым до появления stable release. Физические OEM/HyperOS, TalkBack, SAF/Doze, installer UI, батарея и реальные каталоги 50/200/500/2000 остаются в плане до 1.0.

## 0.1.6-dev.126 — реальные package callbacks и иконки поиска

0.1.5 `32e3f6a`: Android CI 48828806628, Device QA 48828806636, signed release 48830811314 SUCCESS; опубликован APK 50 629 427 байт, владелец подтвердил успешную установку. Открытых PR нет, прежние ветки интегрированы. Исправлен пропуск rebind равных search rows после изменения icon cache; scoped APP/PINNED invalidation, FULL fallback, сохранение anchors, отсутствие rebind для WEB/несвязанных пакетов. Тестовый APK с одинаковыми label и разными drawable; реальный видимый поиск при disable/default-state без вызова refresh вручную, сравнение пикселей и логической строки, cleanup. Новые проверки ожидаются, далее UI callbacks при смене доступности и реальные большие каталоги. Без релиза.


## 0.1.6-dev.127 — интеграция двух линий QA каталога

Main `1658a0d`: Device QA 48836952107 SUCCESS, Android CI 48836952102 FAILURE на проверке release-notes.json (код версии 126 отсутствовал). PR #8 `9e3c886`: CI 48836504503 и Device QA 48836504379 SUCCESS. Объединены обе линии истории, исправление rebind равных search rows, двуязычные notes и оба сценария реального открытого поиска. Изолированный fixture содержит Alpha/Beta с одинаковым label и разными drawable, Gamma с иным label; фиксированные Alpha/Beta меняются только собственным UID с прежними guard, Gamma остаётся доступен. Проверяются пиксели, неизменный запрос и Entry, смена названия и возврат, восстановление состояния, реальные direct/full scans, новые и исторические форматы отчётов. Новый exact-SHA CI ожидается, физические сценарии и масштаб реальных каталогов остаются открытыми. Без публикации.


## 0.1.6-dev.128 — стенд установленных APK

Dev.127 `b5ac544`: Android CI 48839941851 / Device QA 48839942274 SUCCESS; PR #8 объединён, открытых PR и новых веток нет. Этап 0.9.0: после обычных device tests отдельный guarded стенд устанавливает 50 distinct code-free testOnly APK с уникальными package IDs и одним launcher activity каждый; 200/500/2000 — opt-in через workflow_dispatch. Три независимых sample на baseline/installed/recovered, сравнение direct LauncherApps и полного ProfileCatalog, точное число и ID fixture, flags/labels, PSS инструментации, wall time установки, fail-fast и проверенная очистка только собственных попыток. Нет подмены физического каталога, батареи, UI latency или реальных сторонних APK. Новое CI ожидается, без релиза.


## 0.1.6-dev.129 — исправление стенда API35

Dev.128 `a479247`: Android CI 48845954599 SUCCESS, Device QA 48845954595 FAILURE (API26 SUCCESS; API35 FAILURE). На API26 реально установлены 50 дополнительных APK, каталог 23→73→23, cleanup подтверждён. API35 после успешного первого incremental install вывел `Install command complete in 94 ms` после `Success`; проверка tail ошибочно вернула failure. Исправление проверяет код возврата и точную строку Success только текущей команды, отклоняет Failure, отключает incremental install, записывает идентификатор пакета и отдельный вывод, изолирует samples по run ID, сохраняет строгую сверку состава и очистку. Host regressions: trailing output, missing acknowledgement, false success, stale records, partial failure. Реальные замеры dev.128: [DEV128_INSTALLED_CATALOG.md](docs/benchmarks/DEV128_INSTALLED_CATALOG.md). Новый exact-SHA CI ожидается; далее 200/500/2000 и HOME/UI measurements. Без релиза.


## 0.1.6-dev.130 — реальный поиск при увеличенном каталоге

Dev.129 `7e9b884`: Android CI 48849213222 / Device QA 48849213168 SUCCESS на API26/35. 50 APK успешно установлены и удалены на обеих системах. Фактические данные: [DEV129_INSTALLED_CATALOG.md](docs/benchmarks/DEV129_INSTALLED_CATALOG.md). Новый отдельный instrumentation probe открывает HOME и реальный APPS search, проверяет точный набор ID без дубликатов, повтор запроса, ограничение attached Views, scroll и bind последней строки, точный поиск по label. Время синхронных запросов и ожидания готовности отмечены отдельно, PSS всего инструментационного процесса. Сохраняет исходный workspace/mode в finally; host cleanup обязательный. Запуск 200 дополнительных APK на обеих API по commit marker [catalog-scale-200], обычно 50. 500/2000 и физические устройства остаются открытыми. Новый CI ожидается.


## 0.1.6-dev.131 — профилирование установленного поиска

Dev.130 `336ef95`: Android CI 48852622311 / Device QA 48852622191 SUCCESS на API26/35, 200 дополнительных APK, каталог 223/218, последняя строка и очистка подтверждены. Реальные замеры [DEV130_INSTALLED_CATALOG.md](docs/benchmarks/DEV130_INSTALLED_CATALOG.md). На API35 единичный warm 67.799 ms и narrow 53.458 ms — не доказательство стабильной деградации. Новая опциональная main-thread instrumentation-only фазовая диагностика (без query logs; не читает nanos без наблюдателя) разделяет matching/index lookup, projection/exclusions, publish/adapter. Пять повторов broad/narrow после первоначальных проверок; строгий exact-ID и layout, единичный callback, сумма фаз не превышает request, host требует 10 уникальных записей. Разовый marker [catalog-scale-500] повышает нагрузку текущего CI; штатный 50, manual input priority. 2000 и реальные разнообразные APK/OEM/battery остаются открытыми. Новый CI ожидается.


## 0.1.6-dev.132 — стабилизация проверки папки

Dev.131 `3bfe274`: Android CI 48855788406 SUCCESS; Device QA 48855788474 FAILURE (API26 SUCCESS, API35 FAILURE). API26 500 installed fixtures, exact search and all 10 samples passed; API35 failed earlier syntheticFolderGridScaleMatrixRemainsVirtualized, `Last real folder item 50 is bound`. Exact cause unproven; eliminate unrelated search/IME setup, identify correct adapter by final entry ID, verify actual visible cell geometry, retry selection on settled target adapter within original deadline (500 ms pacing), log state even if earlier search benchmark succeeded. Do not waive last-cell or virtualization assertions. Evidence [DEV131_INSTALLED_CATALOG.md](docs/benchmarks/DEV131_INSTALLED_CATALOG.md). Repeat 500 on both APIs before 2000; no search optimization claim based on cache-hit-only samples. New CI pending.


## 0.1.6-dev.133 — максимальный масштаб и фазовая диагностика каталога

Dev.132 `05cf0c5`: Android CI 48860947809 / Device QA 48860947799 SUCCESS на API26/35. 500 APK и все синтетические сетки успешно проверены, exact search/cleanup, все 10 UI samples. [DEV132_INSTALLED_CATALOG.md](docs/benchmarks/DEV132_INSTALLED_CATALOG.md). Повторные запросы быстры; отдельные вызовы LauncherApps и scan не дают причинного разложения. Добавить opt-in ScopeTiming внутри того же scan: platform query, grouping, sort, publish, residual; observer только для успешной scope, ordinary scan без чтения часов. Строгие assert scope/phase sum и host evidence. Разовый marker [catalog-scale-2000] выбирает 2000 на обеих API и 180 min budget; стандартный 50. 2000 не считается подтверждённым до CI. Физические/OEM/battery остаются открытыми.


## 0.1.6-dev.134 — сокращение повторных сканирований

Dev.133 `5b2ecaf`: Android CI 48865746985 / Device QA 48865747105 SUCCESS API26/35, 2000 реальных APK на каждой, exact search/cleanup. [DEV133_INSTALLED_CATALOG.md](docs/benchmarks/DEV133_INSTALLED_CATALOG.md). Platform query dominates in-scan costs (median API26 68.065/77.169 ms, API35 260.180/275.708 ms); avoid redundant full queries rather than optimize negligible sorting. Personal additions/changes/available events only: 120 ms quiet, 500 ms hard deadline, immediate dirty/icon invalidation, direct/critical refresh cancels batch, stale worker preserves invalidation and waits only for existing bounded window. Removal/unavailable/secondary/explicit refresh unchanged. Eight deterministic policy regressions; actual savings and live burst acceptance pending; normal CI 50. Next: measure actual callback bursts with controlled fixture and retain periodic safety reconciliation; physical OEM, TalkBack, battery remain open.


## 0.1.6-dev.135 — восстановление позиции поиска

Dev.134 `9313ed3`: Android CI 48877122333 SUCCESS; Device QA 48877122353 FAILURE (API26 passed including 50 installed APKs, API35 failed largeShortcutSearchAndFolderGridRemainVirtualized: Background refresh preserves the final visible search row). Live fixture icon and label transitions passed on API35; all synthetic folder sizes passed. Job log omitted before/immediate/after refresh anchor state. Exact trigger and relationship to batching not proven. Production SearchResultList observes end at scroll completion, posts recovery outside layout instead of relying on requestLayout in onLayout, bounds retries to 3 per loss, cancels on explicit query/touch/scroll/keyboard/detach. Strengthen settled pre-refresh assertion and new-query reset regression, preserve original post-refresh assertion; report all anchor phases on failure/success. No timeout increase, no weakened checks. New CI pending; actual package-event burst measurements deferred until green.


## 0.1.6-dev.136 — реальные серии пакетных событий

Dev.135 `7aef6ed`: Android CI 48879725462 / Device QA 48879725425 SUCCESS API26/35; last visible row 1999 remained bound before/immediate/after cache refresh, no repair required in those runs; both live icon/label checks and 50 installed APK scale passed. Dev.136 adds optional CatalogRefreshTrace, captures actual scan invocation on worker and counts delivered package callbacks, eligible/merged requests, published/discarded scans. Disable and restore eight fixed test-only packages during open APPS query; exact set, all target callbacks, settled state and scan accounting required. No forced rescan. Original PM states restored in finally and host removes only run-owned APKs. Two run-scoped records mandatory. Real enable/disable, not measured installation throughput or controlled A/B baseline; no guaranteed scan reduction or power claim. New CI pending. Physical OEM, accessibility and battery remain open.


## 0.1.6-dev.137 — исправление команд стенда

PR #9 dev.136 `2b02284`: Android CI 48884083959 SUCCESS; Device QA 48884041684 FAILURE on API26 (150333055603) and API35 (150333053943). Baseline/installed 50 APK enumeration passed; failure in shellState, stack points to finally restoration, output only first package default, no DP_BURST_OK. UiAutomation argv invocation does not interpret &&; cleanup masked initial failure. Replace chained commands with individual pm calls, exact package acknowledgement and PM state check. Restore all changed fixtures even if one restoration fails; preserve primary error with suppressed cleanup. Capture run-scoped partial logcat on failed instrumentation, host regression for failure cleanup, three trace tests. No real event_burst records (host stub records are not measurements). Keep main dev.135 green; PR update pending new checks. Actual scan reduction and physical power unmeasured.


## 0.1.6-dev.138 — настройка группировки и контрольное сравнение

Dev.137 `ee5f9e8`: PR #9 Android CI 48886564524 and Device QA 48886564497 SUCCESS both APIs; merged `8c13d9b`. [DEV137_CATALOG_BURST.md](docs/benchmarks/DEV137_CATALOG_BURST.md). Actual 8 callbacks each phase: API26 6/7 scans disable/restore, API35 1/2 scans. API26 command intervals roughly 120–200 ms, often exceeding 120 ms quiet window. Tune quiet to 240 ms, hard deadline 500 unchanged. New immediate test reference only while attached trace, no persistent switch. Same 8 packages, both modes, counterbalanced API order, exact state/IDs/callback accounting required, four mandatory records. No performance threshold or energy claim. Next assess same-run reference and tuned window; physical OEM/accessibility/battery remain open. New CI pending.


## 0.1.6-dev.139 — ранняя отмена устаревшей обработки

Dev.138 `659277f`: Android CI 48889608034 / Device QA 48889608272 SUCCESS API26/35. [DEV138_CATALOG_COMPARISON.md](docs/benchmarks/DEV138_CATALOG_COMPARISON.md). Immediate/batched scans 16/10 API26 (-37.5%), 13/3 API35 (-76.9%); API35 total elapsed 963/2052 ms, API26 4882/4531 ms. Retain 240 ms quiet / 500 ms cap. API26 batched 6 discarded results: invalidate atomic CatalogScanEpoch on actual dirty events, check after platform query, category open/query, each metadata item and before usage; do not interrupt platform query or extraction. Typed supersession is expected, preserves icon changes and existing scheduling/gesture/profile safety. Final UI guard remains. Trace actual metadata start/completion and early abort, strict accounting; four epoch tests and trace test. New CI pending. No power or new CPU saving claim; physical OEM/accessibility/battery remain open.


## 0.1.6-dev.140 — отмена до системного запроса и CPU-диагностика

Dev.139 `2646813`: Android CI 48892346849 / Device QA 48892346964 SUCCESS both APIs. [DEV139_CATALOG_EPOCH.md](docs/benchmarks/DEV139_CATALOG_EPOCH.md). API26 immediate/batched scans 16/4; API35 12/2. API35 immediate 4 early aborts before metadata. Retain 240/500 window. Worker is shared serial executor: check epoch before icon preparation, after primary icon load, between individual packs, before platform scan. Capture preparation in Result, route typed supersession through original UI invalidation/scheduling guard. Trace attempts vs actual scans, pre-scan skips, worker CPU and wall durations (opt-in only); unavailable CPU samples explicit. Accounting attempts=published+discarded and attempts=scans+pre_scan_skipped in successful fixture run, two unit regressions. No measured pre-scan skips or CPU savings yet; physical OEM/accessibility/battery remain open. New CI pending.


## 0.1.6-dev.141 — ограниченная обработка категорий

Dev.140 `5c0ec5e`: Android CI 48894688147 / Device QA 48894688259 SUCCESS both APIs. [DEV140_CATALOG_CPU.md](docs/benchmarks/DEV140_CATALOG_CPU.md). Same-run worker CPU immediate/batched API26 94.335/24.609 ms (-73.9%), API35 57.206/11.899 ms (-79.2%); two pre-scan skips API35 immediate. Continue memory/CPU work: replace full distinct list with deduplication set and reusable 128-entry batch. Check epoch before/after each batch, during long duplicate input, and before fallback single queries, outside SQL exception handling. Keep immutable confirmed cache entries from completed batches; never cache unvisited misses or publish partial catalog. Six pure tests and two real database tests, exact existing parity preserved. No new RAM/CPU measurement claimed. New CI pending; physical QA/accessibility/battery remain open.


## 0.1.6-dev.142 — переиспользование категорий и измерение кеша

Dev.141 `9a293e5`: Android CI 48897818156 / Device QA 48897818119 SUCCESS API26/35; 50 actual APKs and exact live transitions. [DEV141_CATALOG_STREAM.md](docs/benchmarks/DEV141_CATALOG_STREAM.md). Add bounded pool of immutable OfflineCategory values (max 64, <= package cache capacity), full key/en/ru equality, same generation only, clear on cache clear/replacement, no repopulation by stale reads. Keep DB validation/open/close unchanged. Three cache regressions. Separate installed classification probe cold/warm after enumeration samples; actual package IDs plus F-Droid positive control, strict independent single-query parity after clearing cache, exact cold batch count and warm zero SQL within capacity. Log distinct value/object counts, SQL, thread CPU validity/time, wall, Java heap and process PSS snapshots (not isolated allocation or causal RAM delta). Host requires two run-scoped records; stub regression updated. One-time [catalog-scale-500], ordinary 50/manual priority. New CI pending; physical battery/OEM/accessibility remain open.


## 0.1.6-dev.143 — приоритет обновлений и максимальный масштаб

Dev.142 `f3dd099`: Android CI 48900530574 / Device QA 48900530545 SUCCESS API26/35; 500 actual fixtures exact search/cleanup and classification. [DEV142_CATEGORY_SCALE.md](docs/benchmarks/DEV142_CATEGORY_SCALE.md). Cold/warm 16.274/1.772 ms API26, 11.590/1.124 ms API35, zero warm SQL; 23 matches/9 identities and 18/7. No isolated heap savings proven. Fix pending immediate refresh priority: move pending state into CatalogRefreshBatch, stale worker restarts if deferred request exists even if newer window opened; timer clear never clears deferred request, worker start consumes it. Four deterministic priority tests. Lazy batch hit/pending collections, shared empty map for all-negative warm/cold, same exact validation/cache generation; two SQLite cache regressions. One-time [catalog-scale-2000] to validate full catalog, warm SQL and live burst; normal 50/manual priority; 180 min budget. New CI pending. Physical OEM/accessibility/battery remain open.


## 0.2.0-dev.144 — встроенная интернет-выдача

По указанию владельца 12 декабря 2026 остановить микрооптимизации; dev.143 `d0b0e53` Android CI 48904203801 / Device QA 48904204097 SUCCESS. Реализовать этап 0.2.0: SearXNG documented JSON POST (https://docs.searxng.org/dev/search_api.html), user-selected trusted HTTPS endpoint, disabled until configured, no bundled keys, public shared instance or paid service. Native rows in web/full, title/domain/snippet, explicit submit, unchanged external providers, 10 results, 256 KiB cap, bounded worker, no automatic network on typing/restore/refresh, stale result cancellation, HTTP errors/429/empty fallback, RU/EN, long-press exclusion. Endpoint device-local; no results persisted by feature. Unit/pseudo transport/native UI tests; no live endpoint configured, no real internet acceptance yet. New CI pending; do not claim end-to-end live service or release.


## 0.2.0-dev.145 — подключение и диагностика веб-поиска

Dev.144 `992d23f`: Android CI 48913289141 / Device QA 48913289158 SUCCESS API26/35. Add explicit test connection in server configuration with fixed public query SearXNG, no address save or personal query. Cancel on edit/dismiss/pause; same bounded worker and token guard. Native cancel action keeps query, stale result ignored, retry/browser fallback. Distinguish HTTP 401/403, redirect, TLS, timeout, malformed/oversize JSON, 429 and generic errors. Localized messages; added state/transport tests and expanded native UI cancel/403 regression. No remote endpoint provisioned, live HTTPS service acceptance still open. New CI pending.


## 0.2.0-dev.146 — действия веб-выдачи и реальный TLS-стенд

Dev.145 `d2f4969`: Android CI 48916231174 / Device QA 48916231204 SUCCESS API26/35. Native result rows separately render title/domain/snippet with a dedicated recycled view type; long press copy link or save as existing web shortcut in New, explicit only, workspace lock/duplicate/transaction rules retained. Localized errors. Extend UI binding regression. Three Android loopback TLS tests: actual form POST and JSON with fixture-only trust and standard hostname verification, default trust rejects self-signed fixture, real redirect not followed. Public test-only key and certificate in androidTest; no production trust changes, no remote server/dependencies. Live SearXNG upstream still open. New CI pending.


## 0.2.0-dev.147 — повтор выдачи и проверка ответа

Dev.146 `9fd0446`: Android CI 48917884621 / Device QA 48917884663 SUCCESS; все 10 дополнительных веток — предки, открытых PR нет. Явное повторение поиска после результата, в том числе если все ссылки скрыты; первый видимый результат остаётся приоритетным. Проверка объявленных media type, content encoding и размера до чтения, строгий UTF-8, опциональный BOM, отказ при лишних данных после JSON и raw control characters. Существующий лимит, fallback, отсутствие автоматических запросов и стандартное TLS доверие сохранены. Android transport/parser и native repeat regressions; новый CI ожидается. Следующий функциональный блок — подтверждение совместимости реального SearXNG и обработка частичной выдачи upstream. Внешний сервер не настроен; физическая приёмка отдельно. Без публикации.


## 0.2.0-dev.148 — частичная веб-выдача

Dev.147 `2c48966`: Android CI 48924308155 / Device QA 48924308128 SUCCESS; 10 дополнительных веток неизменны, открытых PR нет. Используется поле unresponsive_engines из upstream SearXNG (https://github.com/searxng/searxng/blob/master/searx/webutils.py, get_json_response/get_translated_errors). Непустой массив — предупреждение, отсутствие/неизвестный тип не доказывают полноту. Типизированный ответ, отдельные состояния partial results/empty, сохранение ссылок и приоритета Enter, повтор и браузерный fallback, предупреждение в проверке подключения, отсутствие хранения сырых сообщений и имён поисковых систем, RU/EN, регрессии состояния, транспорта, локального TLS и UI. Лимиты и отмена сохранены. Новый CI ожидается; внешний SearXNG не развёрнут. Следующий функциональный блок — подсказки/уточнение запроса из API, только по явному действию. Без публикации.


## 0.2.0-dev.149 — уточнения веб-запроса

Dev.148 `02c84f6`: Android CI 48931554107 / Device QA 48931554105 SUCCESS; 10 дополнительных веток неизменны, открытых PR нет. Используются массивы corrections и suggestions из upstream SearXNG (https://github.com/searxng/searxng/blob/master/searx/webutils.py). До 64 элементов на массив, 6 видимых уточнений, 160 символов, приоритет исправлений, дедупликация без регистра и исключение исходного запроса. Запрет прямых URL, известных локальных команд, управляющих/format символов и многострочного ввода. Привязка к текущему запросу и очистка при отмене/ошибке; уточнения доступны даже без ссылок или при частичной выдаче. Нажатие только заполняет поле; новый сетевой запрос требует отдельной команды, Enter не выбирает подсказку автоматически. RU/EN, JVM/transport/UI regression. Новый CI ожидается; внешний SearXNG по-прежнему не настроен. Следующий блок — явная пагинация и дедупликация страниц с сохранением результатов при сбое. Без публикации.


## 0.2.0-dev.150 — постраничная веб-выдача

Dev.149 `7e3b9f2`: Android CI 48935537047 / Device QA 48935537085 SUCCESS; 10 дополнительных веток неизменны, открытых PR нет. Явная загрузка следующей страницы через документированный pageno (https://docs.searxng.org/dev/search_api.html), максимум 5 страниц по 10 принятых ссылок и 50 в памяти. Стабильный порядок, дедупликация по URL до лимита страницы и повторно при объединении, сохранение предыдущих ссылок/уточнений при ошибке и ручной отмене дополнительной страницы, повтор того же pageno, изоляция токена и query/language, остановка при пустой/повторной странице или cap, Enter не загружает страницу автоматически, RU/EN, JVM/transport/UI regression. Сервер может вернуть больше 10 результатов или игнорировать пагинацию; полнота не гарантируется. Новый CI ожидается. Внешний сервер не настроен. Следующий блок — пользовательские параметры периода поиска и безопасного поиска, сохранение локальных настроек и проверка API. Без публикации.


## 0.2.0-dev.151 — параметры веб-поиска

Dev.150 `cc2b4f9`: Android CI 48944321798 / Device QA 48944321846 SUCCESS; все 10 дополнительных веток неизменны, открытых PR нет. Настройки SearXNG time_range (any/day/month/year), safesearch (0/1/2), стабильные enum ID, fallback any/moderate, сохранение вместе с endpoint только по OK, локализованные селекторы и сводка. Probe сохраняет default независимо от черновика. Параметры входят в identity запроса, фиксируются для каждой страницы и retry/cancel, отсечение старой выдачи после изменения, защита callback. Browser fallback не меняется. JVM/transport/UI regression, документация и ограничения API: поддержка зависит от движков, это не локальная фильтрация или гарантия защиты. Новый CI ожидается; внешний сервер не настроен. Следующий функциональный блок — доступные категории веб-поиска с поддержкой API и понятным отображением. Без публикации.


## 0.2.0-dev.152 — категории веб-поиска

Dev.151 `d8d2f5e`: Android CI 48947432761 / Device QA 48947432840 SUCCESS; 10 дополнительных веток неизменны, открытых PR нет. Семь фиксированных categories (general/news/images/videos/music/science/it), настройки и быстрый выбор из выдачи, локальное сохранение, default general, очистка предыдущей сессии без запроса при смене, Enter не выбирает категорию, параметры всех страниц согласованы. Дополнительная маркировка фактической категории и календарной даты из pubdate/publishedDate только при наличии валидного значения. RU/EN, JVM/transport/UI regression. Сервер определяет доступность категорий; изображения/видео/музыка представлены безопасными ссылками, не миниатюрами/плеером. Отдельных сетевых загрузок нет. Новый CI ожидается; внешняя приёмка SearXNG не проведена. Следующий блок — отдельный экран настроек/фильтров непосредственно из поиска, улучшение UX переключения и проверка сценариев подключения. Без публикации.


## 0.2.0-dev.153 — единые фильтры веб-поиска

Dev.152 `a4da42d`: Android CI 48950429129 / Device QA 48950429110 SUCCESS; 10 дополнительных веток неизменны, открытых PR нет. Единый диалог category/period/safe прямо из выдачи, локализованная сводка, черновик с применением/отменой/сбросом, отсутствие запроса и сохранения при отмене, no-op при неизменных параметрах. Общие контролы и запись настроек для обеих точек входа. Прямой вход в setup при отсутствии адреса и из фильтров, сохранение browser fallback и приоритета Enter. Диалог подключения временно владеет cancel hook и возвращает его при закрытии; вход из поиска сбрасывает предыдущую сессию. Regression reset/cancel/apply/no-op, отсутствующего endpoint, неизменного числа запросов. Новый CI ожидается, внешний SearXNG не настроен. Следующий блок — реальная приёмка SearXNG на операторском тестовом сервере, конфигурация и документация воспроизводимого тестового стенда. Без публикации.


## SearXNG contract QA — после dev.153

Dev.153 `bb5b17a`: Android CI 48954393443 SUCCESS, Device QA 48954393357 SUCCESS (перепроверено перед коммитом). Не меняем APK/versionCode и не запускаем новый device QA только ради стенда. Добавлен отдельный GitHub-hosted workflow SearXNG contract QA, реальный upstream SearXNG в изолированной сети с локальным JSON engine fixture, один официальный образ для двух контейнеров, фиксация ID/digest/version, ограниченный startup, JSON/UTF-8/POST/категории/пагинация/фильтры/пустая выдача/ошибка upstream, очистка временных ресурсов. Тесты стенда ещё не выполнены в данной среде (Docker отсутствует), результат workflow не подменяет Android HTTPS приёмку. Следующий блок — устранение выявленных несовместимостей и опциональная приёмка операторского HTTPS endpoint с Android, без публикации релиза.


## SearXNG contract QA — устранение InvalidSchema

`2554440`: Android CI 48955578691 SUCCESS; SearXNG contract QA 48955578737 FAILURE; self-test и синтаксис SUCCESS, Granian слушает 8080, обращения JSON engine к dp-upstream:8765 завершаются curl_cffi InvalidSchema. Официальное описание enable_http подтверждает HTTPS-only по умолчанию. Включён HTTP только для двух fixture engine на internal Docker network (production Android TLS не меняется), образ закреплён по фактическому digest ghcr.io/searxng/searxng@sha256:90a1434f9681b174675c183054238a37c55da9dac86bd4b0cec14045093eac4b, локальные proxy headers, readiness без повтора поисковых тестов, расширенная диагностика, проверка page 5/year и структуры ошибки. Внешняя сеть по-прежнему недоступна контейнерам. Все прежние assertions сохранены. Новый CI ожидается. Следующий блок — после зелёного contract QA сквозная Android HTTPS приёмка с доверенным сервером. Без изменения APK и публикации.


## SearXNG contract QA — Android HTTPS integration

`5bbd575`: Android CI 48957164424 SUCCESS; contract QA 48957164442 SUCCESS (8 PASS lines: self-test, readiness, general, Russian/day/strict/page 2, news/month/off, page 5/year, empty, upstream failure). Версия образа 2026.12.12-01a122555, digest прежний. Добавлены loopback TLS bridge с ограниченным POST, эфемерный сертификат, adb reverse только disposable emulator, проверка стандартного недоверия и test-only trust, настоящий EmbeddedWebSearch с SearXNG, проверка UTF-8, категории/фильтров/пагинации, дедупликации, empty/partial, обязательный marker и failure propagation, очистка и QA reports. Интегрировано в существующий API35 Device QA без дополнительной Gradle сборки, API26 продолжает обычные тесты. APK production не меняется. Новый CI ожидается. Следующий блок — по результатам сквозного теста завершить серверную приёмку и проверить пользовательские сценарии на физическом устройстве. Без публикации.


## SearXNG Android QA — исправление orchestration preflight

`7058f41`: contract QA 48958477337 SUCCESS; Device QA 48958477357 FAILURE на API26/35 до эмулятора, bash -n scripts/test-device-qa-run.sh:81, повреждённые кавычки/конец строки в новом stub-блоке. Android CI 48958477354 ещё выполнялся на момент проверки. Исправлен синтаксис без удаления assertions, расширены сценарии enabled/disabled/failure/order, обязательный preflight перед Gradle. Добавлены реальные loopback TLS тесты прокси (default trust, точная форма POST, ошибки 400/404/415/429, лимит ответа) в contract QA; переустановка уже собранных debug/test APK после AGP, проверка Success и отсутствия устаревших отчётов. Без дополнительной сборки и изменения production. Новый CI ожидается; сквозной Android marker пока не получен. Следующий блок — проверить реальную Android HTTPS интеграцию.

## SearXNG Android QA — Maven Central rate limit and shared dependencies

`45b0105`: Android CI 48958854449 SUCCESS; SearXNG contract QA 48958854477 SUCCESS; Device QA 48958854429 API26 SUCCESS, API35 FAILURE before any Gradle task: root-project classpath resolution received HTTP 429 from repo.maven.apache.org. All 11 branches checked by ancestry; no open PR or missing work. Shared Gradle 8.13 dependency seed from successful main Android CI (version-independent fingerprint, excludes locks and gc.properties) restored read-only by device jobs; existing Gradle cache retained. Bounded 30/90 second recovery only for pre-task Maven Central classpath 429, never retry failed tasks/tests. Android HTTPS fixture additionally requires disposable emulator/user0 and checks year/page5, exclusion parity and no partial flag for duplicates. Host regression and exact new CI required. No APK version or production trust change, no release.

## 0.2.0-dev.154 — retry partial pagination and operator HTTPS acceptance

`2029991`: Android CI 48961109930 SUCCESS, SearXNG contract QA 48961109937 SUCCESS; shared Gradle cache seed saved and host regression PASS. Device QA 48961109947 still executing at the start of this iteration; no other unmerged branches or PR. Partial extra page with no new URLs (including duplicate-only) no longer exhausts pagination or consumes page budget; previous committed results/refinements/partial warning retained, explicit retry same page with filters and localized page warning, stale completion and cancellation guards preserved. Complete duplicate-only page still ends pagination; 5-page/50-link bounds remain. Three JVM regressions and extended real Activity fixture. Separate opt-in operator endpoint instrumentation and local host runner, ordinary Android TLS trust, fixed non-personal queries, no install/cleanup or configuration mutation, bounded requests and no automatic retry. Stub test guards and marker propagation. Real operator endpoint and physical UI acceptance remain open. No release. New CI pending.

### dev.154 — изоляция отрицательного сценария реального SearXNG

`2029991` Device QA 48961109947 API35 FAILURE после обычных Android instrumentation (191 тест, 6 пропусков на последнем progress, 0 failures) и всех семи проверок серверного контракта: bridge preflight не нашёл positive fixture URL сразу после намеренного upstream 503. Не считаем доказанной внутреннюю причину, вероятна suspension движка. Разделены positive/full фазы: standalone сохраняет точную проверку failure metadata, Android выполняет negative последним через TLS; мост проверяет уникальную строку, отсутствие engine errors, query/filter. Добавлена регрессия порядка фаз. PR #10 сохраняет main и его CI; обновление PR отменяет устаревшие проверки этой же ветки. Общий Gradle seed теперь также используется Android CI. Новый CI ожидается.

## 0.2.0-dev.155 — native UI with real SearXNG

PR #10 `203ac35`: Android CI 48962208550 SUCCESS, Device QA 48962208539 SUCCESS on API26/35, actual `DP_SEARXNG_ANDROID_PASS` and bridge positive PASS; shared Gradle cache restored/enabled by all three jobs. Verified clean ancestry, integrate tested dev.154 and the next batch without a release. New localized page number (including retry), only next committed page is actionable, old page row cannot initiate a different page; correction priority across pages, stable deduplication and six-item bound. JVM regression for page budget/retry/cancel and correction promotion, UI label regression. Extend real isolated TLS lab with existing real HomeActivity gesture helper: type without sending, explicitly submit Russian text with news/month/strict, check real rendered title/domain/snippet, page 2 and preserved options, local refresh no network, query replacement and empty fallback. Only test-only trust injected; no production trust changes. Require distinct native UI marker and original transport marker; intentional upstream error stays last. New CI pending. Physical and operator endpoint acceptance remain open. Next: physical UI checklist and actual operator-owned server when available; no public endpoint assumed.

## 0.2.0-dev.156 — contact search reliability

`8db899b`: Android CI 48966667891, Device QA 48966667856 (API26/35), SearXNG contract 48966667853 SUCCESS; actual `DP_SEARXNG_ANDROID_UI_PASS` and `DP_SEARXNG_ANDROID_PASS`, shared cache restored. All 12 branches integrated, no open PR. Next 0.2.0 block: distinguish null provider cursor, permission changes and bounded scan truncation from successful empty result; exact 20k scan plus one lookahead, no cursor.count, cancellation and closure on all paths; preserve ranked visible hits, manual retry for provider failure, explicit contacts/ empty and short hints, disable non-action status rows, block implicit web fallback for incomplete contact scan where contacts precede web, RU/EN and provider/MatrixCursor/UI projection regressions. Real operator/physical acceptance remains open. New CI pending. No release.

## 0.2.0-dev.157 — explicit contact result expansion

`f1a64fb`: Android CI 48971279338 and Device QA 48971279349 SUCCESS on both APIs, real SearXNG native UI and transport markers confirmed. No parallel changes. Contact result overflow independently tracks eligible distinct matches outside bounded top buffer (duplicates, invalid and hidden rows do not count); default 30, explicit 60/90/100, local rescan only, reset on new query or mode, no persistent limit or contact cache; separate scan/display limit warnings; stale expansion rejected; normalized-number copy via explicit menu with sensitive clipboard flag and no contact name in label, permission/foreground recheck before contact actions. JVM ranking/overflow/prefix/projection regressions, MatrixCursor and real disposable provider with 35 synthetic numbers and native UI expansion/reset. Copy action requires physical/manual verification; new CI pending. No release. Next: finish contact/command safety acceptance and system integration per 0.3.0.

## 0.2.0-dev.158 — command and contact action safety

`60982a9` dev.157 Android CI 48973342551 and Device QA 48973342522 SUCCESS. Preserve parallel contact expansion. Guard current search field, foreground, attachment, current row, contact permission, stale recycled row clicks, long press, dialog copy/hide and delayed permission/dial actions; prevent short contact query implicit web fallback when contacts precede web. JVM condition and source-order regression. New CI pending; physical and operator acceptance open. No release.

## 0.3.0-dev.159 — Recents launch identity

`131331f` Android CI 48975620051 and Device QA 48975620072 SUCCESS. Carousel checks explicit component, package identity, exported/enabled activity, enabled application, suspended flag at load and launch; refuses changed component and interrupted launch, deterministic equal timestamp tie. JVM regressions. New CI pending; no physical/OEM acceptance claim or release.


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


## 0.3.0-dev.174 — main-roadmap release readiness

`d1a4d04` Android CI 49088615638 / Device QA 49088615577 SUCCESS (API26/35), docs-only `038953b` Android CI 49089696509 SUCCESS (Device QA path filter skips docs). All 13 secondary branches integrated; no open PR. Owner explicitly defers RuStore adaptation until complete main project, no parallel development/flavors or store restrictions. General production upgrade gate: QEMU checks before install/uninstall, exact single installed base.apk path and on-device SHA-256 against source artifacts on both versions, stable single PID and resumed launcher/setup foreground, archived historical process log, clean main log buffer before candidate on disposable emulator, unique candidate pre-draw marker, fail-closed proof cleanup, real shell fault-injection suite wired into ordinary CI, existing baseline/signing/publication gates unchanged. Historical baseline foreground is not full readiness; this does not prove user data migration of production binaries beyond existing checks. New CI pending; no signing or release requested. Next: review remaining functional requirements and physical acceptance; do not begin store adaptation.


## 0.3.0-dev.175 — notification lifecycle and independent consent (U28/U31)

`f9c723f` Android CI 49091356790 / Device QA 49091356765 SUCCESS API26/35, all 13 secondary branches integrated, no open PR. Production upgrade shell fault-injection passed ordinary CI; real production-signed upgrade remains untested for new gate. Main functional block: refresh badges and DPW projections on HOME resume, clear both with absent listener, scope listener publication/cleanup to current instance, reset on new connection, handle preference clear and invalid badge mode, keep opt-ins independent, distinguish unavailable provider snapshot from actual empty list, reject revoked/changed permission before publication, clear on provider/metadata failure. Three JVM regressions and Android no-listener resume regression; real notification grant/revoke and actual external notification contents remain physical acceptance. No new dependency/permission, no RuStore adaptation, no release. Next: review U14/U28 usage statistics and remaining functional acceptance, then signed candidate only when authorized.


## 0.3.0-dev.176 — usage statistics and unused-app recommendations (U14/U28)

`2c4227e` Android CI 49092778707 / Device QA 49092778703 SUCCESS API26/35; all 13 secondary branches integrated, no open PR. Bounded 100000-row usage-event accumulator, all rows count toward limit, no partial success on truncated/malformed/out-of-order foreground events, personal IDs only, consecutive foreground dedup and other-package session separation. Consent epoch captured before worker and checked before publication; local launch count saturates, last observed launch does not regress on clock rollback, invalid persisted stats excluded. Recommendations remain explicit local-observation suggestions, not proof of disuse; invalid/future timestamps are not candidates; locked workspace rejected, positive action disabled until selection, exact selected entries and current eligibility revalidated before all-or-nothing archive, localized failure notice. Seven new JVM tests. Real Usage Access, Android retention limits and physical recommendations remain open. No new dependency/permission, no RuStore adaptation, no release. New CI pending. Next: review remaining functional/physical acceptance and targeted real integration tests.


## 0.3.0-dev.177 — usage ranking regression and consent invalidation

`77c8f45` Android CI 49094944447 FAILURE (440 tests, one failure: BoundedSearchRankingTest.usageTopMatchesOriginalRankingAndStableDuplicates); Device QA 49094944462 in progress when checked. All 13 secondary branches integrated, no open PR. The old full-sort oracle accepted zero timestamps, unlike the new validity rule. Preserve the production rule; compare against an independent valid full sort for both overloads, modes, sizes and limits; add explicit invalid count/time, stable duplicate and lazy zero-limit cases. Reject nonpositive foreground timestamps and invalid system clock. Invalidate retained usage snapshot, merged cache and outstanding consent epoch on preference change/clear and observed access loss, including HOME resume; refresh affected automatic dock. No new dependency/permission, no RuStore adaptation or release. New exact-SHA CI pending. Physical Usage Access and other acceptance gates remain open. Next: verify CI, then targeted integration tests and remaining physical acceptance.


## 0.3.0-dev.178 — Usage Access lifecycle and real integration

`cc3f6a6` Android CI 49096072957 / Device QA 49096072912 SUCCESS API26/35; all 13 secondary branches integrated, no open PR. Introduce main-thread consent state with generation, isolated copy, stable unchanged snapshot, permission-loss invalidation and rejection of stale publication without overwriting newer valid data. On subsequent HOME resume, discard previous system usage even if access was revoked/regranted while away, refresh automatic dock/search and request fresh scan (including an in-flight initial scan). Six JVM regressions. Real disposable emulator test changes only app Usage Access AppOps, verifies deny/grant, launches the existing test-only catalog APK, requires a fresh provider event and personal-only projection, revokes and verifies empty reads, restores the original mode. New CI pending; no claim of physical Usage Access, OEM behavior, notification or recommendation UI acceptance. No new dependencies/permissions, store adaptation or release. Next: review exact CI results and remaining acceptance.


## 0.3.0-dev.179 — real notification integration and callback coalescing

`f93cc15` Android CI 49097833330 / Device QA 49097833221 SUCCESS API26/35; docs-only `3a26bc6` CI 49100043032 SUCCESS; all 13 secondary branches integrated, no open PR. Stay on 0.3.0. Coalesce queued posted/removed refreshes on the main thread; explicit settings/HOME refresh remains immediate, pending callbacks cancelled on disconnect/destroy. Extend the existing disposable test-only catalog APK with three fixed synthetic notifications (public, secret, group summary) and own-ID cancellation; fixture-only POST_NOTIFICATIONS grant on API33+, existing DUMP guard, no production permission changes. Real integration tests exercise access grant, independent badge/DPW opt-ins, invalid mode, secret/summary filtering, removal/re-post and revoke, finally restore test settings/access. Archive QA logs for notification and Usage Access markers. New CI pending; no claim of physical notification/TalkBack or recommendation UI acceptance. Next: verify CI, review remaining recommendation UI integration and release acceptance. 0.4.0 and RuStore remain deferred; no release.
