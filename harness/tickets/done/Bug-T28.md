# Bug-T28. Deduplicate and group flight-import association mismatches in the combined message

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/flight/FlightImportPlanner.java",
    "backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java"
  ],
  "checks": []
}
```

## Intent

Bug-T27 collects all association mismatches from every data row into one `400` response, but the message repeats the same mismatch for every data row that contains it and prefixes every entry with `data row <row>:`. A real import with the same unassociated battery on many rows produces a long, hard-to-read string. Flight-import preview and import must list each distinct association mismatch once with the data row numbers where it occurs, in a compact readable format, while keeping the single-mismatch response and all other validation behavior unchanged.

### Source

Source: user report: "The output is a long hardly readable string like `Flight import has 12 association errors: data row 214: The battery \"3s500#1 SLS Quantum Q500\" is not associated with the selected actual pilot \"Alfred Schabel\"; data row 216: ...`. Can you update that to be better readable - also it is enough to print a mismatch once instead of for every line it occours."; revision `24752ddcfecdbbf7e3271f186a18d00c9a00fbc0`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportPlanner.java` `associationErrorMessage` builds one entry per row occurrence; `frontend/src/features/dataTransfer/DataTransferView.vue:776` and `:816` display the backend `ApiError` message unchanged.

## Scope and contract

- During flight-import preview and import planning, deduplicate association mismatches by their exact individual message. Each distinct mismatch appears once in the response message. Identical mismatch text from several rows is one mismatch, not several.
- When two or more distinct association mismatches are found, return `400` with the standard `ApiErrorResponse` whose `message` is exactly `Flight import has <N> association errors: <entry>; <entry>` where each `<entry>` is `<mismatch> (data row <row>)` for a mismatch found on one data row or `<mismatch> (data rows <row>, <row>, ...)` for a mismatch found on several data rows. `<N>` is the number of distinct mismatches, not the number of row occurrences. `<mismatch>` is the exact single-mismatch message from Bug-T25 or Bug-T26. Do not end the message with a period. Do not add a mismatch limit.
- List distinct mismatch entries in order of first occurrence while scanning data rows in input order: ascending data row number, and within one row the model mismatch before battery mismatches, with multiple invalid batteries in `batteryKeys` order. Within each entry, list data row numbers in ascending input order with no duplicate row numbers, using `, ` between row numbers. Keep the `; ` separator between entries.
- When exactly one distinct association mismatch is found, even if it occurs on several data rows, return `400` with the exact single-mismatch message from Bug-T25 or Bug-T26 without the combined-message prefix and without a data row list. Keep the existing single-mismatch response unchanged.
- For a row whose model is not associated with its actual pilot, still evaluate all referenced batteries on that row and collect any battery mismatches. Keep the `samePilot` unchanged-historical-edge allowance and the `sameModel` unchanged-historical-edge allowance unchanged.
- Keep all other validation behavior, order, status codes, messages, authorization, replacement scope, airfield availability, unresolved-key failures, duplicate-key failures, stale-preview checks, overlap checks, atomicity, and no-write behavior unchanged. Non-association failures and authorization failures keep their existing precedence and immediate failure behavior. Do not treat association errors as a partial plan: return no rows and perform no writes when any association mismatch is found.
- The frontend already displays the backend `ApiError.message` verbatim, so no frontend code, generated API type, or OpenAPI schema change is required. Confirm that existing behavior remains intact.
- Update `backend/SPEC.md` in the flight history merge and scoped replacement import section to state that a single distinct mismatch keeps the individual message, and that multiple distinct mismatches use the exact deduplicated combined message format with one entry per distinct mismatch and its data row numbers.
- Prerequisites: Bug-T27 is done and merged. Do not reimplement Bug-T25 to Bug-T27 behavior that remains unchanged.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T28.md`
- `harness/tickets/done/Bug-T28.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`

