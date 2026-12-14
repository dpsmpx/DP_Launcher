# Сравнение dev.180 и dev.200 — CI-измерения

14 декабря 2026. Сравнение уже выполненных независимых прогонов, не A/B на одном хосте.

- dev.180 `7f6fea4`: [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/49106341498), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/49106341510), jobs 151055719324 / 151055740874 (26) / 151055740648 (35).
- dev.200 `874202e`: [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/49220832411), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/49220832421), jobs 151421843455 / 151421843666 (26) / 151421844037 (35). Обе версии CI/QA SUCCESS.

| Метрика | dev.180 | dev.200 |
|---|---:|---:|
| Debug APK, bytes | 55 912 312 | 55 970 452 |
| Каталог compressed, bytes | 50 160 192 | 50 159 904 |
| APK без compressed каталога, bytes | 5 752 120 | 5 810 548 |
| JVM search 2000, p95 ms (100 samples) | 3.392145 | 6.683045 |

APK +58 140 bytes (+0.104%), без compressed каталога +58 428 bytes (+1.016%). Dev.200 APK SHA-256 210ae01ea832efd48bcd0b696161c880b3004e28300c289c5acfd0e26bf04232; DEX compressed 5 185 443 bytes, uncompressed 12 445 100; не считать DEX размером Media3.

| Эмулятор, метрика | dev.180 | dev.200 |
|---|---:|---:|
| API26 cold TotalTime median, ms (n=5) | 595 | 598 |
| API26 cold host wall median, ms (n=5) | 626.66 | 639.85 |
| API26 ready pre-draw median, ms (n=5) | 381 | 359 |
| API26 retained return TotalTime median, ms (n=5) | 87 | 83 |
| API26 foreground PSS, KiB | 25 544 | 26 664 |
| API26 background30 PSS, KiB | 25 377 | 26 325 |
| API26 returned PSS, KiB | 25 798 | 25 217 |
| API26 video_matrix FrameMetrics p95, ms (n=34/31) | 49.21 | 12.62 |
| API35 cold TotalTime median, ms (n=5) | 505 | 763 |
| API35 cold host wall median, ms (n=5) | 559.58 | 838.48 |
| API35 ready pre-draw median, ms (n=5) | 326 | 502 |
| API35 retained return TotalTime median, ms (n=5) | 33 | 47 |
| API35 foreground PSS, KiB | 54 731 | 47 943 |
| API35 background30 PSS, KiB | 53 902 | 47 093 |
| API35 returned PSS, KiB | 54 142 | 47 331 |
| API35 video_matrix FrameMetrics p95, ms (n=32/29) | 33.44 | 100.21 |

API26 cold TotalTime max 86 806 / 84 614 ms respectively, inconsistent with host-wall max 661.49 / 663.14 ms. Retain raw anomalies; do not use max/p95 as a performance conclusion. API35 unflagged gfxinfo after reset has no valid samples in both runs. FrameMetrics is bounded retained callback sample, not presented frame or jank acceptance. PSS lifecycle snapshots use retained PID; separate process-total PSS snapshot not interchangeable.

API35 startup/CPU queue and search JVM timing warrant repeat controlled comparison, not a proven code regression: different runner loads, no paired same-host series, only five cold samples, no physical measurements. API26 timing mixed, API35 PSS lower in this run. No claim of energy saving or no regression. Existing Media3/SQLite retained. Next: same emulator and counterbalanced APK order; CPU windows added in dev.201, await actual results. Physical-device measurement remains separate.
