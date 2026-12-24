#!/usr/bin/env python3
"""Convert Markdown flight logs into FlightLog flight-history CSV files and summaries.

The tool uses only the Python standard library. It never contacts FlightLog, never applies
changes, applies the documented FlightLog CSV text protection, and writes outputs only after
all inputs and mapping data are valid.
"""

import argparse
import csv
import datetime
import io
import json
import os
import re
import sys
import tempfile
import unicodedata
import uuid
from dataclasses import dataclass
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

HEADERS = (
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
)
KEY_MAX_UTF16 = 80
EVENT_MAX_UTF16 = 2000
DURATION_MAX_SECONDS = 2147483647
FLIGHT_KEY_NAMESPACE = uuid.UUID("2b6f2e1c-6c55-4e6f-9d0f-1f2f5a4e8c7d")

COORDINATE_SUFFIX = re.compile(
    r"\s*\(\s*[+-]?\d+(?:\.\d+)?\s*,\s*[+-]?\d+(?:\.\d+)?\s*\)\s*$"
)
HEADING = re.compile(r"^(#{1,6})(?:\s+(.*))?$")
DATE_LIKE = re.compile(r"^(\d{4})-(\d{1,2})-(\d{1,2})$")
LIST_ITEM = re.compile(r"^\s*(?:[-*+]|\d+[.)])\s+(.*)$")
RANGE_ITEM = re.compile(
    r"^(\d{1,2})[:;](\d{1,2})\s*-\s*(\d{1,2})[:;](\d{1,2})(?:\s+(.*))?$"
)
DURATION_ITEM = re.compile(
    r"^(\d{1,2})[:;](\d{1,2})\s+(\S+)(?:\s+(.*))?$"
)
MINUTES_DURATION = re.compile(r"^(\d+)min$", re.IGNORECASE)
CLOCK_DURATION = re.compile(r"^(\d+):(\d{1,2})(?:min)?$", re.IGNORECASE)
LEADING_SEPARATOR = re.compile(r"^(?:[-–—](?:\s+|$))+")
SEPARATOR = re.compile(r"\s+[-–—]\s+")
PAPA_TOKEN = re.compile(r"(?<!\w)papa(?!\w)", re.IGNORECASE)
BATTERY_ID_TOKEN = re.compile(
    r"#[1-6](?![0-9A-Za-z])|(?<![0-9A-Za-z])[34]s(?![0-9A-Za-z])",
    re.IGNORECASE,
)
BATTERY_ID_SUFFIX = re.compile(
    r"^(?:#[1-6](?![0-9A-Za-z])|[34]s(?![0-9A-Za-z]))\s*",
    re.IGNORECASE,
)
CRASH_MARKER = re.compile(
    r"(?<![0-9A-Za-z])(?:xxx|crash)(?![0-9A-Za-z])", re.IGNORECASE
)


class ToolError(Exception):
    """A sanitized failure message."""


@dataclass(frozen=True)
class Pilot:
    key: str
    name: str


@dataclass(frozen=True)
class Airfield:
    key: str
    name: str
    aliases: tuple


@dataclass(frozen=True)
class ModelEntry:
    key: str
    name: str
    aliases: tuple


@dataclass(frozen=True)
class BatteryEntry:
    key: str
    name: str
    model_keys: tuple
    aliases: tuple


@dataclass(frozen=True)
class MappingData:
    default_pilot: Pilot
    papa_pilot: object
    airfields: tuple
    models: tuple
    batteries: tuple
    airfield_by_alias: dict
    model_matchers: tuple
    batteries_by_model: dict


@dataclass
class DetailsOutcome:
    status: str
    pilot: object = None
    model: object = None
    raw_model: object = None
    battery_keys: tuple = ()
    battery_names: tuple = ()
    event: str = ""
    event_is_null: bool = True
    unmapped_batteries: tuple = ()


def utf16_length(text):
    return len(text.encode("utf-16-le")) // 2


