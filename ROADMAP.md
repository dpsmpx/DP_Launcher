# MVP implementation ledger

Status: 0.1.0-dev.2; interaction increment, not an MVP release.

## Increment 1 — implemented in source, pending CI/device verification
- Android project (Kotlin, native Views, API 30–36), GPL-3.0-only, HOME role.
- Pure Kotlin transactional hierarchy model: unique entries, one package ID for current profile, separate orientation slots, folder merge/delete, cycle protection, hidden New, lock, search, three collision policies, no mutation on invalid transaction.
- Atomic JSON storage with fail-closed corrupted-data path. No migration/recovery UI yet.
- Current-profile LauncherApps catalog, automatic initial categories, unknown/new apps in New; basic grid, folder taps, search via upper swipe with IME/history, settings right swipe, empty-space menu.
- Basic settings for lock, archive/New, collision, role, wallpaper chooser. Temporary item menu for early manual inspection, NOT the agreed final drag UI.
- JVM unit tests and one CI job for tests/lint/debug APK. No claim of passing until run.

## Increment 2 — source implemented, CI/device verification pending
- CI run 47819532303 failed before compilation: setup-android@v3 requested retired SDK package tools. Use runner SDK and explicit platform/build-tools 36; retain test/lint/assemble gates.
- 300 ms hold starts normal drag, horizontal left swipe starts expanded drag; floating icon, translucent side panels, nested target list, root target, info/rename/remove and secondary activity drop targets. Uninstall delegated to Android; cancellation does not commit.
- Drop planner uses immediate folder creation preview and selected placement strategy after >500 ms; changes commit on release. Folder target hover also switches to slot placement after threshold (engineering default).
- Upward swipe from a folder opens continuous quick-launch grid; scope direct/descendants configurable. Normal folder tap remains default; additional flat-tree/quick-row modes still pending.
- Archive no longer consumes ordinary root slot (storage migration); folder target traversal and scope tests added. Save rollback on drag failures.
- Known limits: no physical screen capacity mode yet; scroll grid renders all entries; translucent panel hit priorities and gesture arbitration need device tests; quick grid long-list scrolling and visual polish pending; current personal profile only; no signed APK.

## Next increment — core interaction completion
- Test and refine drag interaction, including multi-touch cancellation, hover target feedback, scrolling and lock; add fixed-workspace capacity constraints and gesture instrumentation.
- Complete four access modes (ordinary tap and continuous upward gesture implemented; flat tree and quick row pending), precise gesture arbitration and scroll/physical single-screen modes.
- Improve grid capacity: reserved archive is not a visible slot, fit/bounds, no off-screen entries; icon and folder appearance; orientation policy; lock semantics for all changes; reinstall positions and profile identity; catalog async/diff and robust failure handling (currently only personal profile, no icon cache).
- Search modes/history/recents/frequency, aliases/transliteration, Usage Access optional, accessibility, RU/EN refinement, insets and gesture tests.

## Following increments — completeness
- Manual/periodic/change-trigger backup, SAF/share, import preview, optional password encryption + Keystore, inventory roundtrip JSON/CSV/TXT.
- Browser pinned shortcuts, PWA, manual URL, recommendations, system wallpaper and themes, optional dock/badges.
- Signed release pipeline using KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD; signed update checks and installer verification. No secret values stored.
- Device/CI verification against AT01–AT22; performance budget measurement; no 1.0 release before acceptance.
- Later: widgets, icon packs, bounded wallpaper DSL, GIF/video.

Engineering choices: AGP 8.13.2, Gradle 8.13, Kotlin 2.2.21, JDK 17, no UI dependencies; app id com.dpsmpx.dplauncher. No root. Build/toolchain choices subject to CI. Debug builds only; no release tag.
