#!/usr/bin/env python3
"""Check RU/EN resource coverage and release-note metadata generation without signing."""
import json
import pathlib
import re
from collections import Counter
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
    def formats(folder):
        root_xml = ET.parse(res / folder / file).getroot()
        return {e.attrib["name"]: Counter(re.findall(r"%(?:[0-9]+\$)[-+#0 ,(]*[0-9]*(?:\.[0-9]+)?[a-zA-Z]", "".join(e.itertext()))) for e in root_xml if "name" in e.attrib and e.attrib.get("translatable") != "false"}
    assert formats("values") == formats("values-ru"), file + ": positional format mismatch"
history = json.loads((root / "docs/release-notes.json").read_text(encoding="utf-8"))
current = history[-1]
gradle = (root / "app/build.gradle.kts").read_text()
assert int(re.search(r"versionCode\s*=\s*(\d+)", gradle).group(1)) == current["code"]
assert re.search(r'versionName\s*=\s*"([^"]+)"', gradle).group(1) == current["version"]
with tempfile.TemporaryDirectory() as d:
    out = pathlib.Path(d)
    (out / "dp-launcher.apk").write_bytes(b"fixture only")
    badging = out / "badging.txt"
    badging.write_text("package: name='com.dpsmpx.dplauncher' versionCode='%s' versionName='%s'\n" % (current["code"],current["version"]),encoding="utf-8")
    subprocess.run([sys.executable,str(root/"scripts/release_metadata.py"),str(badging),d],check=True)
    metadata = json.loads((out/"update.json").read_text(encoding="utf-8"))
    assert metadata["history"] == history[-len(metadata["history"]):] and metadata["schema"] == 1
    assert metadata["history"][-1] == current and len(metadata["history"]) <= 64
    assert metadata["historyAfterCode"] == (history[-len(metadata["history"])-1]["code"] if len(metadata["history"]) < len(history) else history[0]["code"] - 1)
    assert len((out/"update.json").read_bytes()) <= 32768
    def format_notes(path):
        return subprocess.check_output([sys.executable, str(root/"scripts/release_notes_body.py"), str(path)], text=True)

    body = format_notes(out/"update.json")
    assert current["en"][0] in body and current["ru"][0] in body and "/blob/v"+current["version"]+"/docs/" in body
    assert metadata["apk"] in body and metadata["sha256"] in body
    for version, development in (("1.2.3-dev.42", True), ("1.2.3", False)):
        sample = dict(metadata, versionName=version, tag="v"+version, history=[dict(current, version=version)])
        sample_path = out/"channel.json"
        sample_path.write_text(json.dumps(sample), encoding="utf-8")
        notes = format_notes(sample_path)
        assert ("**Prerelease.**" in notes) == development
        assert ("**Пререлиз.**" in notes) == development
    badging.write_text("package: name='com.dpsmpx.dplauncher' versionCode='9999' versionName='9.9.9'\n",encoding="utf-8")
    assert subprocess.run([sys.executable,str(root/"scripts/release_metadata.py"),str(badging),d],capture_output=True).returncode != 0
print("RU/EN resource coverage and cumulative manifest generation OK")
