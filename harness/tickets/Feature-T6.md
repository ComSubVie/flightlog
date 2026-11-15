# Feature-T6. Add model battery guides and flight battery combinations

## Intent

Let model owners record optional battery compatibility guides and help flight recorders select appropriate battery combinations. Guides cover cell count, capacity, and combined weight, with series and parallel combinations supported. These are selection guides, not an absolute prohibition: an explicit Show all control must expose and allow saving incompatible selections with a visible warning.

Source: owner discussion, 2026-11-15. Confirmed: optional battery weight in grams; batteries with unknown weight remain selectable; every minimum/maximum is independently optional and inclusive; weight is combined across selected batteries; series and parallel combinations are both supported; Show all permits saving incompatible combinations with a warning; any unknown weight makes the weight check unknown rather than incompatible; incomplete combinations may be assembled in the normal list.

## Scope and contract

### Model guides and battery weight

- Add one optional guide per shared model, applicable to every model type and associated pilot. Each bound is independently optional: minimum/maximum cell count, minimum/maximum capacity in mAh, and minimum/maximum combined weight in grams. All bounds are inclusive. Cell bounds are positive integers; capacity bounds are decimal values of at least 0.01 mAh, matching the existing capacity domain; weight bounds are positive decimal grams. When both bounds for a dimension exist, minimum must not exceed maximum. Blank values mean no bound, not zero.
- Use an optional/nullable `batteryCompatibility` object on model create/update requests and all `ModelResponse` surfaces, with independently optional/nullable `minCells`, `maxCells`, `minCapacity`, `maxCapacity`, `minWeightGrams`, and `maxWeightGrams` numeric properties. A missing/null object, or an object with all bounds absent, means no guide. Omission/null on full model update clears the guide; explicitly document that replacement behavior. Preserve all unrelated model fields and associations.
- Add optional/nullable positive decimal `weightGrams` to battery create/update requests and responses. Blank, omitted, or null means unknown weight; omission/null on full update clears it. Display grams in create/edit forms and battery details, and distinguish unknown from zero. Existing batteries retain unknown weight without fabricated values.
- New request properties are optional and nullable. Responses always include `ModelResponse.batteryCompatibility`, `BatteryResponse.weightGrams`, and `FlightResponse.batteryConnectionMode`, each required but nullable. A non-null guide response contains all six named bound properties, required but individually nullable; normalize an all-empty guide to `null`. Annotate and test these exact absent-versus-null semantics rather than relying on serializer defaults.
- Add accessible guide fields to existing model create/edit forms and a labeled guide summary in model details. Save and clear individual bounds, show validation errors without losing other fields, and refresh the visible shared model/battery data on success. Cancel/close discards draft changes, makes no mutation request, and returns focus to the invoking control. Keep existing management permissions.

### Connection mode and combination arithmetic

- Support `SERIES` and `PARALLEL` as a flight's `batteryConnectionMode`, persisted and returned by flight create/get/list/correction responses. Single-battery quantities are that battery's values; no battery selection remains permitted and is not rejected by a guide.
- In series, effective cells are the sum of cell counts and effective capacity is the lowest selected capacity. In parallel, cell counts must match, effective cells equal that common count, and effective capacity is the sum of capacities. In both modes, total weight is the sum of selected weights only when every selected weight is known.
- If any selected weight is unknown, the complete weight check is unknown, not incompatible: do not compare a partial known-weight sum with either weight bound. Still evaluate cell count and capacity normally. Show an explicit unknown-weight explanation; do not claim the combination is proven compatible on weight.
- Include independent arithmetic examples in tests: two 3-cell 2200 mAh packs produce 6 cells/2200 mAh in series or 3 cells/4400 mAh in parallel; known weights sum in both modes. Cover unequal capacities in series using the minimum, not a sum or an average. A parallel selection with unequal cell counts is marked incompatible with an explanation; do not invent an effective common cell count.
- Expose a Series/Parallel choice while assembling the flight's battery selection. The new flight UI requires an explicit mode before submitting two or more batteries; do not infer a wiring layout from the model's guides. Zero/one battery does not require a mode. Keep the mode through save/reopen; reset flight-specific draft state on a new flight.
- Preserve existing clients and historical records: the API accepts omitted/null `batteryConnectionMode`, including existing multi-battery requests, and existing stored flights read back as unspecified rather than being silently reclassified as series or parallel. An unknown enum value is invalid. The new UI can mark an unchosen multi-battery mode as incomplete until chosen. No mixed series-parallel topology, per-battery wiring graph, per-flight weight snapshot, or automatic choice of a physically optimal configuration is requested.

