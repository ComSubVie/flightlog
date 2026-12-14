#!/usr/bin/env python3
"""Prepare Aeroclub modelflight clubs for the FlightLog /data-transfer Merge workflow.

The tool never talks to FlightLog and never applies anything. It turns an ADMIN version-1
backup plus a sanitized Aeroclub source snapshot into a reviewed, hash-bound Merge file.
See tools/README.md for the workflow, file formats and a complete example.

Only the Python standard library is used.
"""

import argparse
import copy
import hashlib
import http.client
import json
import math
import os
import re
import sys
import tempfile
import unicodedata
import urllib.error
import urllib.parse
import urllib.request

SOURCE_PAGE = "https://aeroclub.at/de/sportverband/sektionen/modellflug/vereine"
SOURCE_ENDPOINT = "https://aeroclub.at/ws_php/filialfinder/gmap_vereine.php"
SOURCE_HOST = "aeroclub.at"
SOURCE_PARAMETERS = {"sparte": "modellflug", "bundesland": "", "vereinsname": ""}
MAX_RESPONSE_BYTES = 8 * 1024 * 1024
MAX_BACKUP_BYTES = 512 * 1024 * 1024
MAX_REVIEW_BYTES = 64 * 1024 * 1024
DEFAULT_TIMEOUT_SECONDS = 20.0
MAX_TIMEOUT_SECONDS = 3600
IDENTIFIER_MAX = 64
NAME_MAX = 120
ELEVATION_LIMIT = 100000
URL_MAX = 2048
SNAPSHOT_VERSION = 1
REVIEW_VERSION = 1
FORMAT_VERSION = 1
COLLECTIONS = ["users", "pilots", "models", "batteries", "airfields", "flights", "charges",
               "maintenanceEntries", "modelImages", "comments", "auditEntries", "historicalTargets"]
FIELDS = ("name", "latitude", "longitude", "websiteUrl")
ACK_CODES = ("multiple_locations", "ambiguous_match", "identity_changed")
PUBLIC_ACK = "make_public"
COORDINATE_PROBLEMS = ("missing", "malformed", "out_of_range", "zero_zero")
# Control characters and unpaired surrogates (which are not valid Unicode text and cannot be written as UTF-8).
CONTROL = re.compile(r"[\x00-\x1f\x7f-\x9f\ud800-\udfff]")
SURROGATE = re.compile(r"[\ud800-\udfff]")
SOURCE_FLAGS = ("invalid_name", "unsafe_url")


def utf16_length(text):
    """Length in UTF-16 code units, which is how the Java backend's String.length() counts."""
    return len(text.encode("utf-16-le", "surrogatepass")) // 2


class ToolError(Exception):
    """A sanitized, operator-facing failure. The message never contains source or backup values."""


# ---------------------------------------------------------------- generic helpers

def clean_text(value, limit=200):
    """Printable, single-line text for terminal output."""
    text = CONTROL.sub("?", str(value))
    return text if len(text) <= limit else text[:limit] + "..."


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def canonical(value):
    return json.dumps(value, sort_keys=True, separators=(",", ":"), ensure_ascii=True).encode("ascii")


def read_limited(path, limit, what):
    try:
        with open(path, "rb") as handle:
            data = handle.read(limit + 1)
    except OSError:
        raise ToolError("cannot read %s file" % what)
    if len(data) > limit:
        raise ToolError("%s file is larger than the supported maximum" % what)
    return data


def parse_json(data, what):
    try:
        return json.loads(data.decode("utf-8"))
    except (UnicodeDecodeError, ValueError, RecursionError):
        raise ToolError("%s is not valid JSON" % what)


def write_new_file(path, data):
    """Write a complete file atomically. An existing destination is never overwritten."""
    directory = os.path.dirname(os.path.abspath(path)) or "."
    if os.path.lexists(path):
        raise ToolError("output file already exists; choose another path")
    try:
        handle, temporary = tempfile.mkstemp(prefix=".aeroclub-sync-", dir=directory)
    except OSError:
        raise ToolError("cannot create output file")
    try:
        with os.fdopen(handle, "wb") as stream:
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
    finally:
        try:
            os.unlink(temporary)
        except OSError:
            pass


def replace_file(path, data):
    """Atomically replace an existing review file."""
    directory = os.path.dirname(os.path.abspath(path)) or "."
    try:
        handle, temporary = tempfile.mkstemp(prefix=".aeroclub-sync-", dir=directory)
        try:
            with os.fdopen(handle, "wb") as stream:
                os.fchmod(stream.fileno(), 0o600)
                stream.write(data)
                stream.flush()
                os.fsync(stream.fileno())
            os.replace(temporary, path)
        except BaseException:
            try:
                os.unlink(temporary)
            except OSError:
                pass
            raise
    except OSError:
        raise ToolError("cannot write file")


def dump(value):
    try:
        return (json.dumps(value, indent=2, ensure_ascii=False, allow_nan=False) + "\n").encode("utf-8")
    except UnicodeEncodeError:
        raise ToolError("the output contains text that is not valid Unicode; nothing was written")
    except ValueError:  # allow_nan=False: NaN or Infinity is not valid JSON
        raise ToolError("the output contains a number that is not valid JSON; nothing was written")
    except RecursionError:
        raise ToolError("the output is nested too deeply; nothing was written")


def emit(text, stream=None):
    """Write one line. Characters the stream cannot encode are escaped, so a legacy terminal encoding cannot
    make the write fail. A stream that cannot be written raises OSError or ValueError (closed stream). A missing
    stream (sys.stdout is None when the process started with that descriptor closed) raises OSError."""
    stream = stream or sys.stdout
    if stream is None:
        raise OSError("no output stream")
    encoding = stream.encoding or "utf-8"
    stream.write(text.encode(encoding, "backslashreplace").decode(encoding) + "\n")
    stream.flush()


def abandon(stream):
    """After a failed write, point the stream's descriptor at the null device.

    The failed text stays in the stream's buffer, and the flush at interpreter exit would fail again: Python
    would print 'Exception ignored' and exit with 120. Only the descriptor of a stream that already failed is
    changed. A missing, closed or descriptor-less stream needs nothing."""
    if stream is None:
        return
    try:
        descriptor = stream.fileno()
        null = os.open(os.devnull, os.O_WRONLY)
    except (OSError, ValueError):
        return
    try:
        os.dup2(null, descriptor)
    except OSError:
        pass  # the stream stays broken; there is no other channel to report this on
    finally:
        os.close(null)


