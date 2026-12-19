#!/usr/bin/env python3
"""Convert the legacy batteries.db SQLite database into a version-1 JSON transfer file.

The tool uses only the Python standard library. It never contacts FlightLog, never applies
changes, and writes the output file atomically. Error messages never include input values.
"""

import argparse
import datetime
import json
import os
import pathlib
import sqlite3
import tempfile
import uuid

BATTERY_COLUMNS = (
    "battery_id", "battery_type", "manufacturer", "name", "capacity", "discharge_rate",
    "max_discharge_rate", "cells", "charge_cycles", "date_added", "in_use",
)
CHARGE_COLUMNS = (
    "date", "battery_id", "charge", "begin_voltage_cell1", "begin_voltage_cell2",
    "begin_voltage_cell3", "begin_voltage_cell4", "begin_voltage_cell5", "begin_voltage_cell6",
)
RESISTANCE_COLUMNS = ("date", "battery_id", "cell1", "cell2", "cell3", "cell4", "cell5", "cell6")
LEGACY_TABLES = ("batteries", "charges", "resistance")
MAX_CELLS = 6
UNKNOWN_DATE = "1900-01-01"


class ConverterError(Exception):
    """A sanitized failure message that never contains input values."""


def is_number(value):
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        return False
    if value != value:
        return False
    return value not in (float("inf"), float("-inf"))


def require_number(value, minimum, message):
    if not is_number(value) or value < minimum:
        raise ConverterError(message)
    return value


def require_cell_value(value):
    if not is_number(value) or value <= 0:
        raise ConverterError("a used-cell value is invalid")
    return value


def require_text(value, message):
    if not isinstance(value, str) or not value.strip():
        raise ConverterError(message)
    return value.strip()


def optional_text(value):
    if value is None:
        return None
    if not isinstance(value, str):
        raise ConverterError("a legacy text value is invalid")
    trimmed = value.strip()
    return trimmed or None


def parse_legacy_date(value, required):
    if value is None:
        if required:
            raise ConverterError("a legacy date value is invalid")
        return None
    if not isinstance(value, str) or not value.strip():
        if required:
            raise ConverterError("a legacy date value is invalid")
        return None
    try:
        return datetime.date.fromisoformat(value.strip()).isoformat()
    except ValueError:
        raise ConverterError("a legacy date value is invalid")


def validate_schema(connection):
    tables = sorted(
        row[0]
        for row in connection.execute(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'"
        )
    )
    if tables != list(LEGACY_TABLES):
        raise ConverterError("legacy database schema is unsupported")
    for table, expected in (
        ("batteries", BATTERY_COLUMNS),
        ("charges", CHARGE_COLUMNS),
        ("resistance", RESISTANCE_COLUMNS),
    ):
        columns = [row[1] for row in connection.execute(f"PRAGMA table_info({table})")]
        if len(columns) != len(expected) or set(columns) != set(expected):
            raise ConverterError("legacy database schema is unsupported")


def map_battery(row, key):
    battery_id = require_text(row["battery_id"], "a legacy battery identity is invalid")
    manufacturer = optional_text(row["manufacturer"])
    legacy_name = optional_text(row["name"])
    name_parts = [battery_id]
    if manufacturer:
        name_parts.append(manufacturer)
    if legacy_name:
        name_parts.append(legacy_name)
    name = " ".join(name_parts)
    if len(name) > 120:
        raise ConverterError("a legacy battery name is invalid")
    cells = row["cells"]
    if isinstance(cells, bool) or not isinstance(cells, int) or cells < 1 or cells > MAX_CELLS:
        raise ConverterError("a legacy battery cell count is invalid")
    capacity = require_number(row["capacity"], 0.01, "a battery capacity value is invalid")
    discharge_rate = row["discharge_rate"]
    if discharge_rate is None:
        c_rating = None
    else:
        c_rating = require_number(discharge_rate, 0.01, "a battery rating value is invalid")
    max_discharge = row["max_discharge_rate"]
    if max_discharge is None or max_discharge == -1 or max_discharge == 0:
        max_discharge_c_rating = None
    else:
        max_discharge_c_rating = require_number(
            max_discharge, 0.01, "a battery rating value is invalid"
        )
    cycles = row["charge_cycles"]
    if cycles is None or cycles == -1:
        mapped_cycles = None
    elif isinstance(cycles, bool) or not isinstance(cycles, int) or cycles < 0:
        raise ConverterError("a battery cycle value is invalid")
    else:
        mapped_cycles = cycles
    added = row["date_added"]
    purchase_date = None
    if added is not None and not (isinstance(added, str) and added.strip() == UNKNOWN_DATE):
        purchase_date = parse_legacy_date(added, False)
    status = "RETIRED" if row["in_use"] == 0 else "ACTIVE"
    return {
        "key": key,
        "pilotKeys": [],
        "name": name,
        "cellCount": cells,
        "capacity": capacity,
        "cRating": c_rating,
        "chargeCRating": None,
        "maxDischargeCRating": max_discharge_c_rating,
        "manufacturer": manufacturer,
        "batteryType": optional_text(row["battery_type"]),
        "weightGrams": None,
        "cycles": mapped_cycles,
        "purchaseDate": purchase_date,
        "status": status,
    }


