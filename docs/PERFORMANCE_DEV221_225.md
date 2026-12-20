# Dev.221 → dev.225: проверка стартовой регрессии

18 декабря 2026. Состояние до новой серии: main `23b4ff9ecae5918a66f2aa2a554aaa768025ab62`, PR #49 интегрирован. [Android CI](https://github.com/dpsmpx/DP_Launcher/actions/runs/49745218092) и [Device QA](https://github.com/dpsmpx/DP_Launcher/actions/runs/49745218101) SUCCESS (API26 job 153243099197, API35 job 153243098689). Все 51 ранее существовавшие ветки, кроме main, проверены сравнением с этим SHA: 0 ahead; открытых PR нет.

## Подтверждённое парное измерение

[Paired API35 run 49736319805](https://github.com/dpsmpx/DP_Launcher/actions/runs/49736319805), job 153214154206, artifact 16969599967, SHA256 ZIP `0cf1d5b9840b3a746f13287b67cca2a438f9870272e8389519e9d30de162d678`, SUCCESS. Значения из реальных log markers DP_PAIRED_STARTUP_OBSERVED, DP_PAIRED_STARTUP_BLOCKS и DP_PAIRED_STARTUP_PHASE_DELTAS. Не из host fixtures. По 6 холодных запусков; оба pinned APK проверены в workflow, один API35 эмулятор, ABBA.

| Медиана | A dev.221 | B dev.225 | Изменение B−A |
|---|---:|---:|---:|
| Ready pre-draw, ms | 726 | 780 | +7.44% |
| Host am wall, ms | 1534.90 | 1377.66 | −10.24% |
| PSS, KiB | 82075.5 | 93376.5 | +13.77% |
| Debug APK, bytes | 56015652 | 56046816 | +0.056% |
| Catalog worker + queue, ms | 468.5 | 434 | −7.36% |
| Catalog UI queue, ms | 119.5 | 194 | +62.34% |
| Metadata, ms | 136.5 | 162 | +18.68% |
| Category lookup, ms | 24 | 50 | +108.33% |
| Label retrieval, ms | 102.5 | 91 | −11.22% |
| Category projection, ms | 107 | 97.5 | −8.88% |
| Render construction, ms | 42.5 | 69 | +62.35% |

Все перечисленные фазы n=6; inconsistent am=0/6 у обеих версий. APK +31 164 bytes. Фазы не суммировать по медианам. Ready marker не эквивалентен представленному кадру; PSS — не heap, не энергия и не значение физического Redmi. A/B PSS после ready + 2 s.

| Block | Label | Ready median, ms | Host wall, ms | PSS, KiB |
|---|---|---:|---:|---:|
| 1 | A | 1256 | 2667.67 | 82685 |
| 2 | B | 756 | 1449.26 | 98683 |
| 3 | B | 804 | 1306.06 | 92365 |
| 4 | A | 466 | 818.87 | 81466 |

Первый/последний A различаются почти в 2.7 раза по ready; общий host wall у B меньше, а ready и PSS больше. Ранее 214→221 и 214→225 также демонстрировали вариацию стенда (см. [TODO](../TODO.md)). Сравнение dev.221→225 не доказывает регрессию именно чтения label (в этом прогоне она быстрее); нельзя приписать разницу конкретному изменению dev.222–225 без дополнительных экспериментов. Не вводить спекулятивный кеш label, параллелизм или откат функциональности. 0.1.7 не готов к публикации; физическая приёмка отдельно.

## Следующий контролируемый эксперимент

Сохраняются *те же* исторические APK, run 49491689373/artifact 16857025013 и run 49596298109/artifact 16907893176, исходные SHA, размеры и installed SHA; APK не пересобираются специально для пары. В одном disposable API35: ABBA затем BAAB (8 установок, по 1 исключённому prime и 3 cold в блоке), по 12 измеренных запусков на версию. Каждый вариант оказывается один раз в каждой позиции четырёхблочного цикла. Это не устраняет все систематические эффекты (кеш, температура, host load, первый цикл всегда раньше второго).

Schema 2 сохраняет raw files, order, cycle_orders, samples_per_block, pooled summary, block_medians и phases. Новые order-specific cycles (6+6) сохраняют summary, абсолютные/процентные delta и полные phase_deltas; согласованность направления для ready/host wall/PSS выводится отдельным marker, не gate и не статистическая значимость. Неполные фазы не получают delta; их n виден; нулевой baseline — percent=null. Неполный/неправильно упорядоченный эксперимент не публикует observed. Явная проверка API35 до операций с пакетом, прежние QEMU/disposable/empty/package SHA/unique PID guards сохранены.

27 host tests (16 прежних + 11 новых) проверены локально; orchestration fixtures доказывают control flow и cleanup, не реальные замеры. Android CI, Device QA и реальный новый paired run ожидаются; версия приложения не меняется. Если PSS или ready остаются направленно хуже в обоих циклах, следующий шаг — повтор на независимом стенде и pinned midpoint dev.223, либо phase-specific диагностика по результатам; если направление расходится, сохранить сырые данные и не делать причинного вывода. Публикация 0.1.7 и переход к 0.4.0 не разрешены этой итерацией.

## Подтверждённый повтор ABBA+BAAB — PR #50

[Run 50162304253](https://github.com/dpsmpx/DP_Launcher/actions/runs/50162304253), job 154688291146, artifact 17167265159 (ZIP SHA256 `cd1c1696089c6a9d6e7cbb5d2f73e8bdcca66b079fa1fedc0eb3f35a24773e83`), exact SHA `d33e94a83290fad7dc2742284a17f209e6c98913`, SUCCESS. Real markers DP_PAIRED_STARTUP_OBSERVED, CYCLES, CYCLE_AGREEMENT, PHASES. Same original pinned APKs, 12+12 cold samples, 0 inconsistent am samples, all phase counts 12/12.

| Metric | A dev.221 | B dev.225 | Difference |
|---|---:|---:|---:|
| Ready pre-draw, ms | 368.5 | 372.5 | +1.09% |
| Host am wall, ms | 603.135 | 601.954 | −0.20% |
| PSS, KiB | 82128 | 79803 | −2.83% |
| Label retrieval, ms | 69 | 78 | +13.04% |
| Catalog metadata, ms | 106.5 | 90.5 | −15.02% |
| Startup first resume, ms | 1 | 4 | +3 ms |

| Cycle | Ready B−A, ms | Host wall B−A, ms | PSS B−A, KiB |
|---|---:|---:|---:|
| ABBA (6+6) | +4.5 | −36.98 | −3513 |
| BAAB (6+6) | +1 | −3.05 | +4035 |

Order-specific PSS is mixed; ready direction is positive in both but only 1–4.5 ms in this run. Previous +13.77% PSS not reproduced. Phase label direction is higher in both (+29 and +4 ms), yet broader metadata reverses and readiness is virtually flat on this host. All phase medians diagnostic, not additive. First/second cycle A ready 474.5/358 ms; host drift remains. No proven causal or physical regression; do not revert features, claim performance gain or introduce cross-scan label cache. Next: restore mandatory category build gate, then repeat against stable 0.1.6 using balanced order or independent physical-device measurements; avoid speculative midpoint changes while PSS direction mixed. Signed release still held.


## 20 Dec — independent balanced repeat (same pinned inputs)

PR #50 `8238809303284eefb5e4b236f2f690acf281f3d7`; [paired run 50165833339](https://github.com/dpsmpx/DP_Launcher/actions/runs/50165833339) SUCCESS, job 154700664553, artifact 17166614857, ZIP SHA-256 `aa4a37d65a164328ff1a6b4df80e8c920b9768f1d18687ad91274cb0d7b6e11d`. Values from actual runner observation/cycle markers, 12 cold samples per version:

| Metric | A dev.221 | B dev.225 | Difference |
|---|---:|---:|---:|
| Ready pre-draw, ms | 585.5 | 694.5 | +18.62% |
| Host am wall, ms | 996.700703 | 1088.22663 | +9.18% |
| PSS, KiB | 79350 | 80971.5 | +2.04% |

| Cycle | Ready B−A, ms | Host wall B−A, ms | PSS B−A, KiB |
|---|---:|---:|---:|
| ABBA (6+6) | +302.5 | +145.24046 | +8480.5 |
| BAAB (6+6) | +9 | +10.7648 | +427.5 |

The readiness increase is much larger in ABBA; pooled PSS direction differs from the previous balanced run (−2.83%). Treat the repeated measurements as evidence of variability, not proof of causal or physical regression. Neither an isolated optimization nor a release is justified from these measurements alone. Android CI 50165833235 and Device QA 50165833122 failed in category generation (legacy signed v1 mirror rejected); migrate to pinned v2 before resuming the stable 0.1.6→225 comparison, keep 0.1.7 held and 0.4.0 deferred.
