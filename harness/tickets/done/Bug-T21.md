# Bug-T21. Anchor generated username and email schema patterns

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
    "backend/src/test/java/com/flightlog/backend/AccountLoginIdentifiersApiTest.java",
    "backend/src/test/java/com/flightlog/backend/AccountAdminOperationsApiTest.java",
    "frontend/src/api/schema.test.ts"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "generateOpenApi"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "api:types"]
    }
  ]
}
```

## Intent

The generated OpenAPI patterns for the `username` and `email` fields of `RegisterRequest` and `UserUpdateRequest` use the unanchored regexes from the backend annotations. JSON Schema and ECMAScript pattern matching search for a matching substring, while the runtime Bean Validation `@Pattern` check requires the whole value to match. The generated schema therefore accepts usernames such as `bad name` or `abc ` and email strings such as `junk a@b.co junk`, while the backend rejects them with `400`. The backend specification states the whole username matches `[A-Za-z0-9._-]+` and requires annotations to describe the validation constraints in the generated contract.

### Source

Source: Compliance-02-20261220-1933, report `## Findings` entry 1, at revision `8bd37eb9b870628dee6d1f245841545f07845fd1`: `backend/src/main/java/com/flightlog/backend/auth/RegisterRequest.java:14` declares `@NotBlank @Size(min = 3, max = 64) @Pattern(regexp = "[A-Za-z0-9._-]+")`, `:15` gives `@Schema(pattern = RequestSchemas.NONBLANK)`, and `:18` and `:20` use the unanchored `EmailRules.EMAIL_PATTERN`; `backend/src/main/java/com/flightlog/backend/user/UserUpdateRequest.java:15`, `:16`, `:19`, and `:21` repeat the same declarations; `backend/src/main/java/com/flightlog/backend/user/EmailRules.java:5` defines `EMAIL_PATTERN = "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"` without anchors; `backend/SPEC.md:19` states "username (3 to 64 characters matching `[A-Za-z0-9._-]+`), valid `email` (at most 254 characters, matching the documented email pattern)"; `backend/SPEC.md:145` states "Request, response, validation, and security annotations must describe the generated OpenAPI contract completely, including requiredness, nullability, formats, limits, and applicable responses."; the regenerated ignored `contracts/openapi.yaml` emits `pattern: "[A-Za-z0-9._-]+"` and `pattern: "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"` for both schemas, and the retained validator `harness/runs/Compliance-02-20261220-1933/validate-contract-differences.cjs` reports `RegExp.test("bad name")=true`, `RegExp.test("abc ")=true`, `RegExp.test("junk a@b.co junk")=true`, and `Ajv RegisterRequest accepts bad username=true`.

## Scope and contract

- Make the generated `RegisterRequest` and `UserUpdateRequest` patterns for `username` and `email` full-string matches. The generated `username` pattern must match the whole value using only characters from `[A-Za-z0-9._-]`; it must not fall back to the `RequestSchemas.NONBLANK` search pattern. The generated `email` pattern must match the whole value against the documented email pattern.
- The generated schema must reject `bad name`, `abc `, ` abc`, `abc@`, and `abc\n` for `username`, and `junk a@b.co junk`, ` a@b.co`, `a@b.co `, and `a@b.co\n` for `email`. It must accept valid usernames from 3 to 64 characters and valid emails up to 254 characters, including `a@b.co` and a 254-character email.
- The generated outcome governs which annotation mechanism you choose within the profile files; only behavior-equivalent annotation adjustments are allowed. Preserve existing runtime Bean Validation acceptance and rejection for registration, user update, login, and the development seed. If a generated-schema requirement conflicts with runtime validation, preserve runtime validation and report the conflict instead of widening runtime acceptance. Do not change username or email length limits, normalization, collision rules, password rules, or login behavior.
- Keep all other generated schema properties, descriptions, requiredness, formats, nullability, and the `RequestSchemas.NONBLANK` behavior for nonblank text fields unchanged. Keep `format: email`, `minLength: 1`, `maxLength: 254` on email, and the nullable optional `UserUpdateRequest.email` unchanged.
- Test generated pattern behavior with its specified ECMAScript/JSON Schema consumer engine. Java `Pattern.matches()` does not prove the generated `pattern` search semantics.
- `EmailRules.java` and `RequestSchemas.java` are listed profile paths so a shared anchored pattern constant may live there if you choose that mechanism; do not change unrelated constants or behavior.
- Do not hand-edit `contracts/openapi.yaml`. Regenerate it with `./gradlew generateOpenApi` from `backend/` and review the ignored output. Then run `npm run api:types` from `frontend/`. `frontend/src/api/schema.d.ts` is expected to stay unchanged because the generator does not emit pattern constraints; review the output and report any diff instead of editing outside the profile. Do not commit `contracts/openapi.yaml`.
- Do not edit specifications or files outside the profile. If an unlisted file needs a change, report it instead of editing outside the profile.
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

