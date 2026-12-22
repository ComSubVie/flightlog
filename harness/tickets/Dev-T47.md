# Dev-T47. Convert Markdown flight logs to flight-import CSV and summaries

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/gates/CommitScopeTest.java",
    "harness/gates/commit-scope.java",
    "tools/README.md",
    "tools/flight_log_md_convert.py",
    "tools/test_flight_log_md_convert.py"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["python3", "tools/test_flight_log_md_convert.py"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    }
  ]
}
```

## Intent

The owner keeps annual flight logs as Markdown files and wants to import those flights into FlightLog. Add an offline, standard-library Python tool that turns the Markdown logs into FlightLog flight-history CSV import files, stable-key summaries, and text lists of locations and models. The tool does not contact FlightLog, does not apply changes, and does not create missing pilots, airfields, models, or batteries.

Authoring-time bounded feasibility inspection of the two untracked input files found that `../Flightlog 2025.md` (SHA-256 `a688aaf0ae9aafac4b20fb96d863e1aa68c73dec819a09208fc66d50e6854afb`) has 398 flight items across 55 date headings and 6 location headings. `../Flightlog 2026.md` (SHA-256 `93f23a34de5c5db92dd11132183bbd8810a7967f3a6f1174d7b964902a76ed76`) has 364 flight items across 53 date headings and 12 location headings, including two dates written in the location position. Observed variations include start time plus duration in `Nmin`, `M:SSmin`, and `M:SS` forms, start-end time ranges, a semicolon time separator, a single-digit day in one date, a noncanonical date, one blank date heading, one location written with `##`, two swapped date/location heading pairs, one section without a location, one negative time range, model spelling variants, battery detail text, and the `Papa` pilot marker. The converter handles the general grammar and these tolerated heading normalizations. Tests use synthetic fixtures and never read these files.

## Scope and contract

