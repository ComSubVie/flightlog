# Feature-T31. Allow batteries to belong to multiple pilots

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
    "backend/src/main/java/com/flightlog/backend/battery/Battery.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryAssociationController.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryController.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryPilotAssociationBackfill.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryPilotRequest.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryPilotResponse.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryRepository.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryRequest.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryResponse.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryService.java",
    "backend/src/main/java/com/flightlog/backend/battery/BatteryUpdateRequest.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupBatteryApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDirectoryRecordMapper.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocument.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportCoreValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportCounts.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentParser.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportTransferValidator.java",
    "backend/src/main/java/com/flightlog/backend/dev/DevSeedData.java",
    "backend/src/main/java/com/flightlog/backend/dev/DevSeedModelBatteryImporter.java",
    "backend/src/main/java/com/flightlog/backend/dev/DevSeedValidator.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightImportPlanner.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightImportSource.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightImportStateHasher.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightReferenceService.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightResourceLookup.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightService.java",
    "backend/src/main/resources/db/migration/V6__add_battery_pilots.sql",
    "backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeHttpBoundaryTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeProducerConsumerRoundtripTest.java",
    "backend/src/test/java/com/flightlog/backend/BatteryPilotAssociationMigrationApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BatteryPilotSharingApiTest.java",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightExportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/ModelPilotAssociationMigrationApiTest.java",
    "backend/src/test/java/com/flightlog/backend/ModelPilotSharingApiTest.java",
    "backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java",
    "backend/src/test/java/com/flightlog/backend/TransferIdentityBackfillTest.java",
    "backend/src/test/java/com/flightlog/backend/datatransfer/BackupJsonSerializerTest.java",
    "backend/src/test/java/com/flightlog/backend/datatransfer/BackupSnapshotConcurrencyTest.java",
    "backend/src/test/java/com/flightlog/backend/flight/FlightExportLimitsTest.java",
    "backend/src/test/java/com/flightlog/backend/flight/FlightImportFixtures.java",
    "backend/src/test/java/com/flightlog/backend/flight/FlightImportParserTest.java",
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "docs/user-guide-content/viewer.md",
    "frontend/DEV-GUIDELINES.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/flights/batteryCombination.test.ts",
    "frontend/src/features/flights/flightRules.test.ts",
    "frontend/src/features/flights/flightRules.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/features/resources/batteryVisit.test.ts",
    "frontend/src/features/resources/flightCorrection.test.ts",
    "frontend/src/features/resources/modelPilotSharing.test.ts",
    "frontend/src/features/resources/modelTypeAndImage.test.ts",
    "frontend/src/features/resources/pilotImage.test.ts",
    "frontend/src/features/resources/resourceDetailLayout.test.ts",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "test"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "checkstyleMain"]
    },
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
      "argv": ["npm", "run", "typecheck"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "test"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "build"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    },
    {
      "cwd": ".",
      "argv": [
        "make",
        "-o",
        "install",
        "format-markdown",
        "FILES=README.md backend/DEV-GUIDELINES.md backend/SPEC.md docs/SPEC.md docs/user-guide-content/admin.md docs/user-guide-content/pilot.md docs/user-guide-content/viewer.md frontend/DEV-GUIDELINES.md frontend/SPEC.md"
      ]
    },
    {
      "cwd": ".",
      "argv": ["git", "diff", "--check"]
    }
  ]
}
```

## Intent

A battery currently belongs to exactly one pilot, so pilots who share a battery pack must duplicate the battery record and split its charge history. Allow one battery record to belong to multiple pilot profiles, using the same sharing model already used for aircraft models. All associated pilots share the same battery metadata, charge history, and lifetime cycle count; do not create per-pilot copies.

## Scope and contract

- Every battery must belong to at least one existing pilot and may belong to multiple pilots. A battery-pilot association is unique, and the complete association list is authoritative. Changing battery metadata or charging a battery does not change its pilot associations.
- Keep `POST /api/batteries` with its existing required `pilotId`; creation establishes the initial single pilot association. Separate battery-field updates from association changes: `PUT /api/batteries/{id}` uses a new `BatteryUpdateRequest` without `pilotId`, updates battery fields only, and leaves associations unchanged. An extraneous JSON `pilotId` on update is ignored and does not change associations.
- Replace the singular `BatteryResponse.pilotId` property with a required, non-null `pilots` array of minimal pilot summaries containing required, non-null `id` and `name`, sorted by pilot ID. Include the complete sorted association list in every battery create, list, get, and update response.
- Add `POST /api/batteries/{id}/pilots` with required JSON `pilotId` to add an existing pilot association. Return the updated `BatteryResponse` with `200`; adding an existing association is idempotent and creates no duplicate association or audit event. Invalid request data returns `400`, an unknown battery or pilot returns `404`, and a non-admin caller returns `403`, using the standard API error shape.
- Add `DELETE /api/batteries/{id}/pilots/{pilotId}` to remove an association. Return `204` on removal, `404` when the battery or association does not exist, `409` when removal would leave the battery without a pilot, and `403` for a non-admin caller. Use the standard API error shape for failures.
- Through the battery-pilot association endpoints, only `ADMIN` may add or remove battery-pilot associations. A `PILOT` manager of any currently associated pilot may edit the battery, retire it, and record charges for it, but may not change associations through ordinary battery operations. Battery import may add associations only as specified by Feature-T33. A manager of an unassociated or removed pilot and a `VIEWER` are denied those mutations. Keep existing read, list, charge-history read, comment, audit, manager-assignment, and `VIEWER` rules unchanged.
- A flight still records exactly one actual pilot. `POST /api/flights` and `PUT /api/flights/{id}` may select a battery only when that battery is associated with the flight's actual pilot. Existing flights remain readable and unchanged when a battery-pilot association is later removed.
- The flight-history export reference entry for a battery (`GET /api/flight-transfers/references?kind=battery`) uses all associated pilot names sorted and joined with `, ` as context, followed by `·` and the battery status, matching model reference context. Flight-import planning and state hashing validate and include the complete sorted battery pilot association set.
- Complete version-1 JSON backup exports write a required nonempty `pilotKeys` array for each battery in sorted order and no longer write the singular `pilotKey` property. Import accepts older version-1 battery records with a single `pilotKey` as a one-element association list; a record with both or neither property is invalid (`400`). Merge and Replace apply complete incoming battery pilot lists, preserve battery IDs and histories, and keep all existing battery metadata compatibility rules.
- Development seed battery records accept the existing legacy `pilotKey` as one association and the new `pilotKeys` array for multiple associations; a seed record with both or neither is invalid. Keep the tracked default seed valid without editing it. Seed flight validation requires every flight battery to be associated with the flight's actual pilot and active. Keep all other seed validation unchanged.
- Persist associations with a uniqueness constraint and backfill each existing battery's `pilot_id` into exactly one association without changing battery IDs, charge history, flight associations, comments, or audit entries. Keep the legacy `pilot_id` column or otherwise preserve existing row compatibility; deletion of associations must not delete batteries or history.
- Record a battery audit event for each actual association add or remove. Repeated idempotent additions, rejected operations, and no-op removals do not create association audit events. Removing a pilot association must not delete the battery, its charges, flights, comments, or audit history. After removal, a manager of only the removed pilot loses battery-mutation permission while read access remains unchanged.
- Frontend battery create keeps the required initial-pilot selector. Battery edit no longer offers a pilot selector and sends no `pilotId`. Battery list and detail views show every associated pilot name. Provide an accessible `Edit pilot associations` editor to `ADMIN` on battery detail, opened by a visible button of that name, listing every pilot across all pages with add and remove actions. `PILOT` and `VIEWER` must not see or invoke association controls. Keep the selected battery available while a mutation is pending; ignore stale responses after navigation or reselection; refresh the selected battery and related lists after a successful change; and restore keyboard focus to the invoking control after save, remove, cancel, or error recovery according to the existing model association-editor behavior.
- The flight battery selector includes every active battery associated with the selected flight pilot, including shared batteries, and excludes batteries not associated with that pilot. Changing the selected flight pilot keeps the existing behavior of clearing selected model and battery choices. Pilot detail battery lists include every battery associated with that pilot across all pages.
- Generate and review the ignored OpenAPI document and regenerate tracked `frontend/src/api/schema.d.ts`. Do not edit generated contracts by hand. Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `frontend/DEV-GUIDELINES.md`, and the role guides (`docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, `docs/user-guide-content/viewer.md`) so no stale statement says a battery belongs to exactly one assigned pilot.
- Prerequisites: None.

