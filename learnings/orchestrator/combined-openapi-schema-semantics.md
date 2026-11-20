# Combined OpenAPI Schema Semantics

Validate nullable OpenAPI fields against the combined generated schema rather than inspecting a single keyword in isolation.

## What Happened

In FlightLog Feature-T6 run `Feature-T6-20261116-1438`, the generated schema declared nullable types but rejected null through sibling `not` and `enum` constraints. Evaluator probes against the actual generated OpenAPI exposed the contradiction; `frontend/src/api/schema.test.ts` now validates null, omission, required-nullable responses, valid values and rejection controls against the combined schemas.

In FlightLog Feature-T19 run `Feature-T19-20261120-2237`, a defaulted nullable request property also needed to remain optional in generated TypeScript. `frontend/package.json` uses `openapi-typescript --default-non-nullable false`; `frontend/src/api/schema.test.ts` checks the optional/nullable request and required response, and the Evaluator verified `npm run api:types` reproduces the tracked declaration.

## Takeaway

When OpenAPI constraints compose, test the actual generated property/component schema with a validator. Check representative valid and invalid values together with nullability, omission and response requiredness; separate assertions for `type`, `enum` or `not` can all pass while their composition is wrong.

For defaulted nullable requests, also verify the generator preserves request optionality in the tracked declaration. Keep the generator option and a test of the generated/runtime schema shape together.

## History

- 2026-11-17 (FlightLog/Feature-T6, run `Feature-T6-20261116-1438`, discovered by Evaluator and independently verified by Evaluator): initial.
- 2026-11-21 (FlightLog/Feature-T19, run `Feature-T19-20261120-2237`, Implementor pass 1 and Evaluator pass 2): added defaulted nullable request optionality guidance.
