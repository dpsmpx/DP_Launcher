# Category cache at 500 installed fixtures — dev.142

[Commit f3dd099](https://github.com/dpsmpx/DP_Launcher/commit/f3dd099054045217bde99266a89f2a89c5f357a1), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48900530574), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48900530545): success.

| API | Mode | Packages incl. control | Matches | Distinct values/objects | Batch SQL | Elapsed µs | CPU µs | Java heap bytes | PSS KiB |
|---|---|---:|---:|---|---:|---:|---:|---:|---:|
|26|cold|524|23|9/9|5|16274|15852|7152808|25671|
|26|warm|524|23|9/9|0|1772|1794|7201960|25719|
|35|cold|519|18|7/7|5|11590|10433|17901584|69791|
|35|warm|519|18|7/7|0|1124|1081|17967120|69847|

## API 26

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48900530545/job/150390104898)

```text
12-12 00:07:04.039  8545  8563 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=installed sample=1 fixture_packages=500 personal_packages=523 launchable_activities=524 direct_query_us=407402 scan_us=234866 process_pss_kib=20855 platform_query_us=226598 grouping_us=4254 sort_us=1007 publish_us=1442 other_us=1563
12-12 00:07:04.395  8545  8563 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=installed sample=2 fixture_packages=500 personal_packages=523 launchable_activities=524 direct_query_us=160379 scan_us=161290 process_pss_kib=23105 platform_query_us=153281 grouping_us=3086 sort_us=1325 publish_us=935 other_us=2662
12-12 00:07:04.738  8545  8563 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=installed sample=3 fixture_packages=500 personal_packages=523 launchable_activities=524 direct_query_us=153121 scan_us=159832 process_pss_kib=23943 platform_query_us=156426 grouping_us=1925 sort_us=418 publish_us=263 other_us=798
12-12 00:07:04.930  8545  8563 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=category_lookup fixture_packages=500 kind=cold packages=524 matches=23 distinct_values=9 distinct_objects=9 batch_queries=5 single_queries=0 elapsed_us=16274 cpu_valid=true cpu_us=15852 java_heap_bytes=7152808 process_pss_kib=25671
12-12 00:07:04.940  8545  8563 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=category_lookup fixture_packages=500 kind=warm packages=524 matches=23 distinct_values=9 distinct_objects=9 batch_queries=0 single_queries=0 elapsed_us=1772 cpu_valid=true cpu_us=1794 java_heap_bytes=7201960 process_pss_kib=25719
12-12 00:07:08.465  8582  8599 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=ui fixture_packages=500 broad_request_us=47980 broad_ready_wait_ms=32 warm_request_us=4814 scroll_request_us=109 narrow_request_us=27198 attached=10 last_bound=true process_pss_kib=44011
12-12 00:07:11.251  8582  8599 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=event_burst fixture_packages=500 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=8 published=2 discarded=6 metadata_started=3 metadata_completed=2 early_aborted=6 attempts=8 pre_scan_skipped=0 cpu_samples=8 worker_cpu_us=137816 worker_wall_us=2043037 elapsed_ms=2734
12-12 00:07:14.477  8582  8599 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=event_burst fixture_packages=500 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=5 published=1 discarded=4 metadata_started=1 metadata_completed=1 early_aborted=4 attempts=5 pre_scan_skipped=0 cpu_samples=5 worker_cpu_us=58474 worker_wall_us=2941514 elapsed_ms=3225
12-12 00:07:17.414  8582  8599 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=event_burst fixture_packages=500 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=3 scans=4 published=1 discarded=3 metadata_started=1 metadata_completed=1 early_aborted=3 attempts=4 pre_scan_skipped=0 cpu_samples=4 worker_cpu_us=48639 worker_wall_us=1662151 elapsed_ms=2937
12-12 00:07:20.399  8582  8599 I DPLauncherCatalogScale: run_id=tmppitKOgOFNz phase=event_burst fixture_packages=500 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=2 scans=4 published=1 discarded=3 metadata_started=1 metadata_completed=1 early_aborted=3 attempts=4 pre_scan_skipped=0 cpu_samples=4 worker_cpu_us=45096 worker_wall_us=2099387 elapsed_ms=2983
```

