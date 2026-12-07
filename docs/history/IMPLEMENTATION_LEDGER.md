# MVP implementation ledger

Status: 0.1.0-dev.51; latest fully green baseline dev.48, Android 8 UI and decoder fixes, not an MVP release.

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

## Increment 3 — source implemented, verification pending
- CI 47820558920: SDK setup passed; Kotlin compilation failed because View.parent shadowed HomeActivity.parent. Rename the container field to currentFolder.
- Four folder access representations: ordinary, continuous upward gesture, grouped flat descendant view (launch-only, return to normal view to edit), optional frequent-app row.
- Adjustable cell and icon size, fixed root capacity with cancelled overflow drops, configurable shared/independent orientation slots. If a changed window cannot fit existing layout, show explicit scrolling fallback instead of hiding entries. Fixed capacity measured from window metrics; physical testing pending.
- Folder color/app-icon choice and small folder marker; persisted appearance, capped drawable-state cache.
- Local launch count and time, empty-search history/recent/frequent, reset actions, scrollable settings. No system Usage Access yet.
- Added capacity, style/lock, usage ranking tests. Device verification still required.
- Known limits: no real fixed-mode testing, only current profile, no full adaptive coordinate migration, flat view not editable, search stats local only, quick chooser long-list scrolling pending, no signed release.

## Increment 4 — search and usage, verification pending
- CI 47821645904: SDK, Kotlin compilation, unit tests and assembleDebug succeeded; lint failed GestureBackNavigation. Native OnBackInvokedDispatcher for API 33+, explicitly limited legacy fallback for API 30–32. Lint retained.
- Local aliases, RU/EN transliteration, keyboard correction, stable match ranking and archive filtering. Edit alias from search result long press or extended drag.
- Optional system Usage Access using Android app-op and worker event scan; local stats remain default, overlapping counts are not added. No continuous polling. Usage estimates limited to available event history.
- Opt-in unused-app recommendations with configurable observation interval; explicit multi-select archive confirmation; lock respected. No automatic archival.
- Four new JVM tests for search, archive privacy and observation rules.
- Historical pending items addressed in increment 5; profile catalog, backup, signed release and device validation remain.

## Increment 5 — reinstall and web shortcuts
- CI 47822572084 fully green (19 unit tests, lint, debug APK artifact).
- Persist non-occupying former positions for removed apps (bounded 4000), configurable restore, conflict or deleted parent falls back to New. Check both orientation slots and active fixed capacity. System reconcile allowed under lock.
- Manual HTTP(S) URL shortcut in New, canonical identity, duplicate rejection, default browser launch. Separate WEB/PINNED types participate in folder tree/search/drag; removal never uninstalls browser.
- Browser/system pin request handler with user confirmation, current-profile validation and acceptance; startShortcut and publisher icon fallback. Installed WebAPK handled by existing LauncherApps catalog when exposed. Pin restore across devices and browser compatibility remain unverified; publisher unpin reconciliation pending.
- Five new tests for former positions and URL/pin identity. Device tests needed, especially pin requests and browser behavior.

## Increment 6 — manual backup and inventory
- CI 47823710865 fully green: compilation, 24 JVM tests, lint, debug APK artifact.
- Native SAF create/open document for versioned JSON layout/settings backup, validation and preview, internal pre-import recovery, explicit confirmation, lock enforcement. Missing app placement preserved by existing reinstall mechanism; no APK installs.
- Export and read inventory JSON/CSV/TXT (quoted UTF-8 TSV or package-only text); visible launchable current-profile packages with label and available installer package/label. Missing packages preview only.
- Bound import size, validate hierarchy/schema, positions, types and allowed settings; exclude usage/search history, system permission states. Six new JVM codec tests (delimited formats).
- Manual backup currently unencrypted and saved only by explicit user choice. No sharing, schedules, encrypted backups or Keystore yet; import uses separate atomic workspace and preference stores, recovery snapshot available but cross-store crash atomicity not guaranteed. SAF/provider and actual device testing required.

## Increment 7 — encrypted/automatic backup, verification pending
- CI 47825323665 failed Lint SuspiciousIndentation in WorkspaceStore; indentation corrected, lint retained.
- Portable password envelope DPBACKUP1: PBKDF2-HMAC-SHA256 600000 iterations, random salt, AES-256-GCM, per-copy random nonce, authenticated header, strict limits; encrypted SAF import/export and share.
- Optional automatic key wrapping via Android Keystore; no plaintext password persisted, encrypted job fails closed if key unavailable. Password required for portable import.
- Opt-in persisted JobScheduler periodic and coalesced change-trigger jobs, internal rotation (default 7 copies), status and local copy restore/share. Layout persistence schedules change job. Android schedules best-effort, not exact alarms. No foreground service.
- Read-only scoped content URI provider for explicit Android Sharesheet, cache expiry on subsequent share. Three JVM crypto tests. Existing plaintext copies are not retroactively encrypted.
- Pending: external SAF directory for automatic backups, settings-only change triggers, notification on failed job, cross-store crash atomicity, password rotation/recovery UI and Android runtime verification. Internal pre-import recovery remains plaintext inside app sandbox.

## Increment 8 — owner device feedback and workspace refinement
- CI 47826095712 green: tests, lint, APK and artifact.
- Owner feedback U40–U42: search downward swipe from any empty desktop position or upper area; full available grid height even with few icons; independent left/right adjustable padding, default automatic system-gesture insets plus 12dp; shorter left-swipe threshold 18dp; no forced back gesture exclusion.
- Grid fills viewport including bottom remainder; drag auto-scroll on workspace and folder list; continuous folder chooser edge auto-scroll. Four pure geometry/gesture tests.
- Included edge preferences in backup and coalesced settings-change backups for portable settings; external SAF directory still pending.
- Physical device verification of OEM gesture arbitration, screen inset geometry and rotation remains required.

## Increment 9 — external backup and appearance
- CI 47829731182 fully green, 37 JVM tests, lint and APK artifact.
- Automatic SAF tree selection with persisted read/write grant; dedicated DP Launcher Backups subdirectory; write temporary file, verify bytes, rename before rotation. Rotate only recognized backup names, do not delete unrelated documents. Providers without rename/delete support may report failure; no silent internal/plaintext fallback.
- Optional error notifications, password rotation for future copies, last success/error status, settings-change jobs remain coalesced. Preserve pending change jobs when reconfiguring periodic schedules.
- Workspace wallpaper dimming and four tint presets, optional hidden status bar, auto/portrait/landscape orientation, settings included in backup. Android large-screen orientation restrictions and exact inset geometry require device tests.
- Two JVM retention tests. External restore uses existing SAF import; external backup list UI and cross-store import journal still pending.
- Next: Dock, notification dots/counts, complete visual settings, signed release pipeline/update checks; core physical-device QA remains open.