- Add `tools/flight_log_md_convert.py` using only the Python 3.9+ standard library. The CLI is `python3 tools/flight_log_md_convert.py --mapping <mapping.json> --output-dir <dir> [--timezone <IANA zone>] <input.md> [<input.md> ...]`. `--timezone` defaults to `Europe/Vienna`. The tool never contacts FlightLog, never reads unrelated files, never reads FlightLog credentials or backups, and never applies changes.
- The mapping JSON file supplies the existing FlightLog stable keys and display names. Its required top-level object has `defaultPilot` with nonblank `key` and `name`, optional `papaPilot` with nonblank `key` and `name`, and the arrays `airfields`, `models`, and optional `batteries`. Each airfield entry has nonblank `key`, `name`, and optional `locations` string aliases. Each model entry has nonblank `key`, `name`, and optional `aliases` string aliases. Each battery entry has nonblank `key`, `name`, `modelKey` that resolves to a mapped model key, and optional `labels` string aliases. The entry `name` is always a match alias. Keys must be nonblank and at most 80 characters because they become flight-import keys. Duplicate model, airfield, or battery keys, duplicate normalized aliases that resolve to different entries, unresolved battery `modelKey` values, missing required properties, wrong JSON types, and invalid JSON fail before any output is written.
- Match airfield headings after Unicode NFC normalization, trimming, collapsing internal whitespace, and removing a trailing coordinate parenthetical such as `(47.3, 9.9)`. Match airfield `name` and `locations` aliases case-insensitively. Keep the normalized heading without the coordinate parenthetical as the location name for summaries. A section whose heading does not match a mapping airfield skips its flight rows with a warning, and its normalized name still appears in `locations.txt`.
- Parse a date heading in `##` form. Accept zero-padded `YYYY-MM-DD` and a date with a single-digit month or day, normalize it to ISO zero-padded text, and reject impossible calendar dates. Ignore an empty `##` heading. Open a new section when a date heading and a location heading are present in either order, and accept a non-date `##` heading as a location heading when it follows an already open date. A `###` heading remains a location heading. Rows with no current date or no current location skip with a warning.
- Parse each list item in one of two forms: `<start> <duration> <details>` or `<start>-<end> <details>`. Start and end times use hours and minutes, with `:` or `;` accepted as the separator. Duration accepts `Nmin`, `M:SSmin`, and `M:SS`; a colon duration is minutes and seconds, so `5:30min` and `5:30` are 330 seconds. A start-end range computes the positive difference in seconds. Reject a negative range, a zero duration, or an unparseable time or duration. Preserve source order for accepted rows.
- Convert the local date and start time to a UTC instant with `zoneinfo` and emit ISO-8601 text ending in `Z`. Accept a nonexistent local time only by skipping its row with a warning. For an ambiguous local time, use the earlier offset. Reject an unknown timezone name before writing output. The FlightLog import row is the exact 15-column order `key`, `pilotKey`, `airfieldKey`, `modelKey`, `batteryKeys`, `takeoffAt`, `durationSeconds`, `takeoffLandingCount`, `event`, `eventIsNull`, `batteryConnectionMode`, `pilotName`, `airfieldName`, `modelName`, `batteryNames`.
- Derive each flight `key` deterministically from a fixed UUID namespace and the canonical parsed flight identity so repeated runs over the same input produce the same key and distinct flights produce distinct keys. The key is a lowercase hyphenated UUID string and never exceeds 80 characters. Skip a later row with a warning when its derived key duplicates an already accepted row. Set `takeoffLandingCount` to `1` and `batteryConnectionMode` to the empty string. Set `eventIsNull` to `true` and `event` to the empty string when the residual detail text is empty; otherwise set `eventIsNull` to `false` and write the residual text. Skip a row whose event exceeds 2000 characters with a warning.
- Parse the details after the start and duration. Treat whitespace-surrounded `-`, en dash, and em dash as detail segment separators and ignore a leading separator after the duration. A standalone case-insensitive `Papa` token anywhere in the model or detail text selects `papaPilot` and is removed from the text; when `papaPilot` is absent, skip that row with a warning. Match the longest model `name` or `aliases` prefix case-insensitively after Unicode NFC normalization and whitespace collapse, and remove the matched model text. A row with no model match skips with a warning. After model matching, match battery entries whose `modelKey` equals the matched model key against their normalized `name` and `labels` aliases in the remaining detail text, longest alias first and case-insensitively. Remove matched battery text, add each matched battery key and display name once in encounter order, and write both as JSON string arrays in `batteryKeys` and `batteryNames`. Leave unmatched detail text in the event text so crash notes, capacity values, and unknown detail remain visible. Use mapping display names for `pilotName`, `airfieldName`, `modelName`, and `batteryNames`; every display-name column is nonblank.
- Check accepted rows for same-model overlap using mapped model keys and half-open intervals `[takeoffAt, takeoffAt + durationSeconds)` across all supplied input files in argument order. Endpoint-adjacent intervals do not overlap. Skip a later row that overlaps an already accepted row with a warning so the generated file passes FlightLog's same-model overlap validation against its own rows. Do not try to detect overlaps against existing FlightLog state.
- Write one CSV file per input file into the output directory, named from the input file stem with `.csv` replacing `.md`. Fail before writing when two inputs produce the same output name. Write `locations.txt` and `models.txt` in the output directory. Each summary has one normalized name per line, sorted case-insensitively with a stable tie-breaker and deduplicated. Use the mapped display name for a matched location or model and the normalized raw name for an unmatched one. Print a deterministic summary of written files and skipped-row counts to standard output. Print each skipped row to standard error as `warning: <input-basename>:<line>: <reason>` with a stable reason and without echoing the full log line or private values. Exit 0 after writing outputs even when rows are skipped.
- Emit UTF-8 CSV with the exact 15-column header, LF records, and RFC 4180 quoting. Apply the documented FlightLog CSV leading-character apostrophe protection to text cells: double a leading literal apostrophe and prefix a literal apostrophe to values starting with `=`, `+`, `-`, `@`, tab, or carriage return. Produce no BOM. The generated CSV must be acceptable to the existing FlightLog flight-history preview and import contract, which resolves references only by stable keys.
- Never overwrite an existing file and never leave a partial output file after a fatal failure. Missing or unreadable inputs, invalid mapping data, invalid timezone, missing or unreadable input files, duplicate output names, existing output paths, output write failures, and invalid arguments fail with exit code 1, no traceback, an `error: ` message on standard error, and no newly written output file. `--help` exits 0 and documents usage. Restore no partial directory content after a failure. The tool does not change backend, frontend, contracts, dependencies, or product specifications.
- Add exact gate declarations for `tools/flight_log_md_convert.py` and `tools/test_flight_log_md_convert.py` to `harness/gates/commit-scope.java` without adding a directory prefix, wildcard, or unrelated path. Keep existing gate behavior. `tools/README.md` is already declarable.
- Update `tools/README.md` with the usage, mapping JSON shape, tolerated log grammar, output files, skip/warning behavior, timezone default, and the workflow to review the summaries and preview each CSV on `/data-transfer` before import.
- Prerequisites: None.

### Lesson provenance

None.

### Ticket-assigned gate extensions

