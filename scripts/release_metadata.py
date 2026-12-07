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
(out / "update.json").write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
