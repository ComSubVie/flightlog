# Feature-T40. Record optional model metadata

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDirectoryRecordMapper.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocument.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportCoreValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportCounts.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportResourceApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupModelMetadataValidator.java",
    "backend/src/main/java/com/flightlog/backend/dev/DevSeedData.java",
    "backend/src/main/java/com/flightlog/backend/dev/DevSeedModelBatteryImporter.java",
    "backend/src/main/java/com/flightlog/backend/dev/DevSeedValidator.java",
    "backend/src/main/java/com/flightlog/backend/model/AircraftModel.java",
    "backend/src/main/java/com/flightlog/backend/model/ModelMetadata.java",
    "backend/src/main/java/com/flightlog/backend/model/ModelRequest.java",
    "backend/src/main/java/com/flightlog/backend/model/ModelResponse.java",
    "backend/src/main/java/com/flightlog/backend/model/ModelService.java",
    "backend/src/main/java/com/flightlog/backend/model/ModelUpdateRequest.java",
    "backend/src/main/resources/db/migration/V8__add_model_metadata.sql",
    "backend/src/main/resources/dev/seed.json",
    "backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/ModelMetadataApiTest.java",
    "docs/SPEC.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/modelPilotSharing.test.ts",
    "frontend/src/features/resources/modelTypeAndImage.test.ts"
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

FlightLog models need optional physical and descriptive metadata before a later workflow can import RC model details from web product pages. Models currently store a name, build date, type, status, image, pilot associations, and an optional battery compatibility guide. Add six optional, nullable fields for wingspan, length, empty weight, manufacturer or designer, source product URL, and notes. Keep all existing model fields, associations, images, status changes, authorization, and behavior unchanged.

## Scope and contract

- Add these six optional, nullable metadata properties to models:
  - `wingspanMm`: optional positive whole millimetres, from 1 through 2,147,483,647 inclusive. Reject zero, negative, fractional, non-numeric, and out-of-range values with the standard API error shape.
  - `lengthMm`: optional positive whole millimetres with the same bounds and rejection rules as `wingspanMm`.
  - `weightGrams`: optional positive decimal grams representing the empty weight of the model. Empty weight excludes the battery and uses an empty fuel tank for IC engines. The value must be strictly greater than zero; reject zero, negative, and non-numeric values. There is no maximum or fixed scale limit. Accept and preserve exact decimals, including small or high-scale values such as `0.0000001`, through persistence and later reads without rounding.
  - `manufacturer`: optional trimmed text for the manufacturer or the 3D-print designer/creator when there is no separate manufacturer. Trim surrounding whitespace. Blank or whitespace-only text becomes null. Reject nonblank values over 120 characters after trimming.
  - `sourceUrl`: optional source product page URL, such as a Cults3D page. Use the existing airfield website URL policy: trim surrounding whitespace, treat blank as null, allow at most 2048 characters after trimming, and require an absolute HTTP(S) URL with a non-null domain-name host and no embedded credentials. Domain names only are allowed: reject IPv4 literals, IPv6 literals, bracketed hosts, and all-digit hosts. Preserve the trimmed URL text without case or slash rewriting. Serialize the trimmed value as a JSON string in responses and new backup exports, or as explicit null when unset; do not add a trailing slash or change case. Reject invalid values with `400`.
  - `notes`: optional trimmed free-text notes. Trim surrounding whitespace and blank means null. Preserve internal whitespace and newlines. Reject values over 2000 characters after trimming.
