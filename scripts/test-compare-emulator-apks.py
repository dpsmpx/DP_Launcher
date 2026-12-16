#!/usr/bin/env python3
import importlib.util
from pathlib import Path
import unittest
import tempfile
import hashlib
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("compare",Path(__file__).with_name("compare-emulator-apks.py"))
compare = importlib.util.module_from_spec(spec)
spec.loader.exec_module(compare)


def series():
    return [dict(label=label,samples=[dict(ready_ms=100+i,host_wall_ns=200000000+i,
        pss_kib=300+i,total_time_consistent=True) for i in range(3)]) for label in compare.ORDER]


class ComparisonTest(unittest.TestCase):
    def test_exact_counterbalanced_order(self):
        self.assertEqual(("A","B","B","A"),compare.ORDER)
        result=compare.summarize(series())
        self.assertEqual(6,result["A"]["n"])
        self.assertEqual(101,result["B"]["ready_median_ms"])
        self.assertEqual(301,result["B"]["pss_median_kib"])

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
        self.assertEqual(123,compare.ready_value("x ready_pre_draw_ms=123"))
        self.assertIsNone(compare.ready_value("ready_pre_draw_ms=1\nready_pre_draw_ms=2"))
        self.assertIsNone(compare.ready_value("ready_pre_draw_ms=0"))
        self.assertEqual("ok",compare.field("Status: ok\nTotalTime: 123","Status"))
        self.assertIsNone(compare.field("Status: ok\nStatus: error","Status"))

    def test_pss_old_new_and_ambiguous(self):
        self.assertEqual(123,compare.total_pss("  TOTAL PSS: 123 TOTAL RSS: 456"))
        self.assertEqual(456,compare.total_pss("  TOTAL 456 12 0"))
        self.assertIsNone(compare.total_pss("TOTAL PSS: 1\nTOTAL PSS: 2"))
        self.assertIsNone(compare.total_pss("TOTAL PSS: 0"))

    def test_reject_non_emulator(self):
        with patch.dict(compare.os.environ,{"DP_DISPOSABLE_EMULATOR":"false"}):
            with patch.object(compare,"output") as adb:
                with self.assertRaises(ValueError):
                    compare.require_disposable()
                adb.assert_not_called()
        with patch.dict(compare.os.environ,{"DP_DISPOSABLE_EMULATOR":"true"}):
            with patch.object(compare,"output",return_value="physical"):
                with self.assertRaises(ValueError):
                    compare.require_disposable()

    def test_phase_groups_require_complete_unique_record(self):
        log = ("startup_storage_ms=1 startup_initial_ui_ms=2 startup_catalog_ms=3 "
               "startup_reconcile_ms=4 startup_render_ms=5 ready_pre_draw_ms=6\n"
               "catalog_pack_ms=0 catalog_scan_ms=7 catalog_metadata_ms=8 catalog_usage_ms=0 catalog_ui_queue_ms=9")
        values = compare.phase_values(log)
        self.assertEqual(11,len(values))
        self.assertEqual(9,values["catalog_ui_queue_ms"])
        self.assertEqual(0,values["catalog_pack_ms"])
        self.assertNotIn("category_lookup_ms",values)
        self.assertNotIn("startup_storage_ms",compare.phase_values(log+"\nstartup_storage_ms=1"))
        self.assertNotIn("catalog_scan_ms",compare.phase_values(log.replace("catalog_pack_ms=0","catalog_pack_ms=-1")))

    def test_phase_counts_distinguish_missing_and_zero(self):
        result=compare.phase_summary([{"phases":{"catalog_scan_ms":0}},
                                      {"phases":{"catalog_scan_ms":20}},
                                      {"phases":{}}, {"phases":{"catalog_scan_ms":True}}])
        self.assertEqual({"n":2,"median_ms":10},result["catalog_scan_ms"])
        self.assertNotIn("startup_catalog_ms",result)

    def test_optional_tail_and_category_phase(self):
        log = ("category_lookup_ms=7 category_open_ms=2 category_sql_ms=3 category_projection_ms=1\n"
               "startup_update_history_ms=0 startup_pin_ms=0 startup_backup_schedule_ms=2 startup_first_resume_ms=5")
        self.assertEqual(8,len(compare.phase_values(log)))
        self.assertEqual(2,compare.phase_values(log)["startup_backup_schedule_ms"])
        self.assertNotIn("startup_update_history_ms",compare.phase_values(log.replace("startup_first_resume_ms=5","startup_first_resume_ms=-1")))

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
        result=compare.comparison_delta(groups,{"A":{"bytes":55996484},"B":{"bytes":56046816}})
        self.assertEqual(50332,result["apk_bytes"]["difference"])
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
        self.assertEqual([1,2,3,4],[b["index"] for b in result])
        self.assertEqual(101,result[0]["ready_ms"])
        self.assertEqual(102,result[3]["ready_ms"])
        self.assertEqual(301,result[3]["pss_kib"])

    def test_current_pinned_versions(self):
        self.assertEqual((221, 225), tuple(compare.EXPECTED[k][0] for k in ("A","B")))
        self.assertEqual(31164, compare.EXPECTED["B"][1]-compare.EXPECTED["A"][1])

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

    def test_exact_package_presence(self):
        with patch.object(compare,"output",return_value="package:com.dpsmpx.dplauncher.other"):
            self.assertFalse(compare.installed())
        with patch.object(compare,"output",return_value="package:com.dpsmpx.dplauncher"):
            self.assertTrue(compare.installed())


if __name__ == "__main__":
    unittest.main()
