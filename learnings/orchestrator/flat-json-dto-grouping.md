# Flat JSON DTO Grouping

Grouped record components can keep Java DTOs within style limits while `@JsonUnwrapped` preserves a flat external JSON shape.

## What Happened

In FlightLog Feature-T19 run `Feature-T19-20261120-2237`, the Implementor grouped related flight fields in `BackupDocument.FlightRecord` and `DevSeedData.Flight`, using `@JsonUnwrapped` so version-1 backup and dev-seed records remain flat. `BackupMergeApiTest`, `BackupExportApiTest`, and `DevSeedProfileTest` exercise the public serialized/imported shapes; the independent Evaluator verified these tests and `./gradlew checkstyleMain`.

## Takeaway

When constructor or record components exceed repository style limits, grouping related fields and unwrapping them at the JSON boundary can retain the public flat schema. Verify both generated/public JSON shape and deserialization/import behavior, and run the actual style check.

## History

- 2026-11-21 (FlightLog/Feature-T19, run `Feature-T19-20261120-2237`, Implementor pass 1 discovery and Evaluator pass 2 verification): initial.
