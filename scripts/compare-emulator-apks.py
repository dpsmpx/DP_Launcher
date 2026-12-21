#!/usr/bin/env python3
"""Same-emulator startup comparison using historical debug APKs, never a user's device."""
import desktop_render
import catalog_startup
import loading_frame
import hashlib
import json
import os
from pathlib import Path
import re
import statistics
import subprocess
import sys
import time

PACKAGE = "com.dpsmpx.dplauncher"
COMPONENT = PACKAGE + "/.HomeActivity"
CYCLE_ORDERS = (("A", "B", "B", "A"), ("B", "A", "A", "B"))
ORDER = tuple(label for cycle in CYCLE_ORDERS for label in cycle)
SAMPLES = 3
EXPECTED = {
    "A": (214, 55996484, "9456b8d49a780b87108ce82653be8ee8a01cfdba68a6e534731b65a4d9379f46"),
    "B": (229, 56056720, "7efb0c01c33278ef01ae1c2b44bf0e227e216a99c8374a8dac259be2a5ed539e"),
}


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def expected_builds(candidate):
    """Default to the two historical pins. The opt-in CI job supplies a build output."""
    if candidate == "":
        return EXPECTED
    match = re.fullmatch(r"current:([1-9][0-9]{0,9}):([1-9][0-9]{0,9}):([a-f0-9]{64})", candidate)
    if not match or not EXPECTED["B"][0] < int(match[1]) <= 2147483647:
        raise ValueError("invalid current build identity")
    return {"A": EXPECTED["B"], "B": (int(match[1]), int(match[2]), match[3])}


def validate_apk(path, label, expected=EXPECTED):
    code, size, expected_hash = expected[label]
    actual = digest(path)
    if path.stat().st_size != size or actual != expected_hash:
        raise ValueError(f"{label}: wrong APK size or digest")
    return dict(version_code=code, bytes=size, sha256=actual)


def adb(*args, timeout=60, check=True):
    return subprocess.run(["adb", *args], check=check, capture_output=True,
                          text=True, timeout=timeout)


def output(*args, **kwargs):
    return adb(*args, **kwargs).stdout.strip()


def require_disposable(expected_serial=None):
    if os.environ.get("DP_DISPOSABLE_EMULATOR") != "true":
        raise ValueError("explicit disposable flag required")
    serial = output("get-serialno")
    if not re.fullmatch(r"emulator-\d+", serial):
        raise ValueError("not a single emulator")
    if expected_serial is not None and serial != expected_serial:
        raise ValueError("emulator changed during comparison")
    if output("shell", "getprop", "ro.kernel.qemu") != "1" and output("shell", "getprop", "ro.boot.qemu") != "1":
        raise ValueError("not QEMU")
    # Pin all later calls, even if another device is connected.
    os.environ["ANDROID_SERIAL"] = serial
    return serial


def installed():
    lines = output("shell", "pm", "list", "packages", "--user", "0").splitlines()
    return "package:"+PACKAGE in (line.strip() for line in lines)


def pid():
    result = adb("shell", "pidof", PACKAGE, check=False)
    raw = result.stdout.strip()
    if result.returncode == 1 and not raw:
        return None
    if result.returncode != 0 or not re.fullmatch(r"[1-9]\d*", raw):
        raise ValueError("ambiguous app PID")
    return int(raw)


def field(text, key):
    values = re.findall(r"^"+re.escape(key)+r":\s*(\S+)\s*$", text, re.MULTILINE)
    return values[0] if len(values) == 1 else None


def ready_value(log):
    values = re.findall(r"\bready_pre_draw_ms=(\d+)\b", log)
    return int(values[0]) if len(values) == 1 and int(values[0]) > 0 else None



# All timings are diagnostic, not an additive decomposition of ready time.
PHASE_GROUPS = (
    ("startup_storage_ms", "startup_initial_ui_ms", "startup_catalog_ms",
     "startup_reconcile_ms", "startup_render_ms", "ready_pre_draw_ms"),
    ("catalog_pack_ms", "catalog_scan_ms", "catalog_metadata_ms",
     "catalog_usage_ms", "catalog_ui_queue_ms"),
    ("category_lookup_ms", "category_open_ms", "category_sql_ms", "category_projection_ms"),
    ("category_label_ms", "category_group_ms"),
    ("startup_update_history_ms", "startup_pin_ms", "startup_backup_schedule_ms",
     "startup_first_resume_ms"),
)
PHASE_KEYS = tuple(key for group in PHASE_GROUPS for key in group)


