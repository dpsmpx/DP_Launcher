#!/usr/bin/env python3
"""Format only the exact signed candidate's bilingual notes for GitHub Releases."""
import json
import pathlib
import sys

data = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
entry = data["history"][-1]
assert entry["code"] == data["versionCode"] and entry["version"] == data["versionName"]
tag = data["tag"]
assert tag == "v" + entry["version"]
base = "https://github.com/dpsmpx/DP_Launcher/blob/" + tag + "/docs/"
print("## English")
for line in entry["en"]:
    print("- " + line)
print("\n[Full changelog](" + base + "CHANGELOG.en.md)")
print("\n## Русский")
for line in entry["ru"]:
    print("- " + line)
print("\n[Полная история изменений](" + base + "CHANGELOG.md)")
print("\nSigned Android 8.0+ APK. Exact-build CI and production upgrade gates passed before publication. Physical-device acceptance remains separate.")
