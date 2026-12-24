"""Synthetic tests for tools/flight_log_md_convert.py."""

import csv
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import unittest

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(HERE, "flight_log_md_convert.py")
HEADERS = [
    "key",
    "pilotKey",
    "airfieldKey",
    "modelKey",
    "batteryKeys",
    "takeoffAt",
    "durationSeconds",
    "takeoffLandingCount",
    "event",
    "eventIsNull",
    "batteryConnectionMode",
    "pilotName",
    "airfieldName",
    "modelName",
    "batteryNames",
]
ENV = os.environ.copy()
ENV["PYTHONDONTWRITEBYTECODE"] = "1"


def base_mapping():
    return {
        "defaultPilot": {"key": "pilot-default", "name": "Default Pilot"},
        "papaPilot": {"key": "pilot-papa", "name": "Papa Pilot"},
        "airfields": [
            {
                "key": "field-alpha",
                "name": "Field Alpha",
                "locations": ["Alpha Strip", "field  alpha"],
            },
            {
                "key": "field-beta",
                "name": "Field Beta",
                "locations": ["Beta Strip"],
            },
        ],
        "models": [
            {"key": "model-short", "name": "Extra", "aliases": []},
            {"key": "model-long", "name": "Extra 300", "aliases": ["Extra Long"]},
            {"key": "model-edge", "name": "Edge 540", "aliases": ["Edge"]},
            {"key": "model-cap", "name": "Cap 232", "aliases": ["Cap"]},
        ],
        "batteries": [
            {
                "key": "bat-edge-heavy",
                "name": "Pack Heavy",
                "modelKey": "model-edge",
                "labels": ["4S 2200 Heavy", "Heavy"],
            },
            {
                "key": "bat-edge-light",
                "name": "Pack Light",
                "modelKey": "model-edge",
                "labels": ["4S 2200", "Light"],
            },
            {
                "key": "bat-edge-scoped",
                "name": "Scoped Battery",
                "modelKey": "model-edge",
                "labels": ["ScopedPack"],
            },
            {
                "key": "bat-long",
                "name": "Extra Pack",
                "modelKey": "model-long",
                "labels": ["ExtraPack"],
            },
        ],
    }


def unprotect(value):
    if len(value) < 2 or value[0] != "'":
        return value
    next_character = value[1]
    if next_character == "'" or next_character in "=+-@\t\r":
        return value[1:]
    return value


