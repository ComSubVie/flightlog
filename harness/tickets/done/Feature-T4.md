# Feature-T4. Allow flights without assigned batteries

## Intent

Pilots who fly without an assigned battery currently cannot record the flight because both the API and flight form require at least one battery. Allow flights to have no battery associations without weakening validation when batteries are supplied.

## Scope and contract

- `POST /api/flights` and `PUT /api/flights/{id}` accept an explicit empty `batteryIds` array. Keep `batteryIds` a required, non-null JSON array; omitted or null arrays and null array elements remain invalid with `400`. Do not treat an omitted or null value as an empty array.
- Creating a flight with `batteryIds: []` returns `201` and persists no battery associations. Correcting a flight with `batteryIds: []` returns `200`, removes its prior battery associations, preserves its ID, and records the existing `FLIGHT_CORRECTED` audit event. Flight responses, including list and detail reads, emit `batteryIds: []`, never null or an omitted property.
- Empty battery assignments do not bypass other validation. When IDs are supplied, batteries must still exist, belong to the flight's actual pilot, and be active; unknown IDs return `404`, batteries belonging to another pilot return `400`, and retired batteries return `409`. Rejections must not create or alter a flight or its audit history. Preserve existing authentication, role, model/pilot eligibility, and audit rules, including the model-association requirement in [Feature-T3](./Feature-T3.md).
- In the flight creation form in `frontend/src/features/resources/ResourceEditor.vue`, make battery selection optional, including when the pilot has no active batteries. Keep the existing pilot-specific active-battery filtering, and keep pilot, model, airfield, takeoff, and duration required. The helper text must say that battery selection is optional. Saving with no selection closes the form and refreshes the register; the flight is displayed as `0 packs` in the register and detail/related-flight summaries. Cancel closes without sending a request or changing data; existing keyboard-focus behavior is unchanged.
- In the generated OpenAPI request schema, `batteryIds` remains required and non-null, is an array of non-null `int64` values, keeps `uniqueItems`, and has no positive `minItems` constraint; its description says an empty array is allowed. The required response property remains an array that may be empty. Regenerate OpenAPI from annotations and review `contracts/openapi.yaml`; it is ignored and must not be committed. Run `npm run api:types` and review `frontend/src/api/schema.d.ts`; the TypeScript request and response shapes remain required `number[]` fields unless generation demonstrates otherwise.
- Update [docs/SPEC.md](../../../docs/SPEC.md), [backend/SPEC.md](../../../backend/SPEC.md), [frontend/SPEC.md](../../../frontend/SPEC.md), and [docs/user-guide-content/pilot.md](../../../docs/user-guide-content/pilot.md) so none says that every flight must have at least one battery. Preserve the guide's assigned-battery example while explaining that battery selection is optional.
- No database migration or fixture change is required. Coordinate with [Feature-T3](./Feature-T3.md) because both tickets affect flight requests and the creation form; integrate both behaviors without relaxing its model/pilot eligibility checks.

### Lesson provenance

- None.

### Scope-gate allowances

