# Optional Client Parameter Type Tests

Comparing an optional client argument with `string` does not prove that its non-null value is restricted.

## What Happened

In FlightLog Bug-T13 run `Bug-T13-20261205-1738`, Evaluator 1 found that a type test could accept `string | undefined` while checking that the whole type was not `string`. Evaluator 1 confirmed this with a strict TypeScript probe. The fixed assertions in `frontend/src/services/flightlogApi.test.ts` compare the optional argument to the generated optional type, compare its non-null form to the generated non-null form, and reject `string`.

## Takeaway

For an optional argument, test both its full type and its non-null type against the generated parameter. Also reject `string` on the non-null type so `string | undefined` cannot pass as a restricted union.

## History

- 2026-12-05 (FlightLog/Bug-T13, run `Bug-T13-20261205-1738`, discovered by Evaluator 1 and verified by Evaluator 3): initial.