## Increment 10 — optional dock, badges and UI theme
- CI 47830687022 failed Android Lint: two errors, first reported WrongConstant for SAF flags. Use explicit READ|WRITE flags after checking grant. Full lint/test reports now uploaded even on failure. Second error not visible in previous log; new CI must confirm.
- Optional dock off by default, manual/recent/frequent modes. Virtual references preserve unique primary placement and hide archived entries; manual selection up to 12, visible row constrained by columns. Reserve dock height in grid geometry; reject enabling if fixed capacity would overflow.
- Optional dot/count notification indicators, default OFF, explicit Android notification listener permission; only transient package counts of active current-profile non-summary notifications, no text/history saved, cap display at 99+. No unread-message claims.
- Dark/light native dialog/settings theme, independent wallpaper tint; portable dock/theme preferences included in backups (notification permission and badge mode remain device-local).
- Three JVM tests. Real device testing of notification listener, dock layout, system bars and theme contrast pending.
- Next: signed release pipeline/update checks, core/device QA, recovery journal and remaining UX polish.

## Increment 11 — signed release pipeline and updater
- CI 47833192325 fully green, 42 tests, lint, debug APK and diagnostics.
- Manual main-only signed workflow with four existing secret names; explicit publish toggle default false, prerelease default true. Validate tests/lint, verify signed APK, generate SHA256/update.json from actual APK metadata; publish immutable new tag only after successful signing. No secrets read or configured by the app. No debug signing fallback.
- GitHub REST stable/latest and opt-in prerelease checks, ETag cache, bounded HTTPS redirects/assets, versionCode comparison, explicit download, SHA-256, exact package/version/signer comparison; scoped content provider and Android installer. Auto check opt-in on activity resume at most daily; no background update service or silent install.
- Four JVM policy tests. Signed release workflow and Android update integration not run yet; requires configured secrets and real device. Debug-signed APK cannot normally upgrade to release-signed APK; export/import before switching. Exact signer matching intentionally does not support signing-key rotation yet.
- Next: CI verification, signed artifact validation, recovery transaction journal, device acceptance and optimization.

## Increment 12 — import recovery and catalog scaling
- CI 47834637480 fully green: 46 tests, lint, APK and diagnostics.
- Durable private undo journal across workspace and portable settings. Startup rolls back interrupted imports; commit point is journal removal. Automatic backup snapshot synchronized with import; pending journal prevents mixed-state export. Existing pre-import recovery retained.
- Reconcile uses per-parent occupied slot sets/cursors rather than scanning all entries per insertion; folder traversals group children once; drag lookup reuses rendered slot map.
- Defensive slot ceiling 10000 and folder ancestry ceiling 64 prevent pathological restored layouts; invalid operations fail without changing hierarchy. These bounds are engineering defaults, not user-specified limits. Large actual view grids still need virtualization.
- APK parsing uses .apk temporary suffix. Four simulated transaction and three scale/validation tests. QA_ACCEPTANCE.md tracks source coverage versus device acceptance.
- Signed workflow not dispatched: current GitHub connector exposes read/rerun but not new workflow dispatch. No signed release or device timing claims.
- Next: runtime acceptance, grid virtualization, device instrumentation, signed workflow and profile handling.

## Increment 13 — recycled grid and local performance diagnostics
- CI 47835669801 green: 53 tests, lint, debug APK and reports.
- Native GridView recycling for scrolling primary grids, actual adapter position equals workspace slot (including holes); fixed grid retains existing geometry. Hit testing resolves visible child by adapter position; drag edge scrolling and hover timer preserved.
- Recycled ListView for search results, all results remain accessible; Enter launches first result. Reuse icon views with independent search icon padding. History retained even if query currently has no matches.
- Skip rebuilding unchanged workspace on catalog resume unless package callback, layout change or dynamic dock usage change. Package callbacks invalidate display. Precompute transliterated query.
- Bounded process-only render/search/scan preparation samples, PSS snapshot, creation/reuse counters and read-only ADB smoke helper. Four JVM tests. Flat folder and continuous chooser still eager; device testing needed for GridView touch, accessibility, hover and scroll behavior; no measured latency claim.
- Next: Android instrumentation/device acceptance, further recycling, profile handling and signed workflow execution.

## Increment 14 — recycled folder views and Android instrumentation
- CI 47837494557 green: 57 JVM tests, lint, APK and reports.
- Continuous quick folder chooser now uses recycled GridView, pointer position maps directly to current visible entry and hover/edge scroll use adapter position; prevent stale selection after recycled children.
- Grouped flat folder view uses recycled ListView rows with headers and bounded icon cells, retains launch-only behavior and hierarchy; three JVM grouping tests.
- Claimed gesture cancellation consumes remaining multi-touch tail rather than forwarding unmatched events.
- Add AndroidX test-only runner and four instrumented tests: isolated AtomicFile roundtrip/corruption, Android JSON inventory, Android crypto, empty-cell downward search gesture. Regular CI compiles test APK; separate manual disposable Android 35 emulator workflow runs connected tests and uploads reports. No runtime results yet.
- Remaining: full gesture/SAF/Keystore/device matrix, profile identity, signed release validation. No extra production UI dependencies.

## Increment 15 — accessible additional profiles
- CI 47838673528 green: 60 JVM tests, lint, debug/test APK compilation. No device workflow dispatched.
- Opt-in LauncherApps accessible profiles; personal IDs unchanged, extra IDs scoped by installation namespace and Android user serial. Badged icons, profile-aware launch/stats/app details, no cross-profile uninstall intent (use correct app details).
- Reconcile only successful nonempty profile scans, preserve temporary unavailable IDs; unavailable extra apps hidden from grid/search/dock/folder quick modes/recommendations, positions remain reserved. Profile broadcasts invalidate extra entries and refresh. No hidden-profile permission or Private Space support.
- Inventory remains current personal profile only; full layout backups can include additional profile metadata (explicitly disclosed in opt-in dialog). Extra IDs are installation-local: cross-install restore does not automatically rebind work apps. No device proof yet, work profile provisioning/quiet transitions/suspended apps and profile removal cleanup require further testing.
- Five JVM tests for identity, scoped reconciliation, hidden visibility and collisions. Next: Android QA expansion, accessibility, signed artifact and private-space design separately.

## Increment 16 — settings navigation and accessibility
- CI 47840751849 green, debug and test APK compilation.
- Six settings sections: workspace/gestures, folders/shortcuts, search/recommendations, appearance, system/profiles, data/updates/diagnostics. Retain all existing controls; Back returns to sections.
- 56dp accessibility preset, 48dp minimum settings controls, headings, folder content descriptions, capacity checks for side insets. No automatic changes to compact default.
- Restrict search editor launch to GO/Enter and fix empty transliteration match. One JVM regression test; one additional Android gesture/settings navigation test (runtime pending).
- Next: emulator/runtime acceptance, remaining gesture and accessibility gaps, signed artifact, performance measurements.

