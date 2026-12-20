# Dev-T28. Add ArchUnit tests for backend layer boundaries

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

The backend groups classes by feature and follows a three-layer design. Controllers handle HTTP, services hold business rules, and repositories handle data access. No ArchUnit test protects these boundaries. Add focused ArchUnit tests for them.

## Scope and contract

- Test the backend Java code only. ArchUnit does not apply to the Vue and TypeScript frontend.
- Add `com.tngtech.archunit:archunit-junit6` as a `testImplementation` dependency. Pin a stable version that supports Java 25 and the JUnit version managed by Spring Boot.
- Do not change Spring Boot or other dependency versions.
- Add `backend/src/test/java/com/flightlog/backend/architecture/BackendArchitectureTest.java`.
- Analyze production classes under `com.flightlog.backend`. Exclude test classes from the production analysis.
- Select controllers, services, repositories, and entities by their Spring or JPA types. Do not select them by package layer names.
- Enforce these documented boundaries:
  - `@RestController` classes must not depend on Spring Data repository interfaces or JPA entities.
  - `@Service` classes must not depend on `@RestController` classes.
  - Spring Data repository interfaces must not depend on `@Service` or `@RestController` classes.
  - Keep controller-to-service, service-to-repository, and repository-to-entity dependencies valid.
- Add separate test-only classes for each prohibited dependency. Make sure that each rule rejects its violating class and accepts its allowed control.
- Keep these test classes out of production analysis. Import them only in tests that exercise the rules.
- The project uses feature-based packages, not one package per layer. Do not copy sample rules that require a different package layout or unrelated naming and visibility rules.
- Use the [TNG JUnit 6 examples](https://github.com/TNG/ArchUnit-Examples/tree/main/example-junit6/src/test/java/com/tngtech/archunit/exampletest/junit6) as a reference for test integration only. Apply only rules that match the documented FlightLog architecture.
- Update the [backend development guide](../../../backend/DEV-GUIDELINES.md) to describe the ArchUnit boundaries and how to run the focused test.
- Do not change application source, API behavior, generated contracts, the frontend, or unrelated dependencies.
- Complete [Dev-T27](./Dev-T27.md) first. It changes `backend/build.gradle` and can change Spring Boot's managed JUnit version. Select a compatible ArchUnit version after that upgrade.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T28.md`
- `harness/tickets/done/Dev-T28.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/DEV-GUIDELINES.md`
- `backend/build.gradle`

## Mechanical checks

- From `backend/`, run `./gradlew test --tests com.flightlog.backend.architecture.BackendArchitectureTest`.
- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Do not run OpenAPI or frontend type generation. This ticket changes no API annotations or schemas.
- Before a commit that changes `backend/DEV-GUIDELINES.md`, make sure that `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="backend/DEV-GUIDELINES.md"` from the repository root, then run `git diff --check`.
- Map each prohibited dependency to a named test:
  - `controllersRejectRepositoriesAndEntities` rejects repository and entity dependencies separately, while its allowed controller-to-service control passes.
  - `servicesRejectControllers` rejects a controller dependency, while its allowed service-to-repository control passes.
  - `repositoriesRejectServicesAndControllers` rejects service and controller dependencies separately, while its allowed repository-to-entity control passes.
  - `productionAnalysisExcludesTestFixtures` makes sure that production analysis does not import test-only classes.
- If a rule fails against existing production code, report the exact dependency. Do not weaken the rule or change production source under this ticket.

## One-time manual verification

None. The ArchUnit tests and Gradle checks cover this change.

## Acceptance criteria

- The focused ArchUnit test imports production classes under `com.flightlog.backend` and passes against the current source.
- The three layer rules use Spring and JPA types. They do not assume that controllers, services, and repositories live in separate packages.
- Each prohibited dependency has a separate test-only class that makes its rule fail. Each allowed control passes.
- The production analysis excludes all test classes, including the test-only classes, and a named test makes sure that boundary holds.
- The focused test, full backend test suite, and Checkstyle task pass.
- The ArchUnit dependency is test-only and does not change Spring Boot or any other dependency version.
- The backend development guide matches the tested boundaries and names the focused Gradle command.
- No application source, frontend source, API contract, generated file, or unrelated dependency changes.

## Optional: Specification changes

None.