def say(text, stream=None):
    """Print one line of output of a command that has not written anything (yet)."""
    try:
        emit(text, stream)
    except (OSError, ValueError):
        abandon(stream or sys.stdout)
        raise ToolError("cannot write the output")


def announce(text, written):
    """Print the result message of a command that has already written `written`.

    The write has happened by now, so a failure here must not claim that nothing was written."""
    try:
        emit(text)
    except (OSError, ValueError):
        abandon(sys.stdout)
        raise ToolError("the output file was written (%s) but the result message could not be printed; "
                        "check the file before repeating the command" % clean_text(written, 120))


def has_surrogate(value):
    """True when any string or object key inside a parsed JSON value holds an unpaired surrogate."""
    pending = [value]
    while pending:
        item = pending.pop()
        if isinstance(item, str):
            if SURROGATE.search(item):
                return True
        elif isinstance(item, list):
            pending.extend(item)
        elif isinstance(item, dict):
            pending.extend(item.keys())
            pending.extend(item.values())
    return False


# ---------------------------------------------------------------- source validation

_URL_SCHEME = re.compile(r"^https?://", re.IGNORECASE)
_URL_ASCII_OK = re.compile(r"[A-Za-z0-9\-_.!~*'();/?:@&=+$,#]")
_URL_HOSTNAME = re.compile(r"^(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\.)*([A-Za-z](?:[A-Za-z0-9-]*[A-Za-z0-9])?)\.?$")


# java.lang.String.trim(): every character up to U+0020, which is how the backend normalizes a website.
_JAVA_TRIM = "".join(chr(code) for code in range(0x21))
# java.lang.Character.isWhitespace (what String.isBlank uses). Not the same as Python str.isspace(): U+0085,
# U+00A0, U+2007 and U+202F are not Java whitespace; U+001C to U+001F are.
_JAVA_WHITESPACE = frozenset(
    [chr(code) for code in range(0x09, 0x0E)] + [chr(code) for code in range(0x1C, 0x21)]
    + ["\u1680"] + [chr(code) for code in range(0x2000, 0x2007)] + [chr(code) for code in range(0x2008, 0x200B)]
    + ["\u2028", "\u2029", "\u205f", "\u3000"])
_JAVA_INT_MAX = 2147483647  # java.net.URI reads a port as an int; a larger value makes the host null


def _url_host_ok(host):
    """Source links and local airfield websites both need a domain-name host, as the backend's
    AirfieldMetadata.hasDomainName requires: IPv4, IPv6 and all-digit hosts are refused."""
    return bool(_URL_HOSTNAME.match(host))


def safe_url(value):
    """Return the URL when the backend's website rule (java.net.URI: absolute http(s) URI with a
    registered domain-name host and no credentials; IP literals are refused) accepts it exactly, otherwise None."""
    return _website_url(value, False)


def valid_local_website(value):
    """The backend's rule for a written airfield website (AirfieldMetadata.normalizeAirfieldWebsiteUrl): null,
    a blank text (stored as null), or an absolute http(s) URL with a domain-name host (never an IP address),
    no user info and at most 2048 UTF-16 units. Only the port limit differs from a source link."""
    if value is None:
        return True
    if not isinstance(value, str):
        return False
    trimmed = value.strip(_JAVA_TRIM)
    return not trimmed or _website_url(trimmed, True) == trimmed


def _website_url(value, local):
    """Shared URL rule. local is True for a local website: a port up to 2147483647 (java.net.URI reads the port
    as an int; a larger one gives a null host, which the backend rejects). A source link allows ports up to
    65535. Both need a domain-name host."""
    if not isinstance(value, str):
        return None
    text = value.strip()
    if not text or utf16_length(text) > URL_MAX or CONTROL.search(text) or re.search(r"\s", text):
        return None
    if not _URL_SCHEME.match(text):
        return None
    rest = text[text.index("//") + 2:]
    authority = re.split(r"[/?#]", rest, maxsplit=1)[0]
    after = rest[len(authority):]
    if "@" in authority or not authority:
        return None
    host, separator, port = authority.rpartition(":")
    if not separator or authority.endswith("]"):
        host, port = authority, ""
    if port and (not port.isascii() or not port.isdigit()):
        return None
    if port:
        # Leading zeros do not count, as in Java. Compare digit strings so that a very long zero-padded port
        # cannot reach int(), which raises ValueError when PYTHONINTMAXSTRDIGITS is lowered.
        significant = port.lstrip("0")
        limit = str(_JAVA_INT_MAX if local else 65535)
        if len(significant) > len(limit) or (len(significant) == len(limit) and significant > limit):
            return None
    if not host or not _url_host_ok(host):
        return None
    if "#" in after and "#" in after.split("#", 1)[1]:
        return None
    path_end = min([i for i in (after.find("?"), after.find("#")) if i >= 0] or [len(after)])
    index = 0
    while index < len(after):
        char = after[index]
        if char in "[]":
            if index < path_end:  # Java accepts brackets only in the query and fragment
                return None
            index += 1
            continue
        if char == "%":
            if not re.match(r"%[0-9A-Fa-f]{2}", after[index:index + 3]):
                return None
            index += 3
            continue
        if ord(char) < 128:
            if not _URL_ASCII_OK.match(char):
                return None
        elif unicodedata.category(char) in ("Zs", "Zl", "Zp", "Cc", "Cs"):
            return None
        index += 1
    return text


def parse_coordinates(latitude, longitude):
    """Return (latitude, longitude, problem). problem is one of COORDINATE_PROBLEMS or None."""
    def number(value):
        if value is None or (isinstance(value, str) and not value.strip()):
            return None, "missing"
        if isinstance(value, bool):
            return None, "malformed"
        if isinstance(value, (int, float)):
            try:
                parsed = float(value)
            except OverflowError:
                return None, "malformed"
        elif isinstance(value, str):
            try:
                parsed = float(value.strip())
            except ValueError:
                return None, "malformed"
        else:
            return None, "malformed"
        if not math.isfinite(parsed):
            return None, "malformed"
        return parsed, None

    lat, lat_problem = number(latitude)
    lng, lng_problem = number(longitude)
    if "malformed" in (lat_problem, lng_problem):
        return None, None, "malformed"
    if lat_problem or lng_problem:
        return None, None, "missing"
    if abs(lat) > 90 or abs(lng) > 180:
        return None, None, "out_of_range"
    if lat == 0 and lng == 0:
        return None, None, "zero_zero"
    return lat, lng, None


