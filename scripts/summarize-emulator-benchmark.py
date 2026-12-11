#!/usr/bin/env python3
"""Summarize disposable emulator measurements, without physical-device SLA claims."""
import csv
import math
import pathlib
import re
import statistics
import sys


def nearest_rank(values, percentile):
    ordered = sorted(values)
    return ordered[max(0, math.ceil(len(ordered) * percentile) - 1)]


def frame_durations(text):
    """Parse each PROFILEDATA CSV block by header, excluding flagged/incomplete frames."""
    inside = False
    header = None
    samples = []
    for line in text.splitlines():
        if line.strip() == "---PROFILEDATA---":
            inside = not inside
            header = None
            continue
        if not inside or not line.strip():
            continue
        row = [part.strip() for part in line.split(",")]
        if "Flags" in row and "IntendedVsync" in row and "FrameCompleted" in row:
            header = {name: index for index, name in enumerate(row)}
            continue
        if header is None:
            continue
        try:
            flags = int(row[header["Flags"]])
            start = int(row[header["IntendedVsync"]])
            end = int(row[header["FrameCompleted"]])
        except (ValueError, IndexError):
            continue
        if flags == 0 and 0 < start < end < 9223372036854775807:
            samples.append((end - start) / 1e6)
    return samples


def total_pss(text):
    # Modern Android app summary and older TOTAL table; both report KiB.
    match = re.search(r"TOTAL PSS:\s*(\d+)", text)
    if not match:
        match = re.search(r"^\s*TOTAL\s+(\d+)\s", text, re.MULTILINE)
    return int(match.group(1)) if match else None


def memory_breakdown(text):
    # App Summary column is Pss(KB); ignore RSS and unrelated detailed tables.
    summary = text.split("App Summary", 1)
    if len(summary) != 2:
        return {}
    categories = {}
    for line in summary[1].splitlines():
        if re.search(r"TOTAL PSS:|^\s*TOTAL\s+", line):
            break
        match = re.match(r"^\s*(Java Heap|Native Heap|Code|Stack|Graphics|Private Other|System):\s*(\d+)(?:\s|$)", line)
        if match:
            categories[match.group(1)] = int(match.group(2))
    return categories


def startup_phases(text):
    pattern = re.compile(
        r"startup_storage_ms=(\d+) startup_initial_ui_ms=(\d+) "
        r"startup_catalog_ms=(\d+) startup_reconcile_ms=(\d+) "
        r"startup_render_ms=(\d+) ready_pre_draw_ms=(\d+)(?:\s|$)"
    )
    return [tuple(map(int, match.groups())) for match in pattern.finditer(text)]


def catalog_phases(text):
    pattern = re.compile(
        r"catalog_pack_ms=(\d+) catalog_scan_ms=(\d+) catalog_metadata_ms=(\d+) "
        r"catalog_usage_ms=(\d+) catalog_ui_queue_ms=(\d+)(?:\s|$)"
    )
    return [tuple(map(int, match.groups())) for match in pattern.finditer(text)]


def category_phases(text):
    pattern = re.compile(
        r"category_lookup_ms=(\d+) category_packages=(\d+) category_batch_queries=(\d+) "
        r"category_single_queries=(\d+) category_available=(true|false) category_open_ms=(\d+) "
        r"category_sql_ms=(\d+) category_projection_ms=(\d+) category_extracted=(true|false)(?:\s|$)"
    )
    return [(int(a), int(b), int(c), int(d), e == "true", int(f), int(g), int(h), i == "true")
            for a,b,c,d,e,f,g,h,i in pattern.findall(text)]


def extraction_phases(text):
    pattern = re.compile(
        r"category_extracted=true category_copy_ms=(\d+) category_sync_ms=(\d+) "
        r"category_validate_ms=(\d+) category_publish_ms=(\d+)(?:\s|$)"
    )
    return [tuple(map(int, row)) for row in pattern.findall(text)]


def rows(directory, filename):
    with (directory / filename).open(newline="") as stream:
        return list(csv.DictReader(stream))


def stats(label, values, units="ms"):
    if not values:
        return f"- {label}: no valid samples."
    return (f"- {label} (n={len(values)}): median {statistics.median(values):.2f} {units}, "
            f"p95 {nearest_rank(values, .95):.2f} {units}, max {max(values):.2f} {units}.")


def positive(row, key):
    value = row.get(key, "")
    return int(value) if value.isascii() and value.isdigit() and int(value) > 0 else None


def valid_start(row):
    # Legacy reports lack status; preserve their historical interpretation.
    return row.get("status", "ok") == "ok"


def timings(rows, field):
    return [v for row in rows if (v := positive(row, field)) is not None]


def timing_warnings(rows, label):
    result = []
    for row in rows:
        total, wait = positive(row, "total_time_ms"), positive(row, "wait_time_ms")
        # A diagnostic flag, not an outlier rejection criterion or latency SLA.
        if total is not None and wait is not None and total > 2 * wait and total - wait > 1000:
            result.append(f"- {label} run {row['run']}: TotalTime {total} ms vs WaitTime {wait} ms; retained, inconsistent timing fields.")
    return result


