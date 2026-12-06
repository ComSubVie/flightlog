# Dev-T16. Add automatic database migrations

## Intent

The backend uses Hibernate to update the database schema at startup. This does not record schema history or manage ordered database changes. Use Flyway to apply versioned SQL migrations. Keep H2 for tests and local development. Use PostgreSQL in production.

## Scope and contract

- Replace Hibernate schema updates with versioned Flyway migrations under `backend/src/main/resources/db/migration/`. The first migration must match the current JPA entities, relationships, constraints, and indexes. Do not change product behavior or data rules.
- Run pending migrations automatically when the backend starts. Set Hibernate to validate the migrated schema. Do not use Hibernate to create or update tables.
- Keep H2 as the default database for tests and local development. Add a `production` Spring profile that uses PostgreSQL. Read its URL, username, and password from `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`. Do not add credentials to source files.
- Add the Flyway modules and PostgreSQL JDBC driver that Spring Boot 4.1 supports. Use versions managed by the project where available. Do not add a code generator or unrelated library.
- Add guidance to `backend/DEV-GUIDELINES.md` for creating the next migration. State that an applied migration is immutable and that later changes need a new migration.
- Keep the production profile name and datasource variables stable for Dev-T17, which will configure Docker Compose.
- Product-owner decision on 2026-12-06: allow `dev,production` for testing. Development seed components may seed the selected PostgreSQL database when both profiles are active. The owner gave synthetic or disposable PostgreSQL as the intended test case and said this should support testing the production system with seeded data. Do not use real or private production data.
- Do not add or change Docker Compose services in this ticket. Do not change API behavior, API contracts, or frontend code.
- Complete Dev-T14 and Dev-T15 before starting this ticket. Dev-T14 rewrites the backend guidelines, and both tickets change the scope gate.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T16.md`
- `harness/tickets/done/Dev-T16.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/build.gradle`
- `backend/DEV-GUIDELINES.md`

The gate already permits `harness/gates/commit-scope.java`. Keep every existing declaration and rule.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `migration-fresh-database`: start the Spring application with an empty H2 database. Confirm that Flyway applies every migration and Hibernate validates the resulting schema.
- `migration-data-preservation`: apply a later test migration to a database with representative records and relationships. Confirm that the migration preserves their values and links.
- `migration-production-configuration`: confirm that the production profile uses PostgreSQL settings from the named environment variables and does not fall back to H2 when a required value is missing.
- `migration-gate-exact-path`: run `java harness/gates/commit-scope.java --self-test`. Confirm that `backend/build.gradle` is accepted only when declared. Confirm that `backend/build.gradle.kts` and another undeclared sibling path remain rejected. Keep all existing scope-gate tests passing.

Standard project checks:

- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- From the repository root, run `java harness/gates/commit-scope.java --self-test`.
- This ticket does not change API annotations. Do not generate OpenAPI or frontend types.
- For the Markdown change, run `make -o install format-markdown FILES="backend/DEV-GUIDELINES.md"` from the repository root before commit. Then run `git diff --check`.

## One-time manual verification

- Start a disposable local PostgreSQL database with synthetic credentials. Start the backend with the `production` profile and the three datasource variables. Confirm that startup completes and Flyway records the applied migrations. Stop the disposable database after the check.

## Acceptance criteria (the Evaluator judges)

- A fresh H2 database receives all Flyway migrations at startup. Hibernate validates the resulting schema and does not create or update tables.
- A later migration preserves representative stored values and relationships. The automated `migration-data-preservation` check proves this result.
- Local development and tests use H2. The `production` profile connects to PostgreSQL through the named environment variables and fails clearly when required values are missing.
- The production profile starts against a real disposable PostgreSQL database, and Flyway records the migrations. The manual check records the result.
- The scope gate allows only the declared `backend/build.gradle` path. Its exact-path self-test and all existing self-tests pass.
- The developer guidelines explain how to add a migration. Backend tests, Checkstyle, Markdown formatting, and `git diff --check` pass. No Compose, API, or frontend changes are included.

## Optional: Specification changes

None.
