# Bug-T27. Report all flight-import association mismatches in one response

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

Bug-T25 names the model and actual pilot for a model association failure, and Bug-T26 names the battery and actual pilot for a battery association failure. The planner still stops at the first association mismatch. A user who corrects one mismatch must retry the import to find the next one. Flight-import preview and import must collect all model and battery association mismatches from every imported data row and return them in one `400` error response without writes.

### Source

Source: user report: "Also for the implemented Bug-T25 it only shows the first mismatch. It should show all from that import."; revision `d1730215f22b23d16ae17dfef1cede59f99dba7d`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportPlanner.java:66-91` parses rows and calls `addRow` for each row; `FlightImportPlanner.java:174-196` throws on the first association failure; `frontend/src/features/dataTransfer/DataTransferView.vue:776` and `:816` display the backend `ApiError` message unchanged.

## Scope and contract

- During flight-import preview and import planning, evaluate every data row and collect all model/pilot association mismatches and battery validity mismatches from all rows instead of stopping at the first association mismatch. The model mismatch message is the exact Bug-T25 message. The battery mismatch messages are the exact Bug-T26 association and retired messages.
- For a row whose model is not associated with its actual pilot, still evaluate all referenced batteries on that row and collect any battery mismatches too. For a row with multiple invalid batteries, collect each invalid battery in `batteryKeys` order. Keep the `samePilot` unchanged-historical-edge allowance and the `sameModel` unchanged-historical-edge allowance unchanged.
- Keep the existing single-mismatch response unchanged. When exactly one association mismatch is found, return `400` with the exact single-mismatch message from Bug-T25 or Bug-T26.
- When two or more association mismatches are found, return `400` with the standard `ApiErrorResponse` whose `message` is exactly `Flight import has <N> association errors: data row <row>: <mismatch>; data row <row>: <mismatch>` with every mismatch listed in input order. `<N>` is the total mismatch count, `<row>` is the 1-based data row number excluding the header row, and `<mismatch>` is the exact single-mismatch message from Bug-T25 or Bug-T26. Within one row, list the model mismatch before battery mismatches. Do not end the message with a period. Do not add a mismatch limit.
- Keep all other validation behavior, order, status codes, messages, authorization, replacement scope, airfield availability, unresolved-key failures, duplicate-key failures, stale-preview checks, overlap checks, atomicity, and no-write behavior unchanged. Non-association failures and authorization failures keep their existing precedence and immediate failure behavior. Do not treat association errors as a partial plan: return no rows and perform no writes when any association mismatch is found.
- The frontend already displays the backend `ApiError.message` verbatim, so no frontend code, generated API type, or OpenAPI schema change is required. Confirm that existing behavior remains intact.
- Update `backend/SPEC.md` in the flight history merge and scoped replacement import section to state that model and battery association mismatches are collected across all rows, that a single mismatch keeps the individual message, and that multiple mismatches use the exact combined message format with data row numbers.
- Prerequisites: Bug-T26 (`harness/tickets/Bug-T26.md`) must be implemented and merged before this ticket because it defines the battery mismatch messages and retired-battery wording. Bug-T25 is done. Do not implement Bug-T26 in this ticket.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T27.md`
- `harness/tickets/done/Bug-T27.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`

`backend/src/` is within the built-in commit-scope allowlist. `backend/SPEC.md` is a supported exact declaration in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Add a test in `backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java` with at least three association mismatches across multiple data rows: one row with both an unassociated model and an unassociated battery, and another row with a retired battery and otherwise valid model and pilot associations. Use resolved names and deliberately different CSV context names. Assert that preview returns `400`, `$.status` is `400`, and `$.message` equals the exact combined message with the correct count, 1-based data row numbers, model-before-battery ordering, battery-key ordering, and `; ` separators. Submit the same file to import with an untrusted preview token and assert the same `400` and exact message. Assert that the database snapshot, flight count, and audit count stay unchanged.
- Add or extend a test proving that exactly one association mismatch returns the exact single-mismatch message from Bug-T25 or Bug-T26 without the combined-message prefix. Keep the existing single-mismatch model and battery tests passing.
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

- Flight-import preview and import collect all model/pilot and battery validity mismatches from every data row before failing, including both model and battery mismatches on the same row and multiple invalid batteries on one row.
- Exactly one association mismatch returns the exact single-mismatch message from Bug-T25 or Bug-T26.
- Two or more association mismatches return `400` with the standard `ApiErrorResponse`, and `message` equals `Flight import has <N> association errors: data row <row>: <mismatch>; data row <row>: <mismatch>` with the exact count, 1-based data row numbers excluding the header row, input row order, model-before-battery order within a row, battery-key order, and `; ` separators.
- The mismatch text uses the resolved model, battery, and pilot names, not CSV context columns; unchanged historical model and battery edges stay allowed.
- Association failures return no planned rows and perform no writes, audits, or token side effects; non-association failures, including airfield availability, and authorization failures keep their existing status, message, and precedence.
- The frontend still displays the backend message unchanged without frontend code changes, and no OpenAPI or generated frontend type changes are required.
- `backend/SPEC.md` documents the collection and combined message behavior, and no reviewed documentation contains a contradictory statement.
- `./gradlew test`, `./gradlew checkstyleMain`, Markdown formatting on the changed Markdown paths, and `git diff --check` pass.

## Optional: Specification changes

`backend/SPEC.md` may change as described in Scope and contract. No other specification or user-guide change is required; update another file only if the documentation search finds a contradictory statement about association error reporting.