## Increment 17 — runtime QA and search regression
- CI 47841467001 failed: 65/66 JVM tests passed, SearchEdgeTest failed because the single Cyrillic character ь maps to Latin m and matches Camera. Restrict keyboard layout correction to queries with at least two characters and a letter/digit in the alternative; direct/transliterated matching retained. Add explicit regression for literal and multi-character wrong-layout search.
- Instrumented cancelled long-press drag test (stable gesture overlay ID) checks overlay activation/removal and unchanged persisted workspace. Additional isolated Android storage test simulates interrupted import with a durable journal and verifies fresh-store rollback of both stores. This is a simulated interrupted process, not a real kill/restart test.
- Device QA automatically runs on main pushes changing instrumented test sources or its workflow, in addition to manual trigger; ordinary changes retain fast CI. Android CI records actual debug APK bytes in summary and artifact, warning above provisional 5 MiB budget.
- Runtime emulator results, signed artifact and physical-device verification remain pending. Next: review runtime reports, fix any device-test failures, expand tests for actual committed drops, profile transitions, SAF and Keystore, then release readiness.

## Increment 18 — placement and backup integration QA
- Android CI 47843149713 green (67 JVM tests, lint, both APKs); debug APK measured 2,988,960 bytes (2.85 MiB, below provisional 5 MiB). Device QA 47843149835 completed failure: 5/7 tests completed, one failure and process crash. PhoneWindow.getInsetsController dereferenced null DecorView during HomeActivity.onCreate/resetRoot. Fixed by applying status-bar visibility through the attached current root, not PhoneWindow before content creation. Runtime confirmation pending.
- Five added instrumented tests: Keystore key wrapping/rotation and fail-closed missing key using isolated test alias, SAF rejection without persisted permission, persisted collision strategies with independent landscape coordinates, nested folder deletion preserving subtree, actual UI drag committing New folder to an empty desktop cell.
- Actual mutating UI test requires explicit dpDisposable=true runner argument (set on disposable CI emulator); restores original workspace afterward. Other integration tests use isolated files/key names. Positive SAF provider selection/write/rename/rotation is still unverified.
- Signed release workflow now reports actual signed APK size; signing not performed/published by this commit.
- Next: inspect emulator reports and correct any failures; expand runtime acceptance (including positive SAF grant and profile transitions), improve release readiness and measure startup/PSS.

## Increment 19 — folder access overrides and gesture test delivery
- Android CI 47844037133 green; APK 2,990,992 bytes. Device QA 47844037238: all 12 tests completed, eight passed, four gesture tests failed due to targeted input injection UID mismatch (not gesture assertions); previous launch crash no longer reproduced.
- Gesture fixtures now dispatch MotionEvents on the Activity main thread with window-local coordinates and original raw screen coordinates. Tests still verify actual Activity/View logic and persisted layout; OS input routing, edge gesture arbitration and IME behavior require separate device QA. Wake/unlock disposable emulator before testing.
- Per-folder access overrides (flat, continuous, quick row), independent from global defaults, optional inheritance; normal folder view remains reachable without changing global preferences. Persist mask in workspace schema 1 (optional field, old backups compatible), respect layout lock. Two JVM tests and one instrumented storage roundtrip.
- Next: verify all test results, then actual OS gesture/device acceptance, SAF positive path, signed artifact and performance measurements.

## Dev.19 gesture follow-up
- Android CI 47845516003 green. Device QA 47845516078: 11/13 passed; search/settings gestures now pass, both long-press drag tests fail before the overlay appears.
- Use one coordinate system (window-local events translated to screen coordinates), resolve attached GridView children directly by clipped bounds, and apply the same hit logic to the quick folder chooser. No changes to the required 300 ms hold duration or placement rules.
- Instrumented tests wait for the real overlay with a bounded 2-second timeout and report actual gesture state on failure; no test removed or waived. Root cause of failed hold is not yet demonstrated; rerun required.
 
## Next increment — core interaction completion
- Test and refine drag interaction, including multi-touch cancellation, hover target feedback, scrolling and lock; add fixed-workspace capacity constraints and gesture instrumentation.
- Verify four access modes and improve per-folder customization, quick chooser scrolling, precise gesture arbitration and physical grid geometry.
- Harden capacity and orientation transitions, reinstalls and profile identity; catalog async/diff and robust failure handling; measure icon cache.
- Refine search and usage after CI, accessibility, RU/EN refinement, insets and gesture tests.

## Following increments — completeness
- Backup continuation: recovery atomicity and real-device validation, external directory browsing. External SAF destination, settings change triggers and failure notifications implemented in increments 8–9. Manual SAF/inventory in increment 6; encrypted/automatic/share in increment 7.
- Browser pinned shortcuts, PWA, manual URL, recommendations, system wallpaper and themes, optional dock/badges.
- Signed release pipeline and update checks implemented in increment 11; signed workflow execution, device upgrade and actual release verification pending.
- Device/CI verification against AT01–AT22; performance budget measurement; no 1.0 release before acceptance.
- Later: widgets, icon packs, bounded wallpaper DSL, GIF/video.

Engineering choices: AGP 8.13.2, Gradle 8.13, Kotlin 2.2.21, JDK 17, no UI dependencies; app id com.dpsmpx.dplauncher. No root. Build/toolchain choices subject to CI. Debug builds only; no release tag.

### Dev.19 follow-up 2
- Android CI 47846693675 green; Device QA 47846693509 still 11/13. Diagnostic state: tracking=true, locked=false, source=null, slot=null, holdPending=false, down=(29.5,24.0). Hold never scheduled because no hit cell.
- Gesture fixture now waits for attached and laid-out grid/children, intersects visible bounds with grid/decor, cross-checks screen origin independently, and sends DOWN in the same main-thread pass as geometry capture. Commit/cancel checks retained; exact runtime cause (stale fixture coordinates suspected) still needs verification. Additional geometry in failure diagnostics.

### Dev.19 follow-up 3
- Android CI 47848100072 green. Device QA 47848100159: 11/13; both drag fixtures timed out despite attached laid-out GridView with 48 children. Previous readiness hypothesis insufficient.
- Replace screen coordinates with a window-local parent-chain geometry utility for hit testing, scrolling and floating icon placement. Avoid recycled child screen-location/attachment flags in fixtures; derive visible clipped geometry and cross-check GridView.pointToPosition. Add independent Android geometry regression. Preserve 300 ms activation and commit/cancel checks. Await CI.

## Increment 20 — external backup browser and on-demand snapshots
- Dev.19 Android CI 47849489059 and Device QA 47849489050 both green: 69 JVM + 14 instrumented tests, zero skips, debug APK 3,004,076 bytes. Long-press, committed drag and cancellation verified on API35 direct Activity dispatch.
- External SAF backup browser for explicitly selected tree: newest completed unique copies, timestamp and encryption status, restore through existing password/preview/journal path or explicit Sharesheet. No folder creation on read; revalidate selected document and grant, reject ambiguous folder/names, verify renamed document before retention.
- Create backup now with explicit destination/protection/retention confirmation; shares existing serialized automatic backup execution and encryption policy, works even if schedules disabled. Add one JVM and one Android missing-grant test.
- Disposable emulator benchmark reports five force-stop/activity start measurements, PSS and gfxinfo after instrumented tests; no physical-device inference, benchmark failure warning separate from test success. Positive SAF provider grant/write remains unverified. Signed release still requires manual workflow and secrets.
- Next: widget host integration, icon packs, positive SAF verification and real-device acceptance.

