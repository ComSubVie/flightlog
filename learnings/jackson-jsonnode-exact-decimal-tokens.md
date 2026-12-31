# Jackson JsonNode Exact Decimal Tokens

Jackson 3 `JsonNode` request fields parse decimal tokens as `DoubleNode` by default, so exact scale needs `JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS` and exact test mappers.

## What Happened

In FlightLog Feature-T51 run `Feature-T51-20261229-1930`, the Implementor needed exact decimal scale for the `JsonNode` flight context request fields. `ExactJsonNodeCustomizer` enables `USE_BIG_DECIMAL_FOR_FLOATS` on the Jackson 3 `JsonMapperBuilderCustomizer` in [FlightContext.java](../backend/src/main/java/com/flightlog/backend/flight/FlightContext.java:279), and the reading test mapper in [FlightContextApiTest.java](../backend/src/test/java/com/flightlog/backend/FlightContextApiTest.java:39) enables `USE_BIG_DECIMAL_FOR_FLOATS` and calls `JsonNodeFactory.withExactBigDecimals(true)`. The passing `createsReadsCorrectsAndClearsEveryContextFieldWithExplicitNulls` test asserts stored and returned scale values `12.50` and `123.4500`. Evaluator pass 1 independently verified the source, the test assertions, and the passing backend test evidence under `harness/runs/Feature-T51-20261229-1930/evidence/evaluator-1/backend-test-executed.log` (exit 0).

## Takeaway

When an API accepts exact decimal JSON numbers through `JsonNode`, enable `JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS` on the Jackson 3 mapper so the token keeps its `BigDecimal` value and scale; a `DoubleNode` can lose both. In Jackson 2 test mappers that read or compare the response, also set `JsonNodeFactory.withExactBigDecimals(true)` before asserting exact scale text.

## History

- 2026-12-29 (FlightLog/Feature-T51, run `Feature-T51-20261229-1930`, Implementor pass 1 candidate verified by Evaluator pass 1 and independently checked by Orchestrator): initial.
