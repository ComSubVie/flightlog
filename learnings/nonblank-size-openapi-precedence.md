# Nonblank Size OpenAPI Precedence

The OpenAPI generator can let the default minimum from max-only `@Size` override a nonblank field's explicit schema minimum.

## What Happened

In FlightLog Dev-T12 run `Dev-T12-20261201-1113`, the Implementor's original and experimental MockMvc captures showed that changing the six request fields from `@Size(min = 1, max = ...)` to max-only `@Size` generated `minLength: 0` despite their `@NotBlank` and `@Schema(minLength = 1)` hints. The Evaluator independently reproduced the difference and verified that restoring the minima reproduced the complete original components. The final declarations and durable checks are in `backend/src/main/java/com/flightlog/backend/pilot/PilotRequest.java` and `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`.

## Takeaway

When simplifying Bean Validation annotations, compare complete generated request components against a baseline instead of assuming annotation semantics and generator precedence coincide. With this project's SpringDoc 3.0.0 and swagger-core 2.2.38, retain the explicit size minimum when the published schema must remain structurally identical; rerun the comparison after generator upgrades.

## History

- 2026-12-01 (FlightLog/Dev-T12, run `Dev-T12-20261201-1113`, Implementor discovery and Evaluator verification): initial.