## Increment 21 — owner-requested alphabetical layout actions
- Dev.20 Android CI 47850948987 and Device QA 47850948872 green, 70 JVM and 15 instrumented tests. APK 3,022,300 bytes. Five emulator cold Activity launch TotalTime values: 663, 938, 704, 903, 748 ms; median 748 ms, max 938 ms. These are not first usable catalog frame or physical-device results; provisional 500ms target not met on emulator.
- Extract all visible apps recursively from selected non-archived folder into lowest free desktop slots, sorted by locale-aware case-insensitive Collator with ID tie-break. Keep folders, web/pinned shortcuts, hidden profile apps and archive; clear stale folder artwork referencing moved apps. Both orientation slot sets allocated atomically; fixed capacity checked for current orientation (other orientation uses bounded scroll fallback if needed).
- Sort visible desktop apps in current layout into lowest free slots, keeping folders, shortcuts, hidden app positions and other orientation unchanged. Confirmation, locked layout and atomic capacity checks, persisted rollback via mutate. Accessible from blank-cell menu/settings and folder drag/style menu. Five JVM and one instrumented persistence regression.
- Add package-name search at lower priority than labels/aliases/transliteration; one JVM regression. Next: app widget host, icon packs and physical performance/SAF acceptance.

## Increment 22 — optional static icon packs
- Dev.21 Android CI 47852291375 and Device QA 47852291350 completed successfully, including compilation, lint, both APKs and API35 instrumentation.
- Discover installed packs through explicit conventional theme intent queries (no QUERY_ALL_PACKAGES); select under Appearance, default system icons. Read resource or asset appfilter.xml on existing catalog worker; bounded parser, exact normalized component match, first valid mapping wins, fallback to native icon for absent/malformed resources. Never load pack executable code. Secondary-profile icons retain Android badges. Device-local selection retained if pack is removed; refresh invalidates cache when packages change.
- Android parser regressions for component normalization, invalid mappings, duplicates and input limits. Third-party pack compatibility on real devices pending; dynamic calendars, icon masks, per-app overrides, and pack settings in portable backup not implemented. Widget host and placement remain next separate increment.

## Increment 23 — initial native desktop widget host
- Dev.22 Android CI 47855507806 and Device QA 47855507836 both green.
- Opt-in single full-width widget shelf above the root app grid. Native AppWidgetHost/Manager, current-profile HOME_SCREEN providers only, system bind consent and provider configuration, persistent local ID and pending stage, cancellation and deletion release ID. Start/stop host listening with Activity visibility; no service.
- Widget row reserves geometry without altering any app/folder slots, refuses additions/resizes exceeding available fixed capacity; temporarily hides if window cannot accommodate provider minimum. Vertical resize presets for providers declaring vertical resize support, provider size options from laid-out view. Widget touches bypass launcher gesture arbitration. Lock blocks widget edits.
- Widget IDs and size remain device-local, excluded from portable backup; no claim of cross-device binding restore. One-widget shelf is an engineering first step, not arbitrary 2D placement. Grid spans, multi-widget placement, configuration re-entry, pinned widgets, work-profile widget providers and real provider bind/config/remove lifecycle tests remain pending.
- Added pure sizing tests and isolated Android state persistence/validation tests. Actual Android widget provider interaction is not verified by these tests. Next: verify CI, add positive provider QA, model multi-cell placement, continue startup optimization and SAF acceptance.

## Increment 24 — bounded multi-widget layout
- Dev.23 Android CI 47856714207 and Device QA 47856714285 both green.
- Up to four current-profile widget bindings, one pending system assignment at a time; ordered JSON state preserves dev.23 legacy active ID/height without rebinding. Complete, resize, reorder and remove operations persist the ordered list; malformed records fail closed. Pending width choice persists through configuration.
- Full-width or half-width tiles in an ordered two-column shelf; adjacent compatible half-width widgets share a row. Provider minima, available height, one app row, and existing fixed-grid capacity respected; temporarily hidden widgets retain system bindings, wide providers fall back to full width. Settings and desktop blank-cell menu provide add, remove, height/width and move earlier/later. No app/folder slots rewritten.
- Five JVM layout tests plus expanded Android binding-state tests for migration, multi-ID persistence, reorder, limit and invalid state. Provider binding and actual touch/size behavior still require positive runtime QA. Four-widget cap and shelf geometry are engineering defaults; arbitrary 2D placement, drag/resize handles, portable metadata and configuration re-entry remain pending. Next: positive provider QA and remaining launcher performance/release acceptance before further free placement work.

## Increment 25 — catalog/search performance and startup instrumentation
- Dev.24 Android CI 47859673088 and Device QA 47859673195 green.
- Resolve launcher labels/categories on catalog worker; reuse metadata for restore, safe label fallback. Prepared search index caches normalized labels, aliases, word tokens and transliterations for stable candidate/settings snapshots; same ranking and package matching, invalidate on data or alias changes. Refresh active search after catalog/profile changes. Compute archived descendant set once per candidate snapshot.
- Reuse widget layout plan during each render instead of duplicate system queries. Report first ready desktop pre-draw from Activity creation via local log and reportFullyDrawn; emulator benchmark captures both Activity TotalTime and ready pre-draw, reports missing samples separately. No claimed physical performance improvement before measurement.
- JVM prepared-index regressions for ranking and repeat query/alias snapshots; disposable Android test allocates/deletes real isolated system widget host IDs without binding provider. Provider bind/config/RemoteViews, positive SAF and signed release remain pending. Next: review CI/benchmark and complete release/device acceptance.

## Increment 26 — backup integrity and portable appearance
- Dev.25 Android CI 47861321662 and Device QA 47861321611 green. Debug APK 3,120,848 bytes. Five emulator cold Activity launches median 477 ms, max 494 ms; ready desktop pre-draw from Activity creation median 399 ms, max 412 ms (5/5 samples). These are different metrics, not physical-device frame timing; comparisons with dev.20 are observational.
- SAF adapter retains persisted read/write grant checks. Extract provider-neutral write protocol, verify bytes both before and after rename, revalidate unique ID/name before rotation, protect new verified copy from backward clock changes, never rotate on failed final verification or cancellation. Ambiguous names excluded from retention deletion. No broad storage permission. Local rotation protects new copy and only recognizes generated filenames.
- Portable icon pack package preference with strict validation and native fallback if absent; restore invalidates icon cache, changes trigger automatic backup. Widget binding IDs and permissions remain device-local.
- Seven JVM tests using deterministic in-memory document backend covering success, corruption, rename failure, ambiguity, cancellation and retention. Android backup preference roundtrip test. This is not a real SAF provider permission/grant integration test; positive system picker/provider acceptance remains open. Next: physical/device acceptance, signed build and remaining user-facing roadmap features.

