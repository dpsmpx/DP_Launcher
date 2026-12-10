#!/usr/bin/env python3
"""Check RU/EN resource coverage and release-note metadata generation without signing."""
import json
import pathlib
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

root = pathlib.Path(__file__).resolve().parents[1]
res = root / "app/src/main/res"
for file in ("strings.xml", "wallpaper_library.xml"):
    def names(folder):
        elements = ET.parse(res / folder / file).getroot()
        return {(e.tag, e.attrib["name"]) for e in elements if "name" in e.attrib and e.attrib.get("translatable") != "false"}
    en, ru = names("values"), names("values-ru")
    assert en == ru, (file, sorted(en-ru), sorted(ru-en))
history = json.loads((root / "docs/release-notes.json").read_text(encoding="utf-8"))
current = history[-1]
with tempfile.TemporaryDirectory() as d:
    out = pathlib.Path(d)
    (out / "dp-launcher.apk").write_bytes(b"fixture only")
    badging = out / "badging.txt"
    badging.write_text("package: name='com.dpsmpx.dplauncher' versionCode='%s' versionName='%s'\n" % (current["code"],current["version"]),encoding="utf-8")
    subprocess.run([sys.executable,str(root/"scripts/release_metadata.py"),str(badging),d],check=True)
    metadata = json.loads((out/"update.json").read_text(encoding="utf-8"))
    assert metadata["history"] == history and metadata["schema"] == 1
    assert len((out/"update.json").read_bytes()) <= 32768
    badging.write_text("package: name='com.dpsmpx.dplauncher' versionCode='9999' versionName='9.9.9'\n",encoding="utf-8")
    assert subprocess.run([sys.executable,str(root/"scripts/release_metadata.py"),str(badging),d],capture_output=True).returncode != 0
print("RU/EN resource coverage and cumulative manifest generation OK")
