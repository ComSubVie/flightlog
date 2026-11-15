# Feature-T5. Record optional per-cell resistance with battery charges

## Intent

Charges currently record a pre-charge voltage for every battery cell but no resistance readings. Let a pilot or administrator record per-cell resistance in milliohms for a charge, while allowing each charge to omit resistance measurements.

## Scope and contract

- Add optional per-cell resistance data to an individual charge, not to the battery's shared current state. When readings are supplied, require one positive decimal value in milliohms for every cell, ordered by cell index; partial lists, empty arrays, and null entries are invalid. When no readings are supplied, accept an omitted field or `null`.
- Add `cellResistances` to `ChargeRequest` as an optional nullable array. Describe the unit and all-or-none cardinality in the generated schema. A non-null array must match the battery's `cellCount`; retain all existing charge requirements, including one valid pre-charge voltage per cell.
- Update `backend/src/main/java/com/flightlog/backend/battery/ChargeRequest.java`, `ChargeResponse.java`, `Charge.java`, and `BatteryService.java` to validate, persist, order, and return the optional values without changing existing charge-cycle or audit behavior.
- Add `cellResistances` to `ChargeResponse` as a required nullable array: return `null` when resistance was not recorded, including for existing charges, and return the ordered per-cell values when present. Persist supplied values with their cell order. Charges remain append-only; do not add charge editing or a battery-level resistance field.
- In the battery detail charge form in `frontend/src/features/resources/ResourceDetailView.vue`, add an optional resistance input for every cell, labelled with its cell number and `mΩ`. The user may leave every resistance blank or enter a positive value for every cell; partial entry and zero or negative values show a field error and do not submit. Submit no resistance as `null` or an omitted request property. On success, close the form, refresh the battery and charge history, display each recorded value beside its matching cell in `mΩ`, and return keyboard focus to **Record charge**; do not render absent readings as zero or blank values. Cancel closes without sending a request or changing history and returns focus to **Record charge**.
- Preserve existing charge authorization, active-battery restrictions, voltage and capacity validation, cycle increments, and `BATTERY_CHARGED` audit behavior. A successful charge increments cycles exactly once whether or not resistance is recorded. Rejected resistance input creates no charge or audit event and does not increment cycles.
- Update [docs/SPEC.md](../../../docs/SPEC.md), [backend/SPEC.md](../../../backend/SPEC.md), [frontend/SPEC.md](../../../frontend/SPEC.md), and [docs/user-guide-content/pilot.md](../../../docs/user-guide-content/pilot.md) to document per-cell milliohm readings, their all-or-none optionality, and their display in charge history.
- For the API contract, keep `ChargeRequest.cellResistances` optional and nullable; when non-null, require a non-empty array of positive decimal items in milliohms with runtime length equal to the battery's `cellCount`. Omitted or null means no readings; an empty array is invalid. `ChargeResponse.cellResistances` is required and nullable; when non-null it contains one ordered value per cell, has at least one item, and contains positive decimal values. Both schema descriptions identify the milliohm unit. Regenerate OpenAPI from annotations and review `contracts/openapi.yaml`; it is ignored and must not be committed. Run `npm run api:types` and review and commit the tracked `frontend/src/api/schema.d.ts`; the request field should be optional and nullable, and the response field required and nullable.
- No new role, route, seed, or fixture is required. Extend the existing synthetic PILOT charge journey and retain its battery setup and retirement checks.
- Prerequisites or dependencies: None.

### Lesson provenance

- None.

### Scope-gate allowances

