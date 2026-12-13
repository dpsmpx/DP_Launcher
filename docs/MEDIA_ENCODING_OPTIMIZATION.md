# Оптимизация подготовки кадров для AVC

Продолжение [OPTIMIZATION.md](OPTIMIZATION.md) и [TODO](../TODO.md). Независимый пакет на базе dev.192, чтобы не отменять Device QA PR #16 (backup UI). Номер версии обновить после интеграции; общий TODO/ROADMAP дополнить после объединения веток.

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
- [ ] Verify exact-SHA Android CI and Device QA. Confirm DP_I420_PREP_PASS and compare medians wall/thread CPU; no measured gain claimed yet.
- [ ] Integrate after PR #16 and reconcile version/docs. Continue production media/backup modularity. Physical codec/HDR/quality/performance acceptance remains required before changing default backend.

No changes to output codec, bitrate, dimensions, clip/timestamps, frame count, cancellation, validation, dependencies or permissions. No release.
