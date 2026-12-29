# Verify the Baseline Frontend Suite Before Starting a Frontend Ticket

A ticket that changes any frontend path runs the full frontend suite, so an unrelated baseline failure blocks its check and commit.

## What Happened

In FlightLog Bug-T31 run `Bug-T31-20261229-1451`, Implementor pass 1 wrote the required nginx configuration test and ran the shared `check` command. The Vitest portion passed 33 files and 619 tests, but the full `npm test` command failed at `frontend/tools/user-guide.node-test.mjs:3036` with `AssertionError [ERR_ASSERTION]: admin names overrides`, expected `/Per-battery pilot overrides/u` (`harness/runs/Bug-T31-20261229-1451/check-1/04-frontend-test.log`, exit 1). The stale guide assertion belonged to the then-open ticket Bug-T32 (now `harness/tickets/done/Bug-T32.md`), and a failed check blocked `commit`. After Bug-T32 was implemented and merged as `0a926feb37db93563443c07de32e8f54dbf51a3d`, the same full `npm test` command passed in `harness/runs/Bug-T31-20261229-1516/evidence/evaluator-1/06-frontend-test.log`, exit 0.

## Takeaway

Before starting a tool-managed ticket that changes any `frontend/` path, run `cd frontend && npm test` on the baseline or resolve any unrelated baseline failure first. The shared `check` command runs the whole frontend suite, including the Node guide tests, so an unrelated pre-existing failure blocks `check` and `commit` even when the new test passes. The baseline check is a diagnostic and does not replace the ticket's own verification.

## History

- 2026-12-29 (FlightLog/Bug-T31, runs `Bug-T31-20261229-1451` and `Bug-T31-20261229-1516`, Implementor pass 1 candidate verified by Evaluator pass 1 and persisted by Orchestrator at human-acceptance closeout): initial.
