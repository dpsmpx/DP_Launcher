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

## Dev.202: controlled repeat protocol (results pending)

[Workflow](../.github/workflows/paired-startup.yml) reuses the successful debug artifacts from the two runs above: A artifact 16673610582, B artifact 16721346504. Metadata pins exact run SHA, artifact ID, digest and successful result; downloaded APK size and B SHA checked, both installed APKs pulled and hashed before each block. Fresh disposable API35 emulator only; refuses pre-existing launcher. A–B–B–A, one excluded priming launch with non-MAIN action to bypass onboarding on empty fixture, then three normal MAIN cold process launches per block (6 per version), 2 s settle before PSS. Each block reinstalls only its own test package; no pm clear, no changes to a physical device. No reboot/cache flush between blocks; ABBA reduces order bias but does not eliminate host noise or installation/page-cache effects. Unique readiness marker with stable PID, raw am timings, independent host wall and PSS, per-block raw files and JSON. Missing/invalid samples fail comparison, inconsistent am timer retained and counted, not used as primary median. No CPU/energy or rendered-frame claim from this startup experiment. Seven host regression tests. Historical artifacts may expire; do not silently substitute other APKs.

## Подтверждённое парное сравнение dev.180/200

Dev.202 a6de839, [paired API35 run 49227396312](https://github.com/dpsmpx/DP_Launcher/actions/runs/49227396312), job 151442973369, artifact 16723741692. SUCCESS, actual marker DP_PAIRED_STARTUP_OBSERVED. Six measured cold launches per APK, same disposable emulator, ABBA.

| Метрика (медиана) | A dev.180 | B dev.200 |
|---|---:|---:|
| ready pre-draw, ms | 893 | 1147 |
| Host am command wall, ms | 2026.733306 | 2007.9699855 |
| PSS after ready + 2s, KiB | 97 198 | 81 671.5 |
| Inconsistent am timer | 0/6 | 0/6 |

Ready +28.44%, host wall -0.93%, PSS -15.97%. These measurements describe this run; ready marker is not frame presentation or user-visible latency. Host wall includes ADB and Android launch behavior, not equivalent to ready time. Fresh install per block, same-host ABBA reduces order bias but not cache/runner variation. Six samples each, no population SLA. Do not equate PSS with battery or heap. Raw artifacts contain per-PID traces; no phase medians were printed by dev.202 paired script. Independent ordinary API35 diagnostics: dev.180 catalog UI queue 187 ms, metadata projection 40 ms; dev.200 213/124 ms; dev.202 224/42 ms (n=5 each, jobs 151055740648, 151421844037, 151442972734). Variation suggests further profiling, not an established causal regression. Dev.203 adds per-phase medians and valid counts for the repeated historical pair, plus new APK startup main-thread timing markers.

## CPU diagnostics confirmed

| Version / API | Foreground idle | Background idle |
|---|---|---|
| dev.201 API35 | 0 ticks / 30.037 s | 0 ticks / 30.036 s |
| dev.201 API26 | 0 ticks / 30.029 s | 1 tick / 30.033 s |
| dev.202 API35 | 0 ticks / 30.039 s | 0 ticks / 30.040 s |
| dev.202 API26 | 0 ticks / 30.036 s | 1 tick / 30.036 s |

Source: exact-SHA Device QA 49225727919 jobs 151437555413/151437555897; 49227396190 jobs 151442972734/151442972967. All windows observed, same PID/starttime. API26 CLK_TCK unavailable, retain ticks, no conversion assumption. API35 observed 0 CPU ms at counter granularity; not zero energy. No active interaction workload in these idle windows; focus not independently verified. System and codec CPU excluded.

## Повторный ABBA и пофазные данные (dev.203)

[Run 49232966927](https://github.com/dpsmpx/DP_Launcher/actions/runs/49232966927), job 151461010675, SUCCESS. Historical A dev.180 / B dev.200 (not dev.203 APK), six samples each. Same emulator within this run; independent runner vs dev.202 run.

| Median | A dev.180 | B dev.200 |
|---|---:|---:|
| ready pre-draw, ms | 494 | 581.5 |
| host am wall, ms | 833.2675795 | 925.069245 |
| PSS, KiB | 80 697.5 | 92 608.5 |
| catalog worker + queue, ms | 337.5 | 325.5 |
| metadata, ms | 186.5 | 218 |
| category lookup, ms | 38.5 | 30 |
| category projection, ms | 135 | 178.5 |
| catalog UI queue, ms | 123.5 | 8 |
| storage/recovery, ms | 30 | 40.5 |
| render construction, ms | 31.5 | 36 |

Each listed phase n=6. No inconsistent am timers. Ready +17.71%; host wall +11.02%; PSS +14.76%, opposite to first ABBA PSS result. Do not claim consistent memory savings. Metadata projection slower in both ordinary and repeated historical runs; UI queue not consistently worse. Phase medians are not additive; causal regression remains unproven. Dev.204 separates fresh label retrieval vs grouping timing and avoids reading Android fallback category when SQLite found a known category. Labels remain live and isolated across profiles/scans/locales. New APK performance not measured yet.

## Dev.204 diagnostics and third historical pair

[Device QA 49234680281](https://github.com/dpsmpx/DP_Launcher/actions/runs/49234680281) SUCCESS, jobs 151466592715 (26), 151466593148 (35). Five startup samples each. Label retrieval median 62 / 111 ms, max 82 / 351 ms. Category grouping median rounds down to 0 ms on both, max 0 / 3 ms. All five projection counts API26 23 apps / 1 Android fallback / 0 label failures; API35 18 / 1 / 0. Installed history observation median 6 ms both; auto-backup schedule 5 / 0 ms; first resume 0 / 1 ms. These are startup-phase measurements, not causal savings vs a previous APK.

Third historical ABBA [49234680434](https://github.com/dpsmpx/DP_Launcher/actions/runs/49234680434), job 151466593239, SUCCESS (A dev.180, B dev.200). Six samples each: ready 623 / 806 ms, host wall 1046.7371625 / 1404.278172 ms, PSS 97176.5 / 90601.5 KiB, metadata 268 / 359.5 ms, projection 187 / 233.5 ms, queue 78 / 82 ms. Ready slower in all three runs; PSS direction varies. No physical-device conclusion.

## Dev.205 next experiments

Paired workflow now compares A dev.200 (run 49220832411, artifact 16721346504) to B dev.204 (run 49234680293, artifact 16727076997, APK SHA 3e63f4d869ba585736c64daca15d4ac58e0e336236fa56aa9d327645d34e08bf, 55975852 bytes). Both artifacts from successful CI, exact digests and installed SHA verified. Same API35 ABBA, no rebuild for pair. Historical reports above remain tied to earlier workflow commits.

Separate installed-catalog experiment: up to 200 actual primary LauncherActivityInfo objects on the disposable emulator; exact same objects/order and labels, serial vs two worker threads, both warmed, 1–2–2–1, wall and sum of participating thread CPU (nullable if unavailable), process PSS snapshots. Equality checked after timing, no label contents logged; bounded workers and timeout, exact four markers required. Warm resources, not a cold-start simulation; parallel production path is NOT enabled. Evaluate actual results and CPU tradeoff before introducing concurrency or cross-scan cache.

## Actual dev.200/204 paired comparison and dev.205 failures

[Run 49238278206](https://github.com/dpsmpx/DP_Launcher/actions/runs/49238278206), job 151478329716, SUCCESS. A=dev.200, B=dev.204, six samples each, same API35 emulator.

| Median | A dev.200 | B dev.204 |
|---|---:|---:|
| Ready pre-draw, ms | 424 | 345.5 |
| Host am wall, ms | 626.5131885 | 560.1090055 |
| PSS, KiB | 94660 | 95944 |
| Catalog metadata, ms | 50.5 | 33.5 |
| Category projection, ms | 36.5 | 25 |
| Catalog UI queue, ms | 217.5 | 205 |
| Startup catalog, ms | 286.5 | 257.5 |

Ready -18.51%, host wall -10.60%, PSS +1.36%, metadata -33.66%. All phases n=6; no inconsistent am timers. B label retrieval 23.5 ms, grouping 0 ms at integer resolution, history 4 ms. Single controlled run, not proof of general causal speedup; no physical-device or battery claim.

Dev.205 Android CI 49238278258 job 151478329929 failed compiling CatalogLabelTrial: Debug.getPss() returns Long, callback expected Int. Device QA 49238278295 jobs 151478330085/151478330590 failed host validation before emulators: stubbed ADB emitted no mandatory label_trial records. No actual parallel label data obtained. Dev.206 fixes callback Long, completes host mock schema, adds six rejection cases and strict same-workload/CPU/PSS validation. Existing checks retained. Wait for real Device QA before production parallelism. Stub numbers are test fixtures, never measured evidence.

## Dev.206 actual label trial and repeated pair

Device QA [49239853519](https://github.com/dpsmpx/DP_Launcher/actions/runs/49239853519), jobs 151483479367 (26) and 151483479687 (35) SUCCESS. Only real logcat DPLauncherCatalogScale rows used, not host mock samples. Two samples per mode, warmed resources.

| API / apps | Serial wall median, us | 2 workers wall median, us | Serial CPU median, us | 2 workers CPU median, us |
|---|---:|---:|---:|---:|
| 26 / 73 | 266.5 | 669.5 | 245.5 | 355.5 |
| 35 / 68 | 3713.5 | 7661 | 2721.5 | 2107.5 |

All exact labels/order, CPU valid. Raw PSS snapshots API26 45878,45886,45886,45894 KiB; API35 97715,97818,97936,98061 KiB in ABBA order. No consistent CPU advantage; wall slower for two workers in both. Small warmed trial, not cold-start evidence. Retain production serial, no persistent label cache. Repeat paired dev.200/204 [49239853538](https://github.com/dpsmpx/DP_Launcher/actions/runs/49239853538), job 151483479714 SUCCESS: ready 617.5/720 ms, host wall 1118.8223985/1322.923523 ms, PSS 90285.5/95515.5 KiB, metadata 131.5/250 ms, projection 91/209 ms (n=6 each). Reverses earlier ready/metadata gain; PSS higher in both candidate comparisons. No proven speedup. Return to modularity/stabilization; future controlled measurements should use more repeats and physical devices before further concurrency changes.
