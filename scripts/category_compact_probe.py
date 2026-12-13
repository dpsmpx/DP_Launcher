#!/usr/bin/env python3
"""Experimental lossless block dictionary; not a production catalog reader."""
import argparse
import bisect
from contextlib import closing
import importlib.util
import itertools
import json
from pathlib import Path
import struct
import tempfile
import time
import zipfile
import zlib

spec = importlib.util.spec_from_file_location("page_probe", Path(__file__).with_name("category-page-probe.py"))
page = importlib.util.module_from_spec(spec)
spec.loader.exec_module(page)

MAGIC = b"DPCAT001"
HEADER = struct.Struct("<8sIIQQ")
INDEX = struct.Struct("<QIIH")
BLOCK_SIZES = (64, 128, 512)
MAX_META = 8 * 1024 * 1024
MAX_BLOCKS = 100000
APP_SQL = "SELECT package_name,category_id,source_id FROM apps ORDER BY package_name COLLATE BINARY"
SCHEMA_SQL = "SELECT type,name,tbl_name,sql FROM sqlite_master ORDER BY type,name"


def metadata(db):
    return {"schema": [list(r) for r in db.execute(SCHEMA_SQL)],
            "user_version": db.execute("PRAGMA user_version").fetchone()[0],
            "tables": {table: [list(r) for r in db.execute(f"SELECT * FROM {table} ORDER BY {key}")]
                       for table, key in page.TABLES.items() if table != "apps"}}


def exact(stream, n):
    result = stream.read(n)
    if len(result) != n:
        raise ValueError("Truncated catalog")
    return result


def pack_block(rows):
    raw = bytearray()
    previous = b""
    for package, category, source in rows:
        key = package.encode("ascii")
        if not 1 <= len(key) <= 255 or key <= previous or not (1 <= category <= 255 and 1 <= source <= 255):
            raise ValueError("Unsupported or unsorted app row")
        prefix = 0
        for left, right in zip(previous, key):
            if left != right:
                break
            prefix += 1
        suffix = key[prefix:]
        raw.extend((prefix, len(suffix), category, source))
        raw.extend(suffix)
        previous = key
    return bytes(raw)


def write_catalog(db, path, block_size):
    if block_size not in BLOCK_SIZES:
        raise ValueError("Unsupported block size")
    extra = json.dumps(metadata(db), ensure_ascii=False, separators=(",", ":"), sort_keys=True).encode("utf-8")
    if len(extra) > MAX_META:
        raise ValueError("Metadata too large")
    index = []
    previous = ""
    with path.open("xb") as out:
        out.write(bytes(HEADER.size))
        cursor = db.execute(APP_SQL)
        while True:
            rows = cursor.fetchmany(block_size)
            if not rows:
                break
            if rows[0][0] <= previous:
                raise ValueError("Unsorted blocks")
            raw = pack_block(rows)
            packed = zlib.compress(raw, 6)
            first = rows[0][0].encode("ascii")
            index.append((first, out.tell(), len(packed), len(raw), len(rows)))
            if len(index) > MAX_BLOCKS:
                raise ValueError("Too many blocks")
            out.write(packed)
            previous = rows[-1][0]
        if not index:
            raise ValueError("Empty catalog")
        index_offset = out.tell()
        for first, offset, size, raw_size, count in index:
            out.write(bytes((len(first),)))
            out.write(first)
            out.write(INDEX.pack(offset, size, raw_size, count))
        meta_offset = out.tell()
        out.write(extra)
        out.seek(0)
        out.write(HEADER.pack(MAGIC, block_size, len(index), index_offset, meta_offset))


