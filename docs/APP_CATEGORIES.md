# Offline application categorization

The APK build generates the SQLite catalog with Python 3 (3.11+ recommended).
It combines the previous DP category generator's public Google Play snapshots,
F-Droid and IzzyOnDroid indexes; AppGoblin is attempted with attribution.
Komi Store cached data is cross-matched only against exact GitHub repository
URLs from the F-Droid-compatible indexes. Trending and popularity are not
application categories. The Komi catalog does not establish package identity
for arbitrary GitHub repositories, so unmatched repositories are not guessed.
No hosted Komi API scraping, APK downloading, descriptions or icons.

The build requires at least one million unique package IDs, 1000 F-Droid rows
and 100 IzzyOnDroid rows. Partial upstream input failures are disclosed in
the generated About source report. Original license notices accompany the
derived factual mappings; the launcher retains GPL-3.0-only. F-Droid data
project uses AGPL-3.0; IzzyOnDroid project uses GPL-2.0-or-later. Their indexes
are independent data inputs; no application code or textual descriptions
are copied. Review source-specific redistribution obligations before release.

On device the database is copied into no-backup private storage once per
APK install/update and opened read-only by the existing catalog worker.
Exact primary-key lookup with bounded process-local cache avoids loading the full
catalog into heap. Fallback: Android's own category, otherwise New.
Category folder identifiers are stable across locales; existing matching legacy
folders, manual placement, reinstallation history, root capacity and locked
layout are respected. Unknown packages remain New. APK size increases
intentionally; CI reports compressed and uncompressed catalog sizes.

The input cache is in .gradle/dp-category-downloads. Delete it to refresh
upstream snapshots. Generate separately with:
    python3 scripts/package_app_categories.py --output-dir app/build/generated/dpCategoryAssets --cache-dir .gradle/dp-category-downloads

About includes dpsmpx, the project link, actual included sources, licenses,
source warnings and database size. Data provided by AppGoblin:
https://appgoblin.info/free-app-datasets

## dev.84
All three Google Play CSV archives are required, including headerless partitions. The ID-only AppGoblin dump and uncategorized F-Droid/Izzy packages are retained with an unknown marker; it never replaces a known category. The UI falls back to Android metadata for unknown packages. New apps after initialization are durably marked until successful launcher dispatch. Folder indicators propagate to all ancestors. Category regrouping preserves manual folders, archive and shortcuts, and reserves widget positions. Archive F-Droid indexes and additional independent GitHub catalogs remain a follow-up source expansion.

## Compressed APK and extracted SQLite (dev.86)
The APK must store `assets/dp_app_categories.sqlite` with ZIP DEFLATE, not STORED. Android's AssetManager streams the decompressed bytes, so a second nested archive is unnecessary. The runtime verifies the exact byte count and SHA-256 during extraction into no-backup private storage, checks schema version and opens read-only, then reuses the extracted database across launches and APK updates when the catalog digest is unchanged. The previous database is removed only after the new one opens successfully. The APK contains the expected length and digest in `category_manifest.json`. CI checks the ZIP compression method, the compressed size, the SHA-256 of the decompressed entry and that the manifest matches. No network or whole-database heap allocation at runtime. dev.85 measurements: 4,235,175 packages, 153,280,512 SQLite bytes, 61,487,517 compressed ZIP entry bytes, 66,958,225 APK bytes. Additional F-Droid archive/GitHub coverage and further storage optimization remain open.

## dev.91 — historical coverage
F-Droid's archive index is an optional additional input, subject to the same metadata attribution and size limit as active indexes. It fills missing package IDs and unknown categories, never replacing a known category from another source. Small indexes are rejected within the source transaction, before recording accepted rows. Active F-Droid and IzzyOnDroid minimum counts remain mandatory; missing archive input appears in source warnings. Only valid exact package/repository identity pairs are retained for Komi matching, not complete active index objects. The actual archive coverage and APK size must be measured by CI; additional GitHub sources still need reliable package identities and license review.

