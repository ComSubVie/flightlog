# Branch Prohibition Consolidation Scope

Merging two branch-specific prohibitions into one shared sentence can widen the narrower branch's prohibition.

## What Happened

In FlightLog Agent-T89 (run `Agent-T89-20261221-0839`), pass 2 replaced the draft-stop sentence "Do not dispatch the Ticket Author automatically or modify the ticket." and the merged-pointer sentence "Do not edit the ticket or dispatch the Ticket Author." at `harness/roles/orchestrator.md:27` with "In either stop case, do not edit the ticket or dispatch the Ticket Author." to reduce the Orchestrator core word count. Evaluator pass 2 found in `harness/runs/Agent-T89-20261221-0839/evaluation-2.md` Finding 1 that this made the draft-stop prohibition absolute and replaced "modify" with "edit". The Implementor handoff and `harness/runs/Agent-T89-20261221-0839/rule-inventory.md:87` admitted the stronger scope. Pass 3 commit `549c2b17fb5747b94811ff852ed567c2b1378336` restored separate scope-qualified clauses: "Draft stop: do not dispatch the Ticket Author automatically or modify the ticket. Merged-pointer stop: do not edit the ticket or dispatch the Ticket Author." Evaluator pass 3 accepted the fix in `harness/runs/Agent-T89-20261221-0839/evaluation-3.md`.

## Takeaway

When tightening a role contract to meet a word target, do not merge branch-specific prohibitions into one shared sentence unless every branch keeps the same qualifier and the same prohibited action. Compare each branch with the baseline wording during review. If the consolidated wording changes one branch's scope, treat it as new policy instead of meaning-preserving tightening and keep separate clauses. The separate clauses can still be compact; here the wording cost 11 words but stayed within the 7,200-word target.

## History

- 2026-12-21 (FlightLog/Agent-T89, run `Agent-T89-20261221-0839`, Evaluator pass 2 finding 1, Implementor pass 3, Evaluator pass 3 verification): initial.
