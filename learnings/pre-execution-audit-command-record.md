# Pre-Execution Audit Command Record

Create the retained audit command record before the first repository Git or filesystem command, record each entry as the literal shell line, and confirm no entry remains pending before acceptance.

## What Happened

In FlightLog Agent-T99 (run `Agent-T99-20261221-1701`, ticket `harness/tickets/Agent-T99.md`), the Implementor added the pre-execution command-record and compound-line rules to `harness/roles/procedures/auditor/report-evidence.md` and the unfinished-entry `result: pending` check to `harness/roles/procedures/orchestrator/audit.md` in commit `f7279c16e1bea8fa70caf4fbf8d95fa034feafc5`. The change implements Compliance-01 lesson Proposals 1 and 2 from `harness/lessons/lesson-Compliance-01-20261220-1915.md`. The independent Evaluator pass 1 verified the current owning documents in `harness/runs/Agent-T99-20261221-1701/evaluation-1.md` and accepted the change. The prompting run `harness/runs/Compliance-01-20261220-1915/commands.md` recorded early commands before its command record existed and left entry G44 at `result: pending` at closeout.

## Takeaway

Create the retained command record in the report or an ignored file under the run folder before the first repository Git or filesystem command. Record each entry as the literal shell line as executed, including pipes, redirections, and separators such as `;` and `&&`; record a compound line as one entry with all results or split it into separate recorded entries. Before accepting an audit check as complete, read the check's command record, if one exists, and confirm no entry still has a `pending` result. When an entry is unfinished, request a targeted Auditor correction for that record without repeating the audit or changing findings. This rule does not relax exclusion limits or accept simplified commands.

## History

- 2026-12-21 (FlightLog/Agent-T99, run `Agent-T99-20261221-1701`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
