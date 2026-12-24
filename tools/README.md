# Legacy battery log converter

`tools/battery_log_convert.py` converts the legacy `batteries.db` SQLite database into a FlightLog version-1 JSON battery transfer file for preview and merge on `/data-transfer`. It uses only the Python standard library. It never contacts FlightLog, never applies changes, never reads unrelated files, and never echoes input values in diagnostics.

## Usage

```text
python3 tools/battery_log_convert.py --input <legacy.db> --output <new.json>
```

The input must contain the legacy `batteries`, `charges`, and `resistance` tables. The tool generates a new UUID transfer key for each battery and charge, sets `pilotKeys` to `[]`, and maps `battery_id`, the nonblank legacy `manufacturer`, and the nonblank legacy `name` separated by single spaces. It maps `cellCount`, `capacity`, `cRating`, `maxDischargeCRating`, `manufacturer`, `batteryType`, `cycles`, `purchaseDate`, and `status` with sentinels: unknown discharge values `-1`/`0` become null, `charge_cycles = -1` becomes null, `date_added = 1900-01-01` becomes null, and `in_use = 0` becomes `RETIRED`. Charge rows use `date` at UTC midnight, `charge` capacity, and the first `cells` voltage values. A same-date `resistance` row supplies `cellResistances` for the used cells; unmatched resistance rows are ignored and only their count is printed in the summary. Invalid used-cell or capacity values fail instead of being dropped.

The output is written atomically. A missing, corrupt, or structurally unsupported input fails with `error:` on standard error and no partial output file. Review the generated JSON, preview it on `/data-transfer` as ADMIN or an authorized PILOT, then import.

## Tests

```text
python3 tools/test_battery_log_convert.py
```

The tests use synthetic SQLite fixtures only and leave temporary files outside tracked paths.

# Markdown flight log converter

`tools/flight_log_md_convert.py` converts annual Markdown flight logs into FlightLog flight-history CSV files for preview and import on `/data-transfer`. It also writes `locations.txt`, `models.txt`, and `unmapped.md` summaries. It uses only the Python standard library. It never contacts FlightLog, never applies changes, never reads unrelated files, and never creates missing pilots, airfields, models, or batteries.

## Usage

```text
python3 tools/flight_log_md_convert.py --mapping <mapping.json> --output-dir <dir> [--timezone <IANA zone>] [--overwrite] <input.md> [<input.md> ...]
```

`--timezone` defaults to `Europe/Vienna`. The tool converts each local date and start time to a UTC `takeoffAt` value ending in `Z`. An ambiguous local time uses the earlier offset. A nonexistent local time skips its row with a warning. An unknown timezone name fails before any output is written.

`--overwrite` replaces existing generated output files in the output directory. Without it, any existing output path fails before writing. Only the generated CSV and summary files are replaced; other files in the directory stay unchanged.

The tool writes one CSV file per input file into the output directory. The file name uses the input file stem with `.csv` in place of the Markdown extension. It also writes `locations.txt` and `models.txt`. Each summary has one normalized name per line, sorted case-insensitively and deduplicated. A matched location or model uses its mapped display name. An unmatched location uses its normalized heading name. The tool also writes `unmapped.md`, which lists normalized unmapped airfield and model names under `## Airfields` and `## Models` sections, sorted case-insensitively and deduplicated. Unmatched battery ids appear under `## Batteries` as `YYYY-MM-DD <model name> <battery id>` entries.

## Mapping JSON

The mapping file supplies existing FlightLog stable keys and display names.

```json
{
  "defaultPilot": { "key": "pilot-default", "name": "Default Pilot" },
  "papaPilot": { "key": "pilot-papa", "name": "Papa Pilot" },
  "airfields": [
    {
      "key": "field-alpha",
      "name": "Field Alpha",
      "locations": ["Alpha Strip"]
    }
  ],
  "models": [
    { "key": "model-edge", "name": "Edge 540", "aliases": ["Edge"] },
    { "key": "model-cap", "name": "Cap 232", "aliases": ["Cap"] }
  ],
  "batteries": [
    {
      "key": "bat-heavy",
      "name": "Pack Heavy",
      "modelKey": "model-edge",
      "labels": ["4S 2200 Heavy"]
    },
    {
      "key": "bat-shared",
      "name": "Pack Shared",
      "modelKeys": ["model-edge", "model-cap"],
      "labels": ["#3"]
    }
  ]
}
```

