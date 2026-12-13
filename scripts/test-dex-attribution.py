#!/usr/bin/env python3
import importlib.util
from pathlib import Path
import struct
import tempfile
import unittest
import zipfile
import warnings

spec = importlib.util.spec_from_file_location("dex_attribution", Path(__file__).with_name("dex-attribution.py"))
dex = importlib.util.module_from_spec(spec)
spec.loader.exec_module(dex)


def fixture():
    # Minimal structural DEX fixture for the diagnostic parser (not executable).
    data = bytearray(320)
    data[:8] = b"dex\n035\0"
    def put(at, *values):
        struct.pack_into("<" + "I"*len(values), data, at, *values)
    put(32, len(data), 112, 0x12345678)
    put(56, 2, 112, 2, 120)
    put(80, 0, 0, 2, 128, 2, 144)
    put(112, 208, 232)
    put(120, 0, 1)
    put(144, 0)
    put(168, 264)
    put(176, 1)
    put(200, 272)
    for offset, name in ((208, b"Landroidx/media3/A;"), (232, b"Lcom/dpsmpx/dplauncher/B;")):
        data[offset:offset+len(name)+2] = bytes([len(name)]) + name + b"\0"
    # zero fields, one direct method, zero virtual; method 0 with code 280.
    data[264:272] = bytes([0,0,1,0,0,1,0x98,2])
    # method 1 with code 300.
    data[272:280] = bytes([0,0,1,0,1,1,0xac,2])
    put(292, 2)
    put(312, 1)
    return bytes(data)


class AttributionTest(unittest.TestCase):
    def test_namespace_and_instruction_counts(self):
        rows = dex.dex_measure(fixture())
        self.assertEqual(rows["media3"], {"classes":1,"defined_methods":1,"code_methods":1,"instruction_bytes":4})
        self.assertEqual(rows["launcher"]["instruction_bytes"], 2)

    def test_invalid_ranges_and_uleb(self):
        original = fixture()
        for offset, value in ((32, 500), (56, 99999), (168, 999), (292, 99999)):
            bad = bytearray(original)
            struct.pack_into("<I", bad, offset, value)
            with self.assertRaises(ValueError):
                dex.dex_measure(bad)
        bad = bytearray(original)
        bad[264:269] = b"\xff"*5
        with self.assertRaises(ValueError):
            dex.dex_measure(bad)

    def test_multidex_and_duplicate_rejection(self):
        with tempfile.TemporaryDirectory() as work:
            path = Path(work)/"fixture.apk"
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("classes.dex", fixture())
                archive.writestr("classes2.dex", fixture())
            self.assertEqual(dex.measure(path)["groups"]["media3"]["instruction_bytes"], 8)
            with warnings.catch_warnings():
                warnings.simplefilter("ignore", UserWarning)
                with zipfile.ZipFile(path, "w") as archive:
                    archive.writestr("classes.dex", fixture())
                    archive.writestr("classes.dex", fixture())
            with self.assertRaisesRegex(ValueError, "Duplicate DEX"):
                dex.measure(path)
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("not.dex", fixture())
            with self.assertRaises(ValueError):
                dex.measure(path)


if __name__ == "__main__":
    unittest.main()
