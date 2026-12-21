#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Host regressions for measurement integrity. No device performance claims."""
import contextlib
import hashlib
import io
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import catalog_cold_start as trial
import emulator_launch as device


class CatalogColdTest(unittest.TestCase):
    def setUp(self):
        stack = contextlib.ExitStack()
        self.addCleanup(stack.close)
        self.root = Path(stack.enter_context(tempfile.TemporaryDirectory()))
        (self.root / "run-id.txt").write_text("run123\n")
        self.apk = self.root / "test.apk"
        self.apk.write_bytes(b"fixture")
        stack.enter_context(patch.object(trial, "APK", self.apk))
        stack.enter_context(patch.dict(os.environ, DP_DISPOSABLE_EMULATOR="true", ANDROID_SERIAL="emulator-5554"))
        stack.enter_context(contextlib.redirect_stdout(io.StringIO()))
        self.count = 0
        self.process = 100
        self.sdk = 35
        self.user = 0
        self.failure = ""
        self.primed = []
        self.remote = "/data/app/test/base.apk"
        self.commands = []
        stack.enter_context(patch.object(device, "adb", side_effect=self.adb))
        stack.enter_context(patch.object(device.time, "sleep"))
        self.records("baseline", 0)
        self.records("installed", 50)
        self.records("recovered", 0)

    def records(self, phase, count):
        (self.root / f"{phase}-records.txt").write_text("".join(
            f"log run_id=run123 phase={phase} sample={index} fixture_packages={count} "
            f"personal_packages={18+count} launchable_activities={20+count}\n" for index in range(1, 4)))

    def adb(self, *args, **kwargs):
        self.commands.append(args)
        result = {("get-serialno",): "emulator-5554",
                  ("shell", "getprop", "ro.kernel.qemu"): "1",
                  ("shell", "getprop", "ro.build.version.sdk"): str(self.sdk),
                  ("shell", "getprop", "ro.build.fingerprint"): "test",
                  ("shell", "am", "get-current-user"): str(self.user),
                  ("shell", "dumpsys", "package", device.PACKAGE): "versionCode=232",
                  ("shell", "pm", "path", device.PACKAGE): "package:" + self.remote,
                  ("shell", "toybox", "stat", "-c", "%s", self.remote): str(self.apk.stat().st_size),
                  ("shell", "toybox", "sha256sum", self.remote): device.digest(self.apk)+"  "+self.remote}
        if args in result:
            text = result[args]
        elif args == ("shell", "pm", "list", "packages", "--user", "0"):
            text = "package:" + device.PACKAGE + "\n" + "".join(
                f"package:{trial.PREFIX}p{i:04d}\n" for i in range(1, self.count + 1))
            if self.failure == "wrong package":
                text = text.replace("p0002", "p9999")
        elif args == ("shell", "am", "force-stop", device.PACKAGE):
            self.stopped = True
            text = ""
        elif args == ("shell", "pidof", device.PACKAGE):
            if self.stopped:
                return subprocess.CompletedProcess(args, 1, "", "")
            text = str(self.process)
        elif args[:4] == ("shell", "am", "start", "-W"):
            self.assertEqual(args[-1], device.COMPONENT)
            self.stopped = False
            if self.failure != "reuse pid":
                self.process += 1
            self.primed.append(args[5] == device.PACKAGE + ".QA_BENCHMARK")
            text = "Status: ok\nTotalTime: 53\n"
        elif args[:3] == ("logcat", "-d", "--pid"):
            self.assertEqual(str(self.process), args[3])
            pop = 18 + self.count
            if self.failure == "population" and len(self.primed) == 3:
                pop += 1
            ready = 9000 if self.primed[-1] else 101 + self.count
            text = (f"category_projected_apps={pop} category_packages={pop}\n"
                    f"catalog_attempts_v1 ready_ms={ready} attempts=1 first_ms=4 last_ms=4 "
                    "stale=0 gesture=0 inactive=0 failure=0\n"
                    "loading_frame_v1 state=allowed reused=1 worker_offset_ms=42 pre_offset_ms=38 "
                    "dispatch_ms=2 main_cpu_us=2000 pre_to_entry_cpu_us=50 dispatch_process_cpu_ms=1\n"
                    "catalog_start_v1 schedule_ms=2 dispatch_ms=2 prepare_ms=0 labels_cpu_us=2000 "
                    "reconcile_cpu_us=-1 predraw_tail_ms=0\n"
                    "startup_storage_ms=1 startup_initial_ui_ms=10 startup_catalog_ms=44 "
                    f"startup_reconcile_ms=5 startup_render_ms=8 ready_pre_draw_ms={ready}\n"
                    "catalog_pack_ms=1 catalog_scan_ms=10 catalog_metadata_ms=29 "
                    "catalog_usage_ms=0 catalog_ui_queue_ms=2\n")
            if self.failure == "attempts":
                text = text.replace("attempts=1", "attempts=3")
            if self.failure == "timing":
                text = text.replace("worker_offset_ms=42", "worker_offset_ms=49")
            if self.failure == "duplicate":
                text += f"category_packages={pop}\n"
        elif args == ("shell", "dumpsys", "meminfo", str(self.process)):
            text = "TOTAL PSS: 500"
            if self.failure == "pid":
                self.process += 1
        else:
            raise AssertionError(args)
        return subprocess.CompletedProcess(args, 0, text, "")

    def run_phase(self, phase="baseline", scale=50):
        self.count = scale if phase == "installed" else 0
        trial.collect(self.root, phase, scale, 232)

    def report(self):
        return json.loads((self.root / "cold-start.json").read_text())

    def test_complete_recovery_excludes_prime_and_preserves_per_phase_evidence(self):
        for phase in trial.PHASES:
            self.run_phase(phase)
            if phase != "recovered":
                self.assertEqual("incomplete", self.report()["status"])
        report = self.report()
        self.assertEqual("observed", report["status"])
        self.assertEqual([True, False, False, False] * 3, self.primed)
        for block, count in zip(report["phases"].values(), (0, 50, 0)):
            self.assertEqual(18 + count, block["personal_packages"])
            self.assertEqual(9000, block["prime"]["ready_ms"])
            summary = block["summary"]
            self.assertEqual((3, 101+count), (summary["n"], summary["ready_ms"]))
            self.assertNotIn("reconcile_cpu_us", summary["catalog"]["metrics"])
            self.assertEqual(3, summary["loading"]["reuse"]["reused"])
            self.assertNotIn("commit_ms", summary["loading"]["metrics"])
        self.assertEqual(12, len(list(self.root.rglob("*-logcat.txt"))))
        self.assertTrue(all(c[0] != "uninstall" and "clear" not in c for c in self.commands))

    def test_200_installed_uses_same_serial_and_exact_population(self):
        self.records("installed", 200)
        for phase in trial.PHASES:
            self.run_phase(phase, 200)
        self.assertEqual(218, self.report()["phases"]["installed"]["personal_packages"])

    def test_api26_reads_actual_binary_and_rejects_truncation(self):
        self.sdk = 26
        def read(argv, stdout, **kwargs):
            self.assertEqual(["adb", "exec-out", "cat", self.remote], argv)
            stdout.write(self.apk.read_bytes() if not self.failure else b"partial")
        with patch.object(subprocess, "run", side_effect=read):
            self.run_phase()
            self.failure = "truncated"
            with self.assertRaisesRegex(ValueError, "installed APK"):
                self.run_phase("installed")
        report = self.report()
        self.assertEqual("incomplete", report["status"])
        self.assertEqual(hashlib.sha256(b"fixture").hexdigest(), report["inputs"]["apk"]["sha256"])
        self.assertNotIn("summary", report["phases"]["installed"])

    def test_mid_series_failure_preserves_only_completed_samples(self):
        self.failure = "population"
        with self.assertRaisesRegex(ValueError, "projected_apps"):
            self.run_phase()
        report = self.report()
        self.assertEqual("incomplete", report["status"])
        self.assertEqual(1, len(report["phases"]["baseline"]["samples"]))
        self.assertNotIn("summary", report["phases"]["baseline"])

    def test_unbalanced_scans_block_current_trial_without_losing_raw_log(self):
        self.failure = "attempts"
        with self.assertRaisesRegex(ValueError, "initial catalog attempts"):
            self.run_phase()
        self.assertEqual("incomplete", self.report()["status"])
        self.assertTrue((self.root/"cold-run123"/"baseline"/"cold-1-logcat.txt").exists())

    def test_legacy_without_attempts_and_current_without_optional_gpu(self):
        text = "category_packages=18 category_projected_apps=18"
        sample = dict(catalog_start={"prepare_ms":1}, loading_frame={"reused":0})
        trial.validate_sample(sample, text, 18, 231)
        with self.assertRaisesRegex(ValueError, "attempts"):
            trial.validate_sample(sample, text, 18, 232)
        sample["loading_frame"]["attempts"] = 1
        trial.validate_sample(sample, text, 18, 232)

    def test_refuse_secondary_user_before_force_stop(self):
        self.user = 10
        with self.assertRaisesRegex(ValueError, "primary user"):
            self.run_phase()
        self.assertFalse(any("force-stop" in c for c in self.commands))

    def test_mismatched_names_even_with_correct_count(self):
        self.run_phase()
        self.failure = "wrong package"
        with self.assertRaisesRegex(ValueError, "wrong installed fixture"):
            self.run_phase("installed")
        self.assertEqual(4, len(self.primed))

    def test_changed_apk_and_skipped_phase_are_rejected(self):
        self.run_phase()
        with self.assertRaisesRegex(ValueError, "changed"):
            self.run_phase("recovered")
        self.apk.write_bytes(b"another")
        with self.assertRaisesRegex(ValueError, "changed"):
            self.run_phase("installed")
        self.assertEqual(4, len(self.primed))

    def test_reference_must_have_three_independent_same_run_samples(self):
        path = self.root / "baseline-records.txt"
        valid = path.read_text()
        for source in [valid.replace("sample=2", "sample=1"), valid.replace("run123", "run456"),
                       valid.replace("packages=18", "packages=19", 1), valid + valid]:
            path.write_text(source)
            with self.assertRaisesRegex(ValueError, "reference population"):
                self.run_phase()
        self.assertFalse(self.commands)

    def test_duplicate_process_cannot_be_a_cold_series(self):
        self.failure = "reuse pid"
        with self.assertRaisesRegex(ValueError, "reused process"):
            self.run_phase()

    def test_pid_change_during_memory_capture(self):
        self.failure = "pid"
        with self.assertRaisesRegex(ValueError, "stable-PID PSS"):
            self.run_phase()

    def test_inconsistent_loading_frame(self):
        self.failure = "timing"
        with self.assertRaisesRegex(ValueError, "handoff"):
            self.run_phase()

    def test_duplicate_catalog_size(self):
        self.failure = "duplicate"
        with self.assertRaisesRegex(ValueError, "category_packages"):
            self.run_phase()


if __name__ == "__main__":
    unittest.main()
