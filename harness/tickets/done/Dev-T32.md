# Dev-T32. Move engagement target lookup behind a persistence boundary

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/main/java/com/flightlog/backend/comment/EngagementService.java",
    "backend/src/main/java/com/flightlog/backend/comment/EngagementTargetPersistenceAdapter.java",
    "backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "backend/DEV-GUIDELINES.md"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": [
        "./gradlew",
        "test",
        "--tests",
        "com.flightlog.backend.architecture.BackendArchitectureTest"
      ]
    },
    {
      "cwd": "backend",
      "argv": [
        "./gradlew",
        "test",
        "--tests",
        "com.flightlog.backend.FlightLogApiIntegrationTest",
        "--tests",
        "com.flightlog.backend.AirfieldPrivacyApiTest"
      ]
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
      "cwd": ".",
      "argv": [
        "make",
        "-o",
        "install",
        "format-markdown",
        "FILES=backend/DEV-GUIDELINES.md"
      ]
    },
    {
      "cwd": ".",
      "argv": ["git", "diff", "--check"]
    }
  ]
}
```

## Intent

`EngagementService` directly uses `EntityManager` to find comment and audit targets. Move that lookup behind a narrow persistence boundary and add an architecture rule so service and controller classes do not use `EntityManager` directly.

## Scope and contract

- Move the target lookup from `EngagementService` to a narrowly scoped persistence adapter at `backend/src/main/java/com/flightlog/backend/comment/EngagementTargetPersistenceAdapter.java`. Keep the lookup limited to the supported engagement targets: pilots, models, airfields, flights, batteries, and maintenance entries.
- Keep target-name parsing, unsupported-target errors, missing-target responses, airfield visibility authorization, comment writes, audit writes, flight-specific history selection, and response construction in `EngagementService`. The adapter only loads the requested target; it does not make authorization, API, or domain decisions.
- Preserve current API behavior. Missing targets still return the existing not-found response. A caller who cannot read a private airfield still receives the same not-found response as for an unknown airfield. Valid comment creation and comment and audit reads keep their current behavior.
- Add an ArchUnit rule for production classes annotated with `@Service` or `@RestController`: they must not depend on `jakarta.persistence.EntityManager`. Select classes by Spring annotations, not package names. Keep the production analysis limited to production classes and keep test fixtures out of it.
- The designated persistence adapter may use `EntityManager` because it is not a service or controller. Test that a `@Repository` adapter fixture with this dependency is accepted, while service and controller fixtures with the dependency are rejected.
- Limit the rule to `EntityManager`. Do not prohibit `JdbcTemplate`, change existing migration, backfill, or infrastructure classes, or add package-layer naming rules.
- Update the backend development guide to describe the added boundary, the permitted persistence adapter, and the focused architecture test command.
- Do not change endpoints, request or response models, API annotations, API behavior, generated contracts, dependencies, or frontend files. OpenAPI or frontend type generation is not needed.
- Prerequisites: None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T32.md`
- `harness/tickets/done/Dev-T32.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/src/main/java/com/flightlog/backend/comment/EngagementService.java`
- `backend/src/main/java/com/flightlog/backend/comment/EngagementTargetPersistenceAdapter.java`
- `backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java`
- `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`
- `backend/DEV-GUIDELINES.md`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks. A profile's checks add to the automatic project checks.

Durable automated tests:

- In `BackendArchitectureTest`, test the production rule against separate `@Service` and `@RestController` fixtures that depend on `EntityManager`; each must be rejected. Test a `@Repository` adapter fixture that depends on `EntityManager`; it must be accepted. Keep these fixtures out of production analysis, and keep the rule independent of package names.
- Run `FlightLogApiIntegrationTest.publicHttpPreservesNonblankPositiveAndPaginationBoundaries`. It exercises valid comment and audit routes for all six supported target types and retains the current unsupported-type rejection.
- Add a public integration regression in `FlightLogApiIntegrationTest` for a missing ID for each of the six supported target types. `POST` to comments and `GET` comments and audit must each return not found. Assert that a rejected comment adds neither a comment nor an audit entry.
- Run `AirfieldPrivacyApiTest.airfieldRoutesEnforceProfileOwnershipVisibilityAndNotFoundRedaction`. Keep its valid private-airfield comment and audit checks, its matching not-found responses for hidden and unknown airfields, and its no-write assertions for rejected comments.
- Run `AirfieldPrivacyApiTest.sharesFollowCurrentManagersAndKeepPrivateTargetsHidden`. Keep its checks that a current manager of a shared pilot can read a private airfield's comments and audit, while unrelated users and a viewer cannot.

Standard project checks:

- From `backend/`, run `./gradlew test --tests com.flightlog.backend.architecture.BackendArchitectureTest`.
- From `backend/`, run `./gradlew test --tests com.flightlog.backend.FlightLogApiIntegrationTest --tests com.flightlog.backend.AirfieldPrivacyApiTest`.
- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- From the repository root, run `make -o install format-markdown FILES="backend/DEV-GUIDELINES.md"` and `git diff --check`.
- Do not run OpenAPI or frontend type generation; this ticket changes no API annotations or schemas.

## One-time manual verification

None. The architecture and public API tests cover this change.

## Acceptance criteria

- The engagement target lookup uses the narrow persistence adapter, and `EngagementService` no longer depends on `EntityManager`. The service still makes authorization, not-found, comment, audit, and response decisions.
- Public tests preserve valid lookup and history behavior for all six supported target types, return not found for missing targets, and verify that failed comment creation has no side effects.
- Private-airfield comment and audit access still follows current visibility authorization. A hidden airfield and an unknown airfield still return matching not-found responses to an unauthorized caller.
- The ArchUnit rule rejects production service and controller dependencies on `EntityManager` and permits the designated persistence adapter. It selects by annotations, does not depend on package names, and does not ban `JdbcTemplate`.
- The backend development guide describes the tested rule and names the focused Gradle command.
- The focused architecture test, focused public regressions, full backend test suite, Checkstyle, Markdown formatting, and whitespace check pass.
- No API behavior, generated API contract, dependency, migration, backfill, infrastructure, or frontend behavior changes.

## Optional: Specification changes

None.