## Increment 27 — individual app icons
- Dev.26 Android CI 47868347864 and Device QA 47868348083 both green.
- Personal-profile app icon overrides in Appearance and extended drag actions: inherit global pack, force native icon, or select a specific mapped drawable from an installed pack (resource-name search, up to 80 results, preview before confirmation). Custom choice remains independent of global selection; missing resource/pack falls back to native. Secondary-profile system badges unchanged.
- Portable validated override map, cached pack loading on catalog worker, invalidate on change or restore, auto-backup trigger. Retain choices across app removal/reinstall; no arbitrary image import or pack executable code. Engineering limits: 1000 overrides, 16 distinct custom packs, 80 search results. Layout lock respected.
- Three Android codec/backup tests; actual third-party pack selection and rendering need real-device validation. Next: own algorithmic wallpaper presets and bounded configuration, GIF/video later, signed release/device acceptance.

## Increment 28 — native algorithmic wallpaper presets
- Dev.27 Android CI 47870587780 and Device QA 47870587861 both green.
- Shared bounded Canvas renderer for optional internal HOME background and system WallpaperService selected through Android confirmation. Three presets (Aurora, Orbits, Waves), four palettes, speed/intensity, static mode, 5–30 FPS (default 15); preview in launcher. Default remains existing system wallpaper. No external files, bitmaps, dependencies, scripts or added dangerous permissions.
- System engine schedules only while visible, surface valid and interactive; cancels callbacks on invisibility/surface loss/destruction. Internal view only invalidates while visible/attached/interactive; static frame on power saver, zero intensity/speed or static setting. Power and preference signals refresh the frame. Canvas work capped at 24 elements, 16 line segments per wave. Settings portable, system wallpaper selection remains Android-managed.
- Four JVM policy tests and two Android tests (bitmap render of all preset/palette combinations, backup validation). Actual WallpaperService selection/visibility lifecycle, GPU/CPU/battery and OEM compatibility not yet measured. Next: declarative DSL parser/validator, preview, bounded execution; GIF and video separately, physical acceptance.

## Increment 29 — initial bounded wallpaper scene DSL
- Dev.28 Android CI 47872556880 and Device QA 47872556967 green.
- DPW 1 declarative format, opaque gradient, up to 24 circles/rectangles, optional bounded sinusoidal motion, strict parser and 8192-character limit. No arbitrary execution/resources/network. Preview before apply, reset to preset, portable source validated on restore, invalid persisted source falls back to built-in effect. Shared renderer and existing power/visibility/FPS gates; static scenes do not animate.
- Four JVM parser/bounds tests and Android rendering/backup validation. Documented syntax in WALLPAPER_DSL.md. CI and actual device acceptance pending. Images, particles, expressions, event access, GIF/video not implemented. Next: verify CI, extend bounded DSL or media support, physical acceptance and signed artifact.

## Increment 30 — owner-requested solid backgrounds and DSL ellipse
- Dev.29 Android CI 47875710411 and Device QA 47875710210 green.
- Solid-color background directly under Wallpaper and DP effects: 12 standard swatches, separate HSV palette with full hue/saturation/value sliders, live swatch and exact six-digit RGB HEX input, explicit apply/cancel. Selecting a solid enables the internal background; original DSL/preset retained until deliberately selecting another effect. The shared system DP renderer uses the same opaque color when selected through Android's own live wallpaper confirmation. Solid fill bypasses internal tint/dimming and disables animation; previous effect restored by clearing solid selection. Layout lock blocks solid picker changes.
- Portable validated RGB source, backup change trigger, text contrast for light/dark solid backgrounds; no new dependencies or permissions. Native status/navigation bar and icon contrast on OEM devices still require acceptance.
- DPW 1 adds ellipse primitive using existing bounded rectangle dimensions and optional sinusoidal motion. Four JVM regressions and Android exact pixel/backup roundtrip. Actual HSV UI touch and system wallpaper selection still need device QA. Next: bounded particle/mathematical DSL features, GIF/video, physical acceptance, signed artifact.

## Increment 31 — bounded particle groups and mathematical motion
- Dev.30 Android CI 47877514940 and Device QA 47877514166 green.
- DPW 1 adds deterministic phased particle groups with elliptical motion and four fixed waveforms (sin, cos, triangle, saw) available to all animated primitives. Preserve original sin syntax and rendering; no expression evaluator, random spawning, physics, external inputs or runtime script loops. Parse-time expansion, max 24 drawing commands, 32 particles per group, combined 64 drawable budget and 8192 source characters. Report actual source line on invalid commands. Static, power and visibility gates retained; no new dependencies or permissions.
- Four JVM regressions cover periodic bounds, compatibility, deterministic phase/static groups, budget and errors; one Android bitmap motion/static test with portable particle-scene roundtrip. New CI pending; no battery or physical FPS claims. Next: local GIF support with bounded decoding, then video, physical acceptance and signed artifact.

## Increment 32 — local GIF wallpapers
- Dev.31 Android CI 47878784249 and Device QA 47878784025 green.
- Native SAF GIF picker, explicit animated preview/apply, private local copy, remove/return to previous effect. Internal HOME and existing system DP live wallpaper share center-crop playback. No external URI retention, new permission or library. GIF selection and file are device-local and not included in portable backup; reselect after reinstall. Previous DSL is retained. Selecting preset/solid/DSL exits GIF mode.
- Strict container preflight: 4 MiB compressed, 1024 px per side, 120 frames, 24 million aggregate logical canvas pixels; native Movie decoder with one ARGB software frame buffer, duration cap 120 s. Decode on worker, reject malformed/unsupported input, discard stale loads, fallback to prior effect. Movie is a deprecated platform API chosen for explicit frame-time control; codec/device compatibility not guaranteed. Existing FPS, speed, static/power/visibility gates; no new dependencies. Preview and actual wallpaper selection remain separate.
- Three JVM tests and one Android two-frame pixel/static test. Actual SAF selection, OEM decoder, hardware compositing, battery and peak memory remain unverified. Next: review CI, native video playback with bounded resources, physical acceptance, signed artifact.

## Increment 33 — native internal video wallpaper
- Dev.32 Android CI 47885749300 and Device QA 47885749343 green.
- Optional local MP4/H.264 import via SAF, private copy, MediaExtractor preflight, muted looping MediaPlayer on TextureView beneath HOME UI. Center crop; preview must report rendered video before Apply. No new dependency or permission. Selection and media file device-local, not included in portable backup. Restore previous effect on removal; preset/solid/GIF/DSL selection exits video mode. System DP WallpaperService continues existing algorithmic/GIF path; system video is not implemented in this increment.
- Engineering limits: 32 MiB, max side 1280, 921600 pixels per frame, 60s, reported FPS <=30 when present and bounded sample count/average <=30 plus one rounding sample. Variable instantaneous FPS is not limited; native decoder choice hardware/software is Android-managed. Release player and surface when invisible/detached/screen off/power save/static mode/zero speed, show static previous effect instead. Nonzero speed/FPS settings do not throttle native video. No audio output, no continuous player in background. Native lifecycle/codec and texture behavior on real device not yet proven.
- Three JVM policy tests and one Android MediaExtractor test using synthetic 64x64 AVC fixture; playback on actual surface still needs QA. Next: review CI, add system video engine with exclusive Surface ownership, verify actual playback, then DSL image resources and acceptance/signed release.

