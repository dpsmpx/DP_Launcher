# DP Launcher changelog

## 0.4.0-dev.243

- The search field, results, mode and engine pickers now follow the DP theme. On narrow screens and at large font sizes the mode button moves above the query.
- Press Down in the search field to select the first available result. Press Up there to return to the query. Empty lists show a hint.
- When a page of web results loads, DP shows the first new match. Scrolling during loading keeps your position.

## 0.4.0-dev.242

- Initial setup, settings, gesture controls, the DP switcher and task manager now use the same light or dark theme. On Android 12 and later, DP uses system colors when the text remains legible.
- Settings sections have icons. With large text, the pinned switcher scrolls together with its actions. On narrow screens the gesture preview stacks its controls.

## 0.4.0-dev.241

- On devices with freeform support, choose Open in window from a shortcut or from ⋯ in the pinned app history. Android may still open the app full screen.
- On Android 15 and 16 with the rooted DP switcher active, choose Use root in the shortcut dialog to try switching a full-screen launch into a window. Open ⋯ on a supported task to resize or move its window. DP verifies the result.

## 0.4.0-dev.240

- On compatible Android 15 and 16 devices with optional root enabled, choose Stay → Windows in the DP switcher to pair two open tasks. Review both task numbers before splitting the screen.
- You can swap the two windows or expand either one. DP checks the resulting layout. Android tasks remains available if these commands are missing.
- A delayed touch release no longer adds processing time to the hold duration of a Home swipe.

## 0.4.0-dev.239

- Quick swipe home is available in the bottom gesture settings. Turn it on to go home with a shorter, fast upward swipe. The default distance and hold gestures are unchanged.
- The settings explain picture-in-picture support on this device. The video app decides whether to keep playing when you go home.
- Choose Stay → Windows in the DP switcher to check window options. A split-screen toggle appears only if Android advertises the action.

## 0.4.0-dev.238

- Choose Stay in the DP switcher and open Task manager to view available RAM. Optional root mode adds tasks, processes, services, resident memory and cumulative CPU time when available.
- On supported devices, review and close eligible tasks together. Cancel remaining actions or check which closures Android confirmed. This action never requests a force stop.

## 0.4.0-dev.237

- The DP switcher now offers optional root access for listing and focusing Android tasks in the current profile. Root is off by default.
- Choose Stay and then ⋯ to select a window. Supported tasks can be closed individually. Force stop affects the whole app. Both actions require confirmation.

## 0.4.0-dev.236

- The optional DP switcher bottom gesture opens a vertical panel on hold. Slide to select, keep the panel open for scrolling or open Android’s task overview.
- With Usage access, the panel adds shortcuts to recently used apps from the current profile. These shortcuts can include closed apps. The existing gesture modes remain available.

## 0.3.1

- In Search and recommendations, turn off “Show SearXNG in the command line” to hide built-in search without losing your server address or filters. Browser search and direct links remain available.
- The SearXNG setup prompt is hidden by default. If you already configured a server, its search actions stay visible after the update.

## 0.3.0

- Choose Floating isolines in DP live wallpapers or open the preset from Examples in the scene editor. Adjust the speed, pattern size and line width.
- DPW 1 now draws contours from mathematical expressions and smooth 3D noise. Use a solid color, a gradient or a palette that changes with position and time.
- This stable release also includes the recent home screen startup and folder icon caching improvements.

## 0.3.0-dev.233

- The home screen can now reuse built-in folder icons at their displayed size. Android memory pressure clears the cache. Folders showing an app icon keep drawing it directly.
- Debug builds report how many folder icons were drawn, prepared or reused on the first home screen frame.

## 0.3.0-dev.232

- The first home screen grid uses the measured loading view when available, avoiding an extra layout correction on older Android versions.
- Debug builds now measure repeated app list requests, the start of home screen drawing and first frame timing separately.

## 0.3.0-dev.231

- The launcher now sorts shortcuts only for apps with multiple launcher entries. Detailed startup tracing runs only in debug builds.

## 0.3.0-dev.230

- When opening the home screen for the first time, the launcher reuses the loading view container if it still holds only the loading message.

## 0.3.0-dev.229

- Refreshing the app catalog now reuses the scan results and skips redundant checks when app names have not changed.

## 0.3.0-dev.228

- The home screen and open folders now create scrollable grids with the final selection and scrollbar settings in place.

## 0.3.0-dev.227

- When you scroll the home screen or an open folder, the launcher reuses cell dimensions and reads icon spacing settings once per grid.

## 0.3.0-dev.226

- The home screen reuses window measurements and skips unnecessary work for empty widget layouts and ordinary folders. Gesture settings load when DP navigation becomes available.

## 0.3.0-dev.225

- Opened folders: translucent background and outline, individual color and opacity, compact empty slots and configurable content position (bottom half by default).

## 0.3.0-dev.224

- Extract the local prepared search index owner from HomeActivity; atomically retain matching configuration and explicitly release it under memory pressure, preserving ranking and modes.

## 0.3.0-dev.223

- Recover detached DP gesture windows and reassert hidden system gesture bar on the DP desktop when full DP navigation is available.

