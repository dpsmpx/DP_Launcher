# Обои и заставки

Откройте меню пустой ячейки → Wallpaper либо настройки внешнего вида.

| Режим | Возможности |
|---|---|
| Системные обои | Android выбирает обычные или поддерживаемые живые обои |
| DP live wallpapers | Внутренний фон HOME или отдельная системная WallpaperService; Matrix Rain, Aurora, Orbits, Waves, палитры, скорость, интенсивность, лимит FPS, статический режим |
| Однотонный фон | Стандартные цвета, HSV и HEX #RRGGBB; сброс возвращает прежний эффект |
| GIF | Локальный файл, предпросмотр, ограниченное воспроизведение внутри HOME |
| Видео | Локальный MP4/H.264, без звука, предпросмотр и выбор внутреннего или системного режима |

## Видео

Конвертация локально: экранный размер/ориентация, максимальный FPS, запрашиваемый битрейт, crop или fit с чёрными полями, выбор начала/конца и предпросмотр цикла. Конвертер проверяет фактические параметры выходного AVC; исходный файл не изменяется. Основной путь Media3, повтор с предпочтением программного декодера, затем ограниченный CPU fallback для коротких SDR-циклов (до 60 секунд, 921600 выходных пикселей, до 30 FPS). На Android 8/8.1 и для фрагментов длиннее 10 секунд fallback использует последовательное чтение кадров. При несовместимых параметрах предлагается явное подтверждение более совместимого профиля (до 20 FPS, до 2000 кбит/с, пропорциональное уменьшение разрешения). Для подходящего исходного H.264 MP4 можно выбрать весь ролик без перекодирования, с отключённым звуком при воспроизведении; до 30 минут и 256 МиБ. Оба режима требуют успешного предпросмотра. Доступность кодеков зависит от устройства; при ошибке уменьшите размер, битрейт или длину. Системное видео требует подтверждения Android; при остановке предпринимается попытка статического заполнения, но возможен последний кадр или чёрный экран. Для выхода выберите другие системные обои.

## Свои скрипты DPW 1

В DP live wallpapers → Custom wallpaper scene доступны редактор, предпросмотр, применение, **Script syntax guide** и **Copy instructions for AI**. Скопируйте руководство в ИИ, опишите дизайн, вставьте полученный текст и проверьте предпросмотр. Скрипты ограничены декларативным синтаксисом, не исполняют произвольный код. См. [DPW 1](../WALLPAPER_DSL.md).

Импортируйте PNG/JPEG в четыре локальных слота (512 px на сторону, 1 MiB каждый). Настраивайте размещение, цвет, стиль, размер текста, выравнивание, шаблон, формат данных, сетку и опциональный snap. Часы, дата, батарея и уведомления требуют отдельного согласия; приватные уведомления только внутри активного разблокированного HOME. Системные обои и предпросмотр не показывают их.

Для переноса локальных ресурсов используйте отдельный архив обоев; см. [данные и приватность](DATA_AND_PRIVACY.md). Энергопотребление и поведение на реальных устройствах ещё подлежат измерению.

### Local wallpaper library
Prepared MP4 files remain after preview cancellation, selection changes and archive activation. Disable detaches the active video; explicit deletion removes the file. Saved videos offer preview/apply, rename, and non-destructive re-editing of the saved MP4 (trim, resolution, FPS, bitrate, fit). Named scripts offer save, edit, apply and delete; the legacy active source is captured before replacement. Editing an active script updates the displayed script. Library metadata and files survive workspace preference replacement; the existing portable wallpaper archive still exports only the active scene/media (not the whole library). DSL image slots remain shared. System-video composition is HOME-only.

Saved videos display individual and total file sizes and support persistent recent/name/size ordering. Script duplication creates a new named entry with the same source; edits do not mutate the original entry.

The Backup menu now offers a separate unencrypted library ZIP (schema 1): named DPW source strings and prepared MP4 files, up to 1024 scripts, 256 videos and 2 GiB total uncompressed payload per archive. Import merges copies with fresh IDs, never changes active selection, and stages video files behind a pending marker; unsuccessful pre-commit imports are cleaned up, uncertain commits are resolved on cold start. Use the existing active media archive separately for active settings, GIF and shared image slots. Per-script image ownership is not yet supported.

Saved video rows now include asynchronously decoded thumbnails. Thumbnails are bounded to 160×120, cached only in memory (4 MiB per open dialog), and released when the library closes; preview/playback remains separate.

Saved scripts track an active local entry ID separately from portable source text. Identical-source copies are independently selectable/deletable, and a saved script can be previewed without applying it. Legacy source-only settings are linked to a saved entry on first access.

Each saved DPW entry now has its own four image slots. Existing legacy shared slots are copied into older entries on first use; new scripts have empty slots. The saved-script action menu opens its own image editor and preview; duplicates copy image bytes and deletion removes only that entry's slots. Active media ZIP includes the active script's slots. Library ZIP schema 1 still exports source text and MP4 only; per-script assets will require the next archive schema.

Library ZIP schema 2 now stores per-script image slots under validated manifest entry names, with fresh local IDs on import. Script images and video bytes count toward the same 2 GiB uncompressed payload bound. The pending journal tracks both staged video IDs and image generations. Version 1 archives are still accepted, with empty independent image slots because they never included images. Active wallpaper settings and GIF remain in the separate media archive.

Wallpaper settings now include a unified library overview showing active script/video, counts and video storage. It opens existing management lists, combined preview and archive operations. Script rows render static 120×160 thumbnails off the UI thread, using only their own image slots and no private live data. Existing video list uses the same bounded row-cache mechanism.

Regression acceptance now includes actual export/import of a script with image and MP4, recovery of unfinished imports, and real debug-signed APK replacement preserving library metadata and media bytes. Script duplication/legacy capture stages images before publishing the entry. Rendering reads active image namespace without acquiring the archive streaming lock.

On e234de3 the debug APK upgrade 54→55 and full Device QA succeeded on API 26 and 35. This confirms automated byte-for-byte retention of named DPW, images and MP4 across package replacement, not physical-device or production-signed acceptance. See PHYSICAL_QA P17–P23.

Legacy image namespaces are migrated for every saved script before replacing active media. The active source identity cache avoids reparsing library JSON each frame; thumbnails coalesce queued recycled rows while retaining bounded cache. These new changes await CI; signed candidate 3039fcd is a separate verified snapshot.
