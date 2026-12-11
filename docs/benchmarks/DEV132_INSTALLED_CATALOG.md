# Installed catalog — dev.132
[Commit 05cf0c5](https://github.com/dpsmpx/DP_Launcher/commit/05cf0c5eb41178f2ff975baac3920ab464392a48), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48860947809), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48860947799): success. Real logcat records from [API26](https://github.com/dpsmpx/DP_Launcher/actions/runs/48860947799/job/150251374019) and [API35](https://github.com/dpsmpx/DP_Launcher/actions/runs/48860947799/job/150251374711); fake host output excluded.

| API | Phase | Sample | Packages | Activities | Direct µs | Scan µs | PSS KiB |
|---|---|---:|---:|---:|---:|---:|---:|
|26|baseline|1|23|24|7504|8836|18607|
|26|baseline|2|23|24|6725|7328|17951|
|26|baseline|3|23|24|7160|7568|18262|
|26|installed|1|523|524|306194|135676|20619|
|26|installed|2|523|524|279794|207004|26352|
|26|installed|3|523|524|115709|113836|23990|
|26|recovered|1|23|24|7890|8936|17825|
|26|recovered|2|23|24|6934|7618|17939|
|26|recovered|3|23|24|5996|6376|18476|
|35|baseline|1|18|19|11550|14960|53255|
|35|baseline|2|18|19|7331|10560|53579|
|35|baseline|3|18|19|9355|8247|53879|
|35|installed|1|518|519|49308|55133|59242|
|35|installed|2|518|519|56893|54561|64861|
|35|installed|3|518|519|56526|36813|66401|
|35|recovered|1|18|19|10557|17644|52587|
|35|recovered|2|18|19|9667|5705|52831|
|35|recovered|3|18|19|12302|11725|53115|

| Initial UI | API26 | API35 |
|---|---:|---:|
| Broad request µs |26924|95886|
| Ready wait ms |23|48|
| Warm request µs |3006|6487|
| Scroll request µs |91|86|
| Narrow request µs |20430|53648|
| Attached rows |10|11|
| Last bound |true|true|
| PSS KiB |42601|170221|
| Build/sign/install seconds |377|520|

| API | Kind | Sample | Request µs | Match µs | Projection µs | Publish µs | Ready wait ms |
|---|---|---:|---:|---:|---:|---:|---:|
|26|broad|1|4954|45|20|121|37|
|26|narrow|1|7030|64|24|1048|5|
|26|broad|2|4179|47|18|114|19|
|26|narrow|2|5280|47|20|121|9|
|26|broad|3|8842|104|26|775|42|
|26|narrow|3|3345|54|23|154|16|
|26|broad|4|2402|43|18|102|28|
|26|narrow|4|4485|66|917|167|15|
|26|broad|5|3914|38|16|91|27|
|26|narrow|5|3805|44|16|125|17|
|35|broad|1|6519|2394|8|52|98|
|35|narrow|1|7960|36|5|46|64|
|35|broad|2|5790|62|22|87|38|
|35|narrow|2|10065|32|4|44|34|
|35|broad|3|1689|40|6|50|79|
|35|narrow|3|4409|48|7|48|23|
|35|broad|4|4328|31|4|36|22|
|35|narrow|4|1296|43|6|35|20|
|35|broad|5|905|27|4|31|23|
|35|narrow|5|1160|42|5|39|23|

All 500 fixture IDs, last search row and cleanup confirmed. Synthetic 50/200/500/2000 grids passed on both APIs, one selection request each. Request samples are descriptive, mainly repeated/cache-hit workload. Independent direct and scan calls cannot be subtracted to infer grouping cost. PSS is whole instrumented process. No physical or battery claim; 2000 installed APKs not yet measured.
