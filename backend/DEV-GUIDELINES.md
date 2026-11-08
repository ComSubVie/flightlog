# Backend Development Guidelines

The backend is a Spring Boot application built with Gradle and the Groovy DSL. Functional backend behavior is defined in `backend/SPEC.md`; shared product behavior is defined in `docs/SPEC.md`.

## Architecture

Use strict feature-based three-layer architecture. Controllers translate and validate HTTP, services hold business rules, authorization, filtering, and transactions, and repositories perform data access only. Dependencies point downward and service call graphs remain acyclic.

Organize packages by feature: `user`, `pilot`, `model`, `airfield`, `flight`, `battery`, `maintenance`, `comment`, and `audit`. Cross-cutting packages are `auth`, `security`, `web`, and `config`.

## Implementation

Use explicit constructor injection with final fields. Do not use Lombok, MapStruct, field injection, or setter injection. Return DTO records rather than entities from controllers. Use `<Aggregate>Request` and `<Aggregate>Response` names and mapper components for conversion.

Use `@PreAuthorize` on protected service methods with `@EnableMethodSecurity`. Parameter-driven access checks must use a typed helper that understands administrator roles and pilot-manager assignments.

Default JPA `@ManyToOne` and `@OneToOne` to lazy loading. Every collection repository method accepts `Pageable` and returns `Page<T>`. Use explicit fetch plans that do not create N+1 queries.

Charge creation plus cycle increment, and correction plus audit write, must each be atomic transactions.

## OpenAPI

Controller, request, response, validation, and security annotations are the source for `contracts/openapi.yaml`. The Gradle task `generateOpenApi` regenerates it. Never edit the generated YAML manually.

Treat the generated OpenAPI file as a review artifact: regenerate and inspect it after endpoint, request/response, validation, or security changes, but do not commit it because the repository ignores it. The generated frontend declarations at `frontend/src/api/schema.d.ts` are tracked; regenerate them with `npm run api:types` when the contract changes and include a resulting type diff in the implementation.

## Testing

Use unit, slice, integration, and limited end-to-end tests. Verify business rules through public HTTP behavior where possible. Every important rule needs positive and negative coverage, including manager assignment, multiple batteries per flight, charge cycle accounting, admin corrections, all model statuses, pagination, validation failures, authorization failures, and audit writes. Tests for an API change must assert both the successful response and the documented rejection behavior; cover each affected endpoint rather than assuming a shared DTO test proves all routes.

From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain` after backend code changes. Run `./gradlew generateOpenApi` whenever API annotations, schemas, or validation rules change, then review the generated contract and update/review the tracked frontend types when needed. Do not hand-edit or commit the ignored OpenAPI output.

## Markdown

Markdown prose and list-item text must not be hard-wrapped across source lines. Use the repository Prettier configuration (`proseWrap: "never"`) and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths>"` from the repository root before committing Markdown; then run `git diff --check`.
