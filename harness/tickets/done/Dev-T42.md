# Dev-T42. Correct H2-only image storage wording in the backend specification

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

The backend specification says accepted pilot and model images are stored in H2. For local development and tests, the default configuration uses H2 and sets the Flyway `image_type` placeholder to `blob`. Docker Compose runs the `production` profile with PostgreSQL and sets the Flyway `image_type` placeholder to `oid`. Correct the stale data-store wording without changing the image limits, normalization rules, API behavior, or any other requirement.

### Source

Source: Run `Compliance-01-20261220-1915`, report `## Findings` entry 2, at revision `ffe712c42aded528dbe70d2ed0a85444458da65f`: `backend/SPEC.md:35` says "only normalized bytes are stored in H2."; `backend/SPEC.md:43` says "only normalized bytes are stored in H2.". Repository facts: `compose.yaml:10-17` defines the PostgreSQL `database` service; `compose.yaml:31-35` sets `SPRING_PROFILES_ACTIVE: production` and a PostgreSQL datasource URL; `backend/src/main/resources/application-production.yml:1-11` configures `org.postgresql.Driver`, `PostgreSQLDialect`, and `image_type: oid`; `backend/src/main/resources/application.yml:4-16` configures local H2 with `image_type: blob`; `README.md:24` states that tests and `make run-dev` use H2 instead of the Compose PostgreSQL database.

## Scope and contract

- Update only the data-store wording in the two image-storage bullets at `backend/SPEC.md:35` and `backend/SPEC.md:43`. Keep the rest of each bullet unchanged.
- Replace the H2-only wording with wording that says normalized image bytes are stored in the configured application database. The wording must be accurate for local H2 and the production PostgreSQL profile.
- Keep the 5 MiB limit, JPEG/PNG validation, 4096-pixel dimension and 16-megapixel limits, 512-by-512 PNG normalization, aspect-ratio preservation, placeholder/default image rules, audit behavior, and all other requirements unchanged.
- Do not change `docs/SPEC.md`, `frontend/SPEC.md`, developer guides, `README.md`, application code, migrations, configuration, API annotations, or generated contracts. Treat `compose.yaml`, `backend/src/main/resources/application-production.yml`, `backend/src/main/resources/application.yml`, and `README.md` as review-only references.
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

- Documentation-only change: no backend or frontend application builds or tests apply, and no harness gate self-test applies because no gate, role, template, or plan file changes.
- Review the `backend/SPEC.md` diff against the run baseline. Confirm that only the data-store wording in the two image-storage bullets at baseline lines 35 and 43 changed, and that the limits, validation, normalization, placeholder/default rules, audit behavior, and all other text match the baseline.
- Compare the corrected statements with the review-only files `compose.yaml`, `backend/src/main/resources/application-production.yml`, `backend/src/main/resources/application.yml`, and `README.md`. Confirm consistency with the unchanged `docs/SPEC.md` and `frontend/SPEC.md`. Do not edit those files.
- Confirm `backend/SPEC.md` contains no statement that image bytes are stored only in H2.
- Confirm the implementation commit changes only `backend/SPEC.md`.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="backend/SPEC.md"` from the repository root. Review the exact changed-file list and run `git diff --check` and `git diff --cached --check`. If the formatter executable is missing, restore frontend dependencies and report the restoration separately from formatting.

## One-time manual verification

None. The specification text is checked against the tracked configuration files.

## Acceptance criteria

- `backend/SPEC.md` no longer states that normalized model or pilot image bytes are stored only in H2.
- Compared with the baseline `backend/SPEC.md`, only the data-store wording in the two image-storage bullets at baseline lines 35 and 43 changes. The corrected wording describes storage in the configured application database accurately for local H2 and the production PostgreSQL profile. The 5 MiB limit, JPEG/PNG validation, 4096-pixel dimension and 16-megapixel limits, 512-by-512 PNG normalization, aspect-ratio preservation, placeholder/default image rules, audit behavior, and all other requirements remain unchanged.
- No other specification, developer guide, `README.md`, application code, configuration, migration, API annotation, or generated contract changes, and the implementation commit changes only `backend/SPEC.md`.
- Markdown is formatted and `git diff --check` passes.

## Optional: Specification changes

`backend/SPEC.md` may change only for the two stale data-store statements named in Scope and contract. Keep `docs/SPEC.md` and `frontend/SPEC.md` unchanged, and verify the corrected backend statement stays consistent with both.
