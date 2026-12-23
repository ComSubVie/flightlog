# SpringDoc String-Bound Positive Decimal Query Schema

A `String`-bound query field can still publish a positive-only decimal schema when it keeps `@DecimalMin(value = "0", inclusive = false)` beside `@Schema(type = "number", minimum = "0")`.

## What Happened

In FlightLog Feature-T42 run `Feature-T42-20261223-1428`, `ModelQueryController.ModelListQuery` in [ModelQueryController.java:75](../backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java:75) binds `minWeightGrams` and `maxWeightGrams` as `String` so the service can trim, blank-check, and validate them. The fields carry `@DecimalMin(value = "0", inclusive = false)` and `@Schema(type = "number", minimum = "0")`. The generated `contracts/openapi.yaml` emits `type: number`, `minimum: 0`, and `exclusiveMinimum: 0` with no `maximum` and no `format`, and `ModelFilterApiTest.generatedOpenApiDocumentsAllModelListQueryParameters` and `frontend/src/api/schema.test.ts` assert that shape; Evaluator pass 1 verified the emission through `harness/runs/Feature-T42-20261223-1428/check-2/01-profile-1.log` and `02-profile-2.log` (both exit 0) and recorded the review in `harness/runs/Feature-T42-20261223-1428/evaluation-1.md`. The parameter object is not `@Valid`-annotated, so service validation remains the authority for rejecting values. The earlier claim that `@Schema` alone did not emit `exclusiveMinimum` was not retained, so only this verified final shape is recorded.

## Takeaway

When a query bound as `String` must publish a positive-only decimal schema, pair `@Schema(type = "number", minimum = "0")` with `@DecimalMin(value = "0", inclusive = false)` and assert the generated `minimum` and `exclusiveMinimum` values in the contract tests. Keep the runtime trim, blank, and bound validation in the service and verify the emitted schema after a SpringDoc upgrade.

## History

- 2026-12-23 (FlightLog/Feature-T42, run `Feature-T42-20261223-1428`, Implementor pass 1 candidate verified by Evaluator pass 1): initial.
