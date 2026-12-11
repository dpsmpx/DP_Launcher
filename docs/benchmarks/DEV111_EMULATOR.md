# dev.111 emulator baseline — 2026-12-11

Actual logs: [QA 48758283375](https://github.com/dpsmpx/DP_Launcher/actions/runs/48758283375), [commit e091934](https://github.com/dpsmpx/DP_Launcher/commit/e091934b890e620a1a501ec9a83eaf9b601fb058). [API26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48758283375/job/149891286410), [API35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48758283375/job/149891286868), both success.

| Metric | API26 | API35 |
|---|---:|---:|
| Cold TotalTime median (5) | 396 ms | 654 ms |
| Cold WaitTime median | 416 ms | 661 ms |
| Ready pre-draw median (5) | 325 ms | 452 ms |
| Retained-PID return median (5) | 72 ms | 43 ms |
| Database available | 5/5 | 5/5 |
| Extract/repair open and validate (1 sample) | 817 ms | 1750 ms |
| Extracted batch lookup | 2 ms | 8 ms |
| Extracted metadata projection | 13 ms | 95 ms |
| Already extracted open/validate median (4) | 4.5 ms | 5.5 ms |
| Already extracted batch lookup median (4) | 3.5 ms | 8 ms |
| Already extracted projection median (4) | 53 ms | 64 ms |
| Foreground PSS | 24007 KiB | 55597 KiB |
| Background30 PSS | 24030 KiB | 54823 KiB |
| Returned PSS | 22906 KiB | 54995 KiB |

API26 first TotalTime 85230 ms vs WaitTime 530 ms retained as inconsistent; not confirmed elapsed delay. API35 no valid retained frame samples. The initial extraction dominates its single observed metadata sample; four already extracted opens are much faster. These are small-sample emulator diagnostics, not physical measurements, and cannot establish speedup across different CI runs. dev.112 preserves compression and full catalog and splits I/O phases. Energy remains blocked.
