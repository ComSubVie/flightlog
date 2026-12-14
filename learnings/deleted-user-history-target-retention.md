# Retain Historical User Targets Before Deleting an Account

Comments and audit entries that target a deleted user need the removed account's stable transfer key before the account row disappears, so later backup export and import can resolve the historical target.

## What Happened

In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, account deletion had to preserve comments and audit history while removing the user row. [UserHistoryRetainer.java](../backend/src/main/java/com/flightlog/backend/user/UserHistoryRetainer.java) preserves historical targets by setting `historicalTargetKey` to the account's stable transfer key on unkeyed USER-target comments and audits. [UserAccountDeleter.java](../backend/src/main/java/com/flightlog/backend/user/UserAccountDeleter.java) calls the retainer before deleting the account and records a retained `USER_DELETED` audit entry. [AccountDeletionHistoryApiTest.java](../backend/src/test/java/com/flightlog/backend/AccountDeletionHistoryApiTest.java) verifies manager-link removal, preserved profiles, flights, comments, and audit entries, and a backup export/restore round trip with the deleted user's historical targets. Evaluators 1 and 2 verified the behavior.

## Takeaway

Before deleting a principal that history references, stamp its stable transfer key onto existing unkeyed history targets, then delete the account and record any retained audit entry. Verify the behavior through backup export and import after deletion; an in-memory delete test does not prove the exported historical target remains resolvable. Follow the existing historical-target conventions rather than inventing a new key format.

## History

- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Implementor pass 1 discovery, Evaluators 1 and 2 verification): initial.