def normalize_space(text):
    return " ".join(unicodedata.normalize("NFC", text).split())


def normalize_location(text):
    normalized = normalize_space(text)
    normalized = COORDINATE_SUFFIX.sub("", normalized)
    return normalize_space(normalized)


def require_object(value, message):
    if not isinstance(value, dict):
        raise ToolError(message)
    return value


def require_list(value, message):
    if not isinstance(value, list):
        raise ToolError(message)
    return value


def require_text(value, message):
    if not isinstance(value, str) or not value.strip():
        raise ToolError(message)
    return value


def require_key(value, message):
    key = require_text(value, message)
    if utf16_length(key) > KEY_MAX_UTF16:
        raise ToolError("mapping key exceeds 80 characters")
    return key


def optional_alias_list(entry, name, message):
    if name not in entry:
        return []
    value = require_list(entry[name], message)
    aliases = []
    for item in value:
        if not isinstance(item, str):
            raise ToolError(message)
        normalized = normalize_space(item)
        if not normalized:
            raise ToolError(message)
        aliases.append(normalized)
    return aliases


def parse_pilot(value, message):
    obj = require_object(value, message)
    if "key" not in obj or "name" not in obj:
        raise ToolError(message)
    return Pilot(require_key(obj["key"], message), require_text(obj["name"], message))


def require_property(entry, name, message):
    if name not in entry:
        raise ToolError(message)
    return entry[name]


def parse_airfield(entry):
    obj = require_object(entry, "airfield entry must be an object")
    message = "airfield entry is missing required properties"
    key = require_key(require_property(obj, "key", message), "airfield key is invalid")
    name = require_text(require_property(obj, "name", message), "airfield name is invalid")
    aliases = optional_alias_list(
        obj, "locations", "airfield locations must be a string array"
    )
    return Airfield(key, name, tuple([normalize_space(name)] + aliases))


def parse_model(entry):
    obj = require_object(entry, "model entry must be an object")
    message = "model entry is missing required properties"
    key = require_key(require_property(obj, "key", message), "model key is invalid")
    name = require_text(require_property(obj, "name", message), "model name is invalid")
    aliases = optional_alias_list(obj, "aliases", "model aliases must be a string array")
    return ModelEntry(key, name, tuple([normalize_space(name)] + aliases))


def parse_battery(entry, model_keys):
    obj = require_object(entry, "battery entry must be an object")
    has_model_key = "modelKey" in obj
    has_model_keys = "modelKeys" in obj
    if has_model_key == has_model_keys:
        raise ToolError("battery entry must have exactly one of modelKey or modelKeys")
    if has_model_key:
        raw_model_key = obj["modelKey"]
        if not isinstance(raw_model_key, str):
            raise ToolError("battery modelKey is invalid")
        if not raw_model_key.strip():
            return None
    message = "battery entry is missing required properties"
    key = require_key(require_property(obj, "key", message), "battery key is invalid")
    name = require_text(require_property(obj, "name", message), "battery name is invalid")
    if has_model_key:
        model_key = require_text(raw_model_key, "battery modelKey is invalid")
        if model_key not in model_keys:
            raise ToolError("battery modelKey is unresolved")
        parsed_model_keys = (model_key,)
    else:
        raw_model_keys = require_list(
            obj["modelKeys"], "battery modelKeys must be a string array"
        )
        if not raw_model_keys:
            raise ToolError("battery modelKeys must contain at least one model key")
        parsed_model_keys = tuple(
            require_text(item, "battery modelKeys must be a string array")
            for item in raw_model_keys
        )
        if len(set(parsed_model_keys)) != len(parsed_model_keys):
            raise ToolError("battery modelKeys must be unique")
        for model_key in parsed_model_keys:
            if model_key not in model_keys:
                raise ToolError("battery modelKey is unresolved")
    labels = optional_alias_list(
        obj, "labels", "battery labels must be a string array"
    )
    return BatteryEntry(
        key, name, parsed_model_keys, tuple([normalize_space(name)] + labels)
    )


