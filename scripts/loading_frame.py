# SPDX-License-Identifier: GPL-3.0-only
"""First loading pass and CPU observations joined to the current catalog scan."""
from collections import Counter
import re
import statistics

import catalog_startup
import home_frame

COUNTERS = ("main_cpu_us", "pre_to_entry_cpu_us", "dispatch_process_cpu_ms")
METRICS = ("worker_offset_ms", "pre_offset_ms", "dispatch_ms", "pre_to_entry_ms",
           "commit_ms", "ready_to_commit_ms") + COUNTERS + home_frame.METRICS
LINE = re.compile(
    r"\bloading_frame_v1 state=(unseen|allowed|deferred)(?: reused=([01]))? worker_offset_ms=([0-9]{1,12}) "
    r"pre_offset_ms=(-1|[0-9]{1,12}) dispatch_ms=([0-9]{1,12}) "
    + " ".join(key + r"=(-1|[0-9]{1,12})" for key in COUNTERS) + r"[ \t]*$", re.M)
COMMIT = re.compile(r"\bhome_commit_v1 ready_ms=([0-9]{1,12}) callback_ms=([0-9]{1,12})[ \t]*$", re.M)


def parse(log, handoff):
    """handoff must be the validated catalog_start_v1 from the same raw log."""
    if not handoff or log.count("loading_frame_v1") != 1:
        return None
    match, worker = LINE.search(log), catalog_startup.WORKER.search(log)
    if not match or not worker or match.start() >= log.find("catalog_start_v1"):
        return None
    state = match[1]
    offset, pre, delay, main_cpu, tail_cpu, process_cpu = map(int, match.groups()[2:])
    if (delay != handoff["dispatch_ms"]
            or offset != handoff["schedule_ms"] + sum(map(int, worker.groups()[:4]))
            or (pre == -1) != (state == "unseen") or pre > offset + delay
            or (pre == -1 and tail_cpu != -1) or (state == "deferred" and pre < offset)
            or (main_cpu >= 0 and tail_cpu > main_cpu)):
        return None
    # Equal milliseconds cannot establish ordering. An allowed pass does
    # not prove that the window actually presented a frame.
    phase = ("unseen" if pre < 0 else "before" if pre < offset
             else "same_ms" if pre == offset else "during")
    row = dict(state=state, phase=phase, worker_offset_ms=offset, dispatch_ms=delay)
    if match[2] is not None:
        if state == "deferred":
            return None
        row["reused"] = int(match[2])
    # A hardware frame callback can be unavailable independently of the
    # pre-draw observation. It is not a timestamp of physical display.
    if log.count("home_commit_v1") == 1:
        commit, ready = COMMIT.search(log), catalog_startup.READY.search(log)
        if (commit and ready and commit.start() > worker.end() and commit[1] == ready[4]
                and int(commit[2]) >= int(commit[1])):
            row.update(commit_ms=int(commit[2]), ready_to_commit_ms=int(commit[2])-int(commit[1]))
    if pre >= 0:
        row.update(pre_offset_ms=pre, pre_to_entry_ms=offset + delay - pre)
    for key, value in zip(COUNTERS, (main_cpu, tail_cpu, process_cpu)):
        if value >= 0:
            row[key] = value
    row.update(home_frame.details(log, handoff, row.get("ready_to_commit_ms"), row.get("reused")))
    return row


def summarize(samples):
    rows = [s for s in samples if s is not None]
    metrics = {}
    for key in METRICS:
        values = [s[key] for s in rows if key in s]
        if values:
            metrics[key] = dict(n=len(values), median=statistics.median(values))
    result = dict(observed=len(rows), expected=len(samples), metrics=metrics,
                  states=dict(Counter(s["state"] for s in rows)),
                  phases=dict(Counter(s["phase"] for s in rows)))
    reuse = [s["reused"] for s in rows if "reused" in s]
    if reuse:
        result["reuse"] = dict(observed=len(reuse), reused=sum(reuse))
    measured = [s for s in rows if "area_matches" in s]
    if measured:
        result["area"] = dict(observed=len(measured), matched=sum(s["area_matches"] for s in measured),
                              from_loading=sum(s["area_from_loading"] for s in measured))
    artwork = [s for s in rows if "folder_builds" in s]
    if artwork:
        result["folders"] = dict(observed=len(artwork), **{
            key: sum(s["folder_" + key] for s in artwork) for key in ("builds", "hits", "direct")})
    timed = [s for s in rows if "attempts" in s]
    if timed:
        result["scans"] = dict(observed=len(timed), retried=sum(s["attempts"] > 1 for s in timed),
                               discarded={k: sum(s[k] for s in timed) for k in home_frame.DISCARDS})
    offsets = [s["completion_to_callback_ms"] for s in rows if "completion_to_callback_ms" in s]
    if offsets:
        result["callback_order"] = dict(earlier=sum(t < 0 for t in offsets),
                                        same=sum(t == 0 for t in offsets),
                                        later=sum(t > 0 for t in offsets))
    return result


def compare(blocks):
    groups = {label: summarize([s.get("loading_frame") for b in blocks if b["label"] == label
                               for s in b["samples"]]) for label in ("A", "B")}
    return {"loading_frame": groups} if any(g["observed"] for g in groups.values()) else {}


def lines(summary):
    yield f"- Loading frame {summary['observed']}/{summary['expected']} valid cold samples."
    if "reuse" in summary:
        yield f"- Loading container reused {summary['reuse']['reused']}/{summary['reuse']['observed']}."
    if "area" in summary:
        area = summary["area"]
        yield f"- First desktop area {area['matched']}/{area['observed']} matched, {area['from_loading']} measured from loading."
    if "folders" in summary:
        counts = summary["folders"]
        yield (f"- Folder artwork in {counts['observed']}/{summary['expected']} frames: "
               f"{counts['builds']} built, {counts['hits']} reused, {counts['direct']} drawn directly.")
    if "scans" in summary:
        scans = summary["scans"]
        yield f"- Repeated initial scan {scans['retried']}/{scans['observed']}, discarded {scans['discarded']}."
    if "callback_order" in summary:
        yield f"- Callback relative to frame completion {summary['callback_order']}."
    for name in ("states", "phases"):
        counts = " ".join(f"{key}={n}" for key, n in sorted(summary[name].items()))
        if counts:
            yield f"- Loading {name} {counts}"
    for key, metric in summary["metrics"].items():
        yield f"- Loading {key} median {metric['median']} (n={metric['n']})."
