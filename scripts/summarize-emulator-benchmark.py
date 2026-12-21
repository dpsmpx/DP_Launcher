#!/usr/bin/env python3
"""Summarize disposable emulator measurements, without physical-device SLA claims."""
import csv
import desktop_render
import catalog_startup
import loading_frame
import grid_bindings
import math
import pathlib
import re
import statistics
import subprocess
import sys
import time
from importlib.util import module_from_spec, spec_from_file_location


def capture_command(path, command):
    """Measure host elapsed time around a command, including ADB transport.
    Preserve output/error and exit status; not a device rendering latency.
    """
    wall = path.with_suffix(".wall-ns")
    error = path.with_suffix(".stderr.txt")
    wall.unlink(missing_ok=True)
    start = time.monotonic_ns()
    with path.open("wb") as stdout, error.open("wb") as stderr:
        completed = subprocess.run(command, stdout=stdout, stderr=stderr, check=False)
    elapsed = time.monotonic_ns() - start
    wall.write_text(str(elapsed) + "\n")
    return completed.returncode


def nearest_rank(values, percentile):
    ordered = sorted(values)
    return ordered[max(0, math.ceil(len(ordered) * percentile) - 1)]


def frame_diagnostics(text):
    """Classify retained PROFILEDATA records; flagged frames are not unflagged samples."""
    inside = False
    header = None
    samples = []
    counts = dict(blocks=0, headers=0, valid=0, flagged=0, incomplete=0, malformed=0)
    for line in text.splitlines():
        if line.strip() == "---PROFILEDATA---":
            inside = not inside
            header = None
            if inside:
                counts["blocks"] += 1
            continue
        if not inside or not line.strip():
            continue
        row = [part.strip() for part in line.split(",")]
        if "Flags" in row and "IntendedVsync" in row and "FrameCompleted" in row:
            header = {name: index for index, name in enumerate(row)}
            counts["headers"] += 1
            continue
        if header is None:
            continue
        try:
            flags = int(row[header["Flags"]])
            start = int(row[header["IntendedVsync"]])
            end = int(row[header["FrameCompleted"]])
        except (ValueError, IndexError):
            counts["malformed"] += 1
            continue
        if flags != 0:
            counts["flagged"] += 1
        elif not 0 < start < end < 9223372036854775807:
            counts["incomplete"] += 1
        else:
            counts["valid"] += 1
            samples.append((end - start) / 1e6)
    return samples, counts


def frame_durations(text):
    return frame_diagnostics(text)[0]


def window_frame_metrics(text):
    pattern = re.compile(r"DP_WINDOW_FRAMES scenario=(\w+) received=(\d+) dropped=(\d+) invalid=(\d+) "
                         r"overflow=(\d+) first_draw=(\d+) drained=(true|false) samples_ns=([0-9,]*)(?:\s|$)")
    result = []
    for scenario, received, dropped, invalid, overflow, first, drained, raw in pattern.findall(text):
        received, dropped, invalid, overflow, first = map(int,(received,dropped,invalid,overflow,first))
        try:
            samples = [int(x) for x in raw.split(",")] if raw else []
        except ValueError:
            continue
        if (len(samples)>256 or received != len(samples)+invalid+overflow or first>received
                or any(not 0<x<9223372036854775807 for x in samples)):
            continue
        result.append((scenario,received,dropped,invalid,overflow,first,drained=="true",[x/1e6 for x in samples]))
    return result


CATALOG_SCALE_SIZES = (50, 200, 500, 2000)
CATALOG_FRAME_PHASES = (
    "catalog_broad_cold", "catalog_broad_warm", "catalog_list_scroll",
    "catalog_cache_refresh", "catalog_query_paced", "catalog_folder_open", "catalog_grid_scroll",
    "catalog_scale_50", "catalog_scale_200", "catalog_scale_500", "catalog_scale_2000",
)


def catalog_scale_records(text):
    pattern = re.compile(
        r"catalog_scale=(\d+) items=(\d+) adapter_count=(\d+) attached=(\d+) "
        r"open_folder_us=(\d+) scroll_request_us=(\d+) process_pss_kib=(\d+) last_bound=(true|false)(?:\s|$)"
    )
    return [(int(size), int(items), int(adapter), int(attached), int(opened), int(scrolled),
             int(pss), bound == "true")
            for size, items, adapter, attached, opened, scrolled, pss, bound in pattern.findall(text)]