`defaultPilot`, `airfields`, and `models` are required. `papaPilot` and `batteries` are optional. Each pilot has a nonblank `key` and `name`. Each airfield has a nonblank `key`, `name`, and optional `locations` string aliases. Each model has a nonblank `key`, `name`, and optional `aliases` string aliases. Each battery has a nonblank `key`, `name`, exactly one of `modelKey` for one mapped model or `modelKeys` for a nonempty unique array of mapped model keys, and optional `labels` string aliases. A battery entry whose `modelKey` is an empty or whitespace-only string is ignored, as if it were absent from the mapping. The entry `name` is always a match alias. Keys must be nonblank and at most 80 characters. Duplicate keys, duplicate normalized aliases that resolve to different entries, unresolved battery model keys, missing required properties, wrong JSON types, and invalid JSON fail before any output is written. Duplicate alias errors include the conflicting alias. Battery aliases and labels must be unique within each model; different models can each use the same label such as `#3` for different batteries.

## Tolerated Markdown grammar

Date headings use `##` with `YYYY-MM-DD` or a single-digit month or day. The tool normalizes the date to zero-padded ISO text and rejects impossible calendar dates. An empty `##` heading is ignored. A `###` heading is always a location heading. A date heading and a location heading may appear in either order. A location heading may carry a trailing coordinate parenthetical such as `(47.3, 9.9)`; the tool removes it before matching. Location and model aliases match case-insensitively after Unicode NFC normalization, trimming, and internal whitespace collapse.

Each list item uses one of two forms:

```text
<start> <duration> <details>
<start>-<end> <details>
```

Start and end times use hours and minutes with `:` or `;`. Durations accept `Nmin`, `M:SSmin`, and `M:SS`. A colon duration is minutes and seconds, so `5:30min` and `5:30` are 330 seconds. A time range uses the positive difference in seconds. A negative range, a zero duration, or an unparseable time or duration skips the row with a warning.

The details text may use whitespace-surrounded `-`, en dash, or em dash as segment separators. A leading separator after the duration is ignored. A standalone `Papa` token selects `papaPilot` and is removed from the text; without a mapped `papaPilot` the row skips with a warning. The longest mapped model name or alias prefix matches case-insensitively. After the model matches, mapped batteries for that model match their `name` and `labels` aliases in the remaining text, longest alias first. A battery entry with `modelKeys` is considered for every model it lists. A battery id suffix immediately after the model name (`#1` to `#6`, `3s`, or `4s`) that no mapped battery label matches is removed from the event text and recorded in `unmapped.md` with its date and model name. A standalone `xxx` or `crash` detail token sets the event to `crash`. Other unmatched detail text stays in the event. An empty event sets `eventIsNull` to `true`; an event over 2000 characters skips the row with a warning.

## Output files

Each CSV file has the exact 15-column FlightLog flight-history header `key`, `pilotKey`, `airfieldKey`, `modelKey`, `batteryKeys`, `takeoffAt`, `durationSeconds`, `takeoffLandingCount`, `event`, `eventIsNull`, `batteryConnectionMode`, `pilotName`, `airfieldName`, `modelName`, `batteryNames`. Records use UTF-8, LF line endings, no BOM, and RFC 4180 quoting. Text cells use the documented FlightLog leading-character apostrophe protection for `=`, `+`, `-`, `@`, tab, carriage return, and a leading literal apostrophe. Battery columns are JSON string arrays. `takeoffLandingCount` is `1` and `batteryConnectionMode` is empty. Each flight key is a deterministic lowercase UUID derived from the parsed flight identity.