def check_unique_keys(entries, kind):
    seen = set()
    for entry in entries:
        if entry.key in seen:
            raise ToolError("duplicate " + kind + " key")
        seen.add(entry.key)


def check_unique_aliases(entries, kind):
    seen = {}
    for index, entry in enumerate(entries):
        for alias in entry.aliases:
            folded = alias.casefold()
            if folded in seen and seen[folded] != index:
                raise ToolError("duplicate " + kind + " alias: " + alias)
            seen[folded] = index


def check_unique_battery_aliases(batteries):
    seen = {}
    for battery in batteries:
        for model_key in battery.model_keys:
            for alias in battery.aliases:
                key = (model_key, alias.casefold())
                if key in seen and seen[key] != battery.key:
                    raise ToolError("duplicate battery alias: " + alias)
                seen[key] = battery.key


def parse_entry_list(root, property_name, parser, required):
    if property_name not in root:
        if required:
            raise ToolError("mapping is missing required property: " + property_name)
        return []
    items = require_list(
        root[property_name], property_name + " must be a JSON array"
    )
    return [parser(item) for item in items]


def load_mapping(path):
    try:
        with open(path, "r", encoding="utf-8") as handle:
            text = handle.read()
    except UnicodeDecodeError:
        raise ToolError("mapping file is not valid UTF-8")
    except OSError:
        raise ToolError("mapping file is missing or unreadable")
    try:
        root = json.loads(text)
    except (json.JSONDecodeError, ValueError):
        raise ToolError("mapping file is not valid JSON")
    root = require_object(root, "mapping must be a JSON object")
    for property_name in ("defaultPilot", "airfields", "models"):
        if property_name not in root:
            raise ToolError("mapping is missing required property: " + property_name)
    default_pilot = parse_pilot(
        root["defaultPilot"], "defaultPilot must have nonblank key and name"
    )
    papa_pilot = None
    if "papaPilot" in root:
        papa_pilot = parse_pilot(
            root["papaPilot"], "papaPilot must have nonblank key and name"
        )
    airfields = parse_entry_list(root, "airfields", parse_airfield, True)
    models = parse_entry_list(root, "models", parse_model, True)
    check_unique_keys(airfields, "airfield")
    check_unique_keys(models, "model")
    check_unique_aliases(airfields, "airfield")
    check_unique_aliases(models, "model")
    model_keys = {model.key for model in models}
    batteries = [
        battery
        for battery in parse_entry_list(
            root,
            "batteries",
            lambda entry: parse_battery(entry, model_keys),
            False,
        )
        if battery is not None
    ]
    check_unique_keys(batteries, "battery")
    check_unique_battery_aliases(batteries)

    airfield_by_alias = {}
    for airfield in airfields:
        for alias in airfield.aliases:
            airfield_by_alias[alias.casefold()] = airfield

    model_matchers = []
    for model in models:
        for alias in model.aliases:
            model_matchers.append((alias, alias.casefold(), model))
    model_matchers.sort(key=lambda item: (-len(item[0]), item[1], item[2].key))

    batteries_by_model = {}
    for battery in batteries:
        for model_key in battery.model_keys:
            group = batteries_by_model.setdefault(model_key, [])
            for alias in battery.aliases:
                group.append((alias, alias.casefold(), battery))
    for group in batteries_by_model.values():
        group.sort(key=lambda item: (-len(item[0]), item[1], item[2].key))

    return MappingData(
        default_pilot,
        papa_pilot,
        tuple(airfields),
        tuple(models),
        tuple(batteries),
        airfield_by_alias,
        tuple(model_matchers),
        {key: tuple(value) for key, value in batteries_by_model.items()},
    )


