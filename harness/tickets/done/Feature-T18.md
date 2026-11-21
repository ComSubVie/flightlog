# Feature-T18. Prevent overlapping flights for the same model

## Intent

Prevent the same aircraft model from being recorded as flying two flights at once, regardless of which pilot, airfield, or batteries are associated with those flights.

## Scope and contract

- There are no prerequisites. A flight occupies the half-open interval `[takeoffAt, takeoffAt + durationSeconds)`; flights whose intervals only touch at an endpoint do not overlap. Compare instants and the same model across all pilots and airfields. Flights for different models may overlap.
- Enforce this rule on every path that can add or modify flights: `POST /api/flights`, `PUT /api/flights/{id}`, CSV/XLSX flight-history Merge and scoped Replace, legacy and version-1 JSON backup Merge and Replace, and dev-profile seed loading. A correction does not conflict with itself.
- Validate the complete resulting flight set before writes. For flight imports, check rows against one another and against existing flights that remain; for scoped Replace, do not conflict with flights removed by that same operation. Recheck at commit, reject conflicting concurrent writes so they cannot both persist, and preserve transaction atomicity.
- Overlap conflicts from HTTP writes, flight transfers, and backup imports return `409` with the standard API error shape. A rejected create or correction leaves the flight and its audit history unchanged. Preview is read-only; a failed commit leaves flights, audits, and unrelated resources unchanged.
- The database is freshly created at startup, so no migration or historical-data cleanup is required. Validate the complete dev seed before importing it and fail startup with the existing sanitized diagnostic behavior if it contains a conflict. The current bundled seed contains two flights on different models and has no same-model overlap.
- The flight recorder and correction editor show the server's conflict error accessibly and retain the user's draft. The server remains authoritative; do not rely on a client-only check.
- Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, `README.md`, and the ADMIN/PILOT user guides so they agree on the interval rule, affected write paths, and conflict outcome. Regenerate and review OpenAPI for the affected operations; the generated contract is ignored and must not be committed. Regenerate and review tracked frontend API types if they consume the response change.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Feature-T18.md`
- `harness/tickets/done/Feature-T18.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `docs/SPEC.md`
- `backend/SPEC.md`
- `frontend/SPEC.md`
- `backend/DEV-GUIDELINES.md`
- `README.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

## Mechanical checks (the Evaluator re-runs)

- `flight-model-overlap-crud`: extend `FlightLogApiIntegrationTest` to prove that overlapping same-model POSTs and PUT corrections return `409`, with no new flight or audit on rejection; a correction excludes itself; adjacent intervals and overlapping flights on different models are accepted; and a shared model conflicts across pilots and airfields. Assert the documented OpenAPI responses and standard error body.
- `flight-model-overlap-concurrency`: use concurrent public create requests for the same model with overlapping intervals and assert that at most one flight persists, the losing request reports the documented conflict, and no overlapping pair or duplicate audit is left behind.
- `flight-model-overlap-flight-transfer`: extend `FlightImportApiTest` to cover CSV and XLSX Merge and scoped Replace, including two overlapping incoming rows, a conflict with a retained flight, and an incoming flight whose only conflicting existing flight is removed by the same Replace. Preview performs no writes; a commit-time conflict leaves flights, audits, cycles, and history unchanged.
- `flight-model-overlap-backup-seed`: extend `BackupMergeApiTest` and `LegacyBackupImportApiTest` to cover conflicting version-1 and legacy JSON Merge/Replace inputs with complete-state atomicity; extend `DevSeedProfileTest` to prove a conflicting synthetic seed fails startup without partial import and the bundled seed still starts successfully.
- `flight-model-overlap-ui`: extend the browser check to submit a same-model overlapping flight through the recorder and correction editor, verify the accessible server error and retained draft, then save an adjacent flight successfully. Keep the existing ADMIN/PILOT authorization behavior unchanged.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`, then review the ignored OpenAPI output. From `frontend/`, run `npm run api:types` and review any tracked type diff, `npm run typecheck`, `npm test`, `npm run build`, and the configured root browser journey.
- Format the exact changed Markdown paths and run `git diff --check`.

## One-time manual verification

None; the public API, dev-startup, and actual-browser scenarios above cover the behavior.

## Acceptance criteria (the Evaluator judges)

1. No operation can add or modify a flight into an overlapping interval for the same model, including concurrent writes and every listed import/seed path; adjacent intervals and different-model flights remain valid. The named CRUD, concurrency, transfer, backup, seed, and UI regressions pass.
2. Conflicts are reported without partial writes, audit changes, or loss of the user's UI draft, and the API contract documents the applicable conflict response. The named public-boundary and OpenAPI assertions pass.
3. The current dev seed remains valid, conflicting seed data fails startup atomically with a sanitized diagnostic, and the product specifications, developer guidance, README, and ADMIN/PILOT guides consistently describe the rule. All applicable standard checks pass.

## Optional: Specification changes

Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, `README.md`, `docs/user-guide-content/admin.md`, and `docs/user-guide-content/pilot.md`. Confirm that all describe the same interval boundaries, model scope, write paths, and error behavior.
