#!/usr/bin/env python3
"""Read-only, lossless SQLite page-size experiment on the exact built APK.
No production format changes. Host query timings are not Android timings.
"""
import argparse
from contextlib import closing
import hashlib
import json
from pathlib import Path
import sqlite3
import tempfile
import time
import zipfile
import zlib

TABLES = {
    "sources": "source_id",
    "categories": "category_id",
    "apps": "package_name",
    "fine_classes": "package_name",
    "metadata": "key",
}
PAGE_SIZES = (8192, 16384)
QUERY = ("SELECT c.folder_key,c.label_en,c.label_ru FROM apps a "
         "JOIN categories c USING(category_id) WHERE a.package_name=? AND c.key<>'unknown'")


def connect(path):
    return sqlite3.connect(Path(path).resolve().as_uri() + "?mode=ro", uri=True)


def validate(db):
    if db.execute("PRAGMA user_version").fetchone() != (1,):
        raise ValueError("Unexpected schema version")
    if db.execute("PRAGMA integrity_check").fetchone() != ("ok",):
        raise ValueError("Integrity check failed")
    if db.execute("PRAGMA foreign_key_check").fetchone() is not None:
        raise ValueError("Foreign key check failed")
    if not db.execute(QUERY, ("org.fdroid.fdroid",)).fetchone():
        raise ValueError("Missing mandatory package")
    plan = db.execute("EXPLAIN QUERY PLAN " + QUERY, ("org.fdroid.fdroid",)).fetchall()
    if not any("SEARCH a USING PRIMARY KEY" in row[3] for row in plan):
        raise ValueError("Lookup no longer uses primary key")
    return [row[3] for row in plan]


def equivalent(original, candidate):
    """Compare schema and every ordered row, including provenance and fine labels."""
    schema = "SELECT type,name,tbl_name,sql FROM sqlite_master ORDER BY type,name"
    if original.execute(schema).fetchall() != candidate.execute(schema).fetchall():
        raise ValueError("Schema changed")
    counts = {}
    for table, key in TABLES.items():
        sql = f"SELECT * FROM {table} ORDER BY {key}"
        a, b = original.execute(sql), candidate.execute(sql)
        count = 0
        while True:
            left, right = a.fetchmany(4096), b.fetchmany(4096)
            if left != right:
                raise ValueError("Rows changed: " + table)
            if not left:
                break
            count += len(left)
        counts[table] = count
    return counts


def file_metrics(path):
    # Raw DEFLATE at a fixed level for comparable estimates, not actual APK bytes.
    compressed = 0
    digest = hashlib.sha256()
    compressor = zlib.compressobj(6, zlib.DEFLATED, -15)
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
            compressed += len(compressor.compress(chunk))
    compressed += len(compressor.flush())
    return {"bytes": path.stat().st_size, "deflate6_bytes": compressed, "sha256": digest.hexdigest()}


def queries(db, count=256):
    n = db.execute("SELECT count(*) FROM apps").fetchone()[0]
    stride = max(1, n // count)
    keys = []
    for i, (package,) in enumerate(db.execute("SELECT package_name FROM apps ORDER BY package_name")):
        if i % stride == 0:
            keys.append(package)
            if len(keys) >= count:
                break
    return keys + ["!dp-qa-miss-" + str(i) for i in range(len(keys))]


def query_trial(db, keys):
    # Identical keys, one untimed warmup, three timed passes; no cache-flush claim.
    expected = [db.execute(QUERY, (key,)).fetchone() for key in keys]
    samples = []
    for _ in range(3):
        start = time.perf_counter_ns()
        actual = [db.execute(QUERY, (key,)).fetchone() for key in keys]
        samples.append(time.perf_counter_ns() - start)
        if actual != expected:
            raise ValueError("Unstable lookup")
    return expected, {"queries_per_pass": len(keys), "warm_pass_ns": samples}


def experiment(apk_path, pages=PAGE_SIZES):
    with tempfile.TemporaryDirectory(prefix="dp-category-pages-") as work:
        root = Path(work)
        source = root / "source.sqlite"
        with zipfile.ZipFile(apk_path) as apk:
            manifest = json.loads(apk.read("assets/category_manifest.json"))
            entry = apk.getinfo("assets/dp_app_categories.sqlite")
            if manifest["schema"] != 1 or manifest["bytes"] != entry.file_size:
                raise ValueError("Invalid catalog manifest")
            with apk.open(entry) as stream, source.open("wb") as target:
                for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                    target.write(chunk)
            apk_compressed = entry.compress_size
        metrics = file_metrics(source)
        if metrics["sha256"] != manifest["sha256"] or metrics["bytes"] != manifest["bytes"]:
            raise ValueError("Catalog digest mismatch")
        with closing(connect(source)) as baseline:
            plan = validate(baseline)
            if baseline.execute("SELECT count(*) FROM apps").fetchone()[0] != manifest["packages"]:
                raise ValueError("Catalog count mismatch")
            keys = queries(baseline)
            expected, timing = query_trial(baseline, keys)
            page = baseline.execute("PRAGMA page_size").fetchone()[0]
            report = {"schema": 1, "input_database_sha256": metrics["sha256"],
                      "actual_apk_catalog_bytes": apk_compressed, "packages": manifest["packages"],
                      "sqlite_version": sqlite3.sqlite_version,
                      "baseline": dict(metrics, page_size=page, query_plan=plan, query_trial=timing),
                      "candidates": []}
            for size in pages:
                if size not in PAGE_SIZES or size == page:
                    raise ValueError("Unsupported or duplicate baseline page size")
                candidate = root / ("candidate-" + str(size) + ".sqlite")
                start = time.perf_counter_ns()
                with closing(connect(source)) as copier:
                    copier.execute(f"PRAGMA page_size={size}")
                    copier.execute("VACUUM INTO ?", (str(candidate),))
                elapsed = time.perf_counter_ns() - start
                with closing(connect(candidate)) as db:
                    if db.execute("PRAGMA page_size").fetchone() != (size,):
                        raise ValueError("Page size not applied")
                    plan = validate(db)
                    counts = equivalent(baseline, db)
                    actual, timing = query_trial(db, keys)
                    if actual != expected:
                        raise ValueError("Lookup results changed")
                report["candidates"].append(dict(file_metrics(candidate), page_size=size,
                    vacuum_ns=elapsed, equal_rows=counts, query_plan=plan, query_trial=timing))
                candidate.unlink()
            return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    print(json.dumps(experiment(args.apk), indent=2, sort_keys=True))
