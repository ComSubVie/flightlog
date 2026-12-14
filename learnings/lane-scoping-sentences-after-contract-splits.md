# Lane-Scoping Sentences After Contract Splits

After a role contract is split into a core and procedures, re-check every sentence that limits a lane's scope by position or "below".

## What Happened

In FlightLog Agent-T70 (run `Agent-T70-20261214-1547`), the baseline Orchestrator contract said that the tool-managed procedure replaces only equivalent manual mechanics "below". After the split, "below" pointed to a smaller file. The new core sentence limited that replacement to `manual-run.md`, so it conflicted with heartbeat, ledger and closeout rules that stayed in the core while `tool-run.md` said not to duplicate them. Evaluator pass 1 recorded this as finding N1 in `harness/runs/Agent-T70-20261214-1547/evaluation-1.md`. Commit `8fb659d67a61edd75d216f515635953d81d77fc3` restored the scope over the core and `manual-run.md`, and the rule inventory records the shared rules.

## Takeaway

Replace positional references such as "above", "below" or "in that file" with explicit destinations when you split a contract. If a lane replaces mechanics that moved into another file, the sentence must name every moved location that the lane replaces. Check the sentence with each lane's actual loaded set.

## History

- 2026-12-14 (FlightLog/Agent-T70, run `Agent-T70-20261214-1547`, Evaluator pass 1 finding N1 and pass 2 verification): initial.
