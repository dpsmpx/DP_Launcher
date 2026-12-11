# Streamed category lookup — dev.141

[Commit 9a293e5](https://github.com/dpsmpx/DP_Launcher/commit/9a293e5fb926a6202f5ccc293d45468f121b506b), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48897818156), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48897818119): success.

## API 26

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48897818119/job/150380804914)

```text
12-11 23:38:25.942  5373  5390 I DPLauncherCatalogScale: run_id=tmpH7YRsmB3fA phase=event_burst fixture_packages=50 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=8 published=8 discarded=0 metadata_started=8 metadata_completed=8 early_aborted=0 attempts=8 pre_scan_skipped=0 cpu_samples=8 worker_cpu_us=46028 worker_wall_us=124582 elapsed_ms=1784
12-11 23:38:27.589  5373  5390 I DPLauncherCatalogScale: run_id=tmpH7YRsmB3fA phase=event_burst fixture_packages=50 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=8 published=8 discarded=0 metadata_started=8 metadata_completed=8 early_aborted=0 attempts=8 pre_scan_skipped=0 cpu_samples=8 worker_cpu_us=29866 worker_wall_us=87005 elapsed_ms=1647
12-11 23:38:28.975  5373  5390 I DPLauncherCatalogScale: run_id=tmpH7YRsmB3fA phase=event_burst fixture_packages=50 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=6 scans=2 published=2 discarded=0 metadata_started=2 metadata_completed=2 early_aborted=0 attempts=2 pre_scan_skipped=0 cpu_samples=2 worker_cpu_us=8073 worker_wall_us=24518 elapsed_ms=1386
12-11 23:38:30.407  5373  5390 I DPLauncherCatalogScale: run_id=tmpH7YRsmB3fA phase=event_burst fixture_packages=50 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=6 scans=2 published=2 discarded=0 metadata_started=2 metadata_completed=2 early_aborted=0 attempts=2 pre_scan_skipped=0 cpu_samples=2 worker_cpu_us=6796 worker_wall_us=20801 elapsed_ms=1431
```

## API 35

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48897818119/job/150380805313)

```text
12-11 23:36:53.756  4507  4519 I DPLauncherCatalogScale: run_id=tmpNoEvNAYc6u phase=event_burst fixture_packages=50 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=7 scans=1 published=1 discarded=0 metadata_started=1 metadata_completed=1 early_aborted=0 attempts=1 pre_scan_skipped=0 cpu_samples=1 worker_cpu_us=5485 worker_wall_us=106112 elapsed_ms=880
12-11 23:36:54.591  4507  4519 I DPLauncherCatalogScale: run_id=tmpNoEvNAYc6u phase=event_burst fixture_packages=50 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=6 scans=2 published=2 discarded=0 metadata_started=2 metadata_completed=2 early_aborted=0 attempts=2 pre_scan_skipped=0 cpu_samples=2 worker_cpu_us=10181 worker_wall_us=99476 elapsed_ms=834
12-11 23:36:55.086  4507  4519 I DPLauncherCatalogScale: run_id=tmpNoEvNAYc6u phase=event_burst fixture_packages=50 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=7 published=4 discarded=4 metadata_started=4 metadata_completed=4 early_aborted=4 attempts=8 pre_scan_skipped=1 cpu_samples=8 worker_cpu_us=20614 worker_wall_us=218960 elapsed_ms=496
12-11 23:36:55.521  4507  4519 I DPLauncherCatalogScale: run_id=tmpNoEvNAYc6u phase=event_burst fixture_packages=50 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=6 published=4 discarded=2 metadata_started=4 metadata_completed=4 early_aborted=2 attempts=6 pre_scan_skipped=0 cpu_samples=6 worker_cpu_us=19524 worker_wall_us=260880 elapsed_ms=435
```

API26 immediate/batched worker CPU 75894/14869 µs (80.4% lower), API35 40138/15666 µs (61.0% lower). Exact 50 fixture search and cleanup passed; API35 immediate one pre-scan skip. These are same-run scheduling comparisons, not evidence of improvement from streaming alone. New category batch cancellation tests passed as part of Device QA. No isolated heap or energy measurement. Dev.142 adds separate classification probe and bounded category value sharing.
