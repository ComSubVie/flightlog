# Dev-T4. Add a file-seeded fresh development profile

## Intent

Provide a convenient local development startup that opens FlightLog with useful synthetic pilots, models, batteries, airfields, and flights instead of an empty register. Developers must be able to replace or extend the starting dataset by editing a file, without changing Java code or rebuilding the frontend. The owner confirmed that this profile must start fresh on every launch; preserving edits between launches is not required.

Source: owner request, 2026-11-15: add a profile such as `make run:dev` that imports replaceable starting data at startup; follow-up decision: "fresh".

## Scope and contract

- Add an opt-in Spring `dev` profile and root `make run-dev` target that starts the backend with that profile and the existing Vite frontend. Document the hyphenated Make target rather than requiring a colon-named target. Show the command in `make help`. Keep the existing `make run`, ordinary backend startup, and Compose behavior unchanged.
- Each new dev backend process uses a fresh, isolated H2 in-memory database. Import the selected dataset once at startup, before reporting successful application readiness; restart discards changes made in the prior process. Do not clear, migrate, or seed a file-backed or remote database. Prevent inherited datasource/configuration overrides from redirecting this profile to persistent storage: force an isolated in-memory datasource or reject unsafe configuration before any schema/seed writes. An ordinary application profile's datasource behavior is not changed.
- Supply a tracked, synthetic JSON example at `backend/src/main/resources/dev/seed.json`, loaded by default. Support `make run-dev DEV_DATA_FILE="/absolute/path/to/seed.json"` to select an external JSON file, including paths containing spaces. Read that file on every launch, without a backend rebuild. An explicit missing/unreadable file must fail rather than fall back to the bundled example. The root command must forward the selection correctly despite its backend working directory. Direct backend activation of `dev` and its file-selection property must also be documented.
- Define and document the JSON structure and supported fields, required values, enums, dates/timestamps, and references. Use stable file-local keys to relate records; do not make authors discover generated database IDs or depend on array order. Appending a valid linked record set or replacing the file must change the imported dataset without modifying source code. A single JSON file is sufficient; other formats, file watching, incremental reload, and merge/upsert into an existing database are out of scope.
- Cover users needed for a usable local login as well as the five requested domain collections. The bundled fixture includes clearly synthetic ADMIN and PILOT login accounts, a pilot-manager assignment, and at least two records in each of pilots, models, batteries, airfields, and flights. Document local-only example credentials; store account passwords through the normal password encoder and existing password constraints. Dev fixture accounts must not depend on private root `.env` bootstrap credentials or mix those credentials into the fixture; keep ordinary bootstrap-admin behavior unchanged outside `dev`. Do not log passwords or JWTs.
- Preserve existing domain rules while importing: pilot profiles remain independent of login accounts; managers reference PILOT users; each model has at least one associated existing pilot and a valid type/status; flights reference an associated actual pilot, an airfield, and only active batteries belonging to that pilot when batteries are supplied; airfield coordinates and other values satisfy existing validation. Recording flights does not increment battery cycles. Keep business logic and transactional orchestration in services, with startup/configuration code delegating to them; do not weaken HTTP authorization or validation to enable import.
- Detect malformed JSON, unknown fields, duplicate keys within a collection, unresolved references, invalid account/domain values, and invalid cross-record relationships. Fail startup with an actionable diagnostic naming the collection/record key/field when available, without exposing passwords or private payload contents. Apply the imported dataset atomically: a rejected later record must not leave earlier imported users/domain records behind. Do not report a partially imported or silently defaulted dataset as success.
- Update `README.md` and `backend/DEV-GUIDELINES.md` minimally with invocation, fresh-on-restart behavior, fixture location/schema, replacement and extension examples, local-only credentials, failure diagnostics, and datasource safety. No frontend UI, public API, authorization-policy, product-SPEC, generated-contract, or general launcher refactor is requested. Model images, charges, maintenance, comments, and imported audit history are not additional required fixture collections.
- Use only the existing Java/Spring/Jackson/JPA/H2 toolchain and repository build/test tools; add no import framework, dependency, production-data export, or migration tool. New reusable tests belong under `backend/src/test/`; per-run evidence belongs in the run folder.
- Prerequisites: none beyond the documented local backend/frontend toolchains and available application ports. This ticket follows the current shared-model and optional-battery behavior accepted in Feature-T3 through Feature-T5; it does not change those contracts.