def parse_clock(hour_text, minute_text):
    hour = int(hour_text)
    minute = int(minute_text)
    if hour < 0 or hour > 23 or minute < 0 or minute > 59:
        return None
    return hour, minute


def parse_duration_token(token):
    match = MINUTES_DURATION.fullmatch(token)
    if match:
        return int(match.group(1)) * 60
    match = CLOCK_DURATION.fullmatch(token)
    if match:
        minutes = int(match.group(1))
        seconds = int(match.group(2))
        if seconds > 59:
            return None
        return minutes * 60 + seconds
    return None


def parse_list_item(content):
    stripped = content.strip()
    match = RANGE_ITEM.fullmatch(stripped)
    if match:
        start = parse_clock(match.group(1), match.group(2))
        end = parse_clock(match.group(3), match.group(4))
        if start is None or end is None:
            return None, "unparseable time or duration"
        difference = ((end[0] * 60 + end[1]) - (start[0] * 60 + start[1])) * 60
        if difference < 0:
            return None, "negative time range"
        if difference == 0:
            return None, "zero duration"
        if difference > DURATION_MAX_SECONDS:
            return None, "unparseable time or duration"
        return (start, difference, match.group(5) or ""), None
    match = DURATION_ITEM.fullmatch(stripped)
    if match:
        start = parse_clock(match.group(1), match.group(2))
        if start is None:
            return None, "unparseable time or duration"
        duration = parse_duration_token(match.group(3))
        if duration is None or duration > DURATION_MAX_SECONDS:
            return None, "unparseable time or duration"
        if duration == 0:
            return None, "zero duration"
        return (start, duration, match.group(4) or ""), None
    return None, "unparseable time or duration"


def to_utc(local_date, hour, minute, zone):
    naive = datetime.datetime(
        local_date.year, local_date.month, local_date.day, hour, minute
    )
    local = naive.replace(tzinfo=zone, fold=0)
    utc = local.astimezone(datetime.timezone.utc)
    if utc.astimezone(zone).replace(tzinfo=None) != naive:
        return None
    return utc


def casefold_prefix_length(text, target):
    total = 0
    for index, character in enumerate(text):
        folded = character.casefold()
        if total + len(folded) > len(target):
            return None
        total += len(folded)
        if total == len(target):
            return index + 1
    return None


def match_model_prefix(text, matchers):
    folded_text = text.casefold()
    for alias, folded_alias, model in matchers:
        if not folded_text.startswith(folded_alias):
            continue
        cut = len(alias)
        if text[:cut].casefold() != folded_alias:
            cut = casefold_prefix_length(text, folded_alias)
        if cut is not None:
            return model, normalize_space(text[cut:])
    return None


def match_batteries(text, candidates):
    if not text or not candidates:
        return [], [], text
    keys = []
    names = []
    seen = set()
    remaining = []
    index = 0
    while index < len(text):
        matched = None
        matched_length = 0
        for alias, folded_alias, battery in candidates:
            length = len(alias)
            if (
                index + length <= len(text)
                and text[index:index + length].casefold() == folded_alias
            ):
                matched = battery
                matched_length = length
                break
        if matched is not None:
            if matched.key not in seen:
                seen.add(matched.key)
                keys.append(matched.key)
                names.append(matched.name)
            index += matched_length
        else:
            remaining.append(text[index])
            index += 1
    return keys, names, normalize_space("".join(remaining))


def clean_model_text(text):
    cleaned = BATTERY_ID_TOKEN.sub(" ", text)
    cleaned = CRASH_MARKER.sub(" ", cleaned)
    return normalize_space(cleaned)


def split_battery_id_suffix(text):
    tokens = []
    remaining = text.lstrip()
    while True:
        match = BATTERY_ID_SUFFIX.match(remaining)
        if match is None:
            break
        tokens.append(match.group(0).strip())
        remaining = remaining[match.end():]
    return tokens, normalize_space(remaining)