## Increment 34 — separate system video wallpaper service
- Dev.33 Android CI 47888614956 and Device QA 47888614896 green.
- New dedicated video-only WallpaperService, system confirmation from Video wallpaper menu, muted looping MediaPlayer, scale-to-fit-with-cropping, explicit Surface lifecycle ownership. No lockCanvas on a video Surface, no additional permission/dependency. Preparation/render start timeout 8s; avoid repeated failure loops until visibility/surface/source changes. Stop on screen-off, invisible, power saver, static, zero speed, source removal or destruction. Never release borrowed system Surface. HOME skips redundant internal video when system video service is detectable through WallpaperManager; resume refreshes mode. Native device behavior and multiple engines still require verification.
- Correct internal MediaPlayer loop/volume setup to prepared state and reject stale source after preference changes. System video stops without a Canvas fallback (last frame or black, Android-dependent); explicit notice instructs selecting another system wallpaper to exit. No claim of automatic fallback to algorithmic wallpaper or actual system rendering. Local source still excluded from portable backup.
- Android regression exercises actual prepareAsync startup then immediate cancellation, double-stop, ineligible start and borrowed Surface validity on disposable SurfaceTexture; does not wait for video frame. Existing native extractor tests retained. New CI pending. Next: verify playback/Surface output, static fallback design, DSL graphics import, physical acceptance and signed artifact.

## Increment 35 — static video fallback and surface output checks
- Dev.34 Android CI 47890295111 and Device QA 47890294950 green.
- System video uses a one-shot EGL/GLES opaque solid frame after releasing MediaPlayer (selected solid, DSL start color or preset base color). Never lockCanvas; destroy temporary EGL window/context and unbind before future media connection. No redraw loop, no retained GPU context, no decoder for fallback, no new dependencies. Best effort only: vendor Surface/EGL behavior may reject or discard a frame, then last frame/black remains. Screen-off/invisible skips drawing; when visible again policy reevaluated. This is a color fallback, not full algorithmic scene rendering.
- Internal player gets an 8s first-frame timeout and guarded constructor. System player test waits for both first render callback and actual SurfaceTexture buffer arrival; second instrumentation test checks RGBA pixel values of static GPU fill and repeat producer connection. These are isolated Surfaces, not the Android system wallpaper picker or screen output. Real video->EGL->video switching and decoder count still need physical testing.
- Next: verify CI, DSL image resources with bounded local import, portable media policy, physical acceptance and signed artifact.

## Increment 36 — local DSL images and EGL format correction
- Dev.35 Android CI 47891780142 passed, Device QA 47891780185 failed: EGL produced RGBX8888 (0x2) for an RGBA8888 ImageReader (0x1). Request 8-bit alpha explicitly and verify opaque alpha in existing pixel test; no tests disabled. New runtime confirmation pending.
- Four fixed local PNG/JPEG image slots, SAF selection, atomic replacement, removal, bounded compressed input (1 MiB per slot), dimensions <=512 px per side; validate before full decode. DSL image slot x y width height opacity [dx dy period [wave]], composited in command order, normalized rectangle stretch, global intensity and motion policy. No arbitrary paths/URI/network; missing image skipped. Referenced slots decode off UI thread, revision invalidation, stale load discard, no per-frame decode. Source remains portable, image bytes local only; reselect same slots after reinstall. No dependencies or permissions. Images in the source use device-local slot bindings; actual picker/device acceptance pending.
- JVM syntax/limits test and Android image pixel/missing-slot/backup/invalid input test. Next: review CI, portable media policy, remaining DSL features, physical acceptance and signed artifact.

## Increment 37 — explicit portable wallpaper media archive
- Dev.36 Android CI 47893955302 and Device QA 47893955215 green, including RGBA fallback correction.
- Separate manually exported ZIP (schema 1), wallpaper-only validated preferences, up to four PNG/JPEG slots and either selected GIF or MP4. Existing JSON/DPB workspace backup schema and auto-backup unchanged. Archive unencrypted, explicit warning. 42 MiB compressed/expanded read budget, allowlisted entry names, per-entry limits, reject duplicates/unknown names/invalid media and settings; no user-controlled filesystem paths. Video streamed to private staging, images and GIF validated before activation. Confirm import before replacing wallpaper settings/resources; workspace untouched.
- Image generation namespace with legacy slot fallback; stage new resources under new identifiers, activate together in one preference commit, delete previous known resources only after success, discard on cancel. Failed commit attempts preference rollback and retains staged files on uncertain durability. Crash during staging can leave orphan resources; cleanup/recovery across abrupt process death and disk-full conditions remains open. Ordinary portable backup does not restore media archive automatically. No dependencies or permissions.
- Two Android tests for staging/discard, bounded manifest/settings and rejected entries. Full export-to-import playback, commit-failure injection and real SAF picker still pending. Next: verify CI, complete DSL events/math or remaining core feature acceptance and signed artifact.

## Increment 38 — bounded mathematical expressions
- Dev.37 Android CI 47895625960 and Device QA 47895626012 green.
- DPW 1 additive calc(...) constants for numeric geometry/opacity/motion parameters and expr(...) custom waveform for all animated shapes/images/particles. Arithmetic precedence, grouping, unary signs, sin/cos (cycles), abs/min/max/clamp and fractional phase p for motion only. Pure immutable tree, parsed once, no arbitrary code, external state, loops, reflection or resources. Max 128 chars, 32 nodes and depth 8 per expression; intermediate values saturated to +/-1000, near-zero division yields 0, final motion clamped +/-1; numeric field range validation retained. Existing waveform names and syntax unchanged. Maximum expanded 64 drawables still applies; no dynamic allocation of expression trees per frame.
- Four JVM tests and one Android bitmap motion/static/backup test. No measured performance claims. Next: verify CI, bounded event inputs, remaining core acceptance, archive recovery and signed artifact.

## Increment 39 — Matrix Rain and opt-in reactive data
- Dev.38 Android CI 47897417870 and Device QA 47897417583 green. Owner-requested Matrix Rain first in preset list (existing default unchanged); deterministic falling streams, bright heads and fading tails, dim background glyphs, fixed complete integer cell partition spanning full viewport, no partial outer cells or leftover grid strip, monospaced ASCII glyphs fitted against measured ink bounds. Portrait/landscape, <=4096 cells, no per-cell object creation. Existing FPS/speed/static/power gates. Actual font rendering/performance and OEM edge-to-edge viewport still require acceptance.
- DPW 1 matrix command and value source x y width height color [rows], time/time_seconds/date/battery/charging/notification_count/notifications. Up to 8 value fields, notification list max 8 rows, explicit time/battery/notification switches default off and not portable. Static data refresh max 1 Hz (60s in power saver), no hidden-screen polling. Notification listener independent of badge setting; current personal-profile app names/titles only, skip secret/group summaries, no bodies/history/disk/network, permission and unlocked focused internal HOME gate; never system or preview surface. System status bar remains independently user-controlled. Matrix + data example in editor. Existing system and internal renderer shared; notification text not available on system surface. No new dependencies/permissions.
- Three JVM tests and two Android pixel/static/consent-exclusion tests. CI pending. Physical UI, listener consent/revocation, device lock transitions, performance and exact glyph fit across fonts not yet verified. Next: event triggers, notification lifecycle acceptance, archive recovery and signed artifact.