def phase_values(log):
    """Require one complete record per group; duplicate/partial/negative group is unavailable."""
    lines = log.splitlines()
    result = {}
    for group in PHASE_GROUPS:
        matching = [line for line in lines if re.search(r"\b"+group[0]+r"=",line)]
        if len(matching) != 1:
            continue
        row = {}
        for key in group:
            values = re.findall(r"\b"+key+r"=(-?\d+)\b",matching[0])
            if len(values) != 1 or int(values[0]) < 0:
                break
            row[key] = int(values[0])
        else:
            result.update(row)
    return result


def phase_summary(samples):
    result = {}
    for key in PHASE_KEYS:
        values = [sample.get("phases",{}).get(key) for sample in samples]
        valid = [value for value in values if isinstance(value,int) and not isinstance(value,bool) and value >= 0]
        if valid:
            result[key] = dict(n=len(valid),median_ms=statistics.median(valid))
    return result


def total_pss(text):
    # TOTAL PSS (new Android) or TOTAL first column (old Android).
    for pattern in (r"\bTOTAL PSS:\s*(\d+)", r"^\s*TOTAL\s+(\d+)\s+"):
        found = re.findall(pattern, text, re.MULTILINE)
        if len(found) == 1 and int(found[0]) > 0:
            return int(found[0])
    return None


def failure_detail(error):
    detail = str(error)[:700]
    if isinstance(error, subprocess.CalledProcessError) and error.stderr:
        detail += " | " + " ".join(error.stderr.split())[:290]
    return detail


def installed_path(directory, identity):
    package_info = output("shell", "dumpsys", "package", PACKAGE)
    if not (directory/"package.txt").exists():
        (directory/"package.txt").write_text(package_info+"\n")
    code = re.search(r"\bversionCode=(\d+)\b", package_info)
    if not code or int(code[1]) != identity["version_code"]:
        raise ValueError("installed version mismatch")
    paths = output("shell", "pm", "path", PACKAGE).splitlines()
    # adb shell joins its arguments into a shell command. Only accept one
    # absolute base APK in the API 35 package directory, with literal segments.
    if len(paths) != 1 or not re.fullmatch(
            r"package:/data/app/(?:[\w~][\w~.+=-]*/)+base\.apk", paths[0], re.ASCII):
        raise ValueError("expected one installed APK")
    return paths[0].removeprefix("package:")


def verify_install(remote, directory, identity):
    # Hash the actual installed bytes on the disposable emulator. Transferring
    # eight complete APKs over adb sync is unnecessary and failed mid-series.
    size = output("shell", "toybox", "stat", "-c", "%s", remote)
    if size != str(identity["bytes"]):
        raise ValueError("installed APK size mismatch")
    raw = output("shell", "toybox", "sha256sum", remote, timeout=120)
    (directory/"installed-sha256sum.txt").write_text(raw+"\n")
    record = re.fullmatch(r"([0-9a-f]{64})[ \t]+" + re.escape(remote), raw)
    if not record or record[1] != identity["sha256"]:
        raise ValueError("installed APK hash mismatch")
    (directory/"installed-sha256.txt").write_text(record[1]+"\n")


def remove_owned_installation(serial, directory, identity, remote):
    require_disposable(serial)
    require_api35()
    if remote is None or installed_path(directory, identity) != remote:
        raise ValueError("refusing cleanup of changed installation")
    removed = output("uninstall", PACKAGE, timeout=120)
    if not removed or removed.splitlines()[-1].strip() != "Success":
        raise ValueError("failed to remove owned test installation")


