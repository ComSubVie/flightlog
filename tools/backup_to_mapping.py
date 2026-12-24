#!/usr/bin/env python3
"""Create a draft mapping JSON for tools/flight_log_md_convert.py from a FlightLog ADMIN backup.

The tool uses only the Python standard library. It reads one ADMIN version-1 backup, never
contacts FlightLog, never applies changes, and writes only stable keys and display names.
Fill the battery modelKey or modelKeys for batteries you want to map and review the optional aliases before using the mapping.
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
MAX_MAPPING_BYTES = 64 * 1024 * 1024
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


def fresh_entry(record, collection):
    if collection == "airfields":
        return {"key": record["key"], "name": record["name"], "locations": []}
    if collection == "models":
        return {"key": record["key"], "name": record["name"], "aliases": []}
    return {
        "key": record["key"],
        "name": record["name"],
        "modelKey": "",
        "labels": [],
    }


def draft_mapping(document, default_selector, papa_selector):
    pilots = parse_records(document, "pilots")
    mapping = {
        "defaultPilot": select_pilot(pilots, default_selector, "--default-pilot")
    }
    if papa_selector is not None:
        mapping["papaPilot"] = select_pilot(pilots, papa_selector, "--papa-pilot")
    for collection in ("airfields", "models", "batteries"):
        mapping[collection] = [
            fresh_entry(record, collection)
            for record in parse_records(document, collection)
        ]
    return mapping


def read_existing_mapping(path):
    try:
        with open(path, "rb") as handle:
            data = handle.read(MAX_MAPPING_BYTES + 1)
    except OSError:
        raise ToolError("existing mapping file is missing or unreadable")
    if len(data) > MAX_MAPPING_BYTES:
        raise ToolError("existing mapping file is larger than the supported maximum")
    try:
        document = json.loads(data.decode("utf-8"))
    except (UnicodeDecodeError, ValueError, RecursionError):
        raise ToolError("existing mapping is not valid JSON")
    if not isinstance(document, dict):
        raise ToolError("existing mapping is not a JSON object")
    for pilot_field in ("defaultPilot", "papaPilot"):
        if pilot_field in document:
            pilot = document[pilot_field]
            if (
                not isinstance(pilot, dict)
                or not isinstance(pilot.get("key"), str)
                or not pilot["key"].strip()
                or not isinstance(pilot.get("name"), str)
                or not pilot["name"].strip()
            ):
                raise ToolError("existing mapping has a malformed " + pilot_field)
    for collection, alias_field in (
        ("airfields", "locations"),
        ("models", "aliases"),
        ("batteries", "labels"),
    ):
        if collection not in document:
            continue
        records = document[collection]
        if not isinstance(records, list):
            raise ToolError("existing mapping " + collection + " must be a JSON array")
        seen = set()
        for record in records:
            if (
                not isinstance(record, dict)
                or not isinstance(record.get("key"), str)
                or not record["key"].strip()
                or not isinstance(record.get("name"), str)
                or not record["name"].strip()
            ):
                raise ToolError(
                    "existing mapping contains a malformed " + collection + " record"
                )
            if record["key"] in seen:
                raise ToolError(
                    "existing mapping contains duplicate " + collection + " keys"
                )
            seen.add(record["key"])
            if alias_field in record:
                aliases = record[alias_field]
                if not isinstance(aliases, list) or any(
                    not isinstance(alias, str) for alias in aliases
                ):
                    raise ToolError(
                        "existing mapping " + alias_field + " must be a string array"
                    )
            if collection == "batteries":
                if "modelKey" in record and not isinstance(record["modelKey"], str):
                    raise ToolError("existing mapping battery modelKey must be a string")
                if "modelKeys" in record:
                    model_keys = record["modelKeys"]
                    if not isinstance(model_keys, list) or any(
                        not isinstance(key, str) for key in model_keys
                    ):
                        raise ToolError(
                            "existing mapping battery modelKeys must be a string array"
                        )
    return document


def merge_entry(existing_entry, backup_entry, collection):
    merged = dict(existing_entry)
    merged["name"] = backup_entry["name"]
    if collection == "airfields":
        merged.setdefault("locations", [])
    elif collection == "models":
        merged.setdefault("aliases", [])
    else:
        if "modelKeys" not in merged:
            merged.setdefault("modelKey", "")
        merged.setdefault("labels", [])
    return merged


def merge_collection(existing_records, backup_records, collection):
    backup_by_key = {record["key"]: record for record in backup_records}
    existing_keys = set()
    merged = []
    for record in existing_records:
        existing_keys.add(record["key"])
        if record["key"] in backup_by_key:
            merged.append(
                merge_entry(record, backup_by_key[record["key"]], collection)
            )
        else:
            merged.append(dict(record))
    for record in backup_records:
        if record["key"] not in existing_keys:
            merged.append(fresh_entry(record, collection))
    return merged


def update_mapping(document, existing, default_selector, papa_selector):
    pilots = parse_records(document, "pilots")
    backup_pilots = {pilot["key"]: pilot for pilot in pilots}

    def refreshed_pilot(existing_pilot):
        pilot = dict(existing_pilot)
        backup_pilot = backup_pilots.get(pilot["key"])
        if backup_pilot is not None:
            pilot["name"] = backup_pilot["name"]
        return pilot

    if default_selector is not None:
        default_pilot = select_pilot(pilots, default_selector, "--default-pilot")
    elif "defaultPilot" in existing:
        default_pilot = refreshed_pilot(existing["defaultPilot"])
    else:
        default_pilot = select_pilot(pilots, None, "--default-pilot")
    mapping = {"defaultPilot": default_pilot}
    if papa_selector is not None:
        mapping["papaPilot"] = select_pilot(pilots, papa_selector, "--papa-pilot")
    elif "papaPilot" in existing:
        mapping["papaPilot"] = refreshed_pilot(existing["papaPilot"])
    for collection in ("airfields", "models", "batteries"):
        mapping[collection] = merge_collection(
            existing.get(collection, []),
            parse_records(document, collection),
            collection,
        )
    for key, value in existing.items():
        if key not in mapping:
            mapping[key] = value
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


def write_updated_file(path, data):
    """Replace an existing complete file atomically with mode 0600."""
    directory = os.path.dirname(os.path.abspath(path)) or "."
    descriptor = None
    temporary = None
    try:
        descriptor, temporary = tempfile.mkstemp(
            prefix=".backup-to-mapping-", dir=directory
        )
        with os.fdopen(descriptor, "wb") as stream:
            descriptor = None
            os.fchmod(stream.fileno(), 0o600)
            stream.write(data)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, path)
        temporary = None
    except OSError:
        raise ToolError("cannot update output file")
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
    parser.add_argument(
        "--update",
        action="store_true",
        help=(
            "Update an existing mapping file, preserving manual aliases, labels, "
            "battery model keys, and unrelated entries. Creates a new draft when "
            "the output file does not exist."
        ),
    )
    return parser


def main(argv=None):
    parser = build_parser()
    try:
        args = parser.parse_args(argv)
        document = read_backup(args.backup)
        existing = None
        if args.update and os.path.lexists(args.output):
            if os.path.islink(args.output) or not os.path.isfile(args.output):
                raise ToolError("output file is not a regular file")
            existing = read_existing_mapping(args.output)
        if existing is not None:
            mapping = update_mapping(
                document, existing, args.default_pilot, args.papa_pilot
            )
            action = "updated mapping"
        else:
            mapping = draft_mapping(document, args.default_pilot, args.papa_pilot)
            action = "wrote draft mapping"
        data = dump(mapping)
        if existing is not None:
            write_updated_file(args.output, data)
        else:
            write_new_file(args.output, data)
        print(
            action
            + ": "
            + str(len(mapping["airfields"]))
            + " airfields, "
            + str(len(mapping["models"]))
            + " models, "
            + str(len(mapping["batteries"]))
            + " batteries; assign modelKey or modelKeys to the batteries you want to map"
        )
        return 0
    except ToolError as error:
        print("error: " + str(error), file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