### Authorization route inventory

| Route and method | Caller policy |
| --- | --- |
| `POST /api/batteries` | `ADMIN`, or `PILOT` who manages the request's initial `pilotId`; creates one initial association. |
| `PUT /api/batteries/{id}`, `POST /api/batteries/{id}/retire`, `POST /api/batteries/{id}/charges` | `ADMIN`, or `PILOT` who manages any pilot currently associated with the battery; a manager of only an unassociated pilot and a `VIEWER` are denied. |
| `POST /api/batteries/{id}/pilots`, `DELETE /api/batteries/{id}/pilots/{pilotId}` | `ADMIN` only; linked and unlinked `PILOT` users and `VIEWER` are denied. |
| `POST /api/flights`, `PUT /api/flights/{id}` | `ADMIN`, or `PILOT` who manages the flight's actual pilot; every selected battery must be associated with that actual pilot. |
| `GET /api/batteries`, `GET /api/batteries/{id}`, `GET /api/batteries/{id}/charges`, `GET /api/flight-transfers/references?kind=battery` | Any authenticated caller, unchanged; verify successful reads with a non-admin caller. |

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T31.md`
- `harness/tickets/done/Feature-T31.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `README.md`
- `backend/DEV-GUIDELINES.md`
- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/DEV-GUIDELINES.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `battery-multi-pilot-api`: add `backend/src/test/java/com/flightlog/backend/BatteryPilotSharingApiTest.java`. Create a battery with one pilot and verify `POST /api/batteries`, `GET /api/batteries`, `GET /api/batteries/{id}`, and `PUT /api/batteries/{id}` return the same battery ID and sorted complete `pilots` summaries. Add and remove pilots as `ADMIN`; repeat addition idempotently with no duplicate row or audit; verify removal of one of several associations succeeds, the final association cannot be removed (`409`), and missing battery, pilot, or association cases return `404`. Verify `PUT /api/batteries/{id}` works with the new `BatteryUpdateRequest` without `pilotId`, ignores an extraneous `pilotId`, and preserves associations. Verify `POST /api/batteries/{id}/pilots` and `DELETE /api/batteries/{id}/pilots/{pilotId}` reject `PILOT` and `VIEWER` callers with `403`, malformed input with `400`, and unauthenticated callers with `401`, using the standard API error shape. Verify audit entries exist only for actual association additions/removals.
- `battery-multi-pilot-authorization`: in the same test class, verify a `PILOT` manager of any currently associated pilot can `PUT` battery fields, `POST /retire`, and `POST /charges`, while an unassociated pilot manager and a `VIEWER` receive `403`; verify charging increments the shared battery cycle count once and charge history is visible through the shared battery. Verify removing a pilot leaves the battery, charges, flights, comments, and audit history intact and removes mutation permission for a manager of only the removed pilot while read access remains. Verify `POST /api/flights` and `PUT /api/flights/{id}` accept a battery associated with the flight actual pilot, reject an unassociated battery with `400` and no side effect, and leave existing flights readable after an association is removed.
- `battery-multi-pilot-migration`: add `backend/src/test/java/com/flightlog/backend/BatteryPilotAssociationMigrationApiTest.java` starting from a pre-V6 schema with existing batteries, charges, flights, comments, and audits. After startup migration, assert each existing battery has exactly one `battery_pilots` association matching its legacy `pilot_id`, IDs and values are unchanged, charges and flight battery links remain readable, and a newly added second pilot association works through the public API. Update `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java` for the new latest Flyway migration version, the baseline executed migration counts, and the backfilled battery-pilot association assertion.
- `battery-multi-pilot-compatibility`: update `BackupExportApiTest`, `BackupMergeApiTest`, `BackupMergeHttpBoundaryTest`, `BackupMergeProducerConsumerRoundtripTest`, `DevSeedProfileTest`, `FlightExportApiTest`, `FlightImportApiTest`, `FlightLogApiIntegrationTest`, `OpenApiResponseRequirednessTest`, `TransferIdentityBackfillTest`, `datatransfer/BackupJsonSerializerTest`, and `datatransfer/BackupSnapshotConcurrencyTest`. Assert new version-1 exports always include a nonempty sorted `pilotKeys` array and no battery `pilotKey`; assert older version-1 battery records with only `pilotKey` preview/import as a single association; assert records with both or neither property fail with `400` and no writes; assert Merge and Replace apply complete association lists and preserve IDs/history. Assert dev seed accepts both legacy `pilotKey` and multi-pilot `pilotKeys`, preserves the tracked seed, rejects malformed seeds, and validates flight batteries against the flight pilot's associations. Assert flight reference context and flight-import state hashing include the complete sorted association set.
- `battery-multi-pilot-contract`: assert the generated OpenAPI document and tracked `frontend/src/api/schema.d.ts` describe `BatteryResponse.pilots` as a required non-null array of summaries with required `id` and `name`, `BatteryRequest.pilotId` as required for creation, `BatteryUpdateRequest` without `pilotId`, and the association endpoints' paths, methods, request bodies, response schemas, and documented error statuses. Assert `frontend/src/api/schema.test.ts` covers the generated battery request, response, update, and association shapes. Confirm regenerated frontend types are stable on a repeat `npm run api:types`.
- `battery-multi-pilot-ui`: update `frontend/src/features/resources/ResourceListView.test.ts`, `batteryVisit.test.ts`, `modelPilotSharing.test.ts`, `modelTypeAndImage.test.ts`, `pilotImage.test.ts`, `resourceDetailLayout.test.ts`, `flightCorrection.test.ts`, and `frontend/src/features/flights/flightRules.test.ts`. Assert the battery register and detail render all associated pilot names, battery edit sends no `pilotId`, the create form still requires the initial pilot, the admin-only `Edit pilot associations` editor loads every pilot page and adds/removes associations with loading, error, stale-response, reselection, and focus behavior, and non-admin roles cannot see association controls. Assert the flight battery selector includes active shared batteries for the selected pilot, excludes foreign or retired batteries, and clears selections when the flight pilot changes; assert pilot detail shows shared batteries across all pages.
- `battery-multi-pilot-browser`: update `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs` for the new battery response and seed projection. Verify in real Chrome that `ADMIN` can add a second pilot association to a synthetic battery, that the battery appears for both pilots in the flight selector, that `PILOT` sees shared active batteries for managed pilots but no association editor, and that `VIEWER` sees read-only battery data. Keep existing battery charge/retire, flight, backup, transfer, guide-capture, focus, and layout scenarios passing; do not change capture names, routes, roles, or privacy scopes.
- `battery-multi-pilot-documentation-review`: review `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `frontend/DEV-GUIDELINES.md`, and the three role guides against the implementation. Confirm no stale statement says a battery belongs to exactly one pilot, update the legacy seed and version-1 backup compatibility wording, and record the review evidence in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types`, inspect the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat generation is clean. Do not commit `contracts/openapi.yaml`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The configured browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes its dependency installation. On a macOS host, keep the host awake for the long browser check with a bounded helper such as `caffeinate`, and report any environment failure exactly without replacing the check with a narrower command.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no dependency, unrelated API, or transfer-format change beyond the declared battery-sharing behavior.