Accepted rows check same-model overlaps across all input files in argument order using half-open intervals. A later overlapping row skips with a warning. A duplicate derived flight key skips with a warning.

The tool prints a deterministic summary of written files and per-input skipped-row counts to standard output. It prints each skipped row to standard error as `warning: <input-basename>:<line>: <reason>` without echoing the log line or private values. The tool exits `0` after writing outputs even when rows are skipped.

## Errors

Missing or unreadable inputs, invalid mapping data, invalid timezone values, duplicate output names, existing output paths without `--overwrite`, output write failures, and invalid arguments fail with exit code `1`, an `error: ` message on standard error, and no traceback. The tool never overwrites an existing file by default and leaves no new partial output file after a fatal failure. With `--overwrite`, it stages every generated file before replacing the output files. Run `python3 tools/flight_log_md_convert.py --help` for all options.

## Workflow

1. Write a mapping file with existing FlightLog stable keys and display names. You can create a draft from an ADMIN backup with `tools/backup_to_mapping.py`, then fill in battery model links and aliases. Do not commit the mapping or generated files.
2. Run the converter against the Markdown logs.
3. Review `locations.txt`, `models.txt`, and `unmapped.md`, and fix missing mappings before repeating the run with `--overwrite` if needed.
4. Open `/data-transfer` as ADMIN or a managing PILOT and preview each generated CSV before importing it.
5. Delete the mapping file and generated CSV and summary files when done.

## Tests

```text
python3 tools/test_flight_log_md_convert.py
```

The tests use synthetic Markdown and mapping fixtures in temporary directories only. They do not read real flight logs, mapping files, or FlightLog data.

# Backup mapping draft helper

`tools/backup_to_mapping.py` creates a draft mapping JSON for `tools/flight_log_md_convert.py` from a FlightLog ADMIN version-1 backup downloaded on `/data-transfer`. It uses only the Python standard library. It never contacts FlightLog, never applies changes, and writes only stable keys and display names from the backup.

## Usage

```text
python3 tools/backup_to_mapping.py --backup <backup.json> --output <mapping.json> [--default-pilot <key-or-name>] [--papa-pilot <key-or-name>] [--update]
```

`--default-pilot` accepts a stable pilot key or a unique exact pilot display name. If you omit it, the tool uses the existing `defaultPilot` in update mode or the only pilot in the backup, and fails when the backup has several pilots and no existing selection. `--papa-pilot` is optional and sets `papaPilot`.

The draft lists every backup airfield, model, and battery with its stable `key`, `name`, and empty alias arrays. Each battery starts with an empty `modelKey` because the backup does not record which model each battery belongs to. Fill in each battery `modelKey`, or replace it with `modelKeys` when one battery is used with several models; batteries left with an empty `modelKey` are ignored by the converter. Add log aliases in `locations`, `aliases`, and `labels`, and remove entries you do not want before running the converter. Every assigned battery model key must resolve to a mapped model.

`--update` updates an existing mapping file instead of rejecting it. It keeps manual `locations`, `aliases`, and `labels` arrays, each battery `modelKey` or `modelKeys`, entries whose keys are not in the backup, and other fields and top-level keys. It refreshes display names from the backup, appends new backup airfields, models, and batteries, and keeps the existing `defaultPilot` and `papaPilot` unless a selector option changes them. If the output file does not exist, `--update` creates a new draft.

Without `--update`, the output file is new and an existing output path is rejected. New and updated files are written atomically with mode `0600`. Missing or unreadable input, invalid JSON, a non-version-1 backup, malformed records or existing mapping data, duplicate keys, keys longer than 80 characters, invalid selectors, invalid arguments, and output failures exit with code `1`, print `error: ` on standard error, and leave no partial output file. An existing mapping file is replaced only after the full updated mapping is staged. The draft contains only keys and names from the backup, but treat the backup and draft as sensitive files and delete them when done.

## Tests

```text
python3 tools/test_backup_to_mapping.py
```

