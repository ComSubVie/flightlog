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

The frontend schema tests compile generated OpenAPI schemas with `@redocly/ajv`. The validator reported some generated formats as unknown and ignored them, making test output noisy and leaving those formats unchecked. The owner corrected the scope to "all generated-contract formats": `binary`, `date`, `date-time`, `double`, `int32`, `int64`, and `uri`.

## Scope and contract

- In `frontend/src/api/schema.test.ts`, configure the schema-test validator to recognize all seven formats. Test the generated schemas even if the validator already recognizes a format. Do not hide warnings, disable format checks, or change the generated schema.
- Preserve the existing `date`, `date-time`, `int32`, and `int64` assertions. Add coverage for `double` as a numeric format without adding precision or range rules beyond each generated schema. Cover `uri` with valid and invalid values consistent with the generated schema and its description.
- Treat `binary` as OpenAPI transport metadata. Compile generated request and response schemas that use it, and confirm it is recognized without warnings. Do not invent byte-encoding validation or weaken ordinary schema constraints.
- Prevent unknown-format warnings across the schema compilations in the whole `schema.test.ts` suite, not just the original format cases. The tests must exercise generated schemas for all seven formats.
- Preserve the existing schema, requiredness, nullability, and boundary assertions. Do not change API behavior, generated types, `contracts/openapi.yaml`, or production frontend code.
- Do not add a dependency or change the scope gate. If the required checks cannot be supported within this scope, stop for owner approval.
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

- `schema-format-validation`: compile generated schemas for each of the seven formats under warning capture, including formats the validator already knows. Use fresh compilation or equivalent isolation so a cached schema cannot bypass the warning assertion. Preserve the existing accepted and rejected `date` and `date-time` cases and the `int32` and `int64` valid, integer, and existing boundary cases.
- `schema-format-double`: compile `AirfieldRequest.latitude` from the generated contract. Accept representative fractional values and the generated inclusive bounds; reject a non-number and values outside those bounds. Do not impose extra numeric precision or range limits.
- `schema-format-uri`: compile the generated `AirfieldRequest.websiteUrl` schema. Accept representative absolute HTTP and HTTPS URLs and null; reject a relative URL, a malformed URL, and an otherwise valid URL longer than the generated 2048-character limit. These examples do not assert additional URI or runtime normalization rules.
- `schema-format-binary`: compile the generated multipart request schema for `PUT /api/models/{id}/image` and the generated `image/png` and `image/svg+xml` response schemas for `GET /api/models/{id}/image`. Assert warning-free compilation, acceptance of a string file value, and rejection of a missing required file or a non-string file value. Do not validate byte encoding.
- `schema-format-warning-surface`: capture and fail on unknown-format warnings from every generated-schema compilation in `schema.test.ts`, including the existing component and property tests and the added request and response cases. Preserve other warnings. Use a separate validator with a synthetic unknown format as a negative control to prove the warning check detects it; capture that control warning without leaking it into normal test output.
- Keep all existing generated-contract assertions passing. The format checks must not weaken validation of other schema keywords or change any generated contract output.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- This ticket does not change API annotations or generated frontend types; do not run OpenAPI or API type generation.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; format exactly the Markdown paths in that commit and run `git diff --check`.

## One-time manual verification

None. The durable schema tests cover all seven generated formats and the suite-wide warning check.

## Acceptance criteria

- The generated `date`, `date-time`, `int32`, and `int64` schemas retain their existing accepted, rejected, and boundary assertions, as verified by `schema-format-validation`.
- The generated `double` and `uri` schemas pass the accepted, rejected, and boundary cases in `schema-format-double` and `schema-format-uri`; the URI schema also accepts null. No extra numeric rules are added.
- The generated binary request and response schemas compile without unknown-format warnings, and the request retains its required-file and string constraints, as verified by `schema-format-binary`. No byte-encoding rule is added.
- All seven formats are exercised, including any already recognized by the validator. Generated-schema compilation throughout `schema.test.ts` produces no unknown-format warnings, and the warning check detects the negative control, as verified by `schema-format-validation` and `schema-format-warning-surface`.
- Existing schema constraints and all other frontend behavior remain unchanged, and the frontend typecheck, tests, and production build pass.

## Optional: Specification changes

None.
