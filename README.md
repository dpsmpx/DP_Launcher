# DP Launcher

Lightweight, local-first Android launcher. Android 11+, target SDK 36. GPL-3.0-only.

[Requirements / требования](RESEARCH_AND_REQUIREMENTS.md) · [Roadmap](ROADMAP.md)

**0.1.0-dev.7 — encrypted and automatic backup increment, not a finished MVP.**
Native HOME, current-profile app catalog, workspace persistence, basic grid/folders and search. Basic drag and continuous folder gesture are now implemented in source; CI and physical-device verification remain pending; do not use as a sole launcher yet.

Build: JDK 17, Android SDK 36, Gradle 8.13. Run `gradle :app:testDebugUnitTest :app:assembleDebug`.
CI creates a debug APK; release signing and publishing are intentionally not configured in this first increment.

Русский: рабочий прототип, реализация по согласованному ТЗ. Статус отдельных функций в ROADMAP.md.
