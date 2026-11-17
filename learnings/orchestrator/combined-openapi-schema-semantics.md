# Combined OpenAPI Schema Semantics

Validate nullable OpenAPI fields against the combined generated schema rather than inspecting a single keyword in isolation.

## What Happened

In FlightLog Feature-T6 run `Feature-T6-20261116-1438`, the generated schema declared nullable types but rejected null through sibling `not` and `enum` constraints. Evaluator probes against the actual generated OpenAPI exposed the contradiction; `frontend/src/api/schema.test.ts` now validates null, omission, required-nullable responses, valid values and rejection controls against the combined schemas.

## Takeaway

When OpenAPI constraints compose, test the actual generated property/component schema with a validator. Check representative valid and invalid values together with nullability, omission and response requiredness; separate assertions for `type`, `enum` or `not` can all pass while their composition is wrong.

## History

- 2026-11-17 (FlightLog/Feature-T6, run `Feature-T6-20261116-1438`, discovered by Evaluator and independently verified by Evaluator): initial.