## Increment 40 — declarative reactive conditions and data refresh
- Dev.39 Android CI 47899292840 and Device QA 47899292698 green.
- DPW 1 additive when condition prefix on shape/image/particle/value commands. Conditions day (06–17 local), night, charging, on_battery, low_battery (<=20%), has_notifications and no_notifications. Conditions are level-triggered visibility, not arbitrary event scripts; missing or disallowed inputs always false, notification-dependent visuals remain private HOME only. Existing command and expanded drawable budgets shared; no new dependencies or permissions.
- Opt-in data signal subscriptions while visible, battery/time broadcasts and notification snapshot change callback; clear stale notification cache on snapshot change. Static scenes align minute refresh unless seconds/private notifications are requested; power saver periodic refresh 60s, broadcasts still update. Coalesce pending view redraw, release observers/cache when hidden. Real broadcast delivery, privacy transitions and energy measurements require physical QA. No status-bar change.
- Three JVM tests and one Android bitmap conditional visibility test. New CI pending. Next: archive crash recovery, core acceptance, remaining event extensions and signed artifact.

## Increment 41 — recoverable wallpaper archive imports
- Dev.40 Android CI 47900050385 queued at inspection; no confirmed dev.40 success yet. Dev.39 remains last verified revision.
- Atomic bounded private import journal records candidate generation before any archive media write; same validated ID used for image namespace, GIF and MP4 staging. One pending import, serialized access; previous active resource IDs recorded before commit. Recovery in Application.onCreate before UI/services use wallpaper; compare persisted active pointers, clean only journaled unused resources, preserve active candidate/old resources as appropriate. Never delete unrelated files. Verify deletions before clearing journal; on uncertain commit retain journal and both versions until cold start. Corrupt journal fails closed (HOME still starts, new archive import blocked). No new dependencies/permissions.
- Two Android simulated crash-boundary tests: uncommitted candidate discarded, committed candidate retained while old generation removed and unrelated generation preserved. No actual process-kill/disk-full fault injection yet. Separate non-archive imports and historical orphan files not journaled; concurrent manual media edits after uncertain archive commit remain a limitation. Next: review CI, test recovery/commit failure, audit feature readiness and optimize rendering before signed artifact.

