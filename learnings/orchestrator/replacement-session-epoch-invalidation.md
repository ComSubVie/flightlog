# Invalidate Sessions When Replacing Accounts

Wholesale account restoration should rotate session identity so old tokens cannot revive when an account name or transfer key is reused.

## What Happened

In FlightLog Feature-T14 run `Feature-T14-20261118-2157`, the Implementor identified and Evaluators 1–4 verified replacement-time session epochs. `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportPeopleApplier.java#applyUsers` invalidates sessions on restored users; `UserAccount.invalidateSessions`, `AuthService.response`, and `JwtAuthenticationFilter` carry and compare the epoch against the live account. `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java#backupReplaceCompleteRestoresEveryCollectionAndRemapsRetainedHistory` reuses the ADMIN username and transfer key, proves old ADMIN and PILOT tokens fail after replacement, and verifies restored login.

## Takeaway

When replacing all accounts, issue a fresh session epoch for restored accounts and require authenticated tokens to match the current persisted epoch. Test an old token against restored account identity that reuses the same username/key, plus a successful fresh login. The cited test does not force literal numeric-ID reuse; do not claim that it does.

## History

- 2026-11-19 (FlightLog/Feature-T14, run `Feature-T14-20261118-2157`, Implementor discovery and Evaluator 1–4 verification): initial.
