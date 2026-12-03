# Normalized Response Schema Patterns

Generated response patterns must describe the normalized values actually emitted, independently of more permissive request inputs.

## What Happened

In FlightLog Feature-T20 run `Feature-T20-20261123-2154`, Evaluator 3 verified that `AirfieldMetadata.MADB_ID_PATTERN` allowed padded values while both `AirfieldResponse` and exported `BackupDocument.AirfieldRecord` reused it for trimmed response values. The existing schema tests checked blanks but did not reject padded responses. The ticket remained unaccepted.

## Takeaway

Test generated request and response components separately with positive and negative examples, including padded values when output is normalized. For shared import/export DTOs, verify export requiredness and nullability separately from backward-compatible omitted input.

## History

- 2026-11-24 (FlightLog/Feature-T20, run `Feature-T20-20261123-2154`, Evaluator 3): initial.