- Put the shared field bounds, normalization, and validation in new `backend/src/main/java/com/flightlog/backend/model/ModelMetadata.java`, and reuse it from the model service, backup validation/application, and dev seed validation/import. Reuse the existing airfield website URL validation policy for `sourceUrl` without changing airfield behavior.
- `POST /api/models` accepts all six fields as optional nullable request properties. On create, an omitted, null, or blank value stores null, a nonblank text or URL value is trimmed and stored, and a number must satisfy its bounds. Invalid create input returns `400` with the standard error shape and creates no model or audit entry. Preserve the existing `pilotId` requirement and authorization.
- `PUT /api/models/{id}` is a full model update and accepts all six fields as optional nullable request properties. On update, omission, explicit null, or blank text or URL clears the stored value to null; a nonblank text or URL value is trimmed and replaces the stored value; a number must satisfy its bounds. Invalid update input returns `400` with the standard error shape and keeps the stored model, image, associations, and audit history unchanged. Preserve the existing full-update rules, including the ignored extraneous `pilotId` and the battery compatibility guide behavior.
- Every operation that emits `ModelResponse` must include all six new properties as required, nullable JSON properties, with explicit null when a value is not recorded. This includes create, list, get, update, status change, image upload, image removal, and model-pilot association responses. Return trimmed text and URL values and the exact stored decimal for `weightGrams`. Do not omit null properties. All authenticated roles that can read a model see these fields. Do not add an endpoint or change model authorization.
- Keep existing model behavior unchanged: the model register columns, search and filters, image upload and removal flow, type defaults, status changes, pilot association behavior, battery compatibility guide, maintenance history, comments, audit history, and flight behavior outside the new metadata.
- Update OpenAPI annotations and generated schemas for `ModelRequest`, `ModelUpdateRequest`, `ModelResponse`, and backup `ModelRecord` as follows:
  - `ModelRequest` and `ModelUpdateRequest` keep the new six properties optional and outside `required`. `ModelResponse` and `ModelRecord` add all six properties to their required property sets; they are required-but-nullable properties, and null is emitted explicitly.
  - `wingspanMm` and `lengthMm` use schema type `[integer, "null"]`, `format: int32`, `minimum: 1`, and `maximum: 2147483647`. Use these descriptions in `ModelRequest`: `Optional wingspan in whole millimetres, from 1 through 2147483647. Omission or null means not recorded.` and `Optional length in whole millimetres, from 1 through 2147483647. Omission or null means not recorded.` Use these descriptions in `ModelUpdateRequest`: `Optional wingspan in whole millimetres, from 1 through 2147483647. Omission or null clears the stored value.` and `Optional length in whole millimetres, from 1 through 2147483647. Omission or null clears the stored value.` Use these descriptions in `ModelResponse` and `ModelRecord`: `Wingspan in whole millimetres, from 1 through 2147483647, or null when not recorded.` and `Length in whole millimetres, from 1 through 2147483647, or null when not recorded.`
  - `weightGrams` uses a nullable strictly positive number schema like the combined schema for `BatteryRequest.weightGrams`, with no maximum and no scale restriction, and must accept `0.0000001` and null and reject zero and negatives in combined-schema validation. Use this description in `ModelRequest`: `Optional empty weight in grams, greater than zero; it excludes the battery and uses an empty fuel tank for IC engines. Omission or null means not recorded; decimals are preserved exactly.` Use this description in `ModelUpdateRequest`: `Optional empty weight in grams, greater than zero; it excludes the battery and uses an empty fuel tank for IC engines. Omission or null clears the stored value; decimals are preserved exactly.` Use this description in `ModelResponse` and `ModelRecord`: `Empty weight in grams, greater than zero, or null when not recorded; it excludes the battery and uses an empty fuel tank for IC engines.`
  - `manufacturer` uses schema type `[string, "null"]` with `maxLength: 120`. Use this description in `ModelRequest`: `Optional manufacturer or 3D-print designer, trimmed to at most 120 characters; blank, null, or omission means not recorded.` Use this description in `ModelUpdateRequest`: `Optional manufacturer or 3D-print designer, trimmed to at most 120 characters; blank, null, or omission clears the stored value.` Use this description in `ModelResponse` and `ModelRecord`: `Trimmed manufacturer or 3D-print designer, or null when not recorded.`
  - `sourceUrl` uses schema type `[string, "null"]`, `format: uri`, and `maxLength: 2048`. Use this description in `ModelRequest`: `Optional source product page URL, trimmed to at most 2048 characters. It must be an absolute HTTP(S) URL with a domain-name host and no credentials; IPv4 and IPv6 hosts are rejected. Blank, null, or omission means not recorded.` Use this description in `ModelUpdateRequest`: `Optional source product page URL, trimmed to at most 2048 characters. It must be an absolute HTTP(S) URL with a domain-name host and no credentials; IPv4 and IPv6 hosts are rejected. Blank, null, or omission clears the stored value.` Use this description in `ModelResponse` and `ModelRecord`: `Trimmed source product page URL, or null when not recorded.`
  - `notes` uses schema type `[string, "null"]` with `maxLength: 2000`. Use this description in `ModelRequest`: `Optional free-text notes, trimmed to at most 2000 characters; blank, null, or omission means not recorded.` Use this description in `ModelUpdateRequest`: `Optional free-text notes, trimmed to at most 2000 characters; blank, null, or omission clears the stored value.` Use this description in `ModelResponse` and `ModelRecord`: `Trimmed free-text notes, or null when not recorded.`
  - Add all six fields to `ModelResponse` and `ModelRecord` required property declarations and JSON property order. Keep the existing `batteryCompatibility` required-but-nullable behavior. In `ModelRecord`, new exports always include all six fields with explicit nulls while older version-1 files may omit any of them.
  - Runtime validation and the generated schemas must both match these rules. If the generator cannot express one rule exactly, preserve the stated runtime acceptance set and report the generated difference; adjust annotations only through behavior-equivalent changes validated by tests, and do not change runtime acceptance silently.
