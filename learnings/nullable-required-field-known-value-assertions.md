# Required Nullable Field Tests Assert Both Sides

When a required response field is nullable, assert the exact null case and the exact stored non-null value for a seeded known record.

## What Happened

In FlightLog Feature-T34 run `Feature-T34-20261219-135010`, Evaluator pass 1 found that `backend/src/test/java/com/flightlog/backend/BatteryHealthApiTest.java` accepted `cycles` as null or integer for every battery and asserted explicit null only for the unknown-cycles battery, so an always-null or wrong-value regression would still pass. Implementor pass 2 added exact non-null `cycles` assertions (`0`, `4`, and `101`) for seeded known batteries while keeping the explicit-null unknown-cycles assertion. The backend test passed in check-4 and check-5, and Evaluator pass 2 verified the fix on commit `b1bcbf9d7623b9cea4f979bab97867e6c7fe48e5`.

## Takeaway

For a required nullable response field, assert both sides: exact explicit null for a seeded unknown case and the exact stored non-null value for a seeded known case, in addition to JSON type and schema requiredness assertions. Schema and null-acceptance checks alone do not prove that the runtime emits the known stored value. See `learnings/combined-openapi-schema-semantics.md` for the generated-schema nullability checks.

## History

- 2026-12-19 (FlightLog/Feature-T34, run `Feature-T34-20261219-135010`, Evaluator pass 1 finding, Implementor pass 2 fix, Evaluator pass 2 verification): initial.
