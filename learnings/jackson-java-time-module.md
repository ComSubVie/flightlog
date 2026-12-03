# Java Time Support in Custom Jackson Mappers

Manually constructed Jackson mappers need the Java Time module to deserialize fixture dates and timestamps.

## What Happened

In FlightLog Dev-T4, run `Dev-T4-20261115-2051`, the Implementor registered `JavaTimeModule` on the standalone `JsonMapper` in `backend/src/main/java/com/flightlog/backend/dev/DevSeedRunner.java` before reading the selected JSON. The Evaluator verified that the bundled and external fixtures' date and timestamp fields are imported through the dev profile and observed through the public API in `backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java`, tests `fixtureRelationshipsAndManagerPermissionsAreVisibleThroughPublicApi` and `externalFileReplacesAndExtendsUsingLocalKeysRegardlessOfArrayOrder`.

## Takeaway

When code constructs its own Jackson `ObjectMapper` or `JsonMapper` rather than using the application's configured mapper, explicitly register support for the `java.time` types present in its input model, and verify representative values through the actual deserialization and persistence path. This applies to the custom mapper and input format; it is not a reason to duplicate configuration on an application-managed mapper that already has the module.

## History

- 2026-11-15 (FlightLog/Dev-T4, run `Dev-T4-20261115-2051`, Implementor discovery and Evaluator verification): initial.
