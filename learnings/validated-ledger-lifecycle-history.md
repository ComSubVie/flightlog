# Validated Ledger Lifecycle History

When an amendment path permits lifecycle ledger commits, validate the current ledger against the recorded start state plus validated history instead of a pinned start hash.

## What Happened

In FlightLog ticket Agent-T69 run `Agent-T69-20261214-213025`, the Implementor updated paused-run amendment support in [run-ticket.mjs](../harness/scripts/run-ticket.mjs). The independent Evaluator pass 1 on an earlier revision found that comparing `harness/plan.md` only with `state.planExpectedHash` rejected an exact approved ticket commit that changed the ticket row status to `awaiting-human`, and also rejected a separate pause ledger commit. The revised implementation validates the ledger through `verifyLedgerBinding`, `validateChain`, `amend`, `verifyBinding`, and closeout row handling. Accepted and denied cases are in the `amendment-boundaries` test in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs).

## Takeaway

Permit a validated ticket-row lifecycle status change inside the allowed commit or as a separate ledger commit, then derive the current expected ledger from the validated history. Keep rejecting unrelated plan edits, `done` transitions, wrong rows, and unrecorded worktree edits. Add a positive lifecycle test that runs later check and closeout, not only negative ledger tests.

## History

- 2026-12-14 (FlightLog/Agent-T69, run `Agent-T69-20261214-213025`, Implementor and Evaluator pass 1): initial.
