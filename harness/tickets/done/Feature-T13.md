# Feature-T13. Merge complete JSON backups

## Intent

Extend administrator JSON import to merge version-1 complete backups, preserving credentials, histories and relationships without treating a merge as a destructive restore.

## Scope and contract

- Prerequisites: accepted Feature-T11 JSON export and Feature-T12 legacy merge. This ticket extends their existing routes and UI; it does not introduce replacement, which is Feature-T14.
- Accept the complete version-1 snapshot produced by Feature-T11 on `POST /api/data-transfers/backup/preview` and `/import`, with `mode=merge` default. Keep the legacy six-array input working. Reject unknown versions, malformed versioned files, contradictory credentials and invalid/missing required collections; never fall back to legacy parsing for malformed versioned input.
- For every collection in the version-1 schema, preserve all persisted fields, stable typed keys and complete associations, including hashes, exact normalized image bytes, guide/weight/connection fields, ordered cell readings, maintenance, comments, audits, source authors/timestamps and explicit historical-target metadata. Validate live targets by type/key and removed targets by explicit metadata, never by recycled numeric ID. Preserve valid historical flights after retirement or subsequent model/pilot disassociation without relaxing ordinary interactive flight rules.
- Merge matching kind/key records in place, create missing records, preserve records absent from the input, replace incoming complete relationship arrays, and leave existing public IDs and unrelated histories intact. Idempotently reimport identical snapshots without rehashing, duplicating records, relationships or source history. Reject ambiguous identities and unique username/registration conflicts as `409`, with no writes.
- Accept supported stored password hashes only as `passwordHash`, restore them exactly and reject corrupt hashes or simultaneous plaintext/hash fields. Preserve source history as source history, identify locally generated import audit evidence separately, and do not replay charges or increment cycles. Only this ADMIN snapshot operation may restore historical comments/audits; ordinary append-only/read-only endpoints remain unchanged.
- Preview is read-only and bound to identity, file, mode and affected state; commit revalidates the full resulting state and current authorization in one transaction. File/encoding/schema/value/size errors are `400`; missing authentication `401`; insufficient role `403`; stale previews and identity/unique conflicts `409`. Use sanitized diagnostics and standard `ApiErrorResponse`. Preserve 64 MiB transfer and 5 MiB image limits at the real HTTP boundary.
- Changed, replaced or deleted account identities, changed passwords and roles must not leave old tokens valid as another identity or with obsolete privileges. Require affected sessions/current browser to reauthenticate; unchanged accounts under merge retain normal behavior. Do not change the signing secret or import JWTs.
- Extend the ADMIN view to preview/merge exported snapshots as well as legacy files, showing non-secret counts, handling pending/stale requests, errors, focus, refresh and reauthentication. Do not offer Replace until Feature-T14. Update the three SPECs, README, backend guidelines and ADMIN guide to distinguish merge from unavailable replacement; regenerate/review API annotations, ignored OpenAPI and tracked frontend declarations.

### Lesson provenance

None. Source: owner-requested split; original Feature-T8 complete JSON and merge rules at Git revision `85b0b3a1dde2c4ce1baeafc8fac63f18bec34231`, path `harness/tickets/Feature-T8.md`.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths: `harness/plan.md`, `harness/tickets/Feature-T13.md`, `harness/tickets/done/Feature-T13.md`. Additional Orchestrator-closeout-only paths: None. Additional implementation paths: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `docs/user-guide-content/admin.md`, `frontend/tools/browser-check.mjs`.

## Mechanical checks (the Evaluator re-runs)

- `backup-merge-roundtrip`: export a test-owned synthetic dataset with every collection, image, Unicode/nulls, multiple cell readings, historical retired battery/removed association and source actors/timestamps; merge into an isolated destination, compare complete typed-key inventories, relationships, exact hashes/image bytes, timestamps and cycle totals, and verify restored logins. Include existing matching records and preserved absent data.
- `backup-merge-idempotence-and-history`: merge the same snapshot twice; matching IDs, hashes, source history, associations and audit counts are unchanged on the no-op. Verify explicit historical targets cannot bind to reused numeric IDs and ordinary comment/audit APIs retain their restrictions.
- `backup-merge-validation-session`: exercise invalid/corrupt hashes, contradictory credential fields, missing/unknown collections, duplicate keys, invalid images, dangling targets, conflicting names, stale previews and a late invalid record. Assert `400`/`409` and unchanged full state; verify ADMIN allowed, PILOT/VIEWER/unauthenticated denied, affected session invalidation and unchanged-account token preservation, plus 64 MiB and image-limit boundaries.
- `backup-merge-ui`: independently use the actual ADMIN preview/commit controls with synthetic downloads; confirm counts, errors, no duplicate submissions, stale response protection, successful refresh/focus and reauthentication. Legacy input remains functional and unsupported Replace is not offered. Extend the existing synthetic `make user-guide` journey.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi` and review ignored OpenAPI. From `frontend/`, generate/review tracked API types, run `npm run typecheck`, `npm test`, `npm run build`, and the configured root browser journey. Format exactly changed Markdown and run `git diff --check`.

## One-time manual verification

In an isolated synthetic ADMIN fixture with an existing user, pilot, model, flight, charge, comment and image created using supported UI, export a backup, change a visible value, preview and merge it, and verify the restored value and login behavior. Wait for dependent reads; report the exact failing request if setup or transfer cannot be reached.

## Acceptance criteria (the Evaluator judges)

1. Complete version-1 snapshots merge without losing or duplicating data, source history, keys, IDs, hashes or cycles, verified by `backup-merge-roundtrip` and `backup-merge-idempotence-and-history`.
2. Authorization, validation, atomicity, reauthentication and existing legacy/image/history behavior remain correct, verified by `backup-merge-validation-session` and the existing Feature-T12 regression suite.
3. UI, API contract and docs accurately describe supported merge behavior, verified by `backup-merge-ui` and standard checks.
