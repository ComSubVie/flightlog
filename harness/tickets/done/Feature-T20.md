# Feature-T20. Add airfield metadata and manual MADB links

## Intent

Let administrators enrich an airfield with optional height, multiple flying types, a website, and a manually entered MA-DB reference. These fields are independently useful without importing or synchronizing another site's data.

## Scope and contract

- Extend `POST /api/airfields`, `GET /api/airfields`, `GET /api/airfields/{id}`, and `PUT /api/airfields/{id}`, persistence, the airfield register, detail, and create/edit forms. Existing ADMIN-only mutation and authenticated read permissions remain unchanged. Existing airfield names, coordinates, stable keys, flights, and access remain unchanged.
- Add optional numeric `elevationMeters` in metres above sea level, optional `types` with the independently selectable values `CONVENTIONAL`, `SLOPE_SOARING`, `WATER_FLYING`, `HELIPAD`, `INDOOR`, and `OTHER`, one optional `websiteUrl`, and an optional manually entered `madbId`.
  - Accept finite elevations from -100,000 through 100,000 metres, including negative values. Empty types represent no known type; duplicate choices are not stored.
  - Trim surrounding whitespace from optional strings; a blank string means clear. Validate website links as absolute HTTP(S) URLs without embedded credentials, limited to 2048 characters, and prevent unsafe link schemes.
  - Replace the previous arbitrary-string MADB behavior with exactly these nonblank input forms (the existing 200-character maximum still applies): an ASCII-decimal MA-DB ID such as `4238`; an MA-DB name consisting of a country code plus decimal ID such as `AT4238` or `DE4238`; or the canonical absolute HTTPS URL `https://ma-db.com/airfield/` followed immediately by one or more ASCII decimal digits. Do not restrict the name form to the example country `AT`. Trim before validation and retain the accepted trimmed form in `madbId` and backup data; do not rewrite stored values to the numeric ID. Reject other strings, including exact `.` and `..`, malformed URLs, different hosts/schemes/paths, and non-decimal suffixes.
  - Derive the link target from the decimal ID in any accepted form, not from the raw submitted string: `4238`, `AT4238`, and `https://ma-db.com/airfield/4238` each link to `https://ma-db.com/airfield/4238`. Use only the validated ID as the one path segment. Construct the link locally; do not fetch, import, scrape, or copy data from MA-DB, verify whether an ID exists there, or infer any MA-DB server behavior.