- `docs/SPEC.md`
- `backend/SPEC.md`
- `frontend/SPEC.md`
- `docs/user-guide-content/pilot.md`
- `frontend/tools/browser-check.mjs`
- `harness/plan.md` — reserved for Orchestrator closeout only; not an implementation deliverable and may not be changed or staged by the Implementor.
- `harness/tickets/done/Feature-T4.md` — reserved for Orchestrator closeout only; not an implementation deliverable and may not be changed or staged by the Implementor.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- In `FlightLogApiIntegrationTest`, an authorized pilot manager creates a flight with `batteryIds: []`; assert `201`, an empty response array, and empty arrays from `GET /api/flights/{id}` and the paginated flight list. The pilot and model must satisfy the existing model/pilot eligibility rule.
- In `FlightLogApiIntegrationTest`, an administrator corrects a flight that had batteries using `batteryIds: []`; assert `200`, the same flight ID, empty arrays on the correction and subsequent read, and one `FLIGHT_CORRECTED` audit event.
- In `FlightLogApiIntegrationTest`, prove that a missing or null `batteryIds` property and a null array element still return `400`; unknown battery IDs still return `404`, another pilot's battery still returns `400`, and a retired battery still returns `409`. Assert rejected create/correction requests have no flight or audit side effects, and retain a successful non-empty-battery case.
- In `FlightLogApiIntegrationTest`, inspect `/v3/api-docs` and assert the request and response `batteryIds` properties are required arrays of non-null `int64` items; the request retains `uniqueItems`, has no positive `minItems`, and describes empty-array acceptance; the response remains required and may be empty.
- Add or extend frontend component tests for `ResourceEditor` proving that an active battery option left unselected and a pilot with no active battery options both submit `batteryIds: []` without a required-field error, while selecting an active battery still submits its ID. Assert the existing pilot-specific active-battery filtering still excludes retired and other-pilot batteries.
- Add or extend `ResourceListView` and `ResourceDetailView` tests proving a flight response with `batteryIds: []` renders `0 packs` rather than a dash, blank value, or failure state, both in flight detail and in a pilot, model, or airfield related-flight row.
- Extend the existing PILOT flight journey in `frontend/tools/browser-check.mjs` with a second flight that leaves the battery selector empty, then verifies the matching register row and detail show zero packs. Keep the current assigned-battery journey. Use the existing `selectOption` helper only after each pilot, model, and airfield selector is enabled and has exactly one enabled option matching the expected human-readable name in the selected pilot context; missing or ambiguous matches must fail with the actual response/prerequisite problem, not an internal ID or arbitrary delay. Retain the `expanded journey selectors wait for readiness and reject zero or ambiguous matches` test in `frontend/tools/user-guide.node-test.mjs` and the browser runner's `verifyCssVisibilityRegression` checks for visible controls and controls hidden by CSS on themselves or ancestors.
- Search the three SPEC files and the pilot guide to confirm no statement still requires one or more batteries or at least one battery for every flight.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review `src/api/schema.d.ts`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Run `make user-guide` from the repository root to exercise the real-Chrome journey and render the updated guide. The generated `docs/user-guide/` output is ignored; review it but do not commit it.
- Before a commit containing Markdown, format the exact changed Markdown paths with the repository formatter and run `git diff --check`.

## One-time manual verification

The Implementor can verify this through the existing real-Chrome synthetic PILOT journey; no human-only acceptance is required. The existing setup creates the managed pilot, model, airfield, and active battery before visiting `/flights`, so the route's flight and reference-data requests have their prerequisites and no new fixture is needed. Open **Flights**, select **Add Flight**, choose the synthetic pilot, its model, and the synthetic airfield by their displayed names after each selector is ready, leave **Batteries** unselected, enter takeoff and duration, and save. Verify the form closes and the new row shows `0 packs`; open the flight and verify its Batteries detail shows `0 packs`, then open the pilot or model record and verify its related-flight row shows zero battery packs. Cancel a second open flight form and verify that it closes without creating a row. If a selector does not contain exactly one enabled option matching the expected name, report the failed request or prerequisite instead of bypassing the selector.

## Acceptance criteria (the Evaluator judges)

- A flight can be created and corrected with an explicit empty battery array, and all create, correction, list, and detail responses preserve it as `[]`; correction preserves identity and audit behavior.
- Missing, null, and null-element battery inputs remain invalid, and unknown, wrong-pilot, and retired battery IDs retain their existing statuses and have no side effects.
- The flight form accepts no battery selection, including when no active battery options exist; required flight fields, role and model/pilot rules, and non-empty battery validation remain intact. Successful creation refreshes the visible register and shows zero packs in flight views; cancel creates no flight.
- OpenAPI accurately describes the required but empty-allowed request array and empty-capable response array; generated frontend types remain accurate, and the named project checks pass.
- The named specifications and pilot guide consistently describe battery assignment as optional, with no contradictory minimum-battery invariant.

## Optional: Specification changes

Update [docs/SPEC.md](../../../docs/SPEC.md), [backend/SPEC.md](../../../backend/SPEC.md), [frontend/SPEC.md](../../../frontend/SPEC.md), and [docs/user-guide-content/pilot.md](../../../docs/user-guide-content/pilot.md); review all battery-cardinality and flight-eligibility statements in those files for consistency.
