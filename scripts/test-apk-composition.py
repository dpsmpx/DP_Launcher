#!/usr/bin/env python3
"""Exercise real ZIP accounting with a small deterministic fixture."""
import hashlib
import importlib.util
from pathlib import Path
import tempfile
import unittest
import warnings
import zipfile

spec = importlib.util.spec_from_file_location("apk_composition", Path(__file__).with_name("apk-composition.py"))
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class CompositionTest(unittest.TestCase):
    def test_exact_sizes_and_digest(self):
        with tempfile.TemporaryDirectory() as work:
            apk = Path(work) / "fixture.apk"
            with zipfile.ZipFile(apk, "w", compression=zipfile.ZIP_DEFLATED) as out:
                out.writestr("assets/dp_app_categories.sqlite", b"a" * 10000)
                out.writestr("assets/config", b"cfg")
                out.writestr("classes.dex", b"dex")
                out.writestr("classes2.dex", b"dex2")
                out.writestr("res/drawable/a.png", b"image")
                out.writestr("resources.arsc", b"table")
                out.writestr("lib/arm64-v8a/libexample.so", b"native")
                out.writestr("AndroidManifest.xml", b"manifest")
                out.writestr("assets/", b"")
            data = module.measure(apk)
            groups = data["groups"]
            self.assertEqual(groups["dex"]["entries"], 2)
            self.assertEqual(groups["resources"]["entries"], 2)
            self.assertEqual(groups["category_database"]["uncompressed_bytes"], 10000)
            self.assertEqual(groups["other_assets"]["entries"], 1)
            self.assertEqual(groups["native_libraries"]["entries"], 1)
            self.assertEqual(groups["other_entries"]["entries"], 1)
            self.assertEqual(data["apk_bytes"], apk.stat().st_size)
            self.assertEqual(data["apk_sha256"], hashlib.sha256(apk.read_bytes()).hexdigest())
            self.assertEqual(sum(r["compressed_bytes"] for r in groups.values()) +
                             data["zip_and_signing_overhead_bytes"], data["apk_bytes"])

    def test_duplicate_entries_rejected(self):
        with tempfile.TemporaryDirectory() as work:
            apk = Path(work) / "duplicate.apk"
            with warnings.catch_warnings():
                warnings.simplefilter("ignore", UserWarning)
                with zipfile.ZipFile(apk, "w") as out:
                    out.writestr("classes.dex", b"one")
                    out.writestr("classes.dex", b"two")
            with self.assertRaisesRegex(ValueError, "Duplicate"):
                module.measure(apk)


if __name__ == "__main__":
    unittest.main()
