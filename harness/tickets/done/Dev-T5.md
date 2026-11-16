# Dev-T5. Isolate development-seed tests from operator data

## Intent

Make the backend development-profile regression suite deterministic when an operator edits the development seed. Five `DevSeedProfileTest` failures reproduce at original revision `19b295be4d457cc21d31d554a26e67cdb933abd2` because assertions and fixture mutations depend on identities or keys in editable development data. They block the full backend suite required by [Feature-T7](Feature-T7.md), including its criterion 5. The owner authorized a WIP checkpoint and this separate blocking repair. Evidence: [baseline comparison](../../archive/runs/Feature-T7-20261116-0752/evidence/devseed-baseline-comparison.md) and [handoff](../../archive/runs/Feature-T7-20261116-0752/handoff-1.md).

Source: authoring checkpoint `e1381c3d9312166d842315bfdd33624e2aeb1690`; inspected path-only references include `backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java`, `backend/src/main/java/com/flightlog/backend/dev/DevSeedRunner.java`, `DevSeedService.java`, `DevSeedValidator.java` and the importers in that package, and `backend/DEV-GUIDELINES.md`.

## Scope and contract

- Replace all `DevSeedProfileTest` dependencies on the editable main-resource dataset with a tracked, deterministic, wholly synthetic test-owned fixture at `backend/src/test/resources/dev/seed.json`. The test's direct reads and mutations must use that test-owned input. Do not copy, read, inspect, print, or derive expected data from `backend/src/main/resources/dev/seed.json`; leave it untouched. Standard Gradle resource processing is permitted.
- Preserve a real default-resource test: start the actual `dev` profile without an explicit selected-file property and exercise the real `ClassPathResource("dev/seed.json")` loading path. Ensure the test-owned resource wins on the test runtime classpath and assert the effective test resource; do not make every test select an external file or mock the importer. A test-owned competing resource must demonstrate that differing lower-priority operator-like data cannot change this test's imported results. This isolation applies only to tests, not to ordinary application runtime resource selection.
- Derive the external-file replacement, extension, reordered-array and invalid cases from the test-owned synthetic fixture. Preserve command-line and synthetic environment selection, re-reading changed external files without rebuild, paths with spaces, missing/unreadable failure without fallback, and the inactive-profile control. Keep the tests independent of real inherited datasource and bootstrap credentials.
- Retain every genuine assertion and scenario currently covered: actual authenticated ADMIN/PILOT logins and encoded passwords, exact public inventory and relationships, manager operation, statuses/types/dates/coordinates and flight timestamps, battery cycles, fresh restart and discarded mutation, forced ephemeral datasource despite environment and command-line overrides, bootstrap collision and inactive ordinary bootstrap, strict parsing and domain/relationship rejection, sanitized diagnostics and all-collection atomicity. Strengthen coverage where needed; do not remove, skip, weaken, or merely update expected values to match operator data.
- Restrict implementation to the test class, the test-owned resource and, only if directly needed for the fixture-maintenance guidance, a minimal update to `backend/DEV-GUIDELINES.md` explaining the test fixture's ownership and default-resource shadowing. Do not change production code, validation, configuration, build tooling, dependencies, API, product specifications, frontend behavior, unrelated tests or development data. No direct inspection or copying of the owner dataset is permitted for implementation, evaluation or evidence.
- The child blocks [Feature-T7](Feature-T7.md) until its accepted repair is merged back into the parent branch; it does not change the parent's ticket or status. [Feature-T8](../Feature-T8.md) also touches dev-import behavior and follows Feature-T7; retain this isolation when that later work reaches the importer. No dependency on Feature-T8.

### Test-owned fixture contract

All values below are deliberately synthetic, not operator credentials. Each named collection is complete. Expectations must be authored independently of the importer, and generated database IDs must be resolved from public records rather than hard-coded.

| Collection | Complete records and fields |
| --- | --- |
| Users | `admin`: username `fixture-admin`, password `FixtureAdmin2026!`, role `ADMIN`; `manager`: username `fixture-pilot`, password `FixturePilot2026!`, role `PILOT`. |
| Pilots | `pilot-one`: `Avery Example`, description `Synthetic development pilot`, registration `DEV-001`, managers `{manager}`; `pilot-two`: `Blake Example`, null description and registration, managers `{}`. |
| Models | `model-one`: `Sparrow Demo`, build date `2024-04-12`, status `READY`, type `PLANE`, pilots `{pilot-one}`; `model-two`: `Glider Demo`, null build date, status `BUILDING`, type `OTHER`, pilots `{pilot-two}`. |
| Batteries | `battery-one`: `Sparrow Pack`, pilot `pilot-one`, cells 4, capacity 3000, C rating 50, cycles 4, purchase date `2025-03-16`, `ACTIVE`; `battery-two`: `Glider Pack`, pilot `pilot-two`, cells 3, capacity 2200, C rating 30, cycles 1, purchase date `2025-03-17`, `ACTIVE`. |
| Airfields | `field-one`: `North Meadow Demo`, latitude 41.25, longitude -72.5; `field-two`: `South Ridge Demo`, latitude 40.75, longitude -71.9. |
| Flights | `flight-one`: pilot `pilot-one`, field `field-one`, model `model-one`, batteries `{battery-one}`, takeoff `2025-06-01T14:30:00Z`, duration 720 seconds, event `Synthetic first flight`; `flight-two`: pilot `pilot-two`, field `field-two`, model `model-two`, batteries `{battery-two}`, takeoff `2025-06-02T15:15:00Z`, duration 540 seconds, event `Synthetic second flight`. |

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths; these do not authorize Implementor lifecycle edits:

- `harness/plan.md`
- `harness/tickets/Dev-T5.md`
- `harness/tickets/done/Dev-T5.md`

Additional implementation paths:

- `backend/DEV-GUIDELINES.md` (only the minimal directly needed fixture-maintenance guidance).

`backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java` and `backend/src/test/resources/dev/seed.json` are covered by the built-in `backend/src/` prefix. Run-specific evidence belongs in the run folder, not the implementation commit.

## Mechanical checks (the Evaluator re-runs)

Durable automated scenarios in `DevSeedProfileTest` through real application contexts and public HTTP where applicable:

- `test-owned-default-resource-isolation`: with no selected-file property, assert the effective `dev/seed.json` is the test-owned resource, start `dev`, authenticate both synthetic accounts, and assert the complete fixture inventory and public fields/relationship sets in the table, including timestamps and cycles. Verify password encoding and a permitted manager update; an unmanaged pilot remains unavailable for that manager's update. In a separate controlled test runtime or classloader, add a different synthetic lower-priority resource at the same classpath name and show the same default import and assertions still result. Restore any classloader/environment state afterward. Never open the operator resource to establish precedence.
- `test-owned-external-selection`: use a temporary space-containing path derived solely from the test fixture, replace and extend linked records, reorder all six arrays and verify exact expected public sets, relationships, fields and timestamps, including absence of removed records. Edit the same external file and restart using the synthetic environment selection; assert the edited values were re-read. Exercise command-line selection too. An explicit missing or unreadable selection must fail without falling back; a valid selected file succeeds.
- `test-owned-fresh-and-isolated`: two successive dev starts from the same test-owned fixture discard an API mutation and restore exact inventory without duplicates. Synthetic inherited datasource URL and schema initialization overrides via both environment and command line cannot redirect writes to persistent test-owned files; confirm the actual datasource is ephemeral. In the inactive-profile control a missing selection is ignored and ordinary synthetic bootstrap admin works. In dev, use synthetic inherited bootstrap credentials both with a distinct username and with a fixture-admin name collision; assert the complete fixture user inventory, both valid fixture logins, and rejection of the inherited password.
- `test-owned-strict-and-atomic`: retain the individual startup failures for malformed JSON, unknown field, duplicate key, dangling reference, invalid enum/numeric/date/password, invalid manager role, flight/model mismatch, retired battery and wrong-pilot battery; require useful collection/field diagnostics where applicable and no synthetic password or payload leakage. A later invalid record leaves users, pilots, models, batteries, airfields and flights unchanged. A valid test-owned fixture still imports successfully. Retain all other existing assertions in these cases.
- `test-owned-resource-guard`: assert the actual effective test resource is the tracked synthetic fixture and that test fixture inputs and assertions do not directly read the main-resource seed; test selected-file success and invalid explicit-file failure separately from the no-selection default path. This guards against silently bypassing default loading or replacing strict failure with fallback.

Standard project checks:

- From `backend/`, run `./gradlew test --tests com.flightlog.backend.DevSeedProfileTest`, `./gradlew test`, and `./gradlew checkstyleMain`. The full suite includes `DevCommandContractTest` and default-profile API tests; do not adjust their inventories for dev data.
- Audit the exact changed-path list to confirm only the permitted test class, test resource and optional guideline changed, with no main-resource seed, production, parent-ticket or parent-run changes. No inspection of the owner seed is needed.
- If the guideline changes, check its test-fixture statement against the effective runtime and run `git diff --check`. Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` exists and run `make -o install format-markdown FILES="backend/DEV-GUIDELINES.md"` for that implementation Markdown path; format only the actual Markdown paths in any closeout commit.
- No frontend, OpenAPI generation, or browser checks apply because their behavior and contracts do not change.

## One-time manual verification

None; the relevant startup, isolation and failure behavior is exercised by durable automated tests.

## Acceptance criteria (the Evaluator judges)

1. The five demonstrated baseline failures are repaired by independent synthetic data, with a genuine no-selection default-resource load and protection against a different lower-priority synthetic resource; ordinary runtime seed selection is not altered. Verified by `test-owned-default-resource-isolation` and `test-owned-resource-guard`.
2. The complete fixture fields, relationships, login/manager behavior and encoded credentials are tested independently of operator data. External replacement, extension, array-order independence, re-read, selection and no-fallback failure remain exercised. Verified by `test-owned-default-resource-isolation` and `test-owned-external-selection`.
3. Fresh database, discarded mutation, datasource override safety, dev bootstrap isolation including name collision, and normal inactive-profile bootstrap are preserved. Verified by `test-owned-fresh-and-isolated`.
4. Strict validation, sanitized errors and atomic rejection retain all existing positive and negative checks without weakening production validation. Verified by `test-owned-strict-and-atomic` and `test-owned-external-selection`.
5. Only the declared test surfaces and optional minimal guideline change; the owner seed and all production/frontend/product/API behavior remain untouched. Applicable focused and full backend tests, Checkstyle, path audit and conditional Markdown checks pass. The comparison baseline is the implementation-entry revision with identical non-test runtime configuration and inputs; only test fixture ownership and isolation vary.

## Specification changes

None.
