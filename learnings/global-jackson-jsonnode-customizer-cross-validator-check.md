# Global Jackson JsonNode Customizer Cross-Validator Check

A `JsonMapperBuilderCustomizer` that changes `JsonNode` number node classes process-wide needs a re-check of every other `JsonNode` request validator.

## What Happened

In FlightLog Feature-T51 run `Feature-T51-20261229-1930`, `ExactJsonNodeCustomizer` in [FlightContext.java](../backend/src/main/java/com/flightlog/backend/flight/FlightContext.java:251) enables `JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS` for the whole Spring Jackson 3 mapper so flight context decimals keep their scale. Another request field also uses `JsonNode`: `cycles` in `BatteryUpdateRequest`, validated by `BatteryService.applyCycles` in [BatteryService.java](../backend/src/main/java/com/flightlog/backend/battery/BatteryService.java:188). That validator accepts only `isIntegralNumber() && canConvertToInt()`, and a `DecimalNode` from a float token is still not integral while integer tokens stay integral, so the 364-test backend suite passes. Evaluator pass 1 verified the validator predicate and the passing suite (`harness/runs/Feature-T51-20261229-1930/evidence/evaluator-1/backend-test-executed.log`, exit 0), and the Orchestrator checked both source locations.

## Takeaway

When a global mapper customizer changes how `JsonNode` tokens become nodes, inspect every other `JsonNode` request validator and confirm its node-class predicates (`isIntegralNumber`, `isNumber`, `canConvertToInt`, and similar) keep the same accepted and rejected input sets. Run the full backend suite after the change; a passing targeted test does not cover the other validators.

## History

- 2026-12-29 (FlightLog/Feature-T51, run `Feature-T51-20261229-1930`, Evaluator pass 1 candidate verified in source, independently checked by Orchestrator): initial.
