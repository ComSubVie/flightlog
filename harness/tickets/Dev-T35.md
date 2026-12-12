# Dev-T35. Register OpenAPI formats in the frontend schema tests

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["frontend/src/api/schema.test.ts"],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "typecheck"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "test"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "build"]
    }
  ]
}
```

## Intent

The frontend schema tests compile generated OpenAPI schemas with `@redocly/ajv`. The generated contract uses the OpenAPI formats `date-time`, `date`, `int64`, and `int32`, but the validator reports them as unknown and ignores them. This makes the test output noisy and leaves those declared formats unchecked.

## Scope and contract

- Configure the schema-test validator to recognize every listed format used by the generated contract. Do not hide the warning by disabling format checks or changing the generated schema.
- Add durable cases that prove representative valid and invalid values are handled for `date` and `date-time`, and that `int32` and `int64` are recognized on their integer schemas.
- Preserve the existing schema, requiredness, nullability, and boundary assertions. Do not change API behavior, generated types, `contracts/openapi.yaml`, or production frontend code.
- Do not add a dependency unless the existing validator cannot support the required format checks; if a dependency is necessary, stop for owner approval because its manifest and lockfile are outside this ticket's declared paths.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T35.md`
- `harness/tickets/done/Dev-T35.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `frontend/src/api/schema.test.ts` is covered by the built-in `frontend/src/` allowance.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `schema-format-validation`: extend `frontend/src/api/schema.test.ts` so compiling and validating the generated schemas produces no unknown-format warnings for `date-time`, `date`, `int64`, or `int32`. Assert representative accepted and rejected date and date-time values, and assert the integer schemas still accept valid values and reject values outside their existing schema constraints.
- Keep all existing generated-contract assertions passing. The format checks must not weaken validation of other schema keywords or change any generated contract output.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- This ticket does not change API annotations or generated frontend types; do not run OpenAPI or API type generation.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; format exactly the Markdown paths in that commit and run `git diff --check`.

## One-time manual verification

None. The durable schema test must exercise the generated formats and produce no unknown-format warning.

## Acceptance criteria

- The frontend schema tests recognize and validate the generated `date-time`, `date`, `int64`, and `int32` formats without unknown-format warnings, as verified by `schema-format-validation`.
- Existing schema constraints and all other frontend behavior remain unchanged, and the frontend typecheck, tests, and production build pass.

## Optional: Specification changes

None.
