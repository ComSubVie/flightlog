# Direct Springdoc Query Enum Defaults

For defaulted query parameters, verify that generated OpenAPI contains both the allowed values and the default.

## What Happened

In FlightLog Bug-T13 run `Bug-T13-20261205-1721`, Implementor pass 1 added direct `@Schema(defaultValue = "merge", allowableValues = {"merge", "replace"})` annotations to both backup `@RequestParam` values. Evaluator pass 3 in continuation run `Bug-T13-20261205-1738` confirmed that fresh generated OpenAPI contains both the enum and default for preview and import. The source annotations are in `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupImportController.java`, and `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java#assertBackupModeParameter` checks the generated parameters.

## Takeaway

When a defaulted query parameter must also be an enum, verify the generated OpenAPI after adding the direct `@Schema` values. This result is verified for the current Springdoc setup; it does not establish how a nested `@Parameter` schema behaves.

## History

- 2026-12-05 (FlightLog/Bug-T13, original run `Bug-T13-20261205-1721` Implementor pass 1; continuation run `Bug-T13-20261205-1738` Evaluator pass 3): initial.
