# Feature-T41. Add a retired model status

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "README.md",
    "backend/DEV-GUIDELINES.md",
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/model/ModelStatus.java",
    "backend/src/main/resources/db/migration/V9__allow_retired_model_status.sql",
    "backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/ModelPilotSharingApiTest.java",
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/modelTypeAndImage.test.ts",
    "frontend/src/features/resources/resourceDetailLayout.test.ts"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "generateOpenApi"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "api:types"]
    }
  ]
}
```

## Intent

FlightLog models currently use the statuses `BUILDING`, `READY`, `MAINTENANCE_NEEDED`, and `CRASHED`. Users need an informational status for a model that no longer exists in the hangar. Add a new `RETIRED` model status while keeping retired models readable, editable, and linked to all existing associations and history. Keep every status transition valid and keep all existing authorization, lifecycle, backup, seed, and UI behavior unchanged.

## Scope and contract

- Add `RETIRED` to `ModelStatus` after `CRASHED`. `RETIRED` means the model is no longer in the hangar and is informational only. Retired models remain fully readable and editable, keep every pilot association, image, flight history, maintenance entry, comment, and audit history, and keep the existing rule that every status transition is valid.
- Do not add a retire endpoint, do not restrict or special-case any status transition, and do not change model selection in flights or any other authorization or lifecycle behavior. Do not add model list filters or model search in this ticket. The future model search/filter ticket will offer `Retired` in its status filter and depends on this ticket.
- Backend: update the `models.status` database check constraint so it accepts `RETIRED` in both H2 for tests and development and PostgreSQL for the production Compose stack. Add `backend/src/main/resources/db/migration/V9__allow_retired_model_status.sql` as the next main Flyway migration. Main migrations end at version 8 and the test-only migration uses version 3, so version 9 is the next unused version. The migration must preserve every existing model row, stored status value, and relationship, allow `RETIRED`, and still reject invalid status strings. The single migration must be valid on both H2 and PostgreSQL because production runs the same Flyway migration on PostgreSQL. Do not change any existing migration file, including the test-only version 3 migration. No `compose.yaml` schema change is needed.
- Update `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java` for the upgrade regression. The fresh database current migration version changes from `8` to `9`. The later-migration tests change their `migrationsExecuted` assertion from `7` to `8` in both `laterMigrationPreservesValuesAndRelationships` and `accountMigrationBackfillsNamesAndKeepsEmailShapedUsernamesEmailFree`. The migration-history success count in `laterMigrationPreservesValuesAndRelationships` changes from `8` to `9`. Assert that the populated pre-migration model row and its relationships and values survive, that a `RETIRED` model can be persisted after migration, and that an invalid status value still fails the check constraint. There is no PostgreSQL test harness in the repository; verify the migration SQL against PostgreSQL by source review and report that evidence.
- Backend API: `POST /api/models`, `PUT /api/models/{id}`, and `PATCH /api/models/{id}/status` must accept `RETIRED`. Creating a model with `RETIRED`, updating a model to `RETIRED`, and changing its status to `RETIRED` must succeed and return `RETIRED` in `ModelResponse`. Each successful operation records the existing audit action and summary for that operation, including `MODEL_CREATED`, `MODEL_UPDATED`, and `MODEL_STATUS_CHANGED` with summary `Model status changed to RETIRED`. Transitions from `RETIRED` back to the other statuses must also succeed. Invalid or missing status values keep the existing `400` behavior and the standard `ApiErrorResponse` shape without changing stored models or audit history. Authorization is unchanged: an `ADMIN` or a `PILOT` who manages an associated pilot may create, update, or change status, and an unrelated `PILOT` receives `403` with no change. Update `backend/src/test/java/com/flightlog/backend/ModelPilotSharingApiTest.java` with a public API test for these cases.
- Extend the status-change loop in `FlightLogApiIntegrationTest.modelStatusesMaintenanceCorrectionAndCommentsRemainAuditable` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` to use the exact sequence `BUILDING`, `READY`, `MAINTENANCE_NEEDED`, `CRASHED`, `RETIRED`, `BUILDING`, `READY`, `MAINTENANCE_NEEDED`, `CRASHED` and assert each response is `200` with the matching `status`. The final model audit `$.totalElements` assertion changes from `6` to `11` because the loop adds five more `MODEL_STATUS_CHANGED` audit entries.
- OpenAPI and generated files: the generated `ModelStatus` enum in `ModelStatusRequest`, `ModelRequest`, `ModelUpdateRequest`, `ModelResponse`, and `ModelRecord` must include `RETIRED` while keeping the other four statuses and keeping existing constraints, requiredness, and property sets unchanged. Add a durable backend OpenAPI assertion in `FlightLogApiIntegrationTest` that each of those five status properties has the exact enum values `BUILDING`, `READY`, `MAINTENANCE_NEEDED`, `CRASHED`, and `RETIRED`. Regenerate the ignored `contracts/openapi.yaml` with `./gradlew generateOpenApi`, inspect the generated model status enums, and do not commit `contracts/openapi.yaml`. Regenerate tracked `frontend/src/api/schema.d.ts` with `npm run api:types` after OpenAPI generation, review its diff, and confirm the five model status unions include `"RETIRED"` with no other unexpected generated change. Confirm a repeat `npm run api:types` run leaves the tracked declaration unchanged. Existing `frontend/src/api/schema.test.ts` does not assert the model status enum; no change to that file is required, and it must keep passing.
- Backup and development seed: version-1 backup export, Merge, and Replace keep `formatVersion: 1` and the existing model record field shape. Because backup records and the development seed validate model status through `ModelStatus`, a `RETIRED` model must round-trip through backup export and merge or import, and the development seed validator must accept `RETIRED` while still rejecting invalid status strings. Add a focused public backup test in `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java` that rounds models with the existing four statuses and a `RETIRED` model through export, unchanged Merge preview, merge or import, and Replace, and asserts the exported and stored statuses stay unchanged and the backup format version and model field set stay unchanged. Add a focused test in `backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java` with a test-owned temporary seed that includes a `RETIRED` model and existing statuses, asserts startup imports `RETIRED` and the model API returns it, and confirms the existing invalid enum test still rejects an invalid status. Do not change the bundled `backend/src/main/resources/dev/seed.json`, the guide projection expectations, or backup format shapes.
- Frontend: update the model create status selector in `frontend/src/features/resources/ResourceEditor.vue`, and the model edit status selector and quick **Change status** selector in `frontend/src/features/resources/ResourceDetailView.vue`, so each offers the options `BUILDING`, `READY`, `MAINTENANCE_NEEDED`, `CRASHED`, and `RETIRED` in that order with the existing humanized labels `Building`, `Ready`, `Maintenance Needed`, `Crashed`, and `Retired`. Selecting `Retired` must submit or save `RETIRED` through the existing create, update, and status-change request paths and refresh the displayed status text to `Retired`. Keep the existing create default `BUILDING`, edit draft-change enabling, focus restoration, single-flight save, error retention, and permission rules unchanged. Verify that the model register status presentation and detail status chip already support `RETIRED` at authoring time; do not change column layout, existing statuses, validation, permissions, or `ResourceListView.vue` presentation. Add or update durable component tests in `frontend/src/features/resources/modelTypeAndImage.test.ts` and `frontend/src/features/resources/resourceDetailLayout.test.ts` for the create form, edit dialog, quick status control, saving to `RETIRED`, unchanged status behavior, and a failed status request. No existing component assertions need to change: the tests for default `status: 'BUILDING'`, unchanged `status: 'READY'`, and the `Ready` status chip remain valid. Confirm that `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs` do not assert an exact model status option list; no browser scenario, capture, or guide test change is required.
- Documentation: update `docs/SPEC.md` in the paragraph beginning `A model belongs to one or more existing pilots` so the status list includes `RETIRED` and describes it as the informational status for a model no longer in the hangar while preserving the existing rule that every status transition is valid. Update `backend/SPEC.md` in the Models bullet beginning `POST /api/models` to state the five accepted statuses, that `RETIRED` means the model is no longer in the hangar and is informational only, that every transition is valid, that no retire endpoint exists, that invalid status values return `400` with the standard error shape, and that authorization and audit behavior are unchanged. Update `frontend/SPEC.md` in the model status and model form rules so the create, edit, and quick status selectors offer `Retired` after the existing statuses and save `RETIRED` through the existing request path. Update the model status lists in the seed contract paragraph of `README.md` beginning `The JSON root contains` and in the seed contract paragraph of `backend/DEV-GUIDELINES.md` beginning `The seed JSON requires` so they include `RETIRED`. In `docs/user-guide-content/admin.md`, add one short sentence in the model task that **Retired** is available for a model no longer in the hangar and that a retired model stays readable and editable; do not list all statuses or change any capture definition or asserted text. Review `docs/user-guide-content/pilot.md` and `docs/user-guide-content/viewer.md` without editing them; record any stale statement as follow-up work. Ensure no contradictory model status statement remains in the updated documents. Do not edit `frontend/tools/user-guide.node-test.mjs` unless a capture or asserted text changes, which this ticket does not require.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T41.md`
- `harness/tickets/done/Feature-T41.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `README.md`
- `backend/DEV-GUIDELINES.md`
- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `frontend/SPEC.md`