The tests use synthetic version-1 backups in temporary directories only. They do not read real backups, mappings, or FlightLog data.

# Aeroclub sync tool

`tools/aeroclub_sync.py` prepares Aeroclub modelflight clubs for the existing FlightLog Merge workflow. It reads an ADMIN version-1 backup and the Aeroclub club list. You review each club and record decisions. The tool then writes a JSON file for `/data-transfer` Merge.

The tool does not connect to FlightLog, does not apply changes, and does not contact MA-DB. FlightLog has no Aeroclub sync button or source-fetch route.

## Prerequisites

- Python 3.9 or newer. Only the standard library is used.
- Permission to use the Aeroclub club list. The reviewed source is `https://aeroclub.at/de/sportverband/sektionen/modellflug/vereine`. It requests `POST https://aeroclub.at/ws_php/filialfinder/gmap_vereine.php` with `sparte=modellflug` and empty `bundesland` and `vereinsname`. Use the source only with the owner's authorization.
- An ADMIN backup exported from `/data-transfer`.

## Sensitive files

- The backup contains password hashes and private history. Keep it private and delete it when done.
- The review file and the generated Merge file contain local airfield names, owners, visibility and shares. They are created with mode `0600`. Protect and delete them when done.
- The source response contains unrelated personal and financial fields. The tool never writes them. It keeps only the club ID, `vereinsnummer`, `zvr`, club name, expanded-detail coordinates, and the two optional links. Do not save raw source responses.
- The tool never copies other backup collections. The generated file has empty arrays for everything except the selected airfields.

## Workflow

1. `snapshot` fetches the club list and writes a sanitized snapshot. Use `--response-file FILE` to sanitize a locally saved response instead of fetching.
2. `review start` compares the snapshot with the backup and writes a review file.
3. `review show` prints each club with flags and candidate airfields.
4. `review decide` records one decision per club. It replaces an earlier decision for the same club.
5. `review finalize --confirm` checks that every decision is complete and confirms them.
6. `generate` writes the Merge file.

Every output path must be new. The tool never overwrites a file and never leaves a partial file after a failure. If `snapshot` reports `source unreachable` on macOS because Python finds no local issuer certificate, set `SSL_CERT_FILE=/etc/ssl/cert.pem` for that command. Do not disable certificate checks.

```text
python3 tools/aeroclub_sync.py snapshot --out snapshot.json
python3 tools/aeroclub_sync.py review start --snapshot snapshot.json --backup backup.json --out review.json
python3 tools/aeroclub_sync.py review show review.json
python3 tools/aeroclub_sync.py review decide review.json --entry 0001 --action link --airfield my-field-key
python3 tools/aeroclub_sync.py review finalize review.json --snapshot snapshot.json --backup backup.json --confirm
python3 tools/aeroclub_sync.py generate --review review.json --snapshot snapshot.json --backup backup.json --out merge.json
```

Run `python3 tools/aeroclub_sync.py --help` and add `--help` to any command for all options.

## Decisions

Each club entry has an ID. It is the club ID, or `ID#2`, `ID#3` for further locations of the same club.

| Option | Meaning |
| --- | --- |
| `--action create` | Create a new public airfield. Its key is `aeroclub-<club id>`, made unique against the backup. `--key KEY` sets a key. |
| `--action link --airfield KEY` | Link to the existing airfield with that stable key. This is always an explicit choice. |
| `--action skip` | Make no airfield change. |
| `--website oda\|homepage\|none` | Choose the website. Required when both links exist. If only one exists, it is proposed. |
| `--latitude N --longitude N` | Manual coordinates. Accepted only when the source coordinates are flagged. |
| `--resolve FIELD=local\|source` | Resolve a conflict on `name`, `latitude`, `longitude` or `websiteUrl`. |
| `--ack CODE` | Acknowledge `multiple_locations`, `ambiguous_match`, `identity_changed` or `make_public`. |

### Flags