### Selection, incomplete combinations, and Show all

- Apply guide evaluation to the complete selected combination, not each battery in isolation. Keep normal ownership/active-status filtering authoritative: Show all never exposes or permits retired batteries or batteries belonging to a different actual pilot, and never bypasses model-pilot association or caller authorization.
- The default view omits candidates that would produce a definite upper-bound violation or a parallel cell mismatch when added to the current selection. An intermediate selection below a minimum is shown as incomplete and remains selectable so that another pack can complete it; do not hide the first 3-cell pack merely because the model's minimum is 6 cells. Missing mode or unknown weight must not masquerade as a proven mismatch. No exhaustive search for every possible future combination is required.
- Show an accessible combination summary with effective cells, capacity, total/unknown weight, chosen mode, and clear compatible/incomplete/incompatible/unknown explanations as applicable. During assembly, below-minimum values are incomplete; at submission a final below-minimum combination is incompatible. Unknown weight alone never blocks submission.
- Add a keyboard-accessible Show all toggle/button, off for each new flight, that includes otherwise hidden incompatible candidates. Mark them with explanatory text or an icon plus text, not color alone, and allow selection. Assess a candidate in the context of the current selection and mode, and recalculate after each relevant change.
- A selected incompatible final combination may be saved when Show all is enabled, with a visible non-blocking warning. Without Show all, direct the user to enable it or adjust the selection; do not silently discard batteries or save a contradictory selection. Backend guide mismatches are advisory, not a new HTTP rejection: valid flight create/correction requests remain accepted even if they contradict a guide or the selected parallel layout. Validation of the input shape and existing permissions, existence, ownership, active status, and model association remains mandatory.
- Turning Show all off, changing mode, or changing the selected model must not silently remove already selected batteries or hide them from the user; retain them visibly, recompute the summary/warnings, and apply the final-submission rule. Changing the actual pilot retains the existing behavior of clearing the selected model and batteries. Switching models uses the new model's shared guide.
- Load all pages needed for pilot-owned battery/model options. Do not lose compatible packs or misclassify combinations because a record occurs beyond the default page. Preserve existing loading/error/retry behavior, and ignore stale pilot/model option responses or disable the relevant controls until the current request settles; test late responses after reselection.
- Keep saved flights intact when model guides or battery weights later change. Do not rewrite history, battery cycles, or audit entries. Any displayed live guide evaluation must be identified as based on current data, not a stored historical verdict. Display a saved flight's mode or unspecified legacy state in its details.

### Surfaces, documentation, and boundaries

- Backend: extend model/battery DTOs, persistence and existing service validations, and flight DTOs/persistence for the mode. Applicable existing operations include model create/update and every operation emitting `ModelResponse` (query, status, image, and association operations), battery create/update/list/get and retire responses that emit `BatteryResponse`, and flight create/update/list/get. No new public compatibility endpoint or new authorization policy is required.
- Frontend: extend the existing resource create/edit/detail views and generated API types; use a shared, testable combination evaluator for the flight form rather than conflicting per-component formulas. Updating the existing correction API contract does not require adding a new administrator flight-correction UI.
- Update all relevant statements in `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` consistently, including optional batteries, shared models, and the explicit advisory override. Update authored pilot-guide instructions for model guides, optional weight, combination mode, unknown weight, and Show all. Preserve existing capture placeholders; do not hand-edit generated guides.
- No extra dependencies or new browser framework. Keep existing image/default-type behavior, per-cell charge data, role boundaries, cycle accounting, unrelated filters, and shared-model associations intact. Prerequisites: none beyond the existing toolchain; Feature-T3 through Feature-T5 are already accepted.
- The pending Dev-T4 seed profile is not a prerequisite. This ticket's browser tests must create their own synthetic records using existing supported tooling and HTTP/UI setup, without relying on unimplemented dev fixtures. If Dev-T4 is implemented first, keep omitted optional fields in its example valid; do not broaden this ticket into a seed-format redesign.