## One-time manual verification

None. The API tests, migration test, component tests, and configured real-browser check cover association management, authorization, history preservation, flight selection, backup compatibility, and focus behavior. If the required browser check cannot run in the environment, report the exact command and failure; do not claim manual verification.

## Acceptance criteria

1. Every battery can belong to one or more pilots through unique associations, every existing battery is backfilled with its original pilot, and no per-pilot copies or history loss occurs. `battery-multi-pilot-api`, `battery-multi-pilot-migration`, and `battery-multi-pilot-contract` verify this.
2. Only administrators can add or remove battery-pilot associations; managers of any associated pilot can use existing battery-management actions; flight creation and correction require battery association with the actual pilot; failures are atomic and role-correct. `battery-multi-pilot-api`, `battery-multi-pilot-authorization`, and `battery-multi-pilot-contract` verify this.
3. Complete JSON backups and development seeds preserve or accept multi-pilot battery associations with legacy `pilotKey` compatibility, and flight transfer references and validation use the complete association set. `battery-multi-pilot-compatibility` verifies this.
4. Battery list, detail, create/edit, association editor, pilot detail, and flight battery selection expose multi-pilot batteries with all pilot pages, correct authorization, stale-response protection, and keyboard focus behavior. `battery-multi-pilot-ui` and `battery-multi-pilot-browser` verify this.
5. The shared, backend, frontend specifications, README, developer guidelines, and role guides are consistent, generated contracts and types match backend annotations, and all standard checks pass. `battery-multi-pilot-documentation-review` and the standard project checks verify this.

## Optional: Specification changes

Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `frontend/DEV-GUIDELINES.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` for battery sharing, association authorization, API responses, backup and seed compatibility, flight battery rules, and UI behavior. Inspect every occurrence of battery-to-pilot cardinality and related access rules in each specification and leave no contradictory statements.
