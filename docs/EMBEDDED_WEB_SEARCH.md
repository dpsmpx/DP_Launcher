# Built-in web search — SearXNG / Встроенная веб-выдача

## Подключение

1. Разверните собственный или выберите доверенный SearXNG (не используйте чужой сервер без разрешения владельца). Настройка: [официальная документация](https://docs.searxng.org/admin/installation.html).
2. В конфигурации сервера включите JSON в существующем списке `search.formats` (не заменяйте остальные необходимые настройки):

```yaml
search:
  formats:
    - html
    - json
```

3. Используйте действительный HTTPS-сертификат. В приложении: Настройки → Поиск и рекомендации → Встроенная веб-выдача (SearXNG). Введите URL сервера или его /search.
4. В web/ введите запрос и нажмите «Найти в интернете здесь (SearXNG)». В full/ Enter соблюдает выбранный порядок источников. Результаты представлены нативными строками; нажатие открывает ссылку в браузере.

## API / limits

- [SearXNG search API](https://docs.searxng.org/dev/search_api.html), form-encoded POST to /search, JSON, general category, ru/en, safe search 1 (provider support varies).
- No bundled server or secret; use an operator-controlled HTTPS endpoint. The app does not configure or administer the service.
- 2–512 query characters, 10 results, 256 KiB response, bounded connection/read timeouts, one worker and at most one waiting request. No automatic retries or redirects. No automatic request during typing, local refresh, resume, or mode changes. User-selected browser search remains available.
- Provider sees submitted text; upstream engines may see it as well. Choose only authorized engines and follow their terms. No provider credentials or result cache on disk. Explicitly hiding a link stores its existing local exclusion.
- The transport does not follow redirects: configure the final HTTPS endpoint. HTTP 403 can mean JSON is disabled; HTTP 429 means rate limit. Error and empty states allow retry or external search.
- Integration tests exercise actual UI with a simulated provider and transport with fake HTTP responses; real remote HTTPS acceptance remains open until an operator configures a working server.

## Live acceptance checklist (not yet run)

- Known general query returns ranked results with title, domain, summary.
- Russian and English queries; direct URLs bypass embedded search.
- No network while typing, in apps/contacts/shortcuts, after cancellation or restoration.
- Server unavailable, invalid certificate, JSON disabled, 429, empty response: visible fallback; no auto retries.
- Tap result opens correct HTTPS/HTTP URL in browser; long-press exclusion; close/reopen clears results.
- Record server/version and APK commit, never include credentials or personal queries in public reports.


## Проверка подключения (dev.145)

Кнопка «Проверить подключение» отправляет фиксированный запрос `SearXNG` на введённый адрес, не сохраняя его и не используя пользовательский поисковый текст. Успешный ответ с нулём результатов подтверждает формат API, но не работу upstream-поисковиков. Отмена, изменение адреса, закрытие диалога и пауза Activity отменяют тест. При 401/403 проверьте доступ и JSON, при redirect — конечный URL, при TLS — сертификат, при timeout — сеть, при invalid response — JSON и размер. 429 требует ожидания; автоматического повтора нет. В выдаче можно отменить запрос, сохранив текст. Live acceptance по-прежнему требует настроенного сервера.


## Действия над результатом (dev.146)

Удержание строки результата: скрыть, копировать ссылку или сохранить веб-ярлык в «Новые». Сохранение требует явного действия и соблюдает блокировку раскладки, запрет дубликатов и транзакционное сохранение. Заголовок, домен и описание отображаются отдельно. Сетевой клиент дополнительно проверяется реальными TLS-соединениями на локальном тестовом сервере Android; тестовый ключ и доверие не входят в production. Это не приёмка реального поискового сервера.


## Повтор запроса и проверка ответа (dev.147)

После результатов остаётся явное действие повторного поиска, даже если все ссылки скрыты. Никакого фонового обновления или автоматического повтора. При наличии заголовка Content-Type допускаются application/json и application/*+json; Content-Encoding должен быть identity либо отсутствовать. UTF-8 проверяется без замены повреждённых байтов; один начальный BOM допускается, лишние данные после JSON отклоняются. Отсутствие Content-Type допускается для совместимости; сам JSON проверяется всегда. Android JSON parser остаётся штатным и не является строгим RFC-валидатором. Внешняя приёмка SearXNG остаётся открытой.


## Частичная выдача (dev.148)

HTTP 200 не гарантирует доступность всех upstream-поисковиков. Непустой массив unresponsive_engines (формат SearXNG: пары имени и локализованной ошибки) приводит к предупреждению после доступных ссылок. Если ссылок нет или все скрыты, показывается предупреждение о неполной пустой выдаче. Проверка подключения сообщает количество доступных результатов и возможный сбой upstream отдельно от транспортных ошибок. Сырые сообщения и названия поисковиков не отображаются и не сохраняются. Отсутствие поля, пустой массив или неизвестный тип не подтверждают полноту выдачи. Повтор только вручную, браузерный поиск сохранён. Источник формата: https://github.com/searxng/searxng/blob/master/searx/webutils.py. Тестовые ответы не заменяют реальный сервер.


## Уточнения запроса (dev.149)

Из ответа на явно отправленный запрос берутся corrections и suggestions (строковые массивы). До 6 вариантов, сначала исправления, затем похожие запросы; одинаковые варианты и исходный текст исключаются без учёта регистра. Ограничения: первые 64 элемента каждого массива, до 160 символов на вариант, без управляющих символов, невидимых форматирующих символов, прямых ссылок и известных команд режима. Нажатие только меняет текст поля; для повторной отправки требуется новое явное действие. Автодополнения по мере набора нет. Варианты доступны при пустой и частичной выдаче, не записываются на диск и очищаются при новом запросе, ошибке или отмене. Некорректные необязательные массивы не влияют на ссылки. Источник: https://github.com/searxng/searxng/blob/master/searx/webutils.py.


## Пагинация (dev.150)

После первой страницы доступна явная команда загрузки следующей. POST использует pageno=2…5, первая страница сохраняет API default 1. До 10 принятых ссылок с каждой страницы и до 50 ссылок в оперативной памяти; возможные дополнительные ссылки сверх лимита страницы не отображаются. URL дедуплицируются с сохранением первого появления; уже полученные URL не расходуют лимит новых ссылок при просмотре первых 200 элементов ответа. Пустая/повторная страница или достижение лимита прекращает дальнейшую загрузку, не доказывая полноту результатов. При сбое или отмене дополнительной страницы предыдущие ссылки остаются, повтор запрашивает тот же номер. Частичность сохраняется для всей выдачи. Новый запрос, смена режима или выход очищают сессию. Enter не инициирует дополнительную страницу, автоматической пагинации и записи результатов на диск нет. Источник параметра: https://docs.searxng.org/dev/search_api.html.


## Параметры поиска (dev.151)

В настройках встроенной веб-выдачи доступны период (всё время, сутки, месяц, год) и безопасный поиск (выключен, умеренный, строгий). По умолчанию сохраняется прежний запрос: без time_range и safesearch=1. Выбранные значения сохраняются локально вместе с адресом после OK; отмена не сохраняет черновик, отключение адреса сохраняет выбранные фильтры для повторного включения. Проверка подключения по-прежнему использует фиксированный публичный запрос с параметрами по умолчанию. Все страницы одного запроса используют одинаковые фильтры; изменение параметров скрывает старую выдачу, не запускает сеть автоматически. Внешний браузерный поиск не меняется. API передаёт time_range и safesearch только поддерживающим их поисковым системам: возможны неполная фильтрация и ограничения сервера, строгий режим не является гарантией отсутствия нежелательного содержимого. Источник: https://docs.searxng.org/dev/search_api.html.