def launch(directory, name, prime=False):
    adb("shell", "am", "force-stop", PACKAGE)
    if pid() is not None:
        raise ValueError("process did not stop")
    start = time.monotonic_ns()
    # First launch explicitly bypasses onboarding on this empty disposable instance;
    # normal MAIN cold launches follow only after successful ready pre-draw.
    action = PACKAGE+".QA_BENCHMARK" if prime else "android.intent.action.MAIN"
    result = adb("shell", "am", "start", "-W", "-a", action, "-n", COMPONENT, timeout=120)
    wall = time.monotonic_ns()-start
    (directory/f"{name}-am.txt").write_text(result.stdout)
    (directory/f"{name}-stderr.txt").write_text(result.stderr)
    if field(result.stdout, "Status") != "ok":
        raise ValueError("am start not successful")
    process = pid()
    if process is None:
        raise ValueError("no app process after launch")
    deadline = time.monotonic()+(120 if prime else 30)
    log = ""
    ready = None
    while time.monotonic() < deadline:
        if pid() != process:
            raise ValueError("PID changed before ready")
        log = output("logcat", "-d", "--pid", str(process), "-s", "DPLauncherPerf:I", "*:S")
        ready = ready_value(log)
        if ready is not None:
            break
        if len(re.findall(r"\bready_pre_draw_ms=\d+\b", log)) > 1:
            raise ValueError("ambiguous readiness marker")
        time.sleep(1)
    if ready is not None and pid() == process:
        # The catalog and optional tail lines are logged just after readiness.
        # Re-read after the existing settle below to avoid racing the writer.
        time.sleep(2)
        log = output("logcat", "-d", "--pid", str(process), "-s", "DPLauncherPerf:I", "*:S")
    (directory/f"{name}-logcat.txt").write_text(log+"\n")
    if ready is None or ready_value(log) != ready or pid() != process:
        raise ValueError("no unique stable-PID ready marker")
    # Preserve am's raw timers; independent wall clock is not presentation latency.
    mem = output("shell", "dumpsys", "meminfo", str(process))
    (directory/f"{name}-meminfo.txt").write_text(mem+"\n")
    pss = total_pss(mem)
    if pid() != process or pss is None:
        raise ValueError("no stable-PID PSS")
    raw_total = field(result.stdout, "TotalTime")
    total = int(raw_total) if raw_total and raw_total.isdigit() else None
    handoff = catalog_startup.parse(log, ready)
    return dict(pid=process, ready_ms=ready, host_wall_ns=wall,
                total_time_ms=total, pss_kib=pss, phases=phase_values(log),
                catalog_start=handoff, loading_frame=loading_frame.parse(log, handoff),
                desktop_render=desktop_render.parse(log, ready),
                total_time_consistent=total is not None and 0 < total <= wall/1e6+100)


def summarize(blocks, order=ORDER):
    if order != ORDER and order not in CYCLE_ORDERS:
        raise ValueError("unsupported comparison order")
    if tuple(b["label"] for b in blocks) != order:
        raise ValueError("incomplete or misordered blocks")
    if any(len(b["samples"]) != SAMPLES for b in blocks):
        raise ValueError("incomplete sample series")
    groups = {}
    for label in ("A", "B"):
        samples = [s for b in blocks if b["label"] == label for s in b["samples"]]
        for s in samples:
            if any(not isinstance(s.get(k), int) or isinstance(s[k], bool) or s[k] <= 0
                   for k in ("ready_ms","host_wall_ns","pss_kib")):
                raise ValueError("invalid measured sample")
        groups[label] = dict(n=len(samples),
            ready_median_ms=statistics.median(s["ready_ms"] for s in samples),
            host_wall_median_ms=statistics.median(s["host_wall_ns"] for s in samples)/1e6,
            pss_median_kib=statistics.median(s["pss_kib"] for s in samples),
            inconsistent_am=sum(not s["total_time_consistent"] for s in samples),
            phases=phase_summary(samples))
    return groups


def block_medians(blocks):
    """Expose block-level drift instead of hiding it in pooled medians."""
    return [dict(label=b["label"], index=i+1,
                 ready_ms=statistics.median(s["ready_ms"] for s in b["samples"]),
                 pss_kib=statistics.median(s["pss_kib"] for s in b["samples"]),
                 host_wall_ms=statistics.median(s["host_wall_ns"] for s in b["samples"])/1e6)
            for i,b in enumerate(blocks)]


def adjacent_comparisons(blocks):
    """Compare local block medians, always B minus A regardless of run order."""
    groups = summarize(blocks)
    medians = block_medians(blocks)
    keys = ["ready_ms", "host_wall_ms", "pss_kib"]
    complete = phase_deltas(groups)
    for key in ("startup_render_ms", "startup_first_resume_ms"):
        if key in complete:
            keys.append(key)
            for block, row in zip(blocks, medians):
                row[key] = statistics.median(s["phases"][key] for s in block["samples"])
    pairs = []
    for i in range(0, len(medians), 2):
        first, second = medians[i:i+2]
        order = first["label"] + second["label"]
        a, b = (first, second) if order == "AB" else (second, first)
        pairs.append(dict(order=order, block_indices=[i+1, i+2],
                          difference={k: b[k]-a[k] for k in keys}))
    summary = {}
    for key in keys:
        by_order = {order: [p["difference"][key] for p in pairs if p["order"] == order]
                    for order in ("AB", "BA")}
        if any(len(values) != 2 for values in by_order.values()):
            raise ValueError("unbalanced adjacent pairs")
        ab, ba = (statistics.mean(by_order[order]) for order in ("AB", "BA"))
        values = by_order["AB"] + by_order["BA"]
        summary[key] = dict(ab_mean=ab, ba_mean=ba, balanced_mean=(ab+ba)/2,
                            order_gap=ab-ba, minimum=min(values), maximum=max(values),
                            higher=sum(v > 0 for v in values), lower=sum(v < 0 for v in values),
                            equal=values.count(0))
    return dict(pairs=pairs, summary=summary)


