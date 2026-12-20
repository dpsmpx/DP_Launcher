# SPDX-License-Identifier: GPL-3.0-only
"""Read first desktop construction timings from a single stable-PID log."""
import re
import statistics

PARTS = ("root_us", "layout_us", "slots_us", "grid_us", "finish_us")
FIELDS = PARTS + ("total_us", "cpu_us")
RECORD = re.compile(
    r"\bdesktop_render_v1 grid=(grid|spans|fixed) "
    + " ".join(key + r"=([0-9]{1,12})" for key in FIELDS[:-1])
    + r" cpu_us=(-1|[0-9]{1,12})\s*$"
)
GRID_PARTS = ("construct_us", "configure_us", "adapter_us", "attach_us")
GRID_CPU = tuple(k[:-3] + "_cpu_us" for k in GRID_PARTS) + ("grid_cpu_us",)
GRID_RECORD = re.compile(
    r"\bdesktop_grid_v1 "
    + " ".join(key + r"=([0-9]{1,12})" for key in GRID_PARTS)
    + " " + " ".join(key + r"=(-1|[0-9]{1,12})" for key in GRID_CPU) + r"\s*$"
)


def _grid_detail(log, row):
    """Only join an unambiguous GridView breakdown to its enclosing trace."""
    if log.count("desktop_grid_v1") != 1 or log.index("desktop_grid_v1") > log.index("desktop_render_v1"):
        return None
    line = next(line for line in log.splitlines() if "desktop_grid_v1" in line)
    match = GRID_RECORD.search(line)
    if not match:
        return None
    values = dict(zip(GRID_PARTS + GRID_CPU, map(int, match.groups())))
    if sum(values[k] for k in GRID_PARTS) != row["grid_us"]:
        return None
    if all(values[k] == -1 for k in GRID_CPU):
        return {k: values[k] for k in GRID_PARTS}
    if (any(values[k] < 0 for k in GRID_CPU) or
            sum(values[k] for k in GRID_CPU[:-1]) != values["grid_cpu_us"] or
            values["grid_cpu_us"] > row.get("cpu_us", -1)):
        return None
    return values


def parse(log, ready_ms):
    """Keep ambiguous, torn, or unassociated records out of the aggregates."""
    if type(ready_ms) is not int or ready_ms <= 0:
        return None
    if log.count("desktop_render_v1") != 1 or log.count("ready_pre_draw_ms=") != 1:
        return None
    timing = re.search(r"\bstartup_render_ms=([0-9]{1,12}) ready_pre_draw_ms=([0-9]{1,12})(?:\s|$)", log)
    if not timing or int(timing[2]) != ready_ms or log.index("desktop_render_v1") > timing.start():
        return None
    line = next(line for line in log.splitlines() if "desktop_render_v1" in line)
    match = RECORD.search(line)
    if not match:
        return None
    row = dict(zip(FIELDS, map(int, match.groups()[1:])))
    # The outer legacy timer uses integer milliseconds and surrounds the trace.
    if sum(row[k] for k in PARTS) != row["total_us"] or row["total_us"] >= (int(timing[1])+1)*1000:
        return None
    if row["cpu_us"] == -1:
        del row["cpu_us"]
    if match[1] == "grid":
        detail = _grid_detail(log, row)
        if detail is not None:
            row["grid_detail"] = detail
    return dict(grid=match[1], **row)


def summarize(rows):
    """Keep different renderers and unavailable CPU readings separate."""
    groups = {}
    for kind in ("grid", "spans", "fixed"):
        records = [row for row in rows if row and row["grid"] == kind]
        if not records:
            continue
        cpu = [row["cpu_us"] for row in records if "cpu_us" in row]
        medians = {k: statistics.median(row[k] for row in records) for k in PARTS + ("total_us",)}
        if cpu:
            medians["cpu_us"] = statistics.median(cpu)
        groups[kind] = dict(n=len(records), cpu_n=len(cpu), median_us=medians)
        details = [row["grid_detail"] for row in records if "grid_detail" in row]
        if details:
            available = [row for row in details if "grid_cpu_us" in row]
            inner = {k: statistics.median(row[k] for row in details) for k in GRID_PARTS}
            if available:
                inner.update({k: statistics.median(row[k] for row in available) for k in GRID_CPU})
            groups[kind]["grid_detail"] = dict(n=len(details), cpu_n=len(available), median_us=inner)
    return dict(expected=len(rows), observed=sum(g["n"] for g in groups.values()), groups=groups)


def deltas(pair):
    """Compare only complete cohorts of the same renderer. No imputed times."""
    a, b = pair["A"], pair["B"]
    n = a["expected"]
    if n <= 0 or n != b["expected"]:
        return {}
    for kind, left in a["groups"].items():
        right = b["groups"].get(kind)
        if left["n"] != n or not right or right["n"] != n:
            continue
        result = {}
        for x, y in ((left, right), (left.get("grid_detail"), right.get("grid_detail"))):
            if not x or not y or x["n"] != n or y["n"] != n:
                continue
            for key, baseline in x["median_us"].items():
                if key.endswith("cpu_us") and (x["cpu_n"] != n or y["cpu_n"] != n):
                    continue
                candidate = y["median_us"][key]
                result[key] = dict(baseline=baseline, candidate=candidate, difference=candidate-baseline,
                                   percent=(candidate-baseline)*100/baseline if baseline else None)
        return dict(grid=kind, n_per_build=n, metrics=result)
    return {}
