# OpenAPI Format Validator Registration

OpenAPI format keywords do not prove that a runtime schema validator registers each format.

## What Happened

In FlightLog Bug-T15 run `Bug-T15-20261205-2103`, Evaluator 1 found that `frontend/src/api/schema.test.ts` used `@redocly/ajv` with `strict: false`. A synthetic `FlightImportScope` probe accepted `not-a-date`, rejected a numeric date, and reported the unknown `date` format. The generated scope source is `backend/src/main/java/com/flightlog/backend/flight/FlightImportScope.java:8`, and the locked validator is AJV 8.11.2 in `frontend/package-lock.json`.

In FlightLog Dev-T35 run `Dev-T35-20261212-180013`, a predicate-only numeric format registration accepted `2_147_483_648` for a generated `int32` schema. The first check recorded the mismatch in `harness/runs/Dev-T35-20261212-180013/check-1/02-frontend-test.log:78-98`. Registering numeric formats as number-typed fixed the assertion in `frontend/src/api/schema.test.ts:97-104,178-202`; Evaluators verified the correction in the original run and its expanded-scope continuation `Dev-T35-20261212-1848`.

## Takeaway

Register custom string formats or test format validity separately before claiming that schema validation rejects an invalid date or other formatted string. Unknown-format warnings do not establish valid runtime validation.

For numeric OpenAPI formats such as `int32` and `int64`, register them with AJV as number-typed formats, such as `{ type: 'number', validate }`. A predicate-only registration may not validate values on an integer schema. Compile the generated schema and test representable values at and beyond its format boundaries; JavaScript numbers cannot exactly represent every `int64` value.

## History

- 2026-12-05 (FlightLog/Bug-T15, run `Bug-T15-20261205-2103`, Evaluator 1 discovery): initial.
- 2026-12-12 (FlightLog/Dev-T35, run `Dev-T35-20261212-180013`, Implementor pass 1 and Evaluator verification; rechecked in continuation `Dev-T35-20261212-1848`): added numeric OpenAPI format registration guidance for AJV.