def identifier(value, required):
    if value is None and not required:
        return None
    if isinstance(value, bool) or not isinstance(value, (str, int)):
        raise ToolError("source response contains an invalid identifier")
    text = str(value).strip()
    if not text or utf16_length(text) > IDENTIFIER_MAX or CONTROL.search(text):
        if required:
            raise ToolError("source response contains an invalid identifier")
        return None
    return text


def sanitize_source(payload):
    """Reduce a raw source response to the allow-listed fields. Unknown fields are dropped."""
    items = payload
    if isinstance(payload, dict):
        items = None
        for key in ("vereine", "markers", "data", "clubs"):
            if isinstance(payload.get(key), list):
                items = payload[key]
                break
    if not isinstance(items, list):
        raise ToolError("source response is malformed: no club list found")
    if not items:
        raise ToolError("source response is incomplete: it contains no clubs")
    entries = []
    seen = {}
    for item in items:
        if not isinstance(item, dict):
            raise ToolError("source response is malformed: a club entry is not an object")
        data = item["data"] if isinstance(item.get("data"), dict) else item
        if "id" not in data or "vereinsname" not in data:
            raise ToolError("source response is incomplete: a club entry lacks its identifier or name")
        club_id = identifier(data["id"], True)
        name = data["vereinsname"]
        if not isinstance(name, str):
            raise ToolError("source response is malformed: a club name is not text")
        name = name.strip()
        flags = []
        if not name or utf16_length(name) > NAME_MAX or CONTROL.search(name):
            flags.append("invalid_name")
            name = None
        latitude, longitude, problem = parse_coordinates(data.get("oda_lat"), data.get("oda_lng"))
        links = {}
        for field, key in (("odaLink", "oda_link"), ("homepage", "homepage")):
            raw = data.get(key)
            if raw is None or (isinstance(raw, str) and not raw.strip()):
                links[field] = None
                continue
            links[field] = safe_url(raw)
            if links[field] is None:
                flags.append("unsafe_url")
        seen[club_id] = seen.get(club_id, 0) + 1
        entry_id = club_id if seen[club_id] == 1 else "%s#%d" % (club_id, seen[club_id])
        entries.append({
            "id": entry_id, "clubId": club_id,
            "vereinsnummer": identifier(data.get("vereinsnummer"), False),
            "zvr": identifier(data.get("zvr"), False),
            "name": name, "latitude": latitude, "longitude": longitude, "coordinateProblem": problem,
            "odaLink": links["odaLink"], "homepage": links["homepage"],
            "sourceFlags": sorted(set(flags)),
        })
    return {
        "snapshotVersion": SNAPSHOT_VERSION,
        "source": {"page": SOURCE_PAGE, "endpoint": SOURCE_ENDPOINT, "parameters": dict(SOURCE_PARAMETERS)},
        "entries": entries,
    }


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def fetch_source(url=SOURCE_ENDPOINT, timeout=DEFAULT_TIMEOUT_SECONDS, max_bytes=MAX_RESPONSE_BYTES,
                 allow_local_test_url=False):
    """POST the club listing request and return the parsed JSON. Failures are sanitized."""
    parts = urllib.parse.urlsplit(url)
    local = allow_local_test_url and parts.hostname in ("127.0.0.1", "localhost")
    if not local and not (parts.scheme == "https" and parts.hostname == SOURCE_HOST):
        raise ToolError("refusing to contact an unauthorized source host")
    body = urllib.parse.urlencode(SOURCE_PARAMETERS).encode("ascii")
    request = urllib.request.Request(url, data=body, method="POST", headers={
        "Content-Type": "application/x-www-form-urlencoded", "Accept": "application/json",
        "User-Agent": "flightlog-aeroclub-sync/1"})
    opener = urllib.request.build_opener(_NoRedirect)
    try:
        with opener.open(request, timeout=timeout) as response:
            data = response.read(max_bytes + 1)
    except urllib.error.HTTPError as error:
        error.close()
        raise ToolError("source request failed with HTTP status %d" % error.code)
    except (OSError, http.client.HTTPException) as error:
        reason = getattr(error, "reason", error)
        if isinstance(error, TimeoutError) or isinstance(reason, TimeoutError) or "timed out" in str(reason):
            raise ToolError("source request timed out")
        raise ToolError("source request failed: source unreachable")
    if len(data) > max_bytes:
        raise ToolError("source response is larger than the supported maximum")
    return parse_json(data, "source response")


# ---------------------------------------------------------------- backup and snapshot loading

def _valid_coordinate(value, limit):
    """A JSON number that is finite and within +-limit. NaN, Infinity, 1e400 and huge integers are refused."""
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        return False
    try:
        number = float(value)
    except OverflowError:
        return False
    return math.isfinite(number) and abs(number) <= limit


def _valid_name(name):
    """A name of at most 120 UTF-16 code units that is not blank in the backend's sense (Java String.isBlank:
    only Character.isWhitespace characters). Python str.strip() would refuse U+0085, U+00A0, U+2007 and
    U+202F, which the backend stores. Used for backup names only; source snapshot names keep their own rule."""
    return isinstance(name, str) and any(char not in _JAVA_WHITESPACE for char in name) \
        and utf16_length(name) <= NAME_MAX


def _valid_link(value):
    return value is None or (isinstance(value, str) and safe_url(value) == value)


def _valid_provenance(aeroclub):
    """The provenance the backend accepts on import (BackupAeroclubValidator.validateRecord)."""
    if not isinstance(aeroclub, dict) or not _valid_identifier(aeroclub.get("clubId"), True) \
            or not _valid_identifier(aeroclub.get("vereinsnummer"), False) \
            or not _valid_identifier(aeroclub.get("zvr"), False) \
            or not _valid_link(aeroclub.get("odaLink")) or not _valid_link(aeroclub.get("homepage")):
        return False
    baseline = aeroclub.get("baseline")
    if not isinstance(baseline, dict):
        return False
    name = baseline.get("name")
    if not _valid_name(name) \
            or not _valid_coordinate(baseline.get("latitude"), 90) \
            or not _valid_coordinate(baseline.get("longitude"), 180) or not _valid_link(baseline.get("websiteUrl")):
        return False
    website = baseline.get("websiteUrl")
    return website is None or website in (aeroclub.get("odaLink"), aeroclub.get("homepage"))