def map_charge(row, battery_key, cells, resistance):
    date = parse_legacy_date(row["date"], True)
    charged_at = f"{date}T00:00:00Z"
    capacity_charged = require_number(row["charge"], 0.01, "a charge capacity value is invalid")
    cell_voltages = [
        require_cell_value(row[f"begin_voltage_cell{index}"]) for index in range(1, cells + 1)
    ]
    cell_resistances = None
    if resistance is not None:
        cell_resistances = [
            require_cell_value(resistance[f"cell{index}"]) for index in range(1, cells + 1)
        ]
    return {
        "key": str(uuid.uuid4()),
        "batteryKey": battery_key,
        "chargedAt": charged_at,
        "capacityCharged": capacity_charged,
        "cellVoltages": cell_voltages,
        "cellResistances": cell_resistances,
    }


def read_resistances(connection):
    resistances = {}
    rows = connection.execute(
        "SELECT date, battery_id, cell1, cell2, cell3, cell4, cell5, cell6 FROM resistance"
    )
    for row in rows:
        date = parse_legacy_date(row["date"], True)
        battery_id = row["battery_id"]
        if not isinstance(battery_id, str) or not battery_id.strip():
            raise ConverterError("a legacy resistance record is invalid")
        identifier = (battery_id, date)
        if identifier in resistances:
            raise ConverterError("legacy resistance records are ambiguous")
        resistances[identifier] = row
    return resistances


def convert(input_path, output_path):
    if not input_path.is_file():
        raise ConverterError("input database file is missing")
    try:
        connection = sqlite3.connect(input_path.resolve().as_uri() + "?mode=ro", uri=True)
    except sqlite3.Error:
        raise ConverterError("input file is not a readable SQLite database")
    try:
        connection.row_factory = sqlite3.Row
        validate_schema(connection)
        result = build_document(connection)
    except sqlite3.Error:
        raise ConverterError("input file is not a valid SQLite database")
    finally:
        connection.close()
    write_atomic(output_path, result)


def build_document(connection):
    battery_keys = {}
    battery_cells = {}
    batteries = []
    rows = connection.execute(
        "SELECT battery_id, battery_type, manufacturer, name, capacity, discharge_rate, "
        "max_discharge_rate, cells, charge_cycles, date_added, in_use FROM batteries "
        "ORDER BY battery_id"
    )
    for row in rows:
        battery_id = row["battery_id"]
        if not isinstance(battery_id, str) or not battery_id.strip() or battery_id in battery_keys:
            raise ConverterError("a legacy battery identity is invalid")
        key = str(uuid.uuid4())
        battery = map_battery(row, key)
        battery_keys[battery_id] = key
        battery_cells[battery_id] = battery["cellCount"]
        batteries.append(battery)
    resistances = read_resistances(connection)
    matched = set()
    charges = []
    charge_rows = connection.execute(
        "SELECT date, battery_id, charge, begin_voltage_cell1, begin_voltage_cell2, "
        "begin_voltage_cell3, begin_voltage_cell4, begin_voltage_cell5, begin_voltage_cell6 "
        "FROM charges ORDER BY battery_id, date"
    )
    for row in charge_rows:
        battery_id = row["battery_id"]
        if battery_id not in battery_keys:
            raise ConverterError("a legacy charge record is invalid")
        date = parse_legacy_date(row["date"], True)
        identifier = (battery_id, date)
        resistance = resistances.get(identifier)
        if resistance is not None:
            matched.add(identifier)
        charges.append(
            map_charge(row, battery_keys[battery_id], battery_cells[battery_id], resistance)
        )
    ignored = len(resistances) - len(matched)
    return {
        "formatVersion": 1,
        "batteries": batteries,
        "charges": charges,
    }, ignored


def write_atomic(output_path, payload):
    document, ignored = payload
    directory = os.path.dirname(os.path.abspath(str(output_path))) or "."
    descriptor = None
    temporary = None
    try:
        descriptor, temporary = tempfile.mkstemp(prefix=".battery-log-convert-", dir=directory)
        with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
            descriptor = None
            json.dump(document, stream, ensure_ascii=False, allow_nan=False, indent=2)
            stream.write("\n")
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, str(output_path))
        temporary = None
    except (OSError, TypeError, ValueError):
        raise ConverterError("output file could not be written")
    finally:
        if descriptor is not None:
            try:
                os.close(descriptor)
            except OSError:
                pass
        if temporary is not None:
            try:
                os.unlink(temporary)
            except OSError:
                pass
    print(
        f"Converted {len(document['batteries'])} batteries and {len(document['charges'])} "
        f"charges; ignored {ignored} unmatched resistance rows."
    )


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="Convert the legacy batteries.db SQLite database into a FlightLog "
        "version-1 JSON battery transfer file."
    )
    parser.add_argument("--input", required=True, type=pathlib.Path,
                        help="Legacy SQLite database file to read")
    parser.add_argument("--output", required=True, type=pathlib.Path,
                        help="New version-1 JSON battery transfer file to write atomically")
    arguments = parser.parse_args(argv)
    try:
        convert(arguments.input, arguments.output)
    except ConverterError as error:
        os.write(2, f"error: {error}\n".encode("utf-8"))
        return 1
    except (sqlite3.Error, OSError, ValueError, TypeError, KeyError, IndexError):
        os.write(2, b"error: legacy database could not be converted\n")
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
