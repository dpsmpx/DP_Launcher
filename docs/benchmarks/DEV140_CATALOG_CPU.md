# Catalog worker CPU — dev.140

[Commit 5c0ec5e](https://github.com/dpsmpx/DP_Launcher/commit/5c0ec5e0fdb3dfb4332da96b92aae65a50a5668e), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48894688147), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48894688259): success. Actual tagged logcat, not host stub.

| API | Mode | Phase | Attempts | Scans | Pre-scan skips | CPU samples | Worker CPU µs | Worker wall µs | Elapsed ms |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|
|26|immediate|disable|8|8|0|8|55505|404163|2225|
|26|immediate|restore|8|8|0|8|38830|517359|2372|
|26|batched|disable|3|3|0|3|9841|161572|1981|
|26|batched|restore|5|5|0|5|14768|291579|2273|
|35|batched|disable|1|1|0|1|6827|64095|1378|
|35|batched|restore|1|1|0|1|5072|46008|622|
|35|immediate|disable|8|6|2|8|26928|259030|594|
|35|immediate|restore|7|7|0|7|30278|277835|425|

## API 26

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48894688259/job/150370004858)

```text
12-11 23:17:17.214  5234  5251 I DPLauncherCatalogScale: run_id=tmpQ0fL9vvRNN phase=event_burst fixture_packages=50 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=8 published=8 discarded=0 metadata_started=8 metadata_completed=8 early_aborted=0 attempts=8 pre_scan_skipped=0 cpu_samples=8 worker_cpu_us=55505 worker_wall_us=404163 elapsed_ms=2225
12-11 23:17:19.587  5234  5251 I DPLauncherCatalogScale: run_id=tmpQ0fL9vvRNN phase=event_burst fixture_packages=50 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=8 published=8 discarded=0 metadata_started=8 metadata_completed=8 early_aborted=0 attempts=8 pre_scan_skipped=0 cpu_samples=8 worker_cpu_us=38830 worker_wall_us=517359 elapsed_ms=2372
12-11 23:17:21.569  5234  5251 I DPLauncherCatalogScale: run_id=tmpQ0fL9vvRNN phase=event_burst fixture_packages=50 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=5 scans=3 published=2 discarded=1 metadata_started=2 metadata_completed=2 early_aborted=1 attempts=3 pre_scan_skipped=0 cpu_samples=3 worker_cpu_us=9841 worker_wall_us=161572 elapsed_ms=1981
12-11 23:17:23.844  5234  5251 I DPLauncherCatalogScale: run_id=tmpQ0fL9vvRNN phase=event_burst fixture_packages=50 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=3 scans=5 published=2 discarded=3 metadata_started=2 metadata_completed=2 early_aborted=3 attempts=5 pre_scan_skipped=0 cpu_samples=5 worker_cpu_us=14768 worker_wall_us=291579 elapsed_ms=2273
```

## API 35

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48894688259/job/150370004444)

```text
12-11 23:17:14.307  4446  4459 I DPLauncherCatalogScale: run_id=tmpKbVwr7mJxS phase=event_burst fixture_packages=50 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=7 scans=1 published=1 discarded=0 metadata_started=1 metadata_completed=1 early_aborted=0 attempts=1 pre_scan_skipped=0 cpu_samples=1 worker_cpu_us=6827 worker_wall_us=64095 elapsed_ms=1378
12-11 23:17:14.932  4446  4459 I DPLauncherCatalogScale: run_id=tmpKbVwr7mJxS phase=event_burst fixture_packages=50 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=7 scans=1 published=1 discarded=0 metadata_started=1 metadata_completed=1 early_aborted=0 attempts=1 pre_scan_skipped=0 cpu_samples=1 worker_cpu_us=5072 worker_wall_us=46008 elapsed_ms=622
12-11 23:17:15.526  4446  4459 I DPLauncherCatalogScale: run_id=tmpKbVwr7mJxS phase=event_burst fixture_packages=50 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=6 published=4 discarded=4 metadata_started=4 metadata_completed=4 early_aborted=4 attempts=8 pre_scan_skipped=2 cpu_samples=8 worker_cpu_us=26928 worker_wall_us=259030 elapsed_ms=594
12-11 23:17:15.951  4446  4459 I DPLauncherCatalogScale: run_id=tmpKbVwr7mJxS phase=event_burst fixture_packages=50 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=7 published=3 discarded=4 metadata_started=4 metadata_completed=3 early_aborted=4 attempts=7 pre_scan_skipped=0 cpu_samples=7 worker_cpu_us=30278 worker_wall_us=277835 elapsed_ms=425
```

API26 CPU total 94335 vs 24609 µs (73.9% lower), API35 57206 vs 11899 µs (79.2% lower). All attempts have valid CPU samples; API35 immediate two pre-scan skips. Both APIs verified exact catalog, open search and cleanup. Worker CPU excludes main thread and Android system services; not whole-process CPU or energy. One paired run per API, no cross-revision speedup inference. API35 total elapsed increased 1019 to 2000 ms; API26 decreased 4597 to 4254 ms. No physical battery data.
