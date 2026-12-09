#!/usr/bin/env python3
import hashlib
import json
import pathlib
import tempfile
import unittest
from release_evidence import evidence, verify


class ReleaseEvidenceTest(unittest.TestCase):
    def fixture(self, path, tag, code, payload):
        path.mkdir()
        digest = hashlib.sha256(payload).hexdigest()
        (path / "dp-launcher.apk").write_bytes(payload)
        (path / "dp-launcher.apk.sha256").write_text(digest + "  dp-launcher.apk\n")
        (path / "update.json").write_text(json.dumps({
            "schema": 1, "package": "com.dpsmpx.dplauncher", "apk": "dp-launcher.apk",
            "versionCode": code, "versionName": tag[1:], "tag": tag,
            "size": len(payload), "sha256": digest}))
        (path / "tag.txt").write_text(tag + "\n")

    def test_public_dev_baseline_requires_exact_identity_and_increasing_code(self):
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            old, new = root / "old", root / "new"
            self.fixture(old, "v0.1.2-dev.56", 56, b"public")
            self.fixture(new, "v0.1.2-dev.57", 57, b"candidate")
            sha, run = "a" * 40, "1234"
            proofs = [root / "26.json", root / "35.json"]
            for api, path in zip((26, 35), proofs):
                path.write_text(json.dumps(evidence(old, new, sha, run, api)))
            verify(old, new, sha, run, proofs)
            for tag, code in [("v0.1.2-dev.55", 55), ("v0.1.2-dev.56", 55), ("v0.1.2-dev.56", 57)]:
                other = root / ("bad-" + str(code) + "-" + tag)
                self.fixture(other, tag, code, b"other")
                with self.assertRaises(ValueError):
                    evidence(other, new, sha, run, 26)

    def test_dev57_to_dev58_requires_exact_previous_bytes_and_identity(self):
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            old, new = root / "old", root / "new"
            self.fixture(old, "v0.1.2-dev.57", 57, b"public57")
            self.fixture(new, "v0.1.2-dev.58", 58, b"candidate58")
            sha, run = "a" * 40, "1234"
            proofs = [root / "26.json", root / "35.json"]
            for api, path in zip((26, 35), proofs):
                path.write_text(json.dumps(evidence(old, new, sha, run, api)))
            verify(old, new, sha, run, proofs)
            for i, (tag, code) in enumerate([("v0.1.2-dev.57", 56),
                                              ("v0.1.2-dev.58", 57),
                                              ("v0.1.2-dev.57", 57)]):
                other = root / f"bad{i}"
                self.fixture(other, tag, code, b"different")
                with self.assertRaises(ValueError):
                    verify(other, new, sha, run, proofs)
            (old / "tag.txt").write_text("v0.1.2-dev.56\n")
            with self.assertRaises(ValueError):
                evidence(old, new, sha, run, 26)

    def test_dev58_to_stable_requires_exact_identity(self):
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            old, new = root / "old", root / "new"
            self.fixture(old, "v0.1.2-dev.58", 58, b"public58")
            self.fixture(new, "v0.1.2", 59, b"stable")
            sha, run = "a" * 40, "1234"
            proofs = [root / "26.json", root / "35.json"]
            for api, path in zip((26, 35), proofs):
                path.write_text(json.dumps(evidence(old, new, sha, run, api)))
            verify(old, new, sha, run, proofs)
            other = root / "other"
            self.fixture(other, "v0.1.2-dev.58", 57, b"wrong")
            with self.assertRaises(ValueError):
                evidence(other, new, sha, run, 26)

    def test_exact_artifacts_and_two_distinct_apis(self):
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            old, new = root / "old", root / "new"
            self.fixture(old, "v0.1.0", 52, b"old")
            self.fixture(new, "v0.1.1", 53, b"candidate")
            sha, run = "a" * 40, "1234"
            proofs = [root / "26.json", root / "35.json"]
            for api, path in zip((26, 35), proofs):
                path.write_text(json.dumps(evidence(old, new, sha, run, api)))
            verify(old, new, sha, run, proofs)
            for args in [(old, new, "b" * 40, run, proofs),
                         (old, new, sha, "1235", proofs),
                         (old, new, sha, run, proofs[::-1]),
                         (old, new, sha, run, proofs[:1])]:
                with self.assertRaises(ValueError):
                    verify(*args)
            # Even a different fully self-consistent latest stable asset is rejected.
            other = root / "other"
            self.fixture(other, "v0.1.0", 52, b"different")
            with self.assertRaises(ValueError):
                verify(other, new, sha, run, proofs)
            (new / "dp-launcher.apk").write_bytes(b"tampered")
            with self.assertRaises(ValueError):
                verify(old, new, sha, run, proofs)


if __name__ == "__main__":
    unittest.main()