### Lesson provenance

None. This is an owner-requested product feature.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths; these do not grant Implementor lifecycle permissions:

- `harness/plan.md`
- `harness/tickets/Feature-T6.md`
- `harness/tickets/done/Feature-T6.md`

Additional implementation paths:

- `docs/SPEC.md`
- `backend/SPEC.md`
- `frontend/SPEC.md`
- `docs/user-guide-content/pilot.md`
- `frontend/tools/browser-check.mjs`

Backend/frontend source, tests, and generated frontend API declarations are under built-in allowed paths. The ignored OpenAPI file must be regenerated/reviewed, not committed. Keep browser regressions in the existing browser-check tool and component/unit tests in `frontend/src/`; no additional tool-path exemption is implied.

## Mechanical checks (the Evaluator re-runs)

Named durable scenarios must exercise public HTTP behavior and rendered UI where relevant, not just DTO accessors or production code reused as its own test oracle:

- `guide-and-weight-roundtrip`: create/update/read shared models and batteries with all bounds, independently omitted min/max bounds, exact equal bounds, one-sided bounds, explicit nulls, and clearing. Assert all affected response surfaces contain the same guide/weight data, and existing unrelated fields and pilot associations remain intact. Use authenticated ADMIN and a permitted non-admin pilot manager; reject another pilot's mutation and VIEWER mutation using existing statuses, with no changed guide/weight or audit side effect. Existing authenticated read access remains unchanged.
- `guide-and-weight-validation`: reject nonpositive weight, noninteger/nonpositive cell bounds, capacity below 0.01, invalid weight bounds, and min greater than max for each dimension through both create and update APIs; retain inclusive equality and valid one-sided bounds. Verify documented field errors and unchanged stored values after rejection. A missing guide or weight remains accepted.
- `combination-arithmetic`: independent table-driven frontend tests of series/parallel formulas, single/zero battery, unequal capacities, parallel cell mismatch, exact inclusive limits and just-outside values on each dimension, individually missing bounds, no guide, incomplete selections, and mode changes. Assert both quantities and reason/status, not just a truthy flag. Cover all-known weight and a mix of known/unknown weights with both min and max present; unknown disables the entire weight comparison while cell/capacity mismatches still appear.
- `flight-mode-and-advisory-override`: HTTP create/correct/get/list round trips for each mode and null, including incompatible guides and parallel cell mismatch accepted as advisory. Invalid enum is rejected; empty battery arrays remain accepted; existing active-status/owner/model-association restrictions remain enforced even for advisory overrides. Assert successful flights do not increment cycles; correction preserves identity and records its existing correction audit, and rejected operations leave flight/audit state unchanged. Include persisted legacy flights with no mode and legacy multi-battery requests omitting the new property.
- `compatibility-selector-state`: rendered component tests of model guides and weight fields, blank/null handling, summary labels, default filtering, incomplete 3-cell-to-6-cell assembly, Show all reveal/mark/select, and explicit warning-only save. Verify a final under-minimum or over-maximum selection cannot be accidentally submitted with Show all off; unknown weight alone remains selectable/saveable. Show all does not reveal retired or foreign-pilot packs. Already selected packs remain visible across toggle/mode/model changes. Cover save errors retaining draft input, successful refresh, pilot reset, and option-response races with a deferred stale response.
- `compatibility-pagination-and-access`: put the needed associated model and active pilot-owned batteries beyond the default page; prove the actual selectors include them and produce the same result as an otherwise identical first-page fixture. Keep disallowed packs excluded in both normal and Show all views. Verify control visibility for ADMIN, a permitted PILOT manager, and VIEWER without duplicating backend policy in the UI.
- `compatibility-browser-journey`: extend `frontend/tools/browser-check.mjs` with a synthetic managed pilot, model, airfield, two 3-cell 2200 mAh batteries with known weights, and an unknown-weight pack. Through actual UI actions, save guides and weight, assemble the initially incomplete series pair to a 6-cell match, switch to parallel and observe 3 cells/4400 mAh, exercise unknown weight, and save an explicitly incompatible selection via Show all with a visible warning. Reopen saved details to verify persisted guides, weights, mode, and battery IDs. Include actual browser keyboard activation/focus observations for the changed controls and model/battery edit Cancel; observe request starts to prove Cancel makes no mutation, rather than relying on unchanged record counts.
- `history-and-api-contract-preservation`: persist representative pre-feature model, battery, and multi-battery flight rows and read them through HTTP with null new optional fields; do not fabricate historical weights/modes. Changing a guide/weight leaves existing flight identity/associations, cycle counts, and prior audit entries intact. Regenerate OpenAPI and assert optional request/null semantics, positive numeric limits, mode enum, and all required/nullable response-property sets for `ModelResponse`, `BatteryResponse`, and `FlightResponse`, including representative nested/paginated serialization. Assert the compatibility descriptions explain advisory override, unknown weight, and omitted legacy mode.
- `spec-and-guide-consistency`: inspect every occurrence of model ownership, flight battery selection, battery properties, and related validation rules throughout the three named SPEC documents and authored pilot guide. Require no contradictory hard-compatibility prohibition or per-battery-weight claim. Preserve guide capture identifiers and use existing local guide generation to verify updated authored text can render.

