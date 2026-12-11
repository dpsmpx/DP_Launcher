# dev.115 emulator frame and UI evidence — 2026-12-11

Actual logs: [Device QA 48769269228](https://github.com/dpsmpx/DP_Launcher/actions/runs/48769269228), [commit dca791f](https://github.com/dpsmpx/DP_Launcher/commit/dca791f926c3d23cfac20754e7aeb0e79f520ebe), [API26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48769269228/job/149928894854), [API35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48769269228/job/149928894447). Both success.

| Metric | API26 | API35 |
|---|---:|---:|
| Ready pre-draw median (5) | 371 ms | 349 ms |
| Cold WaitTime median (5) | 535 ms | 549 ms |
| Retained-PID return median (5) | 79 ms | 37 ms |
| Catalog 2000 FrameMetrics sample count | 6 | 8 |
| Catalog 2000 median | 42.95 ms | 27.98 ms |
| Catalog 2000 max | 612.30 ms | 467.72 ms |
| Video + Matrix sample count | 32 | 29 |
| Video + Matrix median | 10.52 ms | 16.78 ms |
| Video + Matrix max | 60.67 ms | 123.02 ms |
| Broad cold search | 134.574 ms | 155.068 ms |
| Broad warm search | 11.502 ms | 6.991 ms |
| 40 query p95 | 24.503 ms | 27.075 ms |
| 40 query max | 91.804 ms | 163.583 ms |
| Open folder synchronous work | 34.359 ms | 37.088 ms |
| Foreground PSS | 24887 KiB | 52349 KiB |
| Background30 PSS | 24704 KiB | 51953 KiB |
| Returned PSS | 25097 KiB | 52149 KiB |

All four FrameMetrics records drained=true, dropped=0, invalid=0, overflow=0, first_draw=0. API26 gfxinfo 5 valid rows, median 14.15 ms; API35 all five rows flagged, not valid for unflagged comparison. API26 first TotalTime 87750 ms vs WaitTime 610 ms inconsistent and retained.

Raw catalog durations in ns:
- API26: 166089450,39729751,29855890,612296855,46178177,25669470
- API35: 190652272,33746103,22204128,467717759,12915213,39641860,11105824,18567807

Catalog scenario includes search, scrolling, cache release, 40 synchronous query updates and folder operations. The 40-query loop intentionally batches work within one main-thread callback; the worst frame cannot be assigned to any individual interaction or interpreted as typical user jank. These are diagnostic retained samples and synthetic catalog data, not physical-device acceptance or battery measurements. No demonstrated improvement across independent CI hosts. dev.116 targets redundant search allocations while retaining semantics; later work should split frame phases and pace individual actions for a representative synthetic workload.
