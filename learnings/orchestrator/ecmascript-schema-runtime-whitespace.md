# ECMAScript Schema Runtime Whitespace

Generated ECMAScript schema patterns and backend string normalization must agree on blank and padded Unicode whitespace.

## What Happened

In FlightLog Feature-T20 continuation run `Feature-T20-20261124-0754`, Evaluator 1 found the generated request pattern accepted U+00A0 blank/padded values while Java `String.trim()` did not normalize them. Implementor pass 2 aligned request normalization and added public HTTP, backup, UI, and generated-schema engine-parity tests; Evaluator 2 verified the actual OpenAPI patterns with ECMAScript `RegExp` and the public API across 25 whitespace characters. Sources: `backend/src/main/java/com/flightlog/backend/airfield/AirfieldMetadata.java`, `frontend/src/api/schema.test.ts`, `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`, `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java`, and `frontend/src/features/resources/airfieldCoordinates.test.ts`.

## Takeaway

Test generated JSON Schema regexes with their specified consumer engine and compare accepted whitespace with the runtime's actual normalization. Include representative blank and padded inputs, Unicode whitespace, and non-whitespace negatives; Java regex tests alone do not establish ECMAScript parity.

## History

- 2026-11-24 (FlightLog/Feature-T20, run `Feature-T20-20261124-0754`, Evaluator 1 discovery and Implementor/Evaluator 2 verification): initial.
