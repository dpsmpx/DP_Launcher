# dev.113 emulator baseline and I/O decision — 2026-12-11

Actual logs: [Device QA 48763929058](https://github.com/dpsmpx/DP_Launcher/actions/runs/48763929058), [commit 53f8c8a](https://github.com/dpsmpx/DP_Launcher/commit/53f8c8a73d7584bb8a833d08ffa58990f1dd01c2), [API26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48763929058/job/149910681432), [API35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48763929058/job/149910681884). Both success. Asset 123985920 bytes, SHA-256 d2ad7680161937f4a02a0f7b755a5555c664426e65769c321e431f69e61bbedf in every trial.

## Raw trials (ms; read calls exclude final EOF check)

| API | Round | Buffer KiB | Copy wall | Copy thread CPU | fsync | Reads |
|---|---:|---:|---:|---:|---:|---:|
| 26 | 1 | 32 | 868 | 800 | 201 | 3784 |
| 26 | 1 | 128 | 899 | 777 | 84 | 946 |
| 26 | 1 | 512 | 899 | 789 | 88 | 237 |
| 26 | 2 | 512 | 806 | 787 | 204 | 237 |
| 26 | 2 | 128 | 789 | 775 | 224 | 946 |
| 26 | 2 | 32 | 893 | 792 | 91 | 3784 |
| 35 | 1 | 32 | 632 | 630 | 49 | 3784 |
| 35 | 1 | 128 | 614 | 610 | 79 | 946 |
| 35 | 1 | 512 | 630 | 626 | 65 | 237 |
| 35 | 2 | 512 | 602 | 602 | 54 | 237 |
| 35 | 2 | 128 | 607 | 607 | 55 | 946 |
| 35 | 2 | 32 | 620 | 618 | 57 | 3784 |

| Buffer KiB | API26 copy wall / CPU median | API35 copy wall / CPU median |
|---|---:|---:|
| 32 | 880.5 / 796 | 626 / 624 |
| 128 | 844 / 776 | 610.5 / 608.5 |
| 512 | 852.5 / 788 | 616 / 614 |

Decision: retain 128 KiB. Lowest observed copy wall and CPU medians on both APIs, less buffer RAM than 512 KiB. Two counter-ordered repetitions only, no cache flush, no statistically significant or physical-device performance claim; fsync varies independently and the choice is not a claim of fastest total durable extraction.

## Startup and lifecycle measurements

| Metric | API26 | API35 |
|---|---:|---:|
| Ready pre-draw median (5) | 223 ms | 327 ms |
| Cold WaitTime median (5) | 270 ms | 516 ms |
| Retained-PID return median (5) | 68 ms | 34 ms |
| Foreground PSS | 22344 KiB | 48753 KiB |
| Background30 PSS | 22222 KiB | 48064 KiB |
| Returned PSS | 22689 KiB | 48212 KiB |
| Initial copy wall / CPU (one sample) | 908 / 801 ms | 1799 / 707 ms |
| Initial fsync | 163 ms | 68 ms |
| Database available | 5/5 | 5/5 |

API26 first TotalTime 81371 ms vs WaitTime 495 ms inconsistent, retained. API35 no valid retained frame samples. Physical energy comparison remains blocked. New dev.114 defaults to skipping only expensive optional trials, not functional or integrity checks. Repeat via Actions → Android device QA → Run workflow → category_io_trials; preserves full verified trials when explicitly requested. Do not equate PSS or thread CPU with physical battery usage.
