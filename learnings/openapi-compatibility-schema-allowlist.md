# OpenAPI Compatibility Schema Allowlist

A component schema property receives the normalized nullable or positive-decimal shape only when its schema name is listed in `OpenApiConfiguration.compatibilitySchemaSemantics`.

## What Happened

In FlightLog Compliance-02 run `Compliance-02-20261227-2119`, Auditor pass 1 observed that `backend/src/main/java/com/flightlog/backend/config/OpenApiConfiguration.java:59-78` applies `makeNullableReference` to the `batteryCompatibility` property of `ModelRequest`, `ModelUpdateRequest`, and `ModelResponse`; applies `makePositiveDecimal` to the weight properties of `BatteryCompatibilityRequest`, `BatteryCompatibilityResponse`, `BatteryRequest`, and `BatteryResponse`; and applies nullable enum or reference helpers to named flight and airfield components. In the regenerated contract, `BatteryRequest.weightGrams` had the normalized combined `anyOf` positive-number shape with `minimum: 0`, while `BatteryUpdateRequest.weightGrams`, whose schema name is absent from the allowlist, kept `type: ["number","null"]` with `exclusiveMinimum: 0` and no `minimum`. Evidence: `harness/runs/Compliance-02-20261227-2119/report.md`, `harness/runs/Compliance-02-20261227-2119/commands.md` entries 48, 58, and 81, and `harness/runs/Compliance-02-20261227-2119/schema-dump-1.txt`. The Orchestrator independently checked the customizer source and the retained schema dump against the Auditor candidate.

## Takeaway

When adding or renaming a component with a nullable reference, nullable positive-decimal, or nullable enum property that should use the project's normalized schema shape, list its exact schema name in `OpenApiConfiguration.compatibilitySchemaSemantics` and verify the regenerated component. A schema name outside the allowlist keeps the raw swagger-core shape even when the Java type and annotations look similar; never hand-edit the generated contract.

## History

- 2026-12-27 (FlightLog/Compliance-02, run `Compliance-02-20261227-2119`, Auditor pass 1 candidate verified by Orchestrator): initial.
