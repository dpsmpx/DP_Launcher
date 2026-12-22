#!/usr/bin/env python3
import sys
import tempfile
import unittest
from pathlib import Path
from importlib.util import module_from_spec, spec_from_file_location

spec = spec_from_file_location("benchmark", Path(__file__).with_name("summarize-emulator-benchmark.py"))
benchmark = module_from_spec(spec)
spec.loader.exec_module(benchmark)


class DesktopRenderTest(unittest.TestCase):
    grid = ("I DPLauncherPerf: desktop_grid_v1 construct_us=3100 configure_us=200 adapter_us=700 attach_us=0 "
            "construct_cpu_us=2000 configure_cpu_us=200 adapter_cpu_us=300 attach_cpu_us=0 grid_cpu_us=2500\n")
    log = ("I DPLauncherPerf: desktop_render_v1 grid=grid root_us=500 layout_us=200 slots_us=0 "
           "grid_us=4000 finish_us=100 total_us=4800 cpu_us=3300\n"
           "I DPLauncherPerf: startup_render_ms=5 ready_pre_draw_ms=341\n")

    def test_complete_detail_and_zero_elapsed(self):
        row=benchmark.desktop_render.parse(self.log,341)
        self.assertEqual(4800,row["total_us"])
        self.assertEqual(0,row["slots_us"])
        self.assertEqual(3300,row["cpu_us"])

    def test_nested_grid_preserves_valid_zero_and_legacy_coverage(self):
        detailed = benchmark.desktop_render.parse(self.grid+self.log,341)
        old = benchmark.desktop_render.parse(self.log,341)
        self.assertNotIn("grid_detail",old)
        self.assertEqual(0,detailed["grid_detail"]["attach_cpu_us"])
        self.assertEqual(3100,detailed["grid_detail"]["construct_us"])
        summary = benchmark.desktop_render.summarize([detailed,old])["groups"]["grid"]
        self.assertEqual((2,1,1),(summary["n"],summary["grid_detail"]["n"],summary["grid_detail"]["cpu_n"]))

    def test_grid_breakdown_cannot_be_duplicated_torn_inverted_or_out_of_bounds(self):
        for line in (self.grid+self.grid, self.grid.replace("configure_us=200 ",""),
                     self.grid.replace("attach_us=0","attach_us=1"),
                     self.grid.replace("attach_cpu_us=0","attach_cpu_us=-1"),
                     self.grid.replace("attach_cpu_us=0","attach_cpu_us=-2"),
                     self.grid.replace("grid_cpu_us=2500","grid_cpu_us=3500"),
                     self.grid.replace("2000","3000").replace("2500","3500"),
                     self.grid.replace("construct_us=3100","construct_us=-1")):
            row = benchmark.desktop_render.parse(line+self.log,341)
            self.assertEqual(4000,row["grid_us"])
            self.assertNotIn("grid_detail",row)
        self.assertNotIn("grid_detail",benchmark.desktop_render.parse(self.log+self.grid,341))
        for kind in ("fixed","spans"):
            row = benchmark.desktop_render.parse(self.grid+self.log.replace("grid=grid","grid="+kind),341)
            self.assertNotIn("grid_detail",row)
        self.assertNotIn("grid_detail",benchmark.desktop_render.parse(
            self.grid+self.log.replace("cpu_us=3300","cpu_us=-1"),341))
        self.assertIsNone(benchmark.desktop_render.parse("\n".join(reversed(self.log.splitlines())),341))

    def test_missing_grid_cpu_keeps_elapsed_and_has_its_own_denominator(self):
        unavailable = self.grid.split("construct_cpu_us")[0]+" ".join(
            k+"=-1" for k in benchmark.desktop_render.GRID_CPU)+"\n"
        row = benchmark.desktop_render.parse(unavailable+self.log,341)
        detail = benchmark.desktop_render.summarize([row])["groups"]["grid"]["grid_detail"]
        self.assertEqual((1,0),(detail["n"],detail["cpu_n"]))
        self.assertEqual(3100,detail["median_us"]["construct_us"])
        self.assertNotIn("grid_cpu_us",detail["median_us"])
        self.assertEqual(3300,row["cpu_us"])

    def test_ambiguous_or_unassociated_record_is_not_a_sample(self):
        for log in ("",self.log+self.log,self.log+"desktop_render_v1",self.log+"ready_pre_draw_ms=341",
                    self.log.replace("slots_us=0 ",""),self.log.replace("root_us=500","root_us=-5"),
                    self.log.replace("grid=grid","grid=unknown"),self.log.replace("total_us=4800","total_us=9999"),
                    self.log.replace("render_ms=5","render_ms=3"),self.log.replace("cpu_us=3300","cpu_us=-2")):
            self.assertIsNone(benchmark.desktop_render.parse(log,341))
        self.assertIsNone(benchmark.desktop_render.parse(self.log,340))

    def test_grid_kinds_cpu_coverage_and_partial_runs_stay_separate(self):
        rows=[benchmark.desktop_render.parse(self.log.replace("grid=grid","grid="+kind)
              .replace("cpu_us=3300","cpu_us="+str(cpu)),341)
              for kind,cpu in (("fixed",0),("grid",-1),("fixed",-1),("spans",505))]
        data=benchmark.desktop_render.summarize(rows+[None])
        self.assertEqual((4,5),(data["observed"],data["expected"]))
        fixed=data["groups"]["fixed"]
        self.assertEqual((2,1,0),(fixed["n"],fixed["cpu_n"],fixed["median_us"]["cpu_us"]))
        self.assertNotIn("cpu_us",data["groups"]["grid"]["median_us"])
        self.assertEqual(505,data["groups"]["spans"]["median_us"]["cpu_us"])

    def test_csv_and_individual_logs_must_agree_without_duplicate_runs(self):
        def row(run):
            return dict(run=str(run),status="ok",pid_before="18",pid_after="18",
                        ready_records="1",ready_pre_draw_ms="341")
        with tempfile.TemporaryDirectory() as tmp:
            directory=Path(tmp)
            for run in (1,2,3,4):
                (directory/f"startup-log-{run}.txt").write_text(self.log)
            rows=[row(1),dict(row(2),pid_after="19"),dict(row(3),ready_pre_draw_ms="333"),row(4),row(4),row(5)]
            report,_,_=benchmark.startup_details(directory,rows)
            self.assertEqual((1,6),(report["observed"],report["expected"]))


