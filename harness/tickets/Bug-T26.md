# Bug-T26. Name the battery and actual pilot in flight-import battery errors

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

A flight-import preview or import fails with `400` when a referenced battery is not available to the row's actual pilot. The current error message is the fixed text `A battery is not valid for the selected actual pilot`, so the user cannot tell which battery, which pilot, or which condition caused the failure. Batteries already support multiple pilot associations through Feature-T31 and `BatteryResponse.pilots`; do not change that model. The error message must name the resolved battery and actual pilot for an association mismatch, and name the resolved battery and retired state for a retired battery.

### Source

Source: user report: "Now I get \"A battery is not valid for the selected actual pilot\". Do batteries belong to a single pilot? Than that should change. And the import warning should show the mismatch."; revision `d1730215f22b23d16ae17dfef1cede59f99dba7d`; `backend/src/main/java/com/flightlog/backend/flight/FlightImportPlanner.java:188-196` throws the fixed message at line 194; `backend/src/main/java/com/flightlog/backend/battery/BatteryResponse.java:12` exposes the multi-pilot `pilots` list; `frontend/src/features/dataTransfer/DataTransferView.vue:776` and `:816` display the backend `ApiError` message unchanged.

## Scope and contract

- When a new or changed flight-import flight references a battery that is not associated with its resolved actual pilot, reject the request with the standard `400` `ApiErrorResponse` whose `message` is exactly `The battery "<battery name>" is not associated with the selected actual pilot "<pilot name>"`. Use the resolved `Battery.name` and `Pilot.name` values from the referenced records, not the CSV `batteryNames` or `pilotName` context columns.
- When the battery is associated with the resolved actual pilot but is retired, reject the request with the standard `400` `ApiErrorResponse` whose `message` is exactly `The battery "<battery name>" is retired and cannot be used for flights`. Use the resolved `Battery.name`.
- When a battery fails both conditions, return the missing-association message. Preserve the `samePilot` unchanged-historical-battery allowance: a matched existing flight with the same pilot may keep its existing battery even after that battery is retired or loses a pilot association.
- Keep the existing multi-pilot battery model, association endpoints, response shape, active/retired status rules, validation ordering, authorization, staleness, overlap checks, atomicity, status codes, `ApiErrorResponse` shape, and no-write behavior unchanged. Do not add or remove battery pilot associations during flight import.
- Do not change other flight-import error messages, including model/pilot association errors from Bug-T25, airfield availability, unresolved stable keys, invalid rows, and duplicate flight keys.
- The frontend already displays the backend `ApiError.message` verbatim, so no frontend code, generated API type, or OpenAPI schema change is required. Confirm that existing behavior remains intact.
- Update `backend/SPEC.md` in the flight history merge and scoped replacement import section to state that a battery association failure returns `400` naming the resolved battery and actual pilot, and that a retired-battery failure returns `400` naming the resolved battery.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T26.md`
- `harness/tickets/done/Bug-T26.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`

`backend/src/` is within the built-in commit-scope allowlist. `backend/SPEC.md` is a supported exact declaration in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Add a test in `backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java` that creates a pilot who owns a battery and a different actual pilot who owns a model and airfield but does not own that battery. Submit a flight CSV row for the actual pilot that references the first pilot's battery and sets the `pilotName` and `batteryNames` context columns to deliberately different text. Assert that preview and import requests return `400`, `$.status` is `400`, and `$.message` equals `The battery "<resolved battery name>" is not associated with the selected actual pilot "<resolved actual pilot name>"`. Assert that the database snapshot, flight count, and audit count stay unchanged.
- Extend `FlightImportApiTest.flightMergeHistoricalEdgesCanRemainWhileOtherAssociationsChange` so the rejected new-flight preview for the retired battery asserts `400`, `$.status` `400`, and `$.message` equal to `The battery "<resolved battery name>" is retired and cannot be used for flights`, while the unchanged historical no-op and update remain allowed.
- Keep existing multi-pilot association, active-battery, unchanged-historical-edge, authorization, preview, and import tests passing, including `FlightImportApiTest.batteryPilotAssociationChangesInvalidateFlightImportPreviewState` and `FlightImportApiTest.unassociatedModelPreviewNamesResolvedModelAndActualPilotWithoutWrites`.
- Documentation check: update the flight history merge and scoped replacement import wording in `backend/SPEC.md` as described above, then search `backend/SPEC.md`, `docs/SPEC.md`, `frontend/SPEC.md`, and `docs/user-guide-content/` for `A battery is not valid for the selected actual pilot` and `battery is not valid for the selected actual pilot` and confirm no contradictory statement remains. Record the exact search command and result in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- No frontend build, frontend test, OpenAPI generation, or generated-type command is required because no frontend, API annotation, or schema changes are required.
- For Markdown changes, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, run `git diff --check`, and inspect the changed text for malformed structure.
- Confirm the final changed-path list contains only the execution profile paths and no generated contract or frontend declaration changes.

## One-time manual verification

None.

## Acceptance criteria

- A flight-import preview or import whose referenced battery is not associated with the row's actual pilot returns `400` with the standard `ApiErrorResponse`, and `message` equals `The battery "<resolved battery name>" is not associated with the selected actual pilot "<resolved pilot name>"`.
- A flight-import preview or import whose referenced battery is retired returns `400` with the standard `ApiErrorResponse`, and `message` equals `The battery "<resolved battery name>" is retired and cannot be used for flights`.
- The association message uses the resolved `Battery.name` and `Pilot.name`, not the CSV context `batteryNames` or `pilotName` columns.
- The multi-pilot battery model stays unchanged, a battery associated with multiple pilots remains valid for each associated pilot, and unchanged historical battery edges remain allowed.
- The failed preview or import writes no data, creates no audit entries, and leaves the database snapshot unchanged; other model, airfield, key, row, authorization, overlap, and status behavior stays unchanged.
- The frontend still displays the backend message unchanged without frontend code changes, and no OpenAPI or generated frontend type changes are required.
- `backend/SPEC.md` documents the battery association and retired messages, and no reviewed documentation contains a contradictory fixed-message statement.
- `./gradlew test`, `./gradlew checkstyleMain`, Markdown formatting on the changed Markdown paths, and `git diff --check` pass.

## Optional: Specification changes

`backend/SPEC.md` may change as described in Scope and contract. No other specification or user-guide change is required; update another file only if the documentation search finds a contradictory statement about the fixed error message.
