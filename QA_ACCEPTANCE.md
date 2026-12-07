# MVP acceptance matrix — dev.45

Source-level coverage is not Android acceptance. No physical-device or signed-release results asserted here.

| ID | Coverage in repository | Remaining verification |
|---|---|---|
| AT01 | Catalog uniqueness/reinstall + 2000-entry JVM stress | Install/remove/update/locale, 50/200/500/2000 Android catalog |
| AT02 | Hierarchy, hidden archive model | Tap/folder navigation and restore on device |
| AT03 | Search/alias/layout ranking tests | IME, Enter/Back, rapid typing, rotate, hardware keyboard |
| AT04 | Atomic store + undo journal fault simulations | Kill process during import, restart/reboot, corrupt file |
| AT05 | Restore validation and transaction | SAF cross-DPI, missing packages, cancel and provider failure |
| AT06 | Update policy tests | HTTP errors, bad signature, real signed upgrade, cancel installer |
| AT07 | Opt-in accessible profiles, scoped reconciliation, quiet/unavailable filtering and five JVM tests | Work profile provisioning/quiet mode, OEM behavior and suspended apps; hidden Private Space remains unsupported |
| AT08 | Grid geometry/edge inset tests | HyperOS, gesture/3-button navigation, font scale, TalkBack |
| AT09 | System wallpaper/tint | Live wallpaper lifecycle; later own media/DSL |
| AT10 | Catalog stress, recycled grid/search, bounded local diagnostic samples | Measure startup, search, folder, PSS and frame times |
| AT11–13 | Drop rules and tree tests | Continuous gestures, all targets and uninstall cancel |
| AT14–15 | Archive, lock, search modes, Dock policy | Real UI and four folder views |
| AT16 | Backup formats/rotation/crypto/journal tests | SAF revoke, Doze, reboot, share and Keystore failure |
| AT17–20 | Model/geometry/hover tests | Orientation, full grid, pinned shortcuts, folder marker |
| AT21 | Delimited inventory and crypto tests | JSON roundtrip via Android, password and malformed file |
| AT22 | Badge display policy | Grant/revoke notification access, current profile counts |

Device matrix: Android 11, 13, 15, 16 where available; prioritize Redmi Note 13 and Poco X7 Pro. Record OS/build, navigation mode, display density, APK version and signer. Test on a secondary launcher setup or keep system launcher available. Export data before changing signing certificate. No acceptance claim until measured.

Performance targets from requirements: cold startup p95 <=500ms, warm HOME <=150ms, search <=50ms, folder <=100ms, PSS <=60MiB at 500 apps, 2000-entry stress, APK <=5MiB provisional. Use actual measurements, not inferred timings from JVM tests.

Device smoke (non-destructive): `bash scripts/device-smoke.sh`. Reports am start -W, PSS and gfxinfo for an already installed APK; not a controlled cold-start benchmark. In-app Settings → Performance diagnostics displays preparation latency (not frame presentation), current PSS and cell reuse counts. Record actual test results separately.

Android test APK: `gradle :app:assembleDebugAndroidTest`. Run on a fresh disposable emulator: `gradle :app:connectedDebugAndroidTest` or dispatch Android device QA. Initial four tests: private isolated AtomicFile roundtrip/corruption, JSON inventory, crypto, downward swipe from empty cell. Compilation is part of regular CI; runtime is not until separate workflow executes. Full AT matrix remains open.

Additional instrumented settings navigation test: rightward swipe, workspace page, return to section list. Accessibility preset uses 56dp cells and 32dp icons. TalkBack and font-scale acceptance remain open.

Dev.17 adds a cancelled long-press drag and a durable journal recovery test using isolated storage. The latter simulates interruption; actual process kill/restart is still pending. Device QA now also triggers on main pushes changing app/src/androidTest or its workflow. Regular CI reports actual debug APK size; a warning is not a failed build. Runtime results are not yet recorded.

