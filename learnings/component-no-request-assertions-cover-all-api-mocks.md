# Component No-Request Assertions Cover All API Mocks

Asserting only the main fetch mock call count does not prove that a UI interaction sent no API request.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-0807`, Evaluator pass 1 found that the Aeroclub component no-request assertion in `frontend/src/features/resources/airfieldAeroclub.test.ts` checked only `mocks.get`. Opening the control could have called another mocked API function without failing the test. Pass 2 snapshots and compares call counts for all eight mocked API functions (`get`, `shares`, `pilots`, `models`, `fields`, `flights`, `comments`, `audit`) after hover open and after each toggle. The Evaluator verified the component test with a fresh `npm test` run.

## Takeaway

When a component test proves that a UI interaction sends no API request, snapshot and compare the call counts of every mocked API function, not only the main fetch. Recheck the counts after each interaction phase that must remain request-free.

## History

- 2026-12-15 (FlightLog/Feature-T26, run `Feature-T26-20261215-0807`, Evaluator pass 1 finding R1, Implementor pass 2, and Evaluator pass 2): initial.
