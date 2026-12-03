# Flush Replacement Deletes Before Reusing Stable Keys

When a full database replacement reuses unique identities, flush queued deletions before inserting the restored records.

## What Happened

In FlightLog Feature-T14 run `Feature-T14-20261118-2157`, the Implementor identified that replacement deletes existing dependent and principal records, then flushes the user repository before applying the incoming snapshot. Evaluators 1–4 independently verified the ordering in `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportApplicationApplier.java#replace` and the restored-identity behavior in `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java#backupReplaceCompleteRestoresEveryCollectionAndRemapsRetainedHistory`. The test reuses the destination ADMIN's username and transfer key and verifies the complete public export after commit.

## Takeaway

For this JPA replacement path, delete dependent records before principals and flush queued deletes before inserting snapshot records that may reuse unique transfer keys or usernames. Verify persisted post-commit state through the public export; successful in-memory mapping alone does not establish that the database accepted reused identities. This guidance is specific to the replacement persistence boundary.

## History

- 2026-11-19 (FlightLog/Feature-T14, run `Feature-T14-20261118-2157`, Implementor discovery and Evaluator 1–4 verification): initial.