## 0.3.0-dev.222

- Optimize widget placement: reuse occupied slots during anchor enumeration, reduce intermediate collections and preserve folder panel protection.

## 0.3.0-dev.221

- Unify inline editor sessions: restore focus and scroll safely and reject stale callbacks after closing.

## 0.3.0-dev.220

- Share widget and folder panel editor presentation; reuse unchanged geometry snapshots while checking current window ancestry and clipping.

## 0.3.0-dev.219

- Optimize inline widget and folder panel editing: fewer temporary objects, fractional scrolling and safe cancellation when grid geometry changes.

## 0.3.0-dev.218

- Reuse static widget grid preview geometry and draw batched grid lines; eliminate per-cell object creation during redraw.

## 0.3.0-dev.217

- Extract widget grid editor and position picker; reuse placement planner, preserve orientation-specific defaults and reject stale workspace/provider geometry.

## 0.3.0-dev.216

- Extract widget editing and recovery dialogs; revalidate stale widget records, providers, pending binding identity and orientation before changes.

## 0.3.0-dev.215

- Extract profile, performance and language dialogs into read-only presentation with lifecycle-guarded callbacks; preserve all diagnostics.

## 0.1.6 (214) — stable release

- Consolidated search, catalog, backup, desktop, wallpaper and widget improvements since 0.1.5.
- Fix unnecessary scrolling at the bottom of the desktop grid, including with the dock hidden; retain genuine overflow.
- Modular settings and media library, faster startup metadata handling and atomic recommendation archiving.
- Incremental stable distribution; remaining physical-device acceptance for 0.2/0.3 and future 0.4 features are tracked separately.

## 0.3.0-dev.213

- Optimize atomic recommendation archiving; add real settings/dialog integration coverage.

## 0.3.0-dev.212

- Reconcile desktop geometry with the measured window; test real shortcut drag for Android 8 bottom-row regression.

## 0.3.0-dev.211

- Isolate saved-video library menus and sorting; revalidate file presence and operation state.

## 0.3.0-dev.210

- Isolate procedural, solid, video and GIF settings menus; recheck lock and busy state before changes.

## 0.3.0-dev.209

- Isolate saved-script, image-slot and wallpaper data dialogs; guard concurrent library operations.

## 0.3.0-dev.208

- Prevent unnecessary desktop scrolling when shortcuts occupy the last visible row, with or without dock. Actual overflow remains scrollable.

## 0.3.0-dev.207

- Isolate search context and recommendation dialogs, record real label-worker experiment results.

## 0.3.0-dev.206

- Fix benchmark compilation and host validation, add evidence rejection tests and record dev.200/204 comparison.

## 0.3.0-dev.205

- Add a real-catalog serial versus two-worker label experiment and a dev.200/204 paired startup comparison.

## 0.3.0-dev.204

- Extract catalog metadata projection, skip unnecessary platform category reads, and measure label/grouping phases.

## 0.3.0-dev.203

- Avoid duplicate installed-version queries at startup and add phase-level startup diagnostics and measured comparison evidence.

## 0.3.0-dev.202

- Add a same-emulator paired startup experiment using existing historical APK artifacts.

## 0.3.0-dev.201

- Record actual CI performance comparison and add emulator app-process CPU diagnostics.

## 0.3.0-dev.200

- Extract icon settings and dock selection dialogs; add override, missing-pack and bounded-order regressions.

## 0.3.0-dev.199

- Extract desktop and folder dialogs, typed actions and bounded panel-size choices; add regressions.

## 0.3.0-dev.198

- Extract search settings and hidden-result dialogs, alias parsing and selection state; add regressions.

## 0.3.0-dev.197

- Extract typed backup menu, format and confirmation dialogs, and SAF intent construction; retain data operations and add regressions.

## 0.3.0-dev.196

- Extract DPW editor and wallpaper library manager UI; test draft validation and activation policy.

## 0.3.0-dev.195

- Extract widget picker, health and width dialogs and localized labels; add regressions. HOME retains binding and placement operations.

## 0.3.0-dev.194

- Separate wallpaper media dialogs and localized menu labels; split current QA gate from historical evidence.

## 0.3.0-dev.193

- Integrate backup and I420 modules, retain measured faster two-pass RGB conversion and bulk UV packing, separate source timeline and AVC buffer encoder.

## 0.3.0-dev.192

- Bounded bulk YUV row sampling and independent video settings module; extend parity tests.

## 0.3.0-dev.191

- Separate platform output verification and instrument real export and SDR sampling diagnostics.

## 0.3.0-dev.190

- Optimize platform SDR frame sampling and add DEX namespace diagnostics. Retain Media3 and production SQLite.

## 0.3.0-dev.189

- Reduce batch grouping allocations and add first-pass/hot workload diagnostics. Production SQLite unchanged.

## 0.3.0-dev.188

- Compact binary catalog index and validation; production SQLite unchanged. Android comparison pending.

## 0.3.0-dev.187

- Extract embedded search settings/filter dialogs and wallpaper name/help/preview UI. Add preferences regressions; CI pending.

