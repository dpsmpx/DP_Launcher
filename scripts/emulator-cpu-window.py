#!/usr/bin/env python3
"""Read app-process CPU counters on the disposable debug emulator, not battery/system CPU."""
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time

PACKAGE = "com.dpsmpx.dplauncher"
PHASES = ("foreground_idle", "background_idle")
DURATION = 30


def parse_stat(raw):
    # comm can contain spaces and closing parentheses; fields after its last ')' are numeric.
    match = re.fullmatch(r"([1-9]\d*) \((.*)\) (.+)", raw.strip())
    if not match:
        raise ValueError("invalid proc stat")
    fields = match[3].split()
    if len(fields) < 20:
        raise ValueError("truncated proc stat")
    pid, user, system, start = int(match[1]), int(fields[11]), int(fields[12]), int(fields[19])
    if min(user, system) < 0 or start <= 0:
        raise ValueError("invalid CPU counters")
    return dict(pid=pid, user_ticks=user, system_ticks=system, start_ticks=start)


def delta(before, after, hz=None):
    if (before["pid"], before["start_ticks"]) != (after["pid"], after["start_ticks"]):
        raise ValueError("process identity changed")
    user = after["user_ticks"] - before["user_ticks"]
    system = after["system_ticks"] - before["system_ticks"]
    elapsed = after["host_ns"] - before["host_ns"]
    uncertainty = before["read_ns"] + after["read_ns"]
    if min(user, system) < 0 or elapsed <= 0 or uncertainty >= elapsed:
        raise ValueError("invalid counter delta or observation interval")
    result = dict(user_ticks=user, system_ticks=system, total_ticks=user+system,
                  elapsed_host_ns=elapsed, read_uncertainty_bound_ns=uncertainty)
    if isinstance(hz, int) and not isinstance(hz, bool) and 0 < hz <= 100000:
        result.update(clock_ticks_per_second=hz, process_cpu_ms=(user+system)*1000/hz,
                      mean_one_core_percent=(user+system)*1e11/(hz*elapsed))
    return result


def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True,
                          text=True, timeout=15).stdout.strip()


def pid():
    value = adb("shell", "pidof", PACKAGE)
    if not re.fullmatch(r"[1-9]\d*", value):
        raise ValueError("missing or ambiguous app PID")
    return int(value)


def snapshot():
    first = pid()
    start = time.monotonic_ns()
    raw = adb("shell", "run-as", PACKAGE, "cat", f"/proc/{first}/stat")
    end = time.monotonic_ns()
    record = parse_stat(raw)
    if record["pid"] != first or pid() != first:
        raise ValueError("PID changed during observation")
    record.update(host_ns=(start+end)//2, read_ns=end-start, raw_stat=raw)
    return record


def observe(phase):
    report = dict(schema=1, phase=phase, nominal_seconds=DURATION, status="unavailable")
    try:
        if os.environ.get("DP_DISPOSABLE_EMULATOR") != "true" or not adb("get-serialno").startswith("emulator-"):
            raise ValueError("not an explicit disposable emulator")
        if adb("shell", "getprop", "ro.kernel.qemu") != "1" and adb("shell", "getprop", "ro.boot.qemu") != "1":
            raise ValueError("not a QEMU device")
        hz = None
        try:
            candidate = int(adb("shell", "getconf", "CLK_TCK"))
            if 0 < candidate <= 100000:
                hz = candidate
        except (ValueError, OSError, subprocess.SubprocessError):
            pass
        report["before"] = snapshot()
        time.sleep(DURATION)
        report["after"] = snapshot()
        report["delta"] = delta(report["before"], report["after"], hz)
        report["status"] = "observed"
    except (ValueError, OSError, subprocess.SubprocessError) as error:
        report["reason"] = str(error)[:500]
    return report


def summary(directory):
    lines = []
    for phase in PHASES:
        path = directory / f"cpu-{phase}.json"
        if not path.exists():
            continue
        try:
            data = json.loads(path.read_text())
            if data.get("schema") != 1 or data.get("phase") != phase or data.get("status") != "observed":
                raise ValueError("unavailable observation")
            recorded = data["delta"]
            current = delta(data["before"], data["after"], recorded.get("clock_ticks_per_second"))
            if current != recorded:
                raise ValueError("inconsistent observation")
            seconds = current["elapsed_host_ns"]/1e9
            line = f"- App-process CPU {phase}: {current['total_ticks']} ticks over {seconds:.3f} host seconds (same PID/start time)."
            if "process_cpu_ms" in current:
                line += f" {current['process_cpu_ms']:.2f} CPU ms; {current['mean_one_core_percent']:.3f}% of one core."
            else:
                line += " CLK_TCK unavailable; no conversion."
            lines.append(line)
        except (ValueError, KeyError, TypeError, OSError):
            lines.append(f"- App-process CPU {phase}: unavailable; see raw report.")
    if lines:
        lines.append("CPU windows are app-process counters, not system/codec CPU or energy; host interval includes ADB timing uncertainty. Scenario follows successful activity start; foreground focus is not independently verified.")
    return lines


def main():
    if len(sys.argv) != 3 or sys.argv[2] not in PHASES:
        raise SystemExit("usage: emulator-cpu-window.py REPORT_DIR foreground_idle|background_idle")
    directory = Path(sys.argv[1])
    phase = sys.argv[2]
    result = observe(phase)
    (directory / f"cpu-{phase}.json").write_text(json.dumps(result, indent=2)+"\n")
    print(f"DP_EMULATOR_CPU {phase} {result['status']}")


if __name__ == "__main__":
    main()