def process_details(raw_details, mapping):
    text = unicodedata.normalize("NFC", raw_details or "").strip()
    text = LEADING_SEPARATOR.sub("", text)
    text = normalize_space(text)
    segments = [normalize_space(part) for part in SEPARATOR.split(text)]
    segments = [part for part in segments if part]

    has_papa = any(PAPA_TOKEN.search(part) for part in segments)
    if has_papa and mapping.papa_pilot is None:
        return DetailsOutcome(status="papa_missing")
    pilot = mapping.papa_pilot if has_papa else mapping.default_pilot
    if has_papa:
        cleaned_segments = []
        for part in segments:
            cleaned = normalize_space(PAPA_TOKEN.sub(" ", part))
            if cleaned:
                cleaned_segments.append(cleaned)
        segments = cleaned_segments

    if not segments:
        return DetailsOutcome(status="unmapped_model")
    normalized_text = " ".join(segments)
    matched = match_model_prefix(normalized_text, mapping.model_matchers)
    if matched is None:
        raw_model = clean_model_text(segments[0])
        return DetailsOutcome(status="unmapped_model", raw_model=raw_model or None)
    model, remainder = matched
    battery_keys, battery_names, remainder = match_batteries(
        remainder, mapping.batteries_by_model.get(model.key, ())
    )
    unmatched_batteries, remainder = split_battery_id_suffix(remainder)
    if CRASH_MARKER.search(remainder):
        event_text = "crash"
    else:
        event_text = normalize_space(remainder)
    if utf16_length(event_text) > EVENT_MAX_UTF16:
        return DetailsOutcome(
            status="event_too_long",
            pilot=pilot,
            model=model,
            battery_keys=tuple(battery_keys),
            battery_names=tuple(battery_names),
            unmapped_batteries=tuple(unmatched_batteries),
        )
    return DetailsOutcome(
        status="ok",
        pilot=pilot,
        model=model,
        battery_keys=tuple(battery_keys),
        battery_names=tuple(battery_names),
        event=event_text,
        event_is_null=event_text == "",
        unmapped_batteries=tuple(unmatched_batteries),
    )


def protect_cell(value):
    if not value:
        return value
    first = value[0]
    if first == "'" or first in "=+-@\t\r":
        return "'" + value
    return value


def csv_content(rows):
    buffer = io.StringIO()
    writer = csv.writer(
        buffer, lineterminator="\n", quoting=csv.QUOTE_MINIMAL
    )
    writer.writerow(HEADERS)
    for row in rows:
        writer.writerow([protect_cell(cell) for cell in row])
    return buffer.getvalue()


def ordered_names(names):
    return sorted(set(names), key=lambda value: (value.casefold(), value))


def summary_content(names):
    ordered = ordered_names(names)
    if not ordered:
        return ""
    return "\n".join(ordered) + "\n"


def unmapped_content(airfields, models, batteries):
    lines = ["# Unmapped names", ""]
    for title, names in (("Airfields", airfields), ("Models", models)):
        lines.append("## " + title)
        lines.append("")
        ordered = ordered_names(names)
        for name in ordered:
            lines.append(name)
        if ordered:
            lines.append("")
    lines.append("## Batteries")
    lines.append("")
    ordered_batteries = sorted(
        set(batteries),
        key=lambda item: (
            item[0],
            item[1].casefold(),
            item[1],
            item[2].casefold(),
            item[2],
        ),
    )
    for date_text, model_name, battery_id in ordered_batteries:
        lines.append(date_text + " " + model_name + " " + battery_id)
    if ordered_batteries:
        lines.append("")
    return "\n".join(lines)


def output_name_for(path):
    base = os.path.basename(path)
    stem, suffix = os.path.splitext(base)
    if not stem:
        stem = base
    return stem + ".csv"


def json_array(values):
    return json.dumps(values, ensure_ascii=False, separators=(",", ":"))