- `frontend/tools/browser-check.mjs`
- `docs/SPEC.md`
- `backend/SPEC.md`
- `frontend/SPEC.md`
- `docs/user-guide-content/pilot.md`
- `harness/plan.md`
- `harness/tickets/Feature-T5.md`
- `harness/tickets/done/Feature-T5.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- In `FlightLogApiIntegrationTest`, an authorized pilot manager records a charge with omitted and null `cellResistances`; each request succeeds with `201`, and parsed JSON confirms the `cellResistances` property is present and null in both create and `GET /api/batteries/{id}/charges` responses. Each accepted charge increments cycles once and records the existing charge audit event. Verify through the public history API that a persisted charge with no resistance data, representing a pre-existing charge, also serializes the property as null rather than omitting it.
- In `FlightLogApiIntegrationTest`, record a charge with one positive resistance value per cell on a multi-cell battery; assert the response and paginated charge history preserve the exact values and cell order, and that cycle/audit behavior is unchanged.
- In `FlightLogApiIntegrationTest`, reject empty and partial arrays, null elements, zero, and negative values with `400`; assert no charge is stored, the cycle count is unchanged, and no charge audit event is written. Retain the successful resistance-omitted charge and existing wrong-voltage-count rejection so optional resistance cannot bypass voltage validation.
- Retain `registrationChargeFlightAndRetirementRespectDomainRules` in `FlightLogApiIntegrationTest` and its rejection of charging a retired battery with `409`.
- In `FlightLogApiIntegrationTest`, inspect `/v3/api-docs`: `ChargeRequest` has exactly `chargedAt`, `capacityCharged`, `cellVoltages`, and `cellResistances`; only the first three are required, and only `cellResistances` is nullable. A non-null resistance array has at least one positive numeric item, with the milliohm unit and all-or-none cardinality described. Assert `ChargeResponse` has exactly `id`, `batteryId`, `chargedAt`, `capacityCharged`, `cellVoltages`, and `cellResistances`; all are required, only `cellResistances` is nullable, and a non-null resistance array has at least one positive item with a description specifying milliohms and per-cell ordering.
- Extend `frontend/src/features/batteries/chargeDraft.test.ts` to prove an all-blank resistance draft means no readings, a complete positive draft is accepted, and partial, zero, or negative entries are rejected.
- In `frontend/src/features/resources/modelTypeAndImage.test.ts`, add or extend `ResourceDetailView` component tests proving the charge form submits null/omits resistance when all cells are blank, submits the ordered values when every cell is filled, and submits nothing while displaying field errors for partial or non-positive values. Assert success refreshes battery cycles and charge history, cancel sends no request or changes history, focus returns to **Record charge** after save and cancel, and charge history displays values with the correct cell and `mΩ` while an absent resistance is not displayed as zero.
- Extend the existing PILOT charge journey in `frontend/tools/browser-check.mjs` to enter resistance for each cell, save, and verify those values appear in charge history after the battery detail is refreshed and reloaded; retain the assertion that one successful charge increments the cycle count exactly once. Assert the new resistance controls are visible in the successful journey and focus returns to **Record charge** after cancel and save. Keep the existing `verifyCssVisibilityRegression` run and its negative cases for layout-bearing controls hidden by CSS on themselves or ancestors; hidden controls must not satisfy visibility checks.
- Search all charge/resistance statements in the three SPEC files and the pilot guide to confirm they consistently describe optional all-or-none per-cell readings in milliohms.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review `src/api/schema.d.ts`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Run `make user-guide` from the repository root to exercise the real-Chrome journey and render the updated guide. The generated `docs/user-guide/` output is ignored; review it but do not commit it.
- Before a commit containing Markdown, format the exact changed Markdown paths with the repository formatter and run `git diff --check`.

## One-time manual verification

The Implementor can verify this through the existing real-Chrome synthetic PILOT journey; no human-only acceptance is required. Its isolated setup creates the synthetic account, managed pilot, model, airfield, and an active three-cell battery before browser navigation. In the PILOT session, open **Batteries** (`/batteries`), select **Add Battery**, select the managed pilot, enter the battery name, `3` cells, capacity, C-rating, and purchase date, then select **Save battery**. Reopen **Batteries** and open the exact new battery row. The detail page's `GET /api/batteries/{id}`, `GET /api/batteries/{id}/charges`, `GET /api/batteries/{id}/comments`, `GET /api/batteries/{id}/audit`, and `GET /api/flights?batteryId={id}` requests then have a persisted battery and authorized managed PILOT; its `GET /api/pilots`, `GET /api/models`, and `GET /api/airfields` reads are supplied by the existing synthetic setup. Select **Record charge**, enter the capacity and all three required pre-charge voltages, enter three resistance values in `mΩ`, and select **Save charge**. Verify the form closes, focus returns to **Record charge**, the cycle count advances once, and the refreshed and reloaded charge history shows each resistance beside the corresponding cell. Cancel a second entry to verify no request is sent, history remains unchanged, and focus returns to **Record charge**. If an input or charge request fails, report its actual error rather than bypassing validation. The existing browser runner exercises visible controls and rejects controls hidden by CSS.

## Acceptance criteria (the Evaluator judges)

- A charge may omit or null resistance data, or include a positive milliohm value for every battery cell; empty, partial, or invalid measurements are rejected without a charge, cycle increment, or audit event.
- Charge responses and history return the ordered resistance array when recorded and an explicit `null` when absent, including for existing charges. Existing voltage, capacity, authorization, retirement, and audit rules remain intact, and every successful charge increments cycles exactly once.
- The battery detail form supports all-blank or all-filled resistance input, and charge history displays recorded values in milliohms next to the correct cells without showing absent values as zero; saving or canceling closes the form and returns keyboard focus to **Record charge**.
- OpenAPI and generated frontend types accurately describe the optional nullable request and required nullable response fields; the named backend, frontend, OpenAPI-generation, and user-guide checks pass.
- The named specifications and pilot guide consistently describe resistance as optional for each charge, all cells or none, measured in milliohms.

## Optional: Specification changes

Update [docs/SPEC.md](../../../docs/SPEC.md), [backend/SPEC.md](../../../backend/SPEC.md), [frontend/SPEC.md](../../../frontend/SPEC.md), and [docs/user-guide-content/pilot.md](../../../docs/user-guide-content/pilot.md); review all charge, cell-voltage, and resistance descriptions for consistency.
