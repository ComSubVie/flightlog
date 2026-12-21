# Split Core Word-Target Tightening and Measurement Sync

Reach a split core's recorded word target with meaning-preserving tightening, and update every recorded measurement when the wording changes.

## What Happened

In FlightLog Agent-T89 (run `Agent-T89-20261221-0839`), the Orchestrator core baseline was 7,931 words against a target of at most 7,200. Pass 1 moved conditional clauses to procedures and tightened shared-rule wording meaning-preservingly to 7,187 words; the Implementor core measured 3,326 words against 3,400. Handoff-1 listed the tightenings in `harness/runs/Agent-T89-20261221-0839/rule-inventory.md` and updated both item 3 rows in `harness/token-usage-backlog.md`. Pass 2 restored the missing-coordinator capability rule to the core, giving 7,188 words. Pass 3 replaced the 14-word consolidated stop sentence with 25 words of separate branch clauses, raising the core to 7,199 words and core plus `tool-run.md` to 8,339, then updated the backlog item 3 rows and the rule inventory in the same pass. Evaluator pass 3 verified the four measured values with `wc -w` and accepted the change in `harness/runs/Agent-T89-20261221-0839/evaluation-3.md`.

## Takeaway

When a shared rule must stay in a split core and the core is slightly above its recorded word target, tighten wording meaning-preservingly instead of moving the shared rule. Record every tightening in the rule inventory with its scope check so reviewers can compare the obligation; do not merge branch-specific prohibitions with different scopes. When a later revision changes the core count, re-run `wc -w` and update every recorded value in the same pass: the backlog item rows, the rule inventory, and the handoff. Keep the measurement check on the four counts the ticket records: each core alone and each core plus its `tool-run.md` procedure.

## History

- 2026-12-21 (FlightLog/Agent-T89, run `Agent-T89-20261221-0839`, Implementor passes 1 and 3, Evaluator pass 3 verification): initial.
