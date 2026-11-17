# Feature-T10. Establish durable transfer identities

## Intent

Give existing and new business records durable transfer keys before adding import/export operations, without changing public numeric IDs or exposing credentials.

## Scope and contract

- Prerequisites: none beyond the accepted Feature-T7 baseline. This ticket is independent of the later transfer routes and UI. Feature-T8 is the final cross-feature integration ticket, not a prerequisite.
- Inventory all persisted business collections needed by the original Feature-T8 version-1 backup contract: users, pilots, models, batteries, airfields, flights, charges, maintenance entries, custom model images, comments, audit entries and retained typed historical targets. Give each transferable logical record a stable nonblank string key of 1–80 characters, unique within its collection and independent of names, row order and public numeric IDs. Represent custom images and historical targets consistently even when their storage is not a standalone entity; do not fabricate historical records.
- Assign identities to existing persisted records and records subsequently created by every ordinary API and dev-seed path. Persist and backfill them safely and idempotently across restarts without changing public IDs, business values, associations, hashes, histories or cycle counts. Preserve each supplied file-local key when the existing six-array dev seed is imported. Detect and report duplicate/ambiguous transfer keys rather than silently colliding.
- Preserve the opt-in dev profile's fresh process-isolated H2 behavior, six-array schema, plaintext-password validation, strict atomic rejection and existing invocation. Do not edit the owner's `backend/src/main/resources/dev/seed.json` or unrelated fixtures. The existing dev importer is prior art, not a production import endpoint.
- No public transfer endpoint, transfer UI, snapshot format, deletion or credential/session policy change is required here. Use the existing Java/Spring/JPA toolchain only. Internal changes must not expose keys in unrelated existing API DTOs or generated contract unless independently required by an existing API.
- The unmerged `Feature-T8` branch commit `3cccbe0dc32938eff14720498dcd539041760a4f` contains an identity implementation mixed with flight-export work. Selectively adapt relevant code and tests if useful; do not cherry-pick the whole mixed commit or the failed closeout, or assume its single-pilot backfill test proves this ticket.

### Lesson provenance

None. Source: the owner's request to split Feature-T8; the pre-split contract is available at Git revision `85b0b3a1dde2c4ce1baeafc8fac63f18bec34231`, path `harness/tickets/Feature-T8.md`.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths: `harness/plan.md`, `harness/tickets/Feature-T10.md`, and `harness/tickets/done/Feature-T10.md`. Additional Orchestrator-closeout-only paths: None. Additional implementation paths: None; backend source and reusable tests use the built-in source prefix.

## Mechanical checks (the Evaluator re-runs)

- `transfer-key-backfill-restart`: start from synthetic persisted records predating the new identity field, covering every independently persisted collection; assert unique nonblank keys, unchanged numeric IDs and business state, stable keys after restart, and repeatable no-op backfill. Exercise representative API-created records after the upgrade; use a controlled persistence integration test where no public key API exists, plus ordinary public API preservation checks.
- `transfer-key-seed-isolation`: use synthetic six-array inputs with multiple keys, verify exact preserved keys and complete relationships, fresh opt-in dev profile/isolation, invalid duplicate key and dangling reference rejection with no partial state, and inactive-profile behavior. Do not read real credentials or alter the owner's seed.
- `transfer-key-existing-behavior`: exercise ordinary users, models, flights, charge histories and image behavior through existing public APIs before and after the identity change, including stable IDs and cycle totals; verify no new transfer endpoint or unrelated DTO field appears.
- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`. If API annotations unexpectedly need change, stop for scope clarification rather than silently altering the public contract.

## One-time manual verification

None; the persistence/restart and public-surface automated cases cover the required behavior.

## Acceptance criteria (the Evaluator judges)

1. Existing, API-created and seed-created transferable records have durable, per-collection unique keys with exact dev-seed key preservation, verified by `transfer-key-backfill-restart` and `transfer-key-seed-isolation`.
2. Existing public IDs, data, histories, dev isolation and ordinary APIs remain unchanged against the implementation-entry baseline, verified by `transfer-key-existing-behavior` and the standard checks.
