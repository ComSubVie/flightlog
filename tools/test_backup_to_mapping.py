"""Synthetic tests for tools/backup_to_mapping.py."""

import csv
import json
import os
import shutil
import stat
import subprocess
import sys
import tempfile
import unittest

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(HERE, "backup_to_mapping.py")
CONVERTER = os.path.join(HERE, "flight_log_md_convert.py")
ENV = os.environ.copy()
ENV["PYTHONDONTWRITEBYTECODE"] = "1"


def base_backup():
    return {
        "formatVersion": 1,
        "users": [
            {
                "key": "user-admin",
                "username": "admin",
                "name": "Admin",
                "email": "admin@example.test",
                "passwordHash": "HASH-SENTINEL",
                "role": "ADMIN",
            }
        ],
        "pilots": [
            {
                "key": "pilot-default",
                "name": "Default Pilot",
                "description": "PILOT-NOTE-SENTINEL",
                "registration": None,
                "managerKeys": ["user-admin"],
            },
            {
                "key": "pilot-papa",
                "name": "Papa Pilot",
                "description": None,
                "registration": None,
                "managerKeys": ["user-admin"],
            },
        ],
        "airfields": [
            {
                "key": "field-alpha",
                "name": "Field Alpha",
                "latitude": 47.0,
                "longitude": 9.0,
                "visibility": "PUBLIC",
                "sharedPilotKeys": [],
            },
            {
                "key": "field-beta",
                "name": "Field Beta",
                "latitude": 48.0,
                "longitude": 10.0,
                "visibility": "PRIVATE",
                "sharedPilotKeys": [],
            },
        ],
        "models": [
            {
                "key": "model-edge",
                "name": "Edge 540",
                "buildDate": None,
                "type": "AEROPLANE",
                "status": "ACTIVE",
                "pilotKeys": ["pilot-default"],
                "batteryCompatibility": None,
            },
            {
                "key": "model-extra",
                "name": "Extra 300",
                "buildDate": None,
                "type": "AEROPLANE",
                "status": "ACTIVE",
                "pilotKeys": ["pilot-default"],
                "batteryCompatibility": None,
            },
        ],
        "batteries": [
            {
                "key": "bat-heavy",
                "pilotKeys": ["pilot-default"],
                "name": "Pack Heavy",
                "cellCount": 4,
                "capacity": 2200,
                "status": "IN_USE",
            },
            {
                "key": "bat-light",
                "pilotKeys": ["pilot-default"],
                "name": "Pack Light",
                "cellCount": 4,
                "capacity": 1500,
                "status": "IN_USE",
            },
        ],
        "flights": [
            {
                "key": "flight-private",
                "event": "PRIVATE-FLIGHT-SENTINEL",
            }
        ],
    }


