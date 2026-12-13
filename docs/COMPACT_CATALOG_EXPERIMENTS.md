# Компактный каталог: измерения и следующий эксперимент

Продолжение [аудита оптимизации](OPTIMIZATION.md) и [TODO](../TODO.md). Рабочий SQLite не заменён. PR #14 и #15 интегрированы; версия приложения dev.188. Общий TODO обновлён.

## dev.186 — подтверждённые результаты

Commit `b7532b9`: [Android CI 49120008727](https://github.com/dpsmpx/DP_Launcher/actions/runs/49120008727) и [Device QA 49120008794](https://github.com/dpsmpx/DP_Launcher/actions/runs/49120008794) SUCCESS. Реальный DPCompactQA logcat, API26 job 151098951268, token e18a0142fa0f1d61fb78ae4c6232195a; API35 job 151098951030, token cac87ccf8d4515da10ffcd366c536819. Source SHA e099dcfea6da4774035022dcbda17285001f4f080695ba7798fcb74b688f85fb; полная сверка 3 456 994 apps и metadata обоих кандидатов.

Медианы трёх проходов, 512 ключей (256 hits/256 misses), batch до 128 ключей. Время в ms, CPU в ms.

| Format | API26 single | API26 batch | API26 batch CPU | API35 single | API35 batch | API35 batch CPU |
|---|---:|---:|---:|---:|---:|---:|
| SQLite | 16.248 | 4.925 | 5 | 13.029 | 5.362 | 5 |
| DPCAT128 | 10.893 | 12.469 | 12 | 21.073 | 19.273 | 18 |
| DPCAT512 | 45.853 | 47.537 | 42 | 56.163 | 56.326 | 49 |

В сравнении с dev.185 медиана batch DPCAT128 улучшилась 74.518 → 12.469 ms (API26), 95.846 → 19.273 ms (API35); DPCAT512 242.813 → 47.537 ms и 305.963 → 56.326 ms. Это разные прогоны hosted runners: не строгая причинная оценка и не физические измерения. SQLite также существенно ускорилась на API26. Внутри dev.186 DPCAT128 batch остаётся в 2.53/3.59 раза медленнее SQLite. Открытие DPCAT128 48.627/104.919 ms, SQLite 0.364/4.983 ms. Кеш четырёх декодированных блоков: payload 16335 bytes (128) и 63866 bytes (512), не полная память reader. Сжатые файлы без изменений: 37 980 858 / 35 120 208 bytes. SQLite 123 985 920 bytes. PSS всего процесса не следует интерпретировать как RAM одного reader.

## Следующий эксперимент — 64 строки на блок

- [x] Поддержка 64/128/512 в Python writer, reader и Kotlin-reader с неизменными ограничениями MAX_BLOCKS=100000, ASCII, CRC zlib, offsets/length и полной проверкой метаданных. 64 строки дают 54016 блоков для текущего каталога; 32 намеренно не поддерживаются (более 100000 блоков).
- [x] Сохранение 128/512 как контрольных вариантов; полная проверка каждого кандидата на exact-APK source.
- [x] Обновление проверок числа блоков, 64-границ и неполного хвоста, всех 1100 fixture package keys через batch, cross-language fixtures.
- [x] Передача и очистка третьего файла на disposable API26/35; регрессии каждой ошибки transfer; старые проверки токена и SHA сохранены.
- [x] PR #15 CI/QA SUCCESS, полное сравнение на API26/35 (см. ниже).
- [ ] Решение: учитывать размер APK (DEFLATE оценка отдельно от actual SQLite ZIP), распакованную базу, стоимость открытия/индекса, скорость холодного и пакетного поиска. Если 64 не устраняет существенную деградацию, проверить сокращение объектов индекса или оставить SQLite и оптимизировать упаковку отдельно.
- [ ] До production — адаптер metadata/verified extraction/fallback, физическая приёмка и критерии отсутствия деградации. Новых источников, разрешений, зависимостей и релизов нет.

## PR #15 — результаты 64/128/512

PR head d2064d6, merge c283d47. [Android CI 49122657586](https://github.com/dpsmpx/DP_Launcher/actions/runs/49122657586), [Device QA 49122657547](https://github.com/dpsmpx/DP_Launcher/actions/runs/49122657547) SUCCESS. Jobs 151107258522 (host), 151107258568 (API26, token a39f76054e34f7736ccd6c1bb5339e7b), 151107258265 (API35, token f70a8cb0e8f6ed621be4fca9dbd27c6f). Real DP_COMPACT_ANDROID_PASS, all 3 456 994 rows and metadata, same source SHA.

| Format | Raw bytes | DEFLATE6 estimate bytes | API26 single ms | API26 batch ms | API35 single ms | API35 batch ms |
|---|---:|---:|---:|---:|---:|---:|
| SQLite | 123985920 | 46244576 | 62.422 | 12.748 | 15.132 | 5.911 |
| DPCAT64 | 40941132 | 39474710 | 12.452 | 14.744 | 16.134 | 12.349 |
| DPCAT128 | 37980858 | 37187703 | 15.458 | 17.871 | 17.389 | 18.312 |
| DPCAT512 | 35120208 | 34808165 | 61.311 | 59.133 | 71.416 | 54.261 |

Actual SQLite ZIP bytes 50160192. Batch CPU medians API26 SQLite/64/128/512: 12/14/16/54 ms; API35 6/12/18/47 ms. Open API26: .403/94.870/32.440/8.871 ms; API35: 11.808/149.807/50.875/12.128 ms. Four-block cache payload 8364/16335/63866 bytes. Index cardinalities 54016/27008/6752. 64 has best compact batch in this run but still slower than SQLite; index opening and retention next priority. No claim of physical speed or battery.

## dev.188 — binary index

CompactCategoryIndex owns original validated index bytes and IntArray entry positions; reads little-endian fields by absolute offset; no per-entry String/ByteArray/Block objects retained. Binary predecessor search compares ASCII directly, boundary checks compare decoded arena to index bytes, no key strings created during decode. Preserves strict count, size, ASCII, order, contiguous offsets, nonfinal full rows, raw/packed bounds, cancellation, zlib and metadata checks. Payload diagnostic = index bytes + 4 per entry, excludes headers/ByteBuffer, cache, scratch and process overhead. Four JVM tests cover predecessor, malformed index, maximum-length key, decoded boundaries; existing full host/Android comparisons stay required. New exact-SHA CI pending. No production change.

## dev.188 — подтверждённые результаты

Commit 379d35d, Android CI 49125574563 / Device QA 49125574653 SUCCESS. Реальные DP_COMPACT_ANDROID_PASS API26 job 151116460236 token 47f9ef469256f499726d7d1b44949eb8, API35 job 151116460420 token 94250e2eb8b09be567d14b795f857e4f. Source SHA e099dcfea6da4774035022dcbda17285001f4f080695ba7798fcb74b688f85fb; полная сверка 3456994 записей и metadata каждого из трёх форматов.

| Format | Index payload bytes | API26 open ms | API26 single ms | API26 batch ms | API35 open ms | API35 single ms | API35 batch ms |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| SQLite | n/a | .360 | 15.119 | 4.613 | 5.050 | 15.014 | 5.837 |
| DPCAT64 | 2674554 | 23.774 | 7.168 | 8.606 | 54.301 | 12.140 | 11.320 |
| DPCAT128 | 1338710 | 6.856 | 10.325 | 10.844 | 9.947 | 14.966 | 15.597 |
| DPCAT512 | 335587 | 1.844 | 44.976 | 44.635 | 2.774 | 52.246 | 55.210 |

Batch CPU medians API26 SQLite/64/128/512: 5/8/11/39 ms; API35 6/11/14/45 ms. Index opening 64 improved from 94.870/149.807 ms in PR #15 to 23.774/54.301 ms, but independent hosted runs are not controlled A/B. Size of catalog unchanged. Payload excludes object headers, scratch buffers and heap overhead. SQLite batch remains faster; no physical claims.

## dev.189 — bounded primitive batch and workload diagnostics

Replace TreeMap and per-block group lists with bounded input snapshot and LongArray (block index high bits, input ordinal low bits), sort only populated prefix; preserve stable group ordering, at most one successful decode per block for each batch, cancellation checkpoints, miss and duplicate semantics. Successful decode counter is lifetime diagnostic; cached reads do not increment; full validation counts separately from per-workload deltas. Four JVM regressions cover order/no-cache decoding, empty/invalid input, max duplicates, snapshot against caller callback mutation. Existing cross-language tests, complete equivalence and digest gates unchanged. Measure first pass after setup/verification (not cold disk/OS cache) plus three warm passes. Additional synthetic repeated working set: four distant hit/miss pairs repeated 64 times, 512 submitted keys, 8 unique keys, 4 expected results; identical inputs for SQLite single/batch and all compact variants. Report successful decode deltas for compact scattered batch and repeated single/batch across first+3 passes, plus cache payload. No claim that this is a representative device trace. No new dependencies or assets. New exact-SHA CI/QA pending. If compact still loses materially on scattered workload, prioritize other production optimization tasks rather than indefinite experimental tuning; retain verified prototype for future comparison.

## dev.189 — подтверждённое завершение активного эксперимента

Commit a585bde, Android CI 49130927495 / Device QA 49130927580 SUCCESS. Actual DP_COMPACT_ANDROID_PASS API26 job 151133585910 token a70ddc848aa286bb5b877d54726aab37, API35 job 151133585716 token e78c0b1f8695be6f64afc7c0836ee966. Same source SHA e099dcfea6da4774035022dcbda17285001f4f080695ba7798fcb74b688f85fb, all 3456994 rows and metadata for all three variants.

| Format | API26 single ms | API26 batch ms | API26 hot batch ms | API35 single ms | API35 batch ms | API35 hot batch ms |
|---|---:|---:|---:|---:|---:|---:|
| SQLite | 15.113 | 4.510 | .803 | 15.023 | 5.423 | 2.709 |
| DPCAT64 | 7.408 | 7.002 | .817 | 12.268 | 9.679 | .931 |
| DPCAT128 | 10.110 | 10.227 | .813 | 14.962 | 14.480 | .916 |
| DPCAT512 | 43.938 | 44.062 | .783 | 49.290 | 48.114 | .904 |

First scattered batch API26 SQLite/64/128/512: 5.983/7.993/17.263/44.164 ms; API35 9.174/9.778/13.288/48.939 ms. First pass after verification, not cold OS cache. All sizes had 1024 successful decodes across scattered first+3 passes, only 4 on each synthetic repeated workload. DPCAT64 raw 40941132 bytes vs SQLite 123985920; estimated DEFLATE6 39474710 vs 46244576; actual bundled SQLite ZIP 50160192. Keep SQLite because production classification already batches/caches and scattered workload is slower with compact (1.55x/1.78x). No physical device or integrated end-to-end migration evidence. Retain all experimental code/tests, defer further format tuning pending new requirements or measured benefit, move to media and modularity. No database rows removed.
