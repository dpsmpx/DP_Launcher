#!/usr/bin/env python3
import importlib.util
import emulator_launch
from pathlib import Path
import unittest
import tempfile
import hashlib
import json
import io
import contextlib
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("compare",Path(__file__).with_name("compare-emulator-apks.py"))
compare = importlib.util.module_from_spec(spec)
spec.loader.exec_module(compare)


def series():
    return [dict(label=label,samples=[dict(ready_ms=100+i,host_wall_ns=200000000+i,
        pss_kib=300+i,total_time_consistent=True) for i in range(3)]) for label in compare.ORDER]


def identities():
    return {label: {"bytes": values[1]} for label, values in compare.EXPECTED.items()}


def render_series():
    blocks = series()
    for i, block in enumerate(blocks):
        cost = 100 if block["label"] == "A" else (110 if i < 4 else 80)
        for sample in block["samples"]:
            sample["desktop_render"] = dict(grid="grid",root_us=0,layout_us=0,slots_us=0,
                grid_us=cost,finish_us=0,total_us=cost,cpu_us=cost-10,
                grid_detail=dict(construct_us=cost-10,configure_us=10,adapter_us=0,attach_us=0,
                    construct_cpu_us=cost-20,configure_cpu_us=10,adapter_cpu_us=0,attach_cpu_us=0,
                    grid_cpu_us=cost-10))
    return blocks