- Extend `FlightLogApiIntegrationTest.generatedOpenApiDescribesRequestValidationAndEveryPagedOperation` to assert for both `RegisterRequest` and `UserUpdateRequest` that the `username` and `email` properties keep their existing `type`, email `format`, `minLength` and `maxLength` values (`3` and `64` for username, `1` and `254` for email), descriptions, and required membership, and that the generated pattern values reject invalid values using Java pattern search (`find`) semantics while accepting valid values: reject `bad name`, `abc `, ` abc`, and `abc@` for `username` and `junk a@b.co junk`, ` a@b.co`, and `a@b.co ` for `email`; accept `abc`, `a._-`, a 64-character username, `a@b.co`, `Pilot+Club@Example.Org`, and a 254-character email. Leave trailing-newline ECMAScript parity to the frontend test.
- Extend `AccountLoginIdentifiersApiTest.registrationRequiresNameEmailAndValidValuesWithoutWritingRecords` to assert that registration with each invalid username (`bad name`, `abc `, ` abc`, `abc@`, `abc\n`) and each invalid email (`junk a@b.co junk`, ` a@b.co`, `a@b.co `, `a@b.co\n`) returns `400` with `$.status` `400` and the matching `$.fieldErrors.username` or `$.fieldErrors.email`, and keep the unchanged user-count assertion.
- Extend `FlightLogApiIntegrationTest.publicHttpPreservesAuthenticationTextBoundaries` to assert that registration accepts valid boundary emails, including `a@b.co` and a 254-character email, and rejects a 255-character email with `400` and `$.fieldErrors.email`, while keeping the existing username 3/64 acceptance, 2/65 rejection, and login boundary assertions.
- Extend `AccountAdminOperationsApiTest.administratorsEditAccountsAndEnforceValidationWithoutSecretDisclosure` to assert that `PUT /api/users/{id}` with each invalid username (`bad name`, `abc `, ` abc`, `abc@`, `abc\n`) and each invalid email (`junk a@b.co junk`, ` a@b.co`, `a@b.co `, `a@b.co\n`) returns `400` with `$.status` `400` and the matching `$.fieldErrors` entry without changing the stored user; accept valid updates with a 3-character username, a 64-character username, and a 254-character email with `200`; keep the existing duplicate email `409`, authorization, and audit assertions.
- Extend `frontend/src/api/schema.test.ts` in `documents account registration, response, and update schemas` to build ECMAScript `RegExp` values from the generated `pattern` property of `RegisterRequest` and `UserUpdateRequest` for `username` and `email`. Assert the patterns reject `bad name`, `abc `, ` abc`, `abc@`, and `abc\n` for `username` and `junk a@b.co junk`, ` a@b.co`, `a@b.co `, and `a@b.co\n` for `email`, and accept `abc`, `a._-`, a 64-character username, `a@b.co`, `Pilot+Club@Example.Org`, and a 254-character email. These direct pattern assertions must fail for the unanchored baseline patterns.
- Extend the same frontend test to validate complete request objects with the existing Ajv `compileGeneratedSchema` combined-schema validator: assert `RegisterRequest` accepts valid boundary requests and rejects invalid username and email values, and keeps required `email` and optional nullable `role`; assert `UserUpdateRequest` accepts valid values with `email` as null or omitted and rejects invalid username and email values, and keeps required `name`, `username`, `role` and optional `email`, `password`. Assert generated schema length limits still reject 2- and 65-character usernames and a 255-character email.
- Keep the existing runtime and generated-contract tests passing, including `AccountLoginIdentifiersApiTest.registersAndAuthenticatesByUsernameAndMixedCaseEmailIncludingPlusAddress`, `AccountLoginIdentifiersApiTest.preservesExactUsernameMatchingAndRejectsCrossFieldAndDuplicateEmailsWithoutWrites`, `AccountAdminOperationsApiTest.passwordAndRoleChangesInvalidateSessionsButNameOnlyDoesNot`, `AccountAdminOperationsApiTest.blankPasswordOnEditLeavesExistingPasswordUnchanged`, `PasswordByteLimitApiTest.registrationEnforcesUtf8ByteLimitAtPublicHttpBoundary`, `PasswordByteLimitApiTest.loginRejectsTooManyBytesBeforeLookupAndKeepsExistingCredentialBehavior`, `PasswordByteLimitApiTest.generatedOpenApiDescribesByteRuleAndExistingRequestConstraintsAndErrors`, `DevSeedProfileTest.bundledMainSeedStartsAndPersistsItsTwoFlightsAndModels`, `DevSeedProfileTest.testOwnedStrictValidationFailuresAreSanitized`, `AccountContractApiTest.openApiDescribesAccountEditDeleteLoginAndRegistrationContracts`, and the existing assertions in `FlightLogApiIntegrationTest.generatedOpenApiDescribesRequestValidationAndEveryPagedOperation` and `FlightLogApiIntegrationTest.publicHttpPreservesAuthenticationTextBoundaries`.

