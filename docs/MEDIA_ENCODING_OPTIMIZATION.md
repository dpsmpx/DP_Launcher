# Оптимизация подготовки кадров для AVC

Продолжение [OPTIMIZATION.md](OPTIMIZATION.md) и [TODO](../TODO.md). PR #16 и #17 интегрированы; версия dev.193, общий TODO и карта модулей обновлены.

## Подтверждённый dev.192

Commit 6160c82. [Android CI 49141210015](https://github.com/dpsmpx/DP_Launcher/actions/runs/49141210015), [Device QA 49141210039](https://github.com/dpsmpx/DP_Launcher/actions/runs/49141210039) SUCCESS. Actual DPMediaQA API26 job 151166327050, API35 job 151166326657. Exact 921600 pixels, three timed passes on both.

| Mode | API26 median wall / thread CPU ms | API35 median wall / thread CPU ms |
|---|---:|---:|
| Reference | 159.395 / 158 | 188.163 / 187 |
| Direct | 171.843 / 169 | 191.604 / 191 |
| Bulk | 150.981 / 150 | 148.183 / 147 |

Bulk vs reference wall reduction 5.3%/21.2%, median thread CPU reduction 5.1%/21.4%. Same-process synthetic comparison, not full video throughput or physical energy. Keep bulk. Actual primary Media3 trim errors both APIs (~25.026/25.034 s). Platform retry 113.980/150.962 ms, fit 129.144/90.002 ms, 64x64 minute 2263.123/1419.468 ms; minute verified 600 frames, duration 60000000 us both. Different hosted runs not controlled export acceleration. Media3 retained for wider codec/profile support.

## Новый пакет: RGB → I420 and encoder input

- [x] Extract exact BT.601 limited-range conversion to SdrI420; read each 2x2 source block once and write luma plus averaged chroma, same integer arithmetic and alpha ignored.
- [x] Retain ShortVideoPolicy.rgbToI420 API and existing size/frame budget.
- [x] Extract I420InputWriter; validate all three flexible planes before writes, preserve original positions and padding, support shared interleaved chroma via strided writes.
- [x] Bulk contiguous plane rows, unchanged packed planar transfer, 4096-byte reusable semiplanar scratch per export; no full-frame second buffer in production.
- [x] Six JVM regressions: seeded full-frame/edge dimensions, exact alpha semantics, planar and semiplanar chunk order, overlapping chroma and padding, preflight failure, packed capacity and read-only rejection.
- [x] Same-process Android 720p preparation comparison: former two-pass integer conversion vs fused; former per-byte UV packing vs bounded bulk; three alternating passes, exact bytes each pass, DPMediaQA report. Existing real exports continue as mandatory QA.
- [x] PR #17 exact-SHA Android CI and Device QA SUCCESS; DP_I420_PREP_PASS both APIs, metrics below.
- [x] Integrated after PR #16. Version/docs reconciled in dev.193. Physical codec/HDR/quality/performance acceptance remains required before changing default backend.

No changes to output codec, bitrate, dimensions, clip/timestamps, frame count, cancellation, validation, dependencies or permissions. No release.

## PR #17 — confirmed measurement and decision

Head d1e0640, [Android CI 49143606906](https://github.com/dpsmpx/DP_Launcher/actions/runs/49143606906) and [Device QA 49143606882](https://github.com/dpsmpx/DP_Launcher/actions/runs/49143606882) SUCCESS. Actual DPMediaQA API26 job 151173990480, API35 job 151173990150: DP_I420_PREP_PASS, 921600 pixels, three passes exact bytes. PR #16 head 114b79b CI 49142514035 / QA 49142514040 SUCCESS. Merges 8e4f1f2 and 98bcc02.

| Mode | API26 median wall / thread CPU ms | API35 median wall / thread CPU ms |
|---|---:|---:|
| Reference RGB→I420 | 6.014 / 6 | 9.888 / 10 |
| Fused RGB→I420 | 6.589 / 7 | 12.407 / 13 |
| Direct UV packing | 2.579 / 2 | 7.621 / 8 |
| Bulk UV packing | .530 / 1 | .997 / 1 |

Bulk packing ~4.87x/7.64x faster by median wall. Fused conversion slower by 9.6%/25.5%; restore original two-pass arithmetic in SdrI420, retain losing comparator only in androidTest. No production runtime switch or duplicate conversion implementation. Actual platform minute 2471.496/1830.036 ms, 600 frames, 60000000 us both; Media3 trim error both (~25.03 s), not a successful speed comparison. No full-size physical throughput/battery claim.

## dev.193 — combined verification and module split

Keep original RGB conversion, existing I420InputWriter and bounds. Benchmark reference/production/fused_experiment plus direct/bulk packing, exact equality for every pass. Extract ShortVideoSource bounded SDR timeline and AvcBufferEncoder capability selection/format/input handoff; same software preference, AVC profile, bitrate, color format, timestamp selection, muxer and codec lifecycle. Reject invalid clip/fps and interrupted scan before extractor setup. Three Android tests: real B-frame fixture timeline/trim/source equality, malformed input/budget rejection, actual available encoder format. Existing export tests retained. New combined exact-SHA CI pending; no dependency or default exporter change.

## dev.193 — combined exact-SHA verification

06412d5 CI 49147610154 / QA 49147610063 SUCCESS, API26 job 151186869062, API35 job 151186869309; DP_I420_PREP_PASS and DP_SDR_SAMPLE_PASS both. Median wall/thread CPU ms: reference RGB 10.462/10 and 10.981/11; production 11.313/10 and 11.474/11; fused experiment 10.111/10 and 12.136/12; direct UV 3.576/4 and 8.178/8; bulk UV .580/1 and .554/0 (CPU clock granularity). Bulk speedup 6.17x/14.77x; fused ranking not consistent across hosted runs, retain two-pass. SDR bulk 194.093/185.500 ms vs reference 200.455/240.201 ms. Verified trim/fit/minute: minute 3029.417/1848.828 ms, 600 frames/60000000 us both; Media3 trim errors both. No physical parity, no backend removal. Defer more color microbench changes until a material need is measured; proceed with modularity.
