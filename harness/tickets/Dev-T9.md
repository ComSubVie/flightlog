# Dev-T9. Share development seed examples with the user guides

## Intent

Make the default `make run-dev` dataset recognizable from the generated user guides without sacrificing the guides' real create-and-edit walkthroughs. The owner confirmed that pilots, models, batteries, and airfields should share core examples; guide-only test records and changing flight histories may remain separate.

## Scope and contract

- Use the tracked default `backend/src/main/resources/dev/seed.json` as the master for the shared example values consumed by the guide-generation/browser journey. Synchronize by stable file-local keys rather than maintaining an independent second set of names or relying on database IDs or array order. The guide journey must consume those master values when creating its own records through the UI; do not seed its browser database with the development profile or substitute pre-created records for the documented actions.
- Include these guide examples in the default development seed. They are fictional profiles and synthetic records; product names are real examples and the Amstetten field is publicly sourced. Do not imply ownership of a model or affiliation with a real airfield. Preserve the existing source and fictional-field qualifications in all role guides.

  | Collection | Required shared examples and public fields |
  | --- | --- |
  | Pilots | `Mara Feldner` and `Eva Moser`; Mara is managed by the existing local PILOT account, and the guide's shared-model workflow also manages Eva. |
  | Models | `E-flite Apprentice STS 1.5m`, type `PLANE`, associated with Mara; `DJI Mini 4 Pro`, type `DRONE`, associated with both Mara and Eva. Both are `READY`. |
  | Batteries | `Guide Battery Feldner`, Mara's active 3-cell 1800 mAh 35C pack purchased `2026-02-01`; `Guide Shared Battery Feldner`, Eva's active 3-cell 2000 mAh 40C pack purchased `2026-01-02`. Both start with zero cycles; guide journeys may subsequently charge or retire their own copy. |
  | Airfields | `Flugfeld der FMG Amstetten`, latitude `48.10422`, longitude `14.82294`; `Fictional guide field near Graz (Austria)`, latitude `47.071`, longitude `15.441`. The latter is the guide's edited state; its initial create/picker point remains `47.07`, `15.44`. |

- Keep at least two valid seeded flights linked to the shared records, without overlaps for the same model, so the fresh dev profile remains useful. Flight timestamps, events, and histories need not match the guide's changing, UI-created histories. Retain the existing synthetic ADMIN and PILOT account behavior, file-local relationship keys, validation, password handling, and fresh in-memory startup. Preserve extra guide-only pilots, model examples, temporary records, paginated test fixtures, and separate guide-only create/edit states without requiring them all in the development seed.
- Maintain isolated guide and browser-check startup: only a bounded projection of shared non-credential fixture fields may be used for browser examples. Do not expose, forward, log, or embed seed passwords or tokens in guide output, frontend assets, screenshot evidence, or browser accounts; retain independently generated browser credentials and existing privacy guards. Fail explicitly with a useful sanitized error if a required master entry, field, or relationship is missing or ambiguous; do not silently substitute stale hard-coded examples.
- Preserve `make run-dev`'s fresh database, local account access, external `DEV_DATA_FILE` replacement/extension, explicit invalid-file failure, datasource and bootstrap isolation, and ordinary non-dev startup. The guide uses the tracked bundled example, not an operator's external seed. Keep the separate synthetic test fixture under `backend/src/test/resources/dev/seed.json` and its default-resource precedence tests independent; do not replace its assertions with main-resource-derived expectations.
- Update `README.md` and `backend/DEV-GUIDELINES.md` to identify the shared bundled examples and explain their guide relationship without changing the existing invocation, credentials, or external-file semantics. At authoring, both guides name a bundled ADMIN username that differs from the actual main seed; correct the documentation to the preserved seed account and verify login rather than changing the account to fit the stale text. Update role-guide sources only as necessary to remain truthful. Do not change product behavior, API contracts, permissions, dependencies, or generated `docs/user-guide/` output, which stays ignored and untracked.
- Intended order: complete this before [Dev-T6](./Dev-T6.md) and [Dev-T7](./Dev-T7.md), which extend the same guide journeys and capture inventory. Their UI creation requirements remain in force. Accepted [Dev-T4](./done/Dev-T4.md), [Dev-T5](./done/Dev-T5.md), and [Dev-T8](./done/Dev-T8.md) provide the development-profile, test-isolation, and guide privacy baselines.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T9.md`
- `harness/tickets/done/Dev-T9.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `README.md`
- `backend/DEV-GUIDELINES.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`

