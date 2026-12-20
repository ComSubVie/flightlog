# Dev-T42. Correct H2-only image storage wording in the backend specification

Draft from Compliance-01-20261220-1915: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["backend/SPEC.md"],
  "checks": []
}
```

## Intent

The backend specification says accepted pilot and model images are stored in H2. The application uses H2 for local development and tests, but Docker Compose runs the `production` profile with PostgreSQL and applies the `image_type: oid` migration placeholder. Correct the stale data-store name without changing the image limits, normalization rules, API behavior, or any other requirement.

### Source

Source: Run `Compliance-01-20261220-1915`, report `## Findings` entry 2, at revision `ffe712c42aded528dbe70d2ed0a85444458da65f`: `backend/SPEC.md:35` says "only normalized bytes are stored in H2."; `backend/SPEC.md:43` says "only normalized bytes are stored in H2.". Repository facts: `compose.yaml:10-17` defines the PostgreSQL `database` service; `compose.yaml:31-35` sets `SPRING_PROFILES_ACTIVE: production` and a PostgreSQL datasource URL; `backend/src/main/resources/application-production.yml:1-11` configures `org.postgresql.Driver`, `PostgreSQLDialect`, and `image_type: oid`; `backend/src/main/resources/application.yml:4-16` configures local H2 with `image_type: blob`; `README.md:24` states that tests and `make run-dev` use H2 instead of the Compose PostgreSQL database.

## Scope and contract

- Update only the two stale data-store statements at `backend/SPEC.md:35` and `backend/SPEC.md:43`, replacing the H2-only wording with wording that describes the application database accurately for both local H2 and production PostgreSQL.
- Keep the 5 MiB limit, JPEG/PNG validation, 4096-pixel dimension and 16-megapixel limits, 512-by-512 PNG normalization, aspect-ratio preservation, placeholder/default image rules, audit behavior, and all other requirements unchanged.
- Do not change `docs/SPEC.md`, `frontend/SPEC.md`, developer guides, application code, migrations, configuration, API annotations, or generated contracts.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T42.md`
- `harness/tickets/done/Dev-T42.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/SPEC.md`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes one specification file only and has no application behavior change.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests apply.
- Review `backend/SPEC.md` for any remaining statement that stores images only in H2 and confirm the corrected text matches `compose.yaml`, `backend/src/main/resources/application-production.yml`, `backend/src/main/resources/application.yml`, and `README.md`.
- Confirm all other image requirements and the rest of `backend/SPEC.md` remain unchanged.
- Before committing Markdown, run `make -o install format-markdown FILES="backend/SPEC.md"` from the repository root, review the changed files, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. The specification text is checked against the tracked configuration files.

## Acceptance criteria

- `backend/SPEC.md` no longer states that normalized model or pilot image bytes are stored only in H2.
- The corrected wording accurately covers the configured application database and preserves every existing image requirement.
- No other specification, document, code, configuration, migration, or generated file changes.
- Markdown is formatted and `git diff --check` passes.

## Optional: Specification changes

`backend/SPEC.md` may change only for the two stale data-store statements named in Scope and contract. Keep `docs/SPEC.md` and `frontend/SPEC.md` unchanged, and verify the corrected backend statement stays consistent with both.
