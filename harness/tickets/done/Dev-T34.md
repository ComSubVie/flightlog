# Dev-T34. Split backend architecture tests by concern

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java",
    "backend/src/test/java/com/flightlog/backend/architecture/LayerBoundaryArchitectureTest.java",
    "backend/src/test/java/com/flightlog/backend/architecture/ServiceCycleArchitectureTest.java",
    "backend/src/test/java/com/flightlog/backend/architecture/SpringProxyArchitectureTest.java",
    "backend/src/test/java/com/flightlog/backend/architecture/SpringNamingArchitectureTest.java",
    "backend/src/test/java/com/flightlog/backend/architecture/ArchitectureTestSupport.java",
    "backend/DEV-GUIDELINES.md"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": [
        "./gradlew",
        "test",
        "--tests",
        "com.flightlog.backend.architecture.*"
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

`BackendArchitectureTest` mixes layer boundaries, service cycles, Spring proxy calls, and naming rules in one class. Split the tests by concern so developers can find and maintain them without changing what they enforce.

## Scope and contract

- Replace `backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java` with four test classes in the same package: `LayerBoundaryArchitectureTest`, `ServiceCycleArchitectureTest`, `SpringProxyArchitectureTest`, and `SpringNamingArchitectureTest`. Move each rule, its production check, and its fixture tests to the matching concern. The optional `ArchitectureTestSupport.java` may hold shared test-only imports or assertions. Do not leave a second copy of the old test class.
- Preserve the existing rules, selectors, production import, failure assertions, fixtures, and allowed controls. Production analysis must still import `com.flightlog.backend` with test classes excluded; fixture tests must import only their intended fixtures and existing production control where needed. Keep an assertion that the production import is nonempty, stays within the backend package, and excludes every relocated fixture.
- Preserve all test methods and their assertions from the pre-change class, including the fixture-exclusion test. Methods may move between classes, but keep their names so the focused results can be compared. Do not add, remove, relax, or broaden an architecture rule.
- Adopt Option B for the focused command. In `backend/DEV-GUIDELINES.md`, replace the command that selects the old class with this package wildcard, run from `backend/`: `./gradlew test --tests 'com.flightlog.backend.architecture.*'`. The quotes protect the wildcard from shell expansion. The Gradle filter must select every new architecture test class. Keep the existing documented rules and naming guidance accurate.
- Change only the named architecture test files and `backend/DEV-GUIDELINES.md`, apart from normal Orchestrator-owned ticket lifecycle fields. No production code, runtime behavior, APIs, dependencies, build configuration, frontend, or generated contracts may change.
- Prerequisites: None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T34.md`
- `harness/tickets/done/Dev-T34.md`

Additional Orchestrator-closeout-only paths:

- None.

Built-in implementation paths:

- The six exact architecture test paths in the execution profile are covered by the built-in `backend/src/` allowance. `ArchitectureTestSupport.java` is optional; the old test path is for its removal.

Additional implementation paths:

- `backend/DEV-GUIDELINES.md`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks. Profile checks add to the automatic project checks.

Durable automated tests, moved from `BackendArchitectureTest`:

- `LayerBoundaryArchitectureTest.controllersRejectRepositoriesAndEntities`, `servicesRejectControllers`, `repositoriesRejectServicesAndControllers`, and `servicesAndControllersRejectEntityManagerButRepositoryAdaptersMayDependOnIt`: retain the production checks and each separate rejected fixture and allowed dependency control, including the permitted repository adapter.
- `ServiceCycleArchitectureTest.servicesHaveNoDependencyCycles` and `serviceCycleRuleCoversFixtureGraphs`: retain the production service graph check, the allowed service chain with its non-service edge, and the rejected three-service cycle with its dependency and failure-name assertions.
- `SpringProxyArchitectureTest.springAdvisedMethodsRejectSameClassCalls`: retain the production check; reject method-level and class-level `@Transactional` and `@PreAuthorize` self-calls separately; accept unadvised self-calls and calls to another class's advised method.
- `SpringNamingArchitectureTest.productionNamingRulesPass`, `controllerNamingRuleRejectsMismatchedSpringController`, `repositoryNamingRuleRejectsMismatchedSpringDataInterface`, `controllerNamingRuleExcludesAdviceAndNonSpringClasses`, and `repositoryNamingRuleIgnoresNonSpringDataInterfaces`: retain both production checks, each mismatch and matching control, and the advice and non-Spring selection controls.
- `LayerBoundaryArchitectureTest.productionAnalysisExcludesTestFixtures`: retain the nonempty and package assertions and check every relocated fixture from all four concerns is excluded. Fixture imports remain separate from the production import.

Verification:

- Before splitting, from `backend/`, run `./gradlew cleanTest` and `./gradlew test --tests com.flightlog.backend.architecture.BackendArchitectureTest`. Record the test method names and outcomes from `build/test-results/test/` in the active run. After splitting, run `./gradlew cleanTest` and `./gradlew test --tests 'com.flightlog.backend.architecture.*'`; compare the fresh XML results with that baseline. All 13 original methods must run and pass without skips, and results must include each of the four new test classes. Compare method names rather than class-qualified names, since the class is the changed factor. Keep the baseline and comparison evidence in the active run, not the implementation commit.
- Review the pre-change class against the split files to verify that every rule, selector, fixture, import boundary, assertion, and allowed control moved without semantic change. Check the guide's new command against the successful focused run and preserve its other architecture guidance.
- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`. Do not run OpenAPI or frontend type generation; no API contract changes.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available. From the repository root, run `make -o install format-markdown FILES="backend/DEV-GUIDELINES.md"`, review the changed paths and Markdown structure, and run `git diff --check`.
- Audit the complete implementation diff against the exact profile paths and exclusions above. The scope gate also permits paths outside this ticket, so its pass alone does not establish this boundary.

## One-time manual verification

None. The focused result comparison, source review, and project checks cover the change.

## Acceptance criteria

- The old class is replaced by the four named concern classes. The original 13 test methods, their rules, production checks, fixture assertions, and allowed controls remain effective. The production import excludes all relocated fixtures.
- With the pre-change source and original class filter as the baseline, the package wildcard runs all 13 preserved methods without skips and includes each new class. The test organization and filter are the only intended differences.
- The backend guide gives `./gradlew test --tests 'com.flightlog.backend.architecture.*'` from `backend/` and retains accurate architecture and naming guidance.
- The focused run, full backend tests, Checkstyle, Markdown formatting, and whitespace check pass. The implementation diff contains only the allowed architecture test and guide paths; production code, runtime behavior, APIs, dependencies, build configuration, frontend, and generated contracts are unchanged.

## Optional: Specification changes

None.