Standard project checks:

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review the ignored `contracts/openapi.yaml`; run it before `frontend/src/api/schema.test.ts` because that test reads the generated file. From `frontend/`, run `npm run api:types`, confirm `frontend/src/api/schema.d.ts` has no diff, and repeat `npm run api:types` to confirm it produces no further diff. Do not commit `contracts/openapi.yaml`.
- Generated contract preservation: before changing annotations, run `./gradlew generateOpenApi` from `backend/` at the unchanged backend sources and retain a parsed JSON conversion of `contracts/openapi.yaml` outside tracked paths. After the change, regenerate and compare the two parsed structures, ignoring object key order and preserving array order, without normalizing other values. The only differences must be the `pattern` values of `username` and `email` in `RegisterRequest` and `UserUpdateRequest`. All other paths, operations, parameters, request bodies, responses, security, schemas, descriptions, requiredness, nullability, formats, `minLength`, and `maxLength` must stay identical.
- Confirm the final changed-path list contains only execution-profile paths and no unrelated schema or declaration changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.

## One-time manual verification

None.

## Acceptance criteria

- The regenerated OpenAPI contract declares full-string `username` and `email` patterns on both `RegisterRequest` and `UserUpdateRequest`; the generated schemas reject `bad name`, `abc `, ` abc`, `abc@`, and `abc\n` for `username` and `junk a@b.co junk`, ` a@b.co`, `a@b.co `, and `a@b.co\n` for `email`, consistent with the public HTTP `400` `fieldErrors` responses.
- Valid usernames at 3 and 64 characters and valid emails at the shortest pattern-valid form and 254 characters remain accepted by the generated schemas and the public API; 2-character and 65-character usernames and emails longer than 254 characters remain rejected.
- The generated OpenAPI contract keeps the existing `type`, `format`, `minLength`, `maxLength`, descriptions, requiredness, nullability, and `RequestSchemas.NONBLANK` behavior for all other fields; the parsed before/after `contracts/openapi.yaml` comparison differs only in the four `username` and `email` pattern values.
- Runtime behavior remains unchanged for registration, login, user update collision handling and authorization, password validation, and the development seed; the existing tests named in Mechanical checks continue to pass.
- `frontend/src/api/schema.d.ts` remains unchanged after `npm run api:types`, and a repeat generation produces no further diff.
- `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi`, `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build` pass.

## Optional: Specification changes

None.
