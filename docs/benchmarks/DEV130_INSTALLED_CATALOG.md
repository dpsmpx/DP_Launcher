# Installed catalog and search UI — dev.130

[Commit 336ef95](https://github.com/dpsmpx/DP_Launcher/commit/336ef9565105ec97c55587471307812e80b535c0), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48852622311), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48852622191): success. Source jobs [API26](https://github.com/dpsmpx/DP_Launcher/actions/runs/48852622191/job/150221860921), [API35](https://github.com/dpsmpx/DP_Launcher/actions/runs/48852622191/job/150221860301). Only real logcat records with run IDs; fake host-test output excluded.

| API | Phase | Sample | Packages | Activities | Direct µs | Scan µs | PSS KiB |
|---|---|---:|---:|---:|---:|---:|---:|
|26|baseline|1|23|24|1205|2111|18586|
|26|baseline|2|23|24|1340|1320|19011|
|26|baseline|3|23|24|1279|1182|18322|
|26|installed|1|223|224|9675|12955|18924|
|26|installed|2|223|224|12462|14538|19779|
|26|installed|3|223|224|9670|12869|20166|
|26|recovered|1|23|24|1580|2707|17837|
|26|recovered|2|23|24|1292|1710|17951|
|26|recovered|3|23|24|1088|1427|18222|
|35|baseline|1|18|19|6143|10516|52198|
|35|baseline|2|18|19|9432|8559|52446|
|35|baseline|3|18|19|9002|9871|52662|
|35|installed|1|218|219|22690|28504|55410|
|35|installed|2|218|219|18355|14917|57498|
|35|installed|3|218|219|13851|22846|58598|
|35|recovered|1|18|19|10624|16731|52131|
|35|recovered|2|18|19|9897|15027|52535|
|35|recovered|3|18|19|18398|14577|52695|

| UI measure | API26 | API35 |
|---|---:|---:|
| Broad request µs | 16848 | 8601 |
| Broad ready wait ms | 40 | 42 |
| Warm request µs | 3211 | 67799 |
| Scroll request µs | 90 | 129 |
| Narrow request µs | 12070 | 53458 |
| Attached rows | 10 | 11 |
| Last bound | true | true |
| Instrumented process PSS KiB | 45371 | 154661 |
| Build/sign/install wall seconds | 145 | 149 |

Exact 200 fixture IDs, last binding and cleanup passed on both APIs. The UI record is one observation per API. Request timing is synchronous setText or scroll, not presentation. PSS is whole instrumented process, not isolated launcher or incremental memory. Different runners/processes confound comparisons across revisions. No performance regression conclusion from a single warm or narrow sample. Dev.131 adds repeated phase diagnostics; 500/2000, physical OEM and battery remain unverified.
