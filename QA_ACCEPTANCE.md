# Проверка качества и приёмка

## Последний подтверждённый baseline

Коммит [6ac2253](https://github.com/dpsmpx/DP_Launcher/commit/6ac225386138862b76e48b31b6bc4a7170d35cfc), версия 0.1.1:
[Android CI №104](https://github.com/dpsmpx/DP_Launcher/actions/runs/48163142918) — success;
[Device QA №86](https://github.com/dpsmpx/DP_Launcher/actions/runs/48163143000) — success;
[Signed Android release №101](https://github.com/dpsmpx/DP_Launcher/actions/runs/48164746774) — signed и production_upgrade API26/35 success; publish skipped.
Это подтверждённый baseline, не физическая приёмка и не подтверждение следующих изменений.

## Матрица остаточной приёмки

| ID | Проверка |
|---|---|
| AT01–03 | Каталог 50/200/500/2000, установки/удаления, вложенные папки, IME и поиск |
| AT04–05 | Реальный kill/reboot при импорте, SAF grant/revoke, разные DPI, отсутствующие пакеты |
| AT06 | Подписанное обновление, неверный хеш/сертификат, HTTP/отмена установки |
| AT07 | Рабочий профиль, quiet mode, OEM, недоступные приложения; Private Space не поддерживается |
| AT08–09 | HyperOS, края, 3-button navigation, TalkBack, font scale, обои и lifecycle |
| AT10 | Старт, поиск, папки, память и frame timing под нагрузкой |
| AT11–15 | Непрерывные жесты, цели drop, отмена удаления, архив, lock, четыре режима папок, док |
| AT16–21 | SAF/Doze/reboot/Keystore, ориентации, заполненная сетка, ярлыки, импорт/инвентарь |
| AT22 | Выдача/отзыв notification access, актуальность счётчиков |
| Дополнительно | Реальный widget bind/configure/resize, icon packs, GIF/MP4/DSL, батарея, архив медиа |

Целевые, а не доказанные значения: cold startup p95 ≤500 ms, warm HOME ≤150 ms, поиск ≤50 ms, папка ≤100 ms, PSS ≤60 MiB при 500 приложениях, стресс 2000, предварительный размер APK ≤5 MiB. Приоритетные устройства: Redmi Note 13, Poco X7 Pro; дополнительно API 26 и новые Android. Записывайте модель, ОС, плотность, навигацию, APK и signer.

Неразрушающий smoke: bash scripts/device-smoke.sh. Эмуляторный benchmark: scripts/emulator-benchmark.sh только на disposable emulator. Встроенная диагностика измеряет подготовку представлений и снимок PSS, а не FPS и не peak memory.

[Исторические результаты и полная прежняя матрица](docs/history/QA_LEDGER.md) · [Сборка](docs/DEVELOPMENT.md).

## 0.1.1 — системная навигация

JVM: распознавание обоих боковых свайпов, Home/Recents, порог, смена направления и отмена. Физическая приёмка: Redmi/POCO HyperOS, ручное скрытие/возврат панели, нажатия вне зон, IME, поворот, блокировка, приостановка плиткой, отзыв службы и восстановление кнопок через настройки Android. Эмулятор не подтверждает поведение SystemUI Xiaomi.

## Видео — минутный совместимый режим

JVM: 60 секунд / 1800 кадров, пропорциональный профиль и строгий предел. Android-тест создаёт реальный 60-секундный AVC из повторяемого синхронного кадра, проверяет сохранение и полный CPU экспорт 600 кадров. CI №62 и Device QA №44 зелёные; проверка на телефоне владельца остаётся. Режим без конвертации использует те же ограничения и проверку воспроизведения.

## Следующий инкремент — lifecycle навигации

На disposable emulator отдельный тест включает только службу DP через UiAutomation, проверяет фактическое присоединение трёх окон, паузу, возобновление и отзыв службы с восстановлением исходных системных настроек. Сборка приложения не содержит shell-команд и не требует ADB от пользователя. Lifecycle подтверждён CI №65/QA №47 на API 26 и 35. Добавлена проверка фактического ввода в overlay-окна: касание без навигации, Back с обоих краёв (закрытие debug Activity), Home и длительный свайп (уход из foreground). Debug Activity находится только в debug source set. Конкретный OEM-интерфейс Recents, IME и HyperOS остаются отдельной задачей. Результат новых проверок ожидается.

Device QA №48: API 26 прошёл, API 35 не выполнил Home. В следующем инкременте скорректирована нижняя сенсорная зона, добавлена проверка принятия точного глобального действия. Повторный CI ожидается.

## Контакты и интернет

Добавлены JVM-тесты ранжирования по имени, транслитерации и номеру, безопасного tel, экранирования Google и HTTP(S) URL. Физическая приёмка: выдача/отзыв READ_CONTACTS и CALL_PHONE, несколько номеров, дозвон после явного нажатия, быстрое редактирование запроса, возврат из браузера и отсутствие сетевого запроса при наборе. Встроенная выдача Google не реализована: результаты открываются в браузере.

Device QA №49: Android CI №67 success, API 26/35 по одному сбою диагностического сценария (задержка уничтожения фоновой Activity / Recents не обязательно вызывает onPause). Исправлено: свежая Activity с фокусом, доступная в Recents, проверка принятия точного действия и потери фокуса для Recents; ожидание уничтожения фонового объекта заменено проверкой завершения. Добавлен отдельный Android-тест реального ContactsProvider на disposable emulator, включая несколько номеров, дубликаты, перестановку частей имени, отмену запроса. WRITE_CONTACTS только debug. Тест не звонит и удаляет исключительно свой синтетический контакт. Android CI №68 и Device QA №50 успешно завершены на API 26/35; сценарии реальных свайпов и ContactsProvider прошли.

## Производительность поиска контактов

Подготовка запроса выполняется единожды, буфер top-30 ограничен независимо от числа совпадений; добавлен JVM стресс 20 002 синтетических строк с проверкой полного эталонного ранжирования и дедупликации. Ручная проверка: Enter при медленной адресной книге не должен отправлять имя/номер Google. CI нового инкремента ожидается.

## Командные режимы поиска

JVM: фильтрация всех шести режимов, восстановление сохранённого режима, Enter по первому результату, ожидание ContactsProvider и отсутствие автоматического веб-перехода при его ошибке, папки с учётом архива. Ручная приёмка: выбор префикса, сохранение запроса и выбранного режима, клавиатура и Enter, переключение при незавершённом запросе. CI нового инкремента ожидается.

## Интерфейс командного поиска

CI №70/QA №52 зелёные. Добавлен Android-тест на disposable emulator: настоящий свайп HOME, выбор folders/ через PopupMenu, исключение папок из apps/, сохранение введённого запроса и выбранного режима, IME Go с открытием папки, повторное открытие поиска. Фикстура восстанавливает исходное состояние. Добавлено восстановление поиска и запроса из временного Bundle после пересоздания Activity; отдельная проверка поворота/IME с глобальными жестами остаётся. Новый CI ожидается.

## Пересоздание командного поиска

CI №71/QA №53 зелёные. Временный Bundle теперь сохраняет позиции начала и конца выделения с ограничением длиной восстановленного запроса; не сохраняет ожидающий Enter и не меняет постоянную историю. Android-тест расширен: вызывает Activity.recreate(), находит новый экземпляр через lifecycle monitor, проверяет режим, запрос, выделение, фокус, выдачу и IME Go. Результат нового CI ожидается. Это проверка пересоздания, а не физического поворота или видимости реальной клавиатуры.

## Системная навигация — IME и ориентация

CI №72/QA №54 подтвердили предыдущий блок. На disposable emulator расширен сценарий навигации: реальная программная клавиатура, Back закрывает IME без потери текста, второй Back закрывает Activity; смена ориентации debug Activity, проверка геометрии всех трёх зон и реальный правый свайп после поворота. Настройка показа IME при аппаратной клавиатуре восстанавливается в finally. Новый CI ожидается. Не подтверждает HyperOS, поворот с одновременно открытой IME, lock screen, QS и конкретный UI Recents.

## Системная навигация — питание экрана и SystemUI

QA №55 подтвердил IME/Back и смену ориентации на API 26/35. Расширена инструментальная проверка: открытие/закрытие реальной панели быстрых настроек SystemUI и восстановление фокуса; выключение экрана с удалением всех сенсорных зон без отзыва службы; пробуждение и разблокировка эмулятора без учётных данных; восстановление зон и фактический Back. В finally предусмотрена очистка состояния. Новый CI ожидается. Не проверяет нажатие плитки DP, защищённый PIN/биометрией экран, OEM, совместный поворот с IME или конкретный интерфейс Recents.

## Масштабируемость поиска

CI №74/QA №56 подтвердили сценарии питания экрана и SystemUI. Локальный подготовленный индекс теперь один раз сортирует записи по нормализованному имени/ID, выдаёт результаты по ограниченным корзинам ранга и пропускает неподходящие типы до вычисления ранга. JVM тест сравнивает прежний алгоритм с новым на 50/200/500/2000 записей, двух настройках расширенного поиска и шести режимах. Отдельно печатается время построения и p95 повторных запросов (100 замеров на размер после прогрева); это JVM-диагностика, не Android UI/память и не физическая приёмка. Новый CI ожидается.

## Кеш каталога и массовое перемещение

CI №75/QA №57 подтвердили ранжирование по корзинам и фильтрацию режимов. Добавлен кеш неизменяемых проекций видимых записей, с инвалидацией при успешной транзакции/restore, изменении архива или видимых профилей. HOME использует identity fast path для повторных запросов. Удаление большой папки выделяет свободные слоты в обеих ориентациях из наборов занятости, сохраняя прежний порядок. JVM проверяет видимость, неизменность старых снимков, отсутствие инвалидации при отказе операции и перенос 2000 записей. CI публикует JVM-замеры поиска из XML в summary; измерения не подтверждают задержку Android UI. Новый CI ожидается.

## Android UI под синтетической нагрузкой

Коммит `27e2f98` подтвердил кеш каталога и массовое перемещение: [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48032906333) / [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48032906332) success. Добавлен отдельный тест на disposable emulator: 2000 синтетических вложенных папок, 2000 результатов, прокрутка до последней записи, 40 точных запросов с проверкой первого результата, Enter, сетка большой папки и доступ к последней ячейке. Проверяется ограниченное число прикреплённых View; снимок PSS и p95/max синхронного setText публикуются в Device QA summary и артефакте ui-scale.txt. Это не время показа кадра, не пиковая память и не нагрузка 2000 установленных пакетов. Тест восстанавливает рабочую область, режим и историю. Новый CI ожидается.

### QA №59 — исправление сценария

Android CI №77 success. API 26: 61 тест завершён успешно, ошибка последующего shell `expecting fi` (runner выполняет строки отдельно). API 35: 1 сбой из 61 — позиционирование списка после изменения текста, до завершения layout. Исправление проверяет готовность layout, использует ListView.setSelectionFromTop и дополнительно проверяет фактическое содержимое последней строки и ячейки. Логируются first/last/count/childCount даже при таймауте; отдельно измеряются широкая выдача и синхронное открытие папки. Скрипт отчёта запускается также при падении теста без маскировки его статуса. Повторный CI ожидается; причина сбоя позиционирования пока гипотеза, не подтверждение исправления.

## Запуск и кадры — расширение измерений

[Android CI №78](https://github.com/dpsmpx/DP_Launcher/actions/runs/48091466086) / [Device QA №60](https://github.com/dpsmpx/DP_Launcher/actions/runs/48091466073) success, API 26/35 по 61 тесту. Холодный запуск (n=5) медиана/max: API 26 310/366 мс, API 35 592/620 мс; ready pre-draw 228/311 и 426/438 мс. Это эмуляторные замеры, а не физическая приёмка. Добавлены 5 возвратов из Settings, фильтрация по PID, статусу и ненулевому TotalTime; gfxinfo framestats после reset (Flags=0, валидные временные метки), медиана/p95/max, доля выше фиксированного ориентира 16.67 мс, PSS из meminfo, отдельные raw-файлы. Фиксированный порог не является системной классификацией jank; возврат с тем же PID не доказывает переиспользование Activity. Парсер проверяется отдельными Python-тестами. Новый CI ожидается.

## Повторное согласование каталога без изменений

CI №79 success; QA №61: на API 26/35 по 61 тесту успешно, три теста парсера успешно; ошибка последующего скрипта `/dev/stderr: No such device or address`. Отчёт теперь отдельно печатается в stdout и summary, mock adb проверяет оба пути. В Workspace добавлен быстрый путь только после инициализации при совпадении всех APP ID/label и отсутствии записей, подлежащих удалению с учётом scope/preserve. Неизменившаяся запись не копируется. HOME использует единое сравнение снимков и не строит карту observed при одинаковом наборе ключей. JVM тесты проверяют сохранение identity кеша при 2000 записях, смену labels, удаления/переустановку, scope, preserveIds и отказ дублированного/неавторитетного каталога. Замеры эффекта и новый CI ожидаются.

## Индекс родительских папок и память иконок

[CI №80](https://github.com/dpsmpx/DP_Launcher/actions/runs/48095902748) success; [QA №62](https://github.com/dpsmpx/DP_Launcher/actions/runs/48095902628): API 26 success, API 35 ошибка скачивания SDK Emulator (Error reading Zip content from a SeekableByteChannel), до запуска тестов. API 26: 61 тест, точный поиск p95 19.35 мс на 2000 синтетических папок, широкий запрос 111.03 мс, открытие папки 18.99 мс, PSS 44186 KiB, 8/42 прикреплённых View; холодный запуск median/max 404/542 мс, retained PID return 89/100 мс, 5 unflagged кадров median/max 8.33/9.23 мс. Это диагностические данные одного эмулятора, не сравнение производительности до/после и не физическая приёмка. Структурный индекс строится лениво один раз на состояние entries, фильтры видимости и ориентации применяются при чтении; restore/успешная транзакция сбрасывают индекс. Добавлен тест вложенности, порядка, профилей, отклонённого перемещения, rename/restore и скрытия New. Кеш ConstantState иконок уменьшается при memory pressure или очищается при критическом уровне, обычный UI_HIDDEN не сбрасывает кеш. Эффект и новый CI ожидаются.

## Жизненный цикл медиа обоев

[CI №81](https://github.com/dpsmpx/DP_Launcher/actions/runs/48098175381): 153/154 JVM, ошибка ожидания rename(APP) в новом тесте индекса; [QA №63](https://github.com/dpsmpx/DP_Launcher/actions/runs/48098175583) success. Тест теперь подтверждает отказ rename APP и переименование вложенной папки. В View и WallpaperService остановка цикла и освобождение ссылок GIF/DSL при невидимости, уничтожении поверхности или выключении экрана; при пробуждении повторная загрузка через WallpaperSignals. Power save/still сохраняют статический кадр, не анимацию; solid блокирует медиа, включая видео вне явного preview. JVM перебирает комбинации visible/ready/interactive и solid/still/power save. Поведение фактических lifecycle-событий и батарея требуют дополнительной инструментальной/физической приёмки. Новый CI ожидается.

## Надёжность приватного хранения

[CI №82](https://github.com/dpsmpx/DP_Launcher/actions/runs/48109928815) / [QA №64](https://github.com/dpsmpx/DP_Launcher/actions/runs/48109929297) success. Workspace/undo/recovery используют bounded read, fsync перед finishWrite и byte-for-byte readback. Локальная автокопия проверяется до удаления старых файлов; чтение не подменяет ошибку существующего файла пустым workspace. Новый импорт не заменяет recovery snapshot при незавершённом журнале. Изолированные Android-тесты проверяют отказ записи и сохранность старой версии, oversized workspace, corrupt undo log, успешный импорт и непереносимую историю. Это не гарантия атомарности между файловыми системами или при внезапном отключении питания; настоящий kill/reboot и физические SAF-провайдеры остаются открытыми. Новый CI ожидается.

## Межпроцессное восстановление импорта

[CI №83](https://github.com/dpsmpx/DP_Launcher/actions/runs/48112205567) / [QA №65](https://github.com/dpsmpx/DP_Launcher/actions/runs/48112205437) success на API 26/35. Добавлен отдельный probe с явными аргументами dpDisposable/dpCrashPhase; обычная instrumentation его пропускает. На disposable emulator запускается реальный RestoreJournal.replace на изолированной fixture; перехват commit SharedPreferences ставит маркер после записи workspace до или после записи prefs. Host подтверждает PID, выполняет am force-stop, затем отдельный instrumentation процесс проверяет промежуточное состояние, восстановление workspace/prefs, непереносимую историю, отсутствие журнала и повторную идемпотентность. Сценарий обязателен для QA, логи сохраняются. Локальные копии читаются под lock retention с bounded IO и проверкой формата; plain JSON проверяется декодером, а encrypted envelope проверяется по префиксу (полная аутентификация при расшифровке). Автокопии валидируются до записи, share использует PrivateStorage. Новый CI ожидается; реальный power loss, HOME startup и SAF-провайдеры остаются отдельными задачами.

## SAF: идентичность документов и устойчивость retention

[CI №84](https://github.com/dpsmpx/DP_Launcher/actions/runs/48115487070) success; [QA №66](https://github.com/dpsmpx/DP_Launcher/actions/runs/48115486936) failure. API26 обычные тесты прошли, before-prefs verify OK, после него run-as не смог выполнить test как отдельный executable. API35 не прошёл позиционирование ListView; crash probe не запущен. Исправлены shell builtin и повторное позиционирование на стабильном layout с ограниченной частотой, проверка фактической последней строки сохранена; при отсутствии timing record печатается состояние list/grid. BackupTreeWriter сверяет ID с исходным списком перед открытием/cleanup, требует уникальной идентичности временного документа, перепроверяет наличие новой копии перед каждым удалением старой. Тесты: reuse ID create/rename, исчезновение новой копии. SAF browse исключает неоднозначные ID, plaintext валидируется до записи/после чтения. Физические провайдеры и внезапное обесточивание не проверены; новый CI ожидается.

## Надёжность обновлений

[CI №85](https://github.com/dpsmpx/DP_Launcher/actions/runs/48117751110) / [QA №67](https://github.com/dpsmpx/DP_Launcher/actions/runs/48117750935) success: before-prefs и after-prefs прошли на обоих API после фактического завершения PID. Обновления: ETag и response body хранятся вместе через PrivateStorage; malformed cache не используется, live response валидируется до кеширования. Метаданные требуют целочисленных значений, совпадения версии и tag, точного asset URL, размера и SHA-256. APK хранится под именем digest, URI не переиспользуется для другого digest; перед системной установкой повторно проверяются размер, hash, package/version/signers и upgrade-only. При отказе разрешения не сохраняется отложенная установка. JVM-тесты проверяют валидацию и точное соответствие размера/хеша. Новый CI ожидается. Это не end-to-end подписанное обновление, физическая приёмка и проверка сохранности данных при upgrade остаются открытыми.

## Сквозной тест обновления пакета

[CI №86](https://github.com/dpsmpx/DP_Launcher/actions/runs/48119705991) / [QA №68](https://github.com/dpsmpx/DP_Launcher/actions/runs/48119705470) success. `scripts/upgrade-qa.sh` после обычных тестов и benchmark собирает второй debug APK с повышенным versionCode, проверяет совпадение сертификатов и положительный/отрицательные пути верификации реального APK через ReleaseUpdates, затем устанавливает его поверх исходного `adb install -r -t`. Из нового процесса проверяются exact workspace serialization, UI prefs, Android Keystore и encrypted backup, запрет повторной установки той же версии. Используется disposable emulator и тестовые данные, override не касается release. Логи обоих этапов и apksigner сохраняются; новый CI ожидается. Не заменяет production release signing, UI installer, GitHub network или физическую приёмку.

## Исправление локальной верификации APK и viewport поиска

[CI №87](https://github.com/dpsmpx/DP_Launcher/actions/runs/48121707301) success, [QA №69](https://github.com/dpsmpx/DP_Launcher/actions/runs/48121707447) API26 success (debug upgrade 53→54, workspace/prefs/Keystore), API35 failure в prepare ReleaseUpdates.body. Stack trace показывает directory→check→releases: member check(Boolean) затенял kotlin.check в directory и rename. Устранено переименованием findUpdate и явным kotlin.check. StrictMode в локальном upgrade probe запрещает сетевой IO на потоке теста; HTTP ошибки теперь содержат код ответа. APK fixtures удаляются даже при failure. Обновление каталога/контактов сохраняет видимый anchor и offset; явный ввод и выбор режима сбрасывают позицию. Android stress test вызывает тот же refresh callback и требует фактическую последнюю строку без повторной прокрутки. Новый CI ожидается; production signing и OEM остаются открытыми.

## Виджеты в фиксированной сетке — этап 1

[CI №88](https://github.com/dpsmpx/DP_Launcher/actions/runs/48123899998) / [QA №70](https://github.com/dpsmpx/DP_Launcher/actions/runs/48123899900) success. Device-local WidgetRecord сохраняет nullable portraitSlot/landscapeSlot; legacy records остаются shelf. WidgetGridLayout требует точный anchor, учитывает width/minimumHeight/provider size, занятые скрытые и видимые слоты, пересечения и границы, оставляет минимум один ряд ячеек приложениям. HOME рисует реальные AppWidgetHostView через GridLayout spans только при fixed mode; при невозможности размещения fallback shelf без перемещения приложений/удаления binding; по выбору пользователя anchor можно очистить. Android state tests: legacy, независимость ориентаций, corrupt anchor; JVM: прямоугольники, overlap, bounds, minima, уменьшение окна. Export wallpaper request перенесён с 822 на 824 (конфликт widget config). Новый CI ожидается; реальная provider binding/отрисовка, поворот, TalkBack, scroll-grid и drag/resize требуют дальнейшей работы.

## Реальный AppWidgetHost и стабильность поиска

[CI №89](https://github.com/dpsmpx/DP_Launcher/actions/runs/48126633127) success; [QA №71](https://github.com/dpsmpx/DP_Launcher/actions/runs/48126633244) API26 success, API35 failure в HomeGestureTest.largeFolderSearchAndGridRemainVirtualized: после refresh не сохранилась последняя строка (до refresh first=1987 last=1999). Неизменившаяся проекция не вызывает переразметку; критерий теста сохранён. Добавлен debug-only AppWidgetProvider с RemoteViews и instrumentation на disposable emulator: разрешение bind через shell, реальный host ID, shelf, отказ занятого слота, перемещение в GridLayout через общий commit, проверка размера view/options и неизменности root entries, cleanup. Явное изменение ширины/высоты или порядка не должно вытеснить существующие grid widgets. Новый CI ожидается; физические сторонние providers, scroll-grid и drag/resize остаются открытыми.

## Интерактивный редактор виджетов

[CI №90](https://github.com/dpsmpx/DP_Launcher/actions/runs/48129001321) / [QA №72](https://github.com/dpsmpx/DP_Launcher/actions/runs/48129001259) success. Режим редактирования уже размещённого виджета в фиксированной сетке: временная модель move/resize, ограничение границ, запрет неподдерживаемых осей, проверка полного плана перед подтверждением, invalid preview, cancel без записи, повторная проверка текущего состояния. Width span nullable и независим для ориентаций; heightDp пока общая. JVM: bounds/axes/collisions/height; Android: roundtrip spans и реальные MotionEvent move/resize/cancel на preview View. Не является тестом полного диалога на физическом устройстве. Новый CI ожидается; прокручиваемая сетка и непосредственный drag RemoteViews остаются открытыми.

## Прокручиваемая сетка виджетов

[CI №91](https://github.com/dpsmpx/DP_Launcher/actions/runs/48132784711) / [QA №73](https://github.com/dpsmpx/DP_Launcher/actions/runs/48132784895) success. WidgetScrollGrid сохраняет ограниченное число host views, материализует только viewport + overscan, проверяет прямоугольники по логической сетке, учитывает widget extent при расчёте числа строк. JVM tests: 2000 slots, viewport windows, far anchor and bounds. Реальный host test расширен: fixed→scroll, folder slot 1999, bounded attached cells, binding сохранён. Новый CI ожидается. Физические жесты, TalkBack, производительность scroll-grid, дальний editor и direct drag требуют дальнейшей приёмки.

## Прямое редактирование виджета на рабочем столе

[CI №92](https://github.com/dpsmpx/DP_Launcher/actions/runs/48134795657) / [QA №74](https://github.com/dpsmpx/DP_Launcher/actions/runs/48134795595) success. WidgetInlineEditorView отображает временную рамку над реальным HOME, использует фактическое смещение/ширину content и viewport clipping, поддерживает move/resize и scroll вне рамки. HomeActivity revalidates records, orientation, dimensions, provider, complete plan before commit, отменяет edit при Back/pause/root replacement, откладывает catalog refresh. Тест MotionEvent покрывает resize/cancel/scroll/move; WidgetGridHostTest расширен реальным host и проверкой invalid/cancel/durable Apply. Новый CI ожидается. Это не физическая приёмка и не измерение FPS.

## Независимые размеры и повторное использование ячеек

[CI №93](https://github.com/dpsmpx/DP_Launcher/actions/runs/48137074906) / [QA №75](https://github.com/dpsmpx/DP_Launcher/actions/runs/48137075074) success. WidgetRecord хранит per-layout height/half overrides с legacy fallback. Оба редактора сохраняют только активную раскладку; Android state test проверяет независимые размеры, invalid height и сброс override. WidgetScrollGrid повторно использует до 64 detached app/empty views раздельно по типам, сохраняя один и тот же AppWidgetHostView. Host test проверяет identity reuse, ограничение pool и неизменность host после scroll до slot 1999. Новый CI ожидается. Не измерено ускорение/FPS, физические rotation/TalkBack и OEM приёмка отдельно.

## Плитка DP Navigation — проверка реального SystemUI

CI №94 / QA №76 подтвердили независимые размеры и recycling виджетов. Добавлена проверка DP tile через SystemUI shell commands на disposable emulator, а не прямой вызов TileService.onClick: добавление, pause (0 overlays, accessibility connected), resume (3 overlays), удаление только добавленной плитки и восстановление прежней конфигурации. Tile слушает local preference только в onStartListening/onStopListening, service запрашивает обновление состояния при bind/revoke/enable, настройки синхронизируют открытый switch. Новый CI ожидается; физическое нажатие, OEM и защищённый экран не подтверждены.

## Доступность редакторов виджетов

[CI №95](https://github.com/dpsmpx/DP_Launcher/actions/runs/48141445840) / [QA №77](https://github.com/dpsmpx/DP_Launcher/actions/runs/48141445915) success. WidgetEditorAccessibility: единая модель шагов на одну ячейку, custom accessibility actions только для допустимых геометрических направлений и осей поставщика, D-pad/Shift+D-pad, описание координат и конфликта (stateDescription API30+, contentDescription ранее). Inline overlay исключает underlying root из accessibility tree и восстанавливает его при закрытии. Тесты обоих редакторов проверяют action list/dispatch, недопустимые оси, invalid draft и клавиатурные события; persistence остаётся только при Apply. Новый CI ожидается; это не подтверждает работу с включённым TalkBack или физическую клавиатуру.

## Командный поиск — крупный шрифт и доступность

[CI №96](https://github.com/dpsmpx/DP_Launcher/actions/runs/48143217666) / [QA №78](https://github.com/dpsmpx/DP_Launcher/actions/runs/48143217425) success. SearchLayoutPolicy выбирает stacked layout при fontScale≥1.5 либо недостаточной ширине. Search field minHeight 48dp; локальные результаты имеют читаемый label без дублирующей семантики иконки; name/call контакта отдельные focusable controls. Новый disposable test меняет системный font_scale на 2.0, проверяет фактическую конфигурацию Activity, swipe→search, full-width field, один результат и accessibility metadata, восстанавливает font scale/workspace/mode. Новый CI ожидается. Это не реальная речь TalkBack, не полный тест контактов при 200% и не физическая приёмка.

## CI №97 / QA №79 — исправление компиляции и ранжирование

[Android CI №97](https://github.com/dpsmpx/DP_Launcher/actions/runs/48145130420) и [Device QA №79](https://github.com/dpsmpx/DP_Launcher/actions/runs/48145130257) failure: по журналам build и API26/35 одна причина — `Unresolved reference minHeight` HomeActivity.kt:1040. Исправлено на minimumHeight для LinearLayout; Android-тесты крупного шрифта ещё не выполнялись. SearchMatcher пропускает более слабые rank bands после сильного совпадения, проверка substring предшествует token-prefix только после exact/prefix. Новый дифференциальный тест сравнивает результаты эталона по Unicode, алиасам, транслитерации, раскладке и пунктуации. Существующий benchmark и тест 50/200/500/2000 сохранены. Новый CI ожидается; результат и прирост скорости не подтверждены.

## Ленивое построение поискового индекса

CI №98 / QA №80: на 2000 синтетических папок (API26/35) exact query p95 9720/9258 us, broad first 171271/84837 us, open folder 20516/8077 us, PSS 47963/83171 KiB. Cold startup p95 387/569 ms и retained PID 98/110 ms, по 5 проб; это не физическая приёмка. JVM p95 (50/200/500/2000) 0.187/0.199/0.212/4.212 ms. Первый широкий UI запрос включает создание индекса. SearchMatcher теперь лениво строит tokens, latin и package terms, не дублирует идентичный Term, использует thread-safe publication. Дифференциальный тест прогоняет прямой/обратный/перемешанный порядок запросов. JVM печатает раздельные build/first/repeat timings, Android QA повторно вводит широкий запрос и публикует cold/warm timings при сохранении 2000 результатов. Новый CI ожидается, прирост не подтверждён.

## Запуск, кеши и периодические задания

QA №81: первый широкий запрос 44442/44715 us, повторный 7182/12718 us; exact p95 11485/9666 us; folder 23430/13218 us; PSS 53374/81124 KiB. JVM индекс 2000: build 6.43 ms, repeated p95 0.743 ms. Cold launch 401/895 ms p95 (n=5), retained PID 91/139 ms. На loading frame пропущена невидимая сетка/провайдеры, пустой widget plan возвращается сразу. Search index сбрасывается при trim low/critical/background/moderate и low memory; UI_HIDDEN сбрасывает только неактивный индекс от 500 записей. Stress test повторно строит индекс после trim и проверяет сохранение последней строки. AutoBackup сохраняет уже запланированный periodic job при неизменном interval/service/persisted, меняет только при необходимости; тест проверяет реальные JobScheduler операции на disposable emulator, восстанавливает старое задание. Новый CI ожидается. Не измерено ускорение запуска, уменьшение PSS или фактическое исполнение по расписанию Doze/reboot.

## Фазы запуска и детализация памяти

QA №82: broad first 45814/17917 us, repeat 6711/3495 us; exact p95 22308/11036 us; PSS 46005/85123 KiB; cold launch p95 591/583 ms и retained PID 103/71 ms. Новая диагностика сохраняет startup-phases.txt для пяти холодных запусков (по PID), отдельно публикует длительности recovery/load, initial UI, catalog+queue, reconciliation и render; это не аддитивная декомпозиция TotalTime. App Summary PSS по категориям извлекается из dumpsys meminfo; при отсутствии секции метрики не выдумываются. Python tests покрывают парсинг и пропуски. Workspace кеширует неизменяемые снимки полного каталога и удалённых записей; тест проверяет reuse, невозможность мутации, сохранение старых снимков и обновление после commit. Новый CI ожидается; физическая приёмка и снижение памяти не подтверждены.

## Каталог: перекрытие запуска и профилирование

QA №83: median catalog+queue 169/377 ms (API26/35), ready pre-draw 227/498 ms, cold p95 360/687 ms, retained PID p95 87/133 ms, broad first 37694/32770 us; API35 System PSS 51966 KiB из 90962, Java Heap 12028 KiB (снимок после foreground return). Home начинает scan раньше, после recovery и регистрации callbacks, пока main thread строит initial UI; completion на UI thread проверяет актуальность как прежде. ProfileCatalog группирует за один проход, сортирует только multi-activity пакеты; сохраняет фильтры, порядок и authoritative scopes. Android test сравнивает personal scan с исходной группировкой на устройстве. Дополнительные метрики catalog_pack/scan/metadata/usage/ui_queue_ms сохраняются по PID и публикуются, Python test проверяет парсер. Новый CI ожидается; перекрывающиеся фазы не суммировать, ускорение не доказано. Физические профили и HyperOS отдельно.

## Подписанный кандидат 0.1.1 — production upgrade gate

CI №102 / QA №84 success. Предыдущий публичный stable — v0.1.0; production upgrade job получает latest stable и подписанный артефакт кандидата, без передачи signing secrets в emulator job. На чистых API26/35 проверяет SHA256 и размер по обоим manifests, APK identity через aapt, сертификаты apksigner, strictly increasing versionCode, реальную установку старого APK и adb install -r нового без downgrade, версию установленного пакета и ready pre-draw в новом процессе. Обе задачи обязательны перед публикацией. Кандидат 0.1.1 отмечен signed-candidate, не publish-stable. Новый CI и production QA ожидаются. Не доказывает сохранность конкретных production user fixtures, UI системного установщика или физическую приёмку; прежний debug upgrade тест с workspace/Keystore сохраняется.

## Подтверждённый производственный кандидат

[Android CI №103](https://github.com/dpsmpx/DP_Launcher/actions/runs/48159166058), [Device QA №85](https://github.com/dpsmpx/DP_Launcher/actions/runs/48159165939), [Signed Android release №99](https://github.com/dpsmpx/DP_Launcher/actions/runs/48160251566) — success для `40c0016`. Проверено по журналам: versionCode 52→53, matching signing certificates, real package replacement и ready HOME на API26/35. [Подписанный артефакт](https://github.com/dpsmpx/DP_Launcher/actions/runs/48160251566/artifacts/16216060650) доступен. Публикация skipped. Следующий блок добавляет evidence.json после успешного upgrade и проверку обеих записей перед публикацией по SHA APK, versionCode, размеру, baseline, source SHA, run ID и API. Latest stable повторно скачивается; изменившийся baseline блокирует publish. Python negative tests проверяют stale SHA/run, смену baseline, tampered APK и отсутствие/перестановку API. Новый CI ожидается. [Физическая приёмка](docs/PHYSICAL_QA.md) пока не выполнена; сохранность конкретных production user fixtures остаётся отдельной проверкой.

## Подготовка prerelease v0.1.1

По запросу владельца добавлен явный автоматический режим publish-prerelease. CI №104, QA №86 и signed №101 подтверждены, обе production upgrade задачи success. Новый запуск должен повторно пройти проверки точного коммита и APK; publication должна выставить isPrerelease=true и не менять latest stable. Конфликт stable/prerelease markers блокирует публикацию. Физическая приёмка не завершена. Новый CI и публикация ожидаются.
