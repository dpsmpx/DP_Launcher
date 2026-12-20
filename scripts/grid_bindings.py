# SPDX-License-Identifier: GPL-3.0-only
"""Join test-only getView totals to their own window observation intervals."""
import re

PHASES = ("desktop_bind", "folder_bind", "folder_forward", "folder_back")
FIELDS = ("steps", "from", "first", "last", "attached", "count", "calls", "reused", "icons", "wall_ns")
RECORD = re.compile(
    r"\bDP_GRID_BIND scenario=(\w+) "
    + " ".join(k + r"=([0-9]{1,14})" for k in FIELDS)
    + r" cpu_ns=(-1|[0-9]{1,14})\s*$"
)


def parse(text):
    rows = {}
    for phase in PHASES:
        token = re.compile(r"\bDP_GRID_BIND scenario=" + phase + r"\b")
        if len(token.findall(text)) != 1:
            continue
        line = next(line for line in text.splitlines() if token.search(line))
        match = RECORD.search(line)
        if not match or match[1] != phase:
            continue
        row = dict(zip(FIELDS + ("cpu_ns",), map(int, match.groups()[1:])))
        if (row["calls"] == 0 or row["wall_ns"] == 0 or row["icons"] > row["calls"]
                or row["reused"] > row["calls"] or row["from"] >= row["count"]
                or not 0 < row["attached"] < row["count"] or row["last"] >= row["count"]
                or row["last"] - row["first"] + 1 != row["attached"]):
            continue
        if phase != "desktop_bind" and (row["count"] < 2000 or row["attached"] > 128
                                        or row["icons"] != row["calls"] or row["last"] >= 2000):
            continue
        if phase.endswith("_bind"):
            if row["steps"] != 0 or row["first"] != 0:
                continue
        else:
            previous = rows.get("folder_bind" if phase == "folder_forward" else "folder_forward")
            if (not previous or row["steps"] != 24 or row["count"] != previous["count"]
                    or row["from"] != previous["first"]
                    or (phase == "folder_forward" and row["first"] <= row["from"])
                    or (phase == "folder_back" and row["first"] != 0)):
                continue
        if row["cpu_ns"] == -1:
            del row["cpu_ns"]
        rows[phase] = row
    return rows


def summary(text, intervals, draws, coverage):
    """Keep the binding evidence independent of missing or dropped frame callbacks."""
    rows = parse(text)
    result = []
    for phase in PHASES:
        row = rows.get(phase)
        elapsed = intervals.get(phase, 0)
        if not row or row["wall_ns"] > elapsed:
            result.append(f"- Grid {phase} has no unique valid binding interval.")
            continue
        calls = row["calls"]
        cpu = f"{row['cpu_ns']/calls/1000:.2f} us" if "cpu_ns" in row else "unavailable"
        callbacks, stable = draws.get(phase, (0, False))
        state = coverage[phase]
        if state == "observed" and not (callbacks and stable):
            state = "draw observation incomplete"
        result.append(f"- Grid {phase} ({row['steps']} scroll steps, first slot {row['from']} → {row['first']}) "
                      f"bound {calls} cells ({row['icons']} icons, {row['reused']} reused). "
                      f"Mean getView wall {row['wall_ns']/calls/1000:.2f} us, UI CPU {cpu}. "
                      f"Frame coverage {state}.")
    return result
