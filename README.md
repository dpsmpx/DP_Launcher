# DP Launcher

Лёгкий Android-лаунчер с единым рабочим столом, вложенными папками и настраиваемыми локальными обоями. Без обязательного аккаунта и облачного хранения.

**Android 8.0+ (API 26)** · Kotlin · GPL-3.0-only · Русский / English

[Сборки и релизы](https://github.com/dpsmpx/DP_Launcher/releases) · [Руководство](docs/USER_GUIDE.md) · [English overview](docs/EN.md) · [План развития](ROADMAP.md)

[![Android CI](https://github.com/dpsmpx/DP_Launcher/actions/workflows/android.yml/badge.svg)](https://github.com/dpsmpx/DP_Launcher/actions/workflows/android.yml)
[![Device QA](https://github.com/dpsmpx/DP_Launcher/actions/workflows/device-qa.yml/badge.svg)](https://github.com/dpsmpx/DP_Launcher/actions/workflows/device-qa.yml)

## Возможности

- Рабочий стол с гибкой сеткой, вложенными папками, жестами и поиском приложений, контактов и веб-ссылок.
- Опциональная системная навигация DP (назад, домой, недавние) без ROOT, ADB и Shizuku — [настройка и ограничения](docs/NAVIGATION.md).
- Архив редко используемых приложений, ярлыки, док, виджеты и настройка иконок.
- Алгоритмические обои, Matrix Rain, собственные скрипты DPW 1, GIF и видео; видео под прозрачным DPW, независимый фильтр, Matrix + данные.
- Библиотека сохранённых видео и скриптов с миниатюрами, отдельными изображениями, копированием и ZIP-архивом v2.
- Резервное копирование, перенос настроек и обновления через GitHub Releases.

## Скриншоты

<p>
  <img src="docs/screenshots/home.png" alt="Рабочий стол DP Launcher" width="270">
  <img src="docs/screenshots/settings.png" alt="Настройки DP Launcher" width="270">
</p>

Реальный интерфейс на чистом эмуляторе Android 15 (API 35), debug APK коммита `12090e2`.

## Установка

Скачайте подписанный APK из [Releases](https://github.com/dpsmpx/DP_Launcher/releases), если опубликован, либо из артефактов [Signed Android release](https://github.com/dpsmpx/DP_Launcher/actions/workflows/release.yml) (может требоваться вход в GitHub). Установите APK и выберите DP Launcher как приложение домашнего экрана. Сохраняйте доступ к системному лаунчеру; перед заменой сборки с другой подписью экспортируйте данные.

Первый публичный выпуск — 0.1.0. Эмуляторные проверки не заменяют проверку на физическом устройстве.

## Документация

| Документ | Назначение |
|---|---|
| [Руководство](docs/USER_GUIDE.md) | Жесты, рабочий стол, настройки и данные |
| [Обои](docs/WALLPAPERS.md) · [DPW 1](WALLPAPER_DSL.md) | Режимы, видео и синтаксис скриптов |
| [Приватность и резервные копии](docs/DATA_AND_PRIVACY.md) | Разрешения, форматы и перенос |
| [Разработка и выпуск](docs/DEVELOPMENT.md) | Архитектура, сборка, CI, подпись |
| [QA](QA_ACCEPTANCE.md) · [Roadmap](ROADMAP.md) | Проверки и незавершённые задачи |

Лицензия: [GPL-3.0-only](LICENSE).