### Lesson provenance

None. This ticket comes from the owner's development-profile request, not a lesson proposal.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths; these do not authorize Implementor lifecycle edits:

- `harness/plan.md`
- `harness/tickets/Dev-T4.md`
- `harness/tickets/done/Dev-T4.md`

Additional implementation paths:

- `README.md`
- `backend/DEV-GUIDELINES.md`

`Makefile` and implementation/test/profile/fixture files under `backend/src/` are already built-in gate paths. No other allowance or gate change is required.

## Mechanical checks (the Evaluator re-runs)

Use the existing backend testing conventions. Test startup through an application context/process and verify imported behavior through authenticated public HTTP endpoints; do not test only a private parser or assert that records were passed to a mocked repository. The following are named durable scenarios, not prescribed Java method names:

- `dev-default-fixture`: start with `dev`, authenticate with the documented synthetic ADMIN and PILOT accounts, and read all five paginated domain collections. Assert the fixture's exact named records, manager/model/pilot relationships, flight fields and battery associations, valid coordinates/types/statuses, encoded-not-plaintext password storage, and unchanged battery cycles after flight import. Identify each collection's expected records independently of the importer. Show that the seeded PILOT can perform an existing permitted operation on its managed pilot through the API, without relaxing role checks.
- `dev-external-file-replacement-and-extension`: start with an independent temporary JSON file at a path containing spaces, then with an edited copy containing an additional linked pilot/model/battery/airfield/flight set. Assert exact public records/references from each input, absence of default-only example records, and successful file-local references even when relevant arrays are reordered. No source edits or rebuild may be needed between launches.
- `dev-fresh-restart`: start from the same fixture in two successive independent dev application instances. Create or edit a domain record through the first instance's API; after stopping it and starting the second, assert the mutation is absent and the fixture is restored exactly, without duplicate records.
- `dev-profile-and-datasource-isolation`: prove import is inactive without `dev`, including when the file-selection property points at a missing file. In `dev`, inject synthetic conflicting datasource URL and schema-initialization settings through environment and command-line/property override channels; verify they cannot cause schema/import writes to a file-backed or remote datasource. Assert the documented safe outcome, either an isolated in-memory runtime or explicit rejection before writes. Also test a representative allowed in-memory launch. Use only disposable test-owned locations/configuration, never a real persistent database. Verify ordinary bootstrap-admin setup still works outside `dev` and private/inherited bootstrap values are not used as dev fixture credentials.
- `dev-import-errors-and-atomicity`: cover missing/unreadable explicit file, malformed JSON, unknown field, duplicate file-local key, dangling reference, invalid enum/numeric/date/password values, invalid manager role, flight/model pilot mismatch, and retired or wrong-pilot battery references. Each case must fail with a non-success startup outcome and sanitized useful diagnostics; no default fallback is allowed. A fixture with valid early records and an invalid later record must leave no imported dataset committed. Verify a representative valid fixture remains accepted.
- `dev-command-contract`: provide a durable regression under `backend/src/test/` for the supported root target's backend profile activation and file-selection forwarding (including a space-containing absolute path), frontend launch, error propagation, and cleanup of only the processes that target owns. Reuse repository tools and bounded synthetic child processes where needed; do not require new frontend test tooling. Runtime startup failure must not leave an orphan frontend or report command success.
- `dev-normal-startup-preservation`: retain the default-profile fixtures and count assertions in existing tests. In particular, re-run `FlightLogApiIntegrationTest`, `ModelPilotSharingApiTest`, `ModelTypeAndImageApiTest`, `ModelPilotAssociationMigrationApiTest`, `PasswordByteLimitApiTest`, and `OpenApiResponseRequirednessTest`; they configure bootstrap admins or assume their own record inventory and must not receive the dev example data. Do not rewrite their expected counts to accommodate unconditional seeding.