def catalog_real_records(text):
    pattern = re.compile(
        r"personal_packages=(\d+) launchable_activities=(\d+) direct_query_us=(\d+) "
        r"first_scan_us=(\d+) repeat_scan_us=(\d+) process_pss_kib=(\d+) "
        r"personal_state=(READY|EMPTY) authoritative=(true|false)(?: controlled_fixture=(true|false))?(?:\s|$)"
    )
    return [(int(packages), int(activities), int(direct), int(first), int(repeat),
             int(pss), state, authoritative == "true", None if not fixture else fixture == "true")
            for packages, activities, direct, first, repeat, pss, state, authoritative, fixture in pattern.findall(text)]


def catalog_fixture_records(text):
    pattern = re.compile(r"fixture_primary_delta=passed disable_ms=(\d+) restore_ms=(\d+) aliases=(?:2|3)(?:\s|$)")
    return [(int(disabled), int(restored)) for disabled, restored in pattern.findall(text)]


def window_intervals(text):
    pattern = re.compile(r"DP_WINDOW_INTERVAL scenario=(\w+) elapsed_ns=(\d+)(?:\s|$)")
    result = {}
    duplicates = set()
    for scenario, elapsed in pattern.findall(text):
        if scenario in result:
            duplicates.add(scenario)
        result[scenario] = int(elapsed)
    return {k:v for k,v in result.items() if k not in duplicates and v>0}


def window_draw_records(text):
    pattern = re.compile(r"DP_WINDOW_DRAW scenario=(\w+) callbacks=(\d+) stable=(true|false)(?:\s|$)")
    result = {}
    duplicates = set()
    for scenario, count, stable in pattern.findall(text):
        if scenario in result:
            duplicates.add(scenario)
        result[scenario] = (int(count), stable == "true")
    return {k:v for k,v in result.items() if k not in duplicates}


def catalog_frame_coverage(records, intervals, draws=None, phases=CATALOG_FRAME_PHASES):
    # A missing/empty/undrained phase is not a zero-latency result.
    draws = draws or {}
    states = {}
    for phase in phases:
        matches = [r for r in records if r[0] == phase]
        if len(matches) != 1 or phase not in intervals:
            states[phase] = "missing/ambiguous"
        elif not matches[0][6] or not matches[0][7]:
            record = matches[0]
            draw = draws.get(phase)
            if record[6] and draw is not None and draw[1]:
                if draw[0] == 0 and not any(record[i] for i in (1,2,3,4)):
                    states[phase] = "no draw callbacks observed"
                elif draw[0] > 0:
                    states[phase] = "draw observed; no valid frame samples"
                else:
                    states[phase] = "no valid drained samples"
            else:
                states[phase] = "no valid drained samples"
        elif any(matches[0][i] for i in (2,3,4)):
            states[phase] = "partial (dropped/invalid/overflow)"
        else:
            states[phase] = "observed"
    return states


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


def extraction_cpu_phases(text):
    pattern = re.compile(r"category_extracted=true category_copy_ms=(\d+) category_sync_ms=\d+ "
                         r"category_validate_ms=\d+ category_publish_ms=\d+ "
                         r"category_copy_cpu_ms=(\d+) category_read_calls=(\d+)(?:\s|$)")
    return [tuple(map(int, row)) for row in pattern.findall(text)]


def buffer_trials(text):
    pattern = re.compile(r"DP_CATEGORY_IO round=(\d+) buffer=(\d+) bytes=(\d+) "
                         r"copy_ms=(\d+) cpu_ms=(\d+) sync_ms=(\d+) reads=(\d+) sha256=([0-9a-f]{64})(?:\s|$)")
    records = [(*map(int, row[:7]), row[7]) for row in pattern.findall(text)]
    # Only complete, same-asset, unique trial series qualify for comparison.
    expected = {(r, b) for r in (1, 2) for b in (32768, 131072, 524288)}
    if len(records) != len(expected) or {(r[0],r[1]) for r in records} != expected:
        return []
    if len({(r[2],r[7]) for r in records}) != 1 or any(r[2]<=0 or r[6]<=0 for r in records):
        return []
    return records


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
    return int(value) if isinstance(value,str) and value.isascii() and value.isdigit() and int(value) > 0 else None


