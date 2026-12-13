#!/usr/bin/env python3
"""Build full lossless QA candidates from the exact debug APK, not new sources."""
import argparse
from contextlib import closing
import hashlib
import json
from pathlib import Path
import tempfile
import zipfile
import category_compact_probe as compact


def fingerprint(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return {"bytes": path.stat().st_size, "sha256": digest.hexdigest()}


def prepare(apk_path, output):
    output.mkdir(parents=True, exist_ok=True)
    if any(output.iterdir()):
        raise ValueError("QA output directory must be empty")
    with tempfile.TemporaryDirectory(prefix="dp-compact-android-") as work:
        source = Path(work) / "source.sqlite"
        with zipfile.ZipFile(apk_path) as apk:
            manifest = json.loads(apk.read("assets/category_manifest.json"))
            entry = apk.getinfo("assets/dp_app_categories.sqlite")
            if manifest["schema"] != 1 or manifest["bytes"] != entry.file_size:
                raise ValueError("Bad SQLite manifest")
            with apk.open(entry) as stream, source.open("wb") as target:
                for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                    target.write(chunk)
        actual = fingerprint(source)
        if actual["sha256"] != manifest["sha256"] or actual["bytes"] != manifest["bytes"]:
            raise ValueError("Source digest mismatch")
        with closing(compact.page.connect(source)) as db:
            compact.page.validate(db)
            count = db.execute("SELECT count(*) FROM apps").fetchone()[0]
            if count != manifest["packages"] or count < 1:
                raise ValueError("Source package count mismatch")
            candidates = []
            for size in compact.BLOCK_SIZES:
                path = output / f"blocks-{size}.bin"
                compact.write_catalog(db, path, size)
                with closing(compact.Reader(path)) as reader:
                    if compact.verify(db, reader) != count:
                        raise ValueError("Candidate mismatch")
                candidates.append(dict(fingerprint(path), block_size=size, file=path.name))
        result = {"schema": 1, "source": actual, "packages": count,
                  "apk": fingerprint(apk_path), "candidates": candidates}
        (output / "manifest.json").write_text(json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print(json.dumps(result, indent=2, sort_keys=True))
        return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    prepare(args.apk, args.output)
