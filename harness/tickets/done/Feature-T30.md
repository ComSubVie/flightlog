# Feature-T30. Add pilot profile images

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/DEV-GUIDELINES.md",
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/common/web/BinaryImageResponse.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocument.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocumentAssembler.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportApplicationApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportCounts.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentParser.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportIdentityValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportPersistence.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportRelatedApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportStateReader.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportTransferValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergeApplyState.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergeState.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergeStateFingerprint.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupRelatedRecordMapper.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupRelatedSnapshotReader.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupSnapshot.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupSnapshotReader.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotDefaultImage.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotImage.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotImageController.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotImageRepository.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotImageService.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotManagerController.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotResponse.java",
    "backend/src/main/java/com/flightlog/backend/pilot/PilotService.java",
    "backend/src/main/resources/db/migration/V5__add_pilot_images.sql",
    "backend/src/main/resources/pilot-images/default.svg",
    "backend/src/test/java/com/flightlog/backend/AccountMigrationBackupApiTest.java",
    "backend/src/test/java/com/flightlog/backend/AeroclubApiSupport.java",
    "backend/src/test/java/com/flightlog/backend/AeroclubMergeApiTest.java",
    "backend/src/test/java/com/flightlog/backend/AirfieldPrivacyApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeHttpBoundaryTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeProducerConsumerRoundtripTest.java",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java",
    "backend/src/test/java/com/flightlog/backend/PilotImageApiTest.java",
    "backend/src/test/java/com/flightlog/backend/datatransfer/BackupJsonSerializerTest.java",
    "backend/src/test/java/com/flightlog/backend/datatransfer/BackupSnapshotConcurrencyTest.java",
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "docs/user-guide-content/viewer.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/components/ModelImage.vue",
    "frontend/src/features/dataTransfer/DataTransferView.test.ts",
    "frontend/src/features/dataTransfer/DataTransferView.vue",
    "frontend/src/features/flights/flightRules.test.ts",
    "frontend/src/features/resources/ModelImageField.vue",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/features/resources/airfieldAeroclub.test.ts",
    "frontend/src/features/resources/airfieldCoordinates.test.ts",
    "frontend/src/features/resources/airfieldShares.test.ts",
    "frontend/src/features/resources/batteryVisit.test.ts",
    "frontend/src/features/resources/flightCorrection.test.ts",
    "frontend/src/features/resources/modelPilotSharing.test.ts",
    "frontend/src/features/resources/modelTypeAndImage.test.ts",
    "frontend/src/features/resources/pilotImage.test.ts",
    "frontend/src/features/resources/resourceDetailLayout.test.ts",
    "frontend/src/features/users/UserManagementView.test.ts",
    "frontend/src/features/users/UserManagementView.vue",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/tools/browser-check.mjs"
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
        "FILES=backend/DEV-GUIDELINES.md backend/SPEC.md docs/SPEC.md docs/user-guide-content/admin.md docs/user-guide-content/pilot.md docs/user-guide-content/viewer.md frontend/SPEC.md"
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

A pilot profile has no image today. The owner wants an optional custom image for each pilot. When no custom image exists, the pilot shows a default placeholder image. Pilot images appear in the Pilots register, on the pilot detail page, and in the **Manager assignments** section of the administrator **Users & access** page, where the current first-letter monogram circle is replaced. The owner confirmed that pilot images belong in complete JSON backup export and import.

## Scope and contract

