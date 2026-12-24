# OpenAPI Type Inference for Long Record Components

On a `Long` response record component, omit `type` from `@Schema` so springdoc infers `integer`, and set `format`, `minimum`, and `description` explicitly.

## What Happened

In FlightLog Feature-T44 run `Feature-T44-20261224-1835`, the Implementor added `flightCount` and `totalDurationSeconds` to [PilotResponse.java](../backend/src/main/java/com/flightlog/backend/pilot/PilotResponse.java) and [ModelResponse.java](../backend/src/main/java/com/flightlog/backend/model/ModelResponse.java). The Implementor reported that `@Schema(type = "integer", format = "int64", minimum = "0")` on a `Long` record component produced property `type: string` in the generated contract; that intermediate observation was not retained as a run log. Portions with `@Schema(format = "int64", minimum = "0", description = ...)` and no `type` produced `type: integer` with the expected constraints. `PilotModelFlightSummaryApiTest.openApiPilotAndModelFlightSummaryContractAndInventoriesRemainExact` checks the generated contract and passed in `harness/runs/Feature-T44-20261224-1835/check-2/05-backend-test.log` (exit 0). Evaluator pass 1 independently parsed the regenerated `contracts/openapi.yaml` and confirmed `type: integer`, `format: int64`, `minimum: 0`, no maximum, and no nullable branch in `harness/runs/Feature-T44-20261224-1835/evaluation-1.md`.

## Takeaway

For a `Long` response record component in this project, leave `type` out of `@Schema` and let the generator infer `integer` from the Java type. Set `format = "int64"`, `minimum = "0"`, and the required `description` explicitly, then check the generated property in the contract or an OpenAPI test. A hand-written `type = "integer"` can disagree with the generated property type.

## History

- 2026-12-24 (FlightLog/Feature-T44, run `Feature-T44-20261224-1835`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
