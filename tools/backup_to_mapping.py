#!/usr/bin/env python3
"""Create a draft mapping JSON for tools/flight_log_md_convert.py from a FlightLog ADMIN backup.

The tool uses only the Python standard library. It reads one ADMIN version-1 backup, never
contacts FlightLog, never applies changes, and writes only stable keys and display names.
Fill each battery modelKey and review the optional aliases before using the mapping.
"""

import argparse
import json
import os
import re
import sys
import tempfile

FORMAT_VERSION = 1
KEY_MAX_UTF16 = 80
MAX_BACKUP_BYTES = 512 * 1024 * 1024
SURROGATE = re.compile(r"[\ud800-\udfff]")


class ToolError(Exception):
    """A sanitized failure message that never contains backup values."""


class ToolArgumentParser(argparse.ArgumentParser):
    def error(self, message):
        raise ToolError(message)


def utf16_length(text):
    """Length in UTF-16 code units, which is how the Java backend and the converter count keys."""
    return len(text.encode("utf-16-le", "surrogatepass")) // 2


def has_surrogate(text):
    return bool(SURROGATE.search(text))


def read_backup(path):
    try:
        with open(path, "rb") as handle:
            data = handle.read(MAX_BACKUP_BYTES + 1)
    except OSError:
        raise ToolError("backup file is missing or unreadable")
    if len(data) > MAX_BACKUP_BYTES:
        raise ToolError("backup file is larger than the supported maximum")
    try:
        document = json.loads(data.decode("utf-8"))
    except (UnicodeDecodeError, ValueError, RecursionError):
        raise ToolError("backup file is not valid JSON")
    if (
        not isinstance(document, dict)
        or isinstance(document.get("formatVersion"), bool)
        or document.get("formatVersion") != FORMAT_VERSION
    ):
        raise ToolError("backup is not a FlightLog version-1 backup")
    return document


def parse_records(document, collection):
    records = document.get(collection)
    if not isinstance(records, list):
        raise ToolError("backup is missing the " + collection + " collection")
    parsed = []
    seen = set()
    for record in records:
        if not isinstance(record, dict):
            raise ToolError("backup contains a malformed " + collection + " record")
        key = record.get("key")
        name = record.get("name")
        if (
            not isinstance(key, str)
            or not key.strip()
            or not isinstance(name, str)
            or not name.strip()
        ):
            raise ToolError("backup contains a malformed " + collection + " record")
        if has_surrogate(key) or has_surrogate(name):
            raise ToolError("backup contains text that is not valid Unicode")
        if utf16_length(key) > KEY_MAX_UTF16:
            raise ToolError(
                "backup contains a " + collection + " key longer than 80 characters"
            )
        if key in seen:
            raise ToolError("backup contains duplicate " + collection + " keys")
        seen.add(key)
        parsed.append({"key": key, "name": name})
    return parsed


def select_pilot(pilots, selector, option):
    if selector is None:
        if len(pilots) == 1:
            return pilots[0]
        if not pilots:
            raise ToolError("backup contains no pilots")
        raise ToolError("backup contains several pilots; pass " + option)
    by_key = [pilot for pilot in pilots if pilot["key"] == selector]
    if len(by_key) == 1:
        return by_key[0]
    by_name = [pilot for pilot in pilots if pilot["name"] == selector]
    if len(by_name) == 1:
        return by_name[0]
    if len(by_name) > 1:
        raise ToolError(option + " matches more than one pilot name")
    raise ToolError(option + " does not match a backup pilot")


def draft_mapping(document, default_selector, papa_selector):
    pilots = parse_records(document, "pilots")
    airfields = parse_records(document, "airfields")
    models = parse_records(document, "models")
    batteries = parse_records(document, "batteries")
    mapping = {
        "defaultPilot": select_pilot(pilots, default_selector, "--default-pilot")
    }
    if papa_selector is not None:
        mapping["papaPilot"] = select_pilot(pilots, papa_selector, "--papa-pilot")
    mapping["airfields"] = [
        {"key": record["key"], "name": record["name"], "locations": []}
        for record in airfields
    ]
    mapping["models"] = [
        {"key": record["key"], "name": record["name"], "aliases": []}
        for record in models
    ]
    mapping["batteries"] = [
        {"key": record["key"], "name": record["name"], "modelKey": "", "labels": []}
        for record in batteries
    ]
    return mapping


def dump(document):
    try:
        return (
            json.dumps(document, indent=2, ensure_ascii=False, allow_nan=False) + "\n"
        ).encode("utf-8")
    except (UnicodeEncodeError, ValueError, RecursionError):
        raise ToolError(
            "the mapping contains text that cannot be written as UTF-8 JSON; nothing was written"
        )


def write_new_file(path, data):
    """Write a complete file atomically. An existing destination is never overwritten."""
    if os.path.lexists(path):
        raise ToolError("output file already exists; choose another path")
    directory = os.path.dirname(os.path.abspath(path)) or "."
    try:
        descriptor, temporary = tempfile.mkstemp(
            prefix=".backup-to-mapping-", dir=directory
        )
    except OSError:
        raise ToolError("cannot create output file")
    try:
        with os.fdopen(descriptor, "wb") as stream:
            os.fchmod(stream.fileno(), 0o600)
            stream.write(data)
            stream.flush()
            os.fsync(stream.fileno())
        try:
            os.link(temporary, path)
        except FileExistsError:
            raise ToolError("output file already exists; choose another path")
        except OSError:
            raise ToolError("cannot create output file")
    except OSError:
        raise ToolError("cannot create output file")
    finally:
        try:
            os.unlink(temporary)
        except OSError:
            pass


def build_parser():
    parser = ToolArgumentParser(
        prog="backup_to_mapping.py",
        description=(
            "Create a draft mapping JSON for flight_log_md_convert.py from a FlightLog "
            "ADMIN version-1 backup."
        ),
    )
    parser.add_argument(
        "--backup",
        required=True,
        help="FlightLog ADMIN version-1 backup JSON file.",
    )
    parser.add_argument(
        "--output",
        required=True,
        help="New draft mapping JSON file to write.",
    )
    parser.add_argument(
        "--default-pilot",
        help=(
            "Stable pilot key or unique exact pilot display name for defaultPilot. "
            "Optional when the backup contains exactly one pilot."
        ),
    )
    parser.add_argument(
        "--papa-pilot",
        help="Optional stable pilot key or unique exact pilot display name for papaPilot.",
    )
    return parser


def main(argv=None):
    parser = build_parser()
    try:
        args = parser.parse_args(argv)
        document = read_backup(args.backup)
        mapping = draft_mapping(document, args.default_pilot, args.papa_pilot)
        data = dump(mapping)
        write_new_file(args.output, data)
        print(
            "wrote draft mapping: "
            + str(len(mapping["airfields"]))
            + " airfields, "
            + str(len(mapping["models"]))
            + " models, "
            + str(len(mapping["batteries"]))
            + " batteries; set each battery modelKey before converting"
        )
        return 0
    except ToolError as error:
        print("error: " + str(error), file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
