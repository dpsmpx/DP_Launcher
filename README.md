# DP Launcher

Lightweight, local-first Android launcher. Android 8.0+ candidate (API 26), target SDK 36. GPL-3.0-only.

[Requirements / требования](RESEARCH_AND_REQUIREMENTS.md) · [Roadmap](ROADMAP.md)

**0.1.0-dev.51 — Android 8 UI and frame decoder fixes, not a finished MVP.**
Native HOME, personal and opt-in accessible additional-profile catalog, workspace persistence, basic grid/folders and search. Includes drag, continuous folder gestures, backup, optional dock/badges, widgets, icon packs, algorithmic and media wallpapers. Dev.44 Android CI and Android 15 emulator QA passed. Physical-device verification and a signed candidate remain pending; do not use as a sole launcher yet.

Build: JDK 17, Android SDK 36, Gradle 8.13. Run `gradle :app:testDebugUnitTest :app:assembleDebug`.
CI creates a debug APK and compiles the separate Android test APK. The manual Android device QA workflow runs tests on a disposable Android 35 emulator; do not run gesture fixtures against important user data. The manual **Signed Android release** workflow on main requires repository Actions secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. It validates source, assembles and verifies a release APK, generates SHA-256 and update.json, and uploads an artifact. Publication is explicit (publish=true); development versions must be prereleases. Keep the same signing key for future updates; do not uninstall a debug build until you have exported its data. Debug and release certificates generally differ. The app verifies APK package, version and exact signer set against its installed APK before invoking Android installer. No silent install. Stable channel by default; opt-in prerelease and daily on-open checking. No release claimed until workflow succeeds.

Русский: рабочий прототип, реализация по согласованному ТЗ. Статус отдельных функций в ROADMAP.md.

Dev.29: initial [DP Wallpaper DSL](WALLPAPER_DSL.md) with preview and portable validation; dev.28 CI and device QA passed. New revision not yet verified.

Dev.30: standard solid colors and full HSV/HEX color picker; static fill, portable selection and ellipse DSL primitive. Dev.29 CI and emulator QA passed. New revision not yet verified.

Dev.31: DPW particles and fixed mathematical waveforms; dev.30 Android CI and emulator QA passed. New revision not yet verified.

Dev.32: local GIF import, preview and bounded playback. Dev.31 CI and emulator QA passed. New revision not yet verified.

Dev.33: optional local H.264 MP4 video wallpaper within HOME. Dev.32 CI and emulator QA passed. New revision not yet verified; system video wallpaper is a separate pending increment.

Dev.34: separate video-only WallpaperService and Android confirmation; dev.33 Android CI and device QA green. New revision not yet verified. When the video service is stopped, Android may retain the last frame or show black; select a different system wallpaper to exit.

Dev.35: best-effort static GPU fill after releasing system video, bounded internal player startup, and frame delivery / fallback color instrumentation. Dev.34 CI and emulator QA passed. New revision not yet verified.

Dev.36: local PNG/JPEG slots in DSL; dev.35 Android CI green, device QA failed on RGBX vs RGBA mismatch. EGL now requests 8-bit alpha; device QA pending.

Dev.37: explicit unencrypted ZIP export/import of wallpaper settings, DSL images and selected GIF/MP4. Existing workspace backups unchanged. Dev.36 Android CI and device QA green; new revision pending.

Dev.38: bounded constant arithmetic and phase-based motion formulas, preserving DPW 1. Dev.37 Android CI and device QA green. New revision not yet verified.

Dev.39: Matrix Rain built-in first in preset chooser; DPW 1 matrix and live value fields with separate consent. Dev.38 CI and device QA green. New revision not yet verified.

Dev.40: opt-in state conditions, event-driven clock/battery/notification invalidation, minute-aligned static refresh. Dev.39 CI and device QA green. New revision not yet verified.

Dev.41: journaled wallpaper media import, startup cleanup restricted to transaction IDs. Dev.40 CI was queued when this increment was prepared; new revision pending verification.

Dev.42: local Media3 video conversion, screen-sized crop/scale, configurable FPS/bitrate and trim loop. Dev.41 CI failed before runner start; retry rejected by GitHub. New revision pending verification.

Dev.43: fixed the dev.42 lint indentation error, transactional video preference rollback, CI timeouts and superseded-run concurrency, broader device QA source triggers. Dev.42 Device QA passed; Android lint failed (one error, 36 warnings). New CI pending.

Dev.44: cached bounded Matrix frame data and real-size glyph metrics; avoid evaluating motion for static DSL geometry. Dev.43 Android CI and device QA green; new CI pending.

Dev.45: shared Media3 export and actual-output validation, retained explicit resolution across SAF rotation, real synthetic-video export/trim/upscale/decode smoke test. Dev.44 CI and device QA green; new CI pending.

Dev.46: in-app offline script syntax guide and copy-for-AI, per-value styling, formats, static text, optional snap and custom Matrix grid; Media3 software decoder retry. Dev.45 Android CI green; device smoke failed on muxer watchdog. New CI pending.

Dev.47: fix dev.46 compilation by connecting the custom decoder through DefaultAssetLoaderFactory and Transformer.Builder.setAssetLoaderFactory, verified against Media3 1.8.1 source. Software-priority retry and full transcode test retained. New CI pending.

Dev.48: real bounded CPU frame-to-AVC fallback after Media3 errors, short SDR loops only (10s, 921600 output pixels, <=30 FPS); no automatic quality reduction. Dev.47 compiled and JVM/lint passed; emulator still stalled before encoder startup. New CI pending.

Dev.49: lower minimum API to 26 (Android 8.0), preserve modern API paths and exact update-signature checks via legacy platform APIs. Full emulator QA matrix API 26/35. Dev.48 CI green (53/53 Android tests); Media3 primary still stalled in emulator and fallback succeeded. Explicit [signed-candidate] main commits can produce signed artifacts only after both exact-commit CI workflows succeed, existing signing secrets required; no automatic public release. New CI pending.

Dev.50: fix Kotlin array variance in the platform signer adapter without changing exact signer matching. Add installed/archived APK signer regression on both emulator APIs. Dev.49 failed compilation; compatibility and signed candidate still pending CI.

Dev.51: guard API 28 accessibility headings, use View.minimumHeight on SeekBar, add bounded sequential native YUV decoding for short video loops on Android 8/8.1 and missing retriever frames. Original B-frame fixture and all tests retained. Dev.50 API 35 54/54 passed; API 26 51/54 and Lint 12 errors. New CI pending; no release publication.
