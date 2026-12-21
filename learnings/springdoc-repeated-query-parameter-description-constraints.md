# SpringDoc Repeated Query Parameter Description and Array Constraints

A repeated query parameter keeps the same description on the parameter, schema, and items when `@Parameter` is combined with `@ArraySchema` descriptions.

## What Happened

In FlightLog Bug-T23 run `Bug-T23-20261221-0745`, the generated contract needed `defaultPilotIds` on both `POST /api/battery-transfers/preview` and `POST /api/battery-transfers/import` to keep the description `Default pilot IDs; repeat for each pilot` on the parameter, schema, and items while adding `minItems: 1`, `uniqueItems: true`, and `items.minimum: 1`. Implementor pass 1 combined `@Parameter(description = "Default pilot IDs; repeat for each pilot")` with `@ArraySchema(minItems = 1, uniqueItems = true, arraySchema = @Schema(description = "Default pilot IDs; repeat for each pilot"), schema = @Schema(description = "Default pilot IDs; repeat for each pilot", minimum = "1"))` on the `@RequestParam` in `backend/src/main/java/com/flightlog/backend/battery/BatteryImportController.java`. The regenerated contract, `backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java`, and `frontend/src/api/schema.test.ts` verified the exact parameter, schema, and item shapes, and Evaluator pass 1 independently confirmed the emitted contract.

## Takeaway

When a repeated `List` query parameter in generated OpenAPI must keep identical description text on the parameter, its array schema, and each item while adding array bounds or uniqueness, combine `@Parameter(description = ...)` with `@ArraySchema(minItems = ..., uniqueItems = ..., arraySchema = @Schema(description = ...), schema = @Schema(description = ..., minimum = ...))` on the `@RequestParam`. Regenerate the contract and assert exact JSON node values for the parameter, schema, and items, and verify the emission again after a SpringDoc upgrade.

## History

- 2026-12-21 (FlightLog/Bug-T23, run `Bug-T23-20261221-0745`, Implementor pass 1 discovery, Evaluator pass 1 verification, Orchestrator persistence): initial.