class Converter:
    def __init__(self, mapping, zone):
        self.mapping = mapping
        self.zone = zone
        self.accepted_keys = set()
        self.intervals_by_model = {}
        self.location_names = set()
        self.model_names = set()
        self.unmapped_airfields = set()
        self.unmapped_models = set()
        self.unmapped_batteries = set()

    def convert_input(self, path, content):
        basename = os.path.basename(path)
        rows = []
        warnings = []
        skipped = 0
        current_date = None
        date_invalid = False
        current_location_entry = None
        current_location_name = None

        def skip(line_number, reason):
            nonlocal skipped
            skipped += 1
            warnings.append(
                "warning: " + basename + ":" + str(line_number) + ": " + reason
            )

        def set_location(text):
            nonlocal current_location_entry, current_location_name
            normalized = normalize_location(text)
            if not normalized:
                return
            entry = self.mapping.airfield_by_alias.get(normalized.casefold())
            if entry is not None:
                current_location_entry = entry
                current_location_name = entry.name
                self.location_names.add(entry.name)
            else:
                current_location_entry = None
                current_location_name = normalized
                self.location_names.add(normalized)
                self.unmapped_airfields.add(normalized)

        for line_number, raw_line in enumerate(content.splitlines(), start=1):
            stripped = raw_line.strip()
            heading_match = HEADING.fullmatch(stripped)
            if heading_match:
                level = len(heading_match.group(1))
                heading_text = (heading_match.group(2) or "").strip()
                if level == 2:
                    if not heading_text:
                        continue
                    normalized_heading = unicodedata.normalize(
                        "NFC", heading_text
                    )
                    date_match = DATE_LIKE.fullmatch(normalized_heading)
                    if date_match:
                        try:
                            current_date = datetime.date(
                                int(date_match.group(1)),
                                int(date_match.group(2)),
                                int(date_match.group(3)),
                            )
                            date_invalid = False
                        except ValueError:
                            current_date = None
                            date_invalid = True
                    else:
                        set_location(normalized_heading)
                elif level == 3:
                    if heading_text:
                        set_location(heading_text)
                continue

            item_match = LIST_ITEM.match(raw_line)
            if not item_match:
                continue
            content_text = item_match.group(1)
            if current_date is None:
                skip(
                    line_number,
                    "invalid date" if date_invalid else "missing date",
                )
                continue
            if current_location_name is None:
                skip(line_number, "missing location")
                continue
            if current_location_entry is None:
                skip(line_number, "unmapped airfield")
                continue

            parsed, parse_error = parse_list_item(content_text)
            if parsed is None:
                skip(line_number, parse_error)
                continue
            start, duration_seconds, raw_details = parsed
            utc = to_utc(current_date, start[0], start[1], self.zone)
            if utc is None:
                skip(line_number, "nonexistent local time")
                continue

            outcome = process_details(raw_details, self.mapping)
            if outcome.raw_model is not None:
                self.model_names.add(outcome.raw_model)
                if outcome.status == "unmapped_model":
                    self.unmapped_models.add(outcome.raw_model)
            if outcome.model is not None:
                self.model_names.add(outcome.model.name)
                for battery_id in outcome.unmapped_batteries:
                    self.unmapped_batteries.add(
                        (current_date.isoformat(), outcome.model.name, battery_id)
                    )
            if outcome.status == "papa_missing":
                skip(line_number, "Papa pilot is not mapped")
                continue
            if outcome.status == "unmapped_model":
                skip(line_number, "unmapped model")
                continue
            if outcome.status == "event_too_long":
                skip(line_number, "event exceeds 2000 characters")
                continue

            pilot = outcome.pilot
            model = outcome.model
            airfield = current_location_entry
            takeoff_at = utc.strftime("%Y-%m-%dT%H:%M:%SZ")
            battery_keys = list(outcome.battery_keys)
            battery_names = list(outcome.battery_names)
            identity = json.dumps(
                {
                    "pilotKey": pilot.key,
                    "airfieldKey": airfield.key,
                    "modelKey": model.key,
                    "batteryKeys": battery_keys,
                    "takeoffAt": takeoff_at,
                    "durationSeconds": duration_seconds,
                    "event": outcome.event,
                    "eventIsNull": outcome.event_is_null,
                },
                ensure_ascii=False,
                sort_keys=True,
                separators=(",", ":"),
            )
            flight_key = str(uuid.uuid5(FLIGHT_KEY_NAMESPACE, identity))
            if flight_key in self.accepted_keys:
                skip(line_number, "duplicate flight key")
                continue
            interval_start = utc
            interval_end = utc + datetime.timedelta(seconds=duration_seconds)
            intervals = self.intervals_by_model.setdefault(model.key, [])
            if any(
                interval_start < existing_end and existing_start < interval_end
                for existing_start, existing_end in intervals
            ):
                skip(line_number, "overlapping flight")
                continue
            intervals.append((interval_start, interval_end))
            self.accepted_keys.add(flight_key)
            rows.append(
                [
                    flight_key,
                    pilot.key,
                    airfield.key,
                    model.key,
                    json_array(battery_keys),
                    takeoff_at,
                    str(duration_seconds),
                    "1",
                    outcome.event if not outcome.event_is_null else "",
                    "true" if outcome.event_is_null else "false",
                    "",
                    pilot.name,
                    airfield.name,
                    model.name,
                    json_array(battery_names),
                ]
            )
        return rows, skipped, warnings


