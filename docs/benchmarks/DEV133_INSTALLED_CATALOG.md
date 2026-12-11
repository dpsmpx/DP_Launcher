# Maximum installed catalog — dev.133

[Commit 5b2ecaf](https://github.com/dpsmpx/DP_Launcher/commit/5b2ecafc1fb0ae14ca2192c1674ccf4e742b0e30), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48865746985), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48865747105): success. Real tagged logcat records only, excluding fake host test output.

## API 26

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48865747105/job/150268437324) — success, exact fixture set and cleanup verified.

```text
run_id=tmpyzsKg0oCba phase=baseline sample=1 fixture_packages=0 personal_packages=23 launchable_activities=24 direct_query_us=1592 scan_us=3595 process_pss_kib=18026 platform_query_us=1453 grouping_us=502 sort_us=162 publish_us=81 other_us=1395
run_id=tmpyzsKg0oCba phase=baseline sample=2 fixture_packages=0 personal_packages=23 launchable_activities=24 direct_query_us=1478 scan_us=1576 process_pss_kib=18144 platform_query_us=1144 grouping_us=215 sort_us=35 publish_us=57 other_us=123
run_id=tmpyzsKg0oCba phase=baseline sample=3 fixture_packages=0 personal_packages=23 launchable_activities=24 direct_query_us=1416 scan_us=1393 process_pss_kib=18411 platform_query_us=930 grouping_us=213 sort_us=35 publish_us=103 other_us=110
run_id=tmpyzsKg0oCba phase=installed sample=1 fixture_packages=2000 personal_packages=2023 launchable_activities=2024 direct_query_us=116447 scan_us=77678 process_pss_kib=28915 platform_query_us=62414 grouping_us=9160 sort_us=2290 publish_us=2895 other_us=916
run_id=tmpyzsKg0oCba phase=installed sample=2 fixture_packages=2000 personal_packages=2023 launchable_activities=2024 direct_query_us=75284 scan_us=73606 process_pss_kib=28963 platform_query_us=68065 grouping_us=1968 sort_us=2403 publish_us=553 other_us=614
run_id=tmpyzsKg0oCba phase=installed sample=3 fixture_packages=2000 personal_packages=2023 launchable_activities=2024 direct_query_us=70905 scan_us=77169 process_pss_kib=30071 platform_query_us=74835 grouping_us=1131 sort_us=717 publish_us=138 other_us=346
run_id=tmpyzsKg0oCba phase=ui fixture_packages=2000 broad_request_us=51940 broad_ready_wait_ms=25 warm_request_us=3290 scroll_request_us=34 narrow_request_us=42663 attached=10 last_bound=true process_pss_kib=48381
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=broad sample=1 request_us=4027 match_us=24 projection_us=5 publish_us=79 ready_wait_ms=29
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=narrow sample=1 request_us=6123 match_us=33 projection_us=7 publish_us=107 ready_wait_ms=10
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=broad sample=2 request_us=3204 match_us=29 projection_us=5 publish_us=217 ready_wait_ms=34
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=narrow sample=2 request_us=4604 match_us=33 projection_us=6 publish_us=118 ready_wait_ms=11
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=broad sample=3 request_us=2730 match_us=47 projection_us=7 publish_us=114 ready_wait_ms=35
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=narrow sample=3 request_us=3137 match_us=26 projection_us=5 publish_us=93 ready_wait_ms=5
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=broad sample=4 request_us=3652 match_us=24 projection_us=5 publish_us=83 ready_wait_ms=33
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=narrow sample=4 request_us=5278 match_us=30 projection_us=5 publish_us=97 ready_wait_ms=14
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=broad sample=5 request_us=2930 match_us=24 projection_us=5 publish_us=94 ready_wait_ms=28
run_id=tmpyzsKg0oCba phase=ui_sample fixture_packages=2000 kind=narrow sample=5 request_us=7144 match_us=34 projection_us=1529 publish_us=296 ready_wait_ms=24
run_id=tmpyzsKg0oCba phase=recovered sample=1 fixture_packages=0 personal_packages=23 launchable_activities=24 direct_query_us=2136 scan_us=2670 process_pss_kib=18041 platform_query_us=1490 grouping_us=377 sort_us=116 publish_us=70 other_us=615
run_id=tmpyzsKg0oCba phase=recovered sample=2 fixture_packages=0 personal_packages=23 launchable_activities=24 direct_query_us=1744 scan_us=1612 process_pss_kib=18163 platform_query_us=1100 grouping_us=288 sort_us=39 publish_us=62 other_us=122
run_id=tmpyzsKg0oCba phase=recovered sample=3 fixture_packages=0 personal_packages=23 launchable_activities=24 direct_query_us=1371 scan_us=1391 process_pss_kib=18429 platform_query_us=930 grouping_us=243 sort_us=38 publish_us=62 other_us=116
fixture_packages=2000 install_wall_seconds=1944
```

## API 35

