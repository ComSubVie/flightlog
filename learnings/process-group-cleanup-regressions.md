# Process-Group Cleanup Regression Coverage

Process-owning launchers need tests that prove owned descendants stop while unrelated processes survive.

## What Happened

In FlightLog Dev-T4, run `Dev-T4-20261115-2051`, the Implementor's root `run-dev` target in `Makefile` signals the process groups it starts. The Evaluator found that the first `DevCommandContractTest` launcher replaced itself with a single `sleep`, so checking its direct PID did not prove descendant cleanup. Revision 1 added `rootTargetStopsOwnedProcessGroupsAndPreservesUnrelatedGroupOnNormalStop` and `backendStartupFailureStopsOwnedGroupsPreservesUnrelatedGroupAndFailsTarget` in `backend/src/test/java/com/flightlog/backend/DevCommandContractTest.java`; independent evaluation verified that both paths track owned PIDs/PGIDs, assert owned group termination and unrelated-group survival, and verify startup failure reaches the root command's nonzero exit.

## Takeaway

For a launcher that owns child process groups, a lifecycle regression should create at least one owned descendant and a separate unrelated synthetic process group. Check both ordinary shutdown and startup failure, verify the owned group has no live members, verify the unrelated process remains alive, and clean up only exact test-owned PIDs or groups. A direct-child-only check can pass even when descendants leak; broad process termination is not a safe substitute.

## History

- 2026-11-15 (FlightLog/Dev-T4, run `Dev-T4-20261115-2051`, Implementor discovery and Evaluator finding/verification): initial.
