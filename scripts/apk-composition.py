#!/usr/bin/env python3
"""Measure APK ZIP composition, not library attribution or runtime memory."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import zipfile


def group(name):
    if name == "assets/dp_app_categories.sqlite":
        return "category_database"
    if re.fullmatch(r"classes(?:[0-9]+)?\.dex", name):
        return "dex"
    if name.startswith("assets/"):
        return "other_assets"
    if name.startswith("lib/"):
        return "native_libraries"
    if name.startswith("res/") or name == "resources.arsc":
        return "resources"
    return "other_entries"


def measure(path):
    path = Path(path)
    totals = {}
    seen = set()
    with zipfile.ZipFile(path) as apk:
        for info in apk.infolist():
            if info.is_dir():
                continue
            if info.filename in seen:
                raise ValueError("Duplicate APK entry: " + info.filename)
            seen.add(info.filename)
            row = totals.setdefault(group(info.filename),
                                    {"entries": 0, "compressed_bytes": 0, "uncompressed_bytes": 0})
            row["entries"] += 1
            row["compressed_bytes"] += info.compress_size
            row["uncompressed_bytes"] += info.file_size
    size = path.stat().st_size
    payload = sum(row["compressed_bytes"] for row in totals.values())
    if payload > size:
        raise ValueError("Invalid APK payload accounting")
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return {"schema": 1, "apk_bytes": size, "apk_sha256": digest.hexdigest(),
            "zip_and_signing_overhead_bytes": size - payload, "groups": totals}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk")
    args = parser.parse_args()
    print(json.dumps(measure(args.apk), indent=2, sort_keys=True))


if __name__ == "__main__":
    main()
