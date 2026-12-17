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
