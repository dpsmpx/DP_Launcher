# dev.167 — observed emulator baseline

Commit [6ac89cd](https://github.com/dpsmpx/DP_Launcher/commit/6ac89cdc608ce345f35f16822cbcc7e05ab11a59), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/49075779353), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/49075779291): SUCCESS.

Source: actual emulator instrumentation step after stub tooling validation; exclude the earlier fake ADB fixtures and their intentionally generated warnings. [API26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/49075779291/job/150959349826), [API35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/49075779291/job/150959349541).

| Metric | API26 | API35 |
|---|---:|---:|
| Cold TotalTime median (5) | 262 ms | 792 ms |
| Cold TotalTime max (5) | 79,479 ms | 1,208 ms |
| Cold WaitTime median (5) | 281 ms | 809 ms |
| Ready pre-draw median (5/5) | 206 ms | 594 ms |
| Ready pre-draw max | 1,104 ms | 723 ms |
| Retained-PID return median (5/5) | 75 ms | 36 ms |
| Retained-PID return max | 80 ms | 124 ms |
| Lifecycle foreground PSS | 24,558 KiB | 50,930 KiB |
| Lifecycle background 30 s PSS | 24,403 KiB | 50,331 KiB |
| Lifecycle returned PSS | 23,256 KiB | 50,559 KiB |
| Earlier process PSS snapshot | 47,739 KiB | 117,596 KiB |
| Unflagged gfxinfo samples | 5 | 0 (5 flagged) |
| Paced frame phases observed | 10/11 | 10/11 |
| Installed fixture count | 50 | 50 |
| Personal packages / activities | 73 / 74 | 68 / 69 |
| ProfileCatalog installed scan median (3) | 3.043 ms | 12.308 ms |
| Category lookup cold / warm | 1.965 / 0.563 ms | 4.755 / 0.211 ms |

API26 actual summary at 06:25:40 UTC: Cold run 1 TotalTime 79479 ms vs WaitTime 501 ms; inconsistent fields retained. API35 actual summary at 06:27:55 UTC: no valid unflagged gfxinfo samples. Both show 5/5 stable-PID readiness and three matching return PID observations. Widget recovery logcat marker was observed on both (API26 old=3 new=4, API35 old=2 new=3). Real installed catalog records at 06:26:14 / 06:28:52 UTC respectively.

Do not infer a 79-second launch from the inconsistent TotalTime field, or a zero-duration frame from missing data. PSS snapshots are taken at different times, not additive. Five samples are descriptive, not a population p95. Different APIs and hosted runners are not a controlled comparison of hardware. Pre-draw, command time and display presentation are distinct. Minimal installed APKs are real test packages, not diverse production apps or physical device catalogs. No physical battery/CPU measurement. dev.169 adds a host monotonic timer; no retrospective host timer exists for this run.
