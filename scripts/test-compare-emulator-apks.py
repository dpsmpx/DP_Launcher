#!/usr/bin/env python3
import importlib.util
from pathlib import Path
import unittest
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

    def test_exact_package_presence(self):
        with patch.object(compare,"output",return_value="package:com.dpsmpx.dplauncher.other"):
            self.assertFalse(compare.installed())
        with patch.object(compare,"output",return_value="package:com.dpsmpx.dplauncher"):
            self.assertTrue(compare.installed())


if __name__ == "__main__":
    unittest.main()
