# Complete-Inventory OpenAPI Tests Reserve Property Names Globally

A complete-inventory OpenAPI test can reject a new response schema that reuses a property name the test reserves for other schemas.

## What Happened

In FlightLog Feature-T45 prior run `Feature-T45-20261224-1958`, the backend suite failed at check attempt 5 (`harness/runs/Feature-T45-20261224-1958/check-5/05-backend-test.log`, exit 1, 341 tests, 2 failed). `OpenApiResponseRequirednessTest.pilotAndModelResponseFlightSummarySchemasAreExactAndRequired` and `PilotModelFlightSummaryApiTest.openApiPilotAndModelFlightSummaryContractAndInventoriesRemainExact` iterate every OpenAPI component schema and assert that only `PilotResponse` and `ModelResponse` expose `flightCount` or `totalDurationSeconds`. The ticket-required `FlightStatisticsResponse` and its nested schemas expose those names, so the two tests could not pass. Ticket refinement `ced677347568566aa43c482d3f7f449a9679d9e9` added both exact test paths to the execution profile and tasked a minimal exemption in `flight-statistics-openapi-contract`; pass 1 commit `6ac93a2b3c2405c0c9ae04635ee5b3120fa1515f` added a `FLIGHT_SUMMARY_SCHEMAS` exemption in both tests while keeping the blanket assertion for all other schemas. Continuation Evaluator pass 1 verified the passing suite in `harness/runs/Feature-T45-20261224-2133/evidence/evaluator-backend-test.log` (exit 0) and pass 4 re-verified it in `evaluator4-backend-test.log` (exit 0).

In FlightLog Feature-T56 continuation run `Feature-T56-20261230-1147`, `PilotModelFlightSummaryApiTest` added `FlightDayResponse` to `FLIGHT_SUMMARY_SCHEMAS` and also called its existing `assertFlightSummarySchema` helper for `FlightDayResponse` (exact properties, required set, nullable set, and `flightCount`/`totalDurationSeconds` shapes) while the loop kept rejecting those property names on every other schema; the backend suite passed 405 tests (`harness/runs/Feature-T56-20261230-1147/evidence/backend-test.log`, exit 0) and Evaluator pass 1 verified the allowance in `harness/runs/Feature-T56-20261230-1147/evaluation-1.md`.

## Takeaway

Before adding a response schema that reuses a metric property name such as `flightCount` or `totalDurationSeconds`, search the backend tests for complete-inventory assertions over OpenAPI component properties. When an existing test reserves those names globally, include its exact path in the execution profile and allow only the new schema family in its reservation set. When the allowlist admits the new schema, prove its exact shape in that test with the existing exact-schema assertion helper instead of adding only the schema name.

## History

- 2026-12-24 (FlightLog/Feature-T45, runs `Feature-T45-20261224-1958` and `Feature-T45-20261224-2133`, prior-run Implementor candidate independently verified by continuation Evaluator pass 1 and persisted by Orchestrator closeout): initial.
- 2026-12-30 (FlightLog/Feature-T56, run `Feature-T56-20261230-1147`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): added the exact-schema proof for allowlisted schemas.
