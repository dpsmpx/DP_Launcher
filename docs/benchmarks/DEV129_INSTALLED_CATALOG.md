# Installed catalog baseline — dev.129

[Commit 7e9b884](https://github.com/dpsmpx/DP_Launcher/commit/7e9b88436f69374955c9177eb7721a37b8a5395d), [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/48849213222), [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/48849213168): all success. Source jobs [API26](https://github.com/dpsmpx/DP_Launcher/actions/runs/48849213168/job/150209799241), [API35](https://github.com/dpsmpx/DP_Launcher/actions/runs/48849213168/job/150209799632). Only real logcat records with run IDs; fake host-test records excluded.

| API | Phase | Sample | Packages | Activities | Direct µs | Scan µs | PSS KiB |
|---|---|---:|---:|---:|---:|---:|---:|
|26|baseline|1|23|24|7208|11028|17423|
|26|baseline|2|23|24|6832|7878|17496|
|26|baseline|3|23|24|7241|7495|17779|
|26|installed|1|73|74|23677|25246|18046|
|26|installed|2|73|74|20665|20785|18420|
|26|installed|3|73|74|19112|18683|18815|
|26|recovered|1|23|24|7814|8998|17603|
|26|recovered|2|23|24|7031|7718|17857|
|26|recovered|3|23|24|7311|7370|17994|
|35|baseline|1|18|19|13258|19000|51459|
|35|baseline|2|18|19|11681|11239|51739|
|35|baseline|3|18|19|25243|12123|51947|
|35|installed|1|68|69|12504|16337|53710|
|35|installed|2|68|69|12120|14802|54542|
|35|installed|3|68|69|10852|16555|55126|
|35|recovered|1|18|19|9869|18888|48949|
|35|recovered|2|18|19|9162|9562|49121|
|35|recovered|3|18|19|11252|16996|49354|

Build/sign/install wall seconds: API26 32; API35 49. Both exact fixture sets and cleanup verified. Three descriptive samples per phase; separate instrumentation processes; not isolated memory allocation, production HOME PSS, battery or physical-device SLA. Minimal code-free APKs are installed packages but not diverse third-party apps. No measurements for 200/500/2000 yet.