class CatalogStartupTest(unittest.TestCase):
    log = ("I DPLauncherPerf: catalog_start_v1 schedule_ms=2 dispatch_ms=20 prepare_ms=3 "
           "labels_cpu_us=2000 reconcile_cpu_us=500 predraw_tail_ms=7\n"
           "I DPLauncherPerf: startup_storage_ms=5 startup_initial_ui_ms=3 startup_catalog_ms=55 "
           "startup_reconcile_ms=5 startup_render_ms=9 ready_pre_draw_ms=99\n"
           "I DPLauncherPerf: catalog_pack_ms=1 catalog_scan_ms=4 catalog_metadata_ms=25 "
           "catalog_usage_ms=0 catalog_ui_queue_ms=23\n")

    def test_existing_totals_preserved_and_zero_is_measured(self):
        row = benchmark.catalog_startup.parse(self.log.replace("labels_cpu_us=2000","labels_cpu_us=0"),99)
        self.assertEqual((20,3,7,0),tuple(row[k] for k in ("dispatch_ms","prepare_ms","predraw_tail_ms","labels_cpu_us")))
        self.assertIsNone(benchmark.catalog_startup.parse(self.log,98))
        self.assertIsNone(benchmark.catalog_startup.parse(self.log,True))

    def test_missing_repeated_or_mismatched_logs_are_rejected(self):
        for log in (self.log+self.log,self.log+"catalog_start_v1",self.log+"catalog_pack_ms=",
                    self.log.replace("dispatch_ms=20","dispatch_ms=21"),
                    self.log.replace("catalog_pack_ms=1","catalog_pack_ms=2"),
                    self.log.replace("schedule_ms=2","schedule_ms=-1"),
                    self.log.replace("prepare_ms=3 ",""),
                    self.log.replace("labels_cpu_us=2000","labels_cpu_us=-2"),
                    self.log.replace("predraw_tail_ms=7","predraw_tail_ms=31"),
                    "\n".join(reversed(self.log.splitlines()))):
            self.assertIsNone(benchmark.catalog_startup.parse(log,99),log)

    def test_unavailable_cpu_or_replaced_root_does_not_inflate_coverage(self):
        full = benchmark.catalog_startup.parse(self.log,99)
        partial = benchmark.catalog_startup.parse(self.log.replace("labels_cpu_us=2000","labels_cpu_us=-1")
                                                   .replace("predraw_tail_ms=7","predraw_tail_ms=-1"),99)
        result = benchmark.catalog_startup.summarize([full,partial,None])
        self.assertEqual((2,3),(result["observed"],result["expected"]))
        self.assertEqual(1,result["metrics"]["labels_cpu_us"]["n"])
        self.assertEqual(1,result["metrics"]["predraw_tail_ms"]["n"])
        self.assertEqual(2,result["metrics"]["reconcile_cpu_us"]["n"])

    def test_csv_rows_with_restart_or_duplicate_run_are_not_joined(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            for run in (1,2,3):
                (directory/f"startup-log-{run}.txt").write_text(self.log)
            def row(i):
                return dict(run=str(i),status="ok",pid_before="12",pid_after="12",
                            ready_records="1",ready_pre_draw_ms="99")
            _,result,_ = benchmark.startup_details(directory, [row(1),row(2),row(2),dict(row(3),pid_after="13")])
            self.assertEqual((1,4),(result["observed"],result["expected"]))

    frame = ("I DPLauncherPerf: loading_frame_v1 state=deferred worker_offset_ms=32 pre_offset_ms=43 "
             "dispatch_ms=20 main_cpu_us=3100 pre_to_entry_cpu_us=750 dispatch_process_cpu_ms=21\n")

    def parse_frame(self,log):
        return benchmark.loading_frame.parse(log,benchmark.catalog_startup.parse(log,99))

    def test_loading_pass_timeline_and_independent_cpu_clocks(self):
        row=self.parse_frame(self.frame+self.log)
        self.assertEqual(("deferred","during",9,21),tuple(
            row[k] for k in ("state","phase","pre_to_entry_ms","dispatch_process_cpu_ms")))
        for pre,phase in ((32,"same_ms"),(12,"before"),(40,"during")):
            row=self.parse_frame(self.frame.replace("deferred","allowed").replace("ms=43","ms="+str(pre))+self.log)
            self.assertEqual(phase,row["phase"])
            self.assertEqual(52-pre,row["pre_to_entry_ms"])

    def test_legacy_reordered_duplicate_or_bad_timeline_has_no_frame(self):
        for log in (self.log,self.log+self.frame,self.frame+self.frame+self.log,
                    self.frame+self.log.replace("ready_pre_draw_ms=99","ready_pre_draw_ms=93"),
                    self.frame.replace("dispatch_ms=20","dispatch_ms=21")+self.log,
                    self.frame.replace("ms=32","ms=33")+self.log,
                    self.frame.replace("ms=43","ms=31")+self.log,
                    self.frame.replace("ms=43","ms=53")+self.log,
                    self.frame.replace("ms=43","ms=-1")+self.log,
                    self.frame.replace("deferred","unseen")+self.log,
                    self.frame.replace("deferred","unknown")+self.log,
                    self.frame.replace("us=750","us=3200")+self.log,
                    self.frame.replace("us=750","us=-2")+self.log):
            self.assertIsNone(self.parse_frame(log),log)

    def test_unseen_loading_pass_does_not_inflate_cpu_or_frame_coverage(self):
        unseen=self.frame.replace("deferred","unseen").replace("ms=43","ms=-1").replace("us=750","us=-1")
        row=self.parse_frame(unseen.replace("us=3100","us=0").replace("ms=21","ms=-1")+self.log)
        self.assertNotIn("pre_to_entry_ms",row)
        self.assertNotIn("dispatch_process_cpu_ms",row)
        report=benchmark.loading_frame.summarize([None,row,self.parse_frame(self.frame+self.log)])
        self.assertEqual({"n":2,"median":1550},report["metrics"]["main_cpu_us"])
        self.assertEqual({"n":1,"median":750},report["metrics"]["pre_to_entry_cpu_us"])
        self.assertIn("- Loading frame 2/3 valid cold samples.",list(benchmark.loading_frame.lines(report)))

    def test_loading_samples_need_one_matching_launch_pid_and_run(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory=Path(tmp)
            for run in (1,2,3,4):
                (directory/f"startup-log-{run}.txt").write_text(self.frame+self.log)
            row=dict(run="1",status="ok",pid_before="12",pid_after="12",ready_records="1",ready_pre_draw_ms="99")
            rows=[row,dict(row,run="2"),dict(row,run="2"),dict(row,run="3",pid_after="11"),
                  dict(row,run="4",ready_pre_draw_ms="88")]
            _,_,frames=benchmark.startup_details(directory,rows)
            self.assertEqual((1,5),(frames["observed"],frames["expected"]))
            self.assertEqual({"deferred":1},frames["states"])

    def test_hardware_commit_follows_same_healthy_home_and_counts_reuse(self):
        prefix=self.frame.replace("deferred","allowed reused=1")+self.log
        callback="I DPLauncherPerf: home_commit_v1 ready_ms=99 callback_ms=127\n"
        row=self.parse_frame(prefix+callback)
        self.assertEqual((1,127,28),(row["reused"],row["commit_ms"],row["ready_to_commit_ms"]))
        fallback=self.parse_frame(prefix.replace("reused=1","reused=0"))
        legacy=self.parse_frame(self.frame+self.log)
        report=benchmark.loading_frame.summarize([row,fallback,legacy,None])
        self.assertEqual(dict(observed=2,reused=1),report["reuse"])
        self.assertEqual({"n":1,"median":28},report["metrics"]["ready_to_commit_ms"])
        self.assertIn("- Loading container reused 1/2.",list(benchmark.loading_frame.lines(report)))

    def test_bad_optional_commit_cannot_erase_parent_or_invent_latency(self):
        prefix=self.frame.replace("deferred","allowed reused=0")+self.log
        callback="I DPLauncherPerf: home_commit_v1 ready_ms=99 callback_ms=127\n"
        for log in (prefix,callback+prefix,prefix+callback*2,
                    prefix+callback.replace("99","90"),prefix+callback.replace("127","98")):
            row=self.parse_frame(log)
            self.assertEqual(0,row["reused"])
            self.assertNotIn("commit_ms",row)
            self.assertNotIn("ready_to_commit_ms",row)
        for state in ("allowed reused=-1","allowed reused=2","deferred reused=1"):
            self.assertIsNone(self.parse_frame(self.frame.replace("deferred",state)+self.log))


    attempts = ("catalog_attempts_v1 ready_ms=99 attempts=3 first_ms=5 last_ms=19 "
                "stale=1 gesture=1 inactive=0 failure=0\n")
    draw = "home_draw_v1 ready_ms=99 vsync_ns=9000000 pre_ns=10000000 draw_ns=12000000\n"
    stats = ("home_frame_v1 ready_ms=99 vsync_ns=9000000 intended_ns=8000000 total_ns=28000000 "
             "draw_ns=2300000 sync_ns=0 issue_ns=1600000 swap_ns=85000 gpu_ns=-1 drops=2\n")
    commit = ("home_commit_v1 ready_ms=99 callback_ms=127\n"
              "home_callback_v1 ready_ms=99 vsync_ns=9000000 callback_ns=38000000\n")

    def desktop(self, post="", attempts=None):
        prefix = self.frame.replace("deferred", "allowed reused=1")
        return self.parse_frame((self.attempts if attempts is None else attempts)+prefix+self.log+post)

    area = "home_area_v1 ready_ms=99 loading=1 planned=296x628 actual=296x628\n"

    def test_first_area_checks_both_axes_and_counts_only_measured_rows(self):
        same = self.desktop(attempts=self.area+self.attempts)
        lower = self.desktop(attempts=self.area.replace("296x628","296x604",1).replace("loading=1","loading=0"))
        narrower = self.desktop(attempts=self.area.replace("296x628","248x628",1))
        self.assertEqual((1,0,0),tuple(r["area_matches"] for r in (same,lower,narrower)))
        self.assertEqual((0,24,0),tuple(r["height_delta_px"] for r in (same,lower,narrower)))
        summary = benchmark.loading_frame.summarize([same,lower,narrower,self.desktop(),None])
        self.assertEqual(dict(observed=3,matched=1,from_loading=2),summary["area"])
        self.assertIn("First desktop area 1/3 matched","\n".join(benchmark.loading_frame.lines(summary)))

    def test_stale_duplicate_or_unowned_area_is_excluded(self):
        for area in (self.area*2,self.area.replace("99","90"),self.area.replace("628","0")):
            row = self.desktop(attempts=area+self.attempts)
            self.assertNotIn("area_matches",row)
            self.assertEqual(3,row["attempts"])
        other = self.area+self.frame.replace("deferred","allowed reused=0")+self.log
        self.assertNotIn("area_matches",self.parse_frame(other))
        self.assertNotIn("area_matches",self.desktop(self.area))

    def test_exact_vsync_keeps_draw_cpu_stages_and_callback_separate(self):
        for post in (self.draw+self.stats+self.commit, self.commit+self.draw+self.stats):
            item = self.desktop(post)
            self.assertEqual((2,26,28,2,2.3,0,1.6,0.085,2,1), tuple(item[key] for key in
                ("pre_to_draw_ms","draw_to_callback_ms","frame_total_ms","completion_to_callback_ms",
                 "frame_draw_ms","frame_sync_ms","frame_issue_ms","frame_swap_ms","frame_drops",
                 "frame_start_lag_ms")))
            self.assertNotIn("frame_gpu_ms", item)
            self.assertEqual((3,5,14,83),tuple(item[k] for k in
                ("attempts","first_scan_ms","retry_span_ms","render_begin_ms")))

    folders = ("home_folders_v1 ready_ms=99 vsync_ns=9000000 builds=2 hits=3 "
               "direct=1 bytes=32768 build_us=1450\n")

    def test_artwork_is_owned_by_draw_even_without_frame_metrics(self):
        full = self.desktop(self.draw+self.folders+self.stats)
        self.assertEqual(1450,full["folder_build_us"])
        no_metrics = self.desktop(self.draw+self.folders)
        self.assertEqual(32768,no_metrics["folder_bytes"])
        empty = self.desktop(self.draw+self.folders.replace("builds=2 hits=3","builds=0 hits=0")
                             .replace("direct=1 bytes=32768 build_us=1450","direct=0 bytes=0 build_us=0"))
        legacy = self.desktop(self.draw+self.stats)
        summary = benchmark.loading_frame.summarize([full,no_metrics,empty,legacy,None])
        self.assertEqual(dict(observed=3, builds=4, hits=6, direct=2),summary["folders"])
        self.assertEqual(3,summary["metrics"]["folder_bytes"]["n"])
        self.assertIn("Folder artwork in 3/5 frames: 4 built, 6 reused, 2 drawn directly.",
                      "\n".join(benchmark.loading_frame.lines(summary)))

    def test_bad_artwork_cannot_erase_or_steal_window_measurements(self):
        for bad in (self.folders*2,self.folders.replace("99","90"),self.folders.replace("9000000","9000001"),
                    self.folders.replace("builds=2","builds=0"),self.folders.replace("builds=2","builds=33"),
                    self.folders.replace("32768","524289"),self.folders.replace("32768","8191"),
                    self.folders.replace("hits=3","hits=-1"),self.folders.replace("1450","24001"),
                    self.folders.replace("1450","9223372036854775806")):
            row = self.desktop(self.draw+bad+self.stats)
            self.assertNotIn("folder_builds",row)
            self.assertEqual(28,row["frame_total_ms"])
        for post in (self.folders+self.draw,self.folders,
                     (self.draw+self.folders).replace("vsync_ns=9000000","vsync_ns=0")):
            self.assertNotIn("folder_builds",self.desktop(post))

    def test_api26_without_commit_and_missing_partial_frame(self):
        row = self.desktop(self.draw+self.stats)
        self.assertNotIn("draw_to_callback_ms",row)
        self.assertEqual(28,row["frame_total_ms"])
        draw_only = self.desktop(self.draw+self.commit)
        self.assertNotIn("frame_total_ms",draw_only)
        self.assertEqual(26,draw_only["draw_to_callback_ms"])
        missing = self.desktop(self.stats+self.commit)
        self.assertNotIn("frame_total_ms",missing)
        self.assertEqual(28,missing["ready_to_commit_ms"])

    def test_wrong_window_frame_and_unavailable_total_are_excluded(self):
        for bad in (self.stats*2,self.stats.replace("vsync_ns=9000000","vsync_ns=9000001"),
                    self.stats.replace("ready_ms=99","ready_ms=98"),self.stats.replace("drops=2","drops=-1"),
                    self.stats.replace("8000000 ","9500000 ",1),
                    self.stats.replace("28000000","9223372036854775807"),
                    self.stats.replace("28000000","3000000"),self.stats.replace("28000000","0"),
                    self.stats.replace("28000000","-1")):
            row = self.desktop(self.draw+bad+self.commit)
            self.assertNotIn("frame_total_ms",row)
            self.assertEqual(26,row["draw_to_callback_ms"])

    def test_canceled_or_unknown_tick_cannot_steal_another_window_sample(self):
        for draw in (self.draw*2,self.draw.replace("99","90"),self.draw.replace("12000000","9000000"),
                     self.draw.replace("9000000","11000000"),self.draw.replace("12000000","-1")):
            row = self.desktop(draw+self.stats+self.commit)
            self.assertNotIn("pre_to_draw_ms",row)
            self.assertNotIn("frame_total_ms",row)
        unknown = self.desktop((self.draw+self.stats+self.commit).replace("vsync_ns=9000000","vsync_ns=0"))
        self.assertNotIn("frame_total_ms",unknown)
        self.assertEqual(2,unknown["pre_to_draw_ms"])

    def test_callback_before_gpu_completion_stays_signed(self):
        early = self.desktop(self.draw+self.commit+self.stats.replace("28000000","33000000")
                             .replace("gpu_ns=-1","gpu_ns=5000000"))
        self.assertEqual(-3,early["completion_to_callback_ms"])
        self.assertEqual(5,early["frame_gpu_ms"])
        late = self.desktop(self.draw+self.stats+self.commit)
        summary = benchmark.loading_frame.summarize([early,late,self.desktop(self.draw,attempts=""),None])
        self.assertEqual({"earlier":1,"same":0,"later":1},summary["callback_order"])
        self.assertEqual(2,summary["scans"]["retried"])
        self.assertEqual(2,summary["scans"]["discarded"]["stale"])
        self.assertEqual(2,summary["metrics"]["frame_total_ms"]["n"])
        self.assertEqual(3,summary["metrics"]["pre_to_draw_ms"]["n"])
        self.assertIn("Repeated initial scan 2/2","\n".join(benchmark.loading_frame.lines(summary)))

    def test_high_resolution_callback_requires_same_frame_and_matching_elapsed_gap(self):
        for text in (self.commit.replace("9000000","9000001"), self.commit.replace("38000000","11000000"),
                     self.commit.replace("38000000","83000000"),self.commit.split("\n",1)[1]):
            row = self.desktop(self.draw+self.stats+text)
            self.assertNotIn("draw_to_callback_ms",row)
            self.assertNotIn("completion_to_callback_ms",row)
            self.assertEqual(28,row["frame_total_ms"])

    def test_attempts_must_balance_and_fit_first_publication(self):
        for bad in (self.attempts*2,self.attempts.replace("stale=1","stale=0"),
                    self.attempts.replace("last_ms=19","last_ms=24"),self.attempts.replace("first_ms=5","first_ms=20"),
                    self.attempts.replace("ready_ms=99","ready_ms=88"),self.attempts.replace("inactive=0","inactive=-1"),
                    self.attempts.replace("attempts=3","attempts=1").replace("stale=1 gesture=1","stale=0 gesture=0")):
            row = self.desktop(self.draw,bad)
            self.assertNotIn("attempts",row)
            self.assertEqual(2,row["pre_to_draw_ms"])


class GridBindingTest(unittest.TestCase):
    def record(self, phase, start, first, steps, icons=24):
        return (f"I DPWindowFrames: DP_GRID_BIND scenario={phase} steps={steps} from={start} "
                f"first={first} last={first+23} attached=24 count=2010 "
                f"calls=24 reused=18 icons={icons} wall_ns=240000 cpu_ns=120000\n")

    def setUp(self):
        self.home = self.record("desktop_bind", 0, 0, 0, icons=6)
        self.folder = self.record("folder_bind", 1986, 0, 0)
        self.forward = self.record("folder_forward", 0, 72, 24)
        self.back = self.record("folder_back", 72, 0, 24)
        self.complete = self.home+self.folder+self.forward+self.back

    def test_virtualized_bind_and_round_trip(self):
        records = benchmark.grid_bindings.parse(self.complete)
        self.assertEqual(list(benchmark.grid_bindings.PHASES),list(records))
        self.assertEqual(6,records["desktop_bind"]["icons"])
        self.assertEqual(18,records["folder_forward"]["reused"])
        self.assertEqual(0,records["folder_back"]["first"])

    def test_bad_counts_duplicate_or_truncated_records(self):
        for old,new in (("calls=24","calls=0"), ("reused=18","reused=25"), ("icons=6","icons=30"),
                        ("first=0","first=1"), ("attached=24","attached=42"), ("count=2010","count=24"),
                        ("steps=0","steps=1"), ("cpu_ns=120000","cpu_ns=-2"), ("wall_ns=240000","wall_ns=0"),
                        ("cpu_ns=120000",""), ("wall_ns=240000","wall_ns="+"7"*30)):
            self.assertFalse(benchmark.grid_bindings.parse(self.home.replace(old,new)),old)
        self.assertFalse(benchmark.grid_bindings.parse(self.home+self.home))
        self.assertFalse(benchmark.grid_bindings.parse(self.home+"DP_GRID_BIND scenario=desktop_bind"))

    def test_missing_position_change_or_broken_series_is_not_a_scroll(self):
        for forward in ("",self.forward+self.forward,self.record("folder_forward",0,0,24),
                        self.forward.replace("from=0","from=12"), self.forward.replace("count=2010","count=2020"),
                        self.forward.replace("steps=24","steps=23"),self.forward.replace("icons=24","icons=22")):
            rows = benchmark.grid_bindings.parse(self.folder+forward+self.back)
            self.assertEqual(["folder_bind"],list(rows))
        for back in (self.back.replace("from=72","from=24"),self.record("folder_back",72,12,24)):
            self.assertNotIn("folder_back",benchmark.grid_bindings.parse(self.folder+self.forward+back))
        self.assertFalse(benchmark.grid_bindings.parse(self.forward+self.back))

    def test_elapsed_interval_and_cpu_are_independent(self):
        phase = "desktop_bind"
        def line(cpu, elapsed, draws):
            return benchmark.grid_bindings.summary(
                self.home.replace("cpu_ns=120000",f"cpu_ns={cpu}"),
                {phase:elapsed},draws,{phase:"observed"})[0]
        self.assertIn("no unique valid",line(0,239999,{}))
        self.assertIn("CPU unavailable",line(-1,240000,{}))
        self.assertIn("CPU 0.00 us",line(0,300000,{}))
        self.assertIn("draw observation incomplete",line(10,300000,{phase:(2,False)}))
        self.assertIn("Frame coverage observed",line(10,300000,{phase:(1,True)}))

    def test_report_joins_correct_frames_and_marks_partial_captures(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            for name in ("launch.csv","return.csv","framestats.txt","meminfo.txt"):
                (directory/name).write_text("")
            frames = directory/"window-frame-metrics.txt"
            frames.write_text(self.complete+"".join(
                f"DP_WINDOW_INTERVAL scenario={p} elapsed_ns=100000000\n"
                f"DP_WINDOW_DRAW scenario={p} callbacks=2 stable=true\n"
                f"DP_WINDOW_FRAMES scenario={p} received=2 dropped={int(p=='folder_back')} "
                "invalid=0 overflow=0 first_draw=0 drained=true samples_ns=14000000,16000000\n"
                for p in benchmark.grid_bindings.PHASES))
            report = benchmark.summarize(directory)
            self.assertIn("folder_forward (24 scroll steps, first slot 0 → 72)",report)
            self.assertIn("Mean getView wall 10.00 us, UI CPU 5.00 us",report)
            self.assertEqual(3,report.count("Frame coverage observed."))
            self.assertIn("Frame coverage partial (dropped/invalid/overflow)",report)
            frames.write_text("DP_WINDOW_INTERVAL scenario=catalog_scale_50 elapsed_ns=33\n")
            self.assertNotIn("Grid desktop_bind",benchmark.summarize(directory))


class BenchmarkSummaryTest(unittest.TestCase):
    def test_command_capture_preserves_output_status_and_independent_wall(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "start-1.txt"
            command = [sys.executable, "-c", "import sys; print('Status: ok'); print('diagnostic', file=sys.stderr); sys.exit(7)"]
            self.assertEqual(7, benchmark.capture_command(path, command))
            self.assertEqual("Status: ok\n", path.read_text())
            self.assertEqual("diagnostic\n", path.with_suffix(".stderr.txt").read_text())
            self.assertGreater(int(path.with_suffix(".wall-ns").read_text()), 0)
            self.assertEqual(0, benchmark.capture_command(path, [sys.executable, "-c", "print('new')"]))
            self.assertEqual("new\n", path.read_text())
            self.assertEqual("", path.with_suffix(".stderr.txt").read_text())

    def test_host_wall_is_independent_and_flags_inconsistent_device_timer(self):
        rows = [{"run":"1","total_time_ms":"79479","wait_time_ms":"501","host_wall_ns":"700000000","status":"ok"},
                {"run":"2","total_time_ms":"400","wait_time_ms":"430","host_wall_ns":"500000000","status":"ok"},
                {"run":"3","host_wall_ns":None,"status":"error"}]
        self.assertEqual([700.0,500.0],benchmark.host_timings(rows))
        self.assertEqual([79479,400],benchmark.timings(rows,"total_time_ms"))
        warnings = benchmark.timing_warnings(rows,"Cold")
        self.assertEqual(2,len(warnings))
        self.assertIn("host command wall 700.00 ms",warnings[1])
        self.assertIn("retained",warnings[1])
        self.assertEqual([],benchmark.timing_warnings(rows[1:],"Cold"))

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
        _, counts = benchmark.frame_diagnostics(text)
        self.assertEqual(dict(blocks=2,headers=2,valid=2,flagged=1,incomplete=2,malformed=1),counts)

    def test_window_metrics_reports_drops_and_rejects_inconsistent_records(self):
        prefix = "DP_WINDOW_FRAMES scenario=folder_video received=3 dropped=4 invalid=1 overflow=0 first_draw=1 drained=true samples_ns="
        self.assertEqual([("folder_video",3,4,1,0,1,True,[12.0,25.0])],
                         benchmark.window_frame_metrics(prefix+"12000000,25000000"))
        self.assertEqual([],benchmark.window_frame_metrics(prefix+"12000000"))
        self.assertEqual([],benchmark.window_frame_metrics(prefix+"0,25000000"))
        self.assertEqual([],benchmark.window_frame_metrics(prefix+"12000000,"))
        self.assertFalse(benchmark.window_frame_metrics(prefix.replace("drained=true","drained=false")+"12000000,25000000")[0][6])
        self.assertEqual([("folder_video",0,0,0,0,0,True,[])],
                         benchmark.window_frame_metrics("DP_WINDOW_FRAMES scenario=folder_video received=0 dropped=0 invalid=0 overflow=0 first_draw=0 drained=true samples_ns="))

    def test_draw_observation_distinguishes_no_draw_from_missing_metrics(self):
        phases = benchmark.CATALOG_FRAME_PHASES
        phase = phases[3]
        prefix = f"DP_WINDOW_DRAW scenario={phase} callbacks="
        self.assertEqual({phase:(0,True)},benchmark.window_draw_records(prefix+"0 stable=true"))
        self.assertEqual({},benchmark.window_draw_records(prefix+"0 stable=true\n"+prefix+"1 stable=true"))
        self.assertEqual({},benchmark.window_draw_records(prefix+"-1 stable=true"))
        self.assertEqual({phase:(2,False)},benchmark.window_draw_records(prefix+"2 stable=false"))
        intervals = {phase:100000000}
        empty = (phase,0,0,0,0,0,True,[])
        def state(record, draw):
            return benchmark.catalog_frame_coverage([record],intervals,draw)[phase]
        self.assertEqual("no draw callbacks observed",state(empty,{phase:(0,True)}))
        self.assertEqual("draw observed; no valid frame samples",state(empty,{phase:(2,True)}))
        self.assertEqual("no valid drained samples",state(empty,{phase:(0,False)}))
        self.assertEqual("no valid drained samples",state(empty,{}))
        self.assertEqual("no valid drained samples",state((phase,0,1,0,0,0,True,[]),{phase:(0,True)}))
        self.assertEqual("no valid drained samples",state((phase,0,0,0,0,0,False,[]),{phase:(0,True)}))
        self.assertEqual("observed",state((phase,1,0,0,0,0,True,[12.0]),{phase:(0,True)}))

    def test_paced_phase_coverage_requires_unique_interval_and_drained_samples(self):
        phases = benchmark.CATALOG_FRAME_PHASES
        records = [(p,1,0,0,0,0,True,[16.0]) for p in phases]
        intervals = {p:100000000 for p in phases}
        self.assertEqual(["observed"]*len(phases),list(benchmark.catalog_frame_coverage(records,intervals).values()))
        records[1]=(phases[1],1,2,0,0,0,True,[16.0])
        records[2]=(phases[2],0,0,0,0,0,True,[])
        records[3]=(phases[3],1,0,0,0,0,False,[16.0])
        intervals.pop(phases[4])
        records.append(records[5])
        self.assertEqual(["observed","partial (dropped/invalid/overflow)","no valid drained samples",
                          "no valid drained samples","missing/ambiguous","missing/ambiguous","observed"]+
                         ["observed"]*4,list(benchmark.catalog_frame_coverage(records,intervals).values()))
        text = ("DP_WINDOW_INTERVAL scenario=a elapsed_ns=12\n"
                "DP_WINDOW_INTERVAL scenario=b elapsed_ns=42\n"
                "DP_WINDOW_INTERVAL scenario=a elapsed_ns=14\n"
                "DP_WINDOW_INTERVAL scenario=c elapsed_ns=0\n")
        self.assertEqual({"b":42},benchmark.window_intervals(text))

    def test_memory_and_percentile(self):
        self.assertEqual(12345, benchmark.total_pss("  TOTAL PSS: 12345 TOTAL RSS: 23456"))
        self.assertEqual(789, benchmark.total_pss("    TOTAL     789   123"))
        self.assertIsNone(benchmark.total_pss("unavailable"))
        self.assertEqual(5, benchmark.nearest_rank([5, 1, 2, 4, 3], .95))

    def test_startup_phases_and_memory_categories(self):
        text = ("Native Heap  999  111\nApp Summary\n"
                "Java Heap: 123 456\nNative Heap: 42 100\nCode: 0 200\n"
                "TOTAL PSS: 165 TOTAL RSS: 756\nGraphics: 900\n")
        self.assertEqual({"Java Heap": 123, "Native Heap": 42, "Code": 0},
                         benchmark.memory_breakdown(text))
        self.assertEqual({}, benchmark.memory_breakdown("Native Heap: 100"))
        phases = ("log startup_storage_ms=1 startup_initial_ui_ms=2 startup_catalog_ms=3 "
                  "startup_reconcile_ms=4 startup_render_ms=5 ready_pre_draw_ms=20\n"
                  "startup_storage_ms=broken\n")
        self.assertEqual([(1, 2, 3, 4, 5, 20)], benchmark.startup_phases(phases))
        detail = ("catalog_pack_ms=0 catalog_scan_ms=123 catalog_metadata_ms=8 "
                  "catalog_usage_ms=2 catalog_ui_queue_ms=5\n"
                  "catalog_pack_ms=bad\n")
        self.assertEqual([(0, 123, 8, 2, 5)], benchmark.catalog_phases(detail))
        self.assertEqual([], benchmark.catalog_phases(phases))

    def test_independent_timing_fields_keep_inconsistent_sample(self):
        rows = [{"run": "1", "total_time_ms": "81831", "wait_time_ms": "626", "this_time_ms": "609", "status": "ok"},
                {"run": "2", "total_time_ms": "400", "wait_time_ms": "430", "status": "ok"},
                {"run": "3", "total_time_ms": "", "wait_time_ms": "bad", "status": "error"}]
        self.assertEqual([81831, 400], benchmark.timings(rows, "total_time_ms"))
        self.assertEqual([626, 430], benchmark.timings(rows, "wait_time_ms"))
        self.assertEqual(1, len(benchmark.timing_warnings(rows, "Cold")))
        self.assertIn("retained", benchmark.timing_warnings(rows, "Cold")[0])
        self.assertFalse(benchmark.valid_start(rows[2]))
        self.assertIsNone(benchmark.positive({"v": "0"}, "v"))
        self.assertIsNone(benchmark.positive({"v": "²"}, "v"))

    def test_readiness_and_return_require_unambiguous_pid_evidence(self):
        ready = {"status": "ok", "pid_before": "12", "pid_after": "12", "ready_records": "1"}
        self.assertTrue(benchmark.valid_ready(ready))
        for changed in ({"pid_after":"13"}, {"ready_records":"2"}, {"ready_records":"0"},
                        {"pid_before":None}, {"pid_after":""}, {"status":"error"}):
            self.assertFalse(benchmark.valid_ready(dict(ready, **changed)))
        self.assertTrue(benchmark.valid_ready({"status":"ok"}))
        returned = {"process_retained":"true", "status":"ok", "background_status":"ok",
                    "pid_before":"12", "pid_background":"12", "pid_after":"12"}
        self.assertTrue(benchmark.valid_return(returned))
        for changed in ({"pid_background":"13"}, {"pid_after":"13"}, {"pid_before":"0"},
                        {"pid_background":None}, {"process_retained":"false"}, {"background_status":"error"}):
            self.assertFalse(benchmark.valid_return(dict(returned, **changed)))
        self.assertFalse(benchmark.valid_return({"process_retained":"true","pid_before":"12"}))
        self.assertTrue(benchmark.valid_return({"process_retained":"true"}))
        self.assertIsNone(benchmark.positive({"v":None},"v"))

    def test_lifecycle_missing_and_duplicate_phases_are_not_comparable(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            (directory / "lifecycle.csv").write_text(
                "phase,pid_before,pid_after,status\nforeground,12,12,ok\n"
                "foreground,12,12,ok\nreturned,12,12,ok\n")
            for phase in ("foreground","background30","returned"):
                (directory / f"memory-{phase}.txt").write_text("TOTAL PSS: 123")
            self.assertTrue(all("unavailable" in line for line in benchmark.lifecycle_memory(directory)))

    def test_lifecycle_rejects_restarted_or_missing_process(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            (directory / "lifecycle.csv").write_text("phase,pid_before,pid_after,status\nforeground,12,12,ok\nbackground30,12,12,ok\nreturned,13,13,ok\n")
            for phase in ("foreground", "background30", "returned"):
                (directory / f"memory-{phase}.txt").write_text("TOTAL PSS: 123")
            result = benchmark.lifecycle_memory(directory)
            self.assertIn("123 KiB PSS", result[0])
            self.assertIn("123 KiB PSS", result[1])
            self.assertIn("unavailable", result[2])
            (directory / "memory-background30.txt").unlink()
            self.assertIn("unavailable", benchmark.lifecycle_memory(directory)[1])

    def test_category_phase_parser_separates_extraction_and_fallback(self):
        prefix = "category_lookup_ms=70 category_packages=50 category_batch_queries=1 category_single_queries=0 "
        text = (prefix + "category_available=true category_open_ms=60 category_sql_ms=10 category_projection_ms=12 category_extracted=true\n"
                + prefix + "category_available=false category_open_ms=70 category_sql_ms=0 category_projection_ms=4 category_extracted=false\n"
                + prefix + "category_available=true\n")
        self.assertEqual([(70,50,1,0,True,60,10,12,True),(70,50,1,0,False,70,0,4,False)],
                         benchmark.category_phases(text))

    def test_extraction_phases_require_complete_extracted_record(self):
        text = ("category_extracted=true category_copy_ms=100 category_sync_ms=20 category_validate_ms=3 category_publish_ms=4\n"
                "category_extracted=false category_copy_ms=1 category_sync_ms=1 category_validate_ms=1 category_publish_ms=1\n"
                "category_extracted=true category_copy_ms=100 category_sync_ms=20\n"
                "category_extracted=true category_copy_ms=0 category_sync_ms=0 category_validate_ms=0 category_publish_ms=0\n")
        self.assertEqual([(100,20,3,4),(0,0,0,0)], benchmark.extraction_phases(text))

    def test_buffer_trial_comparison_requires_complete_same_asset_series(self):
        def row(r,b,digest="a"*64):
            return f"DP_CATEGORY_IO round={r} buffer={b} bytes=1234 copy_ms=10 cpu_ms=8 sync_ms=2 reads=1 sha256={digest}\n"
        rows = [row(r,b) for r in (1,2) for b in (32768,131072,524288)]
        self.assertEqual(6,len(benchmark.buffer_trials("".join(rows))))
        self.assertEqual([],benchmark.buffer_trials("".join(rows[:-1])))
        self.assertEqual([],benchmark.buffer_trials("".join(rows[:-1]+[rows[0]])))
        self.assertEqual([],benchmark.buffer_trials("".join(rows[:-1]+[row(2,524288,"b"*64)])))
        self.assertEqual([(100,80,5)],benchmark.extraction_cpu_phases(
            "category_extracted=true category_copy_ms=100 category_sync_ms=2 category_validate_ms=3 category_publish_ms=4 category_copy_cpu_ms=80 category_read_calls=5"))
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


    def test_synthetic_folder_scale_records_require_complete_numeric_evidence(self):
        text = ("catalog_scale=50 items=50 adapter_count=60 attached=48 open_folder_us=123 "
                "scroll_request_us=456 process_pss_kib=42000 last_bound=true\n"
                "catalog_scale=200 items=199 adapter_count=204 attached=80 open_folder_us=123 "
                "scroll_request_us=456 process_pss_kib=42000 last_bound=true\n"
                "catalog_scale=500 items=500 adapter_count=504 attached=90 open_folder_us=0 "
                "scroll_request_us=456 process_pss_kib=42000 last_bound=false\n"
                "catalog_scale=2000 items=2000 adapter_count=2005 attached=78 open_folder_us=123 "
                "scroll_request_us=456 process_pss_kib=42000 last_bound=true\n"
                "catalog_scale=2000 items=2000 adapter_count=2005 attached=78 open_folder_us=123 "
                "scroll_request_us=456 process_pss_kib=42000 last_bound=true\n")
        self.assertEqual([
            (50,50,60,48,123,456,42000,True),
            (200,199,204,80,123,456,42000,True),
            (500,500,504,90,0,456,42000,False),
            (2000,2000,2005,78,123,456,42000,True),
            (2000,2000,2005,78,123,456,42000,True),
        ],benchmark.catalog_scale_records(text))

    def test_real_catalog_parser_requires_a_complete_personal_profile_record(self):
        valid = ("personal_packages=12 launchable_activities=19 direct_query_us=123 "
                 "first_scan_us=456 repeat_scan_us=111 process_pss_kib=42000 "
                 "personal_state=READY authoritative=true")
        text = (valid + "\n"
                + "personal_packages=12 launchable_activities=19 direct_query_us=123 "
                  "first_scan_us=456 process_pss_kib=42000 personal_state=READY authoritative=true\n"
                + valid.replace("personal_state=READY", "personal_state=FAILED") + "\n")
        self.assertEqual([(12,19,123,456,111,42000,"READY",True,None)],
                         benchmark.catalog_real_records(text))

    def test_installed_fixture_record_and_baseline_attribution(self):
        real = ("personal_packages=12 launchable_activities=19 direct_query_us=123 "
                "first_scan_us=456 repeat_scan_us=111 process_pss_kib=42000 "
                "personal_state=READY authoritative=true controlled_fixture=true")
        self.assertEqual([(12,19,123,456,111,42000,"READY",True,True)],
                         benchmark.catalog_real_records(real))
        self.assertEqual([(103,121)], benchmark.catalog_fixture_records(
            "fixture_primary_delta=passed disable_ms=103 restore_ms=121 aliases=2\n"
            "fixture_primary_delta=passed disable_ms=103 aliases=2\n"
            "fixture_primary_delta=passed disable_ms=103 restore_ms=121 aliases=1"))
        self.assertEqual([(104,122)], benchmark.catalog_fixture_records(
            "fixture_primary_delta=passed disable_ms=104 restore_ms=122 aliases=3"))

    def test_summary_reports_missing_and_valid_synthetic_scale_profiles(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            (directory / "launch.csv").write_text("run,total_time_ms,ready_pre_draw_ms\n1,300,200\n")
            (directory / "return.csv").write_text("run,total_time_ms,process_retained,status\n1,80,true,ok\n")
            (directory / "framestats.txt").write_text("")
            (directory / "meminfo.txt").write_text("TOTAL PSS: 123")
            (directory / "ui-scale.txt").write_text(
                "catalog_scale=50 items=50 adapter_count=60 attached=48 open_folder_us=123 "
                "scroll_request_us=456 process_pss_kib=42000 last_bound=true\n"
                "personal_packages=12 launchable_activities=19 direct_query_us=123 first_scan_us=456 "
                "repeat_scan_us=111 process_pss_kib=42000 personal_state=READY authoritative=true controlled_fixture=true\n"
                "fixture_primary_delta=passed disable_ms=103 restore_ms=121 aliases=2\n")
            report = benchmark.summarize(directory)
            self.assertIn("Synthetic folder grid 50: 48 attached views for 50 real items", report)
            self.assertIn("Synthetic folder grid 200: missing/ambiguous record", report)
            self.assertIn("Real LauncherApps personal catalog: 12 packages / 19 launchable activities", report)
            self.assertIn("not a physical/OEM catalog acceptance", report)
            self.assertIn("Controlled QA APK included in baseline: true", report)
            self.assertIn("primary alias disable/recovery passed (103 ms / 121 ms", report)
            self.assertIn("2,750 WEB entries", report)
            self.assertIn("synchronous requests, not presentation latency", report)


if __name__ == "__main__":
    unittest.main()