[Job log](https://github.com/dpsmpx/DP_Launcher/actions/runs/48865747105/job/150268437780) — success, exact fixture set and cleanup verified.

```text
run_id=tmpblkULIqYUF phase=baseline sample=1 fixture_packages=0 personal_packages=18 launchable_activities=19 direct_query_us=10465 scan_us=9863 process_pss_kib=52582 platform_query_us=8012 grouping_us=166 sort_us=420 publish_us=86 other_us=1178
run_id=tmpblkULIqYUF phase=baseline sample=2 fixture_packages=0 personal_packages=18 launchable_activities=19 direct_query_us=6822 scan_us=7259 process_pss_kib=52742 platform_query_us=6961 grouping_us=152 sort_us=26 publish_us=32 other_us=86
run_id=tmpblkULIqYUF phase=baseline sample=3 fixture_packages=0 personal_packages=18 launchable_activities=19 direct_query_us=5661 scan_us=6824 process_pss_kib=52906 platform_query_us=6545 grouping_us=153 sort_us=26 publish_us=29 other_us=69
run_id=tmpblkULIqYUF phase=installed sample=1 fixture_packages=2000 personal_packages=2018 launchable_activities=2019 direct_query_us=268094 scan_us=275708 process_pss_kib=74179 platform_query_us=260180 grouping_us=11494 sort_us=1220 publish_us=1512 other_us=1301
run_id=tmpblkULIqYUF phase=installed sample=2 fixture_packages=2000 personal_packages=2018 launchable_activities=2019 direct_query_us=273229 scan_us=218280 process_pss_kib=87607 platform_query_us=209152 grouping_us=8112 sort_us=747 publish_us=170 other_us=97
run_id=tmpblkULIqYUF phase=installed sample=3 fixture_packages=2000 personal_packages=2018 launchable_activities=2019 direct_query_us=228161 scan_us=314314 process_pss_kib=105163 platform_query_us=308700 grouping_us=5131 sort_us=231 publish_us=157 other_us=93
run_id=tmpblkULIqYUF phase=ui fixture_packages=2000 broad_request_us=84350 broad_ready_wait_ms=51 warm_request_us=26344 scroll_request_us=83 narrow_request_us=212750 attached=11 last_bound=true process_pss_kib=187450
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=broad sample=1 request_us=2647 match_us=42 projection_us=5 publish_us=65 ready_wait_ms=148
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=narrow sample=1 request_us=24794 match_us=61 projection_us=7 publish_us=92 ready_wait_ms=63
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=broad sample=2 request_us=10701 match_us=56 projection_us=5 publish_us=93 ready_wait_ms=220
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=narrow sample=2 request_us=29760 match_us=59 projection_us=6 publish_us=73 ready_wait_ms=26
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=broad sample=3 request_us=3388 match_us=48 projection_us=4 publish_us=65 ready_wait_ms=56
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=narrow sample=3 request_us=2480 match_us=62 projection_us=6 publish_us=111 ready_wait_ms=20
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=broad sample=4 request_us=2302 match_us=41 projection_us=4 publish_us=55 ready_wait_ms=53
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=narrow sample=4 request_us=3728 match_us=49 projection_us=7 publish_us=58 ready_wait_ms=3
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=broad sample=5 request_us=2657 match_us=49 projection_us=5 publish_us=66 ready_wait_ms=69
run_id=tmpblkULIqYUF phase=ui_sample fixture_packages=2000 kind=narrow sample=5 request_us=11619 match_us=63 projection_us=5 publish_us=264 ready_wait_ms=6
run_id=tmpblkULIqYUF phase=recovered sample=1 fixture_packages=0 personal_packages=18 launchable_activities=19 direct_query_us=11608 scan_us=9544 process_pss_kib=53175 platform_query_us=6699 grouping_us=180 sort_us=477 publish_us=905 other_us=1281
run_id=tmpblkULIqYUF phase=recovered sample=2 fixture_packages=0 personal_packages=18 launchable_activities=19 direct_query_us=11488 scan_us=9879 process_pss_kib=53597 platform_query_us=9582 grouping_us=163 sort_us=27 publish_us=42 other_us=63
run_id=tmpblkULIqYUF phase=recovered sample=3 fixture_packages=0 personal_packages=18 launchable_activities=19 direct_query_us=9918 scan_us=9427 process_pss_kib=53857 platform_query_us=9102 grouping_us=204 sort_us=26 publish_us=34 other_us=59
fixture_packages=2000 install_wall_seconds=2341
```

## Interpretation

Median scan/platform query: API26 77169/68065 µs; API35 275708/260180 µs. Platform query dominates; grouping, sort and publication are comparatively small. Repeated UI query medians broad/narrow: API26 3204/5278 µs; API35 2657/11619 µs. Single first/narrow requests can be much slower. Five repeated query samples and three scan samples are descriptive, not population percentiles. PSS is the instrumented process, not isolated production HOME or energy. Minimal APKs are real packages but not representative of third-party complexity. Different CI runner load prevents speedup claims across revisions. No physical-device battery evidence.
