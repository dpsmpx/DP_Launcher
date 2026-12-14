#!/usr/bin/env python3
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("cpu", Path(__file__).with_name("emulator-cpu-window.py"))
cpu = importlib.util.module_from_spec(spec)
spec.loader.exec_module(cpu)


def stat(pid=17, user=11, system=7, start=1234):
    # State is field 3; utime/stime are 14/15 and starttime is 22.
    fields = ["S"] + ["0"]*19
    fields[11], fields[12], fields[19] = map(str, (user, system, start))
    return f"{pid} (app (test) name) " + " ".join(fields)


def sample(host, **kwargs):
    return dict(cpu.parse_stat(stat(**kwargs)), host_ns=host, read_ns=10_000_000)


class CpuWindowTest(unittest.TestCase):
    def test_comm_with_parentheses_and_spaces(self):
        self.assertEqual(dict(pid=17,user_ticks=11,system_ticks=7,start_ticks=1234),cpu.parse_stat(stat()))
        for raw in ("", "17 (x) S 1", stat(user=-1), stat(start=0)):
            with self.assertRaises(ValueError):
                cpu.parse_stat(raw)

    def test_known_tick_rate_and_zero_cpu(self):
        a,b = sample(1_000_000_000),sample(31_000_000_000,user=41,system=17)
        d=cpu.delta(a,b,100)
        self.assertEqual(40,d["total_ticks"])
        self.assertEqual(400,d["process_cpu_ms"])
        self.assertAlmostEqual(4/3,d["mean_one_core_percent"])
        self.assertEqual(0,cpu.delta(a,sample(31_000_000_000),100)["process_cpu_ms"])

    def test_no_assumed_clock_rate(self):
        a,b=sample(1_000_000_000),sample(31_000_000_000,user=12)
        for hz in (None,0,-1,True,100001):
            self.assertNotIn("process_cpu_ms",cpu.delta(a,b,hz))

    def test_reject_reused_pid_counter_rollback_or_invalid_interval(self):
        a=sample(1_000_000_000)
        for b in (sample(31_000_000_000,pid=18),sample(31_000_000_000,start=1235),
                  sample(31_000_000_000,user=10),sample(1_000_000_000),
                  sample(1_010_000_000)):
            with self.assertRaises(ValueError):
                cpu.delta(a,b,100)

    def test_summary_revalidates_raw_delta_and_reports_missing_rate(self):
        with tempfile.TemporaryDirectory() as temp:
            path=Path(temp)
            a,b=sample(1_000_000_000),sample(31_000_000_000,user=12)
            report=dict(schema=1,phase="foreground_idle",status="observed",before=a,after=b,delta=cpu.delta(a,b))
            file=path/"cpu-foreground_idle.json"
            file.write_text(json.dumps(report))
            self.assertIn("1 ticks",cpu.summary(path)[0])
            self.assertIn("CLK_TCK unavailable",cpu.summary(path)[0])
            report["delta"]["total_ticks"]=99
            file.write_text(json.dumps(report))
            self.assertIn("unavailable",cpu.summary(path)[0])

    def test_unavailable_is_not_zero(self):
        with tempfile.TemporaryDirectory() as temp:
            path=Path(temp)
            (path/"cpu-background_idle.json").write_text('{"schema":1,"phase":"background_idle","status":"unavailable"}')
            self.assertIn("unavailable",cpu.summary(path)[0])
            self.assertNotIn("0 ticks",cpu.summary(path)[0])


if __name__ == "__main__":
    unittest.main()
