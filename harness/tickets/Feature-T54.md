# Feature-T54. Add a single-flight delete endpoint and control

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/flight/FlightController.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightService.java",
    "backend/src/test/java/com/flightlog/backend/FlightDeletionApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/flightDeletion.test.ts",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/tools/browser-check.mjs"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "generateOpenApi"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "api:types"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

A flight can only be removed as part of a scoped Replace import. There is no single-flight delete endpoint and no delete control on a flight record. Add one endpoint and one confirmed UI action that remove one flight, keep its history safely retained, and apply the same management authorization as flight correction.

### Source

Source: reported missing features in the handoff from another session: "**Deleting a flight.** There is no single-flight delete endpoint; removal only happens through scoped Replace import."; baseline revision `6d09660e905a7b8ef5aef7c168cf6adb6fb2e1d9` captured immediately before authoring this ticket.

## Scope and contract

- Add `DELETE /api/flights/{id}`: returns bodyless `204` on success. The operation documents exactly `204`, `400`, `401`, `403`, and `404`; do not document `409`, `201`, or a response body. It requires authentication and the `ADMIN` role or a `PILOT` who currently manages the flight's actual pilot. `VIEWER` and an unmanaged `PILOT` get `403`; an unknown flight ID gets `404`; missing or invalid authentication gets `401`; invalid path text gets the standard `400`. All errors use the standard `ApiErrorResponse` shape. Set an operation summary and description that state the single-flight deletion, the management rule, and the retained history behavior.
- A successful delete removes the flight row and its battery link rows, and leaves every other flight, battery, model, airfield, pilot, maintenance entry, comment, and audit entry unchanged. Reuse the existing `FlightImportHistoryRetainer` behavior in the `flight` package before deleting the row: append one `FLIGHT_DELETED` audit entry for the flight with the actor and summary `Flight deleted`, then retain the flight's typed stable target key on that audit entry and on every existing comment and audit entry for the flight, so a later reused numeric ID cannot rebind the history. The deleted flight's existing comments and audits remain stored and are exported with the existing `historicalTargets` behavior. Do not delete comments, audits, battery history, charges, or maintenance history.
- A deleted flight is no longer readable or correctable and does not block a new flight for the same model in the same interval. A repeated delete of the same ID returns `404` and adds no audit entry. A failed delete changes no row and adds no audit entry.
- Use the existing shared model write lock for the delete transaction so overlap decisions remain serialized with creates and corrections. Keep create, correction, list, get, filters, sorting, statistics, flight-history transfer, `FLIGHT_RECORDED`, and `FLIGHT_CORRECTED` behavior unchanged. If the implementation is made after Feature-T55, also remove the flight's attachments inside the same transaction; until Feature-T55 is present, no attachment code may be added.
- Frontend API client: add `flightlogApi.flights.delete(id)` that sends `DELETE /api/flights/{id}` and returns the existing `void` bodyless result. Regenerate and review the ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; do not hand-edit them.
- Flight detail in `frontend/src/features/resources/ResourceDetailView.vue`: add one visible header control with the accessible name `Delete flight` for the same eligible callers as flight correction (`ADMIN` or a `PILOT` who currently manages the flight's actual pilot). It is hidden for `VIEWER`, unmanaged `PILOT` callers, and while the edit dialog is open. Keep the existing **Edit details** icon, focus, and dialog behavior unchanged. Activating `Delete flight` opens a confirmation dialog with `role="alertdialog"`, `aria-modal="true"`, an `aria-labelledby` title reading `Delete flight?`, explanatory text, a **Cancel** action, and a **Delete flight** action. Opening moves focus to **Cancel**. **Cancel**, Escape, and a backdrop click close the dialog, start no delete request, and return focus to the `Delete flight` header control. A pending delete is single-flight and is not interrupted or discarded by those dismiss actions. A successful delete navigates to the Flights register with the same preserved register query as the existing `Back to flights` action and moves focus to the page heading, so the deleted flight is gone from the refreshed register. A failed delete keeps the dialog, shows the server message in a `role="alert"` element, keeps the flight displayed, and does not navigate.
- Update `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` with the delete endpoint, authorization, history retention, no-overlap behavior, confirmation dialog, success navigation, and failure behavior. In `docs/user-guide-content/admin.md` and `docs/user-guide-content/pilot.md`, add a short sentence after the flight correction instructions that an eligible caller can select **Delete flight**, confirm the deletion, and return to the refreshed register. Keep all other guide text and capture definitions unchanged.
- No bulk delete, undo, restore, attachment cleanup (unless Feature-T55 is present), import behavior change, backup schema change, or migration is part of this ticket. Do not change flight correction, overlap, or reporting rules.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T54.md`
- `harness/tickets/done/Feature-T54.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The backend and frontend source/test paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `flight-delete-api` in `backend/src/test/java/com/flightlog/backend/FlightDeletionApiTest.java`: create flights, comments, and audits, then delete one flight as an `ADMIN` and as a `PILOT` manager of its actual pilot; assert `204`, the flight read is `404`, the flight row and its battery link rows are gone, every other flight and relation is unchanged, one `FLIGHT_DELETED` audit exists with the actor and summary, and every comment and audit for the deleted flight has the flight's stable historical target key. Assert an unmanaged `PILOT` and `VIEWER` get `403`, an unauthenticated caller gets `401`, an unknown ID gets `404`, invalid path text gets `400`, and a repeated delete returns `404` with no new audit. Assert a new flight for the same model in the freed interval succeeds, and that a failed delete leaves rows and audits unchanged. Assert the generated operation exposes exactly the `204`, `400`, `401`, `403`, and `404` responses with no body for `204`.
- `flight-delete-contract` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`: add `DELETE /api/flights/{id}` to the protected-operation inventory and the operations that document `403`; assert its exact response status set and `ApiErrorResponse` references. Keep all other route inventory assertions unchanged.
- `flight-delete-frontend` in `frontend/src/features/resources/flightDeletion.test.ts`: assert `Delete flight` appears for `ADMIN` and a current manager, is hidden for `VIEWER` and unmanaged `PILOT`, and is hidden while the edit dialog is open. Assert opening moves focus to **Cancel**; **Cancel**, Escape, and backdrop click close the dialog without starting any DELETE request and return focus to the header control. Assert a pending delete is single-flight and survives a dismiss action. Assert confirmation sends exactly one `DELETE /api/flights/{id}`, shows the register with the preserved query, and moves focus to the page heading. Assert a failed delete keeps the dialog and flight data, shows the server message, and does not navigate. Update `frontend/src/services/flightlogApi.test.ts` for the new client method and `frontend/src/api/schema.test.ts` for the generated delete operation.
- `flight-delete-browser` in `frontend/tools/browser-check.mjs`: add the `flight-delete-admin` scenario. Create a disposable synthetic flight, open its record, open the delete confirmation, verify **Cancel** and Escape send no DELETE request and return focus, then confirm one DELETE request and assert the refreshed Flights register no longer shows the flight. Assert a `VIEWER` record has no `Delete flight` control and sends no DELETE request. Keep every existing scenario passing.
- `flight-delete-documentation-review`: update the three specification files and two guide files as described in Scope and contract. Search for stale statements that only scoped replacement can remove flights and record the exact search commands and results in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. Backend tests, component tests, and the real-browser scenario verify authorization, retention, confirmation, success, and failure states.

## Acceptance criteria

1. `DELETE /api/flights/{id}` succeeds with `204` for `ADMIN` and a current manager of the flight's actual pilot, denies `VIEWER` and unmanaged `PILOT` callers with `403`, returns `401` without authentication and `404` for an unknown or already deleted flight, removes the flight and battery links, retains history with the stable target key plus one `FLIGHT_DELETED` audit, cannot rebind history to a reused ID, and frees the overlap interval. `flight-delete-api` and `flight-delete-contract` verify this.
2. The flight detail control is visible only to eligible callers, confirms before the one DELETE request, sends no request on cancel or Escape, restores focus, handles pending and failure states, and navigates to the refreshed register with preserved query after success. `flight-delete-frontend` and `flight-delete-browser` verify this.
3. Generated OpenAPI and tracked frontend types match the delete operation; repeat generation is unchanged; specifications and guide sentences are consistent; all stated checks pass; no migration, backup, or unrelated behavior changes.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, and `docs/user-guide-content/pilot.md` may change only for single-flight deletion, retained history, authorization, the confirmation UI, and the two new guide sentences described in Scope and contract. Keep all other statements consistent and do not change unrelated flight, import, backup, or authorization rules.