def phase_deltas(groups):
    """Only compare complete phases in this summary; zero baseline has no percent."""
    result = {}
    for key in PHASE_KEYS:
        a = groups["A"]["phases"].get(key)
        b = groups["B"]["phases"].get(key)
        if not a or not b or a["n"] != groups["A"]["n"] or b["n"] != groups["B"]["n"]:
            continue
        baseline, candidate = a["median_ms"], b["median_ms"]
        result[key] = dict(baseline=baseline, candidate=candidate,
                           difference=candidate-baseline,
                           percent=(candidate-baseline)*100/baseline if baseline else None)
    return result


def comparison_delta(groups, identities):
    """Report observed differences, not statistical significance or a pass threshold."""
    pairs = {
        "apk_bytes": (identities["A"]["bytes"], identities["B"]["bytes"]),
        **{key: (groups["A"][key], groups["B"][key])
           for key in ("ready_median_ms", "host_wall_median_ms", "pss_median_kib")},
    }
    result = {}
    for key, (baseline, candidate) in pairs.items():
        if any(not isinstance(value, (int, float)) or isinstance(value, bool) or
               not (0 < value < float("inf")) for value in (baseline, candidate)):
            raise ValueError("invalid comparison metric: "+key)
        result[key] = dict(baseline=baseline, candidate=candidate,
                           difference=candidate-baseline,
                           percent=(candidate-baseline)*100/baseline)
    return result


def render_comparison(blocks):
    """Called after summarize() has validated the full run or cycle."""
    pair = {label: desktop_render.summarize([sample.get("desktop_render")
            for block in blocks if block["label"] == label for sample in block["samples"]])
            for label in ("A", "B")}
    return dict(desktop_render=pair, render_deltas=desktop_render.deltas(pair))


def cycle_comparisons(blocks, identities):
    """Retain order-specific results separately from the pooled 12+12 samples."""
    summarize(blocks)  # Reject a partial or misordered run before publishing any cycle.
    cycles = []
    offset = 0
    for order in CYCLE_ORDERS:
        end = offset + len(order)
        groups = summarize(blocks[offset:end], order)
        cycles.append(dict(order=list(order), block_indices=list(range(offset+1,end+1)),
            summary=groups, delta=comparison_delta(groups, identities),
            phase_deltas=phase_deltas(groups), **render_comparison(blocks[offset:end]),
            **catalog_startup.compare(blocks[offset:end]), **loading_frame.compare(blocks[offset:end])))
        offset = end
    return cycles


def cycle_agreement(cycles):
    """Describe direction across both orders, not significance or a release gate."""
    if tuple(tuple(cycle["order"]) for cycle in cycles) != CYCLE_ORDERS:
        raise ValueError("incomplete or misordered cycle comparisons")
    result = {}
    for key in ("ready_median_ms", "host_wall_median_ms", "pss_median_kib"):
        differences = [cycle["delta"][key]["difference"] for cycle in cycles]
        if all(value > 0 for value in differences):
            direction = "higher_in_both"
        elif all(value < 0 for value in differences):
            direction = "lower_in_both"
        elif all(value == 0 for value in differences):
            direction = "equal_in_both"
        else:
            direction = "mixed_or_tied"
        result[key] = dict(direction=direction, differences=differences)
    return result


def require_api35():
    sdk = output("shell", "getprop", "ro.build.version.sdk")
    if sdk != "35":
        raise ValueError("expected disposable API35 emulator")
    return sdk