def valid_start(row):
    # Legacy reports lack status; preserve their historical interpretation.
    return row.get("status", "ok") == "ok"


def same_pid(row, *fields):
    values = [positive(row, field) for field in fields]
    return bool(values) and values[0] is not None and len(set(values)) == 1


def valid_ready(row):
    # Historical CSVs have no PID evidence; preserve their interpretation.
    if not any(key in row for key in ("pid_before", "pid_after", "ready_records")):
        return valid_start(row)
    return valid_start(row) and same_pid(row, "pid_before", "pid_after") and positive(row, "ready_records") == 1


def valid_return(row):
    if row.get("process_retained") != "true" or not valid_start(row) or row.get("background_status", "ok") != "ok":
        return False
    if not any(key in row for key in ("pid_before", "pid_background", "pid_after")):
        return True
    return same_pid(row, "pid_before", "pid_background", "pid_after")


def timings(rows, field):
    return [v for row in rows if (v := positive(row, field)) is not None]


def host_timings(rows):
    return [v / 1e6 for v in timings(rows, "host_wall_ns")]


def timing_warnings(rows, label):
    result = []
    for row in rows:
        total, wait = positive(row, "total_time_ms"), positive(row, "wait_time_ms")
        # A diagnostic flag, not an outlier rejection criterion or latency SLA.
        if total is not None and wait is not None and total > 2 * wait and total - wait > 1000:
            result.append(f"- {label} run {row.get('run','?')}: TotalTime {total} ms vs WaitTime {wait} ms; retained, inconsistent timing fields.")
        wall = positive(row, "host_wall_ns")
        if wall is not None and total is not None:
            wall_ms = wall / 1e6
            if total > 2 * wall_ms and total - wall_ms > 1000:
                result.append(f"- {label} run {row.get('run','?')}: TotalTime {total} ms vs host command wall {wall_ms:.2f} ms; retained, inconsistent timing fields.")
    return result


def lifecycle_memory(directory):
    path = directory / "lifecycle.csv"
    if not path.exists():
        return []
    result = []
    expected = None
    records = rows(directory, "lifecycle.csv")
    for phase in ("foreground", "background30", "returned"):
        matches = [r for r in records if r.get("phase") == phase]
        row = matches[0] if len(matches) == 1 else {}
        pid = positive(row, "pid_before")
        retained = same_pid(row, "pid_before", "pid_after") and row.get("status") == "ok"
        if phase == "foreground":
            expected = pid if retained else None
        file = directory / f"memory-{phase}.txt"
        pss = total_pss(file.read_text()) if file.exists() else None
        if retained and expected == pid and pss is not None and pss > 0:
            result.append(f"- Lifecycle {phase}: {pss} KiB PSS (PID retained).")
        else:
            result.append(f"- Lifecycle {phase}: unavailable for retained-process comparison.")
    return result


def startup_details(directory, cold):
    # Read individual logs, never zip independently filtered lists of phases.
    samples = []
    handoffs = []
    frames = []
    for row in cold:
        run = row.get("run")
        detail = None
        handoff = None
        frame = None
        if (run in ("1", "2", "3", "4", "5") and sum(r.get("run") == run for r in cold) == 1
                and "pid_before" in row and valid_ready(row)):
            path = directory / f"startup-log-{run}.txt"
            if path.is_file():
                log = path.read_text()
                ready_ms = positive(row, "ready_pre_draw_ms")
                detail = desktop_render.parse(log, ready_ms)
                handoff = catalog_startup.parse(log, ready_ms)
                frame = loading_frame.parse(log, handoff)
        samples.append(detail)
        handoffs.append(handoff)
        frames.append(frame)
    return desktop_render.summarize(samples), catalog_startup.summarize(handoffs), loading_frame.summarize(frames)


