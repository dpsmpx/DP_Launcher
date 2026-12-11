# dev.118 partial emulator evidence

[Device QA 48784183909](https://github.com/dpsmpx/DP_Launcher/actions/runs/48784183909), [commit 6ade825](https://github.com/dpsmpx/DP_Launcher/commit/6ade825291f3a6091aa0045f4dd567e046da1a26). API26 success, API35 failure at cache-refresh final-row assertion. No completed API35 benchmark.

API26: broad cold 39.003 ms, warm 7.037 ms, cache refresh 9.150 ms, paced query p95 8.450 ms, max 27.352 ms, folder open 14.224 ms. All seven frame phases observed. Broad cold frame median 22.82 ms (4), warm 72.65 ms (2), paced query 8.40 ms (79), cache refresh 25.06 ms (1). API35 last visible row 1999, count 2000 before refresh; subsequent assertion failed. No confirmed acceleration or physical measurements. Fix and rerun required.