Dev.18 adds five instrumented tests covering Keystore rotation and missing-key rejection, SAF missing grant, persisted collision strategies, nested folder deletion and committed New-folder drag. The mutating drag is skipped unless the disposable-emulator runner argument dpDisposable=true is explicitly set. Debug APK dev.17 measured 2,988,960 bytes in CI 47843149713; signed APK size pending. Positive SAF grant/write and real device timing remain open.

Device QA dev.17 run 47843149835 failed at cold Activity launch (PhoneWindow.getInsetsController, null DecorView). Five of seven tests completed, one failure, process crashed. Fix in dev.18 follow-up: attached current root controls status-bar visibility. Device QA must be rerun before acceptance.

Dev.18 CI 47844037133 green, debug APK 2,990,992 bytes. Device QA 47844037238: 8/12 passed, four failures caused by targeted input injection UID mismatch; no process crash. Dev.19 uses direct Activity MotionEvent dispatch (not OS input injection); system edge arbitration remains manual/device acceptance. Per-folder access mask and storage roundtrip added. Runtime confirmation pending.

Dev.19 run 47845516078: 11/13 passed; remaining drag tests fail at hold activation. Follow-up uses attached child screen-space hit testing, bounded overlay wait and gesture-state diagnostics. Confirmation pending; actual OS navigation still separate.

Run 47846693509: 11/13; both drag tests miss source slot before hold. Fixture now validates attached visible geometry and dispatches DOWN atomically with coordinate capture. No test disabled; runtime confirmation pending.

Run 47848100159: 11/13; both drag fixtures timed out with attached grid containing 48 children. Follow-up replaces screen coordinate hit testing with window-local layout bounds and adds Android geometry regression; no existing test disabled. Actual system input routing remains outside direct dispatch coverage.

Confirmed baseline dev.19: Android CI 47849489059 green, 69 JVM tests; Device QA 47849489050 green, 14/14 instrumented tests (no skips), including drag commit/cancel. APK 3,004,076 bytes. Dev.20 adds external backup browsing, manual snapshot and missing-grant regression, plus disposable emulator benchmark. Results pending; physical-device targets and positive SAF provider access are not yet verified.

Dev.20 CI 47850948987 / Device QA 47850948872 green, 70+15 tests. Debug APK 3,022,300 bytes. Emulator cold activity launch n=5 median 748 ms, max 938 ms; not first usable frame. Dev.21 adds owner-requested recursive app extraction and desktop alphabetical compaction, preservation/lock/capacity tests, persistence and package search. Runtime verification pending.

Dev.21 Android CI 47852291375 and Device QA 47852291350 green. Dev.22 adds static icon pack discovery/selection, fallback and bounded appfilter parser instrumentation. Real third-party pack installation, removal/reinstall, work-profile badging, and visual fidelity still require device verification. Widget host not implemented in this increment.

Dev.22 CI 47855507806 / Device QA 47855507836 green. Dev.23 adds one optional native widget shelf, sizing policy, durable device-local pending/active binding state and tests. Real system bind denial/approval, configuration, updates, clicks, process death, provider removal and resizing require device verification. No portable widget IDs, no arbitrary widget placement. 

Dev.23 Android CI 47856714207 / Device QA 47856714285 green. Dev.24 adds four-widget cap, ordered two-column shelf layout, legacy ID migration and tests. Full/half width, height, order and fixed app capacity handled without altering app placement. Actual provider bind/configuration, RemoteViews sizing and arbitrary in-grid placement still unverified or not implemented, respectively.

Dev.24 CI 47859673088 / Device QA 47859673195 green. Dev.25 prepares catalog metadata off the UI thread, indexes search terms and measures first ready desktop pre-draw from Activity creation separately from am start TotalTime. New emulator test exercises isolated real AppWidgetHost ID allocation/deletion (not provider binding). Physical startup p95 and full provider lifecycle remain unverified.

