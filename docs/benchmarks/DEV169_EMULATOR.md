# dev.169 — independent host clock

[Commit d4a1c44](https://github.com/dpsmpx/DP_Launcher/commit/d4a1c44885f4ff4397319d96a10bb609248c7710), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/49080494279), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/49080494263): SUCCESS.

Actual emulator summaries, not stub tests: [API26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/49080494263/job/150974169134) at 07:21:20 UTC, [API35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/49080494263/job/150974168852) at 07:22:29 UTC.

| Metric | API26 | API35 |
|---|---:|---:|
| Cold TotalTime median (5) | 294 ms | 669 ms |
| Cold TotalTime maximum | 82,204 ms | 1,874 ms |
| Host cold command median (5/5) | 327.33 ms | 728.96 ms |
| Host cold command maximum | 512.88 ms | 1,917.23 ms |
| Ready pre-draw median (5/5) | 215 ms | 433 ms |
| Ready pre-draw maximum | 910 ms | 459 ms |
| Retained-PID return median (5/5) | 71 ms | 41 ms |
| Host return command median (5/5) | 87.92 ms | 59.87 ms |
| Host return command maximum | 91.35 ms | 129.48 ms |
| Lifecycle foreground PSS | 24,561 KiB | 54,214 KiB |
| Background 30 s PSS | 24,429 KiB | 53,379 KiB |
| Returned PSS | 23,346 KiB | 53,550 KiB |
| Earlier process PSS | 48,383 KiB | 126,450 KiB |
| Unflagged gfxinfo samples | 5 | 0 (5 flagged) |
| Paced frame phases observed | 10/11 | 10/11 |
| Cache refresh observation interval | 127.31 ms | 135.27 ms |

API26 cold run 1 reported Android TotalTime 82204 ms, WaitTime 501 ms and independent host command elapsed 512.88 ms. The fields are inconsistent and retained. The host clock includes ADB transport and command execution, not visual presentation; a delayed readiness callback can occur after am returns. Neither this nor dev.167 establishes a physical device latency or a causal improvement. On both APIs cache refresh had no valid drained frame samples; no zero-duration frame is inferred. dev.170 adds an independent test-only draw observer to distinguish no observed draw callbacks from missing timing. Widget recovery markers observed (API26 old=3 new=4, API35 old=2 new=3). No physical energy measurements.