## API 35

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48900530545/job/150390105089)

```text
12-12 00:06:21.742  6871  6887 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=installed sample=1 fixture_packages=500 personal_packages=518 launchable_activities=519 direct_query_us=45656 scan_us=48981 process_pss_kib=61453 platform_query_us=40811 grouping_us=5781 sort_us=758 publish_us=517 other_us=1111
12-12 00:06:21.844  6871  6887 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=installed sample=2 fixture_packages=500 personal_packages=518 launchable_activities=519 direct_query_us=34712 scan_us=46475 process_pss_kib=62193 platform_query_us=44048 grouping_us=2100 sort_us=207 publish_us=43 other_us=75
12-12 00:06:21.958  6871  6887 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=installed sample=3 fixture_packages=500 personal_packages=518 launchable_activities=519 direct_query_us=42827 scan_us=42334 process_pss_kib=66497 platform_query_us=39886 grouping_us=2111 sort_us=210 publish_us=51 other_us=74
12-12 00:06:22.091  6871  6887 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=category_lookup fixture_packages=500 kind=cold packages=519 matches=18 distinct_values=7 distinct_objects=7 batch_queries=5 single_queries=0 elapsed_us=11590 cpu_valid=true cpu_us=10433 java_heap_bytes=17901584 process_pss_kib=69791
12-12 00:06:22.094  6871  6887 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=category_lookup fixture_packages=500 kind=warm packages=519 matches=18 distinct_values=7 distinct_objects=7 batch_queries=0 single_queries=0 elapsed_us=1124 cpu_valid=true cpu_us=1081 java_heap_bytes=17967120 process_pss_kib=69847
12-12 00:06:26.386  6907  6920 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=ui fixture_packages=500 broad_request_us=57951 broad_ready_wait_ms=23 warm_request_us=5017 scroll_request_us=46 narrow_request_us=27015 attached=11 last_bound=true process_pss_kib=166626
12-12 00:06:27.815  6907  6920 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=event_burst fixture_packages=500 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=7 scans=1 published=1 discarded=0 metadata_started=1 metadata_completed=1 early_aborted=0 attempts=1 pre_scan_skipped=0 cpu_samples=1 worker_cpu_us=27755 worker_wall_us=387157 elapsed_ms=1379
12-12 00:06:28.715  6907  6920 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=event_burst fixture_packages=500 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=7 scans=1 published=1 discarded=0 metadata_started=1 metadata_completed=1 early_aborted=0 attempts=1 pre_scan_skipped=0 cpu_samples=1 worker_cpu_us=27410 worker_wall_us=159146 elapsed_ms=895
12-12 00:06:29.532  6907  6920 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=event_burst fixture_packages=500 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=4 published=1 discarded=3 metadata_started=1 metadata_completed=1 early_aborted=3 attempts=4 pre_scan_skipped=0 cpu_samples=4 worker_cpu_us=77507 worker_wall_us=527779 elapsed_ms=817
12-12 00:06:30.347  6907  6920 I DPLauncherCatalogScale: run_id=tmpFBRbRV0qZN phase=event_burst fixture_packages=500 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=5 published=1 discarded=4 metadata_started=1 metadata_completed=1 early_aborted=4 attempts=5 pre_scan_skipped=0 cpu_samples=5 worker_cpu_us=83189 worker_wall_us=558056 elapsed_ms=815
```

Exact 500 fixture APKs installed, verified and removed on both APIs. Classification uses actual installed package IDs plus F-Droid positive control. Cold and warm matched independent single SQL. Warm zero batch/single SQL; object identity count equals distinct localized values. Heap/PSS are process snapshots, not isolated retained or allocated bytes; no causal RAM saving. Full scan and burst samples separate. Dev.143 checks 2000 fixtures and avoids empty cache result allocations; physical battery remains unmeasured.