- `coordinates_missing`, `coordinates_malformed`, `coordinates_out_of_range`, `coordinates_zero_zero`: the expanded-detail coordinates are unusable. The marker fallback position is never used. A create or link needs valid manual coordinates.
- `multiple_locations`: the source lists the club more than once. Select at most one location and skip the others.
- `ambiguous_match`: several local airfields share the club name. Check the candidates by key and position.
- `identity_changed`: the stored club number or ZVR of the linked airfield differs from the source, or another club ID with the same club number or ZVR is already linked to an airfield (the club ID may have changed). The tool never rebinds a link.
- `identity_collision`: the club ID is linked to several airfields. Resolve this in FlightLog first.
- `invalid_name`: the source name is unusable. Skip the entry.
- `unsafe_url`: a link was not an absolute `http` or `https` URL that the tool can prove the backend accepts, and was dropped. The tool requires a domain-name host (IPv4 and IPv6 addresses, including IPv6 zone IDs, are flagged and never written), no credentials, only characters that `java.net.URI` allows, and at most 2048 UTF-16 code units (names and identifiers use the backend's UTF-16 limits too). The host rule is the same as for local airfield websites; the tool is stricter only for ports above 65535, so it can drop a link that a local airfield website could use. A link without a scheme is the most common cause.

### Visibility

An Aeroclub-linked airfield is always public. `review show` marks private candidates. Linking a private airfield needs `--ack make_public`: it confirms that the airfield becomes public for all readers. Its owner and shares stay unchanged. Without the confirmation the review is incomplete. FlightLog rejects any later change that would leave a linked airfield private, in an ordinary update and in a backup Merge or Replace. Unlinked private airfields keep their current privacy. A create action never reuses an existing key, so public visibility never links or overwrites an airfield by itself.

### Conflicts

For a linked airfield, a field follows the source only while the local value still equals the last-synchronized value. If only the local value changed, it is kept. If both changed and differ, you must choose `local` or `source`. An empty local value counts as a value: a website cleared locally is kept while the source is unchanged, and a website removed at the source (or `--website none`) clears the local website when the local value still equals the last-synchronized value, otherwise it is a conflict. The generated record always carries `websiteUrl` explicitly (`null` clears it), because Merge keeps an omitted value. The first link of an unlinked airfield asks for a choice on every field that differs, except that an empty local field takes the reviewed source value. The reviewed source value becomes the new last-synchronized value even when you keep the local value.

A club that is already linked can only be linked again to its own airfield. A linked airfield is never rebound to another club. A missing source club never deletes anything.

## Generated file

The file is a complete version-1 backup shape. All collections except `airfields` are empty. Matched records contain the stable `key`, `name`, `latitude`, `longitude`, optional `websiteUrl`, and `aeroclub`. Omitted local fields, owner and shares are preserved by Merge. Every record in the file is `PUBLIC`: an Aeroclub-linked airfield is always public.

It also contains `airfieldMergePrecondition`. It holds the expected complete state of every selected airfield and the expected holder of every club ID. If anything changed in FlightLog after the backup, preview and import return `409`. Export a fresh backup and review again. The file works only for Merge. Replace rejects it.

## Errors

The tool prints `error: ...` and exits with `1`. Messages never contain source or backup values. Usage errors exit with `2`.

- A timeout, HTTP failure, oversized, malformed or incomplete source response fails. A partial response is never a successful empty review. The default timeout is 20 seconds and the response limit is 8 MiB. `--timeout` takes seconds greater than 0 and at most 3600; other values (zero, negative, `nan`, `inf`) are refused with an error before anything is fetched or written (write a negative value as `--timeout=-1`).
- A snapshot, backup or review file is checked every time it is loaded. A snapshot that the `snapshot` command did not produce (for example a hand-edited one with an IP-address link, a wrong coordinate type, an overlong integer coordinate or an overlong name) is refused: create a new snapshot. A backup airfield or a source identifier with text that is not valid Unicode (an unpaired surrogate) is refused. Every backup airfield is checked against the FlightLog rules, whether or not it is selected, and a backup with an invalid airfield is refused before a review is created: a name that is blank or longer than 120 UTF-16 code units (blank means only Java whitespace, as in FlightLog: a tab, U+001C or U+3000 is blank, but U+0085, U+00A0, U+2007 and U+202F are valid name characters); a website that is not `null` and not an absolute `http` or `https` URL with a domain-name host (never an IPv4 or IPv6 address, as for a source link), no credentials and at most 2048 UTF-16 code units (the refusal names only the airfield position, never the URL; the port may be any number up to 2147483647, leading zeros ignored, as `java.net.URI` reads it); a visibility other than exactly `PUBLIC` or `PRIVATE`; an elevation that is not a finite number from -100000 to 100000; a latitude or longitude that is not a finite number (`NaN`, `Infinity`, `1e400`, an overlong integer) or is outside -90..90 or -180..180. The Aeroclub provenance is checked the way FlightLog checks it on import. A damaged review decision or review entry (including a duplicate or non-text entry ID, or an overlong integer) is refused. A source name with such text is flagged `invalid_name`. Every file the tool writes is strict JSON. Nothing is written when one of these checks fails, and the tool never shows a traceback or any input value.
- After a file has been written, the tool prints a result message. Characters that the terminal encoding cannot show are escaped. If the message cannot be printed because standard output is closed or its reader has gone away (tested: `>&-` and a pipe without a reader, for `snapshot`, `review decide`, `generate` and `review show`), the tool exits with `1`. After a write it says that the output file was written, so check the file before repeating the command. A command that writes nothing, such as `review show`, says `cannot write the output`. The tool then also stops Python from flushing the broken output again, so there is no `Exception ignored` message and the exit status is not `120`. If the error message itself cannot be printed, the exit status is still `1`. A full disk is not tested. The tool has no catch-all error message: an unexpected programming error would show a Python traceback.
- Changed snapshot or backup after `review start`: `the source snapshot changed` or `the input backup changed`. Start a new review.
- Changed decision after `review finalize`: the review is no longer finalized. Confirm again.
- Incomplete decisions are listed one per line with `incomplete:`.

## Complete example

```text
python3 tools/aeroclub_sync.py snapshot --out snapshot.json
python3 tools/aeroclub_sync.py review start --snapshot snapshot.json --backup backup.json --out review.json
python3 tools/aeroclub_sync.py review show review.json
python3 tools/aeroclub_sync.py review decide review.json --entry 0042 --action link --airfield wels-modellflug --website homepage
python3 tools/aeroclub_sync.py review decide review.json --entry 0043 --action create --latitude 47.9 --longitude 13.9
python3 tools/aeroclub_sync.py review decide review.json --entry 0044 --action skip
python3 tools/aeroclub_sync.py review finalize review.json --snapshot snapshot.json --backup backup.json --confirm
python3 tools/aeroclub_sync.py generate --review review.json --snapshot snapshot.json --backup backup.json --out merge.json
```

Then open `/data-transfer` as ADMIN, select `merge.json`, preview Merge, check the counts, and import. Export a new backup and repeat to confirm that unchanged clubs are no-ops. Delete the backup, review and Merge files when done.

## Source response format

The tool reads a JSON list of club entries, or an object with a list under `vereine`, `markers`, `data` or `clubs`. Each entry has the club fields in a `data` object, or at its top level. The fields are `id`, `vereinsname`, `vereinsnummer`, `zvr`, `oda_lat`, `oda_lng`, `oda_link` and `homepage`. Everything else is ignored.

## Tests

```text
PYTHONDONTWRITEBYTECODE=1 python3 tools/test_aeroclub_sync.py
```

The tests set `sys.dont_write_bytecode`, so they leave no `__pycache__` behind. `--key` for `create` is rejected when the key already belongs to an airfield in the backup or to another decision, so a create can never overwrite an existing airfield.

The tests use synthetic data and a local test server on `127.0.0.1`.
