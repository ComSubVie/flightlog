# Split Core Word-Target Tightening and Measurement Sync

Reach a split core's recorded word target with meaning-preserving tightening, and update every recorded measurement when the wording changes.

## What Happened

In FlightLog Agent-T89 (run `Agent-T89-20261221-0839`), the Orchestrator core baseline was 7,931 words against a target of at most 7,200. Pass 1 moved conditional clauses to procedures and tightened shared-rule wording meaning-preservingly to 7,187 words; the Implementor core measured 3,326 words against 3,400. Handoff-1 listed the tightenings in `harness/runs/Agent-T89-20261221-0839/rule-inventory.md` and updated both item 3 rows in `harness/token-usage-backlog.md`. Pass 2 restored the missing-coordinator capability rule to the core, giving 7,188 words. Pass 3 replaced the 14-word consolidated stop sentence with 25 words of separate branch clauses, raising the core to 7,199 words and core plus `tool-run.md` to 8,339, then updated the backlog item 3 rows and the rule inventory in the same pass. Evaluator pass 3 verified the four measured values with `wc -w` and accepted the change in `harness/runs/Agent-T89-20261221-0839/evaluation-3.md`.

In FlightLog Agent-T93 (run `Agent-T93-20261221-1603`), the Implementor tightened all changed paragraphs of `harness/roles/orchestrator.md` to meet the 7,200-word core target while adding new rules, reaching 6,776 words. Independent Evaluator pass 1 returned `revise` with findings F1 to F8 in `harness/runs/Agent-T93-20261221-1603/evaluation-1.md` at implementation commit `dfb27bc700911697ec5c74e3d46df212a6a3924c`: normative words such as `explicitly`, `exactly`, `only`, `before`, and `until` were dropped, a mandatory target-existence verification step was lost, and ticket-named paragraph openings were rewritten. Pass 2 restored the wording and added compensating cuts, ending at 6,759 core words and 8,495 combined with `tool-run.md` against targets of 7,200 and 8,500. Independent Evaluator pass 2 accepted the change in `harness/runs/Agent-T93-20261221-1603/evaluation-2.md` at commit `4a1716ae92ff423ebc4ef8021170fa5ad8d31e3c`, and its own review noted that the pass 1 combined count of 8,499 left only one word of headroom for fixes.

## Takeaway

When a shared rule must stay in a split core and the core is slightly above its recorded word target, tighten wording meaning-preservingly instead of moving the shared rule. Record every tightening in the rule inventory with its scope check so reviewers can compare the obligation; do not merge branch-specific prohibitions with different scopes. When a later revision changes the core count, re-run `wc -w` and update every recorded value in the same pass: the backlog item rows, the rule inventory, and the handoff. Keep the measurement check on the four counts the ticket records: each core alone and each core plus its `tool-run.md` procedure.

When a defensive rule is duplicated in a split core and the word budget is tight, remove the duplicate from one paragraph and keep the rule in its owning paragraph. Record the deduplication in the handoff so reviewers can confirm that no rule was dropped, weakened, or moved.

When you reword paragraphs to meet a word target, run a per-paragraph word-level diff against the baseline. Check every deleted normative word such as `explicitly`, `exactly`, `only`, `before`, `until`, and `still`, every verification sentence, and every ticket-quoted phrase. After a revision restores findings, also diff the restore commit against the previous implementation commit, because the compensating cuts are the next place a qualifier can drop. Do not replace a ticket-quoted phrase with a synonym unless the following imperative clause still carries the full obligation; when in doubt, keep the quoted wording. Leave headroom in the combined target or plan the compensating cuts before claiming the target is met.

## History

- 2026-12-21 (FlightLog/Agent-T89, run `Agent-T89-20261221-0839`, Implementor passes 1 and 3, Evaluator pass 3 verification): initial.
- 2026-12-21 (FlightLog/Agent-T93, run `Agent-T93-20261221-1603`, Evaluator passes 1 and 2 candidates, Implementor pass 2, Evaluator pass 2 verification, Orchestrator persistence): added word-diff, qualifier-loss, restore-commit, synonym, and headroom guidance.
- 2026-12-21 (FlightLog/Agent-T98, run `Agent-T98-20261221-1640`, Implementor pass 1 candidate, Evaluator pass 1 verification and persistence): added duplicate-sentence deduplication guidance.
