# Проверка качества и приёмка

## Последний подтверждённый baseline

Коммит [4ce5854](https://github.com/dpsmpx/DP_Launcher/commit/4ce585467b29a6f1bb7c4440596b6fe640719473), версия 0.1.0-dev.51:
[Android CI №57](https://github.com/dpsmpx/DP_Launcher/actions/runs/47922578300) — success;
[Device QA №40](https://github.com/dpsmpx/DP_Launcher/actions/runs/47922578357) — success на API 26 и 35.
Это не подтверждение следующего коммита, физической приёмки или подписанного релиза. Исправление проверяет реальные PTS всех несинхронных кадров исходного MP4, без отключения тестов.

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