- Add an optional custom image to every pilot profile. A pilot without a custom image shows one shared bundled placeholder image. Pilot profiles do not have image types, so every pilot without a custom image uses the same placeholder.
- Add `PUT /api/pilots/{id}/image` for multipart `file` upload, `GET /api/pilots/{id}/image` for image retrieval, and `DELETE /api/pilots/{id}/image` to remove a custom image and restore the placeholder. Follow the existing model image endpoints for request parts, success responses, media types, no-cache behavior, and standard API error shape.
- `PUT /api/pilots/{id}/image` accepts one required multipart `file` and returns the updated `PilotResponse`. `DELETE /api/pilots/{id}/image` returns the updated `PilotResponse` and is idempotent when no custom image exists. `GET /api/pilots/{id}/image` returns `image/png` for a custom image and `image/svg+xml` for the placeholder.
- Every `PilotResponse` from every operation that emits it (`POST /api/pilots`, list, get, update, manager add/remove, and pilot image upload/delete) includes a required, non-null `imageUrl` string equal to `/api/pilots/{id}/image`. Never include image bytes in pilot JSON responses. Image retrieval returns the custom image when present, otherwise the bundled placeholder.
- Image validation and normalization match model image uploads: accept JPEG or PNG up to 5 MiB, with each source dimension at most 4096 pixels and at most 16 megapixels total. Reject unsupported, corrupt, or oversized images with `400` and the standard API error shape. Store only normalized PNG bytes in the database, fitted within 512 by 512 pixels without upscaling and with aspect ratio preserved. Reuse the existing image normalization behavior; do not add an image-processing dependency.
- Upload and delete authorization matches pilot update: only `ADMIN` or a `PILOT` currently assigned as a manager of that pilot may change its image. Retrieval authorization matches pilot retrieval: any authenticated role (`ADMIN`, `PILOT`, or `VIEWER`) may read the image of an existing pilot. Anonymous calls return `401`. Unknown pilot IDs return `404`. Authenticated callers without upload or delete permission return `403`. Record pilot audit entries for successful image uploads and removals, following model image audit behavior.
- Changing pilot fields preserves a custom image. Deleting or replacing a custom image affects only that pilot's image.
- Persist pilot images in a new `pilot_images` table through Flyway migration `V5__add_pilot_images.sql`. Use the next free migration version above both the main migrations and the test-only migration `V3__add_flight_review_marker.sql`. Existing pilots migrate without data loss and show the placeholder until a custom image is uploaded. Include a stable transfer identity and a one-image-per-pilot constraint as model images do.
- Extend complete version-1 JSON backups to include pilot images. New exports always include a top-level `pilotImages` array, even when empty. Each `PilotImageRecord` contains required `key`, `pilotKey`, and `imageBase64`. `key` is the unique stable transfer identity (at most 80 characters, unique within `pilotImages`); `pilotKey` resolves to a pilot key in the same document; `imageBase64` is the base64 encoding of the exact stored normalized PNG bytes.
- The generated `BackupDocument` schema lists `pilotImages` as a required array, and `PilotImageRecord` lists `key`, `pilotKey`, and `imageBase64` as required. Runtime import still accepts older version-1 backups that omit `pilotImages`; it treats an omitted `pilotImages` property as an empty collection while still rejecting unknown top-level fields and missing previously required collections. A non-array `pilotImages` value returns `400`.
- Backup import validates each pilot image like a model image: the bytes must be exact normalized PNG bytes within the 5 MiB limit, with no malformed base64, unresolved `pilotKey`, duplicate `key`, or invalid content. Invalid records return `400` atomically. An incoming pilot image with a different key for a pilot that already has a different image identity returns `409`. Preserve and re-export the exact normalized bytes.
- Backup Merge applies incoming pilot images by key and preserves existing pilot images that are absent from the file. An older file that omits `pilotImages` preserves existing pilot images on Merge and creates no pilot images for new or matched pilots. Explicit Replace deletes all existing pilot images and restores only the supplied `pilotImages`; an older file without `pilotImages` leaves all pilots on the placeholder. Merge preview counts, Replace counts, and import responses include `pilotImages`. Preview token binding and state fingerprinting include pilot image records and identities so a pilot image change invalidates an old preview.
- Add optional pilot image controls to pilot creation and pilot editing. Use the same accepted file types, 5 MiB limit, client-side rejection, and preview behavior as model images. On create, save the pilot before uploading its optional image; if upload fails, keep the draft and report that the pilot was saved but its image was not, as model create does. On edit, show the current custom or placeholder image, preview a selected replacement, keep the existing image when no replacement is selected, allow removing the custom image to restore the placeholder, save metadata before uploading a replacement, and keep the dialog open with the draft and error if upload fails. Enable saving when the selected image changes. Use input IDs `pilot-image` on create and `edit-pilot-image` on edit, and use pilot-specific hint text that refers to a placeholder instead of a model type.
- Display pilot images with the same presentation as model images in the Pilots register and on pilot detail pages. In `/pilots`, show each pilot's image in the first PILOT cell as a 40 by 40 (`sm`) thumbnail with the same border, background, object-fit, fallback, and accessible `${pilot.name} image` alternative as the model register; the comparison baseline is the model register image at the same viewport, with only the resource kind changed. On `/pilots/:id`, show the large 112 by 112 (`lg`) image in the detail heading before the title copy, matching model detail placement and presentation; the baseline is model detail at the same viewport. Show the API `imageUrl` image or its fallback for every authenticated role, update it after upload or removal, and keep existing registration, manager, layout, pagination, and edit-header behavior.
- In the administrator **Users & access** page, replace the `.pilot-monogram` first-letter circle in each **Manager assignments** row with that pilot's image or placeholder. Keep the existing 32 by 32 circular avatar footprint, row alignment, and accessible name `${pilot.name} image`, and do not render the first letter when the image is shown. The comparison baseline is the current manager assignment row with the monogram circle; only the avatar content changes. Keep manager assignment, refresh, pagination, and failure behavior unchanged.
- In `/data-transfer`, show `pilotImages` in backup preview and import count rows beside the other collections and read the authoritative server counts. Do not change other backup, flight transfer, or access behavior.
- Do not add pilot images to the flight list, model list, dashboard, selectors, or other views that do not show pilot images today, except for the named **Manager assignments** section.
- Update the affected specifications and guides: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and the pilot image steps in `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md`. Keep guide capture names unchanged.
- Regenerate OpenAPI from backend annotations and review the ignored `contracts/openapi.yaml`. Regenerate tracked `frontend/src/api/schema.d.ts` with `npm run api:types`, review its diff, and repeat generation to confirm it is clean. Do not edit generated artifacts by hand and do not commit the ignored OpenAPI file.
- Prerequisites: None. No other open ticket changes these surfaces.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T30.md`
- `harness/tickets/done/Feature-T30.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/DEV-GUIDELINES.md`
- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

All backend source, resources, and tests are covered by the built-in `backend/src/` allowance. All frontend source, generated types, and tests are covered by the built-in `frontend/src/` allowance. The eight listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `pilot-image-api`: add `backend/src/test/java/com/flightlog/backend/PilotImageApiTest.java`. Assert every pilot create, list, get, update, manager add, manager remove, image upload, and image delete response contains the required non-null `imageUrl` `/api/pilots/{id}/image` as a JSON string. Assert an unmodified pilot returns the bundled placeholder SVG bytes with `image/svg+xml`, the same placeholder for every pilot without a custom image, and no stored image row. Upload valid JPEG and PNG files and assert retrieval returns `image/png` with exact normalized PNG bytes, output fits within 512 by 512 pixels without upscaling and preserves aspect ratio, pilot metadata updates preserve the custom image, and delete restores the placeholder. Reject a corrupt file, unsupported format, file over 5 MiB, dimension over 4096 pixels, and image over 16 megapixels with `400` and the standard API error shape, leaving the pilot unchanged. Assert anonymous callers get `401`, `VIEWER` callers get `403` for upload and delete but can read images, an unrelated `PILOT` gets `403` for upload and delete, an assigned manager `PILOT` and an `ADMIN` can upload and delete, and unknown pilot IDs get `404`. Assert repeated delete remains successful and leaves the placeholder. Assert successful upload and delete record pilot audit entries.
- `pilot-image-migration`: extend `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java` with a populated pre-V5 fixture containing pilots, managers, models, pilots' associations, flights, batteries, airfields, comments, and audits. Assert every promised field and relationship survives migration, the `pilot_images` table exists with the one-image-per-pilot constraint, image rows are empty, and the pilot image endpoint returns the placeholder after migration. Retain existing migration tests.
- `pilot-image-contract`: update `backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java` and `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` to require `imageUrl` on `PilotResponse` as a non-null string property and to assert the `/api/pilots/{id}/image` upload, retrieval, and delete operations, request multipart `file`, `image/png` and `image/svg+xml` binary responses, and documented error responses. Assert the generated binary image response description is not model-specific. Assert `BackupDocument` requires `pilotImages` and `PilotImageRecord` requires `key`, `pilotKey`, and `imageBase64`. Update `frontend/src/api/schema.test.ts` type and runtime schema tests for required `PilotResponse.imageUrl`, the pilot image request and response media schemas, `BackupDocument.pilotImages`, and `PilotImageRecord` requiredness. Confirm `npm run api:types` changes tracked `frontend/src/api/schema.d.ts` and a repeat run is clean.
- `pilot-image-backup-export`: update `backend/src/test/java/com/flightlog/backend/BackupExportApiTest.java`, `backend/src/test/java/com/flightlog/backend/BackupMergeProducerConsumerRoundtripTest.java`, `backend/src/test/java/com/flightlog/backend/datatransfer/BackupSnapshotConcurrencyTest.java`, and `backend/src/test/java/com/flightlog/backend/datatransfer/BackupJsonSerializerTest.java`. Assert new exports always contain a `pilotImages` array, including an empty array, and contain the complete record with stable `key`, pilot `key`, and base64 bytes equal to the exact stored normalized bytes. Assert populated nested JSON node types. Assert a public export sent to an isolated destination round-trips pilot images with exact normalized bytes and re-exports identical bytes, including preservation of destination-only pilot images after the first merge and idempotence on repeat merge. Include pilot image state and identities in concurrent snapshot evidence and fingerprinting.
- `pilot-image-backup-merge-replace`: update `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java`, `backend/src/test/java/com/flightlog/backend/BackupMergeHttpBoundaryTest.java`, and the backup fixtures in `AccountMigrationBackupApiTest`, `AeroclubMergeApiTest`, `AeroclubApiSupport`, and `FlightImportApiTest` to include `pilotImages`. Assert an older version-1 backup that omits `pilotImages` is accepted for preview and import; Merge preserves a matched pilot's existing custom image and creates no images for new pilots; Replace clears all existing pilot images and leaves imported pilots on the placeholder. Assert an incoming pilot image creates, updates, and round-trips exact bytes; omitted image records preserve existing images on Merge and are removed on Replace. Assert merge preview and Replace counts include `pilotImages`, and commit responses report authoritative counts. Assert duplicate keys, unresolved `pilotKey`, malformed base64, missing content, noncanonical or non-PNG bytes, and content over 5 MiB return `400` atomically with no writes. Assert a conflicting different image key for a pilot that already has an image returns `409`. Assert adding, changing, or removing a pilot image invalidates a stale preview token with `409`. Keep model image backup behavior and all existing backup validation cases passing.
- `pilot-image-ui`: add `frontend/src/features/resources/pilotImage.test.ts` and update `frontend/src/features/resources/ResourceListView.test.ts`, `frontend/src/features/resources/resourceDetailLayout.test.ts`, `frontend/src/features/resources/modelTypeAndImage.test.ts`, `frontend/src/features/users/UserManagementView.test.ts`, and `frontend/src/features/dataTransfer/DataTransferView.test.ts`. Assert pilot creation with no image, with a valid image (pilot saved before upload), with an invalid or oversized selection rejected before upload, and with upload failure retaining the draft and reporting the partial save. Assert pilot edit shows the current image, previews a replacement, keeps the existing image without a replacement, removes a custom image to restore the placeholder, enables Save for an image-only change, uploads after metadata update, retains draft and error on upload failure, and updates the detail image after success. Assert the pilot register renders each row image at the 40 by 40 presentation with the accessible alternative and fallback, pilot detail renders the 112 by 112 image in the heading and updates after change, and model list and detail image presentation remains unchanged. Assert **Users & access** manager assignment rows show the pilot image or placeholder in the 32 by 32 circular avatar position, show no first-letter monogram, refresh the image after manager assignment refresh, and keep manager controls and pagination. Assert `/data-transfer` includes `pilotImages` in preview and import count rows and reads server counts. Update frontend test fixtures and mocks for required `PilotResponse.imageUrl` in the declared test files.
- `pilot-image-browser`: update `frontend/tools/browser-check.mjs`. Add scenarios that verify the placeholder image renders for a pilot with no custom image in the Pilots register, on pilot detail, and in **Users & access** **Manager assignments**. Assert an `ADMIN` uploads a synthetic PNG in pilot create or edit, sees the preview, sees the persisted image in all three locations, and restores the placeholder without a first-letter monogram returning. Assert a managing `PILOT` can upload and restore an image for a managed pilot, a `VIEWER` sees images but no edit controls, and the image `img` elements have nonzero rendered geometry and loaded pixels. Keep existing model image, backup, transfer, guide-capture, focus, and layout scenarios passing. Update backup collection inventories and the `assertBackupPayload` checks to include `pilotImages` and to verify the UI-uploaded pilot image record matches the pilot key with normalized PNG bytes. Keep all guide capture names, roles, and scopes unchanged; update only existing capture targets that are affected by the added pilot image field.
- `pilot-image-documentation-review`: review `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` against the implementation. Confirm no stale statement says pilot profiles have no image, model image upload limits apply only to models, backup collections omit pilot images, or the **Manager assignments** avatar is a letter monogram. Record the review evidence in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types`, inspect the tracked `frontend/src/api/schema.d.ts` diff, and repeat generation to confirm it is clean. Do not commit `contracts/openapi.yaml`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. `npm test` includes the Vitest suite plus `tools/browser-check.lifecycle.mjs` and `tools/user-guide.node-test.mjs`. The configured browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes its dependency installation. On a macOS host, keep the host awake for the long browser check with a bounded helper such as `caffeinate`, and report any environment failure exactly without replacing the check with a narrower command.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no unrelated view, transfer, authorization, dependency, or model image behavior changed.

