# Old-Command Inventory When the New Command Starts With the Old Text

Replacing a command with a longer command that starts with the old text makes a literal `git grep` for the old command still match the updated line.

## What Happened

In FlightLog Optimization-T1 (run `Optimization-T1-20261221-1354`), the replaced command `node --test harness/scripts/run-ticket.node-test.mjs` is a prefix of the required eight-file command. After the documentation update in [Compliance-03.md](../harness/checks/Compliance-03.md) line 44 and [token-usage-backlog.md](../harness/token-usage-backlog.md) line 64, `git grep -n "node --test harness/scripts/run-ticket.node-test.mjs"` excluding `harness/tickets/`, `harness/runs/`, and `harness/archive/` still matched both updated lines. A boundary-aware search `git grep -nE 'node --test harness/scripts/run-ticket\.node-test\.mjs([^ ]|$)'` with the same exclusions returned no match. The Evaluator pass 1 recorded this observation in `harness/runs/Optimization-T1-20261221-1354/evaluation-1.md`; the current worktree and `harness/runs/Optimization-T1-20261221-1354/check-2/01-profile-1.log` reproduce it, and no separate probe log was retained.

## Takeaway

When a ticket asks for an old-command inventory after replacing a command with a longer command that starts with the old text, do not rely on a plain literal grep alone. Verify the exact new full command with a literal match, then use a boundary-aware pattern such as `old-command([^ ]|$)` to prove that no standalone old command remains. Record both results so a prefix match is not reported as a failure.

## History

- 2026-12-21 (FlightLog/Optimization-T1, run `Optimization-T1-20261221-1354`, Evaluator pass 1 candidate, Orchestrator persistence): initial.
