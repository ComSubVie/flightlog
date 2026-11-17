# Feature-T11. Export complete administrator JSON backups

## Intent

Let an administrator download a coherent versioned JSON snapshot containing all supported business data and histories, without requiring an import operation to exist yet.

## Scope and contract

- Prerequisite: accepted Feature-T10 durable identities. Export is independently usable and must not imply that restore is already available. Future full JSON import and replacement are separate tickets.
- Add `GET /api/data-transfers/backup`, ADMIN only, returning `200` with `application/json`, a safe attachment filename and `Cache-Control: no-store`; missing/invalid authentication remains JSON `401` and PILOT/VIEWER remain JSON `403` regardless of `Accept`. Only an otherwise-valid ADMIN request whose `Accept` does not permit the emitted parameter-free `application/json` receives a bodyless `406 Not Acceptable`. Fail explicitly rather than returning an incomplete or oversized file. The 64 MiB limit is inclusive.
- Define and document version 1 as a flat object with `formatVersion: 1` and always-present arrays `users`, `pilots`, `models`, `batteries`, `airfields`, `flights`, `charges`, `maintenanceEntries`, `modelImages`, `comments`, `auditEntries` and `historicalTargets`, including empty arrays. Reference records by typed stable keys, not numeric IDs. Historical-target metadata must distinguish legitimately removed typed targets from live targets; at this stage it may be empty when none exist, but must support retained targets introduced later.
- Include all persisted values and complete associations named in the original Feature-T8 **Complete JSON backup and restore** section, including Feature-T6 guide, weight and connection fields, ordered cell readings, exact stored normalized image bytes as base64, source actors/timestamps and stored `passwordHash`. Never include plaintext passwords, signing secrets, JWTs, runtime settings, internal versions or sequences. Defaults derived from model type need not be embedded. Preserve historical flights with retired batteries or later-removed model/pilot associations.
- Produce a coherent complete snapshot across every page and nested history, using consistent transactional reads or explicitly fail on inconsistency; do not treat independent sampled pages as a valid snapshot. Normal CRUD collections remain paginated.
- Add an ADMIN-only authenticated `/data-transfer` view/navigation with JSON export and an explicit warning that the download contains sensitive password hashes and private history. Other roles must not see the view/action and direct API calls remain forbidden. Do not present an import control before its endpoint exists. Use the existing shared HTTP/auth helpers and generated types.
- Update shared/backend/frontend SPECs and ADMIN guide for export only, and README/backend guidelines with the complete versioned schema and sensitive-file handling. Do not promise import, session restoration or replacement until the relevant follow-up is delivered. Regenerate and review ignored OpenAPI and tracked frontend declarations after API annotation changes.

### Product-owner decision — 2026-11-17

- Asked “Response to an unacceptable Accept header,” with “Allow a bodyless 406 for this endpoint (recommended: respects Accept)” versus requiring JSON; the owner answered exactly `bodyless`.
- For `GET /api/data-transfers/backup` only, an unacceptable `Accept` header returns `406 Not Acceptable` with no response body. This decision defines no other endpoint's unacceptable-`Accept` behavior and authorizes no other error-status or error-body policy; all other requirements and existing status/error-body rules remain unchanged.

### Lesson provenance

None. Source: owner-requested split; original Feature-T8 snapshot contract at Git revision `85b0b3a1dde2c4ce1baeafc8fac63f18bec34231`, path `harness/tickets/Feature-T8.md`.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths: `harness/plan.md`, `harness/tickets/Feature-T11.md`, `harness/tickets/done/Feature-T11.md`. Additional Orchestrator-closeout-only paths: None. Additional implementation paths: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `docs/user-guide-content/admin.md`, `frontend/tools/browser-check.mjs`, `frontend/tools/user-guide.node-test.mjs`.

## Mechanical checks (the Evaluator re-runs)

