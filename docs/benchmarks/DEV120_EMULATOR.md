# dev.120 emulator benchmark — synthetic folder-grid scale

Commit: [d53b9af](https://github.com/dpsmpx/DP_Launcher/commit/d53b9af531be5d536157efd19d6e106ccd272ed5), versionCode 120.

- [Android CI 48796862917](https://github.com/dpsmpx/DP_Launcher/actions/runs/48796862917): SUCCESS.
- [Device QA 48796863113](https://github.com/dpsmpx/DP_Launcher/actions/runs/48796863113): SUCCESS on API 26 and API 35. Instrumentation and post-run report steps completed.

## Synthetic folder-grid matrix

All fixtures are synthetic WEB links. Four folders (50 + 200 + 500 + 2,000 = 2,750 entries) coexist in the same disposable workspace. Adapter counts include the launcher's additional empty grid slots; attached counts are attached child views, not a count of real entries alone.

| API | Items | Adapter count | Attached views | Open request | Scroll request | Process PSS snapshot |
|---|---:|---:|---:|---:|---:|---:|
| 26 | 50 | 60 | 36 | 3.111 ms | 0.133 ms | 55,012 KiB |
| 26 | 200 | 210 | 72 | 3.848 ms | 0.161 ms | 55,461 KiB |
| 26 | 500 | 510 | 72 | 9.445 ms | 0.200 ms | 56,078 KiB |
| 26 | 2,000 | 2,010 | 72 | 10.747 ms | 0.181 ms | 56,822 KiB |
| 35 | 50 | 56 | 28 | 3.443 ms | 0.019 ms | 96,945 KiB |
| 35 | 200 | 204 | 48 | 1.251 ms | 0.037 ms | 97,705 KiB |
| 35 | 500 | 504 | 48 | 2.184 ms | 0.054 ms | 98,865 KiB |
| 35 | 2,000 | 2,004 | 48 | 3.944 ms | 0.046 ms | 100,137 KiB |

All four sizes reached the final real item, with bounded attached child views. The process PSS snapshots are process-wide and cumulative: all 2,750 entries were loaded together, and each snapshot was sampled after opening the corresponding folder. They are not isolated per-folder memory costs and must not be interpreted as per-size allocation deltas.

Open and scroll timings are synchronous main-thread requests. They do not measure layout completion, frame presentation, or perceived interaction latency.

## Window FrameMetrics for each synthetic folder phase

TOTAL_DURATION samples are a separate observer workload, not per-action presentation latency. Sample counts are small and descriptive only.

| API | Folder size | n | Median | p95 (nearest rank) | Max |
|---|---:|---:|---:|---:|---:|
| 26 | 50 | 3 | 13.66 ms | 20.93 ms | 20.93 ms |
| 26 | 200 | 2 | 11.52 ms | 13.13 ms | 13.13 ms |
| 26 | 500 | 2 | 17.75 ms | 24.18 ms | 24.18 ms |
| 26 | 2,000 | 1 | 23.29 ms | 23.29 ms | 23.29 ms |
| 35 | 50 | 2 | 11.65 ms | 16.81 ms | 16.81 ms |
| 35 | 200 | 1 | 16.78 ms | 16.78 ms | 16.78 ms |
| 35 | 500 | 1 | 16.76 ms | 16.76 ms | 16.76 ms |
| 35 | 2,000 | 1 | 16.82 ms | 16.82 ms | 16.82 ms |

All reported scale-phase records had zero dropped, invalid, and overflow samples. Several phases have only one or two samples; p95 is therefore not a stable latency estimate.

## Existing 2,000-entry search workload

| API | Query p95 | Query max | Broad query | Folder open request | List attached | Grid attached | PSS |
|---|---:|---:|---:|---:|---:|---:|---:|
| 26 | 11.365 ms | 85.266 ms | 44.178 ms | 15.949 ms | 7 | 78 | 42,074 KiB |
| 35 | 9.777 ms | 19.742 ms | 80.640 ms | 9.677 ms | 11 | 48 | 84,164 KiB |

The 40 paced query calls were dispatched separately with settle time outside the synchronous call. The recorded query p95/max describe those request timings, not presentation latency.

## Limits

This is disposable emulator evidence only. It does not represent real installed APK catalogs, OEM/HyperOS behavior, physical-device memory, battery, or jank acceptance. Physical 50/200/500/2,000 installed-app validation, natural Doze, SAF/restore, and OEM checks remain open.
