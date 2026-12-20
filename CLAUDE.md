# FlightLog - Project Context

For shared product requirements, see `docs/SPEC.md`. For backend behavior and API requirements, see `backend/SPEC.md`. For backend technical guidelines, see `backend/DEV-GUIDELINES.md`. For frontend behavior, see `frontend/SPEC.md`. For frontend technical guidelines, see `frontend/DEV-GUIDELINES.md`.

The repository is a combined frontend/backend project:

- `backend/` contains the Spring Boot application and its Gradle/Groovy build.
- `frontend/` contains the Vue 3 application built with Vite, TypeScript, and Tailwind CSS.
- `contracts/` contains generated API contracts, including `openapi.yaml`.

## Tech Stack

- Java 25
- Spring Boot 4.2.x with Gradle and the Groovy DSL
- H2 (in-memory, for local development)
- Spring Security with JWT authentication
- Spring Data JPA for persistence
- Node 26 and Vue 3 with Vite, TypeScript, and Tailwind CSS for the frontend

Use only the technologies listed above. Do not add Lombok, MapStruct, or other code-generation or extra libraries. Use plain Java and the dependencies supplied by these starters.

Run backend Gradle commands from `backend/` or use `./backend/gradlew -p backend` from the repository root. Do not introduce Maven build files or Maven commands.

The OpenAPI specification is generated from annotations in the backend source code and written to `contracts/openapi.yaml`. Do not edit the generated contract manually. Changes to endpoints, request models, response models, or validation rules must update the backend annotations and regenerate the contract.

## Layering

Use strict three-layer separation: controllers handle HTTP, services hold business logic and enforce authorization, and repositories do data access only. Detailed backend conventions live in `backend/DEV-GUIDELINES.md`.

## Testing Approach

Test through the public surface, not internals. Use the backend test conventions in `backend/DEV-GUIDELINES.md` and frontend verification conventions in `frontend/DEV-GUIDELINES.md`.

## Code Style

Checkstyle is the style baseline. The configuration lives in `checkstyle.xml` and applies to `backend/src/main` only; backend tests and frontend code are outside the Checkstyle scope.

Do not introduce suppressions or modify `checkstyle.xml`. Refactor code to satisfy the existing rules.

### Simple English

For human-written prose you write or edit, use plain words, short active sentences, and clear explanations for jargon readers need. Preserve meaning, facts, and technical details. Keep code, identifiers, commands, paths, quoted text, and machine-readable content unchanged.

Markdown prose must not be hard-wrapped: write each paragraph and list item as a continuous source line and let the renderer wrap it. Use the repository Prettier configuration (`.prettierrc.json`, with `proseWrap: "never"`) for Markdown formatting. Before committing Markdown, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths>"` from the repository root and then `git diff --check`. Do not format generated or historical run/lesson artifacts unless the task explicitly changes those artifacts.

## Workflow

After each change to the code:

- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`; fix failures before moving on.
- From `frontend/`, run the configured typecheck, test, and production build commands; fix failures before moving on.
- From `backend/`, run `./gradlew generateOpenApi` whenever backend API annotations change, then review the generated `contracts/openapi.yaml` diff.

Do not continue with a failing build.

## Sub-Agents

When the build has bulky, bounded sections, such as the full FlightLog API surface, dispatch the work to a sub-agent rather than implementing inline. The orchestrator plans and integrates; the sub-agent executes.

## Models

Use Opus for planning, decomposition, and judgment calls. Use Sonnet for mechanical execution where the decisions are already made.

This applies at every agent layer. When the main agent finishes planning and starts executing, switch to Sonnet. Sub-agents dispatched for execution work run on Sonnet from the start.
