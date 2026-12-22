# SPDX-License-Identifier: GPL-3.0-only
"""Optional first desktop records for a single verified HOME launch."""
import re

import catalog_startup

NS_PER_MS = 1_000_000
MAX = (1 << 63) - 1
DISCARDS = ("stale", "gesture", "inactive", "failure")
STAGES = ("draw", "sync", "issue", "swap", "gpu")
FOLDER_FIELDS = ("builds", "hits", "direct", "bytes", "build_us")
METRICS = (*("folder_" + name for name in FOLDER_FIELDS), "area_from_loading", "area_matches", "height_delta_px",
           "attempts", "first_scan_ms", "retry_span_ms", "render_begin_ms",
           *DISCARDS, "pre_to_draw_ms", "draw_to_callback_ms", "frame_total_ms",
           "frame_start_lag_ms", "frame_drops", "completion_to_callback_ms",
           *("frame_" + stage + "_ms" for stage in STAGES))


def pattern(token, keys):
    return re.compile(r"\b" + token + " " + " ".join(
        name + r"=(-1|[0-9]{1,19})" for name in ("ready_ms", *keys)) + r"[ \t]*$", re.M)


AREA = re.compile(
    r"\bhome_area_v1 ready_ms=([0-9]{1,12}) loading=([01]) "
    r"planned=([1-9][0-9]{0,5})x([1-9][0-9]{0,5}) "
    r"actual=([1-9][0-9]{0,5})x([1-9][0-9]{0,5})[ \t]*$", re.M)
ATTEMPTS = pattern("catalog_attempts_v1", ("attempts", "first_ms", "last_ms", *DISCARDS))
DRAW = pattern("home_draw_v1", ("vsync_ns", "pre_ns", "draw_ns"))
FOLDERS = pattern("home_folders_v1", ("vsync_ns", *FOLDER_FIELDS))
CALLBACK = pattern("home_callback_v1", ("vsync_ns", "callback_ns"))
FRAME = pattern("home_frame_v1", ("vsync_ns", "intended_ns", "total_ns",
                                  *(k + "_ns" for k in STAGES), "drops"))


def unique(log, token, expression, ready_ms, start=0):
    if log.count(token) != 1:
        return None
    match = expression.search(log, start)
    if not match:
        return None
    ready, *values = map(int, match.groups())
    if ready == ready_ms and all(v < MAX for v in values):
        return values
    return None


def attempts(log, ready, handoff):
    catalog, reconcile, render, elapsed = map(int, ready.groups())
    row = unique(log, "catalog_attempts_v1", ATTEMPTS, elapsed)
    if not row or log.find("catalog_attempts_v1") >= log.find("catalog_start_v1"):
        return {}
    count, first, last, *discarded = row
    if (min(discarded) < 0 or count != 1 + sum(discarded) or first < 0 or first > last
            or (count == 1 and last != first)
            or last + catalog + reconcile + render + handoff.get("predraw_tail_ms", 0) > elapsed):
        return {}
    data = dict(attempts=count, first_scan_ms=first, retry_span_ms=last-first,
                **dict(zip(DISCARDS, discarded)))
    if "predraw_tail_ms" in handoff:
        data["render_begin_ms"] = elapsed - render - handoff["predraw_tail_ms"]
    return data


def folder_draws(log, elapsed, vsync, drawn):
    """Missing or inconsistent artwork data never invalidates the window observation."""
    if not vsync:
        return {}
    values = unique(log, "home_folders_v1", FOLDERS, elapsed, log.find("home_draw_v1"))
    if not values or values[0] != vsync or min(values) < 0:
        return {}
    _, builds, hits, direct, size, duration = values
    if (builds > 32 or size > 512 * 1024 or size < max(builds, int(hits > 0)) * 32 * 32 * 4
            or (not builds and duration) or drawn + duration * 1000 >= MAX
            or hits + direct + builds > (1 << 31) - 1):
        return {}
    return {"folder_" + key: v for key, v in zip(FOLDER_FIELDS, values[1:])}


def details(log, handoff, commit_gap, reused):
    """Only join metrics from the same frame. Ordering of UI messages may vary."""
    ready = catalog_startup.READY.search(log)
    worker = catalog_startup.WORKER.search(log)
    elapsed = int(ready[4])
    result = attempts(log, ready, handoff)
    area = unique(log, "home_area_v1", AREA, elapsed)
    if area and log.find("home_area_v1") < ready.start() and (not area[0] or reused == 1):
        loading, width, height, actual_w, actual_h = area
        result.update(area_from_loading=loading, area_matches=int((width, height) == (actual_w, actual_h)),
                      height_delta_px=actual_h-height)
    draw = unique(log, "home_draw_v1", DRAW, elapsed, worker.end())
    if not draw:
        return result
    vsync, pre, drawn = draw
    if not (0 <= vsync <= pre <= drawn and pre > 0):
        return result
    result["pre_to_draw_ms"] = (drawn-pre) / NS_PER_MS
    result.update(folder_draws(log, elapsed, vsync, drawn))
    cb = unique(log, "home_callback_v1", CALLBACK, elapsed, worker.end())
    # The independent elapsedRealtime record is rounded down at both ends.
    # Exclude mismatched clocks (e.g. suspend) from the high-resolution join.
    callback = None
    if (cb and cb[0] == vsync and cb[1] >= drawn and commit_gap is not None
            and abs(cb[1] - pre - commit_gap * NS_PER_MS) <= 2 * NS_PER_MS):
        callback = cb[1]
        result["draw_to_callback_ms"] = (callback-drawn) / NS_PER_MS

    frame = unique(log, "home_frame_v1", FRAME, elapsed, worker.end())
    if not frame or vsync == 0 or frame[0] != vsync:
        return result
    _, intended, total, *stages, drops = frame
    if (not 0 < intended <= vsync or total <= 0 or drops < 0
            or not drawn <= intended + total < MAX):
        return result
    if drawn + result.get("folder_build_us", 0) * 1000 > intended + total:
        for field in FOLDER_FIELDS:
            result.pop("folder_" + field, None)
    result.update(frame_total_ms=total / NS_PER_MS, frame_drops=drops,
                  frame_start_lag_ms=(vsync-intended) / NS_PER_MS)
    for name, duration in zip(STAGES, stages):
        if 0 <= duration <= total:
            result["frame_" + name + "_ms"] = duration / NS_PER_MS
    # FrameMetrics can include GPU completion after submission. Keep the
    # signed difference, never clamp an earlier callback to a zero delay.
    if callback is not None:
        result["completion_to_callback_ms"] = (callback - intended - total) / NS_PER_MS
    return result
