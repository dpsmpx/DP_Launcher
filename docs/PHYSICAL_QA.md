# Физическая приёмка DP Launcher 0.1.2

Заполнять отдельно для Redmi Note 13 и Poco X7 Pro (или других фактически проверенных устройств). Не считать пустую строку успешной проверкой. Не выполнять мутационные disposable QA scripts на личных данных.

## Карточка прогона

| Поле | Значение |
|---|---|
| Модель, версия Android / HyperOS | |
| Версия APK, versionCode, SHA-256, signer | |
| Источник APK и точный SHA коммита | |
| Дата, режим навигации, ориентация, font scale | |
| Количество установленных приложений | |
| Исходная версия при обновлении | |

Первый подтверждённый производственный кандидат: [Signed Android release №99](https://github.com/dpsmpx/DP_Launcher/actions/runs/48160251566), commit 40c0016, versionCode 53, [артефакт](https://github.com/dpsmpx/DP_Launcher/actions/runs/48160251566/artifacts/16216060650). Для другого кандидата записать его собственные SHA и результаты; не переносить приёмку между APK автоматически.

## Перед началом

- Экспортировать рабочее пространство и настройки в отдельную папку, проверить доступность резервной копии и пароль; сохранить оригинал вне лаунчера.
- Отдельно экспортировать ZIP библиотеки обоев и архив активных медиа. ZIP не шифруется; хранить приватно. Не импортировать поверх единственной копии важных данных.
- Сохранить доступ к системному лаунчеру и настройкам Android. Не удалять старый APK и не очищать данные для проверки обновления.
- Проверить SHA-256 APK по файлу dp-launcher.apk.sha256. При наличии Android Build Tools проверить сертификат apksigner. Если подпись или хеш не совпали — остановиться.
- Для звонка использовать собственный тестовый номер с согласия получателя. Для контактов — синтетические записи. Не отправлять резервные копии, реальные номера, токены или персональные логи в публичные issues.

## Обязательные сценарии

Отмечать PASS / FAIL / BLOCKED / N/A и краткое наблюдение. FAIL/BLOCKED не превращать в PASS без повторной проверки.

| ID | Действие | Ожидаемый результат | Итог |
|---|---|---|---|
| P01 | Обновление 0.1.0 → 0.1.1 поверх существующей установки | Системный установщик принимает APK, папки, ярлыки и настройки сохранены | |
| P02 | Перезагрузка, выбор HOME, возврат из приложений | Рабочий стол открывается, нет зависания, системный HOME доступен | |
| P03 | Поиск full/apps/folders/shortcuts, Enter, смена режима | Запрос сохраняется, первый результат соответствует режиму | |
| P04 | Contacts: выдача/отзыв разрешений, несколько номеров, тестовый вызов | Нет звонка при наборе; вызов только по явному действию | |
| P05 | Web: URL и Google, возврат | Открывается ожидаемый URL; контактный запрос не отправляется автоматически при ошибке поиска | |
| P06 | Сетка, вложенные папки, drag/cancel, блокировка, док | Нет потери записей, отмена не меняет размещение | |
| P07 | Поворот и клавиатура, масштаб 200%, TalkBack | Поле поиска доступно, фокус и действия не теряются | |
| P08 | Жесты DP Back/Home/Recents, оба края, IME | Правильное действие; вне зон обычные касания не перехватываются | |
| P09 | Quick Settings pause/resume, защищённый lock screen, отзыв службы | Зоны убираются при паузе/блокировке; системная навигация доступна | |
| P10 | Виджеты стороннего provider: bind/configure, shelf/grid, resize, поворот, временное отключение/обновление провайдера, удаление и повторное добавление | Размеры и якоря сохраняются, приложение не теряет иконки; состояние недоступной привязки видно, чужой провайдер не отображается | |
| P11 | Копия с паролем, SAF grant/revoke, импорт тестовой копии | Ошибки явные; неверный пароль не меняет данные; восстановление корректно | |
| P12 | Автобэкап при Doze/перезагрузке | Расписание и результат проверяются отдельно; системная задержка фиксируется | |
| P13 | Рабочий профиль, quiet mode, отзыв доступа | Недоступные записи не раскрываются, личные данные не теряются | |
| P14 | Badges, icon pack, GIF/MP4/DSL | Корректное отображение и lifecycle, без постоянной нагрузки в фоне | |
| P15 | Проверка обновлений, отмена установки | Текущая версия не предлагается как новая; отмена сохраняет установку | |
| P16 | Производительность поиска, папок, HOME и обоев | Записаны фактические показатели и количество приложений | |
| P17 | Обновление 0.1.1 → кандидат 0.1.2 без очистки данных | Сохранены библиотека, пользовательские названия, скрипты, изображения и подготовленные видео | |
| P18 | Видео + DPW, фильтр 0% и 50%, выключение каждого слоя | Видео под скриптом, при 0% нет дополнительного фильтра; переключение не удаляет файлы | |
| P19 | Matrix + данные, секунда, дата, будильник, заряд, уведомления | Данные соответствуют разрешениям; приватные уведомления только на разблокированном HOME с фокусом | |
| P20 | Библиотека: переименование, повторная подготовка MP4, копия скрипта | Оригиналы остаются, миниатюры корректны, копии независимы | |
| P21 | Изображения 1–4, переключение и удаление тестовой копии | Слоты не пересекаются; удаление копии не затрагивает оригинал | |
| P22 | Экспорт v2, импорт в тестовую библиотеку, отмена/повреждённый ZIP | Новые ID, содержимое сохранено, активные обои не меняются, сбой не оставляет частично импортированные записи | |
| P23 | Видео/DPW при screen off, фон, power saver, поворот | Нет зависания; медиа останавливается вне видимости, возобновляется при возвращении | |

Для P09 не отключать системную навигацию до подтверждения альтернативы; при сбое открыть системные настройки и выключить службу DP. Для P11 проверять восстановление на тестовом наборе, не на единственной копии личных данных. При критическом сбое прекратить приёмку, сохранить исходные данные и описать воспроизведение.

## Результат

- Блокирующие дефекты: 
- Непроверенные сценарии:
- Замеры и условия:
- Решение владельца: допустить / отложить публикацию.

Эмуляторный CI подтверждает автоматизированные сценарии, но не поведение HyperOS, реальную речь TalkBack, расход батареи или конкретные пользовательские данные. Не требуется ADB для ручной приёмки.

## Подтверждение владельца

После публикации v0.1.1 владелец сообщил: приложение успешно обновлено встроенной функцией с 0.1.0 и работает хорошо. P01: факт установки/запуска подтверждён; модель, условия и сохранность всех полей данных отдельно не зафиксированы. Остальные сценарии не отмечены PASS автоматически.

## Протокол для кандидата 0.1.2

Автоматизированные проверки на commit e234de3: Android CI 48197202037, Device QA 48197202114, API 26 и 35 — success, реальный debug-signed APK replacement 54→55 с проверкой байтов медиа и сохранности Keystore. Это не результат P17 для production APK. Все новые P17–P23 остаются незаполненными до проверки владельцем.

Verified signed candidate for manual P01/P17–P23: [0.1.2-dev.55, commit 3039fcd](https://github.com/dpsmpx/DP_Launcher/actions/runs/48204732662/artifacts/16239080490). Both public upgrade paths passed on both emulator APIs. Record exact APK digest from archive, device and observed results; leave physical checks blank until run.

Next candidate: 0.1.2-dev.56 (versionCode 56) prepared after both emulator checks of 67aba13 succeeded. New candidate signing/upgrade evidence must be recorded before using it for physical QA. Earlier 3039fcd artifact remains separate; no physical PASS inferred.

Verified 0.1.2-dev.56 candidate: commit `0e8d31c`, [signed artifact](https://github.com/dpsmpx/DP_Launcher/actions/runs/48234001237/artifacts/16251921097), [production upgrade evidence](https://github.com/dpsmpx/DP_Launcher/actions/runs/48234001237). API26 and 35 both passed 0.1.0 and 0.1.1 updates. Debug 56→57 separately verified selected video+DPW, tint, script identity, image bytes, workspace/settings/Keystore. No physical scenario marked PASS by these results.

Public prerelease for testing: https://github.com/dpsmpx/DP_Launcher/releases/tag/v0.1.2-dev.56 (exact 0e8d31c signed artifact, publication run 48237563900 success). Subsequent dev.57 is not the published APK. Record P17 results for exact installed version and digest.

The forced JobScheduler execution gate is distinct from P12: physical autonomous scheduling under Doze and OEM restrictions still requires observation without forcing a job.

Additional emulator scenario: forced deep idle past change latency, then normal JobScheduler delivery after exit, without forcing a job. This is not a substitute for physical P12 or natural Doze entry; new scenario awaits CI.

69d5100 automated deep-idle test passed on API26 and API35: change remained pending beyond minimum latency, then normal scheduler delivered after forced idle exit. This is not a physical P12 PASS. dev.57 signed candidate prepared with an extended update probe for pending changes; record the exact artifact only after successful signing and production upgrade checks.

The dev.57 attempt 510bde4 did not produce a signed artifact: API35 upgrade probe saw an already registered change job where the test expected absence. API26 upgrade and all ordinary API35 tests passed. Corrected probe checks existing registration and explicit lost-job reconstruction. No physical acceptance or new APK claimed.

Owner report 2026-12-09: built-in dev.57 update succeeded; video+script stutters, folder openings slow, video restarts/flashes black on navigation. dev.58 must verify video+script, open/close folders repeatedly, HOME after another app, exit settings, screen off/on; compare latency and dropped frames. No physical PASS for these three issues yet.

### dev.58 — targeted owner regression

Use the verified signed dev.58 APK only after candidate CI and production upgrade gates pass. Keep dev.57 settings and existing media; do not clear app data. Record device/model, OS, video resolution/FPS, DPW configured FPS, and observed results. In Settings → Performance diagnostics, reset samples, return HOME, observe animated video+DPW for 30 seconds; open and close the same folder 10 times, return from another app, exit settings after both a short and >8-second pause. Record first/repeat folder preparation, draw callbacks/s and draw-work p95. These are preparation and callback measurements, not display FPS. Check actual visible black flashes, smoothness and position visually. Repeat with video alone and script alone using the same source/settings where possible. Report screen-off/on, power saver and orientation separately. Do not mark physical PASS until observed.

### Результат владельца — 9 декабря 2026, dev.58

Ручная установка опубликованного dev.58 успешна. Встроенное обновление не удалось при включённых prerelease; возможна проблема интернет-доступа, точная причина не установлена. Папки открываются быстрее, видео не мигает, совместная работа видео и скрипта нормальная по наблюдению владельца. Модель/точные цифры и расширенные сценарии не зафиксированы. Это частичный результат P15/P16/P18/P23, не полный PASS этих пунктов.

Для стабильного 0.1.2 (59) отдельно проверить установку поверх dev.58 через встроенную проверку, выбранный поисковик (Google/Яндекс/Bing/DuckDuckGo/Brave), прямые URL, сохранение выбора после перезапуска, отсутствие отправки запросов при наборе. Остальные P01–P23 остаются открытыми до наблюдения. После выпуска проект на паузе.

### 0.1.3 — навигация

На физическом устройстве с доступной штатной навигацией: Home коротким и диагональным свайпом, Recents неподвижным удержанием и отпусканием, отмена/мультитач, независимые зоны/пороги, подсказки вкл/выкл. Проверить карусель после выдачи Usage access: минимум три разных приложения, движение в обе стороны, вниз/отпустить открывает показанное приложение, вверх/отпустить сохраняет прежний экран, без разрешения работают Home/Recents, отозвать доступ и проверить отсутствие запуска. Проверить IME, поворот, блокировку, перезагрузку и HyperOS. Не считать PASS до реального наблюдения.

### 0.1.4 — нижняя зона

Скрыть декоративную полоску, оставить подсказки включёнными. Проверить Home и Recents из левой, центральной и правой частей доступного нижнего края, карусель при разрешении Usage access, затем переключить полоску без перезапуска. Убедиться, что системные отступы и обычные касания выше выбранной зоны сохраняются. Повторить в альбомной ориентации. Реальная приёмка пока не подтверждена.

### 0.1.5-dev.62 — карусель

Проверить последовательный выбор минимум трёх приложений в обе стороны, непрерывную прокрутку, частично видимые соседние карточки и читаемость выбранного названия. Подтвердить вниз с верхней/средней/нижней высоты, не дотягивая до нижнего края; отменить вверх, изменить решение до отпускания. Повторить в альбомной ориентации. Проверить отказ при быстром отпускании до отрисовки, отзыв Usage access и отсутствие оверлея после отмены. Не выдавать Android bitmap test за физическую приёмку.

### Dev.63 — Back с вертикальным смещением

С каждого края: потянуть внутрь до подсказки, провести палец вверх или вниз, отпустить — Back. Повторить, вернув палец к исходному краю на другой высоте — отмена. Не отпуская после отмены, снова потянуть внутрь — Back. Чисто вертикальное движение не активирует действие. Проверить при включённых/выключенных подсказках, с IME, в обеих ориентациях. Результаты реального устройства ещё не получены.

### Dev.67 — пропуск коротких нажатий

С включённой экспериментальной опцией проверить кнопки сторонних приложений под левым, правым и нижним краем, ровно один click после отпускания, отсутствие случайных действий при отмене Back, Home, Recents, мультитач, удержании, повороте, блокировке. Проверить быстрые последовательные касания, клавиатуру, игры, TalkBack (передача отключена), отказ OEM. С выключенной опцией проверить размеры 4/6 и 8/12/16 dp. Физические результаты ещё не получены.

### Dev.79 — экран, IME и жизненный цикл

На физическом устройстве с PIN/биометрией проверить снятие зон при блокировке, AOD и выключении дисплея; пробуждение без разблокировки не должно возвращать оверлеи. После разблокировки зоны возвращаются только если пользователь оставил их включёнными. Повторить с выключателем OFF и TalkBack. С открытой клавиатурой проверить Back, смену IME и поворот во время касания; при смещении жестовой зоны не должно быть действия или повторной передачи tap. Проверить возврат из системных окон поиска: отложенный Enter не должен запускать действие после ухода из Activity. Физических результатов нет.

### Интеграционный кандидат dev.91

CI 48589497222 и Device QA 48589497196 зелёные на API26/35. Не переносить результаты эмулятора в физический PASS. Проверить реальные системные окна привязки виджетов, рабочие профили, TalkBack, HyperOS, обновление через интернет и установщик, папки/редактор/производительность на реальном каталоге. Debug APK не является подписанным обновлением установленного production APK.

Историческая запись PR #2: dev.57 79e4406, signed run 48255590746, artifact 16259973887; production upgrade с трёх публичных базовых версий на API26/35. Это отдельное историческое свидетельство, не приёмка текущего кандидата.
