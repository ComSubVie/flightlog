# Dev-T36. Replace deprecated RestTemplate usage with Spring client APIs

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": [
        "./gradlew",
        "test",
        "--tests",
        "com.flightlog.backend.DevSeedProfileTest"
      ]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "test"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "checkstyleMain"]
    }
  ]
}
```

## Intent

Spring Boot 4.2 reports that `RestTemplate` is deprecated and marked for removal. The current backend use is in `DevSeedProfileTest`, which sends real HTTP requests to a locally started application to verify the public API.

## Scope and contract

- Replace the test-only `RestTemplate` helper in `backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java` with `RestTestClient`. Keep requests on the real HTTP server started by the test; do not replace these checks with controller-only or mock tests.
- Preserve the current request methods, URLs, JSON bodies, bearer authentication, response parsing, and error assertions. Keep the existing public API scenarios and assertions unchanged in meaning.
- Use `RestClient` for any existing application-side HTTP client call sites that use `RestTemplate`. The current source inventory found no production `RestTemplate` usage in `backend/src/main`; do not add an unused production client merely to exercise `RestClient`.
- Add no dependencies and make no changes to API behavior, security, persistence, generated contracts, or frontend code.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T36.md`
- `harness/tickets/done/Dev-T36.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. The named test is covered by the built-in `backend/src/` allowance.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `dev-seed-live-http`: run `com.flightlog.backend.DevSeedProfileTest` against the real locally started server using `RestTestClient`. Retain the existing successful response, authentication, and expected HTTP error assertions; verify response bodies remain parsed as before.
- `no-deprecated-rest-template`: search `backend/src/main` and `backend/src/test` for `RestTemplate` and confirm there are no remaining code references. If any production client call site is found during implementation, migrate it to `RestClient` and add a focused public-behavior test for that call site before changing the declared scope.

Standard project checks:

- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- This ticket does not change API annotations or dependencies; do not run OpenAPI generation.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; format exactly the Markdown paths in that commit and run `git diff --check`.

## One-time manual verification

None. The live-server regression test covers the changed client path.

## Acceptance criteria

- The live-server HTTP checks in `DevSeedProfileTest` use `RestTestClient` and retain their existing observable request and response behavior, as verified by `dev-seed-live-http`.
- No `RestTemplate` code references remain under backend production or test sources. Any existing production HTTP client that needed migration uses `RestClient`, as checked by `no-deprecated-rest-template`.
- Backend tests and Checkstyle pass, with no API, dependency, security, or persistence behavior change.

## Optional: Specification changes

None.
