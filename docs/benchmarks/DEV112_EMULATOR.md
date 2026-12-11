# dev.112 emulator baseline — 2026-12-11

Actual logs: [Device QA 48761207510](https://github.com/dpsmpx/DP_Launcher/actions/runs/48761207510), [commit 1f40756](https://github.com/dpsmpx/DP_Launcher/commit/1f4075633e9d9a44e8addc7bab438022e89ffdb1). [API26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48761207510/job/149901311104), [API35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48761207510/job/149901311886), both success.

| Metric | API26 | API35 |
|---|---:|---:|
| Cold TotalTime median (5) | 229 ms | 841 ms |
| Cold WaitTime median | 242 ms | 864 ms |
| Ready pre-draw median (5) | 126 ms | 552 ms |
| Retained-PID return median (5) | 74 ms | 52 ms |
| Database available | 5/5 | 5/5 |
| Extract/repair open and validate (1 sample) | 804 ms | 2012 ms |
| Stream/decompress/hash/write | 683 ms | 1919 ms |
| fsync | 112 ms | 67 ms |
| Candidate validation/close | 1 ms | 9 ms |
| Publish/reopen/validate | 1 ms | 1 ms |
| Already extracted open/validate median (4) | 7 ms | 9 ms |
| Already extracted batch lookup median (4) | 3.5 ms | 7 ms |
| Foreground PSS | 22395 KiB | 53382 KiB |
| Background30 PSS | 22224 KiB | 52658 KiB |
| Returned PSS | 22646 KiB | 52858 KiB |

[Android CI build job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48761207540/job/149901311413): 3,456,994 classified packages, 4,991 fine classes, database 123,985,920 bytes, DEFLATE entry 50,160,193 bytes, APK 55,769,592 bytes. This is the build job's APK, not necessarily byte-identical to independently built QA APKs.

API26 first TotalTime 83813 ms vs WaitTime 474 ms remains inconsistent; retained. API35 no valid retained frame samples. Stream/decompress/hash/write is the dominant measured first-extraction phase, not SQLite validation. Single initial extraction per API is not a controlled comparison. No demonstrated acceleration across versions or physical energy claim. dev.113 adds copy CPU/read counts and two counter-ordered buffer trial rounds; production buffer stays 128 KiB until evidence supports change. Physical acceptance remains open.