class Reader:
    def __init__(self, path):
        self.stream = path.open("rb")
        try:
            self._read_header(path.stat().st_size)
        except BaseException:
            self.stream.close()
            raise

    def _read_header(self, length):
        magic, self.block_size, count, index_offset, meta_offset = HEADER.unpack(exact(self.stream, HEADER.size))
        if (magic != MAGIC or self.block_size not in BLOCK_SIZES or not 1 <= count <= MAX_BLOCKS
                or not HEADER.size < index_offset < meta_offset < length
                or length - meta_offset > MAX_META):
            raise ValueError("Invalid catalog header")
        self.stream.seek(index_offset)
        self.keys, self.index = [], []
        next_offset = HEADER.size
        for i in range(count):
            key = exact(self.stream, exact(self.stream, 1)[0])
            offset, packed, raw, rows = INDEX.unpack(exact(self.stream, INDEX.size))
            if (not key or (self.keys and key <= self.keys[-1]) or offset != next_offset
                    or not 1 <= rows <= self.block_size or (i < count - 1 and rows != self.block_size)
                    or not rows * 5 <= raw <= rows * 259 or not 1 <= packed <= raw + 1024
                    or offset + packed > index_offset or self.stream.tell() > meta_offset):
                raise ValueError("Invalid catalog index")
            self.keys.append(key)
            self.index.append((offset, packed, raw, rows))
            next_offset += packed
        if next_offset != index_offset or self.stream.tell() != meta_offset:
            raise ValueError("Invalid catalog boundaries")
        self.metadata = json.loads(exact(self.stream, length - meta_offset).decode("utf-8"))

    def close(self):
        self.stream.close()

    def block(self, i):
        offset, packed, raw_size, count = self.index[i]
        self.stream.seek(offset)
        decoder = zlib.decompressobj()
        raw = decoder.decompress(exact(self.stream, packed), raw_size + 1)
        if len(raw) != raw_size or not decoder.eof or decoder.unused_data or decoder.unconsumed_tail:
            raise ValueError("Invalid compressed block")
        pos, previous = 0, b""
        rows = []
        for _ in range(count):
            if pos + 4 > len(raw):
                raise ValueError("Truncated app row")
            prefix, suffix, category, source = raw[pos:pos + 4]
            pos += 4
            if prefix > len(previous) or not suffix or pos + suffix > len(raw) or not category or not source:
                raise ValueError("Invalid app row")
            key = previous[:prefix] + raw[pos:pos + suffix]
            pos += suffix
            if len(key) > 255 or key <= previous:
                raise ValueError("Invalid key order")
            rows.append((key, category, source))
            previous = key
        if (pos != len(raw) or rows[0][0] != self.keys[i]
                or (i + 1 < len(self.keys) and previous >= self.keys[i + 1])):
            raise ValueError("Block boundary mismatch")
        return rows

    def rows(self):
        for i in range(len(self.index)):
            for key, category, source in self.block(i):
                yield key.decode("ascii"), category, source

    def find(self, key):
        try:
            encoded = key.encode("ascii")
        except UnicodeEncodeError:
            return None
        if not 1 <= len(encoded) <= 255:
            return None
        i = bisect.bisect_right(self.keys, encoded) - 1
        if i < 0:
            return None
        rows = self.block(i)
        j = bisect.bisect_left(rows, (encoded, 0, 0))
        return rows[j][1:] if j < len(rows) and rows[j][0] == encoded else None


def verify(db, reader):
    if reader.metadata != metadata(db):
        raise ValueError("Metadata changed")
    sentinel = object()
    count = 0
    for a, b in itertools.zip_longest(db.execute(APP_SQL), reader.rows(), fillvalue=sentinel):
        if a != b:
            raise ValueError("App rows changed")
        count += 1
    return count


def trial(read, keys, expected):
    if [read(k) for k in keys] != expected:
        raise ValueError("Lookup mismatch")
    times = []
    for _ in range(3):
        start = time.perf_counter_ns()
        results = [read(k) for k in keys]
        times.append(time.perf_counter_ns() - start)
        if results != expected:
            raise ValueError("Lookup mismatch")
    return {"queries_per_pass": len(keys), "warm_pass_ns": times}


def experiment(apk_path):
    with tempfile.TemporaryDirectory(prefix="dp-category-blocks-") as work:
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
            actual_compressed = entry.compress_size
        baseline = page.file_metrics(source)
        if baseline["sha256"] != manifest["sha256"]:
            raise ValueError("Catalog digest mismatch")
        with closing(page.connect(source)) as db:
            page.validate(db)
            count = db.execute("SELECT count(*) FROM apps").fetchone()[0]
            if count != manifest["packages"]:
                raise ValueError("Catalog count mismatch")
            def sql_read(key):
                return db.execute("SELECT category_id,source_id FROM apps WHERE package_name=?", (key,)).fetchone()
            hits = [key for key in page.queries(db) if not key.startswith("!")]
            misses = []
            for key in hits:
                miss = key + ".dp_qa_missing"
                if len(miss) > 255 or sql_read(miss) is not None:
                    miss = "!" + key[:254]
                if sql_read(miss) is not None:
                    raise ValueError("Invalid miss fixture")
                misses.append(miss)
            keys = [key for pair in zip(hits, misses) for key in pair]
            expected = [sql_read(key) for key in keys]
            report = {"schema": 1, "packages": count, "input_database_sha256": baseline["sha256"],
                      "actual_apk_catalog_bytes": actual_compressed,
                      "baseline": dict(baseline, query_trial=trial(sql_read, keys, expected)),
                      "candidates": []}
            for block_size in BLOCK_SIZES:
                path = root / f"blocks-{block_size}.bin"
                start = time.perf_counter_ns()
                write_catalog(db, path, block_size)
                build_ns = time.perf_counter_ns() - start
                with closing(Reader(path)) as reader:
                    verified = verify(db, reader)
                    if verified != count:
                        raise ValueError("Catalog row count changed")
                    timing = trial(reader.find, keys, expected)
                    blocks = len(reader.index)
                report["candidates"].append(dict(page.file_metrics(path), block_size=block_size,
                    blocks=blocks, verified_apps=verified, verified_metadata=True, build_ns=build_ns,
                    query_trial=timing))
                path.unlink()
            return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    print(json.dumps(experiment(args.apk), indent=2, sort_keys=True))