def main():
    if len(sys.argv) != 4:
        raise SystemExit("usage: compare-emulator-apks.py A.apk B.apk NEW_REPORT_DIR")
    apks = dict(zip(("A","B"),map(Path,sys.argv[1:3])))
    root = Path(sys.argv[3])
    root.mkdir(parents=True, exist_ok=False)
    expected = expected_builds(os.environ.get("DP_COMPARE_CANDIDATE", ""))
    identities = {label:validate_apk(path,label,expected) for label,path in apks.items()}
    print("DP_PAIRED_STARTUP_INPUTS "+json.dumps(identities,sort_keys=True))
    serial = require_disposable()
    sdk = require_api35()
    if installed():
        raise ValueError("refusing emulator with pre-existing DP Launcher")
    report = dict(schema=2, serial=serial, fingerprint=output("shell","getprop","ro.build.fingerprint"),
                  sdk=sdk, host_cpu_count=os.cpu_count(),
                  apks=identities, order=list(ORDER), cycle_orders=[list(cycle) for cycle in CYCLE_ORDERS],
                  samples_per_block=SAMPLES, blocks=[], status="incomplete")
    path = root/"comparison.json"
    def save():
        path.write_text(json.dumps(report,indent=2)+"\n")
    save()
    try:
        for index,label in enumerate(ORDER,1):
            if installed():
                raise ValueError("unexpected pre-existing package before block")
            directory = root/f"{index}-{label}"
            directory.mkdir()
            # Uninstall only the package this script successfully installed on the
            # originally empty disposable emulator, never use pm clear.
            owned = False
            remote = None
            try:
                result = output("install", str(apks[label]), timeout=120)
                if not result or result.splitlines()[-1].strip() != "Success":
                    raise ValueError("install unsuccessful")
                owned = True
                remote = installed_path(directory, identities[label])
                verify_install(remote, directory, identities[label])
                block = dict(label=label, index=index, prime=launch(directory,"prime",prime=True), samples=[])
                report["blocks"].append(block)
                save()
                for sample in range(1,SAMPLES+1):
                    block["samples"].append(launch(directory,f"cold-{sample}"))
                    save()
            except Exception as error:
                report["error"] = failure_detail(error)
                save()
                raise
            finally:
                if owned:
                    try:
                        remove_owned_installation(serial, directory, identities[label], remote)
                    except Exception as cleanup:
                        if "error" not in report:
                            raise
                        report["cleanup_error"] = failure_detail(cleanup)
            time.sleep(2)
        report["summary"] = summarize(report["blocks"])
        report["block_medians"] = block_medians(report["blocks"])
        print("DP_PAIRED_STARTUP_BLOCKS "+json.dumps(report["block_medians"],sort_keys=True))
        report["delta"] = comparison_delta(report["summary"], identities)
        report["phase_deltas"] = phase_deltas(report["summary"])
        report["cycles"] = cycle_comparisons(report["blocks"], identities)
        report["cycle_agreement"] = cycle_agreement(report["cycles"])
        report["adjacent"] = adjacent_comparisons(report["blocks"])
        report.update(render_comparison(report["blocks"]))
        report.update(catalog_startup.compare(report["blocks"]))
        report.update(loading_frame.compare(report["blocks"]))
        report["status"] = "observed"
        save()
        # Keep the original marker compatible; expose phase medians/counts separately.
        headline={label:{key:value for key,value in group.items() if key!="phases"}
                  for label,group in report["summary"].items()}
        print("DP_PAIRED_STARTUP_ADJACENT "+json.dumps(report["adjacent"],sort_keys=True))
        print("DP_PAIRED_STARTUP_RENDER "+json.dumps(report["desktop_render"], sort_keys=True))
        print("DP_PAIRED_STARTUP_RENDER_DELTAS "+json.dumps(report["render_deltas"], sort_keys=True))
        if "loading_frame" in report:
            print("DP_PAIRED_STARTUP_LOADING "+json.dumps(report["loading_frame"], sort_keys=True))
        if "catalog_start" in report:
            print("DP_PAIRED_STARTUP_CATALOG "+json.dumps({
                key: report[key] for key in ("catalog_start", "catalog_start_deltas")}, sort_keys=True))
        for cycle in report["cycles"]:
            print("DP_PAIRED_STARTUP_RENDER_CYCLE "+json.dumps({
                key: cycle[key] for key in ("order", "desktop_render", "render_deltas")}, sort_keys=True))
        print("DP_PAIRED_STARTUP_OBSERVED "+json.dumps(headline,sort_keys=True))
        print("DP_PAIRED_STARTUP_DELTA "+json.dumps(report["delta"],sort_keys=True))
        print("DP_PAIRED_STARTUP_PHASE_DELTAS "+json.dumps(report["phase_deltas"],sort_keys=True))
        print("DP_PAIRED_STARTUP_PHASES "+json.dumps({label:group["phases"] for label,group in report["summary"].items()},sort_keys=True))
        print("DP_PAIRED_STARTUP_CYCLES "+json.dumps([
            {key: cycle[key] for key in ("order", "block_indices", "delta", "phase_deltas")}
            for cycle in report["cycles"]],sort_keys=True))
        print("DP_PAIRED_STARTUP_CYCLE_AGREEMENT "+json.dumps(report["cycle_agreement"],sort_keys=True))
    except Exception as error:
        report.setdefault("error", failure_detail(error))
        save()
        raise


if __name__ == "__main__":
    main()
