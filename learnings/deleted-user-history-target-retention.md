# Retain Historical User Targets Before Deleting an Account

Comments and audit entries that target a deleted user need the removed account's stable transfer key before the account row disappears, so later backup export and import can resolve the historical target.

## What Happened

In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, account deletion had to preserve comments and audit history while removing the user row. [UserHistoryRetainer.java](../backend/src/main/java/com/flightlog/backend/user/UserHistoryRetainer.java) preserves historical targets by setting `historicalTargetKey` to the account's stable transfer key on unkeyed USER-target comments and audits. [UserAccountDeleter.java](../backend/src/main/java/com/flightlog/backend/user/UserAccountDeleter.java) calls the retainer before deleting the account and records a retained `USER_DELETED` audit entry. [AccountDeletionHistoryApiTest.java](../backend/src/test/java/com/flightlog/backend/AccountDeletionHistoryApiTest.java) verifies manager-link removal, preserved profiles, flights, comments, and audit entries, and a backup export/restore round trip with the deleted user's historical targets. Evaluators 1 and 2 verified the behavior.

In FlightLog Feature-T54 run `Feature-T54-20261230-0537`, single-flight flight deletion reused [FlightImportHistoryRetainer.java](../backend/src/main/java/com/flightlog/backend/flight/FlightImportHistoryRetainer.java), whose queries select rows with a null `historicalTargetKey`. [FlightService.java](../backend/src/main/java/com/flightlog/backend/flight/FlightService.java) records the new `FLIGHT_DELETED` audit entry before calling `retain(flight)`, so one retainer pass stamps the new audit and every existing comment and audit for the flight with the flight's `transfer_key`; the `FLIGHT_DELETED` stable-target assertion in [FlightDeletionApiTest.java](../backend/src/test/java/com/flightlog/backend/FlightDeletionApiTest.java) passed in `harness/runs/Feature-T54-20261230-0537/check-2/05-backend-test.log` (exit 0), and Evaluator pass 1 verified the ordering.

## Takeaway

Before deleting a principal that history references, stamp its stable transfer key onto existing unkeyed history targets, then delete the account and record any retained audit entry. When the retainer only stamps rows whose target key is null, record the new retained audit entry first and call the retainer once afterward, so the retainer's query sees the new row through the flush and stamps it in the same pass as the legacy rows. Verify the behavior through backup export and import after deletion; an in-memory delete test does not prove the exported historical target remains resolvable. Follow the existing historical-target conventions rather than inventing a new key format.

## History

- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Implementor pass 1 discovery, Evaluators 1 and 2 verification): initial.
- 2026-12-30 (FlightLog/Feature-T54, run `Feature-T54-20261230-0537`, Evaluator pass 1 candidate verified against source and retained test evidence, Orchestrator persistence): added the record-then-retain ordering detail.