All other implementation paths are under the built-in `backend/src/` and `frontend/src/` allowlists. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `model-status-api`: in `backend/src/test/java/com/flightlog/backend/ModelPilotSharingApiTest.java`, add a public API test that creates a model with `status: "RETIRED"` through `POST /api/models`, updates one to `RETIRED` through `PUT /api/models/{id}`, and changes one to `RETIRED` through `PATCH /api/models/{id}/status`. Assert each succeeds, returns `status` `RETIRED` in `ModelResponse`, and records the matching `MODEL_CREATED`, `MODEL_UPDATED`, or `MODEL_STATUS_CHANGED` audit entry, including `Model status changed to RETIRED`. Assert transitions from `RETIRED` to `READY`, `BUILDING`, `MAINTENANCE_NEEDED`, and `CRASHED` succeed. Assert invalid and missing status values on create, update, and status change return `400` with the standard `ApiErrorResponse` shape and make no model or audit changes. Assert an `ADMIN` and a `PILOT` who manages an associated pilot succeed, and an unrelated `PILOT` receives `403` with no change.
- `model-status-integration`: update `FlightLogApiIntegrationTest.modelStatusesMaintenanceCorrectionAndCommentsRemainAuditable` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` to use the exact status sequence from Scope and contract, assert every response is `200` with the matching status, and update the final model audit `$.totalElements` assertion from `6` to `11`.
- `model-status-openapi`: in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, add an OpenAPI assertion that the `status` property enum in `ModelStatusRequest`, `ModelRequest`, `ModelUpdateRequest`, `ModelResponse`, and `ModelRecord` contains exactly `BUILDING`, `READY`, `MAINTENANCE_NEEDED`, `CRASHED`, and `RETIRED`, and assert existing requiredness and property sets stay unchanged. Regenerate `contracts/openapi.yaml` and `frontend/src/api/schema.d.ts`, inspect both diffs, confirm every generated model status union includes `"RETIRED"`, confirm no other expected schema change, and confirm a repeat `npm run api:types` leaves `frontend/src/api/schema.d.ts` clean. Existing `frontend/src/api/schema.test.ts` remains unchanged and passing.
- `model-status-migration`: update `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java` for migration version `9` as described in Scope and contract. Assert the populated pre-migration model row, relationships, and values survive, a `RETIRED` model can be persisted after migration, and an invalid status update or insert still raises the check constraint violation. Update the latest current version assertion from `8` to `9`, both later-migration `migrationsExecuted` assertions from `7` to `8`, and the migration-history success count from `8` to `9`. Record PostgreSQL SQL portability review evidence in the handoff.
- `model-status-backup`: in `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java`, add a focused public backup test with representative models in `READY`, `BUILDING`, `MAINTENANCE_NEEDED`, `CRASHED`, and `RETIRED` statuses. Assert version-1 export includes `RETIRED` and the existing statuses, unchanged Merge preview reports no-op, Merge or import preserves and creates or updates `RETIRED` models, Replace restores `RETIRED`, re-export retains every status, and `formatVersion: 1` and the model record field set stay unchanged. Existing `BackupExportApiTest` assertions for `MAINTENANCE_NEEDED` and `BUILDING` and existing `BackupMergeApiTest` status assertions remain unchanged and passing.
- `model-status-dev-seed`: in `backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java`, add a focused test using a test-owned temporary seed with a `RETIRED` model and existing statuses. Assert startup succeeds and the model API returns `RETIRED` for that model. Confirm the existing invalid enum startup case still rejects an invalid model status. Keep the bundled seed, guide projections, and `frontend/tools/user-guide.node-test.mjs` unchanged.
- `model-status-ui`: update `frontend/src/features/resources/modelTypeAndImage.test.ts` and `frontend/src/features/resources/resourceDetailLayout.test.ts`. Assert the create selector `#model-status` offers values `BUILDING`, `READY`, `MAINTENANCE_NEEDED`, `CRASHED`, and `RETIRED` with visible labels `Building`, `Ready`, `Maintenance Needed`, `Crashed`, and `Retired`, keeps `BUILDING` as the default, and submits `status: 'RETIRED'` through `models.create` when `Retired` is selected. Assert the edit selector `#edit-model-status` offers the same five options, selecting `Retired` enables **Save changes**, calls `models.update` with `status: 'RETIRED'`, closes the dialog, and refreshes the detail status chip to `Retired` with the existing focus behavior. Assert the quick selector `#model-status-quick` offers the same five options, changing it to `Retired` calls `models.setStatus` with `{ status: 'RETIRED' }`, and the status chip shows `Retired` with the existing `status-danger` class. Assert changing the edit selector back to the stored status leaves **Save changes** disabled and sends no update request. Assert a rejected quick status request shows the existing error message and leaves the previously displayed status unchanged. Existing assertions for default `BUILDING`, unchanged `READY`, and the `Ready` chip remain unchanged.
- `model-status-documentation-review`: review `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, and `docs/user-guide-content/admin.md` for model status lists, transition rules, endpoint behavior, backup and seed wording, and contradictions. Confirm the updated statements agree and record the review evidence in the handoff. Review `docs/user-guide-content/pilot.md` and `docs/user-guide-content/viewer.md` as read-only; record any stale statement as follow-up work.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; the repository-root equivalent for OpenAPI is `./backend/gradlew -p backend generateOpenApi`. Review the generated `contracts/openapi.yaml`; it is ignored and must not be committed.
- Frontend changes: from `frontend/`, run `npm run api:types` after OpenAPI generation and review the tracked `frontend/src/api/schema.d.ts` diff, then run `npm run typecheck`, `npm test`, and `npm run build`. Confirm a repeat `npm run api:types` run leaves the tracked declaration unchanged.
- Markdown changes: confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="README.md backend/DEV-GUIDELINES.md backend/SPEC.md docs/SPEC.md docs/user-guide-content/admin.md frontend/SPEC.md"` from the repository root for the changed Markdown paths, and run `git diff --check`. Inspect changed text for malformed structure. No dependency or package installation is authorized or needed.
- No harness, gate, role, or template changes are part of this ticket; no harness gate self-test is required.
- No browser scenario, capture, layout, or styling changes are part of this ticket; `npm run browser-check` and retained screenshots are not required. Existing browser checks assert selected model status labels and an option-count lower bound, which adding one option preserves.