`backend/src/` is within the built-in commit-scope allowlist. `backend/SPEC.md` is a supported exact declaration in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Add or update a test in `backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java` with repeated and distinct association mismatches across rows: at least one battery mismatch repeated on several data rows, one model mismatch on a different row, and one row with several invalid batteries. Use resolved names and deliberately different CSV context names, and make the input row order and `batteryKeys` order differ from any sorted order. Assert that preview returns `400`, `$.status` is `400`, and `$.message` equals the exact combined message with the distinct mismatch count, first-occurrence entry order, ascending data row lists with no duplicates, `(data row <row>)` and `(data rows <row>, <row>)` forms, model-before-battery order, `batteryKeys` order, and `; ` separators. Submit the same file to import with an untrusted preview token and assert the same `400` and exact message. Assert that the database snapshot, flight count, and audit count stay unchanged.
- Add or extend a test proving that exactly one distinct association mismatch repeated on several data rows returns the exact single-mismatch message from Bug-T25 or Bug-T26 without the combined-message prefix or a data row list. Keep the existing single-mismatch model and battery tests passing.
- Keep non-association validation, authorization, duplicate-key, unresolved-key, overlap, stale-preview, scoped-replace, and unchanged-historical-edge tests passing, including `FlightImportApiTest.managedPilotCanUpdateCreatorFlightsAndMixedForeignPilotImportIsAtomic`, `FlightImportApiTest.flightMergeHistoricalEdgesCanRemainWhileOtherAssociationsChange`, and `FlightImportApiTest.sameModelOverlapsAreRejectedAcrossCsvXlsxMergeAndScopedReplaceAtomically`.
- Documentation check: update the flight history merge and scoped replacement import wording in `backend/SPEC.md` as described above, then search `backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, and `docs/user-guide-content/` for `overlapping flight`, `A battery is not valid for the selected actual pilot`, `is not associated with the selected actual pilot`, and `Flight import has` and confirm no contradictory statement remains. Record the exact search command and result in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- No frontend build, frontend test, OpenAPI generation, or generated-type command is required because no frontend, API annotation, or schema changes are required.
- For Markdown changes, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, run `git diff --check`, and inspect the changed text for malformed structure.
- Confirm the final changed-path list contains only the execution profile paths and no generated contract or frontend declaration changes.

## One-time manual verification

None.

## Acceptance criteria

- Flight-import preview and import list each distinct association mismatch once in the combined message, grouping the data row numbers where that mismatch occurs.
- Multiple distinct association mismatches return `400` with the standard `ApiErrorResponse`, and `message` equals `Flight import has <N> association errors: <mismatch> (data row <row>); <mismatch> (data rows <row>, <row>)` with the distinct mismatch count, first-occurrence entry order, ascending unique row numbers, `(data row ...)` and `(data rows ...)` forms, model-before-battery order within a row, `batteryKeys` order, `; ` separators, and no trailing period.
- Exactly one distinct association mismatch returns the exact single-mismatch message from Bug-T25 or Bug-T26, even when several rows contain it, without the combined-message prefix or a data row list.
- The mismatch text uses the resolved model, battery, and pilot names, not CSV context columns; unchanged historical model and battery edges stay allowed.
- Association failures return no planned rows and perform no writes, audits, or token side effects; non-association failures, including airfield availability, and authorization failures keep their existing status, message, and precedence.
- The frontend still displays the backend message unchanged without frontend code changes, and no OpenAPI or generated frontend type changes are required.
- `backend/SPEC.md` documents the deduplicated combined message behavior, and no reviewed documentation contains a contradictory statement.
- `./gradlew test`, `./gradlew checkstyleMain`, Markdown formatting on the changed Markdown paths, and `git diff --check` pass.

## Optional: Specification changes

`backend/SPEC.md` may change as described in Scope and contract. No other specification or user-guide change is required; update another file only if the documentation search finds a contradictory statement about association error reporting.
