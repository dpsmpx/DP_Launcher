#!/usr/bin/env python3
"""Guard the exact-SHA device gate against asymmetric path filters.

The workflow uses a deliberately simple block-list YAML layout. Fail closed if
that layout changes; no PyYAML or additional downloaded dependency is needed.
"""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
REQUIRED = {
    "app/**", "**.gradle.kts", "gradle.properties", "gradle/**",
    ".github/workflows/device-qa.yml", ".github/workflows/release.yml",
    ".github/workflows/paired-startup.yml", ".github/actions/**", "scripts/**",
}


def event_paths(source, event):
    triggers = source.split("\non:\n", 1)[1].split("\npermissions:", 1)[0]
    lines = triggers.splitlines()
    try:
        start = lines.index(f"  {event}:")
    except ValueError as exc:
        raise ValueError(f"{event}: main path block missing") from exc
    end = next((i for i in range(start + 1, len(lines))
                if re.match(r"^  \S", lines[i])), len(lines))
    block = lines[start + 1:end]
    if block[:2] != ["    branches: [main]", "    paths:"] or len(block) < 3:
        raise ValueError(f"{event}: main path block missing")
    paths = []
    for line in block[2:]:
        match = re.fullmatch(r"      - '([^']+)'", line)
        if match is None:
            raise ValueError(f"{event}: unsupported path syntax")
        paths.append(match.group(1))
    if len(set(paths)) != len(paths):
        raise ValueError(f"{event}: duplicate paths")
    return set(paths)


def validate(source):
    pr, push = (event_paths(source, event) for event in ("pull_request", "push"))
    if pr != push:
        raise ValueError("PR and main Device QA paths differ")
    if not REQUIRED <= pr:
        raise ValueError(f"Device QA missing paths: {sorted(REQUIRED - pr)}")


class DeviceQaTriggersTest(unittest.TestCase):
    def setUp(self):
        self.source = (ROOT / ".github/workflows/device-qa.yml").read_text(
            encoding="utf-8"
        )

    def test_actual_workflow(self):
        validate(self.source)
        self.assertIn("api: ${{ fromJSON(inputs.pip_matrix && '[26, 30, 31, 35, 36]' || inputs.freeform_qa && '[26, 35, 36]' || '[26, 35]') }}", self.source)
        self.assertIn("DP_PIP_ONLY: ${{ matrix.api != 26 && matrix.api != 35 && 'true' || 'false' }}", self.source)

    def test_freeform_is_opt_in_and_separate(self):
        self.assertIn("freeform: ${{ fromJSON(inputs.freeform_qa && '[false, true]' || '[false]') }}", self.source)
        for api in (26, 30, 31):
            self.assertIn("- {api: %d, freeform: true}" % api, self.source)
        self.assertIn("matrix.freeform && '-freeform' || ''", self.source)

    def test_asymmetric_scripts(self):
        altered = self.source.replace("      - 'scripts/**'\n", "", 1)
        with self.assertRaisesRegex(ValueError, "paths differ"):
            validate(altered)

    def test_missing_in_both(self):
        altered = self.source.replace("      - 'scripts/**'\n", "")
        with self.assertRaisesRegex(ValueError, "missing paths"):
            validate(altered)

    def test_missing_main(self):
        altered = self.source.replace("    branches: [main]", "    branches: [dev]", 1)
        with self.assertRaisesRegex(ValueError, "main path block missing"):
            validate(altered)

    def test_final_path_before_permissions(self):
        self.assertIn("scripts/**", event_paths(self.source, "push"))
        self.assertEqual(event_paths(self.source, "push"),
                         event_paths(self.source, "pull_request"))

    def test_unsupported_path_syntax(self):
        altered = self.source.replace("      - 'scripts/**'", "      - scripts/**", 1)
        with self.assertRaisesRegex(ValueError, "unsupported path syntax"):
            validate(altered)

    def test_duplicate_path(self):
        altered = self.source.replace("      - 'scripts/**'\n",
                                      "      - 'scripts/**'\n      - 'scripts/**'\n", 1)
        with self.assertRaisesRegex(ValueError, "duplicate paths"):
            validate(altered)


if __name__ == "__main__":
    unittest.main()