## One-time manual verification

None. The component tests, API tests, backup tests, and configured real-browser check cover image validation, placeholder rendering, upload and restore, display geometry, manager assignment avatar presentation, authorization, contract generation, and backup round-trip behavior. Automated geometry and loaded-image assertions suffice for the visual presentation; no retained screenshots are required. If the required browser check cannot run in the environment, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. Every pilot response exposes the required `imageUrl`, and the pilot image endpoints return a custom normalized PNG or the shared SVG placeholder with the specified validation, authorization, audit, migration, and unknown-pilot behavior. `pilot-image-api`, `pilot-image-migration`, and `pilot-image-contract` verify this.
2. Complete version-1 backups include `pilotImages`, preserve exact normalized pilot image bytes through export, preview, Merge, and Replace, accept older backups that omit the collection, and invalidate stale previews when pilot images change. Preview and import counts include `pilotImages`. `pilot-image-backup-export` and `pilot-image-backup-merge-replace` verify this.
3. Pilot create and edit dialogs support optional image upload, preview, replacement, and placeholder restoration with existing validation and failure behavior. Pilot images appear in the Pilots register and pilot detail page with the same presentation baseline as model images, and the **Manager assignments** monogram circle is replaced by the pilot image or placeholder. `/data-transfer` displays `pilotImages` counts. `pilot-image-ui` and `pilot-image-browser` verify this.
4. Generated OpenAPI and tracked frontend API declarations match the new pilot image endpoints and schemas; `contracts/openapi.yaml` is reviewed but not committed. The affected specifications, developer guidelines, and user guides describe the new behavior without contradictions. `pilot-image-contract`, `pilot-image-documentation-review`, and the standard project checks verify this.
5. Behavior outside the declared scope remains unchanged: existing model image endpoints, backup model images, pilot registration and manager authorization, flight lists, model lists, dashboards, selectors, and other views keep their current behavior.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, and `backend/DEV-GUIDELINES.md` may change as described above. Keep the remaining product, API, backup, and user-guide rules consistent. Update the pilot guide steps in `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md`; keep all capture names and guide inventory mappings unchanged.
