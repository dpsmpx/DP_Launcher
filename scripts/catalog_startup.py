# SPDX-License-Identifier: GPL-3.0-only
"""First successful catalog handoff, joined to one stable-PID startup log."""
import re
import statistics

ELAPSED = ("schedule_ms", "dispatch_ms", "prepare_ms")
OPTIONAL = ("labels_cpu_us", "reconcile_cpu_us", "predraw_tail_ms")
DETAIL = re.compile(
    r"\bcatalog_start_v1 "
    + " ".join(k + r"=([0-9]{1,12})" for k in ELAPSED) + " "
    + " ".join(k + r"=(-1|[0-9]{1,12})" for k in OPTIONAL) + r"[ \t]*$", re.M)
WORKER = re.compile(
    r"\bcatalog_pack_ms=([0-9]{1,12}) catalog_scan_ms=([0-9]{1,12}) "
    r"catalog_metadata_ms=([0-9]{1,12}) catalog_usage_ms=([0-9]{1,12}) "
    r"catalog_ui_queue_ms=([0-9]{1,12})[ \t]*$", re.M)
READY = re.compile(
    r"\bstartup_catalog_ms=([0-9]{1,12}) startup_reconcile_ms=([0-9]{1,12}) "
    r"startup_render_ms=([0-9]{1,12}) ready_pre_draw_ms=([0-9]{1,12})[ \t]*$", re.M)


def parse(log, ready_ms):
    if type(ready_ms) is not int or ready_ms <= 0 or any(log.count(token) != 1 for token in
            ("catalog_start_v1", "catalog_pack_ms=", "catalog_ui_queue_ms=",
             "startup_catalog_ms=", "ready_pre_draw_ms=")):
        return None
    detail, worker, ready = DETAIL.search(log), WORKER.search(log), READY.search(log)
    if not (detail and worker and ready and detail.start() < ready.start() < worker.start()):
        return None
    row = dict(zip(ELAPSED + OPTIONAL, map(int, detail.groups())))
    parts = list(map(int, worker.groups()))
    catalog, reconcile, render, observed = map(int, ready.groups())
    if (observed != ready_ms or sum(parts) + row["schedule_ms"] != catalog
            or row["dispatch_ms"] + row["prepare_ms"] != parts[-1]
            or catalog + reconcile + render + max(0, row["predraw_tail_ms"]) > observed):
        return None
    return {k: v for k, v in row.items() if v != -1}


def summarize(samples):
    metrics = {}
    for key in ELAPSED + OPTIONAL:
        values = [s[key] for s in samples if s and key in s]
        if values:
            metrics[key] = dict(n=len(values), median=statistics.median(values))
    return dict(expected=len(samples), observed=sum(s is not None for s in samples), metrics=metrics)


def compare(blocks):
    groups = {label: summarize([s.get("catalog_start") for block in blocks if block["label"] == label
                               for s in block["samples"]]) for label in ("A", "B")}
    if not any(group["observed"] for group in groups.values()):
        return {}
    delta = {}
    for key, left in groups["A"]["metrics"].items():
        right = groups["B"]["metrics"].get(key)
        if right and left["n"] == right["n"] == groups["A"]["expected"] == groups["B"]["expected"]:
            a, b = left["median"], right["median"]
            delta[key] = dict(baseline=a, candidate=b, difference=b-a, percent=(b-a)*100/a if a else None)
    return dict(catalog_start=groups, catalog_start_deltas=delta)
