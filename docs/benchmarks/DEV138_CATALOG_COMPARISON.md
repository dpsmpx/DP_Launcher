# Paired live catalog comparison — dev.138

[Commit 659277f](https://github.com/dpsmpx/DP_Launcher/commit/659277f12d0775914282805124fd7e02b2bcf1d8), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48889608034), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48889608272): success. Real tagged logcat, not host stub.

| API | Mode | Phase | Callbacks | Merged | Scans | Published | Discarded | Elapsed ms |
|---|---|---|---:|---:|---:|---:|---:|---:|
|26|immediate|disable|8|0|8|8|0|2487|
|26|immediate|restore|8|0|8|8|0|2395|
|26|batched|disable|8|3|5|2|3|2255|
|26|batched|restore|8|3|5|2|3|2276|
|35|batched|disable|8|7|1|1|0|1186|
|35|batched|restore|8|6|2|2|0|866|
|35|immediate|disable|8|0|6|3|3|553|
|35|immediate|restore|8|0|7|4|3|410|

## API 26

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48889608272/job/150352431152)

```text
12-11 22:43:34.918  5196  5213 I DPLauncherCatalogScale: run_id=tmpQFpDV2FM2I phase=event_burst fixture_packages=50 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=8 published=8 discarded=0 elapsed_ms=2487
12-11 22:43:37.317  5196  5213 I DPLauncherCatalogScale: run_id=tmpQFpDV2FM2I phase=event_burst fixture_packages=50 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=8 published=8 discarded=0 elapsed_ms=2395
12-11 22:43:39.575  5196  5213 I DPLauncherCatalogScale: run_id=tmpQFpDV2FM2I phase=event_burst fixture_packages=50 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=3 scans=5 published=2 discarded=3 elapsed_ms=2255
12-11 22:43:41.851  5196  5213 I DPLauncherCatalogScale: run_id=tmpQFpDV2FM2I phase=event_burst fixture_packages=50 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=3 scans=5 published=2 discarded=3 elapsed_ms=2276
```

## API 35

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48889608272/job/150352430563)

```text
12-11 22:42:22.237  4314  4328 I DPLauncherCatalogScale: run_id=tmpllbuzAZqSi phase=event_burst fixture_packages=50 mode=batched kind=disable changed_packages=8 callbacks=8 eligible=8 merged=7 scans=1 published=1 discarded=0 elapsed_ms=1186
12-11 22:42:23.102  4314  4328 I DPLauncherCatalogScale: run_id=tmpllbuzAZqSi phase=event_burst fixture_packages=50 mode=batched kind=restore changed_packages=8 callbacks=8 eligible=8 merged=6 scans=2 published=2 discarded=0 elapsed_ms=866
12-11 22:42:23.656  4314  4328 I DPLauncherCatalogScale: run_id=tmpllbuzAZqSi phase=event_burst fixture_packages=50 mode=immediate kind=disable changed_packages=8 callbacks=8 eligible=8 merged=0 scans=6 published=3 discarded=3 elapsed_ms=553
12-11 22:42:24.066  4314  4328 I DPLauncherCatalogScale: run_id=tmpllbuzAZqSi phase=event_burst fixture_packages=50 mode=immediate kind=restore changed_packages=8 callbacks=8 eligible=8 merged=0 scans=7 published=4 discarded=3 elapsed_ms=410
```

Each phase verified eight target callbacks, exact open query and settled catalog; 50 APKs removed afterwards. Immediate reference preserves existing in-flight coalescing. Observed scan reductions 37.5% API26, 76.9% API35; total elapsed 4882 vs 4531 ms API26, 963 vs 2052 ms API35. One pair per API, different runner timing and order, no population or battery inference. Retain bounded 240/500 ms window; six discarded batched scans on API26 motivate earlier metadata cancellation. No CPU/energy claim.