- Update the model UI in `frontend/src/features/resources/ResourceEditor.vue` and `frontend/src/features/resources/ResourceDetailView.vue`. The model create form and edit dialog add six optional fields with labels `Wingspan (mm)`, `Length (mm)`, `Empty weight (g)`, `Manufacturer`, `Source URL`, and `Notes` and IDs `#model-wingspan` and `#edit-model-wingspan`, `#model-length` and `#edit-model-length`, `#model-weight` and `#edit-model-weight`, `#model-manufacturer` and `#edit-model-manufacturer`, `#model-source-url` and `#edit-model-source-url`, and `#model-notes` and `#edit-model-notes`. Use whole-number number inputs with `min="1"`, `max="2147483647"`, and `step="1"` for the two millimetre fields, a decimal number input with `min="0"` and `step="any"` plus text that empty weight is greater than zero, no battery, and an empty fuel tank for IC engines for weight, `maxlength="120"` for manufacturer, a URL input with `maxlength="2048"` for source URL, and `maxlength="2000"` for notes. Blank form inputs submit null; text and URL inputs are trimmed; edit prefill restores saved values or blank for null. Draft-change enabling includes all six fields, so a change to any new field enables **Save changes**. A successful edit save closes the dialog, refreshes authoritative metadata, and returns focus to the **Edit details** icon while editing remains permitted; cancel, Escape, close, and backdrop click make no mutation request and restore focus; a failed save keeps the dialog, draft, and field or server errors; pending saves remain single-flight. Create saves metadata with the existing image order behavior. The model detail view adds `Wingspan`, `Length`, `Empty weight`, `Manufacturer`, `Source URL`, and `Notes` detail cells for every role that can read the model. Show whole millimetres as `<value> mm`, weight as `<value> g`, and `Not recorded` for null values. Show a present `Source URL` as a safe external link with `target="_blank"` and `rel="noopener noreferrer"`, and show `Not recorded` when null. Keep the model register columns and all other detail and management behavior unchanged.
- Version-1 backup export, Merge, and Replace keep `formatVersion: 1` and the existing collection shapes. New exports always include the six new model properties, including explicit nulls. Merge treats the properties as presence-aware: for a matched model key, an omitted property preserves the stored value, explicit null clears it, blank or whitespace-only text or URL clears it, and a nonblank text or URL is trimmed before storage. An unmatched Merge model defaults omitted properties to null. Replace is a complete restore: omitted, null, or blank values become null, and supplied valid values are normalized and stored. Validate explicit incoming values with the same bounds, normalization, and URL policy as the API in new `backend/src/main/java/com/flightlog/backend/datatransfer/BackupModelMetadataValidator.java` and reject invalid values with `400` on both preview and import before any writes. Merge preview counts and application use the effective normalized record: an unchanged repeated file reports `noOp`, clearing or changing metadata reports an update, and numerically equal `weightGrams` values with different decimal scale are a no-op that preserves the stored representation. Older version-1 files that omit the new model fields are accepted without changing existing supported model fields, relationships, images, or history.
- Extend the development seed in `backend/src/main/resources/dev/seed.json` and the dev seed validator and importer to accept the same optional model metadata fields. Omitted, null, or blank values become null; nonblank text and URL values are trimmed and validated with the same rules as the API; numbers must satisfy their bounds. Invalid seed values fail startup with the existing sanitized dev dataset diagnostic and no partial import. Update the bundled seed so at least one model has all six fields populated and at least one model omits all six fields, and keep the existing test seed without these fields valid. Imported values must appear in model API responses.
- Update the model documentation in `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` for the new fields, bounds, empty-weight meaning, source URL domain rule, trim/blank and omitted/null semantics, response requiredness, backup Merge/Replace behavior, and dev seed support. Review all affected occurrences in those files for contradictions, including the backup sections and model form/detail rules. Keep unrelated model, backup, seed, and UI rules consistent.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T40.md`
- `harness/tickets/done/Feature-T40.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `frontend/SPEC.md`

