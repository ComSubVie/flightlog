# OpenAPI Customizer Schema-Name Targeting

A name-targeted `OpenApiCustomizer` does not follow new or renamed schemas automatically, so each schema-name list needs an exact generated-contract assertion.

## What Happened

In FlightLog Feature-T51 run `Feature-T51-20261229-1930`, `FlightContextSchemaCustomizer` in [FlightContext.java](../backend/src/main/java/com/flightlog/backend/flight/FlightContext.java:288) lists the target schema names `FlightRequest`, `FlightResponse`, and `FlightRecord` and adds the `null` enum member for `purpose` and the `exclusiveMinimum: 0` shape for `energyUsedWh` and `fuelUsedMl`. [FlightLogApiIntegrationTest.java](../backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java:549) asserts those generated shapes on all three schemas in the regenerated contract. Implementor candidate 2 also observed that the `"type": ["number", "null"]` spelling for the `JsonNode` request fields comes directly from their annotations and `implementation`, not from this customizer; the object-reference nullability limits remain covered by [openapi-nullable-reference-producer-shapes.md](openapi-nullable-reference-producer-shapes.md) and [springdoc-nullable-object-reference-customizer.md](springdoc-nullable-object-reference-customizer.md). Evaluator pass 1 verified the source and the regenerated contract assertions, and the Orchestrator checked the schema-name list and test method at the cited lines.

## Takeaway

When an `OpenApiCustomizer` changes properties only for named component schemas, treat the schema-name list as part of the contract: add an exact generated-contract test for every listed schema, and check the list whenever a new schema or renamed component should get the same shape. Do not assume annotation changes reach a name-targeted customizer. See [openapi-compatibility-schema-allowlist.md](openapi-compatibility-schema-allowlist.md) for the related allowlist mechanism.

## History

- 2026-12-29 (FlightLog/Feature-T51, run `Feature-T51-20261229-1930`, Implementor pass 1 candidate verified in part and Evaluator pass 1 candidate verified, independently checked by Orchestrator): initial.
