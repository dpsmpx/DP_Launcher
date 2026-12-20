# SPDX-License-Identifier: GPL-3.0-only
"""Read first desktop construction timings from a single stable-PID log."""
import re
import statistics

PARTS = ("root_us", "layout_us", "slots_us", "grid_us", "finish_us")
FIELDS = PARTS + ("total_us", "cpu_us")
RECORD = re.compile(
    r"desktop_render_v1 grid=(grid|spans|fixed) "
    + " ".join(key + r"=([0-9]{1,12})" for key in FIELDS[:-1])
    + r" cpu_us=(-1|[0-9]{1,12})\s*$"
)


def parse(log, ready_ms):
    """Keep ambiguous, torn, or unassociated records out of the aggregates."""
    if type(ready_ms) is not int or ready_ms <= 0:
        return None
    if log.count("desktop_render_v1") != 1 or log.count("ready_pre_draw_ms=") != 1:
        return None
    timing = re.search(r"\bstartup_render_ms=([0-9]{1,12}) ready_pre_draw_ms=([0-9]{1,12})(?:\s|$)", log)
    if not timing or int(timing[2]) != ready_ms:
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
    return dict(expected=len(rows), observed=sum(g["n"] for g in groups.values()), groups=groups)