## 0.3.0-dev.186

- Optimize compact catalog decoding and cache allocations, keep production SQLite. Android comparison pending.

## 0.3.0-dev.185

- Full Android comparison of SQLite and DPCAT001 with equivalence checks and timing diagnostics. Production SQLite unchanged. New CI pending.

## 0.3.0-dev.184

- Independent Kotlin compact catalog reader with validation, batched lookups and bounded cache. Production SQLite unchanged. New CI pending.

## 0.3.0-dev.183

- Lossless block dictionary experiment and backup dialog extraction; clear password fields on dismissal. dev.182 CI/QA SUCCESS, new CI pending.

## 0.3.0-dev.182

- Extract widget planner and category cache; add lossless SQLite page-size experiment. dev.181 CI/QA SUCCESS, new CI pending.

## 0.3.0-dev.181

- Extract update controller and report APK composition and runtime dependencies. dev.180 CI/QA SUCCESS, new CI pending.

## 0.3.0-dev.180

- Extract search/usage stores and wallpaper components; add SharedPreferences regressions and archive historical development notes. Fix legacy API26 test notification access grant; new CI pending.

## 0.3.0-dev.179

- Coalesce notification callbacks; add a real disposable notification integration test for independent consent, filtering and revocation. New CI pending.

## 0.3.0-dev.178

- Refresh system usage on HOME return, reject stale consent publications and add a real disposable Usage Access integration test. New CI pending.

## 0.3.0-dev.177

- Invalidate system usage on consent changes and observed access loss; strengthen valid timestamp and stable ranking regressions. New CI pending.

## 0.3.0-dev.176

- Bound system usage scans, reject partial results and stale consent, revalidate manual archive selections. New CI pending.

## 0.3.0-dev.175

- Refresh notification projections on HOME resume; guard listener ownership, consent and unavailable provider data. dev.174 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.174

- Strengthen production upgrade evidence and disposable emulator safeguards. Main roadmap first; store adaptation deferred. New CI pending.

## 0.3.0-dev.173

- Verify undo identity and committed settings before acknowledging imports. Reject malformed UTF-8 in private storage. dev.172 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.172

- Preserve healthy input windows on feedback interruption and coalesce identical asynchronous attachments. Require laid-out zone readiness. Strengthen first-swipe regression. New CI pending.

## 0.3.0-dev.171

- Verify completed backup identity after readback and retention; guard SAF folder/provider identity and reject malformed UTF-8. dev.170 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.170

- Independently observe draw callbacks without forced invalidation; distinguish no observed draws from missing frame timing. Record measured dev.169 baseline. New CI pending.

## 0.3.0-dev.169

- Independent host monotonic timing for emulator launch/return commands; preserve raw output, errors and inconsistent Android timers. Record measured dev.167 baseline. New CI pending.

## 0.3.0-dev.168

- Make short-tap replay standard in active DP gesture zones, remove the separate switch, retain Android permission and safety guards. dev.167 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.167

- Improve startup and foreground return measurement evidence, preserve raw logs and process identity checks. dev.165/166 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.166

- Exercise real widget recovery confirmation, cancellation, stale dialogs, new host binding and HOME restart. Refresh 0.3.0 acceptance criteria. New CI pending.

## 0.3.0-dev.165

- Explicit recovery of lost widget ownership via a new Android binding, preserving placement, size and order; atomically replace the ID only on completion. dev.164 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.164

- React to AppWidgetHost provider updates and resume, compare binding and layout metadata, guard size delivery against stale provider revisions. dev.163 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.163

- Guard widget recovery using ID and durable transaction sequence; revalidate provider and external consent/configuration stages. dev.161/162 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.162

- Recheck secondary profile membership and identity after scanning and before publication; preserve hidden workspace placement and reject suspended launch targets. New CI pending.

## 0.3.0-dev.161

- Guard optional tap forwarding against mode changes, overlay geometry changes and lock; observe window state only while forwarding is usable.
- dev.160 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.160

- Check explicit enabled overrides, activity permission and exact launch identity; revoke carousel selection on resize, cancellation, loading or invalid index.
- dev.159 Android CI and Device QA SUCCESS. New CI pending.

## 0.3.0-dev.159

- Validate carousel launch target and deterministic timestamp ties. dev.158 CI SUCCESS.

## 0.2.0-dev.158

- Guard stale search actions and short contact queries. dev.157 CI SUCCESS.

## 0.2.0-dev.157 (versionCode 157)

- Expand contact results explicitly from 30 to 60, 90 or 100; distinguish scan and display limits.
- Copy validated phone numbers with a sensitive clipboard flag; recheck permission before contact actions.
- dev.156 Android CI and Device QA API26/35 SUCCESS; real SearXNG UI PASS. New CI pending.

## 0.2.0-dev.156 (versionCode 156)

- Distinguish unavailable, incomplete and empty contact searches; show a manual retry and short-query hint without automatically falling back to web search.
- dev.155 Android CI, Device QA and SearXNG contract QA SUCCESS; native HTTPS UI PASS. New CI pending.

