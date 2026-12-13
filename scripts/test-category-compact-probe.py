#!/usr/bin/env python3
import hashlib
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest
import zipfile
from contextlib import closing
from build_app_categories import schema, Loader
import category_compact_probe as compact


class CompactProbeTest(unittest.TestCase):
    def fixture(self, root):
        source = root / "source.sqlite"
        with closing(sqlite3.connect(source)) as db:
            schema(db)
            Loader(db).add([("org.fdroid.fdroid", "Tools"), ("org.example.Case", "Games"),
                            ("org.example.case", "Tools"), ("org.example.case.child", "Tools")] +
                           [(f"org.example.package{i:04d}", "Tools") for i in range(1100)], 9)
            db.commit()
        return source

    def test_roundtrip_boundaries_case_and_misses(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            source = self.fixture(root)
            with closing(compact.page.connect(source)) as db:
                for size in compact.BLOCK_SIZES:
                    path = root / f"dict-{size}.bin"
                    compact.write_catalog(db, path, size)
                    with closing(compact.Reader(path)) as reader:
                        self.assertEqual(compact.verify(db, reader), 1104)
                        for key in ("org.example.Case", "org.example.case", "org.example.case.child",
                                    "org.example.package0127", "org.example.package0511", "org.example.package1099",
                                    "org.example.package0511.missing", "org.example.CASE", "zzz.missing", "!missing", "é"):
                            expected = db.execute("SELECT category_id,source_id FROM apps WHERE package_name=?", (key,)).fetchone()
                            self.assertEqual(reader.find(key), expected, key)

    def test_64_row_block_boundaries_and_partial_tail(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            source = self.fixture(root)
            path = root / "dict-64.bin"
            with closing(compact.page.connect(source)) as db:
                compact.write_catalog(db, path, 64)
                with closing(compact.Reader(path)) as reader:
                    self.assertEqual(reader.block_size, 64)
                    expected = list(db.execute(compact.APP_SQL))
                    self.assertEqual(list(reader.rows()), expected)
                    for index in (0, 62, 63, 64, 65, 127, 128, 1087, 1088, 1103):
                        key, category, source_id = expected[index]
                        self.assertEqual(reader.find(key), (category, source_id))
                    for invalid_size in (32, 63, 65, 1024):
                        with self.assertRaises(ValueError):
                            compact.write_catalog(db, root / f"bad-{invalid_size}.bin", invalid_size)

    def test_wrong_category_detected_even_with_equal_count(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            source = self.fixture(root)
            path = root / "dict.bin"
            with closing(compact.page.connect(source)) as db:
                compact.write_catalog(db, path, 128)
            with closing(sqlite3.connect(source)) as db:
                db.execute("UPDATE apps SET category_id=(SELECT category_id FROM categories WHERE key='games') "
                           "WHERE package_name='org.example.case'")
                db.commit()
            with closing(compact.page.connect(source)) as db, closing(compact.Reader(path)) as reader:
                with self.assertRaisesRegex(ValueError, "App rows changed"):
                    compact.verify(db, reader)

    def test_bad_header_and_corrupt_block_rejected(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            source = self.fixture(root)
            path = root / "dict.bin"
            with closing(compact.page.connect(source)) as db:
                compact.write_catalog(db, path, 128)
            raw = path.read_bytes()
            bad = root / "bad.bin"
            bad.write_bytes(raw[:20])
            with self.assertRaises(ValueError):
                compact.Reader(bad)
            broken = bytearray(raw)
            broken[compact.HEADER.size] ^= 0xff
            bad.write_bytes(broken)
            with closing(compact.Reader(bad)) as reader:
                with self.assertRaises((ValueError, compact.zlib.error)):
                    reader.block(0)

    def test_full_apk_probe_and_manifest_validation(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            source = self.fixture(root)
            apk = root / "fixture.apk"
            digest = hashlib.sha256(source.read_bytes()).hexdigest()
            manifest = {"schema": 1, "bytes": source.stat().st_size, "sha256": digest, "packages": 1104}
            with zipfile.ZipFile(apk, "w", compression=zipfile.ZIP_DEFLATED) as out:
                out.write(source, "assets/dp_app_categories.sqlite")
                out.writestr("assets/category_manifest.json", json.dumps(manifest))
            result = compact.experiment(apk)
            self.assertEqual(result["input_database_sha256"], digest)
            self.assertEqual(result["packages"], 1104)
            self.assertEqual([x["verified_apps"] for x in result["candidates"]], [1104, 1104, 1104])
            self.assertEqual([x["block_size"] for x in result["candidates"]], [64, 128, 512])
            self.assertTrue(all(x["verified_metadata"] for x in result["candidates"]))
            self.assertEqual(hashlib.sha256(source.read_bytes()).hexdigest(), digest)
            manifest["sha256"] = "0" * 64
            with zipfile.ZipFile(apk, "w") as out:
                out.write(source, "assets/dp_app_categories.sqlite")
                out.writestr("assets/category_manifest.json", json.dumps(manifest))
            with self.assertRaisesRegex(ValueError, "digest mismatch"):
                compact.experiment(apk)


if __name__ == "__main__":
    unittest.main()
