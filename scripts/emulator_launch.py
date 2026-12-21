# SPDX-License-Identifier: GPL-3.0-only
"""Cold HOME launch and installed-byte checks shared by disposable emulator probes."""
import hashlib
import os
import re
import statistics
import subprocess
import time

import catalog_startup
import desktop_render
import loading_frame

PACKAGE = "com.dpsmpx.dplauncher"
COMPONENT = PACKAGE + "/.HomeActivity"


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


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
    # absolute base APK in the Android package directory, with literal segments.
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


def launch(directory, name, prime=False):
    adb("shell", "am", "force-stop", PACKAGE)
    if pid() is not None:
        raise ValueError("process did not stop")
    start = time.monotonic_ns()
    # First launch explicitly bypasses onboarding on a disposable instance;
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
