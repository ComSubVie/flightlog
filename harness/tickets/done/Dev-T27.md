# Dev-T27. Upgrade PostgreSQL, Spring Boot, and Node LTS versions

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "CLAUDE.md",
    "README.md",
    "backend/Dockerfile",
    "backend/build.gradle",
    "backend/gradle/wrapper/gradle-wrapper.jar",
    "backend/gradle/wrapper/gradle-wrapper.properties",
    "backend/gradlew",
    "backend/gradlew.bat",
    "compose.yaml",
    "frontend/Dockerfile",
    "frontend/Dockerfile.browser-check",
    "frontend/README.md",
    "frontend/package-lock.json",
    "frontend/package.json",
    "harness/gates/CommitScopeTest.java",
    "harness/gates/commit-scope.java"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": [
        "docker",
        "compose",
        "--env-file",
        ".env.example",
        "config",
        "--quiet"
      ]
    },
    {
      "cwd": ".",
      "argv": ["docker", "compose", "--env-file", ".env.example", "build"]
    },
    {
      "cwd": ".",
      "argv": ["make", "browser-check-image"]
    },
    {
      "cwd": ".",
      "argv": [
        "docker",
        "run",
        "--rm",
        "flightlog-browser-check",
        "node",
        "--version"
      ]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "test"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "checkstyleMain"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "generateOpenApi"]
    },
    {
      "cwd": "frontend",
      "argv": ["node", "--version"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "ci"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "typecheck"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "test"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "build"]
    }
  ]
}
```

## Intent

Upgrade PostgreSQL to 19, Spring Boot to 4.2, and the frontend toolchain to Node 26, which is an LTS release. All installations start PostgreSQL 19 from a fresh named volume. Keep the frontend compatible with the selected Node LTS runtime.

## Scope and contract

- Use the pinned `postgres:19-alpine` image in Compose. Do not use the `latest` tag.
- Upgrade the Spring Boot Gradle plugin to a supported 4.2.x release. Keep Java 25 and the current Gradle 9 line unless published compatibility requirements for Spring Boot 4.2 require a change. If a change is needed, keep the local wrapper and container build versions aligned.
- Use Node 26 for the frontend production build and the browser-check container. Set the frontend package's supported Node engine to Node 26, update `@types/node` to the matching major, and keep `frontend/package-lock.json` in sync.
- Update the frontend setup guidance to name Node 26 and update the project technology summary to Spring Boot 4.2 and Node 26.
- Update other dependency or build-tool major versions only when evidence shows they are required for compatibility with these targets. Do not perform an unrelated dependency refresh or change application behavior.
- Preserve the generated API contract. Regenerate and review it after the Spring Boot update; investigate any generated differences and do not hand-edit or commit the ignored `contracts/openapi.yaml`.
- Give the PostgreSQL 19 Compose service its own distinct named volume and initialize all installations with a fresh volume.
- The owner authorized adding only `frontend/README.md` to the commit-scope gate's exact declarable paths. Add only this path to `DECLARABLE_PATHS`; do not add a prefix or wildcard. Add positive and negative tests for this exact path and retain existing allowed and denied controls.
- Complete [Dev-T26](./Dev-T26.md) before implementation because it changes the same Dockerfiles and Compose file. Preserve its health checks and service startup conditions.
- Prerequisites: Dev-T26.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T27.md`
- `harness/tickets/done/Dev-T27.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `CLAUDE.md`
- `README.md`
- `backend/Dockerfile`
- `backend/build.gradle`
- `backend/gradle/wrapper/gradle-wrapper.jar`
- `backend/gradle/wrapper/gradle-wrapper.properties`
- `backend/gradlew`
- `backend/gradlew.bat`
- `compose.yaml`
- `frontend/Dockerfile`
- `frontend/Dockerfile.browser-check`
- `frontend/README.md`
- `frontend/package-lock.json`
- `frontend/package.json`
- `harness/gates/CommitScopeTest.java`
- `harness/gates/commit-scope.java`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `frontend-readme-exact-scope`: run `java harness/gates/commit-scope.java --self-test`. Confirm that `frontend/README.md` passes only when declared, that an undeclared sibling path is rejected, and that directory and wildcard declarations remain rejected. Keep every existing scope-gate test passing.
- `postgres-compose-config`: run `docker compose --env-file .env.example config --quiet` from the repository root and confirm that Compose accepts the PostgreSQL 19 configuration.
- `framework-image-builds`: run `docker compose --env-file .env.example build` from the repository root. Confirm that both images build and their existing backend and frontend checks pass using the target runtimes.
- `browser-check-node26`: run `make browser-check-image` and `docker run --rm flightlog-browser-check node --version` from the repository root. Confirm that the browser-check image builds and reports Node 26.

Standard project checks:

- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`. Review the generated contract for unintended changes. If its API schemas change, run `npm run api:types` from `frontend/` and review the tracked type diff; do not commit the ignored OpenAPI output.
- From `frontend/`, run `node --version` and confirm it reports `v26.x`; then run `npm ci`, `npm run typecheck`, `npm test`, and `npm run build`.
- From the repository root, run `docker compose --env-file .env.example config --quiet`, `docker compose --env-file .env.example build`, `make browser-check-image`, `docker run --rm flightlog-browser-check node --version`, and `java harness/gates/commit-scope.java --self-test`.
- `version-target-review`: inspect the Compose file, Gradle configuration, Dockerfiles, package metadata, and updated guidance. Confirm that every declared target version agrees, no unrelated dependency major versions changed, and the health checks and healthy-service startup conditions from Dev-T26 remain in place.
- Follow the Orchestrator's staged readiness procedure for the exact `frontend/README.md` gate extension. Verify that only this new exact declaration is added, that it is accepted when declared and rejected when undeclared, and that neighboring paths, directories, and wildcards remain denied.
- For Markdown changes, run `make -o install format-markdown FILES="CLAUDE.md README.md frontend/README.md harness/plan.md harness/tickets/Dev-T27.md"` from the repository root before commit, then run `git diff --check`.

