# Raw JsonNode Request Field With Object Additional-Properties Schema

Annotating a raw `JsonNode` request field with `@Schema(implementation = Map.class, types = {"object"}, additionalProperties = USE_ADDITIONAL_PROPERTIES_ANNOTATION, additionalPropertiesSchema = String.class)` keeps manual validation while generating an object schema with string additional properties.

## What Happened

In FlightLog Feature-T59 run `Feature-T59-20261231-1459`, [SavedViewRequest.java](../backend/src/main/java/com/flightlog/backend/savedview/SavedViewRequest.java:17) declares the `filters` field as a raw `JsonNode` with that `@Schema` annotation. [SavedViewFilters.java](../backend/src/main/java/com/flightlog/backend/savedview/SavedViewFilters.java:34) validates the node manually so unknown keys and non-string values return the ticket's exact `400` messages. The generated `SavedViewRequest` component in `contracts/openapi.yaml` has `type: object` and `additionalProperties: {type: string}`, and the generated OpenAPI and backend test runs passed in `harness/runs/Feature-T59-20261231-1459/check-5/01-profile-1.log` and `05-backend-test.log` (both exit 0). Evaluator pass 1 verified the annotation pattern and excluded an unretained development observation about simpler annotations (`harness/runs/Feature-T59-20261231-1459/evaluation-1.md`).

## Takeaway

When a request field needs raw JSON validation messages that Bean Validation cannot express, keep the Java field as `JsonNode`, validate it in a small helper class, and put `@Schema(implementation = Map.class, types = {"object"}, additionalProperties = Schema.AdditionalPropertiesValue.USE_ADDITIONAL_PROPERTIES_ANNOTATION, additionalPropertiesSchema = String.class, description = ...)` on the component so the generated schema stays an object with string additional properties. Assert the generated component shape in the contract test. This pattern is verified for this project's SpringDoc setup; recheck the generated schema after a generator upgrade.

## History

- 2026-12-31 (FlightLog/Feature-T59, run `Feature-T59-20261231-1459`, Implementor candidate verified by Evaluator pass 1 and pass 2, Orchestrator persistence): initial.
