#!/usr/bin/env python3
import hashlib
import importlib.util
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest
import zipfile
from contextlib import closing
from build_app_categories import schema, Loader

spec = importlib.util.spec_from_file_location("page_probe", Path(__file__).with_name("category-page-probe.py"))
probe = importlib.util.module_from_spec(spec)
spec.loader.exec_module(probe)


class PageProbeTest(unittest.TestCase):
    def fixture(self, root):
        db = root / "source.sqlite"
        with closing(sqlite3.connect(db)) as con:
            schema(con)
            Loader(con).add([("org.fdroid.fdroid", "Tools"), ("org.example.Case", "Games"),
                             ("org.example.case", "Tools")] +
                            [(f"org.example.package{i}", "Tools") for i in range(1000)], 9)
            con.commit()
            con.execute("VACUUM")
        apk = root / "fixture.apk"
        manifest = {"schema": 1, "bytes": db.stat().st_size,
                    "sha256": hashlib.sha256(db.read_bytes()).hexdigest(), "packages": 1003}
        with zipfile.ZipFile(apk, "w", compression=zipfile.ZIP_DEFLATED) as out:
            out.write(db, "assets/dp_app_categories.sqlite")
            out.writestr("assets/category_manifest.json", json.dumps(manifest))
        return db, apk

    def test_lossless_candidates_and_exact_apk_input(self):
        with tempfile.TemporaryDirectory() as work:
            db, apk = self.fixture(Path(work))
            original = hashlib.sha256(db.read_bytes()).hexdigest()
            report = probe.experiment(apk)
            self.assertEqual(report["input_database_sha256"], original)
            self.assertEqual(report["baseline"]["page_size"], 4096)
            self.assertEqual([r["page_size"] for r in report["candidates"]], [8192, 16384])
            for row in report["candidates"]:
                self.assertEqual(row["equal_rows"]["apps"], 1003)
                self.assertEqual(row["query_trial"]["queries_per_pass"], 512)
                self.assertGreater(row["deflate6_bytes"], 0)
            self.assertEqual(hashlib.sha256(db.read_bytes()).hexdigest(), original)

    def test_detects_same_count_changed_category(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            db, _ = self.fixture(root)
            changed = root / "changed.sqlite"
            changed.write_bytes(db.read_bytes())
            with closing(sqlite3.connect(changed)) as con:
                con.execute("UPDATE apps SET category_id=(SELECT category_id FROM categories WHERE key='games') "
                            "WHERE package_name='org.example.case'")
                con.commit()
            with closing(probe.connect(db)) as a, closing(probe.connect(changed)) as b:
                with self.assertRaisesRegex(ValueError, "Rows changed: apps"):
                    probe.equivalent(a, b)

    def test_rejects_bad_manifest_digest(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            db, _ = self.fixture(root)
            bad = root / "bad.apk"
            with zipfile.ZipFile(bad, "w", compression=zipfile.ZIP_DEFLATED) as out:
                out.write(db, "assets/dp_app_categories.sqlite")
                out.writestr("assets/category_manifest.json",
                             json.dumps({"schema": 1, "bytes": db.stat().st_size,
                                         "sha256": "0" * 64, "packages": 1003}))
            with self.assertRaisesRegex(ValueError, "digest mismatch"):
                probe.experiment(bad)


if __name__ == "__main__":
    unittest.main()
