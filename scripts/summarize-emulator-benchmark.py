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


def rows(directory, filename):
    with (directory / filename).open(newline="") as stream:
        return list(csv.DictReader(stream))


def stats(label, values, units="ms"):
    if not values:
        return f"- {label}: no valid samples."
    return (f"- {label} (n={len(values)}): median {statistics.median(values):.2f} {units}, "
            f"p95 {nearest_rank(values, .95):.2f} {units}, max {max(values):.2f} {units}.")


def summarize(directory):
    cold = rows(directory, "launch.csv")
    returns = rows(directory, "return.csv")
    cold_ms = [int(r["total_time_ms"]) for r in cold]
    ready = [int(r["ready_pre_draw_ms"]) for r in cold if r["ready_pre_draw_ms"].isdigit()]
    return_ms = [int(r["total_time_ms"]) for r in returns
                 if r["process_retained"] == "true" and r["status"] == "ok"
                 and r["total_time_ms"].isdigit() and int(r["total_time_ms"]) > 0]
    frames = frame_durations((directory / "framestats.txt").read_text())
    memory = (directory / "meminfo.txt").read_text()
    pss = total_pss(memory)
    phases_file = directory / "startup-phases.txt"
    phase_text = phases_file.read_text() if phases_file.exists() else ""
    phases = startup_phases(phase_text)
    catalog = catalog_phases(phase_text)
    result = [
        stats("Emulator cold activity launch (am start -W TotalTime)", cold_ms),
        stats(f"Activity creation to ready pre-draw ({len(ready)}/{len(cold)})", ready),
        stats(f"Foreground return with retained PID ({len(return_ms)}/{len(returns)} valid)", return_ms),
        stats("Unflagged gfxinfo frame durations after reset", frames),
    ]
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
    result.append("Foreground return does not prove Activity reuse. Pre-draw is not frame presentation; "
                  "gfxinfo samples are retained frame history, not every produced frame. "
                  "Five launch samples give descriptive diagnostics, not a reliable population p95. "
                  "Emulator results are not physical-device acceptance.")
    return "\n".join(result)


if __name__ == "__main__":
    print(summarize(pathlib.Path(sys.argv[1])))