Dev.25 CI 47861321662 / Device QA 47861321611 green; APK 3,120,848 bytes; emulator n=5 Activity TotalTime median 477 ms/max 494 ms, ready pre-draw from Activity creation median 399 ms/max 412 ms. Dev.26 adds deterministic backup protocol success/failure/retention tests and Android portable icon pack preference roundtrip. Actual DocumentsProvider grant/write/rename behavior remains manual acceptance; no real provider pass claimed.

Dev.26 CI 47868347864 / Device QA 47868348083 green. Dev.27 adds individual personal app icon overrides and portable backup validation. Actual icon pack installation, resource previews and physical-device rendering remain unverified. No user image import or dynamic calendar support.

Dev.27 CI 47870587780 / Device QA 47870587861 green. Dev.28 adds optional internal and system algorithmic wallpapers, bounded policy and bitmap rendering tests. Actual system wallpaper picker/application, background scheduling, thermal/battery and physical rendering acceptance remain pending. No DSL, GIF or video yet.

Dev.28 CI 47872556880 / Device QA 47872556967 green. Dev.29 adds bounded DSL parser/renderer and portable source tests; no new runtime results yet. Physical wallpaper lifecycle, battery and performance remain open.

Dev.29 CI 47875710411 / Device QA 47875710210 green. Dev.30 adds exact solid pixel rendering, non-animation policy, RGB backup validation and ellipse parser tests. Native HSV/HEX UI interaction, system wallpaper selection and physical visibility/contrast remain pending.

Dev.30 CI 47877514940 / Device QA 47877514166 green. Dev.31 adds particle/waveform bounds, deterministic phases, animated/static pixel rendering and backup roundtrip. Actual physical wallpaper performance, picker UX, power and lifecycle still require device verification.

Dev.31 CI 47878784249 / Device QA 47878784025 green. Dev.32 adds GIF container bounds and two-frame native decode/render test. Real picker, lifecycle, hardware composition and battery not yet verified; GIF is local only and not included in backup.

Dev.32 CI 47885749300 / Device QA 47885749343 green. Dev.33 adds bounded internal video selection, native metadata extraction fixture and lifecycle policy tests. TextureView playback, system video, hardware decoder selection, battery and physical memory are not verified; system video not implemented yet.

Dev.33 CI 47888614956 / Device QA 47888614896 green. Dev.34 adds dedicated video service and Android MediaPlayer cancellation/Surface ownership test; native system picker and actual decoded frame output still require acceptance. Last-frame or black fallback is documented, no Canvas on video Surface.

Dev.34 CI 47890295111 / Device QA 47890294950 green. Dev.35 adds actual video buffer arrival and static EGL color/reconnection tests. New results pending. Actual WallpaperService display, video-to-EGL handoff on OEM devices, resource measurements and signed release remain open.

Dev.35 Android CI 47891780142 green; Device QA 47891780185 failed due to RGBX/RGBA buffer format mismatch. Dev.36 explicitly requests alpha 8 and retains RGB pixel test with opaque-alpha assertion. Also adds local DSL image syntax and bitmap tests. New results pending.

Dev.36 Android CI 47893955302 / Device QA 47893955215 green. Dev.37 adds explicit wallpaper ZIP archive and staging/rejection tests. Full SAF export/import, durable activation/recovery under process death, archive encryption and playback after transfer not verified.

Dev.37 CI 47895625960 / Device QA 47895626012 green. Dev.38 adds bounded arithmetic/motion parser tests and pixel/static/backup instrumentation; new results pending. Physical frame-time and power not measured.

Dev.38 CI 47897417870 / Device QA 47897417583 green. Dev.39 adds integer grid, privacy gates, Matrix frame and live field tests; real notification permission/lock screen and physical viewport/performance pending.

Dev.39 CI 47899292840 / Device QA 47899292698 green. Dev.40 conditional state tests, scheduling tests and bitmap fail-closed test added; physical broadcast, lock/revocation and power behavior unverified.