def load_backup(path):
    data = read_limited(path, MAX_BACKUP_BYTES, "backup")
    document = parse_json(data, "backup")
    if not isinstance(document, dict) or document.get("formatVersion") != FORMAT_VERSION \
            or isinstance(document.get("formatVersion"), bool):
        raise ToolError("backup is not a FlightLog version-1 backup")
    if "airfieldMergePrecondition" in document:
        raise ToolError("backup already carries a merge precondition; use a fresh ADMIN export")
    airfields = document.get("airfields")
    if not isinstance(airfields, list):
        raise ToolError("backup has no airfields collection")
    if has_surrogate(airfields):
        raise ToolError("backup airfields contain text that is not valid Unicode")
    by_key = {}
    for position, record in enumerate(airfields, 1):
        if not isinstance(record, dict) or not isinstance(record.get("key"), str) or not record["key"] \
                or not isinstance(record.get("name"), str):
            raise ToolError("backup contains a malformed airfield record")
        if not _valid_coordinate(record.get("latitude"), 90) or not _valid_coordinate(record.get("longitude"), 180):
            raise ToolError("backup contains an airfield coordinate that is not a finite number in range")
        if not _valid_name(record["name"]):
            raise ToolError("backup contains an airfield name that is blank or longer than %d characters" % NAME_MAX)
        if not valid_local_website(record.get("websiteUrl")):
            raise ToolError("airfield %d in the backup has a website that is not allowed: it must be an absolute "
                            "HTTP(S) URL with a domain name (not an IP address), no credentials, and at "
                            "most %d characters" % (position, URL_MAX))
        if record.get("visibility") not in ("PUBLIC", "PRIVATE"):
            raise ToolError("backup contains an airfield visibility that is not PUBLIC or PRIVATE")
        elevation = record.get("elevationMeters")
        if elevation is not None and not _valid_coordinate(elevation, ELEVATION_LIMIT):
            raise ToolError("backup contains an airfield elevation that is not a finite number between "
                            "-%d and %d" % (ELEVATION_LIMIT, ELEVATION_LIMIT))
        if record["key"] in by_key:
            raise ToolError("backup contains duplicate airfield keys")
        aeroclub = record.get("aeroclub")
        if aeroclub is not None and not _valid_provenance(aeroclub):
            raise ToolError("backup contains malformed airfield provenance")
        by_key[record["key"]] = record
    return sha256_bytes(data), by_key


def _snapshot_error():
    return ToolError("snapshot contains an invalid entry; create a new snapshot with the snapshot command")


def _valid_identifier(value, required):
    if value is None:
        return not required
    return isinstance(value, str) and value == value.strip() and bool(value) \
        and utf16_length(value) <= IDENTIFIER_MAX and not CONTROL.search(value)


def _valid_snapshot_entry(entry):
    """True only for an entry that the snapshot command itself would have produced."""
    if not isinstance(entry, dict) or not _valid_identifier(entry.get("clubId"), True) \
            or not _valid_identifier(entry.get("id"), True):
        return False
    club_id, entry_id = entry["clubId"], entry["id"]
    if entry_id != club_id and not re.fullmatch(re.escape(club_id) + r"#[0-9]+", entry_id):
        return False
    if not _valid_identifier(entry.get("vereinsnummer"), False) or not _valid_identifier(entry.get("zvr"), False):
        return False
    flags = entry.get("sourceFlags")
    if not isinstance(flags, list) or any(not isinstance(f, str) or f not in SOURCE_FLAGS for f in flags):
        return False
    name = entry.get("name")
    if name is None:
        if "invalid_name" not in flags:
            return False
    elif not isinstance(name, str) or not name or name != name.strip() or utf16_length(name) > NAME_MAX \
            or CONTROL.search(name):
        return False
    for field in ("odaLink", "homepage"):
        link = entry.get(field)
        if link is not None and (not isinstance(link, str) or safe_url(link) != link):
            return False
    problem = entry.get("coordinateProblem")
    latitude, longitude = entry.get("latitude"), entry.get("longitude")
    if problem is None:
        for value in (latitude, longitude):
            if isinstance(value, bool) or not isinstance(value, (int, float)):
                return False
        # float() of an overlong integer raises OverflowError, so check the numbers before comparing.
        if not _valid_coordinate(latitude, 90) or not _valid_coordinate(longitude, 180):
            return False
        return parse_coordinates(latitude, longitude) == (float(latitude), float(longitude), None)
    return problem in COORDINATE_PROBLEMS and latitude is None and longitude is None


def load_snapshot(path):
    data = read_limited(path, MAX_RESPONSE_BYTES, "snapshot")
    snapshot = parse_json(data, "snapshot")
    if not isinstance(snapshot, dict) or snapshot.get("snapshotVersion") != SNAPSHOT_VERSION \
            or isinstance(snapshot.get("snapshotVersion"), bool) \
            or not isinstance(snapshot.get("entries"), list) or not snapshot["entries"]:
        raise ToolError("snapshot is not a complete source snapshot")
    ids = set()
    for entry in snapshot["entries"]:
        if not _valid_snapshot_entry(entry):
            raise _snapshot_error()
        if entry["id"] in ids:
            raise ToolError("snapshot contains duplicate entries")
        ids.add(entry["id"])
    return sha256_bytes(data), snapshot


# ---------------------------------------------------------------- analysis

def normalize_name(value):
    return re.sub(r"\s+", " ", str(value or "").strip()).casefold()


