# dev.170 — draw coverage and independent host timing

[Commit a6d7304](https://github.com/dpsmpx/DP_Launcher/commit/a6d73044e1683ddd274b63ecd8b6bcbe1101db70), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/49082719403), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/49082719463): SUCCESS.

Actual job summaries: [API26](https://github.com/dpsmpx/DP_Launcher/actions/runs/49082719463/job/150981143048) at 07:47:47 UTC; [API35](https://github.com/dpsmpx/DP_Launcher/actions/runs/49082719463/job/150981143214) at 07:46:51 UTC.

| Metric | API26 | API35 |
|---|---:|---:|
| Host cold command median (5/5) | 511.35 ms | 590.66 ms |
| Host cold command max | 549.16 ms | 1232.16 ms |
| Host retained-process return median (5/5) | 83.70 ms | 44.17 ms |
| Host retained-process return max | 103.64 ms | 100.11 ms |
| Paced frame phases with timing samples | 10/11 | 10/11 |
| Cache refresh observation interval | 130.53 ms | 131.52 ms |
| Cache refresh draw callbacks | 0 | 0 |
| Stable observer | true | true |

API26 cold run 1 TotalTime 81745 ms, WaitTime 527 ms, host command wall 542.76 ms: inconsistent Android field retained. Cache refresh had no observed draw callbacks within the bounded stable observation; no zero-duration frame inferred, no forced invalidation. The result supports ending this diagnostic block, not a physical performance or battery claim. Host commands include ADB transport; no causal comparison across hosted runner invocations.
