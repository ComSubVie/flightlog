# Dev-T29. Enforce acyclic backend service dependencies

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java",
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

The backend development guide promises that service call graphs remain acyclic. The current ArchUnit test protects layer boundaries but does not check for cycles between services. Add a focused regression so this promise is enforced.

## Scope and contract

- Add an ArchUnit rule in `backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java` that checks the dependency graph of production classes annotated with Spring `@Service`.
- Select service classes by the Spring annotation, not by package or naming patterns. Form graph edges only from dependencies between selected service classes. Allow service-to-service dependencies when the resulting graph is acyclic; do not replace the rule with a ban on all service-to-service dependencies.
- Add test-only `@Service` fixtures in the architecture test file. An acyclic service chain must pass, and a cycle between service fixtures must fail. Import these fixtures only for the fixture assertions, never as production classes.
- Keep the production analysis on the existing production import of `com.flightlog.backend`, which excludes test classes. Add the new fixtures to the test's fixture-exclusion assertion.
- Update the Testing section of `backend/DEV-GUIDELINES.md` to describe the acyclic service rule and its focused Gradle command.
- If the rule finds a cycle in production services, keep the rule intact, capture the exact service dependency cycle, and report it as a blocker for owner disposition. Do not change production code, weaken or narrow the rule, or expand this ticket to fix the cycle.
- Do not change application behavior, production source, dependencies, build configuration, API contracts, generated files, or frontend files.
- Prerequisites: None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T29.md`
- `harness/tickets/done/Dev-T29.md`

Additional Orchestrator-closeout-only paths:

- None.

Built-in implementation paths:

- `backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java` (required test and fixture changes; permitted by the built-in `backend/src/` prefix).

Additional implementation paths:

- `backend/DEV-GUIDELINES.md`

## Mechanical checks

Durable automated tests:

- `servicesHaveNoDependencyCycles` in `BackendArchitectureTest` runs the new rule against `importProductionClasses()` and verifies that the production Spring `@Service` graph has no cycles.
- `serviceCycleRuleCoversFixtureGraphs` in `BackendArchitectureTest` shows that an acyclic chain of annotated service fixtures passes and a three-service cycle fails. The assertion must prove that valid service-to-service dependencies remain allowed.
- Update `productionAnalysisExcludesTestFixtures` in `BackendArchitectureTest` to confirm that the new acyclic and cyclic fixtures are absent from production analysis.

Project checks:

- From `backend/`, run `./gradlew test --tests com.flightlog.backend.architecture.BackendArchitectureTest`.
- From `backend/`, run `./gradlew test`.
- From `backend/`, run `./gradlew checkstyleMain`.
- Review the updated Testing section in `backend/DEV-GUIDELINES.md` against the implemented rule and focused test command. Do not run OpenAPI or frontend type generation; this ticket changes no API contract.
- Before committing the guide change, confirm `frontend/node_modules/.bin/prettier` is available. From the repository root, run `make -o install format-markdown FILES="backend/DEV-GUIDELINES.md"`, then run `git diff --check`.

## One-time manual verification

None.

## Acceptance criteria

- The ArchUnit rule checks the dependency graph of production classes selected by Spring `@Service` annotations, without package-layer assumptions.
- The production service graph passes the rule. If a cycle exists, report the exact cycle for owner disposition without weakening the rule or changing production code.
- The acyclic fixture passes, the cyclic fixture fails, and fixture classes remain excluded from production analysis.
- The backend development guide accurately describes the enforced rule and the focused Gradle command.
- The focused architecture test, full backend test suite, Checkstyle, Markdown formatting, and diff checks pass.
- No application behavior, production code, dependency, build configuration, API contract, generated file, or frontend change is included.

## Optional: Specification changes

None.
