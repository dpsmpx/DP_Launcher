# dev.117 paced catalog evidence — 2026-12-11

Actual logs: [Device QA 48780710380](https://github.com/dpsmpx/DP_Launcher/actions/runs/48780710380), [commit e33f931](https://github.com/dpsmpx/DP_Launcher/commit/e33f9315276db102925ebcf2ce28b8e97883ee4b), [API26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48780710380/job/149968066708), [API35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48780710380/job/149968067041). Both success.

| Window phase | API26 n / median / max ms | API35 n / median / max ms |
|---|---|---|
| Broad cold | 2 / 35.78 / 49.73 | 1 / 90.78 / 90.78 |
| Broad warm | 2 / 36.15 / 51.41 | 2 / 69.62 / 122.39 |
| List jump | 3 / 4.03 / 13.56 | 1 / 16.94 / 16.94 |
| Cache refresh | 0 / N/A / N/A | 0 / N/A / N/A |
| Paced queries | 79 / 7.22 / 50.97 | 79 / 16.81 / 33.43 |
| Folder open | 1 / 15.39 / 15.39 | 1 / 33.47 / 33.47 |
| Grid jump | 1 / 14.19 / 14.19 | 1 / 16.82 / 16.82 |
| Video + Matrix | 32 / 6.12 / 37.80 | 30 / 16.79 / 83.45 |

All records drained, no dropped, invalid, overflow or first-draw callbacks. Six of seven catalog phases observed per API. Query paced p95 10.30/22.44 ms, 120ms settle, observation intervals 5470.02/5489.96 ms. Cache refresh observed interval 136.00/141.32 ms but no callback; unchanged result can avoid layout, not proof of zero work. These are window callbacks, not presentation latency.

| Synchronous work | API26 | API35 |
|---|---:|---:|
| Broad cold | 43.496 ms | 83.563 ms |
| Broad warm | 6.645 ms | 10.420 ms |
| Exact query p95 (40) | 9.883 ms | 14.786 ms |
| Exact query max | 22.690 ms | 23.950 ms |
| Open folder | 13.239 ms | 16.775 ms |
| Cold WaitTime median (5) | 333 ms | 642 ms |
| Foreground PSS | 26395 KiB | 54378 KiB |
| Background30 PSS | 26257 KiB | 53296 KiB |
| Returned PSS | 24959 KiB | 53588 KiB |

API26 first TotalTime 82736 ms vs WaitTime 485 ms inconsistent and retained. Broad result rendering remains a target; single/two frame phases insufficient for causal attribution. dev.118 reduces full-result wrapper/list allocations and redundant view setters, not the underlying drawable checks. No physical power or performance claims, no direct comparison of paced maxima with prior batched workload.