- **Product-owner decision — 2026-11-23:** The owner wrote: “Why should somebody enter "." or ".."? Valid entrys should be either the URL of the MA-DB airfield (https://ma-db.com/airfield/4283) or the MA-DB Name (AT4238) or just the MA-DB ID (4238).” Asked whether the URL suffix `4283` was a typo and whether `AT4238` and `4238` should both link to `/airfield/4238`; the owner clarified: “Yes that is a typo”. Accordingly, the URL example's suffix is `4238`, and both the name and bare-ID forms resolve to `/airfield/4238`.
- An omitted new field on an existing full update preserves that field for pre-existing clients; explicit null clears an optional scalar and an empty or null type set clears types. Creation without new fields and upgraded existing rows have no metadata. All four response properties are present; the scalars are nullable and `types` is a non-null array. Request properties are optional and nullable; retain existing required name and coordinate validation. Unchanged optional data must not be silently erased.
- Extend the ADMIN-only version-1 JSON backup export, Merge, and Replace to round-trip all new metadata and preserve existing stable identities. Explicit nonblank `madbId` values in a version-1 import obey the same accepted forms and normalization as CRUD; invalid values are rejected during validation without partial writes. For older version-1 or legacy inputs lacking these fields, Merge preserves metadata on matched records and creates unmatched records without it; Replace creates records without omitted metadata. Explicit scalar nulls clear those values; null or empty `types` clears all types. Keep legacy six-array dev seed startup valid and its existing behavior unchanged. Validate input and preview/commit state consistently, rejecting invalid data atomically.
- The exported `BackupDocument` airfield record always serializes `key`, `name`, `latitude`, `longitude`, `elevationMeters`, `types`, `websiteUrl`, and `madbId`. Its export schema marks all eight properties required, with nullable scalar metadata and a required non-null `types` array. Keep import compatibility for older version-1 and legacy inputs that omit metadata; exported-response requiredness must not make those omitted inputs invalid.
- Document the constrained MADB field in generated schemas: the request property is optional and nullable, has the existing 200-character maximum, and its pattern/description represents the three forms after surrounding-whitespace trim and blank-as-clear semantics. `AirfieldResponse.madbId` and the exported `AirfieldRecord.madbId` are required nullable response properties with the same maximum and a pattern for the trimmed nonblank forms. Do not assign URI format to `madbId`, since two accepted forms are not URLs.
- Accessible `/airfields` and `/airfields/:id` forms retain drafts on failure. For airfield edits, Save is disabled while the draft matches the loaded record and becomes enabled when an allowed edit changes the application draft; after a successful authoritative refresh it returns to disabled. Save refreshes the authoritative record and returns focus to the edit trigger; cancel discards the draft, makes no mutation request, and restores focus. Preserve list pagination, map behavior, and unrelated workflows. The website and MA-DB links are usable but do not disclose credentials to those sites.
- Update all affected occurrences in `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, and the backup/seed guidance in `backend/DEV-GUIDELINES.md` without leaving conflicting statements. Update backend annotations, regenerate and review ignored `contracts/openapi.yaml`, and regenerate and review tracked frontend API declarations.
- Exclusions: pilot ownership, privacy, sharing, and Aeroclub synchronization are separate follow-ups. No external MA-DB access or data synchronization is part of this ticket.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T20.md`
- `harness/tickets/done/Feature-T20.md`

Additional Orchestrator-closeout-only paths:

- `harness/tickets/Feature-T21.md` — relative-link-only repair.
- `harness/tickets/Feature-T23.md` — relative-link-only repair.

Additional implementation paths:

- `docs/SPEC.md`
- `backend/SPEC.md`
- `frontend/SPEC.md`
- `backend/DEV-GUIDELINES.md`
- `frontend/tools/browser-check.mjs`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `FlightLogApiIntegrationTest#airfieldMetadataIsPersistedPreservedClearedAndSharedWithAuthenticatedReaders` exercises ADMIN create/update and authenticated ADMIN/PILOT/VIEWER list/get. Submit each of the three accepted MADB forms through both create and update, including names with more than one country code, retaining the trimmed submitted form in `madbId`, and verify canonical link resolution. Cover multiple type choices and assert duplicates appear only once in the response and persistence; also cover negative elevation, explicit clearing, omitted-field preservation, rejected arbitrary text/dot-segment values/malformed or non-MA-DB URLs and types, existing name/coordinate boundaries, unauthorized mutation, and no writes on rejection. Upgrade an existing record and verify identity, coordinates, and flight links remain unchanged.
- `FlightLogApiIntegrationTest#airfieldMetadataOpenApiSchemasMatchPublicRequestAndResponse` checks the complete CRUD request and response property sets, requiredness, nullable semantics, MADB accepted-form patterns, 200-character limits, and descriptions of trim and blank-as-clear behavior, plus enum values, uniqueness, formats, and bounds. Assert that `AirfieldRequest` metadata remains optional/nullable and required name/coordinate behavior is unchanged; assert all eight `AirfieldResponse` properties, its required and nullable sets, MADB patterns/limits, no URI format for either `madbId` schema, and a non-null `types` array. Verify the request pattern accepts blank and surrounding-whitespace forms consistently with runtime validation.
- Add `BackupExportApiTest#backupOpenApiRequiresAllExportedAirfieldMetadata` (or an equivalently named durable scenario) asserting the public backup response's `AirfieldRecord` has exactly the eight exported properties, all eight required, nullable scalar metadata, and a required non-null `types` array. Also assert the response `madbId` pattern, 200-character maximum, and non-URI format. Separately retain public-import regressions proving older version-1 and legacy input with omitted metadata remains accepted.
- Extend `BackupMergeApiTest#airfieldMetadataBackupMergeReplaceAndValidationUsePublicEndpoints` to verify public preview/import/export behavior for all accepted MADB forms across Merge and Replace and exact retained `madbId` values; assert exact populated type membership and non-null MADB ID in exported records, not only type count. After populated and cleared Merge and Replace cases, assert complete serialized metadata (including explicit null scalar fields and populated or empty `types`); explicitly test both `types: null` and `types: []` as clears. Retain stable-key, old-input omission, matched Merge preservation, unmatched defaults, Replace defaults, and stale-preview assertions. Invalid arbitrary/dot-segment MADB values in preview are rejected without writes, and an invalid value substituted after a valid preview is rejected atomically at commit; older snapshots omitting the field preserve the documented behavior.
- Extend `airfieldCoordinates.test.ts` to assert the create/edit controls accept and submit each supported representation and the list/detail links for `4238`, `AT4238`, and the canonical URL all resolve to `https://ma-db.com/airfield/4238`. Include no-link/invalid-input behavior, safe external-link attributes, multiple type selection, draft retention, save refresh, and navigation while requests are pending so stale completions cannot replace the current visit. Assert no request is made to MA-DB when viewing or entering a reference.
- Add a durable UI regression that observes the rendered Save control disabled for an unchanged airfield draft and enabled after a valid edit, before cancel. Then retain assertions that cancel sends no mutation request, leaves saved values unchanged, and restores actual keyboard focus. The configured browser journey must use browser keyboard input for cancel; component-dispatched events or a static screenshot do not replace that check.
- Extend `browser-check.mjs#runManualDevAirfieldMetadataCheck` (or its renamed equivalent) to observe actual browser request starts and resolved anchor URLs while entering/viewing valid references. It must assert zero requests to `ma-db.com`, the canonical numeric-ID href, the dirty Save state before keyboard cancel, no mutation during cancel, and focus restoration; do not navigate to MA-DB.
- Keep regression coverage for all pre-existing UI requirements: paginated register and map behavior, accessible form controls and links, authoritative detail refresh, error draft retention, and stale detail/edit/create completions.
- Extend `DevSeedProfileTest#testOwnedExternalSelection` to assert that the selected six-array fixture still starts with its airfield lacking metadata defaulted to null scalar values and `types: []`; `DevSeedProfileTest#bundledMainSeedStartsAndPersistsItsTwoFlightsAndModels` continues to cover bundled startup. `BackupMergeApiTest#legacySixArrayMergePreservesMatchedAirfieldMetadataAndDefaultsNewRows` and `BackupMergeApiTest#legacyReplaceValidatesOriginalSixArrayCredentialsAndRelationships` preserve legacy backup behavior, including metadata preservation/defaults.
- Manual specification consistency review (automated semantic comparison is not appropriate for prose): read all affected MADB and backup/seed passages in `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, and `backend/DEV-GUIDELINES.md`; verify that accepted forms, schema directionality, omitted/null/empty semantics, safe link construction, and the no-fetch constraint agree with this ticket and do not contradict other occurrences.

Standard project checks:

- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- From `backend/`, run `./gradlew generateOpenApi` and review ignored `contracts/openapi.yaml`, including CRUD and backup-export schemas. From `frontend/`, run `npm run api:types` and review the tracked declaration diff, then run `npm run typecheck`, `npm test`, and `npm run build`.
- Run the configured browser checks, including the no-MA-DB-request assertion and the visible dirty-draft-before-keyboard-cancel check.
- Format exactly the changed Markdown paths and run `git diff --check`.

## One-time manual verification

Using `make run-dev`, sign in as the bundled ADMIN and navigate to `/airfields`; the normal bundled seed must supply the required authenticated read state, while the new record is created through the UI. Click **Add airfield** and fill `#airfield-name` with `Feature-T20 Manual Field`, `#airfield-latitude` with `45.25`, `#airfield-longitude` with `-122.6`, `#airfield-elevation` with `-7.5`, select `CONVENTIONAL` and `WATER_FLYING`, set `#airfield-website` to `https://fictional.example/field`, and set `#airfield-madb` to `AT4238`. Submit with **Save airfield**. The register performs its authenticated paginated airfield-list request. Open the new row's detail; its authenticated `GET /api/airfields/{id}`, paginated pilot/model/airfield reference reads, airfield-filtered flight read, comments, and audit reads must all complete using the bundled seed and the newly created airfield; no pre-existing flight, comment, or audit entry for the new record is required. Verify the refreshed record retains `AT4238` and its visible link resolves to `https://ma-db.com/airfield/4238`; do not follow the external link. Verify no request is sent to MA-DB. Choose **Edit details**, change `#edit-airfield-elevation` to `654.25`, confirm **Save changes** becomes enabled, then use browser Tab input until **Cancel** receives focus and press Enter to activate it. Verify the stored elevation remains `-7.5`, no mutation request occurred, the draft was discarded, and focus returned to **Edit details**. If a UI prerequisite fails, report the failing request rather than bypassing the UI.

## Acceptance criteria

1. ADMIN can maintain and clear the optional metadata; authenticated readers see it. MADB input accepts only the three specified forms, preserves the trimmed accepted form as metadata, and links each form to the same numeric-ID path without accessing MA-DB. `airfieldMetadataIsPersistedPreservedClearedAndSharedWithAuthenticatedReaders`, `airfieldMetadataOpenApiSchemasMatchPublicRequestAndResponse`, and the MADB link assertions in `airfieldCoordinates.test.ts` verify this behavior.
2. Existing data, pre-existing clients, and legacy seed startup are preserved as specified. API and backup Merge/Replace retain the specified omission, clear, validation, atomicity, and stable-identity semantics; public exports round-trip complete metadata. `airfieldMetadataIsPersistedPreservedClearedAndSharedWithAuthenticatedReaders`, `airfieldMetadataBackupMergeReplaceAndValidationUsePublicEndpoints`, and `backupOpenApiRequiresAllExportedAirfieldMetadata` verify this behavior.
3. Forms and links are accessible and safe. Airfield edits expose a rendered dirty-draft Save state before cancellation; save refreshes authoritative data and restores focus, while cancel makes no mutation request, discards the draft, and restores focus. `airfieldCoordinates.test.ts`, the configured browser check, and the one-time manual verification cover these outcomes.
4. The CRUD and backup-export OpenAPI contracts, tracked frontend API declarations, and all four affected specifications/guidelines describe the same behavior with no contradictions. All applicable standard checks pass.
5. Behavior outside the declared scope, including authorization, list pagination, map behavior, legacy seed behavior, and unrelated workflows, remains unchanged.

## Optional: Specification changes

The Implementor may update only the named `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, and `backend/DEV-GUIDELINES.md` paths under the declared allowances. Review all affected occurrences in each file for consistent MADB accepted forms, link construction, backup omission/clear behavior, and the no-external-fetch constraint. No other specification changes are in scope.
