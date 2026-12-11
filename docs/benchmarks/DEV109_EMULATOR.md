# dev.109 emulator performance baseline — 2026-12-11

Source: [QA run 48751196432](https://github.com/dpsmpx/DP_Launcher/actions/runs/48751196432), checkout [5ede673](https://github.com/dpsmpx/DP_Launcher/commit/5ede6734e62083a6a3ad169628e8aa771203a592), app source unchanged from [7f85564](https://github.com/dpsmpx/DP_Launcher/commit/7f85564098e8812470d42ed17d32cdb8c06f03de), debug dev.109. API26 job [149867097315](https://github.com/dpsmpx/DP_Launcher/actions/runs/48751196432/job/149867097315), API35 job [149867096550](https://github.com/dpsmpx/DP_Launcher/actions/runs/48751196432/job/149867096550). Actual log output, not synthetic data.

| Metric | API26 | API35 |
|---|---:|---:|
| Cold TotalTime median (5) | 458 ms | 550 ms |
| Cold TotalTime max | 81831 ms | 623 ms |
| Ready pre-draw median (5/5) | 381 ms | 398 ms |
| Ready pre-draw max | 1486 ms | 1714 ms |
| Retained-PID return median (5/5) | 85 ms | 39 ms |
| Return max | 104 ms | 85 ms |
| Unflagged retained frames | 5 | 0 valid |
| Frame median | 14.60 ms | N/A |
| PSS snapshot | 24820 KiB | 123850 KiB |
| Java heap PSS | 4868 KiB | 10112 KiB |
| Native heap PSS | 6448 KiB | 11132 KiB |
| Code PSS | 6108 KiB | 62572 KiB |
| Catalog worker + queue median | 295 ms | 308 ms |
| Metadata median | 91 ms | 44 ms |
| Metadata max | 1406 ms | 1607 ms |

API26 first am start returned Status ok, ThisTime 609, TotalTime 81831, WaitTime 626. This is inconsistent timing evidence; do not silently remove or interpret as confirmed 81.8s launcher delay. Cause unconfirmed. New harness records all timing fields. Missing API35 frames are not zero latency. Small samples and different APIs are not comparable as hardware measurements; PSS is one snapshot and includes shared pages. No CPU/energy or physical-device conclusions.

Dev.109 code 7f85564: CI 48747281133 SUCCESS, QA 48747281135 API35 FAIL (post-QS/wake Back probe not destroyed); API26 SUCCESS. Docs-only descendant 5ede673 reran CI 48751196455 and QA 48751196432 SUCCESS on both APIs. Failure not reproduced; root cause remains unconfirmed. Keep destruction assertion and add focus/IME/geometry precondition, accepted BACK and diagnostics of touch ownership, generation and probe state.

dev.110 adds separate status/timing fields, raw provenance, retained-PID lifecycle memory snapshots and catalog-size stress tests. New results must be recorded for the new commit separately. Physical battery comparison remains [BLOCKED](launcher-energy/REPORT.md).