class BackupToMappingTest(unittest.TestCase):
    def setUp(self):
        self.root = tempfile.mkdtemp(prefix="backup-to-mapping-test-")
        self.addCleanup(shutil.rmtree, self.root, ignore_errors=True)
        self.out = self.path("mapping.json")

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

    def write_backup(self, document, name="backup.json"):
        return self.write(name, json.dumps(document, ensure_ascii=True))

    def run_cli(self, *arguments):
        return subprocess.run(
            [sys.executable, SCRIPT, *arguments],
            capture_output=True,
            text=True,
            encoding="utf-8",
            env=ENV,
        )

    def read_bytes(self, path):
        with open(path, "rb") as handle:
            return handle.read()

    def assert_fatal(self, result, output_path=None):
        self.assertEqual(result.returncode, 1, result.stderr)
        self.assertTrue(result.stderr.startswith("error: "), result.stderr)
        self.assertNotIn("Traceback", result.stderr)
        if output_path:
            self.assertFalse(os.path.exists(output_path))

    def test_creates_draft_mapping_from_backup(self):
        backup_path = self.write_backup(base_backup())
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            self.out,
            "--default-pilot",
            "pilot-default",
            "--papa-pilot",
            "pilot-papa",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("2 airfields, 2 models, 2 batteries", result.stdout)
        with open(self.out, "rb") as handle:
            raw = handle.read()
        self.assertTrue(raw.endswith(b"\n"))
        self.assertFalse(raw.startswith(b"\xef\xbb\xbf"))
        for sentinel in (
            "HASH-SENTINEL",
            "PILOT-NOTE-SENTINEL",
            "PRIVATE-FLIGHT-SENTINEL",
            "latitude",
        ):
            self.assertNotIn(sentinel.encode("utf-8"), raw)
        if hasattr(os, "geteuid"):
            self.assertEqual(stat.S_IMODE(os.stat(self.out).st_mode), 0o600)
        self.assertEqual(
            json.loads(raw.decode("utf-8")),
            {
                "defaultPilot": {"key": "pilot-default", "name": "Default Pilot"},
                "papaPilot": {"key": "pilot-papa", "name": "Papa Pilot"},
                "airfields": [
                    {
                        "key": "field-alpha",
                        "name": "Field Alpha",
                        "locations": [],
                    },
                    {
                        "key": "field-beta",
                        "name": "Field Beta",
                        "locations": [],
                    },
                ],
                "models": [
                    {"key": "model-edge", "name": "Edge 540", "aliases": []},
                    {"key": "model-extra", "name": "Extra 300", "aliases": []},
                ],
                "batteries": [
                    {
                        "key": "bat-heavy",
                        "name": "Pack Heavy",
                        "modelKey": "",
                        "labels": [],
                    },
                    {
                        "key": "bat-light",
                        "name": "Pack Light",
                        "modelKey": "",
                        "labels": [],
                    },
                ],
            },
        )

    def test_single_pilot_default_and_optional_papa(self):
        backup = base_backup()
        backup["pilots"] = [backup["pilots"][1]]
        backup["airfields"] = []
        backup["models"] = []
        backup["batteries"] = []
        backup_path = self.write_backup(backup, "single.json")
        result = self.run_cli("--backup", backup_path, "--output", self.out)
        self.assertEqual(result.returncode, 0, result.stderr)
        with open(self.out, "r", encoding="utf-8") as handle:
            mapping = json.load(handle)
        self.assertEqual(
            mapping["defaultPilot"], {"key": "pilot-papa", "name": "Papa Pilot"}
        )
        self.assertNotIn("papaPilot", mapping)
        self.assertEqual(mapping["airfields"], [])
        self.assertEqual(mapping["models"], [])
        self.assertEqual(mapping["batteries"], [])

    def test_pilot_selectors_by_name_and_errors(self):
        backup_path = self.write_backup(base_backup())
        by_name = self.path("by-name.json")
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            by_name,
            "--default-pilot",
            "Default Pilot",
            "--papa-pilot",
            "Papa Pilot",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        with open(by_name, "r", encoding="utf-8") as handle:
            mapping = json.load(handle)
        self.assertEqual(
            mapping["defaultPilot"], {"key": "pilot-default", "name": "Default Pilot"}
        )
        self.assertEqual(
            mapping["papaPilot"], {"key": "pilot-papa", "name": "Papa Pilot"}
        )
        self.assert_fatal(
            self.run_cli("--backup", backup_path, "--output", self.out),
            self.out,
        )
        self.assert_fatal(
            self.run_cli(
                "--backup",
                backup_path,
                "--output",
                self.out,
                "--default-pilot",
                "missing",
            ),
            self.out,
        )
        self.assert_fatal(
            self.run_cli(
                "--backup",
                backup_path,
                "--output",
                self.out,
                "--default-pilot",
                "pilot-default",
                "--papa-pilot",
                "missing",
            ),
            self.out,
        )
        ambiguous = base_backup()
        ambiguous["pilots"] = [
            {"key": "pilot-a", "name": "Same"},
            {"key": "pilot-b", "name": "Same"},
        ]
        ambiguous_path = self.write_backup(ambiguous, "ambiguous.json")
        self.assert_fatal(
            self.run_cli(
                "--backup",
                ambiguous_path,
                "--output",
                self.out,
                "--default-pilot",
                "Same",
            ),
            self.out,
        )
        result = self.run_cli(
            "--backup",
            ambiguous_path,
            "--output",
            self.out,
            "--default-pilot",
            "pilot-a",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        no_pilots = base_backup()
        no_pilots["pilots"] = []
        no_pilots_path = self.write_backup(no_pilots, "no-pilots.json")
        self.assert_fatal(
            self.run_cli("--backup", no_pilots_path, "--output", self.path("none.json")),
            self.path("none.json"),
        )

    def test_rejects_invalid_backups(self):
        def mutated(change):
            document = base_backup()
            change(document)
            return document

        cases = [
            ("format version two", mutated(lambda d: d.__setitem__("formatVersion", 2))),
            ("boolean format version", mutated(lambda d: d.__setitem__("formatVersion", True))),
            ("missing pilots", mutated(lambda d: d.pop("pilots"))),
            ("pilots not list", mutated(lambda d: d.__setitem__("pilots", "none"))),
            ("missing airfields", mutated(lambda d: d.pop("airfields"))),
            ("missing models", mutated(lambda d: d.pop("models"))),
            ("missing batteries", mutated(lambda d: d.pop("batteries"))),
            ("malformed model record", mutated(lambda d: d["models"].append(None))),
            ("model missing key", mutated(lambda d: d["models"][0].pop("key"))),
            ("model missing name", mutated(lambda d: d["models"][0].pop("name"))),
            ("blank airfield key", mutated(lambda d: d["airfields"][0].__setitem__("key", " "))),
            ("blank battery name", mutated(lambda d: d["batteries"][0].__setitem__("name", "\t"))),
            ("nonstring model key", mutated(lambda d: d["models"][0].__setitem__("key", 7))),
            ("duplicate airfield key", mutated(lambda d: d["airfields"].append(dict(d["airfields"][0])))),
            ("long model key", mutated(lambda d: d["models"][0].__setitem__("key", "k" * 81))),
            (
                "long UTF-16 battery key",
                mutated(
                    lambda d: d["batteries"][0].__setitem__("key", "\U0001F600" * 41)
                ),
            ),
            ("surrogate pilot name", mutated(lambda d: d["pilots"][0].__setitem__("name", "\ud800"))),
        ]
        for name, document in cases:
            with self.subTest(name):
                backup_path = self.write_backup(document, "invalid.json")
                output = self.path("invalid-" + name.replace(" ", "-") + ".json")
                result = self.run_cli(
                    "--backup",
                    backup_path,
                    "--output",
                    output,
                    "--default-pilot",
                    "pilot-default",
                )
                self.assert_fatal(result, output)

        invalid_json = self.write("invalid.json", "{")
        self.assert_fatal(
            self.run_cli("--backup", invalid_json, "--output", self.out),
            self.out,
        )
        invalid_utf8 = self.write("invalid-utf8.json", b"\xff\xfe")
        self.assert_fatal(
            self.run_cli("--backup", invalid_utf8, "--output", self.out),
            self.out,
        )
        not_object = self.write("list.json", "[]")
        self.assert_fatal(
            self.run_cli("--backup", not_object, "--output", self.out),
            self.out,
        )
        self.assert_fatal(
            self.run_cli("--backup", self.path("missing.json"), "--output", self.out),
            self.out,
        )
        if hasattr(os, "geteuid") and os.geteuid() != 0:
            unreadable = self.write("unreadable.json", json.dumps(base_backup()))
            os.chmod(unreadable, 0o000)
            self.addCleanup(os.chmod, unreadable, 0o644)
            self.assert_fatal(
                self.run_cli("--backup", unreadable, "--output", self.out),
                self.out,
            )

    def test_accepts_80_unit_keys(self):
        backup = base_backup()
        backup["models"][0]["key"] = "k" * 80
        backup["models"][1]["key"] = "\U0001F600" * 40
        backup_path = self.write_backup(backup, "long-keys.json")
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            self.out,
            "--default-pilot",
            "pilot-default",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        with open(self.out, "r", encoding="utf-8") as handle:
            mapping = json.load(handle)
        self.assertEqual(mapping["models"][0]["key"], "k" * 80)
        self.assertEqual(mapping["models"][1]["key"], "\U0001F600" * 40)

    def test_rejects_existing_output_and_write_failures(self):
        backup_path = self.write_backup(base_backup())
        existing = self.write("existing.json", "keep\n")
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            existing,
            "--default-pilot",
            "pilot-default",
        )
        self.assertEqual(result.returncode, 1)
        self.assertTrue(result.stderr.startswith("error: "))
        self.assertNotIn("Traceback", result.stderr)
        with open(existing, "r", encoding="utf-8") as handle:
            self.assertEqual(handle.read(), "keep\n")

        existing_dir = self.path("existing-dir")
        os.mkdir(existing_dir)
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            existing_dir,
            "--default-pilot",
            "pilot-default",
        )
        self.assert_fatal(result)
        self.assertEqual(os.listdir(existing_dir), [])

        missing_dir = self.path("missing-dir")
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            os.path.join(missing_dir, "mapping.json"),
            "--default-pilot",
            "pilot-default",
        )
        self.assert_fatal(result)
        self.assertFalse(os.path.exists(missing_dir))

        if hasattr(os, "geteuid") and os.geteuid() != 0:
            read_only = self.path("read-only")
            os.mkdir(read_only)
            os.chmod(read_only, 0o555)
            self.addCleanup(os.chmod, read_only, 0o755)
            result = self.run_cli(
                "--backup",
                backup_path,
                "--output",
                os.path.join(read_only, "mapping.json"),
                "--default-pilot",
                "pilot-default",
            )
            self.assert_fatal(result)
            self.assertEqual(os.listdir(read_only), [])

    def test_arguments_and_help(self):
        help_result = self.run_cli("--help")
        self.assertEqual(help_result.returncode, 0)
        for option in (
            "--backup",
            "--output",
            "--default-pilot",
            "--papa-pilot",
            "--update",
        ):
            self.assertIn(option, help_result.stdout)
        self.assert_fatal(
            self.run_cli("--output", self.out),
            self.out,
        )
        self.assert_fatal(
            self.run_cli("--unknown", "--backup", "x", "--output", self.out),
            self.out,
        )

    def test_update_preserves_manual_fields_and_adds_records(self):
        backup = base_backup()
        backup["pilots"][0]["name"] = "Default Pilot Renamed"
        backup["airfields"][0]["name"] = "Field Alpha Renamed"
        backup_path = self.write_backup(backup)
        existing = {
            "defaultPilot": {"key": "pilot-default", "name": "Old Default"},
            "papaPilot": {"key": "pilot-papa", "name": "Papa Pilot"},
            "airfields": [
                {
                    "key": "field-alpha",
                    "name": "Old Alpha",
                    "locations": ["Alpha Strip"],
                    "note": "manual",
                },
                {
                    "key": "field-old",
                    "name": "Old Field",
                    "locations": ["Old Alias"],
                },
            ],
            "models": [
                {
                    "key": "model-edge",
                    "name": "Old Edge",
                    "aliases": ["Edge", "EDGE custom"],
                },
                {
                    "key": "model-old",
                    "name": "Old Model",
                    "aliases": ["Old Alias"],
                },
            ],
            "batteries": [
                {
                    "key": "bat-heavy",
                    "name": "Old Heavy",
                    "modelKey": "model-edge",
                    "labels": ["4S 2200 Heavy"],
                },
                {
                    "key": "bat-old",
                    "name": "Old Battery",
                    "modelKey": "model-edge",
                    "labels": [],
                },
            ],
            "custom": {"keep": True},
        }
        existing_path = self.write(
            "mapping.json", json.dumps(existing, indent=2) + "\n"
        )
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            existing_path,
            "--update",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(
            "updated mapping: 3 airfields, 3 models, 3 batteries", result.stdout
        )
        with open(existing_path, "r", encoding="utf-8") as handle:
            mapping = json.load(handle)
        self.assertEqual(
            mapping["defaultPilot"],
            {"key": "pilot-default", "name": "Default Pilot Renamed"},
        )
        self.assertEqual(
            mapping["papaPilot"],
            {"key": "pilot-papa", "name": "Papa Pilot"},
        )
        self.assertEqual(
            mapping["airfields"],
            [
                {
                    "key": "field-alpha",
                    "name": "Field Alpha Renamed",
                    "locations": ["Alpha Strip"],
                    "note": "manual",
                },
                {
                    "key": "field-old",
                    "name": "Old Field",
                    "locations": ["Old Alias"],
                },
                {
                    "key": "field-beta",
                    "name": "Field Beta",
                    "locations": [],
                },
            ],
        )
        self.assertEqual(
            mapping["models"],
            [
                {
                    "key": "model-edge",
                    "name": "Edge 540",
                    "aliases": ["Edge", "EDGE custom"],
                },
                {
                    "key": "model-old",
                    "name": "Old Model",
                    "aliases": ["Old Alias"],
                },
                {
                    "key": "model-extra",
                    "name": "Extra 300",
                    "aliases": [],
                },
            ],
        )
        self.assertEqual(
            mapping["batteries"],
            [
                {
                    "key": "bat-heavy",
                    "name": "Pack Heavy",
                    "modelKey": "model-edge",
                    "labels": ["4S 2200 Heavy"],
                },
                {
                    "key": "bat-old",
                    "name": "Old Battery",
                    "modelKey": "model-edge",
                    "labels": [],
                },
                {
                    "key": "bat-light",
                    "name": "Pack Light",
                    "modelKey": "",
                    "labels": [],
                },
            ],
        )
        self.assertEqual(mapping["custom"], {"keep": True})
        if hasattr(os, "geteuid"):
            self.assertEqual(
                stat.S_IMODE(os.stat(existing_path).st_mode), 0o600
            )
        self.assertFalse(
            any(
                name.startswith(".backup-to-mapping-")
                for name in os.listdir(self.root)
            )
        )

    def test_update_preserves_shared_battery_model_keys(self):
        backup_path = self.write_backup(base_backup())
        existing = {
            "defaultPilot": {"key": "pilot-default", "name": "Default"},
            "airfields": [],
            "models": [],
            "batteries": [
                {
                    "key": "bat-heavy",
                    "name": "Old Heavy",
                    "modelKeys": ["model-edge", "model-extra"],
                    "labels": ["#3"],
                }
            ],
        }
        existing_path = self.write(
            "mapping.json", json.dumps(existing, indent=2) + "\n"
        )
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            existing_path,
            "--update",
            "--default-pilot",
            "pilot-default",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        with open(existing_path, "r", encoding="utf-8") as handle:
            mapping = json.load(handle)
        self.assertEqual(
            mapping["batteries"],
            [
                {
                    "key": "bat-heavy",
                    "name": "Pack Heavy",
                    "modelKeys": ["model-edge", "model-extra"],
                    "labels": ["#3"],
                },
                {
                    "key": "bat-light",
                    "name": "Pack Light",
                    "modelKey": "",
                    "labels": [],
                },
            ],
        )

    def test_update_overrides_pilots_and_creates_missing_output(self):
        backup_path = self.write_backup(base_backup())
        existing_path = self.write(
            "mapping.json",
            json.dumps(
                {
                    "defaultPilot": {"key": "pilot-default", "name": "Default"},
                    "airfields": [
                        {
                            "key": "field-alpha",
                            "name": "Field Alpha",
                            "locations": ["Alpha Strip"],
                        }
                    ],
                    "models": [],
                    "batteries": [],
                }
            ),
        )
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            existing_path,
            "--update",
            "--default-pilot",
            "pilot-papa",
            "--papa-pilot",
            "Default Pilot",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        with open(existing_path, "r", encoding="utf-8") as handle:
            mapping = json.load(handle)
        self.assertEqual(
            mapping["defaultPilot"],
            {"key": "pilot-papa", "name": "Papa Pilot"},
        )
        self.assertEqual(
            mapping["papaPilot"],
            {"key": "pilot-default", "name": "Default Pilot"},
        )
        self.assertEqual(mapping["airfields"][0]["locations"], ["Alpha Strip"])

        missing = self.path("new-mapping.json")
        created = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            missing,
            "--update",
            "--default-pilot",
            "pilot-default",
        )
        self.assertEqual(created.returncode, 0, created.stderr)
        self.assertIn(
            "wrote draft mapping: 2 airfields, 2 models, 2 batteries",
            created.stdout,
        )
        self.assertTrue(os.path.exists(missing))

    def test_update_rejects_bad_existing_mapping_and_preserves_bytes(self):
        backup_path = self.write_backup(base_backup())
        malformed_cases = [
            "{",
            "[]",
            json.dumps(
                {
                    "defaultPilot": {"key": "pilot-default", "name": "Default"},
                    "airfields": "not-a-list",
                    "models": [],
                    "batteries": [],
                }
            ),
            json.dumps(
                {
                    "defaultPilot": {"key": "pilot-default", "name": "Default"},
                    "airfields": [
                        {"key": "dup", "name": "One", "locations": []},
                        {"key": "dup", "name": "Two", "locations": []},
                    ],
                    "models": [],
                    "batteries": [],
                }
            ),
            json.dumps(
                {
                    "defaultPilot": {"key": "pilot-default", "name": "Default"},
                    "airfields": [],
                    "models": [{"key": "model-edge", "name": "Edge", "aliases": [1]}],
                    "batteries": [],
                }
            ),
            json.dumps(
                {
                    "defaultPilot": {"key": "", "name": "Default"},
                    "airfields": [],
                    "models": [],
                    "batteries": [],
                }
            ),
            json.dumps(
                {
                    "defaultPilot": {"key": "pilot-default", "name": "Default"},
                    "airfields": [],
                    "models": [],
                    "batteries": [
                        {
                            "key": "bat-heavy",
                            "name": "Pack Heavy",
                            "modelKeys": [1],
                            "labels": [],
                        }
                    ],
                }
            ),
        ]
        for index, content in enumerate(malformed_cases):
            with self.subTest(index):
                path = self.write(
                    "bad-existing-{}.json".format(index), content
                )
                result = self.run_cli(
                    "--backup",
                    backup_path,
                    "--output",
                    path,
                    "--update",
                    "--default-pilot",
                    "pilot-default",
                )
                self.assertEqual(result.returncode, 1, result.stderr)
                self.assertTrue(result.stderr.startswith("error: "))
                self.assertNotIn("Traceback", result.stderr)
                with open(path, "r", encoding="utf-8") as handle:
                    self.assertEqual(handle.read(), content)
                self.assertFalse(
                    any(
                        name.startswith(".backup-to-mapping-")
                        for name in os.listdir(self.root)
                    )
                )

        existing_dir = self.path("existing-dir-update")
        os.mkdir(existing_dir)
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            existing_dir,
            "--update",
            "--default-pilot",
            "pilot-default",
        )
        self.assert_fatal(result)
        self.assertEqual(os.listdir(existing_dir), [])

        symlink = self.path("link-mapping.json")
        target = self.write("target-mapping.json", "keep\n")
        try:
            os.symlink(target, symlink)
        except OSError:
            symlink = None
        if symlink is not None:
            result = self.run_cli(
                "--backup",
                backup_path,
                "--output",
                symlink,
                "--update",
                "--default-pilot",
                "pilot-default",
            )
            self.assertEqual(result.returncode, 1)
            self.assertTrue(result.stderr.startswith("error: "))
            self.assertNotIn("Traceback", result.stderr)
            with open(target, "r", encoding="utf-8") as handle:
                self.assertEqual(handle.read(), "keep\n")

        if hasattr(os, "geteuid") and os.geteuid() != 0:
            read_only = self.path("read-only-update")
            os.mkdir(read_only)
            existing_path = os.path.join(read_only, "mapping.json")
            with open(existing_path, "w", encoding="utf-8") as handle:
                json.dump(
                    {
                        "defaultPilot": {
                            "key": "pilot-default",
                            "name": "Default",
                        },
                        "airfields": [],
                        "models": [],
                        "batteries": [],
                    },
                    handle,
                )
            before = self.read_bytes(existing_path)
            os.chmod(read_only, 0o555)
            self.addCleanup(os.chmod, read_only, 0o755)
            result = self.run_cli(
                "--backup",
                backup_path,
                "--output",
                existing_path,
                "--update",
                "--default-pilot",
                "pilot-default",
            )
            self.assertEqual(result.returncode, 1)
            self.assertTrue(result.stderr.startswith("error: "))
            self.assertNotIn("Traceback", result.stderr)
            self.assertEqual(self.read_bytes(existing_path), before)
            self.assertEqual(os.listdir(read_only), ["mapping.json"])

    def test_completed_draft_is_accepted_by_converter(self):
        backup = base_backup()
        backup_path = self.write_backup(backup)
        result = self.run_cli(
            "--backup",
            backup_path,
            "--output",
            self.out,
            "--default-pilot",
            "pilot-default",
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        with open(self.out, "r", encoding="utf-8") as handle:
            mapping = json.load(handle)
        for battery in mapping["batteries"]:
            battery["modelKey"] = "model-edge"
        filled = self.write("filled.json", json.dumps(mapping))
        markdown = self.write(
            "log.md",
            "## 2025-01-15\n### Field Alpha\n- 10:00 5min Edge 540\n",
        )
        output_dir = self.path("out")
        convert = subprocess.run(
            [
                sys.executable,
                CONVERTER,
                "--mapping",
                filled,
                "--output-dir",
                output_dir,
                markdown,
            ],
            capture_output=True,
            text=True,
            encoding="utf-8",
            env=ENV,
        )
        self.assertEqual(convert.returncode, 0, convert.stderr)
        with open(
            os.path.join(output_dir, "log.csv"), "r", encoding="utf-8", newline=""
        ) as handle:
            rows = list(csv.reader(handle))
        self.assertEqual(len(rows), 2)
        self.assertEqual(rows[1][1], "pilot-default")
        self.assertEqual(rows[1][2], "field-alpha")
        self.assertEqual(rows[1][3], "model-edge")
        self.assertEqual(rows[1][4], "[]")


if __name__ == "__main__":
    unittest.main()
