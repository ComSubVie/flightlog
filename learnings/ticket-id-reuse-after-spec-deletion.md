# Ticket IDs Can Be Reused After Specification Deletion

Removing a completed specification without retaining a permanent allocation record can leave its ID available while same-ID run history remains.

## What Happened

In FlightLog Compliance-03 run `Compliance-03-20261202-0004`, the Auditor's retained C010/C035/C040 history shows that commit `ee59ce604fed9e8dde656a6e4e266f59a6a312f6` deleted the completed `harness/tickets/done/Agent-T1.md`; its parent plan recorded Agent-T1 as done. Commit `cfbc14a8a6b7b9b70d7a0d8a06bfee2f96947d3b` archived the earlier ticket, and later commit `a2f43bce30468b9df087d90cca586434bf3573c5` added a new open `harness/tickets/Agent-T1.md`. The Learner resolves earlier runs by the exact supplied ticket ID (`harness/roles/learner.md:1-3`). The Evaluator independently verified the reuse evidence using retained run records and repository history; no archived run contents were inspected. The current plan says IDs must never be reused (`harness/plan.md:17`).

## Takeaway

When a one-off specification is deleted but exact-ID run history remains, reusing its identifier can make historical run lookup ambiguous. Preserve this risk separately from the owner-approved remedy; do not infer a mapping, renumbering, or exception while the related ticket decisions remain open.

## History

- 2026-12-02 (FlightLog/Compliance-03, run `Compliance-03-20261202-0004`, Auditor discovery and Evaluator verification): initial.