Standard project checks:

- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build` to confirm the unchanged frontend still works with the combined local startup.
- No OpenAPI generation or frontend API-type change is required because the public API/annotations must not change.
- Verify each required deliverable against the declared scope paths. Review the guide examples against the actual fixture and target; no private `.env` contents are needed for validation.
- Before committing Markdown, confirm the local Prettier executable exists, run `make -o install format-markdown FILES="README.md backend/DEV-GUIDELINES.md"` for those implementation documentation files, and run `git diff --check`. At closeout, format only the exact additional Markdown files included in that commit.

## One-time manual verification

The Implementor can perform these checks; none is human-only:

1. With the documented ports free, run `make run-dev` from the repository root. Wait for successful backend readiness and the frontend URL. Sign in through the existing UI with the documented synthetic administrator, then inspect the pilots, models, batteries, airfields, and flights registers via their existing navigation. Each must show the expected named fixture records, not an empty or error state. Record any failed request and its response; do not bypass a failing UI step with a direct API write.
2. Stop only the launched stack. Copy the example to an external path containing spaces, change a visible synthetic name and add a valid linked record set using the documented schema, then run `make run-dev DEV_DATA_FILE="/absolute/path with spaces/seed.json"`. Sign in and verify the replacement name and added records. Make a UI edit, restart with the same file, and verify that edit is discarded and the file's values are restored.
3. Stop the stack and select a missing file. Verify the command reports failure with an actionable diagnostic and leaves no owned frontend/backend process running. Retain the exact commands and observed results in run evidence. Screenshots are optional; no preview script is required.

## Acceptance criteria (the Evaluator judges)

1. `make run-dev` launches the existing application with a clearly opt-in `dev` backend and a usable, linked synthetic dataset for all five requested collections, with working local ADMIN/PILOT logins. Verified by `dev-default-fixture`, `dev-command-contract`, and the one-time walkthrough.
2. The documented JSON example can be replaced and extended through `DEV_DATA_FILE` without source changes, hard-coded database IDs, array-order dependencies, or a rebuild. The actual chosen file is re-read on startup, including space-containing paths. Verified by `dev-external-file-replacement-and-extension` and `dev-command-contract`.
3. Every new dev process starts with fresh isolated in-memory data; prior edits disappear. Unsafe datasource overrides cannot write to persistent storage. Verified by `dev-fresh-restart` and `dev-profile-and-datasource-isolation`.
4. Invalid/unavailable data fails explicitly and atomically with sanitized diagnostics, without importing a partial dataset or substituting defaults. Verified by `dev-import-errors-and-atomicity`.
5. Normal startup/Compose behavior, bootstrap-admin behavior outside `dev`, HTTP authorization/validation, existing domain invariants, and default-profile test inventories are preserved. Baseline: this ticket's implementation-entry revision, with identical non-dev configuration and inputs; only activation of `dev` enables seeding. Verified by `dev-profile-and-datasource-isolation`, `dev-normal-startup-preservation`, the existing full backend suite, and focused review of the unchanged normal targets/Compose definitions.
6. Startup failure propagates through the root command, owned processes are cleaned up, documentation matches the resulting invocation and JSON schema, and all applicable project checks pass. Verified by `dev-command-contract`, the walkthrough, documentation review, and the listed standard checks.

## Optional: Specification changes

None. This is opt-in development infrastructure; preserve the shared, backend, and frontend product contracts. Put usage and fixture-format guidance in `README.md` and `backend/DEV-GUIDELINES.md`, not the product specifications.
