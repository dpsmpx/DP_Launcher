#!/usr/bin/env python3
"""Same-emulator startup comparison using historical debug APKs, never a user's device."""
import desktop_render
import catalog_startup
import loading_frame
from emulator_launch import (
    PACKAGE, PHASE_KEYS, digest, failure_detail, installed_path, launch,
    output, phase_summary, require_disposable, verify_install,
)
import json
import os
from pathlib import Path
import re
import statistics
import subprocess
import sys
import time

CYCLE_ORDERS = (("A", "B", "B", "A"), ("B", "A", "A", "B"))
ORDER = tuple(label for cycle in CYCLE_ORDERS for label in cycle)
SAMPLES = 3
EXPECTED = {
    "A": (214, 55996484, "9456b8d49a780b87108ce82653be8ee8a01cfdba68a6e534731b65a4d9379f46"),
    "B": (231, 56063820, "d038b9b896c04003511b4575a6ef4c735f050e7a5d6eb7bfaa2e126ce74dcd79"),
}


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


def installed():
    lines = output("shell", "pm", "list", "packages", "--user", "0").splitlines()
    return "package:"+PACKAGE in (line.strip() for line in lines)


def remove_owned_installation(serial, directory, identity, remote):
    require_disposable(serial)
    require_api35()
    if remote is None or installed_path(directory, identity) != remote:
        raise ValueError("refusing cleanup of changed installation")
    removed = output("uninstall", PACKAGE, timeout=120)
    if not removed or removed.splitlines()[-1].strip() != "Success":
        raise ValueError("failed to remove owned test installation")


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
