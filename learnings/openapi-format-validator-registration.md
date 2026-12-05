# OpenAPI Format Validator Registration

OpenAPI format keywords do not prove that a runtime schema validator registers each format.

## What Happened

In FlightLog Bug-T15 run `Bug-T15-20261205-2103`, Evaluator 1 found that `frontend/src/api/schema.test.ts` used `@redocly/ajv` with `strict: false`. A synthetic `FlightImportScope` probe accepted `not-a-date`, rejected a numeric date, and reported the unknown `date` format. The generated scope source is `backend/src/main/java/com/flightlog/backend/flight/FlightImportScope.java:8`, and the locked validator is AJV 8.11.2 in `frontend/package-lock.json`.

## Takeaway

Register custom string formats or test format validity separately before claiming that schema validation rejects an invalid date or other formatted string. Unknown-format warnings do not establish valid runtime validation.

## History

- 2026-12-05 (FlightLog/Bug-T15, run `Bug-T15-20261205-2103`, Evaluator 1 discovery): initial.
