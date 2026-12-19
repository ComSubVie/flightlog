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
