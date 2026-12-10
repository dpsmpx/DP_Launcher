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
Exact primary-key lookup with bounded per-scan cache avoids loading the full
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
