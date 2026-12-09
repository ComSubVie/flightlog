# Dev-T31. Add Spring role naming rules to ArchUnit checks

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

The backend already uses ArchUnit tests to check layer boundaries. Add two focused naming rules for Spring controllers and Spring Data repositories so new production classes follow the names used across the backend.

## Scope and contract

- Add rules to `backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java`. Check production `@RestController` classes for the `Controller` suffix and Spring Data repository interfaces for the `Repository` suffix.
- Select each role by its Spring or Spring Data type, not by its package name. Select repository interfaces through the Spring Data `Repository` type.
- Explicitly exclude `@RestControllerAdvice` classes from the controller naming rule. Do not treat exception advice as a controller naming violation.
- Add test-only mismatches that fail each rule, plus matching controls that pass. Prove the advice exclusion with a test-only class annotated with both `@RestController` and `@RestControllerAdvice` but without the `Controller` suffix. Also prove that a plain non-Spring class named with the `Controller` suffix is not selected, and that a non-Spring Data interface is not selected by the repository rule.
- Apply both rules to the current production classes and verify they pass. Keep every synthetic fixture out of production analysis; import fixtures only for the tests that exercise the rules.
- Update `backend/DEV-GUIDELINES.md` to document only these naming conventions and the focused architecture test command: from `backend/`, run `./gradlew test --tests com.flightlog.backend.architecture.BackendArchitectureTest`. State that no `@Service` suffix is required: support beans such as `BackupImportDispatcher`, `DevSeedValidator`, and seed importers have role-specific names.
- Keep the existing layer-boundary rules and their tests intact. The ArchUnit test dependency already exists; do not change dependencies or build configuration.
- Do not change production code, runtime behavior, APIs, generated contracts, or frontend files.
- Prerequisites: None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T31.md`
- `harness/tickets/done/Dev-T31.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/DEV-GUIDELINES.md`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `productionNamingRulesPass`: apply both naming rules to the production class import and confirm all current production controllers and Spring Data repository interfaces pass.
- `controllerNamingRuleRejectsMismatchedSpringController`: confirm a test-only `@RestController` class without the `Controller` suffix fails, while a correctly named controller fixture passes.
- `repositoryNamingRuleRejectsMismatchedSpringDataInterface`: confirm a test-only Spring Data repository interface without the `Repository` suffix fails, while a correctly named interface passes.
- `controllerNamingRuleExcludesAdviceAndNonSpringClasses`: confirm an advice fixture is excluded from the controller rule and a plain non-Spring class named with the `Controller` suffix is not selected.
- `repositoryNamingRuleIgnoresNonSpringDataInterfaces`: confirm a plain interface that does not extend Spring Data `Repository` is not selected, even when it lacks the `Repository` suffix.
- Keep and update `productionAnalysisExcludesTestFixtures` so every new fixture remains outside the production import. Synthetic tests must import only their required fixtures.

Standard project checks:

- From `backend/`, run `./gradlew test --tests com.flightlog.backend.architecture.BackendArchitectureTest`.
- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Do not run OpenAPI or frontend type generation. This ticket changes no API annotations or schemas.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available. From the repository root, run `make -o install format-markdown FILES="backend/DEV-GUIDELINES.md"`, review the changed paths, and run `git diff --check`.

## One-time manual verification

None. The focused ArchUnit test, backend tests, Checkstyle, and Markdown checks cover this change.

## Acceptance criteria

- The focused architecture test applies the controller and repository naming rules to production classes selected by Spring and Spring Data types, not package names. All current production classes pass.
- Separate synthetic mismatches fail the controller and repository rules. Matching controls pass, and the advice and non-Spring controls are not rejected.
- Test fixtures stay out of production analysis, and the existing layer-boundary rules remain covered and passing.
- The backend development guide documents only these naming conventions and the focused command. It does not impose an `@Service` suffix.
- The focused architecture test, full backend test suite, Checkstyle, Markdown formatting, and `git diff --check` pass.
- No production code, runtime behavior, API, generated contract, frontend file, dependency, or build configuration changes.

## Optional: Specification changes

None.