## Increment 42 — local video conversion and user-selected loop
- Dev.41 Android CI 47900308961 and Device QA 47900313565 startup_failure with no jobs; GitHub retry API rejected both (403 cannot retry). No compilation diagnosis possible; new push requests normal CI, workflows not weakened.
- Before SAF video/* chooser, select screen-size 100/75/50%, target maximum 10/15/20/24/25/30/50/60 fps, requested bitrate 500–12000 kbps and center crop or letterbox. Source copied to private cache, inspect duration, full or millisecond start/end clip, scrubbing and muted loop preview. AndroidX Media3 Transformer 1.8.1 (Apache-2.0) exports muted AVC MP4 using device codecs and GPU Presentation, FrameDropEffect; no frame interpolation, actual bitrate/FPS codec-dependent. Exact displayed output resolution validated, even dimensions, current screen aspect, no silent encoder fallback. Explicit progress/cancel; validate generated media before existing preview/apply; original untouched. No new permission, two Media3 modules (transitive dependencies increase APK size).
- Revised limits: input 1 GiB / 2 h, selected clip 30 min, output 256 MiB / up to 4096 side and 3840*2160 pixels / 60 FPS, archive 266 MiB. Full video allowed within limits; trim longer. Output monitor cancels on excess size or 1h export timeout; actual file size may briefly exceed cap before polling. Unsupported format, HDR/DRM and device encoder limitations may reject; user can choose lower settings. No AI upscaling or frame synthesis. Cache cleanup on cold start; individual import transaction recovery remains incomplete. Source preview native VideoView may not decode every Transformer-supported input. Two JVM tests and existing output policy tests updated. CI and actual end-to-end transformation unverified.


## Increment 43 — CI recovery and video activation safety
- Dev.42 Device QA 47902937681 passed, Android CI 47902937460 failed only reported lint error SuspiciousIndentation in HomeActivity.kt:1801 (36 warnings). Earlier dev.40/41 startup failures had no jobs; retry of 47900308961 returned 403 again. All three inspected workflow files byte-identical to green dev.39 before this change. Crafty Vehicles runner starts show no universal account block. No diagnostic conclusion about the cause of the historical startup failures.
- Fix malformed indentation by extracting four-key video selection transaction. Rollback restores video/GIF/solid/internal flags, including absent keys; distinguish successful activation, confirmed rollback and uncertain rollback. Delete only previous selected media after durable success, not all files. Preserve candidate on uncertain result; refuse activation while archive recovery is pending. Two Android tests inject commit/rollback failure; physical process-death behavior still open. No new dependency.
- Android CI and device QA now cancel superseded runs per ref in separate concurrency groups. Android CI timeout 25 min (device QA existing 30 min). Device QA covers app, Gradle and dependency source changes instead of only HomeActivity and androidTest. No lint suppression, test removal or release workflow changes. Existing historical queued runs may need manual cancellation; new concurrency groups cannot retroactively guarantee cancellation. New CI pending, conversion end-to-end physical acceptance and signed artifact still open.


## Increment 44 — bounded rendering optimization
- Dev.43 Android CI 47907099380 and Device QA 47907099240 green. Keep working CI settings, one integrated push.
- Cache integer-grid centers, per-column seeds/lengths/cycles and reusable character/color arrays (<=4096 cells) for Matrix. Recalculate frame contents only on changed tick or intensity; draw calls unchanged, no full-screen intermediate bitmap. Fit monospaced glyphs using measured actual-size ink bounds and one-pixel margins where cells permit, bounded retry. Preserve existing deterministic stream algorithm and grid geometry. Skip motion evaluation for static DSL geometry. No measured FPS/battery improvement claimed; actual hardware rendering/very tiny viewport and OEM font hinting remain physical acceptance.
- One JVM cache/geometry/determinism test and one Android bitmap repeated-frame/rotation test. Next: consolidated feature acceptance audit, real video conversion smoke test and signed candidate; physical device checks still separate. CI pending.


## Increment 45 — video export acceptance and readiness ledger
- Dev.44 Android CI 47908852466 and Device QA 47908852338 green. Extract one shared production Media3 exporter used by UI and real instrumentation. Validate the actual generated MP4 using native extractor (AVC, bounded samples/size), display dimensions including rotation, no audio, selected clip duration and target frame budget with 250ms/two-frame tolerance. Unusual sparse VFR or encoder output outside tolerance is rejected rather than silently applied. Honor selected pre-picker resolution after rotation. No new dependencies/permissions.
- Actual emulator smoke test uses existing synthetic red AVC fixture, nonzero start/end clip, portrait upscale/crop, validates output geometry/codec/duration/sample count and decoded color, stages using real store, verifies original bytes unchanged, bounded timeout and cleanup. Not a UI or physical codec matrix test. JVM checks output bounds and duration/frame budgets. CI pending.
- Consolidated readiness: core workspace/drag/search, backup/inventory, update policy, dock/badges/widgets/icon packs and wallpapers implemented in source with partial JVM/emulator coverage; AT01–22 physical acceptance remains open. See QA_ACCEPTANCE.md current status table. Signed release still explicit manual dispatch (not available through connector), do not publish or assert signing without a verified artifact. Next run CI, resolve actual codec failures, improve comprehensive QA and record performance/size measurements.


## Increment 46 — rich wallpaper DSL and decoder recovery
- Dev.45 Android CI 47910815668 green, Device QA 47910815663 failed 1/51: actual Media3 smoke. Downloaded XML/logcat artifact 16101880482 confirms watchdog 25s no muxer sample, Goldfish AVC decoder/EGL errors before encoder startup. Try software-prioritized decoder in real smoke and retry once on production exporter error, preserving output bounds, same options and no disabled test/watchdog. Actual root cause and fix not yet verified.
- DPW 1 additive grid C R and optional snap on shape/image/particle/value (nearest x/y grid point, free sizes and animation), matrix C R optional explicit integer cells, values with per-element size relative short side, font, weight, horizontal/vertical alignment, spacing, clipping/ellipsis/shrink, source-specific bounded formatting, quoted template placeholders and static literal text. Old syntax valid. All source/command/drawable/privacy limits retained; no private data in guide, clipboard only explicit action; no arbitrary code. Guide bundled asset, reachable from editor and wallpaper menu; copy full syntax and AI prompt without network. RU/EN controls, English detailed specification with Russian introduction. New JVM/parser and Android text/consent tests; physical layout/font/codec validation pending.

## Increment 47 — Media3 API compatibility
- Dev.46 Android CI 47912834988 and Device QA 47912834922 both failed at compileDebugKotlin, unresolved setDecoderFactory (VideoTranscode.kt:29). Verified upstream androidx/media tag 1.8.1: DefaultAssetLoaderFactory(Context, Codec.DecoderFactory, Clock, nullable LogSessionId), Transformer.Builder.setAssetLoaderFactory. Wire the same decoder factory and fallback policy through the supported API. Keep Media3 version, all DSL additions, watchdog, actual export test and output verification. Include exception cause in instrumentation failure message for future runtime diagnosis. No tests removed. New CI pending; the earlier runtime muxer stall is not yet resolved by evidence.

## Increment 48 — independent short-loop fallback
- Dev.47 Android CI 47913803902 green; Device QA 47913803418 failed only real Media3 transform. Artifact 16102885296 confirms c2.android.avc.decoder configured but no encoder startup, watchdog after 25s. Software priority alone insufficient; exact surface/decoder cause not established. Media3 normal and software retry remain. Enable Media3 tracing in the real instrumented test. Add independent production CPU path after export errors: timestamp selection via MediaExtractor (sort reordered samples, one per FPS bin), retrieve actual frames via MediaMetadataRetriever, crop or fit with Canvas into reusable bitmap, limited-range I420 BT.601 and buffer-input native MediaCodec AVC/MediaMuxer. No audio, no GL surface, no dependency upgrade. Explicit small-SDR-loop limits: <=10 s, <=921600 output pixels, <=30 FPS, <=8.3M input pixels, <=300 selected frames, <=2400 scanned samples, 90s processing deadline checked between native calls; no silent resolution change. Frame retriever approximate seeking and OEM encoder input format support remain limitations. Native calls cannot be guaranteed to interrupt instantly. Existing output validation and staged activation retained. Test same original failure input and validate final actual output even if fallback used; new dedicated real fallback letterbox test + JVM time/color/budget test. No skip. A fallback pass does not prove Media3 primary path fixed; record it separately. New CI pending. Signed release still blocked on acceptance.

## Increment 49 — minimum SDK compatibility and release candidate
- Dev.48 Android CI 47915607394 and device QA 47915607230 green: 53 tests, no failures or skips; debug APK 11,347,199 bytes (over 5 MiB provisional budget). Artifact 16102402584 logcat confirms Media3 surface export still stalls and real CPU fallback succeeds. Long/high-resolution primary conversion remains unverified; AT01–22 physical acceptance remains open. Do not mark final release ready.
- Lower minSdk 30 → 26 (Android 8.0), retain compile/target 36. API 26 is pragmatic floor without changing Java time/Base64, crypto and notification channels. Centralize window metrics, stable/gesture/cutout insets, status bar and keyboard legacy paths; retain API30+ behavior. Guard role manager, installer metadata, codec classification, AppOps and listener grant. Old platform APK signature set and version code checked exactly, SHA-256 and package/version checks unchanged. API 26/35 full device QA matrix; no test exclusions. Old multiwindow and OEM gesture/insets need physical testing. Further lower SDK not asserted possible without more changes.
- Candidate signing triggered only for explicit [signed-candidate] trusted push on main, exact head and both green workflows, no automatic publication; no key generation or secret changes. Checkout tested SHA; existing manual release remains. Signing secrets must already exist, otherwise fail with explicit missing-secret diagnostic. Source and APK gate remains. New CI and signed artifact pending; physical acceptance, size budget and final release still open.

## Increment 50 — signer adapter compilation fix
- Dev.49 Android CI 47918498841 and both device QA jobs 47918498926 failed Kotlin compilation in PlatformPackage.kt:14 (Array<out Signature> returned by nullable Java arrays/orEmpty, invariant Array<Signature> declared). Declare a read-only projected array return type, without casts or changes to signer data. Add Android regression comparing nonempty installed and archived APK signer sets and version codes on API 26/35. Keep minSdk 26, target 36, both QA jobs and exact-commit signing gate. New CI pending; no claim of Android 8 runtime acceptance or signed artifact.

## Increment 51 — Android 8 compatibility runtime fixes
- Dev.50 Android CI 47919486668 lint failed 12 errors (duplicated instances of four View#setAccessibilityHeading API28 sites and one ProgressBar#setMinHeight API29 site), API35 54/54 passed, API26 51/54 passed. Read complete Lint artifact 16105590125 and API26 logcat 16104452101. Settings crashed on accessibility heading; two real video tests failed because StagefrightMetadataRetriever returned null on a non-sync frame. Fix the five Lint sites with API guards and View.minimumHeight. Keep minSdk 26 and both emulator jobs.
- Short converter uses bounded sequential MediaExtractor/MediaCodec YUV_420_888 decoding on API26/27, or when retriever cannot supply a frame on newer APIs. Feed compressed samples in decode order from previous sync, match actual decoded PTS, reject missing frames, respect crop/rotation/row and pixel stride and SDR color range/standard; no sync frame substitution. Same original fixture, no changed test expectations, shared deadline and sample/pixel caps. Direct sequential decode and RGB policy regressions added; legacy decoder capability and actual frame order still need CI confirmation. No test excluded. Do not publish any release; signing marker retained for artifact only after green CI.