## dev.91 CI measurements
Android CI 48589497222: 4,236,736 unique package IDs, 3,456,988 classified and 779,748 unknown; F-Droid archive accepted 5,542 rows (not 5,542 unique additions). SQLite 153,329,664 bytes; debug APK 67,077,608 bytes. All mandatory catalog and ZIP validation checks passed. These measurements describe the particular CI snapshot, not a reproducible guarantee for future upstream downloads.

## dev.92 — classified packages only
The generator skips uncategorized rows before SQL insertion; the ID-only AppGoblin dump is no longer downloaded. Source files remain untouched. Input row totals (including unknown categories, excluding invalid package IDs) still gate complete Google Play CSV coverage, with an additional classified coverage check. The packaged database must contain zero unknown category rows; Android metadata and New remain the fallback for absent IDs. Skipped input counts are not unique package counts. Existing digest-based extraction replaces the old larger database only after the new database opens successfully. Actual APK size awaits CI.

## dev.92 measured result
Android CI 48599776167 / Device QA 48599776220 SUCCESS. 3,456,988 classified packages, no unknown category rows, SQLite 123,981,824 bytes, compressed asset 50,158,558 bytes, APK 55,716,524 bytes. Compared with dev.91: same number of classified packages, SQLite 29,347,840 bytes smaller, APK 11,361,084 bytes smaller. The 3,444 skipped input rows exclude the omitted ID-only dump.

## dev.93 — repeated lookup and extraction safety
The process-local 2048-entry LRU caches confirmed hits and misses per extracted file identity; SQL errors are not cached. Cache invalidates on replacement or changed path/size/mtime and memory pressure. Existing same-size files must pass schema and mandatory F-Droid lookup; unreadable files trigger immediate repair from the bundled asset. Candidate byte count, SHA-256, schema and lookup are validated before rename. Old digest files are removed only after successful replacement/open; unrelated files are retained. The existing-file probe is not a full SHA-256 rescan on every catalog refresh. The APK verifier independently streams the actual database to disk, checks its manifest package count, schema, foreign keys and absence of unknown categories. New CI pending.

## dev.94 — import integrity and attribution
Dev.93 Android CI 48615979953 / Device QA 48615980115 SUCCESS; APK 55,719,348 bytes, classified count 3,456,988, SQLite 123,981,824 bytes. Each Google Play archive is independently gated before commit (valid rows >=650k/650k/600k, classified >=550k/550k/500k), with the previous aggregate 2.2M valid row gate retained. Streaming tar import rejects missing or multiple CSV members, duplicate required columns and inconsistent rows; a headerless first row with unknown category is counted but not inserted. Stable bounded batch sorting preserves equal-priority first-row semantics. A 256-entry category normalization cache bounds input length. SQL schema rejects unknown category keys; packaged source report distinguishes accepted input rows, invalid IDs, per-part counts and final attributed unique packages. These final counts are winners under precedence, not exclusive raw-source coverage. No new external source or device performance gain claimed; CI pending.

## dev.95 — batch device lookups
Dev.94 Android CI 48619297105 SUCCESS: 13 Python generator tests, 3,456,988 classified packages, SQLite 123,981,824 bytes, APK 55,719,980 bytes. Device QA 48619297178 SUCCESS on API 26 and 35, confirmed before push. Device scans deduplicate installed package IDs (including across profiles), use bound IN queries of at most 128 keys, preserve exact case-sensitive matching and cache both known results and confirmed misses. A failed batch retries individual lookups without caching errors. Cache generation prevents repopulation after clearing. Empty platform scans skip extraction. Local diagnostics show elapsed lookup time including opening/extraction and actual attempted batch/single SQL counts (not schema-probe queries), with no package names logged. No new data source or physical performance improvement asserted.

## dev.96 — layout reconciliation
Dev.95 Android CI and device QA passed. Catalog reconciliation skips expensive widget/panel reservation geometry for unchanged, rename-only and removal-only snapshots; new insertions still use both orientation reservations. Shared sparse allocator and memoized parent depth preserve existing layout rules. The offline category database format and dataset are unchanged.

## 18 Dec 2026 — verified IzzyOnDroid source failover

