# Feature-T17. Replace scoped flight history

## Intent

Add explicitly confirmed replacement of flight history for selected actual pilots and optional dates, preserving all out-of-scope data and the history of removed records.

## Scope and contract

- Prerequisites: accepted Feature-T16 flight merge import, Feature-T11 JSON export and Feature-T13 complete JSON merge. The JSON prerequisites ensure removed-flight typed historical targets can be exported and restored; Feature-T14 full JSON replacement is not required.
- Extend the existing flight preview/import operations and UI with `replace`. Require a nonempty explicit set of selected actual-pilot keys and optional `fromDate`/`toDate`; each bound is inclusive using existing UTC date conventions, and no bounds means all history for those selected pilots. Require current authority over every selected pilot and every existing, updated, created or removed flight's actual pilot, including both old/new pilots on a matched key.
- Both incoming rows and existing matched flights must lie within the declared pilot/date scope; reject out-of-scope matched keys and rows rather than silently dropping them. A valid header-only file may clear precisely the confirmed scope. Commit atomically updates matching flights, creates missing flights and removes scoped existing flights absent from input; all other pilots/dates remain unchanged. Preserve matching public IDs and associated comment/audit histories.
- Removing a flight must not delete, rewrite or rebind existing comments/audit records to a later reused numeric ID. Retain typed stable-target identity/context and ensure the version-1 JSON exporter and merger preserve it through a complete JSON round trip. This is a restricted confirmed bulk operation, not a general flight DELETE endpoint.
- Preview is read-only, reports exact creates/updates/removals and explicit scope, and binds identity, file, format, mode, pilots, dates and affected state. Require a separate destructive confirmation; revalidate authorization and resulting state transactionally at commit. Missing scope/confirmation or invalid file is `400`, unauthenticated `401`, unauthorized selected/affected pilot `403`, stale preview or identity conflict `409`, all with no partial changes. Do not silently intersect a requested scope with writable pilots.
- Flight-only import cannot modify cycle counts, charges, maintenance, accounts, memberships, images or shared reference data, and cannot supply audit actors/history. Add accurate local audit evidence for actual creation, correction and removal. Preserve existing merge, export, size/format security and ordinary flight correction rules.
- The dialog defaults to Merge and offers Replace with selected writable pilots plus optional date bounds, explicit scope/counts and a warning that scoped flight history will be removed. Load all selector pages; only unambiguous enabled name/context choices may be used. Keep navigation available, prevent duplicate submissions, invalidate previews on file/mode/scope/identity changes, ignore stale responses after navigation/reselection, preserve choices on errors, and refresh authoritative lists/metadata while preserving usable filter/page state on success. Actual keyboard Cancel must discard the draft, make no request after reads settle and restore focus.
- Update SPECs, README, backend guidelines and ADMIN/PILOT/VIEWER guides to describe role-specific scope and historical retention; regenerate/review API annotations, ignored OpenAPI and tracked frontend declarations.

### Lesson provenance

None. Source: owner-requested split; original Feature-T8 scoped replacement and retained-history rules at Git revision `85b0b3a1dde2c4ce1baeafc8fac63f18bec34231`, path `harness/tickets/Feature-T8.md`.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths: `harness/plan.md`, `harness/tickets/Feature-T17.md`, `harness/tickets/done/Feature-T17.md`. Additional Orchestrator-closeout-only paths: None. Additional implementation paths: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, `docs/user-guide-content/viewer.md`, `frontend/tools/browser-check.mjs`.

## Mechanical checks (the Evaluator re-runs)

- `flight-replace-scope-history`: use two selected managed pilots, an unselected pilot and flights before/inside/after inclusive UTC dates, with matched/new/missing keys and existing comments/audits. Assert exact counts, matching IDs, unchanged out-of-scope state/cycles, header-only clear, retained typed target context and complete JSON export/merge round trip without numeric-ID rebinding.
- `flight-replace-authorization-atomicity`: ADMIN succeeds; authorized PILOT may affect all selected managed pilots, including flights created by another user. Deny VIEWER, unauthenticated, foreign selected/old/new/deleted pilots, missing scope/confirmation and out-of-scope matched/incoming rows. Revoke management between preview/commit and change file/scope/state to produce stale failure. Every rejection preserves complete flight, engagement and shared-resource state.
- `flight-replace-ui`: verify default Merge, selected-pilot/date scope, later-page writable pilots, counts, warning and separately gated confirmation. Test not-ready, missing and ambiguous option states without internal IDs/delays, deferred reads and away-and-back navigation, errors preserving valid choices, refresh/filter/page and focus. Use actual browser keyboard input to cancel after prerequisite reads settle and assert no request starts. Extend synthetic `make user-guide` role journeys; VIEWER never sees import.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi` and review ignored OpenAPI. From `frontend/`, generate/review tracked API types, run `npm run typecheck`, `npm test`, `npm run build`, and the configured root browser journey. Format exactly changed Markdown and run `git diff --check`.

## One-time manual verification

In isolated synthetic fixtures, create two managed pilots with linked models/flights and one unselected pilot using the existing UI, wait for their reference reads, and select the managed pilots and a date range in `/flights` Import. Preview Replace, confirm its counts/warning separately, commit and verify unselected history remains. Test a foreign-pilot file denial and keyboard Cancel/focus. Report an actual failed request or missing prerequisite rather than bypassing selectors.

## Acceptance criteria (the Evaluator judges)

1. Confirmed replacement affects exactly the selected actual pilots/date scope, preserves matching identities and removed-flight history, and leaves unrelated resources unchanged, verified by `flight-replace-scope-history`.
2. Authorization, stale preview and destructive-confirmation failures are atomic and role-correct, verified by `flight-replace-authorization-atomicity`.
3. Accessible UI, paginated selectors, contract and documentation are accurate and checks pass, verified by `flight-replace-ui` and standard checks.
