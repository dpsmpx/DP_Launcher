# dev.121 emulator benchmark — actual LauncherApps catalog

Commit [a0080bb](https://github.com/dpsmpx/DP_Launcher/commit/a0080bb1599aacd6818bb0bd4be8445866612cc5), versionCode 121.

- [Android CI 48801253696](https://github.com/dpsmpx/DP_Launcher/actions/runs/48801253696): SUCCESS.
- [Device QA 48801253714](https://github.com/dpsmpx/DP_Launcher/actions/runs/48801253714): both API 26 and 35 jobs SUCCESS.

## Actual personal profile

| API | Packages | Launcher activities | Direct query | First scan | Repeat scan | Process PSS |
|---|---:|---:|---:|---:|---:|---:|
| 26 | 23 | 24 | 8.480 ms | 7.585 ms | 10.698 ms | 57,210 KiB |
| 35 | 18 | 19 | 8.613 ms | 5.415 ms | 5.467 ms | 97,935 KiB |

Both scans reported READY and an authoritative personal scope. The test excluded the launcher itself and compared package/component grouping with direct platform enumeration.

These are single descriptive observations from the actual disposable emulator catalog; the direct query preceded the first ProfileCatalog scan, so "first" is not a cold-device launch or cold platform cache. Process PSS includes other instrumentation/process state. No performance threshold or physical-device SLA follows from these numbers. No 50/200/500/2000 installed-app workload was exercised. The dev.120 synthetic folder workload remains a separate measurement.

Source: Device QA job logs, API26 job 150039562235 and API35 job 150039562918; DPLauncherRealCatalog records.