## One-time manual verification

None. The migration, API, OpenAPI, backup, development seed, component, and documentation checks cover the required behavior. PostgreSQL production compose uses the same V9 Flyway migration; the migration SQL portability review is recorded in the implementation handoff.

## Acceptance criteria

1. `RETIRED` is a valid model status on create, full update, and status change, is returned in `ModelResponse`, and is recorded in audit history like the existing statuses. All transitions remain valid, invalid or missing status values keep the existing `400` behavior with no writes, authorization is unchanged, and no retire endpoint, flight-selection restriction, or lifecycle change is added. `model-status-api` and `model-status-integration` verify this.
2. Migration `V9__allow_retired_model_status.sql` updates the `models.status` check constraint for H2 and remains portable to PostgreSQL, preserves existing model rows, values, and relationships, allows `RETIRED`, and rejects invalid status strings. `DatabaseMigrationTest` latest-version and migration-count assertions are updated. `model-status-migration` verifies this.
3. Generated OpenAPI model status enums in `ModelStatusRequest`, `ModelRequest`, `ModelUpdateRequest`, `ModelResponse`, and `ModelRecord` include `RETIRED` with the existing four statuses and unchanged constraints and requiredness. Tracked `frontend/src/api/schema.d.ts` is regenerated and synchronized, and a repeat generation is clean. `model-status-openapi` verifies this.
4. Version-1 backup export, Merge, and Replace round-trip `RETIRED` models and keep the existing four statuses unchanged without changing `formatVersion` or model field shapes. The development seed validator accepts `RETIRED` and rejects invalid status strings without changing the bundled seed. `model-status-backup` and `model-status-dev-seed` verify this.
5. The model create form, edit dialog, and quick **Change status** selector offer `Retired` after the existing statuses, save `RETIRED` through the existing request paths, refresh the displayed status, and keep unchanged, failure, permission, focus, and existing-status behavior. The model register presentation and other views stay unchanged. `model-status-ui` verifies this.
6. `README.md`, `backend/DEV-GUIDELINES.md`, `backend/SPEC.md`, `docs/SPEC.md`, `docs/user-guide-content/admin.md`, and `frontend/SPEC.md` agree with the implemented behavior without contradictory model status statements; all listed backend, OpenAPI, frontend, and Markdown checks pass; behavior outside the declared scope remains unchanged.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` may change as described above. `README.md`, `backend/DEV-GUIDELINES.md`, and `docs/user-guide-content/admin.md` may change only for the model status lists and the short admin guide explanation described above. Keep existing model, backup, development seed, migration, authorization, flight-selection, and UI rules consistent, and do not change unrelated product or API rules.