## 0.2.0-dev.155 (versionCode 155)

- Show the next web page number and keep corrections ahead of suggestions across pages.
- Extend isolated Android HTTPS acceptance to the actual launcher search UI with explicit requests and native rows.
- dev.154 Android CI and Device QA API26/35 passed, real isolated HTTPS SearXNG confirmed. New CI pending; no release.

## 0.2.0-dev.154 (versionCode 154)

- Keep previous web results and retry an incomplete next page instead of treating upstream failure as the end of pagination.
- Add opt-in Android HTTPS acceptance for an operator-owned SearXNG server using the normal trust store.
- New CI pending; no operator endpoint tested or release published.

## 0.2.0-dev.153 (versionCode 153)

- Unified in-search web filters, draft reset and direct server setup without automatic requests.
- dev.152 Android CI and Device QA SUCCESS; new CI pending.

## 0.2.0-dev.152 (versionCode 152)

- Seven web search categories, explicit in-search switching and optional result category/publication date labels.
- dev.151 Android CI and Device QA SUCCESS; new CI pending.

## 0.2.0-dev.151 (versionCode 151)

- Configurable web search period and safe-search level, persistent local preferences and consistent filters across pages.
- dev.150 Android CI and Device QA SUCCESS; new CI pending.

## 0.2.0-dev.150 (versionCode 150)

- Explicit web result pagination with stable deduplication, bounded memory and retry/cancel without losing previous pages.
- dev.149 Android CI and Device QA SUCCESS; new CI pending.

## 0.2.0-dev.149 (versionCode 149)

- Show corrections and related queries from explicit web searches; tap to edit locally and submit again manually.
- dev.148 Android CI and Device QA SUCCESS; new CI pending.

## 0.2.0-dev.148 (versionCode 148)

- Preserve usable web results when upstream search engines fail; distinguish incomplete empty results and show connection-test warnings.
- dev.147 Android CI and Device QA SUCCESS; new CI pending.

## 0.2.0-dev.147 (versionCode 147)

- Explicit repeat of native web search; reject incompatible response headers, malformed UTF-8 and trailing response data.
- dev.146 Android CI and Device QA SUCCESS; new CI pending.

## 0.2.0-dev.146 (versionCode 146)

- Native web result cards, explicit copy and save-as-shortcut actions, and real loopback TLS transport tests including default trust rejection and redirect refusal.
- dev.145 Android CI and Device QA SUCCESS; new CI pending.

## 0.2.0-dev.145 (versionCode 145)

- Test SearXNG connectivity without saving the endpoint, distinguish actionable network/API errors, and cancel a running search without changing the query.
- dev.144 Android CI and Device QA SUCCESS; new CI pending.

## 0.2.0-dev.144 (versionCode 144)

- Native optional web results via a user-configured HTTPS SearXNG JSON endpoint; explicit submissions only, bounded results, cancellation and browser fallback.
- dev.143 both CI passed at 2000 fixtures; stop micro-optimizations and prioritize user functionality. New CI pending.

## 0.1.6-dev.143 (versionCode 143)

- Preserve deferred immediate catalog refresh priority across newer batched events; allocate category batch maps only when needed and validate at 2000 installed fixtures.
- dev.142 both CI passed at 500 fixtures; cold/warm category parity and zero warm SQL confirmed. New CI pending.

## 0.1.6-dev.142 (versionCode 142)

- Share immutable category values in a bounded generation-local pool; measure cold/warm classification on actual installed packages, with independent single-query parity.
- dev.141 both CI passed; new 500-APK comparison pending.

## 0.1.6-dev.141 (versionCode 141)

- Stream distinct category lookups in bounded batches; stop obsolete work between SQLite batches and fallback queries, preserving confirmed cache results.
- dev.140 both CI passed; worker CPU 94.335/24.609 ms API26, 57.206/11.899 ms API35, immediate/batched. New CI pending.

## 0.1.6-dev.140 (versionCode 140)

- Skip obsolete catalog tasks before icon preparation or platform scan; measure worker CPU and wall time, distinguishing queued cancellations from actual scans.
- dev.139 both CI passed; four real early aborts before metadata on API35 immediate reference. New CI pending.

## 0.1.6-dev.139 (versionCode 139)

- Stop superseded catalog metadata work at safe checkpoints; preserve all invalidations, authoritative publication and bounded scheduling. Measure skipped metadata phases.
- dev.138 both CI passed; same-run immediate/batched scan counts 16/10 API26, 13/3 API35. New CI pending.

## 0.1.6-dev.138 (versionCode 138)

- Tune personal package batching to a 240 ms quiet window, retaining the 500 ms cap; compare actual immediate and batched refreshes on the same live fixtures.
- dev.137 PR #9 passed both CI and merged. New comparison pending.

## 0.1.6-dev.137 (versionCode 137)

- Fix disposable package-burst commands: individual PM acknowledgements and verified states, preserve primary failures during restoration, collect partial diagnostics.
- dev.136 PR Android CI passed; both Device QA jobs failed in the shell transition/cleanup acknowledgement. No real burst evidence. New CI pending.

