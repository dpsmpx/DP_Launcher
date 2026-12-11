# Installed catalog and phase profiling — dev.131

[Commit 3bfe274](https://github.com/dpsmpx/DP_Launcher/commit/3bfe2745ad67d6ddbea5a763ddb8986e160f83f7), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48855788406) success, [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48855788474) failure overall. [API26 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48855788474/job/150233068933) success; [API35 job](https://github.com/dpsmpx/DP_Launcher/actions/runs/48855788474/job/150233068312) failure before installed scale at syntheticFolderGridScaleMatrixRemainsVirtualized, last item 50. Only real logcat records with run ID transcribed.

## API26 — 500 additional APKs

| Phase | Sample | Packages | Activities | Direct µs | Scan µs | PSS KiB |
|---|---:|---:|---:|---:|---:|---:|
|baseline|1|23|24|9161|14743|17965|
|baseline|2|23|24|12755|15681|18100|
|baseline|3|23|24|15942|16313|18632|
|installed|1|523|524|219571|161498|20797|
|installed|2|523|524|267632|178099|23314|
|installed|3|523|524|152679|145035|24081|
|recovered|1|23|24|11516|11016|17877|
|recovered|2|23|24|8742|9255|18055|
|recovered|3|23|24|9018|7994|18362|

Build/sign/install wall seconds: 581. Exact installed set and cleanup verified.

Initial UI: broad request 38334 µs, ready wait 42 ms, warm request 9749 µs, scroll request 109 µs, narrow request 32855 µs, attached 10, last bound true, instrumented PSS 41845 KiB.

| Kind | Sample | Request µs | Match µs | Projection µs | Publish µs | Ready wait ms |
|---|---:|---:|---:|---:|---:|---:|
|broad|1|6774|80|26|162|43|
|narrow|1|5163|83|26|378|16|
|broad|2|3271|44|20|110|40|
|narrow|2|3801|43|18|111|12|
|broad|3|3985|57|26|156|38|
|narrow|3|7220|67|28|312|25|
|broad|4|4930|60|21|210|30|
|narrow|4|8748|44|20|1411|20|
|broad|5|5157|44|19|114|35|
|narrow|5|5625|103|33|179|19|

Five repeated settled queries per kind, likely cache hits, not cold-index performance or population percentiles. Medians broad/narrow request 4930/5625 µs, match 57/67 µs. Platform enumeration and scan are different calls, so one can be slower than the other. Different CI runner load prevents direct speed comparisons with dev.130. No API35 installed-scale results. No physical-device, presentation-latency, or battery claim.