Standard project checks:

- From `backend/`: `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`. Review the generated ignored `contracts/openapi.yaml`; never hand-edit or commit it.
- From `frontend/`: `npm run api:types`, review the tracked `src/api/schema.d.ts` diff, then `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`.
- From the repository root, run `make user-guide` using its isolated synthetic journeys; inspect the updated pilot guide text and retain failures rather than substituting preview scripts or fabricated screenshots. Do not commit generated `docs/user-guide/`.
- Before committing Markdown, run `make -o install format-markdown FILES="docs/SPEC.md backend/SPEC.md frontend/SPEC.md docs/user-guide-content/pilot.md"` for those implementation files and `git diff --check`; format exact closeout Markdown paths separately.

## One-time manual verification

None beyond `compatibility-browser-journey` and generated-guide inspection, which the Implementor and independent Evaluator can perform with the existing real-Chrome tooling. Those journeys must retain the synthetic setup identifiers, actual browser input/focus, computed summaries, warnings, saved result, and relevant request failures in run evidence. No human-only device interaction or new preview script is required.

## Acceptance criteria (the Evaluator judges)

1. All model types can store/clear independently optional inclusive cell/capacity/combined-weight bounds, and batteries can store/clear optional weight in grams, with valid legacy null behavior and existing permissions. Verified by `guide-and-weight-roundtrip`, `guide-and-weight-validation`, and `history-and-api-contract-preservation`.
2. Series/parallel modes use the agreed combination arithmetic, persist on flights, retain unspecified legacy mode, and correctly distinguish unknown total weight from a proven mismatch. Verified by `combination-arithmetic`, `flight-mode-and-advisory-override`, and `history-and-api-contract-preservation`.
3. Default selection supports assembling incomplete combinations, while Show all exposes marked incompatible packs and permits a warned save. It never bypasses existing resource eligibility or authorization. Verified by `compatibility-selector-state`, `compatibility-pagination-and-access`, `flight-mode-and-advisory-override`, and `compatibility-browser-journey`.
4. State transitions, pagination, late responses, errors, save refresh, Cancel, and keyboard focus behave as specified without silently losing selected batteries. Verified by `compatibility-selector-state`, `compatibility-pagination-and-access`, and `compatibility-browser-journey`.
5. Existing flights are not rewritten when guides or weights change; optional batteryless flights, cycles, per-cell charge history, image behavior, and shared-model identity remain intact. Baseline: this ticket's implementation-entry revision with identical roles, records, and requests except for the explicitly introduced optional fields. Verified by `history-and-api-contract-preservation`, `flight-mode-and-advisory-override`, the existing feature regressions, and the full project suites.
6. Backend annotations, regenerated types, all three product specifications, and authored pilot-guide instructions describe the same advisory rules; applicable project and browser checks pass. Verified by `history-and-api-contract-preservation`, `spec-and-guide-consistency`, and the listed standard checks.

## Optional: Specification changes

Required minimal changes to `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` for guides, optional weight, connection modes, combination arithmetic, incomplete selections, and Show all's advisory override. Review the complete related rule sets, not just newly edited paragraphs; do not weaken active-status, ownership, association, or authorization requirements.