The seed and backend tests under `backend/src/` are built-in scope paths.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `shared-dev-seed-public-inventory`: extend the bundled-main-resource test in `backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java` to launch the actual `dev` profile using the main seed, authenticate with its documented local accounts, and assert test-owned expectations for the complete pilot, model, battery, airfield and flight inventories and each record's public fields, complete manager/model-pilot/flight-battery relationship sets, dates, timestamps, cycles, and coordinates. Assert all flight intervals are valid and do not overlap for the same model. Keep `testOwnedDefaultResourceIsolation` and the test-owned fixture independent of the main seed. Review and update any other tests that actually assert changed bundled fixture names, counts, or keys; the authoring search found `DevSeedProfileTest`'s bundled-main-resource check and separate test-owned `Sparrow Pack`/`Glider Pack` assertions, which must not be mechanically rewritten as main-seed expectations.
- `shared-guide-master-projection`: extend `frontend/tools/user-guide.node-test.mjs` with independent expected shared identities, model types, battery fields and coordinate pairs, checking that the guide consumer receives them from the tracked seed by key. Change a synthetic copy's shared value and reorder its arrays to prove the consumer follows the master without depending on array order; separately reject missing, duplicate, or malformed required entries with sanitized errors and prove a valid copy succeeds. Assert no account/password/token field enters the guide projection or generated text.
- `shared-guide-real-browser`: run the existing real-browser ADMIN, PILOT and VIEWER journeys and inspect their screenshots and generated prose against the seeded shared identities, model types and field coordinates. The guide still creates and edits its examples through its own UI, retains separate pre-edit/post-edit states, and keeps its guide-only records and histories isolated. Retain later-page, unique enabled human-readable selector, picker-to-persistence, privacy, role mapping, and atomic-output regressions.
- `dev-seed-preservation`: retain and run existing `DevSeedProfileTest` coverage for external-file selection, array-order independence, missing/invalid-file rejection, fresh restart, datasource/bootstrap isolation, strict import validation and atomicity. Run `DevCommandContractTest` for root-target forwarding and cleanup. Assert ordinary non-dev startup remains unseeded under the same baseline configuration.
- `shared-guide-privacy-and-output`: retain synthetic-account, forbidden credential/token, output-failure preservation, lifecycle and capture-inventory regressions. Verify that a synthetic shared example passes while a synthetic forbidden credential is rejected; generated files remain ignored and untracked.

Standard project checks:

- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`.
- From the repository root, run `make user-guide` with real Chrome and no prestarted services. Verify all three guides, inventory, links, screenshots, and privacy. Use fresh run-owned evidence directories.
- Review `README.md` and `backend/DEV-GUIDELINES.md` against the actual seed and invocation, including any affected account names or fixture counts. For changed Markdown, use the repository formatter on exactly those paths and run `git diff --check`. No API generation is required unless an API annotation is changed, which this ticket does not authorize.

## One-time manual verification

With ports free, start `make run-dev` and sign in through the UI using the documented local synthetic ADMIN account. Navigate to Pilots (`/pilots`), Models (`/models`), Batteries (`/batteries`), and Airfields (`/airfields`), open the shared record links, and inspect their related records. These views depend on authenticated list and detail requests; the seeded accounts and shared records are the prerequisites, so no additional UI creation is needed. Confirm the shared examples and relationships match the generated role guides; stop only the launched stack. Run `make user-guide` separately in its isolated environment and inspect the corresponding screenshots and the real pre-submit/create/edit actions. If the UI fails to reach a required state, record the failed method/path and visible error rather than bypassing it or using production data. No human-only review is required.

## Acceptance criteria (the Evaluator judges)

1. The default development seed exposes the shared examples and relationships in the table through authenticated public reads, with useful valid flights. `shared-dev-seed-public-inventory` and the manual walkthrough verify the complete specified fixture.
2. The guide consumes the bundled seed's shared values as its master while independently creating its own UI records; altered/reordered synthetic master input changes the consumer and invalid required input fails explicitly. `shared-guide-master-projection` and `shared-guide-real-browser` verify both shared and guide-only states.
3. Development startup, external replacement and isolation, ordinary startup, guide privacy, real-browser behavior and output preservation remain intact. Comparison baseline: the implementation-entry revision with the same profile and inputs, except the default shared example values and their guide source. The named preservation checks, walkthrough, and project checks pass.
4. Documentation and screenshots accurately distinguish the real field, fictional people and fictional field, reflect the shared values and remain free of credentials. `shared-guide-real-browser`, `shared-guide-privacy-and-output`, documentation review and Markdown checks pass.

## Optional: Specification changes

None.