- `backup-export-inventory`: synthetic records cover every collection and association, empty arrays, Unicode, nulls, image bytes, ordered voltages/resistances, exact hashes/source history, retired batteries and removed associations; compare test-owned complete inventories and relationships by stable key without normalizing history timestamps.
- `backup-export-snapshot-and-limits`: exceed the normal maximum page size and include nested multi-page histories; assert exact completeness. Controlled concurrent writes yield a coherent snapshot or explicit failure, never a partial success. Verify inclusive 64 MiB boundary and explicit oversized failure.
- `backup-export-security-contract`: ADMIN succeeds; PILOT/VIEWER and unauthenticated callers fail with declared statuses; inspect output structurally for forbidden credential/token/config fields and required complete arrays. Assert attachment, no-store, media type and OpenAPI schemas. Keep Accept negotiation in an explicit, independently test-owned parameterized matrix of literal request headers and expected outcomes (never derive expectations from production negotiation code). For an otherwise-valid ADMIN, assert:

  | `Accept` header | Expected result |
  | --- | --- |
  | Absent | `200` with `application/json` |
  | `application/json` | `200` with `application/json` |
  | `application/json;q=0.7` | `200` with `application/json` |
  | `*/*` | `200` with `application/json` |
  | `application/*` | `200` with `application/json` |
  | `application/json;q=0.7, */*;q=0` | `200` with `application/json` (the more-specific positive-quality range controls) |
  | `application/json;q=0, */*;q=1` | Bodyless `406` (the more-specific exclusion controls) |
  | `text/plain` | Bodyless `406` |
  | `application/json;profile="https://example.test/other"` | Bodyless `406` |
  | `application/json;profile="https://example.test/other";q=1, application/json;q=0` | Bodyless `406` |
  | `application/json;q=1.5` | Bodyless `406` |
  | `application/json;q=not-a-number` | Bodyless `406` |

  For every `406`, assert an empty body, no response content type and no partial backup; for each `200`, assert `application/json`, with the existing complete-inventory success assertion retained. The authentication/role precedence matrix sends missing-bearer and invalid-bearer requests, plus PILOT and VIEWER requests, with `application/json`, `text/plain` and both parameter-constrained profile values above: authentication failures remain JSON `401`, role failures remain JSON `403`, and none becomes `406`. Also retain a regression that other endpoint Accept behavior is unchanged.

- `backup-export-ui`: synthetic ADMIN sees the warning and saves an actual JSON download with expected filename/content; PILOT/VIEWER cannot see or access the view. Exercise loading/error and navigation while a request is pending without stale success. Extend the configured real-Chrome `make user-guide` journey.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain` and `./gradlew generateOpenApi`; review ignored `contracts/openapi.yaml`. From `frontend/`, run `npm run api:types`, review the tracked declaration diff, then `npm run typecheck`, `npm test`, and `npm run build`. Format exactly changed Markdown sources and run `git diff --check`.

## One-time manual verification

Implementor uses isolated synthetic ADMIN/PILOT/VIEWER browser fixtures. Create needed linked data through existing UI, wait for required reads, open `/data-transfer` as ADMIN, download and inspect a saved JSON file without retaining credentials in evidence, and confirm the warning. Confirm non-admin controls are absent. Report an actual failed request or missing prerequisite rather than bypassing the UI.

## Acceptance criteria (the Evaluator judges)

1. ADMIN receives a complete coherent version-1 snapshot with all required fields and safe handling, including later-page and historical data, verified by `backup-export-inventory`, `backup-export-snapshot-and-limits` and `backup-export-security-contract`.
2. Role-correct accessible export UI, generated contract and documentation are accurate without implying restore availability, verified by `backup-export-ui`, `backup-export-security-contract` and standard checks.
3. Only an otherwise-valid ADMIN request to `GET /api/data-transfers/backup` whose `Accept` does not permit the emitted parameter-free `application/json` receives a bodyless `406 Not Acceptable`; missing/invalid authentication remains JSON `401`, PILOT/VIEWER remain JSON `403` regardless of `Accept`, and other endpoint behavior is unchanged, verified by `backup-export-security-contract`.
