# Duplicate Exact Sort-Union Assertions in Frontend API Tests

Adding an accepted sort value changes both the generated client declaration test and the typed API query contract test, so update both exact union assertions.

## What Happened

In FlightLog Feature-T64, adding `flightCount` and `lastFlightDate` to the `GET /api/airfields` `sort` enumeration changed the generated `AirfieldListSort` union. The test in `frontend/src/api/schema.test.ts` was updated, but `frontend/src/services/flightlogApi.test.ts:704` also asserts the same generated union with `expectTypeOf<NonNullable<AirfieldListQuery['sort']>>().toEqualTypeOf<'name' | 'latitude' | 'longitude' | 'elevationMeters' | 'visibility' | 'madbId'>()`. The stopped tool-managed run's retained frontend typecheck failed with `src/services/flightlogApi.test.ts(705,22): error TS2344` on that assertion (`harness/runs/Feature-T64-20270101-2030/evidence/frontend-typecheck.log`, exit 2). Ticket refinement `c2ea67af79d1cf473f367ce38bb127dc1601f057` added the file to the execution profile and required extending the union; continuation pass 1 commit `b7ced9c99530edf493c151d39f789771bdb65d13` updated it, after which `vue-tsc` passed (`harness/runs/Feature-T64-20270102-0909/evidence/frontend-typecheck.log`, exit 0) and Evaluator pass 1 reran it in `harness/runs/Feature-T64-20270102-0909/evidence/evaluator-frontend-typecheck.log` (exit 0), accepted in `harness/runs/Feature-T64-20270102-0909/evaluation-1.md`.

## Takeaway

When a ticket adds or removes an accepted value on a list query parameter, search the frontend test sources for exact `expectTypeOf` union assertions over the generated query type, not only `frontend/src/api/schema.test.ts`. Update every duplicate exact union assertion and include each matched test path in the execution profile.

## History

- 2027-01-02 (FlightLog/Feature-T64, run `Feature-T64-20270102-0909`, prior stopped run `Feature-T64-20270101-2030` evidence, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
