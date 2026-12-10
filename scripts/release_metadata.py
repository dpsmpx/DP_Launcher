#!/usr/bin/env python3
"""Build a narrow update manifest from the signed APK, not from user input."""
import hashlib
import json
import pathlib
import re
import sys

badging = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
out = pathlib.Path(sys.argv[2])
line = next(s for s in badging.splitlines() if s.startswith("package:"))
match = re.search(r"name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'", line)
if not match:
    raise SystemExit("Cannot read APK identity")
package, code, version = match.groups()
if package != "com.dpsmpx.dplauncher" or not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+(?:-dev\.[0-9]+)?", version):
    raise SystemExit("Unexpected APK package or version")
apk = out / "dp-launcher.apk"
data = {"schema": 1, "package": package, "versionCode": int(code), "versionName": version,
        "tag": "v" + version, "apk": apk.name, "size": apk.stat().st_size,
        "sha256": hashlib.sha256(apk.read_bytes()).hexdigest()}
# The history is cumulative and bounded; older schema-1 clients ignore the extra field.
history = json.loads((pathlib.Path(__file__).resolve().parents[1] / "docs/release-notes.json").read_text(encoding="utf-8"))
assert isinstance(history, list) and 1 <= len(history) <= 512
assert (pathlib.Path(__file__).resolve().parents[1] / 'docs/release-notes.json').stat().st_size <= 512 * 1024
previous = 0
for row in history:
    assert type(row["code"]) is int and previous < row["code"] <= 2147483647
    previous = row["code"]
    assert re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+(?:-dev\.[0-9]+)?", row["version"])
    for language in ("en", "ru"):
        lines = row[language]
        assert isinstance(lines, list) and 1 <= len(lines) <= 6
        assert all(isinstance(s, str) and s.strip() and len(s) <= 350 and not any(ord(c) < 32 or 127 <= ord(c) <= 159 for c in s) for s in lines)
data["history"] = [row for row in history if row["code"] <= int(code)]
if not data["history"] or data["history"][-1]["code"] != int(code) or data["history"][-1]["version"] != version:
    raise SystemExit("Add bilingual release notes for the exact APK version before signing")
data["historyAfterCode"] = data["history"][0]["code"] - 1
while len(data["history"]) > 64:
    data["historyAfterCode"] = data["history"].pop(0)["code"]
encoded = json.dumps(data, ensure_ascii=False, indent=2) + "\n"
while len(encoded.encode("utf-8")) > 32768 and len(data["history"]) > 1:
    data["historyAfterCode"] = data["history"].pop(0)["code"]
    encoded = json.dumps(data, ensure_ascii=False, indent=2) + "\n"
if len(encoded.encode("utf-8")) > 32768:
    raise SystemExit("Update metadata exceeds client limit")
(out / "update.json").write_text(encoded, encoding="utf-8")
