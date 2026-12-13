#!/usr/bin/env python3
"""Count defined classes/method bodies and instruction bytes by DEX namespace.
Not a library's compressed APK size or marginal removable size.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import struct
import zipfile


def require(condition, message):
    if not condition:
        raise ValueError(message)


def namespace(descriptor):
    for prefix, group in ((b"Landroidx/media3/", "media3"),
                          (b"Lcom/dpsmpx/dplauncher/", "launcher"),
                          (b"Landroidx/", "androidx_other"),
                          (b"Lkotlin/", "kotlin"), (b"Lkotlinx/", "kotlinx"),
                          (b"Lcom/google/common/", "guava_namespace")):
        if descriptor.startswith(prefix):
            return group
    return "other"


def dex_measure(data):
    require(len(data) >= 112 and re.fullmatch(rb"dex\n0[34][0-9]\x00", data[:8]) is not None, "Unsupported DEX magic")
    def span(offset, count):
        require(0 <= offset <= len(data) and 0 <= count <= len(data)-offset, "DEX range outside file")
    def u32(offset):
        span(offset, 4)
        return struct.unpack_from("<I", data, offset)[0]
    require(u32(32) == len(data) and u32(36) == 112 and u32(40) == 0x12345678, "Unsupported DEX header")
    def table(at, stride):
        n, off = u32(at), u32(at+4)
        if n:
            require(off >= 112 and off % 4 == 0, "Invalid DEX table offset")
            span(off, n*stride)
        return n, off
    ns, strings = table(56, 4)
    nt, types = table(64, 4)
    nf, _ = table(80, 8)
    nm, _ = table(88, 8)
    nc, classes = table(96, 32)
    def uleb(pos):
        result = 0
        for shift in range(0, 35, 7):
            span(pos, 1)
            byte = data[pos]
            pos += 1
            require(shift != 28 or byte <= 15, "ULEB128 overflow")
            result |= (byte & 127) << shift
            if byte < 128:
                return result, pos
        raise ValueError("Invalid ULEB128")
    def descriptor(type_index):
        require(type_index < nt, "Invalid DEX class type")
        string_index = u32(types+4*type_index)
        require(string_index < ns, "Invalid descriptor string index")
        offset = u32(strings+4*string_index)
        require(offset >= 112, "Invalid DEX string offset")
        _, start = uleb(offset)
        end = data.find(b"\0", start)
        require(end >= start and data[start:start+1] == b"L" and data[end-1:end] == b";", "Invalid DEX class descriptor")
        return data[start:end]
    groups = {}
    seen = set()
    for i in range(nc):
        base = classes+i*32
        class_id = u32(base)
        require(class_id not in seen, "Duplicate DEX class")
        seen.add(class_id)
        name = descriptor(class_id)
        group = namespace(name)
        row = groups.setdefault(group, {"classes": 0, "defined_methods": 0, "code_methods": 0, "instruction_bytes": 0})
        row["classes"] += 1
        pos = u32(base+24)
        if not pos:
            continue
        require(pos >= 112, "Invalid class data offset")
        sizes = []
        for _ in range(4):
            n, pos = uleb(pos)
            sizes.append(n)
        require(sizes[0]+sizes[1] <= nf and sizes[2]+sizes[3] <= nm, "Invalid class member count")
        for count in sizes[:2]:
            index = 0
            for j in range(count):
                delta, pos = uleb(pos)
                index += delta
                require(index < nf and (j == 0 or delta > 0), "Invalid encoded field index")
                _, pos = uleb(pos)
        for count in sizes[2:]:
            index = 0
            for j in range(count):
                delta, pos = uleb(pos)
                index += delta
                require(index < nm and (j == 0 or delta > 0), "Invalid encoded method index")
                _, pos = uleb(pos)
                code, pos = uleb(pos)
                row["defined_methods"] += 1
                if code:
                    require(code >= 112 and code % 4 == 0, "Invalid code item offset")
                    span(code, 16)
                    size = u32(code+12)*2
                    span(code+16, size)
                    row["code_methods"] += 1
                    row["instruction_bytes"] += size
    return groups


def measure(path):
    path = Path(path)
    totals = {}
    dex_files = []
    with zipfile.ZipFile(path) as apk:
        for entry in apk.infolist():
            if not re.fullmatch(r"classes(?:[0-9]+)?\.dex", entry.filename):
                continue
            require(entry.filename not in dex_files, "Duplicate DEX entry")
            dex_files.append(entry.filename)
            require(entry.file_size <= 256*1024*1024, "DEX exceeds diagnostic limit")
            for name, row in dex_measure(apk.read(entry)).items():
                target = totals.setdefault(name, dict.fromkeys(row, 0))
                for key, value in row.items():
                    target[key] += value
    require(bool(dex_files), "APK contains no DEX")
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024*1024), b""):
            digest.update(chunk)
    return {"schema": 1, "apk_sha256": digest.hexdigest(), "dex_files": dex_files,
            "metric": "method-associated instruction bytes, not exclusive library/APK bytes",
            "groups": totals}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk")
    args = parser.parse_args()
    print(json.dumps(measure(args.apk), indent=2, sort_keys=True))
