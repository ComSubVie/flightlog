# Dev-T41. Align architecture views with the production PostgreSQL database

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

Source: Run `Compliance-01-20261220-1915`, report `## Findings` entry 1, at revision `ffe712c42aded528dbe70d2ed0a85444458da65f`: `docs/architecture.md:32` says "H2 is an in-memory database inside each backend runtime, not a separate Compose service."; `docs/architecture.md:40-47` shows the Compose backend with `H2[("H2 in-memory database")]` and `API -->|JPA reads and writes| H2`; `docs/architecture.md:53-54` shows the local-development H2 node and edge; `docs/architecture.md:124` says "H2 runs inside the backend, as shown by application.yml and the H2 runtime dependency."; `docs/architecture.md:137` and `docs/architecture.md:150` show the same H2 node and query edge. Repository facts: `compose.yaml:10-17` defines a separate `database` service with `image: postgres:19-alpine` and volume `postgres19-data`; `compose.yaml:31-35` sets the backend to `SPRING_PROFILES_ACTIVE: production` and `SPRING_DATASOURCE_URL: jdbc:postgresql://database:5432/${POSTGRES_DB}`; `backend/src/main/resources/application-production.yml:1-11` configures `org.postgresql.Driver`, `PostgreSQLDialect`, and `image_type: oid`; `backend/src/main/resources/application.yml:4-16` keeps H2 and `image_type: blob` for local development; `backend/build.gradle:37-39` declares the H2 and PostgreSQL runtime dependencies; `README.md:9` says Compose starts PostgreSQL 19 and the backend runs the `production` profile; `README.md:18` describes the PostgreSQL database settings; `README.md:24` says backend tests and `make run-dev` use in-memory H2 instead of the Compose PostgreSQL database; `README.md:63` says `make run-dev` uses a fresh isolated in-memory H2 database.

## Scope and contract

- Update only `docs/architecture.md` so its `## Containers` and `## Backend components` sections and their Mermaid diagrams match the current runtime configuration. Keep `## System context`, `## Frontend components`, and all other sections unchanged. Do not change any other tracked implementation file, including application code, `compose.yaml`, `application.yml`, `application-production.yml`, `backend/build.gradle`, README files, developer guides, generated contracts, or SPEC files.
- In the `## Containers` prose, describe the Docker Compose `database` service with PostgreSQL (`postgres:19-alpine`) and the `postgres19-data` volume, the backend container that runs the `production` profile and connects to that service, and the local-development Vite, Spring Boot, and in-memory H2 path. Keep the existing statements that the browser requests map tiles and font files directly. Add `application-production.yml` to the linked configuration list and keep every existing relative link valid.
- In the `## Containers` Mermaid diagram, show the Compose `database` service with PostgreSQL as a separate node inside the Docker Compose subgraph and outside the backend container, and connect the backend `API` node to it with the JPA reads and writes edge. Keep the local-development Vite, Spring Boot, and H2 path accurate, and keep the browser, OpenStreetMap, and Google Fonts nodes and edges unchanged.
- In the `## Backend components` prose, replace the H2-only data-store sentence with wording that names the configured application database for both modes: PostgreSQL for the Docker Compose `production` profile and in-memory H2 for local development and tests. Link the relevant configuration files, including `application.yml` and `application-production.yml`, and keep the rest of the paragraph unchanged.
- In the `## Backend components` Mermaid diagram, replace the H2-only data-store node and the `Repositories -->|runs JPA queries| H2` edge so the diagram names PostgreSQL for the Compose production profile and in-memory H2 for local development and tests. Keep `Repositories` connected to the data store with a JPA query edge, keep all other nodes and edges unchanged, and do not describe H2 as the production or Compose database.
- Preserve the direct-browser and user-initiated external-interaction statements. Do not add external services or server-side integrations.
- Keep Mermaid syntax valid and the prose consistent with `compose.yaml`, `backend/src/main/resources/application-production.yml`, `backend/src/main/resources/application.yml`, `backend/build.gradle`, `backend/DEV-GUIDELINES.md`, and `README.md`. Do not describe H2 as the Compose database.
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

