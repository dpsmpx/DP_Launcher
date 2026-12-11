# dev.116 emulator frame and UI evidence — 2026-12-11

Actual logs: [Device QA 48778316368](https://github.com/dpsmpx/DP_Launcher/actions/runs/48778316368), [commit aa6f62b](https://github.com/dpsmpx/DP_Launcher/commit/aa6f62b1e1abee97a6eab1976b17b859709a1f51), [API26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48778316368/job/149959846269), [API35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48778316368/job/149959846804). Both success.

| Metric | API26 | API35 |
|---|---:|---:|
| Ready pre-draw median (5) | 343 ms | 612 ms |
| Cold WaitTime median (5) | 532 ms | 936 ms |
| Retained-PID return median (5) | 69 ms | 40 ms |
| Catalog 2000 FrameMetrics sample count | 6 | 7 |
| Catalog 2000 median | 34.07 ms | 28.62 ms |
| Catalog 2000 max | 375.07 ms | 950.14 ms |
| Video + Matrix sample count | 32 | 31 |
| Video + Matrix median | 9.28 ms | 16.81 ms |
| Video + Matrix max | 53.64 ms | 183.54 ms |
| Broad cold search | 48.078 ms | 47.753 ms |
| Broad warm search | 18.960 ms | 3.787 ms |
| 40 query p95 | 13.471 ms | 66.751 ms |
| 40 query max | 78.090 ms | 110.858 ms |
| Open folder synchronous work | 27.617 ms | 35.788 ms |
| Foreground PSS | 24747 KiB | 51955 KiB |
| Background30 PSS | 24588 KiB | 51292 KiB |
| Returned PSS | 24935 KiB | 51484 KiB |

All four FrameMetrics records drained=true, dropped=0, invalid=0, overflow=0, first_draw=0. API26 gfxinfo 5 valid rows; API35 five flagged rows. API26 first TotalTime 86733 ms vs WaitTime 603 ms inconsistent, retained.

Raw catalog durations in ns:
- API26: 91842774,32528497,27948086,375073286,33200325,34933690
- API35: 67381446,28620993,21427363,950138033,166822192,14247617,15545639

Observed cold broad search faster than dev.115 (134.574/155.068 ms), but mixed workload max and p95 vary substantially; independent CI hosts do not establish causal speedup. The old 40-query loop intentionally batches synchronous operations in one main-thread callback. dev.117 separates observation phases and paces actions; new frame maxima must NOT be compared directly to old batched maxima. No physical device or energy claims.
