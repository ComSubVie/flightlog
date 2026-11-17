# Feature-T14. Replace application data from JSON backups

## Intent

Allow ADMIN to explicitly preview and confirm a complete application-data replacement, without weakening the existing default merge behavior.

## Scope and contract

- Prerequisite: accepted Feature-T13 complete JSON merge. Extend the existing backup preview/import routes and ADMIN view with explicit `replace`; Merge remains the default.
- A confirmed replacement atomically reconciles the entire application business state represented by the uploaded version-1 snapshot: all users, assignments, images, histories, associations and typed historical targets, not merely the six seed collections. Imported keys and relationships remain correct if public numeric IDs change. Preserve source actors/timestamps, image bytes, password hashes, ordered cell readings and stored cycle totals without replaying charges or flights.
- Accept valid legacy six-array files for replacement as in the original Feature-T8 contract: absent extra collections mean explicitly empty, not preserved. Reject invalid versioned files rather than treating them as legacy. The resulting data must include at least one valid ADMIN account capable of login; last-administrator protection cannot be bypassed.
- Require a read-only preview bound to identity, file, mode and affected state, explicit separate destructive confirmation at commit, and transaction-time revalidation. Reject stale or altered previews as `409`, invalid input/missing confirmation as `400`, unauthenticated callers as `401`, and non-ADMIN callers as `403`, with no partial state or misleading success. Full replacement invalidates all pre-replacement sessions, including the current browser; it must not allow username/ID reuse to authenticate an old token as a restored account.
- The UI must explicitly warn about replacing accounts, credentials and all histories and about reauthentication, show affected counts, disable duplicate submissions, invalidate preview on changes, ignore stale responses/navigation, preserve choices on failure and require confirmation. On success refresh or redirect to login appropriately; restore focus when the session remains valid. Do not silently downgrade Replace to Merge.
- Preserve merge/legacy behavior, ordinary comment/audit restrictions, dev isolation, file limits and image-specific errors. Update the three SPECs, README, backend guidelines and ADMIN guide, and generated API annotations/types as applicable.

### Lesson provenance

None. Source: owner-requested split; original Feature-T8 full JSON replacement/session rules at Git revision `85b0b3a1dde2c4ce1baeafc8fac63f18bec34231`, path `harness/tickets/Feature-T8.md`.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths: `harness/plan.md`, `harness/tickets/Feature-T14.md`, `harness/tickets/done/Feature-T14.md`. Additional Orchestrator-closeout-only paths: None. Additional implementation paths: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `docs/user-guide-content/admin.md`, `frontend/tools/browser-check.mjs`.

## Mechanical checks (the Evaluator re-runs)

- `backup-replace-complete`: replace an isolated destination with a synthetic exported snapshot, including absent destination records, all associations, images, histories, old historical references and hashes. Verify exact inventories and typed relationships, original timestamps/bytes/cycle totals and restored login, allowing numeric ID changes only with correct remapping. Verify legacy replacement empties omitted extra collections.
- `backup-replace-atomic-security`: deny missing confirmation, absent valid ADMIN, invalid late records, stale file/state and non-ADMIN/unauthenticated callers, with no partial changes. Confirm preview makes no writes and every pre-replacement token fails even for reused usernames/IDs; restored ADMIN can authenticate. Keep ordinary merge and image-limit controls passing.
- `backup-replace-ui`: default Merge; preview exact Replace counts and warning; separate confirmation gates commit. Defer requests across file/mode changes/navigation and verify old responses cannot update current state. Test error preservation, no duplicate commit, reauthentication, actual browser keyboard Cancel with no request starts and focus restoration. Extend the configured synthetic `make user-guide` journey.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi` and review ignored OpenAPI. From `frontend/`, generate/review tracked API types, run `npm run typecheck`, `npm test`, `npm run build`, and the configured root browser journey. Format exactly changed Markdown and run `git diff --check`.

## One-time manual verification

Using two isolated synthetic instances, export a complete backup from one, preview Replace on the other as ADMIN, inspect the warning and counts, separately confirm, then reauthenticate with a restored account and verify visible state. Never use real credentials; report failed requests or unavailable setup.

## Acceptance criteria (the Evaluator judges)

1. Confirmed replacement atomically restores complete logical state and preserves a usable administrator, verified by `backup-replace-complete` and `backup-replace-atomic-security`.
2. Old sessions are invalidated and UI confirmation, preview, failure and cancellation states are correct, verified by `backup-replace-atomic-security`, `backup-replace-ui` and standard checks.