class ComparisonTest(unittest.TestCase):
    def test_window_samples_keep_per_order_denominators_and_signed_deltas(self):
        blocks = series()
        for b in blocks:
            if b["label"] == "B":
                for sample in b["samples"]:
                    sample["loading_frame"] = dict(state="allowed",phase="before",frame_total_ms=70,
                                                   completion_to_callback_ms=-2,pre_to_draw_ms=0)
        del blocks[1]["samples"][1]["loading_frame"]["frame_total_ms"]
        del blocks[1]["samples"][1]["loading_frame"]["completion_to_callback_ms"]
        first, second = compare.cycle_comparisons(blocks,identities())
        self.assertNotIn("frame_total_ms",first["loading_frame"]["A"]["metrics"])
        self.assertEqual(5,first["loading_frame"]["B"]["metrics"]["frame_total_ms"]["n"])
        self.assertEqual(6,second["loading_frame"]["B"]["metrics"]["frame_total_ms"]["n"])
        b = compare.loading_frame.compare(blocks)["loading_frame"]["B"]
        self.assertEqual(11,b["callback_order"]["earlier"])
        self.assertEqual({"median":0,"n":12},b["metrics"]["pre_to_draw_ms"])

    def test_loading_frames_split_by_order_do_not_create_missing_values(self):
        blocks = series()
        self.assertEqual({}, compare.loading_frame.compare(blocks))
        for i, block in enumerate(blocks):
            if block["label"] == "B":
                for sample in block["samples"]:
                    sample["loading_frame"] = dict(state="allowed" if i < 4 else "deferred",
                                                   phase="during", dispatch_ms=i, main_cpu_us=0)
        del blocks[1]["samples"][0]["loading_frame"]
        report = compare.loading_frame.compare(blocks)["loading_frame"]
        self.assertEqual(0, report["A"]["observed"])
        self.assertEqual({}, report["A"]["metrics"])
        self.assertEqual({"allowed":5,"deferred":6}, report["B"]["states"])
        self.assertEqual({"n":11,"median":0}, report["B"]["metrics"]["main_cpu_us"])
        first,second = compare.cycle_comparisons(blocks,identities())
        self.assertEqual({"allowed":5}, first["loading_frame"]["B"]["states"])
        self.assertEqual({"deferred":6}, second["loading_frame"]["B"]["states"])
        self.assertEqual(6, first["loading_frame"]["B"]["expected"])

    def test_loading_frame_never_changes_ready_delta_or_legacy_report(self):
        blocks=series()
        legacy=compare.cycle_comparisons(blocks,identities())
        self.assertTrue(all("loading_frame" not in cycle for cycle in legacy))
        blocks[0]["samples"][0]["loading_frame"]=dict(state="unseen",phase="unseen",dispatch_ms=17)
        for old,new in zip(legacy,compare.cycle_comparisons(blocks,identities())):
            new.pop("loading_frame",None)
            self.assertEqual(old,new)

    def test_catalog_handoff_old_and_new_builds_do_not_invent_deltas(self):
        blocks = series()
        self.assertEqual({}, compare.catalog_startup.compare(blocks))
        for block in blocks:
            if block["label"] == "B":
                for sample in block["samples"]:
                    sample["catalog_start"] = dict(schedule_ms=2,dispatch_ms=20,prepare_ms=4)
        result = compare.catalog_startup.compare(blocks)
        self.assertFalse(result["catalog_start_deltas"])
        self.assertEqual(0,result["catalog_start"]["A"]["observed"])
        self.assertEqual(12,result["catalog_start"]["B"]["observed"])
        for cycle in compare.cycle_comparisons(blocks,identities()):
            self.assertEqual(6,cycle["catalog_start"]["B"]["metrics"]["dispatch_ms"]["n"])

    def test_catalog_cpu_deltas_require_complete_series_per_order(self):
        blocks = series()
        for block in blocks:
            for sample in block["samples"]:
                sample["catalog_start"] = dict(dispatch_ms=0,labels_cpu_us=50 if block["label"] == "A" else 40)
        del blocks[-1]["samples"][0]["catalog_start"]["labels_cpu_us"]
        report = compare.catalog_startup.compare(blocks)
        self.assertNotIn("labels_cpu_us",report["catalog_start_deltas"])
        self.assertIsNone(report["catalog_start_deltas"]["dispatch_ms"]["percent"])
        a,b = compare.cycle_comparisons(blocks,identities())
        self.assertEqual(-20,a["catalog_start_deltas"]["labels_cpu_us"]["percent"])
        self.assertNotIn("labels_cpu_us",b["catalog_start_deltas"])

    def test_grid_cpu_and_wall_in_both_orders_and_pool(self):
        blocks = render_series()
        pooled = compare.render_comparison(blocks)["render_deltas"]
        self.assertEqual(("grid",12),(pooled["grid"],pooled["n_per_build"]))
        self.assertEqual(-5,pooled["metrics"]["construct_cpu_us"]["difference"])
        self.assertEqual(-5,pooled["metrics"]["grid_us"]["percent"])
        self.assertIsNone(pooled["metrics"]["attach_us"]["percent"])
        cycles = compare.cycle_comparisons(blocks,identities())
        self.assertEqual([10,-20],[c["render_deltas"]["metrics"]["cpu_us"]["difference"] for c in cycles])
        self.assertEqual([6,6],[c["render_deltas"]["n_per_build"] for c in cycles])

    def test_old_build_only_compares_enclosing_render_and_complete_cpu(self):
        blocks = render_series()
        for block in blocks:
            if block["label"] == "A":
                for sample in block["samples"]:
                    del sample["desktop_render"]["grid_detail"]
        del blocks[-1]["samples"][0]["desktop_render"]["cpu_us"]
        report = compare.render_comparison(blocks)
        self.assertEqual(12,report["desktop_render"]["B"]["groups"]["grid"]["grid_detail"]["n"])
        metrics = report["render_deltas"]["metrics"]
        self.assertIn("grid_us",metrics)
        for key in ("cpu_us","construct_us","grid_cpu_us"):
            self.assertNotIn(key,metrics)
        cycles = compare.cycle_comparisons(blocks,identities())
        self.assertIn("cpu_us",cycles[0]["render_deltas"]["metrics"])
        self.assertNotIn("cpu_us",cycles[1]["render_deltas"]["metrics"])

    def test_partial_nested_cpu_does_not_remove_enclosing_or_grid_wall_deltas(self):
        blocks = render_series()
        detail = blocks[0]["samples"][0]["desktop_render"]["grid_detail"]
        for key in compare.desktop_render.GRID_CPU:
            del detail[key]
        result = compare.render_comparison(blocks)["render_deltas"]["metrics"]
        self.assertIn("cpu_us",result)
        self.assertIn("construct_us",result)
        self.assertNotIn("grid_cpu_us",result)

    def test_mixed_renderer_missing_record_and_unbalanced_series_have_no_delta(self):
        blocks = render_series()
        self.assertFalse(compare.render_comparison(blocks[:-1])["render_deltas"])
        sample = blocks[-1]["samples"][0]
        sample["desktop_render"]["grid"] = "fixed"
        del sample["desktop_render"]["grid_detail"]
        self.assertFalse(compare.render_comparison(blocks)["render_deltas"])
        sample["desktop_render"] = None
        self.assertFalse(compare.render_comparison(blocks)["render_deltas"])
        cycles = compare.cycle_comparisons(blocks,identities())
        self.assertTrue(cycles[0]["render_deltas"])
        self.assertFalse(cycles[1]["render_deltas"])

    def test_exact_counterbalanced_order(self):
        self.assertEqual(("A","B","B","A","B","A","A","B"),compare.ORDER)
        result=compare.summarize(series())
        self.assertEqual(12,result["A"]["n"])
        self.assertEqual(12,result["B"]["n"])
        self.assertEqual(101,result["B"]["ready_median_ms"])
        self.assertEqual(301,result["B"]["pss_median_kib"])

    def test_orders_balance_each_position_and_first_install(self):
        for labels in zip(*compare.CYCLE_ORDERS):
            self.assertEqual({"A","B"},set(labels))
        self.assertEqual(4,compare.ORDER.count("A"))
        self.assertEqual(4,compare.ORDER.count("B"))

    def test_no_partial_series(self):
        for blocks in (series()[:-1],list(reversed(series()[:3]))):
            with self.assertRaises(ValueError):
                compare.summarize(blocks)
        blocks=series()
        blocks[0]["samples"].pop()
        with self.assertRaises(ValueError):
            compare.summarize(blocks)

    def test_invalid_sample_and_am_anomaly(self):
        blocks=series()
        blocks[0]["samples"][0]["total_time_consistent"]=False
        self.assertEqual(1,compare.summarize(blocks)["A"]["inconsistent_am"])
        blocks[0]["samples"][0]["ready_ms"]=0
        with self.assertRaises(ValueError):
            compare.summarize(blocks)

    def test_unique_readiness_and_am_fields(self):
        self.assertEqual(123,emulator_launch.ready_value("x ready_pre_draw_ms=123"))
        self.assertIsNone(emulator_launch.ready_value("ready_pre_draw_ms=1\nready_pre_draw_ms=2"))
        self.assertIsNone(emulator_launch.ready_value("ready_pre_draw_ms=0"))
        self.assertEqual("ok",emulator_launch.field("Status: ok\nTotalTime: 123","Status"))
        self.assertIsNone(emulator_launch.field("Status: ok\nStatus: error","Status"))

    def test_pss_old_new_and_ambiguous(self):
        self.assertEqual(123,emulator_launch.total_pss("  TOTAL PSS: 123 TOTAL RSS: 456"))
        self.assertEqual(456,emulator_launch.total_pss("  TOTAL 456 12 0"))
        self.assertIsNone(emulator_launch.total_pss("TOTAL PSS: 1\nTOTAL PSS: 2"))
        self.assertIsNone(emulator_launch.total_pss("TOTAL PSS: 0"))

    def test_reject_non_emulator(self):
        with patch.dict(compare.os.environ,{"DP_DISPOSABLE_EMULATOR":"false"}):
            with patch.object(emulator_launch,"output") as adb:
                with self.assertRaises(ValueError):
                    compare.require_disposable()
                adb.assert_not_called()
        with patch.dict(compare.os.environ,{"DP_DISPOSABLE_EMULATOR":"true"}):
            with patch.object(emulator_launch,"output",return_value="physical"):
                with self.assertRaises(ValueError):
                    compare.require_disposable()

    def test_phase_groups_require_complete_unique_record(self):
        log = ("startup_storage_ms=1 startup_initial_ui_ms=2 startup_catalog_ms=3 "
               "startup_reconcile_ms=4 startup_render_ms=5 ready_pre_draw_ms=6\n"
               "catalog_pack_ms=0 catalog_scan_ms=7 catalog_metadata_ms=8 catalog_usage_ms=0 catalog_ui_queue_ms=9")
        values = emulator_launch.phase_values(log)
        self.assertEqual(11,len(values))
        self.assertEqual(9,values["catalog_ui_queue_ms"])
        self.assertEqual(0,values["catalog_pack_ms"])
        self.assertNotIn("category_lookup_ms",values)
        self.assertNotIn("startup_storage_ms",emulator_launch.phase_values(log+"\nstartup_storage_ms=1"))
        self.assertNotIn("catalog_scan_ms",emulator_launch.phase_values(log.replace("catalog_pack_ms=0","catalog_pack_ms=-1")))

    def test_phase_counts_distinguish_missing_and_zero(self):
        result=emulator_launch.phase_summary([{"phases":{"catalog_scan_ms":0}},
                                      {"phases":{"catalog_scan_ms":20}},
                                      {"phases":{}}, {"phases":{"catalog_scan_ms":True}}])
        self.assertEqual({"n":2,"median_ms":10},result["catalog_scan_ms"])
        self.assertNotIn("startup_catalog_ms",result)

    def test_optional_tail_and_category_phase(self):
        log = ("category_lookup_ms=7 category_open_ms=2 category_sql_ms=3 category_projection_ms=1\n"
               "startup_update_history_ms=0 startup_pin_ms=0 startup_backup_schedule_ms=2 startup_first_resume_ms=5")
        self.assertEqual(8,len(emulator_launch.phase_values(log)))
        self.assertEqual(2,emulator_launch.phase_values(log)["startup_backup_schedule_ms"])
        self.assertNotIn("startup_update_history_ms",emulator_launch.phase_values(log.replace("startup_first_resume_ms=5","startup_first_resume_ms=-1")))

    def test_pinned_input_identity_rejects_wrong_size_or_hash(self):
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)/"test.apk"
            path.write_bytes(b"fixture")
            expected=hashlib.sha256(b"fixture").hexdigest()
            with patch.dict(compare.EXPECTED,{"A":(214,7,expected)}):
                self.assertEqual(expected,compare.validate_apk(path,"A")["sha256"])
                path.write_bytes(b"changed")
                with self.assertRaises(ValueError):
                    compare.validate_apk(path,"A")
                path.write_bytes(b"short")
                with self.assertRaises(ValueError):
                    compare.validate_apk(path,"A")

    def test_delta_preserves_direction_and_exact_bytes(self):
        groups=compare.summarize(series())
        groups["B"]["ready_median_ms"]=90
        groups["B"]["pss_median_kib"]=350
        result=compare.comparison_delta(groups,{"A":{"bytes":55996484},"B":{"bytes":56056720}})
        self.assertEqual(60236,result["apk_bytes"]["difference"])
        self.assertLess(result["ready_median_ms"]["percent"],0)
        self.assertGreater(result["pss_median_kib"]["percent"],0)
        self.assertEqual(0,result["host_wall_median_ms"]["difference"])

    def test_delta_rejects_invalid_metrics(self):
        for invalid in (0,-1,True,float("nan"),float("inf")):
            groups=compare.summarize(series())
            groups["A"]["ready_median_ms"]=invalid
            with self.assertRaises(ValueError):
                compare.comparison_delta(groups,{"A":{"bytes":1},"B":{"bytes":2}})

    def test_block_medians_preserve_order_and_drift(self):
        blocks=series()
        blocks[3]["samples"][1]["ready_ms"]=1000
        result=compare.block_medians(blocks)
        self.assertEqual(list(compare.ORDER),[b["label"] for b in result])
        self.assertEqual(list(range(1,9)),[b["index"] for b in result])
        self.assertEqual(101,result[0]["ready_ms"])
        self.assertEqual(102,result[3]["ready_ms"])
        self.assertEqual(301,result[3]["pss_kib"])

    def test_current_pinned_versions(self):
        self.assertEqual((214, 231), tuple(compare.EXPECTED[k][0] for k in ("A","B")))
        self.assertEqual(67336, compare.EXPECTED["B"][1]-compare.EXPECTED["A"][1])

    def test_adjacent_pairs_preserve_order_and_indices(self):
        pairs=compare.adjacent_comparisons(series())["pairs"]
        self.assertEqual(["AB","BA","BA","AB"],[p["order"] for p in pairs])
        self.assertEqual([[1,2],[3,4],[5,6],[7,8]],[p["block_indices"] for p in pairs])

    def test_linear_drift_cancels_with_constant_candidate_cost(self):
        blocks=series()
        for i,block in enumerate(blocks):
            for sample in block["samples"]:
                sample["ready_ms"]+=10*i+4*(block["label"]=="B")
                sample["host_wall_ns"]+=1000000*i
                sample["pss_kib"]-=8*(block["label"]=="B")
        summary=compare.adjacent_comparisons(blocks)["summary"]
        ready=summary["ready_ms"]
        self.assertEqual((14,-6,4,20),tuple(ready[k] for k in
                         ("ab_mean","ba_mean","balanced_mean","order_gap")))
        self.assertEqual((2,2,0),tuple(ready[k] for k in ("higher","lower","equal")))
        self.assertAlmostEqual(0,summary["host_wall_ms"]["balanced_mean"])
        self.assertAlmostEqual(1,summary["host_wall_ms"]["ab_mean"])
        self.assertEqual(-8,summary["pss_kib"]["balanced_mean"])
        self.assertEqual(4,summary["pss_kib"]["lower"])

    def test_adjacent_medians_resist_one_spike_and_keep_ties(self):
        blocks=series()
        blocks[0]["samples"][2]["ready_ms"]=9999
        ready=compare.adjacent_comparisons(blocks)["summary"]["ready_ms"]
        self.assertEqual((0,0,4),(ready["minimum"],ready["maximum"],ready["equal"]))

    def test_adjacent_rejects_bad_series(self):
        blocks=series()
        for bad in (blocks[:-1],blocks[::-1],blocks[1:]+blocks[:1]):
            with self.assertRaises(ValueError):
                compare.adjacent_comparisons(bad)
        blocks[0]["samples"][0]["pss_kib"]=False
        with self.assertRaises(ValueError):
            compare.adjacent_comparisons(blocks)

    def test_workflow_uses_verified_stable_and_candidate_runs(self):
        workflow=Path(__file__).resolve().parents[1]/".github/workflows/paired-startup.yml"
        lines=[line.strip() for line in workflow.read_text().splitlines()]
        expected=["49342419411","50744224344"]
        self.assertEqual(expected,[line.split()[1] for line in lines if line.startswith("verify ")])
        self.assertEqual(expected,[line.split()[1] for line in lines if line.startswith("run-id: ")])
        self.assertEqual(["paired-input/A","paired-input/B"],
                         [line.split()[1] for line in lines if line.startswith("path: paired-input/")])

    def test_current_run_uses_build_output_and_distinct_concurrency(self):
        workflows=Path(__file__).resolve().parents[1]/".github/workflows"
        paired=(workflows/"paired-startup.yml").read_text()
        android=(workflows/"android.yml").read_text()
        self.assertIn("      - 'scripts/emulator_launch.py'", paired)
        self.assertIn("      - 'scripts/home_frame.py'", paired)
        self.assertIn("needs: build",android)
        self.assertIn("candidate: current:${{ needs.build.outputs.debug-identity }}",android)
        self.assertIn("DP_COMPARE_CANDIDATE: ${{ inputs.candidate || '' }}",paired)
        self.assertIn("paired-input/B/app-debug.apk current-input/app-debug.apk",paired)
        self.assertIn("paired-input/A/app-debug.apk paired-input/B/app-debug.apk",paired)
        self.assertIn("dp-paired-startup-${{ github.workflow }}-${{ github.ref }}",paired)
        self.assertIn("DP_DISPOSABLE_EMULATOR=true",paired)
        self.assertIn("dp-paired-current-api35",paired)

    def test_phase_deltas_require_complete_samples(self):
        blocks=series()
        for block in blocks:
            for sample in block["samples"]:
                sample["phases"]={"category_label_ms": 10 if block["label"]=="A" else 15,
                                  "category_group_ms": 0}
        groups=compare.summarize(blocks)
        result=compare.phase_deltas(groups)
        self.assertEqual(50,result["category_label_ms"]["percent"])
        self.assertIsNone(result["category_group_ms"]["percent"])
        blocks[0]["samples"][0]["phases"].pop("category_label_ms")
        self.assertNotIn("category_label_ms",compare.phase_deltas(compare.summarize(blocks)))

    def test_cycles_keep_six_per_version_and_original_block_indices(self):
        blocks=series()
        cycles=compare.cycle_comparisons(blocks,identities())
        self.assertEqual([list(order) for order in compare.CYCLE_ORDERS],
                         [cycle["order"] for cycle in cycles])
        self.assertEqual([[1,2,3,4],[5,6,7,8]],[cycle["block_indices"] for cycle in cycles])
        for cycle in cycles:
            self.assertEqual(6,cycle["summary"]["A"]["n"])
            self.assertEqual(6,cycle["summary"]["B"]["n"])
            self.assertEqual(67336,cycle["delta"]["apk_bytes"]["difference"])

    def test_cycle_deltas_do_not_hide_opposite_results(self):
        blocks=series()
        for i,block in enumerate(blocks):
            for sample in block["samples"]:
                sample["ready_ms"] = 100 if block["label"]=="A" else (120 if i<4 else 80)
                sample["pss_kib"] = 100 if block["label"]=="A" else 150
                sample["host_wall_ns"] = 200000000 if block["label"]=="A" else 100000000
        cycles=compare.cycle_comparisons(blocks,identities())
        result=compare.cycle_agreement(cycles)
        self.assertEqual(0,compare.comparison_delta(compare.summarize(blocks),identities())
                         ["ready_median_ms"]["difference"])
        self.assertEqual({"direction":"mixed_or_tied","differences":[20,-20]},result["ready_median_ms"])
        self.assertEqual("higher_in_both",result["pss_median_kib"]["direction"])
        self.assertEqual("lower_in_both",result["host_wall_median_ms"]["direction"])

    def test_cycle_agreement_rejects_missing_or_swapped_cycle(self):
        cycles=compare.cycle_comparisons(series(),identities())
        for invalid in (cycles[:1],cycles[::-1],cycles+cycles):
            with self.assertRaises(ValueError):
                compare.cycle_agreement(invalid)
        self.assertEqual("equal_in_both",compare.cycle_agreement(cycles)["ready_median_ms"]["direction"])

    def test_cycle_comparisons_reject_partial_or_misordered_blocks(self):
        blocks=series()
        for invalid in (blocks[:4],blocks[:-1],blocks[4:]+blocks[:4]):
            with self.assertRaises(ValueError):
                compare.cycle_comparisons(invalid,identities())

    def test_cycle_rejects_unsupported_order(self):
        with self.assertRaises(ValueError):
            compare.summarize(series(),("A","A","B","B"))

    def test_missing_phase_is_visible_per_cycle_and_in_pool(self):
        blocks=series()
        for block in blocks:
            for sample in block["samples"]:
                sample["phases"]={"category_label_ms": 10 if block["label"]=="A" else 15}
        blocks[-1]["samples"][0]["phases"].clear()
        cycles=compare.cycle_comparisons(blocks,identities())
        self.assertEqual(50,cycles[0]["phase_deltas"]["category_label_ms"]["percent"])
        self.assertNotIn("category_label_ms",cycles[1]["phase_deltas"])
        self.assertEqual(5,cycles[1]["summary"]["B"]["phases"]["category_label_ms"]["n"])
        self.assertNotIn("category_label_ms",compare.phase_deltas(compare.summarize(blocks)))

    def test_current_build_is_bound_to_prior_pin_and_fresh_digest(self):
        digest=hashlib.sha256(b"current").hexdigest()
        expected=compare.expected_builds("current:232:7:"+digest)
        self.assertEqual(compare.EXPECTED["B"],expected["A"])
        self.assertEqual((232,7,digest),expected["B"])
        with tempfile.TemporaryDirectory() as directory:
            apk=Path(directory)/"candidate.apk"
            apk.write_bytes(b"current")
            self.assertEqual(232,compare.validate_apk(apk,"B",expected)["version_code"])
            apk.write_bytes(b"changed")
            with self.assertRaises(ValueError):
                compare.validate_apk(apk,"B",expected)
        self.assertEqual(214,compare.expected_builds("")["A"][0])

    def test_malformed_or_stale_current_build_is_rejected(self):
        for value in ("current:", "current:232:1:", "current:232:0:"+"e"*64,
                      "current:231:20:"+"e"*64, "current:232:2:"+"e"*63,
                      "current:232:2:"+"x"*64, "current:232:2:"+"e"*64+"\n"):
            with self.assertRaises(ValueError):
                compare.expected_builds(value)

    def test_adjacent_render_requires_each_sample_and_keeps_real_zero(self):
        blocks=series()
        for block in blocks:
            for sample in block["samples"]:
                sample["phases"]={"startup_render_ms":10 if block["label"]=="A" else 7,
                                  "startup_first_resume_ms":0}
        summary=compare.adjacent_comparisons(blocks)["summary"]
        self.assertEqual(-3,summary["startup_render_ms"]["balanced_mean"])
        self.assertEqual(4,summary["startup_first_resume_ms"]["equal"])
        blocks[-1]["samples"][0]["phases"]["startup_render_ms"]=True
        result=compare.adjacent_comparisons(blocks)
        self.assertNotIn("startup_render_ms",result["summary"])
        self.assertTrue(all("startup_render_ms" not in p["difference"] for p in result["pairs"]))

    def test_api35_guard_rejects_other_or_invalid_sdk(self):
        with patch.object(compare,"output",return_value="35") as read:
            self.assertEqual("35",compare.require_api35())
            read.assert_called_once_with("shell","getprop","ro.build.version.sdk")
        for invalid in ("26","36","","35\n35"):
            with patch.object(compare,"output",return_value=invalid):
                with self.assertRaises(ValueError):
                    compare.require_api35()

    def test_serial_mismatch_never_repins_device(self):
        with patch.dict(compare.os.environ,{"DP_DISPOSABLE_EMULATOR":"true","ANDROID_SERIAL":"emulator-5554"}), \
             patch.object(emulator_launch,"output",return_value="emulator-5556"):
            with self.assertRaisesRegex(ValueError,"emulator changed"):
                compare.require_disposable("emulator-5554")
            self.assertEqual("emulator-5554",compare.os.environ["ANDROID_SERIAL"])

    def test_installed_path_revalidates_and_preserves_original_evidence(self):
        identity={"version_code":229}
        remote="/data/app/~~xk_2Qx==/com.dpsmpx.dplauncher-Hrsk-_4==/base.apk"
        with tempfile.TemporaryDirectory() as tmp:
            folder=Path(tmp)
            with patch.object(emulator_launch,"output",side_effect=["versionCode=229","package:"+remote]):
                self.assertEqual(remote,compare.installed_path(folder,identity))
            for package,paths in [("versionCode=228","package:"+remote),
                                  ("versionCode=229","package:"+remote+"\npackage:"+remote),
                                  ("versionCode=229","package:base.apk")]:
                with patch.object(emulator_launch,"output",side_effect=[package,paths]),self.assertRaises(ValueError):
                    compare.installed_path(folder,identity)
            self.assertEqual("versionCode=229\n",(folder/"package.txt").read_text())

    def test_shell_metacharacters_and_parent_paths_never_reach_device_hash(self):
        for segment in ("..",".","a;id","a b","a$(id)","x|echo","x'","bad\nname","a*"):
            path="package:/data/app/"+segment+"/base.apk"
            with tempfile.TemporaryDirectory() as tmp, \
                 patch.object(emulator_launch,"output",side_effect=["versionCode=229",path]), \
                 self.assertRaises(ValueError):
                compare.installed_path(Path(tmp),{"version_code":229})

    def test_installed_apk_size_and_digest_come_from_same_device_file(self):
        identity={"bytes":42,"sha256":"a"*64}
        remote="/data/app/test/base.apk"
        reply=identity["sha256"]+"  "+remote
        with tempfile.TemporaryDirectory() as tmp, \
             patch.object(emulator_launch,"output",side_effect=["42",reply]) as read:
            folder=Path(tmp)
            compare.verify_install(remote,folder,identity)
            self.assertEqual([("shell","toybox","stat","-c","%s",remote),
                              ("shell","toybox","sha256sum",remote)],
                             [c.args for c in read.call_args_list])
            self.assertEqual(reply+"\n",(folder/"installed-sha256sum.txt").read_text())
            self.assertEqual(identity["sha256"]+"\n",(folder/"installed-sha256.txt").read_text())

    def test_bad_or_ambiguous_installed_digest_is_fatal(self):
        identity={"bytes":42,"sha256":"a"*64}
        remote="/data/app/test/base.apk"
        reply=identity["sha256"]+"  "+remote
        for size,raw in [("41",reply),("42",""),("42",reply+"\n"+reply),
                         ("42",reply.replace("test","other")),("42","b"*64+"  "+remote),
                         ("42",identity["sha256"]),("42",reply+" extra")]:
            with tempfile.TemporaryDirectory() as tmp, \
                 patch.object(emulator_launch,"output",side_effect=[size,raw]) as read:
                folder=Path(tmp)
                with self.assertRaises(ValueError):
                    compare.verify_install(remote,folder,identity)
                self.assertFalse((folder/"installed-sha256.txt").exists())
                self.assertEqual(1 if size=="41" else 2,read.call_count)

    def exercise_main(self, fail_at=None, preexisting=False, cleanup_fails=False, replaced=False):
        # Host orchestration fixture only; never invokes adb or measures a device.
        commands=[]
        labels=[]
        launches=0

        def fake_output(*args, **kwargs):
            commands.append(args)
            if args[0]=="uninstall" and cleanup_fails:
                raise compare.subprocess.CalledProcessError(1,["adb","uninstall"],stderr="cleanup offline")
            return "fingerprint" if args[0]=="shell" else "Success"

        def fake_launch(directory, name, prime=False):
            nonlocal launches
            launches+=1
            if launches==fail_at:
                raise ValueError("fixture failure")
            return dict(ready_ms=101,host_wall_ns=200000000,pss_kib=301,
                        total_time_consistent=True,phases={})

        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)/"report"
            with patch.object(compare.sys,"argv",["compare","a.apk","b.apk",str(root)]), \
                 patch.object(compare,"validate_apk",side_effect=lambda p,l,expected:dict(identities()[l],label=l)), \
                 patch.object(compare,"require_disposable",return_value="emulator-5554"), \
                 patch.object(compare,"require_api35",return_value="35"), \
                 patch.object(compare,"installed",return_value=preexisting), \
                 patch.object(compare,"output",side_effect=fake_output), \
                 patch.object(compare,"installed_path",side_effect=lambda d,i:"other" if replaced and launches else "base"), \
                 patch.object(compare,"verify_install",side_effect=lambda p,d,i:labels.append(i["label"])), \
                 patch.object(compare,"launch",side_effect=fake_launch), \
                 patch.object(compare.time,"sleep"), contextlib.redirect_stdout(io.StringIO()):
                if fail_at or preexisting or cleanup_fails:
                    with self.assertRaises(ValueError if fail_at or preexisting else compare.subprocess.CalledProcessError):
                        compare.main()
                else:
                    compare.main()
            path=root/"comparison.json"
            report=json.loads(path.read_text()) if path.exists() else None
        return report,commands,labels,launches

    def test_orchestration_runs_all_blocks_and_removes_owned_installations(self):
        report,commands,labels,launches=self.exercise_main()
        self.assertEqual(list(compare.ORDER),labels)
        self.assertEqual(32,launches)  # 8 prime + 24 measured
        self.assertEqual(8,sum(command[0]=="uninstall" for command in commands))
        self.assertEqual(2,report["schema"])
        self.assertEqual("observed",report["status"])
        self.assertEqual(12,report["summary"]["A"]["n"])
        self.assertEqual(2,len(report["cycles"]))
        self.assertEqual(4,len(report["adjacent"]["pairs"]))

    def test_orchestration_failure_retains_partial_report_and_cleans_owned_package(self):
        report,commands,labels,launches=self.exercise_main(fail_at=20)
        self.assertEqual("incomplete",report["status"])
        self.assertNotIn("cycles",report)
        self.assertNotIn("adjacent",report)
        self.assertEqual("fixture failure",report["error"])
        self.assertEqual(5,sum(command[0]=="uninstall" for command in commands))
        self.assertEqual(20,launches)

    def test_orchestration_never_removes_preexisting_package(self):
        report,commands,labels,launches=self.exercise_main(preexisting=True)
        self.assertIsNone(report)
        self.assertEqual([],commands)
        self.assertEqual([],labels)
        self.assertEqual(0,launches)

    def test_cleanup_error_preserves_first_failure_and_partial_report(self):
        report,_,_,count=self.exercise_main(fail_at=1,cleanup_fails=True)
        self.assertEqual("incomplete",report["status"])
        self.assertEqual("fixture failure",report["error"])
        self.assertIn("cleanup offline",report["cleanup_error"])
        self.assertEqual(1,count)
        self.assertEqual([],report["blocks"])

    def test_cleanup_failure_alone_fails_the_series(self):
        report,_,_,count=self.exercise_main(cleanup_fails=True)
        self.assertEqual("incomplete",report["status"])
        self.assertIn("cleanup offline",report["error"])
        self.assertEqual(4,count)

    def test_replaced_installation_is_never_uninstalled_after_failure(self):
        report,commands,_,_=self.exercise_main(fail_at=1,replaced=True)
        self.assertNotIn("uninstall",[command[0] for command in commands])
        self.assertIn("refusing cleanup",report["cleanup_error"])
        self.assertEqual("fixture failure",report["error"])

    def test_exact_package_presence(self):
        with patch.object(compare,"output",return_value="package:com.dpsmpx.dplauncher.other"):
            self.assertFalse(compare.installed())
        with patch.object(compare,"output",return_value="package:com.dpsmpx.dplauncher"):
            self.assertTrue(compare.installed())


if __name__ == "__main__":
    unittest.main()
