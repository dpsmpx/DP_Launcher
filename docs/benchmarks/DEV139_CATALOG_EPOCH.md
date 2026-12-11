# Catalog epoch — dev.139

[Commit 2646813](https://github.com/dpsmpx/DP_Launcher/commit/2646813d0e61faf59c8dae2bf9ad64d466a02b65), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48892346849), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48892346964): success. Actual tagged logcat, not host stub.

| API | Mode | Phase | Scans | Published | Discarded | Metadata started | Metadata completed | Early aborted | Elapsed ms |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|
|26|immediate|disable|8|8|0|8|8|0|1267|
|26|immediate|restore|8|8|0|8|8|0|1140|
|26|batched|disable|2|2|0|2|2|0|1306|
|26|batched|restore|2|2|0|2|2|0|1212|
|35|batched|disable|1|1|0|1|1|0|787|
|35|batched|restore|1|1|0|1|1|0|586|
|35|immediate|disable|7|4|3|4|4|3|544|
|35|immediate|restore|5|4|1|4|4|1|443|

## API 26

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48892346964/job/150361886670)

```text
12-11 22:58:26.687  5298  5315 I DPLauncherCatalogScale: run_id=tmp5xluqq82RD phase=event_burst fixture_packages=50 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=8 published=8 discarded=0 metadata_started=8 metadata_completed=8 early_aborted=0 elapsed_ms=1267
12-11 22:58:27.826  5298  5315 I DPLauncherCatalogScale: run_id=tmp5xluqq82RD phase=event_burst fixture_packages=50 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=8 published=8 discarded=0 metadata_started=8 metadata_completed=8 early_aborted=0 elapsed_ms=1140
12-11 22:58:29.132  5298  5315 I DPLauncherCatalogScale: run_id=tmp5xluqq82RD phase=event_burst fixture_packages=50 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=6 scans=2 published=2 discarded=0 metadata_started=2 metadata_completed=2 early_aborted=0 elapsed_ms=1306
12-11 22:58:30.344  5298  5315 I DPLauncherCatalogScale: run_id=tmp5xluqq82RD phase=event_burst fixture_packages=50 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=6 scans=2 published=2 discarded=0 metadata_started=2 metadata_completed=2 early_aborted=0 elapsed_ms=1212
```

## API 35

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48892346964/job/150361886355)

```text
12-11 22:59:26.955  4294  4307 I DPLauncherCatalogScale: run_id=tmpkCcd5YetOH phase=event_burst fixture_packages=50 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=7 scans=1 published=1 discarded=0 metadata_started=1 metadata_completed=1 early_aborted=0 elapsed_ms=787
12-11 22:59:27.541  4294  4307 I DPLauncherCatalogScale: run_id=tmpkCcd5YetOH phase=event_burst fixture_packages=50 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=7 scans=1 published=1 discarded=0 metadata_started=1 metadata_completed=1 early_aborted=0 elapsed_ms=586
12-11 22:59:28.085  4294  4307 I DPLauncherCatalogScale: run_id=tmpkCcd5YetOH phase=event_burst fixture_packages=50 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=7 published=4 discarded=3 metadata_started=4 metadata_completed=4 early_aborted=3 elapsed_ms=544
12-11 22:59:28.529  4294  4307 I DPLauncherCatalogScale: run_id=tmpkCcd5YetOH phase=event_burst fixture_packages=50 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=5 published=4 discarded=1 metadata_started=4 metadata_completed=4 early_aborted=1 elapsed_ms=443
```

Each phase verified eight target callbacks, exact open query and settled catalog. Fifty APKs cleaned; 2000 shortcut last row remained bound. API35 immediate reference four scans were aborted before metadata; no abort in batched phases in this run. Observed scan reduction 75% API26 and 83.3% API35. Not a speedup comparison across revisions: runner timing differs. No CPU/energy measurement yet. Dev.140 adds actual worker CPU/wall sampling and pre-scan cancellation.
