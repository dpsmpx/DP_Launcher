#!/usr/bin/env python3
import tempfile
import unittest
from pathlib import Path
from importlib.util import module_from_spec, spec_from_file_location

spec = spec_from_file_location("benchmark", Path(__file__).with_name("summarize-emulator-benchmark.py"))
benchmark = module_from_spec(spec)
spec.loader.exec_module(benchmark)


class BenchmarkSummaryTest(unittest.TestCase):
    def test_frames_multiple_headers_and_invalid_rows(self):
        text = """---PROFILEDATA---
Flags,IntendedVsync,FrameCompleted,
0,100000000,116000000,
1,100000000,200000000,
0,200000000,0,
0,200000000,9223372036854775807,
broken
---PROFILEDATA---
---PROFILEDATA---
FrameCompleted,Flags,IntendedVsync,
240000000,0,200000000,
---PROFILEDATA---"""
        self.assertEqual([16.0, 40.0], benchmark.frame_durations(text))

    def test_memory_and_percentile(self):
        self.assertEqual(12345, benchmark.total_pss("  TOTAL PSS: 12345 TOTAL RSS: 23456"))
        self.assertEqual(789, benchmark.total_pss("    TOTAL     789   123"))
        self.assertIsNone(benchmark.total_pss("unavailable"))
        self.assertEqual(5, benchmark.nearest_rank([5, 1, 2, 4, 3], .95))

    def test_summary_excludes_missing_and_restarted_returns(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            (directory / "launch.csv").write_text("run,total_time_ms,ready_pre_draw_ms\n1,300,200\n2,500,\n")
            (directory / "return.csv").write_text(
                "run,total_time_ms,process_retained,status\n1,80,true,ok\n2,1000,false,ok\n3,0,true,ok\n")
            (directory / "framestats.txt").write_text("")
            (directory / "meminfo.txt").write_text("TOTAL PSS: 123")
            report = benchmark.summarize(directory)
            self.assertIn("retained PID (1/3 valid) (n=1): median 80.00", report)
            self.assertIn("no valid samples", report)
            self.assertIn("123 KiB", report)


if __name__ == "__main__":
    unittest.main()
