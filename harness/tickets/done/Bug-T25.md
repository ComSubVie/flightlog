# Bug-T25. Include model and pilot names in flight-import association errors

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

A flight-import preview or import fails with `400` when an incoming flight references a model that is not associated with that row's actual pilot. The error message is currently the fixed text `The model is not associated with the selected actual pilot`, so the user cannot tell which model or pilot association is missing. The frontend shows the backend `ApiError` message directly. The error message must name the resolved model and actual pilot while preserving every validation, authorization, status, and no-write rule.

### Source

Source: user report: "When trying to import flights I get an error \"The model is not associated with the selected actual pilot\". It should print which model / pilot association is missing."; revision `b6f2fa2abd77af105512872a4b818688fbd46494`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportPlanner.java:174-196` throws the fixed message at line 180; `frontend/src/features/dataTransfer/DataTransferView.vue:776` and `:816` display the backend `ApiError` message unchanged.

## Scope and contract

- When a flight-import proposal's resolved model is not associated with its resolved actual pilot, reject the request with the standard `400` `ApiErrorResponse` whose `message` is exactly `The model "<model name>" is not associated with the selected actual pilot "<pilot name>"`. Use the resolved `AircraftModel.name` and `Pilot.name` values from the referenced records, not the CSV context name columns.
- Keep the existing `sameModel` allowance for a matched existing flight whose pilot and model are unchanged. Keep all other validation ordering, authorization, staleness, overlap, atomicity, status codes, `ApiErrorResponse` shape, and no-write behavior unchanged.
- Do not change other flight-import error messages, including airfield availability, battery validity, unresolved stable keys, invalid rows, and duplicate flight keys.
- The frontend already displays the backend `ApiError.message` verbatim, so no frontend code, generated API type, or OpenAPI schema change is required. Confirm that existing behavior remains intact.
- Update `backend/SPEC.md` in the flight history merge and scoped replacement import section to state that a model and actual-pilot association failure returns `400` with a message that names the resolved model and actual pilot.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T25.md`
- `harness/tickets/done/Bug-T25.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`

`backend/src/` is within the built-in commit-scope allowlist. `backend/SPEC.md` is a supported exact declaration in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Add a test in `backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java` that creates an unassociated model/pilot pair, submits a flight CSV row for the second pilot that references the first pilot's model, and sets the `pilotName` and `modelName` context columns to deliberately different text. Assert that `POST /api/flight-transfers/preview` returns `400`, `$.status` is `400`, and `$.message` equals the exact message with the resolved model name and resolved actual-pilot name, not the context column values. Assert that the database snapshot, flight count, and audit count stay unchanged.
- Keep the existing associated-model, unchanged historical relationship, authorization, preview, and import tests passing, including `FlightImportApiTest.previewBindsExactFileAndImportUpdatesMatchingFlightAtomically`, `FlightImportApiTest.managedPilotCanUpdateCreatorFlightsAndMixedForeignPilotImportIsAtomic`, and `FlightImportApiTest.batteryPilotAssociationChangesInvalidateFlightImportPreviewState`. These tests cover the allowed association paths and adjacent validation behavior.
- Documentation check: update the flight history merge and scoped replacement import wording in `backend/SPEC.md` as described above, then search `backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, and `docs/user-guide-content/` for `The model is not associated with the selected actual pilot` and `not associated with the selected actual pilot` and confirm no contradictory statement remains. Record the exact search command and result in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- No frontend build, frontend test, OpenAPI generation, or generated-type command is required because no frontend, API annotation, or schema changes are required.
- For Markdown changes, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, run `git diff --check`, and inspect the changed text for malformed structure.
- Confirm the final changed-path list contains only the execution profile paths and no generated contract or frontend declaration changes.

## One-time manual verification

None.

## Acceptance criteria

- A flight-import preview whose model is not associated with the row's actual pilot returns `400` with the standard `ApiErrorResponse`, and `message` equals `The model "<resolved model name>" is not associated with the selected actual pilot "<resolved pilot name>"`.
- The message uses the resolved `AircraftModel.name` and `Pilot.name`, not the CSV context `modelName` or `pilotName` columns.
- The failed preview writes no data, creates no audit entries, and leaves the database snapshot unchanged; existing associated-model, unchanged historical relationship, authorization, preview, import, and other validation behavior stays unchanged.
- The frontend still displays the backend message unchanged without frontend code changes, and no OpenAPI or generated frontend type changes are required.
- `backend/SPEC.md` documents that association failures name the resolved model and actual pilot, and no reviewed documentation contains a contradictory fixed-message statement.
- `./gradlew test`, `./gradlew checkstyleMain`, Markdown formatting on the changed Markdown paths, and `git diff --check` pass.

## Optional: Specification changes

`backend/SPEC.md` may change as described in Scope and contract. No other specification or user-guide change is required; update another file only if the documentation search finds a contradictory statement about the fixed error message.
