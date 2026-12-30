# Feature-T55. Add flight and maintenance attachments

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/SPEC.md",
    "backend/src/main/java/com/flightlog/backend/attachment/Attachment.java",
    "backend/src/main/java/com/flightlog/backend/attachment/AttachmentController.java",
    "backend/src/main/java/com/flightlog/backend/attachment/AttachmentKind.java",
    "backend/src/main/java/com/flightlog/backend/attachment/AttachmentRepository.java",
    "backend/src/main/java/com/flightlog/backend/attachment/AttachmentResponse.java",
    "backend/src/main/java/com/flightlog/backend/attachment/AttachmentRules.java",
    "backend/src/main/java/com/flightlog/backend/attachment/AttachmentService.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportApplicationApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportPersistence.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightImportService.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightService.java",
    "backend/src/main/resources/db/migration/V11__add_attachments.sql",
    "backend/src/test/java/com/flightlog/backend/AttachmentApiTest.java",
    "backend/src/test/java/com/flightlog/backend/AttachmentBackupApiTest.java",
    "backend/src/test/java/com/flightlog/backend/AttachmentRulesTest.java",
    "backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightDeletionApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "docs/user-guide-content/viewer.md",
    "frontend/SPEC.md",
    "frontend/src/api/schema.d.ts",
    "frontend/src/api/schema.test.ts",
    "frontend/src/api/types.ts",
    "frontend/src/features/attachments/AttachmentSection.test.ts",
    "frontend/src/features/attachments/AttachmentSection.vue",
    "frontend/src/features/attachments/attachments.test.ts",
    "frontend/src/features/attachments/attachments.ts",
    "frontend/src/features/maintenance/MaintenanceHistoryItem.vue",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/flightCorrection.test.ts",
    "frontend/src/features/resources/modelPilotSharing.test.ts",
    "frontend/src/features/resources/modelTypeAndImage.test.ts",
    "frontend/src/features/resources/pilotImage.test.ts",
    "frontend/src/features/resources/resourceDetailLayout.test.ts",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/tools/browser-check.mjs"
  ],
  "checks": [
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
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

Flights and maintenance entries cannot carry photos, videos, or telemetry logs today. Add stored attachments for both entity types, with a paginated metadata API, authenticated byte download, upload and delete controls, validation and limits, and cleanup when a flight or a full backup replacement removes its target.

### Source

Source: reported missing features in the handoff from another session: "**Flight attachments.** No photos, videos, or telemetry logs on flights or maintenance entries."; baseline revision `6d09660e905a7b8ef5aef7c168cf6adb6fb2e1d9` captured immediately before authoring this ticket.

## Scope and contract

- Prerequisites: Feature-T51 and Feature-T54 must be implemented first. Feature-T51 owns migration `V10`, so this ticket's `V11` migration must follow it. Feature-T54 owns single-flight deletion, so this ticket can add attachment cleanup to that delete path in the same transaction.
- Add migration `V11__add_attachments.sql` with one `attachments` table that uses the existing entity base fields (`id`, `version`, `transfer_key` unique), target `target_type varchar(16)` with only `FLIGHT` or `MAINTENANCE`, `target_id bigint not null`, `kind varchar(16) not null` with only `PHOTO`, `VIDEO`, or `TELEMETRY`, `filename varchar(255) not null`, `content_type varchar(128) not null`, `size_bytes bigint not null`, and `content ${image_type} not null` for the binary body. Add an index on `(target_type, target_id)`. Existing rows and tables are unchanged.
- Add these authenticated operations. They all use the existing standard error shape for errors:
  - `GET /api/{entityType}/{entityId}/attachments` returns one paginated `PageResponse<AttachmentResponse>` with the standard `page` and `size` parameters. `entityType` accepts only `flights` and `maintenance` (case-insensitive); any other value is `400`. Unknown targets are `404`. Any authenticated role may list attachments for a readable target, and every role receives the same metadata. Attachments are ordered by `id` ascending, and `totalElements` and `totalPages` describe that target's attachments. The operation documents `200`, `400`, `401`, and `404`, with no `403` or `409`.
  - `POST /api/{entityType}/{entityId}/attachments` accepts one multipart `file` part and a required query parameter `kind` with values `PHOTO`, `VIDEO`, or `TELEMETRY`. It returns `201` with `AttachmentResponse`. Missing or empty files, missing or invalid `kind`, unsupported content types, invalid filenames, or files larger than 64 MiB inclusive reject with `400` and change no rows or audit entries. A `PILOT` who does not currently manage the relevant pilot gets `403`; `VIEWER` gets `403`; unknown targets are `404`; unauthenticated callers are `401`. The operation documents `201`, `400`, `401`, `403`, and `404`.
  - `GET /api/{entityType}/{entityId}/attachments/{attachmentId}` returns the exact stored bytes with the stored media type, exact `Content-Length`, `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`, and a safe `Content-Disposition`: `inline` for `PHOTO` and `VIDEO`, `attachment` for `TELEMETRY`, with an ASCII fallback filename and an RFC 5987 UTF-8 filename for non-ASCII names. Any authenticated role may download for a readable target. Unknown target, unknown attachment, or an attachment that belongs to another target returns `404`; invalid `entityType` returns `400`; unauthenticated callers get `401`. The operation documents `200`, `400`, `401`, and `404`, and no `403`.
  - `DELETE /api/{entityType}/{entityId}/attachments/{attachmentId}` removes one attachment and returns bodyless `204`. Authorization matches upload. Unknown target or attachment is `404`; invalid `entityType` is `400`; unauthenticated callers are `401`; unauthorized callers are `403`. The operation documents `204`, `400`, `401`, `403`, and `404`.
- `AttachmentResponse` has required properties `id` (`integer`, `format: int64`), `kind` (`PHOTO`, `VIDEO`, or `TELEMETRY`), `filename` (nonblank string), `contentType` (nonblank string), `sizeBytes` (`integer`, `format: int64`, minimum `1`), and `contentUrl` (non-null string equal to `/api/{entityType}/{entityId}/attachments/{id}` with the plural `flights` or `maintenance` target name). Every property is required and only `kind` and the URL path are constrained as stated. The listing returns no binary bytes.
- `AttachmentRules` owns validation shared by upload and backup cleanup paths. For `PHOTO`, accept only `image/jpeg` and `image/png`, with the matching JPEG or PNG byte signature; store the normalized base media type. For `VIDEO`, accept only `video/mp4` and `video/webm`, with the matching MP4 `ftyp` or WebM EBML signature. For `TELEMETRY`, accept only `text/plain`, `text/csv`, `application/json`, `application/gpx+xml`, `application/zip`, and `application/octet-stream`. Compare media type base text case-insensitively and ignore parameters. Reject an empty file, any file over 64 MiB inclusive, a blank filename, a filename longer than 255 characters, and a filename containing `/`, `\`, control characters, or NUL. Trim surrounding whitespace before storing a valid filename. Store the exact uploaded bytes; do not transcode, resize, or rewrite the content.
- Authorization resolution:
  - For `flights`, the target is the existing flight. A `PILOT` may upload or delete only when they currently manage the flight's actual pilot; `ADMIN` may always upload or delete. Hidden-airfield flights remain valid targets for readable callers.
  - For `maintenance`, the target is the existing maintenance entry. A `PILOT` may upload or delete only when they currently manage at least one pilot currently associated with the maintenance entry's model; `ADMIN` may always upload or delete.
  - `VIEWER` may only list and download.
  - Every successful upload records one `ATTACHMENT_UPLOADED` audit entry on the target entity with summary `Attachment uploaded: <filename>` and the actor. Every successful delete records one `ATTACHMENT_REMOVED` audit entry on the target entity with summary `Attachment removed: <filename>` and the actor. Rejected, missing, or unauthenticated requests add no audit entry and change no row.
- Cleanup and backup compatibility:
  - A single flight delete removes all attachments for that flight in the same transaction. A scoped flight Replace import removes all attachments for every removed flight in the same transaction. A successful delete or replacement leaves other targets' attachments unchanged.
  - Backup Merge leaves existing attachments unchanged. Backup Replace removes every attachment because the backup replaces the complete stored data, and the backup does not include attachment metadata or bytes. The complete JSON backup and the flight-history CSV/XLSX transfer formats keep their existing schemas and exclude attachments, because including binary attachment bodies would exceed the existing 64 MiB backup import limit. Update the backup and transfer statements in `docs/SPEC.md` and `backend/SPEC.md` to state this exclusion clearly instead of claiming the backup contains every stored file.
  - No attachment upload is triggered by backup import, flight import, seed data, or flight create/correct. No attachment appears in the backup, flight-history export/import, or battery transfers.
- Frontend API client: add `flightlogApi.attachments` methods `list(entityType, entityId, page = 0, size = 20)`, `upload(entityType, entityId, kind, file)`, `remove(entityType, entityId, attachmentId)`, and `content(contentUrl)` using the existing HTTP request, multipart POST, delete, and authenticated blob methods. Add the generated `AttachmentResponse` and `AttachmentKind` aliases to `frontend/src/api/types.ts`. Regenerate the ignored `contracts/openapi.yaml` and tracked `frontend/src/api/schema.d.ts`; do not hand-edit them. Update the generated-schema tests for the new response, operation, and paginated path.
- Add one shared `AttachmentSection.vue` component in `frontend/src/features/attachments/` with props `targetType` (`flights` or `maintenance`), `targetId`, and `canManage`. It:
  - loads all attachment pages for the target with the existing `fetchAllPages` helper and works above the default page size of 20;
  - shows the heading `Attachments`, a loading state `Loading attachments…`, an empty state `No attachments.`, and a retryable error state using the existing shared pattern; ignores stale results after the target changes or the component unmounts;
  - lists each attachment with its kind label (`Photo`, `Video`, or `Telemetry`), filename, formatted size, a `Download <filename>` control that fetches the authenticated bytes and saves the file under the stored filename, and a `Show <filename>` or thumbnail preview for `PHOTO` attachments using an authenticated object URL and the alternative text `<filename> photo`;
  - shows the upload controls only when `canManage` is true: a `Kind` select with `Photo`, `Video`, and `Telemetry`, a visible file input with label `Choose file`, and an `Upload attachment` button. No file sends no request and shows `Choose a file first.`. A pending upload is single-flight and disables the button; success refreshes the list, clears the file input, shows `Attachment uploaded.`, and keeps focus on the file input; failure keeps the selected file and shows the server message in a `role="alert"` element;
  - shows a `Delete attachment <filename>` control only when `canManage` is true. It opens a `role="alertdialog"` confirmation titled `Delete attachment?` with **Cancel** and **Delete attachment** actions. Opening moves focus to **Cancel**; **Cancel**, Escape, and a backdrop click close the dialog, send no request, and return focus to the delete control. A pending delete is single-flight and ignores dismiss actions. Success removes the attachment from the refreshed list, shows `Attachment deleted.`, and moves focus to the file input when present; failure keeps the dialog and attachment and shows the server message in a `role="alert"` element;
  - revokes created object URLs when the component unmounts or the target changes and introduces no new text or background color pair. If any new color pair is introduced, state the exact background, text size, and a contrast check meeting 4.5:1 for normal text.
- Mount `AttachmentSection` on the flight detail view in `frontend/src/features/resources/ResourceDetailView.vue` for every role after the flight detail grid, with `targetType="flights"`, the record ID, and `canManage` equal to the existing flight edit permission. Mount it inside the expanded maintenance details in `frontend/src/features/maintenance/MaintenanceHistoryItem.vue` for every role with `targetType="maintenance"`, the entry ID, and a `canManage` prop computed by the model detail view as `ADMIN` or a `PILOT` who manages any pilot currently associated with the model. Keep the flight detail edit, correction, delete, copy, comments, audit, and related-flight behavior unchanged. Keep the maintenance correction control, notes, audit, and comment behavior unchanged.
- Update `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` with attachment behavior, limits, kinds, authorization, download and upload behavior, cleanup, and backup/transfer exclusion. Add guide sentences that explain how to view, upload, and delete attachments; keep all existing capture definitions and other guide text unchanged.
- No video transcoding, thumbnail generation service, attachment editing, public unauthenticated links, cross-target attachments, per-record attachment count cap, or attachment inclusion in backups/transfers is part of this ticket. Do not change flight context fields, flight copy, deletion authorization, or unrelated behavior.
- Prerequisites: Feature-T51 and Feature-T54.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T55.md`
- `harness/tickets/done/Feature-T55.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The backend and frontend source/test paths are covered by the built-in `backend/src/` and `frontend/src/` allowances. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `attachment-rules` in `backend/src/test/java/com/flightlog/backend/AttachmentRulesTest.java`: assert the inclusive 64 MiB size boundary (exact 64 MiB accepted and 64 MiB + 1 rejected), empty-file rejection, filename trim, blank, 255/256 length, path separator, control, and NUL rules, accepted and rejected MIME base types for each kind, JPEG/PNG/MP4/WebM signature checks, and telemetry MIME handling. Assert the rule returns the normalized media type and never changes the bytes.
- `attachment-api` in `backend/src/test/java/com/flightlog/backend/AttachmentApiTest.java`: create flights and maintenance entries and assert `GET` list pagination, ordering by ID, metadata, and all-page coverage; assert exact byte round-trip, media type, content length, `Cache-Control`, `nosniff`, and `Content-Disposition` for each kind and for a non-ASCII filename; assert `POST` creates one attachment and one `ATTACHMENT_UPLOADED` audit for `ADMIN` and an authorized `PILOT`, returns `201`, and exposes the required response properties; assert `DELETE` removes the row and records one `ATTACHMENT_REMOVED` audit; assert `403` for `VIEWER` and unmanaged `PILOT` upload/delete, `401` unauthenticated, `404` for unknown target, wrong attachment target, and unknown attachment, `400` for invalid `entityType`, missing or empty file, missing or invalid `kind`, invalid filename, unsupported media type, and oversize upload; assert rejection adds no row or audit. Assert all three roles can list and download a readable flight and maintenance attachment, and hidden-airfield flights remain valid targets.
- `attachment-cleanup` in `backend/src/test/java/com/flightlog/backend/FlightDeletionApiTest.java`, `backend/src/test/java/com/flightlog/backend/FlightImportApiTest.java`, and `backend/src/test/java/com/flightlog/backend/AttachmentBackupApiTest.java`: assert a single flight delete removes that flight's attachments and leaves other attachments untouched; assert a scoped flight Replace removes attachments for removed flights and preserves attachments for kept flights; assert Backup Merge preserves existing attachments; assert Backup Replace removes every attachment; assert the backup export contains no attachment metadata or bytes and the flight-history CSV/XLSX schema stays unchanged.
- `attachment-contract` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, `backend/src/test/java/com/flightlog/backend/DatabaseMigrationTest.java`, and the generated schema tests: update the protected-operation inventory with the four attachment operations and their exact documented statuses; assert the `entityType` allowable values for attachment routes are only `flights` and `maintenance` while comments/audit retain all six names; add `/api/{entityType}/{entityId}/attachments` to the exact paginated-path inventory; update the latest migration version to `11` and both migration-executed counts to `10`; assert the migration creates the `attachments` table with the required columns and index and preserves all existing tables; assert the exact `AttachmentResponse` required property set, enum values, `sizeBytes` minimum, and descriptions.
- `attachment-frontend` in `frontend/src/features/attachments/AttachmentSection.test.ts` and `attachments.test.ts`: assert the component loads all pages above 20 attachments, shows metadata and photo thumbnails, downloads with the authenticated blob and stored filename, uploads one selected kind and file only on action, rejects a missing file without a request, disables the upload while pending, retains the file and shows errors on failure, confirms delete with Cancel/Escape sending no request and returning focus, confirms delete with one request and a refreshed list, makes the successful-delete focus end state, ignores stale target results, revokes object URLs, and hides upload/delete controls when `canManage` is false. Update `frontend/src/services/flightlogApi.test.ts` for all new methods and `frontend/src/api/schema.test.ts` for the generated types. Update the existing flight and maintenance detail test mocks in `resourceDetailLayout.test.ts`, `flightCorrection.test.ts`, `modelPilotSharing.test.ts`, `modelTypeAndImage.test.ts`, and `pilotImage.test.ts` to include the attachment API methods used by the mounted views; keep their existing assertions passing.
- `attachment-browser` in `frontend/tools/browser-check.mjs`: add the `flight-attachments-admin` and `maintenance-attachments-admin` scenarios. The flight scenario creates a synthetic flight, uploads a small synthetic PNG as `Photo` and a text telemetry file as `Telemetry`, asserts metadata, the photo thumbnail, exact downloaded bytes, and exactly one `DELETE` after confirming deletion; it also checks Cancel sends no DELETE. The maintenance scenario expands a maintenance entry, uploads a telemetry text file, asserts the list, and checks a viewer can list and download but has no upload or delete controls. Assert failure states keep the selected file and show the error. Keep every existing scenario passing.
- `attachment-documentation-review`: update the three specification files and three guide files as described in Scope and contract. Verify that backup/transfer statements no longer claim attachment bytes or metadata are included, and record the exact search commands and results in the handoff.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Backend API annotation changes and generated contract: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; do not commit it. Run this before the frontend tests because `frontend/src/api/schema.test.ts` reads that generated contract. From `frontend/`, run `npm run api:types`, review the tracked `frontend/src/api/schema.d.ts` diff, and confirm a repeat run leaves it unchanged.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `./gradlew generateOpenApi`, `npm run api:types`, and `npm run browser-check`; the runner adds the automatic backend test/Checkstyle and frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. Backend tests, component tests, and the real-browser scenarios verify upload, list, preview, download, delete, authorization, cleanup, and validation.

## Acceptance criteria

1. The four attachment operations behave exactly as stated for `flights` and `maintenance`, enforce roles, readable targets, kinds, media types, filename and size rules, exact bytes, headers, pagination, ordering, audit entries, and standard error shapes. `attachment-rules`, `attachment-api`, and `attachment-contract` verify this.
2. Single-flight deletion, scoped flight replacement, and Backup Replace remove the correct attachments; Backup Merge preserves them; the backup and transfer formats exclude attachments and their statements are updated. `attachment-cleanup` verifies this.
3. The shared attachment section lists, previews, uploads, downloads, confirms deletion, handles pending/failure/stale states and focus, loads all pages, and hides manage controls when not permitted; the real-browser scenarios pass. `attachment-frontend` and `attachment-browser` verify this.
4. The migration, generated OpenAPI, tracked frontend types, specifications, and guides are complete and consistent; repeat generation and all stated checks pass; no unrelated behavior changes.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` may change only for attachment behavior, limits, authorization, cleanup, backup/transfer exclusion, and the guide sentences described in Scope and contract. Do not change unrelated product behavior, flight context fields, or existing transfer contracts except the documented attachment exclusion.
