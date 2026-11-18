# Feature-T12. Merge legacy JSON seed files

## Intent

Allow ADMIN to preview and merge the existing six-array legacy seed format into a running application. The existing dev-profile import remains a separate fresh-database startup path.

## Scope and contract

- Prerequisite: accepted Feature-T10 durable identities. Feature-T11 JSON export is not required: this ticket accepts independently authored legacy seed files. Complete version-1 backups and destructive replacement belong to later tickets; reject them explicitly until supported rather than presenting them as accepted.
- Add ADMIN-only multipart `POST /api/data-transfers/backup/preview` and `POST /api/data-transfers/backup/import` with `file`, `mode` default `merge`, and required preview token on import. For this increment support legacy, unversioned six-array seed JSON and `merge` only; reject `replace` and versioned input with sanitized `400`. Preserve the existing seed's file-local keys, required fields and validation rules described in `backend/DEV-GUIDELINES.md`.
- Preview is read-only and returns non-secret exact create/update/no-op counts and a token bound to authenticated identity, file bytes, mode and affected state. At commit revalidate authorization, file, state and complete proposed resulting state transactionally. Mismatched or stale previews and unique identity conflicts yield `409`; malformed input/limits yield `400`, missing authentication `401`, insufficient role `403`, all using `ApiErrorResponse`. No placeholder, data, hash or audit write occurs during preview or failed commit.
- Match collection kind and stable key, update matching records without changing public IDs, create missing records and preserve absent records and unrelated histories. Incoming complete manager/model-pilot/flight-battery arrays replace their matching arrays without duplication. Resolve keys against input and existing state; reject duplicate keys, unknown fields, invalid values, dangling references and different keys conflicting with unique username/registration. Never guess by name.
- Accept only valid legacy plaintext passwords for input, enforce existing registration and 72 UTF-8-byte rules, use the configured password encoder, and compare unchanged plaintext with the existing hash before encoding so repeat imports are true no-ops. Never return or log plaintext passwords. Actual modifications create local audit evidence. Changed/deleted account identity, password or role must not retain an unsafe old token; unchanged accounts retain normal session behavior and any affected current browser is prompted to reauthenticate.
- Do not import image/history arrays or remove absent data in this increment. Existing dev-profile startup, legacy seed fixture and default-profile bootstrap must remain unchanged; reuse/extract validation where appropriate rather than duplicating all domain validation. File limit is 64 MiB inclusive; preserve the image upload 5 MiB boundary and image-specific errors.
- Provide ADMIN-only `/data-transfer` import controls for legacy JSON using Merge and a validated preview; if Feature-T11 has not landed, this view must still function independently without a broken export action. Do not offer Replace or promise complete-backup support yet. Prevent duplicate requests, invalidate preview on file/identity change, ignore stale responses/navigation, preserve valid choices on error, and restore focus/refresh authoritative views on success; handle reauthentication explicitly. Update SPECs, README, backend guidelines and ADMIN guide to describe the actual supported increment.

### Lesson provenance

None. Source: owner-requested split; original Feature-T8 legacy/merge, preview and credential rules at Git revision `85b0b3a1dde2c4ce1baeafc8fac63f18bec34231`, path `harness/tickets/Feature-T8.md`.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths: `harness/plan.md`, `harness/tickets/Feature-T12.md`, `harness/tickets/done/Feature-T12.md`. Additional Orchestrator-closeout-only paths: None. Additional implementation paths: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `docs/user-guide-content/admin.md`, `frontend/tools/browser-check.mjs`.

## Mechanical checks (the Evaluator re-runs)

- `legacy-merge-upsert`: use a synthetic legacy file with reordered records and equal names/different keys; assert exact complete relationships, matching IDs, create/update/no-op counts, preserved absent records and histories. Repeat it and verify unchanged password hashes and no duplicate associations/audit events.
- `legacy-merge-validation-and-preview`: cover invalid password bytes, unknown fields, duplicate keys, dangling references, unique conflicts, unsupported version/replace and valid-then-invalid records. Verify sanitized statuses, no preview/failed-import writes, file/state/token binding, stale conflict and inclusive 64 MiB HTTP limit while existing 5 MiB image behavior remains.
- `legacy-merge-authorization-and-session`: ADMIN succeeds; PILOT/VIEWER and unauthenticated callers cannot preview/import. Verify affected identity/password/role tokens cannot retain unsafe access, unchanged-account tokens remain valid, and restored credentials work.
- `legacy-merge-ui`: use real browser keyboard input to preview/commit and cancel with settled prerequisites; no request starts across cancel, focus returns to the invoker, failed requests retain choices, and stale responses after file change or navigation are ignored. Verify the supported legacy-only description and any required reauthentication. Extend the existing synthetic `make user-guide` journey.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi` and review ignored OpenAPI. From `frontend/`, generate/review API types, run `npm run typecheck`, `npm test`, `npm run build`, and the configured root browser journey. Format exactly changed Markdown and run `git diff --check`.

## One-time manual verification

With an isolated synthetic ADMIN browser fixture and a synthetic six-array file, open `/data-transfer`, choose the file, preview and merge, then verify visible updated data and login behavior. Exercise invalid-file handling and Cancel with focus restoration. Report failed requests or unavailable prerequisites rather than manipulating component internals.

## Acceptance criteria (the Evaluator judges)

1. Legacy seed merge is durable-key based, atomic, idempotent and preserves the existing dev profile, verified by `legacy-merge-upsert` and `legacy-merge-validation-and-preview`.
2. Preview, authorization, credentials and session behavior meet the contract without exposing secrets, verified by `legacy-merge-validation-and-preview` and `legacy-merge-authorization-and-session`.
3. ADMIN can use the accessible legacy-only UI without implying unsupported modes; checks and documentation are accurate, verified by `legacy-merge-ui` and standard checks.
