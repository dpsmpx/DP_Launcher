# dev.110 emulator baseline — 2026-12-11

Actual logs from [QA 48753915160](https://github.com/dpsmpx/DP_Launcher/actions/runs/48753915160), [commit 1f704bc](https://github.com/dpsmpx/DP_Launcher/commit/1f704bcd7d11e7e9630b8f8884eeb575148bcbbc). [API 26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48753915160/job/149876327176), [API 35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48753915160/job/149876326778). Both successful.

| Metric | API26 | API35 |
|---|---:|---:|
| Cold TotalTime median (5) | 303 ms | 915 ms |
| Cold TotalTime max | 82962 ms | 1604 ms |
| Cold WaitTime median | 318 ms | 946 ms |
| Ready pre-draw median (5/5) | 227 ms | 593 ms |
| Ready pre-draw max | 986 ms | 2794 ms |
| Retained-PID return median (5/5) | 70 ms | 57 ms |
| Catalog worker + queue median | 161 ms | 460 ms |
| Metadata median | 43 ms | 102 ms |
| Metadata max | 923 ms | 2577 ms |
| Retained frame samples | 6 | 0 valid |
| Lifecycle foreground PSS | 24189 KiB | 54512 KiB |
| Lifecycle background30 PSS | 24189 KiB | 53709 KiB |
| Lifecycle returned PSS | 23388 KiB | 53869 KiB |
| Earlier separate PSS snapshot | 24160 KiB | 116791 KiB |

API26 first launch inconsistent TotalTime 82962 ms vs WaitTime 482 ms, retained and explicitly flagged by harness. Do not equate this with measured elapsed 82.96 s. API35 no valid retained frame samples. PSS snapshots differ in timing and page sharing; do not infer exact allocation savings. No physical energy or performance claim. dev.111 separates extraction/open, SQL and projection to investigate metadata spikes; these new phases were not recorded by dev.110. Five samples per API are descriptive only.
