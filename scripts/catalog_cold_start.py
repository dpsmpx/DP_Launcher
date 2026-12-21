#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Cold HOME before, during and after a real installed-catalog trial."""
import hashlib
import json
import os
from pathlib import Path
import re
import statistics
import subprocess
import sys
import tempfile

import catalog_startup
import emulator_launch as device
import loading_frame

PHASES = ("baseline", "installed", "recovered")
PREFIX = device.PACKAGE + ".qascale."
APK = Path("app/build/outputs/apk/debug/app-debug.apk")
SAMPLES = 3


def population(root, run_id, phase, count):
    """Use the exact, separately checked LauncherApps population, not a constant."""
    lines = (root / f"{phase}-records.txt").read_text().splitlines()
    pattern = re.compile(rf"\brun_id={run_id} phase={phase} sample=([123]) "
                         rf"fixture_packages={count} personal_packages=([1-9][0-9]*) ")
    records = [pattern.search(line) for line in lines]
    if (len(records) != 3 or not all(records) or sorted(m[1] for m in records) != list("123")
            or len({m[2] for m in records}) != 1 or int(records[0][2]) < count):
        raise ValueError("ambiguous or changing reference population")
    return int(records[0][2])


def check_device(serial, count):
    device.require_disposable(serial)
    if device.output("shell", "am", "get-current-user") != "0":
        raise ValueError("primary user required")
    packages = device.output("shell", "pm", "list", "packages", "--user", "0").splitlines()
    actual = sorted(line for line in packages if line.startswith("package:" + PREFIX))
    if ("package:" + device.PACKAGE not in packages or
            actual != [f"package:{PREFIX}p{i:04d}" for i in range(1, count + 1)]):
        raise ValueError("wrong installed fixture set or missing launcher")


def verify_apk(directory, identity, sdk):
    remote = device.installed_path(directory, identity)
    if sdk >= 29:
        device.verify_install(remote, directory, identity)
    else:
        # Older images need not provide toybox sha256sum. Read binary bytes
        # without PTY translation or buffering a whole debug APK in memory.
        with tempfile.TemporaryFile() as stream:
            subprocess.run(["adb", "exec-out", "cat", remote], stdout=stream, check=True, timeout=120)
            size = stream.tell()
            stream.seek(0)
            digest = hashlib.file_digest(stream, "sha256").hexdigest()
        if size != identity["bytes"] or digest != identity["sha256"]:
            raise ValueError("installed APK does not match local debug APK")
        (directory / "installed-sha256.txt").write_text(digest + "\n")
    return remote


def validate_sample(sample, raw_log, expected, code):
    for key in ("category_projected_apps", "category_packages"):
        values = re.findall(rf"\b{key}=([0-9]+)\b", raw_log)
        if values != [str(expected)]:
            raise ValueError(f"{key} does not match the scanned personal catalog")
    if not sample["catalog_start"] or not sample["loading_frame"]:
        raise ValueError("missing or inconsistent startup handoff")
    if sample["loading_frame"].get("reused") not in (0, 1):
        raise ValueError("missing loading container record")
    if code >= 232 and not sample["loading_frame"].get("attempts"):
        raise ValueError("missing or inconsistent initial catalog attempts")


def summarize(samples):
    if len(samples) != SAMPLES or len({s["pid"] for s in samples}) != SAMPLES:
        raise ValueError("incomplete cold series or reused process")
    return dict(n=len(samples), ready_ms=statistics.median(s["ready_ms"] for s in samples),
                host_wall_ms=statistics.median(s["host_wall_ns"] for s in samples) / 1e6,
                pss_kib=statistics.median(s["pss_kib"] for s in samples),
                inconsistent_am=sum(not s["total_time_consistent"] for s in samples),
                phases=device.phase_summary(samples),
                catalog=catalog_startup.summarize([s["catalog_start"] for s in samples]),
                loading=loading_frame.summarize([s["loading_frame"] for s in samples]))


def collect(root, phase, scale, code):
    run_id = (root / "run-id.txt").read_text().strip()
    if (not re.fullmatch(r"[a-zA-Z0-9]{1,64}", run_id) or phase not in PHASES
            or scale not in (50, 200, 500, 2000) or code <= 0):
        raise ValueError("invalid catalog trial")
    count = scale if phase == "installed" else 0
    size = population(root, run_id, phase, count)
    serial = os.environ.get("ANDROID_SERIAL")
    if not serial:
        raise ValueError("missing pinned emulator")
    check_device(serial, count)
    sdk = int(device.output("shell", "getprop", "ro.build.version.sdk"))
    if sdk < 26:
        raise ValueError("unsupported Android version")
    identity = dict(version_code=code, bytes=APK.stat().st_size, sha256=device.digest(APK))
    inputs = dict(run_id=run_id, serial=serial, sdk=sdk, scale=scale, apk=identity,
                  fingerprint=device.output("shell", "getprop", "ro.build.fingerprint"))
    directory = root / ("cold-" + run_id) / phase
    directory.mkdir(parents=True, exist_ok=False)
    path = root / "cold-start.json"
    if phase == "baseline":
        report = dict(inputs=inputs, status="incomplete", phases={})
    else:
        report = json.loads(path.read_text())
        if (report["inputs"] != inputs or report["status"] != "incomplete" or
                list(report["phases"]) != list(PHASES[:PHASES.index(phase)]) or
                any("summary" not in p for p in report["phases"].values()) or
                report["phases"]["baseline"]["personal_packages"] + count != size):
            raise ValueError("catalog, device, build or prior measurements changed")
    block = dict(fixture_packages=count, personal_packages=size, samples=[])
    report["phases"][phase] = block

    def save():
        pending = path.with_suffix(".tmp")
        pending.write_text(json.dumps(report, indent=2) + "\n")
        pending.replace(path)

    save()
    try:
        remote = verify_apk(directory, identity, sdk)
        # Reconcile package changes once. Only subsequent explicit MAIN
        # launches enter the medians. No instrumentation runs in this process.
        block["prime"] = device.launch(directory, "prime", prime=True)
        save()
        for i in range(1, SAMPLES + 1):
            name = f"cold-{i}"
            sample = device.launch(directory, name)
            validate_sample(sample, (directory / f"{name}-logcat.txt").read_text(), size, code)
            block["samples"].append(sample)
            save()
        check_device(serial, count)
        if device.installed_path(directory, identity) != remote:
            raise ValueError("launcher replaced during trial")
        # No package refreshes should be running while the host changes the catalog.
        device.adb("shell", "am", "force-stop", device.PACKAGE)
        if device.pid() is not None:
            raise ValueError("launcher still running before catalog change")
        block["summary"] = summarize(block["samples"])
        if phase == "recovered":
            report["status"] = "observed"
        save()
    except Exception as error:
        block["error"] = device.failure_detail(error)
        save()
        raise
    summary = block["summary"]
    dispatch = summary["catalog"]["metrics"]["dispatch_ms"]["median"]
    for line in loading_frame.lines(summary["loading"]):
        print(f"Cold HOME {phase} {line}")
    print(f"Cold HOME {phase} +{count} APKs, {size} packages, n={SAMPLES}, "
          f"ready {summary['ready_ms']} ms, dispatch {dispatch} ms, "
          f"host {summary['host_wall_ms']:.2f} ms, PSS {summary['pss_kib']} KiB")


if __name__ == "__main__":
    if len(sys.argv) != 5:
        raise SystemExit("usage: catalog_cold_start.py DIRECTORY PHASE SCALE VERSION_CODE")
    collect(Path(sys.argv[1]), sys.argv[2], int(sys.argv[3]), int(sys.argv[4]))