class ConverterTest(unittest.TestCase):
    def setUp(self):
        self.root = tempfile.mkdtemp(prefix="flight-log-md-convert-test-")
        self.addCleanup(shutil.rmtree, self.root, ignore_errors=True)
        self.out = os.path.join(self.root, "out")
        os.mkdir(self.out)

    def path(self, name):
        return os.path.join(self.root, name)

    def write(self, name, content):
        path = self.path(name)
        parent = os.path.dirname(path)
        if parent and not os.path.isdir(parent):
            os.makedirs(parent)
        if isinstance(content, bytes):
            with open(path, "wb") as handle:
                handle.write(content)
        else:
            with open(path, "w", encoding="utf-8", newline="") as handle:
                handle.write(content)
        return path

    def write_mapping(self, mapping, name="mapping.json"):
        path = self.path(name)
        with open(path, "w", encoding="utf-8") as handle:
            if isinstance(mapping, str):
                handle.write(mapping)
            else:
                json.dump(mapping, handle, ensure_ascii=False)
        return path

    def run_cli(self, *arguments):
        return subprocess.run(
            [sys.executable, SCRIPT, *arguments],
            capture_output=True,
            text=True,
            encoding="utf-8",
            env=ENV,
        )

    def convert(self, mapping, inputs, timezone=None, out_dir=None):
        mapping_path = self.write_mapping(mapping)
        input_paths = [
            self.write(name, content) for name, content in inputs.items()
        ]
        arguments = [
            "--mapping",
            mapping_path,
            "--output-dir",
            out_dir or self.out,
        ]
        if timezone is not None:
            arguments.extend(["--timezone", timezone])
        arguments.extend(input_paths)
        return self.run_cli(*arguments), out_dir or self.out

    def read_csv(self, out_dir, name):
        with open(
            os.path.join(out_dir, name), encoding="utf-8", newline=""
        ) as handle:
            return list(csv.reader(handle))

    def read_summary(self, out_dir, name):
        with open(os.path.join(out_dir, name), encoding="utf-8") as handle:
            return handle.read()

    def read_bytes(self, path):
        with open(path, "rb") as handle:
            return handle.read()

    def line_of(self, content, marker):
        return content.splitlines().index(marker) + 1

    def assert_fatal(self, result, out_dir=None):
        self.assertEqual(result.returncode, 1, result.stderr)
        self.assertTrue(result.stderr.startswith("error: "), result.stderr)
        self.assertNotIn("Traceback", result.stderr)
        if out_dir and os.path.isdir(out_dir):
            self.assertEqual(os.listdir(out_dir), [])

    def test_item_grammars_duration_forms_and_timezone_conversions(self):
        content = "\n".join(
            [
                "## 2025-01-15",
                "### Field Alpha",
                "- 10:00 5min Extra - winter",
                "- 11:00 6:30min Extra - colon min",
                "- 12:00 6:30 Extra - colon",
                "- 13:00-13:05 Edge 540 - range",
                "- 14;15 5min Edge 540 - semicolon",
                "## 2025-07-15",
                "- 10:00 5min Extra - summer",
                "## 2025-10-26",
                "- 02:30 5min Extra - ambiguous",
                "## 2025-03-30",
                "- 02:30 5min Extra - nonexistent",
            ]
        ) + "\n"
        result, out_dir = self.convert(base_mapping(), {"log.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        rows = self.read_csv(out_dir, "log.csv")
        self.assertEqual(rows[0], HEADERS)
        self.assertEqual(len(rows), 8)
        by_event = {unprotect(row[8]): row for row in rows[1:]}
        self.assertEqual(by_event["winter"][5], "2025-01-15T09:00:00Z")
        self.assertEqual(by_event["winter"][6], "300")
        self.assertEqual(by_event["colon min"][5], "2025-01-15T10:00:00Z")
        self.assertEqual(by_event["colon min"][6], "390")
        self.assertEqual(by_event["colon"][5], "2025-01-15T11:00:00Z")
        self.assertEqual(by_event["colon"][6], "390")
        self.assertEqual(by_event["range"][5], "2025-01-15T12:00:00Z")
        self.assertEqual(by_event["range"][6], "300")
        self.assertEqual(by_event["semicolon"][5], "2025-01-15T13:15:00Z")
        self.assertEqual(by_event["summer"][5], "2025-07-15T08:00:00Z")
        self.assertEqual(by_event["ambiguous"][5], "2025-10-26T00:30:00Z")
        self.assertNotIn("nonexistent", by_event)
        nonexistent_line = self.line_of(
            content, "- 02:30 5min Extra - nonexistent"
        )
        self.assertIn(
            "warning: log.md:{}: nonexistent local time".format(
                nonexistent_line
            ),
            result.stderr,
        )
        self.assertIn("skipped: log.md: 1", result.stdout)

    def test_heading_normalization(self):
        lines = [
            "### Field Beta",
            "- 09:00 5min Extra - missing date",
            "## 2025-01-02",
            "### FIELD   ALPHA (47.3, 9.9)",
            "- 10:00 5min Extra - mapped",
            "##",
            "- 10:10 5min Extra - blank heading ignored",
            "## 2025-1-5",
            "- 11:00 5min Extra - single digit",
            "## 2025-02-30",
            "- 12:00 5min Extra - impossible",
            "## 2025-02-01",
            "## Zeta Field (10.5, -2.25)",
            "- 14:00 5min Extra - unmapped field",
            "## 2025-02-03",
            "### 2025-01-06",
            "- 15:00 5min Extra - h3 date",
            "### Field Beta",
            "## 2025-01-04",
            "- 16:00 5min Extra - swapped",
            "## Field Alpha",
            "## 2025-01-03",
            "- 17:00 5min Extra - location first",
        ]
        content = "\n".join(lines) + "\n"
        result, out_dir = self.convert(base_mapping(), {"headings.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        rows = self.read_csv(out_dir, "headings.csv")
        self.assertEqual(rows[0], HEADERS)
        accepted = {unprotect(row[8]): row for row in rows[1:]}
        self.assertEqual(
            set(accepted),
            {
                "mapped",
                "blank heading ignored",
                "single digit",
                "swapped",
                "location first",
            },
        )
        self.assertEqual(accepted["mapped"][5], "2025-01-02T09:00:00Z")
        self.assertEqual(
            accepted["blank heading ignored"][5], "2025-01-02T09:10:00Z"
        )
        self.assertEqual(accepted["single digit"][5], "2025-01-05T10:00:00Z")
        self.assertEqual(accepted["swapped"][5], "2025-01-04T15:00:00Z")
        self.assertEqual(
            accepted["location first"][5], "2025-01-03T16:00:00Z"
        )
        self.assertEqual(accepted["swapped"][2], "field-beta")
        self.assertEqual(accepted["location first"][2], "field-alpha")
        for marker, reason in [
            ("- 09:00 5min Extra - missing date", "missing date"),
            ("- 12:00 5min Extra - impossible", "invalid date"),
            ("- 14:00 5min Extra - unmapped field", "unmapped airfield"),
            ("- 15:00 5min Extra - h3 date", "unmapped airfield"),
        ]:
            self.assertIn(
                "warning: headings.md:{}: {}".format(
                    self.line_of(content, marker), reason
                ),
                result.stderr,
            )
        self.assertEqual(
            self.read_summary(out_dir, "locations.txt"),
            "2025-01-06\nField Alpha\nField Beta\nZeta Field\n",
        )

    def test_missing_location_warning(self):
        content = "\n".join(
            [
                "## 2025-01-10",
                "- 10:00 5min Extra - no location",
            ]
        ) + "\n"
        result, out_dir = self.convert(base_mapping(), {"missing.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        rows = self.read_csv(out_dir, "missing.csv")
        self.assertEqual(rows, [HEADERS])
        self.assertIn("warning: missing.md:2: missing location", result.stderr)
        self.assertIn("skipped: missing.md: 1", result.stdout)
        self.assertEqual(self.read_summary(out_dir, "locations.txt"), "")
        self.assertEqual(self.read_summary(out_dir, "models.txt"), "")
        self.assertEqual(
            self.read_summary(out_dir, "unmapped.md"),
            "# Unmapped names\n\n## Airfields\n\n## Models\n\n## Batteries\n",
        )

    def test_unmapped_markdown_lists_unmapped_airfields_and_models(self):
        content = "\n".join(
            [
                "## 2025-06-01",
                "### Field Alpha",
                "- 10:00 5min Edge 540 mapped model",
                "- 10:10 5min Unknown Plane - note",
                "- 10:20 5min Another Plane",
                "- 10:30 5min Another Plane",
                "### Zulu Field (47.0, 9.0)",
                "- 11:00 5min Edge 540 skipped row",
                "## 2025-06-02",
                "### Zulu Field",
                "- 11:10 5min Edge 540 skipped again",
                "### Yankee Field",
                "- 11:20 5min Extra 300 skipped again",
            ]
        ) + "\n"
        result, out_dir = self.convert(base_mapping(), {"unmapped.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("wrote: unmapped.md", result.stdout)
        self.assertEqual(
            self.read_summary(out_dir, "unmapped.md"),
            "# Unmapped names\n\n## Airfields\n\nYankee Field\nZulu Field\n\n"
            "## Models\n\nAnother Plane\nUnknown Plane\n\n## Batteries\n",
        )
        self.assertEqual(
            self.read_summary(out_dir, "locations.txt"),
            "Field Alpha\nYankee Field\nZulu Field\n",
        )
        self.assertEqual(
            self.read_summary(out_dir, "models.txt"),
            "Another Plane\nEdge 540\nUnknown Plane\n",
        )

    def test_battery_id_suffixes_and_crash_markers(self):
        mapping = base_mapping()
        mapping["models"].append(
            {"key": "model-trex", "name": "T-Rex 500XT", "aliases": []}
        )
        mapping["batteries"].extend(
            [
                {
                    "key": "bat-trex-two",
                    "name": "Pack Two",
                    "modelKey": "model-trex",
                    "labels": ["#2"],
                },
                {
                    "key": "bat-trex-four",
                    "name": "Pack Four",
                    "modelKey": "model-trex",
                    "labels": ["4s"],
                },
            ]
        )
        content = "\n".join(
            [
                "## 2025-07-01",
                "### Field Alpha",
                "- 13:47 5min T-Rex 500XT - #2",
                "- 13:57 5min T-Rex 500XT - #3",
                "- 14:07 5min T-Rex 500XT 3s - note",
                "- 14:17 5min T-Rex 500XT 4S - crash",
                "- 14:27 5min T-Rex 500XT - xxx",
                "- 14:37 5min T-Rex 500XT - #2 #3",
                "- 14:47 5min Unknown Plane #4 crash",
                "## 2025-07-02",
                "### Field Alpha",
                "- 10:00 5min T-Rex 500XT - #3",
            ]
        ) + "\n"
        result, out_dir = self.convert(mapping, {"batteries.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        rows = self.read_csv(out_dir, "batteries.csv")
        self.assertEqual(len(rows), 8)
        data = rows[1:]
        self.assertEqual(
            [unprotect(row[8]) for row in data],
            ["", "", "note", "crash", "crash", "", ""],
        )
        self.assertEqual(
            [row[9] for row in data],
            ["true", "true", "false", "false", "false", "true", "true"],
        )
        self.assertEqual(
            [json.loads(row[4]) for row in data],
            [
                ["bat-trex-two"],
                [],
                [],
                ["bat-trex-four"],
                [],
                ["bat-trex-two"],
                [],
            ],
        )
        self.assertEqual(
            [json.loads(row[14]) for row in data],
            [
                ["Pack Two"],
                [],
                [],
                ["Pack Four"],
                [],
                ["Pack Two"],
                [],
            ],
        )
        self.assertEqual(
            self.read_summary(out_dir, "unmapped.md"),
            "# Unmapped names\n\n## Airfields\n\n## Models\n\nUnknown Plane\n\n"
            "## Batteries\n\n"
            "2025-07-01 T-Rex 500XT #3\n"
            "2025-07-01 T-Rex 500XT 3s\n"
            "2025-07-02 T-Rex 500XT #3\n",
        )
        self.assertEqual(
            self.read_summary(out_dir, "models.txt"),
            "T-Rex 500XT\nUnknown Plane\n",
        )

    def test_shared_battery_across_models_and_per_model_labels(self):
        mapping = base_mapping()
        mapping["models"].extend(
            [
                {"key": "model-hyper", "name": "HyperBipe", "aliases": []},
                {"key": "model-mini", "name": "Mini Convergence", "aliases": []},
                {"key": "model-other", "name": "Other Plane", "aliases": []},
            ]
        )
        mapping["batteries"].extend(
            [
                {
                    "key": "bat-shared",
                    "name": "Shared Pack",
                    "modelKeys": ["model-hyper", "model-mini"],
                    "labels": ["#3"],
                },
                {
                    "key": "bat-other",
                    "name": "Other Pack",
                    "modelKey": "model-other",
                    "labels": ["#3"],
                },
            ]
        )
        content = "\n".join(
            [
                "## 2025-07-01",
                "### Field Alpha",
                "- 10:00 5min HyperBipe #3 - 336mAh",
                "- 10:10 5min Mini Convergence #3 - 400mAh",
                "- 10:20 5min Other Plane #3 - note",
                "- 10:30 5min Mini Convergence #4",
                "- 10:40 5min HyperBipe #3 #4",
            ]
        ) + "\n"
        result, out_dir = self.convert(mapping, {"shared.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        data = self.read_csv(out_dir, "shared.csv")[1:]
        self.assertEqual(
            [unprotect(row[8]) for row in data],
            ["336mAh", "400mAh", "note", "", ""],
        )
        self.assertEqual(
            [json.loads(row[4]) for row in data],
            [
                ["bat-shared"],
                ["bat-shared"],
                ["bat-other"],
                [],
                ["bat-shared"],
            ],
        )
        self.assertEqual(
            [json.loads(row[14]) for row in data],
            [
                ["Shared Pack"],
                ["Shared Pack"],
                ["Other Pack"],
                [],
                ["Shared Pack"],
            ],
        )
        self.assertEqual(
            self.read_summary(out_dir, "unmapped.md"),
            "# Unmapped names\n\n## Airfields\n\n## Models\n\n## Batteries\n\n"
            "2025-07-01 HyperBipe #4\n"
            "2025-07-01 Mini Convergence #4\n",
        )

    def test_duplicate_alias_error_reports_the_alias(self):
        content = "\n".join(
            [
                "## 2025-07-01",
                "### Field Alpha",
                "- 10:00 5min Edge 540 - note",
            ]
        ) + "\n"
        input_path = self.write("duplicate-alias.md", content)

        duplicate_model = base_mapping()
        duplicate_model["models"].append(
            {"key": "model-duplicate", "name": "Edge", "aliases": []}
        )
        model_result = self.run_cli(
            "--mapping",
            self.write_mapping(duplicate_model, "duplicate-model.json"),
            "--output-dir",
            self.out,
            input_path,
        )
        self.assert_fatal(model_result, self.out)
        self.assertEqual(model_result.stderr, "error: duplicate model alias: Edge\n")

        duplicate_battery = base_mapping()
        duplicate_battery["batteries"][1]["labels"].append("Pack Heavy")
        battery_result = self.run_cli(
            "--mapping",
            self.write_mapping(duplicate_battery, "duplicate-battery.json"),
            "--output-dir",
            self.out,
            input_path,
        )
        self.assert_fatal(battery_result, self.out)
        self.assertEqual(
            battery_result.stderr,
            "error: duplicate battery alias: Pack Heavy\n",
        )

    def test_unassigned_batteries_with_blank_model_key_are_ignored(self):
        mapping = base_mapping()
        mapping["batteries"].extend(
            [
                {
                    "key": "bat-draft-empty",
                    "name": "Pack Heavy",
                    "modelKey": "",
                    "labels": ["4S 2200 Heavy", "#3"],
                },
                {
                    "key": "bat-draft-blank",
                    "name": "Blank Pack",
                    "modelKey": "   ",
                    "labels": ["#4"],
                },
            ]
        )
        content = "\n".join(
            [
                "## 2025-07-01",
                "### Field Alpha",
                "- 10:00 5min Edge 540 - Pack Light",
                "- 10:10 5min Edge 540 #3",
                "- 10:20 5min Edge 540 #4",
            ]
        ) + "\n"
        result, out_dir = self.convert(
            mapping, {"unassigned.md": content}
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        data = self.read_csv(out_dir, "unassigned.csv")[1:]
        self.assertEqual(
            [json.loads(row[4]) for row in data],
            [["bat-edge-light"], [], []],
        )
        self.assertEqual(
            self.read_summary(out_dir, "unmapped.md"),
            "# Unmapped names\n\n## Airfields\n\n## Models\n\n## Batteries\n\n"
            "2025-07-01 Edge 540 #3\n"
            "2025-07-01 Edge 540 #4\n",
        )

    def test_model_battery_papa_and_event_details(self):
        content = "\n".join(
            [
                "## 2025-02-01",
                "### Field Alpha",
                "- 10:00 5min edge 540 4S 2200 Heavy 4S 2200 4S 2200 Heavy - 2200mAh note",
                "- 11:00 5min Edge 540 Papa - crash",
                "- 12:00 5min CAP 232",
                "- 12:10 5min edge - alias text",
                "- 13:00 5min Unknown Plane - note",
                "- 14:00 5min Extra 300 ScopedPack keep",
                "- 14:10 5min Extra 300 ExtraPack done",
            ]
        ) + "\n"
        result, out_dir = self.convert(base_mapping(), {"details.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        rows = self.read_csv(out_dir, "details.csv")
        self.assertEqual(rows[0], HEADERS)
        accepted = {}
        for row in rows[1:]:
            event = unprotect(row[8])
            accepted[event if event else "<empty>"] = row
        self.assertEqual(
            set(accepted),
            {
                "2200mAh note",
                "crash",
                "<empty>",
                "alias text",
                "ScopedPack keep",
                "done",
            },
        )
        heavy_row = accepted["2200mAh note"]
        self.assertEqual(heavy_row[3], "model-edge")
        self.assertEqual(
            json.loads(heavy_row[4]),
            ["bat-edge-heavy", "bat-edge-light"],
        )
        self.assertEqual(
            json.loads(heavy_row[14]), ["Pack Heavy", "Pack Light"]
        )
        self.assertEqual(heavy_row[11], "Default Pilot")
        self.assertEqual(heavy_row[1], "pilot-default")
        papa_row = accepted["crash"]
        self.assertEqual(papa_row[1], "pilot-papa")
        self.assertEqual(papa_row[11], "Papa Pilot")
        empty_row = accepted["<empty>"]
        self.assertEqual(empty_row[3], "model-cap")
        self.assertEqual(empty_row[8], "")
        self.assertEqual(empty_row[9], "true")
        self.assertEqual(empty_row[7], "1")
        self.assertEqual(empty_row[10], "")
        self.assertEqual(empty_row[4], "[]")
        self.assertEqual(empty_row[14], "[]")
        alias_row = accepted["alias text"]
        self.assertEqual(alias_row[3], "model-edge")
        scoped_row = accepted["ScopedPack keep"]
        self.assertEqual(scoped_row[3], "model-long")
        self.assertEqual(scoped_row[4], "[]")
        self.assertEqual(scoped_row[14], "[]")
        done_row = accepted["done"]
        self.assertEqual(json.loads(done_row[4]), ["bat-long"])
        self.assertEqual(json.loads(done_row[14]), ["Extra Pack"])
        self.assertIn(
            "warning: details.md:{}: unmapped model".format(
                self.line_of(content, "- 13:00 5min Unknown Plane - note")
            ),
            result.stderr,
        )
        self.assertEqual(
            self.read_summary(out_dir, "models.txt"),
            "Cap 232\nEdge 540\nExtra 300\nUnknown Plane\n",
        )

    def test_papa_without_mapping_skips(self):
        mapping = base_mapping()
        del mapping["papaPilot"]
        content = "\n".join(
            [
                "## 2025-02-02",
                "### Field Alpha",
                "- 10:00 5min Edge 540 Papa - skip",
                "- 11:00 5min Edge 540 - ok",
            ]
        ) + "\n"
        result, out_dir = self.convert(mapping, {"papa.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        rows = self.read_csv(out_dir, "papa.csv")
        self.assertEqual(len(rows), 2)
        self.assertEqual(unprotect(rows[1][8]), "ok")
        self.assertIn(
            "warning: papa.md:{}: Papa pilot is not mapped".format(
                self.line_of(content, "- 10:00 5min Edge 540 Papa - skip")
            ),
            result.stderr,
        )
        self.assertIn("skipped: papa.md: 1", result.stdout)

    def test_csv_schema_keys_protection_and_summaries(self):
        content = "\n".join(
            [
                "## 2025-04-01",
                "### Field Alpha",
                '- 10:00 5min Extra 300 incident, "quoted"',
                "- 10:10 5min Extra 300",
                "- 10:20 5min Extra 300 =SUM(A1)",
                "- 10:30 5min Extra 300 'literal",
                "- 10:40 5min Edge 540 +plus",
                "- 10:50 5min Edge 540 - -minus",
                "- 11:00 5min Edge 540 @at",
                "- 11:20 5min Unknown Plane - note",
                "## Zeta Field",
                "- 12:00 5min Extra 300 skip",
            ]
        ) + "\n"
        mapping = base_mapping()
        result, out_dir = self.convert(mapping, {"a.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        raw = self.read_bytes(os.path.join(out_dir, "a.csv"))
        self.assertFalse(raw.startswith(b"\xef\xbb\xbf"))
        header_line = ",".join(HEADERS) + "\n"
        self.assertTrue(raw.startswith(header_line.encode("utf-8")))
        self.assertIn(b'"incident, ""quoted"""', raw)
        rows = self.read_csv(out_dir, "a.csv")
        self.assertEqual(rows[0], HEADERS)
        self.assertEqual(len(rows), 8)
        self.assertEqual(len({row[0] for row in rows[1:]}), 7)
        uuid_pattern = (
            r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$"
        )
        for row in rows[1:]:
            self.assertRegex(row[0], uuid_pattern)
            for cell in row:
                self.assertLessEqual(len(cell), 2000)
            for index in (0, 1, 2, 3):
                self.assertTrue(row[index])
                self.assertLessEqual(len(row[index]), 80)
            self.assertIsInstance(json.loads(row[4]), list)
            self.assertIsInstance(json.loads(row[14]), list)
            for name_index in (11, 12, 13, 14):
                self.assertTrue(row[name_index])
        self.assertEqual(
            [row[8] for row in rows[1:]],
            [
                'incident, "quoted"',
                "",
                "'=SUM(A1)",
                "''literal",
                "'+plus",
                "'-minus",
                "'@at",
            ],
        )
        self.assertEqual(
            [unprotect(row[8]) for row in rows[1:]],
            [
                'incident, "quoted"',
                "",
                "=SUM(A1)",
                "'literal",
                "+plus",
                "-minus",
                "@at",
            ],
        )
        self.assertEqual(self.read_summary(out_dir, "locations.txt"), "Field Alpha\nZeta Field\n")
        self.assertEqual(
            self.read_summary(out_dir, "models.txt"),
            "Edge 540\nExtra 300\nUnknown Plane\n",
        )
        self.assertIn("skipped: a.md: 2", result.stdout)

        second_out = os.path.join(self.root, "out2")
        os.mkdir(second_out)
        second_mapping = self.write_mapping(base_mapping(), "mapping2.json")
        input_path = self.path("a.md")
        repeat = self.run_cli(
            "--mapping",
            second_mapping,
            "--output-dir",
            second_out,
            input_path,
        )
        self.assertEqual(repeat.returncode, 0, repeat.stderr)
        self.assertEqual(
            self.read_bytes(os.path.join(out_dir, "a.csv")),
            self.read_bytes(os.path.join(second_out, "a.csv")),
        )
        self.assertEqual(
            self.read_summary(out_dir, "locations.txt"),
            self.read_summary(second_out, "locations.txt"),
        )
        self.assertEqual(
            self.read_summary(out_dir, "models.txt"),
            self.read_summary(second_out, "models.txt"),
        )

    def test_leading_control_character_protection(self):
        mapping = {
            "defaultPilot": {"key": "pilot-tab", "name": "\tTab Pilot"},
            "airfields": [{"key": "field-tab", "name": "\tTab Field"}],
            "models": [{"key": "model-cr", "name": "\rCR Model"}],
            "batteries": [],
        }
        content = "\n".join(
            [
                "## 2025-05-01",
                "### Tab Field",
                "- 10:00 5min CR Model note",
            ]
        ) + "\n"
        result, out_dir = self.convert(mapping, {"control.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        rows = self.read_csv(out_dir, "control.csv")
        self.assertEqual(len(rows), 2)
        row = rows[1]
        self.assertEqual(row[11], "'\tTab Pilot")
        self.assertEqual(row[12], "'\tTab Field")
        self.assertEqual(row[13], "'\rCR Model")
        self.assertEqual(unprotect(row[11]), "\tTab Pilot")
        self.assertEqual(unprotect(row[12]), "\tTab Field")
        self.assertEqual(unprotect(row[13]), "\rCR Model")
        self.assertEqual(row[8], "note")

    def test_skip_and_report_behaviors(self):
        long_event = "x" * 2001
        max_event = "y" * 2000
        content = "\n".join(
            [
                "## 2025-06-01",
                "### Field Alpha",
                "- 10:00 5min Edge 540 - kept",
                "- nope 5min Edge 540 - unparseable",
                "- 13:05-13:00 Edge 540 - negative",
                "- 14:00 0min Edge 540 - zero minutes",
                "- 14:10-14:10 Edge 540 - zero range",
                "- 15:00 5min Unknown Plane - unmapped model",
                "- 16:00 5min Edge 540 " + long_event,
                "- 18:00 5min Edge 540 - duplicate first",
                "- 18:00 5min Edge 540 - duplicate first",
                "- 19:00 5min Edge 540 " + max_event,
            ]
        ) + "\n"
        result, out_dir = self.convert(base_mapping(), {"skips.md": content})
        self.assertEqual(result.returncode, 0, result.stderr)
        rows = self.read_csv(out_dir, "skips.csv")
        self.assertEqual(len(rows), 4)
        events = [unprotect(row[8]) for row in rows[1:]]
        self.assertEqual(events[0], "kept")
        self.assertIn("duplicate first", events)
        self.assertIn(max_event, events)
        expected_warnings = [
            ("- nope 5min Edge 540 - unparseable", "unparseable time or duration"),
            ("- 13:05-13:00 Edge 540 - negative", "negative time range"),
            ("- 14:00 0min Edge 540 - zero minutes", "zero duration"),
            ("- 14:10-14:10 Edge 540 - zero range", "zero duration"),
            ("- 15:00 5min Unknown Plane - unmapped model", "unmapped model"),
            (
                "- 16:00 5min Edge 540 " + long_event,
                "event exceeds 2000 characters",
            ),
        ]
        for marker, reason in expected_warnings:
            self.assertIn(
                "warning: skips.md:{}: {}".format(
                    self.line_of(content, marker), reason
                ),
                result.stderr,
            )
        duplicate_line = (
            content.splitlines().index("- 18:00 5min Edge 540 - duplicate first")
            + 1
        )
        self.assertIn(
            "warning: skips.md:{}: duplicate flight key".format(
                duplicate_line + 1
            ),
            result.stderr,
        )
        self.assertIn("skipped: skips.md: 7", result.stdout)
        self.assertEqual(events.count("duplicate first"), 1)

    def test_same_model_overlap_across_inputs_and_aliases(self):
        first = "\n".join(
            [
                "## 2025-08-01",
                "### Field Alpha",
                "- 10:00 10min Edge 540 - first",
            ]
        ) + "\n"
        second = "\n".join(
            [
                "## 2025-08-01",
                "### Field Alpha",
                "- 10:05 5min Edge - overlap",
                "- 10:10 5min Edge - adjacent",
                "- 10:00 5min Extra 300 - other model",
            ]
        ) + "\n"
        result, out_dir = self.convert(
            base_mapping(), {"first.md": first, "second.md": second}
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        first_rows = self.read_csv(out_dir, "first.csv")
        second_rows = self.read_csv(out_dir, "second.csv")
        self.assertEqual(
            [unprotect(row[8]) for row in first_rows[1:]], ["first"]
        )
        self.assertEqual(
            [unprotect(row[8]) for row in second_rows[1:]],
            ["adjacent", "other model"],
        )
        self.assertIn(
            "warning: second.md:{}: overlapping flight".format(
                self.line_of(second, "- 10:05 5min Edge - overlap")
            ),
            result.stderr,
        )
        self.assertIn("skipped: first.md: 0", result.stdout)
        self.assertIn("skipped: second.md: 1", result.stdout)

    def test_help_documents_options(self):
        result = self.run_cli("--help")
        self.assertEqual(result.returncode, 0)
        self.assertIn("usage:", result.stdout)
        for option in ("--mapping", "--output-dir", "--timezone", "--overwrite"):
            self.assertIn(option, result.stdout)
        self.assertIn("Europe/Vienna", result.stdout)

    def test_overwrite_replaces_existing_outputs(self):
        content = "\n".join(
            [
                "## 2025-09-01",
                "### Field Alpha",
                "- 10:00 5min Extra 300 - ok",
            ]
        ) + "\n"
        mapping_path = self.write_mapping(base_mapping())
        input_path = self.write("valid.md", content)
        out = os.path.join(self.root, "overwrite-out")
        os.mkdir(out)
        for name in ("valid.csv", "locations.txt", "models.txt", "unmapped.md"):
            self.write(os.path.join("overwrite-out", name), "old " + name + "\n")
        self.write("overwrite-out/unrelated.txt", "keep\n")
        result = self.run_cli(
            "--mapping",
            mapping_path,
            "--output-dir",
            out,
            "--overwrite",
            input_path,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(
            sorted(os.listdir(out)),
            [
                "locations.txt",
                "models.txt",
                "unmapped.md",
                "unrelated.txt",
                "valid.csv",
            ],
        )
        self.assertEqual(self.read_summary(out, "unrelated.txt"), "keep\n")
        rows = self.read_csv(out, "valid.csv")
        self.assertEqual(rows[0], HEADERS)
        self.assertEqual(len(rows), 2)
        self.assertEqual(unprotect(rows[1][8]), "ok")
        self.assertEqual(self.read_summary(out, "locations.txt"), "Field Alpha\n")
        self.assertEqual(self.read_summary(out, "models.txt"), "Extra 300\n")
        self.assertEqual(
            self.read_summary(out, "unmapped.md"),
            "# Unmapped names\n\n## Airfields\n\n## Models\n\n## Batteries\n",
        )
        self.assertFalse(
            any(
                name.startswith(".flight-log-md-convert-")
                for name in os.listdir(out)
            )
        )

        bad_json = self.write("bad-overwrite.json", "{")
        before = {
            name: self.read_bytes(os.path.join(out, name))
            for name in os.listdir(out)
        }
        failed = self.run_cli(
            "--mapping",
            bad_json,
            "--output-dir",
            out,
            "--overwrite",
            input_path,
        )
        self.assertEqual(failed.returncode, 1)
        self.assertTrue(failed.stderr.startswith("error: "))
        self.assertNotIn("Traceback", failed.stderr)
        after = {
            name: self.read_bytes(os.path.join(out, name))
            for name in os.listdir(out)
        }
        self.assertEqual(before, after)

        collision_dir = self.path("collision")
        collision_input = self.write("collision/unmapped.md", content)
        collision = self.run_cli(
            "--mapping",
            mapping_path,
            "--output-dir",
            collision_dir,
            "--overwrite",
            collision_input,
        )
        self.assertEqual(collision.returncode, 1)
        self.assertTrue(collision.stderr.startswith("error: "))
        self.assertNotIn("Traceback", collision.stderr)
        self.assertEqual(os.listdir(collision_dir), ["unmapped.md"])
        self.assertEqual(
            self.read_summary(collision_dir, "unmapped.md"), content
        )

        if hasattr(os, "geteuid") and os.geteuid() != 0:
            read_only = self.path("read-only-overwrite")
            os.mkdir(read_only)
            self.write("read-only-overwrite/valid.csv", "keep\n")
            os.chmod(read_only, 0o555)
            self.addCleanup(os.chmod, read_only, 0o755)
            failed_write = self.run_cli(
                "--mapping",
                mapping_path,
                "--output-dir",
                read_only,
                "--overwrite",
                input_path,
            )
            self.assertEqual(failed_write.returncode, 1)
            self.assertTrue(failed_write.stderr.startswith("error: "))
            self.assertNotIn("Traceback", failed_write.stderr)
            self.assertEqual(os.listdir(read_only), ["valid.csv"])
            self.assertEqual(
                self.read_summary(read_only, "valid.csv"), "keep\n"
            )

    def test_fatal_mapping_input_timezone_argument_and_output_failures(self):
        valid_content = "\n".join(
            [
                "## 2025-09-01",
                "### Field Alpha",
                "- 10:00 5min Extra 300 - ok",
            ]
        ) + "\n"
        valid_mapping = self.write_mapping(base_mapping())
        input_path = self.write("valid.md", valid_content)

        result = self.run_cli("--unknown")
        self.assert_fatal(result)

        missing = self.run_cli(
            "--mapping",
            valid_mapping,
            "--output-dir",
            self.out,
            self.path("missing.md"),
        )
        self.assert_fatal(missing, self.out)

        locked = self.write("locked.md", valid_content)
        os.chmod(locked, 0o000)
        self.addCleanup(os.chmod, locked, 0o644)
        unreadable = self.run_cli(
            "--mapping",
            valid_mapping,
            "--output-dir",
            self.out,
            locked,
        )
        self.assert_fatal(unreadable, self.out)

        bad_json = self.write_mapping("{not json", "bad-json.json")
        invalid_json = self.run_cli(
            "--mapping", bad_json, "--output-dir", self.out, input_path
        )
        self.assert_fatal(invalid_json, self.out)

        mapping_variants = []
        duplicate_keys = base_mapping()
        duplicate_keys["airfields"].append(
            {"key": "field-alpha", "name": "Another Field"}
        )
        mapping_variants.append(duplicate_keys)

        duplicate_aliases = base_mapping()
        duplicate_aliases["airfields"][1]["locations"].append("FIELD  ALPHA")
        mapping_variants.append(duplicate_aliases)

        unresolved_battery = base_mapping()
        unresolved_battery["batteries"][0]["modelKey"] = "missing-model"
        mapping_variants.append(unresolved_battery)

        unresolved_shared_battery = base_mapping()
        unresolved_shared_battery["batteries"][0].pop("modelKey")
        unresolved_shared_battery["batteries"][0]["modelKeys"] = [
            "model-edge",
            "missing-model",
        ]
        mapping_variants.append(unresolved_shared_battery)

        duplicate_battery_aliases = base_mapping()
        duplicate_battery_aliases["batteries"][1]["labels"].append("pack heavy")
        mapping_variants.append(duplicate_battery_aliases)

        both_battery_model_forms = base_mapping()
        both_battery_model_forms["batteries"][0]["modelKeys"] = ["model-edge"]
        mapping_variants.append(both_battery_model_forms)

        empty_battery_models = base_mapping()
        empty_battery_models["batteries"][0].pop("modelKey")
        empty_battery_models["batteries"][0]["modelKeys"] = []
        mapping_variants.append(empty_battery_models)

        missing_properties = base_mapping()
        del missing_properties["defaultPilot"]
        mapping_variants.append(missing_properties)

        missing_airfield_name = base_mapping()
        del missing_airfield_name["airfields"][0]["name"]
        mapping_variants.append(missing_airfield_name)

        wrong_type = base_mapping()
        wrong_type["airfields"] = "not-a-list"
        mapping_variants.append(wrong_type)

        wrong_alias_type = base_mapping()
        wrong_alias_type["models"][0]["aliases"] = [5]
        mapping_variants.append(wrong_alias_type)

        wrong_pilot_type = base_mapping()
        wrong_pilot_type["defaultPilot"]["key"] = 7
        mapping_variants.append(wrong_pilot_type)

        long_key = base_mapping()
        long_key["airfields"][0]["key"] = "a" * 81
        mapping_variants.append(long_key)

        for index, mapping in enumerate(mapping_variants):
            mapping_path = self.write_mapping(
                mapping, "variant-{}.json".format(index)
            )
            result = self.run_cli(
                "--mapping",
                mapping_path,
                "--output-dir",
                self.out,
                input_path,
            )
            self.assert_fatal(result, self.out)

        invalid_timezone = self.run_cli(
            "--mapping",
            valid_mapping,
            "--output-dir",
            self.out,
            "--timezone",
            "Mars/Olympus",
            input_path,
        )
        self.assert_fatal(invalid_timezone, self.out)

        duplicate_one = self.write("one/flight.md", valid_content)
        duplicate_two = self.write("two/flight.md", valid_content)
        duplicate_output = self.run_cli(
            "--mapping",
            valid_mapping,
            "--output-dir",
            self.out,
            duplicate_one,
            duplicate_two,
        )
        self.assert_fatal(duplicate_output, self.out)

        existing_dir = os.path.join(self.root, "existing-out")
        os.mkdir(existing_dir)
        existing_path = os.path.join(existing_dir, "valid.csv")
        self.write("existing-out/valid.csv", "keep\n")
        existing_output = self.run_cli(
            "--mapping",
            valid_mapping,
            "--output-dir",
            existing_dir,
            input_path,
        )
        self.assertEqual(existing_output.returncode, 1)
        self.assertTrue(existing_output.stderr.startswith("error: "))
        self.assertNotIn("Traceback", existing_output.stderr)
        self.assertEqual(os.listdir(existing_dir), ["valid.csv"])
        self.assertEqual(self.read_summary(existing_dir, "valid.csv"), "keep\n")

        missing_output_dir = os.path.join(self.root, "never-created")
        invalid_with_missing_out = self.run_cli(
            "--mapping", bad_json, "--output-dir", missing_output_dir, input_path
        )
        self.assertEqual(invalid_with_missing_out.returncode, 1)
        self.assertFalse(os.path.exists(missing_output_dir))

        if hasattr(os, "geteuid") and os.geteuid() == 0:
            return
        read_only = os.path.join(self.root, "read-only")
        os.mkdir(read_only)
        os.chmod(read_only, 0o555)
        self.addCleanup(os.chmod, read_only, 0o755)
        write_failure = self.run_cli(
            "--mapping",
            valid_mapping,
            "--output-dir",
            read_only,
            input_path,
        )
        self.assert_fatal(write_failure, read_only)


if __name__ == "__main__":
    unittest.main()