`docs/architecture.md` is an exact declarable path in the current `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes architecture documentation only and has no application behavior change. Do not add tests.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests apply.
- `documentation-review`: compare the `docs/architecture.md` `## Containers` and `## Backend components` prose and Mermaid diagrams with `compose.yaml`, `backend/src/main/resources/application-production.yml`, `backend/src/main/resources/application.yml`, `backend/build.gradle`, `backend/DEV-GUIDELINES.md`, and `README.md`. Confirm the Compose `database` service runs PostgreSQL with the `postgres19-data` volume, the backend container uses the `production` profile and connects to it, the local-development Vite, Spring Boot, and H2 path remains accurate, and the `## Backend components` data store names PostgreSQL for production and H2 for local development and tests. Record the review evidence in the handoff.
- `stale-h2-statement-search`: search for the removed claims `H2 is an in-memory database inside each backend runtime, not a separate Compose service.`, `H2 runs inside the backend, as shown by`, and `Repositories -->|runs JPA queries| H2`, and confirm none remain in `docs/architecture.md`. If the search command covers other Markdown files, exclude `harness/tickets/` and `harness/tickets/done/`, including `harness/tickets/Dev-T41.md` and its future `harness/tickets/done/Dev-T41.md`, so quoted stale text in this ticket does not match. Confirm the Docker Compose subgraph in the Containers diagram contains no H2 node and that every remaining H2 mention in `docs/architecture.md` describes only local development, tests, or the local backend process.
- `unchanged-section-review`: use `git diff` on `docs/architecture.md` and confirm no changed line falls inside `## System context` or `## Frontend components` (each from its heading through the closing fence of its Mermaid block), and confirm no external service or server-side integration is added.
- `mermaid-diagram-review`: confirm both changed Mermaid blocks keep one `flowchart LR` header, balanced `subgraph`/`end` pairs, valid node and edge syntax, and the existing node and edge labels outside the data-store change. This is agent-performed source review because the repository has no Mermaid validator or documentation build.
- `relative-link-check`: confirm every relative Markdown link in `docs/architecture.md` resolves from `docs/`, including the added `../backend/src/main/resources/application-production.yml` link and every existing link; record the bounded check command and output in the handoff.
- `changed-path-scope`: confirm only `docs/architecture.md` changes for implementation; no application code, configuration, generated contract, specification, developer guide, README, or other documentation file changes.
- `markdown-format-and-diff-check`: confirm `frontend/node_modules/.bin/prettier` is available from the repository root; run `make -o install format-markdown FILES="docs/architecture.md"`; review the exact changed-file list; run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None requiring a human. All verification is agent-performed source review against tracked configuration and documentation because the repository has no Mermaid validator or documentation build.

## Acceptance criteria

- The `docs/architecture.md` `## Containers` prose and Mermaid diagram show the separate Docker Compose PostgreSQL `database` service with the `postgres19-data` volume, show the backend container running the `production` profile and connecting to that service, and keep the local-development Vite, Spring Boot, and in-memory H2 path accurate; the linked configuration list includes `application-production.yml`, the other nodes and edges stay unchanged, and every relative link resolves. `documentation-review`, `stale-h2-statement-search`, and `relative-link-check` verify these points.
- The `docs/architecture.md` `## Backend components` prose and Mermaid diagram name PostgreSQL for the Compose production profile and in-memory H2 for local development and tests as the configured application database, connect repositories with a JPA query edge, and keep the remaining component flow unchanged. No statement describes H2 as the Compose or production database. `documentation-review` and `stale-h2-statement-search` verify these points.
- The `## System context` and `## Frontend components` sections of `docs/architecture.md`, including their headings, prose, links, and Mermaid diagrams, are unchanged from the pre-change file and remain consistent with the current source and runtime configuration; no external service or server-side integration is added. `unchanged-section-review` and `documentation-review` verify these points.
- Both changed Mermaid diagrams use valid `flowchart LR` syntax with balanced `subgraph`/`end` pairs and remain consistent with their prose. `mermaid-diagram-review` verifies this by agent-performed source review because the repository has no Mermaid validator or documentation build.
- Only `docs/architecture.md` changes as an implementation path; no application behavior, runtime configuration, API contract, specification, developer guide, test, or unrelated documentation changes. `changed-path-scope` verifies this.
- Markdown is Prettier-formatted, relative links resolve, and `git diff --check` and `git diff --cached --check` pass. `markdown-format-and-diff-check` verifies these points.

## Optional: Specification changes

None.