## One-time manual verification

The fresh runtime check is manual-only because the automated Compose checks validate configuration and build the images but do not start a fresh deployment, confirm that all services become healthy, and verify that the application loads.

Run the following as `postgres19-compose`:

1. Use a disposable Compose project with synthetic credentials and a fresh PostgreSQL 19 named volume. Do not use private or production data.
2. Run `docker compose up --build -d --wait`.
3. Run `docker compose ps`. Confirm that `database`, `backend`, and `frontend` report healthy.
4. Open the frontend on the port set by `FLIGHTLOG_PORT` (8081 by default). Confirm that the application page loads.
5. Stop the disposable services with `docker compose down`.

## Acceptance criteria

- Compose uses the pinned PostgreSQL 19 image and its own distinct named volume, initialized fresh for all installations. The backend uses Spring Boot 4.2.x, and both frontend container builds use Node 26 LTS. The project guidance and frontend package metadata agree with those versions, as confirmed by `version-target-review`.
- The frontend typecheck, tests, and build pass on Node 26 LTS. The browser-check container builds with Node 26 and reports that version in `browser-check-node26`.
- The backend tests and Checkstyle pass with Spring Boot 4.2.x and Java 25. The Gradle wrapper and container build use compatible, aligned Gradle versions.
- A fresh PostgreSQL 19 Compose deployment initializes its named volume, starts all services healthy, and serves the application. The `postgres19-compose` check confirms this outcome.
- The database, backend, and frontend health checks remain in place. Compose starts the backend only after the database is healthy and the frontend only after the backend is healthy, as confirmed by `version-target-review` and `postgres19-compose`.
- The generated API contract has no unintended behavior or schema changes. The generated OpenAPI file remains ignored and uncommitted.
- The scope gate permits `frontend/README.md` only as an exact declared path. It rejects the path when undeclared, neighboring paths, directories, and wildcards. All existing scope-gate self-tests pass.
- No unrelated dependencies, application behavior, or API behavior change. Project checks, Markdown formatting, and `git diff --check` pass.

## Optional: Specification changes

None.
