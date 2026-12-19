"""Synthetic tests for tools/battery_log_convert.py."""

import json
import os
import sqlite3
import subprocess
import sys
import tempfile
import unittest
import uuid

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(HERE, "battery_log_convert.py")
SENTINEL = "PRIVATE-SENTINEL-VALUE-42"

BATTERY_SQL = """
CREATE TABLE batteries (
    battery_id TEXT PRIMARY KEY,
    battery_type TEXT,
    manufacturer TEXT,
    name TEXT,
    capacity INTEGER,
    discharge_rate INTEGER,
    max_discharge_rate INTEGER,
    cells INTEGER,
    charge_cycles INTEGER,
    date_added TEXT,
    in_use INTEGER DEFAULT 1
)
"""
CHARGE_SQL = """
CREATE TABLE charges (
    date TEXT,
    battery_id TEXT,
    charge INTEGER,
    begin_voltage_cell1 REAL,
    begin_voltage_cell2 REAL,
    begin_voltage_cell3 REAL,
    begin_voltage_cell4 REAL,
    begin_voltage_cell5 REAL,
    begin_voltage_cell6 REAL
)
"""
RESISTANCE_SQL = """
CREATE TABLE resistance (
    date TEXT,
    battery_id TEXT,
    cell1 INTEGER,
    cell2 INTEGER,
    cell3 INTEGER,
    cell4 INTEGER,
    cell5 INTEGER,
    cell6 INTEGER
)
"""


def add_battery(connection, battery_id, **overrides):
    values = {
        "battery_id": battery_id,
        "battery_type": "LiPo",
        "manufacturer": "Maker",
        "name": "Pack",
        "capacity": 2200,
        "discharge_rate": 25,
        "max_discharge_rate": 50,
        "cells": 2,
        "charge_cycles": 0,
        "date_added": "2025-01-02",
        "in_use": 1,
    }
    values.update(overrides)
    placeholders = ", ".join("?" for _ in values)
    connection.execute(
        f"INSERT INTO batteries ({', '.join(values)}) VALUES ({placeholders})",
        tuple(values.values()),
    )


def add_charge(connection, date, battery_id, charge, voltages):
    values = {
        "date": date,
        "battery_id": battery_id,
        "charge": charge,
        "begin_voltage_cell1": None,
        "begin_voltage_cell2": None,
        "begin_voltage_cell3": None,
        "begin_voltage_cell4": None,
        "begin_voltage_cell5": None,
        "begin_voltage_cell6": None,
    }
    for index, voltage in enumerate(voltages, start=1):
        values[f"begin_voltage_cell{index}"] = voltage
    placeholders = ", ".join("?" for _ in values)
    connection.execute(
        f"INSERT INTO charges ({', '.join(values)}) VALUES ({placeholders})",
        tuple(values.values()),
    )


def add_resistance(connection, date, battery_id, cells):
    values = {"date": date, "battery_id": battery_id}
    for index in range(1, 7):
        values[f"cell{index}"] = cells[index - 1] if index <= len(cells) else 0
    placeholders = ", ".join("?" for _ in values)
    connection.execute(
        f"INSERT INTO resistance ({', '.join(values)}) VALUES ({placeholders})",
        tuple(values.values()),
    )


class ConverterTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.mkdtemp(prefix="battery-log-convert-test-")

    def tearDown(self):
        for name in os.listdir(self.directory):
            os.unlink(os.path.join(self.directory, name))
        os.rmdir(self.directory)

    def path(self, name):
        return os.path.join(self.directory, name)

    def create_database(self, name="legacy.db", extra_schema=None):
        database = self.path(name)
        connection = sqlite3.connect(database)
        try:
            connection.execute(BATTERY_SQL)
            connection.execute(CHARGE_SQL)
            connection.execute(RESISTANCE_SQL)
            if extra_schema:
                for statement in extra_schema:
                    connection.execute(statement)
            connection.commit()
        finally:
            connection.close()
        return database

    def run_tool(self, *arguments):
        return subprocess.run(
            [sys.executable, SCRIPT, *map(str, arguments)],
            capture_output=True,
            text=True,
            timeout=60,
        )

    def assert_failure(self, result, output_path):
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        self.assertTrue(result.stderr.startswith("error: "), result.stderr)
        self.assertNotIn("Traceback", result.stderr)
        self.assertEqual("", result.stdout)
        self.assertFalse(os.path.exists(output_path))

    def test_exact_mapping_attachment_and_summary(self):
        database = self.create_database()
        connection = sqlite3.connect(database)
        add_battery(connection, "b1", name=" Pack ", manufacturer=" Maker ", max_discharge_rate=-1,
                    charge_cycles=7, date_added="2025-01-02", in_use=1)
        add_battery(connection, "b2", name="", battery_type="  ", manufacturer=None,
                    max_discharge_rate=0, charge_cycles=-1, date_added="1900-01-01", in_use=0)
        add_battery(connection, "b3", name=" Positive ", max_discharge_rate=50, in_use=1)
        add_charge(connection, "2025-01-03", "b1", 1200, [3.8, 3.9])
        add_charge(connection, "2025-01-04", "b1", 500, [3.7, 3.8])
        add_charge(connection, "2025-01-05", "b2", 300, [3.6, 3.7])
        add_resistance(connection, "2025-01-03", "b1", [12, 13, 0])
        add_resistance(connection, "2030-01-01", "b1", [1, 1])
        add_resistance(connection, "2025-01-01", "b2", [5, 5])
        connection.commit()
        connection.close()
        output = self.path("transferred.json")
        result = self.run_tool("--input", database, "--output", output)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("ignored 2 unmatched resistance rows", result.stdout)
        with open(output, encoding="utf-8") as stream:
            document = json.load(stream)
        self.assertEqual(["formatVersion", "batteries", "charges"], list(document))
        self.assertEqual(1, document["formatVersion"])
        self.assertEqual({"formatVersion", "batteries", "charges"}, set(document))
        batteries = {record["name"].split(" ", 1)[0]: record for record in document["batteries"]}
        first = batteries["b1"]
        self.assertEqual("b1 Maker Pack", first["name"])
        self.assertEqual([], first["pilotKeys"])
        self.assertEqual(2, first["cellCount"])
        self.assertEqual(2200, first["capacity"])
        self.assertEqual(25, first["cRating"])
        self.assertIsNone(first["chargeCRating"])
        self.assertIsNone(first["maxDischargeCRating"])
        self.assertEqual("Maker", first["manufacturer"])
        self.assertEqual("LiPo", first["batteryType"])
        self.assertIsNone(first["weightGrams"])
        self.assertEqual(7, first["cycles"])
        self.assertEqual("2025-01-02", first["purchaseDate"])
        self.assertEqual("ACTIVE", first["status"])
        second = batteries["b2"]
        self.assertEqual("b2", second["name"])
        self.assertIsNone(second["manufacturer"])
        self.assertIsNone(second["batteryType"])
        self.assertIsNone(second["maxDischargeCRating"])
        self.assertIsNone(second["cycles"])
        self.assertIsNone(second["purchaseDate"])
        self.assertEqual("RETIRED", second["status"])
        third = batteries["b3"]
        self.assertEqual("b3 Maker Positive", third["name"])
        self.assertEqual(25, third["cRating"])
        self.assertEqual(50, third["maxDischargeCRating"])
        self.assertEqual(
            {"key", "pilotKeys", "name", "cellCount", "capacity", "cRating", "chargeCRating",
             "maxDischargeCRating", "manufacturer", "batteryType", "weightGrams", "cycles",
             "purchaseDate", "status"},
            set(first),
        )
        self.assertEqual(3, len(document["charges"]))
        keys = [record["key"] for record in document["batteries"] + document["charges"]]
        self.assertEqual(len(keys), len(set(keys)))
        for key in keys:
            uuid.UUID(key)
        for charge in document["charges"]:
            self.assertEqual(
                {"key", "batteryKey", "chargedAt", "capacityCharged", "cellVoltages",
                 "cellResistances"},
                set(charge),
            )
        first_battery_key = first["key"]
        attached = [c for c in document["charges"] if c["batteryKey"] == first_battery_key]
        by_time = {c["chargedAt"]: c for c in attached}
        self.assertEqual("2025-01-03T00:00:00Z", attached[0]["chargedAt"] if attached[0]["chargedAt"] < attached[1]["chargedAt"] else attached[1]["chargedAt"])
        self.assertEqual(1200, by_time["2025-01-03T00:00:00Z"]["capacityCharged"])
        self.assertEqual([3.8, 3.9], by_time["2025-01-03T00:00:00Z"]["cellVoltages"])
        self.assertEqual([12, 13], by_time["2025-01-03T00:00:00Z"]["cellResistances"])
        self.assertIsNone(by_time["2025-01-04T00:00:00Z"]["cellResistances"])
        self.assertEqual([], [name for name in os.listdir(self.directory) if name.startswith(".")])

    def test_name_includes_manufacturer_and_omits_blank_parts(self):
        database = self.create_database()
        connection = sqlite3.connect(database)
        add_battery(connection, "3s1300#1", manufacturer="SLS", name="Quantum 30C")
        add_battery(connection, "id2", manufacturer=" ", name="No Maker")
        add_battery(connection, "id3", manufacturer="Maker", name=None)
        connection.commit()
        connection.close()
        output = self.path("names.json")
        result = self.run_tool("--input", database, "--output", output)
        self.assertEqual(0, result.returncode, result.stderr)
        with open(output, encoding="utf-8") as stream:
            document = json.load(stream)
        names = {record["name"].split(" ", 1)[0]: record["name"] for record in document["batteries"]}
        self.assertEqual("3s1300#1 SLS Quantum 30C", names["3s1300#1"])
        self.assertEqual("id2 No Maker", names["id2"])
        self.assertEqual("id3 Maker", names["id3"])

    def test_invalid_values_fail_atomically_without_echoing_input(self):
        cases = [
            ("capacity", lambda c: add_battery(c, SENTINEL, capacity=0)),
            ("voltage", lambda c: (add_battery(c, SENTINEL), add_charge(c, "2025-01-03", SENTINEL, 100, [None]))),
            ("resistance", lambda c: (add_battery(c, SENTINEL), add_charge(c, "2025-01-03", SENTINEL, 100, [3.8, 3.9]), add_resistance(c, "2025-01-03", SENTINEL, [0, 1]))),
            ("charge", lambda c: (add_battery(c, SENTINEL), add_charge(c, "2025-01-03", SENTINEL, 0, [3.8, 3.9]))),
        ]
        for name, populate in cases:
            database = self.create_database(name + ".db")
            connection = sqlite3.connect(database)
            populate(connection)
            connection.commit()
            connection.close()
            output = self.path(name + ".json")
            with open(output, "w", encoding="utf-8") as stream:
                stream.write("existing")
            result = self.run_tool("--input", database, "--output", output)
            self.assertEqual(1, result.returncode, name)
            self.assertTrue(result.stderr.startswith("error: "), result.stderr)
            self.assertNotIn("Traceback", result.stderr)
            self.assertNotIn(SENTINEL, result.stdout + result.stderr)
            with open(output, encoding="utf-8") as stream:
                self.assertEqual("existing", stream.read())
            self.assertEqual([], [entry for entry in os.listdir(self.directory) if entry.startswith(".battery")])
            os.unlink(database)
            os.unlink(output)

    def test_missing_corrupt_and_unsupported_inputs_fail_without_output(self):
        missing_output = self.path("missing.json")
        result = self.run_tool("--input", self.path("missing.db"), "--output", missing_output)
        self.assert_failure(result, missing_output)

        corrupt = self.path("corrupt.db")
        with open(corrupt, "wb") as stream:
            stream.write(b"not a sqlite database " + SENTINEL.encode())
        corrupt_output = self.path("corrupt.json")
        result = self.run_tool("--input", corrupt, "--output", corrupt_output)
        self.assert_failure(result, corrupt_output)
        self.assertNotIn(SENTINEL, result.stdout + result.stderr)

        unsupported = self.create_database("unsupported.db", extra_schema=["ALTER TABLE batteries ADD COLUMN extra TEXT"])
        unsupported_output = self.path("unsupported.json")
        result = self.run_tool("--input", unsupported, "--output", unsupported_output)
        self.assert_failure(result, unsupported_output)

        unsupported_missing = self.path("missing-table.db")
        connection = sqlite3.connect(unsupported_missing)
        connection.execute(BATTERY_SQL)
        connection.commit()
        connection.close()
        missing_table_output = self.path("missing-table.json")
        result = self.run_tool("--input", unsupported_missing, "--output", missing_table_output)
        self.assert_failure(result, missing_table_output)

        no_parent_output = self.path("absent-dir") + "/out.json"
        valid = self.create_database("valid.db")
        result = self.run_tool("--input", valid, "--output", no_parent_output)
        self.assertEqual(1, result.returncode)
        self.assertTrue(result.stderr.startswith("error: "), result.stderr)
        self.assertFalse(os.path.exists(no_parent_output))

    def test_help_documents_input_and_output(self):
        result = self.run_tool("--help")
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("--input", result.stdout)
        self.assertIn("--output", result.stdout)


if __name__ == "__main__":
    unittest.main()