def distance_km(lat1, lng1, lat2, lng2):
    p1, p2 = math.radians(lat1), math.radians(lat2)
    a = math.sin((p2 - p1) / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(math.radians(lng2 - lng1) / 2) ** 2
    return 6371.0 * 2 * math.asin(min(1.0, math.sqrt(a)))


def holders(airfields):
    result = {}
    for key, record in airfields.items():
        link = record.get("aeroclub")
        if link:
            result.setdefault(link["clubId"], []).append(key)
    return result


def related_links(entry, airfields):
    """Keys of airfields linked to a different club ID that share this entry's vereinsnummer or zvr.

    A new club ID with the same secondary identifiers as an existing link may be a changed club ID.
    The tool never rebinds it; the operator reviews it."""
    keys = []
    for key, record in airfields.items():
        link = record.get("aeroclub")
        if not link or link["clubId"] == entry["clubId"]:
            continue
        for field in ("vereinsnummer", "zvr"):
            if entry.get(field) and link.get(field) == entry[field]:
                keys.append(key)
                break
    return keys


def analyze(snapshot, airfields):
    """Describe every source entry and all candidate local airfields."""
    by_club = holders(airfields)
    counts = {}
    for entry in snapshot["entries"]:
        counts[entry["clubId"]] = counts.get(entry["clubId"], 0) + 1
    result = []
    for entry in snapshot["entries"]:
        flags = list(entry.get("sourceFlags") or [])
        if entry.get("coordinateProblem"):
            flags.append("coordinates_" + entry["coordinateProblem"])
        if counts[entry["clubId"]] > 1:
            flags.append("multiple_locations")
        held = by_club.get(entry["clubId"], [])
        if len(held) > 1:
            flags.append("identity_collision")
        holder = held[0] if len(held) == 1 else None
        if holder:
            link = airfields[holder]["aeroclub"]
            if (link.get("vereinsnummer"), link.get("zvr")) != (entry.get("vereinsnummer"), entry.get("zvr")):
                flags.append("identity_changed")
        related = related_links(entry, airfields)
        if any(other != holder for other in related):
            flags.append("identity_changed")
        candidates = []
        wanted = normalize_name(entry.get("name"))
        same_name = 0
        for key, record in airfields.items():
            match = bool(wanted) and normalize_name(record["name"]) == wanted
            same_name += match
            km = None
            if entry.get("latitude") is not None:
                km = round(distance_km(entry["latitude"], entry["longitude"],
                                       float(record["latitude"]), float(record["longitude"])), 1)
            link = record.get("aeroclub")
            candidates.append({
                "key": key, "name": record["name"], "latitude": record["latitude"],
                "longitude": record["longitude"], "visibility": record.get("visibility"),
                "linkedClubId": link["clubId"] if link else None, "sameName": match, "distanceKm": km})
        if same_name > 1:
            flags.append("ambiguous_match")
        candidates.sort(key=lambda c: (not c["sameName"], c["distanceKm"] is None,
                                       c["distanceKm"] or 0, c["key"]))
        result.append({
            "id": entry["id"], "clubId": entry["clubId"], "vereinsnummer": entry.get("vereinsnummer"),
            "zvr": entry.get("zvr"), "name": entry.get("name"), "latitude": entry.get("latitude"),
            "longitude": entry.get("longitude"), "odaLink": entry.get("odaLink"),
            "homepage": entry.get("homepage"), "flags": sorted(set(flags)), "linkedAirfieldKey": holder,
            "identityRelatedKeys": related, "candidates": candidates})
    return result


def required_acks(flags):
    return [code for code in ACK_CODES if code in flags]


def new_key(club_id, taken):
    slug = re.sub(r"[^a-z0-9]+", "-", club_id.lower()).strip("-") or "club"
    base = "aeroclub-" + slug
    candidate, number = base, 2
    while candidate in taken:
        candidate = "%s-%d" % (base, number)
        number += 1
    taken.add(candidate)
    return candidate


def resolve_website(entry, decision, problems, label):
    choice = decision.get("website")
    options = {"oda": entry.get("odaLink"), "homepage": entry.get("homepage")}
    available = [name for name, value in options.items() if value]
    if choice is None:
        if len(available) == 1:
            return options[available[0]]
        if len(available) == 2:
            problems.append("%s: choose website oda, homepage or none" % label)
        return None
    if choice == "none":
        return None
    if choice not in options or not options[choice]:
        problems.append("%s: the chosen website candidate does not exist" % label)
        return None
    return options[choice]


def plan_entry(entry, decision, airfields, taken_keys):
    """Return (record, aeroclub, problems) for one non-skipped decision."""
    label = "entry " + clean_text(entry["id"])
    problems = []
    action = decision["action"]
    holder = entry["linkedAirfieldKey"]
    if "identity_collision" in entry["flags"]:
        problems.append("%s: its club identifier is linked to several airfields; resolve this in FlightLog" % label)
    if entry["name"] is None:
        problems.append("%s: the source name is invalid; skip this entry" % label)
    acknowledged = set(decision.get("acknowledged") or [])
    for code in required_acks(entry["flags"]):
        if code not in acknowledged:
            problems.append("%s: acknowledge %s" % (label, code))
    lat, lng = entry["latitude"], entry["longitude"]
    manual = decision.get("latitude") is not None or decision.get("longitude") is not None
    if entry["latitude"] is None:
        mlat, mlng, problem = parse_coordinates(decision.get("latitude"), decision.get("longitude"))
        if problem:
            reason = ", ".join(f[len("coordinates_"):] for f in entry["flags"] if f.startswith("coordinates_"))
            problems.append("%s: source coordinates are unusable (%s); supply valid --latitude and --longitude"
                            % (label, reason or "unknown"))
        else:
            lat, lng = mlat, mlng
    elif manual:
        problems.append("%s: manual coordinates are only accepted when the source coordinates are flagged" % label)
    website = resolve_website(entry, decision, problems, label)
    if problems:
        return None, None, problems
    aeroclub = {"clubId": entry["clubId"], "vereinsnummer": entry["vereinsnummer"], "zvr": entry["zvr"],
                "odaLink": entry["odaLink"], "homepage": entry["homepage"],
                "baseline": {"name": entry["name"], "latitude": lat, "longitude": lng, "websiteUrl": website}}
    source = {"name": entry["name"], "latitude": lat, "longitude": lng, "websiteUrl": website}
    if action == "create":
        if holder:
            problems.append("%s: the club is already linked to an airfield; link to it or skip" % label)
            return None, None, problems
        chosen = decision.get("key")
        if chosen is not None:
            if not isinstance(chosen, str) or not chosen.strip() or chosen != chosen.strip() \
                    or utf16_length(chosen) > IDENTIFIER_MAX or CONTROL.search(chosen):
                problems.append("%s: the chosen new airfield key is invalid" % label)
                return None, None, problems
            if chosen in taken_keys:
                problems.append("%s: the chosen new key already belongs to an airfield; creating it would "
                                "overwrite that airfield, so link to it or choose another key" % label)
                return None, None, problems
            taken_keys.add(chosen)
        record = {"key": chosen or new_key(entry["clubId"], taken_keys), "name": source["name"],
                  "latitude": lat, "longitude": lng}
        if website:
            record["websiteUrl"] = website
        record["visibility"] = "PUBLIC"
        record["aeroclub"] = aeroclub
        return record, aeroclub, []
    target_key = decision.get("airfieldKey")
    local_record = airfields.get(target_key)
    if local_record is None:
        problems.append("%s: the selected airfield does not exist in the backup" % label)
        return None, None, problems
    link = local_record.get("aeroclub")
    if link and link["clubId"] != entry["clubId"]:
        problems.append("%s: the selected airfield is linked to a different club; sources are never rebound" % label)
    if holder and holder != target_key:
        problems.append("%s: the club is already linked to another airfield; sources are never rebound" % label)
    if local_record.get("visibility") == "PRIVATE" and PUBLIC_ACK not in acknowledged:
        problems.append("%s: the selected airfield is private and linking makes it public for all readers "
                        "(owner and shares stay); acknowledge %s" % (label, PUBLIC_ACK))
    if problems:
        return None, None, problems
    baseline = link["baseline"] if link else None
    resolutions = decision.get("resolutions") or {}
    final = {}
    for field in FIELDS:
        # A missing value is a value: a local clear is a local edit and must not be refilled from the source.
        local = local_record.get(field)
        wanted = source[field]
        if local == wanted:
            final[field] = wanted
        elif baseline is None and local is None:
            final[field] = wanted  # initial link: an empty local field takes the reviewed source value
        elif baseline is not None and local == baseline.get(field):
            final[field] = wanted
        elif baseline is not None and wanted == baseline.get(field):
            final[field] = local
        else:
            choice = resolutions.get(field)
            if choice not in ("local", "source"):
                problems.append("%s: conflict on %s (local %s, source %s); resolve with local or source"
                                % (label, field, clean_text(local, 80), clean_text(wanted, 80)))
            else:
                final[field] = local if choice == "local" else wanted
    if problems:
        return None, None, problems
    record = {"key": target_key, "name": final["name"], "latitude": final["latitude"],
              "longitude": final["longitude"]}
    # Always explicit: Merge keeps an omitted website, so a cleared or removed website needs an explicit null.
    record["websiteUrl"] = final["websiteUrl"]
    record["visibility"] = "PUBLIC"  # a linked airfield is always public
    record["aeroclub"] = aeroclub
    return record, aeroclub, []


def evaluate(entries, decisions, airfields):
    """Validate every decision. Returns (selected records, problems)."""
    problems = []
    by_id = {entry["id"]: entry for entry in entries}
    for entry_id in decisions:
        if entry_id not in by_id:
            problems.append("decision for unknown entry " + clean_text(entry_id))
    taken = set(airfields)
    selected, used_keys, used_clubs = [], {}, {}
    for entry in entries:
        decision = decisions.get(entry["id"])
        if not isinstance(decision, dict) or decision.get("action") not in ("create", "link", "skip"):
            problems.append("entry %s has no decision" % clean_text(entry["id"]))
            continue
        if decision.get("action") == "skip":
            continue
        record, aeroclub, found = plan_entry(entry, decision, airfields, taken)
        problems.extend(found)
        if record is None:
            continue
        if record["key"] in used_keys:
            problems.append("entry %s targets an airfield already selected by entry %s"
                            % (clean_text(entry["id"]), clean_text(used_keys[record["key"]])))
        if aeroclub["clubId"] in used_clubs:
            problems.append("entry %s repeats club %s already selected by entry %s; skip all but one location"
                            % (clean_text(entry["id"]), clean_text(aeroclub["clubId"]),
                               clean_text(used_clubs[aeroclub["clubId"]])))
        used_keys[record["key"]] = entry["id"]
        used_clubs[aeroclub["clubId"]] = entry["id"]
        selected.append(record)
    return selected, problems


def build_merge(selected, airfields):
    expectations, links, seen = [], [], set()
    for record in selected:
        existing = airfields.get(record["key"])
        state = None
        if existing is not None:
            state = copy.deepcopy(existing)
            state.setdefault("aeroclub", None)
        expectations.append({"key": record["key"], "exists": existing is not None, "state": state})
        club = record["aeroclub"]["clubId"]
        if club not in seen:
            seen.add(club)
            holder = next((key for key, value in airfields.items()
                           if value.get("aeroclub") and value["aeroclub"]["clubId"] == club), None)
            links.append({"clubId": club, "airfieldKey": holder})
    document = {"formatVersion": FORMAT_VERSION}
    for collection in COLLECTIONS:
        document[collection] = selected if collection == "airfields" else []
    document["airfieldMergePrecondition"] = {"airfields": expectations, "sourceLinks": links}
    return document


# ---------------------------------------------------------------- review file

def _valid_text(value):
    return isinstance(value, str) and not SURROGATE.search(value)


def _valid_decision(decision):
    """Structure of one recorded decision, which a hand edit could have damaged."""
    if not isinstance(decision, dict):
        return False
    known = {"action", "airfieldKey", "key", "latitude", "longitude", "website", "resolutions", "acknowledged"}
    if not set(decision) <= known or decision.get("action") not in ("create", "link", "skip"):
        return False
    for field in ("airfieldKey", "key"):
        if field in decision and not _valid_text(decision[field]):
            return False
    for field in ("latitude", "longitude"):
        value = decision.get(field)
        if value is not None and (isinstance(value, bool) or not isinstance(value, (int, float))
                                  or not _valid_coordinate(value, float("inf"))):
            return False
    if decision.get("website") not in (None, "oda", "homepage", "none"):
        return False
    resolutions = decision.get("resolutions")
    if resolutions is not None and not (isinstance(resolutions, dict) and all(
            field in FIELDS and choice in ("local", "source") for field, choice in resolutions.items())):
        return False
    acknowledged = decision.get("acknowledged")
    return acknowledged is None or (isinstance(acknowledged, list) and all(
        isinstance(code, str) and code in ACK_CODES + (PUBLIC_ACK,) for code in acknowledged))


def _text_or_none(value):
    return value is None or _valid_text(value)


def _number_or_none(value):
    return value is None or _valid_coordinate(value, float("inf"))


def _valid_review_entry(entry):
    """The shape analyze() writes. Every field that review show and review decide read is checked."""
    if not isinstance(entry, dict):
        return False
    if not _valid_text(entry.get("id")) or not _valid_text(entry.get("clubId")) \
            or not all(_text_or_none(entry.get(f)) for f in
                       ("vereinsnummer", "zvr", "name", "odaLink", "homepage", "linkedAirfieldKey")) \
            or not _number_or_none(entry.get("latitude")) or not _number_or_none(entry.get("longitude")):
        return False
    if any(entry.get(f) is not None and safe_url(entry[f]) != entry[f] for f in ("odaLink", "homepage")):
        return False  # an IP-based or otherwise unsafe source link never reaches a review
    for field in ("flags", "identityRelatedKeys"):
        values = entry.get(field, [] if field == "identityRelatedKeys" else None)
        if not isinstance(values, list) or not all(_valid_text(value) for value in values):
            return False
    candidates = entry.get("candidates")
    return isinstance(candidates, list) and all(_valid_review_candidate(c) for c in candidates)


def _valid_review_candidate(candidate):
    return isinstance(candidate, dict) and _valid_text(candidate.get("key")) and _valid_text(candidate.get("name")) \
        and _valid_coordinate(candidate.get("latitude"), 90) and _valid_coordinate(candidate.get("longitude"), 180) \
        and _text_or_none(candidate.get("visibility")) and _text_or_none(candidate.get("linkedClubId")) \
        and isinstance(candidate.get("sameName"), bool) and _number_or_none(candidate.get("distanceKm"))


def load_review(path):
    data = read_limited(path, MAX_REVIEW_BYTES, "review")
    review = parse_json(data, "review")
    if not isinstance(review, dict) or review.get("reviewVersion") != REVIEW_VERSION \
            or not isinstance(review.get("decisions"), dict) or not isinstance(review.get("entries"), list) \
            or not (review.get("finalized") is None or isinstance(review.get("finalized"), dict)):
        raise ToolError("review file is malformed")
    if not all(_valid_review_entry(entry) for entry in review["entries"]) \
            or len({entry["id"] for entry in review["entries"] if isinstance(entry, dict)}) != len(review["entries"]):
        raise ToolError("review file contains a malformed entry")
    if any(not _valid_decision(decision) for decision in review["decisions"].values()):
        raise ToolError("review file contains a malformed decision")
    return review


def decisions_hash(decisions):
    return sha256_bytes(canonical(decisions))


def verify_inputs(review, snapshot_path, backup_path):
    snapshot_hash, snapshot = load_snapshot(snapshot_path)
    backup_hash, airfields = load_backup(backup_path)
    if review.get("snapshotSha256") != snapshot_hash:
        raise ToolError("the source snapshot changed since the review started; start a new review")
    if review.get("backupSha256") != backup_hash:
        raise ToolError("the input backup changed since the review started; start a new review")
    return snapshot, airfields


def cmd_snapshot(args):
    if not math.isfinite(args.timeout) or not 0 < args.timeout <= MAX_TIMEOUT_SECONDS:
        raise ToolError("--timeout must be a number of seconds greater than 0 and at most %d" % MAX_TIMEOUT_SECONDS)
    if args.response_file:
        payload = parse_json(read_limited(args.response_file, MAX_RESPONSE_BYTES, "response"), "source response")
    else:
        payload = fetch_source(timeout=args.timeout)
    snapshot = sanitize_source(payload)
    write_new_file(args.out, dump(snapshot))
    announce("wrote sanitized snapshot with %d entries to %s" % (len(snapshot["entries"]), clean_text(args.out)),
             args.out)


def cmd_review_start(args):
    snapshot_hash, snapshot = load_snapshot(args.snapshot)
    backup_hash, airfields = load_backup(args.backup)
    review = {"reviewVersion": REVIEW_VERSION, "snapshotSha256": snapshot_hash, "backupSha256": backup_hash,
              "entries": analyze(snapshot, airfields), "decisions": {}, "finalized": None}
    write_new_file(args.out, dump(review))
    announce("review started with %d entries; record a decision for every entry" % len(review["entries"]), args.out)


def cmd_review_show(args):
    review = load_review(args.review)
    for entry in review.get("entries", []):
        decision = review["decisions"].get(entry["id"])
        say("[%s] club %s  %s" % (clean_text(entry["id"]), clean_text(entry["clubId"]), clean_text(entry["name"])))
        say("    coordinates: %s, %s  flags: %s" % (entry["latitude"], entry["longitude"],
                                                       ", ".join(entry["flags"]) or "none"))
        say("    websites: oda=%s homepage=%s" % (clean_text(entry["odaLink"]), clean_text(entry["homepage"])))
        say("    linked airfield: %s" % clean_text(entry["linkedAirfieldKey"]))
        if entry.get("identityRelatedKeys"):
            say("    shares vereinsnummer or zvr with airfield(s) linked to another club: %s"
                  % clean_text(", ".join(entry["identityRelatedKeys"])))
        for candidate in entry["candidates"][:args.candidates]:
            say("    candidate %s  %s  (%s, %s) %s km%s%s%s" % (
                clean_text(candidate["key"]), clean_text(candidate["name"]), candidate["latitude"],
                candidate["longitude"], candidate["distanceKm"],
                "  same-name" if candidate["sameName"] else "",
                "  PRIVATE (linking makes it public)" if candidate.get("visibility") == "PRIVATE" else "",
                "  linked-to=" + clean_text(candidate["linkedClubId"]) if candidate["linkedClubId"] else ""))
        say("    decision: %s" % (json.dumps(decision, sort_keys=True) if decision else "PENDING"))
    say("finalized: %s" % ("yes" if review.get("finalized") else "no"))


def cmd_review_decide(args):
    review = load_review(args.review)
    if not all(_valid_text(value) for value in (args.entry, args.airfield, args.key) if value is not None):
        raise ToolError("an option contains text that is not valid Unicode")
    if args.entry not in {entry.get("id") for entry in review["entries"]}:
        raise ToolError("unknown entry")
    decision = {"action": args.action}
    if args.action == "link":
        if not args.airfield:
            raise ToolError("link decisions need --airfield KEY")
        decision["airfieldKey"] = args.airfield
    elif args.airfield:
        raise ToolError("--airfield is only valid with link")
    if args.action == "skip":
        if args.website or args.resolve or args.ack or args.key \
                or args.latitude is not None or args.longitude is not None:
            raise ToolError("skip decisions take no other options")
    else:
        if (args.latitude is None) != (args.longitude is None):
            raise ToolError("supply both --latitude and --longitude")
        if any(value is not None and not math.isfinite(value) for value in (args.latitude, args.longitude)):
            raise ToolError("--latitude and --longitude must be finite numbers")
        if args.latitude is not None:
            decision["latitude"], decision["longitude"] = args.latitude, args.longitude
        if args.website:
            decision["website"] = args.website
        resolutions = {}
        for item in args.resolve or []:
            field, _, choice = item.partition("=")
            if field not in FIELDS or choice not in ("local", "source"):
                raise ToolError("--resolve takes FIELD=local|source with FIELD in " + ", ".join(FIELDS))
            resolutions[field] = choice
        if resolutions:
            decision["resolutions"] = resolutions
        if args.ack:
            decision["acknowledged"] = sorted(set(args.ack))
            if args.action == "create" and PUBLIC_ACK in args.ack:
                raise ToolError("%s only applies when linking a private airfield" % PUBLIC_ACK)
        if args.key:
            if args.action != "create":
                raise ToolError("--key is only valid with create")
            decision["key"] = args.key
    if args.key:
        known = {c["key"] for e in review.get("entries", []) for c in e.get("candidates", [])}
        if args.key in known:
            raise ToolError("the new key already belongs to an airfield in the backup; link to it or choose another key")
    review["decisions"][args.entry] = decision
    review["finalized"] = None
    replace_file(args.review, dump(review))
    announce("recorded decision for entry %s; the review needs a new confirmation" % clean_text(args.entry),
             args.review)


def cmd_review_finalize(args):
    review = load_review(args.review)
    snapshot, airfields = verify_inputs(review, args.snapshot, args.backup)
    entries = analyze(snapshot, airfields)
    selected, problems = evaluate(entries, review["decisions"], airfields)
    if problems:
        for problem in problems:
            say("incomplete: " + problem, sys.stderr)
        raise ToolError("the review is not complete; %d problem(s) remain" % len(problems))
    say("decisions: %d airfield record(s) selected, %d skipped" % (len(selected), len(entries) - len(selected)))
    for record in selected:
        say("  %s -> %s" % (clean_text(record["aeroclub"]["clubId"]), clean_text(record["key"])))
    if not args.confirm:
        raise ToolError("review not finalized; repeat with --confirm to confirm these decisions")
    review["entries"] = entries
    review["finalized"] = {"decisionsSha256": decisions_hash(review["decisions"]),
                           "snapshotSha256": review["snapshotSha256"], "backupSha256": review["backupSha256"]}
    replace_file(args.review, dump(review))
    announce("review finalized", args.review)


def cmd_generate(args):
    review = load_review(args.review)
    final = review.get("finalized")
    if not isinstance(final, dict):
        raise ToolError("the review is not finalized; finalize it with --confirm first")
    snapshot, airfields = verify_inputs(review, args.snapshot, args.backup)
    if final.get("decisionsSha256") != decisions_hash(review["decisions"]) \
            or final.get("snapshotSha256") != review["snapshotSha256"] \
            or final.get("backupSha256") != review["backupSha256"]:
        raise ToolError("decisions changed after confirmation; finalize the review again")
    selected, problems = evaluate(analyze(snapshot, airfields), review["decisions"], airfields)
    if problems:
        for problem in problems:
            say("incomplete: " + problem, sys.stderr)
        raise ToolError("the review is not complete; %d problem(s) remain" % len(problems))
    write_new_file(args.out, dump(build_merge(selected, airfields)))
    announce("wrote merge file with %d airfield record(s) to %s; it is for Merge only and contains private"
          " airfield state, so protect and delete it after use" % (len(selected), clean_text(args.out)), args.out)


# ---------------------------------------------------------------- command line

def build_parser():
    parser = argparse.ArgumentParser(
        prog="aeroclub_sync.py",
        description="Prepare Aeroclub modelflight clubs for the FlightLog /data-transfer Merge workflow. "
                    "Workflow: snapshot -> review start -> review decide (per entry) -> review finalize "
                    "--confirm -> generate. The tool never contacts FlightLog or MA-DB.")
    sub = parser.add_subparsers(dest="command", required=True)
    snap = sub.add_parser("snapshot", help="fetch and sanitize the Aeroclub club list")
    snap.add_argument("--out", required=True, help="new snapshot file (never overwritten)")
    snap.add_argument("--response-file", help="sanitize a locally saved source response instead of fetching")
    snap.add_argument("--timeout", type=float, default=DEFAULT_TIMEOUT_SECONDS, help="request timeout in seconds")
    snap.set_defaults(handler=cmd_snapshot)
    review = sub.add_parser("review", help="local review steps")
    steps = review.add_subparsers(dest="step", required=True)
    start = steps.add_parser("start", help="create a review from a snapshot and an ADMIN backup")
    start.add_argument("--snapshot", required=True)
    start.add_argument("--backup", required=True)
    start.add_argument("--out", required=True, help="new review file (never overwritten)")
    start.set_defaults(handler=cmd_review_start)
    show = steps.add_parser("show", help="print entries, candidates and decisions")
    show.add_argument("review")
    show.add_argument("--candidates", type=int, default=5, help="candidates to list per entry")
    show.set_defaults(handler=cmd_review_show)
    decide = steps.add_parser("decide", help="record the decision for one entry (replaces any earlier one)")
    decide.add_argument("review")
    decide.add_argument("--entry", required=True)
    decide.add_argument("--action", required=True, choices=("create", "link", "skip"))
    decide.add_argument("--airfield", help="existing airfield key for link")
    decide.add_argument("--key", help="explicit new airfield key for create")
    decide.add_argument("--latitude", type=float, help="manual latitude when the source coordinates are flagged")
    decide.add_argument("--longitude", type=float, help="manual longitude when the source coordinates are flagged")
    decide.add_argument("--website", choices=("oda", "homepage", "none"))
    decide.add_argument("--resolve", action="append", metavar="FIELD=local|source")
    decide.add_argument("--ack", action="append", choices=ACK_CODES + (PUBLIC_ACK,))
    decide.set_defaults(handler=cmd_review_decide)
    finalize = steps.add_parser("finalize", help="validate and confirm all decisions")
    finalize.add_argument("review")
    finalize.add_argument("--snapshot", required=True)
    finalize.add_argument("--backup", required=True)
    finalize.add_argument("--confirm", action="store_true", help="confirm the complete decisions")
    finalize.set_defaults(handler=cmd_review_finalize)
    generate = sub.add_parser("generate", help="write the Merge file from a finalized review")
    generate.add_argument("--review", required=True)
    generate.add_argument("--snapshot", required=True)
    generate.add_argument("--backup", required=True)
    generate.add_argument("--out", required=True, help="new Merge file (never overwritten)")
    generate.set_defaults(handler=cmd_generate)
    return parser


def main(argv=None):
    args = build_parser().parse_args(argv)
    try:
        args.handler(args)
    except ToolError as error:
        try:
            emit("error: " + clean_text(error, 400), sys.stderr)
        except (OSError, ValueError):
            abandon(sys.stderr)  # the message has no channel left; the exit status 1 still reports the failure
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