All other implementation paths are under the built-in `backend/src/` and `frontend/src/` allowlists. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `model-metadata-api`: in new `backend/src/test/java/com/flightlog/backend/ModelMetadataApiTest.java`, exercise create, get, list, update, status change, image upload, image removal, and model-pilot association responses for all six fields. Assert omitted, null, and blank create inputs store null; trimmed text and URL values are stored; every `ModelResponse` includes all six properties with explicit nulls or values; `weightGrams` values such as `0.0000001` and `1234.5678` survive update and later get/list reload without rounding; and full update omission, null, and blank input clear each field. Assert `wingspanMm` and `lengthMm` accept 1 and 2147483647 and reject 0, negative, fractional, and 2147483648 values. Assert `weightGrams` rejects 0 and negative values. Assert `manufacturer` accepts 120 characters and rejects 121, `notes` accepts 2000 characters and rejects 2001, and `sourceUrl` accepts valid HTTP and HTTPS domain URLs, trims surrounding whitespace, rejects IPv4, IPv6, bracketed, all-digit, credential-bearing, relative, non-HTTP, and over-2048-character URLs. Assert invalid create and update requests return `400` with the standard `ApiErrorResponse` shape and make no model, association, image, or audit changes. Assert `ADMIN` and a `PILOT` managing an associated pilot can create and update metadata, an unrelated `PILOT` receives `403`, and every role that can read a model receives the metadata.
- `model-metadata-openapi`: update `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` to include the six new nullable fields in its model request and response checks and to compare the complete property, required, and nullable sets for `ModelRequest`, `ModelUpdateRequest`, `ModelResponse`, and `ModelRecord`, including each new property's type, format, bounds, and description. Add representative response and backup-export serialization assertions that distinguish explicit null new properties from omitted properties across create, update, status, image, association, and legacy migrated model responses. Update `frontend/src/api/schema.test.ts` to assert the exact optional keys for `ModelRequest` and `ModelUpdateRequest`, required non-optional keys and nullable types for `ModelResponse` and `ModelRecord`, and combined-schema validation for omitted, null, valid boundary, zero, negative, fractional, oversized-text, and valid positive decimal values using the existing schema validator without adding a dependency. Verify `frontend/src/api/schema.d.ts` is regenerated from the generated contract and that a repeat `npm run api:types` run leaves it clean.
- `model-metadata-backup`: update `backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java` exact model field-set assertions and OpenAPI `ModelRecord` schema checks for all six new required-but-nullable fields. Update `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java` with public preview/import tests for model metadata Merge and Replace: exporting populated values and explicit nulls, omitted old version-1 fields preserving matched values on Merge and defaulting unmatched Merge and Replace records to null, explicit null and blank text or URL clearing matched values, trimmed text and numeric round-trips including exact decimal scale, scale-only `weightGrams` changes counted as `noOp` while preserving the stored representation, repeated unchanged files reporting only `noOp`, and invalid explicit types, bounds, URL values, and oversized text returning `400` on preview and import without data, image, relationship, or audit changes.
- `model-metadata-dev-seed`: update `backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java` to assert the bundled seed imports all six populated values on one model and null values on the model that omits them, that existing test seed records without these fields still start with null metadata, and that invalid bundled-style seed values for each field fail startup with the sanitized dev dataset diagnostic and no partial import. Confirm the existing guide projection test in `frontend/tools/user-guide.node-test.mjs` still passes with the updated seed because the added model fields do not change its selected projection.
- `model-metadata-migration`: add `backend/src/main/resources/db/migration/V8__add_model_metadata.sql` and update `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java` for the new migration: the fresh database current migration version is `8`, the migrations-after-`1` counts increase from 6 to 7, and the successful migration-history count increases from 7 to 8. Assert the new model columns allow null, existing model values and relationships are preserved by the upgrade, and pre-existing model rows read with null new metadata.
- `model-metadata-ui`: update `frontend/src/features/resources/modelTypeAndImage.test.ts` and `frontend/src/features/resources/modelPilotSharing.test.ts` for changed exact create and update payload assertions and add tests for the six model form fields. Assert the create and edit forms expose the labels and IDs `#model-wingspan` and `#edit-model-wingspan`, `#model-length` and `#edit-model-length`, `#model-weight` and `#edit-model-weight`, `#model-manufacturer` and `#edit-model-manufacturer`, `#model-source-url` and `#edit-model-source-url`, and `#model-notes` and `#edit-model-notes`, with the documented maximum lengths and whole-number bounds. Assert blank inputs submit null, text is trimmed, changing only a new metadata field enables `Save changes`, edit prefill restores saved values, a successful edit closes the dialog, refreshes the displayed metadata, and returns focus to **Edit details**, a server field error keeps the draft and displays the field error, cancel makes no mutation request and returns focus to **Edit details**, and the detail view shows formatted `mm` and `g` values, `Not recorded` for nulls, and a safe external link for a present `Source URL` to every role that can read the model. Keep the existing image, status, association, and focus tests passing.
- `model-metadata-documentation-review`: review `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` against the implementation for all new fields, bounds, empty-weight meaning, URL policy, normalization, response requiredness, backup Merge/Replace semantics, and dev seed behavior. Confirm no contradictory statement remains and that unrelated model, backup, seed, and UI rules stay consistent. Record the review evidence in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; from the repository root, the equivalent OpenAPI command is `./backend/gradlew -p backend generateOpenApi`. Review the generated `contracts/openapi.yaml` diff. `contracts/openapi.yaml` is generated and ignored, so do not commit it.
- Frontend changes: from `frontend/`, run `npm run api:types` after OpenAPI generation and review the tracked `frontend/src/api/schema.d.ts` diff, then run `npm run typecheck`, `npm test`, and `npm run build`. Confirm a repeat `npm run api:types` run leaves the tracked declaration unchanged.
- Markdown changes: confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="backend/SPEC.md docs/SPEC.md frontend/SPEC.md"` from the repository root, and run `git diff --check`. Inspect changed text for malformed structure. No dependency or package installation is authorized or needed.
- No harness, gate, role, or template changes are part of this ticket; no harness gate self-test is required.
- Retained screenshots are not required because this ticket adds standard optional form fields and detail cells without new styling, responsive layout rules, tooltips, or custom visual components; component assertions cover rendered content and focus behavior.

## One-time manual verification

None. The component, schema, API, backup, seed, and migration tests cover the required behavior.

## Acceptance criteria

1. Models accept and return the six optional nullable metadata fields with the documented bounds, trimming, blank-clearing, exact decimal preservation, source URL domain policy, full-update clearing, and all-`ModelResponse` required-but-nullable behavior; invalid requests fail with `400` and leave stored data and audits unchanged, and existing permissions and model behavior stay unchanged. `model-metadata-api` and `model-metadata-openapi` verify this.
2. `ModelRequest`, `ModelUpdateRequest`, `ModelResponse`, and `ModelRecord` generated schemas declare the exact nullable, requiredness, format, limit, and description rules, and the generated frontend declaration matches; combined-schema validation covers null, omitted, valid, and invalid values. `model-metadata-openapi` verifies this.
3. Version-1 backup export includes the new model fields and Merge/Replace round-trip and backward-compatibility semantics work, including omitted older fields, explicit clears, decimal scale no-ops, and atomic rejection of invalid input; the dev seed validates, imports, and exposes the fields with bundled populated and null examples; the new migration adds nullable columns while preserving existing data. `model-metadata-backup`, `model-metadata-dev-seed`, and `model-metadata-migration` verify this.
4. The model create and edit forms let users enter, trim, and clear all six fields, keep drafts and errors, and preserve keyboard and focus behavior; the model detail view displays values or `Not recorded` with a safe source link to every role that can read the model; the model register and other views stay unchanged. `model-metadata-ui` verifies this.
5. `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` agree with the implemented behavior without contradictions; all listed backend, OpenAPI, frontend, and Markdown checks pass; behavior outside the declared scope remains unchanged.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` may change as described above. Keep existing model, backup, development seed, and UI rules consistent and do not change unrelated product or API rules.