def cleanup_outputs(files, directories):
    for path in reversed(files):
        try:
            os.unlink(path)
        except OSError:
            pass
    for path in reversed(directories):
        try:
            os.rmdir(path)
        except OSError:
            pass


def write_outputs(output_dir, files, overwrite=False):
    if not output_dir:
        raise ToolError("output directory is required")
    if os.path.lexists(output_dir) and not os.path.isdir(output_dir):
        raise ToolError("output directory is not a directory")
    if not overwrite:
        for name in files:
            target = os.path.join(output_dir, name)
            if os.path.lexists(target):
                raise ToolError("output file already exists: " + name)
    created_directories = []
    created_files = []
    try:
        if not os.path.isdir(output_dir):
            missing = []
            current = os.path.abspath(output_dir)
            while not os.path.exists(current):
                missing.append(current)
                parent = os.path.dirname(current)
                if parent == current:
                    break
                current = parent
            if os.path.exists(current) and not os.path.isdir(current):
                raise ToolError("output directory could not be created")
            for directory in reversed(missing):
                os.mkdir(directory)
                created_directories.append(directory)
        if overwrite:
            existing_targets = {
                os.path.join(output_dir, name)
                for name in files
                if os.path.lexists(os.path.join(output_dir, name))
            }
            staged = []
            replaced = []
            try:
                for name, content in files.items():
                    target = os.path.join(output_dir, name)
                    descriptor, temporary = tempfile.mkstemp(
                        prefix=".flight-log-md-convert-", dir=output_dir
                    )
                    staged.append((temporary, target))
                    with os.fdopen(
                        descriptor, "w", encoding="utf-8", newline=""
                    ) as handle:
                        os.fchmod(handle.fileno(), 0o644)
                        handle.write(content)
                        handle.flush()
                        os.fsync(handle.fileno())
                for temporary, target in staged:
                    os.replace(temporary, target)
                    replaced.append(target)
                staged = []
            except (OSError, UnicodeError):
                for temporary, _ in staged:
                    try:
                        os.unlink(temporary)
                    except OSError:
                        pass
                for target in replaced:
                    if target not in existing_targets:
                        try:
                            os.unlink(target)
                        except OSError:
                            pass
                raise ToolError("output could not be written")
        else:
            for name, content in files.items():
                target = os.path.join(output_dir, name)
                descriptor = os.open(
                    target, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o644
                )
                created_files.append(target)
                with os.fdopen(
                    descriptor, "w", encoding="utf-8", newline=""
                ) as handle:
                    handle.write(content)
    except ToolError:
        cleanup_outputs(created_files, created_directories)
        raise
    except (OSError, UnicodeError):
        cleanup_outputs(created_files, created_directories)
        raise ToolError("output could not be written")