## 0.1.6-dev.136 (versionCode 136)

- Measure real package-state bursts while installed-app search stays open: delivered callbacks, merged scheduling, actual scan calls, published/discarded results and exact recovery.
- dev.135 both CI passed, including last-row anchor and live fixture transitions. New CI pending.

## 0.1.6-dev.135 (versionCode 135)

- Preserve the observed search-list end across background and IME layouts using bounded deferred repair; cancel on new queries, user navigation or detachment.
- dev.134 Android CI and API26 passed; API35 failed final visible row after cache refresh. New CI pending.

## 0.1.6-dev.134 (versionCode 134)

- Coalesce personal package additions and changes within a 120 ms quiet window bounded by 500 ms; preserve immediate invalidation, removals, profile security and explicit refreshes.
- dev.133 both CI passed at 2000 installed fixtures. Eight deterministic scheduling regressions; new CI pending.

## 0.1.6-dev.133 (versionCode 133)

- Separate platform enumeration, grouping, sorting, publication and remaining scan cost using opt-in diagnostics; exercise 2000 distinct installed fixtures.
- dev.132 both CI passed at 500 fixtures; 2000 workload pending. No release.

## 0.1.6-dev.132 (versionCode 132)

- Isolate folder-grid acceptance from search/IME, verify the target adapter and visible last cell, and retain bounded scroll retry diagnostics.
- dev.131 API26 passed 500 fixtures; API35 failed an earlier synthetic folder test. Repeat 500 on both; new CI pending.

## 0.1.6-dev.131 (versionCode 131)

- Profile five settled broad and narrow installed-app searches, separating match, projection, adapter publication and layout readiness; exercise 500 fixtures.
- dev.130 both CI passed at 200 fixtures. New CI pending; no release.

## 0.1.6-dev.130 (versionCode 130)

- Exercise real installed-app search at scale: exact identities, broad and narrow queries, bounded visible rows, last-result binding and request timing.
- dev.129 both CI passed; 200-APK opt-in for this commit. No release.

## 0.1.6-dev.129 (versionCode 129)

- Fix the installed-catalog harness for multiline ADB install acknowledgements, disable incremental installation and isolate measurement records by run.
- API26 dev.128 completed the 50-APK scale; API35 stopped after its first successful install due to the final-line check. New CI pending.

## 0.1.6-dev.128 (versionCode 128)

- Measure real installed package enumeration at scale on disposable emulators using distinct minimal QA APKs, exact catalog parity and verified cleanup.
- Default 50 additional installed APKs; opt-in 200/500/2000. New CI pending.

## 0.1.6-dev.127 (versionCode 127)

- Integrate live search icon refresh and verify real alias transitions with equal and changed labels, stable entries and separate timing records.
- CI pending; no publication.

## 0.1.6-dev.126 (versionCode 126)

- Refresh affected search icons on real catalog changes even when result rows are logically equal; preserve unrelated rows and scroll anchors.
- Add disposable fixture regression for identical labels with distinct icons and real package-component transitions.
- New CI pending; no new publication.

## 0.1.5 (versionCode 125) — stable

