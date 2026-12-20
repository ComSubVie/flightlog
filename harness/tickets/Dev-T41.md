# Dev-T41. Align architecture views with the production PostgreSQL database

Draft from Compliance-01-20261220-1915: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["docs/architecture.md"],
  "checks": []
}
```

## Intent

FlightLog now deploys with PostgreSQL in Docker Compose and runs the backend with the `production` profile. `docs/architecture.md` still describes H2 as the database inside the Compose backend, says H2 is not a separate Compose service, and shows H2 in both backend diagrams. Readers of the architecture page therefore learn the wrong running parts and data store. Update the architecture prose and Mermaid diagrams to match the current runtime configuration while keeping the local-development H2 view accurate.

### Source

Source: Run `Compliance-01-20261220-1915`, report `## Findings` entry 1, at revision `ffe712c42aded528dbe70d2ed0a85444458da65f`: `docs/architecture.md:32` says "H2 is an in-memory database inside each backend runtime, not a separate Compose service."; `docs/architecture.md:40-47` shows the Compose backend with `H2[("H2 in-memory database")]` and `API -->|JPA reads and writes| H2`; `docs/architecture.md:124` says "H2 runs inside the backend, as shown by application.yml and the H2 runtime dependency."; `docs/architecture.md:137` and `docs/architecture.md:150` show the same H2 node and query edge. Repository facts: `compose.yaml:10-17` defines a separate `database` service with `image: postgres:19-alpine` and volume `postgres19-data`; `compose.yaml:31-35` sets the backend to `SPRING_PROFILES_ACTIVE: production` and `SPRING_DATASOURCE_URL: jdbc:postgresql://database:5432/${POSTGRES_DB}`; `backend/src/main/resources/application-production.yml:1-11` configures `org.postgresql.Driver`, `PostgreSQLDialect`, and `image_type: oid`; `backend/src/main/resources/application.yml:4-16` keeps H2 and `image_type: blob` for local development; `README.md:18` and `README.md:24` state that Compose uses PostgreSQL while tests and `make run-dev` use in-memory H2.

## Scope and contract

- Update only `docs/architecture.md` so its Containers section, backend-components section, and their Mermaid diagrams match the current runtime configuration. Do not change application code, `compose.yaml`, `application.yml`, `application-production.yml`, README files, or SPEC files.
- In the Containers prose and diagram, show the Docker Compose `database` service with PostgreSQL, the backend container using the production profile and connecting to that PostgreSQL service, and keep the local-development Vite/Spring Boot/H2 path accurate. Update the linked configuration list to include `application-production.yml` and keep existing relative links valid.
- In the Backend components prose and diagram, replace the H2-only data store description with the configured data store shown for production and local development, and keep the rest of the component flow unchanged.
- Preserve the System context and Frontend components sections and the direct-browser and user-initiated external-interaction statements. Do not add external services or server-side integrations.
- Keep Mermaid syntax valid and the prose consistent with `compose.yaml`, `backend/src/main/resources/application-production.yml`, `backend/src/main/resources/application.yml`, `backend/DEV-GUIDELINES.md`, and `README.md`. Do not describe H2 as the Compose database.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T41.md`
- `harness/tickets/done/Dev-T41.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/architecture.md`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes architecture documentation only and has no application behavior change.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests apply.
- Review the changed `docs/architecture.md` sections against `compose.yaml`, `backend/src/main/resources/application-production.yml`, `backend/src/main/resources/application.yml`, and `README.md`. Confirm no statement describes H2 as the Compose database and no statement contradicts the PostgreSQL production service.
- Confirm every relative Markdown link in `docs/architecture.md` resolves and the Mermaid diagrams remain well formed.
- Before committing Markdown, run `make -o install format-markdown FILES="docs/architecture.md"` from the repository root, review the changed files, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. The architecture document is checked against the tracked configuration files.

## Acceptance criteria

- `docs/architecture.md` shows and describes the Compose PostgreSQL database service, the backend production profile connecting to it, and the local-development H2 database separately.
- The Containers and Backend components prose and Mermaid diagrams no longer claim that H2 is the Compose data store or that no separate Compose database service exists.
- The System context and Frontend components content remain unchanged and consistent with current source and runtime configuration.
- Every relative link resolves, Markdown is formatted, `git diff --check` passes, and only `docs/architecture.md` changes.
- No application behavior, runtime configuration, API contract, specification, or unrelated documentation changes.

## Optional: Specification changes

None.