PR #50 Android CI 50162304259 and Device QA 50162304106 (API26/35) failed at :app:generateCategories: the primary IzzyOnDroid index connection was refused, all three attempts exhausted. The mandatory minimum rejected the incomplete catalog; no test or coverage gate is relaxed.

The generator now accepts only a complete index from the primary or its documented primary mirror (`https://izzy.zw.is/fdroid/repo/index-v1.jar`). References: [official mirror setup](https://izzyondroid.org/docs/general/Mirrors/), [mirror repository and fingerprint](https://izzy.zw.is/fdroid/repo/). The index's **actual signed JSON entry** is read to completion by JDK JarFile verification and must have exactly one signer with pinned repository certificate SHA-256 `3bf0d6abfeae2f401707b6d966be743bf0eee49c2561b9ba39073711f628937a`. No APK, key or executable from the mirror is run. Missing/duplicate/unsigned/tampered entries, wrong signer, invalid/incomplete data, oversized downloads and unavailable verifier fail closed. At least 100 distinct classified valid Izzy IDs are required before cache publication; the existing loader and final database coverage gates remain. F-Droid and Google Play checks are unchanged.

`--foss` now requires JDK 17+ (already used by Android builds); plain non-FOSS Python generator remains standard-library only. The exact two Izzy input paths are cached by CI/Device QA/signed candidate builds per UTC week (no indefinite restore prefix; local cache refresh is still explicit). Cached indexes are always signature/structure/coverage-verified; invalid files are not overwritten unless a validated replacement is available. If both endpoints fail and no valid cache is present, the build fails; no fabricated rows or disabled source gate. The selected URL, input SHA-256, signer SHA-256 and rejected endpoints appear in database metadata/source report; the APK verifier independently requires provenance and FOSS minima. Existing notices and license downloads remain required. Weekly cache only covers these small indexes, not all large datasets; exact live mirror availability and cache behavior require CI confirmation.


## 20 Dec 2026 — modern signed v2 snapshot

PR #50 follow-up `8238809303284eefb5e4b236f2f690acf281f3d7`: Android CI 50165833235 / Device QA 50165833122 (both APIs) failed at generateCategories. Primary refused the connection again; mirror v1 JAR downloaded but JDK reported no valid signer. F-Droid's legacy v1 signature format uses SHA-1; the fix is the modern [v2 signed entry](https://f-droid.org/en/docs/All_our_APIs/), not a security-policy override. [Upstream index generator](https://github.com/f-droid/fdroidserver/blob/master/fdroidserver/index.py) sets index numPackages to the full packages-map length and both timestamps from the same repo timestamp.

Only the two known repository bases are tried. Verify the pinned signer on the actual `entry.json` in `entry.jar`; require the fixed index filename, SHA-256, byte length, positive timestamp and package count. Check the full downloaded `index-v2.json` against the signed digest/length before JSON parsing; reject duplicate JSON keys, count/timestamp mismatch and insufficient distinct classified IDs. Project package IDs, categories and source repository links only (existing Komi matching). No unsigned fallback, legacy SHA-1 override, APK import or new dependency. Limits: 4 MiB signed entry JAR/JSON; 64 MiB index JSON.

A verified pair is stored as a single atomic ZIP per endpoint, with only the two exact filenames. Every cache read rechecks signer, digest, shape and completeness. Failed refreshes preserve the old bundle, and a valid cached mirror avoids all network access. A bounded full-pair refresh handles a mirror advancing during download. CI's weekly cache namespace changes to v2, so legacy v1 caches cannot satisfy it. Provenance now includes both URLs and digests, pinned signer, byte size and timestamp; packaging/APK validation requires matching endpoint identities and v2 provenance. Existing source minima, license downloads and release rules are unchanged.

Local verification on OpenJDK 21: 24 v2 tests (including actual signed JAR, unsigned/tampered/wrong-key/legacy SHA-1 rejection, full signed chain, cache/rollover and SQLite loader); 13 category, 7 trigger and 27 paired tests PASS. Composite action YAML parsed and path-emission shell executed. Live mirror signature/data, Android build, API26/35 and release checks on this new commit remain pending; these fixtures are not a live-source or physical-device result.