def build_parser():
    parser = ToolArgumentParser(
        prog="flight_log_md_convert.py",
        description=(
            "Convert Markdown flight logs into FlightLog flight-history CSV files, "
            "location and model summaries, and an unmapped names list."
        ),
    )
    parser.add_argument(
        "--mapping", required=True, help="Path to the mapping JSON file."
    )
    parser.add_argument(
        "--output-dir",
        required=True,
        help="Directory for the generated CSV and summary files.",
    )
    parser.add_argument(
        "--timezone",
        default="Europe/Vienna",
        help="IANA timezone name for local flight times (default: Europe/Vienna).",
    )
    parser.add_argument(
        "--overwrite",
        action="store_true",
        help="Replace existing generated output files instead of failing.",
    )
    parser.add_argument(
        "inputs",
        nargs="+",
        metavar="input.md",
        help="Markdown flight log files in processing order.",
    )
    return parser


class ToolArgumentParser(argparse.ArgumentParser):
    def error(self, message):
        raise ToolError(message)


def run(args):
    try:
        zone = ZoneInfo(args.timezone)
    except (ZoneInfoNotFoundError, ValueError):
        raise ToolError("timezone is invalid")
    mapping = load_mapping(args.mapping)
    inputs = list(args.inputs)
    output_names = []
    seen_names = set()
    for path in inputs:
        name = output_name_for(path)
        if name in seen_names or name in ("locations.txt", "models.txt", "unmapped.md"):
            raise ToolError("duplicate output file name: " + name)
        seen_names.add(name)
        output_names.append((path, name))

    contents = []
    for path in inputs:
        basename = os.path.basename(path)
        try:
            with open(path, "r", encoding="utf-8-sig") as handle:
                contents.append((path, handle.read()))
        except UnicodeDecodeError:
            raise ToolError("input file is not valid UTF-8: " + basename)
        except OSError:
            raise ToolError("input file is missing or unreadable: " + basename)

    converter = Converter(mapping, zone)
    outputs = {}
    warnings = []
    skipped_summary = []
    for (path, content), (_, output_name) in zip(contents, output_names):
        rows, skipped, input_warnings = converter.convert_input(path, content)
        outputs[output_name] = csv_content(rows)
        warnings.extend(input_warnings)
        skipped_summary.append((os.path.basename(path), skipped))
    outputs["locations.txt"] = summary_content(converter.location_names)
    outputs["models.txt"] = summary_content(converter.model_names)
    outputs["unmapped.md"] = unmapped_content(
        converter.unmapped_airfields,
        converter.unmapped_models,
        converter.unmapped_batteries,
    )

    if args.overwrite:
        protected_inputs = {os.path.abspath(path) for path in inputs}
        protected_inputs.add(os.path.abspath(args.mapping))
        for name in outputs:
            target = os.path.abspath(os.path.join(args.output_dir, name))
            if target in protected_inputs:
                raise ToolError("output file would overwrite an input file: " + name)

    write_outputs(args.output_dir, outputs, args.overwrite)

    for warning in warnings:
        print(warning, file=sys.stderr)
    for _, output_name in output_names:
        print("wrote: " + output_name)
    print("wrote: locations.txt")
    print("wrote: models.txt")
    print("wrote: unmapped.md")
    for basename, skipped in skipped_summary:
        print("skipped: " + basename + ": " + str(skipped))


def main(argv=None):
    parser = build_parser()
    try:
        args = parser.parse_args(argv)
        run(args)
        return 0
    except ToolError as error:
        print("error: " + str(error), file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
