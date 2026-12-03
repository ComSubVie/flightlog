# Synchronous MockMvc Fixture Lifetime

Test-managed rollback and explicit context disposal can bound synchronous MockMvc fixture and H2 database lifetimes.

## What Happened

In FlightLog Dev-T12 run `Dev-T12-20261201-1113`, the Implementor isolated the public boundary scenario with a test transaction and disposed its unique Spring context after the class in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java`. The Evaluator's transaction probe verified that public H2 table counts returned to their pre-test values and observed the JPA factory and pool closing after the class. The default full suite passed, but the cause of earlier intermittent serializer-stage out-of-memory failures was not established.

## Takeaway

For synchronous MockMvc operations that participate in the test transaction, verify rollback across all affected tables rather than assuming it. When a class owns a unique in-memory database, verify its context and pool close at the intended lifecycle boundary; do not infer that this alone fixes unrelated memory failures or covers asynchronous work.

## History

- 2026-12-01 (FlightLog/Dev-T12, run `Dev-T12-20261201-1113`, Implementor change and Evaluator verification): initial.
