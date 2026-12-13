#!/usr/bin/env python3
"""Exercise real host export before device transfer, without network."""
from contextlib import closing
import hashlib
import importlib.util
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest
import zipfile
from build_app_categories import schema, Loader

spec = importlib.util.spec_from_file_location("prepare", Path(__file__).with_name("prepare-compact-android-qa.py"))
prepare = importlib.util.module_from_spec(spec)
spec.loader.exec_module(prepare)


class ExportTest(unittest.TestCase):
    def fixture(self, root, bad_digest=False):
        source = root / "source.sqlite"
        with closing(sqlite3.connect(source)) as db:
            schema(db)
            Loader(db).add([("org.fdroid.fdroid", "Tools"), ("org.example.Case", "Games"),
                            ("org.example.case", "Tools")], 9)
            db.commit()
        digest = hashlib.sha256(source.read_bytes()).hexdigest()
        apk = root / "fixture.apk"
        with zipfile.ZipFile(apk, "w", compression=zipfile.ZIP_DEFLATED) as out:
            out.write(source, "assets/dp_app_categories.sqlite")
            out.writestr("assets/category_manifest.json", json.dumps({
                "schema": 1, "bytes": source.stat().st_size,
                "sha256": "0"*64 if bad_digest else digest, "packages": 3}))
        return apk, digest

    def test_exact_input_and_all_candidates(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            apk, digest = self.fixture(root)
            output = root / "candidates"
            report = prepare.prepare(apk, output)
            self.assertEqual(report["source"]["sha256"], digest)
            self.assertEqual(report["apk"], prepare.fingerprint(apk))
            self.assertEqual(report["packages"], 3)
            self.assertEqual(json.loads((output / "manifest.json").read_text()), report)
            self.assertEqual([row["block_size"] for row in report["candidates"]], [64, 128, 512])
            for row in report["candidates"]:
                path = output / row["file"]
                self.assertEqual(row["sha256"], hashlib.sha256(path.read_bytes()).hexdigest())
                self.assertEqual(row["bytes"], path.stat().st_size)
                with closing(prepare.compact.Reader(path)) as reader:
                    self.assertEqual(len(list(reader.rows())), 3)
            with self.assertRaisesRegex(ValueError, "must be empty"):
                prepare.prepare(apk, output)

    def test_wrong_digest_does_not_publish_candidates(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            apk, _ = self.fixture(root, bad_digest=True)
            output = root / "candidates"
            with self.assertRaisesRegex(ValueError, "Source digest mismatch"):
                prepare.prepare(apk, output)
            self.assertEqual(list(output.iterdir()), [])


if __name__ == "__main__":
    unittest.main()