Dev.41 adds two simulated cold-start archive recovery tests, including preservation of unrelated and active image generations. Dev.40 CI was queued at inspection. Actual abrupt process death, filesystem failure and manual-media concurrency not validated.

Dev.41 workflow startup_failure, zero jobs, retry 403. Dev.42 adds conversion settings, trimming, Media3 export and revised bounds. Verify actual portrait/landscape output, clipping, FPS reduction, small-video upscale, cancellation, archive roundtrip and real device decoding; no successful new CI yet.

Dev.42 Device QA 47902937681 green; Android CI 47902937460 failed one SuspiciousIndentation error (36 warnings). Dev.43 corrects source and adds injected video preference rollback tests, without disabling lint. CI pending.

Dev.43 CI 47907099380 / Device QA 47907099240 green. Dev.44 adds cached matrix frame and rotated bitmap tests; hardware performance, edge pixels on OEM fonts and physical conversion still open.

Dev.44 CI 47908852466 / Device QA 47908852338 green. Dev.45 adds a real Media3 transform/decode smoke test (not yet run) and output policy JVM test. Full picker/trim UI, rotation across picker, HDR/VFR/HEVC, vendor encoder and long-video cancellation/size, power and signed install remain open.

## Current readiness (dev.45 source; dev.44 verified)
| Area | Source / automated baseline | Outstanding gate |
|---|---|---|
| Workspace / hierarchy / gestures / search | Implemented; model and emulator fixtures | AT01–03, AT08, AT11–15, AT17–20 on physical devices |
| Backup / inventory / recovery / update | Implemented with validation, crypto and journal tests | Actual provider, restart, password/restore and signed upgrade AT04–06,16,21 |
| Profiles / badges / appearance / widgets | Partial Android coverage | Work profile, permissions, widget host and OEM behavior AT07,08,17,22; hidden Private Space unsupported |
| Backgrounds / DSL / media | Render and policy tests pass through dev.44 | New real transform smoke pending; device wallpaper lifecycle, notification privacy, codec matrix, frame and power measurements AT09,22 |
| Performance / release | Emulator diagnostics and manual signed workflow | Physical p95/PSS/size targets AT10, verified signing and installation |

No release or full acceptance claimed. Historical per-increment notes above describe their own revisions.

Dev.45 CI 47910815668 green; Device QA 47910815663 50/51 passed, Media3 watchdog after 25s without muxer sample. Dev.46 attempts software-prioritized decoder and retains real test, adds DSL styling/grid and privacy renderer tests. New CI pending.

Dev.46 Android CI 47912834988 / Device QA 47912834922 failed Kotlin compilation (setDecoderFactory unavailable in Media3 1.8.1). Dev.47 uses verified upstream asset loader API; prior export runtime issue and new DSL tests still await execution. No test disabled.

Dev.47 Android CI 47913803902 green; Device QA 47913803418 failed one real transform (25s muxer watchdog even with software decoder). Dev.48 preserves primary attempt, exercises independent native CPU fallback for bounded short clips and validates actual decoded output; adds separate fallback and pure policy tests. CI pending. Do not equate fallback success with primary Media3 success.

Dev.48 CI 47915607394 and device QA 47915607230 green, 53/53 Android tests, debug APK 11,347,199 bytes. Full logcat confirms CPU fallback was used for stalled Media3. Dev.49 compatibility branches and API 26/35 matrix, signed artifact candidate conditional on both CI checks. No physical or final-release acceptance claim.

Dev.49 all three CI jobs failed compileDebugKotlin, before tests, on PlatformPackage.signatures array variance. Dev.50 corrects the type and adds real installed/archive signer identity regression. API 26/35 QA and gated signing pending.

Dev.50 API35 54/54 green; API26 51/54 and Android Lint 12 errors. Dev.51 fixes API guards and adds real sequential YUV decode and color policy regressions while preserving both video conversion tests and original fixture. API26/35 CI pending. No public release.
