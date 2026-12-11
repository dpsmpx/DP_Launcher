# Installed catalog baseline — dev.128

Source: [a479247](https://github.com/dpsmpx/DP_Launcher/commit/a4792471741b10c02091194ef1fb0b5e85a92095), [Device QA 48845954595](https://github.com/dpsmpx/DP_Launcher/actions/runs/48845954595), jobs [API26](https://github.com/dpsmpx/DP_Launcher/actions/runs/48845954595/job/150198269834) and [API35](https://github.com/dpsmpx/DP_Launcher/actions/runs/48845954595/job/150198269097). Android CI passed; device workflow failed overall. Only real instrumentation logcat records with `I DPLauncherCatalogScale` are transcribed; the separate fake SDK/adb host regression output is excluded.

## API26 — success

50 distinct minimal installed packages, one activity each. Exact package set and production scan parity verified; all removed. Generation, signing and installation wall time: 33 seconds (host SECONDS).

| Phase | Sample | Packages | Activities | Direct query µs | ProfileCatalog scan µs | Process PSS KiB |
|---|---:|---:|---:|---:|---:|---:|
| baseline | 1 | 23 | 24 | 7768 | 9168 | 18226 |
| baseline | 2 | 23 | 24 | 8395 | 8073 | 17706 |
| baseline | 3 | 23 | 24 | 7453 | 7870 | 17999 |
| installed | 1 | 73 | 74 | 24889 | 25576 | 18182 |
| installed | 2 | 73 | 74 | 21721 | 22703 | 18561 |
| installed | 3 | 73 | 74 | 30184 | 22400 | 18971 |
| recovered | 1 | 23 | 24 | 8374 | 9756 | 17564 |
| recovered | 2 | 23 | 24 | 7828 | 9470 | 17678 |
| recovered | 3 | 23 | 24 | 8713 | 8809 | 17983 |

## API35 — partial, failed

| Phase | Sample | Packages | Activities | Direct query µs | ProfileCatalog scan µs | Process PSS KiB |
|---|---:|---:|---:|---:|---:|---:|
| baseline | 1 | 18 | 19 | 10848 | 12029 | 52700 |
| baseline | 2 | 18 | 19 | 10746 | 9819 | 52912 |
| baseline | 3 | 18 | 19 | 7894 | 6787 | 53088 |

First incremental install printed `Success` then `Install command complete in 94 ms`. The tail-based assertion failed; installed and recovered phase results are unavailable. Do not count this as an API35 50-APK pass.

## Interpretation

Three descriptive samples per phase, not population percentiles. PSS is the instrumented app process, not isolated HOME or total system memory. Phases use separate instrumentation processes; not an incremental memory allocation estimate. Minimal code-free APKs are real packages but do not represent the workload of diverse third-party apps or physical HyperOS. Dev.129 changes the installation mode, so host wall times across revisions are not directly comparable. 200/500/2000 measurements remain unverified. No battery or UI frame claim.
