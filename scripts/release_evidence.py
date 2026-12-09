#!/usr/bin/env python3
"""Bind a publication to the APKs actually used by both production upgrade jobs."""
import hashlib
import json
import pathlib
import re
import sys

PACKAGE = "com.dpsmpx.dplauncher"
APK = "dp-launcher.apk"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def asset(directory):
    d = pathlib.Path(directory)
    meta = json.loads((d / "update.json").read_text())
    apk = d / APK
    size = apk.stat().st_size
    require(0 < size <= 100 * 1024 * 1024, "Invalid APK size")
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    require((d / (APK + ".sha256")).read_text().rstrip("\n") == digest + "  " + APK,
            "Checksum file mismatch")
    require(type(meta["schema"]) is int and meta["schema"] == 1 and
            meta["package"] == PACKAGE and meta["apk"] == APK, "Unexpected manifest identity")
    require(type(meta["size"]) is int and meta["size"] == size and
            meta["sha256"] == digest, "Manifest content mismatch")
    require(type(meta["versionCode"]) is int and 0 < meta["versionCode"] <= 2147483647,
            "Invalid version code")
    require(re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+(?:-dev\.[0-9]+)?", meta["versionName"]) and
            meta["tag"] == "v" + meta["versionName"], "Invalid version/tag")
    return {"tag": meta["tag"], "code": meta["versionCode"], "size": size, "sha256": digest}


def evidence(previous, candidate, sha, run_id, api):
    require(re.fullmatch(r"[a-f0-9]{40}", sha), "Invalid source SHA")
    require(re.fullmatch(r"[0-9]+", run_id), "Invalid workflow run")
    require(api in (26, 35), "Unexpected API")
    old, new = asset(previous), asset(candidate)
    # Only explicitly published development baselines are accepted.
    published_dev = {"v0.1.2-dev.56": 56, "v0.1.2-dev.57": 57, "v0.1.2-dev.58": 58}
    require(("-dev." not in old["tag"] or published_dev.get(old["tag"]) == old["code"])
            and new["code"] > old["code"], "Invalid upgrade baseline")
    require((pathlib.Path(previous) / "tag.txt").read_text().strip() == old["tag"],
            "Baseline tag mismatch")
    return {"schema": 1, "source_sha": sha, "run_id": run_id, "api": api,
            "previous": old, "candidate": new}


def verify(previous, candidate, sha, run_id, proof_paths):
    require(len(proof_paths) == 2, "Two upgrade proofs required")
    for api, path in zip((26, 35), proof_paths):
        actual = json.loads(pathlib.Path(path).read_text())
        expected = evidence(previous, candidate, sha, run_id, api)
        require(actual == expected, f"Production upgrade evidence mismatch on API {api}")


def main(args):
    command, previous, candidate, sha, run_id, *rest = args
    if command == "record":
        api, output = rest
        pathlib.Path(output).write_text(json.dumps(evidence(previous, candidate, sha, run_id, int(api)),
                                                   indent=2) + "\n")
    elif command == "verify":
        verify(previous, candidate, sha, run_id, rest)
        print("Both production upgrade proofs match exact APKs, source and workflow run.")
    else:
        raise ValueError("Unknown command")


if __name__ == "__main__":
    main(sys.argv[1:])