- Published after exact-build Android CI, API26/35 device and production upgrade gates; owner confirmed successful installation. Physical acceptance remains incomplete. See the [release](https://github.com/dpsmpx/DP_Launcher/releases/tag/v0.1.5).

## 0.1.5-dev.124 (versionCode 124)

- dev.123 Device QA passed API35 but pm disable failed on API26; keep strict catalog tests.
- Isolated testOnly APK changes its own fixed alias using PackageManager, via explicit DUMP-permission-gated broadcast. Verify actual state, acknowledgement, invalid request rejection and recovery.
- New CI pending; no production app change except version metadata.

## 0.1.5-dev.123 (versionCode 123)

- Fix dev.122 Device QA: explicitly mark the separate fixture testOnly, install with adb install -t, verify PackageManager state before catalog polling, restore the original default-state.
- Preserve strict LauncherApps, package identity and primary-icon assertions. dev.122 Android CI passed; Device QA failed on API26/35. New CI pending.

## 0.1.5-dev.122 (versionCode 122)

- Real installed QA fixture: disable/restore the primary launcher alias, keep the same package identity, verify catalog and primary-icon invalidation comparison.
- Record dev.121 actual baseline and successful CI in docs/benchmarks/DEV121_EMULATOR.md. New CI pending; not published.

## 0.1.5-dev.121 (versionCode 121)

- Device QA records the actual emulator personal LauncherApps catalog: package/activity counts, direct platform query, first/repeat ProfileCatalog scan and process PSS.
- Parser/report keep real emulator catalog evidence separate from synthetic folder scale. No host-dependent performance thresholds or physical-device SLA; CI pending. Not published.

## 0.1.5-dev.120 (versionCode 120)

- Synthetic folder grids at 50/200/500/2000 passed Device QA on API 26/35; last real item is bound and attached views remain bounded.
- Actual measurements and limitations: docs/benchmarks/DEV120_EMULATOR.md. PSS is process-wide/cumulative; synchronous request timings are not presentation latency.
- Android CI and Device QA passed. Physical catalogs, OEM/HyperOS and battery acceptance remain open.
## 0.1.5-dev.82 (versionCode 82)

- Sort only new catalog entries during incremental reconciliation; skip slot allocation indexes for removal/rename-only scans. Reuse unchanged removal history and usage/preference snapshots. Separate reconciliation timing and no-op diagnostics, bilingual UI and synthetic scale regressions. Not published.

## 0.1.5-dev.81 (versionCode 81)

- Reuse the profile enumeration snapshot, check quiet/locked state after scanning and reduce intermediate collections. Detect primary-component changes, selectively invalidate icon states on ordinary scans and preserve personal cache when hiding secondary profiles. Bilingual cache and catalog-delta diagnostics, JVM and Android regressions. Not published.

## 0.1.5-dev.80 (versionCode 80)

- Bounded local query/mode LRU, normalized alias deduplication and immutable result snapshots. No contact or network cache, no result truncation. Reference ranking and cold/warm synthetic benchmarks for 50–2000 entries; not published.

## 0.1.5-dev.79 (versionCode 79)

- Guard navigation overlays with interactive, unlocked and default-display ON state; recover from delayed unlock without changing user intent. Observe only enabled interactive sessions and ignore stale service callbacks.
- Cancel gestures and tap replay when their overlay moves; cancel deferred search submission on Activity pause. JVM and device regressions. Dev.78 CI passed; dev.79 is not published.

## 0.1.5-dev.78 (versionCode 78)

- Persist a unique bind/configure result-code pair per widget attempt; reject stale stages, malformed explicit IDs and damaged request metadata. Add JVM and Android state regressions. Dev.77 CI and device QA passed; dev.78 is not published.

## 0.1.5-dev.76 (versionCode 76)

- Validate active widget ownership, preserve unavailable binding placement and report host/provider/ID health. Batch ownership checks for layout and retry host listening on resume.
- Send measured responsive widget sizes on Android 12+ with legacy fallback, reject invalid geometry and suppress repeated successful size updates. Add JVM and device tests. Dev.75 CI and Device QA passed; dev.76 is not published.

## 0.1.5-dev.75 (versionCode 75)

- Fix alternate activity launch compilation and enforce the exact-profile launch check for explicit component selection.
- Searchable widget picker with stable provider identities, duplicate-label disambiguation, result count and compact sizing. Revalidate providers and host-owned pending IDs; ignore stale results for another binding. Dev.74 CI failed; dev.75 is not published.

## 0.1.5-dev.74 (versionCode 74)

- Profile scan diagnostics and manual rescan. Preserve personal catalog cache on incomplete scans and hide inaccessible secondary profiles without removing saved placement.
- Revalidate profile identity, visibility, opt-in and enabled activity before launch; alternate component only within the same package and user. Refresh on failure. Dev.73 CI and Device QA passed; managed-profile acceptance remains open.

## 0.1.5-dev.73 (versionCode 73)

- Suspend all DP edge overlays when Android touch exploration is active; restore only when safe without changing user intent. Cancel pending touch replay and carousel work.
- Unified availability states, bilingual diagnostics and Quick Settings subtitle on Android 10+. JVM state-matrix tests and device status assertions. Dev.72 CI and Device QA passed; actual TalkBack acceptance remains open.

## 0.1.5-dev.72 (versionCode 72)

- Query usage history only on carousel entry, once per gesture. Bound event processing, rank by timestamps, skip disabled apps and recheck usage access and the launch intent.
- Compact carousel layout, distance-based drawing order, invalidate stale presented selections on list replacement. Dev.71 CI and Device QA passed; dev.72 is not published.

## 0.1.5-dev.71 (versionCode 71)

- Exclusive gesture ownership across edges: overlapping touches, multiple pointers and duplicate DOWN cancel navigation until all streams end. Stale windows cannot reset newer gestures.
- Hide irrelevant tuning controls without deleting saved values; show actual overlay dimensions, Usage access, navigation readiness and the last system action result. Dev.70 CI and device QA passed; dev.71 is not published.

## 0.1.5-dev.70 (versionCode 70)

- Navigation controls show current tuning values, active zone dimensions and tap replay availability. Reset zone geometry without changing actions or permissions.
- Device QA robustness: inspect real popup windows and recover once from the specifically observed external Pixel Launcher ANR on disposable emulators. Dev.69 API 26 passed; API 35 failed; dev.70 is not published.

## 0.1.5-dev.69 (versionCode 69)

- Offline installed-version history, based on the previous actually launched build when known.
- Update dialog stays open when viewing the changelog; installed version and changes are shown before installation.
- Bounded cumulative metadata with an explicit coverage floor and partial-history notice.
- Bilingual GitHub Release description generation, version identity and translation format checks. Dev.68 Android CI and device QA passed; dev.69 is not published.

## 0.1.5-dev.68 (versionCode 68)

- Cumulative bilingual update notes and a full changelog link; app language follows the system by default and can be changed to Russian or English.

## 0.1.5-dev.67 (versionCode 67)

- Experimental optional short-tap replay through edge gesture zones and smaller zone sizes.

## 0.1.5-dev.66 (versionCode 66)

- Undo hiding, bulk restore, quick search settings, query clearing and history privacy.

## 0.1.5-dev.65 (versionCode 65)

- Typed search commands and configurable source priority; priority included in backup.

## 0.1.5-dev.64 (versionCode 64)

- Hide and restore search results; visual navigation setup with independent edge actions and simple bottom modes.

## 0.1.5-dev.63 (versionCode 63)

- Back stays armed during vertical movement and cancels near the starting edge.

## 0.1.5-dev.62 (versionCode 62)

- Translucent carousel models, continuous scrolling and confirmation by downward movement at any height.

## 0.1.4 (versionCode 61)

- Bottom gestures work across the available width independently of the decorative indicator.

## 0.1.3 (versionCode 60)

- Improved Home/Recents gestures, independently configurable edges and optional recent-app carousel.

## 0.1.2 (versionCode 59)

- Five web search engines and more resilient update discovery; wallpaper and folder optimizations consolidated.

## 0.1.2-dev.58 (versionCode 58)

- Persistent video/script background, faster folders and Matrix rendering, performance diagnostics.

## 0.1.2-dev.57 (versionCode 57)

- More reliable automatic backups and recovery of interrupted backup scheduling.

## 0.1.2-dev.56 (versionCode 56)

- Video and script wallpaper composition, Matrix + data and wallpaper library; search, widgets and backup improvements.

## 0.1.1 (versionCode 53)

- Expanded settings and verified in-app updates.

## 0.1.0 (versionCode 52)

- First stable launcher: desktop, app catalog, folders, gestures and local search.

## Technical details and acceptance

- **dev.68:** Cumulative notes use the installed and candidate version codes, not tag ordering. Missing or invalid optional history does not change APK identity/signature validation. The app follows the system language by default, with English and Russian overrides. CI checks translation coverage and the exact-version release notes. The dev.67 tap replay test needs a fresh Device QA run.
- **dev.67:** Optional user-authorized short-tap replay through Accessibility; all active overlays temporarily become non-touchable and restore their flags after callback or timeout. No window-content access, no long-press/drag replay. Side widths 4–24 dp and bottom heights 8–80 dp. Emulator API 35 replay was not confirmed in dev.67.
- **dev.66–64:** Search exclusions are local and reversible, with multi-select, filters, counts and Undo; Enter uses the same filtered ordering. Explicit source order in full search is portable through backup; history recording can be disabled. Navigation edges are independently configurable; disabled edges release their windows. The carousel remains optional.
- **dev.63–62:** Back depends on horizontal displacement, with hysteresis for cancellation. Carousel scrolling is continuous and confirmation is relative to the current height. Models are not system task screenshots. Only a visibly selected card can open.
- **0.1.4–0.1.3:** Full-width bottom gestures independent of the indicator, separately adjustable zones and thresholds, visual feedback and stationary hold timer. Usage-access carousel displays names and icons, launches explicit launcher intents, and supports cancellation before release.
- **0.1.2:** Persistent video+script layer, decoder pause/recovery and best-effort position preservation; folder cache and Matrix rendering optimization, diagnostics, five search providers, bounded I/O retry, partial update status and ambiguous-version rejection. Production upgrades cover previous public versions on API 26/35.
- **dev.58–56:** Persistent backgrounds, folder performance and diagnostics, durable automatic backup change marker and rescheduling, video/script library, Matrix + data, search and widget stabilization.

Automated emulator tests are not physical HyperOS acceptance. See [physical QA](PHYSICAL_QA.md), [update mechanism](UPDATES.md), and [earlier development history](history/ROADMAP_THROUGH_DEV58.md). Development increments are not public releases until published. [All releases](https://github.com/dpsmpx/DP_Launcher/releases).

## 0.1.5-dev.77 — unreleased development

- New widget bindings atomically pin the provider component; layout edits retain the pin. A mismatched provider cannot be displayed. Legacy bindings without a pin remain supported.
- Cancellation/removal verifies host ownership and provider identity, never deletes a mismatched system binding, and preserves state if a system query fails.
- Only the latest host view may send dimensions, after revalidating its provider. Bilingual diagnostics and JVM/Android regression tests. Dev.76 CI and Device QA SUCCESS; dev.77 checks pending. No release.

## 0.1.5-dev.98 — unreleased development

- Reduce folder scroll and first-open invalidation, bound folder caches by retained references, and release derived workspace data under memory pressure.
- Preserve immutable snapshots and full results; add JVM regressions. Not published.

## 0.1.5-dev.99 — unreleased development

- Keep unaffected app icons and icon packs during package changes, merge invalidation across delayed scans, and measure desktop capacity only for new root placements.
- Full invalidation remains for affected icon packs, explicit rescans and uncertain profile identity. JVM regressions. Not published.

## 0.1.5-dev.100 — unreleased development

- Batch folder scroll saves, reduce memory during atomic storage reads and verification, and reuse the bundled category manifest without skipping database validation.
- Retain exact byte verification and fsync; roll back the anchor batch if saving fails. JVM and Android regressions. Not published.

## 0.1.5-dev.101 — unreleased development

- Bound empty-search ranking, reuse decoded search preferences and avoid exclusion hashing when a result type has no exclusions.
- Preserve ranking, profile filtering and live preference changes. Release derived caches under memory pressure. Not published.

## 0.1.5-dev.102 — unreleased development

- Reuse unchanged public wallpaper text layouts and bounded configuration, without retaining private notification text or changing animation settings.
- Invalidate on scene, visibility, GIF/solid, viewport, locale and data changes. Not published.

## 0.1.5-dev.103 — unreleased development

- Update only changed Matrix glyphs and colors, reuse video crop transforms and consolidate playback eligibility checks without changing the existing visuals or decoder retention window.
- Formula parity, sequential/reversed ticks, intensity, bounds and playback lifecycle regressions. Not published.

## 0.1.5-dev.104 — unreleased development

- Reduce gesture hit-testing and drag timer work, skip scrolling at the edge limit, and build desktop slot projections in one pass.
- Preserve gesture priority and clipping; nested View, scroll and translation regressions. Not published.

## 0.1.5-dev.105 — unreleased development

- Bottom gestures: release for Home, stationary hold then release for Recents, sideways preview without overriding either action, and a distinct downward confirmation to open a carousel app.
- Preserve configured lift/hold thresholds, 2 dp jitter tolerance and 24 dp downward confirmation. Not published.

## 0.1.5-dev.106 — unreleased development

- Reduce repeated dock ranking, badge and folder drawing allocations, reuse validated widget record snapshots and avoid repeated provider label normalization.
- Preserve widget ownership/identity validation and live preference changes. Not published.

## 0.1.5-dev.107 — unreleased development

- Reuse short-lived public battery/alarm samples with event invalidation, apply data consent immediately, and skip unnecessary usage, navigation and backup preference work.
- Public samples expire after 15 seconds and invalidate on signals/lifecycle; private permission checks are not cached. Not published.

## 0.1.5-dev.108 — unreleased development

- Bound notification ranking and sanitization, coalesce badge redraws, reduce catalog query work and require capacity in both orientations for category folders.
- No new retention of private notification text; permission and profile filtering preserved. Not published.

## 0.1.5-dev.109 — unreleased development

- Release inactive Matrix buffers, gradients and text resources, and discard detached desktop cell pools under memory pressure without disturbing active widgets.
- Matrix frame rebuild parity; video decoder retention unchanged. Not published.

## 0.1.5-dev.110 — unreleased development

- Extend emulator lifecycle memory and launch timing diagnostics, catalog recovery stress tests and post-wake navigation assertions.
- Test and diagnostic changes only; no application behavior change. Not published.

## 0.1.5-dev.111 — unreleased development

- Reuse localized catalog groups, reduce category extraction and batch allocation overhead, and record separate database open, query and projection timings.
- Preserve SHA-256, fsync, atomic repair and profile permission checks. Not published.

## 0.1.5-dev.112 — unreleased development

- Verify exact streamed category bytes before fsync, remove abandoned extraction temporaries, and measure decompression/write, sync, validation and publication separately.
- Preserve compressed APK asset, full catalog, both SQLite validation gates and atomic replacement. Not published.

## 0.1.5-dev.113 — unreleased development

- Check free space before category extraction, record copy CPU/read counts, and compare bounded buffer sizes on disposable emulator QA without changing the production buffer.
- Never remove the committed database to make space. Choose buffer only from evidence. Not published.

## 0.1.5-dev.114 — unreleased development

- Preserve batched gesture coordinates, strengthen diagonal Home/Recents regression coverage, and keep the measured 128 KiB category copy buffer with optional I/O trials.
- Only previously presented cards can launch; mandatory integrity and device checks remain. Not published.

## 0.1.5-dev.115 — unreleased development

- Fix emulator-runner shell orchestration, verify optional and mandatory QA paths, and record Window FrameMetrics for active video/Matrix and 2,000-entry catalog workloads.
- dev.114 failure was a multiline shell command split by emulator-runner after both successful instrumentation builds. No mandatory check removed. Not published.

## 0.1.5-dev.116 — unreleased development

- Reduce local search ranking and transliteration allocations, reuse exclusion snapshots, and assemble result rows without intermediate lists while retaining complete ranking.
- Preserve full results, ranking, Unicode compatibility and privacy. Not published.

## 0.1.5-dev.117 — unreleased development

- Separate seven catalog frame scenarios, pace forty query updates across UI dispatches, and report observation intervals and incomplete frame coverage.
- No production behavior change; preserve virtualization, ranking and anchor assertions. Not published.

## 0.1.5-dev.118 — unreleased development

- Project search rows on demand, join source lists without copying all entries, and avoid redundant icon and text view updates.
- Preserve full results, ordering, exclusions and actual drawable rebinding. Not published.

## 0.1.5-dev.119 — unreleased development

- Retain the observed search-list end on equal-result refreshes and add anchor diagnostics and device regression coverage.
