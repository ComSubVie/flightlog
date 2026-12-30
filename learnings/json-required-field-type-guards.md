# JSON Required Field Type Guards Before Coercive Reads

Expected-zero or expected-default assertions on required JSON response fields must assert presence and JSON type before coercive `JsonNode` reads.

## What Happened

In FlightLog Feature-T57 continuation run `Feature-T57-20261230-1539` pass 2 evaluation (finding F3 in `harness/runs/Feature-T57-20261230-1539/evaluation-2.md`), [RegisterSearchApiTest.java](../backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java) at commit `2a3215998d0ef96e0b8d63d2c3547ed950278e91` asserted expected-zero and expected-default values on required response fields through Jackson `JsonNode.path(...).intValue()`, `.longValue()`, and `.size()`. A missing, null, or wrong-type `page`, `size`, `fieldErrors`, `content`, `totalElements`, or `totalPages` satisfied those assertions (source observation, not a retained run failure).

Pass 3 commit `b64145724bc329d605c15aecb98467dec6e864f6` added `assertPageShape` and `assertErrorShape` with exact property-name sets and `isIntegralNumber()`, `isArray()`, and `isObject()` guards before value reads on every page and error body; the backend suite passed in `harness/runs/Feature-T57-20261230-1539/evidence/evaluator-3/24-backend-test-rerun.log` (exit 0, 410 tests). Evaluator pass 3 verified the guards in the same file and run.

## Takeaway

Before reading a required JSON response field with `JsonNode.path(...).intValue()`, `.longValue()`, `.size()`, or a similar coercive accessor, assert that the field is present and has the expected JSON type (`isIntegralNumber()`, `isArray()`, `isObject()`, `isTextual()`) or compare the exact property-name set of the body. Coercive reads return `0` or an empty size for missing, null, or wrong-type values, so an expected-zero assertion passes when the field is absent. Keep the value assertion after the guard. Related: [openapi-required-array-membership.md](openapi-required-array-membership.md) and [nullable-required-field-known-value-assertions.md](nullable-required-field-known-value-assertions.md).

## History

- 2026-12-30 (FlightLog/Feature-T57, run `Feature-T57-20261230-1539`, Evaluator pass 2 finding F3, Implementor pass 3 fix verified by Evaluator pass 3, Orchestrator persistence): initial.