def summarize(directory):
    cold = rows(directory, "launch.csv")
    returns = rows(directory, "return.csv")
    valid_cold = [r for r in cold if valid_start(r)]
    valid_returns = [r for r in returns if valid_return(r)]
    cold_ms = timings(valid_cold, "total_time_ms")
    ready = timings([r for r in valid_cold if valid_ready(r)], "ready_pre_draw_ms")
    return_ms = timings(valid_returns, "total_time_ms")
    frames, frame_counts = frame_diagnostics((directory / "framestats.txt").read_text())
    frame_file = directory / "window-frame-metrics.txt"
    frame_text = frame_file.read_text() if frame_file.exists() else ""
    window_frames = window_frame_metrics(frame_text)
    intervals = window_intervals(frame_text)
    draws = window_draw_records(frame_text)
    memory = (directory / "meminfo.txt").read_text()
    pss = total_pss(memory)
    phases_file = directory / "startup-phases.txt"
    phase_text = phases_file.read_text() if phases_file.exists() else ""
    phases = startup_phases(phase_text)
    catalog = catalog_phases(phase_text)
    categories = category_phases(phase_text)
    extraction = extraction_phases(phase_text)
    copy_cpu = extraction_cpu_phases(phase_text)
    trial_file = directory / "category-io-trials.txt"
    trials = buffer_trials(trial_file.read_text()) if trial_file.exists() else []
    result = [
        stats("Emulator cold activity launch (am start -W TotalTime)", cold_ms),
        stats(f"Activity creation to ready pre-draw ({len(ready)}/{len(cold)})", ready),
        stats(f"Foreground return with retained PID ({len(return_ms)}/{len(returns)} valid)", return_ms),
        stats("Unflagged gfxinfo frame durations after reset", frames),
    ]
    scale_file = directory / "ui-scale.txt"
    if scale_file.exists():
        scale_records = catalog_scale_records(scale_file.read_text())
        for size in CATALOG_SCALE_SIZES:
            matches = [row for row in scale_records if row[0] == size]
            if len(matches) != 1:
                result.append(f"- Synthetic folder grid {size}: missing/ambiguous record ({len(matches)}).")
                continue
            _, items, adapter, attached, opened, scrolled, scale_pss, bound = matches[0]
            valid = (items == size and adapter >= items and 0 < attached <= min(adapter, 128)
                     and scale_pss > 0 and bound)
            if not valid:
                result.append(f"- Synthetic folder grid {size}: invalid/incomplete record.")
            else:
                result.append(f"- Synthetic folder grid {size}: {attached} attached views for {items} real items; "
                              f"open request {opened/1000:.2f} ms, scroll request {scrolled/1000:.2f} ms, "
                              f"process PSS {scale_pss} KiB. Timings are synchronous requests, not presentation latency.")
        real_records = catalog_real_records(scale_file.read_text())
        if len(real_records) != 1:
            result.append(f"- Real LauncherApps personal catalog: missing/ambiguous record ({len(real_records)}).")
        else:
            packages, activities, direct, first, repeat, real_pss, state, authoritative, fixture = real_records[0]
            valid = activities >= packages and real_pss > 0 and state in ("READY", "EMPTY")
            if not valid:
                result.append("- Real LauncherApps personal catalog: invalid/incomplete record.")
            else:
                result.append(f"- Real LauncherApps personal catalog: {packages} packages / {activities} launchable activities; "
                              f"direct query {direct/1000:.2f} ms, ProfileCatalog first scan {first/1000:.2f} ms, "
                              f"repeat scan {repeat/1000:.2f} ms; process PSS {real_pss} KiB, state {state}, "
                              f"authoritative scope {str(authoritative).lower()}.")
                result.append("- Counts describe apps visible to the disposable emulator's personal profile, not a physical/OEM catalog acceptance.")
                if fixture is not None:
                    result.append(f"- Controlled QA APK included in baseline: {str(fixture).lower()}.")
        fixture_records = catalog_fixture_records(scale_file.read_text())
        if len(fixture_records) == 1:
            disabled, restored = fixture_records[0]
            result.append(f"- Controlled installed APK: primary alias disable/recovery passed ({disabled} ms / {restored} ms, including shell and polling).")
        elif len(fixture_records) > 1:
            result.append(f"- Controlled installed APK: ambiguous primary alias delta record ({len(fixture_records)}).")
        elif any(row[-1] for row in real_records):
            result.append("- Controlled installed APK: primary alias delta record missing.")
        if scale_records:
            result.append("- Synthetic fixture PSS snapshots are process-wide: all four folders (2,750 WEB entries) coexist, so per-size values are cumulative, not isolated memory measurements.")
    result.append("- gfxinfo retained rows: " + ", ".join(f"{key}={value}" for key,value in frame_counts.items()) + ".")
    for scenario,received,dropped,invalid,overflow,first,drained,samples in window_frames:
        result.append(f"- Window FrameMetrics {scenario}: received={received}, dropped={dropped}, invalid={invalid}, overflow={overflow}, first_draw={first}, drained={drained}.")
        result.append(stats(f"Window FrameMetrics {scenario} TOTAL_DURATION (bounded retained sample)", samples if drained else []))
    if frame_file.exists() and not window_frames:
        result.append("- Window FrameMetrics: no valid diagnostic record.")
    if "DP_GRID_BIND" in frame_text or any(p in intervals for p in grid_bindings.PHASES):
        coverage = catalog_frame_coverage(window_frames, intervals, draws, grid_bindings.PHASES)
        result.extend(grid_bindings.summary(frame_text, intervals, draws, coverage))
        result.append("- The grid probe runs after layout in a disposable test. Folder scrolling uses 2,000 "
                      "synthetic shortcuts. Adapter timing includes clock overhead. Window callbacks can "
                      "include unrelated draws and do not measure display latency.")
    if any(r[0] in CATALOG_FRAME_PHASES for r in window_frames) or any(p in intervals for p in CATALOG_FRAME_PHASES):
        coverage = catalog_frame_coverage(window_frames, intervals, draws)
        result.append(f"- Paced catalog phases observed: {sum(v == 'observed' for v in coverage.values())}/{len(coverage)}.")
        for phase, state in coverage.items():
            elapsed = intervals.get(phase)
            duration = f"; observation interval {elapsed/1e6:.2f} ms" if elapsed is not None else ""
            draw = draws.get(phase)
            detail = f"; draw callbacks {draw[0]}, observer stable={str(draw[1]).lower()}" if draw is not None else ""
            result.append(f"- {phase}: {state}{duration}{detail}.")
        result.append("- Phase callbacks include asynchronous rendering during the observation interval; not per-action presentation latency.")
        if draws:
            result.append("- Draw callbacks are independent ViewTreeObserver observations, not presented frames. Stable means attached/visible/hardware-accelerated at endpoints, same live observer and no attach transition observed; zero callbacks is not a zero-duration frame.")
    result.extend([
        stats("Cold launch WaitTime", timings(valid_cold, "wait_time_ms")),
        stats("Cold launch ThisTime", timings(valid_cold, "this_time_ms")),
        stats("Retained-process return WaitTime", timings(valid_returns, "wait_time_ms")),
        f"- Valid cold TotalTime samples: {len(cold_ms)}/{len(cold)}.",
    ])
    if any("ready_records" in row for row in cold):
        result.append(f"- Cold readiness records with stable PID and one marker: {sum(valid_ready(r) for r in cold)}/{len(cold)}.")
        for row in cold:
            if not valid_ready(row):
                result.append(f"- Cold readiness run {row.get('run','?')}: missing/ambiguous marker, failed start or changed PID.")
    if any("pid_background" in row for row in returns):
        result.append(f"- Foreground return with three matching PID observations: {len(valid_returns)}/{len(returns)}.")
    if any("host_wall_ns" in row for row in cold):
        result.append(stats(f"Cold launch host command wall (ADB inclusive; {len(host_timings(valid_cold))}/{len(cold)})",
                            host_timings(valid_cold)))
    if any("host_wall_ns" in row for row in returns):
        result.append(stats(f"Retained-process return host command wall (ADB inclusive; {len(host_timings(valid_returns))}/{len(returns)})",
                            host_timings(valid_returns)))
    result.extend(timing_warnings(valid_cold, "Cold"))
    result.extend(timing_warnings(valid_returns, "Return"))
    result.extend(lifecycle_memory(directory))
    cpu_spec = spec_from_file_location("cpu_window", pathlib.Path(__file__).with_name("emulator-cpu-window.py"))
    cpu = module_from_spec(cpu_spec)
    cpu_spec.loader.exec_module(cpu)
    result.extend(cpu.summary(directory))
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
    if cold:
        details, handoffs, frames = startup_details(directory, cold)
        result.extend(loading_frame.lines(frames))
        result.append(f"- Catalog startup handoff {handoffs['observed']}/{handoffs['expected']} valid cold samples.")
        if handoffs["observed"]:
            for key in catalog_startup.ELAPSED + catalog_startup.OPTIONAL:
                metric = handoffs["metrics"].get(key)
                result.append(f"- Catalog {key} median {metric['median']} (n={metric['n']})." if metric
                              else f"- Catalog {key} unavailable.")
        result.append(f"- Desktop construction detail: {details['observed']}/{details['expected']} valid cold samples.")
        for kind, group in details["groups"].items():
            values = " ".join(f"{key}={value}" for key, value in group["median_us"].items())
            result.append(f"- Desktop {kind} medians (n={group['n']}, UI thread CPU n={group['cpu_n']}): {values}")
            grid = group.get("grid_detail")
            if grid:
                values = " ".join(f"{key}={value}" for key, value in grid["median_us"].items())
                result.append(f"- GridView medians (n={grid['n']}/{group['n']}, UI thread CPU n={grid['cpu_n']}): {values}")
    # Optional main-thread startup tail (new APKs only), reported separately.
    tail_pattern = re.compile(r"startup_update_history_ms=(\d+) startup_pin_ms=(\d+) startup_backup_schedule_ms=(\d+) startup_first_resume_ms=(-?\d+)\b")
    tail = [tuple(map(int,row)) for row in tail_pattern.findall(phase_text)]
    if tail:
        for index,label in enumerate(("Installed history observation","Pin intent handling",
                                      "Auto-backup schedule reconciliation","First onResume")):
            result.append(stats(label,[row[index] for row in tail if row[index]>=0]))
        result.append("Startup main-thread tail timings are diagnostic and overlap worker execution.")
    if catalog:
        labels = ("Icon pack loading", "LauncherApps scan/grouping", "Application metadata",
                  "Usage statistics", "Catalog UI queue")
        for index, label in enumerate(labels):
            result.append(stats(label, [row[index] for row in catalog]))
    projection_pattern = re.compile(r"category_label_ms=(\d+) category_group_ms=(\d+) category_projected_apps=(\d+) category_platform_fallback_apps=(\d+) category_label_failures=(\d+)\b")
    projection = [tuple(map(int,row)) for row in projection_pattern.findall(phase_text)]
    projection = [row for row in projection if row[3]<=row[2] and row[4]<=row[2]]
    if projection:
        result.append(stats("Catalog label retrieval", [row[0] for row in projection]))
        result.append(stats("Catalog category grouping", [row[1] for row in projection]))
        result.append("- Projection app/fallback/label-failure counts: "+", ".join(f"{r[2]}/{r[3]}/{r[4]}" for r in projection)+".")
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
    if copy_cpu:
        result.append(stats("Category copy thread CPU time", [row[1] for row in copy_cpu]))
        result.append(stats("Category copy read calls", [row[2] for row in copy_cpu], "calls"))
    if trials:
        result.append("- Category buffer trials: two counter-ordered rounds, same verified asset; no cache flush or physical-device claim.")
        for buffer in (32768, 131072, 524288):
            group = [r for r in trials if r[1] == buffer]
            for i, label in ((3,"copy wall"),(4,"copy thread CPU"),(5,"fsync")):
                result.append(stats(f"Category buffer {buffer//1024} KiB {label}", [r[i] for r in group]))
    elif trial_file.exists():
        result.append("- Category buffer trials: no complete comparable series.")
    result.append("Foreground return does not prove Activity reuse. Pre-draw is not frame presentation; "
                  "gfxinfo samples are retained frame history, not every produced frame. "
                  "Window FrameMetrics is separate instrumentation workload, not frame presentation or physical jank acceptance. "
                  "Five launch samples give descriptive diagnostics, not a reliable population p95. "
                  "Emulator results are not physical-device acceptance.")
    return "\n".join(result)


if __name__ == "__main__":
    if len(sys.argv) >= 4 and sys.argv[1] == "--capture-command":
        raise SystemExit(capture_command(pathlib.Path(sys.argv[2]), sys.argv[3:]))
    if len(sys.argv) != 2:
        raise SystemExit("usage: summarize-emulator-benchmark.py REPORT_DIR")
    print(summarize(pathlib.Path(sys.argv[1])))