- `tools/flight_log_md_convert.py`
- `tools/test_flight_log_md_convert.py`

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T47.md`
- `harness/tickets/done/Dev-T47.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/gates/CommitScopeTest.java`
- `tools/README.md`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- In `tools/test_flight_log_md_convert.py`, use synthetic Markdown and mapping fixtures only and temporary directories outside tracked paths. Set `sys.dont_write_bytecode = True` and invoke the tool as a subprocess through its public CLI. Do not read `../Flightlog 2025.md`, `../Flightlog 2026.md`, or any real mapping or FlightLog data.
- Cover both item grammars and all duration forms, including `5min`, `6:30min`, `6:30`, and `13:00-13:05`, and assert exact `durationSeconds`. Include a semicolon time separator. Assert exact UTC `takeoffAt` values for a `Europe/Vienna` winter case and a summer case, an earlier-offset ambiguous time, and a nonexistent DST local time that skips with a warning.
- Cover heading normalization: zero-padded date, single-digit day date, impossible date rejection, empty `##` heading, `##` location followed later by date, `###` date and location in swapped order, coordinate parenthetical removal, and missing date or missing location warnings.
- Cover model alias matching with case differences and longest alias prefix, `Papa` detection with and without `papaPilot`, battery matching scoped to a model key with multiple labels and deduplication, residual event text, empty event with `eventIsNull=true`, and default `takeoffLandingCount=1` with empty `batteryConnectionMode`.
- Assert the exact 15-column CSV header, RFC 4180 quoting, leading-character apostrophe protection, JSON array column syntax, nonblank display-name columns, key length bound, and deterministic equal keys across two runs plus distinct keys for distinct rows. Assert `locations.txt` and `models.txt` sorted deduplicated content for matched and unmatched names.
- Cover skip-and-report behavior for unparseable time, negative range, zero duration, unmapped airfield, unmapped model, unmapped `Papa` pilot, missing location, event over 2000 characters, duplicate derived key, and same-model overlap across input files and aliases. Assert the skipped rows are absent, other rows remain, warning line numbers and stable reasons are present, standard output counts are correct, and the exit code is 0.
- Cover fatal failures: missing input, unreadable input, invalid JSON mapping, duplicate mapping keys or aliases across entries, unresolved battery `modelKey`, missing required mapping properties, wrong types, invalid timezone, duplicate input output stem, existing output path, output write failure, and invalid arguments. Assert exit code 1, `error: ` on standard error, no traceback, and no partial output file. Assert `--help` exits 0 and documents the options.
- In `harness/gates/CommitScopeTest.java`, add bounded fixtures for each new tool path proving declared acceptance and undeclared rejection, plus neighboring paths such as `tools/flight_log_md_convert_extra.py`, `tools/flight_log_md_convert.py.bak`, and `tools/test_flight_log_md_convert_extra.py` rejected even when declared, and the `tools/` directory allowance rejected. Keep every existing fixture passing.

Standard project checks:

- From the repository root, run `python3 tools/test_flight_log_md_convert.py`.
- From the repository root, run `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`. Confirm the commit-scope fixture count grew by at least one declared and one undeclared fixture for each new exact path and every fixture passed.
- From the repository root, probe the public gate with temporary changed-path and allowance files: each new path passes when declared and fails without declaration, and each named neighboring path fails.
- No backend, frontend, OpenAPI, dependency, or application build checks apply because no application, API annotation, manifest, or generated contract file changes.
- For the Markdown change in `tools/README.md`, before committing confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="tools/README.md"` from the repository root, review the changed files, run `git diff --check`, and verify the documented usage against the implemented CLI. The Evaluator reruns Prettier check mode on `tools/README.md`.

## One-time manual verification

None required for acceptance; tests use synthetic fixtures. Optional operator check: run the tool with a local mapping file against the two untracked annual logs, inspect the generated location and model summaries, then preview each generated CSV on `/data-transfer` as ADMIN or a managing PILOT before importing. Do not include generated CSV files or real mapping data in the repository.

## Acceptance criteria

- The CLI turns synthetic Markdown flight logs into one valid FlightLog 15-column flight-history CSV per input file plus sorted, deduplicated `locations.txt` and `models.txt` summaries, using only the Python standard library and existing FlightLog stable keys from the mapping input.
- Both item grammars and all documented duration forms, heading normalizations, timezone conversions, model and battery alias matching, `Papa` pilot selection, residual event text, and default count and connection mode behave as specified. Negative ranges, zero durations, nonexistent DST times, missing sections, unmapped references, duplicate keys, oversize events, and same-model overlaps skip with deterministic warnings and do not block valid rows.
- The generated CSV has the exact schema, quoting, apostrophe protection, nonblank display context, key constraints, and JSON array columns required by the existing FlightLog flight-import parser, and repeated runs produce identical deterministic keys.
- Fatal mapping, input, timezone, argument, and output-path failures exit 1 with an `error: ` message, no traceback, and no partial or overwritten output. Skipped rows still produce successful output with warnings and exit 0.
- The new tool paths are declared exactly in the commit-scope gate, neighboring paths remain rejected, and all gate self-tests and the Markdown check pass. `tools/README.md` matches the implemented behavior. No application source, API contract, generated contract, dependency manifest, or product specification changes.

## Optional: Specification changes

None.
