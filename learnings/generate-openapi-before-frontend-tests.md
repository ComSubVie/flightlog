# Generate OpenAPI Before Frontend Tests

A clean checkout needs the generated OpenAPI file before frontend schema tests run.

## What Happened

In FlightLog Dev-T33, `frontend/src/api/schema.test.ts` reads `../contracts/openapi.yaml`, which is generated and ignored. The release workflow runs `generateOpenApi` before frontend tests. The Implementor and Evaluator verified this ordering in Dev-T33 run `Dev-T33-20261209-2215`.

## Takeaway

When frontend tests read an ignored generated contract, generate it in the workflow before those tests. Do not commit the generated file unless the owning specification requires it.

## History

- 2026-12-10 (FlightLog/Dev-T33, run `Dev-T33-20261209-2215`, Implementor discovery and Evaluator verification, Orchestrator persistence): initial.
