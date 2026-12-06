# Dev-T17. Deploy FlightLog with PostgreSQL in Compose

## Intent

The root `compose.yaml` starts the frontend and backend, but it does not start a database. The backend uses in-memory H2 by default. Add a Compose deployment that uses PostgreSQL and keeps its data across container restarts.

## Scope and contract

- Update the root `compose.yaml` to start the existing frontend and backend services with a PostgreSQL service named `database`.
- Configure the backend to use the `production` profile and the datasource variables defined by Dev-T16. Set the database host to the Compose service name `database`. Do not use `localhost` for this connection.
- Pin the PostgreSQL image to a supported major version. Do not use the `latest` tag.
- Read the PostgreSQL database name, user, and password from environment variables. Add example values to `.env.example`. Do not place real credentials in tracked files.
- Add a named volume for PostgreSQL data. Do not publish the database port to the host. Keep the existing configurable frontend port.
- Add a PostgreSQL health check. Start the backend only after PostgreSQL is healthy. Start the frontend only after the backend is healthy.
- Update `README.md` with the Compose setup and run steps. Explain that Compose uses PostgreSQL, while tests and `make run-dev` use H2.
- Preserve the existing frontend-to-backend route through Nginx. Do not change application code, schema migrations, API behavior, or frontend behavior.
- Product-owner decision on 2026-12-06: authorize a bounded fix to `backend/Dockerfile`. The missing build-image blocker may be resolved by changing only that Dockerfile. Do not change the frontend Dockerfile or application behavior unless a later owner decision explicitly authorizes it.
- Complete Dev-T16 before starting this ticket. This ticket uses its `production` profile and automatic database migrations.
- The owner approved adding the exact paths `compose.yaml` and `backend/Dockerfile` to the scope gate. Add positive and negative self-tests for these declarations. Keep the gate's other rules and declarations unchanged.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T17.md`
- `harness/tickets/done/Dev-T17.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `compose.yaml`
- `.env.example`
- `README.md`
- `backend/Dockerfile`
- `backend/Dockerfile`

The gate already permits `harness/gates/commit-scope.java`. Keep all existing declarations.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `compose-exact-path-gate`: run `java harness/gates/commit-scope.java --self-test`. Make sure that `compose.yaml` passes only when declared. Make sure that `compose.override.yaml`, `compose.prod.yaml`, and directory or wildcard declarations remain rejected. Keep existing gate tests passing.
- `compose-config-validity`: run `docker compose --env-file .env.example config --quiet`. Make sure that Compose accepts the configuration.

Standard project checks:

- From the repository root, run `docker compose --env-file .env.example config --quiet`.
- From the repository root, run `java harness/gates/commit-scope.java --self-test`.
- `docker compose up --build` runs the existing image builds and their checks. Do not add separate application build steps or generate OpenAPI types.
- Before commit, run `make -o install format-markdown FILES="README.md"` from the repository root. Then run `git diff --check`.

## One-time manual verification

1. If `.env` does not exist, copy `.env.example` to `.env`.
2. If `.env` exists, keep its values and add only missing variables.
3. Replace every example password and secret in `.env` with local values.
4. Run `docker compose up --build -d`.
5. Run `docker compose ps`. Make sure that PostgreSQL and the backend report healthy.
6. Open the frontend on the port set by `FLIGHTLOG_PORT`. Make sure that the application loads.
7. Sign in with the bootstrap ADMIN credentials from `.env`.
8. Open `/airfields` and select **Add Airfield**.
9. Enter a unique synthetic name and valid coordinates.
10. Select **Save airfield**. Make sure that the new record appears.
11. Read the Flyway history from PostgreSQL with `docker compose exec database sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "select version from flyway_schema_history order by installed_rank"'`. Record the result.
12. Run `docker compose down` without `-v`.
13. Run `docker compose up -d`.
14. Open `/airfields` again and sign in if needed. Make sure that the synthetic airfield remains.
15. Read the Flyway history again. Make sure that it matches step 11 and the backend did not reapply a recorded migration.
16. Review `compose.yaml` as the `compose-deployment-review`. Make sure that it uses a pinned PostgreSQL image, a private database port, and a named data volume.
17. Run `git check-ignore -q .env` as the `compose-secret-boundary` check.
18. Review changes to `compose.yaml`, `.env.example`, and `README.md`. Make sure that they contain no real credentials.
19. Run `make run-dev`.
20. Make sure that local development still uses H2.
21. Press Ctrl+C to stop `make run-dev`.
22. Run `docker compose down` without `-v` to stop the Compose services.

## Acceptance criteria (the Evaluator judges)

- The root Compose configuration starts the frontend, backend, and PostgreSQL services. It starts the backend after PostgreSQL becomes healthy and starts the frontend after the backend becomes healthy.
- The backend uses the `production` profile and connects to the PostgreSQL service by its Compose service name. The database uses a pinned supported image, a private Compose-network port, and a named persistent volume.
- The manual restart test shows that PostgreSQL retains an application record and its migration history. It also shows that the backend starts without reapplying a recorded migration.
- Compose uses PostgreSQL. Backend tests and `make run-dev` continue to use H2. `README.md` explains these two modes.
- The `compose-deployment-review` manual check confirms the pinned image, private database port, and named volume.
- The `.env` file stays ignored. Tracked example files contain no real credentials. The manual `compose-secret-boundary` check passes.
- The scope gate adds exactly `compose.yaml` as a declarable path. It rejects `compose.override.yaml`, `compose.prod.yaml`, directory paths, and wildcard declarations. All existing scope-gate tests pass.
- The Compose configuration check, Markdown formatting, and `git diff --check` pass. No application, API, or frontend behavior changes are included.

## Optional: Specification changes

None.
