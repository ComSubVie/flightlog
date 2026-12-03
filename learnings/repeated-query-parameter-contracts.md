# Repeated Query Parameters Across Generated and Client Contracts

List-valued query parameters must align across server binding, generated schemas, and repeated client values.

## What Happened

In FlightLog Feature-T17, the original Implementor pass in run `Feature-T17-20261119-1914` identified the repeated `pilotKeys` query contract. Evaluators in runs `Feature-T17-20261119-2051` and `Feature-T17-20261119-2139` verified that `FlightImportPreviewQuery` binds `List<String> pilotKeys`, generated OpenAPI represents the parameter as an array, `frontend/src/services/flightlogApi.ts#flightImportQuery` appends every value, and `frontend/src/services/flightlogApi.test.ts` asserts the values through `URLSearchParams.getAll`. The public `FlightImportApiTest` also sends repeated query values.

## Takeaway

For list-valued query parameters, verify server binding, generated OpenAPI and tracked client declarations, and client serialization together. Append each value separately and test the resulting repeated parameters with `getAll`; a schema array or request type alone does not prove that the public client sends every value.

## History

- 2026-11-19 (FlightLog/Feature-T17, run `Feature-T17-20261119-2139`, Implementor initial pass and Evaluator verification): initial.
