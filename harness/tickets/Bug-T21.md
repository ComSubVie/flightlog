# Bug-T21. Anchor generated username and email schema patterns

Draft from Compliance-02-20261220-1933: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "backend/src/main/java/com/flightlog/backend/auth/RegisterRequest.java",
    "backend/src/main/java/com/flightlog/backend/user/UserUpdateRequest.java",
    "backend/src/main/java/com/flightlog/backend/user/EmailRules.java",
    "backend/src/main/java/com/flightlog/backend/common/web/RequestSchemas.java",
    "backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java",
    "frontend/src/api/schema.test.ts"
  ],
  "checks": []
}
```

## Intent

The generated OpenAPI patterns for the `username` and `email` fields of `RegisterRequest` and `UserUpdateRequest` use the unanchored regexes from the backend annotations. JSON Schema and ECMAScript pattern matching search for a matching substring, while the runtime Bean Validation `@Pattern` check requires the whole value to match. The generated schema therefore accepts usernames such as `bad name` or `abc ` and email strings such as `junk a@b.co junk`, while the backend rejects them with `400`. The backend specification states the whole username matches `[A-Za-z0-9._-]+` and requires annotations to describe the validation constraints in the generated contract.

### Source

Source: Compliance-02-20261220-1933, report `## Findings` entry 1, at revision `8bd37eb9b870628dee6d1f245841545f07845fd1`: `backend/src/main/java/com/flightlog/backend/auth/RegisterRequest.java:14` declares `@NotBlank @Size(min = 3, max = 64) @Pattern(regexp = "[A-Za-z0-9._-]+")`, `:15` gives `@Schema(pattern = RequestSchemas.NONBLANK)`, and `:18` and `:20` use the unanchored `EmailRules.EMAIL_PATTERN`; `backend/src/main/java/com/flightlog/backend/user/UserUpdateRequest.java:15`, `:16`, `:19`, and `:21` repeat the same declarations; `backend/src/main/java/com/flightlog/backend/user/EmailRules.java:5` defines `EMAIL_PATTERN = "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"` without anchors; `backend/SPEC.md:19` states "username (3 to 64 characters matching `[A-Za-z0-9._-]+`), valid `email` (at most 254 characters, matching the documented email pattern)"; `backend/SPEC.md:145` states "Request, response, validation, and security annotations must describe the generated OpenAPI contract completely, including requiredness, nullability, formats, limits, and applicable responses."; the regenerated ignored `contracts/openapi.yaml` emits `pattern: "[A-Za-z0-9._-]+"` and `pattern: "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"` for both schemas, and the retained validator `harness/runs/Compliance-02-20261220-1933/validate-contract-differences.cjs` reports `RegExp.test("bad name")=true`, `RegExp.test("abc ")=true`, `RegExp.test("junk a@b.co junk")=true`, and `Ajv RegisterRequest accepts bad username=true`.

## Scope and contract

- Make the generated `RegisterRequest` and `UserUpdateRequest` patterns for `username` and `email` full-string matches that agree with the runtime Bean Validation rejection of values such as `bad name`, `abc `, ` abc`, and `junk a@b.co junk`, while still accepting valid usernames and email addresses at the documented length boundaries.
- Preserve existing runtime validation and accepted/rejected inputs for registration, user update, login, and the development seed. Do not change username or email length limits, normalization, collision rules, password rules, or login behavior.
- Keep all other generated schema properties, descriptions, requiredness, and the `RequestSchemas.NONBLANK` behavior for nonblank text fields unchanged.
- Do not hand-edit `contracts/openapi.yaml`. Regenerate it with `./gradlew generateOpenApi` from `backend/`, review the ignored output, then run `npm run api:types` from `frontend/` and review the tracked declaration diff.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T21.md`
- `harness/tickets/done/Bug-T21.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `backend/src/` and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Extend the generated-OpenAPI assertions in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` to check the `RegisterRequest` and `UserUpdateRequest` `username` and `email` patterns reject invalid whole-string values that the public API rejects with `400` while accepting valid boundary values. Use ECMAScript or JSON Schema pattern tests for the generated pattern semantics.
- Extend `frontend/src/api/schema.test.ts` to compile the generated request schemas with Ajv and assert invalid usernames such as `bad name`, `abc `, ` abc`, and `abc@` and invalid email strings are rejected, while valid values and boundary lengths are accepted.
- Retain the existing runtime registration, login, and user update validation tests for accepted and rejected usernames and email addresses.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` and review the tracked diff.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

None.

## Acceptance criteria

- The regenerated OpenAPI contract rejects `bad name`, `abc `, ` abc`, and `junk a@b.co junk` for the `username` and `email` schemas on both `RegisterRequest` and `UserUpdateRequest`, consistent with the public HTTP `400` responses.
- Valid usernames and email addresses at the documented length boundaries remain accepted by the generated schema and the public API.
- Login, user update collision handling, password validation, and other request schemas remain unchanged.
- `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi`, `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build` pass, and the tracked generated declaration diff contains no unintended changes.

## Optional: Specification changes

None.
