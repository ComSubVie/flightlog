# Dev-T30. Reject same-class calls to Spring-advised methods

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupImportService.java",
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

Same-class calls to Spring-advised methods do not pass through the Spring proxy. This can skip method-level transaction or authorization advice. Add an ArchUnit rule to catch these calls and remove the current self-invocation in `LegacyBackupImportService`.

## Scope and contract

- Extend `BackendArchitectureTest` to analyze production classes under `com.flightlog.backend`, excluding test classes. Add a rule that rejects a class directly calling another method declared by that same class when Spring applies `@Transactional` or `@PreAuthorize` to the target method. Cover annotations on the method and on its declaring class where Spring applies the advice.
- Use the available `com.tngtech.archunit.library.ProxyRules` API, including its predicate overload if needed to cover both annotations and class-level advice. Do not add a bytecode scanner or change the existing ArchUnit dependency.
- Add test-only fixtures that prove direct self-calls to methods advised by method-level and class-level `@Transactional` and `@PreAuthorize` are rejected. Add allowed controls for an unadvised same-class call and a call to an advised method on another class. Import fixtures only for the rule tests and keep them out of production analysis.
- Apply the rule to the production import and make sure it passes. If it finds another production violation, report the exact caller and target; do not weaken the rule.
- Before changing `LegacyBackupImportService`, search the repository for calls to its three-argument `importLegacy` overload. The current search finds no callers outside its own delegation; `BackupImportDispatcher` calls the four-argument overload. Remove the unused three-argument overload and retain the four-argument method and its existing callers.
- Both overloads currently have `@Transactional` and `@PreAuthorize("hasRole('ADMIN')")`. Do not describe the current self-invocation as an authorization bypass or change authorization policy. Keep the public backup import route and its behavior unchanged.
- Update `backend/DEV-GUIDELINES.md` to document the same-class proxy invariant and give the focused ArchUnit test command.
- Do not change API behavior, generated contracts, dependencies, frontend code, or unrelated application code.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T30.md`
- `harness/tickets/done/Dev-T30.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/DEV-GUIDELINES.md`

## Mechanical checks

- In `BackendArchitectureTest`, add a durable test that applies the rule to the production import and verifies it passes. Add rejecting fixtures for method-level and class-level `@Transactional` and `@PreAuthorize`. Verify each failure names the fixture that violates the rule.
- Add a durable allowed-control test showing that an unadvised same-class call and a call to an advised method on a different class pass the rule.
- Update `productionAnalysisExcludesTestFixtures` to include the new fixtures and verify production analysis does not import them.
- Run the existing public API regressions `LegacyBackupImportApiTest.legacyMergeUpsert` and `LegacyBackupImportApiTest.legacyMergeAuthorizationAndSession` through the full backend test suite. They must continue to verify successful import behavior and the existing authorization boundary.
- From `backend/`, run `./gradlew test --tests com.flightlog.backend.architecture.BackendArchitectureTest`, `./gradlew test`, and `./gradlew checkstyleMain`.
- Do not run OpenAPI or frontend type generation; this work does not change API annotations or schemas.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available. From the repository root, run `make -o install format-markdown FILES="backend/DEV-GUIDELINES.md"` and `git diff --check`.

## One-time manual verification

None. The focused architecture test and backend checks cover this change.

## Acceptance criteria

- The production ArchUnit analysis rejects same-class direct calls to methods advised by `@Transactional` or `@PreAuthorize`, including advice applied at class level, and passes against the production code after the cleanup.
- Focused fixtures prove that method-level and class-level cases for each annotation are rejected and that unadvised same-class calls and advised calls to another class remain allowed.
- Production analysis excludes all test-only fixtures, as verified by `productionAnalysisExcludesTestFixtures`.
- The unused three-argument `LegacyBackupImportService.importLegacy` overload is removed after repository-wide search confirms it has no other callers. The four-argument path remains, and `LegacyBackupImportApiTest.legacyMergeUpsert` and `LegacyBackupImportApiTest.legacyMergeAuthorizationAndSession` pass without changes to public API behavior or authorization.
- The backend development guide states the proxy invariant and names the focused command `./gradlew test --tests com.flightlog.backend.architecture.BackendArchitectureTest`.
- The focused architecture test, full backend test suite, Checkstyle, Markdown formatter, and `git diff --check` pass. No generated contracts, dependencies, frontend behavior, or unrelated refactors change.

## Optional: Specification changes

None.
