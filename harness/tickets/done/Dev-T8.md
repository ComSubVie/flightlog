# Dev-T8. Use meaningful example data in the user guides

## Intent

Make the generated user guides and their screenshots easier to understand by replacing generic browser-check pilot, model, and airfield examples with meaningful, realistic examples.

## Scope and contract

- Update the isolated synthetic data used by the real-browser guide journeys in `frontend/tools/browser-check.mjs`, including names shown in guide captures and any dependent setup, selectors, and assertions. The current guide journey displays placeholder names such as `Guide Pilot` and `Guide Model`; its shared setup also creates a placeholder airfield at `(0, 0)`.
- Use fictional pilot profiles with plausible human first and last names, rather than actual people's personal data. Guide-visible model examples must use the names of real model aircraft, correctly matched to their app model types; show examples for at least two different supported types in the generated guide screenshots. Verify each example and its type against a public manufacturer or other authoritative source and retain source links with the implementation evidence. These examples do not assert that a real person owns or flies a model.
- Where public, reliable sources can be found, use real Austrian model-airfield names and their corresponding approximate latitude and longitude for guide-visible examples. Verify each name and location together against a public authoritative source and retain the source link and coordinates with the implementation evidence. If a location cannot be verified, do not invent a real club or precise coordinate: use a clearly fictional example in Austria and explain the limitation in the handoff. Do not copy private information or imply that a fictional pilot is affiliated with an actual airfield.
- Keep examples consistent across create/edit operations, associated records, exports, guide prose, and screenshots; retain distinct, uniquely selectable identities where journeys require them. Keep synthetic account identities, credentials, and internal identifiers isolated and privacy-safe. Preserve the existing later-page coverage and existing browser and guide scenarios, including selectors that wait for an enabled control with exactly one matching human-readable option; report missing or ambiguous options and their prerequisite state instead of injecting IDs or using arbitrary delays.
- Update `frontend/tools/user-guide.node-test.mjs` and any affected role-guide sources under `docs/user-guide-content/` as needed. Do not change the development seed, application behavior, permissions, API contracts, dependencies, or the real-browser lifecycle. Preserve the Dev-T2/Dev-T3 capture inventory, role-specific journeys and reuse rules, privacy checks, atomic output preservation, and synthetic-only isolation; do not weaken privacy checks because an example uses a real model or public airfield name. Generated output under `docs/user-guide/` remains ignored and must not be committed.
- Intended order: complete this ticket before [Dev-T6](../Dev-T6.md) and [Dev-T7](../Dev-T7.md), so their new captures use the improved examples rather than requiring another recapture. This is a recommended execution order, not an edit to either existing ticket or a change to their prerequisites.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T8.md`
- `harness/tickets/done/Dev-T8.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `guide-example-identities-and-types`: extend the existing guide tests to check the guide-visible example dataset contains plausible fictional full pilot names and real model examples for at least two distinct supported types. Assert the exact chosen names and types, their uniqueness where selection depends on it, and that corresponding guide prose and capture expectations agree. Review the retained public source evidence independently for each model/type pairing.
- `guide-airfield-example-location`: assert the chosen guide-visible airfield names and coordinates are paired consistently in the fixture, relevant browser expectations, and guide text. Review the retained public source for each real Austrian model airfield and its location; if reliable public evidence is unavailable, assert the fallback is described as fictional and the handoff explains the limitation. Do not infer geographical accuracy from the same fixture used by the test.
- `guide-example-browser-journeys`: run the actual ADMIN, PILOT, and VIEWER journeys and check that captured registers and details show the intended names, model types, and airfield location where relevant, and that create/edit, relationships, and export assertions still use the correct records. Exercise the existing later-page and asynchronous-selector scenarios; assert a not-yet-ready selector is not used and missing or ambiguous matching options fail rather than choosing an arbitrary record.
- `guide-example-preservation`: retain and run existing inventory, role mapping, privacy, output-failure, and lifecycle regressions. Confirm excluded account identities, passwords, tokens, and non-synthetic personal data still fail the privacy checks, and an isolated synthetic example with a verified public model or airfield name remains accepted.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`.
- From the repository root, run `make user-guide` with real Chrome and no prestarted services. Verify all three guides, references, role-correct screenshots, synthetic-only privacy, and ignored/untracked output; retain source-verification evidence in the run folder rather than generated output.
- For changed Markdown, inspect structure, run the repository Markdown formatter with exactly the changed Markdown paths before committing, and run `git diff --check`. No backend or API changes are in scope.

## One-time manual verification

The Implementor inspects the generated ADMIN, PILOT, and VIEWER guides and their changed screenshots from the isolated browser journey, checking that the visible names are meaningful, the model/type and airfield/location examples match their cited sources, and the same records remain recognizable across related views. Report any failed UI request and visible error rather than bypassing the UI or fabricating a capture. No human-only review is required.

## Acceptance criteria (the Evaluator judges)

1. Generated guide-visible pilot profiles use plausible fictional human names; model examples include real aircraft names matched to at least two supported model types, with independently verifiable sources. The named identity/type tests and real-browser checks pass.
2. Guide-visible airfield names and coordinates use verified Austrian model-airfield examples when reliable public sources are available; an unverifiable real location is not presented as fact, and any fictional fallback is identified and explained. The named location check and source review pass.
3. Names and related records remain consistent and uniquely selectable throughout the relevant guides, browser journeys, and exports. Later-page and selector readiness, missing-option, and ambiguity regressions pass.
4. The three-role guide package remains complete, role-correct, synthetic-only, privacy-safe, ignored, and atomically preserved on failure; existing lifecycle and app behavior are unchanged. The named preservation and standard checks pass.

## Optional: Specification changes

None.