def lifecycle_memory(directory):
    path = directory / "lifecycle.csv"
    if not path.exists():
        return []
    result = []
    expected = None
    for row in rows(directory, "lifecycle.csv"):
        phase = row["phase"]
        if phase not in ("foreground", "background30", "returned"):
            continue
        pid = row["pid_before"]
        retained = pid.isdigit() and pid == row["pid_after"] and row["status"] == "ok"
        if phase == "foreground":
            expected = pid if retained else None
        file = directory / f"memory-{phase}.txt"
        pss = total_pss(file.read_text()) if file.exists() else None
        if retained and expected == pid and pss is not None:
            result.append(f"- Lifecycle {phase}: {pss} KiB PSS (PID retained).")
        else:
            result.append(f"- Lifecycle {phase}: unavailable for retained-process comparison.")
    return result


def summarize(directory):
    cold = rows(directory, "launch.csv")
    returns = rows(directory, "return.csv")
    valid_cold = [r for r in cold if valid_start(r)]
    valid_returns = [r for r in returns if r["process_retained"] == "true" and valid_start(r)
                     and r.get("background_status", "ok") == "ok"]
    cold_ms = timings(valid_cold, "total_time_ms")
    ready = timings(valid_cold, "ready_pre_draw_ms")
    return_ms = timings(valid_returns, "total_time_ms")
    frames = frame_durations((directory / "framestats.txt").read_text())
    memory = (directory / "meminfo.txt").read_text()
    pss = total_pss(memory)
    phases_file = directory / "startup-phases.txt"
    phase_text = phases_file.read_text() if phases_file.exists() else ""
    phases = startup_phases(phase_text)
    catalog = catalog_phases(phase_text)
    categories = category_phases(phase_text)
    extraction = extraction_phases(phase_text)
    result = [
        stats("Emulator cold activity launch (am start -W TotalTime)", cold_ms),
        stats(f"Activity creation to ready pre-draw ({len(ready)}/{len(cold)})", ready),
        stats(f"Foreground return with retained PID ({len(return_ms)}/{len(returns)} valid)", return_ms),
        stats("Unflagged gfxinfo frame durations after reset", frames),
    ]
    result.extend([
        stats("Cold launch WaitTime", timings(valid_cold, "wait_time_ms")),
        stats("Cold launch ThisTime", timings(valid_cold, "this_time_ms")),
        stats("Retained-process return WaitTime", timings(valid_returns, "wait_time_ms")),
        f"- Valid cold TotalTime samples: {len(cold_ms)}/{len(cold)}.",
    ])
    result.extend(timing_warnings(valid_cold, "Cold"))
    result.extend(timing_warnings(valid_returns, "Return"))
    result.extend(lifecycle_memory(directory))
    if frames:
        result.append(f"- Frames above fixed 16.67 ms reference: {sum(v > 16.67 for v in frames)}/{len(frames)} "
                      "(not Android jank classification).")
    result.append(f"- Process total PSS snapshot: {pss} KiB." if pss is not None
                  else "- Process total PSS snapshot unavailable.")
    for name, value in memory_breakdown(memory).items():
        result.append(f"- App Summary {name} PSS: {value} KiB.")
    if phases:
        labels = ("Workspace load/recovery", "Initial UI setup", "Catalog worker + UI queue",
                  "Catalog reconciliation", "Ready UI construction")
        for index, label in enumerate(labels):
            result.append(stats(label, [row[index] for row in phases]))
        result.append("Startup phase durations are diagnostic, not an additive decomposition of total launch time.")
    if catalog:
        labels = ("Icon pack loading", "LauncherApps scan/grouping", "Application metadata",
                  "Usage statistics", "Catalog UI queue")
        for index, label in enumerate(labels):
            result.append(stats(label, [row[index] for row in catalog]))
    if categories:
        available = [row for row in categories if row[4]]
        result.append(f"- Category database available: {len(available)}/{len(categories)} startup samples.")
        for extracted, label in ((True, "extracted/repaired"), (False, "already extracted")):
            group = [row for row in available if row[8] == extracted]
            if group:
                for index, field in ((5, "open/validate"), (6, "batch lookup"), (7, "metadata projection")):
                    result.append(stats(f"Category {label} {field}", [row[index] for row in group]))
        result.append(stats("Metadata projection (including fallback)", [row[7] for row in categories]))
    if extraction:
        for index, field in enumerate(("stream/decompress/hash/write", "fsync", "validate candidate/close", "publish/reopen/validate")):
            result.append(stats(f"Category extraction {field}", [row[index] for row in extraction]))
    result.append("Foreground return does not prove Activity reuse. Pre-draw is not frame presentation; "
                  "gfxinfo samples are retained frame history, not every produced frame. "
                  "Five launch samples give descriptive diagnostics, not a reliable population p95. "
                  "Emulator results are not physical-device acceptance.")
    return "\n".join(result)


if __name__ == "__main__":
    print(summarize(pathlib.Path(sys.argv[1])))
